#!/usr/bin/env bash
# ClaimPulse: one-time setup after the workspace container is created.
# Called by "postCreateCommand" in devcontainer.json.
#
# IDEMPOTENT: every step checks before it acts, so you can re-run it by hand:
#   bash .devcontainer/post-create.sh

set -euo pipefail   # stop on errors, on unset variables, and on failures inside pipes

REPO_ROOT="/workspaces/claimpulse"
ANGULAR_CLI_MAJOR="22"
JWT_DIR="${REPO_ROOT}/secrets/jwt"
APT_PACKAGES="postgresql-client redis-tools netcat-openbsd jq curl openssl unzip"

log()  { printf '\n\033[1;34m[post-create]\033[0m %s\n' "$*"; }
ok()   { printf '  \033[1;32m✔\033[0m %s\n' "$*"; }
warn() { printf '  \033[1;33m!\033[0m %s\n' "$*"; }

# ---------------------------------------------------------------- 1. Git
log "1/7 Git: trust the bind-mounted repo"
# The repo is owned by your Mac user; Git refuses "dubious ownership" without this.
if git config --global --get-all safe.directory 2>/dev/null | grep -qx "$REPO_ROOT"; then
  ok "safe.directory already set"
else
  git config --global --add safe.directory "$REPO_ROOT"
  ok "added $REPO_ROOT to safe.directory"
fi

# ------------------------------------------------------- 2. apt client tools
log "2/7 apt client tools"
# The apt-packages feature normally installs these. This is the fallback if it failed.
missing=""
for cmd in psql redis-cli nc jq curl openssl unzip; do
  command -v "$cmd" >/dev/null 2>&1 || missing="$missing $cmd"
done
if [ -z "$missing" ]; then
  ok "all present"
else
  warn "missing:$missing → installing"
  sudo apt-get update -qq
  # shellcheck disable=SC2086   (word splitting is intended here)
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq $APT_PACKAGES
  ok "installed"
fi

# --------------------------------------------------- 3. Maven cache volume
log "3/7 Maven cache volume (~/.m2)"
# Docker creates a new named volume's mount point as root. Give it to us.
mkdir -p "$HOME/.m2" 2>/dev/null || sudo mkdir -p "$HOME/.m2"
if [ "$(stat -c %U "$HOME/.m2")" != "$(id -un)" ]; then
  sudo chown -R "$(id -un):$(id -gn)" "$HOME/.m2"
  ok "ownership fixed"
else
  ok "already owned by $(id -un)"
fi

# --------------------------------------------------------- 4. Angular CLI
log "4/7 Angular CLI ${ANGULAR_CLI_MAJOR}.x"
# Pin the MAJOR here. Each Angular project pins its exact CLI in package.json (Week 2).
if npm ls -g @angular/cli --depth=0 2>/dev/null | grep -q "@angular/cli@${ANGULAR_CLI_MAJOR}\."; then
  ok "already installed"
else
  npm install -g "@angular/cli@${ANGULAR_CLI_MAJOR}" --no-fund --no-audit --loglevel=error
  ok "installed"
fi

# ------------------------------------------------------------ 5. JFrog CLI
log "5/7 JFrog CLI (jf)"
# Not used until Week 9 (Artifactory). Installing it now keeps the toolbox complete.
# We'll pin its version in Week 9, when CI starts depending on it.
if command -v jf >/dev/null 2>&1; then
  ok "already installed: $(jf --version)"
else
  tmp="$(mktemp -d)"
  ( cd "$tmp" && curl -fsSL https://getcli.jfrog.io/v2-jf | sh >/dev/null )   # downloads ./jf
  sudo install -m 0755 "$tmp/jf" /usr/local/bin/jf
  rm -rf "$tmp"
  ok "installed: $(jf --version)"
fi

# ------------------------------------------------------- 6. JWT dev key pair
log "6/7 JWT dev key pair (RS256) in secrets/jwt/"
# LOCAL DEVELOPMENT ONLY. secrets/ and *.pem are gitignored.
# Never regenerate an existing pair: tokens signed with the old key would stop validating.
if [ -f "$JWT_DIR/private.pem" ] && [ -f "$JWT_DIR/public.pem" ]; then
  ok "key pair already exists (not regenerated)"
else
  mkdir -p "$JWT_DIR"
  chmod 700 "$JWT_DIR"
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$JWT_DIR/private.pem" 2>/dev/null
  openssl pkey -in "$JWT_DIR/private.pem" -pubout -out "$JWT_DIR/public.pem"
  chmod 600 "$JWT_DIR/private.pem"
  chmod 644 "$JWT_DIR/public.pem"
  ok "generated private.pem (PKCS#8) and public.pem"
fi
# A short fingerprint of the public key. Handy later as the JWT "kid" (key id).
fp="$(openssl pkey -pubin -in "$JWT_DIR/public.pem" -outform DER | sha256sum | cut -c1-16)"
ok "public key fingerprint: $fp"

# ------------------------------------------------------- 7. Maven warm-up
log "7/7 Maven warm-up"
# Pre-download dependencies and plugins of every pom.xml in the repo,
# so the first real build is fast and works offline. Cached in the m2-cache volume.
mapfile -t poms < <(find "$REPO_ROOT" -name pom.xml \
  -not -path '*/target/*' -not -path '*/node_modules/*' 2>/dev/null | sort)
if [ "${#poms[@]}" -eq 0 ]; then
  ok "no pom.xml yet, skipped"
else
  for pom in "${poms[@]}"; do
    if mvn -B -q -f "$pom" dependency:go-offline >/dev/null 2>&1; then
      ok "warmed ${pom#"$REPO_ROOT"/}"
    else
      warn "could not warm ${pom#"$REPO_ROOT"/} (not fatal: the first build downloads instead)"
    fi
  done
fi

# --------------------------------------------------------------- summary
log "Done. Toolbox versions:"
printf '  %-10s %s\n' "java"   "$(java -version 2>&1 | head -n 1)"
printf '  %-10s %s\n' "mvn"    "$(mvn -v 2>/dev/null | head -n 1)"
printf '  %-10s %s\n' "node"   "$(node -v)"
printf '  %-10s %s\n' "ng"     "$(npm ls -g @angular/cli --depth=0 2>/dev/null | grep -o '@angular/cli@[0-9.]*')"
printf '  %-10s %s\n' "jf"     "$(jf --version)"
printf '  %-10s %s\n' "docker" "$(docker --version 2>/dev/null || echo 'inner daemon starting…')"
echo
echo "Next: bash scripts/verify-env.sh"