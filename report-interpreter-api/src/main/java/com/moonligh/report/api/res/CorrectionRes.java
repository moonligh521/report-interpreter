package com.moonligh.report.api.res;

/** 修订结果：新解析版本，并要求重跑规则。 */
public record CorrectionRes(
        /** 修订后的新解析版本。 */
        int newParseVersion,
        /** 修订后必须重跑规则。 */
        boolean reRuleRequired) {
}
