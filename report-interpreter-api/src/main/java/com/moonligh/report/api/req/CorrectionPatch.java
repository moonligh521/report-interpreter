package com.moonligh.report.api.req;

import java.math.BigDecimal;

/** 单条指标人工修订。 */
public record CorrectionPatch(
        /** 被修订的指标。 */
        String indicatorId,
        /** 修订后的规范化数值。 */
        BigDecimal normalizedValue,
        /** 修订原因。 */
        String reason) {
}
