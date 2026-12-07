#!/usr/bin/env bash
#
# CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the PACKAGED PROCESS BRIDGE.
#
# WHAT THIS HARNESS PROVES
# In the PACKAGED application, over controlled loopback and under the authorization the
# application already has, an ACTUAL ACTIVATION happens on the ordinary research-enabled
# startup, and the successor answers through the existing prediction API:
#
#   1. the packaged application declares the grammar, the scope and the prior family itself
#      (server-side configuration; no request can select any of them);
#   2. while the application is DOWN, a TEST-ONLY injector drives the application's own served
#      route over the same isolated database, with an independent measurement channel, so the
#      observations stand ADMITTED and the prior is REFUTED by a durable verdict;
#   3. an ordinary packaged startup PREPARES: the chain writes the durable commitment;
#   4. while the application is DOWN again, the injector observes the HELD validation corner —
#      the hold was released by the commitment and by nothing else;
#   5. an ordinary packaged startup RESUMES from the durable record and PROMOTES: the successor
#      version is in force;
#   6. the untouched RESERVED corner is then answered through the existing loopback prediction
#      API, and the world is not asked.
#
# WHAT IT DOES NOT PROVE
# The independent channel of the injector shares the world's implementation, so it can only
# CONFIRM and never contradict; the bridge needs confirmation only, and the limit is stated.
# The channel is TEST-ONLY and the harness proves the packaged artifact does not contain it.
#
# HYGIENE
# Everything is inside ONE private temporary directory: a disposable SQLite database, the logs,
# the compiled injector and the JVM scratch directory. The owner's database is never opened.
#
# Usage:   scripts/crj01-hf-stage2-packaged-bridge.sh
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
readonly APP_LIB="$ROOT/matrix-core/build/quarkus-app/lib"
readonly APP_JAR="$ROOT/matrix-core/build/quarkus-app/app"
readonly APP_CLASSPATH="$APP_JAR/*:$APP_LIB/main/*:$APP_LIB/boot/*"
readonly INJECTOR_SOURCE="$ROOT/matrix-core/src/test/java/io/matrix/cognitive/PackagedServedBridgeInjector.java"
readonly REDIS_STUB="$ROOT/scripts/redis-acceptance-stub.py"
readonly GRADLE_LOCK="${HF_GRADLE_LOCK:-/commission/gradle.lock}"
readonly LOOPBACK_HOST=127.0.0.1
readonly STARTUP_WAIT_SECONDS=180
readonly REDIS_STARTUP_WAIT_SECONDS=30
readonly HTTP_TIMEOUT_SECONDS=60
readonly SIGKILL_EXIT=137
readonly PROCESS_EXIT_POLL_LIMIT=50
readonly MODEL="hf-model.bridge"

# The declarations of THIS deployment: server-side configuration, fixed before the process
# starts, never read from a request, a header or a stored flag.
readonly GRAMMAR="variables=power,switch;outcome=lamp;maxTerms=2;maxLiterals=2;prefix=g-"
readonly SCOPE="held=power=1,switch=1;reserved=power=0,switch=0;budget=8"
readonly PRIOR="family=hf-fam-bridge-v1;version=v1;candidates=c-0100"

readonly A_LEARNING_1="power=0,switch=1"
readonly A_LEARNING_2="power=1,switch=0"
readonly A_VALIDATION="power=1,switch=1"
readonly A_RESERVED="power=0,switch=0"

FAILURES=0
CHECKS=0
PRIV=""
APP_PID=""
APP_LOG=""
REDIS_PID=""
REDIS_PORT=""
COMMANDS=""

pass() { CHECKS=$((CHECKS + 1)); printf '  OK    %s\n' "$1"; }
fail() { CHECKS=$((CHECKS + 1)); FAILURES=$((FAILURES + 1)); printf '  FAIL  %s\n' "$1"; }
note() { printf '  ..    %s\n' "$1"; }
head1() { printf '\n===== %s =====\n' "$1"; }
command_note() { COMMANDS="${COMMANDS}$1"$'\n'; note "the command: $1"; }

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
    kill -0 "$REDIS_PID" 2>/dev/null || return 1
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

start_app() {
  local port="$1" tag="$2"
  mkdir -p "$PRIV/tmp"
  APP_LOG="$PRIV/app-$tag.log"
  note "the application starts: port=$port database=$DB tag=$tag"
  (
    cd "$PRIV" || exit 1
    exec env QUARKUS_HTTP_PORT="$port" REDIS_URI="redis://$LOOPBACK_HOST:$REDIS_PORT" java \
      "-Djava.io.tmpdir=$PRIV/tmp" \
      "-Dmatrix.auto-train.enabled=false" \
      "-Dmatrix.knowledge.path=$DB" \
      "-Dmatrix.hypothesisFormation.research.enabled=true" \
      "-Dmatrix.hypothesisFormation.research.model=$MODEL" \
      "-Dmatrix.hypothesisFormation.research.grammar=$GRAMMAR" \
      "-Dmatrix.hypothesisFormation.research.scope=$SCOPE" \
      "-Dmatrix.hypothesisFormation.research.prior=$PRIOR" \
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
  local port="$1" key="$2" assignment="$3" tag="$4"
  curl -s -m "$HTTP_TIMEOUT_SECONDS" -o "$PRIV/$tag.body" -w "%{http_code}" \
    -X POST -H "Content-Type: application/json" \
    -d "{\"assignment\":\"$assignment\",\"idempotencyKey\":\"$key\"}" \
    "http://$LOOPBACK_HOST:$port/v1/cognitive/observe" >"$PRIV/$tag.status" 2>"$PRIV/$tag.err"
}

# sql <sql> — one value from the isolated database.
sql() {
  python3 - "$DB" "$1" <<'PY'
import sqlite3, sys
db, statement = sys.argv[1], sys.argv[2]
con = sqlite3.connect(db)
try:
    rows = con.execute(statement).fetchall()
    print("|".join("" if v is None else str(v) for row in rows for v in row))
except sqlite3.Error as e:
    print("error:" + str(e))
finally:
    con.close()
PY
}

inject() {
  local tag="$1" assignments="$2"
  command_note "java -Dmatrix.hypothesisFormation.research.enabled=true -cp \"$APP_CLASSPATH:$PRIV/injector\" io.matrix.cognitive.PackagedServedBridgeInjector $DB $MODEL $PRIV/$tag.json \"$assignments\""
  java -Dmatrix.hypothesisFormation.research.enabled=true \
    -cp "$APP_CLASSPATH:$PRIV/injector" \
    io.matrix.cognitive.PackagedServedBridgeInjector \
    "$DB" "$MODEL" "$PRIV/$tag.json" "$assignments" >"$PRIV/$tag.log" 2>&1
  return $?
}

artifact_is_clean() {
  local found=0
  if unzip -l "$APP_JAR"/*.jar 2>/dev/null | grep -q "PackagedServedBridgeInjector"; then
    found=1
  fi
  for jar in "$APP_LIB"/main/*.jar; do
    if unzip -l "$jar" 2>/dev/null | grep -q "PackagedServedBridgeInjector"; then
      found=1
    fi
  done
  [ "$found" -eq 0 ]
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

PRIV="$(mktemp -d "${TMPDIR:-/tmp}/crj01-hf-bridge-XXXXXX")" || exit 1
DB="$PRIV/knowledge.sqlite"

if [ "${HF_SKIP_BUILD:-0}" != "1" ]; then
  head1 "the build (one worker, under the existing lock)"
  command_note "flock $GRADLE_LOCK ./gradlew --offline --max-workers=1 :matrix-core:quarkusBuild -x test --console=plain"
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

head1 "the artifact"
if artifact_is_clean; then
  pass "the packaged artifact contains no injector and no witness implementation"
else
  fail "the packaged artifact contains the test-only injector"
fi

start_redis_double || { fail "the Redis test double did not start"; exit 1; }

# ── phase 1: the declarations ───────────────────────────────────────────────

head1 "phase 1 — the ordinary research-enabled startup writes the declarations"
PORT1="$(free_port)"
if start_app "$PORT1" phase1; then
  pass "the packaged application started with the research enablement ON"
else
  fail "the packaged application did not start"
  tail -60 "$APP_LOG"
  exit 1
fi
for kind in HYPOTHESIS_GRAMMAR_DECLARATION HYPOTHESIS_SERVED_SCOPE HYPOTHESIS_SERVED_PRIOR \
    HYPOTHESIS_VALIDATION_SCOPE; do
  count="$(sql "select count(*) from cognitive_world_adaptation where kind='$kind' and model_id='$MODEL'")"
  if [ "$count" = "1" ]; then
    pass "the durable $kind row exists exactly once"
  else
    fail "the durable $kind row count is '$count', expected 1"
  fi
done
kill_app
if [ "${KILL_STATUS:-0}" = "$SIGKILL_EXIT" ]; then
  pass "phase 1 ended with a real SIGKILL (status $SIGKILL_EXIT)"
else
  fail "phase 1 kill status was '${KILL_STATUS:-none}'"
fi

# ── phase 2: the independently admitted observations, while the app is DOWN ──

head1 "phase 2 — the injector observes the learning corners while the application is DOWN"
mkdir -p "$PRIV/injector"
command_note "javac -cp \"$APP_CLASSPATH\" -d $PRIV/injector $INJECTOR_SOURCE"
if javac -nowarn -cp "$APP_CLASSPATH" -d "$PRIV/injector" "$INJECTOR_SOURCE" \
    >"$PRIV/javac.log" 2>&1; then
  pass "the test-only injector compiled against the application's own jars"
else
  fail "the injector did not compile (see $PRIV/javac.log)"
  tail -30 "$PRIV/javac.log"
  exit 1
fi

if inject phase2 "$A_LEARNING_1;$A_LEARNING_2"; then
  pass "the injector drove the application's own served route over the same database"
else
  fail "the injector failed (see $PRIV/phase2.log)"
  tail -30 "$PRIV/phase2.log"
  exit 1
fi
note "$(python3 -c 'import json,sys;d=json.load(open(sys.argv[1]));print("world truth:",d.get("world_truth"));print("observed:",[(o["assignment"],o["status"]) for o in d.get("observed",[])])' "$PRIV/phase2.json" 2>/dev/null)"

verdicts="$(sql "select count(*) from cognitive_world_adaptation where kind='FAMILY_MISSPECIFICATION' and model_id='$MODEL'")"
if [ "$verdicts" != "0" ] && [ "${verdicts:0:5}" != "error" ]; then
  pass "the durable family verdict exists ($verdicts row(s))"
else
  fail "no durable family verdict was written ('$verdicts')"
fi
admitted="$(sql "select count(*) from occurrence_standing where standing='ADMITTED'")"
note "the admitted occurrences in the record: $admitted"
if [ "$admitted" != "0" ] && [ "${admitted:0:5}" != "error" ]; then
  pass "the record holds independently ADMITTED occurrences ($admitted)"
else
  fail "no occurrence stands ADMITTED ('$admitted')"
fi

# ── phase 3: the ordinary startup PREPARES ──────────────────────────────────

head1 "phase 3 — an ordinary packaged startup prepares and commits"
PORT2="$(free_port)"
if start_app "$PORT2" phase3; then
  pass "a new packaged process started against the same database"
else
  fail "the second process did not start"
  tail -60 "$APP_LOG"
  exit 1
fi
if grep -q "cycle=SERVED_CYCLE_PREPARED" "$APP_LOG"; then
  pass "the lifecycle PREPARED on the ordinary startup"
  note "$(grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -1)"
else
  fail "the lifecycle did not prepare"
  grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -2
fi
commitments="$(sql "select count(*) from cognitive_world_adaptation where kind='HYPOTHESIS_CONSTRUCTION_COMMITMENT' and model_id='$MODEL'")"
if [ "$commitments" = "1" ]; then
  pass "the durable commitment row exists exactly once"
else
  fail "the durable commitment row count is '$commitments'"
fi
held_probes="$(sql "select count(*) from cognitive_probe_execution where assignment_key='$A_VALIDATION'")"
if [ "$held_probes" = "0" ]; then
  pass "the held validation corner was NOT probed before the commitment"
else
  fail "the held validation corner was probed $held_probes time(s) before the commitment"
fi
kill_app

# ── phase 4: the validation evidence, while the app is DOWN ──────────────────

head1 "phase 4 — the injector observes the held validation corner while the application is DOWN"
if inject phase4 "$A_VALIDATION"; then
  pass "the injector drove the validation corner after the commitment"
else
  fail "the injector failed (see $PRIV/phase4.log)"
  tail -30 "$PRIV/phase4.log"
  exit 1
fi
held_probes="$(sql "select count(*) from cognitive_probe_execution where assignment_key='$A_VALIDATION'")"
if [ "$held_probes" != "0" ] && [ "${held_probes:0:5}" != "error" ]; then
  pass "the validation corner now carries a probe ($held_probes) — the hold was released by the commitment"
else
  fail "the validation corner carries no probe ('$held_probes')"
fi

# ── phase 5: the ordinary startup ACTIVATES ─────────────────────────────────

head1 "phase 5 — an ordinary packaged startup resumes from the record and ACTIVATES"
PORT3="$(free_port)"
if start_app "$PORT3" phase5; then
  pass "a third packaged process started against the same database"
else
  fail "the third process did not start"
  tail -60 "$APP_LOG"
  exit 1
fi
if grep -q "cycle=SERVED_CYCLE_PROMOTED" "$APP_LOG"; then
  pass "the lifecycle PROMOTED a successor on the ordinary startup"
  note "$(grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -1)"
else
  fail "the lifecycle did not promote"
  grep 'hypothesis-formation served lifecycle' "$APP_LOG" | tail -2
fi
disposition="$(sql "select disposition from cognitive_world_model_revision where id='$MODEL' order by sequence desc limit 1")"
family="$(sql "select family_id from cognitive_world_model_revision where id='$MODEL' order by sequence desc limit 1")"
version="$(sql "select version from cognitive_world_model_revision where id='$MODEL' order by sequence desc limit 1")"
note "the version in force: version=$version family=$family disposition=$disposition"
if [ "$disposition" = "HYPOTHESIS_FORMATION" ]; then
  pass "the version in force is a promoted successor (HYPOTHESIS_FORMATION)"
else
  fail "the version in force has disposition '$disposition'"
fi
case "$family" in
  *"+generated-"*) pass "the successor family is $family" ;;
  *) fail "the successor family is '$family'" ;;
esac
kinds="$(sql "select kind from cognitive_world_adaptation where model_id='$MODEL' order by sequence")"
for kind in HYPOTHESIS_CONSTRUCTION CANDIDATE_PROMOTION HYPOTHESIS_VALIDATION \
    HYPOTHESIS_VALIDATION_CONSUMED; do
  if printf '%s\n' "$kinds" | tr '|' '\n' | grep -qx "$kind"; then
    pass "the activation wrote the $kind row"
  else
    fail "the activation wrote no $kind row"
  fi
done

# ── phase 6: the prediction through the existing loopback API ────────────────

head1 "phase 6 — the untouched reserved corner, through the existing loopback API"
before_probes="$(sql "select count(*) from cognitive_probe_execution")"
before_predictions="$(sql "select count(*) from cognitive_prediction")"
command_note "curl -X POST -H 'Content-Type: application/json' -d '{\"assignment\":\"$A_RESERVED\",\"idempotencyKey\":\"hf-bridge-reserved\"}' http://$LOOPBACK_HOST:$PORT3/v1/cognitive/observe"
observe "$PORT3" "hf-bridge-reserved" "$A_RESERVED" reserved
code="$(cat "$PRIV/reserved.status")"
if [ "$code" = "200" ]; then
  pass "the existing observe route answered the reserved corner (HTTP $code)"
else
  fail "the observe route answered HTTP $code"
fi
answer="$(sql "select predicted_value from cognitive_prediction where subject='lamp@$A_RESERVED' order by rowid desc limit 1")"
basis="$(sql "select basis_version from cognitive_prediction where subject='lamp@$A_RESERVED' order by rowid desc limit 1")"
note "the prediction at the reserved corner: value=$answer basis_version=$basis"
after_probes="$(sql "select count(*) from cognitive_probe_execution")"
after_predictions="$(sql "select count(*) from cognitive_prediction")"
if [ "$before_probes" = "$after_probes" ]; then
  pass "the reserved corner was answered PREDICTION-ONLY: no probe was spent"
else
  fail "a probe was spent answering the reserved corner ($before_probes -> $after_probes)"
fi
if [ "$after_predictions" -gt "$before_predictions" ]; then
  pass "the prediction audit carries the answer ($before_predictions -> $after_predictions rows)"
else
  fail "no prediction audit row was written"
fi
if [ "$basis" = "$version" ]; then
  pass "the answer is made from the promoted successor ($basis)"
else
  fail "the answer's basis version is '$basis' and the version in force is '$version'"
fi
kill_app

# ── the measured durable state ──────────────────────────────────────────────

head1 "the measured durable state"
printf '  %s\n' "$(sql "select 'revisions=' || count(*) from cognitive_world_model_revision where id='$MODEL'")"
printf '  %s\n' "$(sql "select 'ledger_rows=' || count(*) from cognitive_world_adaptation where model_id='$MODEL'")"
printf '  %s\n' "$(sql "select 'occurrences=' || count(*) from observation_occurrence")"
printf '  %s\n' "$(sql "select 'admitted=' || count(*) from occurrence_standing where standing='ADMITTED'")"
printf '  %s\n' "$(sql "select 'probe_executions=' || count(*) from cognitive_probe_execution")"
printf '  %s\n' "$(sql "select 'predictions=' || count(*) from cognitive_prediction")"
note "the ledger kinds, in order:"
printf '%s\n' "$kinds" | tr '|' '\n' | sed 's/^/      /'

head1 "the result"
printf '  checks: %s, failures: %s\n' "$CHECKS" "$FAILURES"
printf '%s\n' "$COMMANDS" >"$PRIV/COMMANDS.txt"
if [ "${HF_KEEP:-0}" = "1" ]; then
  printf 'the exact commands: %s/COMMANDS.txt\n' "$PRIV"
fi
[ "$FAILURES" -eq 0 ] || exit 1
exit 0
