package com.moonligh.report.domain.kb;

import java.util.List;

/**
 * classpath:kb/** 下一份 KB 夹具文档（JSON → 强类型）。status：DRAFT / PUBLISHED / RETIRED，
 * 仅 PUBLISHED 且在生效期内才会被检索。时间为 ISO-8601 UTC 字符串。
 */
public record KbFixtureDocument(
        /** 文档标识。 */
        String docId,
        /** 标题。 */
        String title,
        /** 知识库版本。 */
        String kbVersion,
        /** 状态：草稿、已发布或已撤回。 */
        String status,
        /** 权威级别。 */
        String authorityLevel,
        /** 来源地址。 */
        String url,
        /** 生效开始，ISO-8601 UTC。 */
        String effectiveFrom,
        /** 生效结束，ISO-8601 UTC。 */
        String effectiveTo,
        /** 分片列表。 */
        List<KbFixtureChunk> chunks) {

    /** 夹具分片。 */
    public record KbFixtureChunk(
            /** 分片标识。 */
            String chunkId,
            /** 分片正文。 */
            String content,
            /** 指标码。 */
            String indicatorCode,
            /** 专科。 */
            String specialty) {
    }
}
