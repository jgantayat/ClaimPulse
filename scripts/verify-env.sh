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

# ------------------------------------------------------------------ Day 2+
# New checks get added here day by day.

echo
echo "RESULT: ${PASS} passed, ${FAIL} failed"
[ "$FAIL" -eq 0 ]