package com.moonligh.report.api.res;

/**
 * 知识库重建占位响应。
 */
public record KbReseedRes(
        /** 写入的文档数。 */
        int documentsUpserted,
        /** 写入的分片数。 */
        int chunksUpserted,
        /** 重建后的知识库版本。 */
        String kbVersion) {
}
