package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.moonligh.consult.framework.ErrorCode;

/**
 * 真实 HTTP 打到本机端口，库是挂号测试机的 report_interpreter。
 * 库里已有别人的到期投递时，不调用批量派发。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("registration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "REPORT_STACK", matches = "1")
class RegistrationStackFullIT {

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
        jdbc.update("DELETE FROM report_critical_notification_outbox WHERE event_id IN "
                + "(SELECT event_id FROM report_critical_event WHERE report_id LIKE 'rpt_%')");
        jdbc.update("DELETE FROM report_critical_event WHERE report_id LIKE 'rpt_%'");
        jdbc.update("DELETE n FROM report_critical_notification_outbox n "
                + "INNER JOIN report_critical_event e ON e.event_id = n.event_id "
                + "INNER JOIN report_job j ON j.report_id = e.report_id "
                + "WHERE j.account_id LIKE 'gap-%' OR j.account_id LIKE 'round1-%'");
        jdbc.update("DELETE FROM report_archive_outbox WHERE report_id IN ("
                + "SELECT report_id FROM report_job WHERE account_id LIKE 'stack-%' "
                + "OR account_id LIKE 'full-%' OR account_id LIKE 'strict-%')");
        jdbc.update("DELETE FROM report_critical_notification_outbox WHERE event_id IN ("
                + "SELECT event_id FROM report_critical_event WHERE report_id IN ("
                + "SELECT report_id FROM report_job WHERE account_id LIKE 'stack-%' "
                + "OR account_id LIKE 'full-%' OR account_id LIKE 'strict-%'))");
    }

    @AfterAll
    void cleanup() throws Exception {
        List<String> ids = jdbc.queryForList(
                "SELECT report_id FROM report_job WHERE account_id LIKE 'full-%'", String.class);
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
        reseed(false);
    }

    @Test
    void reparseRejectsMissingOtherAccountAndMissingSource() throws Exception {
        JsonNode missing = http.post("/api/report/reports/rpt-missing-full/reparse", account(), null, key("rp"), null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), missing.path("code").asInt(), missing.toString());

        String owner = account();
        String reportId = createLab(owner, "p-rp", "张三", "rag-alt-high.lab.txt");
        JsonNode other = http.post("/api/report/reports/" + reportId + "/reparse", account(), null, key("rp"), null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), other.path("code").asInt(), other.toString());

        jdbc.update("UPDATE report_job SET source_text = NULL WHERE report_id = ?", reportId);
        JsonNode noSource = http.post("/api/report/reports/" + reportId + "/reparse", owner, null, key("rp"), null);
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), noSource.path("code").asInt(), noSource.toString());
        assertTrue(noSource.path("message").asText().contains("无可重解析的原文"));
    }

    @Test
    void reparseSameKeyReturnsTheSameVersion() throws Exception {
        String owner = account();
        String reportId = createLab(owner, "p-epoch", "张三", "rag-alt-high.lab.txt");
        String idem = key("rp");
        JsonNode first = http.post("/api/report/reports/" + reportId + "/reparse", owner, null, idem, null);
        assertEquals(200, first.path("code").asInt(), first.toString());
        int version = first.path("data").path("parseVersion").asInt();
        JsonNode replay = http.post("/api/report/reports/" + reportId + "/reparse", owner, null, idem, null);
        assertEquals(version, replay.path("data").path("parseVersion").asInt(), replay.toString());
        Integer versions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_parse_result WHERE report_id = ?", Integer.class, reportId);
        assertEquals(version, versions);
    }

    @Test
    void detailWithoutParseIsEmptyAndCriticalListIsOwnerOnly() throws Exception {
        String owner = account();
        String reportId = createLab(owner, "p-detail", "张三", "rules-critical-k.lab.txt");
        jdbc.update("UPDATE report_parse_result SET active = 0 WHERE report_id = ?", reportId);
        JsonNode empty = http.get("/api/report/reports/" + reportId, owner);
        assertEquals(200, empty.path("code").asInt(), empty.toString());
        assertEquals(0, empty.path("data").path("indicators").size());

        jdbc.update("UPDATE report_parse_result SET active = 1 WHERE report_id = ?", reportId);
        JsonNode events = http.get("/api/report/reports/" + reportId + "/critical-events", owner);
        assertEquals(200, events.path("code").asInt(), events.toString());
        assertTrue(events.path("data").path("events").size() > 0, events.toString());
        JsonNode other = http.get("/api/report/reports/" + reportId + "/critical-events", account());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), other.path("code").asInt(), other.toString());
        JsonNode anon = http.get("/api/report/reports/" + reportId, null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), anon.path("code").asInt(), anon.toString());
    }

    @Test
    void interpretationRejectsMissingIdentityConflictAndMissingParse() throws Exception {
        String owner = account();
        String missingId = createLab(owner, "p-id-miss", null, "rules-critical-k-no-identity.lab.txt");
        JsonNode missing = interpret(owner, missingId, key("it"));
        assertEquals(ErrorCode.REPORT_IDENTITY_MISSING.getCode(), missing.path("code").asInt(), missing.toString());

        String conflictId = createLab(owner, "p-id-bad", "李四", "rules-matched-normal.lab.txt");
        JsonNode conflict = interpret(owner, conflictId, key("it"));
        assertEquals(ErrorCode.REPORT_IDENTITY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());

        String plain = createLab(owner, "p-noparse", "张三", "rag-alt-high.lab.txt");
        jdbc.update("UPDATE report_parse_result SET active = 0 WHERE report_id = ?", plain);
        JsonNode noParse = interpret(owner, plain, key("it"));
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), noParse.path("code").asInt(), noParse.toString());

        JsonNode anon = http.post("/api/report/reports/" + plain + "/interpretation", null, null, key("it-anon"), null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), anon.path("code").asInt(), anon.toString());
    }

    @Test
    void interpretationReplayAndDegradeWhenIndicatorHasNoKb() throws Exception {
        String owner = account();
        String reportId = createLab(owner, "demo-adult-it", "张三", "rag-alt-high.lab.txt");
        String idem = key("it");
        JsonNode first = interpret(owner, reportId, idem);
        assertEquals(200, first.path("code").asInt(), first.toString());
        assertEquals("DEGRADED", first.path("data").path("status").asText(), first.toString());
        JsonNode second = interpret(owner, reportId, idem);
        assertEquals(200, second.path("code").asInt(), second.toString());
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_interpretation WHERE report_id = ?", Integer.class, reportId);
        assertEquals(1, n);
        JsonNode latest = http.get("/api/report/reports/" + reportId + "/interpretation", owner);
        assertEquals(200, latest.path("code").asInt(), latest.toString());
        assertTrue(claimTypes(latest).contains("DISCLAIMER"), latest.toString());
    }

    @Test
    void questionAnswersWithDisclaimerAndRejectsTheOtherClasses() throws Exception {
        String owner = account();
        String reportId = createLab(owner, "demo-adult-q", "张三", "rag-alt-high.lab.txt");
        JsonNode ok = ask(owner, reportId, key("q"), "ALT 偏高说明什么？");
        assertEquals(200, ok.path("code").asInt(), ok.toString());
        assertTrue(claimTypes(ok).contains("DISCLAIMER"), ok.toString());
        String sixtyFour = "q" + "a".repeat(63);
        assertEquals(200, ask(owner, reportId, sixtyFour, "再问一次").path("code").asInt());
        JsonNode tooLong = ask(owner, reportId, "b".repeat(65), "太长");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), tooLong.path("code").asInt(), tooLong.toString());

        String replayKey = key("q-same");
        JsonNode a = ask(owner, reportId, replayKey, "第一次");
        JsonNode b = ask(owner, reportId, replayKey, "第一次");
        assertEquals(a.path("data").path("answerId").asText(), b.path("data").path("answerId").asText());
        Integer rows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_question WHERE report_id = ? AND idempotency_key = ?",
                Integer.class, reportId, replayKey);
        assertEquals(1, rows);

        JsonNode other = ask(account(), reportId, key("q"), "别人问");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), other.path("code").asInt(), other.toString());

        String conflictReport = createLab(owner, "p-q-bad", "李四", "rules-matched-normal.lab.txt");
        JsonNode conflict = ask(owner, conflictReport, key("q"), "能问吗");
        assertEquals(ErrorCode.REPORT_IDENTITY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());

        String missingReport = createLab(owner, "p-q-miss", null, "rules-critical-k-no-identity.lab.txt");
        JsonNode missing = ask(owner, missingReport, key("q"), "能问吗");
        assertEquals(ErrorCode.REPORT_IDENTITY_MISSING.getCode(), missing.path("code").asInt(), missing.toString());

        jdbc.update("UPDATE report_parse_result SET active = 0 WHERE report_id = ?", reportId);
        JsonNode noParse = ask(owner, reportId, key("q-np"), "没有解析");
        assertEquals(ErrorCode.REPORT_PARSE_FAILED.getCode(), noParse.path("code").asInt(), noParse.toString());
    }

    @Test
    void trendWindowIsInclusiveAndMixedSpecimenDropsPointsWhenRequired() throws Exception {
        String owner = account();
        String patient = "p-trend-" + key("pt");
        createPoint(owner, patient, "2026-03-01T00:00:00Z", "SERUM", "5.0");
        createPoint(owner, patient, "2026-03-03T00:00:00Z", "SERUM", "5.1");
        createPoint(owner, patient, "2026-03-04T00:00:00Z", "SERUM", "5.2");
        JsonNode inside = trend(owner, patient, "K", "2026-03-01T00:00:00Z", "2026-03-03T00:00:00Z", false);
        assertEquals(200, inside.path("code").asInt(), inside.toString());
        assertEquals(2, inside.path("data").path("points").size(), inside.toString());
        assertTrue(inside.path("data").path("comparable").asBoolean());
        JsonNode shifted = trend(owner, patient, "K", "2026-03-01T00:00:01Z", "2026-03-03T00:00:00Z", false);
        assertEquals(1, shifted.path("data").path("points").size(), shifted.toString());

        String mixedPatient = "p-mix-" + key("mx");
        createPoint(owner, mixedPatient, "2026-04-01T00:00:00Z", "SERUM", "5.0");
        createPoint(owner, mixedPatient, "2026-04-02T00:00:00Z", "URINE", "5.2");
        JsonNode required = trend(owner, mixedPatient, "K", null, null, true);
        assertEquals(200, required.path("code").asInt(), required.toString());
        assertFalse(required.path("data").path("comparable").asBoolean());
        assertEquals(0, required.path("data").path("points").size(), required.toString());

        JsonNode stranger = trend(account(), patient, "K", null, null, false);
        assertEquals(200, stranger.path("code").asInt(), stranger.toString());
        assertEquals(0, stranger.path("data").path("points").size());
        JsonNode anon = http.get("/api/report/patients/" + patient + "/indicators/K/trend", null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), anon.path("code").asInt(), anon.toString());
        JsonNode blankPatient = http.get("/api/report/patients/%20/indicators/K/trend", owner);
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), blankPatient.path("code").asInt(), blankPatient.toString());
        JsonNode blankCode = http.get("/api/report/patients/" + patient + "/indicators/%20/trend", owner);
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), blankCode.path("code").asInt(), blankCode.toString());
    }

    @Test
    void eventsResumeFromLastIdAndRejectOtherAccounts() throws Exception {
        String owner = account();
        String reportId = createLab(owner, "demo-adult-ev", "张三", "rag-alt-high.lab.txt");
        assertEquals(200, interpret(owner, reportId, key("it")).path("code").asInt());
        String path = "/api/report/reports/" + reportId + "/interpretation/stream";
        List<DeliveryTestSupport.SseEvent> all = DeliveryTestSupport.parseSse(
                http.getText(path, owner, MediaType.TEXT_EVENT_STREAM_VALUE, null));
        assertTrue(all.size() >= 2, all.toString());
        JsonNode listedFirst = http.get("/api/report/reports/" + reportId + "/events", owner);
        String firstId = listedFirst.path("data").path("events").get(0).path("eventId").asText();
        String secondId = listedFirst.path("data").path("events").get(1).path("eventId").asText();
        String resumed = http.getText(path, owner, MediaType.TEXT_EVENT_STREAM_VALUE, firstId);
        List<DeliveryTestSupport.SseEvent> tail = DeliveryTestSupport.parseSse(resumed);
        assertEquals(secondId, tail.get(0).id(), resumed);
        assertTrue(DeliveryTestSupport.parseSse(
                http.getText(path, owner, MediaType.TEXT_EVENT_STREAM_VALUE, all.get(all.size() - 1).id())).isEmpty());
        JsonNode listed = http.get("/api/report/reports/" + reportId + "/events", owner);
        assertEquals(200, listed.path("code").asInt(), listed.toString());
        assertEquals(all.size(), listed.path("data").path("events").size());
        JsonNode other = ReportTestSupport.JSON.readTree(
                http.getText(path, account(), MediaType.TEXT_EVENT_STREAM_VALUE, all.get(0).id()));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), other.path("code").asInt(), other.toString());
        JsonNode anon = ReportTestSupport.JSON.readTree(
                http.getText(path, null, MediaType.TEXT_EVENT_STREAM_VALUE, null));
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), anon.path("code").asInt(), anon.toString());
        JsonNode unknown = ReportTestSupport.JSON.readTree(http.getText(
                "/api/report/reports/rpt-missing-full/interpretation/stream", owner, MediaType.TEXT_EVENT_STREAM_VALUE, null));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), unknown.path("code").asInt(), unknown.toString());
    }

    @Test
    void ackRequiresAcceptedNotificationAndStaysAcknowledged() throws Exception {
        assertNoForeignCriticalDue();
        String owner = account();
        String reportId = createLab(owner, "demo-adult-ack", "张三", "rules-critical-k.lab.txt");
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ? ORDER BY event_id LIMIT 1",
                String.class, reportId);
        JsonNode tooEarly = ack(owner, reportId, eventId);
        assertTrue(tooEarly.path("code").asInt() != 200, tooEarly.toString());
        assertEquals("PENDING", notificationStatus(eventId));

        JsonNode denied = http.post("/internal/report/critical/notifications/dispatch-due", null, null, null, "{\"limit\":1}");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), denied.path("code").asInt(), denied.toString());
        JsonNode dispatched = http.post("/internal/report/critical/notifications/dispatch-due", null, internalToken, null,
                "{\"limit\":1}");
        assertEquals(200, dispatched.path("code").asInt(), dispatched.toString());
        assertEquals(1, dispatched.path("data").path("items").size(), dispatched.toString());
        assertEquals("ACCEPTED", notificationStatus(eventId));

        JsonNode read = ack(owner, reportId, eventId);
        assertEquals(200, read.path("code").asInt(), read.toString());
        assertEquals("ACKNOWLEDGED", read.path("data").path("notificationStatus").asText());
        JsonNode again = ack(owner, reportId, eventId);
        assertTrue(again.path("code").asInt() != 200, again.toString());
        assertEquals("ACKNOWLEDGED", notificationStatus(eventId));

        JsonNode stranger = ack(account(), reportId, eventId);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), stranger.path("code").asInt(), stranger.toString());
        String otherReport = createLab(owner, "demo-adult-ack2", "张三", "rules-critical-k.lab.txt");
        String foreignEvent = jdbc.queryForObject(
                "SELECT event_id FROM report_critical_event WHERE report_id = ? ORDER BY event_id LIMIT 1",
                String.class, otherReport);
        JsonNode wrongReport = ack(owner, reportId, foreignEvent);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), wrongReport.path("code").asInt(), wrongReport.toString());
        assertTrue(wrongReport.path("message").asText().contains("事件不属于该报告"));
    }

    @Test
    void correctionWritesNewVersionAndRejectsTheOtherClasses() throws Exception {
        String owner = account();
        String reportId = createLab(owner, "demo-adult-cor", "张三", "rag-alt-high.lab.txt");
        JsonNode detail = http.get("/api/report/reports/" + reportId, owner);
        String indicatorId = indicatorId(detail, "ALT");
        JsonNode noToken = correct(null, key("c"), reportId, 1, indicatorId, "80");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), noToken.path("code").asInt(), noToken.toString());
        JsonNode empty = correct(internalToken, key("c"), reportId, 1, null, null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), empty.path("code").asInt(), empty.toString());
        JsonNode missingIndicator = correct(internalToken, key("c"), reportId, 1, "ind-missing", "80");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), missingIndicator.path("code").asInt(), missingIndicator.toString());
        assertTrue(missingIndicator.path("message").asText().contains("指标不存在"));
        JsonNode stale = correct(internalToken, key("c"), reportId, 9, indicatorId, "80");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), stale.path("code").asInt(), stale.toString());
        assertTrue(stale.path("message").asText().contains("当前 active 版本不一致"));

        String idem = key("c-ok");
        JsonNode done = correct(internalToken, idem, reportId, 1, indicatorId, "80");
        assertEquals(200, done.path("code").asInt(), done.toString());
        assertEquals(2, done.path("data").path("newParseVersion").asInt());
        JsonNode replay = correct(internalToken, idem, reportId, 1, indicatorId, "80");
        assertEquals(2, replay.path("data").path("newParseVersion").asInt(), replay.toString());
        JsonNode sameKeyOtherValue = correct(internalToken, idem, reportId, 1, indicatorId, "70");
        assertEquals(200, sameKeyOtherValue.path("code").asInt(), sameKeyOtherValue.toString());
        assertEquals(2, sameKeyOtherValue.path("data").path("newParseVersion").asInt());
        JsonNode conflict = correctOtherReviewer(internalToken, idem, reportId, 1, indicatorId, "80");
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
        assertEquals(2, http.get("/api/report/reports/" + reportId, owner).path("data").path("parseVersion").asInt());
    }

    @Test
    void knowledgeBaseReseedPublishAndRetire() throws Exception {
        Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM report_kb_document", Integer.class);
        JsonNode dry = reseed(true);
        assertEquals(200, dry.path("code").asInt(), dry.toString());
        assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM report_kb_document", Integer.class));
        JsonNode bad = reseedBody("{\"source\":\"file:/tmp/kb\",\"dryRun\":true}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), bad.path("code").asInt(), bad.toString());
        JsonNode extra = reseedBody("{\"source\":\"classpath:kb/lab-min/extra\",\"dryRun\":true}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), extra.path("code").asInt(), extra.toString());
        JsonNode missingDir = reseedBody("{\"source\":\"classpath:kb/no-such\",\"dryRun\":true}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), missingDir.path("code").asInt(), missingDir.toString());
        JsonNode noToken = http.post("/internal/report/kb/reseed", null, null, null,
                "{\"source\":\"classpath:kb/lab-min\",\"dryRun\":true}");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), noToken.path("code").asInt(), noToken.toString());

        JsonNode seeded = reseed(false);
        assertEquals(200, seeded.path("code").asInt(), seeded.toString());
        assertEquals("DRAFT", kbStatus("doc-k-draft"));
        JsonNode cannotRetire = kbPost("/internal/report/kb/documents/doc-k-draft/retire",
                "{\"reviewedBy\":\"r\",\"reviewNote\":\"n\",\"reason\":\"x\"}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), cannotRetire.path("code").asInt(), cannotRetire.toString());
        JsonNode published = kbPost("/internal/report/kb/documents/doc-k-draft/publish",
                "{\"reviewedBy\":\"r\",\"reviewNote\":\"通过\"}");
        assertEquals(200, published.path("code").asInt(), published.toString());
        assertEquals("PUBLISHED", published.path("data").path("toStatus").asText());
        JsonNode retired = kbPost("/internal/report/kb/documents/doc-k-draft/retire",
                "{\"reviewedBy\":\"r\",\"reviewNote\":\"撤回\",\"reason\":\"superseded\"}");
        assertEquals(200, retired.path("code").asInt(), retired.toString());
        assertEquals("RETIRED", retired.path("data").path("toStatus").asText());
        assertEquals("RETIRED", kbStatus("doc-k-draft"));
    }

    @Test
    void archiveSucceedsOnlyWhenIdentityMatches() throws Exception {
        String owner = account();
        String blocked = createLab(owner, "p-arch-bad", "李四", "rules-matched-normal.lab.txt");
        interpret(owner, blocked, key("it"));
        Integer blockedRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_archive_outbox WHERE report_id = ?", Integer.class, blocked);
        assertEquals(0, blockedRows);

        String reportId = createLab(owner, "demo-adult-arch", "张三", "rules-matched-normal.lab.txt");
        assertEquals(200, interpret(owner, reportId, key("it")).path("code").asInt());
        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        assertNoForeignArchiveDue();
        JsonNode denied = http.post("/internal/report/archive/outbox/dispatch-due", null, null, null, "{\"limit\":1}");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), denied.path("code").asInt(), denied.toString());
        String status = "PENDING";
        int guard = 0;
        while (!"SUCCESS".equals(status) && guard < 8) {
            JsonNode dispatched = http.post("/internal/report/archive/outbox/dispatch-due", null, internalToken, null,
                    "{\"limit\":1}");
            assertEquals(200, dispatched.path("code").asInt(), dispatched.toString());
            assertEquals(1, dispatched.path("data").path("items").size(), dispatched.toString());
            status = jdbc.queryForObject(
                    "SELECT status FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId);
            guard++;
        }
        assertEquals("SUCCESS", status);
        JsonNode success = http.post("/internal/report/jobs/" + reportId + "/compensate", null, internalToken, null,
                "{\"outboxId\":\"" + outboxId + "\",\"force\":true}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), success.path("code").asInt(), success.toString());
        assertTrue(success.path("message").asText().contains("档案已成功"));
        assertEquals("SUCCESS", jdbc.queryForObject(
                "SELECT status FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId));
    }

    private void assertNoForeignCriticalDue() {
        Integer foreign = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_critical_notification_outbox "
                        + "WHERE notification_status IN ('PENDING','RETRYING','FAILED','SENDING')",
                Integer.class);
        assertEquals(0, foreign, "库里已有到期危急通知，本脚本不派发");
    }

    private void assertNoForeignArchiveDue() {
        List<String> foreign = jdbc.queryForList(
                "SELECT o.report_id FROM report_archive_outbox o "
                        + "LEFT JOIN report_job j ON j.report_id = o.report_id "
                        + "WHERE o.status IN ('PENDING','FAILED','SENDING') "
                        + "AND (j.account_id IS NULL OR (j.account_id NOT LIKE 'stack-%' "
                        + "AND j.account_id NOT LIKE 'full-%' AND j.account_id NOT LIKE 'strict-%'))",
                String.class);
        assertEquals(List.of(), foreign, "库里已有别人的到期档案，本脚本不派发");
    }

    private String notificationStatus(String eventId) {
        return jdbc.queryForObject(
                "SELECT notification_status FROM report_critical_notification_outbox WHERE event_id = ?",
                String.class, eventId);
    }

    private String createLab(String owner, String patientId, String name, String fixture) throws Exception {
        JsonNode res = http.upload("/api/report/reports", owner, key("c"),
                StackHttp.fields(patientId, name, null), "sample.lab.txt", "text/plain",
                ReportTestSupport.golden(fixture).getBytes(StandardCharsets.UTF_8));
        assertEquals(200, res.path("code").asInt(), res.toString());
        return res.path("data").path("reportId").asText();
    }

    private void createPoint(String owner, String patientId, String specimenTime, String specimen, String value)
            throws Exception {
        String body = """
                REPORT_TYPE=LAB_PANEL
                PATIENT_NAME=张三
                SPECIMEN_TIME=%s
                K|%s|mmol/L|3.5|5.3|K %s mmol/L|0|%s
                """.formatted(specimenTime, value, value, specimen);
        JsonNode res = http.upload("/api/report/reports", owner, key("c"),
                StackHttp.fields(patientId, "张三", null), "k.lab.txt", "text/plain",
                body.getBytes(StandardCharsets.UTF_8));
        assertEquals(200, res.path("code").asInt(), res.toString());
    }

    private JsonNode trend(String owner, String patient, String code, String from, String to, boolean required)
            throws Exception {
        String path = "/api/report/patients/" + patient + "/indicators/" + code + "/trend?requireComparable=" + required;
        if (from != null) {
            path += "&from=" + URLEncoder.encode(from, StandardCharsets.UTF_8);
        }
        if (to != null) {
            path += "&to=" + URLEncoder.encode(to, StandardCharsets.UTF_8);
        }
        return http.get(path, owner);
    }

    private JsonNode interpret(String owner, String reportId, String idem) throws Exception {
        return http.post("/api/report/reports/" + reportId + "/interpretation", owner, null, idem, null);
    }

    private JsonNode ask(String owner, String reportId, String idem, String question) throws Exception {
        ObjectNode body = ReportTestSupport.JSON.createObjectNode();
        body.put("question", question);
        return http.post("/api/report/reports/" + reportId + "/questions", owner, null, idem,
                ReportTestSupport.JSON.writeValueAsString(body));
    }

    private JsonNode ack(String owner, String reportId, String eventId) throws Exception {
        return http.post("/api/report/reports/" + reportId + "/critical-events/" + eventId + "/ack",
                owner, null, key("ack"), "{\"acknowledgedAt\":null}");
    }

    private JsonNode correct(String token, String idem, String reportId, int base, String indicatorId, String value)
            throws Exception {
        String patches = indicatorId == null
                ? "[]"
                : "[{\"indicatorId\":\"" + indicatorId + "\",\"normalizedValue\":" + value + ",\"reason\":\"校正\"}]";
        String body = "{\"reportId\":\"" + reportId + "\",\"parseVersionBase\":" + base
                + ",\"reviewerId\":\"rvw-doc-1\",\"patches\":" + patches + "}";
        return http.post("/internal/report/corrections", null, token, idem, body);
    }

    private JsonNode correctOtherReviewer(String token, String idem, String reportId, int base, String indicatorId,
            String value) throws Exception {
        String body = "{\"reportId\":\"" + reportId + "\",\"parseVersionBase\":" + base
                + ",\"reviewerId\":\"rvw-doc-2\",\"patches\":[{\"indicatorId\":\"" + indicatorId
                + "\",\"normalizedValue\":" + value + ",\"reason\":\"校正\"}]}";
        return http.post("/internal/report/corrections", null, token, idem, body);
    }

    private JsonNode reseed(boolean dryRun) throws Exception {
        return reseedBody("{\"source\":\"classpath:kb/lab-min\",\"dryRun\":" + dryRun + "}");
    }

    private JsonNode reseedBody(String body) throws Exception {
        return http.post("/internal/report/kb/reseed", null, internalToken, null, body);
    }

    private JsonNode kbPost(String path, String body) throws Exception {
        return http.post(path, null, internalToken, null, body);
    }

    private String kbStatus(String docId) {
        return jdbc.queryForObject("SELECT status FROM report_kb_document WHERE doc_id = ?", String.class, docId);
    }

    private static String indicatorId(JsonNode detail, String rawName) {
        for (JsonNode node : detail.path("data").path("indicators")) {
            if (rawName.equals(node.path("rawName").asText())) {
                return node.path("indicatorId").asText();
            }
        }
        throw new AssertionError("indicator not found: " + rawName);
    }

    private static List<String> claimTypes(JsonNode res) {
        List<String> types = new ArrayList<>();
        for (JsonNode block : res.path("data").path("blocks")) {
            types.add(block.path("claimType").asText());
        }
        return types;
    }

    private static String account() {
        return ReportTestSupport.uniq("full");
    }

    private static String key(String prefix) {
        return ReportTestSupport.uniq(prefix);
    }
}
