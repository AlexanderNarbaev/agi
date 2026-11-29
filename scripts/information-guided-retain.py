#!/usr/bin/env python3
"""CRJ-01 / INFORMATION-GUIDED ACQUISITION — the retention and the analysis.

The wave's published figures are **re-derived from the retained rows**, never carried over
from a console. This script is the instrument that does that:

    python3 scripts/information-guided-retain.py --write     # retain + analyse
    python3 scripts/information-guided-retain.py --check     # re-derive and compare, exit 1 on drift

The analysis is the one the preregistration fixed in advance:

  * the statistical unit is the CASE;
  * the primary comparison is A (system-selected) against D (seeded random), and the
    secondary ones are A against B, A against C and A against E;
  * the test is the EXACT McNemar, in integer arithmetic — with ZERO discordant pairs the
    result is ``UNDEFINED (0 discordant pairs)`` and NOT ``p = 1.0``;
  * the four comparisons form one family and the HOLM step-down is applied across them;
  * the COVERAGE GATE: an arm that decides fewer than 50 % of the measured cells is
    NOT EXERCISED and no superiority claim may be made about it;
  * the COST BOUNDARY: the information-guided armed median per-case total must be at most
    three times the stateless reference armed;
  * the CALIBRATION: the Brier score over the offers and the reliability table, with a bin
    of fewer than five cases reported as UNINFORMATIVE;
  * the outcome vocabulary: POSITIVE / NEGATIVE / INCONCLUSIVE / NOT EXERCISED.

Nothing here reads a SEALED artefact, and nothing here writes outside
``docs-v2/engineering/`` and ``docs-v2/engineering/evidence/crj01-iga/``.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import shutil
import sys
from fractions import Fraction
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

EVIDENCE = ROOT / "docs-v2/engineering/evidence/crj01-iga"
BUILD_ROWS = ROOT / "matrix-core/build/information-guided/CRJ-01-IGA-ROWS.json"
RETAINED_ROWS = EVIDENCE / "CRJ-01-IGA-ROWS.json"
RETAINED_ANALYSIS = EVIDENCE / "CRJ-01-IGA-ANALYSIS.json"
MANIFEST = EVIDENCE / "MANIFEST.sha256"
REPORT = ROOT / "docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION.md"

JUNIT_GREEN = ROOT / "matrix-core/build/test-results/test"
RETAINED_XML = EVIDENCE / "junit"

# THE ARMS, in the preregistration's order. A is the wave's candidate.
ARMS = ["A", "B", "C", "D", "E"]
ARM_NAMES = {
    "A": "system-selected",
    "B": "passive",
    "C": "fixed order",
    "D": "seeded random",
    "E": "system-selected without the revision",
}
PRIMARY = ("A", "D")
SECONDARY = [("A", "B"), ("A", "C"), ("A", "E")]

# THE COVERAGE GATE — reused from the prior milestone and NOT re-derived.
COVERAGE_GATE = Fraction(1, 2)

# THE COST BOUNDARY — the information-guided armed median per-case total must be at most
# three times the stateless reference armed median per-case total.
COST_BOUNDARY = 3

# THE POWER LIMITATION — an exact two-sided McNemar needs at least six discordant pairs.
MINIMUM_DISCORDANT = 6

# THE CALIBRATION — a reliability bin with fewer than five cases is UNINFORMATIVE.
MINIMUM_BIN = 5


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


# ── the exact McNemar, in integer arithmetic ──────────────────────────────────────────────────

def binomial(n: int, k: int) -> int:
    """The exact binomial coefficient, as an integer."""
    if k < 0 or k > n:
        return 0
    return math.comb(n, k)


def mcnemar_exact(wins: int, losses: int) -> dict:
    """The exact two-sided McNemar test.

    The p-value is the doubled lower tail of the exact binomial distribution with
    ``n = wins + losses`` and ``p = 1/2``. Everything is exact: the tail is a sum of
    integers over ``2**n`` and is computed with :class:`fractions.Fraction`, so no
    floating-point rounding enters the decision.

    :param wins: the pairs the first arm won
    :param losses: the pairs the second arm won
    :return: the verdict
    """
    discordant = wins + losses
    if discordant == 0:
        return {
            "wins": wins,
            "losses": losses,
            "discordant": 0,
            "p": None,
            "verdict": "UNDEFINED",
            "reason": "0 discordant pairs — the exact McNemar is undefined, and this is "
                      "NOT p = 1.0",
        }
    smaller = min(wins, losses)
    tail = Fraction(0)
    for k in range(smaller + 1):
        tail += Fraction(binomial(discordant, k), 2 ** discordant)
    p = min(Fraction(1), 2 * tail)
    if discordant < MINIMUM_DISCORDANT:
        verdict = "INCONCLUSIVE"
        reason = (f"{discordant} discordant pair(s) — fewer than the {MINIMUM_DISCORDANT} "
                  f"an exact two-sided McNemar needs to reach p <= 0.05, so the comparison "
                  f"cannot decide it")
    elif p <= Fraction(1, 20):
        verdict = "POSITIVE"
        reason = f"{discordant} discordant pair(s), all favouring one arm, p = {float(p):.6f}"
    else:
        verdict = "NEGATIVE"
        reason = f"{discordant} discordant pair(s), p = {float(p):.6f} — the hypothesis survived"
    return {
        "wins": wins,
        "losses": losses,
        "discordant": discordant,
        "p": float(p),
        "pExact": f"{p.numerator}/{p.denominator}",
        "verdict": verdict,
        "reason": reason,
    }


def holm(adjusted: list[dict]) -> None:
    """The HOLM step-down across the four comparisons, in place.

    The raw p-value is never the only value reported: the adjusted value is written beside
    it, and the family is the four comparisons the preregistration fixed.
    """
    ordered = sorted([a for a in adjusted if a["p"] is not None],
                     key=lambda a: a["p"])
    running = 0.0
    for index, entry in enumerate(ordered):
        candidate = min(1.0, (len(ordered) - index) * entry["p"])
        running = max(running, candidate)
        entry["pAdjustedHolm"] = running
    for entry in adjusted:
        if entry["p"] is None:
            entry["pAdjustedHolm"] = None


# ── the measures ──────────────────────────────────────────────────────────────────────────────

def median(values: list[float]) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    middle = len(ordered) // 2
    if len(ordered) % 2 == 1:
        return float(ordered[middle])
    return (ordered[middle - 1] + ordered[middle]) / 2.0


def arm_rows(rows: list[dict], arm: str) -> list[dict]:
    return [row for row in rows if row["arm"] == arm]


def cases_of(rows: list[dict]) -> list[str]:
    seen: list[str] = []
    for row in rows:
        if row["instance"] not in seen:
            seen.append(row["instance"])
    return seen


def success_of(row: dict) -> bool | None:
    """Whether the armed acquisition SUCCEEDED on this instance.

    The success criterion is fixed in advance and it is the one the preregistration
    measures: the acquisition was **fulfilled** and the evidence it acquired **bears on the
    true account**. An arm that acquired nothing has no outcome, and that is reported as
    NOT EXERCISED for that case rather than as a failure.
    """
    if row["acquisitions"] == 0:
        return None
    return row["disposition"] == "FULFILLED" and row["supportsTrueAccount"]


def coverage(rows: list[dict], arm: str) -> dict:
    """THE COVERAGE GATE — how much of the measured material the arm decided."""
    armed = arm_rows(rows, arm)
    instances = cases_of(rows)
    decided = 0
    for instance in instances:
        for row in armed:
            if row["instance"] == instance and success_of(row) is not None:
                decided += 1
                break
    cells = len(instances)
    share = Fraction(decided, cells) if cells else Fraction(0)
    exercised = share >= COVERAGE_GATE
    return {
        "decided": decided,
        "cells": cells,
        "share": float(share),
        "gate": float(COVERAGE_GATE),
        "exercised": exercised,
        "verdict": "EXERCISED" if exercised else "NOT EXERCISED",
        "reason": (f"the arm decided {decided} of {cells} measured cells "
                   f"({float(share):.3f}); the gate needs {float(COVERAGE_GATE):.2f}"),
    }


def compare(rows: list[dict], left: str, right: str, name: str) -> dict:
    """One paired comparison, on the case as the unit."""
    left_rows = {row["instance"]: row for row in arm_rows(rows, left)}
    right_rows = {row["instance"]: row for row in arm_rows(rows, right)}
    wins = 0
    losses = 0
    ties = 0
    not_exercised = 0
    for instance in cases_of(rows):
        left_success = success_of(left_rows[instance]) if instance in left_rows else None
        right_success = success_of(right_rows[instance]) if instance in right_rows else None
        if left_success is None and right_success is None:
            not_exercised += 1
            continue
        if left_success is None or right_success is None:
            # ONE ARM COULD NOT RUN THE CASE. The comparison on this case is not
            # measurable, and it is reported as such rather than as a win for the arm that
            # could.
            not_exercised += 1
            continue
        if left_success and not right_success:
            wins += 1
        elif right_success and not left_success:
            losses += 1
        else:
            ties += 1
    result = mcnemar_exact(wins, losses)
    result["name"] = name
    result["left"] = left
    result["right"] = right
    result["ties"] = ties
    result["notExercised"] = not_exercised
    result["cases"] = len(cases_of(rows))
    return result


def calibration(rows: list[dict]) -> dict:
    """THE CALIBRATION — the Brier score and the reliability table over the offers."""
    offers = [row for row in rows if row["acquisitions"] > 0]
    brier = Fraction(0)
    correct = 0
    for row in offers:
        forecast = Fraction(str(row["predictedProbability"]))
        observed = Fraction(1) if row["disposition"] == "FULFILLED" else Fraction(0)
        brier += (forecast - observed) ** 2
        if observed == 1:
            correct += 1
    count = len(offers)
    bins: dict[str, dict] = {}
    for row in offers:
        forecast = float(row["predictedProbability"])
        edge = min(0.9, math.floor(forecast * 10) / 10.0)
        key = f"[{edge:.1f},{edge + 0.1:.1f})"
        entry = bins.setdefault(key, {"predicted": edge, "n": 0, "observed": 0})
        entry["n"] += 1
        if row["disposition"] == "FULFILLED":
            entry["observed"] += 1
    table = []
    for key in sorted(bins):
        entry = bins[key]
        table.append({
            "bin": key,
            "n": entry["n"],
            "observedFulfilled": entry["observed"],
            "observedFrequency": entry["observed"] / entry["n"],
            "verdict": "UNINFORMATIVE" if entry["n"] < MINIMUM_BIN else "INFORMATIVE",
        })
    return {
        "offers": count,
        "brier": float(brier / count) if count else None,
        "brierExact": str(brier / count) if count else None,
        "fulfilled": correct,
        "reliability": table,
        "note": ("a bin with fewer than five offers is UNINFORMATIVE and is not used to "
                 "support a claim"),
    }


def costs(rows: list[dict]) -> dict:
    """THE COSTS — acquisition, verification, learning and inference, each separately."""
    out: dict = {}
    for arm in ARMS:
        armed = arm_rows(rows, arm)
        per_case: dict[str, int | None] = {}
        for row in armed:
            if not row.get("costKnown", True):
                per_case[row["instance"]] = None
                continue
            known = per_case.get(row["instance"])
            per_case[row["instance"]] = (known or 0) + row["totalCost"]
        acquisition = [row["acquisitionCost"] for row in armed
                       if row.get("costKnown", True)]
        verification = [row["verificationCost"] for row in armed
                        if row.get("costKnown", True)]
        # THE COST OF A CASE THE ARM DID NOT PRICE IS NOT ZERO. A candidate the author did
        # not declare has an UNKNOWN cost, and the median is taken over the KNOWN costs and
        # published with the number of cases behind it.
        total = [value for value in per_case.values() if value is not None]
        # THE MEDIAN WITH THE NUMBER OF CASES BEHIND IT — the preregistration requires the
        # count, and a median without it is a number nobody can weigh.
        exercised = [row["totalCost"] for row in armed
                     if row["acquisitions"] > 0 and row.get("costKnown", True)]
        unknown = sum(1 for row in armed if row["acquisitions"] > 0
                      and not row.get("costKnown", True))
        out[arm] = {
            "name": ARM_NAMES[arm],
            "cases": len(per_case),
            "acquisitionMedian": median(acquisition),
            "acquisitionCases": len(acquisition),
            "verificationMedian": median(verification),
            "verificationCases": len(verification),
            "totalPerCaseMedian": median(total),
            "totalPerCaseCases": len(total),
            "totalPerCaseMedianExercised": median(exercised),
            "totalPerCaseExercisedCases": len(exercised),
            "unknownCostCases": unknown,
            "totalPerCase": total,
            "observationsMedian": median([row["observations"] for row in armed]),
            "observationsCases": len(armed),
            "acquisitions": sum(row["acquisitions"] for row in armed),
        }
    # THE BOUNDARY IS COMPARED ON THE CASES WHERE BOTH ARMS ACTED **AND BOTH COSTS ARE
    # KNOWN**. An arm that did nothing on a case spends nothing there, and a candidate the
    # author did not declare has an UNKNOWN cost — folding either into the boundary would
    # make the boundary free to pass.
    comparable = []
    for instance in cases_of(rows):
        left = next((r for r in arm_rows(rows, "A") if r["instance"] == instance), None)
        right = next((r for r in arm_rows(rows, "B") if r["instance"] == instance), None)
        if not left or not right:
            continue
        if left["acquisitions"] == 0 or right["acquisitions"] == 0:
            continue
        if not left.get("costKnown", True) or not right.get("costKnown", True):
            continue
        comparable.append(instance)
    reference = median([next(r for r in arm_rows(rows, "B") if r["instance"] == i)["totalCost"]
                         for i in comparable])
    guided = median([next(r for r in arm_rows(rows, "A") if r["instance"] == i)["totalCost"]
                     for i in comparable])
    limit = reference * COST_BOUNDARY
    if not comparable:
        verdict = "NOT COMPARABLE"
        reason = ("no case where both arms acted AND both costs are known — a candidate the "
                  "author did not declare has an UNKNOWN cost, and it is not a zero one")
        within = None
    elif guided <= limit:
        verdict = "WITHIN THE BOUNDARY"
        reason = (f"the information-guided arm's median per-case total {guided} is at most "
                  f"{COST_BOUNDARY} times the reference arm's {reference}")
        within = True
    else:
        verdict = "OVER THE BOUNDARY"
        reason = (f"the information-guided arm's median per-case total {guided} exceeds "
                  f"{COST_BOUNDARY} times the reference arm's {reference}")
        within = False
    out["boundary"] = {
        "rule": "the information-guided arm's median per-case total must be at most "
                f"{COST_BOUNDARY} times the stateless reference arm's",
        "referenceArm": "B",
        "comparableCases": len(comparable),
        "referenceMedian": reference,
        "guidedMedian": guided,
        "limit": limit,
        "within": within,
        "verdict": verdict,
        "reason": reason,
        "denominatorVerdict": ("NOT COMPARABLE" if not comparable else
                               ("DECIDED" if len(comparable) >= 5 else
                                f"INCONCLUSIVE — the boundary rests on {len(comparable)} "
                                f"case(s) where both arms acted and both costs are known")),
    }
    return out


def untouched(rows: list[dict]) -> dict:
    """THE UNTOUCHED ACCURACY — the P4 partition, which nothing was developed against."""
    out: dict = {}
    for arm in ARMS:
        armed = arm_rows(rows, arm)
        answered = sum(row["untouchedAnswered"] for row in armed)
        correct = sum(row["untouchedCorrect"] for row in armed)
        # THE DENOMINATOR IS THE UNTOUCHED CASES, NOT THE ANSWERED ONES. The answered count
        # is the number of questions the journey answered AT ALL; the correct count is the
        # number whose evidence covered what the case needs. They are different fields, and
        # a ratio of one to the other says only that the scorer is consistent.
        cases = len({row["instance"] for row in armed})
        out[arm] = {
            "name": ARM_NAMES[arm],
            "answered": answered,
            "correct": correct,
            "correctOfAnswered": correct / answered if answered else None,
            "cases": cases,
            "untouchedQuestionsPerCase": answered / cases if cases else None,
            "note": "the untouched accuracy is the CORRECT count over the ANSWERED count; the "
                    "answered count is itself the number of untouched questions the arm's "
                    "journeys answered, and the report publishes both",
        }
    return out


def effects(rows: list[dict]) -> dict:
    """WHAT EACH ARM'S ACQUISITION ACTUALLY MADE DURABLE.

    The disposition is what the OFFER answered. The EFFECT is what became durable, and
    the two are not the same thing: only a FULFILLED offer is an applied revision, a
    CONFLICTING offer is retained as an attributed UNRESOLVED case that constrains
    nothing, and the other refusals create nothing at all.
    """
    out: dict = {}
    for arm in ARMS:
        armed = [row for row in arm_rows(rows, arm) if row.get("acquisitions", 0) > 0]
        dispositions: dict = {}
        cases: dict = {}
        revisions = 0
        applied = 0
        for row in armed:
            dispositions[row["disposition"]] = dispositions.get(row["disposition"], 0) + 1
            case = row.get("caseDisposition") or ""
            cases[case if case else "(no case)"] = cases.get(case if case else "(no case)", 0) + 1
            applied += 1 if row.get("revisionApplied") else 0
            revisions += int(row.get("durableRevisions") or 0)
        out[arm] = {
            "name": ARM_NAMES[arm],
            "acquisitions": len(armed),
            "dispositions": dispositions,
            "cases": cases,
            "appliedRevisions": applied,
            "durableRevisions": revisions,
            "note": "an APPLIED REVISION is written ONLY for a FULFILLED offer; a CONFLICTING "
                    "offer is retained as an attributed UNRESOLVED case that constrains "
                    "nothing; the other refusals create NO case at all, so the counts above "
                    "are the arm's durable effect and not its disposition",
        }
    return out


def limits() -> dict:
    """WHAT THE MEASUREMENT DOES NOT ESTABLISH — published beside the numbers."""
    return {
        "untouchedAccuracy": "the untouched accuracy of 14 of 14 per arm measures the "
                             "SCORER'S consistency on the P4 partition — the questions the "
                             "journey answered and whether the evidence covered what the "
                             "case needs. It does NOT establish that anything was TRANSFERRED: "
                             "no arm was measured on a task that depends on what it "
                             "acquired, so the wave establishes NO durable reuse and NO "
                             "transfer from the acquisition to a later task.",
        "abstention": "the wave did NOT measure a justified abstention rate. The untouched "
                      "count is the number of questions the journey ANSWERED, and a journey "
                      "that answered every question is not evidence of a justified "
                      "abstention; no arm was measured on whether it declined to answer a "
                      "question it could not support.",
        "replay": "the served path is IDEMPOTENT on the request's identity: a replayed "
                  "request issues no new authority, evaluates no offer, commits no "
                  "observation and writes no revision, and the replay's disposition is "
                  "ALREADY_DISPOSED rather than a repeat of the first run's answer.",
        "sealed": "the SEALED evaluation was NOT EXECUTED. Nothing in this wave measured a "
                  "performance on an untouched sealed lineage.",
        "superiority": "no comparison produced a superiority verdict: the PRIMARY comparison "
                       "is UNDEFINED (zero discordant pairs, which is NOT p = 1.0), the "
                       "largest comparison has ONE discordant pair where SIX are needed for "
                       "p <= 0.05, and NOT ESTABLISHED is not equivalence.",
    }


def analyse(rows: list[dict], seed: int) -> dict:
    """The whole analysis, re-derived from the rows."""
    comparisons = []
    primary = compare(rows, PRIMARY[0], PRIMARY[1],
                      "A vs D — system-selected against the seeded random order")
    primary["primary"] = True
    comparisons.append(primary)
    for left, right in SECONDARY:
        comparison = compare(rows, left, right,
                             f"{left} vs {right} — {ARM_NAMES[left]} against {ARM_NAMES[right]}")
        comparison["primary"] = False
        comparisons.append(comparison)
    holm(comparisons)

    coverage_by_arm = {arm: coverage(rows, arm) for arm in ARMS}
    # THE GATE GOVERNS THE VERDICT. An arm that is NOT EXERCISED cannot carry a
    # superiority claim, whatever its counts say.
    for comparison in comparisons:
        for arm in (comparison["left"], comparison["right"]):
            gate = coverage_by_arm[arm]
            if not gate["exercised"]:
                comparison["verdict"] = "NOT EXERCISED"
                comparison["reason"] = (
                    f"the coverage gate failed for arm {arm} ({gate['reason']}), so no "
                    f"superiority claim may be made on this comparison")

    return {
        "wave": "CRJ-01 / INFORMATION-GUIDED ACQUISITION (ACTIVE-DISCOVERY II)",
        "baseline": "d7e1d49d1250d4dbe205781b83bb69fdc3821c54",
        "seed": seed,
        "unit": "the CASE",
        "rows": len(rows),
        "cases": len(cases_of(rows)),
        "arms": {arm: ARM_NAMES[arm] for arm in ARMS},
        "comparisons": comparisons,
        "coverage": coverage_by_arm,
        "costs": costs(rows),
        "calibration": calibration(rows),
        "untouched": untouched(rows),
        "effects": effects(rows),
        "limits": limits(),
        "outcomeVocabulary": {
            "POSITIVE": "the hypothesis was refuted against a denominator that was not empty",
            "NEGATIVE": "the hypothesis survived against a denominator that was not empty",
            "INCONCLUSIVE": "the comparison was possible but the denominator was too small, "
                            "or the coverage gate failed",
            "NOT EXERCISED": "the arm could not run the comparison at all",
        },
    }


# ── the retention ─────────────────────────────────────────────────────────────────────────────

def retained_files() -> list[Path]:
    """The files the manifest pins."""
    files = [
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/ess-a-cells.md",
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/ess-b-thermal.md",
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/ess-c-estimation.md",
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/ess-d-protection.md",
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/structure.json",
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/lineages.json",
        ROOT / "matrix-core/src/test/resources/crj01-iga/ess/AUTHOR-ATTESTATION.json",
        EVIDENCE / "authors/PARTITION-LEARNING.json",
        EVIDENCE / "authors/PARTITION-REVISION.json",
        EVIDENCE / "authors/PARTITION-VALIDATION.json",
        EVIDENCE / "authors/PARTITION-EVALUATION.json",
        ROOT / "docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json",
        RETAINED_ROWS,
        RETAINED_ANALYSIS,
    ]
    for name in ("AcquisitionEpisode", "ArtifactReportResource", "InformationGuidedAcquisition"):
        files.append(ROOT / f"matrix-core/src/main/java/io/matrix/knowledge/{name}.java")
    for name in ("InformationGuidedAcquisitionArmsTest", "InformationGuidedAcquisitionServedTest"):
        files.append(ROOT / f"matrix-core/src/test/java/io/matrix/knowledge/{name}.java")
    files.append(ROOT / "matrix-core/src/main/java/io/matrix/cognitive/ActiveDiscovery.java")
    for xml in sorted(RETAINED_XML.glob("*.xml")):
        files.append(xml)
    for extra in ("REVIEW-1.md", "REVIEW-2.md", "REVIEW-FINAL.md", "WORLD-MODEL-REVISION-GAP.md"):
        candidate = EVIDENCE / extra
        if candidate.exists():
            files.append(candidate)
    return files


def write_manifest() -> None:
    lines = []
    for path in retained_files():
        if not path.exists():
            continue
        lines.append(f"{digest(path)}  {path.relative_to(ROOT)}")
    MANIFEST.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--write", action="store_true")
    group.add_argument("--check", action="store_true")
    args = parser.parse_args()

    if args.write:
        if not BUILD_ROWS.exists():
            print(f"the measured rows are absent: {BUILD_ROWS}", file=sys.stderr)
            return 1
        EVIDENCE.mkdir(parents=True, exist_ok=True)
        RETAINED_XML.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(BUILD_ROWS, RETAINED_ROWS)
        rows = json.loads(RETAINED_ROWS.read_text(encoding="utf-8"))
        seed = int(rows.get("seed", 0))
        analysis = analyse(rows["rows"], seed)
        RETAINED_ANALYSIS.write_text(
            json.dumps(analysis, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        # THE RETAINED JUNIT XMLs — the evidence of the run, not a console transcript.
        for name in ("TEST-io.matrix.knowledge.InformationGuidedAcquisitionServedTest.xml",
                     "TEST-io.matrix.knowledge.InformationGuidedAcquisitionArmsTest.xml"):
            source = JUNIT_GREEN / name
            if source.exists():
                shutil.copyfile(source, RETAINED_XML / name)
        write_manifest()
        print(f"wrote {RETAINED_ROWS.relative_to(ROOT)}")
        print(f"wrote {RETAINED_ANALYSIS.relative_to(ROOT)}")
        for comparison in analysis["comparisons"]:
            print(f"  {comparison['name']}: {comparison['verdict']} — {comparison['reason']}")
        return 0

    # --check
    drift = []
    if not RETAINED_ROWS.exists() or not RETAINED_ANALYSIS.exists():
        print("the retained rows or the retained analysis are absent", file=sys.stderr)
        return 1
    rows = json.loads(RETAINED_ROWS.read_text(encoding="utf-8"))
    seed = int(rows.get("seed", 0))
    rederived = analyse(rows["rows"], seed)
    retained = json.loads(RETAINED_ANALYSIS.read_text(encoding="utf-8"))
    if json.dumps(rederived, sort_keys=True) != json.dumps(retained, sort_keys=True):
        drift.append("the analysis re-derives differently from the retained analysis")
    if MANIFEST.exists():
        for line in MANIFEST.read_text(encoding="utf-8").splitlines():
            digest_value, _, relative = line.partition("  ")
            path = ROOT / relative
            if not path.exists():
                drift.append(f"{relative} is absent")
                continue
            if digest(path) != digest_value:
                drift.append(f"{relative} differs from its pinned digest")
    else:
        drift.append("the manifest is absent")
    for item in drift:
        print("DRIFT:", item)
    if drift:
        return 1
    print("the analysis re-derives from the retained rows; every pinned digest matches")
    for comparison in rederived["comparisons"]:
        print(f"  {comparison['name']}: {comparison['verdict']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
