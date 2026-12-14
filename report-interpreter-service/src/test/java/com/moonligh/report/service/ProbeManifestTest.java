package com.moonligh.report.service;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.infrastructure.parser.PdfTextLayerProbe;
import com.moonligh.report.domain.parse.ProbeReport;
import com.moonligh.report.domain.parse.ReportType;
import com.moonligh.report.infrastructure.parser.NativePdfParser;
import com.moonligh.report.infrastructure.parser.NativePdfTextStructurer;

class ProbeManifestTest {

    @Test
    void unexpectedProbeErrorIsNotTreatedAsNoProbe() {
        ReportProperties props = new ReportProperties();
        NativePdfParser parser = new NativePdfParser(
                new PdfTextLayerProbe(props), new NativePdfTextStructurer(), props) {
            @Override
            public ProbeReport lastProbe(ParseContext context) {
                throw new IllegalStateException("probe bug");
            }
        };
        ParseContext ctx = new ParseContext("r", ReportType.LAB_PANEL, "a.pdf", "application/pdf", new byte[] {1});
        assertThrows(IllegalStateException.class, () -> ReportParseService.probeOf(parser, ctx));
    }

    @Test
    void businessProbeFailureLeavesProbeFieldEmpty() {
        ReportProperties props = new ReportProperties();
        NativePdfParser parser = new NativePdfParser(
                new PdfTextLayerProbe(props), new NativePdfTextStructurer(), props);
        ParseContext ctx = new ParseContext("r", ReportType.LAB_PANEL, "a.pdf", "application/pdf", new byte[0]);
        assertThrows(BusinessException.class, () -> parser.lastProbe(ctx));
        assertNull(ReportParseService.probeOf(parser, ctx));
    }
}
