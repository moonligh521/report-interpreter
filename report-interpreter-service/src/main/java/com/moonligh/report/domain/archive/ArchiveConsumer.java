package com.moonligh.report.domain.archive;

import com.moonligh.report.api.msg.ArchiveOutboxMessage;
import com.moonligh.report.domain.rule.IdentityStatus;
import com.moonligh.report.infrastructure.persistence.ReportArchiveRecordRow;

/**
 * 档案消费方：按 eventId 幂等落地「可投递档案」记录。
 * 防御性再校验身份：非 MATCHED 的消息即使被误投也不落地。
 */
public final class ArchiveConsumer {

    /** 消费一条档案消息后的结果。 */
    public enum Outcome {
        /** 本次新落地。 */
        APPLIED,
        /** eventId 已消费过，不重复落地。 */
        DUPLICATE,
        /** 身份非 MATCHED，拒绝落地。 */
        REJECTED
    }

    /** 档案落地记录仓储。 */
    private final ArchiveRecordStore records;

    public ArchiveConsumer(ArchiveRecordStore records) {
        this.records = records;
    }

    /** 按事件幂等落地，身份不符则拒绝。 */
    public Outcome consume(ArchiveOutboxMessage message) {
        // 身份不是相符则拒绝落地。
        if (!IdentityStatus.MATCHED.name().equals(message.identityStatus())) {
            // 返回拒绝。
            return Outcome.REJECTED;
        }
        // 按事件标识幂等插入落地记录。
        boolean applied = records.insertIfAbsent(new ReportArchiveRecordRow(
                message.eventId(), message.reportId(), message.interpretationId(), message.patientId(),
                message.parseVersion(), message.identityStatus(), message.indicators().size(), null));
        // 新落地为已应用，已存在为重复。
        return applied ? Outcome.APPLIED : Outcome.DUPLICATE;
    }

    /** 作为投递通道使用：APPLIED / DUPLICATE 均视为已接受。 */
    public ArchiveDeliveryResult deliver(ArchiveOutboxMessage message) {
        // 消费后把结果映射成投递结果。
        return switch (consume(message)) {
            // 新落地或重复都算接受。
            case APPLIED, DUPLICATE -> ArchiveDeliveryResult.ok();
            // 身份拒绝则投递失败。
            case REJECTED -> ArchiveDeliveryResult.failed(ArchiveOutboxManager.ERR_IDENTITY);
            // 没写明的消费结果拒绝
            default -> throw new IllegalStateException("未处理的档案消费结果");
        };
    }
}
