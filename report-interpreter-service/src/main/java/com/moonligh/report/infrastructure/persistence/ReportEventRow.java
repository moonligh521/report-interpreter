package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_event 行。jobId 即报告任务 ID（report_job.report_id）；(jobId, sequence) 唯一；
 * payloadJson 是强类型 ReportEventPayload 的序列化形态。
 */
public record ReportEventRow(
        /** 事件标识 */
        String eventId,
        /** 报告标识 */
        String reportId,
        /** 任务标识 */
        String jobId,
        /** 序号 */
        long sequence,
        /** 事件类型 */
        String eventType,
        /** 世代 */
        long epoch,
        /** 载荷 JSON */
        String payloadJson,
        /** 创建时间 */
        Instant createdAt) {
}
