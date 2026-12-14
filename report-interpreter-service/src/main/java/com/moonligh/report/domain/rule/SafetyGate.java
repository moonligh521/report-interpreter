package com.moonligh.report.domain.rule;

import java.util.ArrayList;
import java.util.List;

import com.moonligh.consult.framework.ErrorCode;

/**
 * 适用性与安全闸门。
 * <ul>
 *   <li>{@link #applicability}：必要条件缺失 → UNKNOWN，绝不当作 NOT_CRITICAL</li>
 *   <li>{@link #verdict}：身份 / 覆盖 / 规则结果汇总成报告级结论，决定状态、阻断归档与「安全正常」资格</li>
 * </ul>
 */
public final class SafetyGate {

    /** 关键字段（name/value/unit/normalization）最低置信度。 */
    public static final double MIN_FIELD_CONFIDENCE = 0.90;

    /** 查危急规则的必要条件是否齐。 */
    public ApplicabilityResult applicability(RuleContext ctx, List<CriticalRule> rules) {
        // 没有危急规则则不必判定
        if (rules.isEmpty()) {
            // 返回无需判定
            return new ApplicabilityResult(ApplicabilityStatus.NOT_REQUIRED, List.of());
        }
        // 收集缺失条件
        List<RuleCondition> missing = new ArrayList<>();
        // 逐条规则检查
        for (CriticalRule rule : rules) {
            // 逐个必要条件
            for (RuleCondition c : rule.required()) {
                // 尚未记录且未满足则记下
                if (!missing.contains(c) && !satisfied(c, ctx, rule)) {
                    // 写入缺失条件
                    missing.add(c);
                }
            }
        }
        // 缺条件则为未知，否则可判定
        return new ApplicabilityResult(
                missing.isEmpty() ? ApplicabilityStatus.APPLICABLE : ApplicabilityStatus.UNKNOWN, missing);
    }

    /** 该必要条件在当前上下文是否满足。 */
    private static boolean satisfied(RuleCondition c, RuleContext ctx, CriticalRule rule) {
        // 按条件种类核对
        return switch (c) {
            // 规范码与规则一致
            case CANONICAL -> ctx.canonicalCode() != null && ctx.canonicalCode().equals(rule.canonicalCode());
            // 有数值
            case VALUE -> ctx.value() != null;
            // 单位与规则一致
            case UNIT -> ctx.unit() != null && ctx.unit().equalsIgnoreCase(rule.unit());
            // 标本与规则一致
            case SPECIMEN_TYPE -> ctx.specimenType() != null && ctx.specimenType().equalsIgnoreCase(rule.specimenType());
            // 关键字段置信度达标
            case FIELD_CONFIDENCE -> fieldConfidenceOk(ctx);
            // 有年龄
            case AGE -> ctx.age() != null;
            // 有性别
            case SEX -> ctx.sex() != null && !ctx.sex().isBlank();
            // 有标本时间
            case SPECIMEN_TIME -> ctx.specimenTime() != null;
            // 没写明的条件拒绝
            default -> throw new IllegalStateException("未处理的规则条件");
        };
    }

    /** 危急判定只看 name/value/unit/normalization，不看 refRange（原文区间不参与 P0 判定）。 */
    private static boolean fieldConfidenceOk(RuleContext ctx) {
        // 取字段置信度
        var f = ctx.fieldConfidence();
        // 没有置信度则不达标
        if (f == null) {
            // 置信度缺失
            return false;
        }
        // 取名称、数值、单位和换算中的最低置信度
        double min = Math.min(Math.min(f.name(), f.value()), Math.min(f.unit(), f.normalization()));
        // 最低置信度达到门槛才算达标
        return min >= MIN_FIELD_CONFIDENCE;
    }

    /** 汇总身份、覆盖和指标结果。 */
    public SafetyVerdict verdict(
            IdentityCheckResult identity, CriticalCoverageResult coverage, List<IndicatorOutcome> outcomes) {
        // 身份未吻合或覆盖未知则阻断归档
        boolean archiveBlocked = identity.status() != IdentityStatus.MATCHED
                || coverage.status() == CoverageStatus.UNKNOWN;
        // 身份吻合、覆盖完整且指标都安全才允许说正常
        boolean safeNormal = identity.status() == IdentityStatus.MATCHED
                && coverage.status() == CoverageStatus.COMPLETE
                && outcomes.stream().allMatch(SafetyGate::indicatorSafe);

        // 身份冲突则阻断
        if (identity.status() == IdentityStatus.CONFLICT) {
            // 返回阻断结论
            return new SafetyVerdict(RuleOutcomeStatus.BLOCKED, true, false, ErrorCode.REPORT_IDENTITY_CONFLICT.getCode());
        }
        // 身份缺失则待复核
        if (identity.status() == IdentityStatus.MISSING) {
            // 返回待复核
            return new SafetyVerdict(
                    RuleOutcomeStatus.NEED_MANUAL_REVIEW, true, false, ErrorCode.REPORT_IDENTITY_MISSING.getCode());
        }
        // 覆盖未知则待复核
        if (coverage.status() == CoverageStatus.UNKNOWN) {
            // 返回覆盖未知的待复核
            return new SafetyVerdict(
                    RuleOutcomeStatus.NEED_MANUAL_REVIEW, archiveBlocked, false,
                    ErrorCode.REPORT_CRITICAL_COVERAGE_UNKNOWN.getCode());
        }
        // 是否有危急结论未知的指标
        boolean criticalUnknown = outcomes.stream().anyMatch(o -> o.critical().status() == CriticalStatus.UNKNOWN);
        // 覆盖不全或危急未知则待复核
        if (coverage.status() == CoverageStatus.PARTIAL || criticalUnknown) {
            // 返回待人工复核
            return new SafetyVerdict(
                    RuleOutcomeStatus.NEED_MANUAL_REVIEW, archiveBlocked, false,
                    ErrorCode.REPORT_RULE_PENDING_REVIEW.getCode());
        }
        // 返回规则已核对
        return new SafetyVerdict(RuleOutcomeStatus.RULE_CHECKED, archiveBlocked, safeNormal, null);
    }

    /** 指标可被表述为正常：区间判定 NORMAL 且危急判定不是 CRITICAL / UNKNOWN。 */
    private static boolean indicatorSafe(IndicatorOutcome o) {
        // 区间正常，且危急状态不是危急或未知
        return o.reference().status() == ReferenceStatus.NORMAL
                && o.critical().status() != CriticalStatus.CRITICAL
                && o.critical().status() != CriticalStatus.UNKNOWN;
    }
}
