package com.moonligh.report.infrastructure.parser;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.SourceEvidence;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ReportMeta;
import com.moonligh.report.domain.parse.ReportParser;
import com.moonligh.report.domain.parse.ReportType;

/**
 * LAB_PANEL 文本解析器（P0，金标夹具格式，未接真实 OCR）。
 * <pre>
 * REPORT_TYPE=LAB_PANEL
 * [PATIENT_NAME=姓名]            可选，报告自带身份（金标夹具用）
 * [PAGE_COUNT=N]                 可选，声明总页数
 * [FAILED_PAGES=1,2]             可选，解析失败页
 * [UNRECOGNIZED_REGIONS=a;b]     可选，未识别文本区
 * [SPECIMEN_TIME=ISO-8601]       可选，标本时间（趋势排序）
 * rawName|rawValue|rawUnit|refLow|refHigh|rawText|pageIndex[|specimenType]
 * </pre>
 */
@Component
public class LabPanelTextParser implements ReportParser {

    static final String TYPE_PREFIX = "REPORT_TYPE=";
    static final String NAME_PREFIX = "PATIENT_NAME=";
    static final String PAGE_COUNT_PREFIX = "PAGE_COUNT=";
    static final String FAILED_PAGES_PREFIX = "FAILED_PAGES=";
    static final String UNRECOGNIZED_PREFIX = "UNRECOGNIZED_REGIONS=";
    static final String SPECIMEN_TIME_PREFIX = "SPECIMEN_TIME=";

    /** 只接检验文本夹具。 */
    @Override
    public boolean supports(ParseContext context) {
        // 不是检验类型就跳过
        if (context.reportType() != ReportType.LAB_PANEL) {
            // 不支持
            return false;
        }
        // 文件名转成小写
        String name = context.fileName() == null ? "" : context.fileName().toLowerCase(Locale.ROOT);
        // 纯文本或检验夹具后缀才接
        return "text/plain".equalsIgnoreCase(context.contentType()) || name.endsWith(".lab.txt");
    }

    /** 按行解析检验指标和报告级指令。 */
    @Override
    public ParseResult parse(ParseContext context) {
        // 按 UTF-8 读出夹具
        String text = new String(context.content(), StandardCharsets.UTF_8);
        // 准备指标列表
        List<ParsedIndicator> indicators = new ArrayList<>();
        // 准备报告级元数据
        MetaBuilder meta = new MetaBuilder();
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
            // 第一行必须是类型头
            if (!headerSeen) {
                // 校验类型头
                checkHeader(trimmed);
                // 记下已见到头
                headerSeen = true;
                // 头行不再当正文
                continue;
            }
            // 指令行交给元数据
            if (meta.accept(trimmed)) {
                // 看下一行
                continue;
            }
            // 其余当指标行
            indicators.add(parseLine(trimmed));
        }
        // 没有类型头就失败
        if (!headerSeen) {
            // 抛出缺少类型头
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "缺少 REPORT_TYPE 头");
        }
        // 取指标最低置信度
        double overall = indicators.stream()
                .mapToDouble(i -> i.confidence().min())
                .min()
                .orElse(0.0);
        // 组装检验解析结果
        return new ParseResult(ReportType.LAB_PANEL, List.copyOf(indicators), overall, meta.build());
    }

    /** 收集报告级指令行（身份、页数、失败页、未识别区）。 */
    private static final class MetaBuilder {

        private String patientName;
        private Integer totalPages;
        private Instant specimenTime;
        private final List<Integer> failedPages = new ArrayList<>();
        private final List<String> regions = new ArrayList<>();

        /** 命中指令行返回 true，否则交给指标行解析。 */
        boolean accept(String line) {
            // 姓名行
            if (line.startsWith(NAME_PREFIX)) {
                // 记下患者姓名
                patientName = line.substring(NAME_PREFIX.length()).strip();
                // 已消费本行
                return true;
            }
            // 页数行
            if (line.startsWith(PAGE_COUNT_PREFIX)) {
                // 写了页数就必须是整数，不能当成没写。
                totalPages = requirePage(line.substring(PAGE_COUNT_PREFIX.length()));
                // 已消费本行
                return true;
            }
            // 失败页行
            if (line.startsWith(FAILED_PAGES_PREFIX)) {
                // 按逗号拆页号
                for (String p : line.substring(FAILED_PAGES_PREFIX.length()).split(",")) {
                    // 空段跳过
                    if (p.isBlank()) {
                        // 看下一段
                        continue;
                    }
                    // 页号必须是整数
                    failedPages.add(requirePage(p));
                }
                // 已消费本行
                return true;
            }
            // 未识别区行
            if (line.startsWith(UNRECOGNIZED_PREFIX)) {
                // 按分号拆区域
                for (String r : line.substring(UNRECOGNIZED_PREFIX.length()).split(";")) {
                    // 空白段跳过
                    if (!r.isBlank()) {
                        // 收进未识别区
                        regions.add(r.strip());
                    }
                }
                // 已消费本行
                return true;
            }
            // 标本时间行
            if (line.startsWith(SPECIMEN_TIME_PREFIX)) {
                // 取出时间文本
                String raw = line.substring(SPECIMEN_TIME_PREFIX.length()).strip();
                // 按时间解析
                try {
                    // 解析 ISO 时间
                    specimenTime = Instant.parse(raw);
                } catch (Exception e) {
                    // 时间不合法就失败
                    throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "SPECIMEN_TIME 不合法");
                }
                // 已消费本行
                return true;
            }
            // 不是指令行
            return false;
        }

        /** 组装报告元数据。 */
        ReportMeta build() {
            // 带回姓名、页数、失败页、未识别区和标本时间
            return new ReportMeta(patientName, totalPages, failedPages, regions, specimenTime);
        }
    }

    /** 校验夹具类型头。 */
    private void checkHeader(String line) {
        // 不是类型头就失败
        if (!line.startsWith(TYPE_PREFIX)) {
            // 抛出缺少类型头
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "缺少 REPORT_TYPE 头");
        }
        // 取出声明的类型
        String declared = line.substring(TYPE_PREFIX.length()).strip();
        // 声明与检验不符
        if (!ReportType.LAB_PANEL.name().equals(declared)) {
            // 抛出类型不符
            throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "夹具类型与声明不符");
        }
    }

    /** 解析一条检验指标。 */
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
        // 有原文就用原文
        String rawText = f.length > 5 ? f[5].strip() : null;
        // 默认无页号
        Integer pageIndex = null;
        // 行内有页号就解析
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
        // 计算各层置信度
        FieldConfidence conf = confidence(n, rawUnit, refLow, refHigh);
        // 记下原文位置
        SourceEvidence evidence = new SourceEvidence(pageIndex, rawText, null);
        // 组装指标
        return new ParsedIndicator(
                rawName, rawValue, rawUnit, n.canonicalCode(), specimen,
                n.value(), n.unit(), n.status(), refLow, refHigh, conf, evidence);
    }

    /** 页号写了就必须是整数。空白由调用方决定能不能省略。 */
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

    /** 文本夹具无 OCR 损耗，ocr=1.0；其余层按实际可解析性给分。 */
    private static FieldConfidence confidence(
            LabNormalizer.Outcome n, String rawUnit, BigDecimal refLow, BigDecimal refHigh) {
        // 按换算状态给规范化分
        double normalization = switch (n.status()) {
            case LabNormalizer.NORMALIZED -> 0.98;
            case LabNormalizer.CONVERTED -> 0.90;
            default -> 0.30;
        };
        // 有标准码则名称分高
        double name = n.canonicalCode() != null ? 0.98 : 0.60;
        // 非数字则值分低
        double value = n.status().equals(LabNormalizer.VALUE_NOT_NUMERIC) ? 0.50 : 0.98;
        // 空单位则单位分低
        double unit = rawUnit.isBlank() ? 0.50 : 0.98;
        // 上下限都有则参考分高
        double ref = refLow != null && refHigh != null ? 0.98 : 0.50;
        // 组装字段置信度
        return new FieldConfidence(1.0, 0.95, 0.95, normalization, name, value, unit, ref);
    }
}
