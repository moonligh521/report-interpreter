package com.moonligh.report.api.res;

/**
 * 分层置信度（ocr/structure/extraction/normalization）+ 字段级置信度。
 */
public record FieldConfidence(
        /** 文字识别这一层的把握。 */
        double ocr,
        /** 版面结构这一层的把握。 */
        double structure,
        /** 字段抽取这一层的把握。 */
        double extraction,
        /** 单位和数值换算这一层的把握。 */
        double normalization,
        /** 指标名认对的把握。 */
        double name,
        /** 数值认对的把握。 */
        double value,
        /** 单位认对的把握。 */
        double unit,
        /** 参考区间认对的把握。 */
        double refRange) {

    /** 各层与字段中的最小值，禁止以单一 model score 放行。 */
    public double min() {
        return Math.min(
                Math.min(Math.min(ocr, structure), Math.min(extraction, normalization)),
                Math.min(Math.min(name, value), Math.min(unit, refRange)));
    }
}