import json
import unittest

from scripts import check_cdp_evidence as evidence


class EvidenceTest(unittest.TestCase):
    def read(self, name):
        return json.loads((evidence.EVIDENCE / name).read_text(encoding="utf-8"))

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
