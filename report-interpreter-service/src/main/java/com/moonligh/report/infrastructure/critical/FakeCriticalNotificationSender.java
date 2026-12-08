package com.moonligh.report.infrastructure.critical;

import com.moonligh.report.domain.critical.CriticalNotificationMessage;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.domain.critical.DeliveryResult;

/**
 * 默认危急通知通道：恒成功。失败变体仅在测试中替换。
 */
public final class FakeCriticalNotificationSender implements CriticalNotificationSender {

    @Override
    public DeliveryResult send(CriticalNotificationMessage message) {
        return DeliveryResult.ok();
    }
}
