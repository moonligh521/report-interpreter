package com.moonligh.report.service;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.report.api.res.AssessmentDto;
import com.moonligh.report.api.res.FindingDto;
import com.moonligh.report.api.res.SectionDto;
import com.moonligh.report.api.res.SubReportDto;
import com.moonligh.report.domain.parse.ParsedAssessment;
import com.moonligh.report.domain.parse.ParsedFinding;
import com.moonligh.report.domain.parse.ParsedSection;
import com.moonligh.report.domain.parse.ParsedStructure;
import com.moonligh.report.domain.parse.ParsedSubReport;

/** structure_json ↔ DTO / 领域结构互转（强类型，禁 Map；时间用 ISO 字符串）。 */
final class StructureJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private StructureJson() {
    }

    /** JSON 载体：reportTime 以 ISO-8601 字符串存储，避免额外 Jackson JSR310 依赖。 */
    record StructurePayload(
            /** 子报告。 */
            List<SubReportWire> subReports,
            /** 章节。 */
            List<SectionDto> sections,
            /** 所见。 */
            List<FindingDto> findings,
            /** 评估。 */
            List<AssessmentDto> assessments) {
        /** 空的传输结构。 */
        static StructurePayload empty() {
            // 四段都给空列表
            return new StructurePayload(List.of(), List.of(), List.of(), List.of());
        }

        /** 子报告转成对外对象。 */
        List<SubReportDto> toSubReportDtos() {
            // 没有子报告则空列表
            return subReports == null ? List.of() : subReports.stream().map(SubReportWire::toDto).toList();
        }
    }

    /** 子报告传输行。 */
    record SubReportWire(
            /** 子报告标识。 */
            String subReportId,
            /** 标题。 */
            String title,
            /** 报告时间，ISO-8601。 */
            String reportTime,
            /** 页码。 */
            Integer pageIndex) {
        /** 转成子报告，时间按 ISO 解析。 */
        SubReportDto toDto() {
            // 空白时间当空
            Instant t = reportTime == null || reportTime.isBlank() ? null : Instant.parse(reportTime);
            // 组装子报告
            return new SubReportDto(subReportId, title, t, pageIndex);
        }

        /** 从领域子报告转成传输行。 */
        static SubReportWire from(ParsedSubReport s) {
            // 时间写成 ISO 字符串
            return new SubReportWire(
                    s.subReportId(), s.title(),
                    s.reportTime() == null ? null : s.reportTime().toString(), s.pageIndex());
        }
    }

    /** 把领域结构写成 JSON。 */
    static String write(ParsedStructure structure) {
        // 先转成传输结构
        StructurePayload p = fromDomain(structure);
        // 写成 JSON
        try {
            return JSON.writeValueAsString(p);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 把 JSON 读成传输结构。空白当空结构。 */
    static StructurePayload read(String json) {
        // 空白当空结构
        if (json == null || json.isBlank()) {
            return StructurePayload.empty();
        }
        // 按传输结构反序列化
        try {
            StructurePayload p = JSON.readValue(json, StructurePayload.class);
            // 读出空则当空结构
            return p == null ? StructurePayload.empty() : p;
        } catch (JsonProcessingException e) {
            // 反序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 领域结构转成传输结构。 */
    static StructurePayload fromDomain(ParsedStructure structure) {
        // 空结构用空对象
        ParsedStructure s = structure == null ? ParsedStructure.EMPTY : structure;
        // 子报告、章节、所见和评估分别映射
        return new StructurePayload(
                s.subReports().stream().map(SubReportWire::from).toList(),
                s.sections().stream().map(x -> new SectionDto(x.id(), x.title())).toList(),
                s.findings().stream()
                        .map(x -> new FindingDto(x.id(), x.sectionId(), x.text(), x.pageIndex()))
                        .toList(),
                s.assessments().stream().map(x -> new AssessmentDto(x.id(), x.text())).toList());
    }

    /** 传输结构转回领域结构。 */
    static ParsedStructure toDomain(StructurePayload p) {
        // 空则用空传输结构
        StructurePayload s = p == null ? StructurePayload.empty() : p;
        // 子报告空则空列表
        List<SubReportWire> subs = s.subReports() == null ? List.of() : s.subReports();
        // 转回领域结构，缺的列表当空
        return new ParsedStructure(
                subs.stream()
                        .map(x -> new ParsedSubReport(
                                x.subReportId(), x.title(),
                                x.reportTime() == null || x.reportTime().isBlank()
                                        ? null : Instant.parse(x.reportTime()),
                                x.pageIndex()))
                        .toList(),
                s.sections() == null ? List.of()
                        : s.sections().stream().map(x -> new ParsedSection(x.id(), x.title())).toList(),
                s.findings() == null ? List.of()
                        : s.findings().stream()
                                .map(x -> new ParsedFinding(x.id(), x.sectionId(), x.text(), x.pageIndex()))
                                .toList(),
                s.assessments() == null ? List.of()
                        : s.assessments().stream().map(x -> new ParsedAssessment(x.id(), x.text())).toList());
    }
}
