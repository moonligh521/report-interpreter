package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.consult.framework.Ids;
import com.moonligh.consult.security.AuthTokens;
import com.moonligh.report.domain.archive.ArchiveDeliveryResult;
import com.moonligh.report.domain.archive.ArchiveOutboxStore;
import com.moonligh.report.domain.critical.CriticalDetection;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.critical.DeliveryResult;
import com.moonligh.report.service.ArchiveOutboxService;
import com.moonligh.report.service.TrendService;

/** 必须覆盖的面里还没有单独测试的格子。走挂号测试机 MySQL，写入后查库。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("registration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "REPORT_STACK", matches = "1")
class CoverageGapTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TrendService trends;

    @Autowired
    private ArchiveOutboxService archive;

    @Autowired
    private CriticalNotificationManager notifications;

    @Autowired
    private ArchiveOutboxStore archiveStore;

    @BeforeAll
    void schema() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema-mysql.sql"));
        }
    }

    @AfterAll
    void cleanup() {
        List<String> ids = jdbc.queryForList(
                "SELECT report_id FROM report_job WHERE account_id LIKE 'gap-%'", String.class);
        for (String id : ids) {
            jdbc.update("DELETE FROM report_interpretation_evidence WHERE interpretation_id IN "
                    + "(SELECT interpretation_id FROM report_interpretation WHERE report_id = ?)", id);
            jdbc.update("DELETE FROM report_interpretation_block WHERE interpretation_id IN "
                    + "(SELECT interpretation_id FROM report_interpretation WHERE report_id = ?)", id);
            jdbc.update("DELETE FROM report_interpretation WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_event WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_archive_record WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_archive_outbox WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_question WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_correction WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_review_task WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_critical_notification_outbox WHERE event_id IN "
                    + "(SELECT event_id FROM report_critical_event WHERE report_id = ?)", id);
            jdbc.update("DELETE FROM report_critical_event WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_source_evidence WHERE indicator_id IN "
                    + "(SELECT id FROM report_indicator WHERE report_id = ?)", id);
            jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_rule_execution WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_rule_summary WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_parse_manifest WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_job WHERE report_id = ?", id);
        }
    }

    @Test
    void reparseWithoutSourceTextIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-re-src");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        jdbc.update("UPDATE report_job SET source_text = NULL WHERE report_id = ?", reportId);
        JsonNode res = ReportTestSupport.reparse(mvc, account, ReportTestSupport.uniq("re"), reportId);
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reparseMissingReportIsRejected() throws Exception {
        JsonNode res = ReportTestSupport.reparse(mvc, "acc", ReportTestSupport.uniq("re"), "rpt_missing");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reparseOtherAccountIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-re-own");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        JsonNode res = ReportTestSupport.reparse(mvc, "other-account", ReportTestSupport.uniq("re"), reportId);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reparseSameKeyReplaysVersion() throws Exception {
        String account = ReportTestSupport.uniq("gap-re-key");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        String key = ReportTestSupport.uniq("re");
        JsonNode first = ReportTestSupport.reparse(mvc, account, key, reportId);
        JsonNode second = ReportTestSupport.reparse(mvc, account, key, reportId);
        assertEquals(200, first.path("code").asInt(), first.toString());
        assertEquals(first.path("data").path("parseVersion").asInt(), second.path("data").path("parseVersion").asInt());
        Integer stored = jdbc.queryForObject(
                "SELECT parse_version FROM report_parse_result WHERE report_id = ? AND request_key = ?",
                Integer.class, reportId, key);
        assertEquals(first.path("data").path("parseVersion").asInt(), stored);
    }

    @Test
    void oldReparseKeyDoesNotOverwriteNewerVersion() throws Exception {
        String account = ReportTestSupport.uniq("gap-re-old");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        String older = ReportTestSupport.uniq("re-old");
        JsonNode first = ReportTestSupport.reparse(mvc, account, older, reportId);
        JsonNode newer = ReportTestSupport.reparse(mvc, account, ReportTestSupport.uniq("re-new"), reportId);
        JsonNode replay = ReportTestSupport.reparse(mvc, account, older, reportId);
        int active = ReportTestSupport.detail(mvc, account, reportId).path("data").path("parseVersion").asInt();
        assertEquals(first.path("data").path("parseVersion").asInt(), replay.path("data").path("parseVersion").asInt());
        assertEquals(newer.path("data").path("parseVersion").asInt(), active);
        assertTrue(active > replay.path("data").path("parseVersion").asInt());
    }

    @Test
    void detailWithoutAccountIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-det");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        JsonNode res = ReportTestSupport.JSON.readTree(mvc.perform(get("/api/report/reports/" + reportId))
                .andReturn().getResponse().getContentAsString());
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void detailWithoutParseReturnsEmptyStructure() throws Exception {
        String account = ReportTestSupport.uniq("gap-empty");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", reportId);
        JsonNode res = ReportTestSupport.detail(mvc, account, reportId);
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(0, res.path("data").path("parseVersion").asInt());
        assertEquals(0, res.path("data").path("indicators").size());
    }

    @Test
    void interpretationWithoutRulesIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-norule");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        jdbc.update("DELETE FROM report_rule_execution WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_rule_summary WHERE report_id = ?", reportId);
        JsonNode res = InterpretationTestSupport.trigger(mvc, account, reportId);
        assertEquals(ErrorCode.REPORT_RULE_PENDING_REVIEW.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void interpretationIdentityMissingIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-idmiss");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k-no-identity.lab.txt");
        JsonNode res = InterpretationTestSupport.trigger(mvc, account, reportId);
        assertEquals(ErrorCode.REPORT_IDENTITY_MISSING.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void interpretationSameKeyReplays() throws Exception {
        String account = ReportTestSupport.uniq("gap-it-key");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        String key = ReportTestSupport.uniq("itp");
        JsonNode first = InterpretationTestSupport.trigger(mvc, account, reportId, key, null);
        JsonNode second = InterpretationTestSupport.trigger(mvc, account, reportId, key, null);
        assertEquals(first.path("code").asInt(), second.path("code").asInt());
        assertEquals(first.path("data").path("interpretationId").asText(),
                second.path("data").path("interpretationId").asText());
    }

    @Test
    void questionWithoutParseIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-q-parse");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", reportId);
        JsonNode res = ask(account, reportId, ReportTestSupport.uniq("q"), "指标含义");
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void questionIdentityConflictOrMissingIsRejected() throws Exception {
        String conflictAccount = ReportTestSupport.uniq("gap-q-cf");
        String conflictId = ReportTestSupport.createRules(
                mvc, conflictAccount, "rules-matched-normal.lab.txt", "李四").path("data").path("reportId").asText();
        JsonNode conflict = ask(conflictAccount, conflictId, ReportTestSupport.uniq("q"), "指标含义");
        assertEquals(ErrorCode.REPORT_IDENTITY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());

        String missingAccount = ReportTestSupport.uniq("gap-q-ms");
        String missingId = InterpretationTestSupport.createReport(
                mvc, missingAccount, "rules-critical-k-no-identity.lab.txt");
        JsonNode missing = ask(missingAccount, missingId, ReportTestSupport.uniq("q"), "指标含义");
        assertEquals(ErrorCode.REPORT_IDENTITY_MISSING.getCode(), missing.path("code").asInt(), missing.toString());
    }

    @Test
    void questionOtherAccountIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-q-own");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        JsonNode res = ask("other-account", reportId, ReportTestSupport.uniq("q"), "指标含义");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void questionKeyLength64Passes() throws Exception {
        String account = ReportTestSupport.uniq("gap-q64");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        String key = "k".repeat(64);
        JsonNode res = ask(account, reportId, key, "这个钾值什么意思");
        assertNotEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void questionKeyLength65IsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-q65");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        JsonNode res = ask(account, reportId, "k".repeat(65), "这个钾值什么意思");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void questionSameKeyReplays() throws Exception {
        String account = ReportTestSupport.uniq("gap-q-re");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        String key = ReportTestSupport.uniq("q");
        JsonNode first = ask(account, reportId, key, "这个钾值什么意思");
        JsonNode second = ask(account, reportId, key, "这个钾值什么意思");
        assertEquals(first.path("code").asInt(), second.path("code").asInt());
        assertEquals(first.path("data").path("questionId").asText(), second.path("data").path("questionId").asText());
        Integer stored = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_question WHERE report_id = ? AND idempotency_key = ?",
                Integer.class, reportId, key);
        assertEquals(1, stored);
    }

    @Test
    void questionSameKeyDifferentBodyConflicts() throws Exception {
        String account = ReportTestSupport.uniq("gap-q-cf2");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        String key = ReportTestSupport.uniq("q");
        ask(account, reportId, key, "这个钾值什么意思");
        JsonNode conflict = ask(account, reportId, key, "换成另一个问题");
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
    }

    @Test
    void trendComparableSpecimenReturnsPoints() throws Exception {
        String account = ReportTestSupport.uniq("gap-tr");
        String patient = ReportTestSupport.uniq("pat");
        lab(account, patient, "2026-01-01T00:00:00Z", "SERUM", "4.1");
        lab(account, patient, "2026-02-01T00:00:00Z", "SERUM", "4.4");
        JsonNode res = trend(account, patient, "K", null, null);
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertTrue(res.path("data").path("comparable").asBoolean());
        assertEquals(2, res.path("data").path("points").size());
        Integer stored = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_indicator WHERE canonical_code = 'K' AND report_id IN "
                        + "(SELECT report_id FROM report_job WHERE account_id = ?)",
                Integer.class, account);
        assertEquals(2, stored);
    }

    @Test
    void trendBlankPatientIsRejected() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> trends.trend("acc", " ", "K", null, null, null, false));
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), ex.getCode());
    }

    @Test
    void trendBlankCodeIsRejected() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> trends.trend("acc", "p1", " ", null, null, null, false));
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), ex.getCode());
    }

    @Test
    void trendOtherAccountSeesNoPoints() throws Exception {
        String account = ReportTestSupport.uniq("gap-tr-own");
        String patient = ReportTestSupport.uniq("pat");
        lab(account, patient, "2026-01-01T00:00:00Z", "SERUM", "4.1");
        JsonNode res = trend("other-account", patient, "K", null, null);
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(0, res.path("data").path("points").size());
    }

    @Test
    void trendWindowIncludesBothEnds() throws Exception {
        String account = ReportTestSupport.uniq("gap-tr-win");
        String patient = ReportTestSupport.uniq("pat");
        lab(account, patient, "2026-01-01T00:00:00Z", "SERUM", "4.1");
        lab(account, patient, "2026-03-01T00:00:00Z", "SERUM", "4.6");
        JsonNode res = trend(account, patient, "K", "2026-01-01T00:00:00Z", "2026-03-01T00:00:00Z");
        assertEquals(2, res.path("data").path("points").size(), res.toString());
    }

    @Test
    void eventsWithoutAccountIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-ev");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        JsonNode res = ReportTestSupport.JSON.readTree(mvc.perform(get("/api/report/reports/" + reportId + "/events"))
                .andReturn().getResponse().getContentAsString());
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void eventsMissingReportIsRejected() throws Exception {
        JsonNode res = DeliveryTestSupport.events(mvc, "acc", "rpt_missing");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void eventsOtherAccountIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-ev-own");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        JsonNode res = DeliveryTestSupport.events(mvc, "other-account", reportId);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void eventsWithoutLastEventIdStartFromBeginning() throws Exception {
        String account = ReportTestSupport.uniq("gap-ev-begin");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);
        List<DeliveryTestSupport.SseEvent> fromStart = DeliveryTestSupport.stream(mvc, account, reportId, null);
        assertTrue(fromStart.size() >= 1);
    }

    @Test
    void eventsAtLastSequenceAreEmpty() throws Exception {
        String account = ReportTestSupport.uniq("gap-ev-end");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-matched-normal.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);
        List<DeliveryTestSupport.SseEvent> all = DeliveryTestSupport.stream(mvc, account, reportId, null);
        String last = all.get(all.size() - 1).id();
        long sequence = jdbc.queryForObject(
                "SELECT sequence FROM report_event WHERE event_id = ?", Long.class, last);
        List<DeliveryTestSupport.SseEvent> after = DeliveryTestSupport.stream(
                mvc, account, reportId, Long.toString(sequence));
        assertEquals(0, after.size());
    }

    @Test
    void ackEventFromAnotherReportIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-ack-x");
        String reportA = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        String reportB = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportA);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportA);
        JsonNode res = ack(account, reportB, eventId, ReportTestSupport.uniq("ack"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void ackOtherAccountIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-ack-own");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportId);
        JsonNode res = ack("other-account", reportId, eventId, ReportTestSupport.uniq("ack"));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void ackBeforeAcceptedIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-ack-early");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportId);
        JsonNode res = ack(account, reportId, eventId, ReportTestSupport.uniq("ack"));
        assertNotEquals(200, res.path("code").asInt(), res.toString());
        String status = jdbc.queryForObject(
                "SELECT notification_status FROM report_critical_notification_outbox WHERE event_id = ?",
                String.class, eventId);
        assertNotEquals("ACKNOWLEDGED", status);
    }

    @Test
    void repeatedAckDoesNotCorruptStatus() throws Exception {
        String account = ReportTestSupport.uniq("gap-ack-2");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportId);
        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_critical_notification_outbox WHERE event_id = ?", String.class, eventId);
        notifications.dispatch(outboxId, Instant.now(), m -> DeliveryResult.ok(), java.time.Duration.ofSeconds(30));
        String key = ReportTestSupport.uniq("ack");
        JsonNode first = ack(account, reportId, eventId, key);
        assertEquals(200, first.path("code").asInt(), first.toString());
        ack(account, reportId, eventId, ReportTestSupport.uniq("ack2"));
        String status = jdbc.queryForObject(
                "SELECT notification_status FROM report_critical_notification_outbox WHERE event_id = ?",
                String.class, eventId);
        assertEquals("ACKNOWLEDGED", status);
    }

    @Test
    void resolveWithEmptyResolutionIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-rv");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-coverage-unknown.lab.txt");
        JsonNode created = internal("/internal/report/reviews", ReportTestSupport.uniq("rv"),
                "{\"reportId\":\"" + reportId + "\",\"reason\":\"覆盖未知\",\"priority\":\"HIGH\"}");
        String reviewId = created.path("data").path("reviewTaskId").asText();
        JsonNode res = internal("/internal/report/reviews/" + reviewId + "/resolve", ReportTestSupport.uniq("rs"),
                "{\"resolution\":\"\",\"note\":\"空\"}");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reviewPriorityOutsideSetIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-pr");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-coverage-unknown.lab.txt");
        JsonNode res = internal("/internal/report/reviews", ReportTestSupport.uniq("rv"),
                "{\"reportId\":\"" + reportId + "\",\"reason\":\"覆盖未知\",\"priority\":\"LOW\"}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void correctionEmptyPatchesIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-co");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        JsonNode res = correct(reportId, 1, ReportTestSupport.uniq("co"), "[]");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void correctionMissingIndicatorIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-co-miss");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        JsonNode res = correct(reportId, 1, ReportTestSupport.uniq("co"),
                "[{\"indicatorId\":\"ind_missing\",\"normalizedValue\":1,\"reason\":\"不存在\"}]");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void correctionStaleBaseVersionIsRejected() throws Exception {
        String account = ReportTestSupport.uniq("gap-co-base");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        String indicatorId = ReportTestSupport.indicator(
                ReportTestSupport.detail(mvc, account, reportId), "ALT").path("indicatorId").asText();
        JsonNode res = correct(reportId, 9, ReportTestSupport.uniq("co"),
                "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":80,\"reason\":\"旧基线\"}]");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void correctionSameKeyReplaysAndConflicts() throws Exception {
        String account = ReportTestSupport.uniq("gap-co-key");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        String indicatorId = ReportTestSupport.indicator(
                ReportTestSupport.detail(mvc, account, reportId), "ALT").path("indicatorId").asText();
        String key = ReportTestSupport.uniq("co");
        String patch = "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":80,\"reason\":\"校正\"}]";
        JsonNode first = correct(reportId, 1, key, patch);
        JsonNode replay = correct(reportId, 1, key, patch);
        assertEquals(200, first.path("code").asInt(), first.toString());
        assertEquals(first.path("data").path("newParseVersion").asInt(),
                replay.path("data").path("newParseVersion").asInt());
        Integer stored = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_correction WHERE idempotency_key = ?",
                Integer.class, key);
        assertEquals(1, stored);
        JsonNode conflict = correct(reportId, 1, key,
                "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":81,\"reason\":\"另一值\"}]");
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
    }

    @Test
    void archiveDispatchWithoutTokenIsRejected() throws Exception {
        JsonNode res = ReportTestSupport.JSON.readTree(mvc.perform(post("/internal/report/archive/outbox/dispatch-due")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"limit\":1}"))
                .andReturn().getResponse().getContentAsString());
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void archiveIrreversibleStatusRejectsCompensation() throws Exception {
        String account = ReportTestSupport.uniq("gap-ar");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        assertEquals(200, InterpretationTestSupport.trigger(mvc, account, reportId).path("code").asInt());
        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        archive.dispatch(outboxId, m -> ArchiveDeliveryResult.ok());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> archive.compensate(reportId, new com.moonligh.report.api.req.CompensateReq(outboxId, true)));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void escalatedWithoutForceIsNotOrdinaryFailureCompensation() {
        var registered = notifications.register(
                new CriticalDetection("rpt_" + Ids.newCompact(), 1, "K", "HIGH", "6.8", Instant.now()), true);
        String outboxId = registered.outbox().outboxId();
        java.time.Instant t = Instant.now();
        for (int i = 0; i < 5; i++) {
            var row = notifications.dispatch(outboxId, t, m -> DeliveryResult.failed("CHANNEL_DOWN"),
                    java.time.Duration.ofSeconds(30));
            if (row.nextRetryAt() != null) {
                t = row.nextRetryAt();
            }
        }
        var pulled = notifications.compensate(outboxId, false);
        assertEquals("PENDING", pulled.notificationStatus());
        assertNotEquals("仍在重试中，需 force 才能补偿", pulled.lastErrorCode());
    }

    @Test
    void lostLeaseCannotFinishAsFinal() throws Exception {
        String account = ReportTestSupport.uniq("gap-lease");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        assertEquals(200, InterpretationTestSupport.trigger(mvc, account, reportId).path("code").asInt());
        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        Instant stale = Instant.parse("2026-01-01T00:00:00Z");
        Instant taken = Instant.parse("2026-01-01T00:00:01Z");
        jdbc.update("UPDATE report_archive_outbox SET status = 'SENDING', updated_at = ? WHERE outbox_id = ?",
                Timestamp.from(taken), outboxId);
        boolean wrote = archiveStore.compareAndSetStatus(
                outboxId, "SENDING", "SUCCESS", 2, null, stale, Instant.now());
        assertEquals(false, wrote);
        assertEquals("SENDING", jdbc.queryForObject(
                "SELECT status FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId));
    }

    private JsonNode ack(String account, String reportId, String eventId, String key) throws Exception {
        return ReportTestSupport.JSON.readTree(mvc.perform(
                        post("/api/report/reports/" + reportId + "/critical-events/" + eventId + "/ack")
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(AuthTokens.ACCOUNT_HEADER, account)
                                .header("Idempotency-Key", key)
                                .content("{\"acknowledgedAt\":null}"))
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode ask(String account, String reportId, String key, String question) throws Exception {
        return ReportTestSupport.JSON.readTree(mvc.perform(post("/api/report/reports/" + reportId + "/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.ACCOUNT_HEADER, account)
                        .header("Idempotency-Key", key)
                        .content("{\"question\":\"" + question + "\"}"))
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode internal(String path, String key, String body) throws Exception {
        return ReportTestSupport.JSON.readTree(mvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.INTERNAL_HEADER, "consult-internal")
                        .header("Idempotency-Key", key)
                        .content(body))
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode correct(String reportId, int base, String key, String patches) throws Exception {
        String body = """
                {"reportId":"%s","parseVersionBase":%d,"reviewerId":"rvw-1","patches":%s}
                """.formatted(reportId, base, patches);
        return internal("/internal/report/corrections", key, body);
    }

    private void lab(String account, String patient, String specimenTime, String specimen, String value)
            throws Exception {
        String body = """
                REPORT_TYPE=LAB_PANEL
                PATIENT_NAME=张三
                SPECIMEN_TIME=%s
                K|%s|mmol/L|3.5|5.3|K %s mmol/L|0|%s
                """.formatted(specimenTime, value, value, specimen);
        MockMultipartFile file = new MockMultipartFile(
                "file", "k.lab.txt", "text/plain", body.getBytes(StandardCharsets.UTF_8));
        JsonNode created = ReportTestSupport.JSON.readTree(mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/report/reports")
                                .file(file)
                                .param("patientId", patient)
                                .param("expectedPatientName", "张三")
                                .header(AuthTokens.ACCOUNT_HEADER, account)
                                .header("Idempotency-Key", ReportTestSupport.uniq("k")))
                .andReturn().getResponse().getContentAsString());
        assertEquals(200, created.path("code").asInt(), created.toString());
    }

    private JsonNode trend(String account, String patient, String code, String from, String to) throws Exception {
        var b = get("/api/report/patients/" + patient + "/indicators/" + code + "/trend")
                .header(AuthTokens.ACCOUNT_HEADER, account);
        if (from != null) {
            b.param("from", from).param("to", to);
        }
        return ReportTestSupport.JSON.readTree(mvc.perform(b).andReturn().getResponse().getContentAsString());
    }
}
