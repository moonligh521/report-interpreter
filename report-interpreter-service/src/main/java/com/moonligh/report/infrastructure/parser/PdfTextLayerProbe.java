package com.moonligh.report.infrastructure.parser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.parse.ProbeDecision;
import com.moonligh.report.domain.parse.ProbeReport;

/**
 * PDF 文本层可用性探针：可解释路由，非整页「有字即合格」。
 * 放在 infrastructure：要读 PDF 字节和解析配置。领域只保留 {@link ProbeReport}。
 */
@Component
public class PdfTextLayerProbe {

    private final ReportProperties.Probe thresholds;

    public PdfTextLayerProbe(ReportProperties properties) {
        this.thresholds = properties.getParse().getProbe();
    }

    /** 打开 PDF 并按页评估文本层。 */
    public ProbeReport probe(byte[] pdfBytes) {
        // 内容为空就失败
        if (pdfBytes == null || pdfBytes.length == 0) {
            // 抛出内容为空
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "PDF 内容为空");
        }
        // 打开文档逐页抽文本
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            // 读取总页数
            int totalPages = doc.getNumberOfPages();
            // 没有有效页
            if (totalPages <= 0) {
                // 按待复核返回
                return failOpenReview(0, "PDF 无有效页面");
            }
            // 准备抽文本器
            PDFTextStripper stripper = new PDFTextStripper();
            // 准备各页文本
            List<String> pages = new ArrayList<>();
            // 逐页抽取
            for (int i = 1; i <= totalPages; i++) {
                // 设定本页起点
                stripper.setStartPage(i);
                // 设定本页终点
                stripper.setEndPage(i);
                // 抽出本页文本
                String pageText = stripper.getText(doc);
                // 空文本按空串收下
                pages.add(pageText == null ? "" : pageText);
            }
            // 按页文本评估
            return evaluate(pages);
        } catch (IOException e) {
            // 探测失败就抛解析错误
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "PDF 文本层探测失败: " + e.getMessage());
        }
    }

    /** 按页文本评估（单测可注入乱码/过稀场景，不依赖字体编码）。 */
    public ProbeReport evaluate(List<String> pageTexts) {
        // 没有页面
        if (pageTexts == null || pageTexts.isEmpty()) {
            // 按待复核返回
            return failOpenReview(0, "PDF 无有效页面");
        }
        // 记下总页数
        int totalPages = pageTexts.size();
        // 非空页计数
        int nonEmpty = 0;
        // 总字符数
        int totalChars = 0;
        // 可提取字符数
        int extractable = 0;
        // 参与统计的字符数
        int considered = 0;
        // 逐页统计
        for (String pageText : pageTexts) {
            // 空白页按空串
            String normalized = pageText == null ? "" : pageText.strip();
            // 非空页加一
            if (!normalized.isEmpty()) {
                // 非空页加一
                nonEmpty++;
            }
            // 累加字符数
            totalChars += normalized.length();
            // 逐字符判断
            for (int c = 0; c < normalized.length(); c++) {
                // 取出当前字符
                char ch = normalized.charAt(c);
                // 空白不参与比例
                if (Character.isWhitespace(ch)) {
                    // 看下一个字符
                    continue;
                }
                // 计入参与字符
                considered++;
                // 可提取则加一
                if (isExtractable(ch)) {
                    // 可提取字符加一
                    extractable++;
                }
            }
        }
        // 计算非空页比例
        double nonEmptyRatio = (double) nonEmpty / totalPages;
        // 没有参与字符则比例为 0
        double extractableRatio = considered == 0 ? 0.0 : (double) extractable / considered;
        // 计算页均字符
        double avgChars = (double) totalChars / totalPages;

        // 非空页是否达标
        boolean nonEmptyOk = nonEmptyRatio >= thresholds.getMinNonEmptyPageRatio();
        // 可提取比例是否达标
        boolean extractableOk = extractableRatio >= thresholds.getMinExtractableCharRatio();
        // 页均密度是否达标
        boolean densityOk = avgChars >= thresholds.getMinAverageCharsPerPage();
        // 总字符是否达标
        boolean totalOk = totalChars >= thresholds.getMinTotalChars();

        // 准备原因
        List<String> reasons = new ArrayList<>();
        // 准备路由结论
        ProbeDecision decision;
        // 非空、可提取或总字符不达标就走 OCR
        if (!nonEmptyOk || !extractableOk || !totalOk) {
            // 走 OCR
            decision = ProbeDecision.USE_OCR;
            // 非空页比例过低
            if (!nonEmptyOk) {
                // 记下非空页原因
                reasons.add("非空页比例过低: " + format(nonEmptyRatio));
            }
            // 可提取比例过低
            if (!extractableOk) {
                // 记下乱码原因
                reasons.add("可提取字符比例过低(疑似乱码): " + format(extractableRatio));
            }
            // 总字符过低
            if (!totalOk) {
                // 记下总字符原因
                reasons.add("总字符数过低: " + totalChars);
            }
        } else if (!densityOk) {
            // 密度不够就待复核
            decision = ProbeDecision.NEED_REVIEW;
            // 记下密度原因
            reasons.add("页面文本密度过低: " + format(avgChars));
        } else {
            // 指标达标走文本层
            decision = ProbeDecision.USE_NATIVE;
            // 记下达标原因
            reasons.add("文本层指标达标，走 Native");
        }
        // 组装探针报告
        return new ProbeReport(
                decision, totalPages, nonEmpty, nonEmptyRatio, extractableRatio, avgChars, totalChars,
                nonEmptyOk, extractableOk, densityOk, totalOk, reasons);
    }

    /** 无有效页时按待复核返回。 */
    private static ProbeReport failOpenReview(int pages, String reason) {
        // 组装待复核报告
        return new ProbeReport(
                ProbeDecision.NEED_REVIEW, pages, 0, 0, 0, 0, 0,
                false, false, false, false, List.of(reason));
    }

    /** 判断字符能否当文本层内容。 */
    private static boolean isExtractable(char ch) {
        // 替换符和控制符不算
        if (ch == '\uFFFD' || Character.isISOControl(ch)) {
            // 不可提取
            return false;
        }
        // 查字符区
        Character.UnicodeBlock block = Character.UnicodeBlock.of(ch);
        // 特殊区不算
        if (block == Character.UnicodeBlock.SPECIALS) {
            // 不可提取
            return false;
        }
        // 字母、数字或标点才算
        return Character.isLetterOrDigit(ch)
                || Character.getType(ch) == Character.OTHER_LETTER
                || isPunctuationOrSymbol(ch);
    }

    /** 判断是不是标点或符号。 */
    private static boolean isPunctuationOrSymbol(char ch) {
        // 取字符类别
        int type = Character.getType(ch);
        // 常见标点、符号和夹具分隔符
        return type == Character.CONNECTOR_PUNCTUATION
                || type == Character.DASH_PUNCTUATION
                || type == Character.START_PUNCTUATION
                || type == Character.END_PUNCTUATION
                || type == Character.OTHER_PUNCTUATION
                || type == Character.MATH_SYMBOL
                || type == Character.CURRENCY_SYMBOL
                || ch == '|' || ch == '=' || ch == '.' || ch == ',' || ch == ':' || ch == ';';
    }

    /** 把比例格式成三位小数。 */
    private static String format(double v) {
        // 固定三位小数
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }
}
