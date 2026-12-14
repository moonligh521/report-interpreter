package com.moonligh.report;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.infrastructure.model.FakeInterpretationModel;
import com.moonligh.report.infrastructure.model.SwitchableInterpretationModel;

/**
 * 集成测试用：默认委托 FakeInterpretationModel，用例可临时换成「篡改 / 降级 / 造假」的模型，
 * 验证 Guard 在整条链路上拦截；用例结束必须 {@link SwitchableInterpretationModel#reset()}。
 */
@TestConfiguration
class SwitchableModelConfig {

    @Bean
    @Primary
    SwitchableInterpretationModel switchableInterpretationModel(FakeInterpretationModel fake) {
        return new SwitchableInterpretationModel(fake);
    }
}
