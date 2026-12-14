package com.moonligh.report.infrastructure.parser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedAssessment;
import com.moonligh.report.domain.parse.ParsedFinding;
import com.moonligh.report.domain.parse.ParsedStructure;
import com.moonligh.report.domain.parse.ReportParser;
import com.moonligh.report.domain.parse.ReportType;

/**
 * ECG_REPORT 文本夹具解析器（不依赖波形文件）。
 * <pre>
 * REPORT_TYPE=ECG_REPORT
 * [WAVEFORM_REQUIRED=true]   若声明且无 FINDING → 解析失败
 * FINDING|id|text|pageIndex
 * ASSESSMENT|id|text
 * </pre>
 */
@Component
public class EcgReportTextParser implements ReportParser {

    private static final String TYPE_PREFIX = "REPORT_TYPE=";
    private static final String WAVEFORM_PREFIX = "WAVEFORM_REQUIRED=";

    /** 只接心电文本夹具。 */
    @Override
    public boolean supports(ParseContext context) {
        // 不是心电类型就跳过
        if (context.reportType() != ReportType.ECG_REPORT) {
            // 不支持
            return false;
        }
        // 文件名转成小写
        String name = context.fileName() == null ? "" : context.fileName().toLowerCase(Locale.ROOT);
        // 纯文本或心电夹具后缀才接
        return "text/plain".equalsIgnoreCase(context.contentType()) || name.endsWith(".ecg.txt");
    }

    /** 按行解析心电所见和评估。 */
    @Override
    public ParseResult parse(ParseContext context) {
        // 按 UTF-8 读出夹具
        String text = new String(context.content(), StandardCharsets.UTF_8);
        // 准备所见列表
        List<ParsedFinding> findings = new ArrayList<>();
        // 准备评估列表
        List<ParsedAssessment> assessments = new ArrayList<>();
        // 还没见到类型头
        boolean headerSeen = false;
        // 默认不要求波形
        boolean waveformRequired = false;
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
            // 波形要求行
            if (trimmed.startsWith(WAVEFORM_PREFIX)) {
                // 记下是否要求波形
                waveformRequired = Boolean.parseBoolean(trimmed.substring(WAVEFORM_PREFIX.length()).strip());
                // 看下一行
                continue;
            }
            // 所见行
            if (trimmed.startsWith("FINDING|")) {
                // 收进所见
                findings.add(parseFinding(trimmed));
                // 看下一行
                continue;
            }
            // 评估行
            if (trimmed.startsWith("ASSESSMENT|")) {
                // 收进评估
                assessments.add(parseAssessment(trimmed));
                // 看下一行
                continue;
            }
            // 其余行无法识别
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "无法识别的心电行");
        }
        // 没有类型头就失败
        if (!headerSeen) {
            // 抛出缺少类型头
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "缺少 REPORT_TYPE 头");
        }
        // 要求波形却没有所见
        if (waveformRequired && findings.isEmpty()) {
            // 抛出缺少所见
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "声明 WAVEFORM_REQUIRED 但缺少所见");
        }
        // 空结果置信度为 0
        double conf = findings.isEmpty() && assessments.isEmpty() ? 0.0 : 0.95;
        // 组装心电解析结果
        return new ParseResult(
                ReportType.ECG_REPORT, List.of(), conf, null,
                new ParsedStructure(List.of(), List.of(), findings, assessments));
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
        // 声明与心电不符
        if (!ReportType.ECG_REPORT.name().equals(declared)) {
            // 抛出类型不符
            throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "夹具类型与声明不符");
        }
    }

    /** 解析一条心电所见。 */
    private static ParsedFinding parseFinding(String line) {
        // 按竖线拆列
        String[] f = line.split("\\|", -1);
        // 列数不够就失败
        if (f.length < 3) {
            // 抛出格式不合法
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "FINDING 行格式不合法");
        }
        // 写了页号就必须是整数
        Integer page = null;
        // 行内有页号就解析
        if (f.length > 3 && !f[3].isBlank()) {
            // 页号必须是整数
            page = requirePage(f[3]);
        }
        // 组装所见
        return new ParsedFinding(f[1].strip(), null, f[2].strip(), page);
    }

    /** 解析一条心电评估。 */
    private static ParsedAssessment parseAssessment(String line) {
        // 按竖线拆列
        String[] f = line.split("\\|", -1);
        // 列数不够就失败
        if (f.length < 3) {
            // 抛出格式不合法
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "ASSESSMENT 行格式不合法");
        }
        // 组装评估
        return new ParsedAssessment(f[1].strip(), f[2].strip());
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
