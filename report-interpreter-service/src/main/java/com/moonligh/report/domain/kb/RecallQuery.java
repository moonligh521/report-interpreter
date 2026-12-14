package com.moonligh.report.domain.kb;

/**
 * 召回请求。text 为模糊词（可空）：仅用于关键词重排/收窄，绝不用来猜指标或专科类型；
 * limit 超界时收敛到 [1, MAX_LIMIT]。
 */
public record RecallQuery(
        /** 模糊词，可空。 */
        String text,
        /** 条数上限。 */
        int limit) {

    /** 默认召回条数。 */
    public static final int DEFAULT_LIMIT = 5;
    /** 召回条数上限。 */
    public static final int MAX_LIMIT = 20;

    /** 只按过滤召回，不带模糊词。 */
    public static RecallQuery byFilterOnly() {
        return new RecallQuery(null, DEFAULT_LIMIT);
    }

    /** 是否带了模糊词。 */
    public boolean fuzzy() {
        return text != null && !text.isBlank();
    }

    /** 把条数收敛到默认值与上限之间，非正数用默认值。 */
    public int effectiveLimit() {
        // 非正数用默认条数。
        if (limit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }
}
