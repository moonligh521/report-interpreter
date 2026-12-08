package com.moonligh.report.infrastructure.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportCriticalEventRow;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class OutboxDispatchObserverTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final CriticalEventStore criticalEvents = mock(CriticalEventStore.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Logger logger;
    private OutboxDispatchObserver observer;

    @BeforeEach
    void setUp() {
        logger = (Logger) LoggerFactory.getLogger(OutboxDispatchObserver.class);
        appender.start();
        logger.addAppender(appender);
        observer = new OutboxDispatchObserver(registry, criticalEvents);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        registry.close();
    }

    @Test
    void criticalRowsAreCountedAndOnlyEscalatedWarnsWithReportReference() {
        when(criticalEvents.findEventById("evt-2")).thenReturn(Optional.of(
                new ReportCriticalEventRow("evt-2", "rpt-2", 1, "K", "HIGH", "DETECTED", Instant.EPOCH, "key")));

        observer.observeCritical(List.of(
                criticalRow("obx-1", "evt-1", "ACCEPTED", null),
                criticalRow("obx-2", "evt-2", "ESCALATED", "CRIT_DOWN")));

        assertEquals(1.0, registry.get("report.outbox.dispatch")
                .tags("channel", "critical", "status", "accepted").counter().count());
        assertEquals(1.0, registry.get("report.outbox.dispatch")
                .tags("channel", "critical", "status", "escalated").counter().count());
        assertFalse(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains("obx-1")));
        assertTrue(appender.list.stream().anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().equals(
                        "outbox terminal channel=critical outboxId=obx-2 ref=rpt-2 error=CRIT_DOWN")));
    }

    @Test
    void archiveRowsAreCountedAndOnlyDeadWarnsWithEventReference() {
        observer.observeArchive(List.of(
                archiveRow("obx-3", "evt-3", "SUCCESS", null),
                archiveRow("obx-4", "evt-4", "DEAD", "HIS_DOWN")));

        assertEquals(1.0, registry.get("report.outbox.dispatch")
                .tags("channel", "archive", "status", "success").counter().count());
        assertEquals(1.0, registry.get("report.outbox.dispatch")
                .tags("channel", "archive", "status", "dead").counter().count());
        assertFalse(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains("obx-3")));
        assertTrue(appender.list.stream().anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().equals(
                        "outbox terminal channel=archive outboxId=obx-4 ref=evt-4 error=HIS_DOWN")));
    }

    private static CriticalNotificationOutboxRow criticalRow(
            String outboxId, String eventId, String status, String error) {
        return new CriticalNotificationOutboxRow(
                outboxId, eventId, status, "IN_APP", "key", 1, null, error, null, null, "v1");
    }

    private static ReportArchiveOutboxRow archiveRow(
            String outboxId, String eventId, String status, String error) {
        return new ReportArchiveOutboxRow(
                outboxId, "rpt-archive", eventId, "v1", status, 1, error, "{}", Instant.EPOCH, Instant.EPOCH);
    }
}
