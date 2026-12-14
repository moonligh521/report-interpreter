package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.report.infrastructure.model.FakeInterpretationModel;
import com.moonligh.report.infrastructure.model.SwitchableInterpretationModel;

/**
 * 解读调用模型时，事务必须已经结束。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SwitchableModelConfig.class)
class ModelOutsideTransactionTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SwitchableInterpretationModel model;

    private final FakeInterpretationModel fake = new FakeInterpretationModel();

    @BeforeEach
    void seed() throws Exception {
        InterpretationTestSupport.clearKb(jdbc);
        assertEquals(200, InterpretationTestSupport.reseed(mvc).path("code").asInt());
    }

    @AfterEach
    void resetModel() {
        model.reset();
    }

    @Test
    void modelGenerateRunsAfterTheTransactionEnds() throws Exception {
        AtomicBoolean insideTransaction = new AtomicBoolean(false);
        model.use((context, attempt) -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                insideTransaction.set(true);
            }
            return fake.generate(context, attempt);
        });
        String account = ReportTestSupport.uniq("acc-tx-model");
        String reportId = InterpretationTestSupport.createReport(mvc, account, "rag-k-high.lab.txt");
        JsonNode res = InterpretationTestSupport.trigger(mvc, account, reportId);
        assertEquals(200, res.path("code").asInt());
        assertFalse(insideTransaction.get());
    }
}
