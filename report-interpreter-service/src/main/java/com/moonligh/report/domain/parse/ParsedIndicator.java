package com.moonligh.report.domain.parse;

import java.math.BigDecimal;
import java.time.Instant;

import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.SourceEvidence;

/**
 * 解析出的单个指标。raw* 为原文抄录，normalized* 为规范化结果，二者互不覆盖。
 * subReportId / reportTime 为体检册等可选归属。
 */
public record ParsedIndicator(
        /** 原始名称 */
        String rawName,
        /** 原始值 */
        String rawValue,
        /** 原始单位 */
        String rawUnit,
        /** 标准码 */
        String canonicalCode,
        /** 标本 */
        String specimenType,
        /** 指标值 */
        BigDecimal normalizedValue,
        /** 标准单位 */
        String normalizedUnit,
        /** 换算状态 */
        String normalizationStatus,
        /** 参考下限 */
        BigDecimal refLow,
        /** 参考上限 */
        BigDecimal refHigh,
        /** 置信度 */
        FieldConfidence confidence,
        /** 原文位置 */
        SourceEvidence evidence,
        /** 子报告标识 */
        String subReportId,
        /** 子报告时间 */
        Instant reportTime) {

    /** LAB_PANEL 等无子报告归属时的便捷构造。 */
    public ParsedIndicator(
            String rawName,
            String rawValue,
            String rawUnit,
            String canonicalCode,
            String specimenType,
            BigDecimal normalizedValue,
            String normalizedUnit,
            String normalizationStatus,
            BigDecimal refLow,
            BigDecimal refHigh,
            FieldConfidence confidence,
            SourceEvidence evidence) {
        // 子报告标识和时间为空
        this(
                rawName, rawValue, rawUnit, canonicalCode, specimenType, normalizedValue, normalizedUnit,
                normalizationStatus, refLow, refHigh, confidence, evidence, null, null);
    }
}
