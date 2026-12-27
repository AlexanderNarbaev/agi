package io.matrix.knowledge;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.knowledge.InformationGuidedAcquisition.Policy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static io.matrix.knowledge.AcquisitionForecastReview.Mode.*;
import static io.matrix.knowledge.AcquisitionForecastReview.compare;
import static org.junit.jupiter.api.Assertions.*;

class AcquisitionForecastReviewTest {
    private static AcquisitionEpisode.Outcome offer(String id, double prior, boolean fulfilled) {
        return new AcquisitionEpisode.Outcome(id, "candidate", "", true, 1,
                InformationGuidedAcquisition.predictedDisposition(prior), prior,
                fulfilled ? "FULFILLED" : "REFUSED_CONFLICTING", "", "", "case-" + id,
                fulfilled ? "ELIGIBLE" : "UNRESOLVED", 2, 1, 2, 3, fulfilled ? 4 : -1, fulfilled);
    }

    private static AcquisitionEpisode.Outcome withoutRevision(String id, double prior, String disposition) {
        return new AcquisitionEpisode.Outcome(id, "candidate", "", true, 1,
                InformationGuidedAcquisition.predictedDisposition(prior), prior,
                disposition, "", "", null, "", 2, 1, 2, 3, -1, false);
    }

    @Test
    void executionAndFulfilmentSurviveTheNoRevisionControl(@TempDir Path directory) throws Exception {
        var policy = Policy.SYSTEM_SELECTED_NO_REVISION;
        Path database = directory.resolve("episode.sqlite");
        Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        Path document = Files.writeString(directory.resolve("sample.md"),
                "An amber conduit is a sealed tube for carrying water.\n");
        try (var bench = KnowledgeWorkbench.at(database.toString(), clock)) {
            bench.importDocument("w", document, "sample.md", "en");
            var view = bench.workspace("w");
            var claim = view.claims().getFirst();
            var requirement = new EvidenceRequirement(claim.id(), claim.proposition(),
                    claim.introducedBySourceId(), claim.status(), "required");
            var request = EvidenceAcquisition.forMissingEvidence("w", "procedure",
                    "What is an amber conduit?", "INTERMEDIATE", List.of(requirement));
            try (var store = new CognitiveStore(database)) {
                var outcome = AcquisitionEpisode.run(bench, store, view, request, "first",
                        clock.instant().toString(), policy);
                var replay = AcquisitionEpisode.run(bench, store, view, request, "repeat",
                        clock.instant().toString(), policy);
                assertTrue(outcome.fulfilled(), outcome.reason());
                assertFalse(outcome.revisionApplied());
                assertTrue(outcome.caseId().isEmpty());
                assertEquals(AcquisitionEpisode.ALREADY_DISPOSED, replay.disposition());
                assertEquals(1, store.probeExecutions("w").size());
                assertTrue(store.probeRevisions("w").isEmpty());
                var review = compare(COMMITTED_PRIOR, policy, List.of(), List.of(outcome, replay));
                assertEquals(policy, review.policy());
                assertEquals(1, review.evaluationOffers());
                assertEquals(1, review.excludedEvaluation());
                assertEquals(1, review.calibration().observedFrequency());
            }
        }
    }

    @Test
    void forecastTargetsAreIndependentOfWhetherTheCaseWasRecorded() {
        var noRevision = Policy.SYSTEM_SELECTED_NO_REVISION;
        var fit = List.of(withoutRevision("a", .25, EvidenceAcquisition.FULFILLED),
                withoutRevision("b", .75, EvidenceAcquisition.REFUSED_CONFLICTING));
        var test = List.of(withoutRevision("c", 1, EvidenceAcquisition.FULFILLED),
                withoutRevision("d", 0, EvidenceAcquisition.REFUSED_CONFLICTING));
        var score = compare(COMMITTED_PRIOR, noRevision, fit, test);
        assertEquals(2, score.developmentOffers());
        assertEquals(2, score.evaluationOffers());
        assertEquals(.5, score.calibration().observedFrequency());
        assertEquals(0, score.calibration().brier());
        var revised = compare(COMMITTED_PRIOR, List.of(offer("a", .25, true), offer("b", .75, false)),
                List.of(offer("c", 1, true), offer("d", 0, false)));
        assertEquals(Policy.SYSTEM_SELECTED, revised.policy());
        assertEquals(revised.calibration(), score.calibration());
        assertEquals(.25, compare(DEVELOPMENT_FREQUENCY, noRevision, fit, test).calibration().brier());
        assertNull(compare(ABSTAIN, noRevision, fit, test).calibration());
        assertThrows(IllegalArgumentException.class, () -> compare(ABSTAIN, noRevision, fit, fit));
    }

    @Test
    void anInterruptedRevisionCannotBeRelabelledByMissingEffects() {
        for (boolean fulfilled : List.of(true, false)) {
            var recorded = offer("recorded", .5, fulfilled);
            var absent = withoutRevision("absent", .5, recorded.disposition());
            assertThrows(IllegalArgumentException.class,
                    () -> compare(COMMITTED_PRIOR, List.of(), List.of(absent)));
            assertThrows(IllegalArgumentException.class,
                    () -> compare(COMMITTED_PRIOR, Policy.SYSTEM_SELECTED_NO_REVISION,
                            List.of(recorded), List.of(absent)));
            for (var policy : Policy.values()) {
                var valid = policy == Policy.SYSTEM_SELECTED_NO_REVISION ? absent : recorded;
                assertEquals(1, compare(COMMITTED_PRIOR, policy, List.of(), List.of(valid)).evaluationOffers());
            }
        }
    }

    @Test
    void suppressingRevisionDoesNotExcusePartialEffectsOrMissingAuthorization() {
        var policy = Policy.SYSTEM_SELECTED_NO_REVISION;
        var valid = withoutRevision("stale", .5, EvidenceAcquisition.REFUSED_STALE);
        assertEquals(1, compare(COMMITTED_PRIOR, policy, List.of(), List.of(valid)).evaluationOffers());
        for (var invalid : List.of(
                new AcquisitionEpisode.Outcome("partial", "candidate", "", true, 1,
                        valid.predictedDisposition(), .5, EvidenceAcquisition.REFUSED_CONFLICTING,
                        "", "", "", "UNRESOLVED", 2, 1, 2, 3, -1, false),
                new AcquisitionEpisode.Outcome("unordered", "candidate", "", true, 1,
                        valid.predictedDisposition(), .5, EvidenceAcquisition.FULFILLED,
                        "", "", "", "", 2, 1, 3, 3, -1, false),
                new AcquisitionEpisode.Outcome("revision", "candidate", "", true, 1,
                        valid.predictedDisposition(), .5, EvidenceAcquisition.FULFILLED,
                        "", "", "", "", 2, 1, 2, 3, 4, false))) {
            assertThrows(IllegalArgumentException.class,
                    () -> compare(ABSTAIN, policy, List.of(), List.of(invalid)));
        }
    }

    @Test
    void constantControlDoesNotUseEvaluationAndUnknownIsNotZero() {
        var fit = List.of(offer("1", 1, true), offer("2", .5, false));
        var held = List.of(offer("3", 1, false), offer("4", 0, true));
        assertEquals(1, compare(COMMITTED_PRIOR, fit, held).calibration().brier());
        var control = compare(DEVELOPMENT_FREQUENCY, fit, held);
        assertEquals(.25, control.calibration().brier());
        assertEquals(control, compare(DEVELOPMENT_FREQUENCY, fit.reversed(), held.reversed()));
        assertNull(compare(DEVELOPMENT_FREQUENCY, List.of(), held).calibration());
        assertNull(compare(ABSTAIN, fit, held).calibration());
        assertNull(compare(COMMITTED_PRIOR, fit, List.of()).calibration());
    }

    @Test
    void replaysCannotDoubleTheDenominatorOrCrossThePartition() {
        var first = offer("first", 1, true);
        var replay = new AcquisitionEpisode.Outcome("first", "candidate", "", false, 0, "", 0,
                AcquisitionEpisode.ALREADY_DISPOSED, "", "", null, "", 0, -1, -1, -1, -1, false);
        var scored = compare(COMMITTED_PRIOR, List.of(), List.of(replay, first));
        assertEquals(1, scored.excludedEvaluation());
        assertEquals(1, scored.calibration().count());
        assertThrows(IllegalArgumentException.class, () -> compare(ABSTAIN, List.of(first), List.of(replay)));
        assertThrows(IllegalArgumentException.class, () -> compare(COMMITTED_PRIOR, List.of(), List.of(first, first)));
        assertThrows(IllegalArgumentException.class, () ->
                compare(COMMITTED_PRIOR, List.of(), List.of(offer("missing", Double.NaN, true))));
    }
}
