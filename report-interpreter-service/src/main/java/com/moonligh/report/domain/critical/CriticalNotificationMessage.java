package com.moonligh.report.domain.critical;

/**
 * 交给通道的通知消息。不含指标全文与个人信息。
 */
public record CriticalNotificationMessage(
        /** 通知 Outbox 标识。 */
        String outboxId,
        /** 危急事件标识。 */
        String eventId,
        /** 报告标识。 */
        String reportId,
        /** 指标规范码。 */
        String canonicalCode,
        /** 危急方向或级别。 */
        String criticalLevel,
        /** 投递通道。 */
        String deliveryChannel,
        /** 投递幂等键。 */
        String idempotencyKey) {
}
