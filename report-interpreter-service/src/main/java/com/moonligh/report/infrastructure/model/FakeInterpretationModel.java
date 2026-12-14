package com.moonligh.report.infrastructure.model;

import java.util.ArrayList;
import java.util.List;

import com.moonligh.report.domain.interpret.ClaimType;
import com.moonligh.report.domain.interpret.ClaimedStatus;
import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.domain.interpret.EvidenceItem;
import com.moonligh.report.domain.interpret.IndicatorFact;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.interpret.InterpretationModel;
import com.moonligh.report.domain.interpret.InterpretationTemplates;
import com.moonligh.report.domain.rule.ReferenceStatus;

/**
 * 确定性模板「模型」：不调用任何 LLM，同一输入永远得到同一输出。
 * 验收与回归以它驱动 Validator / Guard；真实 LLM 由 {@code HttpOpenAiInterpretationModel} 提供，同样只出草稿。
 */
public class FakeInterpretationModel implements InterpretationModel {

    /** 每个指标最多引用的依据条数。 */
    static final int MAX_EVIDENCE_PER_INDICATOR = 2;

    /** 按模板生成事实块和依据块。 */
    @Override
    public List<DraftBlock> generate(InterpretationContext context, int attempt) {
        List<DraftBlock> out = new ArrayList<>();
        int seq = 0;
        // 逐条指标生成
        for (IndicatorFact f : context.facts()) {
            // 危急指标的状态陈述由 Java 的 CRITICAL_ALERT 模板块独占，模型不重复表述。
            if (!f.critical()) {
                // 收进事实块
                out.add(new DraftBlock(
                        "draft-" + (++seq), ClaimType.FACT, f.canonicalCode(),
                        InterpretationTemplates.claimedStatusOf(f, context.safeNormalAllowed()),
                        f.value(), f.unit(),
                        InterpretationTemplates.factText(f, context.safeNormalAllowed()), List.of()));
            }
            // 危急或非正常才引用依据
            if (f.critical() || f.reference() != ReferenceStatus.NORMAL) {
                List<EvidenceItem> evidence = InterpretationTemplates.evidenceFor(context, f);
                // 每条依据一块，有条数上限
                for (EvidenceItem e : evidence.stream().limit(MAX_EVIDENCE_PER_INDICATOR).toList()) {
                    // 收进依据块
                    out.add(new DraftBlock(
                            "draft-" + (++seq), ClaimType.GUIDELINE, f.canonicalCode(), ClaimedStatus.NONE,
                            null, null, InterpretationTemplates.guidelineText(e), List.of(e.evidenceId())));
                }
            }
        }
        return out;
    }
}
