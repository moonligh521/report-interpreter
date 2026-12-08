package com.moonligh.report.infrastructure.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.report.domain.interpret.ClaimType;
import com.moonligh.report.domain.interpret.ClaimedStatus;
import com.moonligh.report.domain.interpret.DraftBlock;

/**
 * LLM 草稿 JSON ↔ {@link DraftBlock} 契约解析。禁 Map；缺字段 / 未知枚举 → 失败。
 */
public final class LlmDraftJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private LlmDraftJson() {
    }

    public static List<DraftBlock> parse(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("LLM draft JSON is blank");
        }
        String trimmed = stripFence(content.trim());
        try {
            JsonNode root = JSON.readTree(trimmed);
            JsonNode drafts = root.isArray() ? root : root.get("drafts");
            if (drafts == null || !drafts.isArray()) {
                throw new IllegalArgumentException("drafts array is required");
            }
            List<DraftBlock> out = new ArrayList<>();
            for (JsonNode n : drafts) {
                out.add(parseBlock(n));
            }
            return List.copyOf(out);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("BAD_JSON: " + e.getMessage(), e);
        }
    }

    private static DraftBlock parseBlock(JsonNode n) {
        if (n == null || !n.isObject()) {
            throw new IllegalArgumentException("draft block must be object");
        }
        assertNoUnknownMap(n);
        String blockId = requiredText(n, "blockId");
        ClaimType claimType = enumValue(ClaimType.class, requiredText(n, "claimType"));
        String indicatorCode = textOrNull(n, "indicatorCode");
        ClaimedStatus claimedStatus = n.hasNonNull("claimedStatus")
                ? enumValue(ClaimedStatus.class, n.get("claimedStatus").asText())
                : ClaimedStatus.NONE;
        BigDecimal claimedValue = n.hasNonNull("claimedValue") ? new BigDecimal(n.get("claimedValue").asText()) : null;
        String claimedUnit = textOrNull(n, "claimedUnit");
        String text = requiredText(n, "text");
        List<String> evidenceIds = new ArrayList<>();
        JsonNode ids = n.get("evidenceIds");
        if (ids != null) {
            if (!ids.isArray()) {
                throw new IllegalArgumentException("evidenceIds must be array");
            }
            for (JsonNode id : ids) {
                if (id == null || !id.isTextual() || id.asText().isBlank()) {
                    throw new IllegalArgumentException("evidenceIds entries must be non-blank text");
                }
                evidenceIds.add(id.asText());
            }
        }
        return new DraftBlock(
                blockId, claimType, indicatorCode, claimedStatus, claimedValue, claimedUnit, text, evidenceIds);
    }

    private static void assertNoUnknownMap(JsonNode n) {
        // 固定字段白名单；出现其它对象型自由扩展则拒收（禁 Map 契约）。
        Iterator<String> names = n.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            switch (name) {
                case "blockId", "claimType", "indicatorCode", "claimedStatus",
                        "claimedValue", "claimedUnit", "text", "evidenceIds" -> {
                }
                default -> throw new IllegalArgumentException("unknown draft field: " + name);
            }
        }
    }

    private static String requiredText(JsonNode n, String field) {
        JsonNode v = n.get(field);
        if (v == null || !v.isTextual() || v.asText().isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return v.asText();
    }

    private static String textOrNull(JsonNode n, String field) {
        JsonNode v = n.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        if (!v.isTextual()) {
            throw new IllegalArgumentException(field + " must be text");
        }
        String t = v.asText();
        return t.isBlank() ? null : t;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw) {
        try {
            return Enum.valueOf(type, raw.trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("unknown " + type.getSimpleName() + ": " + raw);
        }
    }

    private static String stripFence(String content) {
        if (!content.startsWith("```")) {
            return content;
        }
        int firstNl = content.indexOf('\n');
        if (firstNl < 0) {
            return content;
        }
        String body = content.substring(firstNl + 1);
        int end = body.lastIndexOf("```");
        return end >= 0 ? body.substring(0, end).trim() : body.trim();
    }
}
