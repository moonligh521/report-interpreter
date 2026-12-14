package com.moonligh.report.domain.parse;

import java.util.List;

/**
 * 文本层探针可审计输出。禁 Map；reasons 为简要说明列表。
 */
public record ProbeReport(
        /** 路由决策 */
        ProbeDecision decision,
        /** 总页数 */
        int totalPages,
        /** 非空页数 */
        int nonEmptyPageCount,
        /** 非空页占比 */
        double nonEmptyPageRatio,
        /** 可抽取字符占比 */
        double extractableCharRatio,
        /** 每页平均字符数 */
        double averageCharsPerPage,
        /** 总字符数 */
        int totalChars,
        /** 非空页占比是否达标 */
        boolean nonEmptyPageRatioOk,
        /** 可抽取字符占比是否达标 */
        boolean extractableCharRatioOk,
        /** 文本密度是否达标 */
        boolean textDensityOk,
        /** 总字符数是否达标 */
        boolean totalCharsOk,
        /** 原因 */
        List<String> reasons) {

    /** 校验决策必填，原因缺省为空列表。 */
    public ProbeReport {
        // 决策不能为空
        if (decision == null) {
            // 拒绝缺少决策
            throw new IllegalArgumentException("decision is required");
        }
        // 原因为空时用空列表
        reasons = reasons == null ? List.of() : List.copyOf(reasons);
    }
}
