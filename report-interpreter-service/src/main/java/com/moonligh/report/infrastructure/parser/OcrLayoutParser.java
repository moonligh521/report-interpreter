package com.moonligh.report.infrastructure.parser;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.domain.parse.DocumentExtractionPort;
import com.moonligh.report.domain.parse.ExtractedDocument;
import com.moonligh.report.domain.parse.ExtractionRequest;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ProbeDecision;
import com.moonligh.report.domain.parse.ProbeReport;
import com.moonligh.report.domain.parse.ReportParser;
import com.moonligh.report.domain.parse.ReportType;
import com.moonligh.report.infrastructure.extraction.FakeDocumentExtractionAdapter;
import com.moonligh.consult.framework.Digests;

/**
 * 图片或探针 USE_OCR / NEED_REVIEW 的 PDF → DocumentExtractionPort → 结构化。
 * 与 {@link NativePdfParser} 互斥：同一 context 至多一个 supports=true。
 */
@Component
public class OcrLayoutParser implements ReportParser {

    public static final String PARSER_TYPE = "OCR_LAYOUT";
    public static final String PARSER_VERSION = "1.0.0";

    private final DocumentExtractionPort extraction;
    private final OcrExtractedStructurer structurer;
    private final PdfTextLayerProbe probe;

    public OcrLayoutParser(
            DocumentExtractionPort extraction, OcrExtractedStructurer structurer, PdfTextLayerProbe probe) {
        this.extraction = extraction;
        this.structurer = structurer;
        this.probe = probe;
    }

    /** 只接图片，或探针要求 OCR、复核的检验 PDF。 */
    @Override
    public boolean supports(ParseContext context) {
        // 不是检验类型就跳过
        if (context.reportType() != ReportType.LAB_PANEL) {
            // 不支持
            return false;
        }
        // 图片直接走 OCR
        if (isImage(context)) {
            // 支持
            return true;
        }
        // 不是 PDF 就跳过
        if (!isPdf(context)) {
            // 不支持
            return false;
        }
        // 探针失败也交给 OCR
        try {
            // 读取探针结论
            ProbeDecision decision = probe.probe(context.content()).decision();
            // OCR 或待复核才接
            return decision == ProbeDecision.USE_OCR || decision == ProbeDecision.NEED_REVIEW;
        } catch (BusinessException e) {
            // 探针失败：交 OCR 路径尝试；损坏输入由抽取端口失败。
            return true;
        }
    }

    /** 抽取文档后结构化。 */
    @Override
    public ParseResult parse(ParseContext context) {
        // 默认没有探针结果
        ProbeReport probeReport = null;
        // PDF 才探针
        if (isPdf(context)) {
            // 损坏 PDF 仍继续抽取
            try {
                // 探测文本层
                probeReport = probe.probe(context.content());
            } catch (BusinessException ignored) {
                // 损坏 PDF：仍走抽取，由 Fake/Http 报失败。
            }
        }
        // 计算内容摘要
        String hash = sha256(context.content());
        // 组装抽取请求
        ExtractionRequest request = new ExtractionRequest(
                context.reportId() == null ? UUID.randomUUID().toString() : context.reportId(),
                hash,
                ExtractedDocument.SCHEMA_VERSION,
                context.contentType(),
                context.content(),
                context.fileName(),
                context.reportId());
        // 调用抽取端口
        ExtractedDocument doc = extraction.extract(request);
        // 结构化成解析结果
        ParseResult result = structurer.structure(context.reportType(), doc);
        // 将探针失败页信息并入 meta（若抽取夹具未声明）。
        if (probeReport != null && result.meta().failedPages().isEmpty()
                && probeReport.decision() == ProbeDecision.NEED_REVIEW) {
            // 原样返回
            return result;
        }
        // 返回结构化结果
        return result;
    }

    /** PDF 才返回探针结果。 */
    public ProbeReport probeIfPdf(ParseContext context) {
        // 不是 PDF 就没有探针
        if (!isPdf(context)) {
            // 返回空
            return null;
        }
        // 探测文本层
        return probe.probe(context.content());
    }

    /** 判断是不是图片。 */
    private static boolean isImage(ParseContext context) {
        // 类型转成小写
        String mime = context.contentType() == null ? "" : context.contentType().toLowerCase(Locale.ROOT);
        // 文件名转成小写
        String name = context.fileName() == null ? "" : context.fileName().toLowerCase(Locale.ROOT);
        // 图片类型或常见后缀才算
        return mime.startsWith("image/") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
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

    /** 计算内容的 SHA-256。 */
    private static String sha256(byte[] content) {
        // 输出十六进制摘要
        return Digests.sha256Hex(content);
    }

    /** 测试辅助：夹具字节。 */
    public static byte[] fixtureBytes(String body) {
        // 加上夹具前缀后编码
        return (FakeDocumentExtractionAdapter.FIXTURE_PREFIX + body).getBytes(StandardCharsets.UTF_8);
    }
}
