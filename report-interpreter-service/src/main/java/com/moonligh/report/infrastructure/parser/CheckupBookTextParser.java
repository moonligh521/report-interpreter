package com.moonligh.report.infrastructure.parser;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.SourceEvidence;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ParsedStructure;
import com.moonligh.report.domain.parse.ParsedSubReport;
import com.moonligh.report.domain.parse.ReportParser;
import com.moonligh.report.domain.parse.ReportType;

/**
 * CHECKUP_BOOK 文本夹具解析器。
 * <pre>
 * REPORT_TYPE=CHECKUP_BOOK
 * SUB|subId|title|reportTimeIso|pageIndex
 * INDICATOR|subId|rawName|rawValue|rawUnit|refLow|refHigh|rawText|pageIndex
 * </pre>
 */
@Component
public class CheckupBookTextParser implements ReportParser {

    private static final String TYPE_PREFIX = "REPORT_TYPE=";

    /** 只接体检册文本夹具。 */
    @Override
    public boolean supports(ParseContext context) {
        // 不是体检册就跳过
        if (context.reportType() != ReportType.CHECKUP_BOOK) {
            // 不支持
            return false;
        }
        // 文件名转成小写
        String name = context.fileName() == null ? "" : context.fileName().toLowerCase(Locale.ROOT);
        // 纯文本或体检册后缀才接
        return "text/plain".equalsIgnoreCase(context.contentType()) || name.endsWith(".checkup.txt");
    }

    /** 按行解析体检册子报告和指标。 */
    @Override
    public ParseResult parse(ParseContext context) {
        // 按 UTF-8 读出夹具
        String text = new String(context.content(), StandardCharsets.UTF_8);
        // 准备子报告列表
        List<ParsedSubReport> subs = new ArrayList<>();
        // 按子报告标识索引
        Map<String, ParsedSubReport> byId = new HashMap<>();
        // 准备指标列表
        List<ParsedIndicator> indicators = new ArrayList<>();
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
            // 子报告行
            if (trimmed.startsWith("SUB|")) {
                // 解析子报告
                ParsedSubReport sub = parseSub(trimmed);
                // 收进子报告
                subs.add(sub);
                // 按标识索引
                byId.put(sub.subReportId(), sub);
                // 看下一行
                continue;
            }
            // 指标行
            if (trimmed.startsWith("INDICATOR|")) {
                // 收进指标
                indicators.add(parseIndicator(trimmed, byId));
                // 看下一行
                continue;
            }
            // 其余行无法识别
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "无法识别的体检册行");
        }
        // 没有类型头就失败
        if (!headerSeen) {
            // 抛出缺少类型头
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "缺少 REPORT_TYPE 头");
        }
        // 取指标最低置信度
        double overall = indicators.stream().mapToDouble(i -> i.confidence().min()).min().orElse(0.0);
        // 组装体检册解析结果
        return new ParseResult(
                ReportType.CHECKUP_BOOK, List.copyOf(indicators), overall, null,
                new ParsedStructure(subs, List.of(), List.of(), List.of()));
    }

    /** 校验夹具类型头。 */
    private static void checkHeader(String line) {
        // 不是类型头就失败
        if (!line.startsWith(TYPE_PREFIX)) {
            // 抛出缺少类型头
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "缺少 REPORT_TYPE 头");
        }
        // 取出声明的类型
        String declared = line.substring(TYPE_PREFIX.length()).strip();
        // 声明与体检册不符
        if (!ReportType.CHECKUP_BOOK.name().equals(declared)) {
            // 抛出类型不符
            throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "夹具类型与声明不符");
        }
    }

    /** 解析一条子报告。 */
    private static ParsedSubReport parseSub(String line) {
        // 按竖线拆列
        String[] f = line.split("\\|", -1);
        // 列数不够就失败
        if (f.length < 5) {
            // 抛出格式不合法
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "SUB 行格式不合法");
        }
        // 准备报告时间
        Instant time;
        // 按时间解析
        try {
            // 解析 ISO 时间
            time = Instant.parse(f[3].strip());
        } catch (Exception e) {
            // 时间不合法就失败
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "SUB reportTime 不合法");
        }
        // 组装子报告
        return new ParsedSubReport(f[1].strip(), f[2].strip(), time, requirePage(f[4]));
    }

    /** 解析一条子报告指标。 */
    private static ParsedIndicator parseIndicator(String line, Map<String, ParsedSubReport> byId) {
        // 按竖线拆列
        String[] f = line.split("\\|", -1);
        // 列数不够就失败
        if (f.length < 9) {
            // 抛出格式不合法
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "INDICATOR 行格式不合法");
        }
        // 取出子报告标识
        String subId = f[1].strip();
        // 按标识找子报告
        ParsedSubReport sub = byId.get(subId);
        // 没有对应子报告就失败
        if (sub == null) {
            // 抛出缺少子报告
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "指标缺少对应 SUB: " + subId);
        }
        // 取出原始名称
        String rawName = f[2].strip();
        // 取出原始值
        String rawValue = f[3].strip();
        // 取出原始单位
        String rawUnit = f[4].strip();
        // 解析参考下限
        BigDecimal refLow = LabNormalizer.parseNumber(f[5]);
        // 解析参考上限
        BigDecimal refHigh = LabNormalizer.parseNumber(f[6]);
        // 取出原文
        String rawText = f[7].strip();
        // 空白页号省略，否则必须是整数
        Integer pageIndex = f[8].isBlank() ? null : requirePage(f[8]);
        // 规范化名称、值和单位
        LabNormalizer.Outcome n = LabNormalizer.normalize(rawName, rawValue, rawUnit);
        // 计算各层置信度
        FieldConfidence conf = confidence(n, rawUnit, refLow, refHigh);
        // 记下原文位置
        SourceEvidence evidence = new SourceEvidence(pageIndex, rawText, null);
        // 组装指标并挂到子报告
        return new ParsedIndicator(
                rawName, rawValue, rawUnit, n.canonicalCode(), n.specimenType(),
                n.value(), n.unit(), n.status(), refLow, refHigh, conf, evidence,
                subId, sub.reportTime());
    }

    /** 页号写了就必须是整数。空白页号由调用方先排除。 */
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

    /** 按换算结果给各层置信度。 */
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
