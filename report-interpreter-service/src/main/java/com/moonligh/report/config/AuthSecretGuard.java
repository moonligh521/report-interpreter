package com.moonligh.report.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 启动时拒绝空的认证密钥和内部令牌。
 */
@Component
public class AuthSecretGuard {

    public AuthSecretGuard(Environment environment) {
        // 读出密钥和内部令牌
        String jwtSecret = environment.getProperty("consult.auth.jwt-secret", "");
        String internalToken = environment.getProperty("consult.auth.internal-token", "");
        // 空值不能启动
        if (jwtSecret.isBlank() || internalToken.isBlank()) {
            throw new IllegalStateException("consult.auth.jwt-secret 和 internal-token 不能为空");
        }
    }
}
