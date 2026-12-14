package com.moonligh.report.domain.parse;

import java.util.List;

/**
 * 外置抽取的单页结果。
 */
public record ExtractedPage(
        /** 页码 */
        int pageIndex,
        /** 页内原文 */
        String rawText,
        /** 文本块 */
        List<ExtractedBlock> blocks,
        /** 表格 */
        List<ExtractedTable> tables,
        /** 页解析状态 */
        PageParseStatus status,
        /** 页置信度 */
        double pageConfidence) {

    /** 校验页状态必填，原文和版面缺省为空。 */
    public ExtractedPage {
        // 原文为空时用空串
        rawText = rawText == null ? "" : rawText;
        // 文本块为空时用空列表
        blocks = blocks == null ? List.of() : List.copyOf(blocks);
        // 表格为空时用空列表
        tables = tables == null ? List.of() : List.copyOf(tables);
        // 页状态不能为空
        if (status == null) {
            // 拒绝缺少页状态
            throw new IllegalArgumentException("page status is required");
        }
    }
}
