package io.matrix.cognitive.algorithms;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Offline COG-06 comparison of one opt-in backend against an existing CPU method.
 * It consumes independently reviewed run summaries. It cannot establish their provenance,
 * detect a device, time a call, run a method or change AlgorithmSelector's decision.
 * Only exact, replayable workloads with independently checked answers are in scope.
 */
public final class BackendComparison {
    private BackendComparison() {
    }

    public enum Mode { CPU_REFERENCE, NATIVE, GPU, FPGA }

    public enum Coverage { WHOLE_TASK, PRIMITIVE_ONLY, DECLARATION_ONLY }

    public enum Disposition { REFUSE, KEEP_CPU, CANDIDATE_FOR_REVIEW }

    public enum Reason {
        CPU_REQUESTED, MISSING_PROFILE, UNAVAILABLE, BACKEND_MISMATCH, WORKLOAD_MISMATCH,
        PRECONDITION_FAILED, INCOMPATIBLE_CAPABILITY, OUT_OF_BUDGET, UNVERIFIED_QUALITY,
        INSUFFICIENT_PRECISION, NO_BOTTLENECK, WRONG_FALLBACK, UNPAIRED, DIFFERENT_OUTPUT,
        NO_CLEAR_GAIN, SEPARATED_INTERVALS
    }

    /**
     * The environment manifest identifies the host, runtime, devices and builds.
     * The case manifest pins the cases, their order, independent oracle and timing protocol.
     * Record equality also binds every actual input, its facts, budget and output type.
     * Timing repetitions of a case cannot become additional correctness trials.
     */
    public record Workload(List<ProblemRequest> cases, Class<?> outputType,
                           String environmentManifest, String caseManifest) {
        public Workload {
            cases = List.copyOf(cases);
            Objects.requireNonNull(outputType);
            if (cases.isEmpty() || missing(environmentManifest) || missing(caseManifest)) {
                throw new IllegalArgumentException("missing workload or manifest");
            }
            Set<Object> seen = new HashSet<>();
            ComputeBudget budget = cases.getFirst().budget();
            for (ProblemRequest request : cases) {
                requireSupported(request, outputType);
                if (!budget.equals(request.budget()) || !seen.add(request.payload())) {
                    throw new IllegalArgumentException("different case budget or duplicate workload input");
                }
            }
        }

        private static void requireSupported(ProblemRequest request, Class<?> outputType) {
            // No callbacks into a method. Even checking arithmetic syntax in the portfolio
            // would internally evaluate the expression. A prebuilt index can be mutable.
            Object input = request.payload();
            boolean membership = input instanceof MembershipProblem m && m.prebuiltIndex() == null
                    && AlgorithmFamilies.MEMBERSHIP_LOOKUP.equals(request.family())
                    && outputType == MembershipProblem.MembershipOutcome.class;
            boolean path = input instanceof ShortestPathProblem
                    && AlgorithmFamilies.SHORTEST_PATH.equals(request.family())
                    && outputType == ShortestPathProblem.Outcome.class;
            if (!membership && !path) {
                throw new IllegalArgumentException("unsupported problem, payload or output type");
            }
        }
    }

    /** Whole-task time interval including transfer and setup. Upper and peaks cover every case. */
    public record Cost(long lowerNanos, long upperNanos, long peakCpuMillis,
                       long peakMemoryBytes, int searchNodes) {
        public Cost {
            if (lowerNanos <= 0 || upperNanos < lowerNanos || peakCpuMillis <= 0
                    || peakMemoryBytes <= 0 || searchNodes < 0) {
                throw new IllegalArgumentException("incomplete cost or invalid time interval");
            }
        }

        private boolean fits(ComputeBudget budget) {
            long ceilMillis = 1 + (upperNanos - 1) / 1_000_000L;
            return budget.permits(ceilMillis, searchNodes)
                    && peakCpuMillis <= budget.maxCpuMillis()
                    && peakMemoryBytes <= budget.maxMemoryBytes();
        }
    }

    /**
     * observed is the backend actually used. A CPU fallback from a native call must
     * be recorded as CPU_REFERENCE. outputManifest covers every result in case order.
     */
    public record Run(Workload workload, Mode observed, String runRef, String outputManifest,
                      MethodVerdict quality, Coverage coverage, Cost cost, boolean replayMatched) {
    }

    /** The independent profiling record must identify a bottleneck in this CPU run. */
    public record Bottleneck(Run cpuRun, String profileRef) {
    }

    public record Decision(Mode requested, Disposition disposition, Reason reason,
                           String cpuRunRef, String candidateRunRef) {
    }

    /** The caller chooses one comparison explicitly. No alternative is executed or promoted. */
    public static Decision compare(Workload workload, Mode requested, Set<Mode> available,
                                   AlgorithmCapability cpu, Run reference, Bottleneck bottleneck,
                                   AlgorithmCapability alternative, Run candidate) {
        Objects.requireNonNull(workload);
        Objects.requireNonNull(requested);
        Set<Mode> devices = available == null ? Set.of() : Set.copyOf(available);
        Reason blocked = check(workload, Mode.CPU_REFERENCE, devices, cpu, reference);
        if (blocked != null) {
            return new Decision(requested, Disposition.REFUSE, blocked,
                    reference == null ? null : reference.runRef(), null);
        }
        if (requested == Mode.CPU_REFERENCE) {
            return new Decision(requested, Disposition.KEEP_CPU, Reason.CPU_REQUESTED, reference.runRef(), null);
        }
        if (bottleneck == null || missing(bottleneck.profileRef())
                || !reference.equals(bottleneck.cpuRun())) {
            return new Decision(requested, Disposition.KEEP_CPU, Reason.NO_BOTTLENECK, reference.runRef(), null);
        }
        blocked = check(workload, requested, devices, alternative, candidate);
        if (blocked != null) {
            return new Decision(requested, Disposition.KEEP_CPU, blocked, reference.runRef(),
                    candidate == null ? null : candidate.runRef());
        }
        Reason reason = comparePair(reference, candidate, alternative);
        return new Decision(requested, reason == Reason.SEPARATED_INTERVALS
                ? Disposition.CANDIDATE_FOR_REVIEW : Disposition.KEEP_CPU,
                reason, reference.runRef(), candidate.runRef());
    }

    private static Reason comparePair(Run reference, Run candidate, AlgorithmCapability capability) {
        if (!reference.quality().methodId().equals(capability.fallbackAlgorithmId())
                || reference.quality().methodId().equals(capability.id())) {
            return Reason.WRONG_FALLBACK;
        }
        if (candidate.runRef().equals(reference.runRef())) {
            return Reason.UNPAIRED;
        }
        if (!candidate.outputManifest().equals(reference.outputManifest())) {
            return Reason.DIFFERENT_OUTPUT;
        }
        return candidate.cost().upperNanos() < reference.cost().lowerNanos()
                ? Reason.SEPARATED_INTERVALS : Reason.NO_CLEAR_GAIN;
    }

    private static Reason check(Workload workload, Mode mode, Set<Mode> available,
                                AlgorithmCapability capability, Run run) {
        if (!available.contains(mode)) {
            return Reason.UNAVAILABLE;
        }
        if (run == null || missing(run.runRef()) || run.cost() == null
                || run.coverage() != Coverage.WHOLE_TASK) {
            return Reason.MISSING_PROFILE;
        }
        if (run.observed() != mode) {
            return Reason.BACKEND_MISMATCH;
        }
        if (!workload.equals(run.workload())) {
            return Reason.WORKLOAD_MISMATCH;
        }
        ProblemRequest request = workload.cases().getFirst();
        if (capability == null || !capability.serves(request.family())
                || !capability.supportedInputTypes().contains(request.payload().getClass().getName())
                || !capability.outputTypes().contains(workload.outputType().getName())
                || capability.determinism() == null || !capability.determinism().deterministic()
                || !supports(capability.resourceRequirements(), mode)) {
            return Reason.INCOMPATIBLE_CAPABILITY;
        }
        for (ProblemRequest item : workload.cases()) {
            if (!item.preconditionFacts().containsAll(capability.requiredPreconditions())
                    || !applicable(capability.requiredPreconditions(), item.payload())) {
                return Reason.PRECONDITION_FAILED;
            }
        }
        if (!run.cost().fits(request.budget())) {
            return Reason.OUT_OF_BUDGET;
        }
        MethodVerdict quality = run.quality();
        if (!run.replayMatched() || missing(run.outputManifest()) || quality == null
                || !quality.methodId().equals(capability.id()) || !request.family().equals(quality.family())
                || !capability.version().equals(quality.capabilityVersion())
                || quality.calls() == 0 || quality.calls() != quality.validated()
                || quality.incorrect() != 0 || quality.partial() != 0 || quality.qualified() != 0
                || quality.unsupported() != 0 || quality.abstained() != 0 || quality.notEvidence() != 0) {
            return Reason.UNVERIFIED_QUALITY;
        }
        if (quality.calls() != workload.cases().size()) {
            return Reason.UNPAIRED;
        }
        return MethodReliability.of(quality).state() == MethodReliability.State.ESTIMATED
                ? null : Reason.INSUFFICIENT_PRECISION;
    }

    private static boolean supports(AlgorithmCapability.ResourceProfile resources, Mode mode) {
        if (resources == null) {
            return false;
        }
        return switch (mode) {
            case CPU_REFERENCE, NATIVE -> resources.cpuOnly();
            case GPU -> !resources.cpuOnly() && resources.gpuAccelerable();
            case FPGA -> !resources.cpuOnly();
        };
    }

    // A supplied fact alone is never enough. Reject opaque prerequisites and bounded
    // methods even if the requester would have accepted an incomplete answer.
    private static boolean applicable(Set<String> required, Object payload) {
        if (payload instanceof MembershipProblem) {
            return required.isEmpty();
        }
        if (!(payload instanceof ShortestPathProblem graph)
                || graph.source() < 0 || graph.source() >= graph.vertexCount()
                || !Set.of(Preconditions.NON_NEGATIVE_WEIGHTS).containsAll(required)) {
            return false;
        }
        for (var edge : graph.edges()) {
            if (edge.from() < 0 || edge.from() >= graph.vertexCount()
                    || edge.to() < 0 || edge.to() >= graph.vertexCount()
                    || !Double.isFinite(edge.weight())) {
                return false;
            }
        }
        return required.isEmpty() || graph.allWeightsNonNegative();
    }

    private static boolean missing(String value) {
        return value == null || value.isBlank();
    }
}
