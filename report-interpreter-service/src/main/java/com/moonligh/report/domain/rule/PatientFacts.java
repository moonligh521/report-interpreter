package com.moonligh.report.domain.rule;

/**
 * 规则可用的人群事实（经 {@link PatientFactsPort}；身份失败或缺字段时使用 UNKNOWN）。
 * 病情主数据不在此对象；归 clinical-record / HIS。
 */
public record PatientFacts(
        /** 年龄，岁 */
        Integer age,
        /** 性别 */
        String sex,
        /** 妊娠状态 */
        String pregnancyStatus) {

    /** 未知人群事实 */
    public static final PatientFacts UNKNOWN = new PatientFacts(null, null, null);
}
