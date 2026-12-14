package com.moonligh.report.domain.parse;

import java.util.List;

/** 多类型结构骨架：子报告 / 段落 / 所见 / 结论。LAB_PANEL 为空。 */
public record ParsedStructure(
        /** 子报告 */
        List<ParsedSubReport> subReports,
        /** 段落 */
        List<ParsedSection> sections,
        /** 所见 */
        List<ParsedFinding> findings,
        /** 结论 */
        List<ParsedAssessment> assessments) {

    /** 空结构 */
    public static final ParsedStructure EMPTY =
            new ParsedStructure(List.of(), List.of(), List.of(), List.of());

    public ParsedStructure {
        // 子报告为空时用空列表
        subReports = subReports == null ? List.of() : List.copyOf(subReports);
        // 段落为空时用空列表
        sections = sections == null ? List.of() : List.copyOf(sections);
        // 所见为空时用空列表
        findings = findings == null ? List.of() : List.copyOf(findings);
        // 结论为空时用空列表
        assessments = assessments == null ? List.of() : List.copyOf(assessments);
    }

    /** 四类结构是否都空。 */
    public boolean isEmpty() {
        // 子报告、段落、所见和结论都空
        return subReports.isEmpty() && sections.isEmpty() && findings.isEmpty() && assessments.isEmpty();
    }
}
