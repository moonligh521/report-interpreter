package com.moonligh.report.domain.archive;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;

/**
 * 档案 Outbox 仓储端口（与危急通知 Outbox 的 CriticalEventStore 完全分离）。
 */
public interface ArchiveOutboxStore {

    /** 插入一条档案 Outbox。 */
    void insert(ReportArchiveOutboxRow row);

    /** 仅当状态和更新时间仍是读到的值时更新。更新到 1 行返回 true。 */
    boolean compareAndSetStatus(
            String outboxId, String expectedStatus, String status, int attemptCount, String lastErrorCode,
            Instant expectedUpdatedAt, Instant newUpdatedAt);

    /** 发送中的租约还在读到的更新时间上时，续上租约。 */
    boolean renewSending(String outboxId, Instant expectedUpdatedAt, Instant newUpdatedAt);

    /** 按事件标识查找 Outbox。 */
    Optional<ReportArchiveOutboxRow> findByEventId(String eventId);

    /** 按 Outbox 标识查找。 */
    Optional<ReportArchiveOutboxRow> findById(String outboxId);

    /** 取某报告最近一条 Outbox。 */
    Optional<ReportArchiveOutboxRow> findLatestByReport(String reportId);

    /** 列出待投递，以及发送中已经超过租约的行。 */
    List<ReportArchiveOutboxRow> listDue(int limit, Instant staleBefore);
}
