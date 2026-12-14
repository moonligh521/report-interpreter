package com.moonligh.report.api.res;

/**
 * 身份一致性检查结果。status 取 MATCHED / MISSING / CONFLICT；detail 不含姓名等个人信息。
 */
public record IdentityCheckRes(
        /** 相符、信息缺失或与期望就诊人冲突。 */
        String status,
        /** 不含姓名的说明。 */
        String detail) {
}