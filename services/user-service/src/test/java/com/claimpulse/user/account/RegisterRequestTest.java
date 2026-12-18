package com.claimpulse.user.account;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterRequestTest {

    @Test
    void toStringNeverShowsThePassword() {
        RegisterRequest request = new RegisterRequest("a@b.com", "correct horse battery", "A B");

        assertThat(request.toString()).contains("a@b.com").doesNotContain("correct horse battery");
    }
}
