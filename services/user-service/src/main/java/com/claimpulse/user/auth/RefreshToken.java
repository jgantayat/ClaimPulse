package com.claimpulse.user.auth;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.claimpulse.user.account.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One issued refresh token. Only the SHA-256 hash is stored, never the token itself.
 * Rotation (Week 2): every use revokes this token and issues a new one in the same family;
 * a revoked token that shows up again means theft, so the whole family is revoked.
 */

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * The column is CHAR(64), but Hibernate maps String to VARCHAR by default and schema
     * validation would reject the difference. @JdbcTypeCode says "this String is a CHAR column".
     * You'll remove it on purpose in section 7.3.
     */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    private String tokenHash;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    /**
     * The ID of the token this one was rotated into. Mapped as a plain UUID rather than a
     * @OneToOne: we only ever need the ID, and an entity link would make Hibernate walk
     * the whole rotation chain.
     */
    @Column(name = "replaced_by")
    private UUID replacedBy;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    protected RefreshToken(){}

    public RefreshToken (User user, String tokenHash, UUID familyId, Instant issuedAt, Instant expiresAt, String userAgent){
        this.user = Objects.requireNonNull(user, "user");
        this.tokenHash= Objects.requireNonNull(tokenHash, "tokenHash");
        this.familyId = Objects.requireNonNull(familyId, "usfamilyIder");
        this.issuedAt= Objects.requireNonNull(issuedAt, "issuedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");

        if (!expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("expiresAt must be after the issuesAt");
        }
        this.userAgent= truncate(userAgent, 255);

    }

     private static String truncate(String s, int max) {
        return (s == null || s.length() <= max) ? s : s.substring(0, max);
    }


    public boolean isActive(Instant now){
        return revokedAt == null && expiresAt.isAfter(now);
    }

    public void revoke(Instant now){
        if (revokedAt == null) {
            this.revokedAt=now;
        }
    }

    public void rotateInto(RefreshToken next, Instant now){
        revoke(now);
        this.replacedBy= next.getId();
    }

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public String getTokenHash() { return tokenHash; }
    public UUID getFamilyId() { return familyId; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public UUID getReplacedBy() { return replacedBy; }
    public String getUserAgent() { return userAgent; }


    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RefreshToken other)) return false;
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return RefreshToken.class.hashCode();
    }

    @Override
    public String toString() {
        return "RefreshToken[" + id + ", family=" + familyId + "]";   // never the hash
    }
}
