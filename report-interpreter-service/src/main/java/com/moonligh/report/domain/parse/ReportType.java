package com.moonligh.report.domain.parse;

/**
 * 报告类型。P0：LAB_PANEL；P1：CHECKUP_BOOK / ECG_REPORT / US_REPORT；
 * P2：DISCHARGE_SUMMARY / ENDOSCOPY_REPORT。
 * IMAGING_FILM 与其它未知类型一律拒绝（4101）。
 */
public enum ReportType {
    /** 检验单。 */
    LAB_PANEL,
    /** 体检册。 */
    CHECKUP_BOOK,
    /** 心电图报告。 */
    ECG_REPORT,
    /** 超声报告。 */
    US_REPORT,
    /** 出院小结。 */
    DISCHARGE_SUMMARY,
    /** 内镜报告。 */
    ENDOSCOPY_REPORT
}
