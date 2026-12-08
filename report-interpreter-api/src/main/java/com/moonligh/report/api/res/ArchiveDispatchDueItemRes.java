package com.moonligh.report.api.res;

/** 档案 Outbox 批量派发条目。不含 payload。 */
public record ArchiveDispatchDueItemRes(
        String outboxId,
        String reportId,
        String status,
        int attemptCount) {
}
