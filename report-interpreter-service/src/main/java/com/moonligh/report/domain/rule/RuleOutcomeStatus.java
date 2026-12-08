package com.moonligh.report.domain.rule;

/** 规则执行后的报告状态。 */
public enum RuleOutcomeStatus {
    /** 规则已跑完，可以继续。 */
    RULE_CHECKED,
    /** 需要人工复核。 */
    NEED_MANUAL_REVIEW,
    /** 被规则拦住。 */
    BLOCKED
}
