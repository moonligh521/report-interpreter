package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_kb_review_event 行：KB 发布/撤回审计。
 */
public record KbReviewEventRow(
        /** 事件标识 */
        String eventId,
        /** 文档标识 */
        String docId,
        /** 动作 */
        String action,
        /** 原状态 */
        String fromStatus,
        /** 新状态 */
        String toStatus,
        /** 复核人 */
        String reviewedBy,
        /** 复核说明 */
        String reviewNote,
        /** 原因 */
        String reason,
        /** 创建时间 */
        Instant createdAt) {
}
