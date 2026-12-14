package com.moonligh.report.domain.parse;

import java.util.List;

/**
 * 版本化文档抽取契约（外置 OCR/版面引擎 → 本仓）。禁 Map；schemaVersion 必填。
 */
public record ExtractedDocument(
        /** 总页数 */
        int totalPages,
        /** 各页抽取结果 */
        List<ExtractedPage> pages,
        /** 识别置信度 */
        double ocrConfidence,
        /** 版面置信度 */
        double layoutConfidence,
        /** 抽取契约版本 */
        String schemaVersion,
        /** 引擎版本 */
        String engineVersion) {

    /** 当前抽取契约版本 */
    public static final String SCHEMA_VERSION = "1.0";

    /** 校验契约版本，页列表和引擎版本缺省为空。 */
    public ExtractedDocument {
        // 页列表为空时用空列表
        pages = pages == null ? List.of() : List.copyOf(pages);
        // 契约版本不能为空
        if (schemaVersion == null || schemaVersion.isBlank()) {
            // 拒绝缺少契约版本
            throw new IllegalArgumentException("schemaVersion is required");
        }
        // 引擎版本为空时用空串
        engineVersion = engineVersion == null ? "" : engineVersion;
    }
}
