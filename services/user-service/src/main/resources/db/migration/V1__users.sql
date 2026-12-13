-- ============================================================================
-- V1: user-service schema (users_db)
-- Applied ONCE by Flyway. NEVER edit this file after it has been applied:
-- add V2__<change>.sql instead.
-- All data is synthetic. No PHI (patient data) lives in this database.
-- ============================================================================

-- ---------------------------------------------------------------- roles
-- Reference data: a small, fixed set, so the IDs are stable smallints, not UUIDs.
CREATE TABLE roles (
    id          SMALLINT     PRIMARY KEY,
    name        VARCHAR(32)  NOT NULL,
    description VARCHAR(255) NOT NULL,
    CONSTRAINT roles_name_uk UNIQUE (name)
);

INSERT INTO roles (id, name, description) VALUES
    (1, 'ADMIN',      'Manages users and role assignments'),
    (2, 'SUPERVISOR', 'Approves high-value claims and reassigns work'),
    (3, 'EXAMINER',   'Reviews and adjudicates claims'),
    (4, 'AUDITOR',    'Read-only access to claims and the audit trail');

-- ---------------------------------------------------------------- users
CREATE TABLE users (
    -- gen_random_uuid() is built into PostgreSQL 13+, no extension needed
    id                    UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email                 VARCHAR(254) NOT NULL,          -- 254 = max length of a valid address
    password_hash         VARCHAR(100) NOT NULL,          -- bcrypt/argon2 hash, never the password
    full_name             VARCHAR(120) NOT NULL,
    enabled               BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_login_attempts INTEGER      NOT NULL DEFAULT 0,
    locked_until          TIMESTAMPTZ,                    -- NULL = not locked
    last_login_at         TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),  -- maintained by JPA, not a trigger
    version               BIGINT       NOT NULL DEFAULT 0,      -- JPA @Version: optimistic locking
    CONSTRAINT users_email_uk          UNIQUE (email),
    -- store emails lower-cased, so "Jay@x.com" and "jay@x.com" can't both register
    CONSTRAINT users_email_lowercase   CHECK (email = lower(email)),
    CONSTRAINT users_failed_attempts_ck CHECK (failed_login_attempts >= 0)
);

-- ----------------------------------------------------------- user_roles
-- Many-to-many: a user can hold several roles.
CREATE TABLE user_roles (
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id    SMALLINT    NOT NULL REFERENCES roles (id),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role_id)
);
-- The PK index starts with user_id, so it serves "roles of a user".
-- "Users with role X" needs its own index:
CREATE INDEX user_roles_role_id_idx ON user_roles (role_id);

-- ------------------------------------------------------- refresh_tokens
-- Long-lived tokens that get new access tokens. Rotated on every use (Week 2).
CREATE TABLE refresh_tokens (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  CHAR(64)    NOT NULL,      -- SHA-256 hex of the token. A DB leak exposes no usable tokens.
    family_id   UUID        NOT NULL,      -- every token from one login shares a family.
                                           -- A revoked token used again → revoke the whole family (theft).
    issued_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,               -- NULL = still valid (if not expired)
    replaced_by UUID        REFERENCES refresh_tokens (id),   -- the token it was rotated into
    user_agent  VARCHAR(255),
    CONSTRAINT refresh_tokens_hash_uk     UNIQUE (token_hash),
    CONSTRAINT refresh_tokens_expiry_ck   CHECK (expires_at > issued_at)
);
-- PostgreSQL does NOT index foreign keys automatically. Without these, a cascading
-- delete of one user, or "revoke all tokens of user X", scans the whole table.
CREATE INDEX refresh_tokens_user_id_idx   ON refresh_tokens (user_id);
CREATE INDEX refresh_tokens_family_id_idx ON refresh_tokens (family_id);


