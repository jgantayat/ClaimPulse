package com.claimpulse.user.account;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Plain Mockito: no Spring context, so it runs in milliseconds. */
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final RegisterRequest REQUEST =
            new RegisterRequest("Jay@Example.COM", "correct horse battery", "Jay G");

    @Mock UserRepository users;
    @Mock RoleRepository roles;
    @Mock PasswordEncoder passwordEncoder;
    @Mock Role examiner;                 // Role has no public constructor (Day 4), so we mock it

    @InjectMocks AccountService service; // calls the constructor Lombok generated

    @BeforeEach
    void happyPathDefaults() {
        // lenient: not every test gets far enough to use these, and strict Mockito would complain
        lenient().when(examiner.getName()).thenReturn(RoleName.EXAMINER);
        lenient().when(roles.findByName(RoleName.EXAMINER)).thenReturn(Optional.of(examiner));
        lenient().when(passwordEncoder.encode("correct horse battery")).thenReturn("{bcrypt}hashed");
    }

    @Test
    void storesTheHashAndGrantsOnlyTheDefaultRole() {
        UserResponse response = service.register(REQUEST);

        // Catch the object that was passed to the repository
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("{bcrypt}hashed");
        assertThat(saved.getValue().getEmail()).isEqualTo("jay@example.com");

        assertThat(response.email()).isEqualTo("jay@example.com");
        assertThat(response.roles()).containsExactly(RoleName.EXAMINER);
    }

    @Test
    void aKnownEmailIsRejectedBeforeTheSlowHash() {
        given(users.existsByEmail("jay@example.com")).willReturn(true);

        assertThatThrownBy(() -> service.register(REQUEST))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        verifyNoInteractions(passwordEncoder);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void losingTheRaceGivesTheSameConflict() {
        // existsByEmail says false (a mock's default), then the database refuses the insert
        given(users.saveAndFlush(any())).willThrow(violationOf("users_email_uk"));

        assertThatThrownBy(() -> service.register(REQUEST))
                .isInstanceOf(EmailAlreadyRegisteredException.class)
                .hasCauseInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void otherConstraintViolationsAreNotDisguisedAsDuplicateEmail() {
        given(users.saveAndFlush(any())).willThrow(violationOf("users_failed_attempts_ck"));

        assertThatThrownBy(() -> service.register(REQUEST))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** The same nesting Spring Data produces: Spring's exception around Hibernate's around the driver's. */
    private static DataIntegrityViolationException violationOf(String constraint) {
        return new DataIntegrityViolationException("insert failed",
                new ConstraintViolationException("insert failed", new SQLException("from the driver"), constraint));
    }
}
