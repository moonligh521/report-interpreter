package com.moonligh.report.domain.rule;

/** 规则必要条件（R-R10）。缺失即适用性 UNKNOWN。 */
public enum RuleCondition {
    /** 已识别成规范指标。 */
    CANONICAL,
    /** 有可用数值。 */
    VALUE,
    /** 有可用单位。 */
    UNIT,
    /** 有标本类型。 */
    SPECIMEN_TYPE,
    /** 名称、数值、单位和换算的把握都达标，不含参考区间。 */
    FIELD_CONFIDENCE,
    /** 有年龄。 */
    AGE,
    /** 有性别。 */
    SEX,
    /** 有标本时间。 */
    SPECIMEN_TIME
}
