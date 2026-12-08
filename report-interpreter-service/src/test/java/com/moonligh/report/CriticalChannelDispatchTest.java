package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.consult.security.AuthTokens;
import com.moonligh.report.domain.critical.CriticalDetection;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.domain.critical.DeliveryResult;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.service.CriticalNotificationService;

/** CC-1 / CC-4：internal dispatch-due（Fake 默认）与 compensate。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CriticalChannelDispatchTest {

    private static final CriticalNotificationSender DOWN = m -> DeliveryResult.failed("CHANNEL_DOWN");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CriticalEventStore criticalStore;

    @Autowired
    private CriticalNotificationService criticalService;

    @Autowired
    private CriticalNotificationManager manager;

    @Test
    void dispatchDueMovesPendingToAcceptedWithFake() throws Exception {
        String account = ReportTestSupport.uniq("acc-cc1");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rules-critical-k.lab.txt");
        InterpretationTestSupport.trigger(mvc, account, reportId);

        var event = criticalStore.listEventsByReport(reportId).get(0);
        String outboxId = criticalStore.findOutboxByEvent(event.eventId()).orElseThrow().outboxId();
        assertEquals(NotificationStatus.PENDING.name(),
                criticalStore.findOutboxById(outboxId).orElseThrow().notificationStatus());

        JsonNode res = postInternal("/internal/report/critical/notifications/dispatch-due", "{\"limit\":50}");
        assertEquals(200, res.path("code").asInt(), res.toString());
        JsonNode hit = findItem(res.path("data").path("items"), outboxId);
        assertEquals(NotificationStatus.ACCEPTED.name(), hit.path("notificationStatus").asText());
        assertEquals(event.eventId(), hit.path("eventId").asText());
        assertEquals("IN_APP", hit.path("deliveryChannel").asText());
        assertEquals("ep-1", hit.path("escalationPolicyVersion").asText());
        assertEquals(1, hit.path("attemptCount").asInt());
        assertEquals(NotificationStatus.ACCEPTED.name(),
                criticalStore.findOutboxById(outboxId).orElseThrow().notificationStatus());
    }

    @Test
    void compensateEscalatedFailedAndAccepted() throws Exception {
        String escalatedId = escalateToHuman();
        JsonNode pulled = postInternal(
                "/internal/report/critical/notifications/" + escalatedId + "/compensate", "{\"force\":false}");
        assertEquals(200, pulled.path("code").asInt(), pulled.toString());
        assertEquals(NotificationStatus.PENDING.name(), pulled.path("data").path("notificationStatus").asText());
        assertEquals(0, pulled.path("data").path("attemptCount").asInt());
        assertEquals(NotificationStatus.PENDING.name(),
                criticalStore.findOutboxById(escalatedId).orElseThrow().notificationStatus());

        String failedId = failedOutbox();
        JsonNode deniedFailed = postInternal(
                "/internal/report/critical/notifications/" + failedId + "/compensate", "{\"force\":false}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), deniedFailed.path("code").asInt(), deniedFailed.toString());
        assertEquals(NotificationStatus.FAILED.name(),
                criticalStore.findOutboxById(failedId).orElseThrow().notificationStatus());

        String acceptedId = acceptedOutbox();
        JsonNode deniedAccepted = postInternal(
                "/internal/report/critical/notifications/" + acceptedId + "/compensate", "{\"force\":false}");
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), deniedAccepted.path("code").asInt(), deniedAccepted.toString());
        assertEquals(NotificationStatus.ACCEPTED.name(),
                criticalStore.findOutboxById(acceptedId).orElseThrow().notificationStatus());
    }

    private String escalateToHuman() {
        String outboxId = registerDeliverable();
        Instant t = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        CriticalNotificationOutboxRow row = null;
        for (int i = 0; i < 5; i++) {
            row = criticalService.dispatch(outboxId, t, DOWN);
            if (row.nextRetryAt() != null) {
                t = row.nextRetryAt();
            }
        }
        assertEquals(NotificationStatus.ESCALATED.name(), row.notificationStatus());
        return outboxId;
    }

    private String failedOutbox() {
        String outboxId = registerDeliverable();
        CriticalNotificationOutboxRow retrying =
                criticalService.dispatch(outboxId, Instant.now().truncatedTo(ChronoUnit.MILLIS), DOWN);
        criticalStore.updateOutbox(new CriticalNotificationOutboxRow(
                retrying.outboxId(), retrying.eventId(), NotificationStatus.FAILED.name(),
                retrying.deliveryChannel(), retrying.idempotencyKey(), retrying.attemptCount(),
                retrying.nextRetryAt(), retrying.lastErrorCode(), retrying.deliveredAt(),
                retrying.acknowledgedAt(), retrying.escalationPolicyVersion()));
        assertEquals(NotificationStatus.FAILED.name(),
                criticalStore.findOutboxById(outboxId).orElseThrow().notificationStatus());
        return outboxId;
    }

    private String acceptedOutbox() {
        String outboxId = registerDeliverable();
        assertEquals(NotificationStatus.ACCEPTED.name(), criticalService
                .dispatch(outboxId, Instant.now().truncatedTo(ChronoUnit.MILLIS), m -> DeliveryResult.ok())
                .notificationStatus());
        return outboxId;
    }

    private String registerDeliverable() {
        String reportId = "rpt_" + UUID.randomUUID().toString().replace("-", "");
        return manager.register(
                new CriticalDetection(reportId, 1, "K", "HIGH", "6.8", Instant.now().truncatedTo(ChronoUnit.MILLIS)),
                true).outbox().outboxId();
    }

    private JsonNode postInternal(String path, String body) throws Exception {
        return ReportTestSupport.JSON.readTree(mvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthTokens.INTERNAL_HEADER, DeliveryTestSupport.INTERNAL_TOKEN)
                        .content(body))
                .andReturn().getResponse().getContentAsString());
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
