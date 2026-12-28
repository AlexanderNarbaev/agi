package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RetentionFollowupTest {
    private static final String WORKSPACE = "photosynthesis";
    private static final String CONCEPT = "c-photosynthesis-4d4bb673";
    private static final Clock SAME_TIME = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);

    private static AssessmentOutcome trial(String item, String session, boolean correct) {
        return new AssessmentOutcome(item, correct, correct ? 1 : 0, 0.8, "answer", session, 42);
    }

    private LearningState retained(AssessmentOutcome... answers) {
        var snapshot = new KnowledgeImporter().importResource("knowledge/photosynthesis.pack.json");
        var dataset = AssessmentDataset.loadResource("knowledge/photosynthesis.assessment.json", snapshot);
        return new LearningStateEvaluator(dataset.items()).evaluate(CONCEPT, LearningDimension.RETENTION,
                List.of(answers), MasteryCriteria.defaults());
    }

    @Test void oneSessionAndUnavailableKeysCannotSupplyADelayedScore() {
        var early = trial("t-recall-1", "first", true);
        var missing = trial("retired", "later", true);
        for (var state : List.of(retained(early), retained(missing, early), retained(early, missing),
                retained(early, trial("e-recall-1", "first", true)))) {
            assertThat(state.stage()).isEqualTo(LearningStage.UNKNOWN);
            assertThat(state.evidenceItemIds()).isEmpty();
            assertThat(state.note()).containsIgnoringCase("insufficient data");
        }
    }

    @Test void onlyLaterSessionsOnTheSameConceptCountIncludingTheMostRecentFailure() {
        var first = trial("t-recall-1", "z", true);
        var next = trial("e-recall-1", "a", false);
        var last = trial("t-recall-1", "b", true);
        assertThat(retained(first, next).score()).isZero();
        var measured = retained(first, next, trial("t-recall-1", "z", true), last);
        assertThat(measured.score()).isEqualTo(0.5);
        assertThat(measured.evidenceItemIds()).containsExactly("e-recall-1", "t-recall-1");
        assertThat(measured.note()).containsIgnoringCase("later session");
        assertThat(retained(trial("e-recall-1", "1", false), last).score()).isEqualTo(1);
    }

    @Test void firstSessionIsExcludedEvenWhenItSortsLastAndTheClockIsFixed(@TempDir Path folder) {
        String db = folder.resolve("ties.sqlite").toString();
        List<AssessmentOutcome> history;
        List<LearningTransition> transitions;
        var api = new LearningWorkbenchResource();
        try (var w = KnowledgeWorkbench.at(db, SAME_TIME)) {
            api.workbench = w;
            w.loadBundledPackage(WORKSPACE);
            var early = w.assess(WORKSPACE, "t-recall-1",
                    "photosynthesis converts carbon dioxide and water into sugar and oxygen using light", 1, "z");
            assertThat(early.correct()).isTrue();
            assertThat(api.learningState(WORKSPACE).get("retentionPending")).asString()
                    .contains(CONCEPT, "Insufficient data");
            w.assess(WORKSPACE, "t-recall-1", "wrong", 1, "a");
            assertThat(api.learningState(WORKSPACE).get("retentionPending")).asString().doesNotContain(CONCEPT);
            history = w.outcomes(WORKSPACE);
            transitions = w.learningTransitions(WORKSPACE);
            assertThat(history).hasSize(2);
            assertThat(transitions).anyMatch(t -> t.dimension() == LearningDimension.RETENTION);
        }
        try (var w = KnowledgeWorkbench.at(db, SAME_TIME)) {
            var state = w.learningStates(WORKSPACE).stream().filter(x -> x.dimension() == LearningDimension.RETENTION)
                    .findFirst().orElseThrow();
            assertThat(state.evidenceCount()).isOne();
            assertThat(state.score()).isZero();
            assertThat(state.stage()).isEqualTo(LearningStage.EXPLORATION);
            assertThat(w.outcomes(WORKSPACE)).isEqualTo(history);
            assertThat(w.learningTransitions(WORKSPACE)).isEqualTo(transitions);
        }
    }

    @Test void unrelatedSessionsDoNotChangeRetentionOrItsHistory(@TempDir Path dir) {
        try (var w = KnowledgeWorkbench.at(dir.resolve("topics.sqlite").toString(), SAME_TIME)) {
            w.loadBundledPackage(WORKSPACE);
            w.assess(WORKSPACE, "t-recall-1", "wrong", 0.5, "intro");
            w.assess(WORKSPACE, "t-resp-1", "wrong", 0.5, "other");
            assertThat(w.learningStates(WORKSPACE)).noneMatch(s -> s.dimension() == LearningDimension.RETENTION);
            assertThat(w.learningTransitions(WORKSPACE)).noneMatch(t -> t.dimension() == LearningDimension.RETENTION);
            assertThat(w.outcomes(WORKSPACE)).hasSize(2);
        }
    }

    @Test void theInitialSessionCannotSupplyTheMissingVariantOrHeldOutKey() {
        var first = trial("e-recall-1", "begin", true);
        var second = trial("t-recall-1", "later", true);
        assertThat(retained(first, second).stage()).isEqualTo(LearningStage.PRACTICE);
        var measured = retained(first, second, trial("e-recall-1", "later", true));
        assertThat(measured.stage()).isEqualTo(LearningStage.COMPETENCE);
        assertThat(measured.heldOutCount()).isOne();
        assertThat(measured.evidenceCount()).isEqualTo(2);
        assertThat(retained(first, trial("t-recall-1", " ", true)).stage()).isEqualTo(LearningStage.UNKNOWN);
        assertThat(retained(trial("t-recall-1", null, false), second).stage()).isEqualTo(LearningStage.UNKNOWN);
    }
}
