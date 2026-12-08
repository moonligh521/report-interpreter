package com.moonligh.report.domain.interpret;

/**
 * 解读块对某指标状态的结构化声明，由 Validator 与 Java 规则结论逐项比对。
 */
public enum ClaimedStatus {
    /** 声称处在参考范围内。 */
    NORMAL,
    /** 声称高于参考区间。 */
    HIGH,
    /** 声称低于参考区间。 */
    LOW,
    /** 声称达到危急。 */
    CRITICAL,
    /** 不对指标状态下结论。 */
    NONE
}
