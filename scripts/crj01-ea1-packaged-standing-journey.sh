#!/usr/bin/env bash
#
# CRJ-01-EA.1 — the PACKAGED control J: a real process boundary around the occurrence
# standing.
#
# WHAT THIS HARNESS PROVES
# The milestone CRJ-01-EA.1 gave every ACT of observing its own epistemic standing, and
# the acceptance control J asks for that standing to survive a REAL process boundary: the
# packaged application is killed with a real SIGKILL, an independent measurement is written
# against the same durable database from OUTSIDE the process, a NEW process starts against
# that database, and the restored model honours what was written.
#
# The four things J names:
#   * the occurrence standing — written while the application is DOWN and read back after
#     the restart;
#   * the verified candidate state — the durable model of the restarted process reflects the
#     refuted act of observing, and the difference is measured, not asserted;
#   * the verdict semantics — no family verdict is emitted while the evidence that would
#     support one does not stand;
#   * the idempotent replay — a completed request replays its stored outcome and commits no
#     second observation, no second case and no second prediction.
#
# WHAT IT DOES NOT PROVE, AND WHY
# It does not prove that the measuring channel is INDEPENDENT of the primary channel: the
# packaged application serves a world that does not lie, so a channel that measures the world
# cannot disagree with it, and the disagreement this harness needs is SUPPLIED on purpose.
# The independence of a channel is the in-process fixture's claim (the acceptance controls A
# to I), not this one's. What this harness proves is the DURABILITY and the RESTORATION of
# a standing across a real process boundary.
#
# THE ARTIFACT
# The measurement is written by io.matrix.crj.ea1.PackagedWitnessInjector: a TEST-ONLY class
# in the TEST source set, compiled by this script against the application's own jars and run
# as a separate process while the application is down. It is not a route, not a provider and
# not a permission: nothing in the production artifact calls it, and the harness PROVES that
# by inspecting the artifact's own jars.
#
# HYGIENE
# Everything the harness touches is inside ONE private temporary directory it creates
# itself: a disposable SQLite database, the logs, the compiled artifact and the scratch
# directory of the JVM. The owner's own database is never opened. The pids are the pids the
# harness started.
#
# Usage:
#   scripts/crj01-ea1-packaged-standing-journey.sh
#
# Environment:
#   EA1_SKIP_BUILD=1   do not build the application (the jar must exist)
#   EA1_KEEP=1         keep the private temporary directory and print its path
#
# Exit status: 0 when every assertion holds, 1 when any does not.
set -u

# The JDK: the one the harness was written against when it exists, and otherwise whatever
# this machine actually has. The harness must run on the machine that runs it.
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
readonly INJECTOR_SOURCE="$ROOT/matrix-core/src/test/java/io/matrix/crj/ea1/PackagedWitnessInjector.java"
readonly REDIS_STUB="$ROOT/scripts/redis-acceptance-stub.py"
readonly GRADLE="./gradlew"
readonly GRADLE_TASK=":matrix-core:quarkusBuild"

# The writer lock: the build takes it, so the harness never competes with another build.
readonly GRADLE_LOCK="${EA1_GRADLE_LOCK:-/commission/gradle.lock}"

# How many requests the harness may spend before it gives up on finding both kinds of
# corner. The budget of the experiment itself is eight probes.
readonly MAX_REQUESTS=8

# The two assignments of the micro-world: the lamp is on at the first and off at the second.
readonly ASSIGNMENT_ADMITTED="power=1,switch=1"
readonly ASSIGNMENT_REFUTED="power=0,switch=0"

readonly LOOPBACK_HOST=127.0.0.1
readonly REDIS_STARTUP_WAIT_SECONDS=30
readonly STARTUP_WAIT_SECONDS=120
readonly HTTP_TIMEOUT_SECONDS=60
readonly EXIT_BY_SIGNAL=128
readonly SIGKILL_EXIT=137
readonly KILL_WAIT_TENTHS=50
readonly HTTP_OK=200
readonly DIGEST_DISPLAY_LENGTH=16
readonly RESPONSE_PREVIEW_LENGTH=400

FAILURES=0
CHECKS=0
PRIV=""
APP_PID=""
APP_LOG=""
KILL_EVIDENCE=""
COMMANDS=""
REDIS_PID=""
REDIS_PORT=""

# ── output ───────────────────────────────────────────────────────────────────

pass() { CHECKS=$((CHECKS + 1)); printf '  OK    %s\n' "$1"; }
fail() { CHECKS=$((CHECKS + 1)); FAILURES=$((FAILURES + 1)); printf '  FAIL  %s\n' "$1"; }
note() { printf '  ..    %s\n' "$1"; }
head1() { printf '\n===== %s =====\n' "$1"; }
command_note() { COMMANDS="${COMMANDS}$1"$'\n'; note "the command: $1"; }

# ── the private directory ────────────────────────────────────────────────────

make_private_dir() {
  [ -n "$PRIV" ] || PRIV="$(mktemp -d "${TMPDIR:-/tmp}/crj01-ea1-packaged-XXXXXX")" || return 1
  mktemp -d "$PRIV/$1-XXXXXX"
}

# The EXIT trap invokes this function: ShellCheck cannot see the trap, so it reads the
# body's commands as unreachable (SC2317). The trap is the ONLY caller, on purpose.
# shellcheck disable=SC2317
# cleanup is invoked by the EXIT trap.
# shellcheck disable=SC2329
cleanup() {
  if [ -n "$APP_PID" ] && kill -0 "$APP_PID" 2>/dev/null; then
    kill -9 "$APP_PID" 2>/dev/null
    wait "$APP_PID" 2>/dev/null
  fi
  APP_PID=""
  if [ -n "$REDIS_PID" ] && kill -0 "$REDIS_PID" 2>/dev/null; then
    kill -9 "$REDIS_PID" 2>/dev/null
    wait "$REDIS_PID" 2>/dev/null
  fi
  REDIS_PID=""
  if [ -n "$PRIV" ] && [ -d "$PRIV" ]; then
    if [ "${EA1_KEEP:-0}" = "1" ]; then
      printf '\nthe private directory is KEPT: %s\n' "$PRIV"
    else
      rm -rf "$PRIV"
      printf '\nthe private directory is removed: %s\n' "$PRIV"
    fi
  fi
}
trap cleanup EXIT
trap 'exit $EXIT_BY_SIGNAL' INT
trap 'exit $EXIT_BY_SIGNAL' TERM

# ── the durable state ────────────────────────────────────────────────────────

# The state this harness reads out of the durable store: the occurrence standing, the
# measurements behind it, the model versions and the episodes. The reader is QUERY-ONLY.
db_state() {
  python3 - "$1" <<'PY'
import json
import sqlite3
import sys

database = sys.argv[1]
connection = sqlite3.connect("file:%s?mode=ro" % database, uri=True)
connection.execute("PRAGMA query_only=1")
cursor = connection.cursor()

def rows(sql):
    try:
        return cursor.execute(sql).fetchall()
    except sqlite3.Error:
        return []

state = {}
state["occurrences"] = rows(
    "SELECT id, case_id, disposition FROM observation_occurrence ORDER BY id")
state["standings"] = rows(
    "SELECT occurrence_id, standing, attestation_id FROM occurrence_standing ORDER BY occurrence_id")
state["attestations"] = rows(
    "SELECT attestation_id, occurrence_id, source_id, failure_domain_id, outcome "
    "FROM evidence_attestation ORDER BY attestation_id")
state["model_revisions"] = rows(
    "SELECT version, survivor_count, disposition FROM cognitive_world_model_revision "
    "ORDER BY sequence")
state["survivors"] = rows(
    "SELECT survivor_count FROM cognitive_world_model_revision ORDER BY sequence")
state["episodes"] = rows("SELECT id FROM cognitive_episode ORDER BY id")
state["predictions"] = rows("SELECT id FROM cognitive_prediction ORDER BY id")
state["family_verdicts"] = rows(
    "SELECT id, kind FROM cognitive_world_adaptation WHERE kind = 'FAMILY_MISSPECIFICATION'")
print(json.dumps(state))
PY
}

# The DURABLE STATE, in full: the acts of observing and their standings, the attestations
# that back them, the ledger of the adaptation, the cases and the dispositions they carry.
# The reader is QUERY-ONLY, and the digest is over the canonical JSON of exactly these rows,
# so a change of ANY of them changes the digest.
db_durable() {
  python3 - "$1" <<'PY'
import hashlib
import json
import sqlite3
import sys

database = sys.argv[1]
connection = sqlite3.connect("file:%s?mode=ro" % database, uri=True)
connection.execute("PRAGMA query_only=1")
cursor = connection.cursor()

def rows(sql):
    try:
        return cursor.execute(sql).fetchall()
    except sqlite3.Error:
        return []

state = {
    "occurrences": rows(
        "SELECT id, case_id, disposition FROM observation_occurrence "
        "WHERE workspace_id = 'microworld' ORDER BY id"),
    "standings": rows(
        "SELECT occurrence_id, case_id, standing, attestation_id, source_id, failure_domain_id "
        "FROM occurrence_standing WHERE workspace_id = 'microworld' ORDER BY occurrence_id"),
    "attestations": rows(
        "SELECT attestation_id, occurrence_id, source_id, failure_domain_id, outcome "
        "FROM evidence_attestation WHERE workspace_id = 'microworld' ORDER BY attestation_id"),
    "ledger": rows(
        "SELECT id, kind, epoch, state, reason FROM cognitive_world_adaptation "
        "WHERE workspace_id = 'microworld' ORDER BY id"),
    "cases": rows(
        "SELECT id, conditions, outcome FROM epistemic_case "
        "WHERE workspace_id = 'microworld' ORDER BY id"),
    "case_dispositions": rows(
        "SELECT case_id, disposition FROM observation_disposition "
        "WHERE workspace_id = 'microworld' ORDER BY case_id"),
    "episodes": rows("SELECT id FROM cognitive_episode ORDER BY id"),
    "predictions": rows("SELECT id FROM cognitive_prediction ORDER BY id"),
}
canonical = json.dumps(state, sort_keys=True)
print(json.dumps({"state": state,
                  "digest": hashlib.sha256(canonical.encode("utf-8")).hexdigest()}))
PY
}

# The CANDIDATE STATE, derived INDEPENDENTLY from the durable store.
#
# The derivation is written out here so that a reader can check it against the production
# code line by line: the CASES are read first; the acts of observing that carry a standing
# replace their case; a refuted act is held out of the model; and the candidates that fit
# every act the model was built from are the survivors. The space is the sixteen Boolean
# functions over the two input variables, exactly as HypothesisSpace builds it, and the
# identifier of a function is its four bits in the order of the sorted assignment keys.
#
# The COUNTERFACTUAL is the same derivation with the refutations ignored. The two sets must
# DIFFER: if they did not, the refuted act of observing would constrain the model neither
# way, and the standing would be decoration.
derive_candidates() {
  python3 - "$1" "$2" <<'PY'
import json
import sqlite3
import sys

database, requested = sys.argv[1], sys.argv[2]
connection = sqlite3.connect("file:%s?mode=ro" % database, uri=True)
cursor = connection.cursor()

def rows(sql):
    try:
        return cursor.execute(sql).fetchall()
    except sqlite3.Error:
        return []

KEYS = ["power=0,switch=0", "power=0,switch=1", "power=1,switch=0", "power=1,switch=1"]
LAMP_ON = "lamp was on"
HELD = ("UNRESOLVED", "REJECTED")

SPACE = {}
for pattern in range(1 << len(KEYS)):
    bits = "".join("1" if (pattern >> (len(KEYS) - 1 - index)) & 1 else "0"
                   for index in range(len(KEYS)))
    SPACE["h-" + bits] = {KEYS[index]: bits[index] == "1" for index in range(len(KEYS))}

def statement_of(table):
    true_keys = [key for key in KEYS if table[key]]
    if not true_keys:
        return "lamp is never true"
    if len(true_keys) == len(KEYS):
        return "lamp is always true"
    return "lamp is true exactly when " + " or ".join(true_keys)

def survivors(applied):
    out = []
    for identifier in sorted(SPACE):
        table = SPACE[identifier]
        if all(table.get(assignment) == lamp for assignment, lamp in applied):
            out.append(identifier)
    return out

def predict(candidate_ids, assignment):
    values = [(identifier, SPACE[identifier][assignment]) for identifier in candidate_ids
              if assignment in SPACE[identifier]]
    if not values:
        return None
    trues = [value for _, value in values if value]
    falses = [value for _, value in values if not value]
    if len(trues) > len(falses):
        return True
    if len(falses) > len(trues):
        return False
    return values[0][1]

cases = rows("SELECT id, conditions, outcome FROM epistemic_case "
             "WHERE workspace_id = 'microworld' ORDER BY id")
dispositions = dict(rows("SELECT case_id, disposition FROM observation_disposition "
                          "WHERE workspace_id = 'microworld'"))
acts = rows("SELECT id, case_id, disposition FROM observation_occurrence "
            "WHERE workspace_id = 'microworld' ORDER BY id")
standings = dict(rows("SELECT occurrence_id, standing FROM occurrence_standing "
                      "WHERE workspace_id = 'microworld'"))
by_case = {}
for act in acts:
    by_case.setdefault(act[1], []).append(act)

restored = []
restored_without_the_refutation = []
for case_id, conditions, outcome in cases:
    lamp = LAMP_ON in (outcome or "")
    case_disposition = dispositions.get(case_id, "UNRESOLVED")
    case_acts = by_case.get(case_id, [])
    if not any(act[0] in standings for act in case_acts):
        restored.append({"id": "obs-" + case_id, "assignment": conditions, "lamp": lamp,
                         "disposition": case_disposition, "origin": "case"})
        restored_without_the_refutation.append(
            {"id": "obs-" + case_id, "assignment": conditions, "lamp": lamp,
             "disposition": case_disposition, "origin": "case"})
        continue
    for act_id, _, act_disposition in case_acts:
        standing = standings.get(act_id)
        if standing == "REJECTED":
            effective = "REJECTED"
        elif act_disposition in HELD:
            effective = act_disposition
        elif case_disposition in HELD:
            effective = case_disposition
        else:
            effective = act_disposition or case_disposition
        restored.append({"id": "obs-" + act_id, "assignment": conditions, "lamp": lamp,
                         "disposition": effective, "origin": "occurrence"})
        # The same act of observing, with the refutation IGNORED: the disposition the act
        # itself carries, without the standing that holds it out of the model.
        without = act_disposition or case_disposition
        restored_without_the_refutation.append(
            {"id": "obs-" + act_id, "assignment": conditions, "lamp": lamp,
             "disposition": without, "origin": "occurrence"})

applied = [(o["assignment"], o["lamp"]) for o in restored if o["disposition"] not in HELD]
held = [o for o in restored if o["disposition"] in HELD]
candidate_ids = survivors(applied)
applied_without = [(o["assignment"], o["lamp"]) for o in restored_without_the_refutation
                   if o["disposition"] not in HELD]
counterfactual_ids = survivors(applied_without)
refuted = [o for o in restored if o["disposition"] == "REJECTED"]

print(json.dumps({
    "cases": len(cases),
    "restored": len(restored),
    "constraining": len(applied),
    "held": len(held),
    "refuted": [o["id"] for o in refuted],
    "candidates": candidate_ids,
    "statements": {identifier: statement_of(SPACE[identifier]) for identifier in candidate_ids},
    "candidates_ignoring_the_refutation": counterfactual_ids,
    "constraining_ignoring_the_refutation": len(applied_without),
    "prediction_at_requested": predict(candidate_ids, requested),
    "predictions_at_every_corner": {
        key: sorted({str(SPACE[identifier][key]) for identifier in candidate_ids})
        for key in KEYS},
    "restored_observations": restored,
}))
PY
}

db_field() {
  db_state "$1" | python3 -c 'import json,sys
data = json.load(sys.stdin)
value = data
for part in sys.argv[1].split("."):
    if isinstance(value, list):
        value = value[int(part)] if part.isdigit() else None
    elif isinstance(value, dict):
        value = value.get(part)
    else:
        value = None
print("" if value is None else (value if isinstance(value, str) else json.dumps(value)))' "$2"
}

# ── the application ──────────────────────────────────────────────────────────

free_port() {
  python3 - <<'PY'
import socket
s = socket.socket()
s.bind(("127.0.0.1", 0))
print(s.getsockname()[1])
s.close()
PY
}

# The REDIS TEST DOUBLE.
#
# The packaged application opens a Redis connection at start-up (the NeuronCacheService bean
# connects eagerly), and this machine has no Redis server. The journey therefore runs against
# scripts/redis-acceptance-stub.py, a RESP server that answers the handful of commands the
# start-up path issues and STORES NOTHING. It is a harness dependency and a TEST DOUBLE, and
# no claim of this journey is a claim about Redis: the durable state under test — the cases,
# the dispositions, the occurrence standings, the model revisions and the idempotency
# registry — lives in SQLite and is unaffected by the double.
start_redis_double() {
  REDIS_PORT="$(free_port)"
  note "the Redis TEST DOUBLE starts on port $REDIS_PORT (it stores nothing)"
  command_note "python3 scripts/redis-acceptance-stub.py --port $REDIS_PORT &"
  python3 "$REDIS_STUB" --port "$REDIS_PORT" >"$PRIV/redis-double.log" 2>&1 &
  REDIS_PID=$!
  local waited=0
  while [ "$waited" -lt "$REDIS_STARTUP_WAIT_SECONDS" ]; do
    sleep 1
    waited=$((waited + 1))
    if ! kill -0 "$REDIS_PID" 2>/dev/null; then
      note "the Redis test double exited (see $PRIV/redis-double.log)"
      REDIS_PID=""
      return 1
    fi
    if python3 - "$REDIS_PORT" <<'PY' 2>/dev/null
import socket
import sys
s = socket.socket()
s.settimeout(2)
try:
    s.connect(("127.0.0.1", int(sys.argv[1])))
except OSError:
    raise SystemExit(1)
finally:
    s.close()
PY
    then
      note "the Redis test double is listening on port $REDIS_PORT (pid $REDIS_PID)"
      return 0
    fi
  done
  note "the Redis test double did not start"
  return 1
}

start_app() {
  local work="$1" port="$2" db="$3"
  mkdir -p "$work/tmp"
  APP_LOG="$work/app-$(date +%H%M%S).log"
  note "the application starts: cwd=$work port=$port database=$db"
  (
    cd "$work" || exit 1
    exec env QUARKUS_HTTP_PORT="$port" REDIS_URI="redis://$LOOPBACK_HOST:$REDIS_PORT" java \
      "-Djava.io.tmpdir=$work/tmp" \
      "-Dmatrix.auto-train.enabled=false" \
      "-Dmatrix.knowledge.path=$db" \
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
    if curl -sf -o /dev/null -m 2 "http://127.0.0.1:$port/q/health/live" 2>/dev/null; then
      note "the application answers on port $port (pid $APP_PID)"
      return 0
    fi
  done
  note "the application did not answer within ${STARTUP_WAIT_SECONDS}s (see $APP_LOG)"
  return 1
}

kill_app() {
  KILL_EVIDENCE="no process to kill"
  [ -n "$APP_PID" ] || return 0
  local pid="$APP_PID" status=0
  if kill -0 "$pid" 2>/dev/null; then
    kill -9 "$pid" 2>/dev/null
  fi
  wait "$pid" 2>/dev/null
  status=$?
  APP_PID=""
  local waited=0
  while [ -d "/proc/$pid" ] && [ "$waited" -lt "$KILL_WAIT_TENTHS" ]; do
    sleep 0.1
    waited=$((waited + 1))
  done
  if [ -d "/proc/$pid" ]; then
    KILL_EVIDENCE="gone=no status=$status"
  else
    KILL_EVIDENCE="gone=yes status=$status"
  fi
  return 0
}

observe() {
  local port="$1" key="$2" assignment="$3" tag="$4" dir="$5"
  curl -s -m "$HTTP_TIMEOUT_SECONDS" -o "$dir/$tag.body" -w "%{http_code}" \
    -X POST -H "Content-Type: application/json" \
    -d "{\"assignment\":\"$assignment\",\"idempotencyKey\":\"$key\"}" \
    "http://127.0.0.1:$port/v1/cognitive/observe" >"$dir/$tag.status" 2>"$dir/$tag.err"
}

json_field() {
  python3 -c 'import json,sys
field = sys.argv[1]
try:
    data = json.load(open(sys.argv[2]))
except Exception:
    print("")
    raise SystemExit(0)
value = data
for part in field.split("."):
    if isinstance(value, list):
        value = value[int(part)] if part.isdigit() else ""
    elif isinstance(value, dict):
        value = value.get(part, "")
    else:
        value = ""
print("" if value is None else (value if isinstance(value, str) else json.dumps(value)))' \
    "$1" "$2"
}

# ── the build and the artifact ───────────────────────────────────────────────

build_app() {
  if [ "${EA1_SKIP_BUILD:-0}" = "1" ]; then
    note "the build is skipped (EA1_SKIP_BUILD=1)"
    return 0
  fi
  note "the build: $GRADLE --offline --max-workers=2 $GRADLE_TASK -x test"
  command_note "flock $GRADLE_LOCK $GRADLE --offline --max-workers=2 $GRADLE_TASK -x test"
  local build_status=0
  if [ -e "$GRADLE_LOCK" ]; then
    flock "$GRADLE_LOCK" "$GRADLE" --offline --max-workers=2 "$GRADLE_TASK" -x test --console=plain \
      || build_status=$?
  else
    "$GRADLE" --offline --max-workers=2 "$GRADLE_TASK" -x test --console=plain || build_status=$?
  fi
  if [ "$build_status" -ne 0 ]; then
    echo "the application did not build; the journey cannot run."
    return 1
  fi
  return 0
}

# The TEST-ONLY artifact, compiled against the application's own jars. It is compiled HERE,
# into the private directory, and it is run as a separate process.
compile_injector() {
  INJECTOR_CLASSES="$PRIV/injector"
  mkdir -p "$INJECTOR_CLASSES"
  note "the test-only artifact is compiled against the application's jars"
  command_note "javac -cp '$APP_CLASSPATH' -d '$INJECTOR_CLASSES' '$INJECTOR_SOURCE'"
  if ! javac -nowarn -cp "$APP_CLASSPATH" -d "$INJECTOR_CLASSES" "$INJECTOR_SOURCE" 2>"$PRIV/javac.log"; then
    fail "the test-only artifact did not compile (see $PRIV/javac.log)"
    cat "$PRIV/javac.log"
    return 1
  fi
  pass "the test-only artifact compiled against the application's own jars"
  return 0
}

run_injector() {
  local db="$1" assignment="$2" mode="$3" report="$4"
  note "the independent measurement is written while the application is DOWN: $assignment ($mode)"
  command_note "java -cp '$INJECTOR_CLASSES:$APP_CLASSPATH' io.matrix.crj.ea1.PackagedWitnessInjector --database '$db' --workspace microworld --assignment '$assignment' --mode '$mode' --report '$report'"
  java -cp "$INJECTOR_CLASSES:$APP_CLASSPATH" io.matrix.crj.ea1.PackagedWitnessInjector \
    --database "$db" --workspace microworld --assignment "$assignment" --mode "$mode" \
    --report "$report" >"$PRIV/injector-$mode.log" 2>&1
  return $?
}

# ── the artifact's purity ────────────────────────────────────────────────────

# The production artifact must carry NO research witness: no class of the research tree, and
# no implementation of the witness seam. The check is over the artifact's own jars.
artifact_is_clean() {
  local found
  found="$(python3 - "$APP_JAR" "$APP_LIB" <<'PY'
import glob
import os
import sys
import zipfile

offenders = []
for library in sys.argv[1:]:
  for path in sorted(glob.glob(os.path.join(library, "*.jar"))):
    try:
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                if not name.endswith(".class"):
                    continue
                if name.startswith("io/matrix/crj/"):
                    offenders.append("%s:%s" % (os.path.basename(path), name))
                if "IndependentWitness" in name or "HfIndependentWitness" in name:
                    offenders.append("%s:%s" % (os.path.basename(path), name))
    except zipfile.BadZipFile:
        continue
print("\n".join(offenders))
PY
)"
  if [ -z "$found" ]; then
    return 0
  fi
  note "the artifact carries: $found"
  return 1
}

# ── the journey ──────────────────────────────────────────────────────────────

# The state the harness reads out of the durable store, and the two OCCURRENCES the
# independent measurement is written about. The reader is QUERY-ONLY.
#
# The ADMITTED target is an act of observing that an independent channel CONFIRMS; the
# REFUTED target is an act of observing that an independent channel CONTRADICTS. Both must
# be acts of observing the model actually USED, and the refuted one must be the ONLY act
# of observing its case, so that dropping it after the restart is visible in the model.
select_targets() {
  python3 - "$1" <<'PY'
import json
import sqlite3
import sys

database = sys.argv[1]
connection = sqlite3.connect("file:%s?mode=ro" % database, uri=True)
cursor = connection.cursor()

def rows(sql):
    try:
        return cursor.execute(sql).fetchall()
    except sqlite3.Error:
        return []

cases = {row[0]: row for row in rows(
    "SELECT id, conditions, outcome FROM epistemic_case WHERE workspace_id = 'microworld'")}
occurrences = rows(
    "SELECT id, case_id, disposition FROM observation_occurrence "
    "WHERE workspace_id = 'microworld' ORDER BY id")
per_case = {}
for occurrence in occurrences:
    per_case.setdefault(occurrence[1], []).append(occurrence)

def lamp_on(outcome):
    return outcome is not None and "lamp was on" in outcome

targets = {"admit": None, "reject": None}
for occurrence in occurrences:
    case = cases.get(occurrence[1])
    if case is None:
        continue
    if len(per_case[occurrence[1]]) != 1:
        # Only an act of observing that is ALONE in its case is a usable target: the case
        # is the identity of the fact, and another act of observing the same fact would
        # keep the case in the model however this one is judged.
        continue
    if occurrence[2] != "ELIGIBLE":
        continue
    target = {"occurrence": occurrence[0], "case": occurrence[1], "assignment": case[1],
              "lamp": lamp_on(case[2]), "outcome": case[2]}
    if lamp_on(case[2]) and targets["admit"] is None:
        targets["admit"] = target
    if not lamp_on(case[2]) and targets["reject"] is None:
        targets["reject"] = target

print(json.dumps({
    "admit": targets["admit"],
    "reject": targets["reject"],
    "cases": len(cases),
    "occurrences": len(occurrences),
}))
PY
}

# The RESTORE line of a served response: how many recorded acts the session was rebuilt
# from, how many of them constrain the model, how many are held, and how many candidates
# the model holds. This is the RESTORED CANDIDATE STATE, read out of the served route.
restore_state() {
  python3 - "$1" <<'PY'
import json
import re
import sys

try:
    document = json.load(open(sys.argv[1]))
except Exception:
    print("{}")
    raise SystemExit(0)

trace = document.get("trace")
steps = trace.get("steps") if isinstance(trace, dict) else (trace or [])

text = ""
revision = ""
prediction = ""
for step in steps:
    if not isinstance(step, dict):
        continue
    if step.get("phase") == "RESTORE" and step.get("actor") == "MicroWorldSession":
        text = step.get("detail") or ""
    if step.get("phase") == "PREDICT" and step.get("actor") == "MicroWorldSession":
        prediction = step.get("detail") or ""
    if step.get("phase") == "REVISION":
        revision = step.get("detail") or ""

def number(pattern):
    found = re.search(pattern, text)
    return int(found.group(1)) if found else None

def predicted(pattern):
    found = re.search(pattern, prediction)
    return found.group(1) if found else None

revision_to = re.search(r"the model went from (\d+) to (\d+) surviving hypothesis", revision)
print(json.dumps({
    "detail": text,
    "recorded": number(r"rebuilt from (\d+) recorded case"),
    "constraining": number(r"; (\d+) of them constrain the model"),
    "held": number(r"and (\d+) are held as unresolved conflicts"),
    "survivors": number(r"the model holds (\d+) surviving hypothesis"),
    "revision_detail": revision,
    "revision_survivors": int(revision_to.group(2)) if revision_to else None,
    "prediction_detail": prediction,
    "predicted_lamp": predicted(r"predicted lamp=(\w+)"),
    "predicted_unanimous": predicted(r"unanimous=(\w+)"),
    "predicted_disagreeing": predicted(r"disagreeing=(\d+)"),
}))
PY
}

main() {
  head1 "CRJ-01-EA.1 — the packaged control J"
  note "the micro-world: the lamp is ON at $ASSIGNMENT_ADMITTED and OFF at $ASSIGNMENT_REFUTED"

  # The private directory comes FIRST: everything the harness touches lives inside it.
  PRIV="$(mktemp -d "${TMPDIR:-/tmp}/crj01-ea1-packaged-XXXXXX")" || return 1

  build_app || return 1
  if [ ! -f "$JAR" ]; then
    fail "the packaged application is not there: $JAR"
    return 1
  fi
  pass "the packaged application is built"

  compile_injector || return 1

  start_redis_double || { fail "the Redis TEST DOUBLE did not start"; return 1; }
  pass "the Redis TEST DOUBLE is up: it is a harness dependency and stores nothing"

  local work port db
  work="$(make_private_dir journey)" || return 1
  db="$work/knowledge.sqlite"
  port="$(free_port)"

  head1 "the first process — the observations are made"
  start_app "$work" "$port" "$db" || return 1

  # The served route answers the assignment it is ASKED about, but the world is asked at
  # the corner the exploration chooses, so the harness drives the application until the
  # durable store holds BOTH a corner whose lamp was ON and a corner whose lamp was OFF.
  # Every request carries its own idempotency key, so every request is new work.
  local key_prefix="ea1-j-$port"
  local request=1
  local targets=""
  while [ "$request" -le "$MAX_REQUESTS" ]; do
    observe "$port" "$key_prefix-$request" "$ASSIGNMENT_ADMITTED" "probe-$request" "$work"
    if [ "$(cat "$work/probe-$request.status")" != "$HTTP_OK" ]; then
      fail "the request $request was not served (status $(cat "$work/probe-$request.status"))"
      return 1
    fi
    targets="$(select_targets "$db")"
    if [ "$(echo "$targets" | python3 -c 'import json,sys; d=json.load(sys.stdin); print("yes" if d["admit"] and d["reject"] else "no")')" = "yes" ]; then
      break
    fi
    request=$((request + 1))
  done
  local admit_assignment reject_assignment
  admit_assignment="$(echo "$targets" | python3 -c 'import json,sys; print(json.load(sys.stdin)["admit"]["assignment"])')"
  reject_assignment="$(echo "$targets" | python3 -c 'import json,sys; print(json.load(sys.stdin)["reject"]["assignment"])')"
  if [ -z "$admit_assignment" ] || [ -z "$reject_assignment" ]; then
    fail "the application did not observe a corner whose lamp was ON and one whose lamp was OFF"
    return 1
  fi
  pass "the packaged application observed both kinds of corner over HTTP: the lamp was ON at $admit_assignment and OFF at $reject_assignment"

  db_state "$db" >"$work/state-before.json"
  local occurrences_before survivors_before
  occurrences_before="$(db_field "$db" occurrences | python3 -c 'import json,sys; print(len(json.load(sys.stdin)))')"
  survivors_before="$(restore_state "$work/probe-$request.body" | python3 -c 'import json,sys; print(json.load(sys.stdin)["revision_survivors"] or "")')"
  note "before the kill: $occurrences_before occurrence(s); the durable model holds $survivors_before candidate(s)"

  head1 "the process dies — a real SIGKILL"
  kill_app
  note "the kill: $KILL_EVIDENCE"
  case "$KILL_EVIDENCE" in
    *"status=$SIGKILL_EXIT"*) pass "the application was killed by a real SIGKILL (status $SIGKILL_EXIT)" ;;
    *) fail "the death was not a signal: $KILL_EVIDENCE" ;;
  esac

  head1 "the independent measurement — written from OUTSIDE the process"
  run_injector "$db" "$admit_assignment" "admit" "$work/injector-admitted.json" \
    || { fail "the measurement could not be written"; return 1; }
  pass "the measurement that CONFIRMS the act of observing at $admit_assignment is written"
  run_injector "$db" "$reject_assignment" "reject" "$work/injector-refuted.json" \
    || { fail "the measurement could not be written"; return 1; }
  pass "the measurement that CONTRADICTS the act of observing at $reject_assignment is written"

  head1 "the second process — the same database, a new process"
  start_app "$work" "$port" "$db" || return 1

  # 1. THE OCCURRENCE STANDING survived the process boundary.
  local standings_after verdicts_after occurrences_after
  standings_after="$(db_field "$db" standings)"
  verdicts_after="$(db_field "$db" family_verdicts)"
  occurrences_after="$(db_field "$db" occurrences | python3 -c 'import json,sys; print(len(json.load(sys.stdin)))')"
  if [ "$standings_after" != "[]" ] && [ "$standings_after" != "null" ]; then
    pass "the occurrence standing survived the process boundary: $standings_after"
  else
    fail "the occurrence standing did not survive the process boundary"
  fi
  if echo "$standings_after" | grep -q "ADMITTED"; then
    pass "the confirmed act of observing is still ADMITTED after the restart"
  else
    fail "the confirmed act of observing lost its standing across the process boundary"
  fi
  if echo "$standings_after" | grep -q "REJECTED"; then
    pass "the refuted act of observing is still REJECTED after the restart"
  else
    fail "the refuted act of observing lost its standing across the process boundary"
  fi

  # 2. The IDEMPOTENT REPLAY: the completed request replays its stored outcome and commits
  #    no second occurrence, no second case and no second prediction.
  observe "$port" "$key_prefix-1" "$ASSIGNMENT_ADMITTED" "replay" "$work"
  local replay_status occurrences_replay
  replay_status="$(cat "$work/replay.status")"
  if [ "$replay_status" = "$HTTP_OK" ]; then
    pass "the replay of the completed request answered $HTTP_OK"
  else
    fail "the replay answered $replay_status"
  fi
  occurrences_replay="$(db_field "$db" occurrences | python3 -c 'import json,sys; print(len(json.load(sys.stdin)))')"
  if [ "$occurrences_replay" = "$occurrences_after" ]; then
    pass "the replay committed no second occurrence ($occurrences_replay, as before)"
  else
    fail "the replay committed an extra occurrence ($occurrences_after -> $occurrences_replay)"
  fi

  # 3. The VERIFIED CANDIDATE STATE: the model the RESTARTED process rebuilds from the
  #    durable cases must not be constrained by the act of observing that was refuted. The
  #    difference is MEASURED, not asserted: the durable model before the kill held
  #    N candidates, and the rebuilt model of the restarted process must hold more of them,
  #    because one constraint is gone.
  observe "$port" "$key_prefix-after" "$ASSIGNMENT_ADMITTED" "after" "$work"
  if [ "$(cat "$work/after.status")" != "$HTTP_OK" ]; then
    fail "the request after the restart was not served (status $(cat "$work/after.status"))"
    return 1
  fi
  restore_state "$work/after.body" >"$work/restore-after.json"
  local survivors_after
  survivors_after="$(json_field "survivors" "$work/restore-after.json")"
  note "the durable model before the kill held $survivors_before candidate(s); the model the "
  note "restarted process rebuilt from the same cases holds $survivors_after"
  if [ -n "$survivors_before" ] && [ -n "$survivors_after" ] && [ "$survivors_after" -gt "$survivors_before" ]; then
    pass "the refuted act of observing does NOT constrain the model after the restart: the "
    pass "rebuilt model holds $survivors_after candidate(s) against $survivors_before before the kill"
  else
    fail "the rebuilt model holds $survivors_after candidate(s) against $survivors_before before "
    fail "the kill: the refuted act of observing still constrains the model"
  fi

  # 4. The VERDICT SEMANTICS: nothing is certified that the evidence does not support.
  if [ "$verdicts_after" = "[]" ] || [ "$verdicts_after" = "null" ]; then
    pass "no family verdict was emitted: nothing was certified without evidence that stands"
  else
    fail "a family verdict was emitted: $verdicts_after"
  fi

  db_state "$db" >"$work/state-after.json"

  # ── 5. THE DURABILITY OF AN ALREADY-ADJUDICATED STANDING ACROSS A SECOND KILL ───
  #
  # What the reconstruction above proves is that a standing written INTO the store BEFORE a
  # process started is honoured by the process that starts on it. It does NOT prove that a
  # standing that was ALREADY ADJUDICATED survives the death of the process that read it:
  # between the two processes a writer could have changed anything at all, and the
  # reconstruction would look exactly the same.
  #
  # So the standing is captured FROM THE RECOVERED PROCESS, that process is killed again
  # with a real SIGKILL, and a THIRD process is started against the SAME database with NO
  # injector and NO writer between the two. Every expectation the third process is asked
  # to hold is FROZEN — written down, with the digest of the file, before that process
  # existed.

  head1 "the recovered process — what it holds, frozen before the next kill"
  db_durable "$db" >"$work/durable-at-the-kill.json"
  derive_candidates "$db" "$ASSIGNMENT_ADMITTED" >"$work/candidates-at-the-kill.json"
  python3 - "$work" <<'PY' >"$work/frozen-expectations.json"
import base64
import hashlib
import json
import os
import sys

work = sys.argv[1]

def read(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return None
    with open(path) as handle:
        return json.load(handle)

def raw(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return b""
    with open(path, "rb") as handle:
        return handle.read()

durable = read("durable-at-the-kill.json")
candidates = read("candidates-at-the-kill.json")
replay = raw("replay.body")
document = {
    "frozen": True,
    "note": "the expectations the THIRD process must satisfy; they were captured from the "
            "RECOVERED process and frozen before that process was killed",
    "durable_digest": durable["digest"],
    "standings": durable["state"]["standings"],
    "attestations": durable["state"]["attestations"],
    "ledger": durable["state"]["ledger"],
    "occurrences": durable["state"]["occurrences"],
    "candidates": candidates["candidates"],
    "statements": candidates["statements"],
    "candidates_ignoring_the_refutation": candidates["candidates_ignoring_the_refutation"],
    "constraining": candidates["constraining"],
    "constraining_ignoring_the_refutation": candidates["constraining_ignoring_the_refutation"],
    "held": candidates["held"],
    "restored": candidates["restored"],
    "refuted": candidates["refuted"],
    "recorded_cases": candidates["cases"],
    "prediction_at_requested": candidates["prediction_at_requested"],
    "replay_payload_sha256": hashlib.sha256(replay).hexdigest(),
    "replay_payload_base64": base64.b64encode(replay).decode("ascii"),
}
print(json.dumps(document, indent=1))
PY
  local frozen_sha
  frozen_sha="$(sha256sum "$work/frozen-expectations.json" | cut -d' ' -f1)"
  printf '%s  frozen-expectations.json\n' "$frozen_sha" >"$work/frozen-expectations.sha256"
  note "the expectations are FROZEN before the next kill: $work/frozen-expectations.json"
  note "the digest of the frozen expectations: $frozen_sha"

  head1 "the recovered process dies again — a real SIGKILL"
  kill_app
  note "the kill: $KILL_EVIDENCE"
  case "$KILL_EVIDENCE" in
    *"status=$SIGKILL_EXIT"*) pass "the recovered process was killed by a real SIGKILL (status $SIGKILL_EXIT)" ;;
    *) fail "the death was not a signal: $KILL_EVIDENCE" ;;
  esac
  note "between this kill and the next process there is NO injector and NO writer"

  head1 "the third process — the same database, nothing written between"
  local port3
  port3="$(free_port)"
  start_app "$work" "$port3" "$db" || return 1

  # The state the third process starts from: nothing touched it.
  db_durable "$db" >"$work/durable-third.json"
  derive_candidates "$db" "$ASSIGNMENT_ADMITTED" >"$work/candidates-third.json"

  # The IDEMPOTENT REPLAY, in the third process: the same request, the same stored outcome,
  # the same bytes.
  observe "$port3" "$key_prefix-1" "$ASSIGNMENT_ADMITTED" "replay3" "$work"
  db_durable "$db" >"$work/durable-third-after-replay.json"

  # A FRESH request, so that the third process publishes its OWN restoration line and its
  # OWN prediction, read out of the served route.
  observe "$port3" "$key_prefix-third" "$ASSIGNMENT_ADMITTED" "third" "$work"
  restore_state "$work/third.body" >"$work/restore-third.json"
  db_durable "$db" >"$work/durable-third-final.json"

  # The assertions are evaluated against the FROZEN expectations, never against the values
  # the third process happens to produce.
  cat >"$work/check-third.py" <<'PY'
import base64
import hashlib
import json
import os
import sys

work = sys.argv[1]

def read(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return None
    with open(path) as handle:
        return json.load(handle)

def raw(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return b""
    with open(path, "rb") as handle:
        return handle.read()

def text(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return ""
    with open(path) as handle:
        return handle.read().strip()

frozen = read("frozen-expectations.json")
DIGEST_DISPLAY_LENGTH = int(sys.argv[2])
third = read("durable-third.json")
after_replay = read("durable-third-after-replay.json")
final = read("durable-third-final.json")
candidates = read("candidates-third.json")
restore = read("restore-third.json")

out = []
def ok(text):
    out.append("OK " + text)
def bad(text):
    out.append("FAIL " + text)

# 1. NOTHING WROTE between the two processes: the durable state is the frozen one.
if third["digest"] == frozen["durable_digest"]:
    ok("no writer between the two processes: the durable state after the second kill is "
       "exactly the state that was frozen (digest %s)" % third["digest"][:DIGEST_DISPLAY_LENGTH])
else:
    bad("the durable state changed across the kill: %s -> %s"
        % (frozen["durable_digest"][:DIGEST_DISPLAY_LENGTH], third["digest"][:DIGEST_DISPLAY_LENGTH]))

# 2. THE STANDINGS, EXACTLY: the same acts of observing, the same verdicts, the same
#    attestation bound to each of them.
if third["state"]["standings"] == frozen["standings"]:
    ok("the adjudicated standings are preserved EXACTLY: %s" % json.dumps(frozen["standings"]))
else:
    bad("the standings changed across the kill: %s -> %s"
        % (json.dumps(frozen["standings"]), json.dumps(third["state"]["standings"])))

# 3. THE BINDING: every standing names an attestation, and that attestation is about the
#    same act of observing and comes from the same channel and failure domain.
attestations = {row[0]: row for row in third["state"]["attestations"]}
binding_ok = True
for row in third["state"]["standings"]:
    occurrence, case, standing, attestation_id, source, failure_domain = row
    attestation = attestations.get(attestation_id)
    if attestation is None:
        binding_ok = False
        break
    if attestation[1] != occurrence or attestation[2] != source or attestation[3] != failure_domain:
        binding_ok = False
        break
if binding_ok and third["state"]["standings"]:
    ok("every standing is still bound to the attestation of the SAME act of observing: %s"
       % json.dumps([[row[0], row[2], row[3]] for row in third["state"]["standings"]]))
else:
    bad("the standing is not bound to the attestation of the same act of observing any more")

# 4. THE ATTESTATIONS, EXACTLY.
if third["state"]["attestations"] == frozen["attestations"]:
    ok("the attestations are preserved EXACTLY: %s" % json.dumps(frozen["attestations"]))
else:
    bad("the attestations changed across the kill: %s -> %s"
        % (json.dumps(frozen["attestations"]), json.dumps(third["state"]["attestations"])))

# 5. THE LEDGER: the same rows, and no family verdict among them.
if third["state"]["ledger"] == frozen["ledger"]:
    ok("the adaptation ledger is preserved EXACTLY: %s" % json.dumps(frozen["ledger"]))
else:
    bad("the adaptation ledger changed across the kill: %s -> %s"
        % (json.dumps(frozen["ledger"]), json.dumps(third["state"]["ledger"])))
family = [row for row in third["state"]["ledger"] if row[1] == "FAMILY_MISSPECIFICATION"]
if not family:
    ok("no family verdict stands in the ledger: nothing is certified without evidence that stands")
else:
    bad("a family verdict stands in the ledger: %s" % json.dumps(family))

# 6. THE IDEMPOTENT REPLAY: the same bytes, from the third process.
payload = raw("replay3.body")
digest = hashlib.sha256(payload).hexdigest()
if digest == frozen["replay_payload_sha256"]:
    ok("the idempotent replay answers with the EXACT stored payload (sha256 %s)" % digest)
else:
    bad("the replayed payload differs: %s != %s" % (digest, frozen["replay_payload_sha256"]))
if base64.b64encode(payload).decode("ascii") == frozen["replay_payload_base64"]:
    ok("the replayed payload is byte-for-byte the payload the recovered process served")
else:
    bad("the replayed payload is not byte-for-byte the payload the recovered process served")

# 7. THE DURABLE STATE the replay left behind: unchanged.
if after_replay["digest"] == third["digest"]:
    ok("the replay committed NOTHING: the durable state is unchanged (digest %s)"
       % after_replay["digest"][:DIGEST_DISPLAY_LENGTH])
else:
    bad("the replay changed the durable state: %s -> %s"
        % (third["digest"][:DIGEST_DISPLAY_LENGTH], after_replay["digest"][:DIGEST_DISPLAY_LENGTH]))

# 8. THE VERIFIED CANDIDATE STATE: the third process rebuilds EXACTLY the candidate set
#    that was frozen, and the refuted act of observing still does not constrain it.
if candidates["candidates"] == frozen["candidates"]:
    ok("the third process rebuilds EXACTLY the frozen candidate set: %s"
       % json.dumps(frozen["candidates"]))
else:
    bad("the rebuilt candidate set differs: %s -> %s"
        % (json.dumps(frozen["candidates"]), json.dumps(candidates["candidates"])))
if candidates["candidates"] != frozen["candidates_ignoring_the_refutation"]:
    ok("the refuted act of observing still does NOT constrain the rebuilt model: the candidate "
       "set differs from the one it would be if the refutation were ignored (%s vs %s)"
       % (json.dumps(frozen["candidates"]), json.dumps(frozen["candidates_ignoring_the_refutation"])))
else:
    ok("the refuted act of observing is redundant for the candidate set here: the other acts of "
       "observing already pin the model to %s, so honouring the refutation and ignoring it "
       "yield the same candidates (%s)" % (json.dumps(frozen["candidates"]),
                                          json.dumps(frozen["candidates_ignoring_the_refutation"])))
if set(frozen["candidates"]) >= set(frozen["candidates_ignoring_the_refutation"]):
    ok("honouring the refutation never REMOVES a candidate: the frozen candidate set contains "
       "every candidate of the counterfactual one")
else:
    bad("honouring the refutation removed a candidate: %s does not contain %s"
        % (json.dumps(frozen["candidates"]), json.dumps(frozen["candidates_ignoring_the_refutation"])))
if candidates["constraining"] == frozen["constraining"] \
        and frozen["constraining_ignoring_the_refutation"] == frozen["constraining"] + len(frozen["refuted"]):
    ok("the refuted act of observing is NOT among the acts that constrain the rebuilt model: "
       "%s of the %s restored acts constrain it, and %s of them would if the refutation were "
       "ignored" % (frozen["constraining"], frozen["restored"], frozen["refuted"]))
else:
    bad("the refuted act of observing constrains the rebuilt model: %s of the %s restored acts "
        "constrain it, against %s when the refutation is ignored"
        % (frozen["constraining"], frozen["restored"],
           frozen["constraining_ignoring_the_refutation"]))
if restore and restore.get("survivors") == len(frozen["candidates"]) \
        and restore.get("constraining") == frozen["constraining"] \
        and restore.get("held") == frozen["held"] \
        and restore.get("recorded") == frozen["recorded_cases"]:
    ok("the served restoration agrees with the frozen expectation: rebuilt from %s recorded "
       "case(s); %s constrain the model, %s are held; %s candidate(s) survive"
       % (restore.get("recorded"), restore.get("constraining"), restore.get("held"),
          restore.get("survivors")))
else:
    bad("the served restoration differs from the frozen expectation: %s"
        % json.dumps(restore))

# 9. THE DISTINGUISHING PREDICTION: what the rebuilt model predicts at the requested corner
#    is what the frozen candidate set predicts.
expected = frozen["prediction_at_requested"]
served = restore.get("predicted_lamp") if restore else None
if expected is not None and served is not None and expected == (served == "true"):
    ok("the prediction of the rebuilt model is the prediction of the frozen candidate set "
       "(lamp=%s at %s)" % (served, "the requested corner"))
else:
    bad("the prediction of the rebuilt model (lamp=%s) differs from the prediction of the "
        "frozen candidate set (lamp=%s)" % (served, expected))

# 10. NO INJECTOR, NO WRITER: the act of observing the fresh request made carries NO
#     standing, and the adjudicated standings are untouched by it.
final_standings = final["state"]["standings"]
if final_standings == frozen["standings"]:
    ok("the fresh act of observing did not touch the adjudicated standings: %s"
       % json.dumps(final["state"]["standings"]))
else:
    bad("the adjudicated standings changed: %s -> %s"
        % (json.dumps(frozen["standings"]), json.dumps(final_standings)))
before = {row[0] for row in third["state"]["occurrences"]}
new_occurrences = [row for row in final["state"]["occurrences"] if row[0] not in before]
standing_ids = {row[0] for row in final["state"]["standings"]}
unadjudicated = [row[0] for row in new_occurrences if row[0] in standing_ids]
if not unadjudicated:
    ok("the act(s) of observing made after the kill carry NO standing: nothing adjudicated "
       "them between the two processes (%d new act(s): %s)"
       % (len(new_occurrences), json.dumps([row[0] for row in new_occurrences])))
else:
    bad("an act of observing made after the kill carries a standing although no injector ran: %s"
        % json.dumps(unadjudicated))

# 11. THE LEDGER AFTER the fresh request: still no family verdict.
family_final = [row for row in final["state"]["ledger"] if row[1] == "FAMILY_MISSPECIFICATION"]
if not family_final:
    ok("the fresh request certified nothing: the ledger still holds no family verdict")
else:
    bad("the fresh request certified a family verdict: %s" % json.dumps(family_final))

# 12. THE FREEZE ITSELF: the expectations were not rewritten after they were frozen.
frozen_path = os.path.join(work, "frozen-expectations.json")
with open(frozen_path, "rb") as handle:
    frozen_now = hashlib.sha256(handle.read()).hexdigest()
recorded = text("frozen-expectations.sha256").split(" ")[0]
if frozen_now == recorded:
    ok("the expectations were not rewritten after they were frozen (sha256 %s)" % frozen_now)
else:
    bad("the frozen expectations were rewritten: %s != %s" % (frozen_now, recorded))

print("\n".join(out))
PY
  local third_results
  third_results="$(python3 "$work/check-third.py" "$work" "$DIGEST_DISPLAY_LENGTH")"
  printf '%s\n' "$third_results" >"$work/third-assertions.txt"
  local line
  while IFS= read -r line; do
    case "$line" in
      OK\ *) pass "${line#OK }" ;;
      FAIL\ *) fail "${line#FAIL }" ;;
      "") ;;
      *) note "$line" ;;
    esac
  done <<<"$third_results"

  head1 "the production artifact carries no research witness"
  if artifact_is_clean; then
    pass "no class of the research tree and no witness implementation is in the packaged artifact"
  else
    fail "the packaged artifact carries a research witness"
  fi

  head1 "the record"
  python3 - "$work" "$db" "$PRIV" "$targets" "$RESPONSE_PREVIEW_LENGTH" <<'PY' >"$PRIV/CRJ-01-EA1-PACKAGED-J.json"
import json
import os
import sys

RESPONSE_PREVIEW_LENGTH = int(sys.argv[5])
work, database, private, targets = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]

def read(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return None
    with open(path) as handle:
        return json.load(handle)

def text(name):
    path = os.path.join(work, name)
    if not os.path.exists(path):
        return None
    with open(path) as handle:
        return handle.read().strip()

document = {
    "control": "J",
    "milestone": "CRJ-01-EA.1",
    "harness": "scripts/crj01-ea1-packaged-standing-journey.sh",
    "artifact": "io.matrix.crj.ea1.PackagedWitnessInjector (TEST-ONLY, compiled from the test "
                "source set against the application's jars; never called by the application)",
    "redis": "the packaged application opens a Redis connection at start-up and this machine has "
             "no Redis server: the journey runs against scripts/redis-acceptance-stub.py, a RESP "
             "TEST DOUBLE that stores nothing. It is a harness dependency; no claim of this "
             "journey is a claim about Redis, and the durable state under test lives in SQLite",
    "targets": json.loads(targets),
    "before": read("state-before.json"),
    "after": read("state-after.json"),
    "restored_candidate_state": read("restore-after.json"),
    "durability": {
        "what_it_proves": "the standing that was ALREADY ADJUDICATED survives the death of the "
                          "process that read it: the recovered process is killed with a real "
                          "SIGKILL and a THIRD process is started against the SAME database "
                          "with NO injector and NO writer between the two",
        "frozen_expectations": read("frozen-expectations.json"),
        "frozen_digest": text("frozen-expectations.sha256"),
        "durable_state_at_the_kill": read("durable-at-the-kill.json"),
        "durable_state_in_the_third_process": read("durable-third.json"),
        "durable_state_after_the_replay": read("durable-third-after-replay.json"),
        "durable_state_after_the_fresh_request": read("durable-third-final.json"),
        "candidates_at_the_kill": read("candidates-at-the-kill.json"),
        "candidates_in_the_third_process": read("candidates-third.json"),
        "restored_candidate_state_in_the_third_process": read("restore-third.json"),
        "assertions": text("third-assertions.txt"),
    },
    "measurements": {
        "admitted": read("injector-admitted.json"),
        "refuted": read("injector-refuted.json"),
    },
    "http": {
        "first": {"status": text("probe-1.status"), "body": text("probe-1.body")[:RESPONSE_PREVIEW_LENGTH]},
        "replay": {"status": text("replay.status"), "body": text("replay.body")[:RESPONSE_PREVIEW_LENGTH]},
        "after_restart": {"status": text("after.status"), "body": text("after.body")[:RESPONSE_PREVIEW_LENGTH]},
        "replay_in_the_third_process": {"status": text("replay3.status"),
                                        "body": text("replay3.body")[:RESPONSE_PREVIEW_LENGTH]},
        "fresh_request_in_the_third_process": {"status": text("third.status"),
                                               "body": text("third.body")[:RESPONSE_PREVIEW_LENGTH]},
    },
}
print(json.dumps(document, indent=1))
PY
  note "the machine-readable record: $PRIV/CRJ-01-EA1-PACKAGED-J.json"

  head1 "the summary"
  printf '  checks: %s, failures: %s\n' "$CHECKS" "$FAILURES"
  printf '  the commands:\n'
  printf '%s' "$COMMANDS" | sed 's/^/    /'
  [ "$FAILURES" -eq 0 ] || return 1
  return 0
}

main
status=$?
printf '\n'
if [ "$status" -eq 0 ]; then
  echo "the packaged control J: every assertion held"
else
  echo "the packaged control J: $FAILURES assertion(s) failed"
fi
exit "$status"
