package com.claimpulse.user.auth;

import com.claimpulse.user.account.User;
import com.claimpulse.user.account.UserRepository;
import com.claimpulse.user.support.PostgresJpaSlice;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@PostgresJpaSlice
class RefreshTokenRepositoryIT {

    @Autowired RefreshTokenRepository tokens;
    @Autowired UserRepository users;
    @Autowired TestEntityManager em;

    /**
     * PostgreSQL stores microseconds; Instant.now() may carry nanoseconds.
     * Truncate once, so "what we wrote" equals "what we read back".
     */
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    private User user(String email) {
        return users.save(new User(email, "{noop}x", "Token Owner"));
    }

    private RefreshToken token(User owner, UUID familyId) {
        return new RefreshToken(owner,
                sha256Hex(UUID.randomUUID().toString()),     // the real token is random too
                familyId,
                now.minus(1, ChronoUnit.HOURS),
                now.plus(7, ChronoUnit.DAYS),
                "JUnit");
    }

    /** Same hashing the refresh endpoint will use in Week 2: SHA-256, 64 hex chars. */
    static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    @Test
    void findByTokenHashReturnsTheTokenWithALazyUser() {
        User owner = user("hash@example.com");
        RefreshToken saved = tokens.saveAndFlush(token(owner, UUID.randomUUID()));
        em.clear();

        RefreshToken found = tokens.findByTokenHash(saved.getTokenHash()).orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getTokenHash()).hasSize(64);          // CHAR(64) round-trips without padding issues
        assertThat(found.isActive(now)).isTrue();
        assertThat(Hibernate.isInitialized(found.getUser()))
                .as("user is @ManyToOne(LAZY): a proxy until touched").isFalse();
        assertThat(found.getUser().getId())
                .as("a proxy knows its ID without a query").isEqualTo(owner.getId());

        assertThat(tokens.findByTokenHash(sha256Hex("never-issued"))).isEmpty();
    }

    @Test
    void revokeFamilyRevokesOnlyTheActiveTokensOfThatFamily() {
        User owner = user("family@example.com");
        UUID familyA = UUID.randomUUID();
        UUID familyB = UUID.randomUUID();
        Instant earlier = now.minus(10, ChronoUnit.MINUTES);

        tokens.save(token(owner, familyA));                    // active
        tokens.save(token(owner, familyA));                    // active
        RefreshToken alreadyRevoked = token(owner, familyA);
        alreadyRevoked.revoke(earlier);
        tokens.save(alreadyRevoked);                           // revoked 10 minutes ago
        RefreshToken otherFamily = tokens.save(token(owner, familyB));
        tokens.flush();
        // No em.clear() here, on purpose: all four tokens are still in the persistence
        // context, as they would be in a real service method. Section 9.2 shows why that matters.

        int revoked = tokens.revokeFamily(familyA, now);

        assertThat(revoked).as("rows updated").isEqualTo(2);
        assertThat(tokens.findByFamilyId(familyA))
                .extracting(RefreshToken::getRevokedAt)
                .as("the already-revoked token keeps its original time")
                .containsExactlyInAnyOrder(now, now, earlier);
        assertThat(tokens.findById(otherFamily.getId()).orElseThrow().getRevokedAt())
                .as("family B untouched").isNull();
    }

    @Test
    void revokeAllForUserLeavesOtherUsersAlone() {
        User alice = user("alice@example.com");
        User bob = user("bob@example.com");
        tokens.save(token(alice, UUID.randomUUID()));
        tokens.save(token(alice, UUID.randomUUID()));
        RefreshToken bobsToken = tokens.save(token(bob, UUID.randomUUID()));
        tokens.flush();

        assertThat(tokens.revokeAllForUser(alice.getId(), now)).isEqualTo(2);
        assertThat(tokens.revokeAllForUser(alice.getId(), now))
                .as("idempotent: the second call finds nothing active").isZero();
        assertThat(tokens.findById(bobsToken.getId()).orElseThrow().isActive(now)).isTrue();
    }
}
