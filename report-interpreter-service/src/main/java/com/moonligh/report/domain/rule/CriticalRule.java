package com.moonligh.report.domain.rule;

import java.math.BigDecimal;
import java.util.Set;

/**
 * 一条版本化危急规则。阈值只来自规则表，绝不读取报告自带参考区间。
 */
public record CriticalRule(
        /** 规则标识 */
        String ruleId,
        /** 规则版本 */
        String version,
        /** 规范码 */
        String canonicalCode,
        /** 标本 */
        String specimenType,
        /** 单位 */
        String unit,
        /** 危急方向 */
        CriticalLevel level,
        /** 阈值 */
        BigDecimal threshold,
        /** 是否含边界 */
        boolean inclusive,
        /** 必要条件 */
        Set<RuleCondition> required) {

    public CriticalRule {
        // 复制必要条件
        required = Set.copyOf(required);
    }

    /** 数值是否触发本规则。HIGH：>= / >；LOW：<= / <。 */
    public boolean hit(BigDecimal value) {
        // 与阈值比较
        int cmp = value.compareTo(threshold);
        // 偏高按大于或大于等于判断
        if (level == CriticalLevel.HIGH) {
            // 含边界则大于等于，否则严格大于
            return inclusive ? cmp >= 0 : cmp > 0;
        }
        // 偏低则小于或小于等于
        return inclusive ? cmp <= 0 : cmp < 0;
    }
}
