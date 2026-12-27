package io.matrix.cognitive.algorithms;

import io.matrix.cognitive.algorithms.BackendComparison.Bottleneck;
import io.matrix.cognitive.algorithms.BackendComparison.Cost;
import io.matrix.cognitive.algorithms.BackendComparison.Coverage;
import io.matrix.cognitive.algorithms.BackendComparison.Decision;
import io.matrix.cognitive.algorithms.BackendComparison.Disposition;
import io.matrix.cognitive.algorithms.BackendComparison.Mode;
import io.matrix.cognitive.algorithms.BackendComparison.Reason;
import io.matrix.cognitive.algorithms.BackendComparison.Run;
import io.matrix.cognitive.algorithms.BackendComparison.Workload;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** All timings, outcomes, hardware identities and manifests are synthetic branch fixtures. */
class BackendComparisonTest {
    private static final AlgorithmCapability CPU = new LinearScanMembershipMethod().capability();
    private static final Set<Mode> DEVICES = EnumSet.allOf(Mode.class);
    private static final ComputeBudget BUDGET = new ComputeBudget(5, 4, 1024, 8);
    private static final Workload WORK = workload("lamp");
    private static final Cost CPU_COST = new Cost(3_000_000, 5_000_000, 4, 1024, 8);
    private static final Cost FAST = new Cost(1_000_000, 2_000_000, 2, 512, 4);
    private static final Run REFERENCE = run(WORK, CPU, Mode.CPU_REFERENCE, CPU_COST, 32);
    private static final Bottleneck HOT = new Bottleneck(REFERENCE, "profile");
    private static final AlgorithmCapability GPU = trial(Mode.GPU, Set.of(), CPU.id());
    private static final Run CANDIDATE = run(WORK, GPU, Mode.GPU, FAST, 32);

    @Test
    void explicitModesCanOnlyNominateAnAlternativeForReview() {
        Decision cpu = BackendComparison.compare(WORK, Mode.CPU_REFERENCE, DEVICES,
                CPU, REFERENCE, null, null, null);
        assertEquals(Disposition.KEEP_CPU, cpu.disposition());
        assertEquals(Reason.CPU_REQUESTED, cpu.reason());
        for (Mode mode : List.of(Mode.NATIVE, Mode.GPU, Mode.FPGA)) {
            var method = trial(mode, Set.of(), CPU.id());
            Run sample = run(WORK, method, mode, FAST, 32);
            Decision first = BackendComparison.compare(WORK, mode, DEVICES, CPU, REFERENCE, HOT, method, sample);
            assertEquals(Disposition.CANDIDATE_FOR_REVIEW, first.disposition());
            assertEquals(Reason.SEPARATED_INTERVALS, first.reason());
            assertEquals(first, BackendComparison.compare(WORK, mode, DEVICES, CPU, REFERENCE, HOT,
                    method, sample));
        }
    }

    @Test
    void requiresAnAvailableMeasuredCpuReferenceAndProfileOfThatRun() {
        assertEquals(Disposition.REFUSE, BackendComparison.compare(WORK, Mode.GPU, Set.of(Mode.GPU),
                CPU, REFERENCE, HOT, GPU, CANDIDATE).disposition());
        assertEquals(Disposition.REFUSE, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, null, HOT, GPU, CANDIDATE).disposition());
        assertEquals(Disposition.REFUSE, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, run(WORK, CPU, Mode.CPU_REFERENCE, new Cost(1, 2, 6, 1, 0), 32),
                HOT, GPU, CANDIDATE).disposition());
        assertEquals(Reason.NO_BOTTLENECK, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, REFERENCE, null, GPU, CANDIDATE).reason());
        // Reusing the run reference on a different input does not transfer the profile.
        var obsolete = new Bottleneck(run(workload("door"), CPU, Mode.CPU_REFERENCE, CPU_COST, 32),
                "other-profile");
        assertEquals(Reason.NO_BOTTLENECK, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, REFERENCE, obsolete, GPU, CANDIDATE).reason());
        assertEquals(Reason.UNAVAILABLE, BackendComparison.compare(WORK, Mode.GPU, Set.of(Mode.CPU_REFERENCE),
                CPU, REFERENCE, HOT, GPU, CANDIDATE).reason());
    }

    @Test
    void distinguishesADeclaredCostAMicrobenchmarkAndASilentCpuFallback() {
        for (Coverage scope : List.of(Coverage.PRIMITIVE_ONLY, Coverage.DECLARATION_ONLY)) {
            fallback(Reason.MISSING_PROFILE, new Run(WORK, Mode.GPU, "alt", "outputs",
                    CANDIDATE.quality(), scope, FAST, true));
        }
        fallback(Reason.BACKEND_MISMATCH, run(WORK, GPU, Mode.CPU_REFERENCE, FAST, 32));
        fallback(Reason.WORKLOAD_MISMATCH, run(workload("door"), GPU, Mode.GPU, FAST, 32));
        var otherMachine = new Workload(WORK.cases(), WORK.outputType(), "another-host", "cases");
        fallback(Reason.WORKLOAD_MISMATCH, run(otherMachine, GPU, Mode.GPU, FAST, 32));
        var mutable = new MembershipProblem(List.of("lamp"), List.of("lamp"), new Object());
        assertThrows(IllegalArgumentException.class, () -> new Workload(List.of(new ProblemRequest(
                AlgorithmFamilies.MEMBERSHIP_LOOKUP, mutable, Set.of(), BUDGET)), WORK.outputType(), "host", "cases"));
        assertThrows(IllegalArgumentException.class, () -> new Workload(WORK.cases(),
                ShortestPathProblem.Outcome.class, "host", "cases"));
        assertThrows(IllegalArgumentException.class, () -> new Workload(List.of(new ProblemRequest(
                AlgorithmFamilies.EXACT_ARITHMETIC, new IntegerArithmeticMethod.Input("1+1"),
                Set.of(Preconditions.WELL_FORMED_EXPRESSION), BUDGET)),
                IntegerArithmeticMethod.Output.class, "host", "cases"));
    }

    @Test
    void wholeTaskIntervalAndEveryBudgetDimensionMatterEvenIfTheKernelLooksFast() {
        fallback(Reason.NO_CLEAR_GAIN, run(WORK, GPU, Mode.GPU,
                new Cost(1, CPU_COST.lowerNanos(), 1, 1, 0), 32));
        for (Cost cost : List.of(new Cost(1, 5_000_001, 1, 1, 0), new Cost(1, 2, 5, 1, 0),
                new Cost(1, 2, 1, 1025, 0), new Cost(1, 2, 1, 1, 9),
                new Cost(1, Long.MAX_VALUE, 1, 1, 0))) {
            fallback(Reason.OUT_OF_BUDGET, run(WORK, GPU, Mode.GPU, cost, 32));
        }
        assertThrows(IllegalArgumentException.class, () -> new Cost(2, 1, 1, 1, 0));
    }

    @Test
    void aNarrowIntervalCannotCompensateForDifferentOrUncertainAnswers() {
        ProblemRequest first = WORK.cases().getFirst();
        assertThrows(IllegalArgumentException.class, () -> new Workload(List.of(first, first),
                WORK.outputType(), "host", "cases"));
        Workload single = new Workload(List.of(first), WORK.outputType(), "host", "one");
        var tiny = run(single, CPU, Mode.CPU_REFERENCE, CPU_COST, 1);
        Decision insufficient = BackendComparison.compare(single, Mode.CPU_REFERENCE, DEVICES,
                CPU, tiny, null, null, null);
        assertEquals(Disposition.REFUSE, insufficient.disposition());
        assertEquals(Reason.INSUFFICIENT_PRECISION, insufficient.reason());
        fallback(Reason.UNPAIRED, run(WORK, GPU, Mode.GPU, FAST, 31));
        fallback(Reason.DIFFERENT_OUTPUT, new Run(WORK, Mode.GPU, "alt", "changed",
                CANDIDATE.quality(), Coverage.WHOLE_TASK, FAST, true));
        fallback(Reason.UNVERIFIED_QUALITY, new Run(WORK, Mode.GPU, "alt", "outputs",
                CANDIDATE.quality(), Coverage.WHOLE_TASK, FAST, false));
        MethodVerdict unverified = CANDIDATE.quality().with(MethodOutcome.UNVERIFIED);
        fallback(Reason.UNVERIFIED_QUALITY, new Run(WORK, Mode.GPU, "alt", "outputs",
                unverified, Coverage.WHOLE_TASK, FAST, true));
        fallback(Reason.UNVERIFIED_QUALITY, run(WORK, CPU, Mode.GPU, FAST, 32));
    }

    @Test
    void registryFactsCannotOverrideTheActualInputOrFallback() {
        var cpuOnly = trial(Mode.NATIVE, Set.of(), CPU.id());
        assertEquals(Reason.INCOMPATIBLE_CAPABILITY, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, REFERENCE, HOT, cpuOnly, run(WORK, cpuOnly, Mode.GPU, FAST, 32)).reason());
        var rejected = trial(Mode.GPU, Set.of(Preconditions.INDEX_PREBUILT), CPU.id());
        assertEquals(Reason.PRECONDITION_FAILED, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, REFERENCE, HOT, rejected, CANDIDATE).reason());
        var broken = trial(Mode.GPU, Set.of(), "another-method");
        assertEquals(Reason.WRONG_FALLBACK, BackendComparison.compare(WORK, Mode.GPU, DEVICES,
                CPU, REFERENCE, HOT, broken, CANDIDATE).reason());
        Workload invalid = new Workload(List.of(graphCase(1), graphCase(-1)),
                ShortestPathProblem.Outcome.class, "host", "cases");
        var reference = new DijkstraShortestPathMethod().capability();
        Decision choice = BackendComparison.compare(invalid, Mode.CPU_REFERENCE, DEVICES, reference,
                run(invalid, reference, Mode.CPU_REFERENCE, CPU_COST, 2), null, null, null);
        assertEquals(Reason.PRECONDITION_FAILED, choice.reason());
        assertEquals(Disposition.REFUSE, choice.disposition());
    }

    @Test
    void aPooledVerdictOrOneFromAnotherVersionCannotStandInForTheMeasuredMethod() {
        for (MethodVerdict verdict : List.of(
                new MethodVerdict(GPU.id(), "", "", 32, 32, 0, 0, 0, 0, 0, 0),
                new MethodVerdict(GPU.id(), AlgorithmFamilies.MEMBERSHIP_LOOKUP, "older",
                        32, 32, 0, 0, 0, 0, 0, 0))) {
            fallback(Reason.UNVERIFIED_QUALITY, new Run(WORK, Mode.GPU, "alt", "outputs",
                    verdict, Coverage.WHOLE_TASK, FAST, true));
        }
    }

    private static ProblemRequest graphCase(double weight) {
        var graph = new ShortestPathProblem(2, List.of(new ShortestPathProblem.Edge(0, 1, weight)), 0);
        return new ProblemRequest(AlgorithmFamilies.SHORTEST_PATH, graph,
                Set.of(Preconditions.NON_NEGATIVE_WEIGHTS), BUDGET);
    }

    private static void fallback(Reason reason, Run candidate) {
        Decision decision = BackendComparison.compare(WORK, Mode.GPU, DEVICES, CPU, REFERENCE, HOT, GPU, candidate);
        assertEquals(Disposition.KEEP_CPU, decision.disposition());
        assertEquals(reason, decision.reason());
    }

    private static Workload workload(String query) {
        var cases = IntStream.range(0, 32).mapToObj(i -> new ProblemRequest(
                AlgorithmFamilies.MEMBERSHIP_LOOKUP,
                new MembershipProblem(List.of("lamp", "item-" + i), List.of(query)),
                Set.of(), BUDGET)).toList();
        return new Workload(cases, MembershipProblem.MembershipOutcome.class, "host", "cases");
    }

    private static Run run(Workload work, AlgorithmCapability capability, Mode actual, Cost cost, int n) {
        MethodVerdict quality = new MethodVerdict(capability.id(), work.cases().getFirst().family(),
                capability.version(), n, n, 0, 0, 0, 0, 0, 0);
        return new Run(work, actual, "fixture-" + actual, "outputs", quality, Coverage.WHOLE_TASK, cost, true);
    }

    private static AlgorithmCapability trial(Mode mode, Set<String> required, String fallback) {
        return new AlgorithmCapability("fixture-" + mode, "v1", CPU.problemFamilies(), required,
                CPU.supportedInputTypes(), CPU.outputTypes(), CPU.complexity(),
                new AlgorithmCapability.ResourceProfile("fixture", mode == Mode.NATIVE,
                        mode == Mode.GPU, "refuse"), AlgorithmCapability.AccuracyProfile.unmeasured(),
                CPU.determinism(), CPU.reliability(), CPU.verification(), fallback);
    }
}
