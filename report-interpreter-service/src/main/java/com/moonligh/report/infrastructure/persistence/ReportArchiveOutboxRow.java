package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_archive_outbox 行。与危急通知 Outbox 分表、分状态机；event_id 唯一（同一事件只入队一次）。
 * payloadJson 是 ArchiveOutboxMessage 的序列化形态，含完整指标，禁止写入日志。
 */
public record ReportArchiveOutboxRow(
        /** 发件箱标识 */
        String outboxId,
        /** 报告标识 */
        String reportId,
        /** 事件标识 */
        String eventId,
        /** 结构版本 */
        String schemaVersion,
        /** 投递状态 */
        String status,
        /** 尝试次数 */
        int attemptCount,
        /** 最近错误码 */
        String lastErrorCode,
        /** 消息体 JSON */
        String payloadJson,
        /** 创建时间 */
        Instant createdAt,
        /** 更新时间 */
        Instant updatedAt) {
}
