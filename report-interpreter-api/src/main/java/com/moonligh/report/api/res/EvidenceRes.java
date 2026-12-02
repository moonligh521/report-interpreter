package com.moonligh.report.api.res;

/**
 * 解读引用的知识库依据。evidenceWithdrawn=true 表示钉死依据对应文档现已撤回。
 */
public record EvidenceRes(
        String evidenceId,
        String docId,
        String title,
        String snippet,
        String url,
        boolean evidenceWithdrawn) {
}
