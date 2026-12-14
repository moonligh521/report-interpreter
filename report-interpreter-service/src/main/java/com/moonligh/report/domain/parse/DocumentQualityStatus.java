package com.moonligh.report.domain.parse;

/**
 * 文档级质量门禁结论。仅 PASSED 可 active 并触发规则链。
 */
public enum DocumentQualityStatus {
    /** 质量达标，可以生效并进入规则。 */
    PASSED,
    /** 需要人工看过再决定。 */
    NEED_MANUAL_REVIEW,
    /** 质量不达标。 */
    FAILED
}
