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
    check_sources(sources)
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
    check_sources(sources)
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
    check_prior_sources(after["sources"], [prefix + "KnowledgeWorkbench.java", prefix + "KnowledgeStore.java"])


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
    check_sources(after["sourceSha256"])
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
    check_assessment(read("cdp-native/assessment-recovery.json"))
    check_observations(read("cdp-native/observation-replay.json"))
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
        "Nine native reports preserved the historical and alternative proofs and verified every digest.",
        "H2 admission changed routing. Both reference and procedure met all five novel cases.",
        "Open DEV comparison — " + transfer + ".",
        "Original control 2 remains FAIL. Separate P3 follow-up reached e2 only with three admissions.",
        f"EXP-009B — {matches}/{unseen} on unseen keys, tied with always predicting false.",
        "Native PostgreSQL — readiness tracked loss and recovery, liveness stayed up.",
        "Local transfer kept historical proofs. The application CLI checked separate permissions.",
        "Archived sentiment table — all 65,536 cells encode odd parity. Sentiment remains unknown.",
        "Models — 14 cases skipped without fixtures and passed in separate provisioned runs.",
        "Original skips — 163 passed later, 2 negative controls failed, 8 archived methods.",
    ]


if __name__ == "__main__":
    try:
        print(*review(), sep="\n")
    except (OSError, ValueError, KeyError, IndexError, TypeError, csv.Error) as exc:
        sys.exit(f"Evidence check failed — {exc}")
