package com.moonligh.report.domain.parse;

import java.time.Instant;
import java.util.List;

/**
 * 报告级元信息（解析器产出，强类型）。
 * patientName 为报告自带身份（仅用于一致性比对，不落库、不进日志）；
 * totalPages 为声明的总页数，未知为 null；
 * failedPages / unrecognizedRegions 供 CriticalCoverage 证据（文本夹具沿用）；
 * parseFailedPages / lowConfidencePages 供解析质量门禁（OCR 页状态）；
 * specimenTime 为趋势排序用的标本/报告时间（可空）。
 */
public record ReportMeta(
        /** 报告姓名 */
        String patientName,
        /** 总页数 */
        Integer totalPages,
        /** 覆盖用失败页 */
        List<Integer> failedPages,
        /** 未识别区域 */
        List<String> unrecognizedRegions,
        /** 标本时间 */
        Instant specimenTime,
        /** 低置信页码 */
        List<Integer> lowConfidencePages,
        /** 解析失败页码 */
        List<Integer> parseFailedPages) {

    /** 空元信息 */
    public static final ReportMeta EMPTY =
            new ReportMeta(null, null, List.of(), List.of(), null, List.of(), List.of());

    public ReportMeta(
            String patientName,
            Integer totalPages,
            List<Integer> failedPages,
            List<String> unrecognizedRegions,
            Instant specimenTime) {
        // 低置信页和解析失败页用空列表
        this(patientName, totalPages, failedPages, unrecognizedRegions, specimenTime, List.of(), List.of());
    }

    public ReportMeta(
            String patientName,
            Integer totalPages,
            List<Integer> failedPages,
            List<String> unrecognizedRegions,
            Instant specimenTime,
            List<Integer> lowConfidencePages) {
        // 解析失败页用空列表
        this(patientName, totalPages, failedPages, unrecognizedRegions, specimenTime, lowConfidencePages, List.of());
    }

    public ReportMeta {
        // 失败页为空时用空列表
        failedPages = failedPages == null ? List.of() : List.copyOf(failedPages);
        // 未识别区域为空时用空列表
        unrecognizedRegions = unrecognizedRegions == null ? List.of() : List.copyOf(unrecognizedRegions);
        // 低置信页为空时用空列表
        lowConfidencePages = lowConfidencePages == null ? List.of() : List.copyOf(lowConfidencePages);
        // 解析失败页为空时用空列表
        parseFailedPages = parseFailedPages == null ? List.of() : List.copyOf(parseFailedPages);
    }
}
