package com.moonligh.report.domain.kb;

/**
 * 结构化召回过滤：指标码 / 专科。任一非空即为「强制过滤」——
 * 此时检索失败或为空一律返回空列表，禁止退回全库（fail-closed）。
 */
public record RecallFilter(
        /** 指标码，空表示不按指标过滤。 */
        String indicatorCode,
        /** 专科，空表示不按专科过滤。 */
        String specialty) {

    /** 不过滤。 */
    public static final RecallFilter NONE = new RecallFilter(null, null);

    /** 用指标码和专科构造过滤，空白视为不限。 */
    public static RecallFilter ofIndicator(String indicatorCode, String specialty) {
        return new RecallFilter(blankToNull(indicatorCode), blankToNull(specialty));
    }

    /** 是否带了强制过滤条件。 */
    public boolean hasFilter() {
        return indicatorCode != null && !indicatorCode.isBlank()
                || specialty != null && !specialty.isBlank();
    }

    /** 分片是否满足本过滤（防御式二次校验，不信任存储层已按条件过滤）。 */
    public boolean accepts(KnowledgeChunk chunk) {
        // 指标码对不上则拒绝。
        if (indicatorCode != null && !indicatorCode.isBlank() && !indicatorCode.equals(chunk.indicatorCode())) {
            return false;
        }
        return specialty == null || specialty.isBlank() || specialty.equals(chunk.specialty());
    }

    /** 日志 / 指标用的过滤表达式（不含任何患者数据）。 */
    public String expr() {
        StringBuilder sb = new StringBuilder();
        // 有指标码就写进表达式。
        if (indicatorCode != null && !indicatorCode.isBlank()) {
            // 写入指标码条件。
            sb.append("indicatorCode==").append(indicatorCode);
        }
        // 有专科就写进表达式。
        if (specialty != null && !specialty.isBlank()) {
            // 前面已有条件则补连接符。
            if (sb.length() > 0) {
                // 写入并且。
                sb.append(" && ");
            }
            // 写入专科条件。
            sb.append("specialty==").append(specialty);
        }
        return sb.toString();
    }

    /** 空白转成空，其余去掉首尾空白。 */
    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
