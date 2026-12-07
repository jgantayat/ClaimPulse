# ClaimPulse

A healthcare claims operations platform, built end to end as a hands-on DevOps
learning project: Spring Boot microservices, an Angular front end, and a delivery
pipeline from GitHub Actions through JFrog to Kubernetes on AWS.

> All data in this project is **synthetic**. No real patient or payer data is used.

## Architecture (target)

| Service | Responsibility | Owns |
| --- | --- | --- |
| gateway | Single entry point: routing, JWT verification, rate limiting, correlation IDs | Redis |
| user-service | Registration, login, JWT (RS256) + refresh tokens, roles, JWKS | `users_db` |
| claims-service | Claims, lines, status workflow, search, dashboard aggregates | `claims_db`, Redis |
| eligibility-service | Simulated external payer (configurable latency and failures) | `eligibility_db` |
| audit-service | Consumes events, writes the audit log, pushes live notifications (SSE) | `audit_db` |

**Stack:** Java 25 · Spring Boot 4 · PostgreSQL 17 · Redis · Kafka (KRaft) ·
Angular 22 · NgXs · Angular Material · AG Grid · OpenTelemetry + Grafana LGTM

Diagrams: [ClaimPulse_Diagrams](https://github.com/jgantayat/ClaimPulse_Diagrams)

## Run it locally

You need only **Docker**, **Git** and **VS Code** (with the Dev Containers extension).

1. Clone the repo (on macOS, not inside an iCloud-synced folder).
2. Copy the environment file: `cp .devcontainer/.env.example .devcontainer/.env`
3. Open the folder in VS Code → **Reopen in Container**.
4. Check the environment: `bash scripts/verify-env.sh`

Inside the container, infrastructure is reached by service name:
`postgres:5432`, `redis:6379`, `kafka:9092`, `otel-lgtm:3000`.

## Project log

Daily notes live in [docs/learning-log.md](docs/learning-log.md).