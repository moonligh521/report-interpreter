package com.moonligh.report.api.res;

import java.math.BigDecimal;

/**
 * 结构化结果事件里的指标摘要：只含归一化后的码 / 数值 / 单位 / 区间结论，不含原文。
 */
public record IndicatorSummary(
        /** 规范指标码。 */
        String canonicalCode,
        /** 规范化后的数值。 */
        BigDecimal value,
        /** 规范化后的单位。 */
        String unit,
        /** 相对参考区间的结论。 */
        String referenceStatus,
        /** 是否判为危急。 */
        boolean critical) {
}
