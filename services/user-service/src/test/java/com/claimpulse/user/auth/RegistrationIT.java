package com.claimpulse.user.auth;

import com.claimpulse.user.account.Role;
import com.claimpulse.user.account.RoleName;
import com.claimpulse.user.account.User;
import com.claimpulse.user.account.UserRepository;
import com.claimpulse.user.account.UserResponse;
import com.claimpulse.user.support.PostgresContainerConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real Tomcat on a random port, real HTTP, real Postgres 17.
 *
 * <p>No automatic rollback here, unlike @DataJpaTest: the server handles each request in its
 * own thread and transaction, and really commits. So every test cleans up after itself.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgresContainerConfig.class)
@ActiveProfiles("test")
class RegistrationIT {

    private static final String PASSWORD = "correct horse battery";

    @Autowired RestTestClient client;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;

    @AfterEach
    void deleteUsers() {
        users.deleteAll();
    }

    private RestTestClient.ResponseSpec register(Map<String, Object> body) {
        return client.post().uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    private static Map<String, Object> body(String email) {
        return Map.of("email", email, "password", PASSWORD, "fullName", "Jay G");
    }

    @Test
    void registersAUserThatCouldLogIn() {
        UserResponse response = register(body("Jay@Example.COM"))
                .expectStatus().isCreated()
                .expectBody(UserResponse.class).returnResult().getResponseBody();

        User stored = users.findWithRolesByEmail("jay@example.com").orElseThrow();
        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(stored.getId());
        assertThat(stored.getPasswordHash()).startsWith("{bcrypt}");
        assertThat(passwordEncoder.matches(PASSWORD, stored.getPasswordHash())).isTrue();   // what login will do
        assertThat(stored.getRoles()).extracting(Role::getName).containsExactly(RoleName.EXAMINER);
    }

    @Test
    void theSameEmailInAnotherCaseIsADuplicate() {
        register(body("jay@example.com")).expectStatus().isCreated();

        register(body("JAY@example.com"))
                .expectStatus().isEqualTo(409)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.type").isEqualTo("urn:claimpulse:problem:email-already-registered");
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void clientsCannotChooseTheirOwnRoles() {
        register(Map.of("email", "sneaky@example.com", "password", PASSWORD, "fullName", "Sneaky",
                "roles", List.of("ADMIN")))
                .expectStatus().isCreated();     // unknown JSON fields are ignored, not obeyed

        User stored = users.findWithRolesByEmail("sneaky@example.com").orElseThrow();
        assertThat(stored.hasRole(RoleName.ADMIN)).isFalse();
    }

    @Test
    void parallelRegistrationsCreateExactlyOneAccount() throws Exception {
        List<Callable<Integer>> attempts = Collections.nCopies(8,
                () -> register(body("race@example.com")).returnResult().getStatus().value());

        List<Integer> statuses;
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            statuses = pool.invokeAll(attempts).stream().map(Future::resultNow).toList();
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409, 409, 409, 409, 409);
        assertThat(users.count()).isEqualTo(1);
    }
}
