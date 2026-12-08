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

    public boolean passed() {
        return this == VALID || this == DEGRADED;
    }

    public static InterpretationStatus from(ValidationStatus v) {
        return switch (v) {
            case VALID -> VALID;
            case RETRYABLE -> RETRYABLE;
            case UNSUPPORTED -> UNSUPPORTED;
            case CONFLICT -> CONFLICT;
            case SAFETY_VIOLATION -> SAFETY_VIOLATION;
        };
    }
}
