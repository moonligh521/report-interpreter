package com.moonligh.report.infrastructure.critical;

import com.moonligh.report.domain.critical.CriticalNotificationMessage;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.domain.critical.DeliveryResult;

/**
 * 默认危急通知通道：恒成功。失败变体仅在测试中替换。
 */
public final class FakeCriticalNotificationSender implements CriticalNotificationSender {

    /** 危急通知恒按成功返回。 */
    @Override
    public DeliveryResult send(CriticalNotificationMessage message) {
        // 返回成功
        return DeliveryResult.ok();
    }
}
