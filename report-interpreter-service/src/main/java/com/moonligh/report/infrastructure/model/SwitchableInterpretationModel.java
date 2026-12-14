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

    /** 换上测试委托。 */
    public void use(BiFunction<InterpretationContext, Integer, List<DraftBlock>> model) {
        // 写入覆盖委托
        this.override = model;
    }

    /** 清掉测试委托。 */
    public void reset() {
        // 恢复默认委托
        this.override = null;
    }

    /** 有覆盖委托就用它，否则用默认模型。 */
    @Override
    public List<DraftBlock> generate(InterpretationContext context, int attempt) {
        BiFunction<InterpretationContext, Integer, List<DraftBlock>> o = override;
        return o == null ? fallback.generate(context, attempt) : o.apply(context, attempt);
    }
}
