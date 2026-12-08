package com.moonligh.report.api.res;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 指标：raw 与 normalized 双轨，normalized 不得覆盖 raw。
 * subReportId / reportTime 为体检册等多类型可选归属字段。
 */
public record IndicatorDto(
        /** 指标编号。 */
        String indicatorId,
        /** 报告上的原始名称。 */
        String rawName,
        /** 报告上的原始数值。 */
        String rawValue,
        /** 报告上的原始单位。 */
        String rawUnit,
        /** 规范指标码。 */
        String canonicalCode,
        /** 标本类型。 */
        String specimenType,
        /** 规范化后的数值，不覆盖原文。 */
        BigDecimal normalizedValue,
        /** 规范化后的单位。 */
        String normalizedUnit,
        /** 规范化是否成功。 */
        String normalizationStatus,
        /** 参考区间下限。 */
        BigDecimal refLow,
        /** 参考区间上限。 */
        BigDecimal refHigh,
        /** 分层与字段置信度。 */
        FieldConfidence confidence,
        /** 原文定位。 */
        SourceEvidence evidence,
        /** 所属子报告；检验单可空。 */
        String subReportId,
        /** 该项的报告时间。 */
        Instant reportTime) {
}
