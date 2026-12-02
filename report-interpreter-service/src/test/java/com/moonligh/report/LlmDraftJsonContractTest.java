package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.moonligh.report.domain.interpret.ClaimType;
import com.moonligh.report.domain.interpret.ClaimedStatus;
import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.infrastructure.model.LlmDraftJson;

/** Task2 / RL-5：LLM 草稿 JSON 契约。 */
class LlmDraftJsonContractTest {

    @Test
    void parsesTypedDrafts() {
        List<DraftBlock> drafts = LlmDraftJson.parse("""
                {"drafts":[{
                  "blockId":"b1",
                  "claimType":"FACT",
                  "indicatorCode":"K",
                  "claimedStatus":"NORMAL",
                  "claimedValue":4.2,
                  "claimedUnit":"mmol/L",
                  "text":"K 4.2 mmol/L 正常。",
                  "evidenceIds":["e1"]
                }]}
                """);
        assertEquals(1, drafts.size());
        DraftBlock b = drafts.get(0);
        assertEquals("b1", b.blockId());
        assertEquals(ClaimType.FACT, b.claimType());
        assertEquals(ClaimedStatus.NORMAL, b.claimedStatus());
        assertEquals(new BigDecimal("4.2"), b.claimedValue());
        assertEquals(List.of("e1"), b.evidenceIds());
    }

    @Test
    void rejectsUnknownEnumAndMissingFields() {
        assertThrows(IllegalArgumentException.class, () -> LlmDraftJson.parse("""
                {"drafts":[{"blockId":"b1","claimType":"WEIRD","text":"x","evidenceIds":[]}]}
                """));
        assertThrows(IllegalArgumentException.class, () -> LlmDraftJson.parse("""
                {"drafts":[{"claimType":"FACT","text":"x","evidenceIds":[]}]}
                """));
    }

    @Test
    void rejectsUnknownFieldsAndBlank() {
        assertThrows(IllegalArgumentException.class, () -> LlmDraftJson.parse("""
                {"drafts":[{"blockId":"b1","claimType":"FACT","text":"x","evidenceIds":[],"extra":{}}]}
                """));
        assertThrows(IllegalArgumentException.class, () -> LlmDraftJson.parse(" "));
        assertTrue(LlmDraftJson.parse("{\"drafts\":[]}").isEmpty());
    }
}
