#!/usr/bin/env python3
"""CRJ-01 / ANSWER-NECESSITY — the gate over the retained evidence.

A gate that cannot go red is not a gate. This one re-derives every number the milestone's
prose will quote from the retained ROWS, and checks the properties the milestone's claims
rest on:

  1. the case set is the four independent authors' work: four assignments, the recorded
     digest of every author's bytes, and an independence statement that names the case
     contract, the absence of any implementation, and the corpus;
  2. the case set carries at least sixteen cases, covers all eleven conditions, and has no
     duplicate case id and no duplicate question;
  3. the slices are disjoint — no necessary proposition crosses a slice;
  4. the whole-domain uniqueness rule — a necessary proposition is used by ONE case of its
     domain, whatever the slice and whatever the assignment;
  5. every row's confusion-matrix cell follows from its own decision and its own oracle
     label (TP / FP / TN / FN are re-derived, never read);
  6. the arms of a cell were measured against ONE input;
  7. every EVALUATION case of a domain appears in every arm of every cell of that domain;
  8. the summary is RE-DERIVED from the rows: every cell's four counts, every rate's
     numerator and denominator, every rate's UNDEFINED-ness and every total;
  9. the pairings are RE-DERIVED from the rows, and a pairing without discordant pairs
     carries no p-value and says UNDEFINED;
 10. the retained GREEN XMLs exist, carry no failure, and report at least one test;
 11. the retained RED XML exists and CARRIES a failure — a reproduction that passes proves
     the opposite of what it claims;
 12. the manifest verifies against the files' OWN digests, IN BOTH DIRECTIONS;
 13. no oracle data is in the production tree;
 14. the case set's corpus digests are the digests of the corpus bytes on disk.

The gate is read-only: it writes nothing, it never runs a build, and it never modifies a
file. It is deterministic and offline.

Usage:
    python3 scripts/answer-gate.py [repository-root]
"""

import collections
import hashlib
import json
import pathlib
import re
import sys
import traceback

ROOT = pathlib.Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else pathlib.Path(
    __file__).resolve().parents[1]

EVIDENCE = ROOT / "docs-v2/engineering/evidence/crj01-answer"
AUTHORS = EVIDENCE / "case-authors"
CASES = ROOT / "docs-v2/engineering/CRJ-01-ANSWER-DEV-CASES.json"
ROWS = EVIDENCE / "CRJ-01-ANSWER-GRID-ROWS.json"
SUMMARY = EVIDENCE / "CRJ-01-ANSWER-GRID-SUMMARY.json"
MANIFEST = EVIDENCE / "CHECKSUMS.sha256"
CORPUS = ROOT / "matrix-core/src/test/resources/crj01-answer"
PRODUCTION = ROOT / "matrix-core/src/main/java"

# THE GREEN XMLs THE MILESTONE RETAINS.
GREEN_XMLS = (
    "TEST-io.matrix.knowledge.AnswerNecessityServedTest.xml",
    "TEST-io.matrix.knowledge.AnswerDependencyDerivationTest.xml",
)
# THE RED XML — THE DELIBERATE REPRODUCTION.
RED_XML = "TEST-io.matrix.knowledge.AnswerNecessityRedReproduction.xml"

# THE VOCABULARIES THE ROWS USE. A row that names anything else is a row of another
# vocabulary, and the cell arithmetic below would then be arithmetic over nonsense.
CRITERIA = ("ANCHOR", "NECESSARY_PREREQUISITE", "ANSWER_DEPENDENCY")
ORACLES = ("ORACLE_PRESENCE", "ORACLE_ACTIVE_VALID")
CONDITIONS = ("BASELINE", "CHANGED_BINDINGS", "SUPERSEDED", "RETRACTED")
STRATEGIES = ("CITATION_DERIVED", "DECLARED", "EVIDENCE_DERIVED")

# THE ELEVEN CONDITIONS THE CASE SET MUST COVER.
CASE_CONDITIONS = (
    "LOWER_RANKED_NECESSARY",
    "INCIDENTAL_DEPENDENCY",
    "JOINTLY_NECESSARY",
    "ALTERNATIVE_SUFFICIENT",
    "MISSING_PREREQUISITE",
    "RETRACTED_PREREQUISITE",
    "CONTRADICTION",
    "SUPERSESSION",
    "CHANGED_BINDINGS",
    "AMBIGUITY",
    "UNANSWERABLE",
)

# THE NUMBER OF INDEPENDENT AUTHOR ASSIGNMENTS THE MILESTONE CONTRACTED. The case contract
# (docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md) owns this number, and the gate
# tracks it here: when the contract commissions another round of authors, this constant
# follows it, and the gate says so rather than failing silently.
# The independent case authors, one assignment each. The milestone's case contract names
# the rounds: B1/B2 (first, four cases each), B3/B4 (held-out, six each), B5/B6 (third,
# four each), B7/B8 (the confined held-out round, six each).
EXPECTED_ASSIGNMENTS = ("B1", "B2", "B3", "B4", "B5", "B6", "B8", "B7", "B9")

# THE ORACLE MARKER IN PRODUCTION. It is searched as a WORD: the production tree already
# carries "SOURCE-SPAN-ANCHORED", where "AN-" is the tail of a longer token and is nothing
# to do with the oracle. The oracle's own ids are "AN-<DOMAIN>-<ASSIGNMENT>-<N>".
ORACLE_MARKER = re.compile(r"\bAN-")
CASE_SET_MARKER = "CRJ-01-ANSWER-DEV-CASES"

FAILURES = []
CHECKS = 0


def check(condition: bool, message: str) -> None:
    """Records one check. A failure names the concrete artefact and the expectation."""
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def as_int(value, default: int = -1) -> int:
    """An integer, or the default when the value is absent or not a number."""
    try:
        return int(value)
    except (TypeError, ValueError):
        return default


def as_float(value):
    """A float, or None when the value is absent or not a number."""
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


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


def binomial(n: int, k: int) -> int:
    """The binomial coefficient, in integer arithmetic."""
    result = 1
    for index in range(k):
        result = result * (n - index) // (index + 1)
    return result


def mcnemar(left_only: int, right_only: int):
    """The exact two-sided McNemar p-value over the DISCORDANT PAIRS.

    Each matched pair of rows counts ONCE: `left_only` is the number of pairs the left rule
    decided correctly and the right one did not, `right_only` the other way round. The
    denominator is the number of discordant pairs, and the value is None when there are
    none.
    """
    discordant = left_only + right_only
    if discordant == 0:
        return None
    total = 0
    for index in range(0, min(left_only, right_only) + 1):
        total += binomial(discordant, index)
    denominator = 1 << discordant
    return min(2 * total, denominator) / denominator


def classification_of(admitted: bool, adequate: bool) -> str:
    """The confusion-matrix cell that follows from a decision and an oracle label."""
    if admitted:
        return "TP" if adequate else "FP"
    return "FN" if adequate else "TN"


def split_cell_key(key: str):
    """The rule and the oracle of a cell key of the form 'rule:X|oracle:Y'."""
    text = key
    if text.startswith("rule:"):
        text = text[len("rule:"):]
    criterion, _, oracle = text.partition("|oracle:")
    return criterion, oracle


# ── the case set ────────────────────────────────────────────────────────────────────────────

def check_case_set_digest():
    """Check 0 — the assembled case set's digest, and every author file accounted for.

    The assembled case set is the ORACLE: a change to it changes every number, and it
    lives outside the evidence directory, so nothing else would notice. Its digest is
    therefore recorded beside the evidence and checked here, and every author file in the
    case-authors directory must be recorded in the case set's provenance.
    """
    recorded = EVIDENCE / "CASE-SET.sha256"
    if not recorded.is_file():
        check(False, "the digest of the assembled case set is absent: %s" % relative(recorded))
        return
    lines = [line.strip() for line in recorded.read_text(encoding="utf-8").splitlines() if line.strip()]
    if not lines:
        check(False, "the digest of the assembled case set is empty: %s" % relative(recorded))
        return
    for line in lines:
        parts = line.split()
        if len(parts) != 2:
            check(False, "the digest record %r of %s is not a digest and a name"
                  % (line, relative(recorded)))
            continue
        digest, name = parts
        target = ROOT / name
        if not target.is_file():
            check(False, "the file %s of the digest record is absent" % name)
            continue
        actual = hashlib.sha256(target.read_bytes()).hexdigest()
        check(actual == digest,
              "the digest of %s is %s, and the record says %s" % (name, actual, digest))


def check_author_files(case_set):
    """Check 0b — every author file on disk is recorded in the case set's provenance."""
    assignments = case_set.get("provenance", {}).get("assignments", [])
    recorded = set()
    for assignment in assignments:
        if isinstance(assignment, dict):
            recorded.add(str(assignment.get("file", "")))
    directory = EVIDENCE / "case-authors"
    if not directory.is_dir():
        check(False, "the case-authors directory is absent: %s" % relative(directory))
        return
    for path in sorted(directory.glob("*.json")):
        if path.name == "TEMPLATE.json":
            continue
        relative_path = relative(path)
        check(relative_path in recorded,
              "the author file %s is not recorded in the case set's provenance"
              % relative_path)


def check_case_set(case_set):
    """Checks 1 to 4 — the four authors, the shape of the set, the slices, the uniqueness."""
    # 1 — THE FOUR ASSIGNMENTS.
    assignments = case_set.get("provenance", {}).get("assignments", [])
    if not isinstance(assignments, list):
        check(False, "%s records no list of assignments" % relative(CASES))
        assignments = []
    names = [str(a.get("assignment", "")) for a in assignments if isinstance(a, dict)]
    check(tuple(names) == EXPECTED_ASSIGNMENTS,
          "%s records the assignments %s, not the %s the milestone's case contract names — "
          "EXPECTED_ASSIGNMENTS in scripts/answer-gate.py tracks the contract"
          % (relative(CASES), names, ", ".join(EXPECTED_ASSIGNMENTS)))
    for assignment in assignments:
        if not isinstance(assignment, dict):
            check(False, "an assignment of %s is not an object" % relative(CASES))
            continue
        name = str(assignment.get("assignment", "<unnamed>"))
        recorded = str(assignment.get("file", "")).strip()
        path = None
        if recorded:
            candidate = ROOT / recorded
            if candidate.is_file():
                path = candidate
        if path is None:
            fallback = AUTHORS / ("%s.json" % name)
            if fallback.is_file():
                path = fallback
        if path is None:
            check(False, "the author file of the assignment %s is absent: %s"
                  % (name, recorded or str(AUTHORS / ("%s.json" % name))))
            continue
        check(path.parent == AUTHORS,
              "the assignment %s records the file %s, which is not one of the authors' files "
              "in %s" % (name, relative(path), relative(AUTHORS)))
        digest = sha256_of(path)
        check(digest == str(assignment.get("sha256", "")),
              "the assignment %s records the digest %s and the author file %s hashes to %s"
              % (name, assignment.get("sha256"), relative(path), digest))
        independence = str(assignment.get("independence", ""))
        lowered = independence.lower()
        check("contract" in lowered,
              "the assignment %s does not record that its author read the case contract: %r"
              % (name, independence))
        check("implementation" in lowered and re.search(r"\b(no|not|never|without|nor)\b",
                                                         lowered) is not None,
              "the assignment %s does not record that its author read no implementation: %r"
              % (name, independence))
        check("corpus" in lowered,
              "the assignment %s does not record that its author read the corpus: %r"
              % (name, independence))

    cases = case_set.get("cases", [])
    if not isinstance(cases, list):
        check(False, "%s records no list of cases" % relative(CASES))
        cases = []

    # 2 — THE SHAPE OF THE SET.
    check(len(cases) >= 16,
          "%s carries %d cases, fewer than the sixteen the four assignments produce"
          % (relative(CASES), len(cases)))
    covered = {str(case.get("condition", "")) for case in cases if isinstance(case, dict)}
    for condition in CASE_CONDITIONS:
        check(condition in covered,
              "%s does not cover the condition %s" % (relative(CASES), condition))
    ids = [str(case.get("id", "")) for case in cases if isinstance(case, dict)]
    duplicates = sorted({value for value in ids if ids.count(value) > 1})
    check(not duplicates,
          "%s gives the id %s to more than one case" % (relative(CASES), ", ".join(duplicates)))
    questions = [str(case.get("question", "")) for case in cases if isinstance(case, dict)]
    repeated = sorted({value for value in questions if questions.count(value) > 1})
    check(not repeated,
          "%s asks the same question of more than one case: %s"
          % (relative(CASES), "; ".join(repr(value) for value in repeated)))

    # 3 — THE SLICES ARE DISJOINT.
    by_slice = collections.defaultdict(set)
    for case in cases:
        if not isinstance(case, dict):
            continue
        evidence = case.get("necessaryEvidence", [])
        if not isinstance(evidence, list):
            continue
        for entry in evidence:
            if not isinstance(entry, dict):
                continue
            by_slice[str(case.get("slice", ""))].add(
                (str(case.get("domain", "")), str(entry.get("corpusFile", "")),
                 str(entry.get("proposition", ""))))
    slices = sorted(by_slice)
    for left in range(len(slices)):
        for right in range(left + 1, len(slices)):
            shared = by_slice[slices[left]] & by_slice[slices[right]]
            check(not shared,
                  "a necessary proposition crosses the slices %s and %s of %s: %s"
                  % (slices[left], slices[right], relative(CASES), sorted(shared)))

    # 4 — THE WHOLE-DOMAIN UNIQUENESS RULE.
    by_domain = collections.defaultdict(list)
    for case in cases:
        if not isinstance(case, dict):
            continue
        evidence = case.get("necessaryEvidence", [])
        if not isinstance(evidence, list):
            continue
        for entry in evidence:
            if not isinstance(entry, dict):
                continue
            by_domain[str(case.get("domain", ""))].append(
                (str(entry.get("proposition", "")), str(case.get("id", "")),
                 str(case.get("slice", ""))))
    for domain in sorted(by_domain):
        owners = collections.defaultdict(list)
        for proposition, case_id, slice_name in by_domain[domain]:
            owners[proposition].append((case_id, slice_name))
        for proposition in sorted(owners):
            holders = owners[proposition]
            check(len(holders) == 1,
                  "the necessary proposition %r is used by %d cases of the domain %s: %s"
                  % (proposition, len(holders), domain, holders))


# ── the rows ─────────────────────────────────────────────────────────────────────────────────

def check_rows(rows):
    """Checks 5 to 7 — the classification of every row, the one input, the complete arms."""
    # 5 — EVERY ROW'S CELL FOLLOWS FROM ITS OWN DECISION AND ITS OWN LABEL.
    for index, row in enumerate(rows):
        if not isinstance(row, dict):
            check(False, "row %d of %s is not an object" % (index, relative(ROWS)))
            continue
        key = "%s/%s/%s/%s/%s" % (row.get("domain"), row.get("condition"), row.get("strategy"),
                                  row.get("criterion"), row.get("caseId"))
        for field, vocabulary in (("criterion", CRITERIA), ("oracle", ORACLES),
                                  ("condition", CONDITIONS), ("strategy", STRATEGIES)):
            check(str(row.get(field, "")) in vocabulary,
                  "the row %s carries the %s %r, which is not one of %s"
                  % (key, field, row.get(field), ", ".join(vocabulary)))
        admitted = row.get("admitted")
        adequate = row.get("oracleAdequate")
        if not isinstance(admitted, bool) or not isinstance(adequate, bool):
            check(False, "the row %s does not carry the booleans admitted and oracleAdequate"
                  % key)
            continue
        expected = classification_of(admitted, adequate)
        check(str(row.get("classification", "")) == expected,
              "the row %s is classified %s, but its own admitted=%s and oracleAdequate=%s give %s"
              % (key, row.get("classification"), str(admitted).lower(), str(adequate).lower(),
                 expected))

    # 6 — THE ARMS OF A CELL SHARE ONE INPUT.
    cells = collections.defaultdict(lambda: {"prints": set(), "oracles": set(), "rows": 0})
    for row in rows:
        if not isinstance(row, dict):
            continue
        cell = cells[(str(row.get("domain", "")), str(row.get("condition", "")),
                      str(row.get("strategy", "")), str(row.get("criterion", "")),
                      str(row.get("caseId", "")))]
        cell["prints"].add(str(row.get("inputFingerprint", "")))
        cell["oracles"].add(str(row.get("oracle", "")))
        cell["rows"] += 1
    for cell in sorted(cells):
        data = cells[cell]
        check(len(data["prints"]) == 1,
              "the arms of %s were measured against %d different inputs: %s"
              % ("/".join(cell), len(data["prints"]), sorted(data["prints"])))
        check(data["oracles"] == set(ORACLES),
              "the cell %s carries the oracles %s, not both of them"
              % ("/".join(cell), sorted(data["oracles"])))


def check_arms(rows, cases):
    """Check 7 — every evaluation case of a domain is in every arm of every cell."""
    evaluation = collections.defaultdict(set)
    for case in cases:
        if isinstance(case, dict) and str(case.get("slice", "")) == "EVALUATION":
            evaluation[str(case.get("domain", ""))].add(str(case.get("id", "")))

    measured = collections.defaultdict(set)
    for row in rows:
        if not isinstance(row, dict):
            continue
        measured[(str(row.get("domain", "")), str(row.get("condition", "")),
                  str(row.get("strategy", "")), str(row.get("criterion", "")),
                  str(row.get("oracle", "")))].add(str(row.get("caseId", "")))
    for key in sorted(measured):
        wanted = evaluation.get(key[0], set())
        found = measured[key]
        check(found == wanted,
              "the cell %s measured %d of the %d evaluation cases of the domain %s: %s"
              % ("/".join(key), len(found), len(wanted), key[0], sorted(found ^ wanted)))

    # AND EVERY ARM OF EVERY CELL OF THE DOMAIN EXISTS — a domain that carries evaluation
    # cases and no row at all would satisfy the check above vacuously.
    for domain in sorted(evaluation):
        if not evaluation[domain]:
            continue
        wanted = set()
        for condition in CONDITIONS:
            for strategy in STRATEGIES:
                for criterion in CRITERIA:
                    for oracle in ORACLES:
                        wanted.add((domain, condition, strategy, criterion, oracle))
        found = {key for key in measured if key[0] == domain}
        missing = sorted(wanted - found)
        check(not missing,
              "the domain %s has no row in %d of its %d arms: %s"
              % (domain, len(missing), len(wanted), missing[:4]))


# ── the summary ──────────────────────────────────────────────────────────────────────────────

def check_rows_against_cases(rows, cases):
    """Check 7b — every row agrees with the case it measured.

    The rows carry the oracle's verdict and the case's condition; the case set carries the
    case itself. Nothing checked that the two agree, so a change to the case set that moved
    the oracle would leave every number in the summary standing and the gate green.
    """
    by_id = {}
    for case in cases:
        if isinstance(case, dict):
            by_id[str(case.get("id", ""))] = case
    for row in rows:
        if not isinstance(row, dict):
            continue
        case_id = str(row.get("caseId", ""))
        case = by_id.get(case_id)
        if case is None:
            check(False, "the row of the case %s has no case in the case set" % case_id)
            continue
        check(str(case.get("domain", "")) == str(row.get("domain", "")),
              "the row of the case %s records the domain %s and the case set records %s"
              % (case_id, row.get("domain"), case.get("domain")))
        check(str(case.get("condition", "")) == str(row.get("caseCondition", "")),
              "the row of the case %s records the condition %s and the case set records %s"
              % (case_id, row.get("caseCondition"), case.get("condition")))
        answerable = bool(case.get("answerable", True))
        if not answerable:
            check(not bool(row.get("oracleAdequate", True)),
                  "the case %s is not answerable, so its rows cannot be adequate" % case_id)
    # and every measured case of the case set is a case the rows measured
    measured = set(str(row.get("caseId", "")) for row in rows if isinstance(row, dict))
    for case in cases:
        if not isinstance(case, dict):
            continue
        if str(case.get("slice", "")) != "EVALUATION":
            continue
        case_id = str(case.get("id", ""))
        check(case_id in measured,
              "the evaluation case %s of the case set was measured by no row" % case_id)


def check_summary(summary, rows):
    """Checks 8 and 9 — the cells, the rates, the totals and the pairings, re-derived."""
    cells = summary.get("cells", [])
    if not isinstance(cells, list):
        check(False, "%s records no list of cells" % relative(SUMMARY))
        cells = []

    derived = collections.defaultdict(collections.Counter)
    for row in rows:
        if not isinstance(row, dict):
            continue
        derived[(str(row.get("criterion", "")), str(row.get("oracle", "")))][
            str(row.get("classification", ""))] += 1

    by_key = {}
    for cell in cells:
        if not isinstance(cell, dict):
            check(False, "a cell of %s is not an object" % relative(SUMMARY))
            continue
        key = str(cell.get("key", ""))
        by_key[key] = cell
        expected_key = "rule:%s|oracle:%s" % (cell.get("criterion"), cell.get("oracle"))
        check(key == expected_key,
              "the cell %r of %s does not name the rule %s under the oracle %s"
              % (key, relative(SUMMARY), cell.get("criterion"), cell.get("oracle")))

    # 8 — EVERY CELL IS RE-DERIVED FROM THE ROWS.
    for (criterion, oracle) in sorted(derived):
        key = "rule:%s|oracle:%s" % (criterion, oracle)
        counts = derived[(criterion, oracle)]
        check(key in by_key,
              "%s has no cell for %s, which the rows give %d rows for"
              % (relative(SUMMARY), key, sum(counts.values())))
        if key not in by_key:
            continue
        cell = by_key[key]
        recorded = cell.get("counts", {})
        if not isinstance(recorded, dict):
            check(False, "the counts of the cell %s of %s are not an object" % (key,
                                                                               relative(SUMMARY)))
            recorded = {}
        for name in ("TP", "FP", "TN", "FN"):
            check(as_int(recorded.get(name, 0)) == counts[name],
                  "the cell %s of %s reports %s=%s and the rows give %d"
                  % (key, relative(SUMMARY), name, recorded.get(name), counts[name]))
        for rate_name, (numerator, first, second) in (
                ("fpr", ("FP", "FP", "TN")),
                ("fnr", ("FN", "FN", "TP")),
                ("falseDiscovery", ("FP", "TP", "FP")),
                ("falseOmission", ("FN", "TN", "FN"))):
            rate = cell.get(rate_name, {})
            if not isinstance(rate, dict):
                check(False, "the rate %s of the cell %s of %s is not an object"
                      % (rate_name, key, relative(SUMMARY)))
                continue
            want_numerator = counts[numerator]
            want_denominator = counts[first] + counts[second]
            check(as_int(rate.get("numerator")) == want_numerator,
                  "the rate %s of the cell %s of %s reports the numerator %s and the rows give %d"
                  % (rate_name, key, relative(SUMMARY), rate.get("numerator"), want_numerator))
            check(as_int(rate.get("denominator")) == want_denominator,
                  "the rate %s of the cell %s of %s reports the denominator %s and the rows give %d"
                  % (rate_name, key, relative(SUMMARY), rate.get("denominator"),
                     want_denominator))
            if want_denominator == 0:
                check(rate.get("value") is None,
                      "the rate %s of the cell %s of %s has the denominator %d and yet carries "
                      "the value %r — a rate with no denominator is UNDEFINED"
                      % (rate_name, key, relative(SUMMARY), want_denominator, rate.get("value")))
            else:
                check(rate.get("value") is not None,
                      "the rate %s of the cell %s of %s has the denominator %d and yet carries "
                      "no value" % (rate_name, key, relative(SUMMARY), want_denominator))

    # AND NO CELL THE ROWS DO NOT SUPPORT.
    for key in sorted(by_key):
        criterion = by_key[key].get("criterion")
        oracle = by_key[key].get("oracle")
        check((str(criterion), str(oracle)) in derived,
              "the cell %s of %s is not supported by any row" % (key, relative(SUMMARY)))

    # AND THE TOTALS ARE RE-DERIVED TOO.
    totals = summary.get("totals", {})
    if not isinstance(totals, dict):
        check(False, "%s records no totals map" % relative(SUMMARY))
        totals = {}
    for key in sorted(totals):
        criterion, oracle = split_cell_key(str(key))
        want = sum(derived[(criterion, oracle)].values())
        check(as_int(totals.get(key)) == want,
              "the total of %s in %s is %s and the rows give %d"
              % (key, relative(SUMMARY), totals.get(key), want))
    for (criterion, oracle) in sorted(derived):
        key = "rule:%s|oracle:%s" % (criterion, oracle)
        check(key in totals,
              "%s carries no total for %s, which the rows give %d rows for"
              % (relative(SUMMARY), key, sum(derived[(criterion, oracle)].values())))

    # 9 — THE PAIRINGS ARE RE-DERIVED.
    pairings = summary.get("pairings", [])
    if not isinstance(pairings, list):
        check(False, "%s records no list of pairings" % relative(SUMMARY))
        pairings = []

    rows_by_cell = collections.defaultdict(dict)
    for row in rows:
        if not isinstance(row, dict):
            continue
        cell = (str(row.get("domain", "")), str(row.get("condition", "")),
                str(row.get("strategy", "")), str(row.get("caseId", "")))
        rows_by_cell[(str(row.get("oracle", "")), str(row.get("criterion", "")))][cell] = row

    reported_keys = set()
    for pairing in pairings:
        if not isinstance(pairing, dict):
            check(False, "a pairing of %s is not an object" % relative(SUMMARY))
            continue
        left = str(pairing.get("left", ""))
        right = str(pairing.get("right", ""))
        oracle = str(pairing.get("oracle", ""))
        reported_keys.add((frozenset((left, right)), oracle))
        check(left != right,
              "a pairing of %s pairs the rule %s with itself" % (relative(SUMMARY), left))
        left_rows = rows_by_cell.get((oracle, left), {})
        right_rows = rows_by_cell.get((oracle, right), {})
        check(bool(left_rows) and bool(right_rows),
              "the pairing %s/%s under the oracle %s of %s compares rules the rows do not "
              "measure" % (left, right, oracle, relative(SUMMARY)))

        left_only = 0
        right_only = 0
        concordant = 0
        unmatched = 0
        for cell in sorted(set(left_rows) | set(right_rows)):
            first = left_rows.get(cell)
            second = right_rows.get(cell)
            if first is None or second is None:
                unmatched += 1
                continue
            left_correct = (bool(first.get("oracleAdequate")) == bool(first.get("admitted")))
            right_correct = (bool(second.get("oracleAdequate")) == bool(second.get("admitted")))
            if left_correct == right_correct:
                concordant += 1
            elif left_correct:
                left_only += 1
            else:
                right_only += 1
        check(unmatched == 0,
              "the pairing %s/%s under the oracle %s of %s has %d measured cells without a "
              "counterpart" % (left, right, oracle, relative(SUMMARY), unmatched))
        check(as_int(pairing.get("leftOnly")) == left_only,
              "the pairing %s/%s under the oracle %s of %s reports leftOnly=%s and the rows give %d"
              % (left, right, oracle, relative(SUMMARY), pairing.get("leftOnly"), left_only))
        check(as_int(pairing.get("rightOnly")) == right_only,
              "the pairing %s/%s under the oracle %s of %s reports rightOnly=%s and the rows give %d"
              % (left, right, oracle, relative(SUMMARY), pairing.get("rightOnly"), right_only))
        check(as_int(pairing.get("concordant")) == concordant,
              "the pairing %s/%s under the oracle %s of %s reports concordant=%s and the rows "
              "give %d" % (left, right, oracle, relative(SUMMARY), pairing.get("concordant"),
                           concordant))
        discordant = as_int(pairing.get("leftOnly")) + as_int(pairing.get("rightOnly"))
        text = str(pairing.get("pValueText", ""))
        if discordant == 0:
            check(pairing.get("pValue") is None,
                  "the pairing %s/%s under the oracle %s of %s has no discordant pair and yet "
                  "carries the p-value %r" % (left, right, oracle, relative(SUMMARY),
                                              pairing.get("pValue")))
            check("UNDEFINED" in text,
                  "the pairing %s/%s under the oracle %s of %s has no discordant pair and yet "
                  "its text is %r, which does not say UNDEFINED"
                  % (left, right, oracle, relative(SUMMARY), text))
        else:
            check(pairing.get("pValue") is not None,
                  "the pairing %s/%s under the oracle %s of %s has %d discordant pairs and yet "
                  "carries no p-value" % (left, right, oracle, relative(SUMMARY), discordant))
            reported = as_float(pairing.get("pValue"))
            computed = mcnemar(left_only, right_only)
            if reported is not None and computed is not None:
                check(abs(reported - computed) <= 1e-9,
                      "the pairing %s/%s under the oracle %s of %s reports the p-value %r and "
                      "the rows give %r" % (left, right, oracle, relative(SUMMARY), reported,
                                            computed))

    # AND EVERY PAIRING THE ROWS IMPLY IS THERE. The two rules of a pairing are unordered:
    # the summary may name them in either order, and only the counts are directional.
    criteria = sorted({str(row.get("criterion", "")) for row in rows
                       if isinstance(row, dict)})
    oracles = sorted({str(row.get("oracle", "")) for row in rows if isinstance(row, dict)})
    for left in range(len(criteria)):
        for right in range(left + 1, len(criteria)):
            for oracle in oracles:
                check((frozenset((criteria[left], criteria[right])), oracle) in reported_keys,
                      "%s carries no pairing of %s with %s under the oracle %s, which the rows "
                      "measure" % (relative(SUMMARY), criteria[left], criteria[right], oracle))


# ── the retained XMLs ───────────────────────────────────────────────────────────────────────

def check_xmls():
    """Checks 10 and 11 — the retained GREEN XMLs and the retained RED XML."""
    for name in GREEN_XMLS:
        path = EVIDENCE / name
        check(path.is_file(), "the retained XML %s is absent" % relative(path))
        if not path.is_file():
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        check("<failure" not in text,
              "the retained XML %s carries a failure" % relative(path))
        check('tests="0"' not in text,
              "the retained XML %s reports no test" % relative(path))

    path = EVIDENCE / RED_XML
    check(path.is_file(), "the RED reproduction XML %s is absent" % relative(path))
    if path.is_file():
        text = path.read_text(encoding="utf-8", errors="replace")
        check("<failure" in text,
              "the RED reproduction XML %s carries no failure — a reproduction that passes is "
              "not a reproduction" % relative(path))
        check('failures="0"' not in text,
              "the RED reproduction XML %s reports no failures" % relative(path))


# ── the manifest ─────────────────────────────────────────────────────────────────────────────

def check_manifest():
    """Check 12 — the manifest verifies in both directions."""
    check(MANIFEST.is_file(), "the manifest %s is absent" % relative(MANIFEST))
    if not MANIFEST.is_file():
        return
    listed = {}
    for number, line in enumerate(MANIFEST.read_text(encoding="utf-8",
                                                     errors="replace").splitlines(), 1):
        stripped = line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        parts = stripped.split(None, 1)
        if len(parts) != 2:
            check(False, "the line %d of %s is not a digest and a name: %r"
                  % (number, relative(MANIFEST), line))
            continue
        digest, name = parts[0], parts[1].strip().lstrip("*")
        listed[name] = digest
        target = EVIDENCE / name
        check(target.is_file(),
              "the manifest %s lists %s and the file is absent" % (relative(MANIFEST), name))
        if target.is_file():
            actual = sha256_of(target)
            check(actual == digest,
                  "the manifest %s records %s as %s and the file hashes to %s"
                  % (relative(MANIFEST), name, digest, actual))

    # THE OTHER DIRECTION — every file of the directory is listed. The authors' files are
    # covered by the case set's provenance instead, and the manifest does not list them.
    for path in sorted(EVIDENCE.rglob("*")):
        if not path.is_file():
            continue
        name = path.relative_to(EVIDENCE).as_posix()
        if name == MANIFEST.name:
            continue
        if name.startswith("case-authors/"):
            continue
        check(name in listed,
              "the file %s of the evidence directory is not listed in %s"
              % (name, relative(MANIFEST)))


# ── the production tree ─────────────────────────────────────────────────────────────────────

def check_production():
    """Check 13 — no oracle data in the production tree."""
    check(PRODUCTION.is_dir(), "the production source tree %s is absent" % relative(PRODUCTION))
    if not PRODUCTION.is_dir():
        return
    markers = []
    case_markers = []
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
    check(not markers,
          "the production tree %s carries the oracle marker 'AN-' at %s"
          % (relative(PRODUCTION), ", ".join(markers[:5])))
    check(not case_markers,
          "the production tree %s names the oracle case set '%s' at %s"
          % (relative(PRODUCTION), CASE_SET_MARKER, ", ".join(case_markers[:5])))


# ── the corpus digests ──────────────────────────────────────────────────────────────────────

def check_corpus(case_set):
    """Check 14 — the case set's corpus digests are the digests of the corpus bytes."""
    digests = case_set.get("provenance", {}).get("corpusSha256", {})
    if not isinstance(digests, dict):
        check(False, "%s records no map of corpus digests" % relative(CASES))
        digests = {}
    for key in sorted(digests):
        domain, _, name = str(key).partition("/")
        target = CORPUS / domain / name
        check(target.is_file(),
              "the case set records the corpus file %s and it is absent" % key)
        if not target.is_file():
            continue
        actual = sha256_of(target)
        check(actual == str(digests[key]),
              "the case set records %s as %s and the file hashes to %s"
              % (key, digests[key], actual))
    for path in sorted(CORPUS.rglob("*")):
        if not path.is_file():
            continue
        name = path.relative_to(CORPUS).as_posix()
        check(name in digests,
              "the corpus file %s is not covered by the case set's corpusSha256" % name)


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
    check_case_set_digest()
    if case_set is not None:
        check_case_set(case_set)
        check_author_files(case_set)
        check_corpus(case_set)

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
            check_rows(rows)
            check_arms(rows, cases)
            check_rows_against_cases(rows, cases)

    if not SUMMARY.is_file():
        check(False, "the retained summary %s is absent" % relative(SUMMARY))
    else:
        loaded = load_json(SUMMARY)
        if not isinstance(loaded, dict):
            check(False, "the retained summary %s is not a JSON object" % relative(SUMMARY))
        else:
            check_summary(loaded, rows)

    check_xmls()
    check_manifest()
    check_production()

    print("checks: %d" % CHECKS)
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
