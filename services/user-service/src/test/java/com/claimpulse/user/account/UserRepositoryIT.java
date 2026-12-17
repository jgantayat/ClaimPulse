package com.claimpulse.user.account;

import com.claimpulse.user.support.PostgresJpaSlice;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.PersistenceUnitUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests: run by Failsafe (name ends in "IT") in ./mvnw verify.
 * Each test method runs in its own transaction, rolled back at the end.
 */
@PostgresJpaSlice
class UserRepositoryIT {

    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired TestEntityManager em;
    @Autowired DataSource dataSource;

    private static User newUser(String email) {
        return new User(email, "{noop}test-only", "Test User");
    }

    @Test
    void runsOnAThrowawayPostgres17WithTheFlywaySchema() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            System.out.println("[it] connected to " + meta.getURL());

            assertThat(meta.getURL())
                    .as("@ServiceConnection must win over application-test.yml")
                    .doesNotContain("replaced-by-testcontainers")
                    .as("must not be the dev database from Day 1")
                    .doesNotContain("postgres:5432");
            assertThat(meta.getDatabaseProductVersion()).startsWith("17");
        }

        // Flyway ran V1 against the empty container: the 4 roles exist...
        assertThat(roles.findAll()).extracting(Role::getName)
                .containsExactlyInAnyOrder(RoleName.values());
        // ...and nothing else does. Your Day 4 dev row is in a different database.
        assertThat(users.count()).isZero();
    }

    @Test
    void savingFillsIdVersionAndTimestampsAndStoresTheEmailNormalized() {
        User saved = users.saveAndFlush(newUser("  Jay@Example.COM "));

        assertThat(saved.getId()).isNotNull();                     // UUID generated in Java
        assertThat(saved.getVersion()).isZero();                   // Hibernate starts @Version at 0
        assertThat(saved.getCreatedAt()).isNotNull().isEqualTo(saved.getUpdatedAt());

        em.clear();   // forget everything: the next read must hit the database

        User loaded = users.findByEmail(User.normalizeEmail("JAY@example.com")).orElseThrow();
        assertThat(loaded).isNotSameAs(saved)                      // a different Java object...
                          .isEqualTo(saved);                       // ...but the same row (same ID)
        assertThat(loaded.getEmail()).isEqualTo("jay@example.com");
        assertThat(loaded.isEnabled()).isTrue();
        assertThat(loaded.getFailedLoginAttempts()).isZero();
        assertThat(loaded.getLockedUntil()).isNull();
    }

    @Test
    void findByEmailLeavesRolesLazyButFindWithRolesLoadsThem() {
        User user = newUser("roles@example.com");
        user.grant(roles.findByName(RoleName.ADMIN).orElseThrow());
        user.grant(roles.findByName(RoleName.EXAMINER).orElseThrow());
        users.saveAndFlush(user);    // writes users + 2 user_roles rows
        em.clear();

        PersistenceUnitUtil jpa = em.getEntityManager().getEntityManagerFactory().getPersistenceUnitUtil();

        User plain = users.findByEmail("roles@example.com").orElseThrow();
        assertThat(jpa.isLoaded(plain, "roles"))
                .as("findByEmail must NOT load roles").isFalse();
        em.clear();

        User withRoles = users.findWithRolesByEmail("roles@example.com").orElseThrow();
        assertThat(jpa.isLoaded(withRoles, "roles"))
                .as("@EntityGraph must load roles in the same query").isTrue();
        assertThat(withRoles.getRoles()).extracting(Role::getName)
                .containsExactlyInAnyOrder(RoleName.ADMIN, RoleName.EXAMINER);
    }

    @Test
    void databaseRejectsAnUpperCaseEmailEvenWhenJavaIsBypassed() {
        // Native SQL skips User.normalizeEmail(), the way a hand-written script or another
        // service would. The CHECK constraint from V1 is the safety net.
        var insert = em.getEntityManager().createNativeQuery("""
                insert into users (email, password_hash, full_name)
                values ('Upper@Example.com', '{noop}x', 'Upper Case')
                """);

        assertThatThrownBy(insert::executeUpdate)
                .isInstanceOf(PersistenceException.class)    // raw JPA exception: no repository involved
                .rootCause()                                 // the PSQLException from the driver
                .hasMessageContaining("users_email_lowercase");
    }

    @Test
    void duplicateEmailViolatesTheUniqueConstraint() {
        users.saveAndFlush(newUser("dup@example.com"));

        // Different case on input, same after normalization → same email in the column
        assertThatThrownBy(() -> users.saveAndFlush(newUser("DUP@example.com")))
                .isInstanceOf(DataIntegrityViolationException.class)   // translated by Spring Data
                .rootCause()
                .hasMessageContaining("users_email_uk");               // the name Week 2 maps to 409
    }

    @Test
    void everyRealUpdateIncrementsTheVersion() {
        User user = users.saveAndFlush(newUser("version@example.com"));
        Instant createdAt = user.getCreatedAt();
        assertThat(user.getVersion()).isZero();

        user.recordSuccessfulLogin(Instant.now());
        users.flush();          // dirty checking: UPDATE … SET …, version=1 WHERE id=? AND version=0
        assertThat(user.getVersion()).isEqualTo(1L);
        assertThat(user.getUpdatedAt()).isAfterOrEqualTo(createdAt);   // @PreUpdate ran

        users.flush();          // nothing changed → no UPDATE → version stays 1
        assertThat(user.getVersion()).isEqualTo(1L);
    }

    @Test
    void aStaleCopyLosesTheRaceInsteadOfOverwriting() {
        UUID id = users.saveAndFlush(newUser("race@example.com")).getId();
        em.clear();

        // Two "requests" read the same user, both at version 0.
        User requestA = users.findById(id).orElseThrow();
        em.detach(requestA);                                 // request A's transaction "ended"

        User requestB = users.findById(id).orElseThrow();    // a fresh object, also version 0
        requestB.recordSuccessfulLogin(Instant.now());
        users.flush();                                       // B writes first → version 1
        em.clear();

        // A comes back with its stale copy and tries to save.
        requestA.disable();
        assertThatThrownBy(() -> users.saveAndFlush(requestA))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
