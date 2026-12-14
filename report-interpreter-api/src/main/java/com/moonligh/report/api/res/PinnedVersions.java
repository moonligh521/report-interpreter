package com.moonligh.report.api.res;

/**
 * 一次解读钉死的五类版本：知识库 / 规则集 / 提示词 / 解析器 / 输出 schema。
 * 版本一经写入该次解读即不可变，后续 KB 或规则升级不改写历史解读。
 */
public record PinnedVersions(
        /** 知识库版本。 */
        String kbVersion,
        /** 规则集版本。 */
        String ruleVersion,
        /** 提示词版本。 */
        String promptVersion,
        /** 解析器版本。 */
        String parserVersion,
        /** 输出结构版本。 */
        String schemaVersion) {
}
