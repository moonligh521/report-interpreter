package com.moonligh.report;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.interpret.ClaimType;
import com.moonligh.report.domain.interpret.ClaimedStatus;
import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.domain.interpret.GuardOutcome;
import com.moonligh.report.domain.interpret.IndicatorFact;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.interpret.InterpretationOutputGuard;
import com.moonligh.report.domain.interpret.InterpretationValidator;
import com.moonligh.report.domain.interpret.ValidationStatus;
import com.moonligh.report.domain.rule.ReferenceStatus;
import com.moonligh.report.infrastructure.model.FakeInterpretationModel;
import com.moonligh.report.infrastructure.model.HttpOpenAiInterpretationModel;

/** RL-1 / RL-4：Fake 不回退；Http 改数经 Guard 拒绝外发。 */
class RealLlmAcceptanceTest {

    private WireMockServer server;
    private HttpOpenAiInterpretationModel httpModel;
    private final InterpretationOutputGuard guard = new InterpretationOutputGuard(new InterpretationValidator());

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        ReportProperties props = new ReportProperties();
        props.getInterpretation().getLlm().setBaseUrl("http://127.0.0.1:" + server.port());
        props.getInterpretation().getLlm().setReadTimeoutMs(1_000);
        props.getInterpretation().getLlm().setPromptVersion("prompt-v1");
        httpModel = new HttpOpenAiInterpretationModel(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(), props);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void rl1_fakeStillProducesValidDrafts() {
        InterpretationContext ctx = altHighCtx();
        assertTrue(new FakeInterpretationModel().generate(ctx, 1).stream()
                .anyMatch(b -> b.claimType() == ClaimType.FACT || b.claimType() == ClaimType.GUIDELINE));
        GuardOutcome outcome = guard.guard(new FakeInterpretationModel(), ctx, 2);
        assertFalse(outcome.terminated());
        assertFalse(outcome.passed().isEmpty());
    }

    @Test
    void rl4_tamperedValueFromHttpIsNotEmitted() {
        // 真值 85，模型谎称 58 → Validator RETRYABLE，Guard 不得外发含 58 的块。
        server.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                        {"choices":[{"message":{"content":"{\\"drafts\\":[{\
                        \\"blockId\\":\\"bad\\",\\"claimType\\":\\"FACT\\",\\"indicatorCode\\":\\"ALT\\",\
                        \\"claimedStatus\\":\\"HIGH\\",\\"claimedValue\\":58,\\"claimedUnit\\":\\"U/L\\",\
                        \\"text\\":\\"ALT 检测值 58 U/L，高于参考范围（7–40 U/L）。\\",\\"evidenceIds\\":[]}]}"}}]}
                        """.replace("\\\n", ""))));
        InterpretationContext ctx = altHighCtx();
        GuardOutcome outcome = guard.guard(httpModel, ctx, 2);
        assertEquals(ValidationStatus.RETRYABLE, outcome.overall());
        for (DraftBlock b : outcome.passed()) {
            assertFalse(b.text().contains("58"), b.text());
        }
        assertTrue(outcome.passed().isEmpty());
    }

    private static InterpretationContext altHighCtx() {
        IndicatorFact alt = new IndicatorFact(
                "i-alt", "ALT", "丙氨酸氨基转移酶", new BigDecimal("85"), "U/L",
                new BigDecimal("7"), new BigDecimal("40"), ReferenceStatus.HIGH, false);
        return new InterpretationContext(List.of(alt), List.of(), true);
    }
}
