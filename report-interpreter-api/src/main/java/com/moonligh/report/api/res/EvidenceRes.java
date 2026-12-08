package com.moonligh.report.api.res;

/**
 * 解读引用的知识库依据。evidenceWithdrawn=true 表示钉死依据对应文档现已撤回。
 */
public record EvidenceRes(
        /** 依据编号。 */
        String evidenceId,
        /** 知识文档编号。 */
        String docId,
        /** 文档标题。 */
        String title,
        /** 引用片段。 */
        String snippet,
        /** 原文链接。 */
        String url,
        /** 所引文档现已撤回。 */
        boolean evidenceWithdrawn) {
}
