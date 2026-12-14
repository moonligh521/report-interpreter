package com.moonligh.report.domain.archive;

/**
 * 档案投递结果。accepted=true 表示消费方已落地（或已存在，幂等）。
 */
public record ArchiveDeliveryResult(
        /** 消费方是否已接受。 */
        boolean accepted,
        /** 失败时的错误码。 */
        String errorCode) {

    /** 构造已接受的投递结果。 */
    public static ArchiveDeliveryResult ok() {
        // 标记已接受且无错误码。
        return new ArchiveDeliveryResult(true, null);
    }

    /** 构造失败的投递结果。 */
    public static ArchiveDeliveryResult failed(String errorCode) {
        // 标记未接受并带上错误码。
        return new ArchiveDeliveryResult(false, errorCode);
    }
}
