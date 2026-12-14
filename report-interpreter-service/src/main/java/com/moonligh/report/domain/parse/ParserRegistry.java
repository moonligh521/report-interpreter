package com.moonligh.report.domain.parse;

import java.util.List;
import java.util.Optional;

/**
 * 解析器注册表：按 supports 选出唯一解析器，不做失败后的串行回退。
 */
public class ParserRegistry {

    /** 已注册解析器 */
    private final List<ReportParser> parsers;

    public ParserRegistry(List<ReportParser> parsers) {
        // 复制解析器列表
        this.parsers = List.copyOf(parsers);
    }

    /** 选出第一个声明支持的解析器。 */
    public Optional<ReportParser> find(ParseContext context) {
        // 按支持声明取第一个
        return parsers.stream().filter(p -> p.supports(context)).findFirst();
    }

    /** 已注册解析器数量。 */
    public int size() {
        // 返回注册数量
        return parsers.size();
    }
}