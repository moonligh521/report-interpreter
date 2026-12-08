package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import com.moonligh.report.api.msg.ArchiveOutboxMessageV2;
import com.moonligh.report.config.ArchiveConfig;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.archive.ArchiveConsumer;
import com.moonligh.report.domain.archive.ArchiveDeliveryResult;
import com.moonligh.report.domain.archive.ArchiveOutboxManager;
import com.moonligh.report.domain.archive.ArchiveRecordStore;
import com.moonligh.report.domain.archive.ArchiveSender;
import com.moonligh.report.infrastructure.archive.HttpArchiveSender;
import com.moonligh.report.infrastructure.persistence.ReportArchiveRecordRow;

/** AH-3：档案 sender-adapter 仅 fake / http；未知值与 http 无 base-url 装配失败。 */
class ArchiveConfigTest {

    @Test
    void defaultAndExplicitFakeSelectConsumerDeliver() {
        assertTrue(select(null).send(matched()).accepted());
        assertTrue(select("fake").send(matched()).accepted());
        assertTrue(select("FAKE").send(matched()).accepted());
        assertEquals("fake", new ReportProperties().getArchive().getSenderAdapter());
        assertEquals(5, new ReportProperties().getArchive().getMaxAttempts());
        assertEquals("", new ReportProperties().getArchive().getHttp().getBaseUrl());
        assertEquals(2_000, new ReportProperties().getArchive().getHttp().getConnectTimeoutMs());
        assertEquals(5_000, new ReportProperties().getArchive().getHttp().getReadTimeoutMs());
    }

    @Test
    void unknownAdapterFailsAtAssembly() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> select("htpt"));
        assertTrue(ex.getMessage().contains("sender-adapter"));
        assertTrue(ex.getMessage().contains("htpt"));
    }

    @Test
    void httpAdapterRequiresBaseUrl() {
        ReportProperties props = props("http");
        ArchiveConfig config = new ArchiveConfig();
        ArchiveConsumer consumer = new ArchiveConsumer(new MemRecords());
        HttpArchiveSender http = new HttpArchiveSender(client(), props);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.archiveSender(props, consumer, http));
        assertTrue(ex.getMessage().contains("base-url"));
    }

    @Test
    void httpAdapterSelectsHttpWhenBaseUrlSet() {
        ReportProperties props = props("http");
        props.getArchive().getHttp().setBaseUrl("http://127.0.0.1:9");
        ArchiveSender selected = selectWith(props);
        assertTrue(selected instanceof HttpArchiveSender);
        assertEquals("http", props.getArchive().getSenderAdapter());
    }

    private static ArchiveSender select(String adapter) {
        return selectWith(props(adapter));
    }

    private static ReportProperties props(String adapter) {
        ReportProperties props = new ReportProperties();
        if (adapter != null) {
            props.getArchive().setSenderAdapter(adapter);
        }
        return props;
    }

    private static ArchiveSender selectWith(ReportProperties props) {
        ArchiveConfig config = new ArchiveConfig();
        ArchiveConsumer consumer = new ArchiveConsumer(new MemRecords());
        HttpArchiveSender http = new HttpArchiveSender(client(), props);
        return config.archiveSender(props, consumer, http);
    }

    private static HttpClient client() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
    }

    private static ArchiveOutboxMessageV2 matched() {
        return new ArchiveOutboxMessageV2(
                "ev-cfg", ArchiveOutboxManager.SCHEMA_VERSION, "rpt-cfg", "p-1", 1, "itp-cfg",
                List.of(), "MATCHED", "LAB_PANEL", List.of(), null);
    }

    private static final class MemRecords implements ArchiveRecordStore {
        private final ConcurrentHashMap<String, ReportArchiveRecordRow> byEvent = new ConcurrentHashMap<>();

        @Override
        public boolean insertIfAbsent(ReportArchiveRecordRow row) {
            return byEvent.putIfAbsent(row.eventId(), row) == null;
        }

        @Override
        public Optional<ReportArchiveRecordRow> findByEventId(String eventId) {
            return Optional.ofNullable(byEvent.get(eventId));
        }

        @Override
        public int countByReport(String reportId) {
            return (int) byEvent.values().stream().filter(r -> reportId.equals(r.reportId())).count();
        }
    }
}
