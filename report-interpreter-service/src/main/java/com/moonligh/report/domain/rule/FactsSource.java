package com.moonligh.report.domain.rule;

/**
 * 人口学来源（审计用）。IDENTITY_FAILED 表示身份调用失败后降级为 UNKNOWN。
 */
public enum FactsSource {
    /** 测试或占位的人口学。 */
    FAKE,
    /** 来自身份主数据。 */
    IDENTITY,
    /** 身份服务调用失败，降级为未知。 */
    IDENTITY_FAILED,
    /** 没有可用的人口学。 */
    NONE
}
