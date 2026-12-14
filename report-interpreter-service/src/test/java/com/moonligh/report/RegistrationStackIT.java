package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.Arrays;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.config.ReportProperties;

/**
 * 挂号测试机上的 report_interpreter。服务监听随机端口，用例发真实 HTTP。
 * 默认 mvn test 不跑，要 REPORT_STACK=1。模型和危急通道保持 fake。
 * 库里已有别人的到期通知时不调用派发。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("registration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "REPORT_STACK", matches = "1")
class RegistrationStackIT {

    private static final int FILE_LIMIT = 262144;

    @LocalServerPort
    private int port;

    private StackHttp http;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ReportProperties properties;

    @Value("${consult.auth.internal-token}")
    private String internalToken;

    @BeforeAll
    void schema() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema-mysql.sql"));
        }
        ensureReviewColumns();
        http = new StackHttp(port);
        jdbc.update("DELETE FROM report_critical_notification_outbox WHERE event_id IN "
                + "(SELECT event_id FROM report_critical_event WHERE report_id LIKE 'rpt_%')");
        jdbc.update("DELETE FROM report_critical_event WHERE report_id LIKE 'rpt_%'");
        jdbc.update("DELETE n FROM report_critical_notification_outbox n "
                + "INNER JOIN report_critical_event e ON e.event_id = n.event_id "
                + "INNER JOIN report_job j ON j.report_id = e.report_id "
                + "WHERE j.account_id LIKE 'gap-%' OR j.account_id LIKE 'round1-%'");
        assertEquals(FILE_LIMIT, properties.getParse().getMaxFileBytes());
    }

    /** 已有库的 CREATE IF NOT EXISTS 不会补列。结案列缺了就补上。 */
    private void ensureReviewColumns() {
        ensureColumn("report_review_task", "resolution",
                "ALTER TABLE report_review_task ADD COLUMN resolution VARCHAR(512) NULL");
        ensureColumn("report_review_task", "note",
                "ALTER TABLE report_review_task ADD COLUMN note VARCHAR(512) NULL");
        ensureColumn("report_review_task", "resolve_idempotency_key",
                "ALTER TABLE report_review_task ADD COLUMN resolve_idempotency_key VARCHAR(64) NULL");
        Integer index = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.STATISTICS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'report_review_task' "
                        + "AND INDEX_NAME = 'uk_review_resolve_idem'",
                Integer.class);
        if (index == null || index == 0) {
            jdbc.execute("ALTER TABLE report_review_task "
                    + "ADD CONSTRAINT uk_review_resolve_idem UNIQUE (resolve_idempotency_key)");
        }
    }

    private void ensureColumn(String table, String column, String ddl) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                Integer.class, table, column);
        if (n == null || n == 0) {
            jdbc.execute(ddl);
        }
    }

    @AfterAll
    void cleanup() {
        jdbc.update("DELETE FROM report_critical_notification_outbox WHERE outbox_id LIKE 'stack-%'");
        jdbc.update("DELETE FROM report_critical_event WHERE event_id LIKE 'stack-%'");
        List<String> ids = jdbc.queryForList(
                "SELECT report_id FROM report_job WHERE account_id LIKE 'stack-%'", String.class);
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
    void createWritesOneJobRow() throws Exception {
        String account = account();
        JsonNode res = create(account, key("c"), "p-one", null, lab());
        assertEquals(200, res.path("code").asInt(), res.toString());
        String reportId = res.path("data").path("reportId").asText();
        assertFalse(reportId.isBlank());
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_job WHERE report_id = ? AND account_id = ?",
                Integer.class, reportId, account);
        assertEquals(1, n);
    }

    @Test
    void sameKeySameBodyReplaysOneRow() throws Exception {
        String account = account();
        String idem = key("same");
        byte[] file = lab();
        JsonNode a = create(account, idem, "p-replay", null, file);
        JsonNode b = create(account, idem, "p-replay", null, file);
        assertEquals(200, a.path("code").asInt(), a.toString());
        assertEquals(a.path("data").path("reportId").asText(), b.path("data").path("reportId").asText());
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_job WHERE account_id = ? AND idempotency_key = ?",
                Integer.class, account, idem);
        assertEquals(1, n);
    }

    @Test
    void sameKeyDifferentPatientConflicts() throws Exception {
        String account = account();
        String idem = key("diff");
        byte[] file = lab();
        assertEquals(200, create(account, idem, "p-a", null, file).path("code").asInt());
        JsonNode conflict = create(account, idem, "p-b", null, file);
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_job WHERE account_id = ?", Integer.class, account);
        assertEquals(1, n);
    }

    @Test
    void rejectsMissingAccount() throws Exception {
        JsonNode res = upload(null, key("na"), "p-no-acc", null, "sample.lab.txt", "text/plain", lab(), null);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void rejectsMissingIdempotencyHeader() throws Exception {
        String account = account();
        JsonNode res = upload(account, null, "p-no-key", null, "sample.lab.txt", "text/plain", lab(), null);
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, jobCount(account));
    }

    @Test
    void rejectsBlankIdempotencyKey() throws Exception {
        String account = account();
        JsonNode res = create(account, "   ", "p-blank", null, lab());
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, jobCount(account));
    }

    @Test
    void rejectsEmptyPatientId() throws Exception {
        String account = account();
        JsonNode res = create(account, key("ep"), "", null, lab());
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, jobCount(account));
    }

    @Test
    void rejectsEmptyFile() throws Exception {
        String account = account();
        JsonNode res = upload(account, key("ef"), "p-empty", null, "empty.lab.txt", "text/plain", new byte[0], null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertTrue(res.path("message").asText().contains("文件不能为空"));
        assertEquals(0, jobCount(account));
    }

    @Test
    void rejectsUnsupportedFileType() throws Exception {
        String account = account();
        JsonNode res = upload(account, key("uf"), "p-bin", null, "a.bin", "application/octet-stream", "abcd".getBytes(StandardCharsets.UTF_8), null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertTrue(res.path("message").asText().contains("不支持的文件类型"));
        assertEquals(0, jobCount(account));
    }

    @Test
    void rejectsUnsupportedReportType() throws Exception {
        String account = account();
        JsonNode res = upload(account, key("rt"), "p-type", null, "sample.lab.txt", "text/plain", lab(), "NOT_A_TYPE");
        assertEquals(ErrorCode.REPORT_TYPE_UNSUPPORTED.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, jobCount(account));
    }

    @Test
    void acceptsIdempotencyKeyOfLength1And64() throws Exception {
        String account = account();
        assertEquals(200, create(account, "k", "p-k1", null, lab()).path("code").asInt());
        String sixtyFour = "k" + "a".repeat(63);
        assertEquals(64, sixtyFour.length());
        assertEquals(200, create(account, sixtyFour, "p-k64", null, lab()).path("code").asInt());
    }

    @Test
    void rejectsIdempotencyKeyOfLength65() throws Exception {
        String account = account();
        String sixtyFive = "b".repeat(65);
        JsonNode res = create(account, sixtyFive, "p-k65", null, lab());
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
        assertEquals(0, jobCount(account));
    }

    @Test
    void acceptsExpectedNameOfLength128() throws Exception {
        String account = account();
        JsonNode res = create(account, key("n128"), "p-n128", "测".repeat(128), lab());
        assertEquals(200, res.path("code").asInt(), res.toString());
    }

    @Test
    void rejectsExpectedNameOfLength129() throws Exception {
        String account = account();
        JsonNode res = create(account, key("n129"), "p-n129", "测".repeat(129), lab());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertTrue(res.path("message").asText().contains("过长"));
        assertEquals(0, jobCount(account));
    }

    @Test
    void fileAtConfiguredLimitIsNotRejectedForSize() throws Exception {
        String account = account();
        byte[] base = ReportTestSupport.golden("lab-panel-basic.lab.txt").getBytes(StandardCharsets.UTF_8);
        assertTrue(base.length < FILE_LIMIT);
        byte[] bytes = Arrays.copyOf(base, FILE_LIMIT);
        Arrays.fill(bytes, base.length, FILE_LIMIT, (byte) '\n');
        JsonNode res = upload(account, key("lim"), "p-lim", "张三", "limit.lab.txt", "text/plain", bytes, null);
        assertEquals(200, res.path("code").asInt(), res.toString());
        assertEquals(1, jobCount(account));
    }

    @Test
    void fileOneByteOverLimitIsRejected() throws Exception {
        String account = account();
        byte[] bytes = new byte[FILE_LIMIT + 1];
        Arrays.fill(bytes, (byte) 'A');
        JsonNode res = upload(account, key("over"), "p-over", null, "over.lab.txt", "text/plain", bytes, null);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
        assertTrue(res.path("message").asText().contains("超过大小上限"));
        assertEquals(0, jobCount(account));
    }

    @Test
    void ownerCanReadDetailAndOtherAccountCannot() throws Exception {
        String account = account();
        JsonNode created = upload(account, key("own"), "demo-adult-own", "张三", "matched.lab.txt", "text/plain",
                ReportTestSupport.golden("rules-matched-normal.lab.txt").getBytes(StandardCharsets.UTF_8), null);
        assertEquals(200, created.path("code").asInt(), created.toString());
        String reportId = created.path("data").path("reportId").asText();
        JsonNode detail = http.get("/api/report/reports/" + reportId, account);
        assertEquals(200, detail.path("code").asInt(), detail.toString());
        assertTrue(detail.path("data").path("indicators").size() > 0);
        JsonNode other = http.get("/api/report/reports/" + reportId, account());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), other.path("code").asInt(), other.toString());
    }

    @Test
    void missingReportIsRejected() throws Exception {
        JsonNode res = http.get("/api/report/reports/rpt-missing-stack", account());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reparseIncreasesVersion() throws Exception {
        String account = account();
        JsonNode created = create(account, key("rp"), "p-rp", null, lab());
        assertEquals(200, created.path("code").asInt(), created.toString());
        int first = created.path("data").path("parseVersion").asInt();
        String reportId = created.path("data").path("reportId").asText();
        JsonNode again = http.post("/api/report/reports/" + reportId + "/reparse", account, null, key("rp2"), null);
        assertEquals(200, again.path("code").asInt(), again.toString());
        assertTrue(again.path("data").path("parseVersion").asInt() > first);
    }

    @Test
    void interpretationIsStored() throws Exception {
        String account = account();
        JsonNode created = create(account, key("it"), "p-it", "张三", lab());
        assertEquals(200, created.path("code").asInt(), created.toString());
        String reportId = created.path("data").path("reportId").asText();
        JsonNode interpreted = http.post("/api/report/reports/" + reportId + "/interpretation", account, null, key("itp"), null);
        assertEquals(200, interpreted.path("code").asInt(), interpreted.toString());
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_interpretation WHERE report_id = ?", Integer.class, reportId);
        assertEquals(1, n);
    }

    @Test
    void rejectsEmptyQuestion() throws Exception {
        String account = account();
        JsonNode created = create(account, key("q"), "p-q", null, lab());
        String reportId = created.path("data").path("reportId").asText();
        JsonNode res = http.post("/api/report/reports/" + reportId + "/questions", account, null, key("q2"),
                "{\"question\":\"\"}");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), res.path("code").asInt(), res.toString());
    }

    @Test
    void reviewRequiresTokenAndKnownReportAndPriority() throws Exception {
        JsonNode noToken = review(null, key("rv"), "rpt-x", "原因", "HIGH");
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), noToken.path("code").asInt(), noToken.toString());
        JsonNode missing = review(internalToken, key("rv"), "rpt-missing-stack", "原因", "HIGH");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), missing.path("code").asInt(), missing.toString());
        String reportId = reportId();
        JsonNode bad = review(internalToken, key("rv"), reportId, "原因", "SUPER");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), bad.path("code").asInt(), bad.toString());
    }

    @Test
    void reviewPrioritiesPersist() throws Exception {
        String reportId = reportId();
        for (String priority : List.of("NORMAL", "HIGH", "URGENT")) {
            JsonNode res = review(internalToken, key("pr"), reportId, "原因" + priority, priority);
            assertEquals(200, res.path("code").asInt(), res.toString());
            assertEquals("OPEN", res.path("data").path("status").asText());
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM report_review_task WHERE review_task_id = ? AND priority = ?",
                    Integer.class, res.path("data").path("reviewTaskId").asText(), priority);
            assertEquals(1, n);
        }
    }

    @Test
    void reviewReasonLength512PassesAnd513Fails() throws Exception {
        String reportId = reportId();
        JsonNode ok = review(internalToken, key("r512"), reportId, "测".repeat(512), "NORMAL");
        assertEquals(200, ok.path("code").asInt(), ok.toString());
        JsonNode tooLong = review(internalToken, key("r513"), reportId, "测".repeat(513), "NORMAL");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), tooLong.path("code").asInt(), tooLong.toString());
    }

    @Test
    void reviewSameKeyReplaysAndConflicts() throws Exception {
        String reportId = reportId();
        String idem = key("rv-same");
        JsonNode a = review(internalToken, idem, reportId, "同一原因", "NORMAL");
        JsonNode b = review(internalToken, idem, reportId, "同一原因", "NORMAL");
        assertEquals(200, a.path("code").asInt(), a.toString());
        assertEquals(a.path("data").path("reviewTaskId").asText(), b.path("data").path("reviewTaskId").asText());
        JsonNode conflict = review(internalToken, idem, reportId, "另一原因", "NORMAL");
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
    }

    @Test
    void resolveStoresAndReplays() throws Exception {
        String reportId = reportId();
        JsonNode created = review(internalToken, key("rs"), reportId, "要结案", "HIGH");
        assertEquals(200, created.path("code").asInt(), created.toString());
        String taskId = created.path("data").path("reviewTaskId").asText();
        JsonNode empty = resolve(taskId, key("rs-empty"), "", "说明");
        assertEquals(ErrorCode.PARAM_MISSING.getCode(), empty.path("code").asInt(), empty.toString());
        String idem = key("rs-ok");
        JsonNode done = resolve(taskId, idem, "同意", "说明");
        assertEquals(200, done.path("code").asInt(), done.toString());
        assertEquals("RESOLVED", done.path("data").path("status").asText());
        String stored = jdbc.queryForObject(
                "SELECT status FROM report_review_task WHERE review_task_id = ?", String.class, taskId);
        assertEquals("RESOLVED", stored);
        JsonNode replay = resolve(taskId, idem, "同意", "说明");
        assertEquals(200, replay.path("code").asInt(), replay.toString());
        JsonNode conflict = resolve(taskId, idem, "不同意", "说明");
        assertEquals(ErrorCode.IDEMPOTENCY_CONFLICT.getCode(), conflict.path("code").asInt(), conflict.toString());
    }

    @Test
    void dispatchClampWhenNoForeignDueRows() throws Exception {
        Integer foreign = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_critical_notification_outbox "
                        + "WHERE notification_status IN ('PENDING','RETRYING','FAILED','SENDING') "
                        + "AND outbox_id NOT LIKE 'stack-%'",
                Integer.class);
        assertEquals(0, foreign, "库里已有别人的到期通知，本脚本不派发");
        jdbc.update("DELETE FROM report_critical_notification_outbox WHERE outbox_id LIKE 'stack-%'");
        jdbc.update("DELETE FROM report_critical_event WHERE event_id LIKE 'stack-%'");
        for (int i = 0; i < 8; i++) {
            jdbc.update("INSERT INTO report_critical_event "
                    + "(event_id, report_id, parse_version, canonical_code, critical_level, event_status, "
                    + "detection_time, idempotency_key) "
                    + "VALUES (?, 'stack-rpt', 1, 'K', 'HIGH', 'OPEN', CURRENT_TIMESTAMP(3), ?)",
                    "stack-ev-" + i, "stack-ev-idem-" + i + "-" + System.nanoTime());
            jdbc.update("INSERT INTO report_critical_notification_outbox "
                    + "(outbox_id, event_id, notification_status, delivery_channel, idempotency_key, "
                    + "attempt_count, escalation_policy_version, created_at, updated_at) "
                    + "VALUES (?, ?, 'PENDING', 'FAKE', ?, 0, 'v1', "
                    + "DATE_SUB(CURRENT_TIMESTAMP(3), INTERVAL ? SECOND), CURRENT_TIMESTAMP(3))",
                    "stack-ob-" + i, "stack-ev-" + i, "stack-idem-" + i + "-" + System.nanoTime(), 8 - i);
        }
        JsonNode denied = dispatch(null, 0);
        assertEquals(ErrorCode.LOGIN_REQUIRED.getCode(), denied.path("code").asInt(), denied.toString());
        JsonNode one = dispatch(internalToken, 0);
        assertEquals(200, one.path("code").asInt(), one.toString());
        assertEquals(1, one.path("data").path("items").size(), one.toString());
        JsonNode six = dispatch(internalToken, 7);
        assertEquals(200, six.path("code").asInt(), six.toString());
        assertEquals(6, six.path("data").path("items").size(), six.toString());
    }

    private JsonNode create(String account, String idem, String patientId, String name, byte[] file) throws Exception {
        return upload(account, idem, patientId, name, "sample.lab.txt", "text/plain", file, null);
    }

    private JsonNode upload(String account, String idem, String patientId, String name, String fileName,
            String contentType, byte[] file, String reportType) throws Exception {
        return http.upload("/api/report/reports", account, idem,
                StackHttp.fields(patientId, name, reportType), fileName, contentType, file);
    }

    private JsonNode review(String token, String idem, String reportId, String reason, String priority)
            throws Exception {
        ObjectNode body = ReportTestSupport.JSON.createObjectNode();
        body.put("reportId", reportId);
        body.put("reason", reason);
        body.put("priority", priority);
        return http.post("/internal/report/reviews", null, token, idem, ReportTestSupport.JSON.writeValueAsString(body));
    }

    private JsonNode resolve(String taskId, String idem, String resolution, String note) throws Exception {
        ObjectNode body = ReportTestSupport.JSON.createObjectNode();
        body.put("resolution", resolution);
        body.put("note", note);
        return http.post("/internal/report/reviews/" + taskId + "/resolve", null, internalToken, idem,
                ReportTestSupport.JSON.writeValueAsString(body));
    }

    private JsonNode dispatch(String token, int limit) throws Exception {
        return http.post("/internal/report/critical/notifications/dispatch-due", null, token, null,
                "{\"limit\":" + limit + "}");
    }

    private String reportId() throws Exception {
        JsonNode created = create(account(), key("seed"), "p-seed", null, lab());
        assertEquals(200, created.path("code").asInt(), created.toString());
        return created.path("data").path("reportId").asText();
    }

    private int jobCount(String account) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_job WHERE account_id = ?", Integer.class, account);
        return n == null ? 0 : n;
    }

    private static String account() {
        return ReportTestSupport.uniq("stack");
    }

    private static String key(String prefix) {
        return ReportTestSupport.uniq(prefix);
    }

    private static byte[] lab() throws Exception {
        return ReportTestSupport.golden("lab-panel-basic.lab.txt").getBytes(StandardCharsets.UTF_8);
    }
}
