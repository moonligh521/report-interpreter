package com.moonligh.report.domain.parse;

/**
 * 文档抽取请求（同步 HTTP / Fake 共用）。
 */
public record ExtractionRequest(
        /** 请求标识 */
        String requestId,
        /** 文档哈希 */
        String documentHash,
        /** 抽取契约版本 */
        String schemaVersion,
        /** 媒体类型 */
        String contentType,
        /** 文件字节 */
        byte[] content,
        /** 文件名 */
        String fileName,
        /** 幂等键 */
        String idempotencyKey) {

    /** 校验必填项，空内容按空字节。 */
    public ExtractionRequest {
        // 请求标识不能为空
        if (requestId == null || requestId.isBlank()) {
            // 拒绝缺少请求标识
            throw new IllegalArgumentException("requestId is required");
        }
        // 文档哈希不能为空
        if (documentHash == null || documentHash.isBlank()) {
            // 拒绝缺少文档哈希
            throw new IllegalArgumentException("documentHash is required");
        }
        // 契约版本不能为空
        if (schemaVersion == null || schemaVersion.isBlank()) {
            // 拒绝缺少契约版本
            throw new IllegalArgumentException("schemaVersion is required");
        }
        // 内容为空时用空字节
        content = content == null ? new byte[0] : content;
        // 媒体类型为空时用空串
        contentType = contentType == null ? "" : contentType;
        // 文件名为空时用空串
        fileName = fileName == null ? "" : fileName;
        // 幂等键为空时用请求标识
        idempotencyKey = idempotencyKey == null ? requestId : idempotencyKey;
    }
}
