package com.moonligh.report.domain.interpret;

import java.util.List;

/**
 * Guard 结论。passed 仅含 VALID 块（唯一允许外发 / 作为 INTERPRETATION_DELTA 的来源）；
 * overall 为本次所有被拒块中最严重者（全部通过则为 VALID）；terminated 表示因 SAFETY_VIOLATION 立即终止。
 */
public record GuardOutcome(
        /** 通过的块 */
        List<DraftBlock> passed,
        /** 被拒的块 */
        List<BlockVerdict> rejected,
        /** 最严重状态 */
        ValidationStatus overall,
        /** 尝试次数 */
        int attempts,
        /** 是否因安全违规终止 */
        boolean terminated) {
}
