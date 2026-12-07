-- ClaimPulse: one database and one login per service, on one Postgres server.
-- Runs ONCE, the first time the postgres volume is created.
-- (To re-run it: delete the volume. See "Reset" in the guide.)
-- LOCAL DEVELOPMENT ONLY: passwords must match .devcontainer/.env

-- 1. Logins (roles). Each service gets its own; no service shares credentials.
CREATE ROLE users       WITH LOGIN PASSWORD 'users_dev_pw';
CREATE ROLE claims      WITH LOGIN PASSWORD 'claims_dev_pw';
CREATE ROLE eligibility WITH LOGIN PASSWORD 'eligibility_dev_pw';
CREATE ROLE audit       WITH LOGIN PASSWORD 'audit_dev_pw';

-- 2. Databases, each owned by its service's role.
--    On PostgreSQL 15+ the owner can create tables in the public schema,
--    so Flyway (Day 3) works without extra grants.
CREATE DATABASE users_db       OWNER users;
CREATE DATABASE claims_db      OWNER claims;
CREATE DATABASE eligibility_db OWNER eligibility;
CREATE DATABASE audit_db       OWNER audit;

-- 3. Isolation: by default every role may connect to every database.
--    Remove that, so claims-service physically cannot open users_db.
--    (The owner keeps its own access.)
REVOKE CONNECT ON DATABASE users_db       FROM PUBLIC;
REVOKE CONNECT ON DATABASE claims_db      FROM PUBLIC;
REVOKE CONNECT ON DATABASE eligibility_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE audit_db       FROM PUBLIC;