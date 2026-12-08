package com.moonligh.report.domain.parse;

/**
 * 文本层探针整份路由决策（本版不做页级混合）。
 */
public enum ProbeDecision {
    /** 直接用文件里的文字层。 */
    USE_NATIVE,
    /** 整份改走图像识别。 */
    USE_OCR,
    /** 文字质量不够，不能自动选择。 */
    NEED_REVIEW
}
