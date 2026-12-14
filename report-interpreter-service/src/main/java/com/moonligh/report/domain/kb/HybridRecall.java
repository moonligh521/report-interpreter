package com.moonligh.report.domain.kb;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 混合召回：结构化过滤（indicatorCode / specialty，下推存储层）为主，模糊词关键词重排为辅。
 *
 * <p>fail-closed 不变式（对齐菜品推荐检索 §5/§6）：
 * <ul>
 *   <li>有强制过滤时，存储异常 / 过滤后为空 / 关键词无命中 ⇒ 返回空列表 + 空因，绝不退回全库；</li>
 *   <li>存储层返回的分片还要经 {@link RecallFilter#accepts} 二次校验，存储层漏过滤也不会外泄；</li>
 *   <li>{@link #intersect} 的 ids 为空 ⇒ 空列表，调用方想要「全库」必须显式走无过滤路径。</li>
 * </ul>
 * 不用向量猜指标类型：模糊词只在已过滤候选内做关键词打分。
 */
public class HybridRecall {

    /** 已发布分片只读端口。 */
    private final KbChunkStore store;
    /** 当前时间。 */
    private final Clock clock;

    public HybridRecall(KbChunkStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** 检索分片，不带空因。 */
    public List<KnowledgeChunk> search(RecallQuery query, RecallFilter filter) {
        return searchWithReport(query, filter).chunks();
    }

    /** 检索并返回分片、空因和过滤表达式。 */
    public RecallResult searchWithReport(RecallQuery query, RecallFilter filter) {
        RecallQuery q = query == null ? RecallQuery.byFilterOnly() : query;
        RecallFilter f = filter == null ? RecallFilter.NONE : filter;
        String expr = f.expr();

        List<KnowledgeChunk> candidates;
        // 向存储层取已发布分片。
        try {
            candidates = store.listPublished(clock.instant(), f.indicatorCode(), f.specialty());
        } catch (RuntimeException e) {
            // 存储异常则返回不可用。
            return RecallResult.empty(RecallEmptyReason.STORE_UNAVAILABLE, expr);
        }
        // 存储层给出空引用则视为不可用。
        if (candidates == null) {
            return RecallResult.empty(RecallEmptyReason.STORE_UNAVAILABLE, expr);
        }
        // 再按过滤条件筛一遍。
        List<KnowledgeChunk> filtered = candidates.stream().filter(f::accepts).toList();
        // 过滤后没有分片则按有无条件返回空因。
        if (filtered.isEmpty()) {
            return RecallResult.empty(
                    f.hasFilter() ? RecallEmptyReason.SCALAR_EMPTY : RecallEmptyReason.NO_PUBLISHED_INTERSECT, expr);
        }

        List<KnowledgeChunk> ranked;
        // 有模糊词则在候选内打分。
        if (q.fuzzy()) {
            List<Scored> scored = new ArrayList<>();
            // 逐片打分，只保留命中的。
            for (KnowledgeChunk c : filtered) {
                int score = keywordScore(q.text(), c);
                // 有命中才留下。
                if (score > 0) {
                    // 写入打分结果。
                    scored.add(new Scored(c, score));
                }
            }
            Set<String> hitIds = new HashSet<>();
            // 收集命中分片标识。
            scored.forEach(s -> hitIds.add(s.chunk().chunkId()));
            List<KnowledgeChunk> hit = intersect(filtered, hitIds);
            // 关键词无命中则返回空。
            if (hit.isEmpty()) {
                return RecallResult.empty(RecallEmptyReason.KEYWORD_EMPTY, expr);
            }
            // 按分数从高到低、分片标识升序。
            scored.sort(Comparator
                    .comparingInt((Scored s) -> -s.score())
                    .thenComparing(s -> s.chunk().chunkId()));
            // 按分数取出分片。
            ranked = scored.stream().map(Scored::chunk).toList();
        } else {
            ranked = new ArrayList<>(filtered);
            // 无模糊词时按分片标识排序。
            ranked.sort(Comparator.comparing(KnowledgeChunk::chunkId));
        }
        // 截到条数上限。
        List<KnowledgeChunk> top = ranked.stream().limit(q.effectiveLimit()).toList();
        return new RecallResult(top, RecallEmptyReason.NONE, top.size(), expr);
    }

    /**
     * 已发布目录与召回 id 取交集。ids 为空 ⇒ 空列表（不是全库）；交集为空 ⇒ 空列表。
     */
    public static List<KnowledgeChunk> intersect(List<KnowledgeChunk> published, Set<String> recalledIds) {
        // 目录或召回标识为空则没有交集。
        if (published == null || published.isEmpty() || recalledIds == null || recalledIds.isEmpty()) {
            return List.of();
        }
        Set<String> ids = new HashSet<>(recalledIds);
        // 只保留标识落在召回集合里的分片。
        return published.stream().filter(c -> ids.contains(c.chunkId())).toList();
    }

    /** 分片及其关键词得分。 */
    private record Scored(
            /** 知识分片。 */
            KnowledgeChunk chunk,
            /** 关键词得分。 */
            int score) {
    }

    /** 关键词打分：ASCII 词整词匹配 + 中文二元组匹配。 */
    static int keywordScore(String text, KnowledgeChunk chunk) {
        String haystack = ((chunk.title() == null ? "" : chunk.title()) + " "
                + (chunk.content() == null ? "" : chunk.content())).toLowerCase();
        int score = 0;
        // 逐个词看是否出现。
        for (String token : tokens(text)) {
            // 正文含该词则加分。
            if (haystack.contains(token)) {
                // 命中加一分。
                score++;
            }
        }
        return score;
    }

    /** 把检索词拆成英文词和中文二元组。 */
    private static List<String> tokens(String text) {
        String t = text.toLowerCase().strip();
        List<String> out = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        List<Character> han = new ArrayList<>();
        // 逐字符拆英文词和汉字。
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            // 半角字母数字并入英文词。
            if (Character.isLetterOrDigit(ch) && ch < 128) {
                // 先吐出已积累的汉字。
                flushHan(han, out);
                // 写入当前字符。
                word.append(ch);
            // 汉字则结束英文词并积累。
            } else if (Character.isLetterOrDigit(ch)) {
                // 英文词已结束则收下。
                if (word.length() > 0) {
                    // 写入英文词。
                    out.add(word.toString());
                    // 清空英文词缓冲。
                    word.setLength(0);
                }
                // 积累汉字。
                han.add(ch);
            } else {
                // 分隔符前收下英文词。
                if (word.length() > 0) {
                    // 写入英文词。
                    out.add(word.toString());
                    // 清空英文词缓冲。
                    word.setLength(0);
                }
                // 吐出已积累的汉字。
                flushHan(han, out);
            }
        }
        // 收尾收下英文词。
        if (word.length() > 0) {
            // 写入英文词。
            out.add(word.toString());
        }
        // 收尾吐出汉字。
        flushHan(han, out);
        return out;
    }

    /** 把积累的汉字收成单字或二元组并清空。 */
    private static void flushHan(List<Character> han, List<String> out) {
        // 单个汉字直接收下。
        if (han.size() == 1) {
            // 写入单字。
            out.add(String.valueOf(han.get(0)));
        }
        // 相邻汉字组成二元组。
        for (int i = 0; i + 1 < han.size(); i++) {
            // 写入二元组。
            out.add("" + han.get(i) + han.get(i + 1));
        }
        // 清空汉字缓冲。
        han.clear();
    }
}
