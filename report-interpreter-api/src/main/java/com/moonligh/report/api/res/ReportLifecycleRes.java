package com.moonligh.report.api.res;

/**
 * 三条互相独立的生命周期。
 * <ul>
 *   <li>interpretationStatus：NONE / COMPLETED / FAILED</li>
 *   <li>archiveStatus：NONE / BLOCKED / PENDING / FAILED / SUCCESS / DEAD</li>
 *   <li>criticalReadStatus：NONE / UNREAD / READ（READ 仅当用户确认，ACCEPTED 不算已读）</li>
 * </ul>
 */
public record ReportLifecycleRes(
        /** 解读进度：未开始、已完成或失败。 */
        String interpretationStatus,
        /** 档案投递进度。 */
        String archiveStatus,
        /** 危急已读进度；通道接受不算已读。 */
        String criticalReadStatus) {
}
