package com.joylink.account.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 认证加密配置。
 *
 * AI 辅助：Bean 配置经 Codex 协助整理，项目使用者确认使用 BCrypt 哈希而非明文或
 * 可逆加密；没有把任何账户密码写入配置。
 */
@Configuration
public class AuthConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
