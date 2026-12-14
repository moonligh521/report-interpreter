package com.moonligh.report.domain.parse;

/**
 * 页级解析状态。任一关键 FAILED 页时文档不得 PASSED。
 */
public enum PageParseStatus {
    /** 这一页解析成功。 */
    SUCCESS,
    /** 解析完成，但把握偏低。 */
    LOW_CONFIDENCE,
    /** 这一页没有可用内容。 */
    EMPTY,
    /** 这一页解析失败。 */
    FAILED,
    /** 这一页需要人工看。 */
    NEED_MANUAL_REVIEW
}
