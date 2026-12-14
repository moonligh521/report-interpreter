package com.moonligh.report.domain.parse;

import com.moonligh.report.api.res.BoundingBox;

/**
 * 外置抽取的文本块（版面单元）。
 */
public record ExtractedBlock(
        /** 块类型 */
        String blockType,
        /** 块文本 */
        String text,
        /** 版面框 */
        BoundingBox bbox,
        /** 置信度 */
        double confidence) {

    public ExtractedBlock {
        // 块类型为空时用空串
        blockType = blockType == null ? "" : blockType;
        // 文本为空时用空串
        text = text == null ? "" : text;
    }
}
