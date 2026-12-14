package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_interpretation 行：一次解读及其钉死的五类版本。resultCode 为 null 表示 Result.code=200。
 */
public record ReportInterpretationRow(
        /** 解读标识 */
        String interpretationId,
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 幂等键 */
        String idempotencyKey,
        /** 状态 */
        String status,
        /** 结果码 */
        Integer resultCode,
        /** 知识库版本 */
        String kbVersion,
        /** 规则版本 */
        String ruleVersion,
        /** 提示词版本 */
        String promptVersion,
        /** 解析器版本 */
        String parserVersion,
        /** 结构版本 */
        String schemaVersion,
        /** 创建时间 */
        Instant createdAt) {
}
