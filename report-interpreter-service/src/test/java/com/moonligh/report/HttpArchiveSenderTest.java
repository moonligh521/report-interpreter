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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.moonligh.report.api.msg.ArchiveOutboxMessageV2;
import com.moonligh.report.api.res.IndicatorDto;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.archive.ArchiveDeliveryResult;
import com.moonligh.report.domain.archive.ArchiveOutboxManager;
import com.moonligh.report.infrastructure.archive.HttpArchiveSender;

/** AH-2 单元层：Http 档案 Sender 2xx / 5xx / Idempotency-Key=eventId / raw query。 */
class HttpArchiveSenderTest {

    private WireMockServer server;
    private ReportProperties props;
    private HttpArchiveSender sender;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        props = new ReportProperties();
        props.getArchive().setSenderAdapter("http");
        props.getArchive().getHttp().setBaseUrl("http://127.0.0.1:" + server.port());
        props.getArchive().getHttp().setConnectTimeoutMs(2_000);
        props.getArchive().getHttp().setReadTimeoutMs(1_000);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        sender = new HttpArchiveSender(client, props);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void http2xxReturnsOkAndSendsEventIdAsIdempotencyKey() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));
        ArchiveDeliveryResult result = sender.send(sampleMessage());
        assertTrue(result.accepted());
        assertNull(result.errorCode());
        server.verify(postRequestedFor(urlEqualTo("/"))
                .withHeader("Idempotency-Key", equalTo("ev-1"))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(containing("\"eventId\":\"ev-1\""))
                .withRequestBody(containing("\"reportId\":\"rpt-1\"")));
    }

    @Test
    void http2xxSerializesIndicatorInstantWithoutMap() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));
        ArchiveOutboxMessageV2 message = new ArchiveOutboxMessageV2(
                "ev-1", ArchiveOutboxManager.SCHEMA_VERSION, "rpt-1", "p-1", 1, "itp-1",
                List.of(new IndicatorDto(
                        "ind-1", "K", "4.1", "mmol/L", "K", "SERUM",
                        new BigDecimal("4.1"), "mmol/L", "OK",
                        null, null, null, null, null,
                        Instant.parse("2026-12-08T11:00:00Z"))),
                "MATCHED", "LAB_PANEL", List.of(), null);
        ArchiveDeliveryResult result = sender.send(message);
        assertTrue(result.accepted());
        server.verify(postRequestedFor(urlEqualTo("/"))
                .withRequestBody(containing("\"indicatorId\":\"ind-1\""))
                .withRequestBody(containing("2026-12-08T11:00:00Z")));
    }

    @Test
    void http500ReturnsFailedWithHttpCode() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(500)));
        ArchiveDeliveryResult result = sender.send(sampleMessage());
        assertFalse(result.accepted());
        assertEquals("HTTP_500", result.errorCode());
    }

    @Test
    void timeoutReturnsHttpTimeout() {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse()
                .withStatus(200)
                .withFixedDelay(2_500)));
        ArchiveDeliveryResult result = sender.send(sampleMessage());
        assertFalse(result.accepted());
        assertEquals("HTTP_TIMEOUT", result.errorCode());
    }

    @Test
    void emptyPathPreservesQueryOnNotifyUri() {
        props.getArchive().getHttp().setBaseUrl("http://127.0.0.1:" + server.port() + "?token=abc");
        sender = new HttpArchiveSender(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(), props);
        server.stubFor(post(urlEqualTo("/?token=abc")).willReturn(aResponse().withStatus(200)));
        ArchiveDeliveryResult result = sender.send(sampleMessage());
        assertTrue(result.accepted());
        server.verify(postRequestedFor(urlEqualTo("/?token=abc")));
    }

    @Test
    void emptyPathPreservesPercentEncodedAmpersandInQuery() {
        props.getArchive().getHttp().setBaseUrl("http://127.0.0.1:" + server.port() + "?token=a%26b");
        sender = new HttpArchiveSender(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(), props);
        server.stubFor(post(urlEqualTo("/?token=a%26b")).willReturn(aResponse().withStatus(200)));
        ArchiveDeliveryResult result = sender.send(sampleMessage());
        assertTrue(result.accepted());
        server.verify(postRequestedFor(urlEqualTo("/?token=a%26b")));
    }

    private static ArchiveOutboxMessageV2 sampleMessage() {
        return new ArchiveOutboxMessageV2(
                "ev-1", ArchiveOutboxManager.SCHEMA_VERSION, "rpt-1", "p-1", 1, "itp-1",
                List.of(), "MATCHED", "LAB_PANEL", List.of(), null);
    }
}
