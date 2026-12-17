package com.claimpulse.user.account;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests: run by Surefire (name ends in "Test") in ./mvnw test. */
class UserTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private static User newUser() {
        return new User("someone@example.com", "{noop}x", "Some One");
    }

    @Test
    void normalizeEmailTrimsAndLowerCases() {
        assertThat(User.normalizeEmail("  Jay@Example.COM \t")).isEqualTo("jay@example.com");
        assertThat(new User(" A@B.COM ", "{noop}x", "  A B  ").getFullName()).isEqualTo("A B");
    }

    @Test
    void normalizeEmailIgnoresTheMachineLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            // The bug Locale.ROOT prevents: in Turkish, upper-case I lower-cases to a dotless ı
            assertThat("ISTANBUL".toLowerCase()).isEqualTo("ıstanbul");
            assertThat(User.normalizeEmail("ISTANBUL@EXAMPLE.COM")).isEqualTo("istanbul@example.com");
        } finally {
            Locale.setDefault(previous);   // never leak a changed default into other tests
        }
    }

    @Test
    void locksAfterMaxFailedLoginsAndUnlocksWhenTimeIsUp() {
        User user = newUser();
        Duration lockFor = Duration.ofMinutes(15);

        user.recordFailedLogin(NOW, 3, lockFor);
        user.recordFailedLogin(NOW, 3, lockFor);
        assertThat(user.isLocked(NOW)).isFalse();
        assertThat(user.getFailedLoginAttempts()).isEqualTo(2);

        user.recordFailedLogin(NOW, 3, lockFor);                     // third strike
        assertThat(user.isLocked(NOW)).isTrue();
        assertThat(user.getLockedUntil()).isEqualTo(NOW.plus(lockFor));
        assertThat(user.getFailedLoginAttempts()).isZero();          // counter restarts after locking

        assertThat(user.isLocked(NOW.plus(lockFor).minusSeconds(1))).isTrue();
        assertThat(user.isLocked(NOW.plus(lockFor))).isFalse();      // isAfter is exclusive
    }

    @Test
    void successfulLoginClearsFailuresAndLock() {
        User user = newUser();
        user.recordFailedLogin(NOW, 1, Duration.ofMinutes(15));     // locked immediately
        user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15));     // one more failure counted

        Instant later = NOW.plusSeconds(60);
        user.recordSuccessfulLogin(later);

        assertThat(user.isLocked(later)).isFalse();
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLastLoginAt()).isEqualTo(later);
    }

    @Test
    void newUsersAreEqualOnlyToThemselves() {
        User a = newUser();
        User b = newUser();                       // same email, but no ID yet

        assertThat(a).isEqualTo(a).isNotEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());   // constant per class, by design

        Set<User> set = new HashSet<>();
        set.add(a);
        assertThat(set).contains(a).doesNotContain(b);
    }

    @Test
    void rolesCanOnlyChangeThroughGrantAndRevoke() {
        User user = newUser();

        assertThat(user.getRoles()).isEmpty();
        assertThatThrownBy(() -> user.getRoles().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> user.grant(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("role");
    }
}
