package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.moonligh.report.api.msg.ArchiveOutboxMessageV2;
import com.moonligh.report.config.ArchiveConfig;
import com.moonligh.report.config.CriticalNotificationConfig;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.archive.ArchiveConsumer;
import com.moonligh.report.domain.archive.ArchiveOutboxManager;
import com.moonligh.report.domain.archive.ArchiveRecordStore;
import com.moonligh.report.domain.archive.ArchiveSender;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.infrastructure.archive.HttpArchiveSender;
import com.moonligh.report.infrastructure.critical.FakeCriticalNotificationSender;
import com.moonligh.report.infrastructure.critical.HttpCriticalNotificationSender;
import com.moonligh.report.infrastructure.persistence.ReportArchiveRecordRow;

/**
 * SG-1 / SG-2：shadow.enabled 时禁止 critical / archive 装配 http Sender，fake 仍可选。
 */
class ShadowGateConfigTest {

    @Test
    void shadowDefaultsToDisabled() {
        assertFalse(new ReportProperties().getShadow().isEnabled());
    }

    @Test
    void shadowForbidsCriticalHttpSender() {
        ReportProperties props = props(true, "HTTP", "fake");
        props.getCritical().getHttp().setBaseUrl("http://127.0.0.1:9");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> criticalSender(props));
        assertTrue(ex.getMessage().contains("report.shadow.enabled"));
        assertTrue(ex.getMessage().contains("critical"));
    }

    /**
     * SG-1：shadow + critical http（base-url 已设）时应用上下文启动失败，失败链含 shadow 闸，而不是空白 base-url。
     */
    @Test
    void shadowHttpCriticalFailsApplicationStartup() {
        SpringApplication application = new SpringApplication(ReportInterpreterApplication.class);
        application.setAdditionalProfiles("test");
        application.setWebApplicationType(WebApplicationType.SERVLET);
        AtomicReference<ConfigurableApplicationContext> started = new AtomicReference<>();
        RuntimeException failure = assertThrows(RuntimeException.class, () -> {
            ConfigurableApplicationContext context = application.run(
                    "--server.port=0",
                    "--report.shadow.enabled=true",
                    "--report.critical.sender-adapter=http",
                    "--report.critical.http.base-url=http://127.0.0.1:9",
                    "--report.archive.sender-adapter=fake");
            started.set(context);
        });
        if (started.get() != null) {
            started.get().close();
        }
        assertShadowCriticalGate(failure);
    }

    @Test
    void shadowForbidsArchiveHttpSender() {
        ReportProperties props = props(true, "fake", "Http");
        props.getArchive().getHttp().setBaseUrl("http://127.0.0.1:9");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> archiveSender(props));
        assertTrue(ex.getMessage().contains("report.shadow.enabled"));
        assertTrue(ex.getMessage().contains("archive"));
    }

    @Test
    void shadowStillSelectsFakeSenders() {
        ReportProperties props = props(true, "fake", "FAKE");
        assertInstanceOf(FakeCriticalNotificationSender.class, criticalSender(props));
        ArchiveSender archive = archiveSender(props);
        assertFalse(archive instanceof HttpArchiveSender);
        assertTrue(archive.send(matched()).accepted());
    }

    @Test
    void shadowOffStillSelectsHttpWhenBaseUrlSet() {
        ReportProperties props = props(false, "http", "http");
        props.getCritical().getHttp().setBaseUrl("http://127.0.0.1:9");
        props.getArchive().getHttp().setBaseUrl("http://127.0.0.1:9");
        assertInstanceOf(HttpCriticalNotificationSender.class, criticalSender(props));
        assertInstanceOf(HttpArchiveSender.class, archiveSender(props));
    }

    @SpringBootTest
    @ActiveProfiles("test")
    @Nested
    class ShadowFakeContext {

        @DynamicPropertySource
        static void shadowFake(DynamicPropertyRegistry registry) {
            registry.add("report.shadow.enabled", () -> "true");
            registry.add("report.critical.sender-adapter", () -> "fake");
            registry.add("report.archive.sender-adapter", () -> "fake");
        }

        @Autowired
        private ApplicationContext applicationContext;

        @Autowired
        private ReportProperties properties;

        @Autowired
        private CriticalNotificationSender criticalNotificationSender;

        @Autowired
        private ArchiveSender archiveSender;

        @Test
        void contextLoadsWithFakeSenders() {
            assertNotNull(applicationContext);
            assertTrue(properties.getShadow().isEnabled());
            assertInstanceOf(FakeCriticalNotificationSender.class, criticalNotificationSender);
            assertFalse(archiveSender instanceof HttpArchiveSender);
        }
    }

    private static void assertShadowCriticalGate(Throwable failure) {
        Throwable cursor = failure;
        int depth = 0;
        while (cursor != null && depth < 20) {
            if (cursor instanceof IllegalStateException ex && ex.getMessage() != null
                    && ex.getMessage().contains("report.shadow.enabled")
                    && ex.getMessage().contains("critical")) {
                assertFalse(ex.getMessage().contains("base-url"), ex.getMessage());
                return;
            }
            cursor = cursor.getCause();
            depth++;
        }
        fail("cause chain missing shadow-gate IllegalStateException: " + failure);
    }

    private static ReportProperties props(boolean shadow, String criticalAdapter, String archiveAdapter) {
        ReportProperties props = new ReportProperties();
        props.getShadow().setEnabled(shadow);
        props.getCritical().setSenderAdapter(criticalAdapter);
        props.getArchive().setSenderAdapter(archiveAdapter);
        return props;
    }

    private static CriticalNotificationSender criticalSender(ReportProperties props) {
        CriticalNotificationConfig config = new CriticalNotificationConfig();
        FakeCriticalNotificationSender fake = config.fakeCriticalNotificationSender();
        HttpCriticalNotificationSender http = new HttpCriticalNotificationSender(client(), props);
        return config.criticalNotificationSender(props, fake, http);
    }

    private static ArchiveSender archiveSender(ReportProperties props) {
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
                "ev-shadow", ArchiveOutboxManager.SCHEMA_VERSION, "rpt-shadow", "p-1", 1, "itp-shadow",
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
