package com.moonligh.report.domain.parse;

import com.moonligh.report.api.res.BoundingBox;

/**
 * 外置抽取表格单元格。
 */
public record ExtractedTableCell(
        /** 行号 */
        int rowIndex,
        /** 列号 */
        int columnIndex,
        /** 单元格文本 */
        String text,
        /** 版面框 */
        BoundingBox bbox) {

    public ExtractedTableCell {
        // 文本为空时用空串
        text = text == null ? "" : text;
    }
}
