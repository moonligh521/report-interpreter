package com.moonligh.report.api.res;

/**
 * 指标原文证据：pageIndex 与 rawText 为关键指标必填。
 */
public record SourceEvidence(
        /** 原文所在页。 */
        Integer pageIndex,
        /** 原文片段。 */
        String rawText,
        /** 页内区域。 */
        BoundingBox region) {
}