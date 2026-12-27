package io.matrix.brain.runtime.research;

import io.matrix.brain.runtime.EpisodeQuarantine;
import io.matrix.brain.runtime.EpisodeRole;
import io.matrix.brain.runtime.EpisodicLog.Entry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static io.matrix.brain.runtime.research.OutcomeSignal.Outcome.*;
import static io.matrix.brain.runtime.research.OutcomeSignal.Provenance.*;
import static io.matrix.brain.runtime.research.RepresentationComparison.Representation.MAJORITY_CLASS;
import static org.junit.jupiter.api.Assertions.*;

/** Local fixtures only. The admission decision and the observed answer have separate evidence. */
class LearningOutcomeAuditTest {
    private static final String FACT = "The chamber is cylindrical.";

    @Test
    void excludedTrafficCanContainAnswersAndRefusals(@TempDir Path scratch) throws IOException {
        var log = scratch.resolve("fixture.ndjson");
        Files.createFile(EpisodeQuarantine.defaultLedgerPath(log));
        var entries = List.of(
                new Entry("evaluated", "Shape?", FACT, 0.95, true, List.of(), 1L, EpisodeRole.EVALUATION),
                new Entry("probe", "Shape?", "Marble statues", 0.2, false, List.of(), 2L, EpisodeRole.EXPERIMENT),
                new Entry("denied", "Shape?", "I cannot answer.", 0.8, false, List.of(), 3L, EpisodeRole.SYNTHETIC),
                new Entry("missing", "Shape?", "", 0.1, false, List.of(), 4L, EpisodeRole.EVALUATION));
        Files.write(log, entries.stream().map(Entry::toJson).toList());
        var verifier = new StoreGroundingVerifier(Map.of("fixture", FACT));
        var signals = LearningLabelExperiment.readObservations(log, verifier);
        var expected = List.of(GROUNDED, NOT_GROUNDED, REFUSED, UNKNOWN);
        assertEquals(expected, signals.stream().map(OutcomeSignal::outcome).toList());
        assertEquals(expected, LearningLabelExperiment.verify(signals, verifier).stream()
                .map(OutcomeSignal::outcome).toList());
        assertTrue(signals.stream().allMatch(s -> "EXCLUDED".equals(s.learningDisposition())));
        assertTrue(signals.stream().noneMatch(LearningLabelExperiment::learningEligible));
        var report = LearningLabelExperiment.report(signals, 42L, verifier.factCount());
        assertEquals(1, report.facts().get("refused"));
        assertEquals(1, report.facts().get("unknown"));
        assertEquals(0, report.facts().get("labelled"));
        assertEquals(0, report.facts().get("scratchControls"));
    }

    private static OutcomeSignal signal(String id, OutcomeSignal.Outcome verdict) {
        return new OutcomeSignal(id, "fixture", id, FACT, 0.8, true,
                PREDICTION, VALIDATION, LEARNING, EVALUATION,
                verdict, "fixture", "", "ADMITTED", 0L, 0L, "", false);
    }

    private static RepresentationComparison.Result measure(List<OutcomeSignal> rows, double share) {
        var split = LeakageControlledPartition.byInput(rows, share);
        return RepresentationComparison.measure(MAJORITY_CLASS, rows, split, 42L);
    }

    @Test
    void aPerfectSingleClassScoreHasOnlyOneRecall() {
        var positive = measure(List.of(signal("a", GROUNDED), signal("b", GROUNDED)), 0.5);
        assertEquals(1.0, positive.accuracy());
        assertEquals(1.0, positive.positiveRecall().orElseThrow());
        assertTrue(positive.negativeRecall().isEmpty());
        assertTrue(positive.balancedAccuracy().isEmpty());

        var negative = measure(List.of(signal("a", NOT_GROUNDED), signal("b", NOT_GROUNDED)), 0.5);
        assertEquals(1.0, negative.accuracy());
        assertTrue(negative.positiveRecall().isEmpty());
        assertEquals(1.0, negative.negativeRecall().orElseThrow());
        assertTrue(negative.balancedAccuracy().isEmpty());
    }

    @Test
    void noPredictionsCannotSupplyBalancedAccuracyEvenWithTwoHoldoutClasses() {
        var rows = List.of(signal("a", GROUNDED), signal("b", NOT_GROUNDED));
        assertTrue(measure(rows, 0.0).balancedAccuracy().isEmpty());
        var untrained = measure(rows, 1.0);
        assertEquals(1, untrained.testPositives());
        assertEquals(1, untrained.testNegatives());
        assertTrue(untrained.balancedAccuracy().isEmpty());
    }

    @Test
    void measuredZeroRecallRemainsDistinctFromMissingSupport() {
        var rows = List.of(signal("a", GROUNDED), signal("b", NOT_GROUNDED),
                signal("c", GROUNDED), signal("d", GROUNDED));
        var measured = measure(rows, 0.5);
        assertEquals(1.0, measured.positiveRecall().orElseThrow());
        assertEquals(0.0, measured.negativeRecall().orElseThrow());
        assertEquals(0.5, measured.balancedAccuracy().orElseThrow());
    }
}
