package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_critical_notification_outbox 行。与档案 Outbox 不共用状态机。
 */
public record CriticalNotificationOutboxRow(
        /** 发件箱标识 */
        String outboxId,
        /** 事件标识 */
        String eventId,
        /** 通知状态 */
        String notificationStatus,
        /** 投递渠道 */
        String deliveryChannel,
        /** 幂等键 */
        String idempotencyKey,
        /** 尝试次数 */
        int attemptCount,
        /** 下次重试时间 */
        Instant nextRetryAt,
        /** 最近错误码 */
        String lastErrorCode,
        /** 送达时间 */
        Instant deliveredAt,
        /** 确认时间 */
        Instant acknowledgedAt,
        /** 升级策略版本 */
        String escalationPolicyVersion) {
}
