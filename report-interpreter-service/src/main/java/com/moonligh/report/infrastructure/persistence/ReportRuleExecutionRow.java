package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_rule_execution 行：一条指标的规则执行快照（RuleContext JSON + 三类结果）。
 */
public record ReportRuleExecutionRow(
        /** 标识 */
        String id,
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 规则版本 */
        String ruleVersion,
        /** 指标标识 */
        String indicatorId,
        /** 规范编码 */
        String canonicalCode,
        /** 参考规则标识 */
        String referenceRuleId,
        /** 危急规则标识 */
        String criticalRuleId,
        /** 上下文快照 JSON */
        String contextSnapshotJson,
        /** 参考结果 */
        String referenceResult,
        /** 危急结果 */
        String criticalResult,
        /** 适用性结果 */
        String applicabilityResult,
        /** 创建时间 */
        Instant createdAt) {
}