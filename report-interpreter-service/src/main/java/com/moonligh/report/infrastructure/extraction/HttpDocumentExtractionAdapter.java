package com.moonligh.report.infrastructure.extraction;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.BoundingBox;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.parse.DocumentExtractionPort;
import com.moonligh.report.domain.parse.ExtractedBlock;
import com.moonligh.report.domain.parse.ExtractedDocument;
import com.moonligh.report.domain.parse.ExtractedPage;
import com.moonligh.report.domain.parse.ExtractedTable;
import com.moonligh.report.domain.parse.ExtractedTableCell;
import com.moonligh.report.domain.parse.ExtractionRequest;
import com.moonligh.report.domain.parse.PageParseStatus;

/**
 * 同步 HTTP 文档抽取适配器（超时 / 5xx / 坏 JSON → 4102）。不做异步回调。
 * 由 {@code ExtractionConfig} 装配。
 */
public class HttpDocumentExtractionAdapter implements DocumentExtractionPort {

    public static final String ENGINE = "http-ocr";

    private final HttpClient httpClient;
    private final ReportProperties.Extraction config;
    private final ObjectMapper json = new ObjectMapper();

    public HttpDocumentExtractionAdapter(HttpClient extractionHttpClient, ReportProperties properties) {
        this.httpClient = extractionHttpClient;
        this.config = properties.getParse().getExtraction();
    }

    /** 同步调用抽取服务并转成文档。 */
    @Override
    public ExtractedDocument extract(ExtractionRequest request) {
        // 请求体超过上限
        if (request.content().length > config.getMaxRequestBytes()) {
            throw fail("REQUEST_TOO_LARGE", "抽取请求体超过上限");
        }
        // 发送抽取请求
        try {
            ExtractionHttpRequest body = new ExtractionHttpRequest(
                    request.requestId(),
                    request.documentHash(),
                    request.schemaVersion(),
                    request.contentType(),
                    Base64.getEncoder().encodeToString(request.content()),
                    request.fileName(),
                    request.idempotencyKey());
            // 序列化请求
            byte[] payload = json.writeValueAsBytes(body);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(config.getBaseUrl()) + "/v1/extract"))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", request.idempotencyKey())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .build();
            // 调用抽取服务
            HttpResponse<InputStream> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
            // 5xx 按依赖失败
            if (response.statusCode() >= 500) {
                throw fail("HTTP_" + response.statusCode(), "抽取服务不可用");
            }
            // 4xx 按请求被拒
            if (response.statusCode() >= 400) {
                throw fail("HTTP_" + response.statusCode(), "抽取请求被拒绝");
            }
            // 读响应，多读一字节用来判断超限
            byte[] responseBytes = response.body().readNBytes((int) Math.min(Integer.MAX_VALUE, config.getMaxResponseBytes() + 1));
            // 响应体超过上限
            if (responseBytes.length > config.getMaxResponseBytes()) {
                throw fail("RESPONSE_TOO_LARGE", "抽取响应体超过上限");
            }
            ExtractionHttpResponse parsed;
            // 反序列化响应
            try {
                parsed = json.readValue(responseBytes, ExtractionHttpResponse.class);
            } catch (IOException e) {
                throw fail("BAD_JSON", "抽取响应 JSON 不合法");
            }
            return toDocument(parsed);
        } catch (BusinessException e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException e) {
            throw fail("TIMEOUT", "抽取超时");
        } catch (InterruptedException e) {
            // 恢复中断标记
            Thread.currentThread().interrupt();
            throw fail("INTERRUPTED", "抽取被中断");
        } catch (IOException e) {
            throw fail("IO_ERROR", "抽取 IO 失败: " + e.getMessage());
        }
    }

    /** 把 HTTP 响应收成抽取文档。 */
    private ExtractedDocument toDocument(ExtractionHttpResponse parsed) {
        // 响应为空
        if (parsed == null) {
            throw fail("EMPTY_RESPONSE", "抽取响应为空");
        }
        // 缺少契约版本
        if (parsed.schemaVersion() == null || parsed.schemaVersion().isBlank()) {
            throw fail("CONTRACT", "缺少 schemaVersion");
        }
        // 缺少处理状态
        if (parsed.processingStatus() == null || parsed.processingStatus().isBlank()) {
            throw fail("CONTRACT", "缺少 processingStatus");
        }
        // 抽取未成功
        if (!"SUCCEEDED".equalsIgnoreCase(parsed.processingStatus())) {
            String code = parsed.errorCode() == null ? "ENGINE_FAILED" : parsed.errorCode();
            throw fail(code, "抽取未成功: " + parsed.processingStatus());
        }
        // 缺少页
        if (parsed.pages() == null || parsed.pages().isEmpty()) {
            throw fail("CONTRACT", "缺少 pages");
        }
        List<ExtractedPage> pages = new ArrayList<>();
        // 逐页转换
        for (ExtractionHttpPage p : parsed.pages()) {
            PageParseStatus status = parseStatus(p.status());
            List<ExtractedBlock> blocks = new ArrayList<>();
            // 有文本块才转换
            if (p.blocks() != null) {
                // 逐块转换
                for (ExtractionHttpBlock b : p.blocks()) {
                    // 收进文本块
                    blocks.add(new ExtractedBlock(
                            b.blockType(), b.text(), toBox(b.bbox()), b.confidence()));
                }
            }
            List<ExtractedTable> tables = new ArrayList<>();
            // 有表格才转换
            if (p.tables() != null) {
                // 逐表转换
                for (ExtractionHttpTable t : p.tables()) {
                    List<ExtractedTableCell> cells = new ArrayList<>();
                    // 有单元格才转换
                    if (t.cells() != null) {
                        // 逐格转换
                        for (ExtractionHttpCell c : t.cells()) {
                            // 收进单元格
                            cells.add(new ExtractedTableCell(c.rowIndex(), c.columnIndex(), c.text(), toBox(c.bbox())));
                        }
                    }
                    // 收进表格
                    tables.add(new ExtractedTable(t.tableId(), toBox(t.bbox()), cells));
                }
            }
            // 收进本页
            pages.add(new ExtractedPage(
                    p.pageIndex(), p.rawText(), blocks, tables, status, p.pageConfidence()));
        }
        String engineVersion = parsed.engineVersion() == null ? "" : parsed.engineVersion();
        return new ExtractedDocument(
                parsed.pageCount() > 0 ? parsed.pageCount() : pages.size(),
                pages,
                parsed.ocrConfidence(),
                parsed.layoutConfidence(),
                parsed.schemaVersion(),
                engineVersion);
    }

    /** 把页状态文本转成枚举。 */
    private static PageParseStatus parseStatus(String raw) {
        // 没写状态按成功
        if (raw == null || raw.isBlank()) {
            return PageParseStatus.SUCCESS;
        }
        // 按枚举名解析页状态
        try {
            return PageParseStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw fail("CONTRACT", "非法页状态: " + raw);
        }
    }

    /** 把框转成坐标。 */
    private static BoundingBox toBox(ExtractionHttpBBox b) {
        // 没有框
        if (b == null) {
            return null;
        }
        return new BoundingBox(b.x(), b.y(), b.width(), b.height());
    }

    /** 去掉基址末尾斜线。 */
    private static String trimSlash(String base) {
        // 没配基址就用本机默认
        if (base == null || base.isBlank()) {
            return "http://127.0.0.1:18093";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    /** 组装解析失败异常。 */
    private static BusinessException fail(String detail, String message) {
        return new BusinessException(ErrorCode.REPORT_PARSE_FAILED, message + " [" + detail + "]");
    }

    /** 抽取请求体。 */
    public record ExtractionHttpRequest(
            /** 请求标识 */
            String requestId,
            /** 文档摘要 */
            String documentHash,
            /** 契约版本 */
            String schemaVersion,
            /** 内容类型 */
            String contentType,
            /** 内容 Base64 */
            String contentBase64,
            /** 文件名 */
            String fileName,
            /** 幂等键 */
            String idempotencyKey) {
    }

    /** 抽取响应。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractionHttpResponse(
            /** 请求标识 */
            String requestId,
            /** 契约版本 */
            String schemaVersion,
            /** 处理状态 */
            String processingStatus,
            /** 页数 */
            int pageCount,
            /** 页列表 */
            List<ExtractionHttpPage> pages,
            /** OCR 置信度 */
            double ocrConfidence,
            /** 版面置信度 */
            double layoutConfidence,
            /** 引擎版本 */
            String engineVersion,
            /** 错误码 */
            String errorCode,
            /** 服务端任务标识 */
            String serverTaskId) {
    }

    /** 抽取页。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractionHttpPage(
            /** 页序号 */
            int pageIndex,
            /** 页文本 */
            String rawText,
            /** 页状态 */
            String status,
            /** 页置信度 */
            double pageConfidence,
            /** 文本块 */
            List<ExtractionHttpBlock> blocks,
            /** 表格 */
            List<ExtractionHttpTable> tables) {
    }

    /** 抽取文本块。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractionHttpBlock(
            /** 块类型 */
            String blockType,
            /** 文本 */
            String text,
            /** 框 */
            ExtractionHttpBBox bbox,
            /** 置信度 */
            double confidence) {
    }

    /** 抽取表格。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractionHttpTable(
            /** 表标识 */
            String tableId,
            /** 框 */
            ExtractionHttpBBox bbox,
            /** 单元格 */
            List<ExtractionHttpCell> cells) {
    }

    /** 抽取单元格。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractionHttpCell(
            /** 行号 */
            int rowIndex,
            /** 列号 */
            int columnIndex,
            /** 文本 */
            String text,
            /** 框 */
            ExtractionHttpBBox bbox) {
    }

    /** 抽取框。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractionHttpBBox(
            /** 横坐标 */
            double x,
            /** 纵坐标 */
            double y,
            /** 宽度 */
            double width,
            /** 高度 */
            double height) {
    }
}
