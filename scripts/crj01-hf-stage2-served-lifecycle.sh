#!/usr/bin/env bash
#
# CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED LIFECYCLE in the PACKAGED application.
#
# WHAT THIS HARNESS PROVES
# The bounded preparation / validation / promotion of Stage 2 is placed on the ordinary,
# explicitly research-enabled application lifecycle. In the PACKAGED application, over
# controlled loopback and under the authorization the application already has:
#
#   * the server-side declarations (grammar, scope, prior family) are written into the durable
#     record by the application's own lifecycle and are never taken from a request;
#   * a real SIGKILL and a NEW process recover the EXACT definition and scope from the record:
#     no declaration is rewritten and no second declaration appears;
#   * the ordinary observe route still serves, and with the research enablement OFF the
#     application's behaviour is exactly what it was — no declaration row is written at all.
#
# WHAT IT DOES NOT PROVE, AND WHY
# It does not prove that a promotion is reachable in the packaged application. The chain is
# triggered by a durable family verdict, and a verdict rests on ADMITTED occurrences, which
# require an independent measurement channel. The packaged artifact carries no witness, and
# adding one is forbidden by the milestone. The harness therefore REPORTS what the cycle said
# and does not assert a promotion; the promotion path is measured by the focused test, which
# runs a separate process against the same lifecycle.
#
# HYGIENE
# Everything is inside ONE private temporary directory: a disposable SQLite database, the logs
# and the JVM scratch directory. The owner's database is never opened.
#
# Usage:   scripts/crj01-hf-stage2-served-lifecycle.sh
# Env:     HF_SKIP_BUILD=1   do not build the application (the jar must exist)
#          HF_KEEP=1         keep the private temporary directory and print its path
#
# Exit status: 0 when every assertion holds, 1 when any does not.
set -u

if [ -z "${JAVA_HOME:-}" ] && [ -x /home/alexandr-narbaev/jdk25/bin/java ]; then
  JAVA_HOME=/home/alexandr-narbaev/jdk25
fi
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  export JAVA_HOME
  export PATH="$JAVA_HOME/bin:$PATH"
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT" || exit 1

readonly JAR="$ROOT/matrix-core/build/quarkus-app/quarkus-run.jar"
readonly REDIS_STUB="$ROOT/scripts/redis-acceptance-stub.py"
readonly GRADLE_LOCK="${HF_GRADLE_LOCK:-/commission/gradle.lock}"
readonly LOOPBACK_HOST=127.0.0.1
readonly STARTUP_WAIT_SECONDS=180
readonly REDIS_STARTUP_WAIT_SECONDS=30
readonly HTTP_TIMEOUT_SECONDS=60
readonly SIGKILL_EXIT=137
readonly PROCESS_EXIT_POLL_LIMIT=50
readonly MODEL="hf-model.packaged"

# The declarations of THIS deployment. They are server-side configuration: fixed before the
# process starts, never read from a request, a header or a stored flag.
readonly GRAMMAR="variables=power,switch;outcome=lamp;maxTerms=2;maxLiterals=2;prefix=g-"
readonly SCOPE="held=power=1,switch=1;reserved=power=0,switch=0;budget=8"
readonly PRIOR="family=hf-fam-packaged-v1;version=v1;candidates=c-1000|c-0100|c-0010|c-0001"
readonly ASSIGNMENT_LEARNING="power=0,switch=1"
readonly ASSIGNMENT_HELD="power=1,switch=1"
readonly ASSIGNMENT_RESERVED="power=0,switch=0"

FAILURES=0
CHECKS=0
PRIV=""
APP_PID=""
APP_LOG=""
REDIS_PID=""
REDIS_PORT=""

pass() { CHECKS=$((CHECKS + 1)); printf '  OK    %s\n' "$1"; }
fail() { CHECKS=$((CHECKS + 1)); FAILURES=$((FAILURES + 1)); printf '  FAIL  %s\n' "$1"; }
note() { printf '  ..    %s\n' "$1"; }
head1() { printf '\n===== %s =====\n' "$1"; }

free_port() {
  python3 - <<'PY'
import socket
s = socket.socket()
s.bind(("127.0.0.1", 0))
print(s.getsockname()[1])
s.close()
PY
}

start_redis_double() {
  REDIS_PORT="$(free_port)"
  note "the Redis TEST DOUBLE starts on port $REDIS_PORT (it stores nothing)"
  python3 "$REDIS_STUB" --port "$REDIS_PORT" >"$PRIV/redis-double.log" 2>&1 &
  REDIS_PID=$!
  local waited=0
  while [ "$waited" -lt "$REDIS_STARTUP_WAIT_SECONDS" ]; do
    sleep 1
    waited=$((waited + 1))
    kill -0 "$REDIS_PID" 2>/dev/null || { note "the Redis double exited"; return 1; }
    if python3 - "$REDIS_PORT" <<'PY' 2>/dev/null
import socket, sys
s = socket.socket(); s.settimeout(2)
try:
    s.connect(("127.0.0.1", int(sys.argv[1])))
except OSError:
    raise SystemExit(1)
finally:
    s.close()
PY
    then
      return 0
    fi
  done
  return 1
}

# start_app <work> <port> <db> <research:yes|no> <tag>
start_app() {
  local work="$1" port="$2" db="$3" research="$4" tag="$5"
  mkdir -p "$work/tmp"
  APP_LOG="$work/app-$tag.log"
  local extra=()
  if [ "$research" = "yes" ]; then
    extra=(
      "-Dmatrix.hypothesisFormation.research.enabled=true"
      "-Dmatrix.hypothesisFormation.research.model=$MODEL"
      "-Dmatrix.hypothesisFormation.research.grammar=$GRAMMAR"
      "-Dmatrix.hypothesisFormation.research.scope=$SCOPE"
      "-Dmatrix.hypothesisFormation.research.prior=$PRIOR"
    )
  fi
  note "the application starts: port=$port database=$db research=$research tag=$tag"
  (
    cd "$work" || exit 1
    exec env QUARKUS_HTTP_PORT="$port" REDIS_URI="redis://$LOOPBACK_HOST:$REDIS_PORT" java \
      "-Djava.io.tmpdir=$work/tmp" \
      "-Dmatrix.auto-train.enabled=false" \
      "-Dmatrix.knowledge.path=$db" \
      "${extra[@]}" \
      -jar "$JAR"
  ) >"$APP_LOG" 2>&1 </dev/null &
  APP_PID=$!
  local waited=0
  while [ "$waited" -lt "$STARTUP_WAIT_SECONDS" ]; do
    sleep 1
    waited=$((waited + 1))
    if ! kill -0 "$APP_PID" 2>/dev/null; then
      note "the application exited during start-up (see $APP_LOG)"
      APP_PID=""
      return 1
    fi
    if curl -sf -o /dev/null -m 2 "http://$LOOPBACK_HOST:$port/q/health/live" 2>/dev/null; then
      note "the application answers on port $port (pid $APP_PID)"
      return 0
    fi
  done
  note "the application did not answer within ${STARTUP_WAIT_SECONDS}s (see $APP_LOG)"
  return 1
}

kill_app() {
  local pid="$APP_PID" status=0
  [ -n "$pid" ] || return 0
  kill -9 "$pid" 2>/dev/null
  wait "$pid" 2>/dev/null
  status=$?
  APP_PID=""
  local waited=0
  while [ -d "/proc/$pid" ] && [ "$waited" -lt "$PROCESS_EXIT_POLL_LIMIT" ]; do
    sleep 0.1
    waited=$((waited + 1))
  done
  note "the kill: pid=$pid status=$status gone=$([ -d /proc/$pid ] && echo no || echo yes)"
  KILL_STATUS="$status"
}

observe() {
  local port="$1" key="$2" assignment="$3" dir="$4" tag="$5"
  curl -s -m "$HTTP_TIMEOUT_SECONDS" -o "$dir/$tag.body" -w "%{http_code}" \
    -X POST -H "Content-Type: application/json" \
    -d "{\"assignment\":\"$assignment\",\"idempotencyKey\":\"$key\"}" \
    "http://$LOOPBACK_HOST:$port/v1/cognitive/observe" >"$dir/$tag.status" 2>"$dir/$tag.err"
}

# rows <db> <kind>  — how many durable rows of one ledger kind the model carries.
rows() {
  python3 - "$1" "$2" "$MODEL" <<'PY'
import sqlite3, sys
db, kind, model = sys.argv[1], sys.argv[2], sys.argv[3]
con = sqlite3.connect(db)
try:
    cur = con.execute(
        "select count(*) from cognitive_world_adaptation where kind = ? and model_id = ?",
        (kind, model))
    print(cur.fetchone()[0])
except sqlite3.Error as e:
    print("error:" + str(e))
finally:
    con.close()
PY
}

# probes <db> <assignment>  — how many probes the record holds at one assignment.
probes() {
  python3 - "$1" "$2" <<'PY'
import sqlite3, sys
db, assignment = sys.argv[1], sys.argv[2]
con = sqlite3.connect(db)
try:
    cur = con.execute(
        "select count(*) from cognitive_probe_execution where assignment_key = ?", (assignment,))
    print(cur.fetchone()[0])
except sqlite3.Error as e:
    print("error:" + str(e))
finally:
    con.close()
PY
}

states() {
  python3 - "$1" "$MODEL" <<'PY'
import sqlite3, sys
db, model = sys.argv[1], sys.argv[2]
con = sqlite3.connect(db)
try:
    cur = con.execute(
        "select kind, state from cognitive_world_adaptation where model_id = ? order by sequence",
        (model,))
    for kind, state in cur:
        print(kind + "=" + (state or ""))
except sqlite3.Error as e:
    print("error:" + str(e))
finally:
    con.close()
PY
}

# Called by the EXIT trap.
# shellcheck disable=SC2329
cleanup() {
  [ -n "$APP_PID" ] && kill -9 "$APP_PID" 2>/dev/null
  [ -n "$REDIS_PID" ] && kill -9 "$REDIS_PID" 2>/dev/null
  if [ "${HF_KEEP:-0}" = "1" ]; then
    printf 'the private directory: %s\n' "$PRIV"
  elif [ -n "$PRIV" ]; then
    rm -rf "$PRIV"
  fi
}
trap 'cleanup' EXIT

# ── build ────────────────────────────────────────────────────────────────────

PRIV="$(mktemp -d "${TMPDIR:-/tmp}/crj01-hf-served-XXXXXX")" || exit 1
WORK="$PRIV/work"
mkdir -p "$WORK"
DB="$WORK/knowledge.sqlite"

if [ "${HF_SKIP_BUILD:-0}" != "1" ]; then
  head1 "the build (one worker, under the existing lock)"
  if flock "$GRADLE_LOCK" ./gradlew --offline --max-workers=1 :matrix-core:quarkusBuild \
      -x test --console=plain >"$PRIV/build.log" 2>&1; then
    pass "the packaged application was built"
  else
    fail "the build failed (see $PRIV/build.log)"
    tail -40 "$PRIV/build.log"
    exit 1
  fi
fi
[ -f "$JAR" ] || { fail "the packaged jar $JAR does not exist"; exit 1; }

start_redis_double || { fail "the Redis test double did not start"; exit 1; }

# ── run 1: the research-enabled boot ────────────────────────────────────────

head1 "run 1 — the ordinary research-enabled boot"
PORT1="$(free_port)"
if start_app "$WORK" "$PORT1" "$DB" yes run1; then
  pass "the packaged application started with the research enablement ON"
else
  fail "the packaged application did not start"
  tail -60 "$APP_LOG"
  exit 1
fi

for kind in HYPOTHESIS_GRAMMAR_DECLARATION HYPOTHESIS_SERVED_SCOPE HYPOTHESIS_SERVED_PRIOR \
    HYPOTHESIS_VALIDATION_SCOPE; do
  count="$(rows "$DB" "$kind")"
  if [ "$count" = "1" ]; then
    pass "the durable $kind row exists exactly once"
  else
    fail "the durable $kind row count is '$count', expected 1"
  fi
done

if grep -q "hypothesis-formation served lifecycle" "$APP_LOG"; then
  pass "the lifecycle reported what the boot did"
  note "$(grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -1)"
else
  fail "the lifecycle reported nothing"
fi

observe "$PORT1" "hf-served-1" "$ASSIGNMENT_LEARNING" "$WORK" run1-learning
code="$(cat "$WORK/run1-learning.status")"
if [ "$code" = "200" ]; then
  pass "the ordinary observe route served $ASSIGNMENT_LEARNING (HTTP $code)"
else
  fail "the ordinary observe route answered HTTP $code"
fi

observe "$PORT1" "hf-served-2" "$ASSIGNMENT_HELD" "$WORK" run1-held
code="$(cat "$WORK/run1-held.status")"
note "the held assignment answered HTTP $code (the hold is released only by a commitment)"
observe "$PORT1" "hf-served-3" "$ASSIGNMENT_RESERVED" "$WORK" run1-reserved
code="$(cat "$WORK/run1-reserved.status")"
note "the reserved assignment answered HTTP $code"

for assignment in "$ASSIGNMENT_HELD" "$ASSIGNMENT_RESERVED"; do
  count="$(probes "$DB" "$assignment")"
  if [ "$count" = "0" ]; then
    pass "the research-enabled run probed neither the held nor the reserved assignment ($assignment)"
  else
    fail "the research-enabled run probed $assignment $count time(s)"
  fi
done

BEFORE="$(states "$DB")"
note "the durable ledger of the model after run 1:"
printf '%s\n' "$BEFORE" | sed 's/^/      /'

kill_app
if [ "${KILL_STATUS:-0}" = "$SIGKILL_EXIT" ]; then
  pass "the application was killed with a real SIGKILL (status $KILL_STATUS)"
else
  fail "the kill status was '${KILL_STATUS:-none}', expected $SIGKILL_EXIT"
fi

# ── run 2: the cold start against the same database ─────────────────────────

head1 "run 2 — a NEW process against the same database"
PORT2="$(free_port)"
if start_app "$WORK" "$PORT2" "$DB" yes run2; then
  pass "a new process started against the same database"
else
  fail "the second process did not start"
  tail -60 "$APP_LOG"
  exit 1
fi
for assignment in "$ASSIGNMENT_HELD" "$ASSIGNMENT_RESERVED"; do
  count="$(probes "$DB" "$assignment")"
  if [ "$count" = "0" ]; then
    pass "the second research-enabled process probed neither held nor reserved ($assignment)"
  else
    fail "the second research-enabled process probed $assignment $count time(s)"
  fi
done
AFTER="$(states "$DB")"
if [ "$BEFORE" = "$AFTER" ]; then
  pass "the exact definition and scope were recovered: no declaration was rewritten"
else
  fail "the durable ledger changed across the restart"
  printf 'before:\n%s\nafter:\n%s\n' "$BEFORE" "$AFTER"
fi
if grep -q "grammar=GRAMMAR_RECOVERED" "$APP_LOG" && \
   grep -q "scope=SCOPE_RECOVERED" "$APP_LOG" && \
   grep -q "prior=PRIOR_RECOVERED" "$APP_LOG"; then
  pass "the second process RECOVERED the grammar, the scope and the prior from the record"
  note "$(grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -1)"
else
  fail "the second process did not report recovered declarations"
  grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -3
fi
kill_app

# ── run 3: the ordinary DISABLED deployment ─────────────────────────────────

head1 "run 3 — the ordinary deployment, research enablement OFF"
PORT3="$(free_port)"
if start_app "$WORK" "$PORT3" "$DB" no run3; then
  pass "a third process started with the research enablement OFF"
else
  fail "the third process did not start"
  tail -60 "$APP_LOG"
  exit 1
fi
if grep -q "hypothesis-formation served lifecycle" "$APP_LOG"; then
  fail "the lifecycle ran with the enablement OFF"
else
  pass "the lifecycle did nothing at all with the enablement OFF"
fi
observe "$PORT3" "hf-served-4" "$ASSIGNMENT_LEARNING" "$WORK" run3-learning
code="$(cat "$WORK/run3-learning.status")"
if [ "$code" = "200" ]; then
  pass "the ordinary observe route still serves with the enablement OFF (HTTP $code)"
else
  fail "the ordinary observe route answered HTTP $code with the enablement OFF"
fi
OFF="$(states "$DB")"
if [ "$AFTER" = "$OFF" ]; then
  pass "the disabled deployment wrote no hypothesis-formation row"
else
  fail "the disabled deployment changed the ledger"
  printf 'before:\n%s\nafter:\n%s\n' "$AFTER" "$OFF"
fi
kill_app

head1 "the result"
printf '  checks: %s, failures: %s\n' "$CHECKS" "$FAILURES"
[ "$FAILURES" -eq 0 ] || exit 1
exit 0
