package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.Instant;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.moonligh.consult.framework.ErrorCode;

/**
 * 第一轮：真实 HTTP，挂号测试机 MySQL。写完后查库。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("registration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "REPORT_STACK", matches = "1")
class RegistrationStackRound1IT {

    @LocalServerPort
    private int port;

    private StackHttp http;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${consult.auth.internal-token}")
    private String internalToken;

    @BeforeAll
    void schema() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema-mysql.sql"));
        }
        http = new StackHttp(port);
    }

    @AfterAll
    void cleanup() {
        for (String id : jdbc.queryForList(
                "SELECT report_id FROM report_job WHERE account_id LIKE 'round1-%'", String.class)) {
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
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        int before = count("SELECT COUNT(*) FROM report_parse_result WHERE report_id = ?", reportId);
        jdbc.update("UPDATE report_job SET source_text = NULL WHERE report_id = ?", reportId);
        JsonNode res = reparse(account, key("re"), reportId);
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(before, count("SELECT COUNT(*) FROM report_parse_result WHERE report_id = ?", reportId));
    }

    @Test
    void reparseMissingReportIsRejected() throws Exception {
        JsonNode res = reparse(account(), key("re"), "rpt_missing");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reparseOtherAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = reparse(account() + "-other", key("re"), reportId);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(1, count("SELECT COUNT(*) FROM report_job WHERE report_id = ? AND account_id = ?", reportId, account));
    }

    @Test
    void reparseSameKeyReplaysVersion() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        String idem = key("re");
        JsonNode first = reparse(account, idem, reportId);
        JsonNode second = reparse(account, idem, reportId);
        assertEquals(200, first.path("code").asInt(), first.toString());
        assertEquals(first.path("data").path("parseVersion").asInt(), second.path("data").path("parseVersion").asInt());
        Integer stored = jdbc.queryForObject(
                "SELECT parse_version FROM report_parse_result WHERE report_id = ? AND request_key = ?",
                Integer.class, reportId, idem);
        assertEquals(first.path("data").path("parseVersion").asInt(), stored);
        assertEquals(2, count("SELECT COUNT(*) FROM report_parse_result WHERE report_id = ?", reportId));
    }

    @Test
    void oldReparseKeyDoesNotOverwriteNewerVersion() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        String older = key("re-old");
        JsonNode first = reparse(account, older, reportId);
        JsonNode newer = reparse(account, key("re-new"), reportId);
        JsonNode replay = reparse(account, older, reportId);
        int active = detail(account, reportId).path("data").path("parseVersion").asInt();
        assertEquals(first.path("data").path("parseVersion").asInt(), replay.path("data").path("parseVersion").asInt());
        assertEquals(newer.path("data").path("parseVersion").asInt(), active);
        assertEquals(active, jdbc.queryForObject(
                "SELECT parse_version FROM report_parse_result WHERE report_id = ? AND active = 1",
                Integer.class, reportId).intValue());
    }

    @Test
    void detailWithoutAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = http.get("/api/report/reports/" + reportId, null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(1, count("SELECT COUNT(*) FROM report_job WHERE report_id = ?", reportId));
    }

    @Test
    void detailWithoutParseReturnsEmptyStructure() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        jdbc.update("DELETE FROM report_source_evidence WHERE indicator_id IN "
                + "(SELECT id FROM report_indicator WHERE report_id = ?)", reportId);
        jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_parse_manifest WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", reportId);
        JsonNode res = detail(account, reportId);
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(0, res.path("data").path("parseVersion").asInt());
        assertEquals(0, res.path("data").path("indicators").size());
        assertEquals(0, count("SELECT COUNT(*) FROM report_parse_result WHERE report_id = ?", reportId));
    }

    @Test
    void interpretationIsPersisted() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        JsonNode res = trigger(account, key("it"), reportId);
        assertEquals(200, res.path("code").asInt(), res.toString());
        String interpretationId = res.path("data").path("interpretationId").asText();
        assertEquals(1, count(
                "SELECT COUNT(*) FROM report_interpretation WHERE interpretation_id = ? AND report_id = ?",
                interpretationId, reportId));
        assertTrue(count(
                "SELECT COUNT(*) FROM report_interpretation_block WHERE interpretation_id = ?",
                interpretationId) >= 1);
    }

    @Test
    void interpretationWithoutParseIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        jdbc.update("DELETE FROM report_source_evidence WHERE indicator_id IN "
                + "(SELECT id FROM report_indicator WHERE report_id = ?)", reportId);
        jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", reportId);
        JsonNode res = trigger(account, key("it"), reportId);
        assertNotEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_interpretation WHERE report_id = ?", reportId));
    }

    @Test
    void interpretationWithoutRulesIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        jdbc.update("DELETE FROM report_rule_execution WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_rule_summary WHERE report_id = ?", reportId);
        JsonNode res = trigger(account, key("it"), reportId);
        assertEquals(ErrorCode.REPORT_RULE_PENDING_REVIEW.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_interpretation WHERE report_id = ?", reportId));
    }

    @Test
    void interpretationIdentityConflictIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "李四");
        JsonNode res = trigger(account, key("it"), reportId);
        assertEquals(ErrorCode.REPORT_IDENTITY_CONFLICT.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_interpretation WHERE report_id = ?", reportId));
    }

    @Test
    void interpretationIdentityMissingIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-critical-k-no-identity.lab.txt", "张三");
        JsonNode res = trigger(account, key("it"), reportId);
        assertEquals(ErrorCode.REPORT_IDENTITY_MISSING.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void interpretationWithoutAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        JsonNode res = http.post("/api/report/reports/" + reportId + "/interpretation", null, null, key("it"), null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_interpretation WHERE report_id = ?", reportId));
    }

    @Test
    void interpretationSameKeyReplays() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        String idem = key("it");
        JsonNode first = trigger(account, idem, reportId);
        JsonNode second = trigger(account, idem, reportId);
        assertEquals(first.path("data").path("interpretationId").asText(),
                second.path("data").path("interpretationId").asText());
        assertEquals(1, count(
                "SELECT COUNT(*) FROM report_interpretation WHERE report_id = ? AND idempotency_key = ?",
                reportId, idem));
    }

    @Test
    void questionAnswerIsPersisted() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        JsonNode res = ask(account, reportId, key("q"), "这个钾值什么意思");
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(1, count("SELECT COUNT(*) FROM report_question WHERE report_id = ?", reportId));
    }

    @Test
    void questionWithoutParseIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        jdbc.update("DELETE FROM report_source_evidence WHERE indicator_id IN "
                + "(SELECT id FROM report_indicator WHERE report_id = ?)", reportId);
        jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", reportId);
        JsonNode res = ask(account, reportId, key("q"), "指标含义");
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_question WHERE report_id = ?", reportId));
    }

    @Test
    void questionIdentityConflictIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "李四");
        JsonNode res = ask(account, reportId, key("q"), "指标含义");
        assertEquals(ErrorCode.REPORT_IDENTITY_CONFLICT.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_question WHERE report_id = ?", reportId));
    }

    @Test
    void questionOtherAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        JsonNode res = ask(account() + "-other", reportId, key("q"), "指标含义");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_question WHERE report_id = ?", reportId));
    }

    @Test
    void questionKeyLength64Passes() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        String idem = "k".repeat(64);
        JsonNode res = ask(account, reportId, idem, "这个钾值什么意思");
        assertNotEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(1, count(
                "SELECT COUNT(*) FROM report_question WHERE report_id = ? AND idempotency_key = ?",
                reportId, idem));
    }

    @Test
    void questionKeyLength65IsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        JsonNode res = ask(account, reportId, "k".repeat(65), "这个钾值什么意思");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_question WHERE report_id = ?", reportId));
    }

    @Test
    void questionSameKeyReplays() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        String idem = key("q");
        JsonNode first = ask(account, reportId, idem, "这个钾值什么意思");
        JsonNode second = ask(account, reportId, idem, "这个钾值什么意思");
        assertEquals(first.path("data").path("questionId").asText(), second.path("data").path("questionId").asText());
        assertEquals(1, count(
                "SELECT COUNT(*) FROM report_question WHERE report_id = ? AND idempotency_key = ?",
                reportId, idem));
    }

    @Test
    void questionSameKeyDifferentBodyConflicts() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        String idem = key("q");
        ask(account, reportId, idem, "这个钾值什么意思");
        JsonNode conflict = ask(account, reportId, idem, "换成另一个问题");
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
        assertEquals(1, count("SELECT COUNT(*) FROM report_question WHERE report_id = ?", reportId));
    }

    @Test
    void trendComparablePointsAreStored() throws Exception {
        String account = account();
        String patient = ReportTestSupport.uniq("round1p");
        lab(account, patient, "2026-01-01T00:00:00Z", "SERUM", "4.1");
        lab(account, patient, "2026-02-01T00:00:00Z", "SERUM", "4.4");
        JsonNode res = http.get("/api/report/patients/" + patient + "/indicators/K/trend", account);
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertTrue(res.path("data").path("comparable").asBoolean());
        assertEquals(2, res.path("data").path("points").size());
        assertEquals(2, count(
                "SELECT COUNT(*) FROM report_indicator WHERE canonical_code = 'K' AND report_id IN "
                        + "(SELECT report_id FROM report_job WHERE account_id = ?)",
                account));
    }

    @Test
    void trendOtherAccountSeesNoPoints() throws Exception {
        String account = account();
        String patient = ReportTestSupport.uniq("round1p");
        lab(account, patient, "2026-01-01T00:00:00Z", "SERUM", "4.1");
        JsonNode res = http.get("/api/report/patients/" + patient + "/indicators/K/trend", account() + "-other");
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(0, res.path("data").path("points").size());
        assertEquals(1, count(
                "SELECT COUNT(*) FROM report_indicator WHERE canonical_code = 'K' AND report_id IN "
                        + "(SELECT report_id FROM report_job WHERE account_id = ?)",
                account));
    }

    @Test
    void trendWindowIncludesBothEnds() throws Exception {
        String account = account();
        String patient = ReportTestSupport.uniq("round1p");
        lab(account, patient, "2026-01-01T00:00:00Z", "SERUM", "4.1");
        lab(account, patient, "2026-03-01T00:00:00Z", "SERUM", "4.6");
        JsonNode res = http.get(
                "/api/report/patients/" + patient + "/indicators/K/trend?from=2026-01-01T00:00:00Z&to=2026-03-01T00:00:00Z",
                account);
        assertEquals(2, res.path("data").path("points").size(), res.toString());
    }

    @Test
    void eventsArePersistedAndReadable() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        trigger(account, key("it"), reportId);
        JsonNode list = http.get("/api/report/reports/" + reportId + "/events", account);
        assertEquals(200, list.path("code").asInt(), list.toString());
        assertTrue(list.path("data").path("events").size() >= 1);
        assertTrue(count("SELECT COUNT(*) FROM report_event WHERE report_id = ?", reportId) >= 1);
    }

    @Test
    void eventsWithoutAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = http.get("/api/report/reports/" + reportId + "/events", null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void eventsMissingReportIsRejected() throws Exception {
        JsonNode res = http.get("/api/report/reports/rpt_missing/events", account());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void eventsOtherAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = http.get("/api/report/reports/" + reportId + "/events", account() + "-other");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void eventsFromStartThenEmptyAfterLast() throws Exception {
        String account = account();
        String reportId = created(account, "rules-matched-normal.lab.txt", "张三");
        trigger(account, key("it"), reportId);
        String body = http.getText("/api/report/reports/" + reportId + "/interpretation/stream",
                account, "text/event-stream", null);
        assertTrue(body.contains("id: "));
        Long sequence = jdbc.queryForObject(
                "SELECT MAX(sequence) FROM report_event WHERE report_id = ?", Long.class, reportId);
        String after = http.getText("/api/report/reports/" + reportId + "/interpretation/stream",
                account, "text/event-stream", sequence.toString());
        assertTrue(!after.contains("id: "));
    }

    @Test
    void ackMovesAcceptedRowToAcknowledged() throws Exception {
        String account = account();
        String reportId = created(account, "rules-critical-k.lab.txt", "张三");
        trigger(account, key("it"), reportId);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportId);
        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_critical_notification_outbox WHERE event_id = ?", String.class, eventId);
        jdbc.update("UPDATE report_critical_notification_outbox SET notification_status = 'ACCEPTED', "
                + "updated_at = CURRENT_TIMESTAMP(3) WHERE outbox_id = ?", outboxId);
        JsonNode res = http.post(
                "/api/report/reports/" + reportId + "/critical-events/" + eventId + "/ack",
                account, null, key("ack"), "{\"acknowledgedAt\":null}");
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals("ACKNOWLEDGED", jdbc.queryForObject(
                "SELECT notification_status FROM report_critical_notification_outbox WHERE outbox_id = ?",
                String.class, outboxId));
    }

    @Test
    void ackEventFromAnotherReportIsRejected() throws Exception {
        String account = account();
        String reportA = created(account, "rules-critical-k.lab.txt", "张三");
        String reportB = created(account, "rules-critical-k.lab.txt", "张三");
        trigger(account, key("it"), reportA);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportA);
        JsonNode res = http.post(
                "/api/report/reports/" + reportB + "/critical-events/" + eventId + "/ack",
                account, null, key("ack"), "{\"acknowledgedAt\":null}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void ackOtherAccountIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-critical-k.lab.txt", "张三");
        trigger(account, key("it"), reportId);
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ?", String.class, reportId);
        JsonNode res = http.post(
                "/api/report/reports/" + reportId + "/critical-events/" + eventId + "/ack",
                account() + "-other", null, key("ack"), "{\"acknowledgedAt\":null}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void resolveWithEmptyResolutionIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-coverage-unknown.lab.txt", "张三");
        JsonNode createdReview = review(reportId, key("rv"), "覆盖未知", "HIGH");
        String reviewId = createdReview.path("data").path("reviewTaskId").asText();
        JsonNode res = http.post("/internal/report/reviews/" + reviewId + "/resolve", null, internalToken, key("rs"),
                "{\"resolution\":\"\",\"note\":\"空\"}");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals("OPEN", jdbc.queryForObject(
                "SELECT status FROM report_review_task WHERE review_task_id = ?", String.class, reviewId));
    }

    @Test
    void reviewPriorityOutsideSetIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rules-coverage-unknown.lab.txt", "张三");
        JsonNode res = review(reportId, key("rv"), "覆盖未知", "LOW");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_review_task WHERE report_id = ?", reportId));
    }

    @Test
    void correctionWithoutTokenIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = http.post("/internal/report/corrections", null, null, key("co"),
                "{\"reportId\":\"" + reportId + "\",\"parseVersionBase\":1,\"reviewerId\":\"rvw-1\",\"patches\":[]}");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_correction WHERE report_id = ?", reportId));
    }

    @Test
    void correctionIsPersisted() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        String indicatorId = indicatorId(account, reportId, "ALT");
        String idem = key("co");
        JsonNode res = correct(reportId, 1, idem,
                "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":80,\"reason\":\"校正\"}]");
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(2, jdbc.queryForObject(
                "SELECT new_parse_version FROM report_correction WHERE idempotency_key = ?",
                Integer.class, idem).intValue());
        assertEquals(2, jdbc.queryForObject(
                "SELECT parse_version FROM report_parse_result WHERE report_id = ? AND active = 1",
                Integer.class, reportId).intValue());
    }

    @Test
    void correctionEmptyPatchesIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = correct(reportId, 1, key("co"), "[]");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_correction WHERE report_id = ?", reportId));
    }

    @Test
    void correctionMissingIndicatorIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        JsonNode res = correct(reportId, 1, key("co"),
                "[{\"indicatorId\":\"ind_missing\",\"normalizedValue\":1,\"reason\":\"不存在\"}]");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, count("SELECT COUNT(*) FROM report_correction WHERE report_id = ?", reportId));
    }

    @Test
    void correctionStaleBaseVersionIsRejected() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        String indicatorId = indicatorId(account, reportId, "ALT");
        JsonNode res = correct(reportId, 9, key("co"),
                "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":80,\"reason\":\"旧基线\"}]");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(1, jdbc.queryForObject(
                "SELECT parse_version FROM report_parse_result WHERE report_id = ? AND active = 1",
                Integer.class, reportId).intValue());
    }

    @Test
    void correctionSameKeyReplaysAndConflicts() throws Exception {
        String account = account();
        String reportId = created(account, "rag-alt-high.lab.txt", "张三");
        String indicatorId = indicatorId(account, reportId, "ALT");
        String idem = key("co");
        String patch = "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":80,\"reason\":\"校正\"}]";
        JsonNode first = correct(reportId, 1, idem, patch);
        JsonNode replay = correct(reportId, 1, idem, patch);
        assertEquals(first.path("data").path("newParseVersion").asInt(),
                replay.path("data").path("newParseVersion").asInt());
        JsonNode otherValue = correct(reportId, 1, idem,
                "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":81,\"reason\":\"另一值\"}]");
        assertEquals(200, otherValue.path("code").asInt(), otherValue.toString());
        assertEquals(first.path("data").path("newParseVersion").asInt(),
                otherValue.path("data").path("newParseVersion").asInt());
        JsonNode conflict = http.post("/internal/report/corrections", null, internalToken, idem, """
                {"reportId":"%s","parseVersionBase":1,"reviewerId":"rvw-2","patches":%s}
                """.formatted(reportId, patch));
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
        assertEquals(1, count("SELECT COUNT(*) FROM report_correction WHERE idempotency_key = ?", idem));
    }

    @Test
    void kbReseedPersistsDocuments() throws Exception {
        int before = count("SELECT COUNT(*) FROM report_kb_document WHERE doc_id = 'doc-k-guide'");
        JsonNode dry = http.post("/internal/report/kb/reseed", null, internalToken, null,
                "{\"source\":\"classpath:kb/lab-min\",\"dryRun\":true}");
        assertEquals(200, dry.path("code").asInt(), dry.toString());
        assertEquals(before, count("SELECT COUNT(*) FROM report_kb_document WHERE doc_id = 'doc-k-guide'"));
        JsonNode res = http.post("/internal/report/kb/reseed", null, internalToken, null,
                "{\"source\":\"classpath:kb/lab-min\",\"dryRun\":false}");
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(1, count("SELECT COUNT(*) FROM report_kb_document WHERE doc_id = 'doc-k-guide'"));
    }

    @Test
    void kbReseedWithoutTokenIsRejected() throws Exception {
        int before = count("SELECT COUNT(*) FROM report_kb_document");
        JsonNode res = http.post("/internal/report/kb/reseed", null, null, null,
                "{\"source\":\"classpath:kb/lab-min\",\"dryRun\":false}");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(before, count("SELECT COUNT(*) FROM report_kb_document"));
    }

    @Test
    void archiveDispatchWithoutTokenDoesNotChangeRows() throws Exception {
        int before = count("SELECT COUNT(*) FROM report_archive_outbox WHERE status = 'SUCCESS'");
        JsonNode res = http.post("/internal/report/archive/outbox/dispatch-due", null, null, null, "{\"limit\":1}");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(before, count("SELECT COUNT(*) FROM report_archive_outbox WHERE status = 'SUCCESS'"));
    }

    private String created(String account, String fixture, String name) throws Exception {
        byte[] file = ReportTestSupport.golden(fixture).getBytes(StandardCharsets.UTF_8);
        JsonNode res = http.upload("/api/report/reports", account, key("up"),
                StackHttp.fields("p-" + account, name, null), "sample.lab.txt", "text/plain", file);
        assertEquals(200, res.path("code").asInt(), res.toString());
        return res.path("data").path("reportId").asText();
    }

    private JsonNode reparse(String account, String idem, String reportId) throws Exception {
        return http.post("/api/report/reports/" + reportId + "/reparse", account, null, idem, null);
    }

    private JsonNode detail(String account, String reportId) throws Exception {
        return http.get("/api/report/reports/" + reportId, account);
    }

    private JsonNode trigger(String account, String idem, String reportId) throws Exception {
        return http.post("/api/report/reports/" + reportId + "/interpretation", account, null, idem, null);
    }

    private JsonNode ask(String account, String reportId, String idem, String question) throws Exception {
        return http.post("/api/report/reports/" + reportId + "/questions", account, null, idem,
                "{\"question\":\"" + question + "\"}");
    }

    private JsonNode review(String reportId, String idem, String reason, String priority) throws Exception {
        ObjectNode body = ReportTestSupport.JSON.createObjectNode();
        body.put("reportId", reportId);
        body.put("reason", reason);
        body.put("priority", priority);
        return http.post("/internal/report/reviews", null, internalToken, idem,
                ReportTestSupport.JSON.writeValueAsString(body));
    }

    private JsonNode correct(String reportId, int base, String idem, String patches) throws Exception {
        String body = """
                {"reportId":"%s","parseVersionBase":%d,"reviewerId":"rvw-1","patches":%s}
                """.formatted(reportId, base, patches);
        return http.post("/internal/report/corrections", null, internalToken, idem, body);
    }

    private void lab(String account, String patient, String specimenTime, String specimen, String value)
            throws Exception {
        String text = """
                REPORT_TYPE=LAB_PANEL
                PATIENT_NAME=张三
                SPECIMEN_TIME=%s
                K|%s|mmol/L|3.5|5.3|K %s mmol/L|0|%s
                """.formatted(specimenTime, value, value, specimen);
        JsonNode created = http.upload("/api/report/reports", account, key("lab"),
                StackHttp.fields(patient, "张三", null), "k.lab.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8));
        assertEquals(200, created.path("code").asInt(), created.toString());
    }

    private String indicatorId(String account, String reportId, String rawName) throws Exception {
        return ReportTestSupport.indicator(detail(account, reportId), rawName).path("indicatorId").asText();
    }

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    private static String account() {
        return ReportTestSupport.uniq("round1");
    }

    private static String key(String prefix) {
        return ReportTestSupport.uniq(prefix);
    }
}
