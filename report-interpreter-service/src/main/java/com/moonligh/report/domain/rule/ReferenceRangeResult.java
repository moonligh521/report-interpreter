package com.moonligh.report.domain.rule;

import java.math.BigDecimal;

/**
 * 参考区间结果（≠ CriticalValueResult ≠ 解读）。source 说明区间来源。
 */
public record ReferenceRangeResult(
        /** 区间状态 */
        ReferenceStatus status,
        /** 区间来源 */
        ReferenceSource source,
        /** 参考下限 */
        BigDecimal low,
        /** 参考上限 */
        BigDecimal high,
        /** 规则标识 */
        String ruleId,
        /** 规则版本 */
        String ruleVersion) {

    /** 区间来源，按优先级：原文可信区间 → 内置标准区间 → 无。 */
    public enum ReferenceSource {
        /** 报告原文上可信的区间。 */
        REPORT_RANGE,
        /** 系统内置的标准区间。 */
        BUILT_IN_STANDARD,
        /** 没有可用区间。 */
        NONE
    }
}
