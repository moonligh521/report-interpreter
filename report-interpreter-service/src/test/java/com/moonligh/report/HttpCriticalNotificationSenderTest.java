package com.moonligh.report;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.moonligh.report.config.CriticalNotificationConfig;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.critical.CriticalNotificationMessage;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.domain.critical.DeliveryResult;
import com.moonligh.report.infrastructure.critical.FakeCriticalNotificationSender;
import com.moonligh.report.infrastructure.critical.HttpCriticalNotificationSender;

/** CC-2 单元层：Http 危急通知 Sender 2xx / 5xx / Idempotency-Key。 */
class HttpCriticalNotificationSenderTest {

    private WireMockServer server;
    private ReportProperties props;
    private HttpCriticalNotificationSender sender;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        props = new ReportProperties();
        props.getCritical().setSenderAdapter("http");
        props.getCritical().getHttp().setBaseUrl("http://127.0.0.1:" + server.port());
        props.getCritical().getHttp().setConnectTimeoutMs(2_000);
        props.getCritical().getHttp().setReadTimeoutMs(1_000);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        sender = new HttpCriticalNotificationSender(client, props);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void http2xxReturnsOkAndSendsIdempotencyKey() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));
        DeliveryResult result = sender.send(sampleMessage());
        assertTrue(result.accepted());
        assertNull(result.errorCode());
        server.verify(postRequestedFor(urlEqualTo("/"))
                .withHeader("Idempotency-Key", equalTo("idem-k1"))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(containing("\"outboxId\":\"ob-1\""))
                .withRequestBody(containing("\"idempotencyKey\":\"idem-k1\"")));
    }

    @Test
    void http500ReturnsFailedWithHttpCode() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(500)));
        DeliveryResult result = sender.send(sampleMessage());
        assertFalse(result.accepted());
        assertEquals("HTTP_500", result.errorCode());
    }

    @Test
    void timeoutReturnsHttpTimeout() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse()
                .withStatus(200)
                .withFixedDelay(2_500)));
        DeliveryResult result = sender.send(sampleMessage());
        assertFalse(result.accepted());
        assertEquals("HTTP_TIMEOUT", result.errorCode());
    }

    @Test
    void fakeAlwaysReturnsOk() {
        DeliveryResult result = new FakeCriticalNotificationSender().send(sampleMessage());
        assertTrue(result.accepted());
        assertNull(result.errorCode());
    }

    @Test
    void httpAdapterWithoutBaseUrlFailsAtAssembly() {
        ReportProperties blank = new ReportProperties();
        blank.getCritical().setSenderAdapter("http");
        CriticalNotificationConfig config = new CriticalNotificationConfig();
        FakeCriticalNotificationSender fake = config.fakeCriticalNotificationSender();
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        HttpCriticalNotificationSender http = new HttpCriticalNotificationSender(client, blank);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.criticalNotificationSender(blank, fake, http));
        assertTrue(ex.getMessage().contains("base-url"));
    }

    @Test
    void emptyPathPreservesQueryOnNotifyUri() {
        props.getCritical().getHttp().setBaseUrl("http://127.0.0.1:" + server.port() + "?token=abc");
        sender = new HttpCriticalNotificationSender(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(), props);
        server.stubFor(post(urlEqualTo("/?token=abc")).willReturn(aResponse().withStatus(200)));
        DeliveryResult result = sender.send(sampleMessage());
        assertTrue(result.accepted());
        server.verify(postRequestedFor(urlEqualTo("/?token=abc")));
    }

    @Test
    void emptyPathPreservesPercentEncodedAmpersandInQuery() {
        props.getCritical().getHttp().setBaseUrl("http://127.0.0.1:" + server.port() + "?token=a%26b");
        sender = new HttpCriticalNotificationSender(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(), props);
        server.stubFor(post(urlEqualTo("/?token=a%26b")).willReturn(aResponse().withStatus(200)));
        DeliveryResult result = sender.send(sampleMessage());
        assertTrue(result.accepted());
        server.verify(postRequestedFor(urlEqualTo("/?token=a%26b")));
    }

    @Test
    void defaultAdapterSelectsFake() {
        ReportProperties defaults = new ReportProperties();
        CriticalNotificationConfig config = new CriticalNotificationConfig();
        FakeCriticalNotificationSender fake = config.fakeCriticalNotificationSender();
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        HttpCriticalNotificationSender http = new HttpCriticalNotificationSender(client, defaults);
        CriticalNotificationSender selected = config.criticalNotificationSender(defaults, fake, http);
        assertTrue(selected instanceof FakeCriticalNotificationSender);
        assertEquals("fake", defaults.getCritical().getSenderAdapter());
        assertEquals("ep-1", defaults.getCritical().getEscalationPolicyVersion());
        assertEquals(5, defaults.getCritical().getMaxNotifyAttempts());
    }

    private static CriticalNotificationMessage sampleMessage() {
        return new CriticalNotificationMessage(
                "ob-1", "ev-1", "rpt-1", "K", "CRITICAL", "IN_APP", "idem-k1");
    }
}
