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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.infrastructure.archive.HttpArchiveSender;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.report.service.ArchiveOutboxService;

/** AH-2：Http sender + WireMock，dispatch 一次 200→SUCCESS；连续 5xx 至 max-attempts→DEAD。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ArchiveHisHttpIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ArchiveOutboxService archive;

    @Autowired
    private ReportProperties properties;

    private WireMockServer server;
    private HttpArchiveSender httpSender;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        ReportProperties senderProps = new ReportProperties();
        senderProps.getArchive().setSenderAdapter("http");
        senderProps.getArchive().getHttp().setBaseUrl("http://127.0.0.1:" + server.port());
        senderProps.getArchive().getHttp().setConnectTimeoutMs(2_000);
        senderProps.getArchive().getHttp().setReadTimeoutMs(1_000);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        httpSender = new HttpArchiveSender(client, senderProps);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void http200DispatchMarksOutboxSuccess() throws Exception {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));
        String outboxId = enqueuePendingOutbox();
        String eventId = jdbc.queryForObject(
                "SELECT event_id FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId);

        ReportArchiveOutboxRow row = archive.dispatch(outboxId, httpSender);

        assertEquals("SUCCESS", row.status());
        assertEquals(1, row.attemptCount());
        assertNull(row.lastErrorCode());
        assertEquals("SUCCESS", statusOf(outboxId));
        server.verify(postRequestedFor(urlEqualTo("/"))
                .withHeader("Idempotency-Key", equalTo(eventId)));
    }

    @Test
    void repeatedHttp5xxUntilMaxAttemptsMarksDead() throws Exception {
        server.stubFor(post(urlEqualTo("/")).willReturn(aResponse().withStatus(500)));
        String outboxId = enqueuePendingOutbox();
        int maxAttempts = properties.getArchive().getMaxAttempts();
        ReportArchiveOutboxRow row = null;
        for (int i = 0; i < maxAttempts; i++) {
            row = archive.dispatch(outboxId, httpSender);
        }
        assertEquals("DEAD", row.status());
        assertEquals(maxAttempts, row.attemptCount());
        assertEquals("HTTP_500", row.lastErrorCode());
        assertEquals("DEAD", statusOf(outboxId));
        server.verify(maxAttempts, postRequestedFor(urlEqualTo("/")));
    }

    private String enqueuePendingOutbox() throws Exception {
        String account = ReportTestSupport.uniq("acc-ah2-http");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-alt-high.lab.txt");
        assertEquals(200, InterpretationTestSupport.trigger(mvc, account, reportId).path("code").asInt());
        String outboxId = jdbc.queryForObject(
                "SELECT outbox_id FROM report_archive_outbox WHERE report_id = ?", String.class, reportId);
        assertEquals("PENDING", statusOf(outboxId));
        return outboxId;
    }

    private String statusOf(String outboxId) {
        return jdbc.queryForObject(
                "SELECT status FROM report_archive_outbox WHERE outbox_id = ?", String.class, outboxId);
    }
}
