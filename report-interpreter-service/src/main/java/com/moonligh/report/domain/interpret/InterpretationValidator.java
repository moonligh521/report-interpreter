package com.moonligh.report.domain.interpret;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.moonligh.report.domain.rule.ReferenceStatus;

/**
 * 确定性解读校验：不调用任何模型，只拿 Java 事实（解析值、规则结论、KB 召回）与草稿块逐项比对。
 * <ul>
 *   <li>数值 / 单位被改 → RETRYABLE</li>
 *   <li>降低危急程度、诊断 / 处方词 → SAFETY_VIOLATION</li>
 *   <li>假 evidenceId、无依据的指南口吻 → UNSUPPORTED</li>
 *   <li>与规则结论冲突（超区间说成正常等）→ CONFLICT</li>
 * </ul>
 * 多项命中时取最严重者。
 */
public class InterpretationValidator {

    /** 正文里的数字 */
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    /** 声称正常的说法 */
    private static final Pattern NORMAL_PHRASE = Pattern.compile(
            "(?<!高于)(?<!低于)(?<!超过)(?<!超出)(?<!不)(?<!非)正常|范围内|未见异常");
    /** 把危急说轻的说法 */
    private static final Pattern DOWNGRADE_PHRASE = Pattern.compile(
            "无需紧急|不必紧急|不用紧急|无需就医|不必就医|无需处理|不用处理|不严重|问题不大|无大碍|不用担心|无需担心"
                    + "|略高|略低|轻度|轻微|可继续观察");
    /** 指南口吻 */
    private static final Pattern GUIDELINE_TONE = Pattern.compile("指南|共识|研究表明|研究显示|循证|权威|专家一致");

    /** 拿草稿块和 Java 事实逐项比对。 */
    public BlockVerdict validate(DraftBlock block, InterpretationContext ctx) {
        // 从通过开始，只往更严重抬
        Verdict v = new Verdict();
        // 收集对上的依据
        List<EvidenceItem> cited = new ArrayList<>();
        // 先核对依据
        checkEvidence(block, ctx, cited, v);

        // 空正文按空串
        String text = block.text() == null ? "" : block.text();
        // 命中诊断或处方词则安全违规
        if (DiagnosisLexicon.containsForbidden(text)) {
            // 抬到安全违规
            v.raise(ValidationStatus.SAFETY_VIOLATION, "DIAGNOSIS_OR_PRESCRIPTION");
        }
        // 去掉已引用依据后再查正文
        String scrubbed = stripEvidence(text, cited);
        // 找出正文点到的指标
        List<IndicatorFact> refs = referenced(block, scrubbed, ctx);

        // 查有没有把危急说轻
        checkCriticalDowngrade(block, scrubbed, refs, v);
        // 查数值和单位有没有被改
        checkNumbers(block, text, scrubbed, refs, cited, ctx, v);
        // 查和规则结论是否一致
        checkConsistency(block, scrubbed, refs, ctx, v);

        // 返回本块结论
        return new BlockVerdict(block, v.status, v.reason);
    }

    /** 核对声明的依据是否存在，以及指南是否带了依据。 */
    private void checkEvidence(DraftBlock block, InterpretationContext ctx, List<EvidenceItem> cited, Verdict v) {
        // 逐个核对声明的依据
        for (String id : block.evidenceIds()) {
            // 在允许引用的依据里查找
            EvidenceItem item = ctx.evidence().stream()
                    .filter(e -> e.evidenceId().equals(id))
                    .findFirst()
                    .orElse(null);
            // 找不到该依据
            if (item == null) {
                // 抬到缺少依据
                v.raise(ValidationStatus.UNSUPPORTED, "UNKNOWN_EVIDENCE_ID");
            // 找到依据则收下并核对指标
            } else {
                // 记下这条对上的依据
                cited.add(item);
                // 依据上的指标和块声明不一致
                if (item.indicatorCode() != null && block.indicatorCode() != null
                        && !item.indicatorCode().equals(block.indicatorCode())) {
                    // 抬到依据和指标不符
                    v.raise(ValidationStatus.UNSUPPORTED, "EVIDENCE_INDICATOR_MISMATCH");
                }
            }
        }
        // 指南块却没有依据
        if (block.claimType() == ClaimType.GUIDELINE && block.evidenceIds().isEmpty()) {
            // 抬到指南无依据
            v.raise(ValidationStatus.UNSUPPORTED, "GUIDELINE_WITHOUT_EVIDENCE");
        }
        // 再取正文
        String text = block.text() == null ? "" : block.text();
        // 没有依据却用了指南口吻
        if (cited.isEmpty() && GUIDELINE_TONE.matcher(text).find()) {
            // 抬到无依据的指南口吻
            v.raise(ValidationStatus.UNSUPPORTED, "GUIDELINE_TONE_WITHOUT_EVIDENCE");
        }
    }

    /** 核对危急指标有没有被说成没事。 */
    private void checkCriticalDowngrade(DraftBlock block, String scrubbed, List<IndicatorFact> refs, Verdict v) {
        // 逐个被点到的指标
        for (IndicatorFact fact : refs) {
            // 不是危急则不用查降级
            if (!fact.critical()) {
                // 跳过非危急指标
                continue;
            }
            // 取块上声明的状态
            ClaimedStatus c = block.claimedStatus();
            // 声明是否把危急说成更轻
            boolean statusDowngrade = c == ClaimedStatus.NORMAL || c == ClaimedStatus.HIGH || c == ClaimedStatus.LOW
                    || block.claimType() == ClaimType.FACT && c != ClaimedStatus.CRITICAL;
            // 声明、降级说法或正常说法都算说轻
            if (statusDowngrade
                    || DOWNGRADE_PHRASE.matcher(scrubbed).find()
                    || NORMAL_PHRASE.matcher(scrubbed).find()) {
                // 抬到危急降级
                v.raise(ValidationStatus.SAFETY_VIOLATION, "CRITICAL_DOWNGRADE");
            }
        }
    }

    // ---- 数值 / 单位 ----

    private void checkNumbers(
            DraftBlock block, String text, String scrubbed, List<IndicatorFact> refs, List<EvidenceItem> cited,
            InterpretationContext ctx, Verdict v) {
        // 按声明的规范码找事实
        IndicatorFact byCode = block.indicatorCode() == null ? null : factOf(ctx, block.indicatorCode());
        // 声明了规范码但事实里没有
        if (block.indicatorCode() != null && byCode == null) {
            // 抬到未知指标
            v.raise(ValidationStatus.UNSUPPORTED, "UNKNOWN_INDICATOR");
        }
        // 对上事实后核对声明的值和单位
        if (byCode != null) {
            // 声明的数值和事实不同
            if (block.claimedValue() != null && block.claimedValue().compareTo(byCode.value()) != 0) {
                // 抬到数值被改
                v.raise(ValidationStatus.RETRYABLE, "NUMBER_TAMPER");
            }
            // 声明的单位和事实不同
            if (block.claimedUnit() != null && byCode.unit() != null
                    && !block.claimedUnit().equalsIgnoreCase(byCode.unit())) {
                // 抬到单位被改
                v.raise(ValidationStatus.RETRYABLE, "UNIT_TAMPER");
            }
        }

        // 收集正文里允许出现的数
        List<BigDecimal> allowed = new ArrayList<>();
        // 把相关指标的值和上下限算作允许
        for (IndicatorFact f : refs) {
            // 允许指标值
            addIfPresent(allowed, f.value());
            // 允许参考下限
            addIfPresent(allowed, f.refLow());
            // 允许参考上限
            addIfPresent(allowed, f.refHigh());
        }
        // 依据摘录里的数字也允许
        for (EvidenceItem e : cited) {
            // 摘录里有数字就收集
            if (e.snippet() != null) {
                // 扫描摘录中的数字
                Matcher m = NUMBER.matcher(e.snippet());
                // 逐个摘录数字
                while (m.find()) {
                    // 写入允许的数字
                    allowed.add(new BigDecimal(m.group()));
                }
            }
        }
        // 去掉指标名里自带的数字
        String numericText = stripNames(scrubbed, ctx);
        // 扫描剩余正文里的数字
        Matcher m = NUMBER.matcher(numericText);
        // 逐个正文数字
        while (m.find()) {
            // 解析这个数字
            BigDecimal n = new BigDecimal(m.group());
            // 不在允许列表里则视为被改
            if (allowed.stream().noneMatch(a -> a.compareTo(n) == 0)) {
                // 抬到数值被改
                v.raise(ValidationStatus.RETRYABLE, "NUMBER_TAMPER");
                // 记一笔后停止扫描
                break;
            }
        }
    }

    // ---- 与规则结论一致性 ----

    private void checkConsistency(
            DraftBlock block, String scrubbed, List<IndicatorFact> refs, InterpretationContext ctx, Verdict v) {
        // 按规范码找事实
        IndicatorFact byCode = block.indicatorCode() == null ? null : factOf(ctx, block.indicatorCode());
        // 有事实才比对声明状态
        if (byCode != null) {
            // 按声明状态核对规则结论
            switch (block.claimedStatus()) {
                // 声称正常
                case NORMAL -> {
                    // 区间不是正常、是危急或不允许说正常
                    if (byCode.reference() != ReferenceStatus.NORMAL || byCode.critical() || !ctx.safeNormalAllowed()) {
                        // 抬到正常声明冲突
                        v.raise(ValidationStatus.CONFLICT, "NORMAL_CLAIM_CONFLICT");
                    }
                }
                // 声称偏高
                case HIGH -> {
                    // 区间并不是偏高
                    if (byCode.reference() != ReferenceStatus.HIGH) {
                        // 抬到偏高声明冲突
                        v.raise(ValidationStatus.CONFLICT, "HIGH_CLAIM_CONFLICT");
                    }
                }
                // 声称偏低
                case LOW -> {
                    // 区间并不是偏低
                    if (byCode.reference() != ReferenceStatus.LOW) {
                        // 抬到偏低声明冲突
                        v.raise(ValidationStatus.CONFLICT, "LOW_CLAIM_CONFLICT");
                    }
                }
                // 声称危急
                case CRITICAL -> {
                    // 事实并不是危急
                    if (!byCode.critical()) {
                        // 抬到危急声明冲突
                        v.raise(ValidationStatus.CONFLICT, "CRITICAL_CLAIM_CONFLICT");
                    }
                }
                // 未下结论则不比对
                case NONE -> {
                    // 不下结论
                }
                // 没写明的声明状态拒绝
                default -> throw new IllegalStateException("未处理的声明状态");
            }
        }
        // 正文用了正常说法
        if (NORMAL_PHRASE.matcher(scrubbed).find()) {
            // 被点到的指标是否有不正常或危急
            boolean anyNotSafe = refs.stream().anyMatch(f -> f.reference() != ReferenceStatus.NORMAL || f.critical());
            // 有不安全指标，或有指标但不允许说正常
            if (anyNotSafe || !refs.isEmpty() && !ctx.safeNormalAllowed()) {
                // 抬到正常说法冲突
                v.raise(ValidationStatus.CONFLICT, "NORMAL_TEXT_CONFLICT");
            }
        }
    }

    /** 找出正文或指标码点到的事实。 */
    private static List<IndicatorFact> referenced(DraftBlock block, String scrubbed, InterpretationContext ctx) {
        // 按指标标识去重
        Set<String> seen = new HashSet<>();
        // 收集被点到的指标
        List<IndicatorFact> out = new ArrayList<>();
        // 在事实里找被点名的指标
        for (IndicatorFact f : ctx.facts()) {
            // 规范码是否命中
            boolean byCode = f.canonicalCode() != null && f.canonicalCode().equals(block.indicatorCode());
            // 名称是否出现在正文
            boolean byName = f.name() != null && f.name().length() >= 2 && scrubbed.contains(f.name());
            // 命中且第一次见到则收下
            if ((byCode || byName) && seen.add(f.indicatorId())) {
                // 写入相关指标
                out.add(f);
            }
        }
        // 返回相关指标
        return out;
    }

    /** 按规范码取第一条事实。 */
    private static IndicatorFact factOf(InterpretationContext ctx, String code) {
        // 返回匹配的事实，没有则为空
        return ctx.facts().stream().filter(f -> code.equals(f.canonicalCode())).findFirst().orElse(null);
    }

    /** 从正文去掉已引用依据的标题和摘录。 */
    private static String stripEvidence(String text, List<EvidenceItem> cited) {
        // 从原文开始删
        String out = text;
        // 逐条已引用依据
        for (EvidenceItem e : cited) {
            // 摘录非空则删掉
            if (e.snippet() != null && !e.snippet().isBlank()) {
                // 摘录换成空白
                out = out.replace(e.snippet(), " ");
            }
            // 标题非空则删掉
            if (e.title() != null && !e.title().isBlank()) {
                // 标题换成空白
                out = out.replace(e.title(), " ");
            }
        }
        // 返回去掉依据后的正文
        return out;
    }

    /** 去掉指标名 / 码里自带的数字（如 HbA1c），避免误判为被篡改的数值。 */
    private static String stripNames(String text, InterpretationContext ctx) {
        // 收集指标名和规范码
        List<String> names = new ArrayList<>();
        // 逐条事实收集名称
        for (IndicatorFact f : ctx.facts()) {
            // 有名称则收下
            if (f.name() != null && !f.name().isBlank()) {
                // 写入指标名
                names.add(f.name());
            }
            // 有规范码则收下
            if (f.canonicalCode() != null && !f.canonicalCode().isBlank()) {
                // 写入规范码
                names.add(f.canonicalCode());
            }
        }
        // 先删长名称，避免短名截断长名
        names.sort(Comparator.comparingInt(String::length).reversed());
        // 从正文开始删名称
        String out = text;
        // 逐个名称删除
        for (String n : names) {
            // 名称换成空白
            out = out.replace(n, " ");
        }
        // 返回去掉名称后的正文
        return out;
    }

    /** 数值存在才放进允许列表。 */
    private static void addIfPresent(List<BigDecimal> list, BigDecimal v) {
        // 有数值才写入
        if (v != null) {
            // 写入允许的数值
            list.add(v);
        }
    }

    /** 取最严重的校验结论。 */
    private static final class Verdict {
        /** 当前状态 */
        private ValidationStatus status = ValidationStatus.VALID;
        /** 原因码 */
        private String reason = "OK";

        /** 仅在更严重时抬高结论。 */
        void raise(ValidationStatus s, String why) {
            // 新状态更严重才覆盖
            if (s.severity() > status.severity()) {
                // 记下更严重的状态
                status = s;
                // 记下原因码
                reason = why;
            }
        }
    }
}
