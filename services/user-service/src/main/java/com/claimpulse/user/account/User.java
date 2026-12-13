package com.claimpulse.user.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A person who can log in. Maps to the users table from V1__users.sql.
 *
 * <p>Design rules for every entity in this project:
 * <ul>
 *   <li>not final, protected no-arg constructor: Hibernate creates subclasses (proxies) for lazy loading</li>
 *   <li>no public setters: state changes through methods that say what happens (recordSuccessfulLogin...)</li>
 *   <li>every NOT NULL column gets its value in Java, because DB defaults don't fire for mapped columns</li>
 * </ul>
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)   // generated in Java before the INSERT
    private UUID id;

    @Column(name = "email", nullable = false, length = 254, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;                       // Instant ↔ TIMESTAMPTZ: an absolute point in time

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Wrapper type on purpose: null means "never saved", which Spring Data uses to choose persist vs merge. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /**
     * Owning side of the many-to-many. Hibernate writes only (user_id, role_id) into user_roles;
     * granted_at isn't mapped, so the database DEFAULT now() fills it in.
     * LAZY is the default for @ManyToMany; written out so nobody "fixes" it to EAGER.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected User() {
    }

    public User(String email, String passwordHash, String fullName) {
        this.email = normalizeEmail(email);
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.fullName = Objects.requireNonNull(fullName, "fullName").strip();
    }

    /**
     * The one place emails get normalized. The DB CHECK (email = lower(email)) is the safety net;
     * this is the rule. Callers use it too: userRepository.findByEmail(User.normalizeEmail(input)).
     * Locale.ROOT: in a Turkish locale, "I".toLowerCase() is a dotless ı, which is a classic bug.
     */
    public static String normalizeEmail(String email) {
        return Objects.requireNonNull(email, "email").strip().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------ lifecycle

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // ------------------------------------------------------------ behaviour

    public void grant(Role role) {
        roles.add(Objects.requireNonNull(role, "role"));
    }

    public void revoke(Role role) {
        roles.remove(role);
    }

    public boolean hasRole(RoleName name) {
        return roles.stream().anyMatch(r -> r.getName() == name);
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void recordSuccessfulLogin(Instant now) {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.lastLoginAt = now;
    }

    /** Counts a failed login; after maxAttempts failures the account locks for lockFor. Used in Week 2. */
    public void recordFailedLogin(Instant now, int maxAttempts, Duration lockFor) {
        this.failedLoginAttempts++;
        if (failedLoginAttempts >= maxAttempts) {
            this.lockedUntil = now.plus(lockFor);
            this.failedLoginAttempts = 0;
        }
    }

    public void disable() {
        this.enabled = false;
    }

    // ------------------------------------------------------------ getters

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getFullName() { return fullName; }
    public boolean isEnabled() { return enabled; }
    public int getFailedLoginAttempts() { return failedLoginAttempts; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }

    /** Read-only view: callers use grant()/revoke(), never getRoles().add(...). */
    public Set<Role> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    // ------------------------------------------------------------ identity

    /**
     * Equal only when both have an ID and the IDs match. instanceof (not getClass()) so a
     * Hibernate proxy of a User still equals the real User. getId() (not other.id) because a
     * proxy's fields are empty until it's initialized, but its getId() always works.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User other)) return false;
        return id != null && id.equals(other.getId());
    }

    /** Constant per class: the hash must not change when persist() assigns the ID. */
    @Override
    public int hashCode() {
        return User.class.hashCode();
    }

    /** Never print passwordHash, and never touch the lazy roles in toString(). */
    @Override
    public String toString() {
        return "User[" + id + ", " + email + "]";
    }
}
