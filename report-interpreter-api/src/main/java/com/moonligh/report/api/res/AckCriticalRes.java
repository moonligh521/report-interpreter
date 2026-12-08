package com.moonligh.report.api.res;

/** 危急 ACK 结果。notificationStatus 应为 ACKNOWLEDGED。 */
public record AckCriticalRes(
        /** 危急事件号。 */
        String eventId,
        /** 确认后的通知状态，应为已读。 */
        String notificationStatus) {
}
