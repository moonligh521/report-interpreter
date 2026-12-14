package com.moonligh.report.domain.rule;

import com.moonligh.consult.framework.ErrorCode;

/**
 * 身份检查结果。detail 不得包含姓名等个人信息。
 */
public record IdentityCheckResult(
        /** 一致性状态 */
        IdentityStatus status,
        /** 说明 */
        String detail) {

    /** CONFLICT→4108，MISSING→4110，MATCHED 无阻断码。 */
    public Integer blockCode() {
        // 按身份状态给出阻断码
        return switch (status) {
            // 冲突用身份冲突码
            case CONFLICT -> ErrorCode.REPORT_IDENTITY_CONFLICT.getCode();
            // 缺失用身份缺失码
            case MISSING -> ErrorCode.REPORT_IDENTITY_MISSING.getCode();
            // 一致则不阻断
            case MATCHED -> null;
            // 没写明的身份状态拒绝
            default -> throw new IllegalStateException("未处理的身份状态");
        };
    }
}
