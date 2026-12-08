package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.infrastructure.ops.ArchiveOutboxScheduler;
import com.moonligh.report.infrastructure.ops.CriticalOutboxScheduler;

@SpringBootTest
@ActiveProfiles("test")
class ReportInterpreterApplicationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ReportProperties properties;

    @Test
    void contextLoads() {
        assertNotNull(applicationContext);
        assertNotNull(applicationContext.getBean(CriticalOutboxScheduler.class));
        assertNotNull(applicationContext.getBean(ArchiveOutboxScheduler.class));
        assertFalse(properties.getOps().getCriticalDispatch().isEnabled());
        assertFalse(properties.getOps().getArchiveDispatch().isEnabled());
    }
}
