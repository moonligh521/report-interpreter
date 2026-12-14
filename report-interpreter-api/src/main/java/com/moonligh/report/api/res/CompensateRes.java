package com.moonligh.report.api.res;

/**
 * 补偿结果：补偿后的 Outbox 状态与已用投递次数（补偿会重置次数）。
 */
public record CompensateRes(
        /** 投递队列行号。 */
        String outboxId,
        /** 补偿后的投递状态。 */
        String status,
        /** 重置后的已尝试次数。 */
        int attemptCount) {
}
