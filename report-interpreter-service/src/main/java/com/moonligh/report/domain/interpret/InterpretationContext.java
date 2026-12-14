package com.moonligh.report.domain.interpret;

import java.util.List;

/**
 * 一次解读的校验与生成上下文。safeNormalAllowed 为报告级闸门：false（身份 / 覆盖 / 规则待复核）时
 * 任何「正常」结论都不允许；为 true 时，单个指标能否说正常仍由其自身规则结论逐项校验。
 */
public record InterpretationContext(
        /** 指标事实 */
        List<IndicatorFact> facts,
        /** 可引用依据 */
        List<EvidenceItem> evidence,
        /** 是否允许说正常 */
        boolean safeNormalAllowed) {

    public InterpretationContext {
        // 事实为空时用空列表
        facts = facts == null ? List.of() : List.copyOf(facts);
        // 依据为空时用空列表
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }

    /** 是否没有可引用依据。 */
    public boolean kbEmpty() {
        // 依据列表为空则知识库为空
        return evidence.isEmpty();
    }
}
