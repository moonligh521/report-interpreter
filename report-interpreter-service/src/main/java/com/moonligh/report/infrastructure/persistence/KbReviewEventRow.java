package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_kb_review_event 行：KB 发布/撤回审计。
 */
public record KbReviewEventRow(
        String eventId,
        String docId,
        String action,
        String fromStatus,
        String toStatus,
        String reviewedBy,
        String reviewNote,
        String reason,
        Instant createdAt) {
}
