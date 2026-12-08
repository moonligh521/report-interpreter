package com.moonligh.report.api.res;

/**
 * 危急命中。eventStatus 为事件状态（DETECTED），notificationStatus 为通知 Outbox 状态，二者分离。
 */
public record CriticalHitRes(
        /** 危急事件号。 */
        String eventId,
        /** 规范指标码。 */
        String canonicalCode,
        /** 偏高或偏低的危急结论。 */
        String criticalResult,
        /** 事件本身的状态。 */
        String eventStatus,
        /** 通知投递状态，与事件状态分开。 */
        String notificationStatus) {
}