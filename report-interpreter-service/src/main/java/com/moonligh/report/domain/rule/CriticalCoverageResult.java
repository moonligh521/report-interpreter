package com.moonligh.report.domain.rule;

import java.util.Objects;

import com.moonligh.report.api.res.CriticalCoverageEvidence;

/**
 * 危急覆盖结果。COMPLETE 必须带齐 evidence：至少处理过一页，且无失败页、无未归属标记、无未识别区；
 * 否则构造即抛 IllegalArgumentException（COMPLETE 无 evidence 非法）。
 */
public record CriticalCoverageResult(
        /** 覆盖状态 */
        CoverageStatus status,
        /** 覆盖证据 */
        CriticalCoverageEvidence evidence) {

    /** 完整覆盖必须带上足以支撑的证据。 */
    public CriticalCoverageResult {
        // 状态不能为空
        Objects.requireNonNull(status, "status");
        // 声称完整但证据不足则拒绝
        if (status == CoverageStatus.COMPLETE && !supportsComplete(evidence)) {
            // 拒绝不完整的完整覆盖
            throw new IllegalArgumentException("COMPLETE 必须附带完整 evidence");
        }
        // 证据为空时用空证据
        evidence = evidence == null ? CriticalCoverageEvidence.EMPTY : evidence;
    }

    /** evidence 是否足以支撑 COMPLETE。 */
    static boolean supportsComplete(CriticalCoverageEvidence e) {
        // 有处理页且无失败、未归属和未识别区
        return e != null
                && !e.pagesProcessed().isEmpty()
                && e.failedPages().isEmpty()
                && e.unmappedFlags().isEmpty()
                && e.unrecognizedRegions().isEmpty();
    }
}
