package com.moonligh.report.domain.rule;

/** 报告身份与期望就诊人的一致性状态。 */
public enum IdentityStatus {
    /** 与期望就诊人相符。 */
    MATCHED,
    /** 报告上缺少能比对的身份信息。 */
    MISSING,
    /** 与期望就诊人不一致。 */
    CONFLICT
}
