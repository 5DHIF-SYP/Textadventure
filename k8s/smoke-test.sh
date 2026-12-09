#!/usr/bin/env bash
# Smoke test for the Kubernetes deployment in k8s/textadventure.yaml
# (database + backend + frontend + docs).
#
# Usage (from the repository root, inside WSL or on the server):
#   bash k8s/smoke-test.sh                 # cluster + HTTP checks
#   bash k8s/smoke-test.sh --rollout       # additionally: zero-downtime rolling updates
#   BASE_URL=http://<host>:8367 DOCS_URL=http://<host>:8368 bash k8s/smoke-test.sh
#
# Requires: kubectl (configured for the cluster) and curl. Exit code 0 = all checks passed.
# The checks only read; nothing is written to the database.
set -uo pipefail

BASE_URL="${BASE_URL:-http://localhost:8367}"
DOCS_URL="${DOCS_URL:-http://localhost:8368}"
NAMESPACE="${NAMESPACE:-default}"
APPS="backend frontend docs"
RUN_ROLLOUT=false
[ "${1:-}" = "--rollout" ] && RUN_ROLLOUT=true

PASS=0
FAIL=0
ok()   { echo "  [OK]   $*"; PASS=$((PASS + 1)); }
fail() { echo "  [FAIL] $*"; FAIL=$((FAIL + 1)); }
info() { echo "  [INFO] $*"; }
k()    { kubectl -n "$NAMESPACE" "$@"; }

# Prints "<status> <content-type>" and stores the body in $BODY_FILE.
# Requests go to $TARGET, which is the game (BASE_URL) unless a section switches it.
BODY_FILE="$(mktemp)"
trap 'rm -f "$BODY_FILE"' EXIT
TARGET="$BASE_URL"
fetch() {
  curl -s -m 10 -o "$BODY_FILE" -w '%{http_code} %{content_type}' "$TARGET$1" || echo "000 -"
}

expect_status() { # path expected-status description
  local result status
  result="$(fetch "$1")"; status="${result%% *}"
  if [ "$status" = "$2" ]; then ok "$3 ($1 -> $status)"; else fail "$3 ($1 -> $status, expected $2)"; fi
}

expect_body() { # path expected-status regex description
  local result status
  result="$(fetch "$1")"; status="${result%% *}"
  if [ "$status" = "$2" ] && grep -Eiq "$3" "$BODY_FILE"; then
    ok "$4 ($1)"
  else
    fail "$4 ($1 -> $status, body: $(head -c 120 "$BODY_FILE" | tr '\n' ' '))"
  fi
}

# Runs wget inside the frontend pod: reaches the backend by its Service name, like nginx does.
from_frontend() { k exec deploy/frontend -- wget -qO- -T 5 "$1" 2>/dev/null; }

echo "== Cluster =="
if kubectl version >/dev/null 2>&1; then ok "kubectl reaches the cluster"; else
  fail "kubectl cannot reach the cluster (KUBECONFIG=${KUBECONFIG:-unset})"; echo "Aborting."; exit 1; fi

if k get secret textadventure-db >/dev/null 2>&1; then ok "secret textadventure-db exists"; else
  fail "secret textadventure-db is missing (see k8s/README.md)"; fi

if k rollout status statefulset/database --timeout=120s >/dev/null 2>&1; then
  ok "database is rolled out"
else
  fail "database is not ready"
fi
PVC="$(k get pvc data-database-0 -o jsonpath='{.status.phase}' 2>/dev/null)"
if [ "$PVC" = "Bound" ]; then ok "database volume data-database-0 is Bound"; else fail "database volume is ${PVC:-missing}"; fi

# Read Keel's log once. Piping kubectl into "grep -q" fails under pipefail when grep stops early.
KEEL_LOG="$(kubectl -n keel logs deploy/keel 2>/dev/null)"

for app in $APPS; do
  if k rollout status "deploy/$app" --timeout=180s >/dev/null 2>&1; then
    ok "deployment $app is rolled out"
  else
    fail "deployment $app is not available"
  fi
  READY="$(k get deploy "$app" -o jsonpath='{.status.readyReplicas}' 2>/dev/null)"
  WANT="$(k get deploy "$app" -o jsonpath='{.spec.replicas}' 2>/dev/null)"
  if [ -n "$READY" ] && [ "$READY" = "$WANT" ]; then ok "$app: $READY/$WANT pods ready"; else fail "$app: ${READY:-0}/${WANT:-?} pods ready"; fi

  IMAGE="$(k get deploy "$app" -o jsonpath='{.spec.template.spec.containers[0].image}' 2>/dev/null)"
  DIGEST="$(k get pods -l app="$app" -o jsonpath='{.items[0].status.containerStatuses[0].imageID}' 2>/dev/null)"
  info "$app image: $IMAGE @ ${DIGEST##*@}"

  WAITING="$(k get pods -l app="$app" -o jsonpath='{.items[*].status.containerStatuses[*].state.waiting.reason}' 2>/dev/null)"
  if echo "$WAITING" | grep -Eq 'ImagePullBackOff|ErrImagePull'; then
    fail "$app: image pull failing (check the ghcr secret / token / internet)"
  elif echo "$WAITING" | grep -q 'CrashLoopBackOff'; then
    fail "$app: pod is crash-looping (kubectl logs deploy/$app)"
  else
    ok "$app: no pull errors or crash loops"
  fi

  if kubectl -n keel get deploy keel >/dev/null 2>&1; then
    # Keel logs the image without the registry ("5dhif-syp/...") once it watches it, and again
    # on every detected change. Search the whole log, error lines can push it out of a tail.
    if grep -Fq "${IMAGE#*/}" <<< "$KEEL_LOG"; then
      ok "Keel is polling $IMAGE"
    else
      fail "Keel does not poll $IMAGE yet (wait 1 min or check: kubectl logs -n keel deploy/keel)"
    fi
  fi
done

if kubectl -n keel get deploy keel >/dev/null 2>&1; then
  if tail -n 500 <<< "$KEEL_LOG" | grep -Eiq 'unauthorized|authentication required'; then
    fail "Keel reports registry authentication errors"
  fi
else
  fail "Keel is not installed (namespace keel)"
fi

echo "== Backend health (from inside the frontend pod via Service \"backend\") =="
for probe in "" /readiness /liveness; do
  if from_frontend "http://backend:8080/actuator/health$probe" | grep -Eq '"status" *: *"UP"'; then
    ok "health$probe is UP"
  else
    fail "health$probe is not UP (kubectl logs deploy/backend)"
  fi
done

echo "== HTTP ($BASE_URL) =="
expect_body   /                           200 '<title>Text ?Adventure' "frontend index page is served"
ASSETS="$(grep -Eo '/assets/[^"]+\.(js|css)' "$BODY_FILE" | sort -u)"
if [ -z "$ASSETS" ]; then fail "index page references no /assets/*.js|css"; fi
for a in $ASSETS; do expect_status "$a" 200 "frontend asset loads"; done
expect_body   /some/client/route          200 '<title>Text ?Adventure' "unknown non-API paths fall back to index.html"
expect_body   /api/hello                  200 '"message" *: *"[^"]+"' "backend API returns a message through nginx"
expect_status /api/sessions/current       401 "session endpoint rejects requests without a token"
expect_status /api/does-not-exist         404 "unknown API path returns 404"
# nginx only forwards /api/, so actuator endpoints must not be reachable from outside
if fetch /actuator/health >/dev/null && grep -Eq '"status"' "$BODY_FILE"; then
  fail "actuator is reachable from outside"
else
  ok "actuator is not exposed through the frontend"
fi

echo "== Documentation ($DOCS_URL) =="
TARGET="$DOCS_URL"
expect_body   /                           200 '<title>[^<]+</title>' "documentation start page is served"
DOC_ASSETS="$(grep -Eo '/_astro/[^"]+\.(js|css)' "$BODY_FILE" | sort -u | head -n 5)"
if [ -z "$DOC_ASSETS" ]; then fail "documentation page references no /_astro/*.js|css"; fi
for a in $DOC_ASSETS; do expect_status "$a" 200 "documentation asset loads"; done
expect_status /pagefind/pagefind.js       200 "documentation search index loads"
expect_status /referenz/datenbank/        200 "documentation subpage is served"
expect_status /does-not-exist/            404 "unknown documentation path returns 404"
TARGET="$BASE_URL"

if $RUN_ROLLOUT; then
  for app in $APPS; do
    echo "== Rolling update of $app (zero downtime) =="
    OLD_PODS="$(k get pods -l app="$app" -o jsonpath='{.items[*].metadata.name}')"
    info "old pod(s): $OLD_PODS"
    LOG="$(mktemp)"
    PROBE_URL="$BASE_URL/api/hello"
    [ "$app" = "docs" ] && PROBE_URL="$DOCS_URL/"
    ( while :; do curl -s -m 2 -o /dev/null -w '%{http_code}\n' "$PROBE_URL" >> "$LOG"; sleep 0.2; done ) &
    LOOP_PID=$!
    START=$(date +%s)
    k rollout restart "deploy/$app" >/dev/null
    if k rollout status "deploy/$app" --timeout=300s >/dev/null 2>&1; then
      ok "rollout finished in $(( $(date +%s) - START ))s"
    else
      fail "rollout did not finish within 300s"
    fi
    # keep probing until the old pod has fully terminated
    for _ in $(seq 1 60); do
      STILL=false
      for p in $OLD_PODS; do k get pod "$p" >/dev/null 2>&1 && STILL=true; done
      $STILL || break
      sleep 1
    done
    sleep 2
    kill "$LOOP_PID" 2>/dev/null; wait "$LOOP_PID" 2>/dev/null
    TOTAL=$(wc -l < "$LOG")
    BAD=$(grep -vc '^200$' "$LOG")
    if [ "$TOTAL" -gt 0 ] && [ "$BAD" -eq 0 ]; then
      ok "all $TOTAL requests during the update returned 200"
    else
      fail "$BAD of $TOTAL requests failed during the update (codes: $(grep -v '^200$' "$LOG" | sort | uniq -c | tr '\n' ' '))"
    fi
    rm -f "$LOG"
    NEW_PODS="$(k get pods -l app="$app" --field-selector=status.phase=Running -o jsonpath='{.items[*].metadata.name}')"
    if [ -n "$NEW_PODS" ] && [ "$NEW_PODS" != "$OLD_PODS" ]; then ok "old pod replaced by $NEW_PODS"; else fail "pod was not replaced"; fi
  done
fi

echo "== Result: $PASS passed, $FAIL failed =="
[ "$FAIL" -eq 0 ]
