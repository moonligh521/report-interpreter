package com.moonligh.report.service;

/**
 * 已读入内存的上传文件（service 层不依赖 Web 类型）。
 */
public record UploadedFile(
        /** 文件名。 */
        String fileName,
        /** 内容类型。 */
        String contentType,
        /** 文件字节。 */
        byte[] content) {
}