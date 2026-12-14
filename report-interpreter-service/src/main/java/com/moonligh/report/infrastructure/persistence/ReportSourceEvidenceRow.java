package com.moonligh.report.infrastructure.persistence;

/**
 * report_source_evidence 行映射。
 */
public record ReportSourceEvidenceRow(
        /** 标识 */
        String id,
        /** 指标标识 */
        String indicatorId,
        /** 页序号 */
        int pageIndex,
        /** 原文 */
        String rawText,
        /** 区域 JSON */
        String regionJson) {
}