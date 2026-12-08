package com.moonligh.report;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.critical.CriticalDetection;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.infrastructure.critical.HttpCriticalNotificationSender;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.service.CriticalNotificationService;

/** CC-2：Http sender + WireMock，dispatch 一次 200→ACCEPTED；连续 5xx 至 maxNotifyAttempts→ESCALATED。 */
@SpringBootTest
@ActiveProfiles("test")
class CriticalChannelHttpIT {

    @Autowired
    private CriticalNotificationManager manager;

    @Autowired
    private CriticalNotificationService service;

    @Autowired
    private CriticalEventStore store;

    @Autowired
    private ReportProperties properties;

    private WireMockServer server;
    private HttpCriticalNotificationSender httpSender;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        ReportProperties senderProps = new ReportProperties();
        senderProps.getCritical().setSenderAdapter("http");
        senderProps.getCritical().getHttp().setBaseUrl("http://127.0.0.1:" + server.port());
        senderProps.getCritical().getHttp().setConnectTimeoutMs(2_000);
        senderProps.getCritical().getHttp().setReadTimeoutMs(1_000);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        httpSender = new HttpCriticalNotificationSender(client, senderProps);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void http200DispatchAcceptsOutbox() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));
        String outboxId = registerDeliverable();
        String idempotencyKey = store.findOutboxById(outboxId).orElseThrow().idempotencyKey();

        CriticalNotificationOutboxRow row =
                service.dispatch(outboxId, Instant.now().truncatedTo(ChronoUnit.MILLIS), httpSender);

        assertEquals(NotificationStatus.ACCEPTED.name(), row.notificationStatus());
        assertEquals(1, row.attemptCount());
        assertNull(row.lastErrorCode());
        assertEquals(NotificationStatus.ACCEPTED.name(),
                store.findOutboxById(outboxId).orElseThrow().notificationStatus());
        server.verify(postRequestedFor(urlEqualTo("/"))
                .withHeader("Idempotency-Key", equalTo(idempotencyKey)));
    }

    @Test
    void repeatedHttp5xxUntilMaxAttemptsEscalates() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(500)));
        String outboxId = registerDeliverable();
        int maxAttempts = properties.getCritical().getMaxNotifyAttempts();
        Instant t = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        CriticalNotificationOutboxRow row = null;
        for (int i = 0; i < maxAttempts; i++) {
            row = service.dispatch(outboxId, t, httpSender);
            if (row.nextRetryAt() != null) {
                t = row.nextRetryAt();
            }
        }
        assertEquals(NotificationStatus.ESCALATED.name(), row.notificationStatus());
        assertEquals(maxAttempts, row.attemptCount());
        assertEquals("HTTP_500", row.lastErrorCode());
        assertEquals(NotificationStatus.ESCALATED.name(),
                store.findOutboxById(outboxId).orElseThrow().notificationStatus());
        server.verify(maxAttempts, postRequestedFor(urlEqualTo("/")));
    }

    private String registerDeliverable() {
        String reportId = "rpt_" + UUID.randomUUID().toString().replace("-", "");
        return manager.register(
                new CriticalDetection(reportId, 1, "K", "HIGH", "6.8", Instant.now().truncatedTo(ChronoUnit.MILLIS)),
                true).outbox().outboxId();
    }
}
