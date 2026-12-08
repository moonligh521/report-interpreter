package com.moonligh.report.api.res;

/**
 * 危急通知 Outbox 摘要。不含 payload / 患者标识。
 */
public record CriticalNotificationOutboxRes(
        String outboxId,
        String eventId,
        String notificationStatus,
        String deliveryChannel,
        int attemptCount,
        String escalationPolicyVersion,
        String lastErrorCode) {
}
