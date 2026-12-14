package com.moonligh.report.domain.interpret;

import java.math.BigDecimal;

import com.moonligh.report.domain.rule.ReferenceStatus;

/**
 * 解读事实：由 Java 解析与规则引擎产出的指标事实，是 Validator 的唯一真值来源。
 */
public record IndicatorFact(
        /** 指标标识 */
        String indicatorId,
        /** 规范码 */
        String canonicalCode,
        /** 指标名称 */
        String name,
        /** 指标值 */
        BigDecimal value,
        /** 单位 */
        String unit,
        /** 参考下限 */
        BigDecimal refLow,
        /** 参考上限 */
        BigDecimal refHigh,
        /** 区间状态 */
        ReferenceStatus reference,
        /** 是否危急 */
        boolean critical) {
}
