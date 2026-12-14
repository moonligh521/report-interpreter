package com.moonligh.report.domain.interpret;

import java.math.BigDecimal;
import java.util.List;

/**
 * 模型草稿块（未经 Guard，不可直接外发）。
 * indicatorCode / claimedStatus / claimedValue / claimedUnit 为结构化声明，供确定性比对。
 */
public record DraftBlock(
        /** 块标识 */
        String blockId,
        /** 声明类型 */
        ClaimType claimType,
        /** 规范码 */
        String indicatorCode,
        /** 声明的指标状态 */
        ClaimedStatus claimedStatus,
        /** 声明的数值 */
        BigDecimal claimedValue,
        /** 声明的单位 */
        String claimedUnit,
        /** 正文 */
        String text,
        /** 依据标识 */
        List<String> evidenceIds) {

    public DraftBlock {
        // 依据为空时用空列表
        evidenceIds = evidenceIds == null ? List.of() : List.copyOf(evidenceIds);
        // 未声明状态时视为不下结论
        claimedStatus = claimedStatus == null ? ClaimedStatus.NONE : claimedStatus;
    }
}
