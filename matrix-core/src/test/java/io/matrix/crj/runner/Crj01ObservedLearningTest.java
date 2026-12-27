package io.matrix.crj.runner;

import io.matrix.cognitive.algorithms.AlgorithmDecision;
import io.matrix.cognitive.algorithms.AlgorithmFamilies;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.algorithms.ProblemRequest;
import io.matrix.cognitive.report.ReportJourney;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.knowledge.AbstractionLevel;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static io.matrix.crj.runner.Crj01ObservedLearning.Mode;
import static org.junit.jupiter.api.Assertions.*;

class Crj01ObservedLearningTest {
    private static Crj01ArmRunner.Split dev() throws Exception {
        return Crj01ArmRunner.readSplit(RepositoryPaths.root()
                .resolve("docs-v2/engineering/CRJ-01-DEV-SPLIT.json"));
    }

    @Test
    void validationQuestionsMustBeIndependentOfProposalAndTrialAfterNormalization() throws Exception {
        var split = dev();
        var cases = List.of("Where?", "Why?", "How?", "Who?", "When?");
        assertThrows(IllegalArgumentException.class,
                () -> Crj01ObservedLearning.checkPartitions(List.of("  WHO "), cases, split));
        assertThrows(IllegalArgumentException.class,
                () -> Crj01ObservedLearning.checkPartitions(List.of(split.cases().get(0).question()), cases, split));
        assertThrows(IllegalArgumentException.class,
                () -> Crj01ObservedLearning.checkPartitions(List.of("observe"), cases.subList(0, 1), split));
        assertDoesNotThrow(() -> Crj01ObservedLearning.checkPartitions(List.of("observe"), cases, split));
    }

    @Test
    void requestedMethodStillNeedsItsOwnPrerequisitesAndBudget() {
        var planner = new Crj01StudyPlanner();
        var problem = new ReportJourney.Problem("dev", "question", "identity", "report.txt",
                AbstractionLevel.INTRODUCTORY, null, null, null, "view");
        var request = new ProblemRequest(AlgorithmFamilies.KNOWLEDGE_REPORT, problem, Set.of(),
                ComputeBudget.millis(100));
        assertTrue(planner.plan(request, ReportJourneyMethod.REPLAY_ID).refused());
        assertTrue(planner.missingReplay());
        assertFalse(planner.plan(request, ReportJourneyMethod.REFERENCE_ID).refused());
        assertFalse(planner.missingReplay());
        var limited = planner.plan(new ProblemRequest(request.family(), problem, Set.of(),
                ComputeBudget.millis(0)), ReportJourneyMethod.REFERENCE_ID);
        assertTrue(limited.refused());
        assertEquals(AlgorithmDecision.Status.RESOURCE_LIMITED, limited.decision().status());
        assertTrue(planner.plan(request, "absent").refused());
    }

    @Test
    void refusalCannotBeReplacedWithTheLegacyProcedure(@TempDir Path scratch) throws Exception {
        var split = dev();
        for (Mode mode : List.of(Mode.PROCEDURE_ONLY, Mode.PROCEDURE_AND_CLAIMS)) {
            var runner = new Crj01ArmRunner(scratch.resolve(mode.name() + "-corpus"));
            var run = runner.run(split, scratch.resolve(mode.name()), ComputeBudget.millis(0), mode);
            assertEquals(mode, run.mode());
            var repeats = run.rows().stream().filter(r -> "repeat".equals(r.variant())).toList();
            assertEquals(split.cases().size(), repeats.size());
            for (var row : repeats) {
                assertEquals("PRIMING_NOT_VERIFIED", row.error());
                assertEquals("NOT_EXECUTED", row.oracleOutcome());
                assertFalse(row.reason().isBlank());
                assertEquals(-1L, row.wallNanos());
            }
            assertEquals("NO_VERIFIED_REFERENCE_EFFECT", run.learning().refusal());
            assertTrue(run.learning().episodes().isEmpty());
            var c = run.rows().stream().filter(r -> "C".equals(r.arm())).toList();
            assertEquals(split.cases().size(), c.size());
            for (var row : c) {
                assertEquals("NOT_EXECUTED", row.oracleOutcome());
                assertFalse(row.effectVerified());
                assertTrue(row.methodId().isEmpty());
            }
            assertTrue(Crj01PairedReview.review(split, run.rows(), 17L).differences().isEmpty());
        }
    }

    @Test
    void procedureSurvivesButTheUnrelatedValidationQuestionRejectsTheClaim(@TempDir Path scratch) throws Exception {
        var split = dev();
        var run = new Crj01ArmRunner(scratch.resolve("corpus")).run(split, scratch.resolve("arms"),
                ComputeBudget.millis(30_000), Mode.PROCEDURE_AND_CLAIMS);
        var preparation = run.learning();
        assertEquals(2, preparation.episodes().size());
        assertEquals(2L, preparation.episodes().stream().distinct().count());
        assertFalse(preparation.episodes().contains("dev-episode-0"));
        var c = run.rows().stream().filter(r -> "C".equals(r.arm())).toList();
        assertEquals(split.cases().size(), c.size());
        assertNotNull(preparation.procedure());
        assertTrue(preparation.procedure().validated());
        assertTrue(preparation.claims().isEmpty());
        assertTrue(preparation.refusal().contains("not among the claims the reference cited"));
        assertTrue(preparation.refusal().contains("dev-validation-0"));
        assertTrue(c.stream().allMatch(r -> "NOT_EXECUTED".equals(r.oracleOutcome())
                && preparation.refusal().equals(r.reason())));
        assertTrue(Crj01PairedReview.review(split, run.rows(), 17L).differences().isEmpty());
    }

    @Test
    void procedureOnlyControlUsesTheRetainedVersionAfterRestart(@TempDir Path scratch) throws Exception {
        var split = dev();
        var run = new Crj01ArmRunner(scratch.resolve("corpus")).run(split, scratch.resolve("arms"),
                ComputeBudget.millis(30_000), Mode.PROCEDURE_ONLY);
        var preparation = run.learning();
        assertNull(preparation.refusal());
        assertTrue(preparation.procedure().validated());
        assertTrue(preparation.claims().isEmpty());
        var c = run.rows().stream().filter(r -> "C".equals(r.arm())).toList();
        assertEquals(split.cases().size(), c.size());
        assertTrue(c.stream().noneMatch(r -> r.error() != null));
        String learned = new io.matrix.cognitive.report.ReportProcedureMethod(
                preparation.procedure()).capability().id();
        assertTrue(c.stream().anyMatch(r -> learned.equals(r.methodId())
                && r.effectVerified() && "WRITTEN".equals(r.disposition())), c::toString);
    }
}
