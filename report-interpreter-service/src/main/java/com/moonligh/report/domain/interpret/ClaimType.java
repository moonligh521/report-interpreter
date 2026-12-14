package com.moonligh.report.domain.interpret;

/**
 * 解读块声明类型。
 * FACT 复述报告数据与规则判定；GUIDELINE 引用知识库依据（必须带有效 evidenceId）；
 * CRITICAL_ALERT / NOTICE / DISCLAIMER 为 Java 模板块，不由模型生成。
 */
public enum ClaimType {
    /** 复述报告数据和规则结论。 */
    FACT,
    /** 引用知识库依据。 */
    GUIDELINE,
    /** 危急提醒，由模板写出。 */
    CRITICAL_ALERT,
    /** 须知，由模板写出。 */
    NOTICE,
    /** 免责声明，由模板写出。 */
    DISCLAIMER
}
