package io.matrix.crj.runner;

import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.crj.runner.Crj01LampComparison.*;
import io.matrix.learning.env.EpisodeReport;
import io.matrix.learning.env.EpisodeStep;
import io.matrix.learning.env.ProbePolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.matrix.crj.runner.Crj01LampComparison.Arm.*;
import static io.matrix.crj.runner.Crj01LampComparison.Bound.*;
import static io.matrix.crj.runner.Crj01LampComparison.Subset.*;
import static io.matrix.learning.env.ProbePolicy.*;
import static org.junit.jupiter.api.Assertions.*;

class Crj01LampComparisonTest {
    @TempDir Path scratch;

    // Same explicit time declaration as the DEV runner test. Only the step bound is enforced.
    private static final ComputeBudget BUDGET = new ComputeBudget(30_000L, 30_000L, 0, 0);

    @Test
    void prefixAndBudgetAreCheckedBeforeCreatingAnyTrial() throws IOException {
        for (int n : List.of(0, -1, Crj01DomainBRunner.DEV_EPISODES + 1)) {
            assertThrows(IllegalArgumentException.class, () ->
                    Crj01LampComparison.run(scratch, n, GREEDY, PRECOMMITTED, BUDGET));
        }
        assertThrows(IllegalArgumentException.class, () ->
                new Plan(Crj01DomainBRunner.DEV_EPISODES, GREEDY, PRECOMMITTED, BUDGET));
        assertThrows(IllegalArgumentException.class, () -> Crj01LampComparison.run(
                scratch, 1, EXPLORATORY, PRECOMMITTED, ComputeBudget.unbounded()));
        try (var files = Files.list(scratch)) {
            assertTrue(files.findAny().isEmpty());
        }
    }

    @Test
    void observedQueriesUseIndependentStoresAndSeparateAcquisitionFromAnswering() {
        for (ProbePolicy policy : List.of(GREEDY, EXPLORATORY)) {
            Run run = Crj01LampComparison.run(scratch, 1, policy, PRECOMMITTED, BUDGET);
            assertTrue(run.instrument().agrees());
            Trial trial = run.trials().getFirst();
            assertNull(trial.failure(), trial.failure());
            assertEquals(Crj01DomainBRunner.PRECOMMITTED_SEEDS.getFirst().longValue(), trial.plan().seed());
            assertEquals(List.of(Phase.values()), trial.times().stream().map(Timing::phase).toList());
            assertEquals(List.of(Phase.A_ACQUIRE, Phase.B_RETAIN, Phase.B_VALIDATE, Phase.C_TRAIN),
                    trial.acquisitions().stream().map(Acquisition::phase).toList());
            assertEquals(trial.acquisitions().size(),
                    trial.acquisitions().stream().map(Acquisition::relativeStore).distinct().count());
            int steps = PRECOMMITTED.steps();
            for (Acquisition acquisition : trial.acquisitions()) {
                assertTrue(Files.isRegularFile(scratch.resolve(acquisition.relativeStore())));
                assertEquals(steps, acquisition.executedProbes());
                assertEquals(policy, acquisition.report().probePolicy());
                assertTrue(acquisition.report().learned());
                assertEquals(trial.plan().episodeId(), acquisition.report().episodeId());
            }
            int assignments = run.instrument().assignments();
            for (Arm arm : Arm.values()) {
                assertEquals(new Counts(assignments, assignments, assignments, 0), trial.counts(arm, OBSERVED));
                assertTrue(trial.counts(arm, UNSEEN_IN_EPISODE).correctPerApplicableQuery().isEmpty());
                assertEquals(new Cost(steps, arm == B_REPLAY ? steps : 0, assignments, assignments),
                        trial.cost(arm));
            }
            assertEquals(0, trial.replayValidation().stepsSaved());
            assertNotSame(trial.replayValidation().baseline(), trial.replayValidation().candidate());
            assertEquals((2.0 * steps) / assignments, trial.cost(B_REPLAY).allProbesPerCorrect().orElseThrow());
        }
    }

    @Test
    void anUnseenAssignmentIsNeitherAReplayHitNorASuccessfulTransfer() {
        Run run = Crj01LampComparison.run(scratch, 1, EXPLORATORY, SHORT_DIAGNOSTIC, BUDGET);
        Trial trial = run.trials().getFirst();
        assertNull(trial.failure(), trial.failure());
        int steps = SHORT_DIAGNOSTIC.steps();
        int assignments = run.instrument().assignments();
        for (Arm arm : Arm.values()) {
            assertEquals(new Counts(assignments - steps, 0, 0, arm == A_REFERENCE ? 0 : assignments - steps),
                    trial.counts(arm, UNSEEN_IN_EPISODE));
        }
        assertEquals(List.of(Disposition.DISAGREEMENT, Disposition.CACHE_MISS, Disposition.MODEL_UNSETTLED),
                trial.queries().stream().filter(q -> q.subset() == UNSEEN_IN_EPISODE)
                        .map(Query::disposition).toList());
        assertEquals(new Counts(steps, steps, steps, 0), trial.counts(B_REPLAY, OBSERVED));
        assertTrue(trial.counts(C_SETTLED, OBSERVED).correctPerApplicableQuery().isEmpty());
        assertEquals(new Cost(steps, steps, assignments, steps), trial.cost(B_REPLAY));
        assertEquals(new Cost(steps, 0, assignments, steps), trial.cost(A_REFERENCE));
        assertEquals(new Cost(steps, 0, 0, 0), trial.cost(C_SETTLED));
        assertTrue(trial.cost(C_SETTLED).allProbesPerCorrect().isEmpty());
        assertTrue(trial.acquisitions().stream().allMatch(a -> a.report().terminationReason()
                == EpisodeReport.TerminationReason.STEP_LIMIT_REACHED));
    }

    @Test
    void matchingSummariesCannotSubstituteForTheSameTrajectoryAndIdentity() {
        var run = Crj01LampComparison.run(scratch, 1, GREEDY, PRECOMMITTED, BUDGET);
        var trial = run.trials().getFirst();
        assertNull(trial.failure(), trial.failure());
        EpisodeReport report = trial.replayValidation().baseline();
        for (Plan other : List.of(new Plan(1, GREEDY, PRECOMMITTED, BUDGET),
                new Plan(0, EXPLORATORY, PRECOMMITTED, BUDGET),
                new Plan(0, GREEDY, SHORT_DIAGNOSTIC, BUDGET))) {
            assertThrows(IllegalStateException.class, () ->
                    Crj01LampComparison.requireMatch(other, report, report));
        }
        var changed = new ArrayList<>(report.trajectory());
        EpisodeStep first = changed.getFirst();
        Observation original = first.observation();
        var flipped = new Observation(original.id(), original.input(), !original.lamp(), false,
                original.observedAt());
        changed.set(0, new EpisodeStep(first.index(), first.input(), first.prediction(), flipped,
                first.applied(), first.informationGain()));
        var tampered = new EpisodeReport(report.episodeId(), report.seed(), report.probePolicy(),
                report.terminationReason(), report.steps(), report.finalSurvivors(), report.survivorId(),
                report.utility(), changed, report.timestamp());
        assertThrows(IllegalStateException.class, () ->
                Crj01LampComparison.requireMatch(trial.plan(), report, tampered));
        assertThrows(IllegalStateException.class, () ->
                Crj01LampComparison.requireMatch(trial.plan(), report, null));
    }

    @Test
    void priorOrInterruptedTrialRemainsUntouchedAndCannotContributeAScore() throws IOException {
        var plan = new Plan(0, GREEDY, PRECOMMITTED, BUDGET);
        Path previous = Files.createDirectory(scratch.resolve(plan.directory()));
        Path marker = Files.writeString(previous.resolve("prior"), "keep");
        var run = Crj01LampComparison.run(scratch, 1, plan.policy(), plan.bound(), plan.budget());
        var trial = run.trials().getFirst();
        assertNotNull(trial.failure());
        assertTrue(trial.queries().isEmpty());
        assertTrue(trial.acquisitions().isEmpty());
        assertThrows(IllegalStateException.class, () -> trial.counts(A_REFERENCE, OBSERVED));
        assertThrows(IllegalStateException.class, () -> trial.cost(B_REPLAY));
        assertEquals("keep", Files.readString(marker));
    }
}
