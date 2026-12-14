package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/**
 * report_kb_document 行。status 仅 PUBLISHED 可被检索。
 */
public record KbDocumentRow(
        /** 文档标识 */
        String docId,
        /** 标题 */
        String title,
        /** 知识库版本 */
        String kbVersion,
        /** 状态 */
        String status,
        /** 权威级别 */
        String authorityLevel,
        /** 链接 */
        String url,
        /** 生效时间 */
        Instant effectiveFrom,
        /** 失效时间 */
        Instant effectiveTo,
        /** 创建时间 */
        Instant createdAt,
        /** 更新时间 */
        Instant updatedAt) {
}
