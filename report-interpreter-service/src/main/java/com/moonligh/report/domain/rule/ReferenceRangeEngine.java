package com.moonligh.report.domain.rule;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.moonligh.report.domain.rule.ReferenceRangeResult.ReferenceSource;

/**
 * 参考区间引擎。优先级：
 * 1. 报告原文区间，且 refRange 置信度、格式、单位均合格；
 * 2. 目录中带人群条件且匹配的规则；
 * 3. 目录中无人群条件的标准规则；
 * 4. UNKNOWN。
 * 低置信原文区间不得使用（R-R9）。
 */
public final class ReferenceRangeEngine {

    /** 原文区间可信所需的最低 refRange 置信度。 */
    public static final double MIN_REPORT_RANGE_CONFIDENCE = 0.90;

    /** 原文区间规则标识 */
    static final String REPORT_RANGE_RULE_ID = "REF-REPORT-RANGE";

    /** 目录参考区间 */
    private final List<ReferenceRangeRule> catalogRules;

    /** 默认内置标准区间（无目录注入时，兼容既有单测）。 */
    public ReferenceRangeEngine() {
        // 使用内置标准区间
        this(defaultStandardRules());
    }

    public ReferenceRangeEngine(List<ReferenceRangeRule> catalogRules) {
        // 目录为空时用空列表
        this.catalogRules = catalogRules == null ? List.of() : List.copyOf(catalogRules);
    }

    /** 按优先级判定参考区间。 */
    public ReferenceRangeResult evaluate(RuleContext ctx) {
        // 缺数值或单位则无法判定
        if (ctx.value() == null || ctx.unit() == null) {
            // 返回未知区间
            return unknown(RuleSetVersion.CURRENT);
        }
        // 原文区间可用则优先采用
        if (reportRangeUsable(ctx)) {
            // 取原文区间
            ReferenceRangeEvidence r = ctx.referenceRangeEvidence();
            // 用原文上下限比较
            return compare(
                    ctx.value(), r.low(), r.high(), ReferenceSource.REPORT_RANGE,
                    REPORT_RANGE_RULE_ID, RuleSetVersion.CURRENT);
        }
        // 找带人群条件的目录规则
        ReferenceRangeRule stratified = firstMatch(ctx, true);
        // 命中分层规则则采用
        if (stratified != null) {
            // 用分层规则比较
            return compare(
                    ctx.value(), stratified.low(), stratified.high(), ReferenceSource.BUILT_IN_STANDARD,
                    stratified.ruleId(), stratified.version());
        }
        // 找无人群条件的标准规则
        ReferenceRangeRule standard = firstMatch(ctx, false);
        // 命中标准规则则采用
        if (standard != null) {
            // 用标准规则比较
            return compare(
                    ctx.value(), standard.low(), standard.high(), ReferenceSource.BUILT_IN_STANDARD,
                    standard.ruleId(), standard.version());
        }
        // 没有规则则返回未知
        return unknown(RuleSetVersion.CURRENT);
    }

    /** 原文区间可信：置信度达标、上下限完整且 0<=low&lt;high、区间单位与规范化单位一致。 */
    static boolean reportRangeUsable(RuleContext ctx) {
        // 取原文区间证据
        ReferenceRangeEvidence r = ctx.referenceRangeEvidence();
        // 缺失或置信度不够则不可用
        if (r == null || r.confidence() < MIN_REPORT_RANGE_CONFIDENCE) {
            // 区间不可用
            return false;
        }
        // 上下限不完整或顺序不对则不可用
        if (r.low() == null || r.high() == null || r.low().signum() < 0 || r.low().compareTo(r.high()) >= 0) {
            // 上下限不可用
            return false;
        }
        // 区间单位须与规范化单位一致
        return r.unit() != null && r.unit().trim().equalsIgnoreCase(ctx.unit());
    }

    /** 找第一条编码匹配且人群条件符合的规则。 */
    private ReferenceRangeRule firstMatch(RuleContext ctx, boolean requireDemographics) {
        // 按目录顺序找
        for (ReferenceRangeRule rule : catalogRules) {
            // 规则是否带人群条件
            boolean hasDemo = rule.minAgeInclusive() != null
                    || rule.maxAgeExclusive() != null
                    || rule.sex() != null;
            // 人群条件要求不符则跳过
            if (requireDemographics != hasDemo) {
                // 跳过这条规则
                continue;
            }
            // 规范码、标本或单位不符则跳过
            if (!codeMatch(rule, ctx)) {
                // 跳过编码不符的规则
                continue;
            }
            // 年龄或性别不符则跳过
            if (requireDemographics && !rule.matchesDemographics(ctx.age(), ctx.sex())) {
                // 跳过人口学不符的规则
                continue;
            }
            // 返回命中的规则
            return rule;
        }
        // 没有命中
        return null;
    }

    /** 规范码、标本和单位是否一致。 */
    private static boolean codeMatch(ReferenceRangeRule rule, RuleContext ctx) {
        // 三项都一致才算匹配
        return rule.canonicalCode().equals(ctx.canonicalCode())
                && rule.specimenType().equalsIgnoreCase(ctx.specimenType())
                && rule.unit().equalsIgnoreCase(ctx.unit());
    }

    /** 用上下限比较数值。 */
    private static ReferenceRangeResult compare(
            BigDecimal value, BigDecimal low, BigDecimal high, ReferenceSource source,
            String ruleId, String ruleVersion) {
        // 低于下限为低，高于上限为高，否则正常
        ReferenceStatus status = value.compareTo(low) < 0
                ? ReferenceStatus.LOW
                : value.compareTo(high) > 0 ? ReferenceStatus.HIGH : ReferenceStatus.NORMAL;
        // 返回区间结果
        return new ReferenceRangeResult(status, source, low, high, ruleId, ruleVersion);
    }

    /** 没有可用区间时的结果。 */
    private static ReferenceRangeResult unknown(String ruleVersion) {
        // 返回未知区间
        return new ReferenceRangeResult(
                ReferenceStatus.UNKNOWN, ReferenceSource.NONE, null, null, null, ruleVersion);
    }

    /** 内置血清钾和钠的标准区间。 */
    static List<ReferenceRangeRule> defaultStandardRules() {
        // 准备规则列表
        List<ReferenceRangeRule> rules = new ArrayList<>();
        // 写入血清钾标准区间
        rules.add(new ReferenceRangeRule(
                "REF-STD-K", RuleSetVersion.CURRENT, "K", "SERUM", "mmol/L",
                new BigDecimal("3.5"), new BigDecimal("5.3"), null, null, null));
        // 写入血清钠标准区间
        rules.add(new ReferenceRangeRule(
                "REF-STD-NA", RuleSetVersion.CURRENT, "NA", "SERUM", "mmol/L",
                new BigDecimal("135"), new BigDecimal("145"), null, null, null));
        // 返回不可变副本
        return List.copyOf(rules);
    }
}
