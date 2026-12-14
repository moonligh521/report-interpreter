package com.moonligh.report.domain.parse;

import java.util.List;

/**
 * 页级汇总后的文档级质量结论。
 */
public record QualityVerdict(
        /** 质量状态 */
        DocumentQualityStatus status,
        /** 质量问题 */
        List<QualityIssue> issues) {

    /** 校验状态必填，问题列表缺省为空。 */
    public QualityVerdict {
        // 状态不能为空
        if (status == null) {
            // 拒绝缺少状态
            throw new IllegalArgumentException("status is required");
        }
        // 问题列表为空时用空列表
        issues = issues == null ? List.of() : List.copyOf(issues);
    }

    /** 是否通过质量门禁。 */
    public boolean passed() {
        // 仅通过状态算达标
        return status == DocumentQualityStatus.PASSED;
    }
}
