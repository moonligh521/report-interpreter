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

    /** 把草稿 JSON 收成块列表。 */
    public static List<DraftBlock> parse(String content) {
        // 空白草稿不收
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("LLM draft JSON is blank");
        }
        String trimmed = stripFence(content.trim());
        // 读出 JSON
        try {
            JsonNode root = JSON.readTree(trimmed);
            JsonNode drafts = root.isArray() ? root : root.get("drafts");
            // 必须是草稿数组
            if (drafts == null || !drafts.isArray()) {
                throw new IllegalArgumentException("drafts array is required");
            }
            List<DraftBlock> out = new ArrayList<>();
            // 逐块解析
            for (JsonNode n : drafts) {
                // 收进草稿块
                out.add(parseBlock(n));
            }
            return List.copyOf(out);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("BAD_JSON: " + e.getMessage(), e);
        }
    }

    /** 解析一个草稿块。 */
    private static DraftBlock parseBlock(JsonNode n) {
        // 必须是对象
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
        // 写了依据才校验
        if (ids != null) {
            // 依据必须是数组
            if (!ids.isArray()) {
                throw new IllegalArgumentException("evidenceIds must be array");
            }
            // 逐条依据
            for (JsonNode id : ids) {
                // 依据必须是非空文本
                if (id == null || !id.isTextual() || id.asText().isBlank()) {
                    throw new IllegalArgumentException("evidenceIds entries must be non-blank text");
                }
                // 收进依据标识
                evidenceIds.add(id.asText());
            }
        }
        return new DraftBlock(
                blockId, claimType, indicatorCode, claimedStatus, claimedValue, claimedUnit, text, evidenceIds);
    }

    /** 拒绝白名单以外的字段。 */
    private static void assertNoUnknownMap(JsonNode n) {
        // 固定字段白名单；出现其它对象型自由扩展则拒收（禁 Map 契约）。
        Iterator<String> names = n.fieldNames();
        // 逐个字段名检查
        while (names.hasNext()) {
            // 取出字段名
            String name = names.next();
            // 非白名单字段直接拒绝
            switch (name) {
                case "blockId", "claimType", "indicatorCode", "claimedStatus",
                        "claimedValue", "claimedUnit", "text", "evidenceIds" -> {
                }
                default -> throw new IllegalArgumentException("unknown draft field: " + name);
            }
        }
    }

    /** 读取必填文本字段。 */
    private static String requiredText(JsonNode n, String field) {
        JsonNode v = n.get(field);
        // 缺文本或空白
        if (v == null || !v.isTextual() || v.asText().isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return v.asText();
    }

    /** 读取可空文本字段。 */
    private static String textOrNull(JsonNode n, String field) {
        JsonNode v = n.get(field);
        // 缺字段按空
        if (v == null || v.isNull()) {
            return null;
        }
        // 不是文本
        if (!v.isTextual()) {
            throw new IllegalArgumentException(field + " must be text");
        }
        String t = v.asText();
        return t.isBlank() ? null : t;
    }

    /** 按枚举名取值。 */
    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw) {
        // 按枚举名取值
        try {
            return Enum.valueOf(type, raw.trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("unknown " + type.getSimpleName() + ": " + raw);
        }
    }

    /** 去掉 Markdown 代码围栏。 */
    private static String stripFence(String content) {
        // 不是围栏就原样返回
        if (!content.startsWith("```")) {
            return content;
        }
        int firstNl = content.indexOf('\n');
        // 围栏后没有换行
        if (firstNl < 0) {
            return content;
        }
        String body = content.substring(firstNl + 1);
        int end = body.lastIndexOf("```");
        return end >= 0 ? body.substring(0, end).trim() : body.trim();
    }
}
