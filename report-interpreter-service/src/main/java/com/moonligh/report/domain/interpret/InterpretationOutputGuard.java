package com.moonligh.report.domain.interpret;

import java.util.ArrayList;
import java.util.List;

/**
 * 输出闸门：只有通过 {@link InterpretationValidator} 的块才能外发。
 * <ul>
 *   <li>SAFETY_VIOLATION：立即终止，不重试，不外发任何模型块；</li>
 *   <li>RETRYABLE：在 maxAttempts 内整体重新生成，耗尽后丢弃问题块并保持 RETRYABLE；</li>
 *   <li>UNSUPPORTED / CONFLICT：不重试，丢弃问题块，其余通过的块保留。</li>
 * </ul>
 */
public class InterpretationOutputGuard {

    /** 解读校验器 */
    private final InterpretationValidator validator;

    public InterpretationOutputGuard(InterpretationValidator validator) {
        // 保存校验器
        this.validator = validator;
    }

    /** 按校验结果决定外发、重试或终止。 */
    public GuardOutcome guard(InterpretationModel model, InterpretationContext ctx, int maxAttempts) {
        // 至少尝试一次
        int max = Math.max(1, maxAttempts);
        // 记住最近一次结论
        GuardOutcome last = null;
        // 在次数上限内生成并校验
        for (int attempt = 1; attempt <= max; attempt++) {
            // 本轮草稿
            List<DraftBlock> drafts;
            // 生成失败则记为可重试
            try {
                // 调用模型生成草稿
                drafts = model.generate(ctx, attempt);
            // 生成抛错
            } catch (RuntimeException e) {
                // 记下可重试且不外发
                last = new GuardOutcome(List.of(), List.of(), ValidationStatus.RETRYABLE, attempt, false);
                // 进入下一轮
                continue;
            }
            // 收集各块结论
            List<BlockVerdict> verdicts = new ArrayList<>();
            // 空草稿按空列表逐块校验
            for (DraftBlock b : drafts == null ? List.<DraftBlock>of() : drafts) {
                // 写入这一块的结论
                verdicts.add(validator.validate(b, ctx));
            }
            // 挑出未通过的块
            List<BlockVerdict> bad = verdicts.stream().filter(x -> !x.valid()).toList();

            // 有安全违规则立即终止
            if (bad.stream().anyMatch(x -> x.status() == ValidationStatus.SAFETY_VIOLATION)) {
                // 返回终止结论且不外发
                return new GuardOutcome(List.of(), bad, ValidationStatus.SAFETY_VIOLATION, attempt, true);
            }
            // 是否还有可重试的块
            boolean needRetry = bad.stream().anyMatch(x -> x.status() == ValidationStatus.RETRYABLE);
            // 取被拒块里最严重的状态
            ValidationStatus overall = bad.stream()
                    .map(BlockVerdict::status)
                    .reduce(ValidationStatus.VALID, ValidationStatus::worst);
            // 留下通过的块
            List<DraftBlock> passed = verdicts.stream().filter(BlockVerdict::valid).map(BlockVerdict::block).toList();
            // 记下本轮结论
            last = new GuardOutcome(passed, bad, overall, attempt, false);
            // 不必重试则返回本轮
            if (!needRetry) {
                // 返回本轮结论
                return last;
            }
        }
        // 次数用尽后返回最近一轮
        return last;
    }
}
