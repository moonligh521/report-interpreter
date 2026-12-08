package com.moonligh.report.api.res;

/**
 * 危急覆盖：status 取 COMPLETE / PARTIAL / UNKNOWN，必须附带 evidence。
 */
public record CriticalCoverageRes(
        /** 覆盖结论：完整、部分或未知。 */
        String status,
        /** 支撑该结论的页与未识别项。 */
        CriticalCoverageEvidence evidence) {
}