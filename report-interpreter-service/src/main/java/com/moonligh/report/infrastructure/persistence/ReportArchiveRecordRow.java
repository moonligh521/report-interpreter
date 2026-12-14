package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_archive_record 行：档案消费方落地的「可投递档案」记录，event_id 为主键即消费幂等键。
 * 只保存摘要字段，不保存指标原文。
 */
public record ReportArchiveRecordRow(
        /** 事件标识 */
        String eventId,
        /** 报告标识 */
        String reportId,
        /** 解读标识 */
        String interpretationId,
        /** 患者标识 */
        String patientId,
        /** 解析版本 */
        int parseVersion,
        /** 身份状态 */
        String identityStatus,
        /** 指标条数 */
        int indicatorCount,
        /** 创建时间 */
        Instant createdAt) {
}
