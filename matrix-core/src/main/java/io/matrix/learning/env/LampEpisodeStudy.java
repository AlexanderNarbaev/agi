package io.matrix.learning.env;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.CognitiveTask;
import io.matrix.cognitive.microworld.Experiment;
import io.matrix.cognitive.microworld.HypothesisPrediction;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldSession;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.contract.Action;

import java.util.List;
import java.util.Objects;

/**
 * Offline AD-06 alternative. Use a dedicated scratch store and the local synthetic lamp.
 * The study has no route, no default issuer and no access to an external instrument.
 * Each selected probe has its own authority. An incomplete episode is never retried implicitly.
 */
public final class LampEpisodeStudy {
    public enum Mode { PLAN_ONLY, REQUIRE_ISSUED_AUTHORITY }
    public enum Status { PLANNED, REFUSED, COMPLETED, ALREADY_STARTED }

    public record Result(Status status, String episodeId, String reason, EpisodeReport report) {}

    public static final String WORKSPACE = "research-lamp-episode";
    private static final String ENVIRONMENT = ActiveDiscovery.MicroWorldIssuer.environmentId();
    private static final String AT = MicroWorldEpisodeRunner.DEFAULT_EPISODE_TIMESTAMP;

    private final CognitiveStore store;
    private final ActiveDiscovery.Issuer issuer;

    public LampEpisodeStudy(CognitiveStore scratchStore, ActiveDiscovery.Issuer issuer) {
        this.store = Objects.requireNonNull(scratchStore);
        this.issuer = issuer;
    }

    public Result run(String id, long seed, int limit, ProbePolicy policy, Mode mode) {
        Objects.requireNonNull(policy);
        Objects.requireNonNull(mode);
        if (id == null || !id.matches("[a-zA-Z0-9_.-]{1,96}")) {
            throw new IllegalArgumentException("a local episode needs an unambiguous trial id");
        }
        String episode = WORKSPACE + ":" + id;
        LampEnvironment lamp = new LampEnvironment();
        var runner = new MicroWorldEpisodeRunner(lamp, episode, seed, limit, policy, () -> AT);
        String description = mode + "/" + policy + "/seed=" + seed + "/limit=" + limit;
        synchronized (store.probeBudgetMonitor()) {
            if (!store.ensureEpisode(episode, WORKSPACE, description, AT)) {
                return new Result(Status.ALREADY_STARTED, episode, "read the original ledger", null);
            }
        }
        try {
            EpisodeReport report = runner.run((session, proposal, input, prediction, revision) -> {
                Experiment selected = proposal.input().equals(input)
                        ? proposal : session.proposalFor(input);
                return measure(lamp, session, selected, prediction, revision, policy, mode);
            });
            store.closeEpisode(episode, AT);
            return new Result(Status.COMPLETED, episode, report.terminationReason().name(), report);
        } catch (Stopped stop) {
            store.closeEpisode(episode, AT);
            return new Result(stop.status, episode, stop.getMessage(), null);
        }
    }

    private Observation measure(LampEnvironment lamp, MicroWorldSession session,
            Experiment selected, HypothesisPrediction prediction, long revision, ProbePolicy policy, Mode mode) {
        String episode = session.episodeId();
        String step = episode + ":" + revision;
        WorldInput input = selected.input();
        var prior = session.survivingHypotheses();
        int positive = (int) prior.stream().filter(h -> h.evaluate(input)).count();
        String predicted = Boolean.toString(prediction.value());
        store.recordProbeProposal(new ActiveDiscovery.Proposal("prp-" + step, next(), episode,
                WORKSPACE, ENVIRONMENT, selected.id(), input.key(), revision,
                selected.expectedInformationGain(), policy == ProbePolicy.GREEDY
                        ? ActiveDiscovery.RATIONALE_INFORMATION_GAIN : policy.name(),
                policy == ProbePolicy.GREEDY ? selected.rationale()
                        : "Seeded exploration among assignments without an observation",
                prior.stream().map(RuleHypothesis::id).toList(), prior.size(),
                "", "", input.key(), predicted, prediction.unanimous(),
                prediction.disagreeingHypothesisIds(), positive, prior.size() - positive,
                null, null, null, List.of(), step, AT));
        if (mode == Mode.PLAN_ONLY) {
            throw new Stopped(Status.PLANNED, selected.assignmentKey());
        }
        // Only the issuer's own episode-scoped grant may be stopped on failure.
        String owned = "tsk-probe-" + step;
        if (store.task(WORKSPACE, owned) != null) {
            throw new Stopped(Status.REFUSED, "GRANT_ALREADY_PRESENT");
        }
        try {
            return issueAndMeasure(lamp, episode, step, selected, prediction, revision, prior.size());
        } finally {
            var leftover = store.task(WORKSPACE, owned);
            if (leftover != null && leftover.open()
                    && ActiveDiscovery.MicroWorldIssuer.ORIGIN.equals(leftover.origin())) {
                store.closeTask(WORKSPACE, owned, CognitiveTask.STATUS_STOPPED, AT);
            }
        }
    }

    private Observation issueAndMeasure(LampEnvironment lamp, String episode, String step,
            Experiment selected, HypothesisPrediction prediction, long revision, int priorCount) {
        WorldInput input = selected.input();
        String predicted = Boolean.toString(prediction.value());
        Action action = issuer == null ? null
                : issuer.issue(store, step, AT, selected, input, revision);
        String grant = action == null || action.authorisedBy() == null ? "" : action.authorisedBy();
        var task = grant.isBlank() ? null : store.task(WORKSPACE, grant);
        var binding = task == null ? null : store.probeAuthority(WORKSPACE, grant);
        var decision = ActiveDiscovery.decide(action, task, binding, WORKSPACE,
                ENVIRONMENT, selected.id(), input.key(), revision);
        if (decision.allowed() && !("tsk-probe-" + step).equals(grant)) {
            decision = ActiveDiscovery.Decision.closed(ActiveDiscovery.REFUSED_MISMATCHED,
                    "a trial cannot spend another episode's grant");
        }
        String authorization = "aut-" + step;
        store.recordProbeAuthorization(new ActiveDiscovery.Authorization(authorization, next(),
                episode, WORKSPACE, ENVIRONMENT, selected.id(), input.key(),
                binding == null ? -1 : binding.boundStateRevision(), revision,
                action == null ? "" : action.id(), action == null ? "" : action.kind(),
                grant, action == null || action.requiredCapability() == null
                        ? "" : action.requiredCapability(), task == null ? "" : task.status(),
                task == null ? List.of() : task.allowedActions(), decision.code(), decision.detail(), AT));

        // Consume only a valid, bound grant. Concurrent revocation wins over execution.
        boolean permitted = decision.allowed()
                && store.closeTask(WORKSPACE, grant, CognitiveTask.STATUS_COMPLETED, AT);
        Observation observed = permitted ? lamp.probe(input) : null;
        store.recordProbeExecution(new ActiveDiscovery.Execution("exe-" + step, next(), episode,
                WORKSPACE, ENVIRONMENT, selected.id(), input.key(),
                permitted ? ActiveDiscovery.Execution.EXECUTED : ActiveDiscovery.Execution.NOT_EXECUTED,
                permitted ? observed.id() : null, permitted ? observed.lamp() : null,
                predicted, prediction.unanimous(), prediction.disagreeingHypothesisIds(),
                permitted && observed.lamp() != prediction.value()
                        ? "predicted lamp=" + predicted + ", observed lamp=" + observed.lamp() : null,
                priorCount, authorization, step, AT));
        if (!permitted) {
            throw new Stopped(Status.REFUSED, decision.allowed() ? "GRANT_CLOSED" : decision.code());
        }
        return observed;
    }

    private long next() {
        return store.nextSequence(ActiveDiscovery.SEQUENCE);
    }

    private static final class Stopped extends RuntimeException {
        private final Status status;

        Stopped(Status status, String reason) {
            super(reason);
            this.status = status;
        }
    }
}
