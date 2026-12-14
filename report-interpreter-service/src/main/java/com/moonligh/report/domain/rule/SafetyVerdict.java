package com.moonligh.report.domain.rule;

/**
 * 报告级安全结论。
 * archiveBlocked：默认禁止自动归档；safeNormalAllowed：是否允许对外表述为「安全正常」；
 * blockCode：4106/4108/4109/4110，无阻断为 null。
 */
public record SafetyVerdict(
        /** 规则结论 */
        RuleOutcomeStatus status,
        /** 是否阻断归档 */
        boolean archiveBlocked,
        /** 是否允许说安全正常 */
        boolean safeNormalAllowed,
        /** 阻断码 */
        Integer blockCode) {
}
