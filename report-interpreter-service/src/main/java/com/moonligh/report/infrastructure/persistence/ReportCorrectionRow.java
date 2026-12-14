package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/** report_correction 行。 */
public record ReportCorrectionRow(
        /** 标识 */
        String id,
        /** 报告标识 */
        String reportId,
        /** 原解析版本 */
        int parseVersionBase,
        /** 新解析版本 */
        int newParseVersion,
        /** 复核人标识 */
        String reviewerId,
        /** 补丁 JSON */
        String patchesJson,
        /** 幂等键 */
        String idempotencyKey,
        /** 创建时间 */
        Instant createdAt) {
}
