package com.moonligh.report.infrastructure.parser;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.SourceEvidence;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ReportMeta;
import com.moonligh.report.domain.parse.ReportType;

/**
 * 将 Native PDF 提取的纯文本结构化为 LAB_PANEL 指标（夹具兼容 pipe 行）。
 */
@Component
public class NativePdfTextStructurer {

    private static final String TYPE_PREFIX = "REPORT_TYPE=";

    /** 把文本层收成检验解析结果。 */
    public ParseResult structure(ReportType reportType, String text) {
        // 本版只接检验
        if (reportType != ReportType.LAB_PANEL) {
            // 抛出类型不支持
            throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "NativePdf 本版仅支持 LAB_PANEL");
        }
        // 文本层不能为空
        if (text == null || text.isBlank()) {
            // 抛出文本层为空
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "PDF 文本层为空");
        }
        // 准备指标列表
        List<ParsedIndicator> indicators = new ArrayList<>();
        // 默认无患者姓名
        String patientName = null;
        // 默认无总页数
        Integer totalPages = null;
        // 还没见到类型头
        boolean headerSeen = false;
        // 逐行读取
        for (String line : text.split("\\r?\\n")) {
            // 去掉两端空白
            String trimmed = line.strip();
            // 空行和注释行跳过
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                // 看下一行
                continue;
            }
            // 还在找类型头
            if (!headerSeen) {
                // 不是类型头就继续找
                if (!trimmed.startsWith(TYPE_PREFIX)) {
                    // 允许页首噪声，继续找头。
                    continue;
                }
                // 取出声明的类型
                String declared = trimmed.substring(TYPE_PREFIX.length()).strip();
                // 声明与检验不符
                if (!ReportType.LAB_PANEL.name().equals(declared)) {
                    // 抛出类型不符
                    throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "夹具类型与声明不符");
                }
                // 记下已见到头
                headerSeen = true;
                // 头行不再当正文
                continue;
            }
            // 姓名行
            if (trimmed.startsWith("PATIENT_NAME=")) {
                // 记下患者姓名
                patientName = trimmed.substring("PATIENT_NAME=".length()).strip();
                // 看下一行
                continue;
            }
            // 页数行
            if (trimmed.startsWith("PAGE_COUNT=")) {
                // 写了页数就必须是整数。非法页数不能当成没写，否则坏夹具会走进质量门禁。
                String raw = trimmed.substring("PAGE_COUNT=".length()).strip();
                // 按整数解析页数
                try {
                    // 转成页数
                    totalPages = Integer.valueOf(raw);
                } catch (NumberFormatException e) {
                    // 不是整数就失败
                    throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "PAGE_COUNT 不合法");
                }
                // 看下一行
                continue;
            }
            // 指标行
            if (trimmed.contains("|")) {
                // 收进指标
                indicators.add(parseLine(trimmed));
            }
        }
        // 没有类型头就失败
        if (!headerSeen) {
            // 抛出缺少类型头
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "缺少 REPORT_TYPE 头");
        }
        // 没有任何指标就失败
        if (indicators.isEmpty()) {
            // 抛出未解析出指标
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "未解析出任何指标");
        }
        // 取指标最低置信度
        double overall = indicators.stream().mapToDouble(i -> i.confidence().min()).min().orElse(0.0);
        // 组装报告元数据
        ReportMeta meta = new ReportMeta(patientName, totalPages, List.of(), List.of(), null);
        // 组装检验解析结果
        return new ParseResult(ReportType.LAB_PANEL, List.copyOf(indicators), overall, meta);
    }

    /** 从 UTF-8 字节构造（测试辅助）。 */
    public ParseResult structureBytes(ReportType reportType, byte[] utf8) {
        // 按 UTF-8 解码后结构化
        return structure(reportType, new String(utf8, StandardCharsets.UTF_8));
    }

    /** 解析一条文本层指标。 */
    private ParsedIndicator parseLine(String line) {
        // 按竖线拆列
        String[] f = line.split("\\|", -1);
        // 列数不够就失败
        if (f.length < 3) {
            // 抛出格式不合法
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "指标行格式不合法");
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
        // 默认第 0 页
        Integer pageIndex = 0;
        // 写了页号就必须是整数
        if (f.length > 6 && !f[6].isBlank()) {
            // 页号必须是整数
            pageIndex = requirePage(f[6]);
        }
        // 有标本覆盖就用覆盖值
        String specimenOverride = f.length > 7 && !f[7].isBlank() ? f[7].strip() : null;
        // 规范化名称、值和单位
        LabNormalizer.Outcome n = LabNormalizer.normalize(rawName, rawValue, rawUnit);
        // 覆盖标本优先
        String specimen = specimenOverride != null ? specimenOverride : n.specimenType();
        // 文本层按换算状态打分
        FieldConfidence conf = new FieldConfidence(
                1.0, 0.95, 0.95,
                switch (n.status()) {
                    case LabNormalizer.NORMALIZED -> 0.98;
                    case LabNormalizer.CONVERTED -> 0.90;
                    default -> 0.30;
                },
                n.canonicalCode() != null ? 0.98 : 0.60,
                n.status().equals(LabNormalizer.VALUE_NOT_NUMERIC) ? 0.50 : 0.98,
                rawUnit.isBlank() ? 0.50 : 0.98,
                refLow != null && refHigh != null ? 0.98 : 0.50);
        // 组装指标
        return new ParsedIndicator(
                rawName, rawValue, rawUnit, n.canonicalCode(), specimen,
                n.value(), n.unit(), n.status(), refLow, refHigh, conf,
                new SourceEvidence(pageIndex, rawText, null));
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
