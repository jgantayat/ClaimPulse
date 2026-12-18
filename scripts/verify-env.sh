#!/usr/bin/env bash
# ClaimPulse environment check.
# Run INSIDE the dev container:  bash scripts/verify-env.sh
# Paste the whole output into our chat for a status update.

set -u

PASS=0
FAIL=0

check() {
  # usage: check "<label>" "<shell command>"
  local label="$1" cmd="$2" out
  if out=$(bash -o pipefail -c "$cmd" 2>&1); then   # pipefail: any failing step fails the check
    printf '  [PASS] %-32s %s\n' "$label" "$(printf '%s' "$out" | head -n 1)"
    PASS=$((PASS + 1))
  else
    printf '  [FAIL] %-32s %s\n' "$label" "$(printf '%s' "$out" | tail -n 1)"
    FAIL=$((FAIL + 1))
  fi
}

section() { printf '\n%s\n' "== $1 =="; }

echo "ClaimPulse verify-env · $(date -u '+%Y-%m-%d %H:%M UTC') · host: $(hostname)"

# ------------------------------------------------------------------ Day 1
section "Week 1 · Day 1 · toolbox"
check "inside dev container"   'test -d /workspaces/claimpulse && echo /workspaces/claimpulse'
check "Java 25"                'java -version 2>&1 | head -n 1 | grep -E "\"25(\.|\")"'
check "Maven"                  'mvn -v 2>/dev/null | head -n 1'
check "Node 24"                'node -v | grep -E "^v24\."'
check "npm"                    'npm -v'
check "Docker (DinD) daemon"   'docker info --format "server {{.ServerVersion}}"'
check "kubectl"                'kubectl version --client 2>/dev/null | head -n 1'
check "Helm"                   'helm version --short'
check "AWS CLI"                'aws --version'
check "GitHub CLI"             'gh --version | head -n 1'
check "git identity"           'git config user.email'

section "Week 1 · Day 1 · infrastructure"
check "Postgres superuser"     'PGPASSWORD="${POSTGRES_PASSWORD:-}" psql -h postgres -U "${POSTGRES_USER:-postgres}" -d postgres -tAc "show server_version"'
check "4 service databases"    'PGPASSWORD="${POSTGRES_PASSWORD:-}" psql -h postgres -U "${POSTGRES_USER:-postgres}" -d postgres -tAc "select string_agg(datname::text, chr(44) order by datname) from pg_database where datname like chr(37)||chr(95)||chr(100)||chr(98)" | grep -x "audit_db,claims_db,eligibility_db,users_db"'
check "login users → users_db"             'PGPASSWORD="${USERS_DB_PASSWORD:-}"       psql -h postgres -U users       -d users_db       -tAc "select current_user"'
check "login claims → claims_db"           'PGPASSWORD="${CLAIMS_DB_PASSWORD:-}"      psql -h postgres -U claims      -d claims_db      -tAc "select current_user"'
check "login eligibility → eligibility_db" 'PGPASSWORD="${ELIGIBILITY_DB_PASSWORD:-}" psql -h postgres -U eligibility -d eligibility_db -tAc "select current_user"'
check "login audit → audit_db"             'PGPASSWORD="${AUDIT_DB_PASSWORD:-}"       psql -h postgres -U audit       -d audit_db       -tAc "select current_user"'
check "isolation: claims ✗ users_db"       'if PGPASSWORD="${CLAIMS_DB_PASSWORD:-}" psql -h postgres -U claims -d users_db -tAc "select 1" >/dev/null 2>&1; then echo "claims CAN open users_db"; exit 1; else echo "denied as expected"; fi'
check "Redis"                  'redis-cli -h redis ping | grep -x PONG'
check "Kafka port"             'nc -z -w 3 kafka 9092 && echo "kafka:9092 open"'
check "Grafana (otel-lgtm)"    'curl -fsS --max-time 5 http://otel-lgtm:3000/api/health | jq -r "\"grafana \" + .version"'

section "Week 1 · Day 2 · toolbox complete"
check "Angular CLI 22"             'npm ls -g @angular/cli --depth=0 2>/dev/null | grep -oE "@angular/cli@22\.[0-9.]+"'
check "JFrog CLI"                  'jf --version'
check "openssl"                    'openssl version'
check "git safe.directory"         'git config --global --get-all safe.directory | grep -x /workspaces/claimpulse'
check "~/.m2 is a writable volume" 'mountpoint -q "$HOME/.m2" && test -w "$HOME/.m2" && echo "$HOME/.m2 (volume, writable)"'
check "JWT dev keys exist"         'test -f /workspaces/claimpulse/secrets/jwt/private.pem && test -f /workspaces/claimpulse/secrets/jwt/public.pem && echo "secrets/jwt/{private,public}.pem"'
check "JWT keys are one pair"      'diff <(openssl pkey -in /workspaces/claimpulse/secrets/jwt/private.pem -pubout) /workspaces/claimpulse/secrets/jwt/public.pem >/dev/null && echo "public key matches private key"'
check "JWT private key mode 600"   'stat -c %a /workspaces/claimpulse/secrets/jwt/private.pem | grep -x 600'
check "JWT keys gitignored"        'git -C /workspaces/claimpulse check-ignore -q secrets/jwt/private.pem && git -C /workspaces/claimpulse check-ignore -q secrets/jwt/public.pem && echo "ignored by git"'
check "editor extensions (8 core)" 'n=$(code --list-extensions 2>/dev/null | grep -ciE "^(vscjava\.vscode-java-pack|vmware\.vscode-boot-dev-pack|angular\.ng-template|dbaeumer\.vscode-eslint|ms-azuretools\.vscode-docker|redhat\.vscode-yaml|eamodio\.gitlens|editorconfig\.editorconfig)$"); [ "$n" -ge 8 ] && echo "$n/8 installed"'

# ------------------------------------------------------------------ Day 3
section "Week 1 · Day 3 · user-service skeleton"
export US_DIR=/workspaces/claimpulse/services/user-service   # exported: check() runs commands in a child bash
check "user-service: no dev passwords" '! grep -rnE "_dev_pw" "$US_DIR/src" && echo "src/ is clean"'
check "user-service builds (jar)"      'cd "$US_DIR" && if ./mvnw -B -q -DskipTests package >/tmp/user-build.log 2>&1; then ls target/user-service-*.jar; else tail -n 3 /tmp/user-build.log; exit 1; fi'
check "user-service health UP"         'cd "$US_DIR" || exit 1; java -jar target/user-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev --server.port=18081 >/tmp/user-run.log 2>&1 & pid=$!; s=""; for i in $(seq 1 60); do s=$(curl -fsS http://localhost:18081/actuator/health 2>/dev/null | jq -r .status) && [ "$s" = UP ] && break; sleep 1; done; kill "$pid" 2>/dev/null; wait "$pid" 2>/dev/null; if [ "$s" = UP ]; then echo "status UP on a fresh JVM (log: /tmp/user-run.log)"; else tail -n 3 /tmp/user-run.log; exit 1; fi'
check "Flyway V1 applied"              'PGPASSWORD="${USERS_DB_PASSWORD:-}" psql -h postgres -U users -d users_db -tAc "select version, description from flyway_schema_history where success and version = 1::text" | grep -x "1|users"'
check "users_db tables"                'PGPASSWORD="${USERS_DB_PASSWORD:-}" psql -h postgres -U users -d users_db -tAc "select string_agg(tablename::text, chr(44) order by tablename) from pg_tables where schemaname = current_schema()" | grep -x "flyway_schema_history,refresh_tokens,roles,user_roles,users"'
check "4 roles seeded"                 'PGPASSWORD="${USERS_DB_PASSWORD:-}" psql -h postgres -U users -d users_db -tAc "select string_agg(name::text, chr(44) order by id) from roles" | grep -x "ADMIN,SUPERVISOR,EXAMINER,AUDITOR"'

# ------------------------------------------------------------------ Day 4
section "Week 1 · Day 4 · domain model"
export US_PKG=/workspaces/claimpulse/services/user-service/src/main/java/com/claimpulse/user
check "user-service: domain classes present" 'cd "$US_PKG" && ls account/User.java account/Role.java account/RoleName.java account/UserRepository.java account/RoleRepository.java auth/RefreshToken.java auth/RefreshTokenRepository.java dev/DevStartupReport.java >/dev/null && echo "8 files"'
check "user-service: ddl-auto is validate" '! grep -rnE "ddl-auto:[[:space:]]*(create|create-drop|update|none)" "$US_DIR/src/main/resources" && grep -rq "ddl-auto: validate" "$US_DIR/src/main/resources" && echo "validate only"'
check "user-service: repositories work"    'grep -oF "[dev-report] roles=ADMIN,SUPERVISOR,EXAMINER,AUDITOR" /tmp/user-run.log'

# ------------------------------------------------------------------ Day 5
section "Week 1 · Day 5 · tests"
check "Day 2 sandbox removed"            '! test -e /workspaces/claimpulse/sandbox && echo "sandbox/ is gone"'
check "user-service: ./mvnw verify"      'cd "$US_DIR" && if ./mvnw -B verify >/tmp/user-verify.log 2>&1; then echo "BUILD SUCCESS (log: /tmp/user-verify.log)"; else grep -E "Tests run:|FAIL|ERROR\]" /tmp/user-verify.log | tail -n 5; exit 1; fi'
check "unit tests (Surefire): 18 passed" 'grep -E "^\[(INFO|WARNING|ERROR)\] Tests run: [0-9]+, Failures: [0-9]+, Errors: [0-9]+, Skipped: [0-9]+$" /tmp/user-verify.log | sed -n 1p | grep -F "Tests run: 18, Failures: 0, Errors: 0, Skipped: 0"'
check "integration tests (Failsafe): 14" 'grep -E "^\[(INFO|WARNING|ERROR)\] Tests run: [0-9]+, Failures: [0-9]+, Errors: [0-9]+, Skipped: [0-9]+$" /tmp/user-verify.log | sed -n 2p | grep -F "Tests run: 14, Failures: 0, Errors: 0, Skipped: 0"'
# ------------------------------------------------------------------ Week 2+

# ------------------------------------------------------------------ Week 2 · Day 1
section "Week 2 · Day 1 · registration"
check "registration classes present"     'cd "$US_PKG" && ls common/ApiExceptionHandler.java common/ConflictException.java common/MaxUtf8Bytes.java account/AccountService.java account/EmailAlreadyRegisteredException.java account/PasswordConfig.java account/RegisterRequest.java account/UserResponse.java auth/AuthController.java >/dev/null && echo "9 files"'
check "entities are Lombok-free"         'cd "$US_PKG" && ls account/User.java account/Role.java auth/RefreshToken.java >/dev/null && ! grep -n "import lombok" account/User.java account/Role.java auth/RefreshToken.java && echo "3 entities, hand-written"'
check "Lombok is not in the jar"         'libs=$(unzip -Z1 "$US_DIR/target/user-service-0.0.1-SNAPSHOT.jar" | grep "BOOT-INF/lib/") && ! grep -i "lombok" <<<"$libs" && echo "$(wc -l <<<"$libs") libraries, no Lombok"'

# ------------------------------------------------------------------ Week 2 · Day 2+
# New checks get added here day by day.
echo
echo "RESULT: ${PASS} passed, ${FAIL} failed"
[ "$FAIL" -eq 0 ]
