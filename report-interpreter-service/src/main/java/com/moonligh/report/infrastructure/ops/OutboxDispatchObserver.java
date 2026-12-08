package com.moonligh.report.infrastructure.ops;

import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.moonligh.report.domain.archive.ArchiveStatus;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;

import io.micrometer.core.instrument.MeterRegistry;

@Component
public class OutboxDispatchObserver {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxDispatchObserver.class);
    private static final String COUNTER_NAME = "report.outbox.dispatch";

    private final MeterRegistry meterRegistry;
    private final CriticalEventStore criticalEvents;

    public OutboxDispatchObserver(MeterRegistry meterRegistry, CriticalEventStore criticalEvents) {
        this.meterRegistry = meterRegistry;
        this.criticalEvents = criticalEvents;
    }

    public void observeCritical(List<CriticalNotificationOutboxRow> rows) {
        for (CriticalNotificationOutboxRow row : rows) {
            NotificationStatus status = NotificationStatus.valueOf(row.notificationStatus());
            count("critical", status.name());
            if (status == NotificationStatus.ESCALATED) {
                String reportId = criticalEvents.findEventById(row.eventId())
                        .orElseThrow(() -> new IllegalStateException("critical event missing: " + row.eventId()))
                        .reportId();
                LOG.warn("outbox terminal channel={} outboxId={} ref={} error={}",
                        "critical", row.outboxId(), reportId, row.lastErrorCode());
            }
        }
    }

    public void observeArchive(List<ReportArchiveOutboxRow> rows) {
        for (ReportArchiveOutboxRow row : rows) {
            ArchiveStatus status = ArchiveStatus.valueOf(row.status());
            count("archive", status.name());
            if (status == ArchiveStatus.DEAD) {
                LOG.warn("outbox terminal channel={} outboxId={} ref={} error={}",
                        "archive", row.outboxId(), row.eventId(), row.lastErrorCode());
            }
        }
    }

    private void count(String channel, String status) {
        meterRegistry.counter(
                COUNTER_NAME,
                "channel", channel,
                "status", status.toLowerCase(Locale.ROOT))
                .increment();
    }
}
