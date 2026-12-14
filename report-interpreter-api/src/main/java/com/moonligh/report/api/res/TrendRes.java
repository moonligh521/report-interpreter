package com.moonligh.report.api.res;

import java.util.List;

/**
 * 历史趋势响应。comparable=false 时仍可并列返回 points，并给出不可比原因码；
 * disclaimer 为固定免责声明，不得含诊断话术。
 */
public record TrendRes(
        /** 规范指标码。 */
        String canonicalCode,
        /** 各点能否放在同一趋势里比较。 */
        boolean comparable,
        /** 不可比原因；可比时为空。 */
        String incomparableReason,
        /** 历史点；不可比时仍可并列返回。 */
        List<TrendPoint> points,
        /** 固定免责声明。 */
        String disclaimer) {

    public TrendRes {
        // 空集合改成空列表，有值则复制
        points = points == null ? List.of() : List.copyOf(points);
    }
}
