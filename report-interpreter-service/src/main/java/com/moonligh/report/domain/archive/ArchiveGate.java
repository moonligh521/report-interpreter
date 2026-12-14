package com.moonligh.report.domain.archive;

import com.moonligh.report.domain.rule.IdentityStatus;

/**
 * 档案门禁：仅「身份 MATCHED + 规则未阻断归档 + 解读已完成」才允许写入可投递档案 Outbox。
 * CONFLICT / MISSING 以及规则阻断（覆盖未知等）一律不写。
 */
public final class ArchiveGate {

    /** 归档是否放行。 */
    public enum Decision {
        /** 允许写入档案投递队列。 */
        ALLOWED,
        /** 身份不是相符，不能归档。 */
        BLOCKED_IDENTITY,
        /** 规则拦住了归档。 */
        BLOCKED_RULES,
        /** 解读还没完成。 */
        INTERPRETATION_NOT_COMPLETED
    }

    private ArchiveGate() {
    }

    /** 按身份、规则阻断和解读完成情况决定能否归档。 */
    public static Decision decide(String identityStatus, boolean archiveBlocked, boolean interpretationCompleted) {
        // 身份不是相符则拦住。
        if (!IdentityStatus.MATCHED.name().equals(identityStatus)) {
            // 返回身份阻断。
            return Decision.BLOCKED_IDENTITY;
        }
        // 规则阻断则拦住。
        if (archiveBlocked) {
            // 返回规则阻断。
            return Decision.BLOCKED_RULES;
        }
        // 解读未完成则拦住。
        if (!interpretationCompleted) {
            // 返回解读未完成。
            return Decision.INTERPRETATION_NOT_COMPLETED;
        }
        // 三项都满足则放行。
        return Decision.ALLOWED;
    }
}
