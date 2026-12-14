package com.moonligh.report.infrastructure.parser;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.SourceEvidence;
import com.moonligh.report.domain.parse.ExtractedDocument;
import com.moonligh.report.domain.parse.ExtractedPage;
import com.moonligh.report.domain.parse.PageParseStatus;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ReportMeta;
import com.moonligh.report.domain.parse.ReportType;

/**
 * 将外置 ExtractedDocument 结构化为本仓 ParseResult（本版 LAB_PANEL）。
 */
@Component
public class OcrExtractedStructurer {

    /** 把抽取文档收成检验解析结果。 */
    public ParseResult structure(ReportType reportType, ExtractedDocument doc) {
        // 本版只接检验
        if (reportType != ReportType.LAB_PANEL) {
            // 抛出类型不支持
            throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "OCR 结构化本版仅支持 LAB_PANEL");
        }
        // 抽取结果不能为空
        if (doc == null || doc.pages().isEmpty()) {
            // 抛出抽取为空
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "抽取结果为空");
        }
        // 准备指标列表
        List<ParsedIndicator> indicators = new ArrayList<>();
        // 准备覆盖失败页
        List<Integer> coverageFailedPages = new ArrayList<>();
        // 准备解析失败页
        List<Integer> parseFailedPages = new ArrayList<>();
        // 准备低置信页
        List<Integer> lowConfidencePages = new ArrayList<>();
        // 默认无患者姓名
        String patientName = null;
        // 逐页读取
        for (ExtractedPage page : doc.pages()) {
            // 失败或空白页
            if (page.status() == PageParseStatus.FAILED || page.status() == PageParseStatus.EMPTY) {
                // 记入解析失败页
                parseFailedPages.add(page.pageIndex());
                // 记入覆盖失败页
                coverageFailedPages.add(page.pageIndex());
            } else if (page.status() == PageParseStatus.LOW_CONFIDENCE
                    || page.status() == PageParseStatus.NEED_MANUAL_REVIEW) {
                // 记入低置信页
                lowConfidencePages.add(page.pageIndex());
            }
            // 逐行读取页文本
            for (String line : page.rawText().split("\\r?\\n")) {
                // 去掉两端空白
                String trimmed = line.strip();
                // 姓名行
                if (trimmed.startsWith("PATIENT_NAME=")) {
                    // 记下患者姓名
                    patientName = trimmed.substring("PATIENT_NAME=".length()).strip();
                    // 看下一行
                    continue;
                }
                // 不是指标行就跳过
                if (!trimmed.contains("|") || trimmed.startsWith("REPORT_TYPE=") || trimmed.startsWith("STATUS=")) {
                    // 看下一行
                    continue;
                }
                // 页数行跳过
                if (trimmed.startsWith("PAGE_COUNT=")) {
                    // 看下一行
                    continue;
                }
                // 收进指标
                indicators.add(parseLine(trimmed, page.pageIndex(), doc.ocrConfidence(), doc.layoutConfidence()));
            }
        }
        // 组装报告元数据
        ReportMeta meta = new ReportMeta(
                patientName, doc.totalPages(), coverageFailedPages, List.of(), null,
                lowConfidencePages, parseFailedPages);
        // 即使无指标也返回结构，交由质量门禁按页状态裁决（避免静默跳过坏页）。
        double overall = Math.min(doc.ocrConfidence(), doc.layoutConfidence());
        // 有指标就再取最低置信度
        if (!indicators.isEmpty()) {
            // 与指标最低分取更小
            overall = Math.min(overall, indicators.stream().mapToDouble(i -> i.confidence().min()).min().orElse(overall));
        }
        // 组装检验解析结果
        return new ParseResult(ReportType.LAB_PANEL, List.copyOf(indicators), overall, meta);
    }

    /** 解析一条抽取指标行。 */
    private ParsedIndicator parseLine(String line, int pageIndex, double ocr, double layout) {
        // 按竖线拆列
        String[] f = line.split("\\|", -1);
        // 列数不够就失败
        if (f.length < 3) {
            // 抛出格式不合法
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "OCR 指标行格式不合法");
        }
        // 取出原始名称
        String rawName = f[0].strip();
        // 取出原始值
        String rawValue = f[1].strip();
        // 取出原始单位
        String rawUnit = f[2].strip();
        // 有参考下限才解析
        BigDecimal refLow = f.length > 3 ? LabNormalizer.parseNumber(f[3]) : null;
        // 有参考上限才解析
        BigDecimal refHigh = f.length > 4 ? LabNormalizer.parseNumber(f[4]) : null;
        // 有原文就用原文，否则用整行
        String rawText = f.length > 5 ? f[5].strip() : line;
        // 行内写了页号就用行内的，否则用当前页
        Integer page = pageIndex;
        // 行内有页号就解析
        if (f.length > 6 && !f[6].isBlank()) {
            // 页号必须是整数
            page = requirePage(f[6]);
        }
        // 有标本覆盖就用覆盖值
        String specimenOverride = f.length > 7 && !f[7].isBlank() ? f[7].strip() : null;
        // 规范化名称、值和单位
        LabNormalizer.Outcome n = LabNormalizer.normalize(rawName, rawValue, rawUnit);
        // 覆盖标本优先
        String specimen = specimenOverride != null ? specimenOverride : n.specimenType();
        // 按抽取置信度和换算状态打分
        FieldConfidence conf = new FieldConfidence(
                ocr, layout, 0.90,
                switch (n.status()) {
                    case LabNormalizer.NORMALIZED -> 0.95;
                    case LabNormalizer.CONVERTED -> 0.88;
                    default -> 0.30;
                },
                n.canonicalCode() != null ? 0.95 : 0.55,
                n.status().equals(LabNormalizer.VALUE_NOT_NUMERIC) ? 0.45 : 0.95,
                rawUnit.isBlank() ? 0.45 : 0.95,
                refLow != null && refHigh != null ? 0.95 : 0.45);
        // 组装指标
        return new ParsedIndicator(
                rawName, rawValue, rawUnit, n.canonicalCode(), specimen,
                n.value(), n.unit(), n.status(), refLow, refHigh, conf,
                new SourceEvidence(page, rawText, null));
    }

    /** 页号。空白不算。 */
    private static int requirePage(String text) {
        // 按整数解析页号
        try {
            // 去掉空白后转整数
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            // 不是整数就失败
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "页号不合法");
        }
    }
}
