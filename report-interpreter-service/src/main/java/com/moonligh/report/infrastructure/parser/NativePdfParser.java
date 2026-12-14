package com.moonligh.report.infrastructure.parser;

import java.io.IOException;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ProbeDecision;
import com.moonligh.report.domain.parse.ProbeReport;
import com.moonligh.report.domain.parse.ReportParser;
import com.moonligh.report.domain.parse.ReportType;

/**
 * 合格文本层 PDF 的 Native 解析器；仅在探针判定 USE_NATIVE 时 supports=true。
 */
@Component
public class NativePdfParser implements ReportParser {

    public static final String PARSER_TYPE = "NATIVE_PDF";
    public static final String PARSER_VERSION = "1.0.0";

    private final PdfTextLayerProbe probe;
    private final NativePdfTextStructurer structurer;
    private final ReportProperties.Limits limits;

    public NativePdfParser(PdfTextLayerProbe probe, NativePdfTextStructurer structurer, ReportProperties properties) {
        this.probe = probe;
        this.structurer = structurer;
        this.limits = properties.getParse().getLimits();
    }

    /** 只接探针判定走文本层的检验 PDF。 */
    @Override
    public boolean supports(ParseContext context) {
        // 不是检验类型就跳过
        if (context.reportType() != ReportType.LAB_PANEL) {
            // 不支持
            return false;
        }
        // 不是 PDF 就跳过
        if (!isPdf(context)) {
            // 不支持
            return false;
        }
        // 探针失败则不接
        try {
            // 探测文本层
            ProbeReport report = probe.probe(context.content());
            // 只有走文本层才接
            return report.decision() == ProbeDecision.USE_NATIVE;
        } catch (BusinessException e) {
            // 探针失败不接
            return false;
        }
    }

    /** 提取文本层并结构化。 */
    @Override
    public ParseResult parse(ParseContext context) {
        // 再探一次文本层
        ProbeReport report = probe.probe(context.content());
        // 不是文本层路由就失败
        if (report.decision() != ProbeDecision.USE_NATIVE) {
            // 抛出路由不符
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "Native 仅处理 USE_NATIVE 路由");
        }
        // 页数超过上限就失败
        if (report.totalPages() > limits.getMaxPdfPages()) {
            // 抛出页数超限
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "PDF 页数超过上限");
        }
        // 抽出纯文本
        String text = extractText(context.content());
        // 交给文本结构化
        return structurer.structure(context.reportType(), text);
    }

    /** 供 Manifest 写入探针结果。 */
    public ProbeReport lastProbe(ParseContext context) {
        // 再探一次文本层
        return probe.probe(context.content());
    }

    /** 判断是不是 PDF。 */
    private static boolean isPdf(ParseContext context) {
        // 类型转成小写
        String mime = context.contentType() == null ? "" : context.contentType().toLowerCase(Locale.ROOT);
        // 文件名转成小写
        String name = context.fileName() == null ? "" : context.fileName().toLowerCase(Locale.ROOT);
        // PDF 类型或后缀才算
        return mime.startsWith("application/pdf") || name.endsWith(".pdf");
    }

    /** 从 PDF 抽出纯文本。 */
    private static String extractText(byte[] pdfBytes) {
        // 打开文档抽文本
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            // 准备抽文本器
            PDFTextStripper stripper = new PDFTextStripper();
            // 抽出全文
            return stripper.getText(doc);
        } catch (IOException e) {
            // 提取失败就抛解析错误
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "PDF 文本提取失败: " + e.getMessage());
        }
    }
}
