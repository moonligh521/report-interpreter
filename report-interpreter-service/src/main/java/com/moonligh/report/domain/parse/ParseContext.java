package com.moonligh.report.domain.parse;

/**
 * 解析入参（强类型）。content 为已通过文件安全校验的原始字节。
 */
public record ParseContext(
        /** 报告标识 */
        String reportId,
        /** 报告类型 */
        ReportType reportType,
        /** 文件名 */
        String fileName,
        /** 媒体类型 */
        String contentType,
        /** 文件字节 */
        byte[] content) {
}