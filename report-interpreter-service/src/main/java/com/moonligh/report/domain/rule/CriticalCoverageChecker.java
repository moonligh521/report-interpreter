package com.moonligh.report.domain.rule;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import com.moonligh.report.api.res.CriticalCoverageEvidence;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ReportMeta;

/**
 * 可验证的危急覆盖判定（证据驱动，不信任「模型声称完成」）。
 * <ul>
 *   <li>UNKNOWN：没有任何已处理页；或声明了总页数但存在既未处理也未报失败的页</li>
 *   <li>PARTIAL：有失败页 / 无法归属或无法规范化的指标 / 未识别文本区</li>
 *   <li>COMPLETE：以上皆无，且每个已处理页都有可回溯的指标证据</li>
 * </ul>
 * 未声明总页数时（金标文本夹具），以指标出现的页为已处理页；真实 OCR 解析器必须声明总页数。
 */
public final class CriticalCoverageChecker {

    /** 按页证据判定危急覆盖。 */
    public CriticalCoverageResult check(List<ParsedIndicator> indicators, ReportMeta meta) {
        // 元信息为空时用空元信息
        ReportMeta m = meta == null ? ReportMeta.EMPTY : meta;
        // 收集已处理页
        List<Integer> processed = processedPages(indicators);
        // 失败页去重并排序
        List<Integer> failed = m.failedPages().stream().distinct().sorted().toList();
        // 收集无法归属或无法规范化的项
        List<String> unmapped = unmappedFlags(indicators);
        // 组装覆盖证据
        CriticalCoverageEvidence evidence = new CriticalCoverageEvidence(
                processed, failed, unmapped, m.unrecognizedRegions());

        // 没有已处理页或有漏页则未知
        if (processed.isEmpty() || hasUnaccountedPage(m.totalPages(), processed, failed)) {
            // 返回覆盖未知
            return new CriticalCoverageResult(CoverageStatus.UNKNOWN, evidence);
        }
        // 有失败页、未归属项或未识别区则部分覆盖
        if (!failed.isEmpty() || !unmapped.isEmpty() || !m.unrecognizedRegions().isEmpty()) {
            // 返回部分覆盖
            return new CriticalCoverageResult(CoverageStatus.PARTIAL, evidence);
        }
        // 返回覆盖完整
        return new CriticalCoverageResult(CoverageStatus.COMPLETE, evidence);
    }

    /** 从指标证据收集已处理页码。 */
    private static List<Integer> processedPages(List<ParsedIndicator> indicators) {
        // 用有序集合去重
        TreeSet<Integer> pages = new TreeSet<>();
        // 逐个指标看页码
        for (ParsedIndicator ind : indicators) {
            // 有页码则记下
            if (ind.evidence() != null && ind.evidence().pageIndex() != null) {
                // 写入已处理页
                pages.add(ind.evidence().pageIndex());
            }
        }
        // 返回页码列表
        return List.copyOf(pages);
    }

    /** 无法归属到规范指标、或数值/单位无法规范化的项：可能是被漏掉的危急项。 */
    private static List<String> unmappedFlags(List<ParsedIndicator> indicators) {
        // 收集未归属项
        List<String> flags = new ArrayList<>();
        // 逐个指标检查能否规范化
        for (ParsedIndicator ind : indicators) {
            // 缺规范码或规范值则记下
            if (ind.canonicalCode() == null || ind.normalizedValue() == null) {
                // 写入原始名称
                flags.add(ind.rawName());
            }
        }
        // 返回未归属项
        return flags;
    }

    /** 声明的总页数里是否有既未处理也未报失败的页。 */
    private static boolean hasUnaccountedPage(Integer totalPages, List<Integer> processed, List<Integer> failed) {
        // 未声明总页数则不查漏页
        if (totalPages == null) {
            // 没有可核对的总页数
            return false;
        }
        // 逐页核对
        for (int page = 0; page < totalPages; page++) {
            // 既未处理也未报失败
            if (!processed.contains(page) && !failed.contains(page)) {
                // 存在漏页
                return true;
            }
        }
        // 每一页都有着落
        return false;
    }
}
