package com.moonligh.report.api.res;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * INTERPRETATION_DELTA：一个已通过校验的解读块。只允许 validationStatus=VALID；
 * 未通过 Guard 的块永远不会成为 DELTA（构造即拒绝）。
 */
public record InterpretationDeltaPayload(
        /** 解读编号。 */
        String interpretationId,
        /** 解读块编号。 */
        String blockId,
        /** 这块在说事实、指南还是提示。 */
        String claimType,
        /** 块正文。 */
        String text,
        /** 引用的依据编号。 */
        List<String> evidenceIds,
        /** 校验结论，只允许已通过。 */
        String validationStatus) implements ReportEventPayload {

    /** 唯一允许外发的校验状态。 */
    public static final String VALID = "VALID";

    /** 拒绝未通过校验的解读块。 */
    public InterpretationDeltaPayload {
        // 未通过校验则拒绝构造
        if (!VALID.equals(validationStatus)) {
            throw new IllegalArgumentException("INTERPRETATION_DELTA 仅允许 validationStatus=VALID");
        }
        evidenceIds = evidenceIds == null ? List.of() : List.copyOf(evidenceIds);
    }

    /** 返回解读增量事件类型。 */
    @Override
    @JsonIgnore
    public ReportEventType type() {
        return ReportEventType.INTERPRETATION_DELTA;
    }
}
