package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.consult.security.AuthTokens;
import com.moonligh.report.domain.kb.HybridRecall;
import com.moonligh.report.domain.kb.KnowledgeChunk;
import com.moonligh.report.domain.kb.RecallFilter;
import com.moonligh.report.domain.kb.RecallQuery;
import com.moonligh.report.domain.kb.RecallResult;

/** KR-1～KR-4：KB publish/retire 与检索门禁、审计。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KbReleaseTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private HybridRecall recall;

    @BeforeEach
    void clean() {
        InterpretationTestSupport.clearKb(jdbc);
        jdbc.update("DELETE FROM report_kb_review_event");
    }

    @Test
    void kr1_draftNotRecalledUntilPublish() throws Exception {
        InterpretationTestSupport.reseed(mvc);
        Instant now = Instant.parse("2024-06-01T00:00:00Z");
        assertFalse(hasChunk("chunk-k-draft-1", now));

        JsonNode pub = publish("doc-k-draft", "reviewer-1", "初审通过");
        assertEquals(200, pub.path("code").asInt());
        assertEquals("PUBLISHED", pub.path("data").path("toStatus").asText());
        assertFalse(pub.path("data").path("noop").asBoolean());
        assertTrue(hasChunk("chunk-k-draft-1", now));
    }

    @Test
    void kr2_retireRemovesFromRecall() throws Exception {
        InterpretationTestSupport.reseed(mvc);
        Instant now = Instant.parse("2024-06-01T00:00:00Z");
        assertTrue(hasChunk("chunk-k-1", now));

        JsonNode retired = retire("doc-k-guide", "reviewer-1", "过时撤回", "superseded");
        assertEquals(200, retired.path("code").asInt());
        assertEquals("RETIRED", retired.path("data").path("toStatus").asText());
        assertFalse(hasChunk("chunk-k-1", now));
    }

    @Test
    void kr3_invalidTransitionAndMissingReviewerFail() throws Exception {
        InterpretationTestSupport.reseed(mvc);
        JsonNode missing = ReportTestSupport.JSON.readTree(mvc.perform(post("/internal/report/kb/documents/doc-k-draft/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.INTERNAL_HEADER, "consult-internal")
                        .content("{\"reviewedBy\":\"\",\"reviewNote\":\"x\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), missing.path("code").asInt());

        JsonNode bad = retire("doc-k-draft", "r", "n", null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), bad.path("code").asInt());
    }

    @Test
    void kr4_reviewEventsQueryable() throws Exception {
        InterpretationTestSupport.reseed(mvc);
        publish("doc-k-draft", "alice", "publish note");
        retire("doc-k-draft", "bob", "retire note", "expired");
        JsonNode events = ReportTestSupport.JSON.readTree(mvc.perform(get("/internal/report/kb/documents/doc-k-draft/review-events")
                        .header(AuthTokens.INTERNAL_HEADER, "consult-internal"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(200, events.path("code").asInt());
        assertEquals(2, events.path("data").size());
        assertEquals("PUBLISH", events.path("data").get(0).path("action").asText());
        assertEquals("RETIRE", events.path("data").get(1).path("action").asText());
    }

    private boolean hasChunk(String chunkId, Instant ignoredNow) {
        RecallResult result = recall.searchWithReport(RecallQuery.byFilterOnly(), new RecallFilter("K", "LAB"));
        List<KnowledgeChunk> hits = result.chunks();
        return hits.stream().anyMatch(c -> chunkId.equals(c.chunkId()));
    }

    private JsonNode publish(String docId, String by, String note) throws Exception {
        return ReportTestSupport.JSON.readTree(mvc.perform(post("/internal/report/kb/documents/" + docId + "/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.INTERNAL_HEADER, "consult-internal")
                        .content("{\"reviewedBy\":\"" + by + "\",\"reviewNote\":\"" + note + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode retire(String docId, String by, String note, String reason) throws Exception {
        String body = reason == null
                ? "{\"reviewedBy\":\"" + by + "\",\"reviewNote\":\"" + note + "\"}"
                : "{\"reviewedBy\":\"" + by + "\",\"reviewNote\":\"" + note + "\",\"reason\":\"" + reason + "\"}";
        return ReportTestSupport.JSON.readTree(mvc.perform(post("/internal/report/kb/documents/" + docId + "/retire")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.INTERNAL_HEADER, "consult-internal")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }
}
