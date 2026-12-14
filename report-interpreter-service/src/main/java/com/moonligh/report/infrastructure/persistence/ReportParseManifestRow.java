package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_parse_manifest 行映射。
 */
public record ReportParseManifestRow(
        /** 标识 */
        String id,
        /** 报告标识 */
        String reportId,
        /** 文档哈希 */
        String documentHash,
        /** 解析版本 */
        int parseVersion,
        /** 解析器类型 */
        String parserType,
        /** 解析器版本 */
        String parserVersion,
        /** 抽取引擎 */
        String extractionEngine,
        /** 抽取引擎版本 */
        String extractionEngineVersion,
        /** 抽取结构版本 */
        String extractionSchemaVersion,
        /** 总页数 */
        int totalPageCount,
        /** 成功页数 */
        int successfulPageCount,
        /** 失败页数 */
        int failedPageCount,
        /** 质量状态 */
        String qualityStatus,
        /** 质量问题 JSON */
        String qualityIssuesJson,
        /** 抽取产物引用 */
        String extractedArtifactRef,
        /** 结构化产物引用 */
        String structuredArtifactRef,
        /** 探测结论 */
        String probeDecision,
        /** 探测原因 JSON */
        String probeReasonsJson,
        /** 失败阶段 */
        String failureStage,
        /** 明细码 */
        String detailCode,
        /** 创建时间 */
        Instant createdAt) {
}
