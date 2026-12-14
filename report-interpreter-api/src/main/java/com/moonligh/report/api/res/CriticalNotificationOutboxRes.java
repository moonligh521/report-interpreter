package com.moonligh.report.api.res;

/**
 * 危急通知 Outbox 摘要。不含 payload / 患者标识。
 */
public record CriticalNotificationOutboxRes(
        /** 通知队列行号。 */
        String outboxId,
        /** 危急事件号。 */
        String eventId,
        /** 通知投递状态。 */
        String notificationStatus,
        /** 投递通道。 */
        String deliveryChannel,
        /** 已尝试投递次数。 */
        int attemptCount,
        /** 升级策略版本。 */
        String escalationPolicyVersion,
        /** 最近一次失败原因码。 */
        String lastErrorCode) {
}
