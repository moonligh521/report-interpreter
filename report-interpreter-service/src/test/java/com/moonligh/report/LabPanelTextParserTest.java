package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ReportType;
import com.moonligh.report.infrastructure.parser.CheckupBookTextParser;
import com.moonligh.report.infrastructure.parser.LabPanelTextParser;

class LabPanelTextParserTest {

    private final LabPanelTextParser parser = new LabPanelTextParser();

    @Test
    void illegalPageCountFails() {
        assertThrows(BusinessException.class, () -> parse("""
                REPORT_TYPE=LAB_PANEL
                PAGE_COUNT=nope
                ALT|30|U/L|7|40|ALT 30|0
                """));
    }

    @Test
    void omittedPageCountStillParses() {
        var result = parse("""
                REPORT_TYPE=LAB_PANEL
                ALT|30|U/L|7|40|ALT 30
                """);
        assertEquals(1, result.indicators().size());
        assertEquals(null, result.meta().totalPages());
    }

    @Test
    void illegalCheckupPageFails() {
        CheckupBookTextParser checkup = new CheckupBookTextParser();
        String text = """
                REPORT_TYPE=CHECKUP_BOOK
                SUB|sub-blood|血常规|2024-01-10T08:00:00Z|nope
                INDICATOR|sub-blood|ALT|86|U/L|7|40|ALT 86|0
                """;
        assertThrows(BusinessException.class, () -> checkup.parse(new ParseContext(
                "r", ReportType.CHECKUP_BOOK, "x.checkup.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8))));
    }

    private com.moonligh.report.domain.parse.ParseResult parse(String text) {
        return parser.parse(new ParseContext(
                "r", ReportType.LAB_PANEL, "x.lab.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8)));
    }
}
