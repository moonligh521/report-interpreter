package com.moonligh.report.api.res;

import java.util.List;

/**
 * 危急覆盖证据（类型化，非 Map）。
 * pagesProcessed 已处理页；failedPages 处理失败页；unmappedFlags 无法归属/规范化的指标名；
 * unrecognizedRegions 未识别的文本区。
 */
public record CriticalCoverageEvidence(
        /** 已经处理过的页。 */
        List<Integer> pagesProcessed,
        /** 处理失败的页。 */
        List<Integer> failedPages,
        /** 无法归属或无法规范化的指标名。 */
        List<String> unmappedFlags,
        /** 没能识别成指标的文本区。 */
        List<String> unrecognizedRegions) {

    /** 空覆盖证据 */
    public static final CriticalCoverageEvidence EMPTY =
            new CriticalCoverageEvidence(List.of(), List.of(), List.of(), List.of());

    public CriticalCoverageEvidence {
        // 空集合改成空列表，有值则复制
        pagesProcessed = pagesProcessed == null ? List.of() : List.copyOf(pagesProcessed);
        failedPages = failedPages == null ? List.of() : List.copyOf(failedPages);
        unmappedFlags = unmappedFlags == null ? List.of() : List.copyOf(unmappedFlags);
        unrecognizedRegions = unrecognizedRegions == null ? List.of() : List.copyOf(unrecognizedRegions);
    }
}