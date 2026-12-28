#!/usr/bin/env python3
"""Read the retained MATRIX development evidence. Never start a service or write a workspace."""

import argparse
import csv
import hashlib
import json
import re
import sqlite3
import sys
from xml.etree import ElementTree as ET
from collections import Counter
from contextlib import closing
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


def transition(files, stage, replaced):
    """Each new measurement keeps the source digests of its immediate predecessor."""
    data = json.loads((EVIDENCE / f"cdp-native/{stage}.json").read_text(encoding="utf-8"))
    current = dict(files)
    for path in replaced:
        require(path in current and current[path] == data["priorSha256"][path],
                f"{stage} history changed for {path}")
        current[path] = data["sourceSha256"][path]
    return current


def after_retention(files, replaced):
    """Follow the two measurements separately so the first remains reproducible."""
    current = transition(files, "retention", replaced)
    shared = [path for path in replaced if path.endswith((
        "/LearningWorkbenchResource.java", "/RetentionExperiment.java",
        "/workbench/index.html", "/workbench-assessment.test.mjs"))]
    return transition(current, "retention-comparison", shared) if shared else current


def after_practice(files, *replaced):
    current = transition(files, "practice", replaced)
    if any(p.endswith("/KnowledgeWorkbench.java") for p in replaced):
        current = transition(current, "retention", [p for p in replaced if p.endswith("/KnowledgeWorkbench.java")])
    successors = [p for p in replaced if p.endswith("/RevisionDependencyTest.java")]
    if successors:
        current = transition(current, "inference", successors)
        current = transition(current, "teaching", successors)
    return current


def after_withdrawal(files, *replaced):
    current = transition(files, "withdrawal", replaced)
    through_practice = [p for p in replaced
                        if p.endswith(("/KnowledgeWorkbench.java", "/RevisionDependencyTest.java"))]
    if through_practice:
        current = after_practice(current, *through_practice)
    successors = [p for p in replaced if p.endswith("/SourceRevisionView.java")]
    if successors:
        current = transition(current, "inference", successors)
    return current


def check_prior_sources(files, changed):
    """Bind earlier measurements to the exact sources replaced during recovery."""
    recovery = json.loads((EVIDENCE / "cdp-native/assessment-recovery.json").read_text(encoding="utf-8"))
    prior = recovery["priorSha256"]
    current = dict(files)
    for name in changed:
        require(current.pop(name, None) == prior[name], f"source history changed for {name}")
    check_sources(current)


def native_test_before_dashboard():
    path = ROOT / "matrix-core/src/test/java/io/matrix/MatrixIT.java"
    prefix, marker, _ = path.read_bytes().partition(b"\n    @Test\n    @Order(13)\n")
    require(marker, "missing dashboard control")
    return prefix + b"}\n"


def native_test_before_private_directory():
    """Verify earlier measurements against the test fixture used for those runs."""
    source = native_test_before_dashboard()
    current = b'Files.createTempDirectory(work, "reports-")'
    prior = b'Files.createDirectory(work.resolve("reports"))'
    require(source.count(current) == 1, "missing private native report directory")
    return source.replace(current, prior)


def check_assessment(data):
    main = "matrix-core/src/main/java/io/matrix/knowledge/"
    test = "matrix-core/src/test/java/io/matrix/"
    suite = test + "MatrixIT.java"
    prior = data["priorSha256"]
    require(set(prior) == {suite, main + "KnowledgeWorkbench.java", main + "KnowledgeStore.java",
                           main + "acquisition/DocumentImporter.java"}, "missing assessment history")
    prefix, marker, _ = native_test_before_private_directory().partition(b"\n    @Test\n    @Order(11)\n")
    require(marker and hashlib.sha256(prefix + b"}\n").hexdigest() == prior[suite],
            "earlier native tests changed")
    require(set(data["sourceSha256"]) == set(prior) | {
        test + "knowledge/DocumentAssessmentRecoveryTest.java", main + "AssessmentDataset.java",
        main + "AssessmentItem.java", main + "LearningWorkbenchResource.java"},
        "missing assessment implementation")
    sources = dict(data["sourceSha256"])
    prefix, marker, _ = native_test_before_private_directory().partition(b"\n    @Test\n    @Order(12)\n")
    require(marker and hashlib.sha256(prefix + b"}\n").hexdigest() == sources.pop(suite),
            "native assessment tests changed")
    current = after_practice(after_withdrawal(sources, main + "KnowledgeWorkbench.java"),
                             main + "AssessmentDataset.java")
    current = transition(current, "document-transfer", [main + "acquisition/DocumentImporter.java"])
    current = transition(current, "definition-transfer", [main + "KnowledgeStore.java"])
    check_sources(after_retention(current, [main + "KnowledgeStore.java", main + "LearningWorkbenchResource.java"]))
    for tag, tests, failed, errors in (("nativeImportRed", 1, 1, 0), ("pairRed", 1, 0, 1),
                                       ("pairGreen3", 33, 0, 0), ("smoke27", 11, 0, 0)):
        require(data["runs"][tag] == dict(tests=tests, failures=failed, errors=errors,
                                          skipped=0, exit=failed + errors),
                f"missing assessment controls for {tag}")
    old, new = data["before"], data["after"]
    require(old["importStatus"] == 500 and old["binary"] != new["binary"]
            and (new["importStatus"], new["pendingStatus"], new["retryStatus"]) == (200, 503, 200)
            and new["warning"] == "ASSESSMENT_PREPARATION_INCOMPLETE", "unsafe import recovery")
    for run in (old, new):
        rows = run["corrections"]
        require(len(rows) == 4 and {(r["mode"], r["phase"]) for r in rows} == {
            (mode, phase) for mode in ("direct", "unrelated") for phase in ("immediate", "reopened")
        }, "missing native restart")
        for row in rows:
            require(row["history"] is True and row["oldInAnswer"] is (run is old),
                    "native correction history or stale answer")
            if run is new:
                direct = row["mode"] == "direct"
                require(row["newInAnswer"] is direct and row["newCitation"] is direct
                        and (row["disposition"], row["references"]) ==
                        (("ANSWERED", 1) if direct else ("ABSTAINED", 0))
                        and (direct or row["explained"] is True), "unsupported native answer")


def check_observations(data):
    expected = {"matrix-core/src/main/java/io/matrix/cognitive/OutcomeSnapshot.java",
                "matrix-core/src/test/java/io/matrix/MatrixIT.java"}
    require(set(data["sourceSha256"]) == expected, "missing native observation sources")
    sources = dict(data["sourceSha256"])
    require(hashlib.sha256(native_test_before_private_directory()).hexdigest()
            == sources.pop("matrix-core/src/test/java/io/matrix/MatrixIT.java"), "native replay tests changed")
    check_sources(sources)
    for tag, count, failures in (("observeRed", 1, 1), ("registry28", 22, 0), ("smoke28", 12, 0)):
        require(data["runs"][tag] == dict(tests=count, failures=failures, errors=0, skipped=0, exit=failures),
                f"missing observation test {tag}")
    before, after = data["before"], data["after"]
    require(before["binary"] != after["binary"]
            and [r["status"] for r in before["switch"]] == [500, 409, 409, 409, 409, 409],
            "missing native serialization failure")
    actions = ["first", "repeat", "changed", "reopen", "repeat", "changed"]
    require(data["sequence"] == actions, "unmatched restart control")
    for run in (before, after):
        require(run["steps"] == ["start", "infer", "ordinary", "stream", "document", "report",
                                  "observe", "repeat", "changed", "start", "infer", "ordinary", "stream",
                                  "observe", "repeat", "changed"], "incomplete caller check")
        require((run["ordinary"], run["stream"]) == ("pure-bir", "brain-decision")
                and run["ordinaryTrace"] is True and run["streamTrace"] is False,
                "chat trace confused with kernel observation")
        fields = {"claims", "evidence", "predictions", "errors", "procedures", "tasks"}
        require(run["before"] == dict.fromkeys(fields, 0) and set(run["observed"]) == fields
                and all(run["observed"][key] > 0 for key in ("claims", "evidence", "predictions"))
                and run["unchangedThroughRestart"] is True, "unverified kernel summary")
    require(before["observed"] == after["observed"], "observation counts changed")
    require(len(after["switch"]) == len(after["otherDomain"]) == len(actions),
            "missing observation retry")
    for step, row in zip(actions, after["otherDomain"]):
        conflict = step == "changed"
        require(row["status"] == 409 and row["sameEpisode"] is (not conflict)
                and row["outcome"] == (None if conflict else "REFUSED"),
                "unsupported observation was admitted or lost on replay")
    for step, row in zip(actions, after["switch"]):
        if step == "changed":
            require(row["status"] == 409 and row["sameEpisode"] is False, "lost payload conflict")
        else:
            require(row["status"] == 200 and row["sameEpisode"] is True and row["outcome"] == "COMPLETED",
                    "keyed outcome did not replay")


def check_probe_sensitivity(data):
    files = data["sourceSha256"]
    check_sources(files)
    classes = data["normal"]["classes"]
    rows = data["perturbed"]["failures"]
    require(len(files) == 11 and len(classes) == 12 and len(rows) == 53
            and {row["test"].split("#")[0] for row in rows} == set(classes)
            and {row["file"] for row in rows} == set(files), "incomplete probe census")
    require(data["normal"]["run"] == "confirm29" and data["perturbed"]["exit"] == 1
            and sum(r["tests"] for r in classes.values()) == 54
            and sum(r["skipped"] for r in classes.values()) == 1
            and classes["io.matrix.knowledge.HardReviewP1DefinitionsTest"]["skipped"] == 1,
            "probe skip or exit mismatch")
    counts = Counter(row["test"].split("#")[0] for row in rows)
    require(len({row["test"] for row in rows}) == len(rows)
            and counts == {c: r["tests"] - r["skipped"] for c, r in classes.items()},
            "incomplete probe coverage")
    prior = data["prior"]
    require(prior["method"] == "io.matrix.knowledge.HardReviewP1DefinitionsTest#theReImportAndTheTouchedConcepts"
            and prior["observations"] == [3, 4], "missing count discrepancy")
    for runs, tests, expected in (
            (data["matched"], 53, {"baseline31": 0, "sensitivity31": 53}),
            (prior["runs"], 41, {"baseline29extra": 0, "sensitivity29extra": 40})):
        require(runs.keys() == expected.keys(), "missing matched run")
        for name, count in expected.items():
            run = runs[name]
            require(run["tests"] == tests and run["failures"] == count and run["exit"] == int(count > 0)
                    and run["errors"] == run["skips"] == 0, "unmatched probe outcomes")
    for row in rows:
        name, method = row["test"].split("#")
        source = (ROOT / row["file"]).read_text(encoding="utf-8").splitlines()
        start, end = row["line"], row["failureLine"]
        require(0 < start < end <= len(source) and row["original"] in source[start - 1]
                and row["original"] != row["perturbed"] and "assert" not in row["perturbed"].replace("asserts", "")
                and "\n" not in row["perturbed"] and not source[start - 1].lstrip().startswith("assert")
                and row["failure"] in {"org.opentest4j.AssertionFailedError", "java.lang.AssertionError"},
                "invalid observation change")
        prefix = "\n".join(source[:start - 1])
        require(prefix.rfind("void " + method + "(") > prefix.rfind("class " + name.split(".")[-1]) >= 0
                and "    }" not in source[start:end - 1]
                and source[end - 1].strip().startswith(("assert", ".isNotBlank(", "AdversarialProbePremiseTest.assert")),
                "failure outside selected probe")


def check_report_key(data, observations):
    require(data["image"] == observations["after"]["binary"]
            and data["first"] != data["replacement"]
            and all(len(bytes.fromhex(data[k])) == 32 for k in ("first", "replacement")),
            "unverified replacement artifact")
    order = [(phase, label) for phase in ("immediate", "reopened")
             for label in ("identical", "question", "level", "reportName", "identicalAfterConflicts")]
    order.extend([("reopened", "workspace"), ("reopened", "freshKey")])
    rows = data["controls"]
    require([(row["phase"], row["change"]) for row in rows] == order, "missing report key controls")
    for row in rows:
        expected = (409, None, False)
        if row["change"] in ("identical", "identicalAfterConflicts"):
            expected = (200, "REPLAYED", True)
        elif row["change"] == "freshKey":
            expected = (201, "WRITTEN", False)
        require(row["originalIntact"] is True
                and (row["status"], row["disposition"], row["sameDigest"]) == expected,
                "stale replay or changed original")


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


def check_proof_reports(data):
    # The eight original tests ran on an earlier revision. Reconstruct that
    # exact file from the unchanged prefix. check_response_source verifies
    # the current file, including both appended tests.
    sources = dict(data["after"]["sourceSha256"])
    test = "matrix-core/src/test/java/io/matrix/MatrixIT.java"
    first_eight, marker, _ = native_test_before_private_directory().partition(b"\n    @Test\n    @Order(9)\n")
    require(marker and hashlib.sha256(first_eight + b"}\n").hexdigest() == sources.pop(test, None),
            "historical native controls changed")
    check_sources(sources)
    require((data["before"]["status"], data["before"]["error"]) == (500, "REFUSED_WRITE_FAILED"),
            "missing native failure control")
    rows = data["after"]["requests"]
    required = {(mode, view) for mode in ("removed", "repeated", "alternate")
                for view in ("current", "historical", "current-replay")}
    require(len(rows) == len(required) and {(r["mode"], r["view"]) for r in rows} == required,
            "incomplete native comparison")
    for row in rows:
        require(row["status"] == (200 if row["view"] == "current-replay" else 201)
                and row["digestMatched"] is True, "unverified native report")
        if row["view"] == "historical" or row["mode"] == "alternate":
            require(row["disposition"] == "ANSWERED" and row["claims"] == ["target"], "lost complete proof")
        else:
            require(row["disposition"] == "ABSTAINED" and not row["claims"] and row["explained"] is True,
                    "unsupported dependency")


def check_admission(data):
    require(data["sealed"] is False, "public comparison presented as sealed")
    sources = dict(data["sourceSha256"])
    # The correction controls are appended after the original admission suite.
    test = "matrix-core/src/test/java/io/matrix/knowledge/CRJ01H2ServedTransferTest.java"
    old, marker, _ = (ROOT / test).read_bytes().partition(
        b"\n    @Test\n    void aRelevantCorrectionReplacesTheExplanationEvenWhenTheDocumentSurvives()")
    require(marker and hashlib.sha256(old + b"}\n").hexdigest() == sources.pop(test, None),
            "original admission experiment changed")
    selector = "matrix-core/src/main/java/io/matrix/cognitive/algorithms/AlgorithmSelector.java"
    launch = json.loads((EVIDENCE / "cdp-native/launch.json").read_text(encoding="utf-8"))
    require(sources[selector] == launch["priorSha256"][selector], "selector admission history changed")
    sources[selector] = launch["sourceSha256"][selector]
    check_sources(after_withdrawal(sources, "matrix-core/src/main/java/io/matrix/cognitive/report/ReportProcedureMethod.java"))
    split = ROOT / "docs-v2/engineering/CRJ-01-H2-DEV-SPLIT.json"
    require(hashlib.sha256(split.read_bytes()).hexdigest() == data["splitSha256"], "split changed")
    novel = [c["id"] for c in json.loads(split.read_text(encoding="utf-8"))["cases"] if c["subset"] == "NOVEL"]
    observations = index(data["observations"], "episodeId")
    require(len(observations) == 2 and len(novel) == 5, "incomplete intervention")
    first, second = observations
    require(set(observations[second]["sourceIds"]) < set(observations[first]["sourceIds"]),
            "unexpected exposure")
    arms = index(data["runs"], "mode")
    admitted = {"NONE": [], "FIRST": [first], "SECOND": [second], "BOTH": [first, second],
                "REFERENCE": [], "REPLAY_COLD": [], "REPLAY_PRIMED": []}
    require(set(arms) == set(admitted), "unmatched admission modes")
    procedure = arms["BOTH"]["procedureId"]
    require(procedure and procedure.startswith("procedure."), "missing promoted procedure")
    for mode, arm in arms.items():
        require(arm["admitted"] == admitted[mode], "observation substitution")
        learned = mode in ("FIRST", "BOTH")
        require(arm["promoted"] is learned and arm["procedureId"] == (procedure if learned else None),
                "promotion disagrees with recorded support")
        require([r["caseId"] for r in arm["rows"]] == novel, "mismatched novel cases")
        for row in arm["rows"]:
            if mode == "REPLAY_COLD":
                require(row["disposition"] == "REFUSED" and row["grounded"] is False
                        and row["effectVerified"] is False and row["citations"] == 0
                        and row["goldPropositionsMatched"] == 0, "unprimed replay credited")
                continue
            replay = mode == "REPLAY_PRIMED"
            expected = procedure if learned else "report.journey.reference.v1"
            require(row["methodId"] == ("report.journey.replay.v1" if replay else expected)
                    and row["disposition"] == ("REPLAYED" if replay else "WRITTEN"),
                    "wrong method or replay")
            require(row["grounded"] is True and row["effectVerified"] is True
                    and 0 < row["goldPropositionsMatched"] <= row["citations"], "unverified admission outcome")

    baseline = data["before"]
    reference = "report.journey.reference.v1"
    require([b["methods"] for b in baseline] == [[procedure] * 5, [procedure] * 5, [procedure] + [reference] * 4],
            "historical routing changed")
    runs = index(data["replications"], "run")
    require(set(runs) == {"local-pinned.json", "cost18.json", "route18.json"}, "missing replication")
    sources = [r["sha256"] for r in [*baseline, *runs.values()]]
    require(len(set(sources)) == len(sources), "reused run")
    projection = json.dumps(data["runs"], sort_keys=True, separators=(",", ":")).encode()
    digest = hashlib.sha256(projection).hexdigest()
    require(all(r["selectionSha256"] == digest for r in runs.values()), "replication mismatch")
    for name, classes, tests in (("cost18", 50, 319), ("route18", 7, 43)):
        result = data["xml"][name]
        require((result["classes"], result["tests"]) == (classes, tests)
                and all(result[key] == 0 for key in ("skipped", "failures", "errors")),
                "incomplete regression in " + name)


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


def check_grants(data, prior, retained=None):
    """Separate a durable test grant, a kernel decision and an actual observation."""
    package = "matrix-core/src/test/java/io/matrix/cognitive/"
    require(data["issuer"] == "DEV_FIXTURE_ONLY" and data["base"] == "3591376458d3c8be6b1c777109bd476e173f8320"
            and data["productionTree"] == "fcb36eddb6e4e6b8bf77ff8b475a9f361a915a86"
            and data["coreTree"] == "f61fae8638c2aab8e8887325881d5af16dca96e5"
            and set(data["sourceSha256"]) == {package + name + ".java" for name in
                ("HypothesisFormationStage2ControlsFollowupTest", "CognitiveWriterLockTest")}, "wrong grant scope")
    check_sources(data["sourceSha256"])
    old = index(prior["followup"], "control")
    new = index(data["rows"], "control")
    expected = {"10-COMPETING-KEYS": 8, "10-OVERLAPPING-GRANTS": 8, "10-INTERRUPTED-GRANT": 7}
    require(data["retainedRows"] == len(old) == 7 and set(new) == set(expected), "missing grant controls")
    for label, spent in expected.items():
        r = new[label]
        require(r["issued"] == r["probes_allowed"] == 8 and r["refused"] == 1
                and r["permitted"] == r["probes_spent"] == r["occurrences"] == r["witness_attestations"] == spent
                and r["probed_assignments"] == old["10-BOUNDED-RESUBMISSION"]["probed_assignments"][:spent],
                "unaccounted grant or probe")
    for stage, status, count in (("before", 200, 9), ("after", 409, 8)):
        overlap = dict(first=200, second=status, probes=count, granted=count, observations=count)
        lost = dict(second=status, probes=count-1, granted=count-1, observations=count-1)
        require(data[stage] == dict(overlap=overlap, interrupted=lost), "grant reproduction changed")
    failures = ["aLostDecisionCannotRefundAnIssuedAuthority()", "twoServicesCannotSpendTheLastGrantTwice()"]
    checks = {"prior50": (4, failures), "links50": (4, []),
              "unsafe50": (1, ["theServedRouteDeclaresAnUnsafeFamilyVerdict()"]),
              **{name: (12, []) for name in ("pair50a", "pair50b", "pair50c")}}
    for tag, (total, failed) in checks.items():
        record = data["focused"][tag]
        require(record["tests"] == total and record["failed"] == failed and not record["errors"]
                and record["passed"] == total - len(failed) and record["exit"] == int(bool(failed)),
                "unexpected grant or negative control outcome")
        if retained is not None:
            folder = retained / "grants50" / tag
            raw = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
            cases = ET.fromstring(raw).findall("testcase")
            require(hashlib.sha256(raw).hexdigest() == record["xmlSha256"] and len(cases) == total
                    and int((folder / "rc").read_text()) == record["exit"]
                    and not any(c.find("skipped") is not None or c.find("error") is not None for c in cases)
                    and sorted(c.get("name") for c in cases if c.find("failure") is not None) == failed,
                    "changed grant regression")
    run = data["run"]
    require(run["files"] == 25 and run["tests"] == 218 and run["pass"] == 217 and run["skips"] == 1
            and run["exit"] == run["errors"] == run["failures"] == 0, "incomplete grant regression")
    if retained is None:
        return
    cases = check_xml(retained / "xml/final50", run)
    require(int((retained / "logs/final50.rc").read_text()) == 0
            and all(cases.get("io.matrix.cognitive.HypothesisFormationStage2ControlsFollowupTest#" + name)
                    == ["pass"] for name in failures)
            and any("#RED: an UNSAFE certification" in k and v == ["skips"] for k, v in cases.items()),
            "wrong grant regression or skipped test")
    directory = retained / "grants50/final50"
    results = (directory / "CRJ-01-HF-STAGE2-CONTROLS-FOLLOWUP-ROWS.json").read_bytes()
    history = (directory / "CRJ-01-HF-STAGE2-CONTROLS-ROWS.json").read_bytes()
    require(hashlib.sha256(results).hexdigest() == data["draftSha256"]
            and index(json.loads(results), "control") == {**old, **new}, "changed follow-up observations")
    historical = index(json.loads(history)["rows"], "control")
    require(hashlib.sha256(history).hexdigest() == data["historicalSha256"] and all(
            all(historical[r["control"]][key] == value for key, value in r.items())
            for r in prior["historical_rows"]), "historical verdict changed")


def check_transfer(data):
    require(data["sealed"] is False, "DEV evidence cannot support a sealed result")
    check_prior_sources(data["instrument"]["sourceSha256"],
                        ["matrix-core/src/main/java/io/matrix/knowledge/acquisition/DocumentImporter.java"])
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


def check_imports(data):
    sources = data["sources"]
    require(len(sources) == 20 and any(f.endswith("/SafetensorsReader.java") for f in sources)
            and any(f.endswith("/BitLinearProjector.java") for f in sources), "incomplete import sources")
    runs = data["runs"]
    # The first reproduction failed all four cases. Only later runs can supply passes.
    counts = {
        "empty18": (16, 1), "empty19": (4, 14), "identity-red": (0, 0),
        "identity20b": (92, 14), "imports20b": (27, 0), "onnx20": (3, 0), "load19": (2, 0),
    }
    for name, (passed, skipped) in counts.items():
        row = runs[name]
        failures = 4 if name == "identity-red" else 0
        require(row["exit"] == int(failures > 0) and row["errors"] == 0
                and (row["pass"], row["skips"], row["failures"]) == (passed, skipped, failures)
                and row["tests"] == passed + skipped + failures, f"incomplete import run {name}")
    require(len(set(data["identityReproductions"])) == 4, "lost duplicate-name reproduction")
    cases = index(data["conditional"], "case")
    require(len(cases) == 14 and Counter(c["previous"] for c in cases.values()) == {"pass": 13, "skips": 1},
            "missing original fixture outcomes")
    require(Counter(c["run"] for c in cases.values()) == {"imports20b": 11, "onnx20": 3},
            "missing provisioned run")
    for case, row in cases.items():
        package = "research" if row["run"] == "onnx20" else "imports"
        require(case.startswith(f"io.matrix.{package}.") and row["absent"] == "skips"
                and row["present"] == "pass", f"unverified fixture case {case}")
    require(data["projection"] == {"layers": 24, "tensors": 288, "elements": 357897216, "slices": 25564128},
            "incomplete projection")
    require(data["cuda"] == "registered", "unsupported GPU claim")


def check_fetch_policy(data, startup):
    fetcher = "matrix-core/src/main/java/io/matrix/api/HuggingFaceFetcher.java"
    test = "matrix-core/src/test/java/io/matrix/api/HuggingFaceFetcherTest.java"
    require(startup[fetcher] == data["prior"] and set(data["sourceSha256"]) == {fetcher, test},
            "missing prior startup source")
    for tag, count, failed in (("startupRed34", 2, 2), ("startupGreen34", 13, 0)):
        run = data[tag]
        require(run["tests"] == count and run["failures"] == failed and run["exit"] == int(failed > 0)
                and run["errors"] == run["skips"] == 0, "incomplete startup controls")
    return data["sourceSha256"]


def check_boundaries(imports, chain, transfer, startup):
    # A later change replaced four files. Bind both versions to their own run.
    before = imports["sources"]
    current = chain["sources"]
    require(chain["importReview"] == transfer["base"] and len(current) == 20, "missing follow-up sources")
    changed = before.keys() & current.keys()
    require(len(changed) == 4 and chain["prior"] == {path: before[path] for path in changed},
            "original import evidence changed")
    overrides = startup["sources"]
    previous = {k: v for k, v in current.items() if k in overrides}
    require(len(previous) == 7 and previous == startup["previous"] and len(overrides) == 12,
            "lost original CLI command sources")
    cache = json.loads((EVIDENCE / "cdp-native/startup-cache.json").read_text(encoding="utf-8"))
    check_sources({**before, **current, **overrides, **check_fetch_policy(cache, overrides)})
    red, green = startup["before"], startup["after"]
    require(red["failures"] == 1 and red["exit"] != 0 and red["image"] != green["image"]
            and green["tests"] == red["tests"] == 4
            and all(green[k] == 0 for k in ("failures", "errors", "skips", "exit")),
            "missing native permission regression or successful rebuild")
    runs = chain["runs"]
    for name, failures in (("chainRed", 6), ("cliRed", 4), ("chainFinal", 0), ("cliFinal", 0)):
        run = runs[name]
        results = Counter()
        for counts in run["classes"].values():
            results.update(counts)
        expected = {"failure": failures} if failures else (
            {"pass": 11, "skipped": 3} if name == "chainFinal" else {"pass": 24})
        require(run["exit"] == int(failures > 0) and results == expected, f"unexpected result for {name}")
    require(runs["chainFinal"]["classes"]["ChainIdentityTest"] == {"pass": 9}
            and runs["cliFinal"]["classes"]["TrainOnAllPermissionsTest"] == {"pass": 4},
            "missing chain or permission controls")
    require(transfer["before"]["failures"] == 6 and transfer["before"]["exit"] != 0,
            "missing revision controls")
    after = transfer["after"]
    require(after["tests"] == sum(after["classes"].values()) == 37
            and all(after[key] == 0 for key in ("failures", "errors", "skipped", "exit")),
            "incomplete workspace transfer run")
    prefix = "matrix-core/src/main/java/io/matrix/knowledge/"
    sources = after_withdrawal(after["sources"], "matrix-core/src/test/java/io/matrix/knowledge/RevisionDependencyTest.java")
    current = transition(sources, "document-transfer", [prefix + "KnowledgeTransfer.java"])
    current = transition(current, "definition-transfer", [prefix + "KnowledgeTransfer.java"])
    check_prior_sources(current, [prefix + "KnowledgeWorkbench.java", prefix + "KnowledgeStore.java"])


def check_sentiment(data):
    require("matrix-core/src/test/java/io/matrix/MatrixIT.java" in data["sourceSha256"],
            "missing current native controls")
    archive = "matrix-core/src/main/resources/distilled-models/sentiment-classifier.json"
    require(data["archive"] == archive, "unknown archived table")
    content = (ROOT / archive).read_bytes()
    require(hashlib.sha256(content).hexdigest() == data["archiveSha256"], "archived table changed")
    table = json.loads(content)["tableHex"]
    require(data["parityMatches"] == len(table) == 65536
            and all(cell == str(i.bit_count() & 1) for i, cell in enumerate(table)),
            "parity audit does not cover the table")
    require((data["mode"], data["approval"], data["sentiment"]) == ("parity-demo", "WITHHELD", "unknown"),
            "demonstration cannot certify sentiment")
    for tag, total, failures in (("sentRed", 4, 4), ("sentFinal", 29, 0), ("smoke24", 9, 0)):
        run = data["runs"][tag]
        require(run["tests"] == total and run["exit"] == int(failures > 0)
                and run["failures"] == failures and run["errors"] == run["skips"] == 0,
                f"missing sentiment control {tag}")


def check_response_source(sentiment, data):
    historical = sentiment["sourceSha256"]
    require(historical == data["previousSha256"] and historical.keys() < data["sourceSha256"].keys(),
            "broken source history for chat")
    check_prior_sources(data["sourceSha256"], ["matrix-core/src/test/java/io/matrix/MatrixIT.java"])
    require(data["before"] == {"topics": {"chat": 64}, "codeDifferences": 12, "failureStatus": 200,
                               "recordedVerdict": "APPROVED", "streamVariants": 4, "resetAt": 11},
            "missing historical failure controls")
    require(data["after"] == {"topic": "unknown", "sentiment": "unknown", "failureStatus": 503,
                              "assistantRecordsOnFailure": 0, "warningAt": 11, "automaticResets": 0},
            "unverified labels or unsafe recovery")
    for tag, tests, failures in (("branchRed", 5, 5), ("branchFinal", 35, 0), ("smoke25", 10, 0)):
        row = data["runs"][tag]
        require(row["tests"] == tests and row["failures"] == failures
                and row["exit"] == int(failures > 0) and row["errors"] == row["skips"] == 0,
                f"incomplete chat evidence {tag}")


def check_corrections(data):
    require(data["sealed"] is False, "open H2 correction presented as sealed")
    before, after = data["before"], data["after"]
    check_sources(after_withdrawal(after["sourceSha256"],
                                   "matrix-core/src/main/java/io/matrix/knowledge/KnowledgeRetriever.java"))
    test = "matrix-core/src/test/java/io/matrix/knowledge/CRJ01H2ServedTransferTest.java"
    require(before["sourceSha256"][test] == after["sourceSha256"][test]
            and len(set(before["controls"])) == 2 and before["controls"] == after["controls"],
            "changed correction controls")
    require(before["exit"] == 1 and before["failures"] == before["tests"] == 2
            and before["errors"] == before["skipped"] == 0, "missing stale text reproduction")
    require(after["tests"] == 108 and after["exit"] == after["errors"] == after["failures"] == after["skipped"] == 0,
            "incomplete correction regression")
    rows = data["observations"]
    expected = {(change, phase) for change in ("direct", "unrelated") for phase in ("immediate", "reopened")}
    require(len(rows) == len(expected) and {(r["change"], r["phase"]) for r in rows} == expected,
            "incomplete correction comparison")
    for row in rows:
        result = ("ANSWERED", 1) if row["change"] == "direct" else ("ABSTAINED", 0)
        require(row["forcedOldProcedure"] == 422 and row["reportStatus"] == 201
                and (row["disposition"], row["activeCitations"]) == result
                and row["earlierExplanationInAnswer"] is False and row["referenceDigestMatched"] is True
                and row["originalReportUnchanged"] is True, "stale or unsupported explanation")


def check_verification(data, original, reports):
    sources = dict(data["sourceSha256"])
    require(sources.pop("matrix-core/src/test/java/io/matrix/MatrixIT.java")
            == hashlib.sha256(native_test_before_dashboard()).hexdigest(), "native test history changed")
    startup = json.loads((EVIDENCE / "cdp-native/startup-cache.json").read_text(encoding="utf-8"))
    require(sources.pop("matrix-core/src/main/java/io/matrix/api/HuggingFaceFetcher.java") == startup["prior"],
            "startup observer before cache policy changed")
    prefix = "matrix-core/src/main/java/io/matrix/knowledge/"
    sources = after_withdrawal(sources, prefix + "KnowledgeWorkbench.java", prefix + "KnowledgeRetriever.java")
    current = transition(sources, "document-transfer",
                         [prefix + "KnowledgeTransfer.java", prefix + "acquisition/DocumentImporter.java"])
    current = transition(current, "definition-transfer",
                         [prefix + "KnowledgeTransfer.java", prefix + "KnowledgeStore.java"])
    page_path = "matrix-core/src/main/resources/META-INF/resources/workbench/index.html"
    current = transition(current, "teaching", [page_path])
    current = after_retention(current, [page_path, prefix + "KnowledgeStore.java", prefix + "LearningWorkbenchResource.java"])
    check_native({**data, "sourceSha256": after_practice(current, prefix + "AssessmentDataset.java")})
    require(data["nativeReports"] == reports, "native report outcomes changed")
    require(data["chain"] == [
        {"phase": phase, "layers": count, "disabled": count == 0, "live": True}
        for phase, count in (("startup", 0), ("repaired", 1), ("conflict", 0), ("restored", 1))
    ], "missing conflict or recovery")
    page = data["workbench"]
    source = "matrix-core/src/main/resources/META-INF/resources/workbench/index.html"
    spec = ROOT / "scripts/tests/workbench-assessment.test.mjs"
    require(page["status"] == 200 and page["sha256"] == data["sourceSha256"][source]
            and page["specSha256"] == hashlib.sha256(spec.read_bytes().partition(b"\nfunction teaching() {")[0]).hexdigest()
            and data["nativeTree"] == data["mainTree"], "wrong workbench or native tree")
    for tag, failures in (("page29", 5), ("page30", 0)):
        run = page[tag]
        require(run["tests"] == 5 and run["failures"] == failures and run["exit"] == int(bool(failures)),
                "unexpected workbench outcome")
    root = data["privateRoot"]
    prior = root["run"]
    require(root["umask"] == "0002" and prior["pass"] == 14 and prior["failures"] == 2
            and prior["errors"] == prior["skips"] == 0 and prior["exit"] == 1
            and root["failed"] == [
                "io.matrix.MatrixIT#nativeDocumentImportBuildsExercisesAndAcceptsACorrection()",
                "io.matrix.MatrixIT#writesAndReplaysAnAttributedReportThroughTheNativeImage()"],
            "missing native directory controls")
    runs = data["runs"]
    repair = data["repair"]
    before = repair["before"]
    latest = runs["confirm29"]
    require(repair["case"] == "io.matrix.agent.react.ReActAgentLoopTest#runShouldNotAllowConcurrentExecution()"
            and before["exit"] == before["failures"] == 1 and before["errors"] == 0
            and before["pass"] + 1 == latest["pass"] and before["skips"] == latest["skips"]
            and before["tests"] == latest["tests"], "missing concurrency failure")
    for tag, count, failures in (("react29", 22, 0), ("reactRepeat29", 200, 0), ("reactFault29", 1, 1)):
        row = repair["reruns"][tag]
        require(row["tests"] == count and row["failures"] == row["exit"] == failures,
                "unexpected concurrency control")
    require(set(runs) == {"confirm20", "confirm24", "confirm25", "confirm27", "confirm29", "target21", "onnx20", "smoke32",
                          "clitests30-nativeBinaryTest", "clitests30-nativeBuildConfigTest"},
            "missing verification run")
    for name, row in runs.items():
        require(row["exit"] == row["errors"] == row["failures"] == 0
                and row["files"] > 0 and row["tests"] == row["pass"] + row["skips"]
                and row["pass"] > 0, f"incomplete run {name}")
        if name.startswith("confirm"):
            gradle = row["gradle"]
            require(gradle == {"tests": row["tests"] - 4, "passed": row["pass"], "skips": row["skips"] - 4},
                    "unexpected difference between XML and Gradle")
        else:
            require(row["skips"] == 0, f"conditional rerun skipped cases in {name}")
    extra = index(data["additional"], "case")
    known = {r["class"] + "#" + (r["changed_name"] or r["original_xml_case"]) for r in original}
    require(data["original"] == len(known) == 173 and not set(extra).intersection(known)
            and runs["confirm29"]["skips"] == len(known) + len(extra), "conditional cases do not reconcile")
    fixtures = {
        "io.matrix.MatrixIT": "smoke32",
        "io.matrix.NativeSmokeTest": "smoke32",
        "io.matrix.imports": "target21",
        "io.matrix.research": "onnx20",
    }
    for key, row in extra.items():
        owner = key.split("#", 1)[0]
        group = owner if owner in fixtures else owner.rpartition(".")[0]
        require(group in fixtures and row["passedIn"] == fixtures[group], "wrong conditional run")


def check_xml(folder, expected):
    """Verify one retained Gradle run and index individual JUnit outcomes."""
    manifest = hashlib.sha256()
    cases = {}
    total = Counter()
    for path in sorted(folder.rglob("TEST-*.xml")):
        content = path.read_bytes()
        root = ET.fromstring(content)
        require(root.tag == "testsuite", "expected a single Gradle testsuite")
        digest = hashlib.sha256(content).hexdigest()
        manifest.update(f"{digest}  {path.relative_to(folder).as_posix()}\n".encode())
        counts = Counter()
        for case in root.findall("testcase"):
            key = (case.get("classname") or root.attrib["name"]) + "#" + case.attrib["name"]
            marks = [label for tag, label in (("failure", "failures"), ("error", "errors"), ("skipped", "skips"))
                     if case.find(tag) is not None]
            require(len(marks) <= 1, f"contradictory outcome for {key}")
            outcome = marks[0] if marks else "pass"
            cases.setdefault(key, []).append(outcome)
            counts[outcome] += 1
        require(sum(counts.values()) == int(root.attrib["tests"])
                and all(counts[field] == int(root.attrib[xml]) for field, xml in
                        (("skips", "skipped"), ("failures", "failures"), ("errors", "errors"))),
                f"JUnit counters disagree in {path.name}")
        total.update(counts)
        total["files"] += 1
    require(total["files"] and all(total[k] == expected[k] for k in ("files", "pass", "failures", "errors", "skips")),
            "wrong XML totals")
    require(manifest.hexdigest() == expected["xmlManifest"], "JUnit manifest changed")
    return cases


def legacy_case_names(cases):
    # In these two historical runs the JVM included an array identity
    # in 100 display names. Retain the query index and every document ID.
    result = {}
    for key, values in cases.items():
        if key.startswith("io.matrix.rag.RecallAtKPropertyTest#query["):
            key = re.sub(r"queryVector=\[J@[a-f0-9]+,", "queryVector=<array>,", key)
        require(key not in result, "ambiguous legacy query identity")
        result[key] = values
    return result


def check_retained_runs(directory, data, original):
    cases = {}
    for tag, row in data["runs"].items():
        require(Path(tag).name == tag and tag not in {".", ".."}, "unexpected run name")
        exit_status = (directory / "logs" / f"{tag}.rc").read_text(encoding="ascii")
        require(int(exit_status) == row["exit"] == 0, f"unsuccessful process {tag}")
        cases[tag] = check_xml(directory / "xml" / tag, row)
    prior = data["privateRoot"]
    denied = check_xml(directory / "xml/smoke30", prior["run"])
    require(int((directory / "logs/smoke30.rc").read_text(encoding="ascii")) == 1
            and all(denied.get(case) == ["failures"] and cases["smoke32"].get(case) == ["pass"]
                    for case in prior["failed"]), "wrong directory failure")
    repair = data["repair"]
    before = check_xml(directory / "xml/confirm28", repair["before"])
    failure = repair["case"]
    require(int((directory / "logs/confirm28.rc").read_text(encoding="ascii")) == 1
            and before.get(failure) == ["failures"] and cases["confirm29"].get(failure) == ["pass"],
            "wrong concurrency failure")
    before[failure] = ["pass"]
    require(legacy_case_names(before) == legacy_case_names(cases["confirm29"]),
            "other outcomes changed between the full runs")
    for name in ("react29", "reactRepeat29", "reactFault29"):
        row = repair["reruns"][name]
        folder = directory / "development28" / name
        raw = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
        require(hashlib.sha256(raw).hexdigest() == row["xmlSha256"]
                and int((folder / "rc").read_text(encoding="ascii")) == row["exit"],
                "changed concurrency control")
        selected = ET.fromstring(raw).findall("testcase")
        require(len(selected) == row["tests"] and all(test.find("error") is None
                and test.find("skipped") is None for test in selected)
                and sum(test.find("failure") is not None for test in selected) == row["failures"],
                "missing or unsuccessful concurrency case")
    page = data["workbench"]
    source = directory / "development28"
    require(hashlib.sha256((source / "nt-chain30/index.html").read_bytes()).hexdigest() == page["sha256"],
            "changed served page")
    for tag in ("page29", "page30"):
        raw = (source / (tag + ".xml")).read_bytes()
        records = ET.fromstring(raw).findall(".//testcase")
        row = page[tag]
        require(hashlib.sha256(raw).hexdigest() == row["xmlSha256"]
                and int((source / (tag + ".rc")).read_text(encoding="ascii")) == row["exit"]
                and len(records) == row["tests"]
                and all(t.find("skipped") is None and t.find("error") is None for t in records)
                and sum(t.find("failure") is not None for t in records) == row["failures"],
                "workbench control drift")
    skipped = {key for key, values in cases["confirm29"].items() if "skips" in values}
    known = {r["class"] + "#" + (r["changed_name"] or r["original_xml_case"]) for r in original}
    require(skipped == known.union(row["case"] for row in data["additional"]), "unmatched XML skips")
    for row in data["additional"]:
        require(cases[row["passedIn"]].get(row["case"]) == ["pass"], "missing unique XML pass")



def check_matched_probes(directory, data):
    for name, result in data["prior"]["runs"].items():
        folder = directory / "development28" / name
        raw = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
        root = ET.fromstring(raw)
        unflagged = data["prior"]["method"]
        require(hashlib.sha256(raw).hexdigest() == result["xmlSha256"]
                and int((folder / "rc").read_text(encoding="ascii")) == result["exit"]
                and int(root.attrib["failures"]) == result["failures"] and any(
                    case.attrib["classname"] + "#" + case.attrib["name"].split("(")[0] == unflagged
                    and not any(case.find(mark) is not None for mark in ("skipped", "failure", "error"))
                    for case in root.findall("testcase")), "missing original reimport discrepancy")
    for name, counts in data["normal"]["classes"].items():
        location = directory / "xml" / data["normal"]["run"] / "matrix-core"
        suite = ET.parse(location / f"TEST-{name}.xml").getroot()
        require(suite.attrib["name"] == name and all(int(suite.attrib[key]) == count
                for key, count in counts.items()), "probe census changed")
    expected = {row["test"]: row for row in data["perturbed"]["failures"]}
    for name, run in data["matched"].items():
        root = directory / "development28" / name
        xml = (root / "xml/TEST-junit-jupiter.xml").read_bytes()
        require(hashlib.sha256(xml).hexdigest() == run["xmlSha256"]
                and int((root / "rc").read_text(encoding="ascii")) == run["exit"], "changed probe run")
        cases = ET.fromstring(xml).findall("testcase")
        indexed = {case.attrib["classname"] + "#" + case.attrib["name"].split("(")[0]: case for case in cases}
        require(len(cases) == len(indexed) and indexed.keys() == expected.keys(), "mismatched probe methods")
        for method, case in indexed.items():
            require(case.find("skipped") is None and case.find("error") is None, "incomplete probe")
            failure = case.find("failure")
            if name == "baseline31":
                require(failure is None, "unmodified probe failed")
            else:
                row = expected[method]
                location = f'{method.replace("#", ".")}({Path(row["file"]).name}:{row["failureLine"]})'
                require(failure is not None and failure.attrib["type"] == row["failure"]
                        and location in (failure.text or ""), "wrong probe assertion")


def check_service(data, previous, retained=None):
    native = "matrix-core/src/test/java/io/matrix/MatrixIT.java"
    updated = transition(after_practice(data["sourceSha256"], native), "document-transfer", [native])
    updated = transition(updated, "bundles", [native])
    updated = transition(updated, "teaching", [native])
    check_native({**data, "sourceSha256": updated})
    required_sources = {
        "main/java/io/matrix/knowledge/MetricsReport.java", "test/java/io/matrix/MatrixIT.java",
        "test/java/io/matrix/knowledge/MetricsReportTest.java", "main/java/io/matrix/api/HuggingFaceFetcher.java",
        "test/java/io/matrix/api/HuggingFaceFetcherTest.java", "test/java/io/matrix/rag/RecallAtKPropertyTest.java",
    }
    require(set(data["sourceSha256"]) == {"matrix-core/src/" + path for path in required_sources},
            "incomplete service sources")
    require(data["postgresql"] == previous["postgresql"] and data["chain"] == previous["chain"]
            and data["nativeReports"] == previous["nativeReports"], "service regression")
    cache = data["cache"]
    modes = ["default", "disabled", "present", "failed", "incomplete", "approved", "cli", "trainingHelp"]
    for phase, build in (("before", previous), ("after", data)):
        batch = cache[phase]
        require(batch["binary"] == build["binaries"]["quarkus"]
                and [row["mode"] for row in batch["runs"]] == modes
                and all(r["ready"] is True for r in batch["runs"]), "incomplete startup trials")
    old = cache["before"]["runs"]
    require([r["attempts"] for r in old] == [1, 1, 0, 1, 1, 1, 1, 0] and old[0]["exposed"] is True,
            "missing original startup failure")
    new = cache["after"]["runs"]
    require([r["attempts"] for r in new] == [0, 0, 0, 1, 1, 1, 0, 0]
            and [r["cacheExists"] for r in new] == [False, False, True, True, True, True, False, False]
            and all(r["exposed"] is False for r in new)
            and [r["status"] for r in new[3:6]] == ["CLI_EXIT_17", "CACHE_INCOMPLETE", "download completed"],
            "unexpected download, process output or false completion")
    dashboard = data["dashboard"]
    initial, repaired = dashboard["before"], dashboard["after"]
    require(initial["serverErrors"] == 1 and initial["metrics"][0] == 500
            and repaired["serverErrors"] == 0 and repaired["metrics"][0] == repaired["metrics"][-1] == 200
            and 503 in repaired["metrics"], "wrong dashboard status")
    for row in (initial, repaired):
        require(row["savedSameSource"] and row["warningCleared"] and row["blocked"] and row["items"] > 0
                and row["documents"] == [200, 200] and row["assessment"] == row["exercise"] == [503, 200],
                "incomplete browser recovery")
    for name, count, failures in (("metricsRed33", 1, 1), ("metricsJvmRed33", 9, 1), ("metricsJvm33", 9, 0)):
        result = dashboard["focused"][name]
        require(result["tests"] == count and result["failures"] == result["exit"] == failures,
                "missing dashboard regression")
    runs = data["runs"]
    latest = runs["confirm34"]
    prior = previous["runs"]["confirm29"]
    require(set(runs) == {"confirm34", "smoke34", "clitests34-nativeBinaryTest", "clitests34-nativeBuildConfigTest"}
            and all(r["exit"] == r["failures"] == r["errors"] == 0 and r["tests"] == r["pass"] + r["skips"]
                    and r["files"] > 0 for r in runs.values()), "incomplete service run")
    require(latest["pass"] == prior["pass"] + 5 and latest["skips"] == prior["skips"] + 1
            and latest["gradle"] == {"passed": latest["pass"], "skips": latest["skips"] - 4,
                                     "tests": latest["tests"] - 4}, "unexpected core delta")
    for name, passed in (("smoke34", 96), ("clitests34-nativeBinaryTest", 25), ("clitests34-nativeBuildConfigTest", 2)):
        require(runs[name]["pass"] == passed and runs[name]["skips"] == 0, "missing native rerun")
    recall = data["recall"]
    require(recall["count"] == 100 and set(recall["runs"]) == {"first35", "second35"},
            "missing repeat query checks")
    if retained is None:
        return
    for name, path in (("quarkus", "bin/quarkus34"), ("diagnostics", "deliver/cli34/matrix-core")):
        digest = hashlib.sha256()
        with (retained / path).open("rb") as binary:
            for chunk in iter(lambda: binary.read(1024 * 1024), b""):
                digest.update(chunk)
        require(digest.hexdigest() == data["binaries"][name], "native binary changed")
    outcomes = {}
    for name, row in runs.items():
        require(int((retained / "logs" / f"{name}.rc").read_text(encoding="ascii")) == 0,
                "unsuccessful retained process")
        outcomes[name] = check_xml(retained / "xml" / name, row)
    previous_core = check_xml(retained / "xml/confirm29", prior)
    expected = {key for key, values in previous_core.items() if "skips" in values}
    added = dashboard["method"]
    require(outcomes["smoke34"].get(added) == ["pass"]
            and {key for key, values in outcomes["confirm34"].items() if "skips" in values} == expected | {added},
            "unmatched native dashboard case")
    for entry in previous["additional"]:
        if entry["passedIn"] == "smoke32":
            require(outcomes["smoke34"].get(entry["case"]) == ["pass"], "native case missing on rebuild")
    local = retained / "development28"
    names = (local / "recall35.names").read_bytes()
    queries = names.decode("utf-8").splitlines()
    require(hashlib.sha256(names).hexdigest() == recall["namesSha256"]
            and len(set(queries)) == len(queries) == recall["count"]
            and all("[J@" not in name and outcomes["confirm34"].get(
                "io.matrix.rag.RecallAtKPropertyTest#" + name) == ["pass"] for name in queries),
            "unstable recall names")
    for tag, digest in recall["runs"].items():
        report = (local / tag / "xml/TEST-junit-jupiter.xml").read_bytes()
        console = (local / tag / "junit").read_text(encoding="utf-8")
        require(hashlib.sha256(report).hexdigest() == digest and int((local / tag / "rc").read_text()) == 0
                and len(ET.fromstring(report).findall("testcase")) == 104
                and all(ET.fromstring(report).get(k) == "0" for k in ("failures", "errors", "skipped"))
                and all(name in console for name in queries), "changed query labels")
    for name, phase in (("cacheBefore34", "before"), ("cache34", "after")):
        require(json.loads((local / name / "results.json").read_text(encoding="utf-8")) == cache[phase],
                "changed download evidence")
    require(hashlib.sha256((local / "nt-chain34/index.html").read_bytes()).hexdigest()
            == previous["workbench"]["sha256"], "unexpected native page")
    for name, row in (("browser32", initial), ("browser34", repaired)):
        result = json.loads((local / name / "results.json").read_text(encoding="utf-8"))
        ui = result["ui"]
        first, second = result["uploads"]
        require(sum(status == 500 for _, _, status in result["events"]) == row["serverErrors"]
                and first["assessmentWarning"] == "ASSESSMENT_PREPARATION_INCOMPLETE"
                and ui["blocked"] and ui["items"] == row["items"] and first["sourceId"] == second["sourceId"]
                and first["sourceId"] in ui["first"] and second["sourceId"] in ui["second"]
                and not first["assessmentReady"] and second["assessmentReady"]
                and "Practice is paused" in ui["first"] and "paused" not in ui["second"], "browser state changed")
        for label, endpoint in (("documents", "documents"), ("exercise", "next"),
                                ("assessment", "assessment"), ("metrics", "metrics")):
            require([status for _, path, status in result["events"] if path.endswith("/" + endpoint)] == row[label],
                    "browser responses changed")
    startup = json.loads((EVIDENCE / "cdp-native/startup-cache.json").read_text(encoding="utf-8"))
    for tag in ("startupRed34", "startupGreen34", "metricsRed33", "metricsJvmRed33", "metricsJvm33"):
        run = startup[tag] if tag.startswith("startup") else dashboard["focused"][tag]
        xml = (local / tag / "xml/TEST-junit-jupiter.xml").read_bytes()
        cases = ET.fromstring(xml).findall("testcase")
        require(hashlib.sha256(xml).hexdigest() == run["xmlSha256"]
                and int((local / tag / "rc").read_text(encoding="ascii")) == run["exit"]
                and len(cases) == run["tests"] and all(c.find("skipped") is None and c.find("error") is None
                                                       for c in cases)
                and sum(c.find("failure") is not None for c in cases) == run["failures"], "changed focused test")


def check_report_files(folder, rows):
    """Read the original and replay independently of the native probe summary."""
    notice = ("Learned claim root uses source original outside the procedure's source set. "
              "Joint validation also covered other.")
    for row in rows:
        fixture = folder / row["mode"]
        report, = (fixture / "reports").glob("*.md")
        content = report.read_bytes()
        response = json.loads((fixture / (row["view"] + ".json")).read_text(encoding="utf-8"))
        require(response["sha256"] == hashlib.sha256(content).hexdigest()
                and response["artifactName"] == report.name, "report file changed")
        claims = response["evidence"]
        require(response["disposition"] == ("WRITTEN" if row["view"] == "current" else "REPLAYED")
                and response["epistemicDisposition"] == row["disposition"]
                and [claim["claimId"] for claim in claims] == row["claims"],
                "report response changed")
        text = content.decode("utf-8")
        if "explained" in row:
            reason = "A required premise lost its support"
            require((reason in text) == row["explained"]
                    and any(reason in line for line in response["limitations"]) == row["explained"]
                    and ("violet signal" in text) == bool(claims), "withdrawn evidence in report")
        else:
            require(("glacier is retreating" in text) == row["fileClaim"]
                    and text.count("original (original)") == int(row["sourceListed"])
                    and text.count("other (other)") == 1
                    and [item.get("sourceId") for item in claims] == (["other", "original"] if row["fileClaim"] else ["other"])
                    and [item.get("sourceTitle") for item in claims] == row["sourceTitles"]
                    and text.count(notice) == row["fileNotice"]
                    and response["limitations"].count(notice) == row["responseNotice"],
                    "changed joint validation evidence or disclosure")


def check_joint_reports(comparison):
    """Disclose a procedure extension without treating reference reading as an extension."""
    views = {"current": 201, "current-replay": 200}
    modes = ("joint", "unrelated", "corrected", "reference")
    require(set(comparison) == {"before", "intermediate", "after"}, "missing shared validation phase")
    for phase, rows in comparison.items():
        require(len(rows) == 8 and {(r["mode"], r["view"]) for r in rows} ==
                {(m, v) for m in modes for v in views}, "missing report or replay")
        for row in rows:
            shared = row["mode"] in ("joint", "reference")
            notice = row["mode"] == "joint" and phase != "before"
            listed = notice or (row["mode"] == "reference" and phase == "after")
            require(row["status"] == views[row["view"]] and row["digestMatched"] is True
                    and row["disposition"] == "ANSWERED" and row["fileClaim"] is shared
                    and row["claims"] == (["sibling", "root"] if shared else ["sibling"]),
                    "unsupported or missing learned evidence")
            require(row["sourceListed"] is listed and row["sourceTitles"] ==
                    (["other", "original" if listed else None] if shared else ["other"]),
                    "incomplete source attribution")
            require(row["fileNotice"] == row["responseNotice"] == int(notice),
                    "missing or spurious procedure disclosure")


def check_withdrawal(data, previous, retained=None):
    main = "matrix-core/src/main/java/io/matrix/"
    tests = "matrix-core/src/test/java/io/matrix/"
    paths = {main + "knowledge/" + item + ".java" for item in
             ("KnowledgeRetriever", "KnowledgeWorkbench", "SourceRevisionView")}
    paths.update({main + "cognitive/report/LearnedClaims.java", main + "cognitive/report/ReportProcedureMethod.java",
                  main + "cognitive/report/ReportJourneyMethod.java",
                  tests + "knowledge/RevisionDependencyTest.java", tests + "cognitive/report/LearnedClaimScopeTest.java",
                  tests + "knowledge/EpistemicClosureRedReproduction.java"})
    prior, updated = data["priorSha256"], data["sourceSha256"]
    require(set(prior) == set(updated) == paths and all(prior[k] != updated[k] for k in paths),
            "incomplete proof and promotion sources")
    current = after_practice(updated, main + "knowledge/KnowledgeWorkbench.java",
                             tests + "knowledge/RevisionDependencyTest.java")
    check_sources(transition(current, "inference", [main + "knowledge/SourceRevisionView.java"]))
    earlier = json.loads((EVIDENCE / "cdp-native/revision-dependencies.json").read_text(encoding="utf-8"))
    check_sources(after_withdrawal(earlier["sha256"], main + "knowledge/SourceRevisionView.java",
                                   tests + "knowledge/RevisionDependencyTest.java"))

    probes = data["focused"]
    for tag, tests_run, failed in (("correctionRed", 15, 3), ("siblingRed", 1, 1), ("legacyRed", 1, 1),
                                   ("checkedRed", 1, 1), ("noticeRed", 19, 1), ("referenceRed", 24, 1), ("combined39", 24, 0),
                                   ("closure40", 1, 0), ("closureRed40", 1, 1), ("historicalRed40", 1, 1)):
        result = probes[tag]
        require(result["tests"] == tests_run and result["passed"] == tests_run - failed
                and len(set(result["failed"])) == len(result["failed"]) == failed
                and result["exit"] == int(bool(failed)), "incomplete withdrawal probes")
    require(probes["closureRed40"]["failed"] == probes["historicalRed40"]["failed"] ==
            ["theScopeIsRefusedOnceThePremiseHasBeenWithdrawn()"], "wrong closure control")
    for phase in ("before", "after"):
        outcomes = data["withdrawal"][phase]
        expected = {(mode, view) for mode in ("plain", "selection", "checked", "control", "alternative")
                    for view in ("current", "current-replay")}
        require(len(outcomes) == len(expected) and {(r["mode"], r["view"]) for r in outcomes} == expected,
                "incomplete native correction comparison")
        for row in outcomes:
            positive = phase == "before" or row["mode"] in ("control", "alternative")
            require(row["status"] == (201 if row["view"] == "current" else 200) and row["digestMatched"] is True
                    and row["disposition"] == ("ANSWERED" if positive else "ABSTAINED")
                    and row["claims"] == (["target"] if positive else [])
                    and row["explained"] is (not positive), "incorrect proof withdrawal or replay")
    check_joint_reports(data["joint"])
    runs = data["runs"]
    baseline = previous["runs"]["confirm34"]
    latest = runs["confirm40"]
    native = {"smoke37": 96, "smoke38": 96, "smoke39": 96,
              "clitests39-nativeBinaryTest": 25, "clitests39-nativeBuildConfigTest": 2}
    require(set(runs) == {"confirm40", *native}
            and all(r["exit"] == r["failures"] == r["errors"] == 0 and r["tests"] == r["pass"] + r["skips"]
                    and r["files"] > 0 for r in runs.values())
            and all(runs[t]["pass"] == count and runs[t]["skips"] == 0 for t, count in native.items())
            and latest["gradle"] == {"passed": latest["pass"], "skips": latest["skips"] - 4,
                                     "tests": latest["tests"] - 4}
            and latest["pass"] == baseline["pass"] + 9 and latest["skips"] == baseline["skips"],
            "unexpected core or native results after withdrawal")
    require(set(data["binaries"]) == {"quarkus34", "quarkus37", "quarkus38", "quarkus39"}
            and data["binaries"]["quarkus34"] == previous["binaries"]["quarkus"]
            and len(set(data["binaries"].values())) == 4, "wrong native image")
    require(set(data["diagnostics"]) == {"matrix-core", "libmanagement_ext.so"}
            and all(re.fullmatch(r"[0-9a-f]{64}", value) for value in data["diagnostics"].values()),
            "missing diagnostics files")
    initial = data["beforeControlIsolation"]
    require(initial["exit"] == initial["failures"] == 1 and initial["errors"] == 0
            and initial["tests"] == latest["tests"] and initial["skips"] == latest["skips"]
            and initial["pass"] + 1 == latest["pass"], "missing original closure failure")
    require(set(data["imageCoreTrees"]) == {"37", "38", "39"}
            and data["imageCoreTrees"]["39"] != data["coreTree"]
            and re.fullmatch(r"[0-9a-f]{40}", data["productionTree"])
            and len(set(data["imageCoreTrees"].values())) == 3, "unmatched tested source trees")
    if retained is None:
        return

    local = retained / "authority37"
    baseline_hashes = {name: digest for digest, name in
                       (line.split() for line in (local / "combined40.sha256").read_text().splitlines())}
    require(baseline_hashes == updated, "current module and snapshot disagree")
    require((local / "production40.tree").read_text().strip() == data["productionTree"]
            and (local / "full40.core").read_text().strip() == data["coreTree"],
            "changed application or final source snapshot")
    initial_sources = {name: digest for digest, name in
                       (line.split() for line in (local / "combined39.sha256").read_text().splitlines())}
    require(initial_sources == {name: digest for name, digest in updated.items()
                                if name != tests + "knowledge/EpistemicClosureRedReproduction.java"},
            "unexpected source change after the first full run")
    total = (local / "confirm40.tsv").read_text(encoding="utf-8").splitlines()[-1].split()
    counts = latest["gradle"]
    require(total[:5] == ["TOTAL", str(counts["tests"]), str(counts["passed"]), "0", str(counts["skips"])],
            "retained Gradle counts changed")
    require(int((local / "cli39.rc").read_text()) == int((retained / "logs/cli39.rc").read_text()) == 0,
            "failed native diagnostics")
    files = {retained / "bin" / key: value for key, value in data["binaries"].items()}
    files.update({retained / "deliver/cli39" / key: value for key, value in data["diagnostics"].items()})
    for binary, digest in files.items():
        with binary.open("rb") as executable:
            h = hashlib.sha256()
            for chunk in iter(lambda: executable.read(1024 * 1024), b""):
                h.update(chunk)
            require(h.hexdigest() == digest, "changed withdrawal binary")
    for tag, group, phase in (("before", "withdrawal", "before"), ("after", "withdrawal", "after"),
                              ("joint", "withdrawal", "after"), ("previous", "joint", "before"),
                              ("final", "withdrawal", "after"), ("current", "joint", "intermediate"),
                              ("report", "joint", "after")):
        path = local / ("http-native-" + tag) / "checked.json"
        require(json.loads(path.read_text(encoding="utf-8")) == data[group][phase], "changed native evidence")
        check_report_files(path.parent, data[group][phase])
    for version in ("37", "38", "39"):
        require((local / ("native" + version + ".core")).read_text().strip() == data["imageCoreTrees"][version],
                "changed native source snapshot")
        source = retained / "development28"
        require(int((source / ("end-native" + version + ".rc")).read_text()) == 0
                and int((retained / "logs" / ("image" + version + ".rc")).read_text()) == 0,
                "failed native controls")
        for folder, filename, field in (("pg", "results.json", "postgresql"),
                                        ("http-native", "checked.json", "nativeReports")):
            raw = (source / (folder + version) / filename).read_text(encoding="utf-8")
            require(json.loads(raw) == previous[field], "changed database or native replay controls")
    for tag, result in probes.items():
        root = local / tag
        raw = (root / "xml/TEST-junit-jupiter.xml").read_bytes()
        cases = ET.fromstring(raw).findall("testcase")
        require(hashlib.sha256(raw).hexdigest() == result["xmlSha256"]
                and int((root / "rc").read_text()) == result["exit"] and len(cases) == result["tests"]
                and all(c.find("error") is None and c.find("skipped") is None for c in cases)
                and sorted(c.attrib["name"] for c in cases if c.find("failure") is not None) == result["failed"],
                "changed correction controls")
    test = tests + "knowledge/EpistemicClosureRedReproduction.java"
    for tag in ("closure40", "closureRed40"):
        require((local / tag / "sources").read_text().split() == [updated[test], test],
                "changed closure fixture")
    # The second negative run moves one assertion so the first refusal cannot mask the second.
    original = (ROOT / test).read_text(encoding="utf-8")
    moved = "        assertThat(guardedDependency.applicable()).isFalse();\n"
    destination = "        assertThat(guardedDependency.reason())"
    reordered = original.replace(moved, "").replace(destination, moved + destination)
    require(original != reordered and (local / "reordered" / Path(test).name).read_text() == reordered,
            "comparison changed more than assertion order")
    for tag, source, assertion in (("closureRed40", original, moved.strip()),
                                   ("historicalRed40", reordered, "assertThat(dependency.applicable())")):
        failure = ET.parse(local / tag / "xml/TEST-junit-jupiter.xml").find(".//testcase/failure")
        require(failure is not None and "Expecting value to be false but was true" in failure.attrib["message"],
                "wrong negative control outcome")
        line = re.search(r"EpistemicClosureRedReproduction.java:(\d+)", failure.text or "")
        require(line, "missing assertion location")
        statements = source.splitlines()[:int(line[1])]
        start = next((s.strip() for s in reversed(statements) if "assertThat(" in s), "")
        require(start == assertion and statements[-1].strip().endswith(".isFalse();"),
                "wrong negative control assertion")
    results = {}
    for name, counters in runs.items():
        require(int((retained / "logs" / (name + ".rc")).read_text()) == 0, "failed retained run")
        results[name] = check_xml(retained / "xml" / name, counters)
    for name in native:
        old = "smoke34" if name.startswith("smoke") else name.replace("clitests39", "clitests34")
        require(results[name] == check_xml(retained / "xml" / old, previous["runs"][old]),
                "changed native test identities or outcomes")
    older = check_xml(retained / "xml/confirm34", baseline)
    current = results["confirm40"]
    first = check_xml(retained / "xml/confirm39", initial)
    changed = {k for k in current if current[k] != first.get(k)}
    require(int((retained / "logs/confirm39.rc").read_text()) == 1 and first.keys() == current.keys()
            and len(changed) == 1 and all(k.startswith("io.matrix.knowledge.EpistemicClosureRedReproduction#")
                                         and first[k] == ["failures"] and current[k] == ["pass"] for k in changed),
            "wrong closure comparison or failure identity")
    require(all(current.get(key) == marks for key, marks in older.items())
            and len(current.keys() - older.keys()) == 9
            and all(key.startswith(("io.matrix.knowledge.RevisionDependencyTest#",
                                    "io.matrix.cognitive.report.LearnedClaimScopeTest#"))
                    and current[key] == ["pass"] for key in current.keys() - older.keys()),
            "changed baseline or unexpected added tests")


def check_evaluator(data, previous, retained=None):
    """The old comparison is a DEV fixture. Only new rows retain the oracle inputs."""
    require(data["base"] == "23bcc0c54c82b0468c4c8e79e9735eecec07b6b3"
            and data["productionTree"] == previous["productionTree"]
            and data["coreTree"] == "1157fa6fcc86506f172e31141d4154563a5260c2"
            and data["sealed"] is False and data["independent"] is False,
            "wrong evaluator scope or build")
    runner = "matrix-core/src/test/java/io/matrix/crj/runner/Crj01"
    prior = {runner + name + suffix + ".java"
             for name in ("ArmRunner", "PairedReview", "PartitionReview", "EvaluationReview")
             for suffix in ("", "Test")}
    require(set(data["sourceSha256"]) == prior | {runner + "PilotReview.java"}
            and set(data["priorSha256"]) == prior, "incomplete evaluator sources")
    check_sources(data["sourceSha256"])
    require(set(data["originals"]) == {"docs-v2/engineering/CRJ-01-" + key + ".json"
                                       for key in ("EVIDENCE", "DEV-SPLIT")}, "wrong DEV records")
    for name, digest in data["originals"].items():
        require(hashlib.sha256((ROOT / name).read_bytes()).hexdigest() == digest, "DEV data changed")
    require(data["format"] == "served-evidence-v1" and data["rows"] == 36
            and data["substitutions"] == {"trials": 54, "acceptedBefore": 54, "acceptedAfter": 0}
            and data["pilot"] == {"scope": "synthetic", "pins": 12, "consistent": "INPUTS_CONSISTENT_ONLY",
                                  "reuse": "UNREADABLE_OR_INVALID_INPUT", "modified": "MISMATCH_SCORER"},
            "missing evaluator controls")
    expected = {"pairsRed": (1, 1), "partitionRed": (6, 3), "refutationRed": (1, 1)}
    require(set(data["focused"]) == set(expected), "missing evaluator reproduction")
    for tag, (tests, failures) in expected.items():
        probe = data["focused"][tag]
        require(probe["tests"] == tests and len(set(probe["failed"])) == failures
                and probe["passed"] == tests - failures and probe["exit"] == 1, "lost original failure")
        if retained is not None:
            folder = retained / "eval41" / tag
            xml = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
            cases = ET.fromstring(xml).findall("testcase")
            require(hashlib.sha256(xml).hexdigest() == probe["xmlSha256"] and len(cases) == tests
                    and sorted(c.attrib["name"] for c in cases if c.find("failure") is not None) == probe["failed"]
                    and int((folder / "rc").read_text()) == 1, "evaluator reproduction changed")
    run = data["run"]
    require(run["files"] == 28 and run["pass"] == run["tests"] == 93
            and run["errors"] == run["failures"] == run["exit"] == run["skips"] == 0,
            "incomplete paired DEV verification")
    if retained is not None:
        cases = check_xml(retained / "xml/review41", run)
        require(int((retained / "logs/review41.rc").read_text()) == 0, "failed evaluator run")
        for probe in data["focused"].values():
            for failed in probe["failed"]:
                require([results for name, results in cases.items() if name.endswith("#" + failed)] == [["pass"]],
                        "original failure was not rerun")
        cli = retained / "eval41/cli41"
        require((cli / "result").read_text().strip() == "PASS"
                and data["pilot"]["consistent"] == (cli / "clean.out").read_text().strip()
                and data["pilot"]["reuse"] in (cli / "used.err").read_text()
                and data["pilot"]["modified"] in (cli / "changed.err").read_text(), "pilot smoke changed")


def check_isolated_h2(data, retained=None):
    """Reconstruct the public schedule and distinguish a citation hit from the text delivered."""
    test = "matrix-core/src/test/java/io/matrix/knowledge/CRJ01H2IsolatedTransferTest.java"
    split = ROOT / "docs-v2/engineering/CRJ-01-H2-DEV-SPLIT.json"
    require(data["base"] == "5adea13c3e17ce74cd9142941469feed15291617"
            and data["productionTree"] == "fcb36eddb6e4e6b8bf77ff8b475a9f361a915a86"
            and data["coreTree"] == "ed80c1039fb10a049e6be3543ba4296bcc9a42b6"
            and set(data["sourceSha256"]) == {test}
            and data["splitSha256"] == hashlib.sha256(split.read_bytes()).hexdigest()
            and data["sealed"] is False and data["independent"] is False, "wrong isolated DEV scope")
    check_sources(data["sourceSha256"])
    require(data["budget"] == dict(maxWallClockMillis=30000, maxCpuMillis=30000,
                                   maxMemoryBytes=0, maxSearchNodes=0), "different H2 settings")
    arms = "REFERENCE REPLAY_COLD REPLAY_PRIMED NO_ADMISSION FORCED SERVED".split()
    items = [c for c in json.loads(split.read_bytes())["cases"] if c["subset"] in ("NOVEL", "OUT_OF_SUPPORT")]
    expected = [(c, arm) for i, c in enumerate(items) for arm in arms[i % 6:] + arms[:i % 6]]
    columns = ("id arm http method action epistemic premise oracle citations paragraphs "
               "withoutExactCitation wallNanos threadNanos digest").split()
    require(len(data["cells"]) == len(expected) == 42 and data["columns"] == columns,
            "incomplete first-request comparison")
    outputs = {}
    totals = Counter()
    for cell, (item, arm) in zip(data["cells"], expected):
        key, mode, http, method, action, answer, premise, oracle, cites, parts, extra, wall, cpu, digest = cell
        require((key, mode) == (item["id"], arm) and min(wall, cpu) > 0, "missing cell or measurement")
        outside = item["subset"] == "OUT_OF_SUPPORT"
        refused = arm == "REPLAY_COLD" or (outside and arm == "FORCED")
        replay = arm == "REPLAY_PRIMED"
        learned = arm in ("FORCED", "SERVED") and not outside
        require(oracle == (("UNGROUNDED" if refused else "GROUNDED") if item["positive"] else
                           ("DISPOSITION_MISMATCHED" if refused else "DISPOSITION_MATCHED")), "oracle mismatch")
        if refused:
            require((http, action, method, answer, premise, digest) == (422, "REFUSED", "", "", None, "")
                    and cites == parts == extra == 0, "refusal with an effect")
            continue
        route = ("procedure.report.procedure.eaa9083a.52967b05" if learned else
                 "report.journey.replay.v1" if replay else "report.journey.reference.v1")
        status = "" if item["positive"] else item["expectedDisposition"]
        require(method == route and (http, action) == ((200, "REPLAYED") if replay else (201, "WRITTEN"))
                and premise == status and answer == ("ABSTAINED" if status == "REFUTED" else "ANSWERED")
                and cites > 0 and 0 <= extra <= parts and (parts == 0) == (answer == "ABSTAINED")
                and re.fullmatch("[0-9a-f]{64}", digest), "inconsistent H2 response")
        signature = (digest, cites, parts, extra)
        require(outputs.setdefault((key, learned), signature) == signature, "paired H2 reports differ")
        totals.update(files=1, citations=cites)
        if arm == "SERVED":
            totals.update(paragraphs=parts, withoutExactCitation=extra)
    require(totals == dict(files=33, citations=87, paragraphs=83, withoutExactCitation=68),
            "lost H2 answer coverage observation")
    run = data["run"]
    require(run["files"] == 29 and run["pass"] == run["tests"] == 94
            and run["errors"] == run["failures"] == run["exit"] == run["skips"] == 0, "incomplete H2 run")
    if retained is None:
        return
    cases = check_xml(retained / "xml/review49", run)
    require(int((retained / "logs/review49.rc").read_text()) == 0 and
            cases.get("io.matrix.knowledge.CRJ01H2IsolatedTransferTest#aFirstRequestAfterRestartHasNoMeasuredPredecessor()")
            == ["pass"], "missing isolated H2 test")
    directory = retained / "transfer49/review49"
    raw = (directory / "CRJ-01-H2-ISOLATED.json").read_bytes()
    require(hashlib.sha256(raw).hexdigest() == data["draftSha256"], "changed H2 draft")
    draft = json.loads(raw)
    require(all(draft[k] == data[k] for k in ("sealed", "splitSha256", "budget"))
            and len(draft["rows"]) == len(expected), "changed measurement conditions")
    for cell, row in zip(data["cells"], draft["rows"]):
        require(cell == [len(row[k]) if k == "citations" else row[k] for k in columns], "different H2 row")
        path = directory / (row["id"] + "-" + row["arm"] + ".md")
        if row["action"] == "REFUSED":
            require(not path.exists(), "unexpected retained report")
            continue
        content = path.read_bytes()
        require(hashlib.sha256(content).hexdigest() == row["digest"], "changed H2 report")
        if row["epistemic"] == "ANSWERED":
            paragraphs = content.decode().split("## Answer\n\n")[1].split("\n\n## Supported claims")[0].split("\n\n")
            cited = {claim["proposition"] for claim in row["citations"]}
            require(len(paragraphs) == row["paragraphs"]
                    and sum(p not in cited for p in paragraphs) == row["withoutExactCitation"],
                    "unreproducible H2 paragraph count")


def check_h2_locations(data, isolated, retained=None):
    """Read the public coordinates in code points, separately from raw gold bytes."""
    prefix = "matrix-core/src/test/java/io/matrix/crj/evidence/"
    require(data["base"] == "56ab52c9edc1e0d7c685e15809c76cbff73f6306"
            and data["productionTree"] == isolated["productionTree"]
            and data["coreTree"] == "87068d749a7fa7c34ff030a4af36d5896036b32c"
            and data["sealed"] is False and data["independent"] is False and data["workspace"] == "h2-isolated"
            and set(data["sourceSha256"]) == {prefix + name + ".java" for name in
                ("CRJ01H2ClaimLocationsTest", "ClaimLocationReview", "ClaimLocationReviewTest")}
            and data["columns"] == "claim source start end literalStart literalEnd".split(), "wrong location scope")
    check_sources(data["sourceSha256"])
    split = (EVIDENCE.parent / "CRJ-01-H2-DEV-SPLIT.json").read_bytes()
    require(data["splitSha256"] == isolated["splitSha256"] == hashlib.sha256(split).hexdigest(), "H2 split drift")
    pins = {c["corpusFile"]: c["corpusSha256"] for c in json.loads(split)["cases"]}

    def identifier(key):
        # The short workspace IDs from Ids.digest are lookup keys. Pin the file separately.
        value = 0xcbf29ce484222325
        for byte in ("h2-isolated|" + key).encode():
            value = ((value ^ byte) * 0x100000001b3) & 0xffffffff
        return f"{value:x}"

    docs = {}
    for file, digest in pins.items():
        raw = (ROOT / "matrix-core/src/test/resources/crj01-h2" / file).read_bytes()
        require(hashlib.sha256(raw).hexdigest() == digest, "changed public H2 document")
        # These four pinned Markdown files have LF endings and one trailing newline.
        docs["src-" + identifier("document|" + digest)] = (file, digest, raw.decode().strip(), raw)
    require(len(docs) == 4, "ambiguous sources")
    readings = {}
    outside = set()
    for claim, source, start, end, left, right in data["locations"]:
        require(claim not in readings and source in docs, "duplicate claim or unknown source")
        file, digest, text, raw = docs[source]
        require(all(type(n) is int for n in (start, end, left, right))
                and 0 <= start <= left < right <= end <= len(text) + 1, "invalid location")
        phrase = text[left:right]
        require(claim == "clm-" + identifier(digest + "|" + phrase.strip().lower())
                and text.find(phrase) == text.rfind(phrase) == left
                and raw.find(phrase.encode()) == raw.rfind(phrase.encode()) >= 0, "unbound literal")
        if end > len(text):
            outside.add(claim)
        else:
            require(phrase in text[start:end] and phrase != text[start:end], "expected a wider passage")
        location = dict(stored=dict(start=start, end=end, unit="CHARACTERS"),
                        coverage="OUT_OF_BOUNDS" if claim in outside else "CONTAINS",
                        uniqueLiteral=dict(start=left, end=right, unit="CHARACTERS"))
        readings[claim] = dict(file=file, sourceId=source, proposition=phrase, status="SUPPORTED", location=location)
    require(len(readings) == 59 and len(outside) == 22, "changed location counts")
    citations = data["citationsByCell"]
    require(len(citations) == len(isolated["cells"]) == 42, "missing H2 cells")
    cited, served = [], []
    for refs, cell in zip(citations, isolated["cells"]):
        require(len(refs) == cell[8] and all(c in readings for c in refs), "wrong citation binding")
        cited.extend(refs)
        if cell[1] == "SERVED":
            served.extend(refs)
    require((len(cited), len(set(cited)), len(outside.intersection(cited)), sum(c in outside for c in cited),
             len(served), sum(c in outside for c in served)) == (87, 17, 4, 23, 19, 5), "changed H2 coverage")
    rows = json.dumps([data["locations"], citations], separators=(",", ":")).encode()
    require(hashlib.sha256(rows).hexdigest() == "a48d5e2ab6f1af78b3a379da2d2f53367d3594fd9595344dadfc374eebd008f9",
            "changed H2 intervals or citation order")
    run = data["run"]
    require(run["files"] == 31 and run["pass"] == run["tests"] == 106
            and run["errors"] == run["failures"] == run["exit"] == run["skips"] == 0, "incomplete location run")
    if retained is None:
        return
    cases = check_xml(retained / "xml/review51", run)
    require(int((retained / "logs/review51.rc").read_text()) == 0
            and cases.get("io.matrix.crj.evidence.CRJ01H2ClaimLocationsTest#reopensAndChecksEveryPublicClaim(Path)")
            == ["pass"], "missing H2 reimport")
    folder = retained / "coordinates51/review51"
    raw = (folder / "CRJ-01-H2-LOCATIONS.json").read_bytes()
    require(hashlib.sha256(raw).hexdigest() == data["locationsSha256"]
            and json.loads(raw) == dict(claims=readings, documents=pins, workspace="h2-isolated",
                                        sealed=False, splitSha256=data["splitSha256"]), "different reimport")
    file = "CRJ-01-H2-ISOLATED.json"
    new = (folder / file).read_bytes()
    old = (retained / "transfer49/review49" / file).read_bytes()
    require(hashlib.sha256(new).hexdigest() == data["draftSha256"]
            and hashlib.sha256(old).hexdigest() == isolated["draftSha256"], "H2 drafts changed")
    before, after = json.loads(old), json.loads(new)
    for draft in (before, after):
        require(len(draft["rows"]) == 42, "incomplete H2 schedule")
        for refs, row in zip(citations, draft["rows"]):
            row.pop("threadNanos")
            row.pop("wallNanos")
            require(row["citations"] == [dict(claimId=c, **{k: readings[c][k] for k in
                    ("sourceId", "proposition", "status")}) for c in refs], "citation changed")
    require(before == after, "H2 changes beyond timing")
    for row in after["rows"]:
        report = folder / (row["id"] + "-" + row["arm"] + ".md")
        if row["action"] == "REFUSED":
            require(not report.exists(), "unexpected repeat report")
        else:
            require(hashlib.sha256(report.read_bytes()).hexdigest() == row["digest"], "repeat report changed")


def check_launch(data, retained=None):
    """OD-085 separates a selection forecast, a dispatch and the result."""
    require(data["base"] == "1cad8f58cfaeab5a7d16067da9bf4ca7de4f74e5"
            and data["coreTree"] == "1493b2068490bcfb431d520eb2c2165e92808b38"
            and data["productionTree"] == "59d72354171536f5959e7e88bdb427bc8647e2a4",
            "wrong advisory launch build")
    main = "matrix-core/src/main/java/io/matrix/"
    test = "matrix-core/src/test/java/io/matrix/"
    sources = {main + name + ".java" for name in (
        "cognitive/CognitiveSolver", "cognitive/algorithms/AlgorithmDecision",
        "cognitive/algorithms/AlgorithmSelector", "cognitive/report/ReportJourneyPlanner",
        "knowledge/ArtifactReportResource")}
    sources.update(test + name + "Test.java" for name in (
        "cognitive/CognitiveSolver", "cognitive/algorithms/AlgorithmSelector", "knowledge/ArtifactReportResource"))
    require(set(data["sourceSha256"]) == set(data["priorSha256"]) == sources, "incomplete launch sources")
    check_sources(data["sourceSha256"])
    require(data["syntheticLedger"] is True and data["wallTimeOverrunMeasured"] is False
            and data["repetitions"] == 3, "forecast presented as measured consumption")
    method = "graph.shortest-path.bellman-ford"
    answer = "the shortest distance from 0 to 1 is 1.0, along 0 → 1"
    require(data["profiles"] == [[str(cost), "250", "RESOURCE_LIMITED" if cost > 250 else "COMPLETED",
                                  method, "2", str(int(cost > 250)), answer] for cost in (1, 250, 1000)],
            "forecast, dispatch or proof changed")
    failed = ["advisoryLaunchIsLocalToTheCurrentAttemptIncludingReplay()",
              "overBudgetForecastAllowsOneLaunchAndIsSeparateFromTheOutcome()"]
    for tag, count, names in (("budgetRed", 2, failed), ("budgetAll", 40, [])):
        probe = data["focused"][tag]
        require(probe["tests"] == count and probe["passed"] == count - len(names)
                and probe["failed"] == names and probe["exit"] == int(bool(names)), "lost launch control")
        if retained is not None:
            folder = retained / "eval41" / tag
            xml = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
            cases = ET.fromstring(xml).findall("testcase")
            require(hashlib.sha256(xml).hexdigest() == probe["xmlSha256"] and len(cases) == count
                    and sorted(c.attrib["name"] for c in cases if c.find("failure") is not None) == names
                    and int((folder / "rc").read_text()) == probe["exit"], "changed launch controls")
    for tag, files, total in (("review42", 65, 313), ("smoke42", 4, 96)):
        run = data["runs"][tag]
        require(run["files"] == files and run["pass"] == run["tests"] == total
                and run["errors"] == run["failures"] == run["exit"] == run["skips"] == 0,
                "incomplete launch regression")
        if retained is not None:
            cases = check_xml(retained / "xml" / tag, run)
            require(int((retained / "logs" / (tag + ".rc")).read_text()) == 0, "failed launch regression")
            if tag == "review42":
                for name in failed + ["roundingCannotTurnALargeEstimateIntoAnAffordableMethod()",
                                      "budgetEstimateCannotBypassConsentOrHideAFailedWrite()"]:
                    require([v for k, v in cases.items() if k.endswith("#" + name)] == [["pass"]],
                            "missing advisory launch regression")
    if retained is None:
        return
    for i in range(1, 4):
        rows = (retained / "eval41/budget" / f"repeat{i}").read_text(encoding="utf-8").splitlines()
        require([row.split("\t") for row in rows] == data["profiles"], "independent JVM outcomes changed")
    with (retained / "bin/quarkus42").open("rb") as runner:
        digest = hashlib.sha256()
        for chunk in iter(lambda: runner.read(1024 * 1024), b""):
            digest.update(chunk)
        require(digest.hexdigest() == data["image"], "changed native launcher")
    for key, paths, count in (
        ("http", ("http-native42/checked.json", "http-jvm/checked.json"), 9),
        ("postgres", ("pg42/results.json", "pg39/results.json"), 12)
    ):
        for name in paths:
            content = (retained / "development28" / name).read_bytes()
            rows = json.loads(content)
            require(len(rows) == count and hashlib.sha256(content).hexdigest() == data[key],
                    "changed native comparison")
            if key == "postgres":
                require(all(row["passed"] is True and row["status"] == row["expected"] for row in rows),
                        "incorrect PostgreSQL health status")


def check_full_comparison(full, withdrawal, launch, retained):
    require(full["head"] == "acac56fd7f684608782dd1b30360f7248ad57f15"
            and full["baseCheck"] == "23bcc0c54c82b0468c4c8e79e9735eecec07b6b3"
            and full["coreTree"] == launch["coreTree"] and full["productionTree"] == launch["productionTree"],
            "wrong revision for full comparison")
    baseline = withdrawal["runs"]["confirm40"]
    require(full["old"] == {k: v for k, v in baseline.items() if k != "gradle"}
            and full["partial"] == launch["runs"]["review42"], "changed comparison inputs")
    added = index(full["added"], "case")
    run = full["run"]
    require(len(added) == 14 and all(v["result"] == "pass" and v["occurrences"] == 1 for v in added.values())
            and full["changes"] == {"missing": [], "unexpected": []}
            and run["tests"] == 10578 and run["pass"] == 10384 and run["skips"] == 194
            and run["files"] == 1490 and run["failures"] == run["errors"] == run["exit"] == 0,
            "unreconciled full comparison")
    if retained is not None:
        def counts(tag, row):
            require(int((retained / "logs" / (tag + ".rc")).read_text()) == 0, "failed full comparison")
            results = check_xml(retained / "xml" / tag, row)
            return Counter((key, outcome) for key, values in results.items() for outcome in values)

        old = counts("confirm40", baseline)
        delta = counts("review42", full["partial"]) - old
        require(delta == Counter((key, "pass") for key in added)
                and counts("confirm43", run) == old + delta, "changed test identity, result or multiplicity")


def check_assessment_requests(images):
    require(set(images) == {"quarkus42", "quarkus44", "quarkus45"}
            and len({image["image"] for image in images.values()}) == 3, "missing assessment image")
    for name, image in images.items():
        rows = index(image["assessments"], "mode")
        require(set(rows) == {"repeated", "removed", "alternate"}, "missing assessment scenario")
        for mode, row in rows.items():
            eligible = name == "quarkus42" or mode == "alternate"
            saved = 6 if eligible else 0
            status = 200 if name == "quarkus45" else 500
            require(row["listTarget"] == row["writes"] == saved
                    and row["status"] == [status if eligible else 400] * 6
                    and row["listStable"] == 8 and row["stableStatus"] == status
                    and row["finalWrites"] == saved + 1, "incorrect assessment response or persistence")


def check_practice(data, service, withdrawal, launch, retained=None):
    main = "matrix-core/src/main/java/io/matrix/knowledge/"
    test = "matrix-core/src/test/java/io/matrix/"
    sources = {main + name + ".java" for name in
               ("AssessmentDataset", "AssessmentGenerator", "KnowledgeWorkbench", "LearningState")}
    sources.update({test + "knowledge/RevisionDependencyTest.java", test + "MatrixIT.java"})
    before, current = data["priorSha256"], data["sourceSha256"]
    require(data["decision"] == "OD-086" and set(before) == set(current) == sources
            and all(before[k] != current[k] for k in sources), "missing practice transition")
    updated = transition(current, "inference", [test + "knowledge/RevisionDependencyTest.java"])
    updated = transition(updated, "document-transfer", [test + "MatrixIT.java"])
    updated = transition(updated, "bundles", [test + "MatrixIT.java"])
    updated = transition(updated, "teaching", [test + "MatrixIT.java", test + "knowledge/RevisionDependencyTest.java"])
    updated = transition(updated, "retention", [main + "KnowledgeWorkbench.java", main + "LearningState.java"])
    check_native({**data, "sourceSha256": updated})
    require(data["nativeReports"] == service["nativeReports"] and data["postgresql"] == service["postgresql"],
            "native report or PostgreSQL regression")
    check_full_comparison(data["full"], withdrawal, launch, retained)
    images = data["images"]
    check_assessment_requests(images)
    require(images["quarkus42"]["image"] == launch["image"]
            and all(images[name][key] == record[key] for name, record in
                    (("quarkus42", launch), ("quarkus45", data)) for key in ("coreTree", "productionTree")),
            "incorrect assessment image provenance")
    controls = (("practiceRed", 4, 3, 0), ("practiceAll", 92, 5, 2), ("practiceTeachRed", 1, 1, 0),
                ("practiceCorrectionRed", 1, 1, 0), ("practiceNativeRed", 1, 1, 0), ("practiceCorrected", 105, 0, 0))
    failed = set()
    for tag, total, failures, errors in controls:
        row = data["focused"][tag]
        require(row["tests"] == total and row["passed"] == total - failures - errors
                and len(row["failed"]) == failures and len(row["errors"]) == errors
                and row["exit"] == int(failures + errors > 0), "missing practice reproduction")
        if retained is not None:
            folder = retained / "eval41" / tag
            xml = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
            cases = ET.fromstring(xml).findall("testcase")
            require(hashlib.sha256(xml).hexdigest() == row["xmlSha256"] and len(cases) == total
                    and int((folder / "rc").read_text()) == row["exit"]
                    and not any(c.find("skipped") is not None for c in cases)
                    and all(sorted(c.attrib["name"] for c in cases if c.find(mark) is not None) == row[key]
                            for mark, key in (("error", "errors"), ("failure", "failed"))), "changed practice XML")
            # The console launcher stores method names. Gradle indexes @DisplayName.
            for case in cases:
                if case.get("name") in row["failed"] + row["errors"]:
                    display = next(line for line in case.findtext("system-out", "").splitlines()
                                   if line.startswith("display-name: "))
                    failed.add(case.attrib["classname"] + "#" + display.rsplit(" > ", 1)[-1])
    require(set(data["runs"]) == {"review45", "smoke45"}, "missing practice run")
    for row in data["runs"].values():
        require(row["exit"] == row["failures"] == row["errors"] == 0
                and row["pass"] + row["skips"] == row["tests"], "practice regression")
    review = data["runs"]["review45"]
    require(review["files"] == 291 and review["tests"] == 1853 and review["skips"] == 15,
            "incomplete practice regression")
    smoke = data["runs"]["smoke45"]
    require(smoke["tests"] == smoke["pass"] == 97 and smoke["files"] == 4, "incomplete native practice tests")
    if retained is None:
        return
    passed = set()
    for tag in ("smoke45", "review45"):
        cases = check_xml(retained / "xml" / tag, data["runs"][tag])
        require(int((retained / "logs" / (tag + ".rc")).read_text()) == 0, "failed practice run")
        passed.update(k for k, values in cases.items() if values == ["pass"])
    require(failed <= passed, "missing corrected practice control")
    # Compare classes and method multiplicities, including the skipped methods.
    old = check_xml(retained / "xml/confirm43", data["full"]["run"])
    prior = Counter((name, label) for name, labels in old.items()
                    if name.startswith(("io.matrix.knowledge.", "io.matrix.cognitive.")) for label in labels)
    latest = check_xml(retained / "xml/review45", review)
    current_cases = Counter((name, label) for name, labels in latest.items() for label in labels)
    additions = current_cases - prior
    require(not (prior - current_cases) and sum(additions.values()) == 8
            and all(label == "pass" and name.startswith("io.matrix.knowledge.RevisionDependencyTest#")
                    for name, label in additions), "missing, changed or unexpected practice control")
    for name in ("quarkus42", "quarkus44", "quarkus45"):
        version = name[7:]
        reports = retained / "development28" / ("http-native" + version) / "checked.json"
        postgres = retained / "development28" / ("pg" + version) / "results.json"
        require(json.loads(reports.read_text()) == data["nativeReports"]
                and json.loads(postgres.read_text()) == data["postgresql"], "changed native practice controls")
    for name, entry in images.items():
        path = retained / "eval41" / "practice" / ("http-native" + name[7:]) / "checked.json"
        with (retained / "bin" / name).open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        require(digest == entry["image"] and json.loads(path.read_text()) == entry["assessments"],
                "changed assessment binary or HTTP outcomes")


def check_inference_http(data):
    """The same direct IDs must be refused without writes on both incomplete paths."""
    for version in ("quarkus45", "quarkus47"):
        by_mode = index(data[version]["observed"], "mode")
        require(set(by_mode) == {"missing", "dependent", "alternate"}, "missing proof path")
        for mode, row in by_mode.items():
            answered = version == "quarkus45" or mode == "alternate"
            expected = 6 if answered else 0
            require(row["listTarget"] == row["writes"] == expected
                    and row["status"] == [200 if answered else 400] * 6
                    and row["listStable"] == 8 and row["stableStatus"] == 200
                    and row["finalWrites"] == expected + 1, "incorrect exercise hold or write")
            reports = index(row["reports"], "view")
            require(set(reports) == {"current", "historical", "current-replay"}, "incomplete report views")
            for view, report in reports.items():
                require(report["mode"] == mode and report["digestMatched"] is True
                        and report["status"] == (200 if view == "current-replay" else 201)
                        and report["disposition"] == ("ANSWERED" if answered else "ABSTAINED")
                        and report["claims"] == (["target"] if answered else [])
                        and report["explained"] is (not answered), "unexpected answer without a rule")


def check_inference(data, practice, launch, retained=None):
    test = "matrix-core/src/test/java/io/matrix/knowledge/RevisionDependencyTest.java"
    source = "matrix-core/src/main/java/io/matrix/knowledge/SourceRevisionView.java"
    require(data["decision"] == "OD-087" and data["base"] == "54d0c2851ccc1838a6e3fe5f8cec3a99baad59cb"
            and set(data["priorSha256"]) == set(data["sourceSha256"]) == {source, test}
            and data["priorSha256"][test] == practice["sourceSha256"][test], "missing rule history")
    check_sources(transition(data["sourceSha256"], "teaching", [test]))
    failed = set()
    for tag, total, count in (("red", 30, 3), ("revalidationRed", 31, 1), ("checked", 135, 0)):
        row = data["focused"][tag]
        require(row["tests"] == total and row["passed"] == total - count and not row["errors"]
                and len(row["failed"]) == count and row["exit"] == int(count > 0), "wrong rule control")
        failed.update("io.matrix.knowledge.RevisionDependencyTest#" + name for name in row["failed"])
        if retained is not None:
            path = retained / "eval41/rule47" / tag
            xml = (path / "xml/TEST-junit-jupiter.xml").read_bytes()
            cases = ET.fromstring(xml).findall("testcase")
            require(hashlib.sha256(xml).hexdigest() == row["xmlSha256"] and len(cases) == total
                    and int((path / "rc").read_text()) == row["exit"]
                    and not any(c.find("skipped") is not None or c.find("error") is not None for c in cases)
                    and sorted(c.attrib["name"] for c in cases if c.find("failure") is not None) == row["failed"],
                    "changed rule reproduction")
    check_inference_http(data)
    require(data["quarkus45"]["image"] == practice["images"]["quarkus45"]["image"]
            and data["quarkus47"]["image"] != data["quarkus45"]["image"]
            and data["postgres"] == launch["postgres"] and data["http"] == launch["http"],
            "incorrect native build or changed integration controls")
    require(len(failed) == 4 and failed == set(index(data["added"], "case")),
            "missing negative rule controls")
    conditional = "io.matrix.MatrixIT#nativeAssessmentReturnsTheRecordedOutcomeAndLearningState()"
    runs = (("smoke47", data["smoke47"]), ("confirm46", data["baseline"]), ("confirm48", data["full"]))
    previous = practice["full"]["run"]
    for tag, run in runs:
        require(run["exit"] == run["errors"] == run["failures"] == 0, "failed rule regression")
        if tag == "smoke47":
            require(run["files"] == 4 and run["tests"] == run["pass"] == 97 and run["skips"] == 0,
                    "incomplete native rule run")
        else:
            additions = data["baselineAdded"] if tag == "confirm46" else data["added"]
            count = 8 if tag == "confirm46" else 4
            skipped = int(tag == "confirm46")
            by_case = index(additions, "case")
            if skipped:
                require(by_case.pop(conditional, None) == {"case": conditional, "count": 1, "grade": "skips"},
                        "missing native condition in full suite")
            require(len(by_case) == count and all(
                r["count"] == 1 and r["grade"] == "pass"
                and r["case"].startswith("io.matrix.knowledge.RevisionDependencyTest#") for r in by_case.values())
                and run["files"] == previous["files"] and run["tests"] == previous["tests"] + count + skipped
                and run["pass"] == previous["pass"] + count and run["skips"] == previous["skips"] + skipped,
                "changed outcome in full rule comparison")
            previous = run
    if retained is None:
        return
    def results(tag, record):
        require(int((retained / "logs" / (tag + ".rc")).read_text()) == 0, "failed rule suite")
        cases = check_xml(retained / "xml" / tag, record)
        return Counter((key, grade) for key, values in cases.items() for grade in values)

    for smoke in (runs[0], ("smoke45", practice["runs"]["smoke45"])):
        require(results(*smoke)[conditional, "pass"] == 1, "missing separate native assessment pass")
    expected = results("confirm43", practice["full"]["run"])
    for (tag, record), extra in zip(runs[1:], (data["baselineAdded"], data["added"])):
        expected.update((row["case"], row["grade"]) for row in extra)
        require(results(tag, record) == expected, "changed full test name, multiplicity or verdict")
    for version in ("45", "47"):
        tag = "quarkus" + version
        path = retained / "eval41/rule47" / ("http-native" + version) / "checked.json"
        with (retained / "bin" / tag).open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        require(data[tag]["image"] == digest and data[tag]["observed"] == json.loads(path.read_text()),
                "changed native rule evidence")
    for key, path in (("http", "http-native47/checked.json"), ("postgres", "pg47/results.json")):
        require(hashlib.sha256((retained / "development28" / path).read_bytes()).hexdigest() == data[key],
                "changed rule integration controls")


def check_document_transfer(data, previous, retained=None):
    """Compare the graph, native receipt and replay. A committed write alone is insufficient."""
    main = "matrix-core/src/main/java/io/matrix/knowledge/"
    test = "matrix-core/src/test/java/io/matrix/"
    paths = {main + name + ".java" for name in (
        "Ids", "KnowledgeTransfer", "RepresentationComposer", "acquisition/DocumentImporter",
        "acquisition/ClaimValidator")}
    paths.add(test + "MatrixIT.java")
    require(data["base"] == "be8a6afb35b7ebe9a38dc69bd8eaf665b7db450e"
            and data["coreTree"] == "8fe9509848986fb83b56440da563ca574bb390ca"
            and data["productionTree"] == "c66bd550d197610b4abab51a5579134cec0171e8"
            and data["firstBuild"] == "0323ac525c0c187848727e561dea84e0af1fb751"
            and set(data["priorSha256"]) == paths
            and set(data["sourceSha256"]) == paths | {test + "knowledge/DocumentTransferTest.java"},
            "wrong document transfer sources")
    updated = transition(data["sourceSha256"], "definition-transfer", [main + "KnowledgeTransfer.java"])
    updated = transition(updated, "bundles", [test + "MatrixIT.java"])
    check_sources(transition(updated, "teaching", [test + "MatrixIT.java"]))
    prefix, marker, _ = (ROOT / (test + "MatrixIT.java")).read_bytes().partition(b"\n    @Test\n    @Order(15)\n")
    require(marker and hashlib.sha256(prefix + b"}\n").hexdigest() == data["priorSha256"][test + "MatrixIT.java"],
            "native transfer replaced an earlier test")
    for name, scope, expected in (("previous", "delivery53", (9, 2, 6, 1, 0, 1)),
                                  ("after", "delivery53", (9, 9, 0, 0, 0, 0)),
                                  ("nativeRed", "transfer52", (1, 0, 1, 0, 0, 1))):
        row = data["focused"][name]
        require(tuple(row[k] for k in ("tests", "pass", "failures", "errors", "skips", "exit")) == expected,
                "missing transfer comparison")
        if retained is not None:
            root = retained / scope / name
            raw = (root / "xml/TEST-junit-jupiter.xml").read_bytes()
            require(hashlib.sha256(raw).hexdigest() == row["sha256"]
                    and int((root / "rc").read_text()) == row["exit"], "different direct transfer run")
    runs = data["runs"]
    expected = {"confirm52": (1494, 10616, 195), "confirm53": (1494, 10617, 196),
                "smoke52": (4, 97, 0), "smoke53": (4, 98, 0)}
    require(set(runs) == set(expected), "missing transfer run")
    for key, (files, tests, skips) in expected.items():
        r = runs[key]
        require((r["files"], r["tests"], r["skips"], r["pass"]) == (files, tests, skips, tests - skips)
                and r["exit"] == r["errors"] == r["failures"] == 0, "different transfer totals")
    additions = Counter()
    for case, grade, count in data["added"]:
        require(grade == "pass" and count in (1, 2) and (case, grade) not in additions,
                "invalid extra transfer case")
        additions[case, grade] = count
    require(additions.total() == 25 and sum(n for (case, _), n in additions.items()
            if case.startswith("io.matrix.knowledge.DocumentTransferTest#")) == 9, "different transfer cases")
    if retained is not None:
        def cases(tag, record):
            require(int((retained / "logs" / (tag + ".rc")).read_text()) == 0, "different transfer exit")
            index = check_xml(retained / "xml" / tag, record)
            return Counter((case, grade) for case, grades in index.items() for grade in grades)

        baseline = cases("confirm48", previous["full"]) + additions
        native = cases("smoke47", previous["smoke47"])
        require(cases("confirm52", runs["confirm52"]) == baseline and cases("smoke52", runs["smoke52"]) == native,
                "lost a prior core or smoke outcome")
        check = "io.matrix.MatrixIT#transferReturnsAReceiptAndTheReceiverCanRefuteThePremise()"
        baseline[check, "skips"] += 1
        native[check, "pass"] += 1
        require(cases("confirm53", runs["confirm53"]) == baseline and cases("smoke53", runs["smoke53"]) == native,
                "native transfer not exercised separately")
    bundle = data["bundle"]
    require([bundle["result"][k] for k in ("tests", "pass", "skips", "errors", "failures", "exit")] ==
            [2, 2, 0, 0, 0, 0], "incomplete two-hop document check")
    if retained is not None:
        probe = retained / "delivery53"
        trace = (probe / "bundle/junit").read_bytes()
        require(hashlib.sha256(trace).hexdigest() == bundle["trace"]
                and hashlib.sha256((probe / "BundleProbe.java").read_bytes()).hexdigest() == bundle["probe"]
                and hashlib.sha256((probe / "bundle/xml/TEST-junit-jupiter.xml").read_bytes()).hexdigest()
                == bundle["result"]["sha256"], "different document probe")
        require([line for line in trace.decode().splitlines() if line.startswith("BUNDLE ")] == [
            f"BUNDLE phase={phase} space={space} rows=[4, 57, 59, 59, 58] found=59 definitions={count} selections=4"
            for phase, space, count in (("source", "sender", 3), ("transfer", "receiver", 0),
                                        ("second", "next", 0), ("reimport", "next", 3),
                                        ("comparison", "sender", 3))] * 2, "changed two-hop observations")
    check_transfer_receipts(data, previous, retained)


def check_transfer_receipts(data, previous, retained=None):
    images = data["images"]
    require(set(images) == {"47", "52", "53"} and images["47"]["binary"] == previous["quarkus47"]["image"]
            and len({r["binary"] for r in images.values()}) == 3
            and all(data[k] == previous[k] for k in ("http", "postgres")), "wrong transfer builds")
    initial = [["sender/documents", 200], ["sender/export", 200], ["sender/reports", 201]]
    transfer = "sender/transfer?to=receiver"
    success = [[transfer, 200], ["receiver/export", 200], ["receiver/reports", 201],
               ["receiver/export", 200], ["receiver/reports", 200], [transfer, 400],
               ["receiver/export", 200], ["receiver/documents", 200], ["receiver/export", 200],
               ["sender/export", 200]]
    for key, name in (("47", "prior52"), ("52", "beforeMeta52"), ("53", "native53")):
        row = images[key]
        require(row["calls"] == initial + (success if key == "53" else [[transfer, 500]])
                and row["rows"] == {w: [1, 18, 18, 18, 18] for w in ("sender", "receiver")}
                and row["sourceIds"] == {"sender": "src-c34af0d4", "receiver":
                    "s-human-assertion-3d5541f8" if key == "47" else "src-512f9fa0"}, "lost transfer observation")
        if retained is not None:
            folder = retained / "transfer52" / name
            raw = (folder / "data.json").read_bytes()
            trace = json.loads(raw)
            require(hashlib.sha256((folder / "bench.sqlite").read_bytes()).hexdigest() == row["database"],
                    "wrong retained transfer store")
            require(hashlib.sha256(raw).hexdigest() == row["sha256"]
                    and trace["binary"] == row["binary"] and trace["reports"] == row["reports"]
                    and [call[1:3] for call in trace["calls"]] == row["calls"], "changed transfer trace")
            with (retained / "bin" / ("quarkus" + key)).open("rb") as stream:
                require(hashlib.file_digest(stream, "sha256").hexdigest() == row["binary"], "different runner")
            for i, call in enumerate(trace["calls"]):
                require(hashlib.sha256((folder / f"{i:02}.json").read_bytes()).hexdigest() == call[3],
                        "transfer response changed")
            if key != "47":
                for field, path in (("http", f"http-native{key}/checked.json"), ("postgres", f"pg{key}/results.json")):
                    require(hashlib.sha256((retained / "development28" / path).read_bytes()).hexdigest()
                            == data[field], "different native integration outcome")
    final = images["53"]
    require(final["stable"] is True and [r[:3] for r in final["reports"]] ==
            [["sender", "WRITTEN", 1], ["receiver", "WRITTEN", 1], ["receiver", "REPLAYED", 1]]
            and final["reports"][1][3] == final["reports"][2][3] != final["reports"][0][3]
            and images["47"]["reports"] == images["52"]["reports"] == final["reports"][:1],
            "missing receiver evidence or wrong replay")
    proofs = index(data["proofs"], "mode")
    require(data["proofRuns"] == 2 and set(proofs) == {"missing", "dependent", "alternate"},
            "missing transferred proof control")
    for mode, row in proofs.items():
        count = 6 if mode == "alternate" else 0
        require(row["before"] == 0 and row["original"] == 1 and row["oldIdsRejected"] == 6 and row["other"] == 8
                and row["questions"] == count and row["writes"] == count + 1 and row["http"] == count + 20
                and [r[:2] for r in row["requests"]] == [[view, "ANSWERED" if count else "ABSTAINED"]
                                                        for view in ("current", "named")]
                and row["requests"][0][2] == row["requests"][1][2], "changed transfer proof or learner history")
    if retained is not None:
        check_retained_transfers(retained, data)


def check_retained_transfers(retained, data):
    folder = retained / "transfer52/native53"
    receipt = json.loads((folder / "03.json").read_bytes())
    require([receipt[k] for k in ("fromWorkspace", "toWorkspace", "sources", "claims", "evidenceLinks")]
            == ["sender", "receiver", 1, 18, 18], "invalid transfer receipt")

    def keys(i):
        export = json.loads((folder / f"{i:02}.json").read_bytes())
        return {k: sorted(v["id"] for v in export[k])
                for k in ("sources", "claims", "evidence", "concepts", "representations")}

    sender, copied = keys(1), keys(4)
    require(all(set(sender[k]).isdisjoint(copied[k]) for k in copied) and sender == keys(12)
            and copied == keys(6) == keys(9) == keys(11), "changed transferred keys")
    for i, row in zip((2, 5, 7), data["images"]["53"]["reports"]):
        body = json.loads((folder / f"{i:02}.json").read_bytes())
        ids = sender if i == 2 else copied
        observation, = body["premise"]["refutingObservations"]
        export = json.loads((folder / f"{i - 1:02}.json").read_bytes())
        source, = export["sources"]
        link = index(export["evidence"], "id")[observation["evidenceId"]]
        require(link["sourceId"] == source["id"] == observation["sourceId"]
                and link["claimId"] == observation["observationClaimId"]
                and link["excerpt"] == observation["excerpt"] and link["excerpt"] in source["excerpt"]
                and source["contentHash"] == observation["sourceSha256"], "broken quotation link")
        report = folder / "reports" / body["artifactName"]
        require(report.resolve().parent == (folder / "reports").resolve()
                and hashlib.sha256(report.read_bytes()).hexdigest() == body["sha256"] == row[3]
                and body["premise"]["status"] == "REFUTED" and observation["sourceId"] in ids["sources"]
                and observation["observationClaimId"] in ids["claims"] and observation["evidenceId"] in ids["evidence"],
                "unbound native refutation")
    for run in ("proofs1", "proofs2"):
        base = retained / "delivery53" / run
        require(json.loads((base / "checked.json").read_bytes()) == data["proofs"], "transferred proof drift")
        for row in data["proofs"]:
            root = base / row["mode"]
            calls = json.loads((root / "data.json").read_bytes())["calls"]
            require(len(calls) == row["http"] and [r[2] for r in calls] ==
                    [200] * 8 + [201] * 2 + [400] * 6 + [200] * (4 + row["questions"]),
                    "wrong transferred submission sequence")
            replies = []
            for i, call in enumerate(calls):
                raw = (root / f"{i:02}.json").read_bytes()
                require(hashlib.sha256(raw).hexdigest() == call[3], "changed transferred proof response")
                replies.append(json.loads(raw))
            check_transferred_outcomes(root, row, replies)


def check_transferred_outcomes(root, row, replies):
    require(replies[3]["toWorkspace"] == "receiver" and replies[3]["claims"] == 4
            and replies[4]["items"] == replies[5] == replies[16] == []
            and replies[2] == replies[6] == replies[-1] == [replies[1]["outcome"]], "learner history crossed workspaces")
    items = index(replies[7]["items"], "id")
    target = {key for key, item in items.items() if item["conceptId"] == "c-target-6046b5cd"}
    other = {key for key, item in items.items() if item["conceptId"] == "c-stable-b98a038f"}
    written = [response["outcome"] for response in replies[17:-2]]
    keys = {answer["itemId"] for answer in written}
    require(len(other) == row["other"] and len(target) == row["questions"]
            and sum(items[k]["heldOut"] for k in target) * 2 == len(target)
            and len(keys) == row["writes"] and target <= keys and len(keys & other) == 1
            and all(answer["correct"] for answer in written)
            and index(written, "itemId") == index(replies[-2], "itemId"), "wrong receiver practice")
    for body, (_, disposition, digest) in zip(replies[8:10], row["requests"]):
        path = root / "reports" / body["artifactName"]
        require(path.resolve().parent == (root / "reports").resolve(), "wrong transferred report path")
        raw = path.read_bytes()
        require(body["epistemicDisposition"] == disposition
                and hashlib.sha256(raw).hexdigest() == digest == body["sha256"]
                and bool(body["evidence"]) == (b"violet signal" in raw) == bool(target),
                "wrong transferred answer")


def check_definition_transfer(data, previous, retained=None):
    main = "matrix-core/src/main/java/io/matrix/knowledge/"
    paths = {main + "KnowledgeStore.java", main + "KnowledgeTransfer.java"}
    test = "matrix-core/src/test/java/io/matrix/knowledge/DefinitionTransferTest.java"
    require(data["decision"] == "OD-088" and data["base"] == "17c79d3275c606eee9281dd8d7c4f2b55ddf606b"
            and data["coreTree"] == "e49bfaa12babf2381cb81526a577a427bc240b24"
            and data["productionTree"] == "109f098f5d187bb29e095211cf22a90bcab7ca6a"
            and set(data["priorSha256"]) == paths and set(data["sourceSha256"]) == paths | {test}
            and all(data["priorSha256"][k] != data["sourceSha256"][k] for k in paths),
            "wrong definition transfer sources")
    check_sources(transition(data["sourceSha256"], "retention", [main + "KnowledgeStore.java"]))
    for stage, expected in (("previous", (10, 0, 9, 1, 0, 1)), ("after", (10, 10, 0, 0, 0, 0))):
        row = data["focused"][stage]
        require(tuple(row[k] for k in ("tests", "pass", "failures", "errors", "skips", "exit")) == expected,
                "missing definition regression")
        if retained is not None:
            folder = retained / "definitions54" / stage
            raw = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
            require(hashlib.sha256(raw).hexdigest() == row["sha256"]
                    and int((folder / "rc").read_text()) == row["exit"], "changed definition regression")
    require(all(data[k] == previous[k] for k in ("postgres", "http"))
            and data["runner"] != previous["images"]["53"]["binary"], "changed definition integration")
    check_definition_receipts(data, previous, retained)
    for tag, before, extra in (("smoke54", "smoke53", 0), ("confirm54", "confirm53", 10)):
        old, new = previous["runs"][before], data[tag]
        require(new["tests"] == old["tests"] + extra and new["pass"] == old["pass"] + extra
                and new["files"] == old["files"] + int(extra > 0) and new["skips"] == old["skips"]
                and new["exit"] == new["errors"] == new["failures"] == 0, "wrong definition run totals")
        if retained is not None:
            def results(name, manifest):
                require(int((retained / "logs" / (name + ".rc")).read_text()) == 0, "nonzero definition run exit")
                cases = check_xml(retained / "xml" / name, manifest)
                return Counter((key, mark) for key, marks in cases.items() for mark in marks)

            baseline, actual = results(before, old), results(tag, new)
            addition = actual - baseline
            require(not (baseline - actual) and addition.total() == extra
                    and all(k.startswith("io.matrix.knowledge.DefinitionTransferTest#") and grade == "pass"
                            for k, grade in addition), "lost a prior core or native case")


def check_bundles(data, previous, retained=None):
    """Check native package import independently of teaching and scoring."""
    pack = "matrix-core/src/main/java/io/matrix/knowledge/KnowledgePack.java"
    suite = "matrix-core/src/test/java/io/matrix/MatrixIT.java"
    before, after = data["priorSha256"], data["sourceSha256"]
    require(data["base"] == "eca9fb0648624eb1a2add3e58d9e51d83da41cff"
            and data["coreTree"] == "89d074ca2979163137e4a10e53f0ca422688903a"
            and data["productionTree"] == "8985c6c3f6f93966877b2e60f288861eec7cf9bc"
            and set(before) == set(after) == {pack, suite}, "wrong bundled workspace sources")
    check_sources(transition(after, "teaching", [suite]))
    prefix, marker, _ = (ROOT / suite).read_bytes().partition(b"\n    @Test\n    @Order(16)\n")
    annotation = b"@io.quarkus.runtime.annotations.RegisterForReflection\n"
    source = (ROOT / pack).read_bytes()
    require(marker and hashlib.sha256(prefix + b"}\n").hexdigest() == before[suite]
            and source.count(annotation) == 1
            and hashlib.sha256(source.replace(annotation, b"")).hexdigest() == before[pack],
            "bundle fix changed more than native registration or replaced an earlier test")
    old, new = data["former"], data["current"]
    require(old["binary"] == previous["runner"] != new["binary"]
            and all(data[k] == previous[k] for k in ("postgres", "http")), "changed bundle integration")
    require(old["status"] == [500, 200] * 4 and not old["counts"]
            and new["status"] == [200] * 16 + ([409] + [200] * 7) * 2, "wrong load or replacement response")
    counts = {
        "photosynthesis": dict(concepts=8, sources=4, claims=17, evidence=18, representations=13,
                               revisions=1, derivations=0, assessment=22),
        "logic": dict(concepts=11, sources=2, claims=28, evidence=28, representations=8,
                      revisions=0, derivations=3, assessment=14),
    }
    require(new["counts"] == counts, "incomplete bundled workspace")
    for tag, failed in (("red", 1), ("green", 0)):
        result = data["focused"][tag]
        require(tuple(result[k] for k in ("tests", "pass", "failures", "errors", "skips", "exit"))
                == (1, 1 - failed, failed, 0, 0, failed), "missing native bundle regression")
        if retained is not None:
            folder = retained / "eligibility55/pack" / tag
            raw = (folder / "xml/TEST-junit-jupiter.xml").read_bytes()
            require(hashlib.sha256(raw).hexdigest() == result["sha256"]
                    and int((folder / "rc").read_text()) == failed
                    and (folder / "sources").read_text().split()[0] == after[suite], "wrong bundle test")
    case = "io.matrix.MatrixIT#nativeBundledWorkspacesLoadOnceAndRetainTheirContents()"
    for task, outcome in (("smoke", "pass"), ("confirm", "skips")):
        prior, latest = previous[task + "54"], data[task + "55"]
        require(latest["tests"] == prior["tests"] + 1 and latest["files"] == prior["files"]
                and all(latest[k] == prior[k] + int(k == outcome) for k in ("pass", "skips"))
                and latest["exit"] == latest["errors"] == latest["failures"] == 0, "wrong bundle run totals")
        if retained is not None:
            expected = check_xml(retained / "xml" / (task + "54"), prior)
            actual = check_xml(retained / "xml" / (task + "55"), latest)
            require(case not in expected and actual == {**expected, case: [outcome]}
                    and int((retained / "logs" / (task + "55.rc")).read_text()) == 0,
                    "changed core or native bundle cases")
    if retained is None:
        return
    for name, row, version in (("former", old, "54"), ("current", new, "55")):
        with (retained / "bin" / ("quarkus" + version)).open("rb") as runner:
            require(hashlib.file_digest(runner, "sha256").hexdigest() == row["binary"], "changed bundle image")
        check_bundle_responses(retained / "eligibility55" / name, row, counts)
    for key, path in (("http", "http-native55/checked.json"), ("postgres", "pg55/results.json")):
        require(hashlib.sha256((retained / "development28" / path).read_bytes()).hexdigest() == data[key],
                "changed bundle controls")


def check_bundle_responses(folder, row, counts):
    raw = (folder / "data.json").read_bytes()
    trace = json.loads(raw)
    require(hashlib.sha256(raw).hexdigest() == row["trace"] and trace["binary"] == row["binary"]
            and trace["counts"] == row["counts"] and [r[2] for r in trace["calls"]] == row["status"],
            "wrong bundle trace")
    routes = ["claims"] if not row["counts"] else [
        "concepts", "sources", "claims", "evidence", "representations", "revisions", "assessment"]
    requests = [name + "/" + route for name in counts for route in ["load", *routes]]
    require([r[1] for r in trace["calls"]] == requests * 2, "missing bundle read or restart")
    saved = {}
    for i, (filename, endpoint, status, digest) in enumerate(trace["calls"]):
        raw = (folder / f"{i:02}.json").read_bytes()
        require(filename == f"{i:02}.json" and hashlib.sha256(raw).hexdigest() == digest, "changed bundle reply")
        body = json.loads(raw)
        name, route = endpoint.split("/")
        if route == "load":
            if status == 200:
                require(body["workspace"] == name and body["replaced"] is False and body["snapshotId"] is None
                        and all(body[k] == v for k, v in counts[name].items() if k != "assessment"),
                        "wrong bundle receipt")
            elif status == 409:
                require(body["refused"] is True, "missing replacement refusal")
        elif not row["counts"]:
            require(body == [], "failed load left claims")
        elif i < len(requests):
            values = body["items"] if route == "assessment" else body
            require(len(values) == counts[name][route], "missing bundle contents")
            saved[endpoint] = body
        else:
            require(body == saved[endpoint], "replacement refusal changed workspace data")


def check_teaching(data, previous, retained=None):
    """Keep exercise eligibility, measured gain and successful serialization distinct."""
    prod = "matrix-core/src/main/java/io/matrix/knowledge/"
    test = "matrix-core/src/test/java/io/matrix/"
    ui = "matrix-core/src/main/resources/META-INF/resources/workbench/index.html"
    spec = "scripts/tests/workbench-assessment.test.mjs"
    sources = {prod + name + ".java" for name in (
        "Answer", "AskedQuestion", "Calibration", "CapabilityState", "ClaimAssessment",
        "TeachBackEvaluator", "TeachBackExperiment", "TeachingComposer", "TeachingPlan", "TeachingStep")}
    suite = test + "MatrixIT.java"
    sources.update({suite, test + "knowledge/RevisionDependencyTest.java", test + "knowledge/TeachBackGateTest.java",
                    ui, spec})
    old, new = data["priorSha256"], data["sourceSha256"]
    require(data["decisions"] == ["OD-089", "OD-090"] and set(old) == set(new) == sources
            and data["base"] == "71a4ed2e9f2540c02787e77a214fb076d4baf3bc"
            and data["coreTree"] == "7ecda2eb89f7f17b2c7c1e6614a77597d4933778"
            and data["productionTree"] == "a2b7b70f081e84fa2d02882cacec438ab851489d"
            and all(new[k] != old[k] for k in sources), "wrong teaching sources")
    latest = after_retention(new, [ui, spec])
    check_sources({name: latest[name] for name in sources - {spec}})
    original, marker, _ = (ROOT / spec).read_bytes().partition(b"\ntest('progress explains missing retention")
    require(marker and hashlib.sha256(original).hexdigest() == new[spec]
            and hashlib.sha256((ROOT / spec).read_bytes()).hexdigest() == latest[spec], "changed teaching UI tests")
    for path, separator, end in ((suite, b"\n    @Test\n    @Order(17)\n", b"}\n"),
                                 (spec, b"\nfunction teaching() {", b"")):
        prefix, marker, _ = (ROOT / path).read_bytes().partition(separator)
        require(marker and hashlib.sha256(prefix + end).hexdigest() == old[path], "prior teaching tests changed")
    for tag, total, errors in (("lessonsRed", 39, 6), ("gainRed", 5, 2), ("staleRed", 66, 5),
                               ("green2", 66, 0), ("nativeRed", 2, 2), ("nativeGreen", 2, 0)):
        row = data["focused"][tag]
        require(tuple(row[k] for k in ("tests", "pass", "failures", "errors", "skips", "exit"))
                == (total, total - errors, errors, 0, 0, int(bool(errors))), "wrong teaching regression")
        if retained is not None:
            d = retained / "responses56" / tag
            require(hashlib.sha256((d / "xml/TEST-junit-jupiter.xml").read_bytes()).hexdigest() == row["sha256"]
                    and int((d / "rc").read_text()) == row["exit"], "changed teaching XML")
    for tag, expected in (("red", (9, 5, 4, 0)), ("final", (10, 10, 0, 0))):
        row = data["web"][tag]
        require(tuple(row[k] for k in ("tests", "pass", "fail", "skipped")) == expected, "wrong teaching UI")
        if retained is not None:
            tap = retained / "responses56" / ("page-" + tag + ".tap")
            require(hashlib.sha256(tap.read_bytes()).hexdigest() == row["trace"], "changed teaching UI trace")
    require(data["runner"] != previous["current"]["binary"]
            and all(data[k] == previous[k] for k in ("http", "postgres")), "changed teaching integration")
    check_teaching_http(data, previous, retained)
    if retained is not None:
        for key, path in (("runner", "bin/quarkus56"), ("http", "development28/http-native56/checked.json"),
                          ("postgres", "development28/pg56/results.json")):
            with (retained / path).open("rb") as stream:
                require(hashlib.file_digest(stream, "sha256").hexdigest() == data[key], "changed teaching control")
    for task, passed, skipped in (("smoke", 2, 0), ("confirm", 10, 2)):
        prior, latest = previous[task + "55"], data[task + "56"]
        require(all(latest[k] == prior[k] + delta for k, delta in (
            ("tests", passed + skipped), ("files", 0), ("pass", passed), ("skips", skipped)))
            and latest["exit"] == latest["errors"] == latest["failures"] == 0, "wrong teaching run totals")
        if retained is not None:
            before = check_xml(retained / "xml" / (task + "55"), prior)
            after = check_xml(retained / "xml" / (task + "56"), latest)
            for name in ("nativeInquiryReturnsBothVerdictsAndRecordsEachQuestionOnce",
                         "nativeTeachingReturnsStepsOutcomesAndCalibratedForecasts"):
                before["io.matrix.MatrixIT#" + name + "()"] = ["skips" if skipped else "pass"]
            require(all(after.get(k) == v for k, v in before.items()), "lost a previous teaching case")
            extra = [(k, result) for k in after.keys() - before.keys() for result in after[k]]
            require(len(extra) == (10 if skipped else 0) and all(result == "pass" and k.startswith((
                "io.matrix.knowledge.RevisionDependencyTest#", "io.matrix.knowledge.TeachBackGateTest#"))
                for k, result in extra), "wrong added teaching cases")


def check_phase_readbacks(folder, trace, rows, label):
    """Reconstruct each comparison from the service replies, including the second start."""
    measured = index(rows, "id")
    calls = Counter()
    for name, route, _, _ in trace["calls"]:
        if not (route.endswith("/teach-back-experiment") or "/capability/" in route):
            continue
        reply = json.loads((folder / name).read_bytes())
        key = reply["conceptId"]
        row = measured[key]
        if "/capability/" in route:
            require(reply["teachBackMet"] == row[label][1], "incorrect capability credit")
            calls[key, "capability"] += 1
            continue
        phases = index(reply["phases"], "name")
        pre, post = phases["pre"]["itemsMeasured"], phases["post"]["itemsMeasured"]
        forecasts = json.dumps(reply["forecasts"], sort_keys=True).encode()
        threshold = (0, 0.2).index(reply["expectedMinimumGain"])
        require([pre, post, reply["probes"]] == row["probes"]
                and sum(p["itemsMeasured"] for p in phases.values()) == reply["probes"]
                and reply["probes"] == len(reply["forecasts"]) == reply["calibration"]["count"]
                and hashlib.sha256(forecasts).hexdigest() == row["forecasts"]
                and reply["metExpectation"] == row[label][threshold], "changed phase measurements")
        if label == "now":
            paired = bool(pre and post)
            require(reply["gainMeasured"] == paired and (paired or "Insufficient data" in reply["conclusion"]),
                    "missing gain qualification")
        calls[key, threshold] += 1
    kinds = (0, 1, "capability") if label == "now" else (0, 1)
    require(calls == Counter({(key, k): 2 for key in measured for k in kinds}), "missing repeated measurement")


def check_teaching_http(data, previous, retained):
    rows = data["measurements"]
    require(len(index(rows, "id")) == 19, "missing teaching concept")
    empty = partial = paired = 0
    for r in rows:
        pre, post, total = r["probes"]
        require(0 <= pre + post <= total and min(pre, post) >= 0 and len(r["forecasts"]) == 64,
                "wrong teaching measurements")
        if pre and post:
            paired += 1
            require(r["now"] == r["earlier"], "paired verdict changed")
        else:
            empty += int(total == 0)
            partial += int(total > 0)
            require(r["now"] == [False, False], "credited gain with a missing phase")
    require((empty, partial, paired) == (13, 4, 2)
            and [sum(r[k][i] for r in rows) for k in ("earlier", "now") for i in (0, 1)] == [19, 2, 2, 1],
            "wrong teaching comparison")
    for tag, folder, calls, failures in (("original", "eligibility55/routes", 94, 14),
                                         ("repaired", "responses56/repaired", 94, 0),
                                         ("initial", "responses56/initial", 82, 0),
                                         ("finalPairs", "responses56/finalPairs", 120, 0)):
        entry = data[tag]
        require((entry["calls"], entry["errors"]) == (calls, failures), "wrong teaching routes")
        if tag != "initial":
            expected = previous["current"]["binary"] if tag == "original" else data["runner"]
            require(entry["binary"] == expected, "wrong native teaching image")
        if retained is None:
            continue
        trace = read_teaching_trace(retained / folder, entry["trace"], entry["binary"])
        require(len(trace["calls"]) == calls and sum(v[2] != 200 for v in trace["calls"]) == failures,
                "wrong retained teaching requests")
        if tag in ("initial", "finalPairs"):
            label = "earlier" if tag == "initial" else "now"
            check_phase_readbacks(retained / folder, trace, rows, label)
            actual = trace["counts"]["load"]
            require(actual == trace["counts"]["reopen"] and len(actual) == len(rows), "restart changed grades")
            for r in rows:
                receipt = actual[r["id"]]
                require(receipt["measurements"] == r["probes"] and receipt["forecasts"] == r["forecasts"]
                        and [receipt["0"], receipt["0.2"]] == r[label], "changed partial result or forecast")
    proofs = index(data["proofs"], "mode")
    require(set(proofs) == {"missing", "dependent", "alternate"}, "missing teaching proof control")
    for mode, row in proofs.items():
        live = mode == "alternate"
        require(len(row["runs"]) == 2, "missing teaching restart")
        for i, trial in enumerate(row["runs"]):
            require(trial["target"][:3] == [200, int(live), live] and trial["stable"][:3] == [200, 1, False]
                    and trial["absent"][0] == 404 and trial["ask"] == [200, live, live]
                    and trial["items"] == [200, 6 if live else 0] and trial["outcomes"] == [200, 0]
                    and trial["answer"] == [201 if not i else 200, "ANSWERED" if live else "ABSTAINED"]
                    and trial["teach-back"][:4] == [200, live, None, 3 if live else 0]
                    and trial["teach-back-experiment"][:4] == [200, False, 0, 0], "wrong teaching eligibility")
        if retained is not None:
            trace = read_teaching_trace(retained / "responses56/finalProof" / mode, row["trace"], data["runner"])
            require(trace["result"] == row["runs"] and len(trace["calls"]) == 18, "changed teaching proof readback")
            for offset in (0, 9):
                root = retained / "responses56/finalProof" / mode
                plan = json.loads((root / f"{offset:02}.json").read_bytes())
                require(bool(plan.get("warning")) != live and bool(plan["steps"]) == live
                        and ("violet signal" in str(plan)) == live, "wrong warning or exposed lesson")
                if not live:
                    require("revalidation" in plan["warning"] and not plan["sourceIds"], "missing suspension reason")
                for pos in (5, 6):
                    grade = json.loads((root / f"{offset + pos:02}.json").read_bytes())
                    require(grade["gainMeasured"] == (live and pos == 5), "wrong lesson gain status")


def check_shared_retention(data, prior, retained=None):
    main = "matrix-core/src/main/java/io/matrix/knowledge/"
    test = "matrix-core/src/test/java/io/matrix/knowledge/"
    spec = "scripts/tests/workbench-assessment.test.mjs"
    ui = "matrix-core/src/main/resources/META-INF/resources/workbench/index.html"
    paths = {main + "LearningWorkbenchResource.java", main + "RetentionExperiment.java",
             test + "RetentionExperimentTest.java", spec, ui}
    before, current = data["priorSha256"], data["sourceSha256"]
    require(data["decision"] == "OD-092" and data["parentCore"] == prior["coreTree"]
            and data["coreTree"] == "13df0498264fad8e635f77ddc3c312ffe272a94d"
            and data["productionTree"] == "3c8eb5bc394927ca12a0c43ecf4d3bb8f5572789"
            and set(before) == paths and set(current) == paths | {test + "RetentionComparisonTest.java"}
            and all(current[k] != before[k] for k in paths)
            and all(before[k] == prior["sourceSha256"][k] for k in paths if k != test + "RetentionExperimentTest.java"),
            "wrong retention comparison sources")
    check_sources({k: v for k, v in current.items() if k != spec})
    prefix, marker, _ = (ROOT / spec).read_bytes().partition(b"\ntest('comparison displays both coverages")
    require(marker and hashlib.sha256(prefix).hexdigest() == before[spec]
            and hashlib.sha256((ROOT / spec).read_bytes()).hexdigest() == current[spec], "changed comparison UI")
    require(data["runner"] != prior["runner"] and data["http"] == prior["http"]
            and data["postgres"] == prior["postgres"], "wrong comparison executable")
    summary = data["comparison"]["summary"]
    expected = {"photosynthesis-1": (0, [None, None]), "photosynthesis-3": (1, [0.0, 0.429]),
                "photosynthesis-20": (5, [0.8714, 0.7958]), "logic-1": (0, [None, None]),
                "logic-3": (2, [0.5, 1.0]), "logic-20": (6, [0.9285, 0.873])}
    require(summary.keys() == expected.keys(), "wrong comparison cohorts")
    for label, (common, means) in expected.items():
        arms = [prior["comparison"]["audit"]["cases"][label + "-" + tag] for tag in ("baseline", "consolidation")]
        require(summary[label]["common"] == common and summary[label]["mean"] == means,
                "changed shared retention scores")
        require(summary[label]["coverage"] == [[r[2], 5 if label.startswith("photo") else 6, r[1]] for r in arms],
                "wrong per-concept coverage")
    for tag, count, errors in (("red", 3, 3), ("checked", 16, 0), ("ui-red", 12, 1), ("ui-green", 12, 0)):
        record = data["focused"][tag]
        web = tag.startswith("ui-")
        require(record["tests"] == count and record["fail" if web else "failures"] == errors
                and record["skipped" if web else "skips"] == 0
                and (record["pass"] == count - errors if web else
                     record["errors"] == 0 and record["exit"] == int(bool(errors))), "wrong comparison control")
        if retained is not None:
            path = retained / "compare59" / (tag + ".tap" if web else tag + "/xml/TEST-junit-jupiter.xml")
            require(hashlib.sha256(path.read_bytes()).hexdigest() == record["sha256"], "changed comparison control")
    if retained is not None:
        check_shared_retention_native(data, prior, retained)
    check_retention_limits(data, retained)
    for task, added in (("smoke", 0), ("confirm", 3)):
        baseline, result = prior[task + "58"], data[task + "59"]
        require(result is not None, "incomplete comparison suite")
        require(all(result[k] == baseline[k] + delta for k, delta in (
            ("tests", added), ("pass", added), ("files", int(bool(added))), ("skips", 0)))
            and result["exit"] == result["errors"] == result["failures"] == 0, "wrong comparison suite")
        if retained is not None:
            old = check_xml(retained / "xml" / (task + "58"), baseline)
            new = check_xml(retained / "xml" / (task + "59"), result)
            if added:
                prefix = "io.matrix.knowledge.RetentionExperimentTest#"
                old[prefix + "more delayed attempts need not yield a higher equal-concept score"] = old.pop(
                    prefix + "the consolidation arm reaches a higher retention than the baseline")
            require(all(new.get(k) == v for k, v in old.items()) and len(new.keys() - old.keys()) == added
                    and all(k.startswith("io.matrix.knowledge.RetentionComparisonTest#") for k in new.keys() - old.keys()),
                    "unexpected comparison cases")


def check_retention_limits(data, retained):
    """Separate the effect of more sessions from a changing intersection."""
    sweep = data["sensitivity"]
    rows = sweep["summary"]
    expected = [(name, n) for name, end in (("photosynthesis", 10), ("logic", 6))
                for n in (*range(1, end + 1), 20)]
    require([(r["workspace"], r["limit"]) for r in rows] == expected, "wrong session limits")
    fixed = {r["workspace"]: r["common"] for r in rows if r["limit"] == 3}
    for r in rows:
        label = r["workspace"] + "-" + str(r["limit"])
        if label in data["comparison"]["summary"]:
            fixture = data["comparison"]["summary"][label]
            require(len(r["common"]) == fixture["common"] and r["means"] == fixture["mean"]
                    and r["attempts"] == [a[2] for a in fixture["coverage"]]
                    and r["covered"] == [a[0] for a in fixture["coverage"]], "changed reference comparison")
    by_limit = dict(zip(expected, rows))
    seventh = by_limit["photosynthesis", 7]
    require(seventh["means"] == [0.2955, 0.75] and seventh["fixed"] == [0.591, 0.5]
            and by_limit["logic", 6]["fixed"] == [0.7855, 0.7855], "wrong fixed cohort result")
    if retained is None:
        return
    folder = retained / "compare59/variations"
    trace = read_teaching_trace(folder, sweep["trace"], data["runner"])
    require(len(trace["calls"]) == 2 * len(rows), "incomplete session sweep")
    for i, row in enumerate(rows):
        ws, n = row["workspace"], row["limit"]
        calls = trace["calls"]
        path = f"{ws}/retention-experiment?maxSessions={n}"
        require(calls[i][1:3] == calls[-1-i][1:3] == [path, 200], "wrong sweep order")
        packet = json.loads((folder / calls[i][0]).read_bytes())
        require(packet == json.loads((folder / calls[-1-i][0]).read_bytes()), "changed sweep after restart")
        scores = []
        for j, policy in enumerate(("baseline", "consolidation")):
            concepts = packet[policy]["retentionByConcept"]
            measured = {c["conceptId"]: c["score"] for c in concepts if c["attempts"]}
            require(len(measured) == row["covered"][j]
                    and sum(c["attempts"] for c in concepts) == row["attempts"][j], "wrong sweep coverage")
            scores.append(measured)
        common = sorted(scores[0].keys() & scores[1].keys())
        require(common == row["common"] == packet["retentionComparison"]["conceptIds"], "wrong swept concepts")
        published = [packet["retentionComparison"].get(k) for k in ("baselineMean", "consolidationMean")]
        require([round(x, 8) if x is not None else None for x in published] == row["means"],
                "wrong reported means in sweep")
        for key, selection in (("means", common), ("fixed", fixed[ws])):
            if key == "fixed" and n < 3:
                continue
            require(set(selection) <= set(common), "unmeasured concept")
            means = [round(sum(a[c] for c in selection) / len(selection), 8) if selection else None for a in scores]
            require(means == row[key], "wrong swept means")


def check_shared_retention_native(data, prior, retained):
    base = retained / "compare59"
    for key, path in (("runner", "bin/quarkus59"), ("http", "development28/http-native59/checked.json"),
                      ("postgres", "development28/pg59/results.json")):
        with (retained / path).open("rb") as source:
            require(hashlib.file_digest(source, "sha256").hexdigest() == data[key], "changed comparison image")
    require(data["followup"].keys() == prior["cases"].keys(), "missing follow-up")
    for mode, earlier in prior["cases"].items():
        old = read_teaching_trace(retained / "retention58/current" / mode, earlier["currentTrace"], prior["runner"])
        new = read_teaching_trace(base / "current" / mode, data["followup"][mode], data["runner"])
        require(old["trial"] == new["trial"] and old["result"] == new["result"], "later attempt regression")
    trace = read_teaching_trace(base / "comparison", data["comparison"]["trace"], data["runner"])
    reference = json.loads((retained / "retention58/independent.json").read_bytes())
    require(len(trace["calls"]) == 12, "missing comparison restart")
    for i, (name, route, status, _) in enumerate(trace["calls"]):
        response = json.loads((base / "comparison" / name).read_bytes())
        key = response["workspace"] + "-" + route.split("=")[-1]
        require(status == 200 and response == json.loads((base / "comparison" / f"{i % 6:02}.json").read_bytes()),
                "changed comparison after restart")
        summary = data["comparison"]["summary"][key]
        scores = []
        for position, policy in enumerate(("baseline", "consolidation")):
            arm = response[policy]
            rows = arm["retentionByConcept"]
            require([arm["conceptsMeasured"], arm["conceptsAvailable"], arm["theRetentionEvidence"]]
                    == summary["coverage"][position] and len({r["conceptId"] for r in rows}) == len(rows)
                    == arm["conceptsAvailable"], "wrong displayed coverage")
            require(sorted([r["name"], r["stage"], r["score"], r["attempts"]] for r in rows if r["attempts"])
                    == sorted(reference[key + "-" + policy]["rows"])
                    and all(r.get("score") is None and r["stage"] == "UNKNOWN" for r in rows if not r["attempts"]),
                    "per-concept score disagrees with recorded trials")
            scores.append({r["conceptId"]: r["score"] for r in rows if r["attempts"]})
        common = sorted(scores[0].keys() & scores[1].keys())
        result = response["retentionComparison"]
        require(common == result["conceptIds"] and len(common) == summary["common"], "wrong retention intersection")
        for j, field in enumerate(("baselineMean", "consolidationMean")):
            if common:
                mean = sum(scores[j][k] for k in common) / len(common)
                require(abs(mean - result[field]) < 1e-10 and round(mean, 6) == summary["mean"][j],
                        "wrong equal-concept mean")
            else:
                require(result.get(field) is None and "Insufficient data" in result["reason"], "empty mean credited")


def check_retention_comparison(data, previous, retained):
    # The endpoint in this version exposes the last measured concept. Count
    # the later attempts independently, without assigning a stage to an arm.
    audit = data["comparison"]["audit"]
    expected = {
        "photosynthesis-1": ([5, 0, 0, 1, 0], [5, 0, 0, 2, 0]),
        "photosynthesis-3": ([15, 9, 1, 2, 0], [15, 9, 2, 3, 1]),
        "photosynthesis-20": ([50, 38, 5, 5, 3], [50, 41, 5, 5, 2]),
        "logic-1": ([5, 0, 0, 3, 0], [5, 0, 0, 3, 0]),
        "logic-3": ([15, 4, 2, 6, 0], [15, 5, 3, 6, 2]),
        "logic-20": ([30, 19, 6, 6, 5], [30, 20, 6, 6, 4]),
    }
    policies = ("baseline", "consolidation")
    require(audit["cases"] == {label + "-" + arm: row for label, pair in expected.items()
                               for arm, row in zip(policies, pair)}, "wrong retention coverage")
    if retained is None:
        return
    base = retained / "retention58"
    require(hashlib.sha256((base / "independent.json").read_bytes()).hexdigest() == audit["rows"],
            "changed retention audit")
    for tag, binary in (("priorComparison", previous["runner"]), ("comparison", data["runner"])):
        receipt = data["comparison"][tag]
        trace = read_teaching_trace(base / tag, receipt["trace"], binary)
        raw = (base / (tag + "-arms.json")).read_bytes()
        arms = json.loads(raw)
        require(len(arms) == 24 and len(trace["calls"]) == 12
                and hashlib.sha256(raw).hexdigest() == receipt["arms"], "changed retention comparison")
        for i, (name, (subject, attempts, sessions, _), stored) in enumerate(arms):
            action = trace["calls"][i // 2]
            response = json.loads((base / tag / action[0]).read_bytes())[policies[i % 2]]
            require(action[2] == 200 and action[1].startswith(subject + "/retention-experiment?")
                    and attempts == response["itemsAsked"] and sessions == response["sessions"]
                    and response["theRetentionEvidence"] == (stored[-1][3] if stored else 0),
                    "wrong single-concept readback")
            if tag == "priorComparison":
                continue
            key = subject + "-" + action[1].split("=")[-1] + "-" + policies[i % 2]
            path = (base / tag / name).resolve()
            require(path.is_relative_to((base / tag).resolve()), "unexpected comparison database")
            with closing(sqlite3.connect(path.as_uri() + "?mode=ro&immutable=1", uri=True)) as db:
                trials = db.execute("SELECT c.name,a.session_id,a.score FROM assessment_outcome a "
                                    "JOIN concept c ON c.id=a.concept_id WHERE a.workspace_id=? ORDER BY a.rowid",
                                    (subject,)).fetchall()
                states = db.execute("SELECT c.name,l.stage,l.score,l.evidence_count FROM learning_state l "
                                    "JOIN concept c ON c.id=l.concept_id WHERE dimension='RETENTION' ORDER BY c.name")
                require([list(s) for s in states] == stored, "changed retention states")
            initial, scores = {}, {}
            for concept, session, score in trials:
                if initial.setdefault(concept, session) != session:
                    scores.setdefault(concept, []).append(score)
            require(set(scores) == {r[0] for r in stored} and all(
                count == len(scores[c]) and abs(sum(scores[c]) / count - value) <= 0.000501
                for c, _, value, count in stored), "changed delayed attempts")
            require([len(trials), sum(map(len, scores.values())), len(scores), len(initial),
                     sum(s[1] == "COMPETENCE" for s in stored)] == audit["cases"][key],
                    "retention totals disagree with later attempts")


def check_retention(data, teaching, retained=None):
    """Compare earlier scores with later attempts and a read of the old store."""
    prod = "matrix-core/src/main/java/io/matrix/knowledge/"
    test = "matrix-core/src/test/java/io/matrix/knowledge/RetentionFollowupTest.java"
    spec = "scripts/tests/workbench-assessment.test.mjs"
    expected = {prod + name + ".java" for name in (
        "KnowledgeStore", "KnowledgeWorkbench", "LearningState", "LearningStateEvaluator",
        "LearningWorkbenchResource", "RetentionExperiment")}
    expected.update({spec, "matrix-core/src/main/resources/META-INF/resources/workbench/index.html"})
    old, new = data["priorSha256"], data["sourceSha256"]
    require(data["decision"] == "OD-091" and data["base"] == "78351cffcc78708701e21af38c38b1f8daa62a2c"
            and data["coreTree"] == "501c156678cbe6aefadc1bf33a409bfc0821596e"
            and data["productionTree"] == "c8761550234dd59ed10128db23c7bf45066d0e91"
            and set(old) == expected and set(new) == expected | {test}
            and all(old[k] != new[k] for k in old), "wrong retention sources")
    latest = transition(new, "retention-comparison", [
        prod + "LearningWorkbenchResource.java", prod + "RetentionExperiment.java",
        "matrix-core/src/main/resources/META-INF/resources/workbench/index.html"])
    check_sources({k: v for k, v in latest.items() if k != spec})
    require(data["runner"] != teaching["runner"] and all(data[k] == teaching[k] for k in ("http", "postgres")),
            "wrong retention image or integration")
    if retained is not None:
        for key, path in (("runner", "bin/quarkus58"), ("http", "development28/http-native58/checked.json"),
                          ("postgres", "development28/pg58/results.json")):
            with (retained / path).open("rb") as stream:
                require(hashlib.file_digest(stream, "sha256").hexdigest() == data[key], "changed retention image")
    for tag, tests, failed in (("red", 3, 3), ("try2", 26, 0), ("ui-red", 11, 1), ("ui-green", 11, 0)):
        control = data["focused"][tag]
        web = tag.startswith("ui-")
        require(control["tests"] == tests and control["fail" if web else "failures"] == failed
                and control["skipped" if web else "skips"] == 0
                and (control["pass"] == tests - failed if web else
                     control["errors"] == 0 and control["exit"] == int(bool(failed))), "wrong retention control")
        if retained is not None:
            src = retained / "retention58" / (tag + ".tap" if web else tag + "/xml/TEST-junit-jupiter.xml")
            require(hashlib.sha256(src.read_bytes()).hexdigest() == control["sha256"], "changed retention control")
    rows = data["cases"]
    early = ["COMPETENCE", 1, 2]
    improved = ["PRACTICE", 1, 1]
    cases = {
        "one": (None, None, 2, 3, 4, "EXPLORATION"),
        "other": (early, None, 3, 6, 7, "EXPLORATION"),
        "failed": (early, ["EXPLORATION", 0, 1], 3, 4, 5, "EXPLORATION"),
        "succeeded": (early, improved, 3, 4, 6, "PRACTICE"),
        "reversed": (["EXPLORATION", 0, 2], improved, 3, 5, 6, "PRACTICE"),
        "later": (["COMPETENCE", 1, 4], ["PRACTICE", 0.667, 3], 5, 5, 7, "PRACTICE"),
    }
    require(rows.keys() == cases.keys(), "missing retention cases")
    for mode, (before, after, attempts, history, final, next_stage) in cases.items():
        row = rows[mode]
        require(row["original"] == before and row["current"] == after, "wrong retention evidence")
        require((row["attempts"], row["previousTransitions"], row["afterNextAttempt"]) == (attempts, history, final)
                and row["change"] == [before[0] if before else "UNKNOWN", next_stage], "wrong retention history")
        if retained is not None:
            check_retention_case(retained / "retention58", mode, row, teaching["runner"], data["runner"])
    check_retention_comparison(data, teaching, retained)
    for task, added, files in (("smoke", 0, 0), ("confirm", 7, 2)):
        prior, now = teaching[task + "56"], data[task + "58"]
        require(all(now[k] == prior[k] + delta for k, delta in (
                    ("tests", added), ("pass", added), ("files", files), ("skips", 0)))
                and now["exit"] == now["errors"] == now["failures"] == 0, "wrong retention totals")
        if retained is not None:
            old_cases = check_xml(retained / "xml" / (task + "56"), prior)
            new_cases = check_xml(retained / "xml" / (task + "58"), now)
            require(all(new_cases.get(k) == v for k, v in old_cases.items()), "prior retention suite changed")
            extra = Counter(k.split("#")[0] for k in new_cases.keys() - old_cases.keys())
            require(extra == ({"io.matrix.knowledge.RootedProofTest": 2,
                               "io.matrix.knowledge.RetentionFollowupTest": 5} if added else {}),
                    "unexpected retention test population")


def check_retention_case(base, mode, row, old_binary, new_binary):
    def bodies(run, binary):
        folder = base / run / mode
        trace = read_teaching_trace(folder, row[run + "Trace"], binary)
        require(all(r[2] == 200 for r in trace["calls"]), "failed retention route")
        return [json.loads((folder / r[0]).read_bytes()) for r in trace["calls"]]

    original, current = bodies("original", old_binary), bodies("current", new_binary)
    for name, run in (("original", original), ("current", current)):
        require(len(run) == row["attempts"] + 7 and run[-6:-3] == run[-3:]
                and len(run[-1]) == row["attempts"], "retention restart mismatch")
        states = [[s["stage"], s["score"], s["evidenceCount"]] for s in run[-3]["states"]
                  if s["conceptId"] == "stable" and s["dimension"] == "RETENTION"]
        require(states == ([row[name]] if row[name] else []), "changed retention score")
    reason = current[-3]["retentionPending"].get("stable")
    require((reason is None if row["current"] else str(reason).startswith("Insufficient data"))
            and current[-7]["retentionPending"] == current[-3]["retentionPending"], "wrong retention notice")
    upgrade = bodies("upgrade", new_binary)
    require(len(upgrade) == 11 and upgrade[:3] == [current[-3], original[-2], original[-1]]
            and upgrade[5:8] == upgrade[8:], "retention upgrade or restart changed history")
    prior, later = upgrade[1], upgrade[6]
    require(len(prior) == row["previousTransitions"] and len(later) == row["afterNextAttempt"]
            and later[:len(prior)] == prior and upgrade[7][:-1] == upgrade[2]
            and [[t["fromStage"], t["toStage"]] for t in later[len(prior):] if t["dimension"] == "RETENTION"]
            == [row["change"]], "changed retention history")


def check_proof_roots(data, teaching, retained=None):
    """Preserve the negative observation separately from the supported recovery contract."""
    suite = data["roots57"]
    require(data["revision"] == "817015c594f83f9c7ec10cbb6957579456f89f53"
            and data["runner"] == teaching["runner"] and data["scope"] == "open DEV, positive rules only"
            and suite["tests"] == suite["pass"] == 41 and suite["files"] == 2
            and suite["exit"] == suite["skips"] == suite["errors"] == suite["failures"] == 0, "wrong recovery suite")
    measurements = data["graphs"]
    require(measurements == {
        "PROOF": dict(graphs=4096, supported=9216, additional=1974, graphsWithAdditional=1045,
                      noSelfLoops=512, additionalWithoutSelfLoops=111),
        "BINARY": dict(graphs=216, supported=408, additional=240, graphsWithAdditional=88)
    }, "wrong proof graph count")
    red = data["firstRead"]
    require(red["verdict"] == "FAIL" and red["exit"] == 1 and red["failures"] == 2,
            "first read disagreement omitted")
    if retained is not None:
        xml = retained / "xml/roots57"
        check_xml(xml, suite)
        out = ET.parse(xml / "matrix-core/TEST-io.matrix.knowledge.RootedProofTest.xml").findtext("system-out")
        recorded = {line.split()[0]: {k: int(v) for k, v in (s.split("=") for s in line.split()[1:])}
                    for line in out.splitlines() if line.startswith(("PROOF ", "BINARY "))}
        require(recorded == measurements and int((retained / "logs/roots57.rc").read_text()) == 0,
                "recovery output changed")
        negative = retained / "rooted57/negative"
        raw = (negative / "xml/TEST-junit-jupiter.xml").read_bytes()
        failures = sorted(f.get("message") for f in ET.fromstring(raw).findall("testcase/failure"))
        require(hashlib.sha256(raw).hexdigest() == red["xml"] and int((negative / "rc").read_text()) == 1
                and failures == [f"extra {kind} conclusions ==> expected: <0> but was: <{count}>"
                                 for kind, count in (("binary", 240), ("unary", 1974))], "changed first read control")
    rows = data["witnesses"]
    require(set(rows) == {"original", "cycle", "anchored", "lost", "survives", "missing"}, "missing proof controls")
    for mode, row in rows.items():
        answered = mode not in ("lost", "missing")
        require(row["requests"] == 18 and row["items"] == (6 if answered else 0)
                and row["gain"] == (0.8 if answered else 0) and row["answer"] == ("ANSWERED" if answered else "ABSTAINED")
                and len(row["trace"]) == len(row["report"]) == 64, "wrong proof observation")
        if retained is not None:
            check_proof_witness(retained / "rooted57/witnesses" / mode, row, data["runner"])


def check_proof_witness(root, row, binary):
    # Some distinct graphs produced identical responses. Check the stored premises too.
    mode = root.name
    expected = set()
    if mode != "missing":
        expected.add(("middle", "target"))
    if mode != "original":
        expected.add(("target", "middle"))
    if mode in ("original", "lost", "survives"):
        expected.add(("root", "middle"))
    if mode in ("anchored", "survives"):
        expected.add(("stable", "middle"))
    with closing(sqlite3.connect((root / "lesson.sqlite").resolve().as_uri() + "?mode=ro&immutable=1", uri=True)) as db:
        edges = db.execute("SELECT p.claim_id,d.conclusion_claim_id FROM derivation d LEFT JOIN derivation_premise p "
                           "ON p.derivation_id=d.id WHERE d.status='DERIVED_VALID' AND d.connective='IMPLIES'").fetchall()
        require(sorted(edges) == sorted(expected) and db.execute("SELECT COUNT(*) FROM derivation").fetchone()[0]
                == len(expected), "changed proof graph")
        claims = {key: (status, warrant) for key, status, warrant in db.execute("SELECT id,status,warrant FROM claim")}
        prior = "SUPERSEDED" if mode in ("lost", "survives") else "VERIFIED"
        require(claims["middle"] == claims["target"] == ("VERIFIED", "INFERRED")
                and claims["stable"] == ("VERIFIED", "TESTIMONY") and claims["root"] == (prior, "TESTIMONY"),
                "changed proof roots")
    trace = read_teaching_trace(root, row["trace"], binary)
    require(len(trace["calls"]) == row["requests"], "incomplete proof trace")
    live = row["answer"] == "ANSWERED"
    for start in (0, 9):
        statuses = [r[2] for r in trace["calls"][start:start + 9]]
        require(statuses == [200, 200, 404, 200, 200, 200, 200, 200 if start else 201, 200], "wrong proof responses")
        plan, stable, _, answer, bank, grade, experiment, receipt, outcomes = [
            json.loads((root / f"{i:02}.json").read_bytes()) for i in range(start, start + 9)]
        require(len(plan["steps"]) == int(live) and bool(plan.get("warning")) != live and len(stable["steps"]) == 1
                and answer["answered"] is live and answer["supportScore"] == int(live)
                and sum(x["conceptId"] == "target" for x in bank["items"]) == row["items"]
                and grade["gain"] == row["gain"] and grade["itemsMeasured"] == (3 if live else 0)
                and grade["gainMeasured"] is live and grade["metExpectation"] is live and not experiment["gainMeasured"]
                and not experiment["metExpectation"] and outcomes == [], "changed proof response")
        artifact = (root / "reports" / Path(receipt["artifactName"]).name).read_bytes()
        require(receipt["epistemicDisposition"] == row["answer"] and (b"violet signal" in artifact) == live
                and hashlib.sha256(artifact).hexdigest() == receipt["sha256"] == row["report"], "changed proof report")


def read_teaching_trace(folder, expected, binary):
    raw = (folder / "data.json").read_bytes()
    trace = json.loads(raw)
    require(hashlib.sha256(raw).hexdigest() == expected and trace["binary"] == binary, "changed native trace")
    for i, (name, _, _, digest) in enumerate(trace["calls"]):
        require(name == f"{i:02}.json" and hashlib.sha256((folder / name).read_bytes()).hexdigest() == digest,
                "changed native response")
    return trace


def check_definition_store(path, row):
    """Read only a closed, disposable transfer database from the retained DEV runs."""
    require(not Path(str(path) + "-wal").exists(), "expected a closed definition fixture")
    with closing(sqlite3.connect(path.resolve().as_uri() + "?mode=ro&immutable=1", uri=True)) as db:
        invalid = [db.execute(f"SELECT count(*) FROM {table} WHERE {key} = 'incomplete'").fetchone()[0]
                   for table, key in (("workspace", "id"), ("source", "workspace_id"), ("claim", "workspace_id"),
                                      ("evidence", "workspace_id"), ("concept_definition", "workspace_id"))]
        require(invalid == row["invalidRows"], "wrong rows after broken definition")
        source = None
        for workspace, count in zip(("sender", "receiver", "next"), row["definitions"]):
            require(db.execute("SELECT count(*) FROM concept WHERE workspace_id=? AND definition IS NOT NULL",
                               (workspace,)).fetchone()[0] == 0, "definition entered search")
            rows = db.execute("""
                SELECT d.definition, d.start_offset, d.end_offset, d.extraction_method, d.recorded_at,
                       c.name, s.content_hash, d.concept_id, d.source_id, d.claim_id
                  FROM concept_definition d
                  JOIN concept c ON c.workspace_id=d.workspace_id AND c.id=d.concept_id
                  JOIN source s ON s.workspace_id=d.workspace_id AND s.id=d.source_id
                  JOIN claim a ON a.workspace_id=d.workspace_id AND a.id=d.claim_id AND a.concept_id=c.id
                              AND a.proposition=d.definition AND a.introduced_by_source_id=s.id
                 WHERE d.workspace_id=? AND EXISTS (
                       SELECT 1 FROM evidence e WHERE e.workspace_id=d.workspace_id AND e.claim_id=d.claim_id
                         AND e.source_id=s.id AND e.excerpt=d.definition AND e.relation='SUPPORTS')
                 ORDER BY s.content_hash
            """, (workspace,)).fetchall()
            total, = db.execute("SELECT count(*) FROM concept_definition WHERE workspace_id=?", (workspace,)).fetchone()
            require(total == len(rows) == count, "unresolved definition")
            if workspace == "sender":
                source = rows
            elif rows:
                require(all(a[:7] == b[:7] and all(x != y for x, y in zip(a[7:], b[7:]))
                            for a, b in zip(source, rows)), "changed definition or reused key")


def check_definition_receipts(data, previous, retained=None):
    rows = data["comparisons"]
    require(set(rows) == {"priorA", "priorB", "finalA", "finalB"}
            and len(data["documents"]) == len(set(data["documents"])) == 4
            and len({r["trace"] for r in rows.values()}) == 4, "missing definition comparison")
    guard = data["preflight"]
    require(guard["status"] == [500, 400, 500, 200] and guard["reached"] == [True, False, True, False]
            and guard["rows"] == [[0] * 5] * 3 + [[1, 4, 59, 59, 3]], "definition preflight not demonstrated")
    if retained is not None:
        root = retained / "definitions54/preflight"
        raw = (root / "data.json").read_bytes()
        evidence = json.loads(raw)
        require(hashlib.sha256(raw).hexdigest() == guard["trace"] and evidence["binary"] == data["runner"]
                and evidence["rows"] == guard["rows"] and [r[2] for r in evidence["calls"]] == guard["status"],
                "changed preflight trace")
        for i, stage in enumerate(("baseline", "no_support", "restored", "write")):
            hit = b"TRANSFER_INSERT_REACHED" in (root / (stage + ".log")).read_bytes()
            require(hit == guard["reached"][i] and hashlib.sha256(
                    (root / f"{i:02}.json").read_bytes()).hexdigest() == evidence["calls"][i][3],
                    "different definition insert observation")
    for name, row in rows.items():
        final = name.startswith("final")
        require(row["status"] == (400 if final else 200)
                and row["invalidRows"] == ([0] * 5 if final else [1, 4, 59, 59, 0]),
                "wrong result for a broken definition")
        require(row["definitions"] == ([3, 3, 3] if final else [3, 0, 0])
                and row["searchPopulated"] is False and row["report"] == rows["priorA"]["report"],
                "changed definitions, search or refutation")
        if retained is not None:
            root = retained / "definitions54" / name
            raw = (root / "data.json").read_bytes()
            trace = json.loads(raw)
            expected = data["runner"] if final else previous["images"]["53"]["binary"]
            require(hashlib.sha256(raw).hexdigest() == row["trace"] and trace["binary"] == expected
                    and hashlib.sha256((root / "bench.sqlite").read_bytes()).hexdigest() == row["database"]
                    and all(row[k] == trace[k] for k in ("invalidRows", "definitions", "searchPopulated")),
                    "changed definition trace")
            check_definition_store(root / "bench.sqlite", row)
            calls = trace["calls"]
            require([r[2] for r in calls] == [200] * 5 + [row["status"]] + [200] * 4 + [201, 200, 200, 400]
                    and calls[5][1] == "sender/transfer?to=incomplete", "wrong definition request")
            replies = []
            for i, call in enumerate(calls):
                body = (root / f"{i:02}.json").read_bytes()
                require(hashlib.sha256(body).hexdigest() == call[3], "changed definition response")
                replies.append(json.loads(body))
            order = data["documents"] if name.endswith("A") else data["documents"][::-1]
            require([r["contentHash"] for r in replies[:4]] == order, "same document order")
            for i, (sender, target) in zip((6, 8), (("sender", "receiver"), ("receiver", "next"))):
                r = replies[i]
                require([r[k] for k in ("fromWorkspace", "toWorkspace", "sources", "claims", "evidenceLinks")]
                        == [sender, target, 4, 59, 59], "wrong two-hop receipt")
            for i, action in ((10, "WRITTEN"), (12, "REPLAYED")):
                r = replies[i]
                report = root / "reports" / r["artifactName"]
                require(report.resolve().parent == (root / "reports").resolve()
                        and r["disposition"] == action and r["premise"]["status"] == "REFUTED"
                        and len(r["premise"]["refutingObservations"]) == 1
                        and hashlib.sha256(report.read_bytes()).hexdigest() == r["sha256"] == row["report"],
                        "changed definition report")
    if retained is not None:
        for field, path in (("http", "http-native54/checked.json"), ("postgres", "pg54/results.json")):
            require(hashlib.sha256((retained / "development28" / path).read_bytes()).hexdigest() == data[field],
                    "changed definition integration results")
        with (retained / "bin/quarkus54").open("rb") as stream:
            require(hashlib.file_digest(stream, "sha256").hexdigest() == data["runner"], "wrong definition runner")


def review(retained=None):
    def read(name):
        return json.loads((EVIDENCE / name).read_text(encoding="utf-8"))

    run = read("cdp-native/journey.json")
    journey = run["packagedJvm"]
    checks = index(journey["checks"], "check")
    require(len(checks) == 20 and all(c["passed"] is True for c in checks.values()), "incomplete report journey")
    abort = journey["lateAppendAbort"]
    require(abort["status"] == 201 and abort["warning"] is True and abort["digestMatched"] is True,
            "history failure did not preserve a verified result with warning")
    imports = read("cdp-native/imports.json")
    check_imports(imports)
    check_boundaries(imports, read("cdp-native/chain-and-cli.json"), read("cdp-native/revision-boundaries.json"),
                     read("cdp-native/training-startup.json"))
    sentiment = read("cdp-native/sentiment.json")
    check_sentiment(sentiment)
    check_response_source(sentiment, read("cdp-native/response-source.json"))
    check_revision(read("cdp-native/revision.json"))
    check_proof_reports(read("cdp-native/native-report.json"))
    check_admission(read("cdp-native/admission.json"))
    check_corrections(read("cdp-native/claim-corrections.json"))
    check_probe_sensitivity(read("cdp-native/probe-sensitivity.json"))
    check_assessment(read("cdp-native/assessment-recovery.json"))
    observations = read("cdp-native/observation-replay.json")
    check_observations(observations)
    check_report_key(read("cdp-native/report-key.json"), observations)
    check_native(read("cdp-level2/teacher-verification.json"))
    transfer = check_transfer(read("cdp-native/dev-scoring.json"))
    controls = read("cdp-level2/control-followups.json")
    check_change(controls)
    check_grants(read("cdp-level2/grants.json"), controls, retained)
    matches, unseen = check_unseen(read("cdp-level2/exp009b.json"))
    with (EVIDENCE / "cdp-native/reconciliation.csv").open(encoding="utf-8", newline="") as source:
        skips = list(csv.DictReader(source))
    require(len({(row["class"], row["original_xml_case"]) for row in skips}) == len(skips),
            "duplicate original test")
    require(Counter(row["result"] for row in skips) == {"PASS": 163, "RED_FAILURE": 2, "ARCHIVED": 8},
            "unreconciled conditional tests")
    verified = read("cdp-native/verification.json")
    check_verification(verified, skips, read("cdp-native/native-report.json")["after"]["requests"])
    require(verified["failedRevision"] == read("cdp-native/report-key.json")["revision"]
            and verified["replayImage"] == observations["after"]["binary"],
            "wrong native build for the report checks")
    if retained is not None:
        check_retained_runs(retained, verified, skips)
        check_matched_probes(retained, read("cdp-native/probe-sensitivity.json"))
    service = read("cdp-native/service-verification.json")
    check_service(service, verified, retained)
    corrections = read("cdp-native/withdrawal.json")
    check_withdrawal(corrections, service, retained)
    check_evaluator(read("cdp-native/evaluator.json"), corrections, retained)
    isolated = read("cdp-native/isolated-h2.json")
    check_isolated_h2(isolated, retained)
    check_h2_locations(read("cdp-native/h2-locations.json"), isolated, retained)
    launch = read("cdp-native/launch.json")
    check_launch(launch, retained)
    practice = read("cdp-native/practice.json")
    check_practice(practice, service, corrections, launch, retained)
    inference = read("cdp-native/inference.json")
    check_inference(inference, practice, launch, retained)
    document_transfer = read("cdp-native/document-transfer.json")
    check_document_transfer(document_transfer, inference, retained)
    definitions = read("cdp-native/definition-transfer.json")
    check_definition_transfer(definitions, document_transfer, retained)
    bundles = read("cdp-native/bundles.json")
    check_bundles(bundles, definitions, retained)
    teaching = read("cdp-native/teaching.json")
    check_teaching(teaching, bundles, retained)
    check_proof_roots(read("cdp-native/proof-roots.json"), teaching, retained)
    retention = read("cdp-native/retention.json")
    check_retention(retention, teaching, retained)
    comparison = read("cdp-native/retention-comparison.json")
    check_shared_retention(comparison, retention, retained)
    full = comparison["confirm59"]
    return [
        "Retained DEV records only. No application or benchmark was run.",
        f"Report journey at {run['githubCommit'][:8]} passed {len(checks)} checks. History failure warned.",
        "Source replacement preserved the earlier answer and explained both current abstentions.",
        "Corrections blocked unsupported conclusions. Shared validation named both documents.",
        "Nine native reports preserved the historical and alternative proofs and verified every digest.",
        "H2 admission changed routing. Both reference and procedure met all five novel cases.",
        "H2 isolated DEV — 42 requests, 33 files. In served answers 68 of 83 paragraphs lack an exact citation.",
        "H2 reimport — 22 of 59 locations exceed the text, affecting 23 of 87 citation occurrences.",
        "Open DEV comparison — " + transfer + ".",
        "Control 10 DEV — overlapping requests used eight probes. An interrupted grant left seven observations.",
        "Original control 2 remains FAIL. Separate P3 follow-up reached e2 only with three admissions.",
        f"EXP-009B — {matches}/{unseen} on unseen keys, tied with always predicting false.",
        "Native PostgreSQL — readiness tracked loss and recovery, liveness stayed up.",
        "Native document transfer — HTTP 500 after commit on two images, then 200 with a replayable refutation.",
        "Transferred proofs — missing rules kept questions on hold. An independent proof restored six local items.",
        "Local transfer kept historical proofs. The application CLI checked separate permissions.",
        "Archived sentiment table — all 65,536 cells encode odd parity. Sentiment remains unknown.",
        "Models — 14 cases skipped without fixtures and passed in separate provisioned runs.",
        "OD-085 — only the 1000 ms forecast triggered the launch warning at a 250 ms budget.",
        "Evaluator — 93 DEV checks passed. No independent evaluation.",
        "OD-086 — held exercises produced no new outcome. Independent support and unrelated practice survived.",
        "OD-087 — an inference needs a checked rule. An alternative proof preserved the answer and exercises.",
        "OD-088 — three definitions survived two transfers. A missing claim returned 400 before any insert.",
        "Native workspaces — both bundled packages loaded. Reopening and refusing replacement preserved both.",
        "OD-089 — only confirmed steps remain. An earlier lesson cannot reinstate withdrawn exercises.",
        "OD-090 — 13 concepts lacked probes and four had partial results. Only two had both measurements.",
        "Proof recovery — 41 passed. First read FAIL on both graph families. An unrooted cycle yielded a report.",
        "OD-091 — only later attempts on the same concept count. Six upgrades kept 19 outcomes and 27 transitions.",
        "OD-092 — six policy comparisons use only shared measured concepts. Empty means stay absent.",
        f"Full core on {comparison['coreTree'][:8]} — {full['pass']} passed and {full['skips']} skipped. Separate reruns stay separate.",
        "Original skips — 163 passed later, 2 negative controls failed, 8 archived methods.",
    ]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--retained", type=Path, help="also check local logs/*.rc and xml/<run>/TEST-*.xml")
    args = parser.parse_args()
    try:
        print(*review(args.retained), sep="\n")
    except (OSError, sqlite3.Error, ET.ParseError, ValueError, KeyError, IndexError, TypeError, csv.Error) as exc:
        sys.exit(f"Evidence check failed — {exc}")
