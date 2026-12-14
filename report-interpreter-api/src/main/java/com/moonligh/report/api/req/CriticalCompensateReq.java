package com.moonligh.report.api.req;

/**
 * 危急通知补偿。force=true 允许把 FAILED / RETRYING 拉回 PENDING；
 * ESCALATED 不需要 force。不能补偿 ACCEPTED / ACKNOWLEDGED 等终态。
 */
public record CriticalCompensateReq(
        /** 为真时，允许把失败或重试中的通知拉回待发。 */
        boolean force) {
}
