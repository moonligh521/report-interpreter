package com.moonligh.report.domain.critical;

/**
 * 通道投递结果。accepted=true 仅表示下游接受；失败时 errorCode 必填。
 */
public record DeliveryResult(
        /** 下游是否已接受。 */
        boolean accepted,
        /** 失败时的错误码。 */
        String errorCode) {

    /** 构造下游已接受的结果。 */
    public static DeliveryResult ok() {
        // 标记已接受且无错误码。
        return new DeliveryResult(true, null);
    }

    /** 构造投递失败的结果。 */
    public static DeliveryResult failed(String errorCode) {
        // 标记未接受并带上错误码。
        return new DeliveryResult(false, errorCode);
    }
}
