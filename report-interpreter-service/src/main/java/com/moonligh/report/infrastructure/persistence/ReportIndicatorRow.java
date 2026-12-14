package com.moonligh.report.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * report_indicator 行映射：raw_* 与 normalized_* 分列存储。
 */
public record ReportIndicatorRow(
        /** 标识 */
        String id,
        /** 解析结果标识 */
        String parseResultId,
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 原始名称 */
        String rawName,
        /** 原始结果 */
        String rawValue,
        /** 原始单位 */
        String rawUnit,
        /** 规范编码 */
        String canonicalCode,
        /** 标本类型 */
        String specimenType,
        /** 归一化指标值 */
        BigDecimal normalizedValue,
        /** 归一化单位 */
        String normalizedUnit,
        /** 归一化状态 */
        String normalizationStatus,
        /** 参考下限 */
        BigDecimal refLow,
        /** 参考上限 */
        BigDecimal refHigh,
        /** 文字识别置信度 */
        double confOcr,
        /** 结构置信度 */
        double confStructure,
        /** 抽取置信度 */
        double confExtraction,
        /** 归一化置信度 */
        double confNormalization,
        /** 名称置信度 */
        double confName,
        /** 数值置信度 */
        double confValue,
        /** 单位置信度 */
        double confUnit,
        /** 参考范围置信度 */
        double confRefRange,
        /** 子报告标识 */
        String subReportId,
        /** 报告时间 */
        Instant reportTime) {
}
