import csv
import hashlib
import json
import sqlite3
import tempfile
import unittest
from pathlib import Path

from scripts import check_cdp_evidence as evidence


class EvidenceTest(unittest.TestCase):
    def test_retained_replay_must_match_the_report_and_the_claims(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root) / "plain"
            (folder / "reports").mkdir(parents=True)
            file = folder / "reports" / "report.md"
            reason = "A required premise lost its support."
            file.write_text(reason, encoding="utf-8")
            row = {"mode": "plain", "view": "current-replay", "disposition": "ABSTAINED",
                   "claims": [], "explained": True}
            replay = {"artifactName": file.name, "sha256": hashlib.sha256(file.read_bytes()).hexdigest(),
                      "disposition": "REPLAYED", "epistemicDisposition": "ABSTAINED",
                      "evidence": [], "limitations": [reason]}
            response = folder / "current-replay.json"
            response.write_text(json.dumps(replay), encoding="utf-8")
            evidence.check_report_files(Path(root), [row])
            for edit, message in (({"disposition": "WRITTEN"}, "response changed"),
                                  ({"evidence": [{"claimId": "target"}]}, "response changed"),
                                  ({"limitations": []}, "withdrawn evidence"),
                                  ({"artifactName": "../report.md"}, "file changed")):
                with self.subTest(edit=edit):
                    response.write_text(json.dumps({**replay, **edit}), encoding="utf-8")
                    with self.assertRaisesRegex(ValueError, message):
                        evidence.check_report_files(Path(root), [row])
            response.write_text(json.dumps(replay), encoding="utf-8")
            file.write_text(reason + " violet signal", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "file changed"):
                evidence.check_report_files(Path(root), [row])
            replay["sha256"] = hashlib.sha256(file.read_bytes()).hexdigest()
            response.write_text(json.dumps(replay), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "withdrawn evidence"):
                evidence.check_report_files(Path(root), [row])

    def test_joint_reading_requires_precise_source_and_disclosure(self):
        for phase, mode, change, message in (
            ("before", "joint", {"sourceListed": True}, "attribution"),
            ("intermediate", "joint", {"fileNotice": 0}, "disclosure"),
            ("after", "joint", {"responseNotice": 0}, "disclosure"),
            ("after", "joint", {"fileNotice": 2}, "disclosure"),
            ("after", "reference", {"fileNotice": 1, "responseNotice": 1}, "disclosure"),
            ("after", "reference", {"sourceTitles": ["other", None]}, "attribution"),
            ("after", "corrected", {"fileClaim": True}, "learned evidence"),
            ("after", "unrelated", {"claims": ["sibling", "root"]}, "learned evidence"),
        ):
            with self.subTest(phase=phase, mode=mode, change=change):
                rows = self.read("cdp-native/withdrawal.json")["joint"]
                row = next(r for r in rows[phase] if r["mode"] == mode and r["view"] == "current-replay")
                row.update(change)
                with self.assertRaisesRegex(ValueError, message):
                    evidence.check_joint_reports(rows)

    def test_correction_preserves_alternatives_and_its_negative_controls(self):
        earlier = self.read("cdp-native/service-verification.json")
        for change, message in (
            (lambda d: d["withdrawal"]["after"].pop(), "incomplete native correction"),
            (lambda d: d["withdrawal"]["after"][2].update(explained=False), "proof withdrawal"),
            (lambda d: d["withdrawal"]["after"][-1].update(claims=[]), "proof withdrawal"),
            (lambda d: d["withdrawal"]["before"][0].update(digestMatched=False), "proof withdrawal"),
            (lambda d: d["focused"]["checkedRed"].update(exit=0), "withdrawal probes"),
            (lambda d: d["focused"]["referenceRed"].update(failed=[]), "withdrawal probes"),
            (lambda d: d["runs"]["confirm40"].update(skips=0), "core or native"),
            (lambda d: d["binaries"].update(quarkus39=d["binaries"]["quarkus38"]), "native image"),
            (lambda d: d["imageCoreTrees"].update({"39": d["imageCoreTrees"]["38"]}), "source trees"),
            (lambda d: d["beforeControlIsolation"].update(failures=0), "original closure failure"),
            (lambda d: d.update(productionTree=""), "source trees"),
            (lambda d: d["focused"]["closureRed40"].update(exit=0), "withdrawal probes"),
            (lambda d: d["focused"]["historicalRed40"].update(failed=["other"]), "wrong closure control"),
            (lambda d: d["diagnostics"].pop("matrix-core"), "diagnostics files"),
            (lambda d: d["runs"]["confirm40"]["gradle"].update(tests=0), "core or native"),
            (lambda d: d["runs"].pop("clitests39-nativeBinaryTest"), "core or native"),
            (lambda d: d["priorSha256"].popitem(), "promotion sources"),
        ):
            with self.subTest(message=message):
                current = self.read("cdp-native/withdrawal.json")
                change(current)
                with self.assertRaisesRegex(ValueError, message):
                    evidence.check_withdrawal(current, earlier)

    def test_native_dashboard_and_startup_are_checked_against_the_previous_image(self):
        previous = self.read("cdp-native/verification.json")
        for change, message in (
            (lambda d: d["sourceSha256"].popitem(), "incomplete service sources"),
            (lambda d: d["cache"]["before"]["runs"][6].update(attempts=0), "missing original startup failure"),
            (lambda d: d["cache"]["after"]["runs"][0].update(attempts=1), "unexpected download"),
            (lambda d: d["cache"]["after"]["runs"][3].update(exposed=True), "unexpected download"),
            (lambda d: d["cache"]["after"]["runs"][7].update(attempts=1), "unexpected download"),
            (lambda d: d["cache"]["after"].update(binary=previous["binaries"]["quarkus"]), "startup trials"),
            (lambda d: d["dashboard"]["before"].update(serverErrors=0), "dashboard status"),
            (lambda d: d["dashboard"]["after"].update(blocked=False), "browser recovery"),
            (lambda d: d["dashboard"]["after"].update(metrics=[200, 200]), "dashboard status"),
            (lambda d: d["runs"]["confirm34"].update(exit=1), "incomplete service"),
            (lambda d: d["runs"]["confirm34"]["gradle"].update(skips=0), "unexpected core delta"),
        ):
            with self.subTest(message=message):
                current = self.read("cdp-native/service-verification.json")
                change(current)
                with self.assertRaisesRegex(ValueError, message):
                    evidence.check_service(current, previous)

    def test_verified_runs_require_a_clean_exit_and_distinct_skip_evidence(self):
        cases, reports = self.verification_inputs()
        for change, message in (
            (lambda d: d["runs"]["onnx20"].update(exit=124), "incomplete run"),
            (lambda d: d["additional"].pop(), "conditional cases"),
            (lambda d: d["additional"][0].update(passedIn="confirm29"), "wrong conditional run"),
            (lambda d: d["repair"]["before"].update(failures=0), "missing concurrency failure"),
            (lambda d: d["repair"]["reruns"]["reactFault29"].update(failures=0), "concurrency control"),
            (lambda d: d["workbench"].update(status=404), "wrong workbench"),
            (lambda d: d["workbench"]["page29"].update(failures=0), "workbench outcome"),
            (lambda d: d["privateRoot"].update(failed=[]), "directory controls"),
            (lambda d: d["chain"][2].update(layers=1), "conflict or recovery"),
            (lambda d: d["runs"]["confirm29"]["gradle"].update(skips=0), "XML and Gradle"),
            (lambda d: d["nativeReports"][0].update(status=500), "native report outcomes"),
        ):
            with self.subTest(message=message):
                data = self.read("cdp-native/verification.json")
                change(data)
                with self.assertRaisesRegex(ValueError, message):
                    evidence.check_verification(data, cases, reports)

    def verification_inputs(self):
        with (evidence.EVIDENCE / "cdp-native/reconciliation.csv").open(encoding="utf-8", newline="") as f:
            return list(csv.DictReader(f)), self.read("cdp-native/native-report.json")["after"]["requests"]

    def test_retained_junit_checks_content_identity_and_totals(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            content = (b'<testsuite name="Suite" tests="1" failures="0" errors="0" skipped="0">'
                       b'<testcase name="method()"/></testsuite>')
            report = root / "TEST-Suite.xml"
            report.write_bytes(content)
            line = f"{hashlib.sha256(content).hexdigest()}  TEST-Suite.xml\n"
            row = {"files": 1, "pass": 1, "errors": 0, "failures": 0, "skips": 0,
                   "xmlManifest": hashlib.sha256(line.encode()).hexdigest()}
            self.assertEqual(evidence.check_xml(root, row), {"Suite#method()": ["pass"]})
            report.write_bytes(content.replace(b"method", b"replacement"))
            with self.assertRaisesRegex(ValueError, "manifest changed"):
                evidence.check_xml(root, row)
            report.write_bytes(content.replace(b"/>", b"><skipped/></testcase>"))
            with self.assertRaisesRegex(ValueError, "counters disagree"):
                evidence.check_xml(root, row)


    def test_only_legacy_array_identity_is_normalized(self):
        key = "io.matrix.rag.RecallAtKPropertyTest#query[4] queryVector=[J@00aa, relevantIds=[doc_01]"
        changed = key.replace("00aa", "ff51")
        first = evidence.legacy_case_names({key: ["pass"]})
        self.assertEqual(first, evidence.legacy_case_names({changed: ["pass"]}))
        self.assertNotEqual(first, evidence.legacy_case_names({changed.replace("doc_01", "doc_03"): ["pass"]}))
        with self.assertRaisesRegex(ValueError, "ambiguous legacy"):
            evidence.legacy_case_names({key: ["pass"], changed: ["pass"]})
    def test_local_startup_preserves_previous_training_grants_and_requires_the_new_controls(self):
        prior = self.read("cdp-native/training-startup.json")["sources"]
        data = self.read("cdp-native/startup-cache.json")
        data["startupGreen34"]["skips"] = 1
        with self.assertRaisesRegex(ValueError, "incomplete startup"):
            evidence.check_fetch_policy(data, prior)
        data["prior"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "missing prior startup"):
            evidence.check_fetch_policy(data, prior)

    def read(self, name):
        return json.loads((evidence.EVIDENCE / name).read_text(encoding="utf-8"))

    def test_chat_cannot_relabel_errors_or_drop_the_native_run(self):
        historical = self.read("cdp-native/sentiment.json")
        for field, value in (("topic", "chat"), ("failureStatus", 200), ("assistantRecordsOnFailure", 1),
                             ("automaticResets", 1)):
            current = self.read("cdp-native/response-source.json")
            current["after"][field] = value
            with self.assertRaisesRegex(ValueError, "unsafe recovery"):
                evidence.check_response_source(historical, current)
        current = self.read("cdp-native/response-source.json")
        current["runs"]["smoke25"]["exit"] = 1
        with self.assertRaisesRegex(ValueError, "incomplete chat evidence"):
            evidence.check_response_source(historical, current)
        current["previousSha256"].clear()
        with self.assertRaisesRegex(ValueError, "broken source history"):
            evidence.check_response_source(historical, current)

    def test_native_controls_cover_both_revisions(self):
        test = "matrix-core/src/test/java/io/matrix/MatrixIT.java"
        original = self.read("cdp-native/native-report.json")
        current = self.read("cdp-native/sentiment.json")
        original["after"]["sourceSha256"][test] = current["sourceSha256"].pop(test)
        with self.assertRaisesRegex(ValueError, "historical native controls"):
            evidence.check_proof_reports(original)
        with self.assertRaisesRegex(ValueError, "current native controls"):
            evidence.check_sentiment(current)

    def test_proof_report_requires_an_explanation_and_the_independent_path(self):
        for mode, field, value in (("repeated", "explained", False), ("alternate", "claims", [])):
            data = self.read("cdp-native/native-report.json")
            row = next(r for r in data["after"]["requests"] if r["mode"] == mode and r["view"] == "current")
            row[field] = value
            with self.assertRaisesRegex(ValueError, "unsupported dependency|lost complete proof"):
                evidence.check_proof_reports(data)

    def test_preserve_the_unstable_route_and_each_independent_run(self):
        for field in ("before", "replications", "xml"):
            with self.subTest(field=field):
                data = self.read("cdp-native/admission.json")
                if field == "before":
                    data[field][-1]["methods"] = data[field][0]["methods"]
                elif field == "replications":
                    data[field][-1]["selectionSha256"] = "0" * 64
                else:
                    data[field]["route18"]["skipped"] = 1
                with self.assertRaises(ValueError):
                    evidence.check_admission(data)

    def test_retained_history_is_not_permission_to_learn_from_every_episode(self):
        data = self.read("cdp-native/admission.json")
        data["runs"][0]["admitted"] = data["runs"][1]["admitted"]
        with self.assertRaisesRegex(ValueError, "observation substitution"):
            evidence.check_admission(data)

    def test_unprimed_replay_must_not_receive_credit(self):
        data = self.read("cdp-native/admission.json")
        cold = next(a for a in data["runs"] if a["mode"] == "REPLAY_COLD")
        cold["rows"][0]["grounded"] = True
        with self.assertRaisesRegex(ValueError, "unprimed replay credited"):
            evidence.check_admission(data)

    def test_same_cases_and_actual_method_are_required(self):
        for field, value in (("caseId", "H2-A01"), ("methodId", "report.journey.replay.v1")):
            data = self.read("cdp-native/admission.json")
            data["runs"][0]["rows"][0][field] = value
            with self.assertRaisesRegex(ValueError, "mismatched novel cases|wrong method"):
                evidence.check_admission(data)

    def test_missing_input_and_process_failure_cannot_be_successes(self):
        for column, value in (("absent", "pass"), ("present", "skips"), ("run", "onnx20")):
            data = self.read("cdp-native/imports.json")
            data["conditional"][0][column] = value
            with self.assertRaisesRegex(ValueError, "fixture case|provisioned run"):
                evidence.check_imports(data)
        data = self.read("cdp-native/imports.json")
        data["runs"]["onnx20"]["exit"] = 137
        with self.assertRaisesRegex(ValueError, "incomplete import run"):
            evidence.check_imports(data)

    def test_duplicate_models_partial_projection_and_unsupported_gpu_claim(self):
        data = self.read("cdp-native/imports.json")
        data["conditional"][1] = data["conditional"][0]
        with self.assertRaisesRegex(ValueError, "duplicate case"):
            evidence.check_imports(data)
        data = self.read("cdp-native/imports.json")
        data["projection"]["slices"] -= 1
        with self.assertRaisesRegex(ValueError, "incomplete projection"):
            evidence.check_imports(data)
        data = self.read("cdp-native/imports.json")
        data["cuda"] = "accelerated"
        with self.assertRaisesRegex(ValueError, "unsupported GPU claim"):
            evidence.check_imports(data)

    def test_import_replacement_cannot_erase_the_original_or_credit_aborts(self):
        imports = self.read("cdp-native/imports.json")
        revision = self.read("cdp-native/revision-boundaries.json")
        startup = self.read("cdp-native/training-startup.json")
        chain = self.read("cdp-native/chain-and-cli.json")
        chain["prior"].popitem()
        with self.assertRaisesRegex(ValueError, "original import evidence"):
            evidence.check_boundaries(imports, chain, revision, startup)
        chain = self.read("cdp-native/chain-and-cli.json")
        chain["runs"]["chainFinal"]["classes"]["FullChainLoaderIT"] = {"pass": 1}
        with self.assertRaisesRegex(ValueError, "chainFinal"):
            evidence.check_boundaries(imports, chain, revision, startup)
        revision["after"]["skipped"] = 1
        with self.assertRaisesRegex(ValueError, "workspace transfer"):
            evidence.check_boundaries(imports, self.read("cdp-native/chain-and-cli.json"), revision, startup)

    def test_the_failed_image_cannot_substitute_for_a_rebuild(self):
        startup = self.read("cdp-native/training-startup.json")
        startup["after"]["image"] = startup["before"]["image"]
        with self.assertRaisesRegex(ValueError, "native permission"):
            evidence.check_boundaries(self.read("cdp-native/imports.json"),
                                      self.read("cdp-native/chain-and-cli.json"),
                                      self.read("cdp-native/revision-boundaries.json"), startup)

    def test_parity_is_neither_a_sentiment_label_nor_independent_validation(self):
        for key, value in (("sentiment", "positive"), ("approval", "CERTIFIED"), ("parityMatches", 65535)):
            data = self.read("cdp-native/sentiment.json")
            data[key] = value
            with self.assertRaisesRegex(ValueError, "certify sentiment|parity audit"):
                evidence.check_sentiment(data)

    def test_correction_requires_the_body_and_the_citation_to_agree_after_restart(self):
        for key, value in (("earlierExplanationInAnswer", True), ("originalReportUnchanged", False),
                           ("forcedOldProcedure", 201), ("activeCitations", 1), ("referenceDigestMatched", False)):
            data = self.read("cdp-native/claim-corrections.json")
            row = next(r for r in data["observations"] if r["change"] == "unrelated" and r["phase"] == "reopened")
            row[key] = value
            with self.assertRaisesRegex(ValueError, "unsupported explanation"):
                evidence.check_corrections(data)
        data["observations"].pop()
        with self.assertRaisesRegex(ValueError, "incomplete correction"):
            evidence.check_corrections(data)

    def test_pending_assessment_blocks_learning_and_preserves_native_history(self):
        for path, value, reason in (
            (("after", "pendingStatus"), 200, "unsafe import"),
            (("runs", "pairGreen3", "skipped"), 1, "missing assessment controls"),
            (("after", "corrections", 3, "oldInAnswer"), True, "stale answer"),
            (("after", "corrections", 2, "history"), False, "history"),
        ):
            data = self.read("cdp-native/assessment-recovery.json")
            target = data
            for part in path[:-1]:
                target = target[part]
            target[path[-1]] = value
            with self.assertRaisesRegex(ValueError, reason):
                evidence.check_assessment(data)

    def test_native_observation_replay_needs_the_same_episode_and_a_conflict(self):
        for index, change, reason in (
            (3, {"sameEpisode": False}, "did not replay"),
            (4, {"status": 500}, "did not replay"),
            (5, {"status": 200}, "lost payload conflict"),
        ):
            data = self.read("cdp-native/observation-replay.json")
            data["after"]["switch"][index].update(change)
            with self.assertRaisesRegex(ValueError, reason):
                evidence.check_observations(data)
        data = self.read("cdp-native/observation-replay.json")
        data["after"]["streamTrace"] = True
        with self.assertRaisesRegex(ValueError, "chat trace"):
            evidence.check_observations(data)

    def test_probe_sensitivity_rejects_an_unexercised_class_or_an_unchanged_measurement(self):
        data = self.read("cdp-native/probe-sensitivity.json")
        row = data["perturbed"]["failures"].pop()
        with self.assertRaisesRegex(ValueError, "incomplete probe"):
            evidence.check_probe_sensitivity(data)
        row["perturbed"] = row["original"]
        data["perturbed"]["failures"].append(row)
        with self.assertRaisesRegex(ValueError, "observation change"):
            evidence.check_probe_sensitivity(data)

    def test_probe_coverage_requires_each_runnable_method_once_and_preserves_the_miss(self):
        data = self.read("cdp-native/probe-sensitivity.json")
        data["prior"]["runs"]["sensitivity29extra"]["failures"] = 41
        with self.assertRaisesRegex(ValueError, "unmatched probe"):
            evidence.check_probe_sensitivity(data)
        data = self.read("cdp-native/probe-sensitivity.json")
        data["perturbed"]["failures"][-1] = data["perturbed"]["failures"][-2]
        with self.assertRaisesRegex(ValueError, "incomplete probe"):
            evidence.check_probe_sensitivity(data)

    def test_a_report_key_cannot_replay_different_content(self):
        observations = self.read("cdp-native/observation-replay.json")
        for variant in ("level", "workspace", "reportName", "question"):
            data = self.read("cdp-native/report-key.json")
            row = next(row for row in data["controls"] if row["change"] == variant)
            row.update(status=200, sameDigest=True, disposition="REPLAYED")
            with self.assertRaisesRegex(ValueError, "stale replay"):
                evidence.check_report_key(data, observations)
        data = self.read("cdp-native/report-key.json")
        data["controls"][-1]["originalIntact"] = False
        with self.assertRaisesRegex(ValueError, "changed original"):
            evidence.check_report_key(data, observations)

    def test_dev_replay_cannot_hide_a_substitution_or_claim_an_independent_result(self):
        folder = evidence.EVIDENCE / "cdp-native"
        previous = json.loads((folder / "withdrawal.json").read_text())
        for key, value in (("independent", True), ("sealed", True), ("originals", {}),
                           ("priorSha256", {}), ("rows", 35), ("focused", {}), ("format", "legacy")):
            data = json.loads((folder / "evaluator.json").read_text())
            data[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                evidence.check_evaluator(data, previous)
        for group, key in (("run", "skips"), ("substitutions", "acceptedAfter"), ("pilot", "pins")):
            data = json.loads((folder / "evaluator.json").read_text())
            data[group][key] = 1
            with self.subTest(group=group), self.assertRaises(ValueError):
                evidence.check_evaluator(data, previous)

    def test_first_request_keeps_both_refusals_and_the_unmatched_paragraphs(self):
        for key, value in (("sealed", True), ("independent", True), ("budget", {}), ("cells", [])):
            data = self.read("cdp-native/isolated-h2.json")
            data[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                evidence.check_isolated_h2(data)
        for index, field, value in ((0, "id", "H2-A09"), (1, "http", 200), (2, "action", "WRITTEN"),
                                    (3, "digest", "0" * 64), (4, "threadNanos", -1),
                                    (5, "withoutExactCitation", 0), (5, "method", "report.journey.reference.v1")):
            data = self.read("cdp-native/isolated-h2.json")
            data["cells"][index][data["columns"].index(field)] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                evidence.check_isolated_h2(data)

    def test_locations_require_the_original_source_and_literal_bounds(self):
        isolated = self.read("cdp-native/isolated-h2.json")
        for index, value in ((1, "src-dd0fc3d"), (2, -1), (3, 569.0), (4, 416), (5, 482)):
            with self.subTest(index=index):
                data = self.read("cdp-native/h2-locations.json")
                data["locations"][0][index] = value
                with self.assertRaises(ValueError):
                    evidence.check_h2_locations(data, isolated)

    def test_location_summary_cannot_obscure_substitutions_with_the_same_totals(self):
        isolated = self.read("cdp-native/isolated-h2.json")
        for field in ("interval", "citation", "workspace", "independent", "skips"):
            with self.subTest(field=field):
                data = self.read("cdp-native/h2-locations.json")
                if field == "interval":
                    data["locations"][0][2] += 1
                elif field == "citation":
                    refs = next(row for row in data["citationsByCell"] if len(row) > 1)
                    refs.reverse()
                elif field == "skips":
                    data["run"]["skips"] = 1
                else:
                    data[field] = True
                with self.assertRaises(ValueError):
                    evidence.check_h2_locations(data, isolated)

    def test_an_unsupported_inference_cannot_reappear_in_replay_or_practice(self):
        for mode, section, key, value in ((0, 0, "claims", ["target"]), (1, 1, "explained", False),
                                          (0, 2, "disposition", "ANSWERED"), (1, None, "writes", 1),
                                          (2, None, "status", [400] * 6)):
            data = self.read("cdp-native/inference.json")
            row = data["quarkus47"]["observed"][mode]
            if section is not None:
                row = row["reports"][section]
            row[key] = value
            with self.subTest(mode=mode, section=section, key=key), self.assertRaises(ValueError):
                evidence.check_inference_http(data)

    def test_rule_controls_preserve_prior_failures_and_full_case_identity(self):
        practice = self.read("cdp-native/practice.json")
        launch = self.read("cdp-native/launch.json")
        for change in ("new skip", "lost comparison", "missing failure", "wrong transition"):
            data = self.read("cdp-native/inference.json")
            if change == "new skip":
                data["full"]["skips"] += 1
            elif change == "lost comparison":
                data["added"][0]["case"] = data["added"][1]["case"]
            elif change == "wrong transition":
                data["priorSha256"].clear()
            else:
                data["focused"]["revalidationRed"]["failed"].clear()
            with self.subTest(change=change), self.assertRaises(ValueError):
                evidence.check_inference(data, practice, launch)

    def test_practice_rejects_stale_writes_and_requires_other_proofs_to_work(self):
        for row, key, value in ((0, "writes", 1), (1, "listTarget", 6), (2, "status", [400] * 6),
                                (0, "stableStatus", 500), (1, "finalWrites", 2)):
            data = self.read("cdp-native/practice.json")
            data["images"]["quarkus45"]["assessments"][row][key] = value
            with self.subTest(row=row, field=key), self.assertRaisesRegex(ValueError, "response or persistence"):
                evidence.check_assessment_requests(data["images"])

    def test_full_comparison_cannot_absorb_a_missing_case_or_a_new_skip(self):
        baseline = self.read("cdp-native/withdrawal.json")
        launch = self.read("cdp-native/launch.json")
        for key, value in (("added", []), ("changes", {"missing": ["control"], "unexpected": []})):
            full = self.read("cdp-native/practice.json")["full"]
            full[key] = value
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, "unreconciled"):
                evidence.check_full_comparison(full, baseline, launch, None)
        full = self.read("cdp-native/practice.json")["full"]
        full["added"][0]["result"] = "skips"
        with self.assertRaisesRegex(ValueError, "unreconciled"):
            evidence.check_full_comparison(full, baseline, launch, None)

    def test_practice_preserves_the_sources_of_prior_measurements(self):
        data = self.read("cdp-native/practice.json")
        for name, digest in data["sourceSha256"].items():
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, "practice history"):
                evidence.after_practice({name: digest}, name)

    def test_launch_estimate_is_advisory_and_is_not_a_measurement(self):
        for key, value in (("syntheticLedger", False), ("wallTimeOverrunMeasured", True),
                           ("repetitions", 2), ("sourceSha256", {})):
            data = self.read("cdp-native/launch.json")
            data[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                evidence.check_launch(data)
        for row, col, replacement in [(1, 5, "1"), (2, 5, "0"), (2, 4, "1"), (2, 2, "COMPLETED")]:
            data = self.read("cdp-native/launch.json")
            data["profiles"][row][col] = replacement
            with self.subTest(row=row, col=col), self.assertRaises(ValueError):
                evidence.check_launch(data)
        data = self.read("cdp-native/admission.json")
        name = "matrix-core/src/main/java/io/matrix/cognitive/algorithms/AlgorithmSelector.java"
        data["sourceSha256"][name] = self.read("cdp-native/launch.json")["sourceSha256"][name]
        with self.assertRaisesRegex(ValueError, "selector admission history changed"):
            evidence.check_admission(data)

    def test_document_transfer_keeps_both_failed_builds_and_the_conditional_skip(self):
        prior = self.read("cdp-native/inference.json")
        for change, reason in (
            (lambda d: d["priorSha256"].clear(), "transfer sources"),
            (lambda d: d["focused"]["previous"].update(errors=0), "transfer comparison"),
            (lambda d: d["focused"]["nativeRed"].update(exit=0), "transfer comparison"),
            (lambda d: d["runs"].pop("confirm52"), "missing transfer run"),
            (lambda d: d["runs"]["confirm53"].update(skips=195, **{"pass": 10422}), "transfer totals"),
            (lambda d: d["runs"]["smoke53"].update(exit=1), "transfer totals"),
            (lambda d: d["added"].pop(), "transfer cases"),
        ):
            data = self.read("cdp-native/document-transfer.json")
            change(data)
            with self.subTest(reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_document_transfer(data, prior)

    def test_committed_transfer_requires_a_receipt_and_replayable_observation(self):
        prior = self.read("cdp-native/inference.json")
        for build, change, reason in (
            ("47", lambda r: r["calls"][-1].__setitem__(1, 200), "transfer observation"),
            ("52", lambda r: r["rows"]["receiver"].clear(), "transfer observation"),
            ("53", lambda r: r["calls"][3].__setitem__(1, 500), "transfer observation"),
            ("53", lambda r: r["calls"][8].__setitem__(1, 200), "transfer observation"),
            ("53", lambda r: r["sourceIds"].update(receiver=r["sourceIds"]["sender"]), "transfer observation"),
            ("53", lambda r: r.update(stable=False), "receiver evidence"),
            ("53", lambda r: r["reports"][1].__setitem__(2, 0), "receiver evidence"),
            ("53", lambda r: r["reports"][2].__setitem__(3, r["reports"][0][3]), "receiver evidence"),
        ):
            data = self.read("cdp-native/document-transfer.json")
            change(data["images"][build])
            with self.subTest(build=build, reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_transfer_receipts(data, prior)

    def test_transferred_proofs_preserve_local_practice_and_isolate_history(self):
        prior = self.read("cdp-native/inference.json")
        for mode, change in (
            ("missing", {"questions": 6}), ("dependent", {"writes": 7}), ("alternate", {"questions": 0}),
            ("alternate", {"oldIdsRejected": 5}), ("missing", {"original": 0}), ("dependent", {"other": 0}),
        ):
            data = self.read("cdp-native/document-transfer.json")
            evidence.index(data["proofs"], "mode")[mode].update(change)
            with self.subTest(mode=mode, change=change), self.assertRaisesRegex(ValueError, "learner history"):
                evidence.check_transfer_receipts(data, prior)
        data = self.read("cdp-native/document-transfer.json")
        data["proofRuns"] = 1
        with self.assertRaisesRegex(ValueError, "proof control"):
            evidence.check_transfer_receipts(data, prior)

    def test_definition_reader_rejects_misbound_or_searchable_copies(self):
        with tempfile.TemporaryDirectory() as root:
            path = Path(root) / "transfer.sqlite"
            database = sqlite3.connect(path)
            self.addCleanup(database.close)
            database.executescript("""
                CREATE TABLE workspace(id);
                CREATE TABLE source(id, workspace_id, content_hash);
                CREATE TABLE concept(id, workspace_id, name, definition);
                CREATE TABLE claim(id, workspace_id, concept_id, proposition, introduced_by_source_id);
                CREATE TABLE evidence(workspace_id, claim_id, source_id, excerpt, relation);
                CREATE TABLE concept_definition(workspace_id, concept_id, source_id, claim_id, definition,
                                                start_offset, end_offset, extraction_method, recorded_at);
            """)
            for w in ("sender", "receiver", "next"):
                c, s, a = ("c-" + w, "s-" + w, "a-" + w)
                database.execute("INSERT INTO workspace VALUES (?)", (w,))
                database.execute("INSERT INTO source VALUES (?, ?, 'digest')", (s, w))
                database.execute("INSERT INTO concept VALUES (?, ?, 'name', NULL)", (c, w))
                database.execute("INSERT INTO claim VALUES (?, ?, ?, 'sentence', ?)", (a, w, c, s))
                database.execute("INSERT INTO evidence VALUES (?, ?, ?, 'sentence', 'SUPPORTS')", (w, a, s))
                database.execute("INSERT INTO concept_definition VALUES (?, ?, ?, ?, 'sentence', 0, 8, 'rule', 'at')",
                                 (w, c, s, a))
            database.commit()
            row = {"invalidRows": [0] * 5, "definitions": [1] * 3}
            evidence.check_definition_store(path, row)
            for sql, message in (
                ("INSERT INTO workspace VALUES ('incomplete')", "wrong rows"),
                ("UPDATE evidence SET source_id='s-sender' WHERE workspace_id='next'", "unresolved definition"),
                ("UPDATE concept SET definition='sentence' WHERE workspace_id='receiver'", "entered search"),
                ("UPDATE concept_definition SET start_offset=1 WHERE workspace_id='next'", "changed definition"),
                ("UPDATE concept_definition SET recorded_at='later' WHERE workspace_id='receiver'", "changed definition"),
            ):
                with self.subTest(change=sql):
                    with database:
                        database.execute(sql)
                    with self.assertRaisesRegex(ValueError, message):
                        evidence.check_definition_store(path, row)
                    with database:
                        database.execute("DELETE FROM workspace WHERE id='incomplete'")
                        database.execute("UPDATE evidence SET source_id='s-next' WHERE workspace_id='next'")
                        database.execute("UPDATE concept SET definition=NULL")
                        database.execute("UPDATE concept_definition SET start_offset=0, recorded_at='at'")
            database.close()

    def test_definition_provenance_is_independent_of_search(self):
        prior = self.read("cdp-native/document-transfer.json")
        for mode, changed, reason in (
            ("priorA", {"status": 400}, "broken definition"),
            ("priorB", {"definitions": [3, 3, 3]}, "changed definitions"),
            ("finalA", {"invalidRows": [1, 0, 0, 0, 0]}, "broken definition"),
            ("finalB", {"status": 200}, "broken definition"),
            ("finalA", {"definitions": [3, 3, 0]}, "changed definitions"),
            ("finalB", {"searchPopulated": True}, "changed definitions"),
            ("finalB", {"report": "substitution"}, "changed definitions"),
        ):
            data = self.read("cdp-native/definition-transfer.json")
            data["comparisons"][mode].update(changed)
            with self.subTest(mode=mode, change=changed), self.assertRaisesRegex(ValueError, reason):
                evidence.check_definition_receipts(data, prior)

    def test_definition_controls_include_both_orders_and_the_new_core_run(self):
        prior = self.read("cdp-native/document-transfer.json")
        for change, reason in (
            (lambda d: d["preflight"]["reached"].__setitem__(1, True), "definition preflight"),
            (lambda d: d["preflight"]["rows"][1].__setitem__(0, 1), "definition preflight"),
            (lambda d: d["comparisons"].pop("priorB"), "definition comparison"),
            (lambda d: d["documents"].pop(), "definition comparison"),
            (lambda d: d["comparisons"]["finalA"].update(trace=d["comparisons"]["finalB"]["trace"]),
             "definition comparison"),
            (lambda d: d.update(decision="OD-087"), "transfer sources"),
            (lambda d: d["focused"]["previous"].update(errors=0), "definition regression"),
            (lambda d: d.update(runner=prior["images"]["53"]["binary"]), "definition integration"),
            (lambda d: d["smoke54"].update(skips=1), "definition run totals"),
            (lambda d: d.update(confirm54=prior["runs"]["confirm53"]), "definition run totals"),
        ):
            data = self.read("cdp-native/definition-transfer.json")
            change(data)
            with self.subTest(reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_definition_transfer(data, prior)

    def test_bundle_load_requires_both_packages_and_replacement_refusal(self):
        prior = self.read("cdp-native/definition-transfer.json")
        for change, reason in (
            (lambda d: d["former"].update(binary=d["current"]["binary"]), "bundle integration"),
            (lambda d: d["current"]["status"].__setitem__(16, 200), "replacement response"),
            (lambda d: d["current"]["counts"]["logic"].update(derivations=0), "incomplete bundled"),
            (lambda d: d["current"]["counts"]["photosynthesis"].update(revisions=0), "incomplete bundled"),
            (lambda d: d["focused"]["red"].update(failures=0), "bundle regression"),
            (lambda d: d["smoke55"].update(skips=1), "bundle run totals"),
            (lambda d: d["confirm55"].update(skips=prior["confirm54"]["skips"]), "bundle run totals"),
        ):
            data = self.read("cdp-native/bundles.json")
            change(data)
            with self.subTest(reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_bundles(data, prior)

    def test_comparison_needs_shared_measurements_and_equal_weight(self):
        prior = self.read("cdp-native/retention.json")
        for label, field, value, reason in (
            ("logic-1", "mean", [0, 0], "shared retention"),
            ("photosynthesis-3", "common", 0, "shared retention"),
            ("photosynthesis-20", "mean", [0.8714, 1.0], "shared retention"),
            ("photosynthesis-20", "coverage", [[1, 5, 2], [1, 5, 3]], "per-concept coverage"),
        ):
            data = self.read("cdp-native/retention-comparison.json")
            data["comparison"]["summary"][label][field] = value
            with self.subTest(label=label, field=field), self.assertRaisesRegex(ValueError, reason):
                evidence.check_shared_retention(data, prior)
        for field, reason in (("parentCore", "sources"), ("runner", "executable")):
            data = self.read("cdp-native/retention-comparison.json")
            data[field] = prior["runner"]
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, reason):
                evidence.check_shared_retention(data, prior)

    def test_comparison_keeps_the_fixed_cohort_separate(self):
        data = self.read("cdp-native/retention-comparison.json")
        row = next(r for r in data["sensitivity"]["summary"]
                   if r["workspace"] == "photosynthesis" and r["limit"] == 7)
        row["fixed"] = row["means"]
        with self.assertRaisesRegex(ValueError, "fixed cohort"):
            evidence.check_retention_limits(data, None)

    def test_retention_uses_later_attempts_and_preserves_prior_measurements(self):
        early = self.read("cdp-native/teaching.json")
        for change, reason in (
            (lambda d: d["comparison"]["audit"]["cases"]["photosynthesis-20-baseline"].__setitem__(1, 2),
             "retention coverage"),
            (lambda d: d["cases"].pop("failed"), "retention cases"),
            (lambda d: d["cases"]["other"].update(current=["COMPETENCE", 1, 2]), "retention evidence"),
            (lambda d: d["cases"]["failed"].update(current=None), "retention evidence"),
            (lambda d: d["cases"]["later"].update(current=["PRACTICE", 1, 2]), "retention evidence"),
            (lambda d: d["cases"]["reversed"].update(change=["COMPETENCE", "PRACTICE"]), "retention history"),
            (lambda d: d["cases"]["succeeded"].update(previousTransitions=0), "retention history"),
            (lambda d: d["focused"]["red"].update(failures=0), "retention control"),
            (lambda d: d["focused"]["ui-green"].update(fail=1), "retention control"),
            (lambda d: d.update(runner=early["runner"]), "retention image"),
            (lambda d: d["smoke58"].update(skips=1), "retention totals"),
        ):
            data = self.read("cdp-native/retention.json")
            change(data)
            with self.subTest(reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_retention(data, early)

    def test_proof_controls_separate_recovery_from_first_read(self):
        teaching = self.read("cdp-native/teaching.json")
        for change, reason in (
            (lambda d: d["firstRead"].update(verdict="PASS"), "first read"),
            (lambda d: d["graphs"]["PROOF"].update(additionalWithoutSelfLoops=0), "graph count"),
            (lambda d: d["graphs"]["BINARY"].update(supported=648), "graph count"),
            (lambda d: d["roots57"].update(skips=1), "recovery suite"),
            (lambda d: d["witnesses"].pop("anchored"), "proof controls"),
            (lambda d: d["witnesses"]["cycle"].update(answer="ABSTAINED"), "proof observation"),
            (lambda d: d["witnesses"]["survives"].update(items=0), "proof observation"),
            (lambda d: d["witnesses"]["lost"].update(gain=0.8), "proof observation"),
            (lambda d: d["witnesses"]["original"].update(requests=9), "proof observation"),
        ):
            data = self.read("cdp-native/proof-roots.json")
            change(data)
            with self.subTest(reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_proof_roots(data, teaching)

    def test_teaching_keeps_partial_measurements_without_confirming_gain(self):
        prior = self.read("cdp-native/bundles.json")
        for change, reason in (
            (lambda d: d["measurements"].pop(), "missing teaching concept"),
            (lambda d: next(r for r in d["measurements"] if not r["probes"][0]).update(now=[True, False]),
             "credited gain"),
            (lambda d: d["repaired"].update(errors=1), "teaching routes"),
            (lambda d: d["proofs"][0]["runs"][1].update(target=[200, 1, True, None]), "teaching eligibility"),
            (lambda d: d["proofs"][2]["runs"][0].update(items=[200, 0]), "teaching eligibility"),
            (lambda d: d["web"]["final"].update(skipped=1), "teaching UI"),
            (lambda d: d["smoke56"].update(skips=1), "teaching run totals"),
            (lambda d: d["confirm56"].update(skips=prior["confirm55"]["skips"]), "teaching run totals"),
        ):
            data = self.read("cdp-native/teaching.json")
            change(data)
            with self.subTest(reason=reason), self.assertRaisesRegex(ValueError, reason):
                evidence.check_teaching(data, prior)

    def test_checked_in_evidence(self):
        result = "\n".join(evidence.review())
        self.assertIn("Original control 2 remains FAIL", result)
        self.assertIn("Full core on 13df0498 — 10451 passed and 199 skipped", result)

    def test_history_cannot_substitute_for_current_support(self):
        data = self.read("cdp-native/revision.json")
        data[0]["disposition"] = "ANSWERED"
        with self.assertRaisesRegex(ValueError, "unsupported"):
            evidence.check_revision(data)

    def test_unmatched_denominator_and_sealed_claim(self):
        data = self.read("cdp-native/dev-scoring.json")
        data["novel"]["c/served"]["total"] -= 1
        with self.assertRaisesRegex(ValueError, "denominator"):
            evidence.check_transfer(data)
        data["sealed"] = True
        with self.assertRaisesRegex(ValueError, "sealed"):
            evidence.check_transfer(data)

    def test_rejected_probe_cannot_establish_an_epoch_or_escape_accounting(self):
        for field, value in (("epoch_reported", "e2"), ("probes_spent", 5), ("observations", [])):
            with self.subTest(field=field):
                data = self.read("cdp-level2/control-followups.json")
                arms = evidence.index(data["followup"], "control")
                arms["2-WITNESS-STARTUP_SNAPSHOT"][field] = value
                with self.assertRaises(ValueError):
                    evidence.check_change(data)

    def test_grant_records_distinguish_permission_from_execution(self):
        prior = self.read("cdp-level2/control-followups.json")
        for field, value in (("issuer", "PRODUCTION"), ("retainedRows", 6), ("rows", [])):
            data = self.read("cdp-level2/grants.json")
            data[field] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                evidence.check_grants(data, prior)
        for field, value in (("issued", 7), ("permitted", 8), ("occurrences", 8), ("probes_spent", 9),
                             ("refused", 0), ("probed_assignments", [])):
            data = self.read("cdp-level2/grants.json")
            row = next(r for r in data["rows"] if r["control"] == "10-INTERRUPTED-GRANT")
            row[field] = value
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, "unaccounted"):
                evidence.check_grants(data, prior)
        data = self.read("cdp-level2/grants.json")
        data["after"]["overlap"]["second"] = 200
        with self.assertRaisesRegex(ValueError, "reproduction"):
            evidence.check_grants(data, prior)

    def test_grant_regression_preserves_both_failures_and_the_opt_in_control(self):
        prior = self.read("cdp-level2/control-followups.json")
        for tag in ("prior50", "unsafe50"):
            data = self.read("cdp-level2/grants.json")
            data["focused"][tag]["failed"].clear()
            with self.subTest(tag=tag), self.assertRaisesRegex(ValueError, "negative control"):
                evidence.check_grants(data, prior)

    def test_duplicate_seed_and_wrong_baseline(self):
        for field, value in (("matched", 600), ("seed", 43), ("training", 2000)):
            with self.subTest(field=field):
                data = self.read("cdp-level2/exp009b.json")
                data["unseen"][0][field] = value
                data["recheck"]["unseen"][0][field] = value
                with self.assertRaises(ValueError):
                    evidence.check_unseen(data)

    def test_no_source_outside_core_or_unmatched_digest(self):
        for name in ("../other", "matrix-core/src/main/java/io/matrix/cognitive/CognitiveKernel.java"):
            with self.assertRaises(ValueError):
                evidence.check_sources({name: "invalid"})

    def test_disagreement_on_repeat(self):
        data = self.read("cdp-level2/exp009b.json")
        data["recheck"]["unseen"][0]["matched"] += 1
        with self.assertRaisesRegex(ValueError, "repeat"):
            evidence.check_unseen(data)

    def test_database_state_and_order_must_agree_with_health_responses(self):
        for pos, field, value in [(6, "status", 200), (7, "passed", False), (9, "path", "/q/health/live")]:
            with self.subTest(field=field):
                data = self.read("cdp-level2/teacher-verification.json")
                data["postgresql"][pos][field] = value
                with self.assertRaises(ValueError):
                    evidence.check_native(data)
        data = self.read("cdp-level2/teacher-verification.json")
        data["postgresql"][6]["checks"]["Reactive PostgreSQL connections health check"] = "UP"
        with self.assertRaisesRegex(ValueError, "reactive"):
            evidence.check_native(data)
