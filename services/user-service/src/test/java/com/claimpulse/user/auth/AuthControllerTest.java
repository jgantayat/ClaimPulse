package com.claimpulse.user.auth;

import com.claimpulse.user.account.AccountService;
import com.claimpulse.user.account.EmailAlreadyRegisteredException;
import com.claimpulse.user.account.RoleName;
import com.claimpulse.user.account.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * The web layer only: routing, JSON, validation and ApiExceptionHandler are real,
 * the service is a mock. MockMvcTester calls Spring MVC directly, without a network port.
 */
@WebMvcTest(AuthController.class)
class AuthControllerTest {

    private static final String VALID_BODY = """
            {"email": "jay@example.com", "password": "correct horse battery", "fullName": "Jay G"}
            """;

    @Autowired MockMvcTester mvc;
    @MockitoBean AccountService accounts;   // puts a Mockito mock into the Spring context

    private MvcTestResult register(String json) {
        return mvc.post().uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    @Test
    void returns201AndNothingAboutThePassword() {
        given(accounts.register(any())).willReturn(new UserResponse(UUID.randomUUID(),
                "jay@example.com", "Jay G", List.of(RoleName.EXAMINER), Instant.parse("2026-12-18T10:00:00Z")));

        MvcTestResult result = register(VALID_BODY);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("jay@example.com");
        assertThat(result).bodyJson().extractingPath("$.createdAt").isEqualTo("2026-12-18T10:00:00Z");
        assertThat(result).bodyText().doesNotContainIgnoringCase("password");
    }

    @Test
    void invalidInputReturns400NamingEveryField() {
        MvcTestResult result = register("""
                {"email": "not-an-email", "password": "short", "fullName": " "}
                """);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type")
                .isEqualTo("urn:claimpulse:problem:validation-failed");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("email", "fullName", "password");
        verifyNoInteractions(accounts);     // a bad request never reaches the service
    }

    @Test
    void thePasswordLimitCountsBytesNotCharacters() {
        String password = "é".repeat(37);   // 37 characters, but 74 bytes in UTF-8

        MvcTestResult result = register("""
                {"email": "jay@example.com", "password": "%s", "fullName": "Jay G"}
                """.formatted(password));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("must be at most 72 bytes long");
    }

    @Test
    void duplicateEmailReturns409() {
        given(accounts.register(any())).willThrow(new EmailAlreadyRegisteredException(null));

        MvcTestResult result = register(VALID_BODY);

        assertThat(result).hasStatus(HttpStatus.CONFLICT)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type")
                .isEqualTo("urn:claimpulse:problem:email-already-registered");
    }

    @Test
    void malformedJsonIsAProblemDetailToo() {
        assertThat(register("{oops"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void unexpectedErrorsReturn500WithoutInternals() {
        given(accounts.register(any())).willThrow(new IllegalStateException("secret internal detail"));

        MvcTestResult result = register(VALID_BODY);

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result).bodyText().doesNotContain("secret internal detail");
    }
}
