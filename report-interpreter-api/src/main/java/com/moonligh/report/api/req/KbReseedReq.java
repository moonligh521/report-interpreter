package com.moonligh.report.api.req;

/**
 * 知识库重建请求。source 为空时默认 classpath:kb/lab-min；dryRun 为空视为 false。
 */
public record KbReseedReq(
        /** 夹具来源；空则用默认检验知识库。 */
        String source,
        /** 只演练不落库；空视为否。 */
        Boolean dryRun) {

    /** 是否只演练不落库。 */
    public boolean dryRunEnabled() {
        return Boolean.TRUE.equals(dryRun);
    }
}
