package com.moonligh.report.api.res;

import java.util.List;

/**
 * 通过 Guard 的解读块。validationStatus 对外只会是 VALID（被拦截的块不外发）。
 */
public record InterpretationBlockRes(
        /** 解读块编号。 */
        String blockId,
        /** 这块在说事实、指南还是提示。 */
        String claimType,
        /** 块正文。 */
        String text,
        /** 引用的依据编号。 */
        List<String> evidenceIds,
        /** 校验结论，对外只会是已通过。 */
        String validationStatus) {
}
