package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.critical.CriticalDetection;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.domain.critical.DeliveryResult;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.service.CriticalNotificationService;
import com.moonligh.consult.framework.Ids;

/** CC-3：register 钉死 escalationPolicyVersion；改配置 / 第二 Manager 不改写旧行；新登记用新 version。 */
@SpringBootTest
@ActiveProfiles("test")
class CriticalPolicyPinTest {

    private static final CriticalNotificationSender DOWN = m -> DeliveryResult.failed("CHANNEL_DOWN");
    private static final CriticalNotificationSender OK = m -> DeliveryResult.ok();

    @Autowired
    private CriticalNotificationManager springManager;

    @Autowired
    private CriticalNotificationService service;

    @Autowired
    private CriticalEventStore store;

    @Autowired
    private ReportProperties properties;

    @Test
    void mutatingConfigAndSecondManagerDoNotRewritePinnedPolicy() {
        String originalVersion = properties.getCritical().getEscalationPolicyVersion();
        assertEquals("ep-1", originalVersion);
        try {
            String oldOutboxId = registerWith(springManager);
            assertEquals("ep-1", store.findOutboxById(oldOutboxId).orElseThrow().escalationPolicyVersion());

            properties.getCritical().setEscalationPolicyVersion("ep-2");
            Instant t0 = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            CriticalNotificationOutboxRow retrying = service.dispatch(oldOutboxId, t0, DOWN);
            assertEquals("ep-1", retrying.escalationPolicyVersion());
            assertEquals("ep-1", store.findOutboxById(oldOutboxId).orElseThrow().escalationPolicyVersion());

            String stillSpringNew = registerWith(springManager);
            assertEquals("ep-1", store.findOutboxById(stillSpringNew).orElseThrow().escalationPolicyVersion());

            CriticalNotificationManager ep2Manager = new CriticalNotificationManager(
                    store, properties.getCritical().getMaxNotifyAttempts(), "ep-2");
            CriticalNotificationOutboxRow accepted = ep2Manager.dispatch(
                    oldOutboxId, retrying.nextRetryAt(), OK, Duration.ofMillis(DispatchBatch.READ_TIMEOUT_MS));
            assertEquals(NotificationStatus.ACCEPTED.name(), accepted.notificationStatus());
            assertEquals("ep-1", accepted.escalationPolicyVersion());
            assertEquals("ep-1", store.findOutboxById(oldOutboxId).orElseThrow().escalationPolicyVersion());

            String newOutboxId = registerWith(ep2Manager);
            assertNotEquals(oldOutboxId, newOutboxId);
            assertEquals("ep-2", store.findOutboxById(newOutboxId).orElseThrow().escalationPolicyVersion());
            assertEquals("ep-1", store.findOutboxById(oldOutboxId).orElseThrow().escalationPolicyVersion());
        } finally {
            properties.getCritical().setEscalationPolicyVersion(originalVersion);
        }
    }

    private static String registerWith(CriticalNotificationManager notifications) {
        String reportId = "rpt_" + Ids.newCompact();
        return notifications.register(
                new CriticalDetection(reportId, 1, "K", "HIGH", "6.8", Instant.now().truncatedTo(ChronoUnit.MILLIS)),
                true).outbox().outboxId();
    }
}
