# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

ClaimPulse is a healthcare claims operations platform built as a **hands-on DevOps learning project**, step by step on a weekly/daily plan ("Week N · Day M"). The owner is learning, so explain the why behind a change, keep changes small, and keep the explanatory comment style used in config files. Progress is logged in `docs/learning-log.md`. All data is synthetic.

Current state: only the dev environment exists. No services yet. The target architecture is in `README.md` (gateway, user-service, claims-service, eligibility-service, audit-service; Java 25 / Spring Boot 4, Angular 22 + NgXs, Postgres 17, Redis, Kafka KRaft, OpenTelemetry → Grafana LGTM; later GitHub Actions → JFrog → Kubernetes on AWS).

## Environment

Everything runs inside the dev container (`.devcontainer/`). `compose.yml` defines the `workspace` toolbox plus `postgres`, `redis`, `kafka`, `otel-lgtm` on one Docker network.

- Infra is reached **by service name**, not localhost: `postgres:5432`, `redis:6379`, `kafka:9092`, `otel-lgtm:3000` (Grafana), OTLP at `otel-lgtm:4317/4318`. No ports are published to the host. Only 4200, 8080 and Grafana are forwarded.
- The workspace runs **Docker-in-Docker**: `docker` talks to an inner daemon, so Testcontainers ports land on `localhost` (`TESTCONTAINERS_HOST_OVERRIDE=localhost`).
- **One database and one login per service** (`.devcontainer/postgres/init.sql`): `users/users_db`, `claims/claims_db`, `eligibility/eligibility_db`, `audit/audit_db`. `CONNECT` is revoked from `PUBLIC`, so a service cannot open another service's DB. Passwords in `init.sql` must match `.devcontainer/.env` (copied from `.env.example`). `init.sql` runs only when the `postgres-data` volume is first created: delete the volume to re-run it.
- Kafka has `auto.create.topics.enable=false`. Services must create their topics explicitly. Replication factor must be 1 (single broker).
- `.devcontainer/post-create.sh` is idempotent and safe to re-run. It installs the Angular CLI 22, the JFrog CLI and a dev RS256 JWT key pair in `secrets/jwt/`, and warms the Maven cache for every `pom.xml`. Never regenerate an existing key pair. `secrets/` and `*.pem` are gitignored.

## Commands

```bash
bash scripts/verify-env.sh          # check the toolbox + infrastructure (exits non-zero on any FAIL)
bash .devcontainer/post-create.sh   # re-run container setup

# Maven (no wrapper yet; run per module with -f)
mvn -B -f sandbox/testcontainers-smoke/pom.xml test
mvn -B -f sandbox/testcontainers-smoke/pom.xml test -Dtest=TestcontainersSmokeTest#redisAnswersPing

psql -U claims claims_db            # PGHOST=postgres is preset
redis-cli -h redis ping
```

`scripts/verify-env.sh` grows day by day: add new checks under the `Day 2+` marker using the `check "<label>" '<command>'` helper.

## Conventions

- Pin exact versions (Maven properties + BOMs, image tags). Never use `latest`.
- Testcontainers is 2.x: artifacts are prefixed `testcontainers-` (e.g. `testcontainers-postgresql`), and `PostgreSQLContainer` lives in `org.testcontainers.postgresql`.
- Formatting comes from `.editorconfig`: LF line endings, 2-space indent by default, 4 for Java/SQL/XML.
- `sandbox/` is throwaway (the Testcontainers smoke test is to be deleted on Week 1 Day 5, once user-service has its own Testcontainers test).
