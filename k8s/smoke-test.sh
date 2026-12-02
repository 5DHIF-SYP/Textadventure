#!/usr/bin/env bash
# Smoke test for the Kubernetes deployment in k8s/textadventure.yaml.
#
# Usage (from the repository root, inside WSL or on the server):
#   bash k8s/smoke-test.sh                 # cluster + HTTP checks
#   bash k8s/smoke-test.sh --rollout       # additionally: zero-downtime rolling update
#   BASE_URL=http://<host>:8367 bash k8s/smoke-test.sh
#
# Requires: kubectl (configured for the cluster) and curl. Exit code 0 = all checks passed.
set -uo pipefail

BASE_URL="${BASE_URL:-http://localhost:8367}"
DEPLOY="${DEPLOY:-textadventure}"
NAMESPACE="${NAMESPACE:-default}"
RUN_ROLLOUT=false
[ "${1:-}" = "--rollout" ] && RUN_ROLLOUT=true

PASS=0
FAIL=0
ok()   { echo "  [OK]   $*"; PASS=$((PASS + 1)); }
fail() { echo "  [FAIL] $*"; FAIL=$((FAIL + 1)); }
info() { echo "  [INFO] $*"; }
k()    { kubectl -n "$NAMESPACE" "$@"; }

# Prints "<status> <content-type>" and stores the body in $BODY.
BODY_FILE="$(mktemp)"
trap 'rm -f "$BODY_FILE"' EXIT
fetch() {
  curl -s -m 10 -o "$BODY_FILE" -w '%{http_code} %{content_type}' "$BASE_URL$1" || echo "000 -"
}

expect_status() { # path expected-status description
  local result status
  result="$(fetch "$1")"; status="${result%% *}"
  if [ "$status" = "$2" ]; then ok "$3 ($1 -> $status)"; else fail "$3 ($1 -> $status, expected $2)"; fi
}

expect_body() { # path expected-status regex description
  local result status
  result="$(fetch "$1")"; status="${result%% *}"
  if [ "$status" = "$2" ] && grep -Eq "$3" "$BODY_FILE"; then
    ok "$4 ($1)"
  else
    fail "$4 ($1 -> $status, body: $(head -c 120 "$BODY_FILE" | tr '\n' ' '))"
  fi
}

echo "== Cluster =="
if kubectl version >/dev/null 2>&1; then ok "kubectl reaches the cluster"; else
  fail "kubectl cannot reach the cluster (KUBECONFIG=${KUBECONFIG:-unset})"; echo "Aborting."; exit 1; fi

if k rollout status "deploy/$DEPLOY" --timeout=120s >/dev/null 2>&1; then
  ok "deployment $DEPLOY is rolled out"
else
  fail "deployment $DEPLOY is not available"
fi

READY="$(k get deploy "$DEPLOY" -o jsonpath='{.status.readyReplicas}' 2>/dev/null)"
WANT="$(k get deploy "$DEPLOY" -o jsonpath='{.spec.replicas}' 2>/dev/null)"
if [ -n "$READY" ] && [ "$READY" = "$WANT" ]; then ok "$READY/$WANT pods ready"; else fail "${READY:-0}/${WANT:-?} pods ready"; fi

IMAGE="$(k get deploy "$DEPLOY" -o jsonpath='{.spec.template.spec.containers[0].image}' 2>/dev/null)"
info "image: $IMAGE"
DIGEST="$(k get pods -l app="$DEPLOY" -o jsonpath='{.items[0].status.containerStatuses[0].imageID}' 2>/dev/null)"
info "running digest: ${DIGEST##*@}"

if k get pods -l app="$DEPLOY" -o jsonpath='{.items[*].status.containerStatuses[*].state.waiting.reason}' 2>/dev/null \
    | grep -Eq 'ImagePullBackOff|ErrImagePull'; then
  fail "image pull failing (check the ghcr secret / token)"
else
  ok "no image pull errors"
fi

if kubectl -n keel get deploy keel >/dev/null 2>&1; then
  if kubectl -n keel logs deploy/keel --tail=500 2>/dev/null | grep -q "job_name=\"$IMAGE\""; then
    ok "Keel is polling $IMAGE"
  else
    fail "Keel is installed but does not poll $IMAGE yet (wait 1 min or check: kubectl logs -n keel deploy/keel)"
  fi
  if kubectl -n keel logs deploy/keel --tail=500 2>/dev/null | grep -Eiq 'unauthorized|authentication required'; then
    fail "Keel reports registry authentication errors"
  fi
else
  fail "Keel is not installed (namespace keel)"
fi

echo "== HTTP ($BASE_URL) =="
expect_body   /                           200 '<title>Textadventure</title>' "frontend index page is served"
ASSETS="$(grep -Eo '/assets/[^"]+\.(js|css)' "$BODY_FILE" | sort -u)"
if [ -z "$ASSETS" ]; then fail "index page references no /assets/*.js|css"; fi
for a in $ASSETS; do expect_status "$a" 200 "frontend asset loads"; done
expect_body   /api/hello                  200 '"message" *: *"[^"]+"' "backend API returns a message"
expect_body   /actuator/health            200 '"status" *: *"UP"'     "health is UP"
expect_body   /actuator/health/readiness  200 '"status" *: *"UP"'     "readiness is UP"
expect_body   /actuator/health/liveness   200 '"status" *: *"UP"'     "liveness is UP"
expect_status /api/does-not-exist         404 "unknown API path returns 404"
expect_status /actuator/env               404 "sensitive actuator endpoint is not exposed"

if $RUN_ROLLOUT; then
  echo "== Rolling update (zero downtime) =="
  OLD_PODS="$(k get pods -l app="$DEPLOY" -o jsonpath='{.items[*].metadata.name}')"
  info "old pod(s): $OLD_PODS"
  LOG="$(mktemp)"
  ( while :; do curl -s -m 2 -o /dev/null -w '%{http_code}\n' "$BASE_URL/api/hello" >> "$LOG"; sleep 0.2; done ) &
  LOOP_PID=$!
  START=$(date +%s)
  k rollout restart "deploy/$DEPLOY" >/dev/null
  if k rollout status "deploy/$DEPLOY" --timeout=300s >/dev/null 2>&1; then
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
  NEW_PODS="$(k get pods -l app="$DEPLOY" --field-selector=status.phase=Running -o jsonpath='{.items[*].metadata.name}')"
  if [ -n "$NEW_PODS" ] && [ "$NEW_PODS" != "$OLD_PODS" ]; then ok "old pod replaced by $NEW_PODS"; else fail "pod was not replaced"; fi
fi

echo "== Result: $PASS passed, $FAIL failed =="
[ "$FAIL" -eq 0 ]
