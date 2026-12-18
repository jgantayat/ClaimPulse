package com.claimpulse.user.account;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordConfigTest {

    @Test
    void hashesAreSaltedPrefixedAndFitTheColumn() {
        PasswordEncoder encoder = new PasswordConfig().passwordEncoder();

        String first = encoder.encode("correct horse battery");
        String second = encoder.encode("correct horse battery");

        assertThat(first).startsWith("{bcrypt}$2a$10$").hasSizeLessThanOrEqualTo(100);   // VARCHAR(100)
        assertThat(first).as("a random salt makes every hash different").isNotEqualTo(second);
        assertThat(encoder.matches("correct horse battery", first)).isTrue();
        assertThat(encoder.matches("wrong horse battery", first)).isFalse();
    }
}
