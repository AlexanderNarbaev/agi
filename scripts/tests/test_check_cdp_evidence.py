import json
import unittest

from scripts import check_cdp_evidence as evidence


class EvidenceTest(unittest.TestCase):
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

    def test_checked_in_evidence(self):
        self.assertIn("Original control 2 remains FAIL", "\n".join(evidence.review()))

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
