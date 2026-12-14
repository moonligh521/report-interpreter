package com.moonligh.report.api.res;

/** 档案 Outbox 批量派发条目。不含 payload。 */
public record ArchiveDispatchDueItemRes(
        /** 投递队列行号。 */
        String outboxId,
        /** 报告编号。 */
        String reportId,
        /** 派发后的投递状态。 */
        String status,
        /** 已尝试投递次数。 */
        int attemptCount) {
}
