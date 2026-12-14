package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_rule_summary 行：某解析版本的身份、覆盖与报告级安全结论。
 * identityDetail 不含姓名；coverageEvidenceJson 由 CriticalCoverageEvidence 序列化。
 */
public record ReportRuleSummaryRow(
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 规则版本 */
        String ruleVersion,
        /** 身份状态 */
        String identityStatus,
        /** 身份明细 */
        String identityDetail,
        /** 覆盖状态 */
        String coverageStatus,
        /** 覆盖证据 JSON */
        String coverageEvidenceJson,
        /** 结论状态 */
        String outcomeStatus,
        /** 是否阻断归档 */
        boolean archiveBlocked,
        /** 是否允许安全正常 */
        boolean safeNormalAllowed,
        /** 阻断码 */
        Integer blockCode,
        /** 事实来源 */
        String factsSource,
        /** 目录版本 */
        String catalogVersion,
        /** 事实是否不完整 */
        boolean factsIncomplete,
        /** 创建时间 */
        Instant createdAt) {
}