package com.moonligh.report.domain.kb;

/**
 * 已发布知识库分片（强类型领域对象）。
 */
public record KnowledgeChunk(
        /** 分片标识。 */
        String chunkId,
        /** 文档标识。 */
        String docId,
        /** 标题。 */
        String title,
        /** 正文。 */
        String content,
        /** 指标码。 */
        String indicatorCode,
        /** 专科。 */
        String specialty,
        /** 来源地址。 */
        String url,
        /** 知识库版本。 */
        String kbVersion,
        /** 权威级别。 */
        String authorityLevel) {
}
