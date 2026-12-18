# ClaimPulse learning log

## Week 01 · Day 01 · Mon 7 Dec 2026 — Repo + dev container

- **Built:** dev container (JDK 25, Node 24, DinD, kubectl, Helm, AWS CLI, gh) + Postgres 17, Redis, Kafka 4.4 (KRaft), otel-lgtm.
- **Learned:** <e.g. inside the network services are reached by name; localhost means the container itself>
- **Learned:** <e.g. docker ps inside DinD shows the inner daemon, not my laptop's>
- **Broke / fixed:** <what went wrong and how you fixed it>
- **verify-env:** <N passed, M failed>

## Week 01 · Day 02 · Tue 8 Dec 2026 — Finish the toolbox

- **Built:** post-create.sh (Angular CLI 22, JFrog CLI, JWT dev keys, Maven warm-up), extensions, forwarded ports, m2-cache volume, Testcontainers smoke test.
- **Learned:** <e.g. forwarding tunnels into the container; publishing opens a port on the host>
- **Learned:** <e.g. Testcontainers in DinD uses the inner daemon, so its containers never show on my Mac>
- **Broke / fixed:** <what went wrong and how you fixed it>
- **verify-env:** <N passed, M failed>

## Week 01 · Day 03 · Thu 10 Dec 2026 — user-service skeleton

- **Built:** user-service (Spring Boot 4.2, Java 25, port 8081), dev profile, Flyway V1 (users, roles, user_roles, refresh_tokens), actuator health/probes, Maven wrapper.
- **Learned:** <e.g. Boot 4 needs spring-boot-starter-flyway; flyway-core alone is silently ignored>
- **Learned:** <e.g. editing an applied migration, even a comment, breaks the checksum and stops startup>
- **Learned:** <e.g. one jar + env vars (SPRING_DATASOURCE_*) replaces per-environment builds>
- **Broke / fixed:** <what went wrong and how you fixed it>
- **verify-env:** <N passed, M failed>

## Week 01 · Day 04 · Sun 13 Dec 2026 — domain model

- **Built:** User, Role, RefreshToken entities (package by feature: account/, auth/), Spring Data repositories, dev-only startup report, dev SQL logging.
- **Learned:** <e.g. DB defaults don't apply to columns Hibernate maps, because it inserts explicit NULLs>
- **Learned:** <e.g. ddl-auto: validate checks names and types, not lengths or constraints>
- **Learned:** <e.g. @EntityGraph loads user + roles in one query; with open-in-view off, lazy loading only works inside a transaction>
- **Broke / fixed:** <which section 7 error surprised you>
- **verify-env:** <N passed, M failed>

## Week 01 · Day 05 · Mon 14 Dec 2026 — tests

- **Built:** UserTest (6 unit tests), UserRepositoryIT (7) and RefreshTokenRepositoryIT (3) on Testcontainers Postgres 17, shared container via @ServiceConnection, Failsafe; removed the Day 2 sandbox.
- **Learned:** <e.g. Surefire runs *Test in `test`, Failsafe runs *IT after `package`; a misnamed class just silently doesn't run>
- **Learned:** <e.g. the persistence context returns managed objects, so a bulk update needs clearAutomatically or reads are stale>
- **Learned:** <e.g. Postgres keeps microseconds; compare Instants truncated to MICROS>
- **Broke / fixed:** <which section 9 failure surprised you>
- **verify-env:** <N passed, M failed>

## Week 02 · Day 01 · Fri 18 Dec 2026 — registration

- **Built:** POST /api/v1/auth/register, BCrypt hashing, RFC 9457 errors (400 validation, 409 conflict, 500 fallback), 12 new unit/web tests, 4 full-stack ITs.
- **Learned:** <e.g. why existsByEmail can't prevent duplicates and the unique constraint can>
- **Learned:** <e.g. BCrypt's limit is 72 bytes, not characters>
- **Learned:** <e.g. @WebMvcTest loads controllers and advice but not services>
- **Broke / fixed:** <which section 10 failure surprised you>
- **verify-env:** <N passed, M failed>
