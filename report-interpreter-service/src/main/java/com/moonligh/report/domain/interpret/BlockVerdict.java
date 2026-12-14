package com.moonligh.report.domain.interpret;

/**
 * 单块校验结论。reason 为稳定的机器码（不含患者数据），用于日志与指标。
 */
public record BlockVerdict(
        /** 草稿块 */
        DraftBlock block,
        /** 校验状态 */
        ValidationStatus status,
        /** 原因码 */
        String reason) {

    /** 这一块是否通过。 */
    public boolean valid() {
        // 只有通过状态算有效
        return status == ValidationStatus.VALID;
    }
}
