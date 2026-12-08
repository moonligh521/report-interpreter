package com.moonligh.report.infrastructure.model;

import java.util.List;
import java.util.function.BiFunction;

import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.interpret.InterpretationModel;

/**
 * 测试可切换委托的解读模型。生产不装配；见测试 {@code SwitchableModelConfig}。
 */
public final class SwitchableInterpretationModel implements InterpretationModel {

    private final InterpretationModel fallback;
    private volatile BiFunction<InterpretationContext, Integer, List<DraftBlock>> override;

    public SwitchableInterpretationModel(InterpretationModel fallback) {
        this.fallback = fallback;
    }

    public void use(BiFunction<InterpretationContext, Integer, List<DraftBlock>> model) {
        this.override = model;
    }

    public void reset() {
        this.override = null;
    }

    @Override
    public List<DraftBlock> generate(InterpretationContext context, int attempt) {
        BiFunction<InterpretationContext, Integer, List<DraftBlock>> o = override;
        return o == null ? fallback.generate(context, attempt) : o.apply(context, attempt);
    }
}
