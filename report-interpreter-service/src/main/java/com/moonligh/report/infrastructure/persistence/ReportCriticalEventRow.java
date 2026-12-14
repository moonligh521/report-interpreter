package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_critical_event 行。事件生命周期独立于解读。
 */
public record ReportCriticalEventRow(
        /** 事件标识 */
        String eventId,
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 规范编码 */
        String canonicalCode,
        /** 危急级别 */
        String criticalLevel,
        /** 事件状态 */
        String eventStatus,
        /** 检出时间 */
        Instant detectionTime,
        /** 幂等键 */
        String idempotencyKey) {
}