#!/usr/bin/env bash
#
# CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SEGREGATED LABORATORY of packaged confirmation
# acquisition.
#
# WHAT THIS HARNESS EXERCISES
# The confirmation acquisition of the PACKAGED LIFECYCLE (HypothesisFormationServedLifecycle.boot —
# the main-source method the container calls on start), run in a SEGREGATED LABORATORY PROCESS that
# is compiled from the TEST source set against the ordinary packaged application's own jars and
# lives OUTSIDE them. The laboratory supplies the two things the ordinary packaged artifact
# deliberately does not have:
#   * a SYNTHETIC DOMAIN — a laboratory world instrument and this laboratory's own declarations;
#   * the APPROVED RESEARCH WITNESS io.matrix.crj.hf.HfIndependentWitness, which CD-EA1-04
#     declares research-only.
#
# WHAT IT DOES NOT DO
# It does not change the ordinary packaged JAR, any main source, any policy, any exposed route or
# any production trust path; it adds no witness authority and no route. It proves the artifact is
# unchanged and contains neither the laboratory nor the witness. It runs no live data: the world is
# a synthetic instrument whose truth table the laboratory holds.
#
# HYGIENE
# Everything is inside ONE private temporary directory: disposable SQLite databases, the logs, the
# compiled laboratory and the JVM scratch directory. The owner's database is never opened.
#
# Usage:   scripts/crj01-hf-stage2-confirmation-laboratory.sh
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
readonly LAB_SOURCE="$ROOT/matrix-core/src/test/java/io/matrix/cognitive/ConfirmationLaboratory.java"
readonly WITNESS_SOURCE="$ROOT/matrix-core/src/test/java/io/matrix/crj/hf/HfIndependentWitness.java"
readonly REDIS_STUB="$ROOT/scripts/redis-acceptance-stub.py"
readonly GRADLE_LOCK="${HF_GRADLE_LOCK:-/commission/gradle.lock}"
readonly LOOPBACK_HOST=127.0.0.1
readonly STARTUP_WAIT_SECONDS=180
readonly REDIS_STARTUP_WAIT_SECONDS=30
readonly HTTP_TIMEOUT_SECONDS=60
readonly SIGKILL_EXIT=137
readonly PROCESS_EXIT_POLL_LIMIT=50
readonly RESPONSE_PREVIEW_BYTES=160

# ── the SYNTHETIC DOMAIN of the laboratory ───────────────────────────────────
readonly LAB_MODEL="hf-model.lab"
readonly LAB_GRAMMAR="variables=alpha,beta,gamma;outcome=beacon;maxTerms=1;maxLiterals=2;prefix=g-"
readonly LAB_SCOPE="held=alpha=1,beta=0,gamma=1|alpha=1,beta=1,gamma=0;reserved=alpha=0,beta=0,gamma=0|alpha=1,beta=1,gamma=1;budget=8"
readonly LAB_PRIOR="family=hf-fam-lab-v1;version=v1;candidates=c-01000000"

# ── the ORDINARY packaged application's own domain (the bridge's, unchanged) ──
readonly APP_MODEL="hf-model.labapp"
readonly APP_GRAMMAR="variables=power,switch;outcome=lamp;maxTerms=2;maxLiterals=2;prefix=g-"
readonly APP_SCOPE="held=power=1,switch=1;reserved=power=0,switch=0;budget=8"
readonly APP_PRIOR="family=hf-fam-labapp-v1;version=v1;candidates=c-0100"
readonly APP_RESERVED="power=0,switch=0"

FAILURES=0
CHECKS=0
PRIV=""
APP_PID=""
APP_LOG=""
REDIS_PID=""
REDIS_PORT=""
COMMANDS=""
JAR_BEFORE=""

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
  local port="$1" tag="$2" db="$3"
  mkdir -p "$PRIV/tmp"
  APP_LOG="$PRIV/app-$tag.log"
  note "the ordinary packaged application starts: port=$port database=$db tag=$tag"
  (
    cd "$PRIV" || exit 1
    exec env QUARKUS_HTTP_PORT="$port" REDIS_URI="redis://$LOOPBACK_HOST:$REDIS_PORT" java \
      "-Djava.io.tmpdir=$PRIV/tmp" \
      "-Dmatrix.auto-train.enabled=false" \
      "-Dmatrix.knowledge.path=$db" \
      -Dmatrix.hypothesisFormation.research.enabled=true \
      "-Dmatrix.hypothesisFormation.research.model=$APP_MODEL" \
      "-Dmatrix.hypothesisFormation.research.grammar=$APP_GRAMMAR" \
      "-Dmatrix.hypothesisFormation.research.scope=$APP_SCOPE" \
      "-Dmatrix.hypothesisFormation.research.prior=$APP_PRIOR" \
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
  KILL_STATUS="$status"
}

observe() {
  local port="$1" key="$2" assignment="$3" tag="$4"
  curl -s -m "$HTTP_TIMEOUT_SECONDS" -o "$PRIV/$tag.body" -w "%{http_code}" \
    -X POST -H "Content-Type: application/json" \
    -d "{\"assignment\":\"$assignment\",\"idempotencyKey\":\"$key\"}" \
    "http://$LOOPBACK_HOST:$port/v1/cognitive/observe" >"$PRIV/$tag.status" 2>"$PRIV/$tag.err"
}

# sql <db> <sql> — one value from an isolated database.
sql() {
  python3 - "$1" "$2" <<'PY'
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

# lab <mode> — one segregated laboratory process over its own isolated database.
lab() {
  local mode="$1"
  local db="$PRIV/lab-$mode.sqlite"
  command_note "java -Dmatrix.hypothesisFormation.research.enabled=true -Dmatrix.hypothesisFormation.research.model=$LAB_MODEL -cp \"\$APP_CLASSPATH:\$PRIV/laboratory\" io.matrix.cognitive.ConfirmationLaboratory $db $mode $PRIV/lab-$mode.json"
  java -Dmatrix.hypothesisFormation.research.enabled=true \
    -Dmatrix.hypothesisFormation.research.model="$LAB_MODEL" \
    "-Dmatrix.hypothesisFormation.research.grammar=$LAB_GRAMMAR" \
    "-Dmatrix.hypothesisFormation.research.scope=$LAB_SCOPE" \
    "-Dmatrix.hypothesisFormation.research.prior=$LAB_PRIOR" \
    -cp "$APP_CLASSPATH:$PRIV/laboratory" \
    io.matrix.cognitive.ConfirmationLaboratory \
    "$db" "$mode" "$PRIV/lab-$mode.json" >"$PRIV/lab-$mode.log" 2>&1
  return $?
}

jget() {
  python3 -c 'import json,sys;d=json.load(open(sys.argv[1]));
p=sys.argv[2].split(".");
for k in p: d = d.get(k) if isinstance(d,dict) else None
if isinstance(d,bool): print("true" if d else "false")
else: print("" if d is None else d)' "$1" "$2" 2>/dev/null
}

artifact_is_clean() {
  local found=0
  local pattern="ConfirmationLaboratory|HfIndependentWitness|io/matrix/crj/hf|PackagedServedBridgeInjector"
  for jar in "$APP_JAR"/*.jar "$APP_LIB"/main/*.jar; do
    if unzip -l "$jar" 2>/dev/null | grep -Eq "$pattern"; then
      found=1
      note "found in $jar"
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

PRIV="$(mktemp -d "${TMPDIR:-/tmp}/crj01-hf-laboratory-XXXXXX")" || exit 1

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

head1 "the segregation"
JAR_BEFORE="$(sha256sum "$JAR" | cut -d' ' -f1)"
if artifact_is_clean; then
  pass "the ordinary packaged artifact contains no laboratory, no witness and no injector"
else
  fail "the ordinary packaged artifact contains a laboratory or a witness class"
fi
note "the packaged run jar: $JAR_BEFORE"

# ── the ORDINARY packaged process, over loopback, unchanged ───────────────────

head1 "the ordinary packaged process (unchanged JAR, unchanged routes, unchanged policies)"
start_redis_double || { fail "the Redis test double did not start"; exit 1; }
APP_DB="$PRIV/app.sqlite"
PORT="$(free_port)"
if start_app "$PORT" app "$APP_DB"; then
  pass "the ordinary packaged application started over loopback"
else
  fail "the ordinary packaged application did not start"
  tail -60 "$APP_LOG"
  exit 1
fi
decl="$(sql "$APP_DB" "select count(*) from cognitive_world_adaptation where kind='HYPOTHESIS_GRAMMAR_DECLARATION' and model_id='$APP_MODEL'")"
if [ "$decl" = "1" ]; then
  pass "the ordinary packaged process declared its own grammar"
else
  fail "the ordinary packaged grammar declaration count is '$decl'"
fi
admitted="$(sql "$APP_DB" "select count(*) from occurrence_standing where standing='ADMITTED'")"
attestations="$(sql "$APP_DB" "select count(*) from evidence_attestation")"
note "the ordinary packaged process: admitted=$admitted attestations=$attestations"
if [ "$admitted" = "0" ] && [ "$attestations" = "0" ]; then
  pass "the ordinary packaged process admits NOTHING and writes NO attestation — it carries no channel"
else
  fail "the ordinary packaged process admitted '$admitted' occurrence(s) with '$attestations' attestation(s)"
fi
before_probes="$(sql "$APP_DB" "select count(*) from cognitive_probe_execution")"
before_predictions="$(sql "$APP_DB" "select count(*) from cognitive_prediction")"
command_note "curl -X POST -H 'Content-Type: application/json' -d '{\"assignment\":\"$APP_RESERVED\",\"idempotencyKey\":\"hf-lab-app-reserved\"}' http://$LOOPBACK_HOST:$PORT/v1/cognitive/observe"
observe "$PORT" "hf-lab-app-reserved" "$APP_RESERVED" app-reserved
code="$(cat "$PRIV/app-reserved.status")"
# The ordinary packaged process has no evidence and therefore no durable version of the model, so
# the prediction-only path FAILS CLOSED: the route answers, and it answers a refusal. This is the
# unchanged ordinary behaviour, and it is asserted as such rather than as a success.
if [ "$code" = "409" ] && grep -q '"status":"REFUSED"' "$PRIV/app-reserved.body" 2>/dev/null; then
  pass "the ordinary process FAILS CLOSED on the reserved corner (HTTP $code, status REFUSED)"
else
  fail "the ordinary process answered HTTP '$code' with body '$(head -c "$RESPONSE_PREVIEW_BYTES" "$PRIV/app-reserved.body" 2>/dev/null)'"
fi
after_probes="$(sql "$APP_DB" "select count(*) from cognitive_probe_execution")"
after_predictions="$(sql "$APP_DB" "select count(*) from cognitive_prediction")"
if [ "$before_probes" = "$after_probes" ]; then
  pass "no probe was spent answering the reserved corner"
else
  fail "a probe was spent answering the reserved corner ($before_probes -> $after_probes)"
fi
if [ "$before_predictions" = "$after_predictions" ]; then
  pass "the refusal wrote NO prediction audit row"
else
  fail "a prediction audit row was written by the refusal ($before_predictions -> $after_predictions)"
fi
kill_app
if [ "${KILL_STATUS:-0}" = "$SIGKILL_EXIT" ]; then
  pass "the ordinary process ended with a real SIGKILL (status $SIGKILL_EXIT)"
else
  fail "the ordinary process kill status was '${KILL_STATUS:-none}'"
fi

# ── the laboratory artifact ──────────────────────────────────────────────────

head1 "the segregated laboratory artifact"
mkdir -p "$PRIV/laboratory"
command_note "javac -cp \"\$APP_CLASSPATH\" -d $PRIV/laboratory $LAB_SOURCE $WITNESS_SOURCE"
if javac -nowarn -cp "$APP_CLASSPATH" -d "$PRIV/laboratory" "$LAB_SOURCE" "$WITNESS_SOURCE" \
    >"$PRIV/javac.log" 2>&1; then
  pass "the laboratory and the approved research witness compiled against the application's own jars"
else
  fail "the laboratory did not compile (see $PRIV/javac.log)"
  tail -30 "$PRIV/javac.log"
  exit 1
fi

# ── the POSITIVE acquisition ─────────────────────────────────────────────────

head1 "the POSITIVE acquisition — the approved research witness, the packaged lifecycle"
if lab positive; then
  pass "the laboratory process ran the positive mode"
else
  fail "the positive mode failed (see $PRIV/lab-positive.log)"
  tail -30 "$PRIV/lab-positive.log"
fi
POS_DB="$PRIV/lab-positive.sqlite"
pos_required="$(jget "$PRIV/lab-positive.json" required.code)"
if [ "$pos_required" = "SERVED_CYCLE_CONFIRMATION_REQUIRED" ]; then
  pass "the cycle REQUIRED a confirmation before any promotion"
else
  fail "the cycle's code before acquisition was '$pos_required'"
fi
pos_commit="$(jget "$PRIV/lab-positive.json" commitment_state)"
note "the durable confirmation commitment: $pos_commit"
case "$pos_commit" in
  *"assignment="*"predictions="*) pass "the commitment names the assignment and the survivors' predictions" ;;
  *) fail "the commitment state is '$pos_commit'" ;;
esac
pos_acq="$(jget "$PRIV/lab-positive.json" boot1.acquisition_requests)"
pos_log="$(jget "$PRIV/lab-positive.json" boot1.acquisition_log)"
note "the lifecycle acquired: requests=$pos_acq log='$pos_log'"
if [ "${pos_acq:-0}" -gt 0 ] 2>/dev/null; then
  pass "the PACKAGED LIFECYCLE acquired the evidence through the ordinary served route"
else
  fail "the lifecycle spent '$pos_acq' acquisition request(s)"
fi
pos_cycle="$(jget "$PRIV/lab-positive.json" boot1.cycle_code)"
if [ "$pos_cycle" = "SERVED_CYCLE_PROMOTED" ]; then
  pass "the confirmation was followed by the PROMOTION ($pos_cycle)"
else
  fail "the cycle answered '$pos_cycle'"
fi
pos_disp="$(sql "$POS_DB" "select disposition from cognitive_world_model_revision where id='$LAB_MODEL' order by sequence desc limit 1")"
if [ "$pos_disp" = "HYPOTHESIS_FORMATION" ]; then
  pass "the version in force is the promoted successor (HYPOTHESIS_FORMATION)"
else
  fail "the version in force has disposition '$pos_disp'"
fi
pos_admitted="$(sql "$POS_DB" "select count(*) from occurrence_standing where standing='ADMITTED'")"
pos_att="$(sql "$POS_DB" "select count(*) from evidence_attestation")"
pos_src="$(sql "$POS_DB" "select distinct source_id from evidence_attestation")"
pos_domain="$(sql "$POS_DB" "select distinct failure_domain_id from evidence_attestation")"
pos_principal="$(sql "$POS_DB" "select distinct principal from evidence_attestation")"
note "positive: admitted=$pos_admitted attestations=$pos_att source=$pos_src domain=$pos_domain principal=$pos_principal"
if [ "$pos_admitted" != "0" ] && [ "${pos_admitted:0:5}" != "error" ]; then
  pass "the record holds independently ADMITTED occurrences ($pos_admitted)"
else
  fail "no occurrence stands ADMITTED ('$pos_admitted')"
fi
if [ "$pos_src" = "hf-witness-photodiode" ]; then
  pass "the attestations were written by the APPROVED research witness (hf-witness-photodiode)"
else
  fail "the attestation source is '$pos_src'"
fi
if [ "$pos_domain" = "hf-independent-photodiode" ]; then
  pass "the witness declared its own failure domain, apart from the primary channel"
else
  fail "the attestation failure domain is '$pos_domain'"
fi
if [ "$pos_principal" = "local" ]; then
  pass "the measurements were made under the existing server-side principal (local)"
else
  fail "the attestation principal is '$pos_principal'"
fi

# ── the FAIL-CLOSED controls ─────────────────────────────────────────────────

head1 "the FAIL-CLOSED controls"
for mode in witness-fail witness-ambiguous shared-domain unauthorized-principal no-witness; do
  if lab "$mode"; then
    note "$mode: the laboratory process ran"
  else
    fail "$mode: the laboratory process failed (see $PRIV/lab-$mode.log)"
  fi
  db="$PRIV/lab-$mode.sqlite"
  admitted="$(sql "$db" "select count(*) from occurrence_standing where standing='ADMITTED'")"
  promoted="$(sql "$db" "select count(*) from cognitive_world_model_revision where id='$LAB_MODEL' and disposition='HYPOTHESIS_FORMATION'")"
  cycle="$(jget "$PRIV/lab-$mode.json" boot1.cycle_code)"
  note "$mode: admitted=$admitted promoted=$promoted cycle=$cycle"
  if [ "$admitted" = "0" ] && [ "$promoted" = "0" ]; then
    pass "$mode: NOTHING was admitted and NOTHING was promoted"
  else
    fail "$mode: admitted='$admitted' promoted='$promoted'"
  fi
done

# the contradiction control — the witness's own table disagrees with the world
head1 "the CONTRADICTION control — the witness's table disagrees with the world"
if lab contradiction; then
  note "contradiction: the laboratory process ran"
else
  fail "contradiction: the laboratory process failed (see $PRIV/lab-contradiction.log)"
fi
CON_DB="$PRIV/lab-contradiction.sqlite"
con_cycle="$(jget "$PRIV/lab-contradiction.json" boot1.cycle_code)"
con_acq="$(jget "$PRIV/lab-contradiction.json" boot1.acquisition_requests)"
con_promoted="$(sql "$CON_DB" "select count(*) from cognitive_world_model_revision where id='$LAB_MODEL' and disposition='HYPOTHESIS_FORMATION'")"
con_rejected="$(sql "$CON_DB" "select count(*) from occurrence_standing where standing='REJECTED'")"
note "contradiction: cycle=$con_cycle requests=$con_acq promoted=$con_promoted rejected=$con_rejected"
if [ "$con_promoted" = "0" ]; then
  pass "a contradicting witness promotes NOTHING"
else
  fail "a contradicting witness promoted '$con_promoted' successor(s)"
fi
if [ "$con_rejected" != "0" ] && [ "${con_rejected:0:5}" != "error" ]; then
  pass "the occurrence at the confirmation corner stands REJECTED ($con_rejected)"
else
  fail "no occurrence stands REJECTED ('$con_rejected')"
fi
con_reason="$(sql "$CON_DB" "select reason from occurrence_standing where standing='REJECTED' limit 1")"
note "the rejection reason: $con_reason"
if [ "${con_acq:-0}" -gt 0 ] 2>/dev/null; then
  pass "the lifecycle's acquisition stayed BOUNDED ($con_acq served request(s)) and settled nothing"
else
  fail "the lifecycle spent '$con_acq' acquisition request(s)"
fi

# ── the ACTUAL EXECUTION COUNTS, per scenario ────────────────────────────────
# The retained evidence of an earlier run measured NINE probes against a budget of EIGHT in the
# contradiction scenario. Every scenario is therefore measured here on the counts themselves —
# the owner's declared budget, the durable probe-execution rows and the world instrument's own
# counter — and the budget is asserted, not inferred from the lifecycle's log.

head1 "the ACTUAL EXECUTION COUNTS, per scenario"
DECLARED_BUDGET="${LAB_SCOPE##*budget=}"
for mode in positive witness-fail witness-ambiguous shared-domain unauthorized-principal \
    no-witness contradiction; do
  json="$PRIV/lab-$mode.json"
  budget="$(jget "$json" probe_budget)"
  executions="$(jget "$json" probe_executions)"
  world_probes="$(jget "$json" world_probes)"
  attempts="$(jget "$json" attempts_after_commitment)"
  remaining="$(jget "$json" budget_remaining)"
  note "$mode: budget=$budget probe_executions=$executions world_probes=$world_probes attempts_after_commitment=$attempts budget_remaining=$remaining"
  if [ "$budget" = "$DECLARED_BUDGET" ]; then
    pass "$mode: the owner's declared probe budget is measured from the durable scope ($budget)"
  else
    fail "$mode: the declared probe budget is '$budget', the harness declares '$DECLARED_BUDGET'"
  fi
  case "$executions" in
    ''|*[!0-9]*) fail "$mode: the durable probe-execution count is '$executions'" ;;
    *)
      if [ "$executions" -le "$budget" ]; then
        pass "$mode: the durable probe executions ($executions) stay within the budget ($budget)"
      else
        fail "$mode: $executions durable probe execution(s) exceed the budget of $budget"
      fi ;;
  esac
  case "$world_probes" in
    ''|*[!0-9]*) fail "$mode: the world's own probe count is '$world_probes'" ;;
    *)
      if [ "$world_probes" -le "$budget" ]; then
        pass "$mode: the world was asked $world_probes time(s), within the budget ($budget)"
      else
        fail "$mode: the world was asked $world_probes time(s), over the budget of $budget"
      fi ;;
  esac
done

# ── a REFUSED WITNESS is not an ADMITTED CONTRADICTION ───────────────────────

head1 "a REFUSED WITNESS is not an ADMITTED CONTRADICTION"
unauth_att="$(jget "$PRIV/lab-unauthorized-principal.json" attestations)"
unauth_refused="$(jget "$PRIV/lab-unauthorized-principal.json" witness_submission_refused)"
unauth_contradiction="$(jget "$PRIV/lab-unauthorized-principal.json" contradiction_admitted)"
unauth_rejected="$(jget "$PRIV/lab-unauthorized-principal.json" standings.REJECTED)"
note "unauthorized-principal: attestations=$unauth_att refused=$unauth_refused contradiction_admitted=$unauth_contradiction rejected=$unauth_rejected"
if [ "$unauth_att" = "0" ] && [ "$unauth_refused" = "true" ] \
  && [ "$unauth_contradiction" = "false" ] && [ "${unauth_rejected:-0}" = "0" ]; then
  pass "unauthorized-principal: the witness submission was REFUSED — nothing was written and nothing stands REJECTED"
else
  fail "unauthorized-principal: attestations='$unauth_att' refused='$unauth_refused' contradiction='$unauth_contradiction' rejected='$unauth_rejected'"
fi

nw_att="$(jget "$PRIV/lab-no-witness.json" attestations)"
nw_refused="$(jget "$PRIV/lab-no-witness.json" witness_submission_refused)"
nw_contradiction="$(jget "$PRIV/lab-no-witness.json" contradiction_admitted)"
nw_none="$(jget "$PRIV/lab-no-witness.json" standings.NONE)"
note "no-witness: attestations=$nw_att refused=$nw_refused contradiction_admitted=$nw_contradiction standings.NONE=$nw_none"
if [ "$nw_att" = "0" ] && [ "$nw_refused" = "false" ] && [ "$nw_contradiction" = "false" ]; then
  pass "no-witness: no channel exists, so nothing was SUBMITTED, nothing was written and nothing stands REJECTED"
else
  fail "no-witness: attestations='$nw_att' refused='$nw_refused' contradiction='$nw_contradiction'"
fi

con_contradicted="$(jget "$PRIV/lab-contradiction.json" attestation_outcomes.CONTRADICTED)"
con_rejected_standing="$(jget "$PRIV/lab-contradiction.json" standings.REJECTED)"
con_admitted="$(jget "$PRIV/lab-contradiction.json" contradiction_admitted)"
con_refused="$(jget "$PRIV/lab-contradiction.json" witness_submission_refused)"
note "contradiction: CONTRADICTED=$con_contradicted REJECTED=$con_rejected_standing contradiction_admitted=$con_admitted refused=$con_refused"
if [ "${con_contradicted:-0}" -gt 0 ] 2>/dev/null && [ "${con_rejected_standing:-0}" -gt 0 ] 2>/dev/null \
  && [ "$con_admitted" = "true" ] && [ "$con_refused" = "false" ]; then
  pass "contradiction: the measurement was WRITTEN and it refutes the occurrence — an ADMITTED CONTRADICTION, not a refused witness"
else
  fail "contradiction: CONTRADICTED='$con_contradicted' REJECTED='$con_rejected_standing' admitted='$con_admitted' refused='$con_refused'"
fi

for mode in witness-fail witness-ambiguous; do
  absent="$(jget "$PRIV/lab-$mode.json" evidence_absent)"
  rejected="$(jget "$PRIV/lab-$mode.json" standings.REJECTED)"
  att="$(jget "$PRIV/lab-$mode.json" attestations)"
  note "$mode: attestations=$att evidence_absent=$absent rejected=${rejected:-0}"
  if [ "$absent" = "true" ] && [ "${rejected:-0}" = "0" ] && [ "${att:-0}" -gt 0 ] 2>/dev/null; then
    pass "$mode: a measurement that settles nothing is the ABSENCE of evidence, not a contradiction"
  else
    fail "$mode: evidence_absent='$absent' rejected='${rejected:-0}' attestations='$att'"
  fi
done

shared_confirmed="$(jget "$PRIV/lab-shared-domain.json" attestation_outcomes.CONFIRMED)"
shared_admitted="$(jget "$PRIV/lab-shared-domain.json" standings.ADMITTED)"
note "shared-domain: CONFIRMED=$shared_confirmed ADMITTED=${shared_admitted:-0}"
if [ "${shared_confirmed:-0}" -gt 0 ] 2>/dev/null && [ "${shared_admitted:-0}" = "0" ]; then
  pass "shared-domain: the measurement AGREED and the policy still admitted nothing — agreement in a shared failure domain is not independence"
else
  fail "shared-domain: CONFIRMED='$shared_confirmed' ADMITTED='$shared_admitted'"
fi

# ── the witness's failure model, measured ────────────────────────────────────

head1 "the witness's FAILURE MODEL, measured"
witness_class="$(jget "$PRIV/lab-positive.json" witness_class)"
note "the witness class: $witness_class"
if [ "$witness_class" = "io.matrix.crj.hf.HfIndependentWitness" ]; then
  pass "the channel is the APPROVED research witness, not a new one"
else
  fail "the channel is '$witness_class'"
fi
pos_world="$(jget "$PRIV/lab-positive.json" world_answer_at_confirmation)"
pos_witness="$(jget "$PRIV/lab-positive.json" witness_answer_at_confirmation)"
con_world="$(jget "$PRIV/lab-contradiction.json" world_answer_at_confirmation)"
con_witness="$(jget "$PRIV/lab-contradiction.json" witness_answer_at_confirmation)"
note "positive: world=$pos_world witness=$pos_witness | contradiction: world=$con_world witness=$con_witness"
if [ "$pos_world" = "$pos_witness" ] && [ "$con_world" != "$con_witness" ]; then
  pass "the approved witness CAN contradict: its verdict follows its OWN table, not the world's"
else
  fail "the witness's answers did not follow its own table (pos $pos_world/$pos_witness, con $con_world/$con_witness)"
fi
note "the laboratory supplies BOTH the world's table and the witness's table, so the measured"
note "independence is a property of this laboratory and not of the class; the policy checks the"
note "DECLARED failure domain strings only."

# ── the artifact is still unchanged ──────────────────────────────────────────

head1 "the ordinary packaged artifact, after the laboratory"
JAR_AFTER="$(sha256sum "$JAR" | cut -d' ' -f1)"
if [ "$JAR_BEFORE" = "$JAR_AFTER" ]; then
  pass "the packaged run jar is byte-identical before and after ($JAR_AFTER)"
else
  fail "the packaged run jar changed ($JAR_BEFORE -> $JAR_AFTER)"
fi
if artifact_is_clean; then
  pass "the ordinary packaged artifact still contains no laboratory, no witness and no injector"
else
  fail "the ordinary packaged artifact now contains a laboratory or a witness class"
fi

head1 "the result"
printf '  checks: %s, failures: %s\n' "$CHECKS" "$FAILURES"
printf '%s\n' "$COMMANDS" >"$PRIV/COMMANDS.txt"
if [ "${HF_KEEP:-0}" = "1" ]; then
  printf 'the exact commands: %s/COMMANDS.txt\n' "$PRIV"
  printf 'the laboratory reports: %s/lab-*.json\n' "$PRIV"
fi
[ "$FAILURES" -eq 0 ] || exit 1
exit 0
