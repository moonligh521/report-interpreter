package com.moonligh.report.domain.parse;

/**
 * 质量问题条目（强类型，禁 Map）。
 */
public record QualityIssue(
        /** 问题码 */
        String code,
        /** 说明 */
        String message) {

    /** 校验问题码必填，说明缺省为空串。 */
    public QualityIssue {
        // 问题码不能为空
        if (code == null || code.isBlank()) {
            // 拒绝缺少问题码
            throw new IllegalArgumentException("code is required");
        }
        // 说明为空时用空串
        message = message == null ? "" : message;
    }
}
