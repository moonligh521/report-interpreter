package com.moonligh.report.domain.parse;

import java.util.List;

/**
 * 解析结果。parseConfidence 为整体置信度；meta 为报告级元信息；structure 为多类型结构。
 */
public record ParseResult(
        /** 报告类型 */
        ReportType reportType,
        /** 指标 */
        List<ParsedIndicator> indicators,
        /** 整体置信度 */
        double parseConfidence,
        /** 报告元信息 */
        ReportMeta meta,
        /** 结构骨架 */
        ParsedStructure structure) {

    public ParseResult(ReportType reportType, List<ParsedIndicator> indicators, double parseConfidence) {
        // 元信息和结构用空值
        this(reportType, indicators, parseConfidence, ReportMeta.EMPTY, ParsedStructure.EMPTY);
    }

    public ParseResult(
            ReportType reportType, List<ParsedIndicator> indicators, double parseConfidence, ReportMeta meta) {
        // 结构用空值
        this(reportType, indicators, parseConfidence, meta, ParsedStructure.EMPTY);
    }

    public ParseResult {
        // 元信息为空时用空元信息
        meta = meta == null ? ReportMeta.EMPTY : meta;
        // 结构为空时用空结构
        structure = structure == null ? ParsedStructure.EMPTY : structure;
        // 指标为空时用空列表
        indicators = indicators == null ? List.of() : List.copyOf(indicators);
    }
}
