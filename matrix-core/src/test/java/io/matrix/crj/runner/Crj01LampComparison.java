package io.matrix.crj.runner;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.CognitiveTask;
import io.matrix.cognitive.MicroWorldComputation;
import io.matrix.cognitive.MicroWorldReferenceMethod;
import io.matrix.cognitive.MicroWorldSettledModelMethod;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.MicroWorldSession;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.microworld.LampTruthOracle;
import io.matrix.learning.env.EpisodeComparison;
import io.matrix.learning.env.EpisodeReport;
import io.matrix.learning.env.EpisodeStep;
import io.matrix.learning.env.LampEpisodeStudy;
import io.matrix.learning.env.MicroWorldEpisodeRunner;
import io.matrix.learning.env.ProbePolicy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;

import static io.matrix.learning.env.LampEpisodeStudy.WORKSPACE;

/**
 * Domain B, public DEV prefix only. Each acquisition uses an empty physical store.
 * The local workspace and episode names stay identical for the production sampler.
 * C is a within-episode settled-model control. Nothing is promoted across episodes.
 * The step limit is enforced. ComputeBudget is a declaration, and elapsed times
 * include local store overhead. Neither timings nor oracle answers influence a choice.
 */
final class Crj01LampComparison {
    enum Bound {
        PRECOMMITTED, SHORT_DIAGNOSTIC;

        int steps() {
            int fixed = Crj01DomainBRunner.PRECOMMITTED_STEP_LIMIT;
            return this == PRECOMMITTED ? fixed : fixed - 1;
        }
    }

    enum Arm { A_REFERENCE, B_REPLAY, C_SETTLED }
    enum Phase { A_ACQUIRE, A_REFERENCE, B_RETAIN, B_INDEX, B_VALIDATE, B_LOOKUP, C_TRAIN, C_RESTORE, C_READ }
    enum Subset { OBSERVED, UNSEEN_IN_EPISODE }
    enum Disposition { ANSWERED, DISAGREEMENT, CACHE_MISS, MODEL_UNSETTLED }

    record Plan(int index, ProbePolicy policy, Bound bound, ComputeBudget budget) {
        Plan {
            if (index < 0 || index >= Crj01DomainBRunner.DEV_EPISODES) {
                throw new IllegalArgumentException("DEV indices only");
            }
            Objects.requireNonNull(policy);
            Objects.requireNonNull(bound);
            if (budget == null || budget.maxWallClockMillis() <= 0 || budget.maxCpuMillis() <= 0
                    || budget.maxWallClockMillis() == Long.MAX_VALUE || budget.maxCpuMillis() == Long.MAX_VALUE) {
                throw new IllegalArgumentException("supply finite positive time limits");
            }
        }

        long seed() { return Crj01DomainBRunner.PRECOMMITTED_SEEDS.get(index); }
        String localId() { return "crj01-dev-episode-" + index; }
        String episodeId() { return WORKSPACE + ":" + localId(); }
        String directory() { return localId() + "-" + policy + "-" + bound; }
    }

    record Acquisition(Phase phase, String relativeStore, EpisodeReport report, int executedProbes) {}
    record Timing(Phase phase, long elapsedNanos) {}
    record Query(Arm arm, WorldInput input, Subset subset, Disposition disposition,
                 Boolean value, boolean correct) {}
    record Counts(int queries, int answered, int correct, int inapplicable) {
        OptionalDouble correctPerApplicableQuery() {
            int eligible = queries - inapplicable;
            return eligible == 0 ? OptionalDouble.empty() : OptionalDouble.of((double) correct / eligible);
        }
    }

    /** Costs across all queries of one episode. Validation is also shown on its own. */
    record Cost(int acquisitionProbes, int validationProbes, long accesses, int correct) {
        OptionalDouble allProbesPerCorrect() {
            return correct == 0 ? OptionalDouble.empty()
                    : OptionalDouble.of((acquisitionProbes + validationProbes) / (double) correct);
        }
    }

    record Trial(Plan plan, List<Acquisition> acquisitions, List<Query> queries, List<Timing> times,
                 String failure) {
        Trial {
            acquisitions = List.copyOf(acquisitions);
            queries = List.copyOf(queries);
            times = List.copyOf(times);
        }

        Counts counts(Arm arm, Subset subset) {
            if (failure != null) throw new IllegalStateException(failure);
            int total = 0, answered = 0, correct = 0, inapplicable = 0;
            for (Query query : queries) {
                if (query.arm() != arm || query.subset() != subset) continue;
                total++;
                if (query.disposition() == Disposition.ANSWERED) answered++;
                if (query.disposition() == Disposition.MODEL_UNSETTLED
                        || query.disposition() == Disposition.CACHE_MISS) inapplicable++;
                if (query.correct()) correct++;
            }
            return new Counts(total, answered, correct, inapplicable);
        }

        /** Refused reference calls and cache misses still cost one invocation each. */
        Cost cost(Arm arm) {
            if (failure != null) throw new IllegalStateException(failure);
            long accesses = queries.stream().filter(q -> q.arm() == arm
                    && q.disposition() != Disposition.MODEL_UNSETTLED).count();
            Phase acquisition = switch (arm) {
                case A_REFERENCE -> Phase.A_ACQUIRE;
                case B_REPLAY -> Phase.B_RETAIN;
                case C_SETTLED -> Phase.C_TRAIN;
            };
            int correct = counts(arm, Subset.OBSERVED).correct() + counts(arm, Subset.UNSEEN_IN_EPISODE).correct();
            return new Cost(measurement(acquisition).executedProbes(),
                    arm == Arm.B_REPLAY ? measurement(Phase.B_VALIDATE).executedProbes() : 0, accesses, correct);
        }

        EpisodeComparison replayValidation() {
            if (failure != null) throw new IllegalStateException(failure);
            return requireMatch(plan, measurement(Phase.B_RETAIN).report(), measurement(Phase.B_VALIDATE).report());
        }

        private Acquisition measurement(Phase phase) {
            return acquisitions.stream().filter(a -> a.phase() == phase).findFirst().orElseThrow();
        }
    }

    record Run(LampTruthOracle.Crosscheck instrument, List<Trial> trials) {
        Run { trials = List.copyOf(trials); }
    }

    private final Plan plan;
    private final Path directory;
    private final List<Acquisition> acquisitions = new ArrayList<>();
    private final List<Timing> times = new ArrayList<>();

    private Crj01LampComparison(Path scratch, Plan plan) {
        this.plan = plan;
        this.directory = scratch.resolve(plan.directory());
    }

    static Run run(Path scratch, int episodes, ProbePolicy policy, Bound bound, ComputeBudget budget) {
        if (episodes < 1 || episodes > Crj01DomainBRunner.DEV_EPISODES) {
            throw new IllegalArgumentException("expected a nonempty DEV prefix");
        }
        var plans = new ArrayList<Plan>();
        for (int i = 0; i < episodes; i++) plans.add(new Plan(i, policy, bound, budget));
        // This instrument has its own world and probe count, outside all acquisition budgets.
        var instrument = Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe);
        var trials = new ArrayList<Trial>();
        for (Plan plan : plans) trials.add(new Crj01LampComparison(scratch, plan).compare());
        return new Run(instrument, trials);
    }

    private Trial compare() {
        try {
            Files.createDirectory(directory); // Refuse even an empty pre-existing trial.
            List<WorldInput> inputs = HypothesisSpace.unbiased().allAssignments();
            EpisodeReport reference = timed(Phase.A_ACQUIRE, () -> acquire(Phase.A_ACQUIRE));
            var a = timed(Phase.A_REFERENCE, () -> reference(restore(reference), inputs));

            EpisodeReport retained = timed(Phase.B_RETAIN, () -> acquire(Phase.B_RETAIN));
            var cache = timed(Phase.B_INDEX, () -> index(retained));
            timed(Phase.B_VALIDATE, () -> requireMatch(plan, retained, acquire(Phase.B_VALIDATE)));
            var b = timed(Phase.B_LOOKUP, () -> replay(cache, inputs));

            EpisodeReport training = timed(Phase.C_TRAIN, () -> acquire(Phase.C_TRAIN));
            var model = timed(Phase.C_RESTORE, () -> restore(training));
            var c = timed(Phase.C_READ, () -> settled(model, inputs));

            // Only the evaluator sees the other arms or the expected outcomes.
            requireMatch(plan, reference, retained);
            requireMatch(plan, reference, training);
            var oracle = new LampTruthOracle();
            List<Query> queries = new ArrayList<>();
            for (List<Response> arm : List.of(a, b, c)) {
                if (!inputs.equals(arm.stream().map(Response::input).toList())) {
                    throw new IllegalStateException("different assignment order or missing response");
                }
                for (Response response : arm) {
                    WorldInput input = response.input();
                    boolean seen = reference.trajectory().stream().anyMatch(step -> step.input().equals(input));
                    boolean truth = oracle.lit(input.get(LampEnvironment.POWER_VARIABLE),
                            input.get(LampEnvironment.SWITCH_VARIABLE));
                    queries.add(new Query(response.arm(), input, seen ? Subset.OBSERVED : Subset.UNSEEN_IN_EPISODE,
                            response.disposition(), response.value(), Boolean.valueOf(truth).equals(response.value())));
                }
            }
            return new Trial(plan, acquisitions, queries, times, null);
        } catch (IOException | RuntimeException error) {
            // Keep the failed trial and any completed acquisitions. No partial score or retry.
            return new Trial(plan, acquisitions, List.of(), times, error.toString());
        }
    }

    @FunctionalInterface
    private interface Work<T> { T perform() throws IOException; }

    private <T> T timed(Phase phase, Work<T> work) throws IOException {
        long start = System.nanoTime();
        try {
            return work.perform();
        } finally {
            times.add(new Timing(phase, System.nanoTime() - start));
        }
    }

    private EpisodeReport acquire(Phase phase) throws IOException {
        Path root = Files.createDirectory(directory.resolve(phase.name()));
        try (var store = new CognitiveStore(root.resolve("lamp.db"))) {
            var issuer = new ActiveDiscovery.MicroWorldIssuer(WORKSPACE, plan.budget().maxWallClockMillis());
            var result = new LampEpisodeStudy(store, issuer).run(plan.localId(), plan.seed(),
                    plan.bound().steps(), plan.policy(), LampEpisodeStudy.Mode.REQUIRE_ISSUED_AUTHORITY);
            if (result.status() != LampEpisodeStudy.Status.COMPLETED
                    || !plan.episodeId().equals(result.episodeId())) {
                throw new IllegalStateException(phase + " " + result.status() + " " + result.reason());
            }
            EpisodeReport report = result.report();
            requireIdentity(plan, report);
            int executed = recordedProbes(store, report);
            acquisitions.add(new Acquisition(phase, plan.directory() + "/" + phase + "/lamp.db",
                    report, executed));
            return report;
        }
    }

    static EpisodeComparison requireMatch(Plan expected, EpisodeReport baseline, EpisodeReport candidate) {
        requireIdentity(expected, baseline);
        requireIdentity(expected, candidate);
        if (!candidate.equals(baseline)) throw new IllegalStateException("episode trajectories differ");
        return EpisodeComparison.between(candidate, baseline);
    }

    private static void requireIdentity(Plan plan, EpisodeReport report) {
        if (report == null || !plan.episodeId().equals(report.episodeId()) || report.seed() != plan.seed()
                || plan.policy() != report.probePolicy() || report.steps() != plan.bound().steps()
                || report.repeatedProbe() || !MicroWorldEpisodeRunner.DEFAULT_EPISODE_TIMESTAMP.equals(report.timestamp())
                || report.finalSurvivors() < 1 || report.survivorId() == null
                || (report.learned() ? report.survivorId().isBlank() : !report.survivorId().isEmpty())
                || report.utility() != MicroWorldEpisodeRunner.utilityOf(report.finalSurvivors())
                || report.terminationReason() != (report.learned() ? EpisodeReport.TerminationReason.MODEL_SETTLED
                        : EpisodeReport.TerminationReason.STEP_LIMIT_REACHED)) {
            throw new IllegalStateException("incomplete or mismatched episode");
        }
        int index = 0;
        for (EpisodeStep step : report.trajectory()) {
            Observation observed = step.observation();
            if (step.index() != ++index || !step.applied() || observed.adversarial() || !observed.constrainsModel()
                    || !step.input().variables().equals(WorldInput.KNOWN_VARIABLES)
                    || !step.input().equals(observed.input()) || !report.timestamp().equals(observed.observedAt())
                    || !(LampEnvironment.OBSERVATION_ID_PREFIX + index).equals(observed.id())
                    || !(LampEnvironment.LAMP_VARIABLE + "@" + step.input().key()).equals(step.prediction().subject())) {
                throw new IllegalStateException("unbound or ineligible observation at " + index);
            }
        }
    }

    private int recordedProbes(CognitiveStore store, EpisodeReport report) {
        var proposals = store.probeProposals(WORKSPACE);
        var grants = store.probeAuthorizations(WORKSPACE);
        var effects = store.probeExecutions(WORKSPACE);
        if (proposals.size() != report.steps() || grants.size() != report.steps() || effects.size() != report.steps()) {
            throw new IllegalStateException("incomplete probe ledger");
        }
        String episode = report.episodeId();
        String environment = ActiveDiscovery.MicroWorldIssuer.environmentId();
        for (int i = 0; i < effects.size(); i++) {
            var step = report.trajectory().get(i);
            var proposal = proposals.get(i);
            var grant = grants.get(i);
            var effect = effects.get(i);
            var task = store.task(WORKSPACE, grant.authorisedBy());
            String key = step.input().key();
            if (!grant.permitted() || task == null || !CognitiveTask.STATUS_COMPLETED.equals(task.status())
                    || !ActiveDiscovery.MicroWorldIssuer.ORIGIN.equals(task.origin())
                    || task.budgetWallClockMillis() != plan.budget().maxWallClockMillis()
                    || !("tsk-probe-" + episode + ":" + i).equals(task.id())
                    || !grant.id().equals(effect.authorizationId()) || !effect.executed()) {
                throw new IllegalStateException("missing or mismatched authority at revision " + i);
            }
            if (!episode.equals(proposal.episodeId()) || !episode.equals(grant.episodeId())
                    || !episode.equals(effect.episodeId()) || !environment.equals(proposal.environmentId())
                    || !environment.equals(grant.environmentId()) || !environment.equals(effect.environmentId())
                    || !key.equals(proposal.assignmentKey()) || !key.equals(proposal.probedPredictionAssignmentKey())
                    || !key.equals(grant.assignmentKey()) || proposal.experimentId().isBlank()
                    || !key.equals(effect.assignmentKey()) || !proposal.experimentId().equals(grant.experimentId())
                    || !proposal.experimentId().equals(effect.experimentId()) || proposal.stateRevision() != i
                    || grant.boundStateRevision() != i || grant.currentStateRevision() != i
                    || proposal.sequence() >= grant.sequence() || grant.sequence() >= effect.sequence()
                    || (i > 0 && effects.get(i - 1).sequence() >= proposal.sequence())) {
                throw new IllegalStateException("mismatched probe identity or order at revision " + i);
            }
            if (!step.observation().id().equals(effect.observationId())
                    || !Boolean.valueOf(step.observedValue()).equals(effect.observedLamp())
                    || !Boolean.toString(step.predictedValue()).equals(proposal.probedPredictionValue())
                    || !Boolean.valueOf(step.settledPrediction()).equals(proposal.probedPredictionUnanimous())
                    || !proposal.probedPredictionUnanimous().equals(effect.predictionUnanimous())
                    || !proposal.probedPredictionValue().equals(effect.predictedLamp())) {
                throw new IllegalStateException("unmatched decision or effect at revision " + i);
            }
        }
        return effects.size();
    }

    private record Response(Arm arm, WorldInput input, Disposition disposition, Boolean value) {}

    private static MicroWorldSession restore(EpisodeReport report) {
        MicroWorldEnvironment readOnly = new MicroWorldEnvironment() {
            @Override public Observation probe(WorldInput input) {
                throw new IllegalStateException("queries cannot acquire evidence");
            }
            @Override public Set<String> variables() { return WorldInput.KNOWN_VARIABLES; }
            @Override public String outcomeVariable() { return LampEnvironment.LAMP_VARIABLE; }
        };
        var observations = report.trajectory().stream().map(EpisodeStep::observation).toList();
        var session = new MicroWorldSession.DefaultFactory(readOnly).create(report.episodeId(), observations);
        var survivors = session.survivingHypotheses();
        if (!session.appliedObservations().equals(observations) || survivors.isEmpty()
                || survivors.size() != report.finalSurvivors()
                || !(report.learned() ? survivors.getFirst().id() : "").equals(report.survivorId())) {
            throw new IllegalStateException("restoration disagrees with acquisition");
        }
        return session;
    }

    private List<Response> reference(MicroWorldSession session, List<WorldInput> inputs) {
        var method = new MicroWorldReferenceMethod();
        List<Response> answers = new ArrayList<>();
        for (WorldInput input : inputs) {
            try {
                boolean value = method.execute(new MicroWorldComputation(input, session, Set.of()), plan.budget());
                answers.add(new Response(Arm.A_REFERENCE, input, Disposition.ANSWERED, value));
            } catch (IllegalStateException refusal) {
                if (session.survivingHypotheses().stream().map(h -> h.evaluate(input)).distinct().count() < 2) {
                    throw refusal;
                }
                answers.add(new Response(Arm.A_REFERENCE, input, Disposition.DISAGREEMENT, null));
            }
        }
        return answers;
    }

    private static Map<WorldInput, Boolean> index(EpisodeReport retained) {
        Map<WorldInput, Boolean> cache = new HashMap<>();
        for (EpisodeStep step : retained.trajectory()) cache.put(step.input(), step.observedValue());
        return Map.copyOf(cache);
    }

    private static List<Response> replay(Map<WorldInput, Boolean> cache, List<WorldInput> inputs) {
        // This index belongs to one validated identity. A miss cannot call a model.
        return inputs.stream().map(input -> {
            Boolean value = cache.get(input);
            return new Response(Arm.B_REPLAY, input,
                    value == null ? Disposition.CACHE_MISS : Disposition.ANSWERED, value);
        }).toList();
    }

    private List<Response> settled(MicroWorldSession model, List<WorldInput> inputs) {
        if (model.survivingHypotheses().size() != MicroWorldEpisodeRunner.SETTLED_SURVIVOR_COUNT) {
            return inputs.stream().map(input ->
                    new Response(Arm.C_SETTLED, input, Disposition.MODEL_UNSETTLED, null)).toList();
        }
        var method = new MicroWorldSettledModelMethod();
        var facts = Set.of(MicroWorldSettledModelMethod.PRECONDITION_MODEL_SETTLED);
        return inputs.stream().map(input -> new Response(Arm.C_SETTLED, input, Disposition.ANSWERED,
                method.execute(new MicroWorldComputation(input, model, facts), plan.budget()))).toList();
    }
}
