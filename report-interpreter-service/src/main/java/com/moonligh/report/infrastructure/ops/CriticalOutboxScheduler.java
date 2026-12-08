package com.moonligh.report.infrastructure.ops;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.service.CriticalNotificationService;

@Component
public class CriticalOutboxScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(CriticalOutboxScheduler.class);

    private final CriticalNotificationService critical;
    private final ReportProperties properties;
    private final OutboxDispatchObserver observer;

    public CriticalOutboxScheduler(
            CriticalNotificationService critical,
            ReportProperties properties,
            OutboxDispatchObserver observer) {
        this.critical = critical;
        this.properties = properties;
        this.observer = observer;
    }

    @Scheduled(fixedDelayString = "${report.ops.critical-dispatch.fixed-delay-ms:30000}")
    public void pollCritical() {
        ReportProperties.Ops.Dispatch config = properties.getOps().getCriticalDispatch();
        if (!config.isEnabled()) {
            return;
        }
        try {
            observer.observeCritical(critical.dispatchDue(Instant.now(), clamp(config.getLimit())));
        } catch (RuntimeException exception) {
            LOG.error("critical outbox schedule failed", exception);
        }
    }

    private static int clamp(int limit) {
        return Math.max(1, Math.min(200, limit));
    }
}
