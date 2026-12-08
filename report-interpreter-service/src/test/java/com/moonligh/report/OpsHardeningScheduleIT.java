package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.infrastructure.ops.ArchiveOutboxScheduler;
import com.moonligh.report.infrastructure.ops.CriticalOutboxScheduler;

/** OH-1 / OH-2：启用两路调度后，直接轮询可派发 PENDING Outbox。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpsHardeningScheduleIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CriticalEventStore criticalStore;

    @Autowired
    private CriticalOutboxScheduler criticalScheduler;

    @Autowired
    private ArchiveOutboxScheduler archiveScheduler;

    @DynamicPropertySource
    static void enableDispatchers(DynamicPropertyRegistry registry) {
        registry.add("report.ops.critical-dispatch.enabled", () -> true);
        registry.add("report.ops.archive-dispatch.enabled", () -> true);
        registry.add("report.ops.critical-dispatch.fixed-delay-ms", () -> 100L);
        registry.add("report.ops.archive-dispatch.fixed-delay-ms", () -> 100L);
    }

    @Test
    void criticalPollMovesPendingOutboxToAccepted() throws Exception {
        String account = ReportTestSupport.uniq("acc-oh1");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);

        var event = criticalStore.listEventsByReport(reportId).getFirst();
        String outboxId = criticalStore.findOutboxByEvent(event.eventId()).orElseThrow().outboxId();
        assertEquals(NotificationStatus.PENDING.name(),
                criticalStore.findOutboxById(outboxId).orElseThrow().notificationStatus());

        String status = NotificationStatus.PENDING.name();
        for (int attempt = 0;
                attempt < 10 && !NotificationStatus.ACCEPTED.name().equals(status);
                attempt++) {
            criticalScheduler.pollCritical();
            status = criticalStore.findOutboxById(outboxId).orElseThrow().notificationStatus();
        }

        assertEquals(NotificationStatus.ACCEPTED.name(), status);
    }

    @Test
    void archivePollMovesPendingOutboxToSuccess() throws Exception {
        String account = ReportTestSupport.uniq("acc-oh2");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        assertEquals(200, InterpretationTestSupport.trigger(mvc, account, reportId).path("code").asInt());

        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        assertEquals("PENDING", archiveStatus(outboxId));

        String status = "PENDING";
        for (int attempt = 0; attempt < 10 && !"SUCCESS".equals(status); attempt++) {
            archiveScheduler.pollArchive();
            status = archiveStatus(outboxId);
        }

        assertEquals("SUCCESS", status);
    }

    private String archiveStatus(String outboxId) {
        return jdbc.queryForObject(
                "SELECT status FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId);
    }
}
