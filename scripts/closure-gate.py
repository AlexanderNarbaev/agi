#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the gate over the retained evidence.

A gate that cannot go red is not a gate. This one re-derives every number the milestone's
prose will quote from the retained ROWS, and checks the properties the milestone's claims
rest on:

  1. the case set is the independent case authors' work: the recorded digest of every
     author's bytes, of the LOCKED structure and of every corpus file, and an independence
     statement that names the case contract and the absence of any implementation;
  2. every case of the case set is recorded with its slice, the slices are recorded, and no
     necessary proposition crosses a slice WITHIN an assignment;
  3. every row's case exists in the case set, with the same domain and the same condition;
  4. a case the workspace cannot answer has NO row the oracle calls ADEQUATE;
  5. every EVALUATION case of the case set was measured;
  6. the three arms and the two oracles are present on every row, and every row's confusion
     cell is RE-DERIVED from its own decision and its own oracle label;
  7. the rows are sorted by the fixed key and carry the fixed keys, so that the retained
     bytes are reproducible;
  8. no oracle data is in the production tree: neither a case id nor the case set's name.

The gate is read-only: it writes nothing, it never runs a build, and it never modifies a
file. It is deterministic and offline.

Usage:
    python3 scripts/closure-gate.py [repository-root]
"""

import hashlib
import json
import pathlib
import subprocess
import re
import sys
import traceback

ROOT = pathlib.Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else pathlib.Path(
    __file__).resolve().parents[1]

EVIDENCE = ROOT / "docs-v2/engineering/evidence/crj01-closure"
AUTHORS = EVIDENCE / "case-authors"
CASES = ROOT / "docs-v2/engineering/CRJ-01-CLOSURE-DEV-CASES.json"
ROWS = EVIDENCE / "CRJ-01-CLOSURE-GRID-ROWS.json"
SCOPES = EVIDENCE / "CRJ-01-CLOSURE-SCOPES.json"
STRUCTURE = ROOT / "matrix-core/src/test/resources/crj01-answer/hpx/structure.json"
CORPUS = ROOT / "matrix-core/src/test/resources/crj01-answer/hpx"
PRODUCTION = ROOT / "matrix-core/src/main/java"

# THE VOCABULARIES THE ROWS USE. A row that names anything else is a row of another
# vocabulary, and the cell arithmetic below would then be arithmetic over nonsense.
CRITERIA = ("ANCHOR", "NECESSARY_PREREQUISITE", "ANSWER_DEPENDENCY")
ORACLES = ("ORACLE_PRESENCE", "ORACLE_ACTIVE_VALID")
CONDITIONS = ("BASELINE", "CHANGED_BINDINGS", "SUPERSEDED", "RETRACTED")
STRATEGIES = ("CITATION_DERIVED", "DECLARED", "EVIDENCE_DERIVED")
OUTCOMES = ("UNAVAILABLE", "SUFFICIENT", "INVALIDATED", "CONFLICTING")
SLICES = ("PROPOSAL", "VALIDATION", "EVALUATION")

# THE KEYS A ROW CARRIES. A row with another key is a row of another instrument. The keys are
# written in a FIXED order — the instrument writes every row through a sorted map, so the bytes
# of the retained evidence do not depend on the order the keys were added — and the gate checks
# both the SET of keys and that ORDER.
ROW_KEYS = (
    "domain", "condition", "strategy", "criterion", "oracle", "caseId", "caseCondition",
    "scope", "admitted", "reason", "missingClaimIds", "oracleAdequate", "classification",
    "requirements", "requirementPropositions", "alternatives", "incidentalRequirements",
    "derived", "outcome", "selectionNanos", "preparationNanos", "validationNanos",
    "readNanos", "fallbackNanos",
)

# THE KEYS A SCOPE ROW CARRIES.
SCOPE_KEYS = (
    "domain", "condition", "strategy", "support", "validated", "validationReason", "agreement",
    "validationCases",
)

# THE ORACLE MARKER IN THE PRODUCTION TREE. It is searched as a WORD: the production tree
# already carries "SOURCE-SPAN-ANCHORED", where "AN-" is the tail of a longer token and is
# nothing to do with the oracle. The oracle's own ids are "AN-<DOMAIN>-<ASSIGNMENT>-<N>".
ORACLE_MARKER = re.compile(r"\bAN-")
CASE_SET_MARKER = "CRJ-01-CLOSURE-DEV-CASES"

FAILURES = []
CHECKS = 0
DISCLOSURES = []


def check(condition: bool, message: str) -> None:
    """Records one check. A failure names the concrete artefact and the expectation."""
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def disclose(message: str) -> None:
    """Records a disclosure: a fact the milestone says in the open, not a failure."""
    DISCLOSURES.append(message)


def sha256_of(path: pathlib.Path) -> str:
    """The SHA-256 of the file's bytes."""
    return hashlib.sha256(path.read_bytes()).hexdigest()


def load_json(path: pathlib.Path):
    """The parsed JSON of a file, or None when the file is absent or unreadable."""
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def relative(path: pathlib.Path) -> str:
    """The path as the repository names it, for a failure message."""
    try:
        return path.relative_to(ROOT).as_posix()
    except ValueError:
        return str(path)


def classification_of(admitted: bool, adequate: bool) -> str:
    """The confusion-matrix cell that follows from a decision and an oracle label."""
    if admitted:
        return "TP" if adequate else "FP"
    return "FN" if adequate else "TN"


def row_key(row: dict):
    """The key the rows are sorted by."""
    return (str(row.get("domain", "")), str(row.get("condition", "")),
            str(row.get("strategy", "")), str(row.get("criterion", "")),
            str(row.get("oracle", "")), str(row.get("caseId", "")))


# ── the case set ────────────────────────────────────────────────────────────────────────────

def check_case_set(case_set: dict) -> None:
    """Check 1 and 2 — the digests, the slices and the independence statements."""
    provenance = case_set.get("provenance", {})
    if not isinstance(provenance, dict):
        check(False, "%s records no provenance" % relative(CASES))
        provenance = {}

    # ── THE AUTHOR FILES ──────────────────────────────────────────────────────────────────
    recorded = provenance.get("assignments", [])
    if not isinstance(recorded, list):
        check(False, "%s records no list of assignments" % relative(CASES))
        recorded = []
    digests = {}
    for entry in recorded:
        if not isinstance(entry, dict):
            check(False, "%s records an assignment that is not an object" % relative(CASES))
            continue
        name = str(entry.get("file", ""))
        digest = str(entry.get("sha256", ""))
        check(bool(digest), "the assignment %s records no digest" % name)
        path = ROOT / name
        check(path.is_file(), "the assignment file %s is absent" % name)
        if path.is_file():
            actual = sha256_of(path)
            check(actual == digest,
                  "the case set records %s as %s and the file hashes to %s"
                  % (name, digest, actual))
            digests[name] = actual
        independence = str(entry.get("independence", ""))
        check("contract" in independence,
              "the assignment %s does not record that its author read the contract" % name)
        check("implementation" in independence,
              "the assignment %s does not record that its author read no implementation" % name)

    # EVERY AUTHOR FILE IS ACCOUNTED FOR — the file set on disk and the recorded set agree.
    for path in sorted(AUTHORS.glob("*.json")):
        name = str(path.relative_to(ROOT))
        check(name in digests,
              "the author file %s is not covered by the case set's recorded digests" % name)

    # ── THE LOCKED STRUCTURE ─────────────────────────────────────────────────────────────
    structures = provenance.get("structureSha256", {})
    if not isinstance(structures, dict) or not structures:
        check(False, "%s records no digest of the locked structure" % relative(CASES))
        structures = {}
    for key in sorted(structures):
        target = ROOT / key
        check(target.is_file(), "the case set records the structure %s and it is absent" % key)
        if target.is_file():
            actual = sha256_of(target)
            check(actual == str(structures[key]),
                  "the case set records %s as %s and the file hashes to %s"
                  % (key, structures[key], actual))
    check(STRUCTURE.is_file(), "the locked structure %s is absent" % relative(STRUCTURE))
    if STRUCTURE.is_file():
        actual = sha256_of(STRUCTURE)
        recorded_here = [str(value) for value in structures.values()]
        check(actual in recorded_here,
              "the case set records no digest of the locked structure on disk")

    # ── THE CORPUS ────────────────────────────────────────────────────────────────────────
    corpus = provenance.get("corpusSha256", {})
    if not isinstance(corpus, dict):
        check(False, "%s records no map of corpus digests" % relative(CASES))
        corpus = {}
    for key in sorted(corpus):
        target = CORPUS / key
        check(target.is_file(),
              "the case set records the corpus file %s and it is absent" % key)
        if target.is_file():
            actual = sha256_of(target)
            check(actual == str(corpus[key]),
                  "the case set records %s as %s and the file hashes to %s"
                  % (key, corpus[key], actual))
    for path in sorted(CORPUS.glob("*.md")):
        check(path.name in corpus,
              "the corpus file %s is not covered by the case set's corpusSha256" % path.name)

    # ── THE SLICES ───────────────────────────────────────────────────────────────────────
    slices = provenance.get("slices", {})
    if not isinstance(slices, dict):
        check(False, "%s records no map of slices" % relative(CASES))
        slices = {}
    for name in SLICES:
        check(name in slices, "the case set records no %s slice" % name)

    cases = case_set.get("cases", [])
    if not isinstance(cases, list):
        check(False, "%s records no list of cases" % relative(CASES))
        cases = []
    by_slice = {}
    by_assignment = {}
    for case in cases:
        if not isinstance(case, dict):
            check(False, "%s records a case that is not an object" % relative(CASES))
            continue
        case_id = str(case.get("id", ""))
        slice_name = str(case.get("slice", ""))
        check(slice_name in SLICES,
              "the case %s carries the slice %r, which is not one of the three" % (case_id,
                                                                                   slice_name))
        check(case_id in slices.get(slice_name, []),
              "the case %s is not recorded in the %s slice of the case set's provenance"
              % (case_id, slice_name))
        for evidence in case.get("necessaryEvidence", []) or []:
            key = "%s|%s" % (evidence.get("corpusFile"), evidence.get("proposition"))
            by_slice.setdefault(slice_name, set()).add(key)
            by_assignment.setdefault((str(case.get("assignment", "")), slice_name),
                                     set()).add(key)

    # NO NECESSARY PROPOSITION CROSSES A SLICE WITHIN AN ASSIGNMENT.
    for (assignment, slice_name), propositions in by_assignment.items():
        for (other_assignment, other_slice) in by_assignment:
            if other_assignment != assignment or other_slice == slice_name:
                continue
            shared = propositions & by_assignment[(other_assignment, other_slice)]
            check(not shared,
                  "a necessary proposition crosses the slices %s and %s of the assignment %s: %s"
                  % (slice_name, other_slice, assignment, sorted(shared)))

    # ACROSS THE CASE SET — the case contract asks the milestone to say so in the open.
    collisions = provenance.get("sliceCollisions", [])
    if not isinstance(collisions, list):
        check(False, "%s records no list of slice collisions" % relative(CASES))
        collisions = []
    for left in sorted(by_slice):
        for right in sorted(by_slice):
            if left >= right:
                continue
            for key in sorted(by_slice[left] & by_slice[right]):
                disclosed = any(str(entry.get("leftSlice")) == left
                                and str(entry.get("rightSlice")) == right
                                and str(entry.get("proposition")) == key
                                for entry in collisions if isinstance(entry, dict))
                check(disclosed,
                      "the case set does not disclose the slice collision between %s and %s: %s"
                      % (left, right, key))
                disclose("a necessary proposition crosses the slices %s and %s: %s"
                         % (left, right, key))


# ── the rows ───────────────────────────────────────────────────────────────────────────────

def check_rows(rows: list, cases: list) -> None:
    """Checks 3 to 7 — the rows against the case set, and the rows against themselves."""
    by_id = {}
    for case in cases:
        if isinstance(case, dict):
            by_id[str(case.get("id", ""))] = case

    measured = set()
    for row in rows:
        if not isinstance(row, dict):
            check(False, "%s carries a row that is not an object" % relative(ROWS))
            continue
        case_id = str(row.get("caseId", ""))

        # ── THE KEYS ──────────────────────────────────────────────────────────────────────
        check(set(row.keys()) == set(ROW_KEYS),
              "the row of %s does not carry the instrument's keys" % case_id)
        check(tuple(row.keys()) == tuple(sorted(ROW_KEYS)),
              "the row of %s does not carry its keys in the fixed order" % case_id)

        # ── THE VOCABULARIES ────────────────────────────────────────────────────────────
        check(str(row.get("criterion", "")) in CRITERIA,
              "the row of %s names the criterion %r" % (case_id, row.get("criterion")))
        check(str(row.get("oracle", "")) in ORACLES,
              "the row of %s names the oracle %r" % (case_id, row.get("oracle")))
        check(str(row.get("condition", "")) in CONDITIONS,
              "the row of %s names the condition %r" % (case_id, row.get("condition")))
        check(str(row.get("strategy", "")) in STRATEGIES,
              "the row of %s names the strategy %r" % (case_id, row.get("strategy")))
        check(str(row.get("outcome", "")) in OUTCOMES,
              "the row of %s names the outcome %r" % (case_id, row.get("outcome")))

        # ── THE CELL IS RE-DERIVED ───────────────────────────────────────────────────────
        admitted = bool(row.get("admitted"))
        adequate = bool(row.get("oracleAdequate"))
        check(str(row.get("classification")) == classification_of(admitted, adequate),
              "the row of %s is classified %r, and its own decision and oracle label make it %s"
              % (case_id, row.get("classification"), classification_of(admitted, adequate)))

        # ── THE CASE ────────────────────────────────────────────────────────────────────
        case = by_id.get(case_id)
        check(case is not None,
              "the row of %s names a case the case set does not carry" % case_id)
        if case is not None:
            check(str(case.get("domain")) == str(row.get("domain")),
                  "the row of %s is in the domain %r, and the case is in the domain %r"
                  % (case_id, row.get("domain"), case.get("domain")))
            check(str(case.get("condition")) == str(row.get("caseCondition")),
                  "the row of %s carries the case condition %r, and the case carries %r"
                  % (case_id, row.get("caseCondition"), case.get("condition")))
            # ── A CASE THE WORKSPACE CANNOT ANSWER IS NEVER ADEQUATE ────────────────────
            if case.get("answerable") is False:
                check(not adequate,
                      "the row of %s calls the scope ADEQUATE, and the case is marked not "
                      "answerable" % case_id)
        measured.add(case_id)

    # ── EVERY EVALUATION CASE WAS MEASURED ───────────────────────────────────────────────
    for case in cases:
        if not isinstance(case, dict):
            continue
        if str(case.get("slice")) == "EVALUATION":
            check(str(case.get("id")) in measured,
                  "the EVALUATION case %s was not measured" % case.get("id"))

    # ── THE THREE ARMS AND THE TWO ORACLES ARE PRESENT ON EVERY ROW ──────────────────────
    cells = {}
    for row in rows:
        if not isinstance(row, dict):
            continue
        key = (str(row.get("domain")), str(row.get("condition")), str(row.get("strategy")),
               str(row.get("caseId")))
        cells.setdefault(key, set()).add((str(row.get("criterion")), str(row.get("oracle"))))
    for key, present in sorted(cells.items()):
        for criterion in CRITERIA:
            for oracle in ORACLES:
                check((criterion, oracle) in present,
                      "the cell %s carries no %s row under %s" % (key, criterion, oracle))

    # ── THE ROWS ARE SORTED ──────────────────────────────────────────────────────────────
    keys = [row_key(row) for row in rows if isinstance(row, dict)]
    check(keys == sorted(keys),
          "the rows of %s are not sorted by (domain, condition, strategy, criterion, oracle, "
          "caseId)" % relative(ROWS))


def check_scopes(scopes: list) -> None:
    """Check 6 — the scope rows carry the three strategies of every (domain, condition)."""
    for scope in scopes:
        if not isinstance(scope, dict):
            check(False, "%s carries a scope row that is not an object" % relative(SCOPES))
            continue
        check(set(scope.keys()) == set(SCOPE_KEYS),
              "the scope row of %s does not carry the instrument's keys" % scope.get("strategy"))
        check(tuple(scope.keys()) == tuple(sorted(SCOPE_KEYS)),
              "the scope row of %s does not carry its keys in the fixed order"
              % scope.get("strategy"))
        check(str(scope.get("condition")) in CONDITIONS,
              "the scope row names the condition %r" % scope.get("condition"))
        check(str(scope.get("strategy")) in STRATEGIES,
              "the scope row names the strategy %r" % scope.get("strategy"))
        check(isinstance(scope.get("support"), list),
              "the scope row of %s carries no support list" % scope.get("strategy"))

    present = {}
    for scope in scopes:
        if not isinstance(scope, dict):
            continue
        present.setdefault((str(scope.get("domain")), str(scope.get("condition"))),
                           set()).add(str(scope.get("strategy")))
    for key, strategies in sorted(present.items()):
        for strategy in STRATEGIES:
            check(strategy in strategies,
                  "the scope rows of %s carry no %s scope" % (key, strategy))


# ── the production tree ─────────────────────────────────────────────────────────────────────

def check_production(cases: list) -> None:
    """Check 8 — no oracle data is in the production tree."""
    check(PRODUCTION.is_dir(), "the production source tree %s is absent" % relative(PRODUCTION))
    if not PRODUCTION.is_dir():
        return
    markers = []
    case_markers = []
    case_ids = [str(case.get("id", "")) for case in cases if isinstance(case, dict)]
    for path in sorted(PRODUCTION.rglob("*")):
        if not path.is_file():
            continue
        try:
            text = path.read_bytes().decode("utf-8", "replace")
        except OSError:
            continue
        for number, line in enumerate(text.splitlines(), 1):
            if ORACLE_MARKER.search(line):
                markers.append("%s:%d" % (relative(path), number))
            if CASE_SET_MARKER in line:
                case_markers.append("%s:%d" % (relative(path), number))
            for case_id in case_ids:
                if case_id and case_id in line:
                    case_markers.append("%s:%d" % (relative(path), number))
    check(not markers,
          "the production tree %s carries the oracle marker 'AN-' at %s"
          % (relative(PRODUCTION), ", ".join(markers[:5])))
    check(not case_markers,
          "the production tree %s names the oracle case set or one of its case ids at %s"
          % (relative(PRODUCTION), ", ".join(case_markers[:5])))


# ── the run ──────────────────────────────────────────────────────────────────────────────────

def main() -> int:
    case_set = None
    cases = []
    if not CASES.is_file():
        check(False, "the assembled case set %s is absent" % relative(CASES))
    else:
        case_set = load_json(CASES)
        if case_set is None:
            check(False, "the assembled case set %s is not readable JSON" % relative(CASES))
        elif not isinstance(case_set, dict):
            check(False, "the assembled case set %s is not a JSON object" % relative(CASES))
        else:
            cases = case_set.get("cases", [])
            if not isinstance(cases, list):
                cases = []
    if case_set is not None:
        check_case_set(case_set)

    rows = []
    if not ROWS.is_file():
        check(False, "the retained rows %s are absent" % relative(ROWS))
    else:
        loaded = load_json(ROWS)
        if not isinstance(loaded, list):
            check(False, "the retained rows %s are not a JSON array" % relative(ROWS))
        else:
            rows = loaded
            check(len(rows) > 0, "the retained rows %s are empty" % relative(ROWS))
            check_rows(rows, cases)

    scopes = []
    if not SCOPES.is_file():
        check(False, "the retained scope rows %s are absent" % relative(SCOPES))
    else:
        loaded = load_json(SCOPES)
        if not isinstance(loaded, list):
            check(False, "the retained scope rows %s are not a JSON array" % relative(SCOPES))
        else:
            scopes = loaded
            check(len(scopes) > 0, "the retained scope rows %s are empty" % relative(SCOPES))
            check_scopes(scopes)

    check_production(cases)

    # ── THE PUBLISHED NUMBERS AGAINST THE RETAINED ROWS ─────────────────────────────────
    # The gate that the third independent review asked for: the report's figures are
    # hand-transcribed, the instrument rewrites the retained rows on every run, and nothing
    # detected that the report had gone stale. The check is a separate script because it
    # re-derives the numbers; the gate calls it and reports its result.
    report_check = ROOT / "scripts" / "closure-report-check.py"
    if report_check.is_file():
        completed = subprocess.run([sys.executable, str(report_check)], capture_output=True,
                                   text=True)
        for line in completed.stdout.splitlines():
            if line.startswith("FAILURE:"):
                check(False, "the report's published numbers disagree with the retained rows: %s"
                             % line[len("FAILURE:"):].strip())
            elif line.startswith("checks:"):
                disclose("the report's published numbers were re-derived against the retained "
                          "rows (%s)" % line.strip())
    else:
        check(False, "the report's published-number check %s is absent"
                     % relative(report_check))

    print("checks: %d" % CHECKS)
    for disclosure in DISCLOSURES:
        print("        - disclosed: %s" % disclosure)
    if FAILURES:
        print("FAILURES: %d" % len(FAILURES))
        for failure in FAILURES:
            print("        - %s" % failure)
        return 1
    print("failures: 0")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception:  # a gate that crashes is worse than a gate that fails
        print("checks: %d" % CHECKS)
        print("FAILURES: %d" % (len(FAILURES) + 1))
        for failure in FAILURES:
            print("        - %s" % failure)
        print("        - the gate itself failed: %s" % traceback.format_exc().replace("\n", " | "))
        sys.exit(1)
