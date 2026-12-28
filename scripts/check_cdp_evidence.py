#!/usr/bin/env python3
"""Read the retained MATRIX development evidence. Never start a service or write a workspace."""

import csv
import hashlib
import json
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
EVIDENCE = ROOT / "docs-v2/engineering/evidence"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def index(rows, key):
    result = {row[key]: row for row in rows}
    require(len(rows) == len(result), f"duplicate {key}")
    return result


def check_sources(files):
    require(files, "empty source manifest")
    for name, expected in files.items():
        path = (ROOT / name).resolve()
        require(path.is_relative_to(ROOT / "matrix-core/src"), "unexpected source path")
        require(hashlib.sha256(path.read_bytes()).hexdigest() == expected, f"source drift in {name}")


def check_revision(rows):
    views = index(rows, "view")
    require(set(views) == {"current", "earlier", "current-repeat"}, "incomplete revision history")
    earlier = views["earlier"]
    require(earlier["disposition"] == "ANSWERED" and earlier["citations"] > 0, "missing earlier support")
    for view in ("current", "current-repeat"):
        row = views[view]
        require(row["disposition"] == "ABSTAINED" and row["reason"] is True and row["citations"] == 0,
                f"unexplained or unsupported answer in {view}")
    require(all(row["digestMatched"] is True for row in rows), "revision digest mismatch")


def check_change(data):
    check_sources(data["runtime_sources"])
    original = index(data["historical_rows"], "control")
    require(original["2-PERSISTENT-ENVIRONMENTAL-CHANGE"]["control_result"] == "FAIL",
            "historical control 2 was relabelled")
    arms = index(data["followup"], "control")
    answers = None
    for mode, expected in (("AT_PROBE", "e2"), ("STARTUP_SNAPSHOT", "e1"), ("ABSENT", "e1")):
        arm = arms["2-WITNESS-" + mode]
        answers = arm["observations"] if answers is None else answers
        require(answers == arm["observations"], f"unequal primary answers for {mode}")
        require(len(answers) == arm["occurrences"] == arm["probes_spent"] == 6
                and arm["probes_spent"] <= arm["probes_allowed"]
                and arm["events"].count("DISCRIMINATION") == 2, f"incorrect probe cost for {mode}")
        expected_standings = {"AT_PROBE": ["ADMITTED"] * 3, "ABSENT": ["NONE"] * 3,
                              "STARTUP_SNAPSHOT": ["ADMITTED", "REJECTED", "REJECTED"]}
        require(arm["witness_standings"] == expected_standings[mode], f"unexpected standings for {mode}")
        changed = expected == "e2"
        require(arm["epoch_reported"] == expected, f"unsupported epoch for {mode}")
        require(arm["events"].count("ESTABLISHED_CHANGE") == len(arm["epoch_boundaries"]) == int(changed),
                f"unmatched transition for {mode}")
        if changed:
            require(arm["epoch_boundaries"][0][0] == arm["probed_assignments"][-1] == "alpha=0,beta=1,gamma=0",
                    "wrong witness boundary")
        else:
            require("INSUFFICIENT_EVIDENCE" in arm["events"], f"missing uncertainty for {mode}")


def check_transfer(data):
    require(data["sealed"] is False, "DEV evidence cannot support a sealed result")
    check_sources(data["instrument"]["sourceSha256"])
    labels = {"a/measured": "reference", "b/novel": "fresh replay", "b/repeat": "primed replay",
              "c/measured": "forced procedure", "c/served": "ordinary routing"}
    rows = data["novel"]
    require(set(rows) == set(labels), "unmatched comparison arms")
    summary = []
    for key, label in labels.items():
        row = rows[key]
        require(row["crashes"] == 0 and row["total"] == 5 and 0 <= row["grounded"] <= row["total"],
                f"invalid denominator or crash for {key}")
        summary.append(f"{label} {row['grounded']}/{row['total']}")
    return ", ".join(summary)


def check_unseen(data):
    check_sources({
        "matrix-core/src/main/java/io/matrix/distill/Distiller.java": data["recheck"]["sourceSha256"],
        "matrix-core/src/test/java/io/matrix/distill/Exp009bCpuVsOnnxTest.java": data["testSha256"],
    })
    require(data["recheck"]["unseen"] == data["unseen"], "EXP-009B repeat disagrees with the recorded split")
    runs = index(data["unseen"], "seed")
    require(set(runs) == set(range(42, 47)), "incomplete EXP-009B seeds")
    for seed, row in runs.items():
        require(row["training"] == 1400 and row["unseen"] == 600, f"incorrect split for seed {seed}")
        require(0 < row["teacherPositive"] < row["unseen"] and row["predictedPositive"] == 0
                and row["matched"] == row["constantFalseMatches"] == row["unseen"] - row["teacherPositive"],
                f"inconsistent constant baseline for seed {seed}")
    return sum(r["matched"] for r in runs.values()), sum(r["unseen"] for r in runs.values())


def check_native(data):
    check_sources(data["sourceSha256"])
    rows = data["postgresql"]
    require(len(rows) == 12 and all(r["passed"] is True and r["status"] == r["expected"] for r in rows),
            "failed or missing PostgreSQL checks")
    ready = [r for r in rows if r["path"] == "/q/health/ready"]
    require([r["status"] for r in ready] == [200, 503, 200, 503], "readiness transition missing")
    for r in ready:
        expected = "UP" if r["status"] == 200 else "DOWN"
        require(r["checks"]["Reactive PostgreSQL connections health check"] == expected,
                "reactive status disagrees with readiness")
    require([r["status"] for r in rows if r["path"] == "/q/health/live"] == [200] * 3,
            "liveness changed during database loss")
    require([r["path"] for r in rows[6:]] == [
        "/q/health/ready", "/q/health/live", "/q/health/ready",
        "/api/v1/explain/audit", "/q/health/ready", "/q/health/live"
    ] and rows[9]["status"] == 200, "missing audit after recovery")


def review():
    def read(name):
        return json.loads((EVIDENCE / name).read_text(encoding="utf-8"))

    run = read("cdp-native/journey.json")
    journey = run["packagedJvm"]
    checks = index(journey["checks"], "check")
    require(len(checks) == 20 and all(c["passed"] is True for c in checks.values()), "incomplete report journey")
    abort = journey["lateAppendAbort"]
    require(abort["status"] == 201 and abort["warning"] is True and abort["digestMatched"] is True,
            "history failure did not preserve a verified result with warning")
    check_revision(read("cdp-native/revision.json"))
    check_native(read("cdp-level2/teacher-verification.json"))
    transfer = check_transfer(read("cdp-native/dev-scoring.json"))
    check_change(read("cdp-level2/control-followups.json"))
    matches, unseen = check_unseen(read("cdp-level2/exp009b.json"))
    with (EVIDENCE / "cdp-native/reconciliation.csv").open(encoding="utf-8", newline="") as source:
        skips = list(csv.DictReader(source))
    require(len({(row["class"], row["original_xml_case"]) for row in skips}) == len(skips),
            "duplicate original test")
    require(Counter(row["result"] for row in skips) == {"PASS": 163, "RED_FAILURE": 2, "ARCHIVED": 8},
            "unreconciled conditional tests")
    return [
        "Retained DEV records only. No application or benchmark was run.",
        f"Report journey at {run['githubCommit'][:8]} passed {len(checks)} checks. History failure warned.",
        "Source replacement preserved the earlier answer and explained both current abstentions.",
        "Open DEV comparison — " + transfer + ".",
        "Original control 2 remains FAIL. Separate P3 follow-up reached e2 only with three admissions.",
        f"EXP-009B — {matches}/{unseen} on unseen keys, tied with always predicting false.",
        "Native PostgreSQL — readiness tracked loss and recovery, liveness stayed up.",
        "Original skips — 163 passed later, 2 negative controls failed, 8 archived methods.",
    ]


if __name__ == "__main__":
    try:
        print(*review(), sep="\n")
    except (OSError, ValueError, KeyError, IndexError, TypeError, csv.Error) as exc:
        sys.exit(f"Evidence check failed — {exc}")
