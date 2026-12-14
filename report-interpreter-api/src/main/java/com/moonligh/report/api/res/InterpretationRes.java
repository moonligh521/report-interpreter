package com.moonligh.report.api.res;

import java.util.List;

/**
 * 解读结果。status：VALID / DEGRADED / RETRYABLE / UNSUPPORTED / CONFLICT / SAFETY_VIOLATION。
 * 非 VALID/DEGRADED 时 Result.code 为 4107，blocks 仅含通过 Guard 的块。
 */
public record InterpretationRes(
        /** 解读编号。 */
        String interpretationId,
        /** 整次解读的校验结论。 */
        String status,
        /** 本次钉死的版本。 */
        PinnedVersions pinnedVersions,
        /** 通过校验的解读块。 */
        List<InterpretationBlockRes> blocks,
        /** 引用的知识依据。 */
        List<EvidenceRes> evidence) {
}
