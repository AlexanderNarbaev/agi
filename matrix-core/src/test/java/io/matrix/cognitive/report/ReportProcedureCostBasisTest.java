package io.matrix.cognitive.report;

import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.algorithms.AlgorithmFamilies;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.algorithms.ProblemRequest;
import io.matrix.knowledge.AbstractionLevel;
import io.matrix.knowledge.KnowledgeWorkbench;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The reference uses ordinary measurements. A report procedure has a versioned cost. */
class ReportProcedureCostBasisTest {

    @Test
    @DisplayName("the reference still uses measurements when the procedure lacks its support fact")
    void anUnrelatedMethodStillUsesTheLedger(@TempDir Path directory) throws Exception {
        KnowledgeWorkbench bench = KnowledgeWorkbench.at(
                directory.resolve("workbench.sqlite").toString());
        bench.loadBundledPackage(KnowledgeWorkbench.DEFAULT_WORKSPACE);
        CognitiveService cognitive = new CognitiveService();
        cognitive.workbench(bench);
        CognitiveStore store = cognitive.store();

        Procedure procedure = ReportProcedure.record(
                Set.of("s-publication-540a1d14"), "the probe's domain",
                5, 1.0, "the episode the probe learned from", "the probe's validation note",
                "2026-01-01T00:00:00Z");

        ReportJourneyPlanner planner = new ReportJourneyPlanner();
        ReportJourney.Problem problem = new ReportJourney.Problem(
                KnowledgeWorkbench.DEFAULT_WORKSPACE, "What is photosynthesis?",
                "report-cost-basis", "report-cost-basis.md", AbstractionLevel.INTRODUCTORY,
                bench, null, null, "the fingerprint");

        // ── the FIRST selection: nothing has measured the procedure yet ──────
        ReportJourneyPlanner.Plan first = planner.plan(
                new io.matrix.cognitive.algorithms.ProblemRequest(
                        io.matrix.cognitive.algorithms.AlgorithmFamilies.KNOWLEDGE_REPORT,
                        problem, Set.of(), io.matrix.cognitive.algorithms.ComputeBudget.unbounded()),
                null, List.of(new ReportProcedureMethod(procedure)));
        assertThat(first.method().capability().id()).isEqualTo(ReportJourneyMethod.REFERENCE_ID);
        assertThat(first.reason())
                .as("the first decision rests on the reference's DECLARED cost, because nothing "
                        + "has measured it yet")
                .contains("DECLARED_COMPLEXITY");

        // ── the reference runs, and the ledger records what it cost ──────────
        planner.measure(first.method().capability().id(), () -> {
            bench.ask(KnowledgeWorkbench.DEFAULT_WORKSPACE, "What is photosynthesis?",
                    AbstractionLevel.INTRODUCTORY);
            return null;
        });

        // ── the SECOND selection: the ledger holds a measurement now ─────────
        ReportJourneyPlanner.Plan second = planner.plan(
                new io.matrix.cognitive.algorithms.ProblemRequest(
                        io.matrix.cognitive.algorithms.AlgorithmFamilies.KNOWLEDGE_REPORT,
                        problem, Set.of(), io.matrix.cognitive.algorithms.ComputeBudget.unbounded()),
                null, List.of(new ReportProcedureMethod(procedure)));
        assertThat(second.method()).isNotNull();
        assertThat(second.reason())
                .as("the second decision rests on the MEASURED cost, and it says so")
                .contains("MEASURED")
                .doesNotContain("DECLARED_COMPLEXITY");
        store.close();
        bench.close();
    }

    @Test
    void ordinaryMeasurementsCannotRepriceAStoredVersion(@TempDir Path directory) throws Exception {
        String workspace = KnowledgeWorkbench.DEFAULT_WORKSPACE;
        String file = directory.resolve("workbench.sqlite").toString();
        long fast = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(1);
        long slow = java.util.concurrent.TimeUnit.SECONDS.toNanos(1);
        Procedure original;
        Procedure calibrated;
        try (var bench = KnowledgeWorkbench.at(file)) {
            bench.loadBundledPackage(workspace);
            var support = bench.workspace(workspace).sources().stream()
                    .map(io.matrix.knowledge.Source::id).collect(java.util.stream.Collectors.toSet());
            original = ReportProcedure.record(support, "dev", 5, 1, "episode", "initial calibration",
                    "2026-01-01T00:00:00Z");
            calibrated = ReportProcedure.recordRevalidated(support, "dev", 5, 1, "episode",
                    "separate calibration", "2026-01-02T00:00:00Z", null, original.version());
            assertThat(calibrated.id()).isEqualTo(original.id());
            assertThat(calibrated.version()).isNotEqualTo(original.version());
            var service = new CognitiveService();
            service.workbench(bench);
            try (var store = service.store()) {
                store.recordProcedure(workspace, original, fast);
                store.recordProcedure(workspace, original, slow);
                store.recordProcedure(workspace, calibrated, slow);
            }
        }
        try (var bench = KnowledgeWorkbench.at(file)) {
            var service = new CognitiveService();
            service.workbench(bench);
            try (var store = service.store()) {
                var problem = new ReportJourney.Problem(workspace, "What is photosynthesis?",
                        "cost", "report.md", AbstractionLevel.INTRODUCTORY, bench, null, null, "fingerprint");
                var request = new ProblemRequest(AlgorithmFamilies.KNOWLEDGE_REPORT, problem,
                        Set.of(ReportProcedure.supportPresentFact(original.id())), ComputeBudget.unbounded());
                var planner = new ReportJourneyPlanner();
                Long prior = store.procedureMeasuredCostNanos(workspace, original.id(), original.version());
                Long replacement = store.procedureMeasuredCostNanos(workspace, calibrated.id(), calibrated.version());
                assertThat(prior).isEqualTo(fast);
                assertThat(replacement).isEqualTo(slow);
                var first = new ReportProcedureMethod(original, prior);
                var next = new ReportProcedureMethod(calibrated, replacement);
                String methodId = first.capability().id();
                var initial = planner.plan(request, null, List.of(first));
                assertThat(initial.method()).isSameAs(first);
                assertThat(initial.reason()).contains("MEASURED_COMPLEXITY");
                planner.ledger().record(methodId, slow, true);
                assertThat(planner.ledger().measuredNanos(methodId)).isEqualTo(slow);
                var after = planner.plan(request, null, List.of(first));
                assertThat(after.method()).isSameAs(first);
                assertThat(after.reason()).contains("MEASURED_COMPLEXITY");
                var other = new ReportJourneyPlanner();
                other.ledger().record(methodId, fast, true);
                assertThat(other.plan(request, null, List.of(next)).method().capability().id())
                        .isEqualTo(ReportJourneyMethod.REFERENCE_ID);
                // Compare like-for-like outcomes. The explanation legitimately
                // distinguishes a pooled call from an empty history.
                assertThat(other.plan(request, null, List.of(first)).decision()).isEqualTo(after.decision());
                var legacy = new ReportProcedureMethod(original);
                assertThat(planner.plan(request, null, List.of(legacy)).reason()).contains("DECLARED_COMPLEXITY");
            }
        }
    }
}
