#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the measurement, read off the retained raw rows.

WHAT THIS IS. The preregistration (§9) fixes the unit of analysis, the denominators, the
confusion matrices, the coverage numbers, the cost boundary and the paired test. This script
reads the retained rows and computes exactly those quantities. It computes NOTHING that is not
in the rows: every number it prints is a count over the rows or a median over the rows, and the
rows are retained verbatim next to it.

WHAT IT DOES NOT DO. It does not decide, and it does not re-derive the oracle: the oracle's
label is a column of the rows (`oracleAdequate`), produced by the instrument from the
independently authored case set. It does not fold the two false rates together, and it writes
`UNDEFINED (0 denominator)` where a denominator is empty.

USAGE.
    python3 scripts/closure-analysis.py [--oracle ORACLE_ACTIVE_VALID]
"""

import argparse
import collections
import json
import pathlib
import statistics
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
ROWS = ROOT / "docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-GRID-ROWS.json"

# THE THREE RULES — the arms of the comparison, named as the preregistration names them.
ARMS = (
    ("A", "ANCHOR", "the incumbent: the scope must hold the claim the reading would cite first"),
    ("B", "NECESSARY_PREREQUISITE", "the ablation: the scope must carry the task's necessary evidence"),
    ("C", "ANSWER_DEPENDENCY", "the closure: the scope must carry a sufficient set of the answer's evidence"),
)

# THE COST PHASES — §9.5. The full cost is their sum; each is reported separately.
PHASES = ("preparationNanos", "readNanos", "validationNanos", "selectionNanos", "fallbackNanos")


def median_ms(values):
    """The median of a list of nanosecond counts, in milliseconds."""
    if not values:
        return 0.0
    return statistics.median(values) / 1e6


def exact_mcnemar(left_only, right_only):
    """The exact two-sided McNemar binomial on the discordant pairs.

    The denominator is the number of discordant pairs, the test is exact and in integer
    arithmetic, and a zero denominator is written UNDEFINED (0 discordant pairs).
    """
    discordant = left_only + right_only
    if discordant == 0:
        return "UNDEFINED (0 discordant pairs)", 0
    tail = 0.0
    for k in range(0, min(left_only, right_only) + 1):
        tail += _binomial(discordant, k)
    p = min(1.0, 2.0 * tail)
    return "%.10f" % p, discordant


def _binomial(n, k):
    return math_comb(n, k) * 0.5 ** n


def math_comb(n, k):
    from math import comb
    return comb(n, k)


def case_verdict(rows_for_case):
    """The case-level verdict of one arm over one case's rows — §9.1.

    A case is ADMITTING if the arm admitted any scope the oracle calls inadequate, and
    REFUSING if the arm refused any scope the oracle calls adequate. A case may be both.
    """
    admitting = any(r["admitted"] and not r["oracleAdequate"] for r in rows_for_case)
    refusing = any((not r["admitted"]) and r["oracleAdequate"] for r in rows_for_case)
    return admitting, refusing


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--oracle", default="ORACLE_ACTIVE_VALID",
                        help="the oracle the primary comparison is computed over")
    arguments = parser.parse_args()

    if not ROWS.is_file():
        print("the retained rows are absent: %s" % ROWS, file=sys.stderr)
        return 2
    rows = json.loads(ROWS.read_text(encoding="utf-8"))
    print("rows: %d" % len(rows))
    print("oracle: %s" % arguments.oracle)
    print()

    primary = [r for r in rows if r["oracle"] == arguments.oracle]
    print("=== the rows of this oracle: %d ===" % len(primary))
    print()

    # ── §9.3 THE OUTCOME MIX ───────────────────────────────────────────────────────────────
    print("=== the outcome mix (the fourth number, §9.3) ===")
    mix = collections.Counter(r["outcome"] for r in primary)
    for outcome in ("UNAVAILABLE", "SUFFICIENT", "INVALIDATED", "CONFLICTING"):
        print("  %-12s %3d of %d" % (outcome, mix.get(outcome, 0), len(primary)))
    print()

    # ── §9.3 COVERAGE, CANDIDATE-ONLY, FALLBACK ───────────────────────────────────────────
    print("=== coverage, candidate-only, fallback (§9.3) ===")
    arm_rows = {}
    for name, criterion, _ in ARMS:
        arm_rows[name] = [r for r in primary if r["criterion"] == criterion]
    decided = [r for r in arm_rows["C"] if r["outcome"] != "UNAVAILABLE"]
    fallback = [r for r in arm_rows["C"] if r["outcome"] == "UNAVAILABLE"]
    # THE CANDIDATE-ONLY CELLS — the cells arm C's own judgement differs from arm A's in. The
    # rows are one per (case, condition, strategy, criterion, oracle), so the pairing is over
    # the other four.
    paired = collections.defaultdict(dict)
    for row in primary:
        paired[(row["caseId"], row["condition"], row["strategy"], row["oracle"])][
            row["criterion"]] = row
    candidate_only = [group["ANSWER_DEPENDENCY"] for group in paired.values()
                      if "ANCHOR" in group and "ANSWER_DEPENDENCY" in group
                      and group["ANSWER_DEPENDENCY"]["admitted"] != group["ANCHOR"]["admitted"]]
    print("  arm C coverage      : %d of %d (%.1f%%) — the cells it DECIDED in "
          "(the outcome is not UNAVAILABLE)" % (len(decided), len(arm_rows["C"]),
                                                100.0 * len(decided) / len(arm_rows["C"])))
    print("  arm C derived set   : %d of %d (%.1f%%) — the cells it produced a NON-EMPTY "
          "requirement set in (the instrument's own column)" % (
              len([r for r in arm_rows["C"] if r["derived"]]), len(arm_rows["C"]),
              100.0 * len([r for r in arm_rows["C"] if r["derived"]]) / len(arm_rows["C"])))
    print("  arm C fallback      : %d of %d (%.1f%%) — the cells it returned the incumbent's "
          "verdict in" % (len(fallback), len(arm_rows["C"]), 100.0 * len(fallback) / len(arm_rows["C"])))
    print("  arm C candidate-only: %d of %d (%.1f%%) — the cells its own judgement differs from "
          "arm A's in" % (len(candidate_only), len(arm_rows["C"]),
                          100.0 * len(candidate_only) / len(arm_rows["C"])))
    print()

    # ── §9.4 THE COVERAGE GATE ────────────────────────────────────────────────────────────
    coverage = len(decided) / len(arm_rows["C"]) if arm_rows["C"] else 0.0
    print("=== the coverage gate (§9.4) ===")
    print("  coverage %.1f%% against the 50%% floor → %s"
          % (100.0 * coverage, "EXERCISED" if coverage >= 0.5 else "NOT EXERCISED"))
    print()

    # ── §9.1–§9.2 THE CASE-LEVEL MATRIX ──────────────────────────────────────────────────
    print("=== the case-level confusion matrix (§9.1, §9.2) ===")
    cases = sorted({r["caseId"] for r in primary})
    verdicts = {}
    for name, _, _ in ARMS:
        verdicts[name] = {}
        for case in cases:
            verdicts[name][case] = case_verdict([r for r in arm_rows[name] if r["caseId"] == case])
    for name, criterion, title in ARMS:
        admitting = sum(1 for c in cases if verdicts[name][c][0])
        refusing = sum(1 for c in cases if verdicts[name][c][1])
        both = sum(1 for c in cases if verdicts[name][c][0] and verdicts[name][c][1])
        neither = sum(1 for c in cases if not verdicts[name][c][0] and not verdicts[name][c][1])
        print("  arm %s (%s) — %s" % (name, criterion, title))
        print("     cases admitting an inadequate scope : %d of %d" % (admitting, len(cases)))
        print("     cases refusing an adequate scope     : %d of %d" % (refusing, len(cases)))
        print("     cases that are both                   : %d" % both)
        print("     cases that are neither               : %d" % neither)
    print()

    # ── §9.1 THE PAIRED TEST ─────────────────────────────────────────────────────────────
    print("=== the paired test: the exact McNemar binomial on the case-level discordant pairs "
          "(§9.1) ===")
    for left, right in (("A", "C"), ("B", "C")):
        left_only = 0
        right_only = 0
        for case in cases:
            left_bad = verdicts[left][case]
            right_bad = verdicts[right][case]
            left_wrong = left_bad[0] or left_bad[1]
            right_wrong = right_bad[0] or right_bad[1]
            if left_wrong and not right_wrong:
                left_only += 1
            elif right_wrong and not left_wrong:
                right_only += 1
        p, discordant = exact_mcnemar(left_only, right_only)
        print("  arm %s vs arm %s: %d discordant pairs (%d for %s only, %d for %s only) → p = %s"
              % (left, right, discordant, left_only, left, right_only, right, p))
    print()

    # ── THE SECONDARY UNIT: THE (CASE, CONDITION) PAIR ───────────────────────────────────
    # The primary unit is the CASE (§9.1). The condition is a property of the WORKSPACE, and a
    # case's verdict pools the four conditions — so the (case, condition) unit is reported
    # beside the primary one, clearly labelled as secondary.
    print("=== SECONDARY: the (case, condition) unit, the conditions apart ===")
    units = sorted({(r["caseId"], r["condition"]) for r in primary})
    unit_verdicts = {}
    for name, _, _ in ARMS:
        unit_verdicts[name] = {}
        for unit in units:
            unit_verdicts[name][unit] = case_verdict(
                [r for r in arm_rows[name] if (r["caseId"], r["condition"]) == unit])
    for name, criterion, _ in ARMS:
        admitting = sum(1 for u in units if unit_verdicts[name][u][0])
        refusing = sum(1 for u in units if unit_verdicts[name][u][1])
        print("  arm %s (%s): %d of %d units admit an inadequate scope, %d refuse an adequate one"
              % (name, criterion, admitting, len(units), refusing))
    for left, right in (("A", "C"), ("B", "C")):
        left_only = 0
        right_only = 0
        for unit in units:
            left_wrong = any(unit_verdicts[left][unit])
            right_wrong = any(unit_verdicts[right][unit])
            if left_wrong and not right_wrong:
                left_only += 1
            elif right_wrong and not left_wrong:
                right_only += 1
        p, discordant = exact_mcnemar(left_only, right_only)
        print("  arm %s vs arm %s: %d discordant units (%d for %s only, %d for %s only) → p = %s"
              % (left, right, discordant, left_only, left, right_only, right, p))
    print()

    # ── §9.5 THE COSTS ───────────────────────────────────────────────────────────────────
    print("=== the costs (§9.5): the median of each phase, in milliseconds, over the arm's rows ===")
    totals = {}
    for name, _, _ in ARMS:
        rs = arm_rows[name]
        total = [sum(r[p] for p in PHASES) for r in rs]
        totals[name] = statistics.median(total) if total else 0.0
        parts = " ".join("%s %.1f" % (p.replace("Nanos", ""), median_ms([r[p] for r in rs]))
                         for p in PHASES)
        print("  arm %s: total %.1f ms | %s" % (name, totals[name] / 1e6, parts))
    print()

    # ── §9.5 THE COST BOUNDARY ───────────────────────────────────────────────────────────
    print("=== the cost boundary (§9.5): arm C's median total must be <= 3x arm A's ===")
    if totals["A"] == 0:
        print("  UNDEFINED (0 denominator)")
    else:
        ratio = totals["C"] / totals["A"]
        print("  ratio %.2fx against the 3.00x boundary → %s"
              % (ratio, "WITHIN" if ratio <= 3.0 else "EXCEEDED"))
    print()

    # ── §9.6 THE COUNTEREXAMPLES ─────────────────────────────────────────────────────────
    print("=== the counterexamples (§9.6): the rows arm C refused that the oracle calls "
          "adequate ===")
    counterexamples = [r for r in arm_rows["C"]
                       if (not r["admitted"]) and r["oracleAdequate"]]
    seen = set()
    for row in sorted(counterexamples, key=lambda r: (r["caseId"], r["condition"])):
        key = (row["caseId"], row["condition"])
        if key in seen:
            continue
        seen.add(key)
        print("  %-14s %-17s %s" % (row["caseId"], row["condition"], row["outcome"]))
    print("  distinct (case, condition) pairs: %d" % len(seen))
    print()
    return 0


if __name__ == "__main__":
    sys.exit(main())
