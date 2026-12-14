package com.moonligh.report.domain.interpret;

import java.math.BigDecimal;
import java.util.List;

import com.moonligh.report.domain.rule.ReferenceStatus;

/**
 * 受控模板：解读文本只由这些模板拼装，措辞固定、无诊断词、无指南口吻（除非带有效依据）。
 * 所有模板产物都必须能通过 {@link InterpretationValidator}（测试保证）。
 */
public final class InterpretationTemplates {

    /** 免责声明 */
    public static final String DISCLAIMER = "本解读仅复述检验数据与规则判定，供参考，不能替代医生面诊。";
    /** 知识库降级说明 */
    public static final String DEGRADE_NOTICE =
            "当前知识库暂无可引用的依据，以下内容仅复述报告数据与规则判定结果，不引用外部资料。";
    /** 待复核说明 */
    public static final String PENDING_REVIEW_NOTICE = "本报告的规则判定尚待人工复核，暂不下结论。";

    private InterpretationTemplates() {
    }

    /** 报告事实块文本（模型模板与 Validator 的口径一致）。 */
    public static String factText(IndicatorFact f, boolean safeNormalAllowed) {
        // 拼指标名、数值和单位
        String head = f.name() + " 检测值 " + num(f.value()) + " " + unitOf(f);
        // 拼参考范围
        String range = rangeOf(f);
        // 危急则提示立即就医
        if (f.critical()) {
            // 返回危急措辞
            return head + "，达到危急值水平，请立即联系医生或前往急诊处理。";
        }
        // 按区间状态套模板
        return switch (f.reference()) {
            // 高于参考范围
            case HIGH -> head + "，高于参考范围" + range + "。";
            // 低于参考范围
            case LOW -> head + "，低于参考范围" + range + "。";
            // 允许说正常才写范围内，否则待复核
            case NORMAL -> safeNormalAllowed
                    ? head + "，处于参考范围内" + range + "。"
                    : head + "，本次结果的判定待人工复核，暂不下结论。";
            // 无区间则不下高低结论
            case UNKNOWN -> head + "，缺少可用的参考范围，暂不判定高低。";
            // 没写明的区间状态拒绝
            default -> throw new IllegalStateException("未处理的参考区间状态");
        };
    }

    /** 按事实给出结构化声明。 */
    public static ClaimedStatus claimedStatusOf(IndicatorFact f, boolean safeNormalAllowed) {
        // 危急优先于区间高低
        if (f.critical()) {
            // 声明为危急
            return ClaimedStatus.CRITICAL;
        }
        // 按区间状态声明
        return switch (f.reference()) {
            // 声明偏高
            case HIGH -> ClaimedStatus.HIGH;
            // 声明偏低
            case LOW -> ClaimedStatus.LOW;
            // 允许才声明正常
            case NORMAL -> safeNormalAllowed ? ClaimedStatus.NORMAL : ClaimedStatus.NONE;
            // 无区间则不声明
            case UNKNOWN -> ClaimedStatus.NONE;
            // 没写明的区间状态拒绝
            default -> throw new IllegalStateException("未处理的参考区间状态");
        };
    }

    /** 纠正 / 重解析后当前版本不再危急，但已登记的危急事件不撤销，仍须提示。 */
    public static String historicalCriticalNotice(String canonicalCode) {
        // 返回历史危急仍有效的提示
        return "本报告曾登记 " + canonicalCode + " 的危急值事件，该事件不会因解析更正而撤销，请与医生核实。";
    }

    /** 拼一条资料引用。 */
    public static String guidelineText(EvidenceItem e) {
        // 返回标题和摘录
        return "参考资料《" + e.title() + "》：" + e.snippet();
    }

    /** 拼危急提醒。 */
    public static String criticalAlertText(IndicatorFact f) {
        // 返回危急提醒
        return "危急值提醒：" + f.name() + " 检测值 " + num(f.value()) + " " + unitOf(f)
                + " 达到危急值水平，请立即联系医生或前往急诊处理。";
    }

    /** 去掉末尾多余的零后输出数值。 */
    public static String num(BigDecimal v) {
        // 去掉末尾零
        BigDecimal s = v.stripTrailingZeros();
        // 输出普通小数字符串
        return s.toPlainString();
    }

    /** 单位为空时用空串。 */
    private static String unitOf(IndicatorFact f) {
        // 返回单位或空串
        return f.unit() == null ? "" : f.unit();
    }

    /** 上下限齐全才拼出参考范围。 */
    private static String rangeOf(IndicatorFact f) {
        // 缺上下限则不写范围
        if (f.refLow() == null || f.refHigh() == null) {
            // 返回空范围
            return "";
        }
        // 返回带单位的参考范围
        return "（" + num(f.refLow()) + "–" + num(f.refHigh()) + " " + unitOf(f) + "）";
    }

    /** 方便测试：事实是否会被模板表述为「处于范围内」。 */
    public static boolean saysWithinRange(IndicatorFact f, boolean safeNormalAllowed) {
        // 非危急、区间正常且允许说正常
        return !f.critical() && f.reference() == ReferenceStatus.NORMAL && safeNormalAllowed;
    }

    /** 与事实相关联的依据（按指标码）。 */
    public static List<EvidenceItem> evidenceFor(InterpretationContext ctx, IndicatorFact f) {
        // 留下同一规范码的依据
        return ctx.evidence().stream()
                .filter(e -> f.canonicalCode() != null && f.canonicalCode().equals(e.indicatorCode()))
                .toList();
    }
}
