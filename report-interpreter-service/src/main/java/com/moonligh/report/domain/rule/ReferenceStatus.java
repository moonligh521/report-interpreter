package com.moonligh.report.domain.rule;

/** 参考区间判定：LOW/HIGH 为超区间（≠ 危急），UNKNOWN 为无可用区间。 */
public enum ReferenceStatus {
    /** 低于参考区间，还不是危急。 */
    LOW,
    /** 处在参考区间内。 */
    NORMAL,
    /** 高于参考区间，还不是危急。 */
    HIGH,
    /** 没有可用的参考区间。 */
    UNKNOWN
}
