package com.moonligh.report.api.res;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * DONE：解读流程结束时刻三条生命周期的快照。三者互相独立：
 * interpretationStatus=COMPLETED 不代表 archiveStatus=SUCCESS，也不代表危急已读。
 */
public record DonePayload(
        /** 解读编号。 */
        String interpretationId,
        /** 结束时的解读进度。 */
        String interpretationStatus,
        /** 结束时的档案投递进度。 */
        String archiveStatus,
        /** 结束时的危急已读进度。 */
        String criticalReadStatus) implements ReportEventPayload {

    /** 返回结束事件类型。 */
    @Override
    @JsonIgnore
    public ReportEventType type() {
        return ReportEventType.DONE;
    }
}
