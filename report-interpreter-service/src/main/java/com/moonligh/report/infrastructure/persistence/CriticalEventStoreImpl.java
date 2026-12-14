package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.critical.CriticalEventStore;

/** 危急事件和通知发件箱的持久化实现。 */
@Component
public class CriticalEventStoreImpl implements CriticalEventStore {

    private final ReportCriticalEventMapper events;
    private final ReportCriticalNotificationOutboxMapper outbox;

    public CriticalEventStoreImpl(ReportCriticalEventMapper events, ReportCriticalNotificationOutboxMapper outbox) {
        this.events = events;
        this.outbox = outbox;
    }

    /** 写入一条危急事件。 */
    @Override
    public void insertEvent(ReportCriticalEventRow row) {
        // 插入危急事件
        events.insert(row);
    }

    /** 按幂等键查询危急事件。 */
    @Override
    public Optional<ReportCriticalEventRow> findEventByIdempotency(String idempotencyKey) {
        // 按幂等键查询危急事件
        return Optional.ofNullable(events.findByIdempotency(idempotencyKey));
    }

    /** 按事件标识查询危急事件。 */
    @Override
    public Optional<ReportCriticalEventRow> findEventById(String eventId) {
        // 按事件标识查询危急事件
        return Optional.ofNullable(events.findById(eventId));
    }

    /** 列出该报告的危急事件。 */
    @Override
    public List<ReportCriticalEventRow> listEventsByReport(String reportId) {
        // 按报告标识列出危急事件
        return events.listByReport(reportId);
    }

    /** 写入一条危急通知。 */
    @Override
    public void insertOutbox(CriticalNotificationOutboxRow row) {
        // 插入危急通知
        outbox.insert(row);
    }

    /** 更新危急通知投递状态。 */
    @Override
    public void updateOutbox(CriticalNotificationOutboxRow row) {
        // 按通知行更新投递状态
        // 写入尝试次数和错误码
        outbox.updateStatus(row);
    }

    /** 仅当状态和重试时间仍是读到的值时更新。 */
    @Override
    public boolean compareAndSetOutbox(
            CriticalNotificationOutboxRow row, String expectedStatus, Instant expectedNextRetryAt) {
        // 0 行表示别的实例已经改过
        return outbox.compareAndSet(row, expectedStatus, expectedNextRetryAt) == 1;
    }

    /** 发送中且重试时间没变时续租。 */
    @Override
    public boolean renewSending(String outboxId, Instant expectedNextRetryAt, Instant leaseUntil) {
        // 0 行表示别的实例已经续过
        return outbox.renewSending(outboxId, expectedNextRetryAt, leaseUntil) == 1;
    }

    /** 按事件标识查询通知。 */
    @Override
    public Optional<CriticalNotificationOutboxRow> findOutboxByEvent(String eventId) {
        // 按事件标识查询通知
        return Optional.ofNullable(outbox.findByEvent(eventId));
    }

    /** 按发件箱标识查询通知。 */
    @Override
    public Optional<CriticalNotificationOutboxRow> findOutboxById(String outboxId) {
        // 按发件箱标识查询通知
        return Optional.ofNullable(outbox.findById(outboxId));
    }

    /** 列出到达重试时间的通知。 */
    @Override
    public List<CriticalNotificationOutboxRow> listRetryDue(Instant now, int limit) {
        // 查询到达重试时间的通知
        return outbox.listRetryDue(now, limit);
    }
}