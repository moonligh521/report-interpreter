package com.moonligh.report;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.moonligh.report.domain.interpret.EvidenceItem;
import com.moonligh.report.domain.interpret.IndicatorFact;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.rule.ReferenceStatus;
import com.moonligh.report.infrastructure.model.HttpOpenAiInterpretationModel;

/** RL-2 / RL-3：OpenAI 兼容 HTTP 解读适配。 */
class HttpOpenAiInterpretationModelTest {

    private WireMockServer server;
    private HttpOpenAiInterpretationModel model;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        ReportProperties props = new ReportProperties();
        props.getInterpretation().setModelAdapter("http-openai");
        props.getInterpretation().getLlm().setBaseUrl("http://127.0.0.1:" + server.port());
        props.getInterpretation().getLlm().setApiKey("test-key");
        props.getInterpretation().getLlm().setPromptVersion("prompt-v1");
        props.getInterpretation().getLlm().setReadTimeoutMs(1_000);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        model = new HttpOpenAiInterpretationModel(client, props);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void success200MapsDraftBlocksAndSendsPromptVersion() {
        server.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                        {"choices":[{"message":{"role":"assistant","content":"{\\"drafts\\":[{\
                        \\"blockId\\":\\"d1\\",\\"claimType\\":\\"FACT\\",\\"indicatorCode\\":\\"K\\",\
                        \\"claimedStatus\\":\\"NORMAL\\",\\"claimedValue\\":4.2,\\"claimedUnit\\":\\"mmol/L\\",\
                        \\"text\\":\\"K 4.2 mmol/L 正常。\\",\\"evidenceIds\\":[]}]}"}}]}
                        """.replace("\\\n", ""))));
        List<DraftBlock> drafts = model.generate(sampleCtx(), 1);
        assertEquals(1, drafts.size());
        assertEquals(ClaimType.FACT, drafts.get(0).claimType());
        assertEquals(ClaimedStatus.NORMAL, drafts.get(0).claimedStatus());
        server.verify(postRequestedFor(urlEqualTo("/v1/chat/completions"))
                .withHeader("Authorization", equalTo("Bearer test-key"))
                .withRequestBody(containing("promptVersion=prompt-v1")));
    }

    @Test
    void http5xxFails() {
        server.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse().withStatus(503)));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> model.generate(sampleCtx(), 1));
        assertTrue(ex.getMessage().contains("HTTP_503"));
    }

    @Test
    void timeoutFails() {
        server.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse()
                .withStatus(200)
                .withFixedDelay(2_500)
                .withBody("{}")));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> model.generate(sampleCtx(), 1));
        assertTrue(ex.getMessage().contains("TIMEOUT"));
    }

    @Test
    void badJsonFails() {
        server.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                        {"choices":[{"message":{"content":"not-json"}}]}
                        """)));
        assertThrows(IllegalArgumentException.class, () -> model.generate(sampleCtx(), 1));
    }

    private static InterpretationContext sampleCtx() {
        IndicatorFact k = new IndicatorFact(
                "i1", "K", "钾", new BigDecimal("4.2"), "mmol/L",
                new BigDecimal("3.5"), new BigDecimal("5.3"), ReferenceStatus.NORMAL, false);
        EvidenceItem e = new EvidenceItem("e1", "doc1", "title", "body", "url", "K");
        return new InterpretationContext(List.of(k), List.of(e), true);
    }
}
