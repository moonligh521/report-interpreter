package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.consult.security.AuthTokens;
import com.moonligh.report.api.msg.ArchiveOutboxMessageV2;
import com.moonligh.report.domain.archive.ArchiveOutboxManager;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;

/** AH-1 / AH-4：internal dispatch-due（Fake 默认）与非 MATCHED 不得 SUCCESS。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ArchiveHisDispatchTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ArchiveOutboxManager manager;

    @Test
    void dispatchDueMovesPendingMatchedOutboxToSuccessAndWritesRecord() throws Exception {
        String account = ReportTestSupport.uniq("acc-ah1");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        assertEquals(200, InterpretationTestSupport.trigger(mvc, account, reportId).path("code").asInt());

        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        assertEquals("PENDING", statusOf(outboxId));
        assertEquals(0, recordCount(reportId));

        JsonNode res = postDispatchDue("{\"limit\":50}");
        assertEquals(200, res.path("code").asInt(), res.toString());
        JsonNode hit = findItem(res.path("data").path("items"), outboxId);
        assertEquals(reportId, hit.path("reportId").asText());
        assertEquals("SUCCESS", hit.path("status").asText());
        assertEquals(1, hit.path("attemptCount").asInt());
        assertEquals("SUCCESS", statusOf(outboxId));
        assertEquals(1, recordCount(reportId));
    }

    @Test
    void dispatchDueDoesNotMarkNonMatchedOutboxSuccess() throws Exception {
        String reportId = ReportTestSupport.uniq("rpt-ah4");
        ArchiveOutboxMessageV2 msg = new ArchiveOutboxMessageV2(
                "arc_" + ReportTestSupport.uniq("ah4"), ArchiveOutboxManager.SCHEMA_VERSION, reportId, "p-1", 1,
                "itp_ah4", List.of(), "CONFLICT", "LAB_PANEL", List.of(), null);
        ReportArchiveOutboxRow row = manager.enqueue(msg);
        assertEquals("PENDING", row.status());

        JsonNode res = postDispatchDue("{\"limit\":200}");
        assertEquals(200, res.path("code").asInt(), res.toString());
        JsonNode hit = findItem(res.path("data").path("items"), row.outboxId());
        assertNotEquals("SUCCESS", hit.path("status").asText());
        assertEquals("DEAD", hit.path("status").asText());
        assertEquals("DEAD", statusOf(row.outboxId()));
        assertEquals(0, recordCount(reportId));
    }

    private JsonNode postDispatchDue(String body) throws Exception {
        return ReportTestSupport.JSON.readTree(mvc.perform(post("/internal/report/archive/outbox/dispatch-due")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.INTERNAL_HEADER, DeliveryTestSupport.INTERNAL_TOKEN)
                        .content(body))
                .andReturn().getResponse().getContentAsString());
    }

    private String statusOf(String outboxId) {
        return jdbc.queryForObject(
                "SELECT status FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId);
    }

    private int recordCount(String reportId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_archive_record WHERE report_id = ?", Integer.class, reportId);
    }

    private static JsonNode findItem(JsonNode items, String outboxId) {
        assertTrue(items.isArray(), items.toString());
        for (JsonNode item : items) {
            if (outboxId.equals(item.path("outboxId").asText())) {
                return item;
            }
        }
        throw new AssertionError("outbox not in dispatch-due items: " + outboxId + " / " + items);
    }
}
