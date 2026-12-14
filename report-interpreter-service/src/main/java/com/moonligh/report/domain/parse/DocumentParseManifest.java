package com.moonligh.report.domain.parse;

import java.time.Instant;
import java.util.List;

/**
 * 解析可追溯清单：原始文件 → 抽取 → 结构化 → 门禁摘要。产物 ref 本分支可空。
 */
public record DocumentParseManifest(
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
        /** 抽取契约版本 */
        String extractionSchemaVersion,
        /** 总页数 */
        int totalPageCount,
        /** 成功页数 */
        int successfulPageCount,
        /** 失败页数 */
        int failedPageCount,
        /** 质量状态 */
        DocumentQualityStatus qualityStatus,
        /** 质量问题 */
        List<QualityIssue> qualityIssues,
        /** 抽取产物引用 */
        String extractedArtifactRef,
        /** 结构化产物引用 */
        String structuredArtifactRef,
        /** 探针决策 */
        ProbeDecision probeDecision,
        /** 探针原因 */
        List<String> probeReasons,
        /** 失败阶段 */
        String failureStage,
        /** 明细码 */
        String detailCode,
        /** 创建时间 */
        Instant createdAt) {

    /** 补空集合和空串，并校验哈希与质量状态。 */
    public DocumentParseManifest {
        // 质量问题为空时用空列表
        qualityIssues = qualityIssues == null ? List.of() : List.copyOf(qualityIssues);
        // 探针原因为空时用空列表
        probeReasons = probeReasons == null ? List.of() : List.copyOf(probeReasons);
        // 抽取产物引用为空时用空串
        extractedArtifactRef = extractedArtifactRef == null ? "" : extractedArtifactRef;
        // 结构化产物引用为空时用空串
        structuredArtifactRef = structuredArtifactRef == null ? "" : structuredArtifactRef;
        // 失败阶段为空时用空串
        failureStage = failureStage == null ? "" : failureStage;
        // 明细码为空时用空串
        detailCode = detailCode == null ? "" : detailCode;
        // 文档哈希不能为空
        if (documentHash == null || documentHash.isBlank()) {
            // 拒绝缺少文档哈希
            throw new IllegalArgumentException("documentHash is required");
        }
        // 质量状态不能为空
        if (qualityStatus == null) {
            // 拒绝缺少质量状态
            throw new IllegalArgumentException("qualityStatus is required");
        }
    }
}
