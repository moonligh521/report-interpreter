package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.consult.framework.ErrorCode;

/**
 * 真实 HTTP。不允许降级时，没有依据的解读要被拒绝。库仍是挂号测试机。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"registration", "strict"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "REPORT_STACK", matches = "1")
class RegistrationStackStrictIT {

    @LocalServerPort
    private int port;

    private StackHttp http;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeAll
    void schema() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema-mysql.sql"));
        }
        http = new StackHttp(port);
    }

    @AfterAll
    void cleanup() {
        List<String> ids = jdbc.queryForList(
                "SELECT report_id FROM report_job WHERE account_id LIKE 'strict-%'", String.class);
        for (String id : ids) {
            jdbc.update("DELETE FROM report_event WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_archive_outbox WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_indicator WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_rule_execution WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_rule_summary WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_parse_manifest WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_parse_result WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_critical_notification_outbox WHERE event_id IN "
                    + "(SELECT event_id FROM report_critical_event WHERE report_id = ?)", id);
            jdbc.update("DELETE FROM report_critical_event WHERE report_id = ?", id);
            jdbc.update("DELETE FROM report_job WHERE report_id = ?", id);
        }
    }

    @Test
    void emptyRecallIsRejectedWhenDegradeIsOff() throws Exception {
        String account = ReportTestSupport.uniq("strict");
        JsonNode created = http.upload("/api/report/reports", account, ReportTestSupport.uniq("c"),
                StackHttp.fields("demo-adult-strict", "张三", null), "sample.lab.txt", "text/plain",
                ReportTestSupport.golden("rag-alt-high.lab.txt").getBytes(StandardCharsets.UTF_8));
        assertEquals(200, created.path("code").asInt(), created.toString());
        String reportId = created.path("data").path("reportId").asText();
        JsonNode interpreted = http.post("/api/report/reports/" + reportId + "/interpretation",
                account, null, ReportTestSupport.uniq("it"), null);
        assertEquals(ErrorCode.REPORT_KB_UNAVAILABLE.getCode(), interpreted.path("code").asInt(), interpreted.toString());
    }
}
