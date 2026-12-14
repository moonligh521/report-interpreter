package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_job 行映射，禁止 Map。
 * reportType/requestHash/sourceText 由 parse 分支引入：请求哈希用于幂等冲突判定，
 * sourceText 仅在文本夹具场景保存，供重解析使用；expectedPatientName 为调用方给出的期望姓名（可空），仅用于身份比对。
 */
public record ReportJobRow(
        /** 报告标识 */
        String reportId,
        /** 账号标识 */
        String accountId,
        /** 患者标识 */
        String patientId,
        /** 幂等键 */
        String idempotencyKey,
        /** 状态 */
        String status,
        /** 世代 */
        long epoch,
        /** 报告类型 */
        String reportType,
        /** 请求哈希 */
        String requestHash,
        /** 源文本 */
        String sourceText,
        /** 期望患者姓名 */
        String expectedPatientName,
        /** 创建时间 */
        Instant createdAt,
        /** 更新时间 */
        Instant updatedAt) {
}