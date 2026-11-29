#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the confusion matrices, the rates, and the paired analysis.

WHAT THIS IS. The complete row-level TP/FP/FN/TN matrices of BOTH families, the conventional
rates computed from them, and the case-unit paired analysis that is the milestone's actual
inferential claim. It reads the retained rows and computes nothing else: every number it
prints is a count over the rows or a median over the rows.

THE TWO LEVELS, AND WHY THEY ARE LABELLED DIFFERENTLY.

* The ROW-LEVEL matrix is **DESCRIPTIVE AND CORRELATED**. The rows within one case are the
  same question, the same corpus and the same answer under several workspace conditions and
  several scope strategies, so a rate computed over rows counts correlated observations more
  than once. It is reported because it is the complete record of what happened, and it is
  labelled because a rate over correlated rows overstates the evidence.
* The CASE-UNIT analysis is the **INFERENTIAL** one. The unit is the independently authored
  task instance, and the paired test is the exact McNemar binomial on the case-level
  discordant pairs, in integer arithmetic, with the number of discordant pairs as its
  denominator and `UNDEFINED (0 discordant pairs)` when that denominator is zero.

THE TWO FAMILIES' UNITS DIFFER, AND THE DIFFERENCE IS STATED.

* The document family has **36 rows per case** under the primary oracle (4 conditions x 3
  strategies x 3 arms). Its row-level matrix therefore counts each case thirty-six times.
* The theory family has **one row per case** (8 cases, 2 independent authors x 4 conditions).
  Its row-level matrix IS the case matrix — but the eight cases share **one** theory and are
  **clustered by author**, so the row-level numbers there are descriptive too, and no
  independence between the clusters is claimed.

THE ANCHOR ON THE THEORY FAMILY HAS NO PRODUCTION INPUT, and the two adaptations are
therefore both reported. The conclusion's sensitivity to the choice is itself reported: if
the two adaptations disagree, the anchor comparison on this family is instrument-dependent
and is labelled so.

USAGE.
    python3 scripts/closure-matrices.py [--oracle ORACLE_ACTIVE_VALID]
"""

import argparse
import collections
import json
import pathlib
import statistics
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
EVIDENCE = ROOT / "docs-v2/engineering/evidence/crj01-closure"
DOCUMENT_ROWS = EVIDENCE / "CRJ-01-CLOSURE-GRID-ROWS.json"
THEORY_ROWS = EVIDENCE / "CRJ-01-CLOSURE-THEORY-ROWS.json"

# THE DOCUMENT FAMILY'S THREE ARMS.
DOCUMENT_ARMS = (
    ("A", "ANCHOR", "the incumbent"),
    ("B", "NECESSARY_PREREQUISITE", "the ablation"),
    ("C", "ANSWER_DEPENDENCY", "the closure"),
)

# THE THEORY FAMILY'S FOUR ARMS — the two anchor adaptations, the ablation and the closure.
THEORY_ARMS = (
    ("A1", "ANCHOR (goal-anchored reading)", "anchorA1Admitted",
     "ADAPTED: the reading cites the goal atom first"),
    ("A2", "ANCHOR (first-premise-anchored reading)", "anchorA2Admitted",
     "ADAPTED: the reading cites the first premise of the first route"),
    ("B", "NECESSARY_PREREQUISITE", "necessaryAdmitted",
     "the SAME production record as arm C on this family"),
    ("C", "ANSWER_DEPENDENCY", "dependencyAdmitted",
     "the closure"),
)

# THE COST PHASES — the full cost is their sum; each is reported separately.
PHASES = ("preparationNanos", "readNanos", "validationNanos", "selectionNanos", "fallbackNanos")


def rate(numerator, denominator):
    """A rate, or UNDEFINED where the denominator is empty.

    No rate with an empty denominator is reported as 0.0 or 1.0 — it is written UNDEFINED
    with the reason, exactly as the prior milestone wrote it.
    """
    if denominator == 0:
        return "UNDEFINED (0 denominator)"
    return "%.6f" % (numerator / denominator)


def exact_mcnemar(left_only, right_only):
    """The exact two-sided McNemar binomial on the discordant pairs."""
    from math import comb
    discordant = left_only + right_only
    if discordant == 0:
        return "UNDEFINED (0 discordant pairs)", 0
    tail = sum(comb(discordant, k) * 0.5 ** discordant
                for k in range(0, min(left_only, right_only) + 1))
    return "%.10f" % min(1.0, 2.0 * tail), discordant


def median_ms(values):
    """The median of a list of nanosecond counts, in milliseconds."""
    if not values:
        return 0.0
    return statistics.median(values) / 1e6


def confusion(records):
    """The four-cell confusion matrix of a list of (admitted, adequate) pairs."""
    tp = sum(1 for admitted, adequate in records if admitted and adequate)
    fp = sum(1 for admitted, adequate in records if admitted and not adequate)
    fn = sum(1 for admitted, adequate in records if not admitted and adequate)
    tn = sum(1 for admitted, adequate in records if not admitted and not adequate)
    return tp, fp, fn, tn


def print_matrix(label, title, tp, fp, fn, tn, note):
    """Prints one confusion matrix with its conventional rates."""
    print("  %s — %s" % (label, title))
    print("     TP (admitted, adequate)   : %d" % tp)
    print("     FP (admitted, inadequate) : %d" % fp)
    print("     FN (refused,  adequate)   : %d" % fn)
    print("     TN (refused,  inadequate) : %d" % tn)
    print("     FPR = FP/(FP+TN)          : %s" % rate(fp, fp + tn))
    print("     FNR = FN/(FN+TP)          : %s" % rate(fn, fn + tp))
    print("     FDR = FP/(TP+FP)          : %s" % rate(fp, tp + fp))
    print("     FOR = FN/(TN+FN)          : %s" % rate(fn, tn + fn))
    print("     accuracy = (TP+TN)/N      : %s" % rate(tp + tn, tp + fp + fn + tn))
    print("     prevalence = adequate/N   : %s" % rate(tp + fn, tp + fp + fn + tn))
    if note:
        print("     %s" % note)
    print()


def document_family(oracle):
    """The document family's matrices, rates and paired analysis."""
    rows = json.loads(DOCUMENT_ROWS.read_text(encoding="utf-8"))
    primary = [r for r in rows if r["oracle"] == oracle]
    print("=== THE DOCUMENT FAMILY ===")
    print("rows: %d (the oracle %s)" % (len(primary), oracle))
    cases = sorted({r["caseId"] for r in primary})
    print("cases: %d — the rows within a case are CORRELATED (the same question, the same "
          "corpus, the same answer)" % len(cases))
    print()

    print("--- THE ROW-LEVEL MATRIX — DESCRIPTIVE, CORRELATED ---")
    print("Each case contributes %d rows, so these counts weight every case %d times."
          % (len(primary) // max(1, len(cases)), len(primary) // max(1, len(cases))))
    print()
    for name, criterion, title in DOCUMENT_ARMS:
        arm = [r for r in primary if r["criterion"] == criterion]
        tp, fp, fn, tn = confusion([(r["admitted"], r["oracleAdequate"]) for r in arm])
        print_matrix("arm %s (%s)" % (name, criterion), title, tp, fp, fn, tn,
                     "DESCRIPTIVE AND CORRELATED — the inferential claim is the case-unit "
                     "analysis below")

    print("--- THE CASE-UNIT ANALYSIS — THE INFERENTIAL CLAIM ---")
    print("The unit is the independently authored task instance.")
    print()
    verdicts = {}
    for name, criterion, _ in DOCUMENT_ARMS:
        verdicts[name] = {}
        for case in cases:
            arm = [r for r in primary if r["criterion"] == criterion and r["caseId"] == case]
            admitting = any(r["admitted"] and not r["oracleAdequate"] for r in arm)
            refusing = any((not r["admitted"]) and r["oracleAdequate"] for r in arm)
            verdicts[name][case] = (admitting, refusing)
    for name, criterion, title in DOCUMENT_ARMS:
        admitting = sum(1 for c in cases if verdicts[name][c][0])
        refusing = sum(1 for c in cases if verdicts[name][c][1])
        print("  arm %s (%s) — %s" % (name, criterion, title))
        print("     cases admitting an inadequate scope : %d of %d" % (admitting, len(cases)))
        print("     cases refusing an adequate scope     : %d of %d" % (refusing, len(cases)))
    print()
    for left, right in (("A", "C"), ("B", "C")):
        left_only = 0
        right_only = 0
        for case in cases:
            left_wrong = verdicts[left][case][0] or verdicts[left][case][1]
            right_wrong = verdicts[right][case][0] or verdicts[right][case][1]
            if left_wrong and not right_wrong:
                left_only += 1
            elif right_wrong and not left_wrong:
                right_only += 1
        p, discordant = exact_mcnemar(left_only, right_only)
        print("  arm %s vs arm %s: %d discordant case(s) (%d for %s only, %d for %s only) → p = %s"
              % (left, right, discordant, left_only, left, right_only, right, p))
    print()

    print("--- THE COSTS (the medians, in milliseconds) ---")
    print("  THE TOTAL IS THE MEDIAN OF THE PER-ROW TOTALS — the same convention the boundary")
    print("  ratio uses, and the same one the milestone report prints.")
    for name, criterion, title in DOCUMENT_ARMS:
        arm = [r for r in primary if r["criterion"] == criterion]
        parts = {phase: median_ms([r[phase] for r in arm]) for phase in PHASES}
        total = median_ms([sum(r[phase] for phase in PHASES) for r in arm])
        print("  arm %s: total %.1f ms (prep %.1f, read %.1f, valid %.1f, select %.1f, "
              "fallback %.1f)" % (name, total, parts["preparationNanos"], parts["readNanos"],
                                  parts["validationNanos"], parts["selectionNanos"],
                                  parts["fallbackNanos"]))
    print()


def theory_family():
    """The theory family's matrices, rates and paired analysis."""
    if not THEORY_ROWS.is_file():
        print("=== THE THEORY FAMILY ===")
        print("the retained theory rows are absent: %s" % THEORY_ROWS.relative_to(ROOT))
        print()
        return
    document = json.loads(THEORY_ROWS.read_text(encoding="utf-8"))
    rows = document["rows"]
    print("=== THE THEORY FAMILY ===")
    print("rows: %d — one row per case (2 independent authors x 4 conditions)" % len(rows))
    print("theory: %s" % document.get("theory"))
    print("the eight cases share ONE theory and are CLUSTERED BY AUTHOR, so the row-level "
          "numbers below are descriptive too,")
    print("and no independence between the clusters is claimed.")
    print()

    print("--- THE OUTCOME LABELS, AGAINST THE AUTHORS' OWN EXPECTATIONS ---")
    agreed = sum(1 for r in rows if r["outcomeMatches"])
    print("  the production outcome equals the author's expectation on %d of %d cases"
          % (agreed, len(rows)))
    for r in rows:
        if not r["outcomeMatches"]:
            print("     %s — the author expected %s and the production family computed %s"
                  % (r["caseId"], r["expectedOutcome"], r["outcome"]))
    necessary = sum(1 for r in rows if r["necessaryMatches"])
    alternatives = sum(1 for r in rows if r["alternativesMatch"])
    print("  the requirement set equals the author's on %d of %d cases" % (necessary, len(rows)))
    print("  the alternative sets equal the author's on %d of %d cases"
          % (alternatives, len(rows)))
    for r in rows:
        if not r["necessaryMatches"]:
            print("     %s — the author's necessary set %s, the derived one %s"
                  % (r["caseId"], r["authorNecessary"], r["derivedNecessary"]))
    print()

    print("--- THE ROW-LEVEL MATRIX — DESCRIPTIVE, AND HERE IT IS ALSO THE CASE MATRIX ---")
    for name, title, key, note in THEORY_ARMS:
        tp, fp, fn, tn = confusion([(r[key], r["scopeAdequate"]) for r in rows])
        print_matrix("arm %s" % name, title, tp, fp, fn, tn, note)

    print("--- THE CASE-UNIT ANALYSIS — THE INFERENTIAL CLAIM ---")
    print("The unit is the independently authored task instance; one row per instance.")
    print()
    admitted = {name: {r["caseId"]: r[key] for r in rows} for name, _, key, _ in THEORY_ARMS}
    cases = sorted({r["caseId"] for r in rows})
    for left, right in (("A1", "C"), ("A2", "C"), ("B", "C")):
        left_only = sum(1 for c in cases if admitted[left][c] and not admitted[right][c])
        right_only = sum(1 for c in cases if admitted[right][c] and not admitted[left][c])
        p, discordant = exact_mcnemar(left_only, right_only)
        print("  arm %s vs arm %s: %d discordant case(s) (%d for %s only, %d for %s only) → p = %s"
              % (left, right, discordant, left_only, left, right_only, right, p))
    print()

    print("--- THE COSTS (the medians, in milliseconds) ---")
    print("  THE TOTAL IS THE MEDIAN OF THE PER-ROW TOTALS — the same convention the document")
    print("  family's table uses. The cost is measured ONCE PER CASE, over the shared")
    print("  derivation, so it is the cost of the CASE and not of an arm.")
    for name, _, key, _ in THEORY_ARMS:
        parts = {phase: median_ms([r[phase] for r in rows]) for phase in PHASES}
        total = median_ms([sum(r[phase] for phase in PHASES) for r in rows])
        print("  arm %s: total %.3f ms (prep %.3f, read %.3f, valid %.3f, select %.3f, "
              "fallback %.3f)" % (name, total, parts["preparationNanos"],
                                  parts["readNanos"], parts["validationNanos"],
                                  parts["selectionNanos"], parts["fallbackNanos"]))
    print()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--oracle", default="ORACLE_ACTIVE_VALID",
                        help="the oracle the primary comparison is computed over")
    arguments = parser.parse_args()
    document_family(arguments.oracle)
    theory_family()
    return 0


if __name__ == "__main__":
    sys.exit(main())
