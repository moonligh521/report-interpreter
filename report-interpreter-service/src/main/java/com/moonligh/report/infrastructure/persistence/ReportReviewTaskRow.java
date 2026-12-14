package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_review_task 行：待人工复核任务。
 */
public record ReportReviewTaskRow(
        /** 复核任务标识 */
        String reviewTaskId,
        /** 报告标识 */
        String reportId,
        /** 原因 */
        String reason,
        /** 优先级 */
        String priority,
        /** 状态 */
        String status,
        /** 幂等键 */
        String idempotencyKey,
        /** 创建时间 */
        Instant createdAt,
        /** 结案结论。未结案为空。 */
        String resolution,
        /** 结案说明。未结案为空。 */
        String note,
        /** 结案幂等键。未结案为空。 */
        String resolveIdempotencyKey) {
}