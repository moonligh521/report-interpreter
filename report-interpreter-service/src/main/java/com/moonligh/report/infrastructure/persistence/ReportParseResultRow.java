package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_parse_result 行映射。structureJson 存子报告/段落/所见/结论骨架；
 * specimenTime 供趋势排序（可空）。仅保留单一规范构造，供 MyBatis 自动映射。
 */
public record ReportParseResultRow(
        /** 标识 */
        String id,
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 是否当前版本 */
        boolean active,
        /** 报告类型 */
        String reportType,
        /** 解析置信度 */
        double parseConfidence,
        /** 状态 */
        String status,
        /** 请求键 */
        String requestKey,
        /** 结构 JSON */
        String structureJson,
        /** 采样时间 */
        Instant specimenTime) {
}
