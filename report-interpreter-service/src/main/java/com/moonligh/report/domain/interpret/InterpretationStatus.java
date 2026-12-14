package com.moonligh.report.domain.interpret;

/**
 * 解读整体状态。VALID / DEGRADED 对应 Result.code 200（或 4105 危急）；其余为 4107。
 */
public enum InterpretationStatus {
    /** 校验通过。 */
    VALID,
    /** 知识库无可引用依据：仅复述报告数据与规则结论，无指南口吻。 */
    DEGRADED,
    /** 可以重新生成后再试。 */
    RETRYABLE,
    /** 缺少能核对的依据。 */
    UNSUPPORTED,
    /** 和规则结论对不上。 */
    CONFLICT,
    /** 碰到诊断、处方或把危急说轻，立即停止。 */
    SAFETY_VIOLATION;

    /** 是否可以外发。 */
    public boolean passed() {
        // 通过或降级都算可外发
        return this == VALID || this == DEGRADED;
    }

    /** 由单块校验状态得到整体状态。 */
    public static InterpretationStatus from(ValidationStatus v) {
        // 按校验状态映射
        return switch (v) {
            // 通过
            case VALID -> VALID;
            // 可重试
            case RETRYABLE -> RETRYABLE;
            // 缺少依据
            case UNSUPPORTED -> UNSUPPORTED;
            // 与规则冲突
            case CONFLICT -> CONFLICT;
            // 安全违规
            case SAFETY_VIOLATION -> SAFETY_VIOLATION;
            // 没写明的校验状态拒绝
            default -> throw new IllegalStateException("未处理的校验状态");
        };
    }
}
