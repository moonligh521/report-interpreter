package com.moonligh.report.api.res;

import java.util.List;

/** 追问答复：块与证据均经 Guard/Validator；钉死版本与解读一致。 */
public record AskQuestionRes(
        /** 本次答复编号。 */
        String answerId,
        /** 通过校验的答复块。 */
        List<InterpretationBlockRes> blocks,
        /** 引用的知识依据。 */
        List<EvidenceRes> evidence,
        /** 与当次解读钉死的版本。 */
        PinnedVersions pinnedVersions) {
}
