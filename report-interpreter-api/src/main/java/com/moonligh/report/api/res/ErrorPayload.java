package com.moonligh.report.api.res;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * ERROR：解读校验未通过等终止性错误。code 为平台 Result 错误码，reason 为机器码，不含患者数据。
 */
public record ErrorPayload(
        /** 解读编号；还没生成时可空。 */
        String interpretationId,
        /** 平台错误码。 */
        int code,
        /** 机器可读原因，不含患者信息。 */
        String reason) implements ReportEventPayload {

    /** 返回错误事件类型。 */
    @Override
    @JsonIgnore
    public ReportEventType type() {
        return ReportEventType.ERROR;
    }
}
