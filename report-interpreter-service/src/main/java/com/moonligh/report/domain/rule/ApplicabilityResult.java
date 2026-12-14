package com.moonligh.report.domain.rule;

import java.util.List;

/**
 * 适用性结果；missing 列出缺失的必要条件。
 */
public record ApplicabilityResult(
        /** 适用性 */
        ApplicabilityStatus status,
        /** 缺失条件 */
        List<RuleCondition> missing) {

    public ApplicabilityResult {
        // 复制缺失条件
        missing = List.copyOf(missing);
    }
}
