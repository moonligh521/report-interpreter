package com.moonligh.report.domain.trend;

/** 趋势不可比原因码（API 原样透出，不做诊断叙述）。 */
public final class TrendIncomparableReason {

    /** 标本类型不一致。 */
    public static final String SPECIMEN_MISMATCH = "SPECIMEN_MISMATCH";
    /** 单位不能换算。 */
    public static final String UNIT_NOT_CONVERTIBLE = "UNIT_NOT_CONVERTIBLE";
    /** 缺少标本时间。 */
    public static final String MISSING_SPECIMEN_TIME = "MISSING_SPECIMEN_TIME";

    private TrendIncomparableReason() {
    }
}
