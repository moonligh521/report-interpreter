package com.moonligh.report.domain.rule;

import java.util.List;

/**
 * 危急值引擎：只依赖规则表与已通过适用性检查的上下文，不使用报告参考区间，也不依赖 RAG/LLM。
 */
public final class CriticalValueEngine {

    /** 危急规则表 */
    private final CriticalRuleTable table;

    public CriticalValueEngine(CriticalRuleTable table) {
        // 保存规则表
        this.table = table;
    }

    /** 返回危急规则表。 */
    public CriticalRuleTable table() {
        // 返回规则表
        return table;
    }

    /** 判定。适用性 UNKNOWN 直接得 UNKNOWN，绝不降级成 NOT_CRITICAL。 */
    public CriticalValueResult evaluate(RuleContext ctx, ApplicabilityResult applicability) {
        // 取出该规范码的规则
        List<CriticalRule> rules = table.rulesFor(ctx.canonicalCode());
        // 按适用性给出危急结论
        return switch (applicability.status()) {
            // 无规则
            case NOT_REQUIRED -> new CriticalValueResult(CriticalStatus.NO_RULE, null, null, RuleSetVersion.CURRENT);
            // 条件不足，保持未知
            case UNKNOWN -> new CriticalValueResult(CriticalStatus.UNKNOWN, null, null, RuleSetVersion.CURRENT);
            // 条件齐了再比阈值
            case APPLICABLE -> judge(ctx, rules);
            // 没写明的适用性拒绝
            default -> throw new IllegalStateException("未处理的适用性");
        };
    }

    /** 数值是否触发任一危急规则。 */
    private static CriticalValueResult judge(RuleContext ctx, List<CriticalRule> rules) {
        // 逐条规则看是否命中
        for (CriticalRule rule : rules) {
            // 命中阈值则为危急
            if (rule.hit(ctx.value())) {
                // 返回危急
                return new CriticalValueResult(CriticalStatus.CRITICAL, rule.level(), rule.ruleId(), rule.version());
            }
        }
        // 取第一条规则记下版本
        CriticalRule first = rules.get(0);
        // 返回未达危急
        return new CriticalValueResult(CriticalStatus.NOT_CRITICAL, null, first.ruleId(), first.version());
    }
}
