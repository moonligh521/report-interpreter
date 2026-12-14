package com.moonligh.report.domain.parse;

import java.util.List;

import com.moonligh.report.api.res.BoundingBox;

/**
 * 外置抽取表格。
 */
public record ExtractedTable(
        /** 表格标识 */
        String tableId,
        /** 版面框 */
        BoundingBox bbox,
        /** 单元格 */
        List<ExtractedTableCell> cells) {

    public ExtractedTable {
        // 表格标识为空时用空串
        tableId = tableId == null ? "" : tableId;
        // 单元格为空时用空列表
        cells = cells == null ? List.of() : List.copyOf(cells);
    }
}
