package com.moonligh.report.domain.rule;

/** 规则适用性：APPLICABLE 可判定；UNKNOWN 必要条件缺失；NOT_REQUIRED 该指标没有危急规则。 */
public enum ApplicabilityStatus {
    /** 条件齐了，可以判定。 */
    APPLICABLE,
    /** 缺必要条件，不能下结论。 */
    UNKNOWN,
    /** 这项没有危急规则。 */
    NOT_REQUIRED
}
