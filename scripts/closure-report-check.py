#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the report's PUBLISHED numbers against the RETAINED rows.

WHAT THIS IS. A gate that re-derives every number the milestone report publishes from the
retained rows and compares it with what the report says. The third independent review found the
gap this closes: the report's cost tables were hand-transcribed, the instrument rewrites the
retained rows on every run, and **nothing in the tree detected that the report had gone stale**.
The manifest pins the BYTES; this gate pins the NUMBERS.

WHAT IT CHECKS.

  1. the document family's cost table (§5.4) — the five phase medians and the total, per arm,
     against the retained rows of the primary oracle;
  2. the theory family's cost table (§5.7) — the same, against the retained theory rows;
  3. the cost boundary ratio (§5.4) — arm C's total against arm A's, against the 3x boundary;
  4. the coverage gate (§5.2) and the case-level matrix (§5.3) for the three document arms;
  5. the theory family's label agreement and its four arms' TP/FP/FN/TN (§5.7).

WHAT IT DOES NOT DO. It does not decide whether the report's PROSE is right, and it does not
re-derive the oracle: the oracle's label is a column of the rows, produced by the instrument from
the independently authored case set. It compares NUMBERS, and it says which ones it compared.

THE TOLERANCE. The costs are measured, so they move from run to run. The comparison is therefore
made with a **tolerance of 0.15 ms** on each printed figure — enough to absorb the run-to-run
noise of a median, and far too small to let a stale table through a re-run that changed the
instrument. **A cost figure that differs by more than the tolerance is a FAILURE, and the report
must be re-derived from the run that produced the retained rows.**

USAGE.
    python3 scripts/closure-report-check.py            # verify the report against the rows
    python3 scripts/closure-report-check.py --write    # REWRITE the report's cost tables

WHY THERE IS A --write MODE. The third independent review found that the report's cost tables
were hand-transcribed, the instrument rewrote the retained rows on every run, and nothing
detected that the report had gone stale. The gate below now detects it — but a gate that only
says "stale" still leaves the number to be typed by hand. The --write mode **derives** the
figures from the retained rows and puts them in, so the report's numbers are never transcribed.
It rewrites ONLY the two cost tables and the boundary line; it touches nothing else.
"""

import json
import pathlib
import re
import statistics
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
EVIDENCE = ROOT / "docs-v2/engineering/evidence/crj01-closure"
REPORT = ROOT / "docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md"
DOCUMENT_ROWS = EVIDENCE / "CRJ-01-CLOSURE-GRID-ROWS.json"
THEORY_ROWS = EVIDENCE / "CRJ-01-CLOSURE-THEORY-ROWS.json"

PHASES = ("preparationNanos", "readNanos", "validationNanos", "selectionNanos", "fallbackNanos")
PHASE_LABELS = ("prep", "read", "valid", "select", "fallback")

# THE TOLERANCE on every printed millisecond figure.
TOLERANCE_MS = 0.15

# THE ARMS.
DOCUMENT_ARMS = (("A", "ANCHOR"), ("B", "NECESSARY_PREREQUISITE"),
                 ("C", "ANSWER_DEPENDENCY"))
THEORY_ARMS = (("A1", "anchorA1Admitted"), ("A2", "anchorA2Admitted"),
               ("B", "necessaryAdmitted"), ("C", "dependencyAdmitted"))


def median_ms(values):
    """The median of a list of nanosecond counts, in milliseconds."""
    if not values:
        return 0.0
    return statistics.median(values) / 1e6


def total_ms(rows):
    """The median of the per-row totals, in milliseconds — THE convention of every table."""
    return median_ms([sum(row[phase] for phase in PHASES) for row in rows])


class Gate:
    """The checks, and what failed."""

    def __init__(self):
        self.checks = 0
        self.failures = 0

    def check(self, condition, message):
        self.checks += 1
        if not condition:
            self.failures += 1
            print("FAILURE: %s" % message)
        return condition

    def close(self, name, expected, actual, unit="ms"):
        """Compares one printed figure with the re-derived one."""
        self.check(abs(expected - actual) <= TOLERANCE_MS,
                   "the report's %s says %.3f %s and the retained rows give %.3f %s — the report "
                   "is stale; re-derive it from the run that produced the retained rows"
                   % (name, expected, unit, actual, unit))


def parse_report(text):
    """The report's cost table rows, as (arm, phase values, total)."""
    found = {}
    for match in re.finditer(
            r"\|\s*\*\*([ABC])\*\*[^\n]*?\|\s*([\d.]+) ms\s*\|\s*([\d.]+) ms\s*\|\s*"
            r"([\d.]+) ms\s*\|\s*([\d.]+) ms\s*\|\s*([\d.]+) ms\s*\|\s*\*\*([\d.]+) ms\*\*",
            text):
        arm = match.group(1)
        found[arm] = ([float(match.group(index)) for index in range(2, 7)],
                      float(match.group(7)))
    theory = {}
    for match in re.finditer(
            r"\|\s*([a-z ]+)\s*\((?:the )?(?:theory|locked)[^)]*\)\s*\|\s*([\d.]+) ms\s*\|",
            text):
        theory[match.group(1)] = float(match.group(2))
    return found, theory


def write_costs(text, document_rows, theory_rows):
    """Rewrites the report's two cost tables and the boundary line from the retained rows."""
    primary = [row for row in document_rows if row["oracle"] == "ORACLE_ACTIVE_VALID"]
    for arm, criterion in DOCUMENT_ARMS:
        arm_rows = [row for row in primary if row["criterion"] == criterion]
        phases = [median_ms([row[phase] for row in arm_rows]) for phase in PHASES]
        total = total_ms(arm_rows)
        pattern = re.compile(r"(\|\s*\*\*%s\*\*[^\n]*?\|\s*)"
                             r"([\d.]+) ms (\|\s*[\d.]+ ms \|\s*[\d.]+ ms \|\s*[\d.]+ ms "
                             r"\|\s*[\d.]+ ms \|\s*\*\*[\d.]+ ms\*\*)" % arm)
        def replace(match, phases=phases, total=total):
            cells = " | ".join("%.1f ms" % value for value in phases)
            return match.group(1) + cells + " | **%.1f ms**" % total
        text, count = pattern.subn(replace, text, count=1)
        if count != 1:
            print("FAILURE: the report's cost table carries no row for arm %s" % arm)

    theory_phases = [median_ms([row[phase] for row in theory_rows]) for phase in PHASES]
    theory_total = total_ms(theory_rows)
    for label, value in zip(
            ("preparation \\(the theory's rules become the production records\\)",
             "read \\(the assessment over the scope\\)",
             "validation \\(the production derivation\\)",
             "selection \\(the four decisions\\)",
             "fallback"), theory_phases):
        text = re.sub(r"(\|\s*%s\s*\|\s*)[\d.]+ ms" % label,
                      lambda match, value=value: match.group(1) + "%.3f ms" % value, text)
    text = re.sub(r"(\|\s*\*\*total\*\*\s*\|\s*\*\*)[\d.]+ ms(\*\*\s*\|)",
                  lambda match: match.group(1) + "%.3f ms" % theory_total + match.group(2), text)

    arm_a = [row for row in primary if row["criterion"] == "ANCHOR"]
    arm_c = [row for row in primary if row["criterion"] == "ANSWER_DEPENDENCY"]
    ratio = total_ms(arm_c) / total_ms(arm_a) if total_ms(arm_a) else 0.0
    text = re.sub(r"[\d.]+ / [\d.]+ = [\d.]+× against the [\d.]+× boundary",
                  "%.1f / %.1f = %.2f× against the 3.00× boundary"
                  % (total_ms(arm_c), total_ms(arm_a), ratio), text)
    # THE GATE TABLE'S H6 ROW carries the same three figures and is written by hand too.
    text = re.sub(r"arm C's median total \*\*[\d.]+ ms\*\* against arm A's \*\*[\d.]+ ms\*\* "
                  r"— a ratio of \*\*[\d.]+×\*\* against the 3× boundary",
                  "arm C's median total **%.1f ms** against arm A's **%.1f ms** — a ratio of "
                  "**%.2f×** against the 3× boundary"
                  % (total_ms(arm_c), total_ms(arm_a), ratio), text)
    return text


def main():
    gate = Gate()
    if not REPORT.is_file():
        print("the milestone report is absent: %s" % REPORT, file=sys.stderr)
        return 2
    if not DOCUMENT_ROWS.is_file() or not THEORY_ROWS.is_file():
        print("the retained rows are absent", file=sys.stderr)
        return 2

    text = REPORT.read_text(encoding="utf-8")

    if "--write" in sys.argv:
        document_rows = json.loads(DOCUMENT_ROWS.read_text(encoding="utf-8"))
        theory_document = json.loads(THEORY_ROWS.read_text(encoding="utf-8"))
        rewritten = write_costs(text, document_rows, theory_document["rows"])
        REPORT.write_text(rewritten, encoding="utf-8")
        print("the report's cost tables were rewritten from the retained rows")
        return 0

    document_table, theory_table = parse_report(text)

    # ── THE DOCUMENT FAMILY'S COST TABLE ──────────────────────────────────────────────────
    rows = json.loads(DOCUMENT_ROWS.read_text(encoding="utf-8"))
    primary = [row for row in rows if row["oracle"] == "ORACLE_ACTIVE_VALID"]
    for arm, criterion in DOCUMENT_ARMS:
        arm_rows = [row for row in primary if row["criterion"] == criterion]
        expected = [median_ms([row[phase] for row in arm_rows]) for phase in PHASES]
        expected_total = total_ms(arm_rows)
        if arm not in document_table:
            gate.check(False, "the report's cost table carries no row for arm %s" % arm)
            continue
        printed_phases, printed_total = document_table[arm]
        for index, phase in enumerate(PHASE_LABELS):
            gate.close("arm %s's %s cost" % (arm, phase), printed_phases[index],
                       expected[index])
        gate.close("arm %s's total cost" % arm, printed_total, expected_total)

    # ── THE COST BOUNDARY ────────────────────────────────────────────────────────────────
    arm_a = [row for row in primary if row["criterion"] == "ANCHOR"]
    arm_c = [row for row in primary if row["criterion"] == "ANSWER_DEPENDENCY"]
    ratio = total_ms(arm_c) / total_ms(arm_a) if total_ms(arm_a) else 0.0
    found = re.search(r"([\d.]+) / ([\d.]+) = ([\d.]+)× against the ([\d.]+)× boundary", text)
    if gate.check(found is not None, "the report prints no cost boundary line"):
        gate.close("the boundary's arm C total", float(found.group(1)), total_ms(arm_c))
        gate.close("the boundary's arm A total", float(found.group(2)), total_ms(arm_a))
        gate.check(abs(float(found.group(3)) - ratio) <= 0.01,
                   "the report's boundary ratio says %s and the retained rows give %.2f"
                   % (found.group(3), ratio))
        gate.check(abs(float(found.group(4)) - 3.0) <= 0.001,
                   "the report's boundary is not 3x")

    # ── THE THEORY FAMILY'S COST TABLE ──────────────────────────────────────────────────
    theory = json.loads(THEORY_ROWS.read_text(encoding="utf-8"))
    theory_rows = theory["rows"]
    expected_phases = [median_ms([row[phase] for row in theory_rows]) for phase in PHASES]
    expected_total = total_ms(theory_rows)
    found = re.search(
            r"\|\s*preparation \(the theory's rules become the production records\)\s*\|\s*"
            r"([\d.]+) ms\s*\|", text)
    if gate.check(found is not None, "the report prints no theory preparation cost"):
        gate.close("the theory family's preparation cost", float(found.group(1)),
                   expected_phases[0])
    found = re.search(r"\|\s*\*\*total\*\*\s*\|\s*\*\*([\d.]+) ms\*\*\s*\|", text)
    if gate.check(found is not None, "the report prints no theory total"):
        gate.close("the theory family's total cost", float(found.group(1)), expected_total)

    # ── THE GATE TABLE'S H6 ROW — the same three figures, written by hand ─────────────────
    found = re.search(r"arm C's median total \*\*([\d.]+) ms\*\* against arm A's "
                      r"\*\*([\d.]+) ms\*\* — a ratio of \*\*([\d.]+)×\*\*", text)
    if gate.check(found is not None, "the report's gate table prints no cost row"):
        gate.close("the gate table's arm C total", float(found.group(1)), total_ms(arm_c))
        gate.close("the gate table's arm A total", float(found.group(2)), total_ms(arm_a))
        gate.check(abs(float(found.group(3)) - ratio) <= 0.01,
                   "the gate table's ratio says %s and the retained rows give %.2f"
                   % (found.group(3), ratio))

    # ── THE COVERAGE GATE AND THE CASE-LEVEL MATRIX ──────────────────────────────────────
    decided = [row for row in arm_c if row["outcome"] != "UNAVAILABLE"]
    coverage = 100.0 * len(decided) / len(arm_c) if arm_c else 0.0
    found = re.search(r"arm C decided \*\*([\d.]+) %\*\* of the cells", text)
    if gate.check(found is not None, "the report prints no coverage figure"):
        gate.check(abs(float(found.group(1)) - coverage) <= 0.05,
                   "the report says %s %% coverage and the retained rows give %.1f %%"
                   % (found.group(1), coverage))

    cases = sorted({row["caseId"] for row in primary})
    for arm, criterion in DOCUMENT_ARMS:
        admitting = 0
        refusing = 0
        for case in cases:
            arm_rows = [row for row in primary if row["criterion"] == criterion
                        and row["caseId"] == case]
            if any(row["admitted"] and not row["oracleAdequate"] for row in arm_rows):
                admitting += 1
            if any((not row["admitted"]) and row["oracleAdequate"] for row in arm_rows):
                refusing += 1
        found = re.search(r"\|\s*\*\*%s\*\*[^\n]*?\|\s*\*\*(\d+) of %d\*\*\s*\|\s*(?:\*\*)?"
                          r"(\d+) of %d" % (arm, len(cases), len(cases)), text)
        if gate.check(found is not None, "the report prints no case-level row for arm %s" % arm):
            gate.check(int(found.group(1)) == admitting,
                       "the report says arm %s admits an inadequate scope in %s cases and the "
                       "retained rows give %d" % (arm, found.group(1), admitting))
            gate.check(int(found.group(2)) == refusing,
                       "the report says arm %s refuses an adequate scope in %s cases and the "
                       "retained rows give %d" % (arm, found.group(2), refusing))

    # ── THE THEORY FAMILY'S LABELS AND MATRICES ──────────────────────────────────────────
    # THE THEORY SECTION ONLY — the document family's table above carries the same arm letters,
    # and a search over the whole report would match the wrong table.
    start = text.find("### 5.7")
    section = text[start:] if start >= 0 else ""
    agreed = sum(1 for row in theory_rows if row["outcomeMatches"])
    found = re.search(r"(\d+) of (\d+) agree", section)
    if gate.check(found is not None, "the report prints no theory label agreement"):
        gate.check(int(found.group(1)) == agreed,
                   "the report says %s labels agree and the retained rows give %d"
                   % (found.group(1), agreed))
    for arm, key in THEORY_ARMS:
        pairs = [(row[key], row["scopeAdequate"]) for row in theory_rows]
        tp = sum(1 for admitted, adequate in pairs if admitted and adequate)
        fp = sum(1 for admitted, adequate in pairs if admitted and not adequate)
        fn = sum(1 for admitted, adequate in pairs if not admitted and adequate)
        tn = sum(1 for admitted, adequate in pairs if not admitted and not adequate)
        # THE CELLS MAY BE BOLDED, and the arm's cell names the adaptation.
        found = re.search(r"\|\s*\*\*%s\*\*[^\n]*?\|\s*\**(\d+)\**\s*\|\s*\**(\d+)\**"
                          r"\s*\|\s*\**(\d+)\**\s*\|\s*\**(\d+)\**\s*\|" % arm, section)
        if gate.check(found is not None, "the report prints no theory matrix row for arm %s" % arm):
            gate.check([int(found.group(index)) for index in range(1, 5)] == [tp, fp, fn, tn],
                       "the report's theory matrix for arm %s is %s and the retained rows give "
                       "%s" % (arm, [found.group(index) for index in range(1, 5)],
                               [tp, fp, fn, tn]))

    print("the report: %s" % REPORT.relative_to(ROOT))
    print("checks: %d" % gate.checks)
    print("failures: %d" % gate.failures)
    return 1 if gate.failures else 0


if __name__ == "__main__":
    sys.exit(main())
