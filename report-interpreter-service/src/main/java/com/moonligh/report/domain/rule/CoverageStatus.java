package com.moonligh.report.domain.rule;

/** 危急覆盖状态。 */
public enum CoverageStatus {
    /** 该看的页都处理了，没有漏项。 */
    COMPLETE,
    /** 有失败页或没认出来的内容。 */
    PARTIAL,
    /** 还判断不了有没有盖全。 */
    UNKNOWN
}
