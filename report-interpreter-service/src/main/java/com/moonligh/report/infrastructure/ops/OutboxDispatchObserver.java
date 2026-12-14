package com.moonligh.report.infrastructure.ops;

import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.moonligh.report.domain.archive.ArchiveStatus;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;

import io.micrometer.core.instrument.MeterRegistry;

/** 观察 Outbox 派发结果并计数。 */
@Component
public class OutboxDispatchObserver {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxDispatchObserver.class);
    private static final String COUNTER_NAME = "report.outbox.dispatch";

    private final MeterRegistry meterRegistry;

    public OutboxDispatchObserver(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /** 观察本批危急通知状态。 */
    public void observeCritical(List<CriticalNotificationOutboxRow> rows) {
        // 逐条观察
        for (CriticalNotificationOutboxRow row : rows) {
            // 读出通知状态
            NotificationStatus status = NotificationStatus.valueOf(row.notificationStatus());
            // 按状态计数
            count("critical", status.name());
            // 升级终态要告警
            if (status == NotificationStatus.ESCALATED) {
                // 记下终态
                LOG.warn("outbox terminal channel={} outboxId={} ref={} error={}",
                        "critical", row.outboxId(), row.eventId(), row.lastErrorCode());
            }
        }
    }

    /** 观察本批档案状态。 */
    public void observeArchive(List<ReportArchiveOutboxRow> rows) {
        // 逐条观察
        for (ReportArchiveOutboxRow row : rows) {
            // 读出档案状态
            ArchiveStatus status = ArchiveStatus.valueOf(row.status());
            // 按状态计数
            count("archive", status.name());
            // 死信终态要告警
            if (status == ArchiveStatus.DEAD) {
                // 记下终态
                LOG.warn("outbox terminal channel={} outboxId={} ref={} error={}",
                        "archive", row.outboxId(), row.eventId(), row.lastErrorCode());
            }
        }
    }

    /** 给派发结果加一。 */
    private void count(String channel, String status) {
        // 按通道和状态累加
        meterRegistry.counter(
                COUNTER_NAME,
                "channel", channel,
                "status", status.toLowerCase(Locale.ROOT))
                .increment();
    }
}
