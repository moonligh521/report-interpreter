package com.moonligh.report.domain.critical;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportCriticalEventRow;

/**
 * 危急事件与通知 Outbox 仓储端口。
 */
public interface CriticalEventStore {

    /** 插入危急事件。 */
    void insertEvent(ReportCriticalEventRow row);

    /** 按幂等键查找危急事件。 */
    Optional<ReportCriticalEventRow> findEventByIdempotency(String idempotencyKey);

    /** 按事件标识查找危急事件。 */
    Optional<ReportCriticalEventRow> findEventById(String eventId);

    /** 列出某报告的危急事件。 */
    List<ReportCriticalEventRow> listEventsByReport(String reportId);

    /** 插入通知 Outbox。 */
    void insertOutbox(CriticalNotificationOutboxRow row);

    /** 更新通知 Outbox。 */
    void updateOutbox(CriticalNotificationOutboxRow row);

    /** 仅当状态和重试时间仍是读到的值时更新。更新到 1 行返回 true。 */
    boolean compareAndSetOutbox(CriticalNotificationOutboxRow row, String expectedStatus, Instant expectedNextRetryAt);

    /** 发送中且重试时间没变时续租。 */
    boolean renewSending(String outboxId, Instant expectedNextRetryAt, Instant leaseUntil);

    /** 按事件标识查找通知。 */
    Optional<CriticalNotificationOutboxRow> findOutboxByEvent(String eventId);

    /** 按 Outbox 标识查找通知。 */
    Optional<CriticalNotificationOutboxRow> findOutboxById(String outboxId);

    /** 列出已到重试时间的通知。 */
    List<CriticalNotificationOutboxRow> listRetryDue(Instant now, int limit);
}
