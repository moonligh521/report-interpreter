package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.NotificationStatus;

/**
 * SG-3：样本清单三条核心夹具。shadow 保持默认关闭，只证夹具路径，不证 Http 闸。
 * 路径相对于 {@code report-interpreter-service/src/test/resources/golden/}。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShadowGateSampleIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CriticalEventStore criticalStore;

    @Test
    void criticalPotassiumFixtureLeavesCriticalEventAndOutbox() throws Exception {
        String account = ReportTestSupport.uniq("acc-sg3-k");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);

        var event = criticalStore.listEventsByReport(reportId).getFirst();
        assertEquals("K", event.canonicalCode());
        assertEquals(NotificationStatus.PENDING.name(),
                criticalStore.findOutboxByEvent(event.eventId()).orElseThrow().notificationStatus());
    }

    @Test
    void archiveMatchedFixtureEnqueuesPendingOrFakeSuccess() throws Exception {
        String account = ReportTestSupport.uniq("acc-sg3-alt");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        assertEquals(200, InterpretationTestSupport.trigger(mvc, account, reportId).path("code").asInt());

        String status = jdbc.queryForObject(
                "SELECT status FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        assertTrue("PENDING".equals(status) || "SUCCESS".equals(status), status);
        assertEquals("MATCHED", ReportTestSupport.JSON.readTree(jdbc.queryForObject(
                "SELECT payload_json FROM report_archive_outbox WHERE report_id = ?", String.class, reportId))
                .path("identityStatus").asText());
    }

    @Test
    void nonCriticalPanelCompletesWithoutCriticalPath() throws Exception {
        String account = ReportTestSupport.uniq("acc-sg3-basic");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "lab-panel-basic.lab.txt");
        JsonNode triggered = InterpretationTestSupport.trigger(mvc, account, reportId);

        assertEquals(200, triggered.path("code").asInt(), triggered.toString());
        assertFalse(InterpretationTestSupport.claimTypes(triggered).contains("CRITICAL_ALERT"));
        JsonNode life = DeliveryTestSupport.events(mvc, account, reportId).path("data").path("lifecycle");
        assertEquals("COMPLETED", life.path("interpretationStatus").asText());
        assertEquals("NONE", life.path("criticalReadStatus").asText());
        assertTrue(criticalStore.listEventsByReport(reportId).isEmpty());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM report_critical_event WHERE report_id = ?", Integer.class, reportId));
    }
}
