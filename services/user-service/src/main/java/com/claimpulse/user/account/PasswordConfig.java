package com.claimpulse.user.account;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
public class PasswordConfig {

    /**
     * Hashes with BCrypt (strength 10) and stores "{bcrypt}" in front. When checking a password,
     * it reads that prefix to choose the algorithm, so we can change algorithms later
     * without resetting anyone's password.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
