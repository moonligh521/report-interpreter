package com.moonligh.report.infrastructure.persistence;

/**
 * report_kb_chunk 行（联查 document 的 kbVersion / authorityLevel，仅读取时有值）。
 */
public record KbChunkRow(
        /** 分片标识 */
        String chunkId,
        /** 文档标识 */
        String docId,
        /** 正文 */
        String content,
        /** 标题 */
        String title,
        /** 指标编码 */
        String indicatorCode,
        /** 专科 */
        String specialty,
        /** 链接 */
        String url,
        /** 知识库版本 */
        String kbVersion,
        /** 权威级别 */
        String authorityLevel) {
}
