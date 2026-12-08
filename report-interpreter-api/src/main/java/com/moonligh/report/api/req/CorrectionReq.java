package com.moonligh.report.api.req;

import java.util.List;

/** 普通字段修订（与危急复核分离）。 */
public record CorrectionReq(
        /** 报告编号。 */
        String reportId,
        /** 修订所基于的解析版本。 */
        int parseVersionBase,
        /** 指标修订明细。 */
        List<CorrectionPatch> patches,
        /** 修订人。 */
        String reviewerId) {
}
