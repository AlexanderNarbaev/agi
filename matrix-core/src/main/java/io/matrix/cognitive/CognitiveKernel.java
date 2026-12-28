package io.matrix.cognitive;

import io.matrix.cognitive.algorithms.AlgorithmDecision;
import io.matrix.cognitive.algorithms.AlgorithmMethod;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.algorithms.ValidationKind;
import io.matrix.cognitive.algorithms.ProblemRequest;
import io.matrix.cognitive.microworld.Experiment;
import io.matrix.cognitive.microworld.HypothesisPrediction;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.MicroWorldSession;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.cognitive.neuromodulation.RegulatoryState;
import io.matrix.cognitive.worldstate.MicroWorldStateAdapter;
import io.matrix.cognitive.worldstate.WorldStateMemory;
import io.matrix.cognitive.neuromodulation.RegulationBias;
import io.matrix.knowledge.Claim;
import io.matrix.knowledge.Evidence;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;

import java.util.Optional;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * W44 — the cognitive kernel: one signal in, one cycle of perception, prediction, experiment,
 * comparison and revision out.
 *
 * <p>This class is the consumer the W44 directive asks for. It is not a framework and it has no
 * plugin mechanism: it does the work of one cycle, and the workbench endpoint and the
 * micro-world scenario are its callers. A kernel with no consumer would be the "broad framework"
 * the directive warns against.</p>
 *
 * <h2>What one cycle does</h2>
 * <ol>
 *   <li><b>Perceive.</b> The signal is classified by FORMAT ({@link ChannelClassifier}). A
 *       malformed payload is refused; it is not guessed at.</li>
 *   <li><b>Restore.</b> The micro-world session is rebuilt from the CASES that are already in
 *       the knowledge store. The cases are the episodic memory: the system does not keep a
 *       private copy of what it saw, so a restart cannot make it forget.</li>
 *   <li><b>Predict.</b> For an assignment that has not been observed, the surviving hypotheses
 *       are consulted. The prediction is recorded with the hypotheses that disagreed — an
 *       ambiguous prediction stays ambiguous in the record.</li>
 *   <li><b>Select.</b> The computation is chosen by the algorithm selector, which admits a
 *       method only when its declared preconditions hold and prefers the cheaper method when
 *       the quality is equal.</li>
 *   <li><b>Act.</b> When the surviving hypotheses disagree, a discriminating experiment is
 *       proposed and, if the budget allows, run inside the micro-world. Nothing outside the
 *       sandbox is touched.</li>
 *   <li><b>Observe and compare.</b> The outcome is written as a case and as evidence on the
 *       model's claim, and it is compared with the prediction. A mismatch becomes an explicit
 *       error with provenance; it never silently rewrites the model.</li>
 *   <li><b>Regulate.</b> The drives are updated from what happened, and the resulting bias may
 *       change the cost preference of the NEXT selection. It may not change a fact, a safety
 *       gate or a permission.</li>
 * </ol>
 *
 * <h2>Why the knowledge core holds the state</h2>
 * <p>A case, a claim and an evidence link are written through
 * {@link KnowledgeWorkbench}, so the workbench's Epistemic panel shows the same counterexample
 * the cognitive trace shows. There is one epistemic model, not two.</p>
 */
public final class CognitiveKernel {

    /** The workspace the cognitive scenarios run in. */
    public static final String WORKSPACE_ID = "microworld";

    /** The family name under which the micro-world computations are selected. */
    public static final String FAMILY_MICRO_WORLD = "micro-world-outcome";

    /** The id of the promoted procedure that holds the micro-world's fast path. */
    public static final String PROCEDURE_ID = "proc-microworld-settled-model";

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — the name of the durable sequence the journey's positions
     * come from.
     *
     * <p>One counter for the three records of the journey, so that their positions order them
     * against each other and not only within their own table. The counter lives in the store,
     * so a restart does not reset it and two concurrent callers are never handed the same
     * number.</p>
     */
    public static final String PROBE_SEQUENCE = ActiveDiscovery.SEQUENCE;

    /**
     * The proposition of the claim that carries the micro-world's model.
     *
     * <p>It states the SUBJECT and not the rule. A claim that said "the lamp is lit exactly when
     * the power is on and the switch is on" would be the answer written into the system before
     * it had observed anything, which is the one thing a learning system must not do. The rule
     * is what the kernel DERIVES, and it is recorded where a derivation belongs: in the
     * promoted procedure, whose statement names the hypothesis the observations settled on.</p>
     */
    public static final String MODEL_CLAIM_PROPOSITION =
            "the lamp's behaviour under the power and switch variables in the micro-world";

    /** The scope of the model's claim: the conditions under which it is claimed. */
    public static final String MODEL_CLAIM_SCOPE =
            "in the micro-world, for the power and switch variables";

    /** The budget a single cycle may spend, in milliseconds of wall clock. */
    public static final long DEFAULT_CYCLE_BUDGET_MILLIS = 250L;

    /**
     * The number of held-out cases a procedure must agree with the reference on before it is
     * promoted.
     *
     * <p>Two is the smallest number that can distinguish "agrees" from "coincides". It is a
     * CONVENTION, not a measurement, and it is named so that it can be argued with.</p>
     */
    public static final int MINIMUM_VALIDATION_CASES = 2;

    private final KnowledgeWorkbench workbench;
    private final CognitiveStore store;
    private final MicroWorldSession.Factory sessionFactory;
    private final io.matrix.cognitive.microworld.MicroWorldEnvironment environment;
    private final AlgorithmSelectorBridge selector;
    private final RegulatoryBridge regulator;

    /**
     * W53 — the port to a remote cognitive capability.
     *
     * <p>It is optional: a kernel without one runs entirely locally, and a kernel with one
     * may delegate the capability the selector chose. There is no second selector here — the
     * choice of the method is still the {@code AlgorithmSelector}'s, and this port only says
     * whether the capability that was chosen happens to be one another process can serve.</p>
     */
    private io.matrix.cognitive.distributed.RemoteExecutor remoteExecutor;
    private final Supplier<String> timestamps;

    /**
     * W45.0 — the monotonic clock the cycle's DEADLINE is measured against.
     *
     * <p>This is not a cognitive input and it never reaches a decision about what is true. It
     * is read only to decide whether the cycle has run out of its budget, and it is injected so
     * that a test can make the budget expire deterministically instead of by sleeping.</p>
     */
    private final LongSupplier monotonicNanos;

    /**
     * W45.0 — why the last cycle promoted nothing, in words a reader can act on.
     *
     * <p>A refusal with no reason is a refusal a reader cannot check. The field is written by
     * the promotion check and read by the trace, so the reason ends up in the durable record of
     * the cycle rather than only in a log line.</p>
     */
    private String lastPromotionRefusal;

    /**
     * W53 — whether the last cycle WROTE the procedure or found the one it had written.
     *
     * <p>The trace says which, because the difference is the whole point of the wave: a
     * procedure the system wrote is a procedure it learned, and a procedure it found is a
     * procedure it remembered.</p>
     */
    private boolean lastProcedureWasWritten;

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — who issues the authority for a probe.
     *
     * <p><b>The authority does not come from the caller.</b> A request that carried its own
     * permission would be a caller widening its own permission, which is the failure the
     * product's own capability contract exists to make impossible. The issuer is part of the
     * serving wiring, and the kernel executes only what the issuer's authority permits.</p>
     *
     * <p>It is {@code null} for a kernel that is built without one, and such a kernel performs
     * no probe at all: a probe with no authority is not permitted.</p>
     */
    private final ActiveDiscovery.Issuer probeIssuer;

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — whether the authorization correction is in force.
     *
     * <p><b>The SERVED path sets this to true and nothing can change it.</b> There is no
     * environment variable, no system property and no configuration that turns the gate off:
     * a deployment whose authorization is a setting is a deployment whose authorization is not
     * a property. The flag exists for one reason only — the retained RED reproduction has to
     * be able to run the code <em>as it was before the correction</em>, so that the retained
     * XML proves the mechanism can go red — and the only way to reach it is the
     * package-private seam in {@link CognitiveService}, which the test class calls and the
     * container never does.</p>
     */
    private final boolean enforceProbeAuthorization;

    /**
     * CRJ-01 / WORLD-MODEL-REVISION — the policy of the durable world-model mechanism, or
     * {@code null} when the mechanism is not in force.
     *
     * <p>It is {@code null} by default and the default cycle is therefore exactly the cycle it
     * was: the unrestricted candidate space, the constant prediction basis, and no row in the
     * world-model table. The policy is a configuration of the <b>model</b>, not a permission:
     * it cannot make a probe happen without the authorization gate's decision.</p>
     */
    private final WorldModelRevisionPolicy worldModelPolicy;
    /**
     * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the policy of the adaptation mechanism.
     *
     * <p>It is {@code null} by default, and the default cycle is therefore exactly the cycle
     * it was: no adaptation ledger, no epoch, no investigation and no change of regime. The
     * policy configures the <b>model</b> and the <b>budget</b> of the mechanism; it widens no
     * permission, and every probe the mechanism causes goes through the same authorization
     * gate as every other probe.</p>
     */
    private final WorldAdaptationPolicy adaptationPolicy;

    /**
     * CRJ-01-EA.1 — the independent measurement channel, or {@code null} when none is
     * configured.
     *
     * <p><b>Why the default is no channel.</b> A system with no independent channel behaves
     * exactly as it did before this wave: the provisional learning, the case identity and the
     * legacy decisions are all preserved, and the only thing it cannot do is CERTIFY
     * anything. That is the honest default — a system that knows it cannot certify is worth
     * more than one that certifies without saying why.</p>
     */
    private io.matrix.knowledge.standing.OccurrenceWitness occurrenceWitness;

    /**
     * CRJ-01-EA.1 — the failure domain of the PRIMARY channel: the channel the system's own
     * observations come from.
     *
     * <p>It is a property of the channel, not of an individual observation row, and it is what
     * the standing policy compares an attesting channel against. Independence is a claim about
     * failure domains, and the primary channel's domain has to be declared for the claim to
     * be answerable at all.</p>
     */
    private String primaryFailureDomainId = "primary-channel";

    /**
     * CRJ-01-EA.1 — the principals that may request an independent measurement.
     *
     * <p>Empty means that no principal check is made. It is not a permission to skip the
     * check: it is the statement that the deployment declares no registry of principals, and
     * a deployment that HAS one must say so here.</p>
     */
    private java.util.Set<String> witnessPrincipals = java.util.Set.of();

    /**
     * CRJ-01-EA.1 — the principal the kernel makes its measurements under.
     */
    private String witnessPrincipal = io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL;

    /**
     * CRJ-01-EA.1 — the episode of the cycle in flight, which is the request an independent
     * measurement is bound to.
     */
    private String currentEpisodeId;
    /**
     * CRJ-01 / ACTIVE-DISCOVERY — how many probes this cycle actually executed.
     *
     * <p>It is the kernel's own count of the times it asked the world something, and it is
     * what the trace reports when a probe is refused. The environment counts its own probes as
     * well, and the two are independent witnesses: a refusal that claims no effect but leaves
     * the world's counter advanced is a false claim, and the two counters disagreeing is the
     * sign of it.</p>
     */
    private int probesExecuted;

    /**
     * The narrow view of the algorithm selector that the kernel needs.
     *
     * <p>The kernel does not depend on the concrete selector class. It depends on the DECISION
     * the selector produces and on the method it chose. Keeping the surface this small is what
     * allows the selector to be replaced by a measured, learned policy later without touching
     * the kernel.</p>
     */
    public interface AlgorithmSelectorBridge {
        /**
         * Chooses a method for the request.
         *
         * @param request    the problem
         * @param costWeight how heavily the cost of a method counts against its usefulness; the
         *                   caller supplies it, so that the regulatory state can raise it and
         *                   the selector never hard-codes a preference
         * @return the decision, including the method that was chosen
         */
        Selection select(ProblemRequest request, double costWeight);

        /** One chosen method and the decision that chose it. */
        record Selection(AlgorithmMethod<MicroWorldComputation, Boolean> method,
                         AlgorithmDecision decision) {
        }

        /**
         * W51 §5 — runs a method and records what it cost and whether it succeeded.
         *
         * <p><b>Why the kernel has to ask for this.</b> The selector scores a method by its
         * measured cost when the ledger holds a measurement, and by its DECLARED complexity
         * when it does not. The kernel was the only place where a method is actually run,
         * and it never recorded anything: the ledger stayed empty for the life of the
         * process, so every decision in every cycle fell back on the declared complexity and
         * the system never learned what its methods actually cost. The adapter's own javadoc
         * promised that "a measurement that is thrown away at the end of the cycle would
         * mean the selector never learns anything" — and the measurement was thrown away.</p>
         *
         * <p>The default runs the body and measures nothing, so an adapter that has no
         * ledger still works; the one that has a ledger records through it.</p>
         *
         * @param methodId the method being run
         * @param body     the work
         * @param <T>      what the work produces
         * @return what the work produced
         */
        default <T> T measure(String methodId, java.util.function.Supplier<T> body) {
            return body.get();
        }

        /**
         * Runs the method and records what it cost and what it asserted, in the stratum of
         * the request it answered.
         *
         * <p>W53 — the stratum is part of the record because a verdict pooled over the
         * families answers a different question from the one the selection asks. The default
         * measures nothing, exactly as the narrow form does.</p>
         *
         * @param methodId          the method being run
         * @param family            the family of the request
         * @param capabilityVersion the version of the capability that ran
         * @param body              the work
         * @param <T>               what the work produces
         * @return what the work produced
         */
        default <T> T measure(String methodId, String family, String capabilityVersion,
                              java.util.function.Supplier<T> body) {
            return body.get();
        }
    }

    /**
     * The narrow view of the regulator that the kernel needs.
     *
     * <p>As with the selector, the kernel depends on the BIAS, not on the dynamics that produce
     * it. A bias is a bounded influence on one decision; it cannot change a fact or a gate.</p>
     */
    public interface RegulatoryBridge {
        /** The current regulatory state. */
        RegulatoryState state();

        /** Folds the events of a cycle into the regulatory state and returns the new state. */
        RegulatoryState evolve(RegulatoryState current, List<RegulatoryEvent> events);

        /** The bias the current state implies for one effect. */
        RegulationBias bias(RegulatoryState state, DriveSignal.Effect effect);

        /**
         * W45.0 — adopts a persisted regulatory state.
         *
         * <p>ADR-W44-01 lists the drives among the cognitive state the store persists, and
         * until W45 they were the one item on that list that was not persisted: the state
         * lived in the adapter, so a restart reset every drive to neutral. The kernel
         * restores the persisted state at the start of a cycle and writes the new one back
         * at the end.</p>
         *
         * @param state the state to adopt, or null when nothing is persisted
         */
        void restore(RegulatoryState state);
    }

    /** One event the regulator is allowed to consume. */
    public record RegulatoryEvent(io.matrix.cognitive.neuromodulation.RegulatoryEvent.Kind kind,
                                  double magnitude,
                                  String source) {
        public RegulatoryEvent {
            if (kind == null) {
                throw new IllegalArgumentException("regulatory event kind must not be null");
            }
            if (source == null || source.isBlank()) {
                throw new IllegalArgumentException("regulatory event source must not be blank");
            }
        }
    }

    /** Creates a kernel over the given stores. */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator) {
        this(workbench, store, sessionFactory, environment, selector, regulator,
                () -> java.time.Instant.now().toString());
    }

    /**
     * W53 — the kernel that may delegate a bounded cognitive task to another process.
     *
     * <p>The remote task then belongs to the same logical cognitive episode: the cycle's
     * trace shows the dispatch, the receipt, the validation and the epistemic evaluation of
     * what came back, and the task may be found again by its stable id after a restart.</p>
     *
     * @param remoteExecutor the port to the peer, or null for a kernel that runs locally
     * @return this kernel
     */
    public CognitiveKernel withRemoteExecutor(
            io.matrix.cognitive.distributed.RemoteExecutor remoteExecutor) {
        this.remoteExecutor = remoteExecutor;
        return this;
    }

    /**
     * W45.0 — a kernel with an explicit MONOTONIC clock for the cycle's deadline.
     *
     * <p>The wall-clock timestamp source and the monotonic clock are separate on purpose. The
     * timestamp is a record of WHEN something happened and it may be a wall-clock string. The
     * deadline is a resource boundary and it must not move when the wall clock is adjusted, so
     * it is measured against a monotonic clock, which a test can replace.</p>
     *
     * @param workbench the epistemic store
     * @param store the cognitive store
     * @param sessionFactory how a session is rebuilt
     * @param environment the world the cycle probes
     * @param selector the algorithm selector
     * @param regulator the regulator
     * @param timestamps the wall-clock timestamp source
     * @param monotonicNanos the monotonic clock, in nanoseconds
     */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps,
                           LongSupplier monotonicNanos) {
        this(workbench, store, sessionFactory, environment, selector, regulator, timestamps,
                new ActiveDiscovery.MicroWorldIssuer(WORKSPACE_ID, DEFAULT_CYCLE_BUDGET_MILLIS),
                true, monotonicNanos);
    }

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — the kernel with the issuer of the probe's authority and the
     * switch that says whether the correction is in force.
     *
     * @param workbench     the epistemic store
     * @param store         the cognitive store
     * @param sessionFactory how a session is rebuilt
     * @param environment   the world the cycle probes
     * @param selector      the algorithm selector
     * @param regulator     the regulator
     * @param timestamps    the wall-clock timestamp source
     * @param probeIssuer   who issues the authority for a probe
     * @param enforceProbeAuthorization whether the authorization correction is in force
     */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps,
                           ActiveDiscovery.Issuer probeIssuer,
                           boolean enforceProbeAuthorization) {
        this(workbench, store, sessionFactory, environment, selector, regulator, timestamps,
                probeIssuer, enforceProbeAuthorization, System::nanoTime);
    }

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — the kernel with every collaborator, including the issuer of
     * the probe's authority.
     *
     * @param workbench     the epistemic store
     * @param store         the cognitive store
     * @param sessionFactory how a session is rebuilt
     * @param environment   the world the cycle probes
     * @param selector      the algorithm selector
     * @param regulator     the regulator
     * @param timestamps    the wall-clock timestamp source
     * @param probeIssuer   who issues the authority for a probe
     * @param enforceProbeAuthorization whether the authorization correction is in force
     * @param monotonicNanos the monotonic clock, in nanoseconds
     */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps,
                           ActiveDiscovery.Issuer probeIssuer,
                           boolean enforceProbeAuthorization,
                           LongSupplier monotonicNanos) {
        this(workbench, store, sessionFactory, environment, selector, regulator, timestamps,
                probeIssuer, enforceProbeAuthorization, monotonicNanos, null);
    }

    /**
     * CRJ-01 / WORLD-MODEL-REVISION — the kernel with every collaborator <b>and</b> the policy
     * of the durable world-model mechanism.
     *
     * <p>The policy is the mechanism's opt-in switch. With {@code null} the kernel behaves
     * exactly as it did before: the unrestricted candidate space, the constant prediction
     * basis, and no row in the world-model table. With a policy the kernel records a durable
     * version of the model every time an observation revises it, names that version in the
     * prediction, and answers a reserved assignment <b>prediction-only</b>.</p>
     *
     * <p>The policy is not a permission: it cannot make a probe happen without the
     * authorization gate's decision, and it cannot widen any authority.</p>
     *
     * @param workbench     the epistemic store
     * @param store         the cognitive store
     * @param sessionFactory how a session is rebuilt
     * @param environment   the world the cycle probes
     * @param selector      the algorithm selector
     * @param regulator     the regulator
     * @param timestamps    the wall-clock timestamp source
     * @param probeIssuer   who issues the authority for a probe
     * @param enforceProbeAuthorization whether the authorization correction is in force
     * @param monotonicNanos the monotonic clock, in nanoseconds
     * @param worldModelPolicy the policy of the durable world-model mechanism, or null
     */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps,
                           ActiveDiscovery.Issuer probeIssuer,
                           boolean enforceProbeAuthorization,
                           LongSupplier monotonicNanos,
                           WorldModelRevisionPolicy worldModelPolicy) {
        this(workbench, store, sessionFactory, environment, selector, regulator, timestamps,
                probeIssuer, enforceProbeAuthorization, monotonicNanos, worldModelPolicy, null);
    }

    /**
     * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the kernel with the world-model mechanism AND the
     * adaptation mechanism.
     *
     * <p>The adaptation policy adds the second durable artefact — the adaptation ledger — and
     * one new behaviour on the served route: when the world disagrees with a <b>settled</b>
     * prediction, the mechanism may spend an <b>authorised</b> observation to find out what the
     * disagreement means, and it may establish a new <b>epoch</b> when the evidence
     * justifies one.</p>
     *
     * <p>With a {@code null} adaptation policy the kernel behaves exactly as it did before:
     * the same candidates, the same prediction basis, no ledger row and no epoch. The
     * mechanism's probes are ordinary probes — they are issued under the same authority, they
     * are recorded the same way, and a refusal refuses them exactly as it refuses a learning
     * probe.</p>
     *
     * @param workbench          the epistemic store
     * @param store              the cognitive store
     * @param sessionFactory     how a session is rebuilt
     * @param environment        the world the cycle probes
     * @param selector           the algorithm selector
     * @param regulator          the regulator
     * @param timestamps         the wall-clock timestamp source
     * @param probeIssuer        who issues the authority for a probe
     * @param enforceProbeAuthorization whether the authorization correction is in force
     * @param monotonicNanos     the monotonic clock, in nanoseconds
     * @param worldModelPolicy   the policy of the durable world-model mechanism, or null
     * @param adaptationPolicy   the policy of the adaptation mechanism, or null
     */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps,
                           ActiveDiscovery.Issuer probeIssuer,
                           boolean enforceProbeAuthorization,
                           LongSupplier monotonicNanos,
                           WorldModelRevisionPolicy worldModelPolicy,
                           WorldAdaptationPolicy adaptationPolicy) {
        this.workbench = workbench;
        this.store = store;
        this.sessionFactory = sessionFactory;
        this.environment = environment;
        this.selector = selector;
        this.regulator = regulator;
        this.timestamps = timestamps;
        this.probeIssuer = probeIssuer;
        this.enforceProbeAuthorization = enforceProbeAuthorization;
        this.monotonicNanos = monotonicNanos == null ? System::nanoTime : monotonicNanos;
        this.worldModelPolicy = worldModelPolicy;
        this.adaptationPolicy = adaptationPolicy;
    }

    /** Creates a kernel with an explicit timestamp source, so a test can be deterministic. */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps) {
        this(workbench, store, sessionFactory, environment, selector, regulator, timestamps,
                new ActiveDiscovery.MicroWorldIssuer(WORKSPACE_ID, DEFAULT_CYCLE_BUDGET_MILLIS),
                true);
    }

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — the kernel that authorizes its probes.
     *
     * <p>This is the constructor the serving wiring uses. The issuer decides what the system
     * is permitted to ask, and the kernel executes only what the issuer's authority
     * permits — the authority is issued by the serving side and never by the caller.</p>
     *
     * @param workbench     the epistemic store
     * @param store         the cognitive store
     * @param sessionFactory how a session is rebuilt
     * @param environment   the world the cycle probes
     * @param selector      the algorithm selector
     * @param regulator     the regulator
     * @param timestamps    the wall-clock timestamp source
     * @param probeIssuer   who issues the authority for a probe
     */
    public CognitiveKernel(KnowledgeWorkbench workbench,
                           CognitiveStore store,
                           MicroWorldSession.Factory sessionFactory,
                           io.matrix.cognitive.microworld.MicroWorldEnvironment environment,
                           AlgorithmSelectorBridge selector,
                           RegulatoryBridge regulator,
                           Supplier<String> timestamps,
                           ActiveDiscovery.Issuer probeIssuer) {
        this(workbench, store, sessionFactory, environment, selector, regulator, timestamps,
                probeIssuer, true);
    }

    /**
     * Runs one cognitive cycle.
     *
     * <p><b>W45.0: the cycle is a serial execution boundary.</b> The kernel holds mutable state
     * — the regulator's drives, and the store holds ONE JDBC connection — and two cycles
     * running at the same time would interleave their regulatory updates: each would read the
     * same drive state, each would evolve it, and the second write would silently discard the
     * first one's contribution. The store's methods are synchronised, so no two WRITES overlap,
     * but a write that is correct on its own is still a lost update when the state it was
     * derived from has already moved.</p>
     *
     * <p>So one cycle runs at a time per kernel. That is the smallest mechanism that makes the
     * contract correct: there is no actor, no message bus and no lock hierarchy — the cycle
     * simply does not overlap with itself. The cost is stated plainly: a slow cycle holds the
     * others back, and the concurrency guarantee is "one cycle at a time", not "the system
     * scales".</p>
     *
     * @param signal the raw input
     * @return the outcome, with the full trace
     */
    public synchronized CognitiveOutcome process(CognitiveSignal signal) {
        return process(signal, RequestProgressListener.NO_OP);
    }

    /**
     * Runs one cognitive cycle for a signal, reporting the durable checkpoints it reaches.
     *
     * <p>W45.1. The listener is called at the phase boundaries, AFTER the work of the phase has
     * been committed. It is how the request lifecycle knows how far the cycle got, which is the
     * fact a recovery needs: a request that died after committing an observation may not be
     * executed again, and a request that died before writing anything may be.</p>
     *
     * @param signal   the raw input
     * @param listener the listener of the durable checkpoints
     * @return the outcome, with the full trace
     */
    public synchronized CognitiveOutcome process(CognitiveSignal signal,
                                                 RequestProgressListener listener) {
        String episodeId = "ep-" + signal.id();
        // CRJ-01-EA.1 — the episode is the request the cycle belongs to, and an independent
        // measurement is bound to a request. The field carries it for the attestation.
        currentEpisodeId = episodeId;
        String now = timestamps.get();
        LearningTrace.Builder trace = LearningTrace.builder(episodeId, episodeId);
        List<String> notes = new ArrayList<>();
        // W51 §4 — what the cycle TEACHED, collected as it happens, so that the reflection
        // at the end names the real things rather than a summary of them.
        List<String> learned = new ArrayList<>();
        store.startEpisode(episodeId, WORKSPACE_ID, "a cognitive cycle on " + signal.channel(), now);
        listener.at(RequestCheckpoint.EPISODE_OPENED);

        // W45.0. The cycle's budget is a DEADLINE, measured against a monotonic clock and
        // checked at the phase boundaries. The work below is enclosed so that a budget that
        // runs out ends the cycle in an explicit, persisted terminal state instead of
        // leaving the episode open.
        CycleDeadline deadline = new CycleDeadline(DEFAULT_CYCLE_BUDGET_MILLIS, monotonicNanos);
        Percept percept = null;
        Prediction prediction = null;
        ErrorSignal error = null;
        AlgorithmDecision decision = null;
        boolean experimentExecuted = false;
        boolean observationCommitted = false;
        boolean procedureChanged = false;
        // CRJ-01 / ACTIVE-DISCOVERY — the count of probes this cycle executed. It starts at
        // zero on every cycle, so a refusal's claim that nothing was asked is a claim about
        // THIS cycle and not about the history of the environment.
        probesExecuted = 0;
        try {
        // ── 1. PERCEIVE ───────────────────────────────────────────────────────
        percept = ChannelClassifier.classify(signal);
        trace.step("PERCEIVE", "ChannelClassifier",
                "channel=" + percept.channel() + " malformed=" + percept.malformed()
                        + " confidence=" + percept.confidence()
                        + " notes=" + String.join("; ", percept.notes()));
        if (percept.malformed()) {
            trace.step("REFUSE", "CognitiveKernel",
                    "the signal was malformed: " + String.join("; ", percept.notes()));
            store.closeEpisode(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                    "The signal could not be interpreted: "
                            + String.join("; ", percept.notes()),
                    percept, null, null, null, persist(trace, episodeId, now), notes);
        }

        deadline.check("PERCEIVE");
        // ── 2. RESTORE ───────────────────────────────────────────────────────
        List<Observation> remembered = MicroWorldCodec.readCases(workbench.storeForValidation(),
                WORKSPACE_ID, worldVocabulary());
        // CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the ADAPTATION MECHANISM and the EPOCH the
        // session is rebuilt for.
        //
        // A world that changed its rule means that the observations of the OLD rule do not
        // constrain the model of the NEW one. The mechanism therefore decides which
        // observations belong to the epoch the model is in, and the session is rebuilt from
        // THOSE. The cases themselves are untouched: they are the history, and the history is
        // not rewritten when the world moves on.
        WorldAdaptationMechanism adaptation = null;
        List<Observation> epochRemembered = remembered;
        if (adaptationPolicy != null) {
            adaptation = new WorldAdaptationMechanism(store, WORKSPACE_ID, adaptationPolicy,
                    environment,
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID);
            epochRemembered = adaptation.epochObservations(remembered);
        }
        // CRJ-01-EA.1 — the OCCURRENCE STANDINGS decide what the rebuilt session is built
        // from. An act of observing that an independent channel refuted does not constrain
        // the model after a restart either, and the verdict must not condemn the other acts
        // of observing the same fact. The passage comes AFTER the epoch projection on
        // purpose: the epoch says which regime an observation belongs to, and the standing
        // says whether that observation may be believed.
        epochRemembered = MicroWorldCodec.applyOccurrenceStandings(
                workbench.storeForValidation(), WORKSPACE_ID, epochRemembered);
        MicroWorldSession session = sessionFactory.create(episodeId, epochRemembered);
        trace.step("RESTORE", "MicroWorldSession",
                "the session was rebuilt from " + remembered.size()
                        + " recorded case(s); " + session.appliedObservations().size()
                        + " of them constrain the model and "
                        + session.quarantinedObservations().size()
                        + " are held as unresolved conflicts; the model holds "
                        + session.survivingHypotheses().size() + " surviving hypothesis(es)"
                        + (adaptation == null ? ""
                                : "; the model is in the epoch " + adaptation.currentEpoch()
                                        + " and was rebuilt from the " + epochRemembered.size()
                                        + " observation(s) of that epoch"));
        // W51 §4 — the WORLD-STATE MEMORY. It is rebuilt by replaying the durable case
        // log, so it survives a restart without a database of its own, and it is the
        // component that answers "do we already know this situation?". The session holds
        // what the system BELIEVES; this holds what the system SAW.
        WorldStateMemory world = MicroWorldStateAdapter.replay(WORKSPACE_ID,
                io.matrix.contract.Provenance.of("cognitive-kernel", now), remembered);
        trace.step("RESTORE", "WorldStateMemory",
                "the world state was rebuilt: revision " + world.revision()
                        + ", " + world.state().entities().size() + " situation(s) known, "
                        + world.transitions().size() + " transition(s)");
        // CRJ-01 / WORLD-MODEL-REVISION — the durable model the cycle reasons with.
        //
        // The RESTORE path DETECTS and never REPAIRS. A repair writes a version, and a
        // cycle that only ANSWERS must not write one: it would mutate the model by
        // answering a question. The repair is therefore performed on the LEARNING path —
        // the path that is allowed to write — and an answer that arrives while a repair is
        // pending FAILS CLOSED.
        WorldModelRecovery recovery = detectWorldModelRecovery(session, remembered, world,
                episodeId, now, trace);
        WorldModelRevision modelVersion = recovery.current();

        deadline.check("RESTORE");
        // ── 3. READ THE REQUESTED ASSIGNMENT ──────────────────────────────────
        WorldInput requested;
        try {
            requested = MicroWorldCodec.parseAssignment(signal.rawText(), worldVocabulary());
        } catch (IllegalArgumentException e) {
            trace.step("REFUSE", "CognitiveKernel", "the assignment could not be read: "
                    + e.getMessage());
            store.closeEpisode(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                    "The requested assignment could not be read: " + e.getMessage(),
                    percept, null, null, null, persist(trace, episodeId, now), notes);
        }

        // ── 3a. THE CHAIN IS ESTABLISHED OR REPAIRED — ON THE PATH THAT MAY WRITE ──
        // CRJ-01 / WORLD-MODEL-REVISION. A RESERVED request is answered prediction-only and
        // writes NOTHING. Every other request may write, and it must: the chain has to
        // EXIST before a prediction can be attributed to a durable producer, and the
        // unrestricted fallback ("surviving-hypotheses" / "v1") must never be presented as
        // the restricted model's answer.
        //
        // So the chain is established here, before the prediction, and a pending repair is
        // performed here too — before the prediction, so that the prediction names the
        // REPAIRED version rather than the stale one. Neither the world nor the interrupted
        // observation is touched: the repair reads the committed cases.
        if (worldModelPolicy != null && !isReservedAssignment(requested.key())) {
            if (recovery.pending()) {
                modelVersion = repairWorldModel(recovery, session, remembered, world,
                        currentEpoch(), episodeId, now, trace);
            } else if (modelVersion == null) {
                modelVersion = establishWorldModel(session, world, currentEpoch(), episodeId,
                        now, trace);
            }
        }

        // ── 3b. THE PREDICTION-ONLY PATH FAILS CLOSED WHILE A REPAIR IS PENDING ──
        // CRJ-01 / WORLD-MODEL-REVISION. A request for a RESERVED assignment is answered
        // PREDICTION-ONLY: the world is not asked and the model is not written. That
        // includes the case where the durable chain and the rebuilt model DISAGREE — the
        // signature of a request that died between the durable commit of an observation
        // and the write of the version that observation should have produced.
        //
        // The repair writes a version, so it cannot happen on a path that must not write.
        // The answer therefore FAILS CLOSED: it says that a repair is pending and it
        // writes NOTHING. The world is not asked again, the committed observation is not
        // re-probed, and the chain is exactly as it was.
        boolean reservedRequest = isReservedAssignment(requested.key());
        if (reservedRequest && worldModelPolicy != null) {
            if (recovery.pending()) {
                trace.step("REFUSE", "WorldModelRevision",
                        "the durable chain and the rebuilt model DISAGREE: " + recovery.reason()
                                + "; a repair is pending and the repair writes a version, so the "
                                + "prediction-only path FAILS CLOSED. The world was not asked, "
                                + "the committed observation was not re-probed, and nothing "
                                + "was written.");
                store.closeEpisode(episodeId, now);
                return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                        "The model needs a repair before it can answer, and the answer would "
                                + "have to be prediction-only: " + recovery.reason(),
                        percept, null, null, null, persist(trace, episodeId, now), notes);
            }
            if (modelVersion == null) {
                trace.step("REFUSE", "WorldModelRevision",
                        "the model " + worldModelPolicy.modelId() + " has NO durable version "
                                + "yet, so an answer cannot be attributed to a durable "
                                + "producer; the prediction-only path FAILS CLOSED and writes "
                                + "nothing.");
                store.closeEpisode(episodeId, now);
                return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                        "The model has no durable version yet, so the assignment was not "
                                + "answered: the learner must establish the model first.",
                        percept, null, null, null, persist(trace, episodeId, now), notes);
            }
        }

        // ── 3c. THE EPOCH — THE REGIME THE MODEL IS IN ────────────────────────────
        // CRJ-01 / DYNAMIC-WORLD-ADAPTATION.
        //
        // A world that announces a new regime puts the model in a new epoch, and the model of
        // a new epoch starts from the WHOLE FROZEN FAMILY: the new regime may need a rule
        // that the old regime's observations had excluded, and inheriting those exclusions
        // unconditionally would forbid the very rule that is now true.
        //
        // The advance WRITES a version, so it belongs on the path that may write. A request
        // for a RESERVED assignment is answered prediction-only and FAILS CLOSED while an
        // advance is pending: the world was not asked, the model was not changed, and nothing
        // was written.
        if (adaptation != null) {
            if (reservedRequest) {
                if (adaptation.announcementPending()) {
                    trace.step("REFUSE", "WorldAdaptation",
                            "the world announced the regime " + adaptation.announcedRegime().orElse("")
                                    + " and the epoch that carries it is not in force yet; the "
                                    + "advance writes a version, so the prediction-only path "
                                    + "FAILS CLOSED. The world was not asked, the model was not "
                                    + "changed, and nothing was written.");
                    store.closeEpisode(episodeId, now);
                    return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                            "The world changed regime and the model has not been rebuilt for it "
                                    + "yet, so the assignment was not answered.",
                            percept, null, null, null, persist(trace, episodeId, now), notes);
                }
            } else {
                EpochAdvance advance = advanceEpoch(adaptation, modelVersion, session, episodeId,
                        now, trace);
                if (advance.advanced()) {
                    modelVersion = advance.version();
                    session = sessionFactory.create(episodeId,
                            adaptation.epochObservations(remembered));
                    trace.step("RESTORE", "MicroWorldSession",
                            "the epoch advanced to " + adaptation.currentEpoch() + " and the "
                                    + "session was rebuilt for it: the model of the new epoch "
                                    + "starts from the whole frozen family "
                                    + adaptationPolicy.familyId() + " "
                                    + adaptationPolicy.familyVersion() + " and does NOT inherit "
                                    + "the constraints of the epoch it replaces");
                }
            }
        }

        // ── 4. PREDICT ────────────────────────────────────────────────────────
        // CRJ-01 / WORLD-MODEL-REVISION — a model with NO candidate left answers with an
        // explicit abstention and not with a value. There is nothing to predict from, and a
        // prediction made from an empty model would be a guess wearing a model's name.
        //
        // A model that is INSUFFICIENT but still has candidates is a different case: it is
        // EXHAUSTED — no observation the system is permitted to make can narrow it further —
        // and it answers where its candidates agree. Where they disagree the prediction is
        // not unanimous and carries no confidence, and the notes say why.
        if (modelVersion != null && session.survivingHypotheses().isEmpty()) {
            // The model has NO candidate left. There is nothing to predict from, whatever the
            // chain's state says, and a prediction made from an empty model would be a guess
            // wearing a model's name. The guard fires on the SURVIVORS and not on the chain's
            // state, so that a chain that was written before the state was computed — or that
            // was repaired by a reconciliation — cannot make the served route crash.
            prediction = new Prediction("prd-" + episodeId, WORKSPACE_ID, episodeId,
                    "lamp@" + MicroWorldCodec.describe(requested),
                    "insufficient", worldModelPolicy.basis(), modelVersion.version(),
                    0.0, false, List.of(), now);
            store.recordPrediction(prediction);
            listener.at(RequestCheckpoint.PREDICTION_WRITTEN);
            trace.step("PREDICT", "WorldModelRevision",
                    "the model " + worldModelPolicy.modelId() + " holds NO candidate at version "
                            + modelVersion.version() + ": " + modelVersion.reason()
                            + "; the cycle answers with an abstention and does not probe");
            store.closeEpisode(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                    "The model is insufficient and the assignment was not answered: "
                            + modelVersion.reason(),
                    percept, prediction, null, null, persist(trace, episodeId, now), notes);
        }
        if (modelVersion != null && modelVersion.isInsufficient()) {
            notes.add("the model " + worldModelPolicy.modelId() + " is INSUFFICIENT at version "
                    + modelVersion.version() + ": " + modelVersion.reason());
        }
        // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — the REFUTED PRIOR must not answer.
        //
        // The Stage 2 component run measured this gap on arm B: a verified family-incompatibility
        // verdict stood in the ledger, and the prediction-only path still answered from the prior
        // that verdict refuted, which produced an incorrect answer at a reserved corner. A verdict
        // is a statement that NO member of the family survives the evidence, so an answer from
        // that family is an answer from a model its own record has refuted.
        //
        // The guard is narrow on purpose:
        //   * it applies ONLY on the prediction-only (reserved) path, so ordinary learning, the
        //     probe budget and the conflict gate are untouched;
        //   * it fires ONLY for a verdict that is CURRENTLY APPLICABLE — same epoch as the epoch in
        //     force, and applicable to the revision in force through the revision lineage — so an
        //     old or irrelevant verdict stays history and changes nothing;
        //   * it does NOT fire once a validated successor is in force (disposition
        //     HYPOTHESIS_FORMATION): the refutation has then been answered and the successor
        //     answers, abstaining where its own candidates disagree;
        //   * it is behind the research/dev enablement, so a deployment that has not switched it on
        //     behaves exactly as the frozen component run measured.
        if (io.matrix.cognitive.hypothesis.HypothesisFormationEnablement.enabled()
                && isReservedAssignment(requested.key())
                && applicableFamilyRefutation(modelVersion)) {
            prediction = new Prediction("prd-" + episodeId, WORKSPACE_ID, episodeId,
                    "lamp@" + MicroWorldCodec.describe(requested), "abstained",
                    modelVersion == null ? "surviving-hypotheses" : worldModelPolicy.basis(),
                    modelVersion == null ? "v1" : modelVersion.version(), 0.0, false, List.of(),
                    now);
            store.recordPrediction(prediction);
            listener.at(RequestCheckpoint.PREDICTION_WRITTEN);
            trace.step("PREDICT", "HypothesisFormation",
                    "the family of the version in force is refuted by a currently applicable "
                            + "verdict and no validated successor has replaced it: the durable "
                            + "answer for " + requested.key() + " is an ABSTENTION and the world is "
                            + "not asked");
            notes.add("the prior was refuted by a currently applicable family verdict and no "
                    + "validated successor is active; the model abstains rather than answering "
                    + "from a refuted family");
            store.closeEpisode(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                    "The family in force is refuted and no validated successor is active: "
                            + "the assignment was not answered.",
                    percept, prediction, null, null, persist(trace, episodeId, now), notes);
        }
        HypothesisPrediction forecast = session.predict(requested);
        // CRJ-01 / WORLD-MODEL-REVISION — the ABSTENTION. The legacy record writes the
        // majority's value and lets the confidence of 0.0 say that the model was not sure.
        // That is the established convention and the DEFAULT does not change. But a durable
        // answer that a reader must decode through a confidence field is one that can be
        // misread as an assertion, and the reserved evaluation's whole point is that the
        // system's answer is compared against an independent oracle. So in the OPT-IN
        // mechanism the durable value is an explicit abstention whenever the model's
        // candidates disagree about the assignment, and the majority's value is kept in the
        // trace rather than in the answer.
        boolean abstains = modelVersion != null && !forecast.unanimous();
        prediction = new Prediction("prd-" + episodeId, WORKSPACE_ID, episodeId,
                "lamp@" + MicroWorldCodec.describe(requested),
                abstains ? "abstained" : Boolean.toString(forecast.value()),
                // CRJ-01 / WORLD-MODEL-REVISION — the basis names the MODEL and its durable
                // VERSION, so that the answer is attributable to the version that produced it.
                // Without the mechanism the constant is what it always was.
                modelVersion == null ? "surviving-hypotheses" : worldModelPolicy.basis(),
                modelVersion == null ? "v1" : modelVersion.version(),
                forecast.unanimous() ? 1.0 : 0.0,
                false,
                forecast.supportingCaseIds(),
                now);
        if (abstains) {
            notes.add("the model's surviving candidates disagree about the requested "
                    + "assignment; the majority holds lamp=" + forecast.value()
                    + " and the durable answer is an ABSTENTION");
            trace.step("PREDICT", "CognitiveKernel",
                    "the surviving candidates disagree about " + requested.key()
                            + "; the majority holds lamp=" + forecast.value()
                            + " and the durable answer is an ABSTENTION, not a value");
        }
        store.recordPrediction(prediction);
        listener.at(RequestCheckpoint.PREDICTION_WRITTEN);
        trace.step("PREDICT", "MicroWorldSession",
                "predicted lamp=" + forecast.value() + " unanimous=" + forecast.unanimous()
                        + " disagreeing=" + forecast.disagreeingHypothesisIds().size()
                        + " supporting-cases=" + forecast.supportingCaseIds().size());
        if (!forecast.unanimous()) {
            notes.add("the surviving hypotheses disagree; the prediction is not settled");
        }

        deadline.check("PREDICT");
        // ── 5. SELECT A COMPUTATIONAL METHOD ──────────────────────────────────
        RegulationBias bias = regulator.bias(regulator.state(),
                DriveSignal.Effect.ALGORITHM_COST_PREFERENCE);
        // The world-state memory answers this, not a scan of the case list: the memory and
        // the estimate it holds cannot drift apart, because they are the same object.
        boolean alreadyObserved = world.knows(MicroWorldStateAdapter.entityId(requested),
                MicroWorldStateAdapter.PROPERTY_LAMP);
        Set<String> facts = MicroWorldCodec.facts(requested, alreadyObserved);
        if (session.survivingHypotheses().size() == 1) {
            // The model has settled on exactly one hypothesis. That is the fact the fast path
            // declares, and it is established HERE — by the model, not by the caller.
            facts = new java.util.LinkedHashSet<>(facts);
            facts.add(MicroWorldSettledModelMethod.PRECONDITION_MODEL_SETTLED);
        }
        Procedure procedure = activeProcedure();
        MicroWorldComputation computation =
                new MicroWorldComputation(requested, session, facts, procedure);
        ComputeBudget budget = ComputeBudget.millis(DEFAULT_CYCLE_BUDGET_MILLIS);
        AlgorithmSelectorBridge.Selection selection = selector.select(
                new ProblemRequest(FAMILY_MICRO_WORLD, computation, facts, budget),
                bias.costWeightMultiplier());
        decision = selection.decision();
        trace.step("SELECT", "AlgorithmSelector",
                "selected=" + decision.selectedAlgorithmId() + " status=" + decision.status()
                        + " reason=" + decision.reason()
                        + " rejected=" + decision.rejected().size()
                        // W53 — the procedure the cycle CONSULTED is named here, because a
                        // procedure the system cannot name is a procedure it cannot claim to
                        // have reused.
                        + (procedure == null
                        ? "; the procedural memory holds no procedure for this family yet"
                        : "; the procedure " + procedure.id() + " was consulted — learned in "
                                + "episode " + procedure.learnedInEpisode() + ", resting on "
                                + procedure.validationCases() + " case(s) of "
                                + procedure.validationKind() + " evidence"));
        if (decision.status() == AlgorithmDecision.Status.REFUSED) {
            store.closeEpisode(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                    "No computation was permitted for this request: " + decision.reason(),
                    percept, prediction, null, decision, persist(trace, episodeId, now), notes);
        }

        deadline.check("SELECT");

        // ── 5b. DISPATCH REMOTE, WHEN THE CHOSEN CAPABILITY LIVES ELSEWHERE ──
        // W53 — the remote task is part of THIS episode, not a separate demonstration.
        // The four steps below are real transitions, not decoration: the request really
        // left, a real answer really came back, it really was checked, and the result
        // really was evaluated against this process's own evidence.
        io.matrix.cognitive.distributed.RemoteExecutor.RemoteOutcome remote = null;
        // What the delegation left open, if it did. It reaches the reflection, so that the
        // cycle's own evaluation names the remote report instead of the report being
        // dropped into the notes and forgotten.
        String remoteUncertainty = null;
        if (remoteExecutor != null && remoteExecutor.serves(decision.selectedAlgorithmId())) {
            trace.step("DISPATCH_REMOTE", decision.selectedAlgorithmId(),
                    "the chosen capability is served by another process; the task was "
                            + "delegated with the criterion it will be judged against");
            try {
                remote = remoteExecutor.execute(decision.selectedAlgorithmId(),
                        requested.toString(), "the answer must address the question that was "
                                + "asked", episodeId);
                trace.step("RECEIVE", decision.selectedAlgorithmId(),
                        "the peer answered request " + remote.requestId()
                                + " with status " + remote.status()
                                + " from responder " + remote.responderId());
                trace.step("VALIDATE", decision.selectedAlgorithmId(),
                        "the answer was checked against the contract; the disposition is "
                                + remote.disposition());
                trace.step("EVALUATE_EVIDENCE", decision.selectedAlgorithmId(),
                        "the result was evaluated against this process's own evidence: "
                                + remote.reason());
                notes.add("a remote execution contributed: request " + remote.requestId()
                        + ", status " + remote.status() + ", disposition "
                        + remote.disposition() + " — the peer's answer is a report, not a "
                        + "settled fact, and the local computation continues on its own terms");
                learned.add("a task was delegated to another process: request "
                        + remote.requestId() + ", responder " + remote.responderId()
                        + ", status " + remote.status() + ", disposition "
                        + remote.disposition() + " — the peer's answer is a report, and the "
                        + "disposition is this process's own evaluation of it");
                if (!"SUPPORTED".equals(remote.disposition())
                        && !"QUALIFIED".equals(remote.disposition())) {
                    // The report did not settle the proposition. That is exactly the thing
                    // the reflection is for: it must name what remains open, or the cycle
                    // would end as if the delegation had settled something.
                    remoteUncertainty = "the delegated task " + remote.requestId()
                            + " ended " + remote.disposition() + ": " + remote.reason()
                            + " — the proposition is not settled by that report";
                }
            } catch (RuntimeException e) {
                trace.step("DISPATCH_REMOTE", decision.selectedAlgorithmId(),
                        "the delegation failed: " + e.getMessage());
                notes.add("the remote delegation failed: " + e.getMessage());
            }
            deadline.check("DISPATCH_REMOTE");
        }

        // ── 6. COMPUTE AND, WHEN THE MODEL IS UNSETTLED, ACT ────────────────
        Boolean computed = null;
        try {
            // W51 §5 — the method's cost is MEASURED, and the measurement goes into the
            // ledger that the next cycle's selection reads. Without this the cost term of
            // every decision was the declared complexity, forever.
            final AlgorithmSelectorBridge.Selection chosen = selection;
            computed = selector.measure(chosen.method().capability().id(),
                    FAMILY_MICRO_WORLD, chosen.method().capability().version(),
                    () -> chosen.method().execute(computation, budget));
            trace.step("COMPUTE", selection.method().capability().id(),
                    "the method returned " + computed
                            + "; the cost was measured and recorded in the ledger");
        } catch (RuntimeException e) {
            trace.step("COMPUTE", selection.method().capability().id(),
                    "the method refused: " + e.getMessage());
            notes.add("the selected method refused: " + e.getMessage());
        }

        deadline.check("COMPUTE");
        boolean unsettled = !forecast.unanimous();
        // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — the SCOPED ACQUISITION.
        //
        // A durable declaration may hold assignments back for the SEPARATE validation partition
        // until a construction-and-commitment row exists. The hold NARROWS this cycle's selection
        // and grants nothing: a held assignment is not proposed, not probed and not a selection
        // signal, exactly as a reserved assignment is not. With no declaration in the ledger the
        // set is empty and every route behaves exactly as it did.
        java.util.Set<String> validationHold = validationHoldAssignments();
        Experiment experiment = validationHold.isEmpty()
                ? session.proposeExperiment()
                : session.proposeExperimentExcluding(validationHold);
        double gain = experiment.expectedInformationGain();
        // The evidence request has THREE reasons to act, and each of them names a different
        // thing to act on.
        //
        //   1. LEARNING. The model does not settle the case, so the experiment that separates
        //      the hypotheses is worth running. The assignment probed is the DISCRIMINATING one.
        //   2. CONFIRMATION OF A NEW ASSIGNMENT. The model has settled but the caller asks
        //      about an assignment nobody has observed. Answering it from the rule alone would
        //      be an extrapolation presented as an answer, so the system checks. The
        //      assignment probed is the one the CALLER asked about.
        //   3. THE REGULATION ASKS. The uncertainty has risen, so the system looks again even
        //      when it believes it knows the answer. The threshold is 1.0 in the neutral state,
        //      which means "never ask for anything the model did not already need".
        boolean regulationAsks = bias.evidenceRequestThreshold()
                < RegulationBias.NEVER_REQUEST_EVIDENCE;
        boolean learning = unsettled && gain > 0.0;
        boolean confirmingNew = !unsettled && !alreadyObserved;
        boolean confirmatory = regulationAsks && !unsettled && !confirmingNew;

        // CRJ-01 / WORLD-MODEL-REVISION — a RESERVED assignment is answered PREDICTION-ONLY.
        // The world is not asked about it at all — not about it and not about anything else —
        // and the model is not mutated by the answer. The reservation is a property of the
        // split, not of the request: a reserved assignment never becomes a selection signal and
        // never narrows the model.
        boolean reserved = isReservedAssignment(requested.key());
        // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — a HELD-FOR-VALIDATION request is
        // answered without asking the world, exactly as a reserved one is: the separate validation
        // partition is spent only after the predictions for it are committed. The hold is released
        // by the durable commitment row and by nothing else.
        boolean heldForValidation = validationHold.contains(requested.key());
        if (reserved || heldForValidation) {
            learning = false;
            confirmingNew = false;
            confirmatory = false;
        }
        WorldInput probed = null;
        // The experiment that DESCRIBES the probe that will happen. It is the session's own
        // proposal until the cycle decides to probe a different assignment — the W51 rule
        // probes the assignment the CALLER asked about — and then it is the session's
        // description of THAT assignment. The durable record always describes the probe
        // that really happened.
        Experiment described = null;
        String probeReason = "";
        if (learning) {
            probed = experiment.input();
            probeReason = "the model does not settle the case";
        } else if (confirmingNew) {
            probed = requested;
            probeReason = "the assignment is new and the model is settled";
        } else if (confirmatory) {
            probed = experiment.input();
            probeReason = "a confirmation the regulation asked for";
        }
        // CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the INVESTIGATION overrides the ordinary choice.
        //
        // When the world has contradicted a SETTLED prediction, the mechanism may spend an
        // authorised observation to find out what the contradiction means. The probe it asks
        // for is an ordinary probe: it is issued under the same authority, it is recorded the
        // same way, and a refusal refuses it exactly as it refuses a learning probe. What
        // makes it an investigation is only WHY it was chosen — and that reason is in the
        // ledger, not in the probe's own record.
        WorldInput investigation = null;
        if (adaptation != null && !reserved && !heldForValidation) {
            // A RESERVED request is INERT: the world is not asked, the ledger is not written
            // and the model is not moved — not even by an open investigation. The
            // investigation waits: the next ordinary request carries it. A reserved
            // assignment that caused a probe would make the held-out set part of the
            // experiment, and the experiment would then be measuring itself.
            Optional<String> investigationKey =
                    adaptation.investigationAssignment(remembered);
            if (investigationKey.isPresent() && validationHold.contains(investigationKey.get())) {
                // The investigation's own choice is held back for the separate validation
                // partition. The investigation WAITS — it does not spend the partition, and it
                // does not silently pick a different corner either.
                trace.step("PROPOSE", "HypothesisFormation",
                        "the investigation would probe " + investigationKey.get()
                                + ", which is held for the separate validation partition until a "
                                + "durable commitment exists; the investigation waits and no probe "
                                + "was spent");
                investigationKey = Optional.empty();
            }
            if (investigationKey.isPresent()) {
                investigation = assignmentOf(investigationKey.get());
                probed = investigation;
                probeReason = "an authorised investigation of the discrepancy at "
                        + investigationKey.get();
            } else if (adaptation.openDiscrepancy().isPresent()
                    && adaptation.investigationBudgetSpent()) {
                // The investigation's budget ran out WITHOUT a verdict. That is not a change
                // and it is not a standing: it is the end of the measurement. The honest
                // record is an explicit BUDGET-EXHAUSTED event — the ambiguity is KEPT, the
                // model does not move, and the investigation is OVER. The record CLOSES the
                // open question, so it is written once and not on every later request.
                adaptation.recordBudgetExhausted(
                        adaptation.openDiscrepancy().get().assignmentKey(),
                        store.nextSequence(PROBE_SEQUENCE),
                        modelVersion == null ? "" : modelVersion.version(), now);
                trace.step("WORLD-MODEL", "WorldAdaptation",
                        "the investigation spent its budget of "
                                + adaptationPolicy.maxProbesPerInvestigation() + " probe(s) and the "
                                + "evidence still does not separate a changed world from an "
                                + "unreliable instrument: the evidence is INSUFFICIENT, the "
                                + "ambiguity is KEPT, the model did not move, and the "
                                + "investigation is OVER");
            }
        }
        trace.step("PROPOSE", "MicroWorldSession",
                "experiment=" + MicroWorldCodec.describe(experiment.input())
                        + " expected-information-gain=" + gain
                        + " unsettled=" + unsettled
                        + " the-regulation-asks-for-evidence=" + regulationAsks
                        + (reserved
                                ? "; the requested assignment is RESERVED and is answered "
                                        + "prediction-only: the world is not asked and the "
                                        + "model is not mutated"
                                : "")
                        + " rationale=" + experiment.rationale());

        deadline.check("PROPOSE");
        HypothesisPrediction probedForecast = probed == null ? null : session.predict(probed);
        Prediction probedPrediction = probed == null ? null
                : new Prediction("prd-" + episodeId + "-probe",
                WORKSPACE_ID, episodeId,
                "lamp@" + MicroWorldCodec.describe(probed),
                Boolean.toString(probedForecast.value()),
                modelVersion == null ? "surviving-hypotheses" : worldModelPolicy.basis(),
                modelVersion == null ? "v1" : modelVersion.version(),
                probedForecast.unanimous() ? 1.0 : 0.0,
                false,
                probedForecast.supportingCaseIds(),
                now);
        if (probedPrediction != null) {
            store.recordPrediction(probedPrediction);
        }
        Observation observed = null;
        // CRJ-01 / ACTIVE-DISCOVERY — the three records of the journey, and the gate between
        // the proposal and the world. They are declared here because the OBSERVE phase below
        // writes the third of them.
        ActiveDiscovery.Proposal proposal = null;
        ActiveDiscovery.Authorization authorization = null;
        int priorSurvivingCount = session.survivingHypotheses().size();
        boolean probedPredictionDisagrees = false;
        if (probed != null) {
            deadline.check("PREDICT");
            // ── THE PROPOSAL, RECORDED BEFORE THE PROBE ───────────────────────────────────
            // The proposal and its rationale were held in the session and were nowhere in the
            // durable episode record — the integration gap M2. They are recorded HERE, before
            // the probe, so that a reader can check afterwards WHICH assignment the system
            // chose and WHY, and so that the order of the journey is read from the persisted
            // record and not from the order in which the code happened to run.
            List<String> priorSurvivors = new ArrayList<>();
            for (RuleHypothesis hypothesis : session.survivingHypotheses()) {
                priorSurvivors.add(hypothesis.id());
            }
            // The MEASURED SPLIT of the survivors on the assignment the probe will try. It is
            // the second measure of purposiveness — the DISCRIMINATION — and it is recorded
            // so that a reader can see that it is degenerate on this world rather than being
            // unable to tell which measure the rationale used.
            int splitTrue = 0;
            int splitFalse = 0;
            for (RuleHypothesis hypothesis : session.survivingHypotheses()) {
                java.util.Optional<Boolean> value = hypothesis.valueAt(probed);
                if (value.isPresent()) {
                    if (value.get()) {
                        splitTrue++;
                    } else {
                        splitFalse++;
                    }
                }
            }
            // CRJ-01 / WORLD-MODEL-REVISION. The durable proposal must describe the probe that
            // is REALLY going to happen. The cycle may probe an assignment OTHER than the
            // session's own proposal — the W51 "confirmation of a new assignment" rule probes
            // the assignment the CALLER asked about — and a durable proposal that named the
            // session's assignment while the probe ran on another one would make the record
            // describe a journey that did not happen: the proposal's assignment, its gain and
            // its rationale would all belong to a different probe.
            //
            // The rule the cycle follows is NOT changed here. What changes is that the record
            // tells the truth about it: when the probed assignment is not the session's
            // proposal, the session is asked to describe the probed assignment instead, and
            // the same gain formula and the same wording are used.
            described = experiment;
            if (!probed.key().equals(experiment.assignmentKey())) {
                described = session.proposalFor(probed);
                trace.step("PROPOSE", "MicroWorldSession",
                        "the cycle probes " + probed.key() + " rather than the session's own "
                                + "proposal " + experiment.assignmentKey() + "; the durable "
                                + "proposal describes the assignment that will really be probed, "
                                + "with its own gain of " + described.expectedInformationGain());
            }
            proposal = new ActiveDiscovery.Proposal(
                    "prp-" + episodeId, store.nextSequence(PROBE_SEQUENCE), episodeId, WORKSPACE_ID,
                    world.environmentId(), described.id(), described.assignmentKey(),
                    world.revision(), described.expectedInformationGain(),
                    ActiveDiscovery.RATIONALE_INFORMATION_GAIN, described.rationale(),
                    priorSurvivors, priorSurvivors.size(),
                    // CRJ-01 / WORLD-MODEL-REVISION — the MODEL VERSION the proposal was
                    // computed from is precommitted HERE, before the probe, together with the
                    // prior prediction. A reader can therefore check that the proposal, the
                    // prediction and the version were all committed before the world was asked.
                    modelVersion == null ? "" : worldModelPolicy.modelId(),
                    modelVersion == null ? "" : modelVersion.version(),
                    probed.key(),
                    probedForecast == null ? null : Boolean.toString(probedForecast.value()),
                    probedForecast == null ? null : probedForecast.unanimous(),
                    probedForecast == null ? List.of() : probedForecast.disagreeingHypothesisIds(),
                    splitTrue, splitFalse,
                    requested.key(),
                    forecast == null ? null : Boolean.toString(forecast.value()),
                    forecast == null ? null : forecast.unanimous(),
                    forecast == null ? List.of() : forecast.disagreeingHypothesisIds(),
                    signal.id(), now);
            store.recordProbeProposal(proposal);
            trace.step("PROPOSAL", "ActiveDiscovery",
                    "the proposal " + described.id() + " named "
                            + described.assignmentKey()
                            + " with an expected information gain of "
                            + described.expectedInformationGain()
                            + "; the rationale was " + described.rationale()
                            + "; the model held " + priorSurvivors.size()
                            + " surviving hypothesis(es)"
                            + "; the survivors split " + splitTrue + " true against " + splitFalse
                            + " false on the probed assignment"
                            + (probedForecast == null ? ""
                                    : "; the PRIOR prediction for the probed assignment "
                                            + probed.key() + " was lamp=" + probedForecast.value()
                                            + " (unanimous=" + probedForecast.unanimous() + ", "
                                            + probedForecast.disagreeingHypothesisIds().size()
                                            + " disagreeing)")
                            + (forecast == null ? ""
                                    : "; the PRIOR prediction for the requested assignment "
                                            + requested.key() + " was lamp=" + forecast.value()
                                            + " (unanimous=" + forecast.unanimous() + ", "
                                            + forecast.disagreeingHypothesisIds().size()
                                            + " disagreeing)")
                            + "; the proposal was recorded at the durable position "
                            + proposal.sequence());

            // ── THE AUTHORIZATION ───────────────────────────────────────────────────────
            // The probe is an ACTION under a named authority, and the authority's allow-list
            // says what its bearer may do. The decision is made BEFORE the world is touched,
            // and a refusal means the world is not touched at all: no probe, no observation,
            // no case, no evidence.
            AuthorizationOutcome authorizationOutcome = authorizeProbe(described, probed,
                    world, session, episodeId, now, signal);
            ActiveDiscovery.Decision authorizationDecision = authorizationOutcome.decision();
            authorization = authorizationOutcome.authorization();
            if (!authorizationDecision.allowed()) {
                // ── THE REFUSAL ───────────────────────────────────────────────────────────
                ActiveDiscovery.Execution skipped = new ActiveDiscovery.Execution(
                        "exe-" + episodeId, store.nextSequence(PROBE_SEQUENCE), episodeId,
                        WORKSPACE_ID, world.environmentId(), described.id(), probed.key(),
                        ActiveDiscovery.Execution.NOT_EXECUTED, null, null,
                        probedForecast == null ? null : Boolean.toString(probedForecast.value()),
                        probedForecast == null ? null : probedForecast.unanimous(),
                        probedForecast == null ? List.of()
                                : probedForecast.disagreeingHypothesisIds(),
                        null, priorSurvivingCount,
                        authorization == null ? "" : authorization.id(), signal.id(), now);
                store.recordProbeExecution(skipped);
                trace.step("AUTHORIZE", "ActiveDiscovery",
                        "the probe of " + MicroWorldCodec.describe(probed) + " was REFUSED ("
                                + authorizationDecision.code() + "): "
                                + authorizationDecision.detail()
                                + "; the world was not asked and no observation was produced"
                                + "; the kernel asked the world " + probesExecuted
                                + " time(s) in this cycle");
                notes.add("the probe was refused: "
                        + authorizationDecision.detail());
                learned.add("a probe was refused before it happened: "
                        + authorizationDecision.code() + " — the world was not asked");
                closeProbeAuthority(authorization, now);
                store.closeEpisode(episodeId, now);
                listener.at(RequestCheckpoint.EPISODE_CLOSED);
                return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                        "The probe was refused: " + authorizationDecision.detail(),
                        percept, prediction, null, decision,
                        persist(trace, episodeId, now), notes);
            }
            trace.step("AUTHORIZE", "ActiveDiscovery",
                    "the probe of " + MicroWorldCodec.describe(probed) + " was authorised by "
                            + (authorization == null ? "(none — the correction is switched off)"
                                    : authorization.authorisedBy())
                            + (authorization == null ? ""
                                    : " under the capability " + authorization.requiredCapability())
                            + "; the authority binds the environment "
                            + (authorization == null ? "(none)" : authorization.environmentId())
                            + ", the experiment "
                            + (authorization == null ? "(none)" : authorization.experimentId())
                            + ", the assignment "
                            + (authorization == null ? "(none)" : authorization.assignmentKey())
                            + " and the state revision "
                            + (authorization == null ? "(none)"
                                    : authorization.boundStateRevision()));
            if (!io.matrix.cognitive.hypothesis.HypothesisConfirmation.reserveServedProbe(
                    store, workbench.storeForValidation(), WORKSPACE_ID, modelVersion,
                    probed.key(), episodeId, now)) {
                String reason = "the Stage 2 scope does not authorise another probe";
                trace.step("AUTHORIZE", "ActiveDiscovery", reason);
                closeProbeAuthority(authorization, now);
                store.closeEpisode(episodeId, now);
                listener.at(RequestCheckpoint.EPISODE_CLOSED);
                return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.REFUSED,
                        reason, percept, prediction, null, decision,
                        persist(trace, episodeId, now), notes);
            }
            observed = probeTheWorld(probed, described, world, session, episodeId, now, signal,
                    authorization, priorSurvivingCount, probedForecast);
            probesExecuted++;
            experimentExecuted = true;
            // ── THE RAW ACTUAL OBSERVATION, RECORDED THE MOMENT THE WORLD ANSWERS ────
            // The execution is written HERE — before anything else can fail — and it says
            // only what is true at this moment: the world was asked, it answered, the model
            // had predicted something, and here is whether they disagreed. It carries NO
            // case, NO post-observation survivor count and NO settled rule, because none of
            // those is true yet: the observation has not been committed. The durable applied
            // revision is a SEPARATE record, written after the commit.
            //
            // A failure after this point does NOT erase the answer. The world was asked and
            // the world answered; that is a fact about the world, and this wave does not
            // claim that it is rolled back.
            probedPredictionDisagrees = probedForecast.value() != observed.lamp();
            ActiveDiscovery.Execution executed = new ActiveDiscovery.Execution(
                    "exe-" + episodeId, store.nextSequence(PROBE_SEQUENCE), episodeId, WORKSPACE_ID,
                    world.environmentId(), described.id(), probed.key(),
                    ActiveDiscovery.Execution.EXECUTED, observed.id(), observed.lamp(),
                    Boolean.toString(probedForecast.value()), probedForecast.unanimous(),
                    probedForecast.disagreeingHypothesisIds(),
                    probedPredictionDisagrees
                            ? "the model predicted lamp=" + probedForecast.value()
                                    + " and the world answered lamp=" + observed.lamp() : null,
                    priorSurvivingCount,
                    authorization == null ? "" : authorization.id(), signal.id(), now);
            store.recordProbeExecution(executed);
            trace.step("EXECUTION", "ActiveDiscovery",
                    "the probe of " + MicroWorldCodec.describe(probed) + " was executed: the "
                            + "prior prediction was lamp=" + probedForecast.value()
                            + " (unanimous=" + probedForecast.unanimous() + ") and the "
                            + "observation was lamp=" + observed.lamp()
                            + " (observation " + observed.id() + ")"
                            + (probedPredictionDisagrees ? "; they DISAGREE" : "; they agree")
                            + "; the model held " + priorSurvivingCount + " surviving "
                            + "hypothesis(es) before the probe; the RAW observation was "
                            + "recorded at the durable position " + executed.sequence()
                            + " — what it BECAME is recorded separately, after the commit");
            listener.at(RequestCheckpoint.EXPERIMENT_EXECUTED);
            trace.step("PROBE", "MicroWorldEnvironment",
                    "the sandbox answered lamp=" + observed.lamp() + " for "
                            + MicroWorldCodec.describe(probed)
                            + " (" + probeReason + ")");
            // The world-state memory records what the world DID, with the action that
            // caused it. The hypothesis space records what the system THINKS; the two are
            // separate on purpose, and a fact the session later holds as a conflict stays
            // in the world state because the world really did answer.
            io.matrix.contract.StateTransition transition = world.apply(
                    MicroWorldStateAdapter.fact(observed,
                            io.matrix.contract.StateTransition.Cause.ACTION,
                            "act-" + episodeId + "-" + probed));
            trace.step("WORLD", "WorldStateMemory",
                    "the transition " + transition.id() + " moved the state from "
                            + transition.fromStateId() + " to " + transition.toStateId()
                            + "; changed=" + transition.changedProperties()
                            + "; the state is now at revision " + world.revision());
        }

        deadline.check("PROBE");
        // ── 7. OBSERVE: write the case and the evidence ──────────────────────
        Claim model = modelClaim();
        if (observed != null) {
            // Whether the observation CONTRADICTS the model is COMPUTED, not assumed. An
            // observation the surviving hypotheses explain is an example; an observation none
            // of them explains is a counterexample. Guessing "the lamp was off, therefore the
            // model is wrong" would make every dark observation a refutation.
            boolean explained = false;
            for (io.matrix.cognitive.microworld.RuleHypothesis hypothesis
                    : session.survivingHypotheses()) {
                if (hypothesis.evaluate(observed.input()) == observed.lamp()) {
                    explained = true;
                    break;
                }
            }
            String caseId = MicroWorldCodec.caseIdFor(observed.input(), observed.lamp());

            // ── CRJ-01-EA.1 — THE INDEPENDENT MEASUREMENT ────────────────────────────
            //
            // The measurement is taken BEFORE the observation is applied, because a verdict
            // that arrives afterwards cannot undo what the fact already did to the model: a
            // corrupted answer that excluded the true rule would already have excluded it,
            // and the exclusion would then be indistinguishable from ordinary learning.
            //
            // The identifiers are DERIVED from the episode, the assignment and the case, so
            // the same act of observing always has the same identity, a replayed request
            // writes the same occurrence rather than a second one, and the measurement can
            // be bound to the occurrence it is about before that occurrence exists.
            String evidenceId = "evd-" + io.matrix.knowledge.Ids.digest(
                    episodeId + "|" + probed.key() + "|" + caseId);
            String occurrenceId = io.matrix.knowledge.ObservationOccurrence.idForEvidence(evidenceId);
            io.matrix.knowledge.standing.EvidenceAttestation attestation = null;
            io.matrix.knowledge.standing.StandingDecision standingDecision = null;
            // The revision of the MODEL that was in force when this act of observing
            // happened. A revision is the model AND the version: naming the model alone
            // would be satisfied by every version of it, which is the same vacuous binding
            // this wave removes.
            String revisionKey = revisionKey(modelVersion);
            if (occurrenceWitness != null) {
                java.util.Optional<io.matrix.knowledge.standing.WitnessReading> reading =
                        occurrenceWitness.measure(new io.matrix.knowledge.standing.WitnessRequest(
                                probed.key(), world.environmentId(), currentEpoch(), caseId));
                if (reading.isPresent()) {
                    attestation = attestationFor(reading.get(), occurrenceId, caseId, world,
                            revisionKey, observed.lamp() ? "true" : "false", now);
                    // The EFFECTIVE standing, not merely the evaluation of the measurement: the
                    // kernel acts on this verdict BEFORE the measurement is written, and the act
                    // of observing it holds out of the model must be the act of observing the
                    // durable record will hold out. A measurement that settles nothing does not
                    // move a standing that is already settled, and a measurement that
                    // contradicts one leaves the occurrence UNRESOLVED rather than refuted.
                    standingDecision = workbench.storeForValidation().effectiveStanding(
                            attestation,
                            occurrenceContext(observed, occurrenceId, caseId, world, revisionKey,
                                    probed.key()),
                            witnessPrincipals);
                    trace.step("WITNESS", "OccurrenceStanding",
                            "the independent channel '" + reading.get().sourceId() + "' measured the "
                                    + "assignment " + probed.key() + " in the failure domain '"
                                    + reading.get().failureDomainId() + "'; the standing of the "
                                    + "occurrence is " + standingDecision.standing() + " ("
                                    + standingDecision.code() + "): " + standingDecision.reason());
                }
            }
            // A REFUTED occurrence does not constrain the model: it is held out of it, and
            // the true candidate it would have eliminated is still there. The ordinary case —
            // no channel, a channel that failed, a channel that shares the failure domain —
            // changes NOTHING: the observation is applied exactly as it was, and the system
            // simply cannot certify anything.
            boolean refuted = standingDecision != null && standingDecision.admissible()
                    && standingDecision.standing()
                            == io.matrix.knowledge.standing.OccurrenceStanding.REJECTED;
            io.matrix.cognitive.microworld.Observation effective = refuted
                    ? new io.matrix.cognitive.microworld.Observation(observed.id(), observed.input(),
                            observed.lamp(), observed.adversarial(), observed.observedAt(),
                            ObservationDisposition.REJECTED)
                    : observed;

            // W45.0. The session decides FIRST whether the observation may constrain the
            // model, and the decision is what gets persisted. Before this change the case was
            // written before the session had seen the observation, and the case carried no
            // record of what it was allowed to do to the model — so a contradiction that the
            // session deliberately kept out of its hypothesis set was applied by the next
            // session, which rebuilt itself from these cases.
            session.applyOutcome(effective);
            boolean applied = session.isApplied(effective);
            ObservationDisposition disposition = session.dispositionOf(effective);
            String dispositionReason = refuted
                    ? "an independent channel in another failure domain measured a different value, "
                            + "so this act of observing is refuted and does not constrain the model; "
                            + "the canonical case itself is not condemned"
                    : (applied
                    ? "the session applied the observation to its hypothesis set"
                    : "the observation contradicts a prediction the session made; its cause is "
                            + "unresolved, so it is held out of the active model until a review "
                            + "adjudicates it");
            // The evidence relation and the disposition are two different questions: the
            // relation says what the evidence is ABOUT, the disposition says what may be
            // BELIEVED because of it. The relation is the conservative signal here — an
            // observation the model does not explain, or one that is held, CONTRADICTS the
            // claim — but it is NOT the stronger of the two as a rule of classification.
            //
            // W45.1: the v16 -> v17 backfill used to read the relation alone, and that rule
            // preserved an OBSOLETE W44 rule: it held every observation the model did not
            // explain, while the live kernel applies such an observation. The backfill now
            // consults the cognitive error records — a disagreement with a UNANIMOUS
            // prediction is a conflict with a belief, and everything else is learning — and
            // falls back to the relation only when those records are not there. The relation
            // remains the conservative fallback, not the classification.
            boolean contradicts = !explained || !applied;
            workbench.recordObservation(WORKSPACE_ID, model.id(),
                    MicroWorldCodec.describeOutcome(observed.lamp()),
                    MicroWorldCodec.describe(observed.input()),
                    contradicts,
                    caseId,
                    disposition,
                    dispositionReason,
                    episodeId,
                    signal.id(),
                    evidenceId,
                    io.matrix.knowledge.ObservationOccurrence.legacyActId(episodeId, caseId),
                    // The CASE is not condemned by one refuted act of observing it: the case
                    // is the identity of the fact, and the verdict is about one act. The
                    // occurrence carries the verdict, and the readers that must honour it
                    // read the occurrence standing.
                    refuted ? ObservationDisposition.ELIGIBLE : null,
                    // The CIRCUMSTANCES of this act of observing. They are written with the
                    // occurrence, so that a measurement submitted later is judged against
                    // what actually happened here rather than against what the submission
                    // claims happened.
                    new io.matrix.knowledge.OccurrenceBinding(WORKSPACE_ID, occurrenceId, caseId,
                            probed.key(), world.environmentId(), currentEpoch(), revisionKey));
            if (attestation != null && standingDecision != null && standingDecision.admissible()) {
                // The store decides: it re-evaluates the submission against the trusted
                // context and writes only what its own evaluation admits.
                workbench.storeForValidation().submitAttestation(attestation,
                        occurrenceContext(observed, occurrenceId, caseId, world, revisionKey,
                                probed.key()),
                        witnessPrincipals);
            }
            observationCommitted = true;
            // ── THE DURABLE APPLIED REVISION ───────────────────────────────────────────
            // The observation is committed. Now — and only now — the facts that depend on
            // the commit exist: the case, the survivor count after the observation and the
            // rule the model settled on. They are recorded in their OWN record, so a reader
            // never has to guess whether an execution that names no case was a commit that
            // failed or a probe that never happened.
            List<RuleHypothesis> survivorsAfter = session.survivingHypotheses();
            String settledStatement = survivorsAfter.size() == 1
                    ? survivorsAfter.get(0).statement() : null;
            ActiveDiscovery.Revision revision = new ActiveDiscovery.Revision(
                    "rev-" + episodeId, store.nextSequence(PROBE_SEQUENCE), episodeId, WORKSPACE_ID,
                    "exe-" + episodeId, world.environmentId(), described.id(), probed.key(),
                    caseId, survivorsAfter.size(), settledStatement, disposition.name(), now);
            store.recordProbeRevision(revision);
            trace.step("REVISION", "ActiveDiscovery",
                    "the observation was COMMITTED as the case " + caseId + " and the model went "
                            + "from " + priorSurvivingCount + " to " + survivorsAfter.size()
                            + " surviving hypothesis(es)"
                            + (settledStatement == null ? "" : "; it settled on " + settledStatement)
                            + "; the durable applied revision was recorded at the durable "
                            + "position " + revision.sequence());
            learned.add("the observation was written as case " + caseId + " and as evidence on "
                    + "claim " + model.id() + " (the model "
                    + (explained ? "explains it" : "does NOT explain it") + ")");
            listener.at(RequestCheckpoint.OBSERVATION_COMMITTED);
            // ── THE DURABLE WORLD-MODEL VERSION ──────────────────────────────────────────
            // CRJ-01 / WORLD-MODEL-REVISION. The versioned model is written HERE, after the
            // observation is committed and after the OBSERVATION_COMMITTED checkpoint. That
            // position is deliberate: a request interrupted between the commit and this write
            // leaves a durable observation and no version, and the recovery has to repair
            // exactly that state — without asking the world again.
            //
            // Three outcomes, and the mechanism tells them apart:
            //   1. an ADMISSIBLE observation that narrows the model → a new version;
            //   2. an ADMISSIBLE observation after which NO candidate remains → a new version
            //      that declares the model INSUFFICIENT, so that the system abstains instead
            //      of settling on a candidate it cannot support;
            //   3. an INELIGIBLE or CONFLICTING observation → NO version at all. The model is
            //      not mutated by an observation the disposition keeps out of it.
            if (worldModelPolicy != null) {
                // CRJ-01 / WORLD-MODEL-REVISION. This is the LEARNING path: it is the path
                // that is allowed to write, and it is where the chain is ESTABLISHED and
                // where a pending REPAIR is performed. The answer path only reads.
                // The chain was already established or repaired before the prediction, so
                // that the prediction names a version that EXISTS.
                WorldModelRevision written = writeWorldModelVersion(session, modelVersion,
                        observed, caseId, probed, priorSurvivingCount, disposition, applied,
                        world, currentEpoch(), episodeId, now, trace);
                if (written != null) {
                    modelVersion = written;
                }
            }
            // CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the ADAPTATION LEDGER.
            //
            // Every committed observation is recorded with the epoch it was made in, and the
            // mechanism's judgement about it is recorded next to it. The judgement is made
            // HERE, where the three facts it needs are all in hand: whether the observation
            // constrained the model, whether the model was SETTLED about the assignment, and
            // whether the probe was an investigation.
            if (adaptation != null) {
                String version = modelVersion == null ? "" : modelVersion.version();
                long observationSequence = store.nextSequence(PROBE_SEQUENCE);
                // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the P3 durable evidence review. The row
                // carries the EXACT OCCURRENCE this act of observing is, so that a reader can bind
                // an occurrence to its own act instead of grouping rows by a canonical case that
                // every act of observing the same fact shares.
                adaptation.recordObservation(observed, applied,
                        store.nextSequence(PROBE_SEQUENCE), observationSequence, version, now,
                        occurrenceId);
                boolean discrepancy = !applied && probedForecast != null
                        && probedForecast.unanimous()
                        && probedForecast.value() != observed.lamp();
                if (investigation != null) {
                    adaptation.recordDiscrimination(probed.key(), observed.lamp(),
                            store.nextSequence(PROBE_SEQUENCE), version, now);
                    WorldModelRevision adjudicated = adjudicateInvestigation(adaptation,
                            modelVersion, probed, observed, remembered, episodeId, now, trace);
                    if (adjudicated != null) {
                        modelVersion = adjudicated;
                    }
                } else if (discrepancy) {
                    adaptation.recordDiscrepancy(probed.key(), probedForecast.value(),
                            observed.lamp(), store.nextSequence(PROBE_SEQUENCE), version,
                            observationSequence, now);
                    trace.step("WORLD-MODEL", "WorldAdaptation",
                            "the world answered " + observed.lamp() + " at " + probed.key()
                                    + " and the model was SETTLED about " + probedForecast.value()
                                    + " there: a PREDICTION DISCREPANCY was recorded, the model "
                                    + "did not move, and an authorised discrimination may now "
                                    + "tell a changed world from an unreliable instrument");
                }
                // ── CRJ-01-EA.1 — THE FAMILY VERDICT AND THE EVIDENCE IT RESTS ON ───────
                //
                // The legacy rule declared the family misspecified when the candidate set
                // emptied. The emptiness of a candidate set is a statement about the
                // system's OWN observations, and those observations may all come from one
                // channel that fails: a corrupted answer narrows the set exactly as a
                // correct one does, and the set empties either way. The verdict therefore
                // requires what the emptiness never carried: every candidate of the family
                // contradicted by an occurrence that INDEPENDENTLY STANDS.
                //
                // Without that, the behaviour is exactly the legacy behaviour — the model
                // abstains, the candidate set is empty — and the only thing that does NOT
                // happen is the claim that the family was refuted.
                java.util.List<io.matrix.cognitive.hypothesis.FamilyVerdictReader.Support> support =
                        familyExclusionSupport(admittedActs(revisionKey(modelVersion)));
                if (!support.isEmpty()) {
                    if (!familyVerdictAlreadyRecorded(adaptation)) {
                        adaptation.recordFamilyMisspecification(probed.key(),
                                store.nextSequence(PROBE_SEQUENCE), version, now,
                                "every candidate of the family " + adaptationPolicy.familyId() + " "
                                        + adaptationPolicy.familyVersion() + " is contradicted by an "
                                        + "occurrence that an independent channel confirmed: the "
                                        + "PRIOR is refuted, not the world, and the family is NOT "
                                        + "enlarged to hide the fact. The model abstains.",
                                support.get(0).occurrenceId(), support.get(0).caseId(),
                                io.matrix.cognitive.hypothesis.FamilyVerdictReader
                                        .supportPayload(support));
                        trace.step("WORLD-MODEL", "WorldAdaptation",
                                "the verified evidence of the epoch " + adaptation.currentEpoch()
                                        + " excludes EVERY candidate of the family "
                                        + adaptationPolicy.familyId() + " "
                                        + adaptationPolicy.familyVersion()
                                        + ": the PRIOR is refuted, the family is NOT enlarged, and "
                                        + "the model abstains");
                    }
                } else if (session.survivingHypotheses().isEmpty() && priorSurvivingCount > 0) {
                    trace.step("WORLD-MODEL", "WorldAdaptation",
                            "the candidate set is empty, but no independent evidence stands behind "
                                    + "the elimination: the family verdict is NOT declared, the model "
                                    + "abstains, and the question stays open");
                }
            }
            trace.step("OBSERVE", "CognitiveStore",
                    "the outcome was written as case " + caseId
                            + " and as evidence on claim " + model.id()
                            + "; the model " + (explained ? "explifies it" : "does NOT explain it")
                            + "; the observation's disposition is " + disposition.name()
                            + (applied ? "" : " and it does NOT constrain the active model"));

            // A prediction error has two forms, and both are worth recording. The first is a
            // CONFIDENT wrong answer: the model settled on a value and the outcome says
            // otherwise. The second is an outcome NO hypothesis explains: the model has no
            // account of what it saw at all. The second is not a wrong prediction, so it is
            // recorded with a different disposition — a missing condition is a different
            // problem from a wrong model.
            boolean confidentlyWrong = probedForecast.unanimous()
                    && probedForecast.value() != observed.lamp();
            boolean unexplained = !explained;
            if (confidentlyWrong || unexplained) {
                String expected = confidentlyWrong
                        ? Boolean.toString(probedForecast.value())
                        : "no hypothesis in the model explains this observation";
                error = new ErrorSignal("err-" + episodeId, WORKSPACE_ID,
                        probedPrediction.id(),
                        expected,
                        Boolean.toString(observed.lamp()), 1.0,
                        confidentlyWrong ? ErrorSignal.Disposition.UNRESOLVED
                                : ErrorSignal.Disposition.MISSING_CONDITION,
                        "micro-world-hypothesis-set", "v1", List.of(caseId), now);
                store.recordError(error);
                trace.step("ERROR", "CognitiveKernel",
                        "the observation and the model disagree; the error names the model "
                                + "that made it, keeps the prediction, and is left open until "
                                + "more evidence arrives");
                CognitiveTask task = investigationTask(episodeId, now);
                store.recordTask(task);
                trace.step("TASK", "CognitiveKernel",
                        "a bounded internal task was generated: " + task.id()
                                + " budget=" + task.budgetWallClockMillis() + "ms"
                                + " actions=" + task.allowedActions());
                notes.add("a bounded investigation task was generated: " + task.id());
                learned.add("the disagreement was recorded as an error and a bounded "
                        + "investigation task was generated: " + task.id());
            }
        }

        deadline.check("OBSERVE");
        // ── 8. LEARN: write the procedure of the settled model, and say what it rests on ──
        Procedure promotion = procedureOfTheSettledModel(session, remembered, episodeId, now);
        procedureChanged = promotion != null;
        if (promotion != null && lastProcedureWasWritten) {
            trace.step("LEARN", "CognitiveKernel",
                    "the procedure " + promotion.id() + " was written: " + promotion.name()
                            + "; it rests on " + promotion.validationCases() + " case(s) of "
                            + promotion.validationKind() + " evidence (agreement "
                            + promotion.validationAgreement() + "); " + promotion.validationNote());
            notes.add("a procedure was written from the settled model: " + promotion.id()
                    + " (" + promotion.validationKind() + ")");
            learned.add("a procedure was written from the settled model: " + promotion.id()
                    + " — " + promotion.validationNote());
        } else if (promotion != null) {
            trace.step("LEARN", "CognitiveKernel",
                    "the procedure " + promotion.id() + " was learned in episode "
                            + promotion.learnedInEpisode() + " and stands unchanged; it rests on "
                            + promotion.validationCases() + " case(s) of "
                            + promotion.validationKind() + " evidence");
            notes.add("the procedure " + promotion.id() + " was reused from the procedural "
                    + "memory; it was learned in episode " + promotion.learnedInEpisode());
        } else {
            trace.step("LEARN", "CognitiveKernel",
                    lastPromotionRefusal == null
                            ? "no procedure was written: the model has not settled on a single "
                                    + "hypothesis yet"
                            : lastPromotionRefusal);
            notes.add("the fast path is an in-sample derived shortcut of the reference; it is "
                    + "not a validated procedure");
        }

        deadline.check("LEARN");
        // ── 9. REGULATE ───────────────────────────────────────────────────────
        List<RegulatoryEvent> events = new ArrayList<>();
        if (observed != null && !forecast.unanimous()) {
            // The assignment was new AND the model could not settle it. That is novelty and
            // uncertainty together, which is exactly what the regulator is for: it raises the
            // drives that make the system ask for more evidence, and it raises no drive that
            // could change a fact or a permission.
            events.add(new RegulatoryEvent(
                    io.matrix.cognitive.neuromodulation.RegulatoryEvent.Kind.NOVEL_INPUT,
                    1.0, "disagreeing-hypotheses"));
        }
        if (error != null) {
            events.add(new RegulatoryEvent(
                    io.matrix.cognitive.neuromodulation.RegulatoryEvent.Kind.PREDICTION_ERROR,
                    error.magnitude(), "prediction-error"));
        }
        RegulatoryState next = regulator.evolve(regulator.state(), events);
        trace.step("REGULATE", "RegulationController",
                "the drives now read " + next.held().size() + " dimension(s); the bias on the "
                        + "cost preference is " + bias.costWeightMultiplier());
        // W45.0. The new state and the provenance of the change are written in ONE
        // transaction, so the durable state and the reason for it cannot disagree. The event
        // ids carry the episode, so a replay of the same episode is refused rather than
        // applied twice.
        List<CognitiveStore.RegulatoryEventRecord> regulatoryRecords = new ArrayList<>();
        for (int index = 0; index < events.size(); index++) {
            regulatoryRecords.add(new CognitiveStore.RegulatoryEventRecord(
                    episodeId + "-reg-" + index, WORKSPACE_ID, episodeId,
                    events.get(index).kind().name(), events.get(index).magnitude(),
                    events.get(index).source(), now));
        }
        long regulatoryVersion = store.recordRegulatoryState(WORKSPACE_ID, next, now,
                regulatoryRecords);
        listener.at(RequestCheckpoint.REGULATION_PERSISTED);
        trace.step("REGULATE", "CognitiveStore",
                "the regulatory state was persisted at version " + regulatoryVersion
                        + " with " + regulatoryRecords.size() + " event(s) of provenance");

        // ── 10. REFLECT ───────────────────────────────────────────────────────
        // W51 §4 — the reflection. The cycle evaluates ITSELF: what it attempted, which
        // method it chose and why, what it predicted, what happened, what it learned and
        // what is still uncertain. The decisions it carries are things that can be carried
        // out — prefer a method, withdraw a method, leave a proposition unresolved — and
        // they are produced by the outcome, not by a feeling about the outcome.
        learned.add("the model holds " + session.survivingHypotheses().size()
                + " surviving hypothesis(es) over " + remembered.size() + " remembered case(s)");
        List<String> uncertainties = new ArrayList<>();
        if (remoteUncertainty != null) {
            // The delegation's own uncertainty belongs to the cycle's uncertainty, and the
            // reflection turns it into a decision that can be carried out: leave the
            // proposition unresolved, and say which request left it that way.
            uncertainties.add(remoteUncertainty);
        }
        if (!forecast.unanimous()) {
            uncertainties.add("the surviving hypotheses disagree: "
                    + forecast.disagreeingHypothesisIds().size() + " of them");
        }
        if (session.quarantinedObservations().size() > 0) {
            uncertainties.add("the session holds " + session.quarantinedObservations().size()
                    + " observation(s) as unresolved conflicts");
        }
        if (error != null) {
            uncertainties.add("the prediction and the observation disagree: "
                    + error.disposition());
        }
        io.matrix.contract.Reflection reflection = io.matrix.cognitive.reflection.CycleReflection.of(
                episodeId, "task-" + episodeId, decision, prediction, error, computed,
                learned, uncertainties, now);
        trace.step("REFLECT", "CycleReflection",
                "the cycle evaluated itself: the method " + reflection.methodId()
                        + " is " + (reflection.reuseMethod() ? "reusable" : "NOT reusable")
                        + "; " + reflection.learned().size() + " thing(s) learned; "
                        + reflection.uncertainties().size() + " uncertainty(ies) remaining; "
                        + reflection.decisions().size() + " decision(s) produced");

        // ── 11. ANSWER ────────────────────────────────────────────────────────
        deadline.check("REFLECT");
        String answer = answerFor(forecast, computed, observed, error);
        trace.step("ANSWER", "CognitiveKernel", answer);
        closeProbeAuthority(authorization, now);
        store.closeEpisode(episodeId, now);
        listener.at(RequestCheckpoint.EPISODE_CLOSED);
        LearningTrace completed = persist(trace, episodeId, now);
        listener.at(RequestCheckpoint.OUTCOME_PERSISTED);
        // W52 §3 — the CANONICAL form of the cycle. The runtime holds its own vocabulary —
        // its own prediction, its own percept, the micro-world's own hypotheses and
        // experiment — and the canonical vocabulary is the one the rest of the system
        // exchanges. This is the explicit boundary between them: one named, pure, tested
        // mapping, and the cycle's outcome carries both.
        io.matrix.contract.CognitiveCycle canonical =
                io.matrix.cognitive.canonical.CanonicalCycleBuilder.build(
                        new io.matrix.cognitive.canonical.CycleFacts(
                                episodeId, now, signal.id(), signal.channel(),
                                requested == null ? null
                                        : MicroWorldCodec.describe(requested),
                                percept, session.survivingHypotheses(), experiment, prediction,
                                observed, error, decision, world, procedure, completed,
                                reflection, selection.method().capability().id()));
        return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.COMPLETED, answer,
                percept, prediction, error, decision, completed, notes, reflection, canonical);
        } catch (CycleTimeoutException timeout) {
            // W45.0. The cycle ran out of its budget. The episode ends, the trace is kept, and
            // the notes say exactly what had already happened — so that a reader can tell an
            // interrupted cycle from a cycle that never ran, and from a cycle that finished.
            notes.add("the cycle ran out of its " + timeout.budgetMillis()
                    + "ms budget at the " + timeout.phase() + " phase, after "
                    + timeout.elapsedMillis() + "ms");
            notes.add("an experiment was executed: " + experimentExecuted);
            notes.add("an observation was committed: " + observationCommitted);
            notes.add("the procedure state changed: " + procedureChanged);
            notes.add("the side effects that had already happened are NOT rolled back");
            trace.step("TIMEOUT", "CycleDeadline", timeout.getMessage()
                    + "; experiment-executed=" + experimentExecuted
                    + " observation-committed=" + observationCommitted
                    + " procedure-changed=" + procedureChanged);
            store.closeEpisode(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.RESOURCE_LIMITED,
                    "The cognitive cycle ran out of its budget: " + timeout.getMessage(),
                    percept, prediction, error, decision, persist(trace, episodeId, now), notes);
        } catch (RuntimeException failure) {
            // W45.1. A controlled runtime failure is a TERMINAL state of the cycle, not a
            // normal answer and not an abandoned episode.
            //
            // Before W45.1 an exception after `startEpisode` left the episode OPEN and the
            // caller got a stack trace: the store said the cycle was still running, and the
            // request looked like it had never happened. Now the episode is closed, the
            // trace records where the cycle stopped, and the outcome says FAILED — which the
            // request lifecycle stores, so that a retry REPLAYS the failure instead of
            // repeating the work.
            notes.add("the cycle failed: " + failure.getClass().getSimpleName()
                    + (failure.getMessage() == null ? "" : ": " + failure.getMessage()));
            notes.add("an experiment was executed: " + experimentExecuted);
            notes.add("an observation was committed: " + observationCommitted);
            notes.add("the procedure state changed: " + procedureChanged);
            notes.add("the side effects that had already happened are NOT rolled back");
            trace.step("FAILURE", "CognitiveKernel",
                    failure.getClass().getSimpleName()
                            + (failure.getMessage() == null ? "" : ": " + failure.getMessage())
                            + "; experiment-executed=" + experimentExecuted
                            + " observation-committed=" + observationCommitted
                            + " procedure-changed=" + procedureChanged);
            closeAfterFailure(episodeId, now);
            return new CognitiveOutcome(episodeId, CognitiveOutcome.Status.FAILED,
                    "The cognitive cycle failed: " + failure.getClass().getSimpleName()
                            + (failure.getMessage() == null ? "" : ": " + failure.getMessage()),
                    percept, prediction, error, decision, persist(trace, episodeId, now), notes);
        }
    }

    /**
     * Closes an episode whose cycle failed.
     *
     * <p>The close must not fail the failure: an episode that cannot be closed because the
     * store is unhappy is a second problem, and the first one must still be reported. The
     * interruption is therefore recorded as well, so that the episode carries a terminal
     * event even when the close itself failed.</p>
     *
     * @param episodeId the episode of the failed cycle
     * @param now       the instant of the failure
     */
    private void closeAfterFailure(String episodeId, String now) {
        try {
            store.closeEpisode(episodeId, now);
            // An authority that was issued and never closed would leave the workspace
            // holding an OPEN permission for a probe that failed. It is closed here, on the
            // failure path as well as on the normal one.
            store.closeTask(WORKSPACE_ID, "tsk-probe-" + episodeId, CognitiveTask.STATUS_STOPPED,
                    now);
        } catch (RuntimeException e) {
            store.interruptEpisode(episodeId,
                    "the episode could not be closed normally: " + e.getMessage(), now);
        }
    }


    /**
     * Writes the trace of a cycle into the episode's event stream.
     *
     * <p>The trace is the record of WHY an answer was reached, and a record that lives only in
     * the response is a record that disappears with the process. It is written here, step by
     * step, so that {@code GET /v1/cognitive/trace/{episodeId}} returns the same thing after a
     * restart as it did during the cycle.</p>
     *
     * @param builder the builder of the cycle's trace
     * @param episodeId the episode the trace belongs to
     * @param occurredAt the instant of the cycle
     * @return the trace, built
     */
    private LearningTrace persist(LearningTrace.Builder builder, String episodeId, String occurredAt) {
        LearningTrace trace = builder.build();
        long sequence = 0L;
        for (LearningTrace.Step step : trace.steps()) {
            store.appendEvent(episodeId + "-evt-" + sequence, episodeId, sequence,
                    step.phase(), step.actor(), step.detail(), occurredAt);
            sequence++;
        }
        return trace;
    }

    private static String answerFor(HypothesisPrediction forecast, Boolean computed,
                                    Observation observed, ErrorSignal error) {
        if (error != null) {
            return "The prediction and the observation disagree. The error is recorded; the model "
                    + "was not rewritten.";
        }
        if (observed != null) {
            return "The experiment was run and the outcome observed: lamp="
                    + observed.lamp() + ".";
        }
        if (computed != null) {
            return "lamp=" + computed + ".";
        }
        if (!forecast.unanimous()) {
            return "The model does not settle this case: the surviving hypotheses disagree.";
        }
        return "lamp=" + forecast.value() + ".";
    }

    /**
     * Promotes the fast path when, and only when, it agrees with the reference on INDEPENDENT
     * cases.
     *
     * <p><b>W45.0 changed what this method may do.</b> The W44 version validated the fast
     * path against the reference on {@code remembered} — the very observations the model was
     * built from — and then reported the agreement as a "held-out validation". That was an
     * in-sample consistency check wearing the name of a validation: it showed that the cheap
     * path computes what the expensive path computes, and it said nothing about whether the
     * model is right about the world.</p>
     *
     * <p>The candidate validation set is now computed honestly: it is the recorded
     * observations the model was <b>not</b> built from. A held observation is not in it — a
     * contradiction is a conflict to be adjudicated, not evidence — and an observation the
     * model already consumed is not in it either.</p>
     *
     * <p><b>In the lamp world that set is always empty, and that is a fact about the world
     * rather than a bug.</b> The domain has four assignments; a truth table over four rows is
     * determined only when all four have been observed; so a model that has SETTLED has seen
     * the whole domain, and there is nothing left to observe independently. Splitting the same
     * four rows in two and calling the halves independent is not something the domain
     * supports. So <b>nothing is promoted</b>, and the fast path is used as what it actually
     * is: an algebraic shortcut of the reference over the same model-eligible data, with the
     * reference still there to take over whenever the shortcut's precondition does not
     * hold.</p>
     *
     * @return the promoted procedure, or null when nothing was promoted
     */
    /**
     * W53 — THE PROCEDURE OF THE SETTLED MODEL, AND WHAT IT RESTS ON.
     *
     * <p><b>What the wave changed and why.</b> The W45 finding was that the lamp world's
     * input domain is exhausted once the model settles, so no observation can be both
     * independent of the model and available — and the W45 code therefore wrote NOTHING
     * down and said that the fast path was "an in-sample derived shortcut of the reference,
     * not as a validated procedure". That was half true: the shortcut was used, and its
     * standing was never recorded, so the system's procedural memory was empty and the
     * system could not say that it had learned a procedure.</p>
     *
     * <p><b>What is written now.</b> When the model settles on exactly one hypothesis, the
     * system writes the procedure down: the rule it encodes, the precondition under which
     * it applies, the method it falls back to, and — the part that matters — WHAT ITS
     * STANDING RESTS ON. When there is no independent evidence, the record says
     * {@link ValidationKind#IN_SAMPLE}: the agreement was measured over the cases the model
     * was built from, which is a consistency check and licenses the shortcut, and is not
     * evidence that the model generalises. When there IS independent evidence, the record
     * says {@link ValidationKind#INDEPENDENT} and the procedure is a validated one.</p>
     *
     * <p><b>Why the exhaustion is a fact and not a defect.</b> The hypothesis space is the
     * set of all functions of the environment's inputs: with V inputs there are 2^(2^V)
     * candidates, and each observation of a distinct assignment eliminates exactly half of
     * them, so the model settles only after every assignment the domain has been observed.
     * A model that has settled has therefore seen the whole domain, and there is nothing
     * left to observe independently. Splitting the same rows in two and calling the halves
     * independent is a claim the domain cannot support. The test that proves this for the
     * micro-world is in the wave's own scope.</p>
     *
     * @param session    the session, holding what the model was built from
     * @param remembered every observation the workspace holds
     * @param episodeId  the episode the procedure is written in
     * @param now        the instant of the writing
     * @return the procedure, or null when the model has not settled
     */
    // ── CRJ-01 / WORLD-MODEL-REVISION ───────────────────────────────────────

    /**
     * Brings the durable model chain into agreement with the model the session was rebuilt
     * from.
     *
     * <p><b>Why this is needed.</b> The observation and the version are two writes, and a
     * request that died between them leaves the workspace with a durable observation and a
     * chain that does not describe the model the observation produced. On the next start the
     * restored model and the recorded chain disagree, and a prediction attributed to the chain
     * would be attributed to a model that no longer exists.</p>
     *
     * <p><b>Why the recovery does not re-probe.</b> The world already answered; the answer is
     * durable. Asking again would produce a second answer to a question that was already
     * answered, and it would move the world's own counter — the witness that says how often
     * the system asked. The repair reads the restored model and writes a version that NAMES
     * the discrepancy.</p>
     *
     * @param session    the rebuilt session
     * @param remembered the durable observations the session was rebuilt from
     * @param world      the rebuilt world state
     * @param episodeId  the episode the repair belongs to
     * @param now        the instant of the repair
     * @param trace      the cycle's trace
     * @return the version the model is at, or null when the mechanism is not in force
     */
    /**
     * What the RESTORE path learns about the durable model — and it only LEARNS.
     *
     * @param pending whether the chain and the rebuilt model disagree
     * @param current the chain's current version, or null when there is no chain yet
     * @param reason the words that say what disagrees, when something does
     */
    private record WorldModelRecovery(boolean pending, WorldModelRevision current, String reason) {
    }

    /**
     * DETECTS whether the durable chain and the rebuilt model disagree.
     *
     * <p>This method <b>writes nothing</b>. The repair of a disagreement writes a version,
     * and a version is a change of the model's durable state; the answer path must not make
     * one. The repair is performed by {@link #repairWorldModel}, which the LEARNING path
     * calls, and an answer that arrives while a repair is pending fails closed.</p>
     *
     * @return what the restore learned
     */
    private WorldModelRecovery detectWorldModelRecovery(MicroWorldSession session,
                                                        List<Observation> remembered,
                                                        WorldStateMemory world,
                                                        String episodeId, String now,
                                                        LearningTrace.Builder trace) {
        if (worldModelPolicy == null) {
            return new WorldModelRecovery(false, null, "");
        }
        List<String> survivors = new ArrayList<>();
        for (RuleHypothesis hypothesis : session.survivingHypotheses()) {
            survivors.add(hypothesis.id());
        }
        WorldModelRevision current = store.activeWorldModelRevision(WORKSPACE_ID,
                worldModelPolicy.modelId());
        if (current == null) {
            // There is no chain yet. The model has to be ESTABLISHED, and that is a write:
            // it belongs to the learning path, which is the path allowed to write.
            trace.step("WORLD-MODEL", "WorldModelRevision",
                    "the model " + worldModelPolicy.modelId() + " has no durable version yet; "
                            + "the model will be established on the learning path, which is "
                            + "the path that is allowed to write");
            return new WorldModelRecovery(false, null, "");
        }
        if (current.survivingHypothesisIds().equals(survivors)) {
            return new WorldModelRecovery(false, current, "");
        }
        // The restored model and the chain disagree: the signature of a request that died
        // between the commit and the version.
        String reason = "the durable model was rebuilt from " + remembered.size()
                + " committed observation(s) and holds " + survivors.size()
                + " candidate(s), while the last recorded version " + current.version()
                + " held " + current.survivorCount();
        trace.step("WORLD-MODEL", "WorldModelRevision",
                "the restored model and the recorded chain DISAGREED: the chain was at version "
                        + current.version() + " with " + current.survivorCount()
                        + " candidate(s) and the rebuilt model holds " + survivors.size()
                        + "; a repair is PENDING. The repair writes a version, so it happens "
                        + "on the learning path; an answer that arrives before it FAILS CLOSED, "
                        + "and the world is not asked again either way");
        return new WorldModelRecovery(true, current, reason);
    }

    /**
     * REPAIRS the durable chain when the restored model and the chain disagree.
     *
     * <p>Only the learning path calls this. The version it writes names the observation that
     * was committed before the process died, so that the record of what the world said is
     * durable and is not lost; it does not probe the world and it does not re-ask the
     * interrupted question.</p>
     *
     * @return the reconciled version
     */
    private WorldModelRevision repairWorldModel(WorldModelRecovery recovery,
                                                MicroWorldSession session,
                                                List<Observation> remembered,
                                                WorldStateMemory world,
                                                String epoch, String episodeId, String now,
                                                LearningTrace.Builder trace) {
        WorldModelRevision current = recovery.current();
        List<String> survivors = new ArrayList<>();
        for (RuleHypothesis hypothesis : session.survivingHypotheses()) {
            survivors.add(hypothesis.id());
        }
        String sourceCase = remembered.isEmpty() ? null
                : MicroWorldCodec.caseIdFor(remembered.get(remembered.size() - 1).input(),
                        remembered.get(remembered.size() - 1).lamp());
        String sourceObservation = remembered.isEmpty() ? null
                : remembered.get(remembered.size() - 1).id();
        String sourceAssignment = remembered.isEmpty() ? null
                : remembered.get(remembered.size() - 1).assignmentKey();
        WorldModelRevision reconciled = new WorldModelRevision(worldModelPolicy.modelId(),
                store.nextWorldModelVersion(WORKSPACE_ID, worldModelPolicy.modelId()),
                WORKSPACE_ID, episodeId, store.nextSequence(PROBE_SEQUENCE), world.environmentId(),
                epoch, worldModelPolicy.familyId(), worldModelPolicy.familyVersion(),
                current.version(), survivors, survivors.size(), current.survivorCount(),
                sourceObservation, sourceCase, sourceAssignment,
                WorldModelRevision.DISPOSITION_RECONCILED,
                "RECONCILED after an interrupted request: " + recovery.reason()
                        + "; the world was NOT asked again and the interrupted question was "
                        + "NOT re-probed",
                worldModelPolicy.assumptions(), worldModelPolicy.scope(),
                // The state is COMPUTED, never assumed. A reconciled model with no candidate
                // left is INSUFFICIENT, and the served route must ABSTAIN on it rather than
                // try to predict from nothing.
                stateOf(session, survivors), now);
        store.recordWorldModelRevision(reconciled);
        trace.step("WORLD-MODEL", "WorldModelRevision",
                "the chain was REPAIRED: a reconciled version " + reconciled.version()
                        + " was written with " + survivors.size() + " candidate(s), and the "
                        + "world was not asked again");
        return reconciled;
    }

    /**
     * ESTABLISHES the model when the workspace has no chain yet.
     *
     * <p>Only the learning path calls this. The version it writes is truthful about the
     * observations the workspace already held: a workspace that already had durable
     * observations has an ALREADY NARROWED model, and a record that says "no observation
     * has constrained it yet" would be a lie in a durable record.</p>
     *
     * @return the initial version
     */
    private WorldModelRevision establishWorldModel(MicroWorldSession session,
                                                   WorldStateMemory world, String epoch,
                                                   String episodeId, String now,
                                                   LearningTrace.Builder trace) {
        List<String> survivors = new ArrayList<>();
        for (RuleHypothesis hypothesis : session.survivingHypotheses()) {
            survivors.add(hypothesis.id());
        }
        int appliedCount = session.appliedObservations().size();
        boolean builtFromPrior = appliedCount > 0;
        WorldModelRevision initial = new WorldModelRevision(worldModelPolicy.modelId(),
                store.nextWorldModelVersion(WORKSPACE_ID, worldModelPolicy.modelId()),
                WORKSPACE_ID, episodeId, store.nextSequence(PROBE_SEQUENCE),
                world.environmentId(), epoch, worldModelPolicy.familyId(),
                worldModelPolicy.familyVersion(), null, survivors, survivors.size(),
                survivors.size(), null, null, null,
                builtFromPrior ? WorldModelRevision.DISPOSITION_PRIOR
                        : WorldModelRevision.DISPOSITION_INITIAL,
                builtFromPrior
                        ? "the initial model of the family " + worldModelPolicy.familyId()
                                + " " + worldModelPolicy.familyVersion() + " of a workspace "
                                + "that ALREADY held " + appliedCount + " committed "
                                + "observation(s): the model was rebuilt from them and holds "
                                + survivors.size() + " candidate(s). The count before those "
                                + "observations was never recorded, because the mechanism was "
                                + "not in force then, and no observation has constrained the "
                                + "model SINCE."
                        : "the initial model of the family " + worldModelPolicy.familyId()
                                + " " + worldModelPolicy.familyVersion() + "; no observation has "
                                + "constrained it yet, and it holds " + survivors.size()
                                + " candidate(s)",
                worldModelPolicy.assumptions(), worldModelPolicy.scope(),
                stateOf(session, survivors), now);
        store.recordWorldModelRevision(initial);
        trace.step("WORLD-MODEL", "WorldModelRevision",
                "the model " + initial.id() + " is ESTABLISHED at version " + initial.version()
                        + " with " + initial.survivorCount() + " candidate(s) of the family "
                        + worldModelPolicy.familyId() + " " + worldModelPolicy.familyVersion());
        return initial;
    }

    /**
     * Writes the version of the model that an observation produced.
     *
     * <p>Three outcomes, and the mechanism tells them apart:</p>
     * <ol>
     *   <li>the observation's disposition does <b>not</b> constrain the model — nothing is
     *       written at all, and the active version is left alone;</li>
     *   <li>the observation constrains the model and candidates remain — a new version, and
     *       the survivors of the new version are a strict subset of the old ones;</li>
     *   <li>the observation constrains the model and <b>no</b> candidate remains — a new
     *       version that declares the model INSUFFICIENT, so that the system abstains rather
     *       than settling on a candidate that the world has already contradicted.</li>
     * </ol>
     *
     * <p><b>Why an observation that changes nothing writes no version.</b> The chain is the
     * model's history of CHANGES. An observation the surviving candidates already explained
     * leaves the model exactly as it was, and a version that says "the same model, again"
     * would make the chain longer without making it more informative. The observation is
     * still durable — it is a case, and the probe's own revision row names its disposition —
     * but the MODEL did not move, so the chain does not move either.</p>
     *
     * @return the version that was written, or null when nothing was written
     */
    private WorldModelRevision writeWorldModelVersion(MicroWorldSession session,
                                                      WorldModelRevision parent,
                                                      Observation observed, String caseId,
                                                      WorldInput probed, int priorSurvivingCount,
                                                      ObservationDisposition disposition,
                                                      boolean applied, WorldStateMemory world,
                                                      String epoch,
                                                      String episodeId, String now,
                                                      LearningTrace.Builder trace) {
        if (!applied || !disposition.constrainsModel()) {
            trace.step("WORLD-MODEL", "WorldModelRevision",
                    "the observation " + observed.id() + " has the disposition "
                            + disposition.name() + ", which does NOT constrain the model: no "
                            + "version was written and the active version is unchanged");
            return null;
        }
        List<String> survivors = new ArrayList<>();
        for (RuleHypothesis hypothesis : session.survivingHypotheses()) {
            survivors.add(hypothesis.id());
        }
        List<String> before = parent == null ? List.of() : parent.survivingHypothesisIds();
        if (survivors.equals(before)) {
            trace.step("WORLD-MODEL", "WorldModelRevision",
                    "the observation " + observed.id() + " is admissible and the model ALREADY "
                            + "explained it: the survivors are unchanged at " + survivors.size()
                            + ", the model did not move, and no version was written");
            return null;
        }
        boolean exhausted = survivors.isEmpty();
        String state = stateOf(session, survivors);
        String reason = exhausted
                ? "the observation " + observed.id() + " at " + probed.key() + " was applied and "
                        + "NO candidate of the family " + worldModelPolicy.familyId() + " "
                        + worldModelPolicy.familyVersion() + " remains consistent with it; the "
                        + "admissible family is exhausted, so the model declares itself "
                        + "INSUFFICIENT and will abstain rather than settle on a candidate the "
                        + "world has contradicted"
                : state != null && state.startsWith(WorldModelRevision.STATE_INSUFFICIENT)
                        ? "the observation " + observed.id() + " at " + probed.key() + " was "
                                + "applied to the model; the survivors went from "
                                + priorSurvivingCount + " to " + survivors.size() + ", and "
                                + exhaustionReason(session) + ": the model has not settled on "
                                + "a single candidate, so it declares itself INSUFFICIENT and "
                                + "abstains where its candidates disagree"
                        : "the observation " + observed.id() + " at " + probed.key() + " was "
                                + "applied to the model; the survivors went from "
                                + priorSurvivingCount + " to " + survivors.size() + ", and the "
                                + "candidates it eliminated are exactly those the observation "
                                + "contradicts";
        WorldModelRevision written = new WorldModelRevision(worldModelPolicy.modelId(),
                store.nextWorldModelVersion(WORKSPACE_ID, worldModelPolicy.modelId()),
                WORKSPACE_ID, episodeId, store.nextSequence(PROBE_SEQUENCE),
                world.environmentId(), epoch, worldModelPolicy.familyId(),
                worldModelPolicy.familyVersion(),
                parent == null ? null : parent.version(),
                survivors, survivors.size(), priorSurvivingCount,
                observed.id(), caseId, probed.key(), disposition.name(), reason,
                worldModelPolicy.assumptions(), worldModelPolicy.scope(),
                state, now);
        store.recordWorldModelRevision(written);
        trace.step("WORLD-MODEL", "WorldModelRevision",
                "the model " + written.id() + " advanced from version "
                        + (parent == null ? "(none)" : parent.version()) + " to version "
                        + written.version() + "; the state is " + written.state()
                        + "; the survivors went from " + priorSurvivingCount + " to "
                        + survivors.size());
        return written;
    }

    // ── CRJ-01 / DYNAMIC-WORLD-ADAPTATION — THE EPOCH AND THE INVESTIGATION ─────

    /**
     * The outcome of an epoch advance.
     *
     * @param version  the version that is now the model, unchanged when nothing advanced
     * @param advanced whether the epoch advanced
     */
    private record EpochAdvance(WorldModelRevision version, boolean advanced) {
    }

    /**
     * Advances the epoch when the world has announced a regime the model is not in.
     *
     * <p>An announcement that arrives when the mechanism knows no regime at all is a
     * <b>binding</b>: the world is telling the mechanism which regime it is in and there is
     * nothing to compare it against. Only an announcement that DIFFERS from a regime the
     * mechanism already knows is a change, and only a change advances the epoch.</p>
     *
     * @param adaptation the mechanism
     * @param parent     the current model version
     * @param session    the session the cycle is reasoning with
     * @param episodeId  the episode
     * @param now        the instant of the write
     * @param trace      the trace to narrate into
     * @return what happened
     */
    private EpochAdvance advanceEpoch(WorldAdaptationMechanism adaptation,
                                      WorldModelRevision parent, MicroWorldSession session,
                                      String episodeId, String now, LearningTrace.Builder trace) {
        Optional<String> announced = adaptation.announcedRegime();
        if (announced.isEmpty()) {
            if (adaptation.announcementUnbound()) {
                // The announcement could not be checked against an environment. It is
                // trusted but UNBOUND, and the record says so rather than letting a
                // checkless claim look like a checked one.
                trace.step("WORLD-MODEL", "WorldAdaptation",
                        "the world announced a regime but the announcement is UNBOUND: neither "
                                + "the policy nor the environment names the environment the model "
                                + "is bound to, so the announcement's origin could not be checked. "
                                + "It is not used to advance the epoch, and the model did not move.");
            }
            return new EpochAdvance(parent, false);
        }
        if (adaptation.knownRegime().isBlank()) {
            adaptation.recordRegimeBinding(announced.get(), store.nextSequence(PROBE_SEQUENCE),
                    parent == null ? "" : parent.version(), now);
            trace.step("WORLD-MODEL", "WorldAdaptation",
                    "the world announced the regime " + announced.get() + " and the mechanism "
                            + "knew no regime before: the announcement BINDS the epoch "
                            + adaptation.currentEpoch() + " to that regime and it is NOT a "
                            + "change — the epoch stays the epoch and the model stays the model");
            return new EpochAdvance(parent, false);
        }
        if (announced.get().equals(adaptation.knownRegime())) {
            return new EpochAdvance(parent, false);
        }
        String newEpoch = adaptation.nextEpoch();
        long boundary = store.nextSequence(PROBE_SEQUENCE);
        String reason = "the world announced the regime " + announced.get() + " and the "
                + "mechanism was in the regime " + adaptation.knownRegime() + ": the world "
                + "changed regime, and the announcement is TRUSTED — it carries the regime "
                + "identity only, never the rule, never a corner and never an outcome";
        List<WorldAdaptationEvent> announcement = List.of(adaptation.announcementEvent(newEpoch,
                boundary, announced.get(), store.nextSequence(PROBE_SEQUENCE),
                parent == null ? "" : parent.version(), now));
        WorldModelRevision successor = establishEpochVersion(adaptation, parent, newEpoch,
                boundary, announced.get(), "", reason, announcement, episodeId, now, trace);
        trace.step("WORLD-MODEL", "WorldAdaptation",
                "the epoch advanced from " + adaptation.currentEpoch() + " to " + newEpoch
                        + " on a TRUSTED announcement; the model of the new epoch starts from "
                        + "the whole frozen family and does NOT inherit the constraints of the "
                        + "epoch it replaces");
        return new EpochAdvance(successor, true);
    }

    /**
     * Writes the version that starts a new epoch, together with the ledger events that
     * establish it — in ONE transaction.
     *
     * <p>The version says which epoch the model is in; the ledger says why that epoch exists.
     * Either half alone would be a claim nothing backs, so they land together.</p>
     *
     * @param adaptation    the mechanism
     * @param parent        the version the new epoch's version replaces
     * @param newEpoch      the new epoch's identity
     * @param boundary      the durable position at which the epoch starts
     * @param regimeId      the regime identity, empty when the world did not announce one
     * @param assignmentKey the assignment the change was noticed at
     * @param reason        the grounds, in words
     * @param extra         further ledger events to write with it
     * @param episodeId     the episode
     * @param now           the instant of the write
     * @param trace         the trace to narrate into
     * @return the version that starts the epoch
     */
    private WorldModelRevision establishEpochVersion(WorldAdaptationMechanism adaptation,
                                                     WorldModelRevision parent, String newEpoch,
                                                     long boundary, String regimeId,
                                                     String assignmentKey, String reason,
                                                     List<WorldAdaptationEvent> extra,
                                                     String episodeId, String now,
                                                     LearningTrace.Builder trace) {
        List<String> family = new ArrayList<>();
        for (RuleHypothesis candidate : adaptationPolicy.effectiveSpace().candidates()) {
            family.add(candidate.id());
        }
        long sequence = store.nextSequence(PROBE_SEQUENCE);
        long candidateSequence = store.nextSequence(PROBE_SEQUENCE);
        long establishedSequence = store.nextSequence(PROBE_SEQUENCE);
        String version = store.nextWorldModelVersion(WORKSPACE_ID, adaptationPolicy.modelId());
        WorldModelRevision successor = new WorldModelRevision(adaptationPolicy.modelId(), version,
                WORKSPACE_ID, episodeId, sequence,
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID, newEpoch,
                adaptationPolicy.familyId(), adaptationPolicy.familyVersion(),
                parent == null ? null : parent.version(), family, family.size(),
                parent == null ? 0 : parent.survivorCount(), "", "", assignmentKey,
                WorldModelRevision.DISPOSITION_EPOCH, reason, adaptationPolicy.assumptions(),
                adaptationPolicy.scope(), WorldModelRevision.STATE_ACTIVE, now);
        List<WorldAdaptationEvent> events = new ArrayList<>(extra);
        events.addAll(adaptation.epochEstablishingEvents(newEpoch, boundary, regimeId,
                assignmentKey, candidateSequence, establishedSequence,
                parent == null ? "" : parent.version(), reason, now));
        store.activateEpoch(successor, events);
        trace.step("WORLD-MODEL", "WorldAdaptation",
                "the epoch " + newEpoch + " was established at the durable position " + boundary
                        + ": the model version " + version + " carries the epoch, the "
                        + "environment and the assumptions, and the whole frozen family ("
                        + family.size() + " candidate(s)) is the model of the new epoch");
        return successor;
    }

    /** Both research paths require three distinct admitted acts at the changed assignment.
     * The caller has already charged the probe, including when evidence is insufficient. */
    private WorldModelRevision adjudicateContrast(WorldAdaptationMechanism adaptation,
                                                 WorldModelRevision parent, WorldAdaptationEvent discrepancy,
                                                 WorldAdaptationEvent change, String episodeId, String now,
                                                 LearningTrace.Builder trace) {
        List<WorldAdaptationEvent> contrast = adaptation.repeatedContrast(discrepancy, change);
        if (parent == null || contrast.isEmpty() || !corroborated(contrast, admittedActs(revisionKey(parent)))) {
            String reason = "the three occurrences at " + change.assignmentKey()
                    + " do not independently establish a contrast, the epoch is unchanged";
            adaptation.recordInsufficientEvidence(change.assignmentKey(), store.nextSequence(PROBE_SEQUENCE),
                    parent == null ? "" : parent.version(), reason, now);
            trace.step("WORLD-MODEL", "WorldAdaptation", reason);
            return null;
        }
        String reason = "TEMPORAL CONTRAST at " + change.assignmentKey()
                + " independently confirmed before the change, at the first changed reading and on "
                + "the authorized repeat, occurrences "
                + contrast.stream().map(WorldAdaptationEvent::observationId).toList()
                + ". The boundary is the first confirmed change at this assignment";
        trace.step("WORLD-MODEL", "WorldAdaptation", reason);
        return establishEpochVersion(adaptation, parent, adaptation.nextEpoch(),
                parseLong(contrast.get(1).epochBoundarySequence()), "", change.assignmentKey(),
                reason, List.of(), episodeId, now, trace);
    }

    /**
     * Judges the outcome of an authorised discriminating probe.
     *
     * <p>The judgement is the whole point of the investigation, and it has exactly three
     * possible outcomes, each of which is a different fact about the world:</p>
     *
     * <ul>
     *   <li>the world <b>reverted</b> — the disagreement was a transient fault, the model's
     *       standing is unaffected and the model does not move;</li>
     *   <li>the world <b>repeated</b> — the disagreement is not a one-off, and the control
     *       corner becomes the next question;</li>
     *   <li>the world <b>contradicted the model at the control corner too</b> — the change is
     *       not confined to one corner, the world changed, and a new epoch is established.</li>
     * </ul>
     *
     * <p>And one refusal: when the control corner agrees with the model, the evidence does not
     * separate a world that changed in one place from an instrument that misreports one
     * place. The mechanism keeps the ambiguity and the model does not move.</p>
     *
     * @param adaptation the mechanism
     * @param parent     the current model version
     * @param probed     the assignment that was probed
     * @param observed   the observation the world produced
     * @param episodeId  the episode
     * @param now        the instant of the write
     * @param trace      the trace to narrate into
     * @return the new model version when an epoch was established, null otherwise
     */
    private WorldModelRevision adjudicateInvestigation(WorldAdaptationMechanism adaptation,
                                                       WorldModelRevision parent, WorldInput probed,
                                                       Observation observed,
                                                       List<Observation> remembered,
                                                       String episodeId, String now,
                                                       LearningTrace.Builder trace) {
        Optional<WorldAdaptationEvent> open = adaptation.openDiscrepancy();
        if (open.isEmpty()) {
            return null;
        }
        WorldAdaptationEvent discrepancy = open.get();
        String version = parent == null ? "" : parent.version();
        boolean value = observed.lamp();
        if (probed.key().equals(discrepancy.assignmentKey())) {
            String predicted = discrepancy.predictedValue();
            String firstSeen = discrepancy.observedValue();
            if (Boolean.toString(value).equals(predicted)) {
                adaptation.recordInstrumentStanding(probed.key(),
                        store.nextSequence(PROBE_SEQUENCE), version, now);
                trace.step("WORLD-MODEL", "WorldAdaptation",
                        "the world was asked about " + probed.key() + " again and it REVERTED to "
                                + "the value the model was settled about: the disagreement was a "
                                + "transient fault, the model's STANDING is unaffected, and the "
                                + "model did not move");
                return null;
            }
            if (Boolean.toString(value).equals(firstSeen)) {
                if (io.matrix.cognitive.hypothesis.HypothesisFormationEnablement.enabled()) {
                    return adjudicateContrast(adaptation, parent, discrepancy, discrepancy, episodeId, now, trace);
                }
                Boolean prior = adaptation.priorObservation(remembered, probed.key());
                if (prior != null && prior != value) {
                    // The learner saw this assignment BEFORE, and the world gave a different
                    // answer then: the same assignment, a different answer before and after.
                    // That is a temporal contrast, and it is a CANDIDATE until the world
                    // repeats it.
                    adaptation.recordCandidateChange(probed.key(), prior, value,
                            store.nextSequence(PROBE_SEQUENCE), version, now);
                    trace.step("WORLD-MODEL", "WorldAdaptation",
                            "the world was asked about " + probed.key() + " again and it REPEATED "
                                    + "the answer " + value + ", and it had answered " + prior
                                    + " there before: the same assignment, a different answer "
                                    + "before and after — a TEMPORAL CONTRAST, and a CANDIDATE "
                                    + "CHANGE. It is not yet established: the world must repeat "
                                    + "the new value, and the model did not move");
                    return null;
                }
                trace.step("WORLD-MODEL", "WorldAdaptation",
                        "the world was asked about " + probed.key() + " again and it REPEATED "
                                + "the answer " + value + ": the disagreement is not a one-off, "
                                + "but the learner had never observed that assignment before, so "
                                + "there is no temporal contrast to build there and the next "
                                + "question is a WITNESS corner — one the learner HAS observed and "
                                + "the model is settled about");
                return null;
            }
            adaptation.recordInsufficientEvidence(probed.key(),
                    store.nextSequence(PROBE_SEQUENCE), version,
                    "the world answered a THIRD value (" + value + ") at " + probed.key()
                            + ", so the observations do not describe a world that is stable and "
                            + "they do not describe an instrument that is stable: the evidence "
                            + "is INSUFFICIENT and the mechanism keeps the ambiguity", now);
            trace.step("WORLD-MODEL", "WorldAdaptation",
                    "the world answered a third value at " + probed.key()
                            + ": the evidence is INSUFFICIENT, the ambiguity is kept, and the "
                            + "model did not move");
            return null;
        }
        // A CANDIDATE CHANGE is confirmed at the SAME assignment: the world must repeat the
        // new value. One answer can be a fault; two answers at the same assignment, after a
        // different answer before, are a change the learner can see.
        Optional<WorldAdaptationEvent> candidate = adaptation.openCandidateChange();
        if (candidate.isPresent() && probed.key().equals(candidate.get().assignmentKey())) {
            if (Boolean.toString(value).equals(candidate.get().observedValue())) {
                if (io.matrix.cognitive.hypothesis.HypothesisFormationEnablement.enabled()) {
                    return adjudicateContrast(adaptation, parent, discrepancy, candidate.get(), episodeId, now, trace);
                }
                String newEpoch = adaptation.nextEpoch();
                long boundary = parseLong(discrepancy.epochBoundarySequence());
                String reason = "the world gave a different answer at " + probed.key()
                        + " than it gave there before, and it gave it again when it was asked a "
                        + "second time: the same assignment, a different answer before and "
                        + "after, confirmed twice. That is a TEMPORAL CONTRAST and it is not "
                        + "what a wrong prior produces — a wrong prior changes the model's "
                        + "belief and never the world's answers. The world CHANGED, and the "
                        + "epoch " + adaptation.currentEpoch() + " is replaced by the epoch "
                        + newEpoch;
                WorldModelRevision successor = establishEpochVersion(adaptation, parent, newEpoch,
                        boundary, "", discrepancy.assignmentKey(), reason, List.of(), episodeId,
                        now, trace);
                trace.step("WORLD-MODEL", "WorldAdaptation",
                        "the temporal contrast at " + probed.key() + " was CONFIRMED: the world "
                                + "repeated the new value, so a CANDIDATE CHANGE became an "
                                + "ESTABLISHED CHANGE and the epoch " + newEpoch + " is in force "
                                + "from the durable position " + boundary);
                return successor;
            }
            adaptation.recordInsufficientEvidence(probed.key(),
                    store.nextSequence(PROBE_SEQUENCE), version,
                    "the world did not repeat the value it gave at " + probed.key() + " when it "
                            + "was asked again, so the contrast is not stable: a fault and a "
                            + "change are not separated by this evidence, the evidence is "
                            + "INSUFFICIENT and the mechanism keeps the ambiguity", now);
            trace.step("WORLD-MODEL", "WorldAdaptation",
                    "the world did not repeat the value at " + probed.key()
                            + ": the contrast is not stable, the evidence is INSUFFICIENT, the "
                            + "ambiguity is kept, and the model did not move");
            return null;
        }

        // A WITNESS corner: an assignment the learner has OBSERVED and the model is SETTLED
        // about. The question here is whether the world has MOVED at that assignment.
        Boolean modelValue = adaptation.settledPredictions().get(probed.key());
        Boolean prior = adaptation.priorObservationBefore(discrepancy, probed.key());
        if (prior == null) {
            adaptation.recordInsufficientEvidence(probed.key(),
                    store.nextSequence(PROBE_SEQUENCE), version,
                    "the learner had never observed " + probed.key() + " before, so there is no "
                            + "temporal contrast to build there: the observations do not "
                            + "separate a world that changed from a model whose prior was "
                            + "wrong, the evidence is INSUFFICIENT and the mechanism keeps the "
                            + "ambiguity", now);
            return null;
        }
        if (prior == value) {
            if (modelValue != null && modelValue != value) {
                // The world says the SAME thing it said before, and it disagrees with the
                // model both times: the model's PRIOR is refuted here, not the world.
                //
                // CRJ-01-EA.1: that comparison is between TWO READINGS OF THE SAME CHANNEL.
                // A channel that lies twice is not two pieces of evidence - it is one channel
                // asked twice - and the persistent fault is exactly the case this branch used
                // to certify: the world repeated its wrong answer, so the mechanism concluded
                // that the world had not changed and that the PRIOR was refuted. The verdict
                // is therefore emitted ONLY when the family is incompatible with evidence
                // that INDEPENDENTLY STANDS; otherwise the mechanism keeps the ambiguity and
                // records that the evidence is insufficient.
                java.util.List<io.matrix.cognitive.hypothesis.FamilyVerdictReader.Support> support =
                        familyExclusionSupport(admittedActs(revisionKey(parent)));
                if (!support.isEmpty()) {
                    adaptation.recordFamilyMisspecification(probed.key(),
                            store.nextSequence(PROBE_SEQUENCE), version, now,
                            "every candidate of the family " + adaptationPolicy.familyId() + " "
                                    + adaptationPolicy.familyVersion() + " is contradicted by an "
                                    + "occurrence that an independent channel confirmed: the "
                                    + "PRIOR is refuted, not the world, and the family is NOT "
                                    + "enlarged to hide the fact. The model abstains.",
                            support.get(0).occurrenceId(), support.get(0).caseId(),
                            io.matrix.cognitive.hypothesis.FamilyVerdictReader
                                    .supportPayload(support));
                    trace.step("WORLD-MODEL", "WorldAdaptation",
                            "the world answered " + value + " at " + probed.key() + " and it had "
                                    + "answered " + prior + " there before: the world has NOT changed "
                                    + "at that assignment, and the model has been wrong about it "
                                    + "all along. The PRIOR is refuted on evidence that stands, the "
                                    + "family is NOT enlarged, and the model abstains");
                    return null;
                }
                adaptation.recordInsufficientEvidence(probed.key(),
                        store.nextSequence(PROBE_SEQUENCE), version,
                        "the world answered " + value + " at " + probed.key() + " and it had "
                                + "answered " + prior + " there before: the world has not changed "
                                + "there, but the comparison is between two readings of the SAME "
                                + "channel, and a channel that is asked twice is not a second "
                                + "piece of evidence. The evidence is INSUFFICIENT, the "
                                + "mechanism keeps the ambiguity, and the family is NOT refuted",
                        now);
                trace.step("WORLD-MODEL", "WorldAdaptation",
                        "the world answered at " + probed.key() + " exactly as it answered there "
                                + "before, but that comparison is between two readings of the SAME "
                                + "channel: the evidence is INSUFFICIENT, the ambiguity is kept, "
                                + "and the family is NOT refuted");
                return null;
            }
            adaptation.recordInsufficientEvidence(probed.key(),
                    store.nextSequence(PROBE_SEQUENCE), version,
                    "the world answered " + value + " at " + probed.key() + " and it had "
                            + "answered " + prior + " there before: the world has not changed "
                            + "there, so the disagreement at " + discrepancy.assignmentKey()
                            + " is not explained, the evidence is INSUFFICIENT and the mechanism "
                            + "keeps the ambiguity", now);
            trace.step("WORLD-MODEL", "WorldAdaptation",
                    "the world answered at " + probed.key() + " exactly as it answered there "
                            + "before: the world has not changed there, the evidence is "
                            + "INSUFFICIENT, the ambiguity is kept, and the model did not move");
            return null;
        }
        // The world says something DIFFERENT from what it said before, at the same
        // assignment. That is a temporal contrast. It is a CANDIDATE until the world repeats
        // it, and it is never a ground on its own.
        adaptation.recordCandidateChange(probed.key(), prior, value,
                store.nextSequence(PROBE_SEQUENCE), version, now);
        trace.step("WORLD-MODEL", "WorldAdaptation",
                "the world answered " + value + " at " + probed.key() + " and it had answered "
                        + prior + " there before: the same assignment, a different answer before "
                        + "and after — a TEMPORAL CONTRAST, and a CANDIDATE CHANGE. It is not "
                        + "yet established: the world must repeat the new value, and the model "
                        + "did not move");
        return null;
    }

    /**
     * The assignment a canonical key names.
     *
     * @param key the canonical key
     * @return the assignment
     */
    /**
     * The vocabulary of the world this kernel probes.
     *
     * <p>The micro-world's own two variables when the kernel probes the micro-world, and the
     * world's own variables when it probes a world with a vocabulary of its own. The world's
     * vocabulary is the shape of the questions it accepts; it is not its rule.</p>
     *
     * @return the variables the world accepts
     */
    /**
     * Whether an assignment is RESERVED — by the world-model mechanism or by the adaptation
     * mechanism.
     *
     * <p>A reserved assignment is never probed, never a selection signal and answered
     * prediction-only. The reservation is a property of the session rather than of the
     * caller, and whichever policy reserved it, the answer is the same one.</p>
     *
     * @param assignmentKey the canonical assignment key
     * @return true when the assignment may never be probed
     */
    /**
     * The epoch the model is in.
     *
     * <p>With no adaptation mechanism in force there is no epoch to name, and the empty
     * string says exactly that. With the mechanism in force the epoch is the one the
     * mechanism's ledger says is in force, and every version the cycle writes carries it —
     * so a reader of any version can ask which regime the model was about.</p>
     *
     * @return the epoch identity
     */
    private String currentEpoch() {
        if (adaptationPolicy == null) {
            return "";
        }
        return new WorldAdaptationMechanism(store, WORKSPACE_ID, adaptationPolicy, environment,
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID)
                .currentEpoch();
    }

    private boolean isReservedAssignment(String assignmentKey) {
        if (worldModelPolicy != null && worldModelPolicy.isReserved(assignmentKey)) {
            return true;
        }
        return adaptationPolicy != null && adaptationPolicy.isReserved(assignmentKey);
    }

    /**
     * The assignments this cycle may not spend because they are held for a SEPARATE validation
     * partition.
     *
     * <p>CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2). The set is read from the DURABLE
     * record — a scope declaration, released only by a durable construction-and-commitment row —
     * and only when the research/dev enablement is on. It narrows the acquisition's selection and
     * grants no probe authority; with nothing declared it is empty and every route is exactly what
     * it was.</p>
     *
     * @return the held assignment keys
     */
    private java.util.Set<String> validationHoldAssignments() {
        if (!io.matrix.cognitive.hypothesis.HypothesisFormationEnablement.enabled()
                || store == null) {
            return java.util.Set.of();
        }
        String modelId = worldModelPolicy != null ? worldModelPolicy.modelId()
                : (adaptationPolicy != null ? adaptationPolicy.modelId() : null);
        if (modelId == null) {
            return java.util.Set.of();
        }
        return io.matrix.cognitive.hypothesis.HypothesisValidationScope.heldAssignments(store,
                WORKSPACE_ID, modelId);
    }

    private java.util.Set<String> worldVocabulary() {
        return environment == null ? WorldInput.KNOWN_VARIABLES : environment.variables();
    }

    private static WorldInput assignmentOf(String key) {
        java.util.Map<String, Boolean> assignment = new java.util.LinkedHashMap<>();
        for (String part : key.split(",")) {
            String[] pair = part.split("=");
            assignment.put(pair[0].trim(), "1".equals(pair[1].trim()));
        }
        return new WorldInput(assignment);
    }

    private static long parseLong(String text) {
        if (text == null || text.isBlank()) {
            return Long.MIN_VALUE;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException notANumber) {
            return Long.MIN_VALUE;
        }
    }

    /**
     * The state of a model version.
     *
     * <p><b>Three states, and the mechanism tells them apart.</b> A model that has settled on
     * one candidate is {@code ACTIVE}: it knows its rule and it can answer. A model that has
     * candidates left but that <b>no observation the system is permitted to make can narrow
     * further</b> is {@code INSUFFICIENT}: it is exhausted, and where its candidates disagree
     * it must abstain rather than pick a side. A model with no candidate left is also
     * {@code INSUFFICIENT}, and it cannot even answer the assignments it observed.</p>
     *
     * <p>The exhaustion is computed from the <b>current</b> survivors and the assignments the
     * system may still observe: an assignment that is reserved is not one of them, and an
     * assignment that was observed separates nothing.</p>
     *
     * @param session   the session holding the model
     * @param survivors the model's surviving candidate ids
     * @return the state
     */
    private String stateOf(MicroWorldSession session, List<String> survivors) {
        if (survivors.isEmpty()) {
            // The model's family has been REFUTED: nothing it proposed survives what the
            // world actually did. This is a different state from an exhausted model, and
            // the record says which one it is.
            return WorldModelRevision.STATE_INSUFFICIENT_NO_SURVIVOR;
        }
        if (survivors.size() == 1) {
            return WorldModelRevision.STATE_ACTIVE;
        }
        // CRJ-01 / WORLD-MODEL-REVISION. The set of assignments the model has SETTLED is the
        // set it was actually BUILT FROM — the APPLIED observations. A HELD observation is
        // recorded and durable but does not constrain the model, so that corner is still
        // unsettled: counting it as observed would let a model with a live unresolved
        // contradiction declare itself exhausted and hide the conflict.
        Set<String> observed = session.appliedAssignments();
        for (WorldInput assignment : session.space().allAssignments()) {
            if (observed.contains(assignment.key())) {
                continue;
            }
            if (isReservedAssignment(assignment.key())) {
                continue;
            }
            if (HypothesisSpace.informationGain(assignment,
                    session.survivingHypotheses()) > 0.0) {
                return WorldModelRevision.STATE_ACTIVE;
            }
        }
        // The model has candidates and no permitted probe can narrow it. If a contradiction
        // is still OPEN, that is a third thing and it is typed as one.
        return session.heldAssignments().isEmpty()
                ? WorldModelRevision.STATE_INSUFFICIENT_EXHAUSTED
                : WorldModelRevision.STATE_INSUFFICIENT_CONFLICTED;
    }

    /**
     * Why the model cannot be narrowed further — the words that go into the version's reason.
     *
     * <p>Two different things end the same way and they must not be confused in the durable
     * record. A model with an <b>unresolved contradiction</b> is not exhausted: the world has
     * told it something it cannot accept, and that is an open question, not a closed one. A
     * model with no contradiction and no permitted probe left is genuinely exhausted. The
     * reason says which one it is.</p>
     */
    private String exhaustionReason(MicroWorldSession session) {
        Set<String> held = session.heldAssignments();
        if (!held.isEmpty()) {
            return "the model is NOT exhausted: it holds an unresolved contradiction at "
                    + String.join(", ", held) + " — the observation was recorded and held and "
                    + "does NOT constrain the model, so that corner is still unsettled";
        }
        return "no observation the system is allowed to make can narrow it further: every "
                + "assignment it is allowed to probe has been observed and the remaining "
                + "candidates agree on all of them. (The system's ALLOWANCES are exhausted; "
                + "a probe it is not allowed to make would not narrow the model either, "
                + "because no candidate of it disagrees anywhere the world has been asked.)";
    }

    private Procedure procedureOfTheSettledModel(MicroWorldSession session,
                                                 List<Observation> remembered,
                                                 String episodeId, String now) {
        if (session.survivingHypotheses().size() != 1) {
            lastPromotionRefusal = "no procedure was written: the model has not settled on a "
                    + "single hypothesis yet";
            lastProcedureWasWritten = false;
            return null;
        }
        RuleHypothesis settled = session.survivingHypotheses().get(0);
        String name = "the settled-model lookup for: " + settled.statement();
        List<Observation> independent = independentValidationCandidates(session, remembered);
        List<Observation> inSample = session.appliedObservations();

        // The procedure that is already there and already says this is the procedure.
        Procedure active = activeProcedure();
        if (active != null && active.name().equals(name)
                && active.validationKind() == ValidationKind.IN_SAMPLE) {
            lastPromotionRefusal = null;
            lastProcedureWasWritten = false;
            return active;
        }

        double agreement;
        int cases;
        ValidationKind kind;
        String note;
        if (independent.size() >= MINIMUM_VALIDATION_CASES) {
            kind = ValidationKind.INDEPENDENT;
            cases = independent.size();
            agreement = agreementWithTheReference(session, independent);
            note = "the agreement was measured over " + cases + " observation(s) the model "
                    + "was not built from";
        } else {
            kind = ValidationKind.IN_SAMPLE;
            cases = inSample.size();
            agreement = agreementWithTheReference(session, inSample);
            note = "the agreement was measured over the " + cases + " case(s) the model was "
                    + "built from: a consistency check, which licenses the shortcut and says "
                    + "nothing about whether the model generalises. The validation set holds "
                    + independent.size() + " observation(s) the model was not built from, and "
                    + "the environment's input domain is exhausted once the model settles, so "
                    + "no observation can be both independent of the model and available";
        }
        if (kind == ValidationKind.INDEPENDENT && agreement < 1.0) {
            lastPromotionRefusal = "no procedure was promoted: the fast path disagreed with the "
                    + "reference on " + Math.round((1.0 - agreement) * cases) + " of " + cases
                    + " independent observation(s)";
            lastProcedureWasWritten = false;
            return null;
        }
        Procedure written = new Procedure(PROCEDURE_ID, name, FAMILY_MICRO_WORLD,
                nextProcedureVersion(), "the model has settled on exactly one surviving "
                + "hypothesis",
                Set.of(MicroWorldSettledModelMethod.PRECONDITION_MODEL_SETTLED),
                MicroWorldReferenceMethod.ID,
                cases, agreement, 0, 0, now, null, kind, episodeId, note);
        store.recordProcedure(WORKSPACE_ID, written);
        lastPromotionRefusal = null;
        lastProcedureWasWritten = true;
        return written;
    }

    /**
     * W53 — the agreement of the fast path with the reference over a set of observations.
     *
     * @param session      the session, holding the model
     * @param observations the observations to measure over
     * @return the fraction of the observations the two agree on
     */
    private double agreementWithTheReference(MicroWorldSession session,
                                             List<Observation> observations) {
        if (observations.isEmpty()) {
            return 0.0;
        }
        int agreed = 0;
        for (Observation observation : observations) {
            boolean reference;
            try {
                reference = new MicroWorldReferenceMethod()
                        .execute(new MicroWorldComputation(observation.input(), session,
                                MicroWorldCodec.facts(observation.input(), true), null),
                                ComputeBudget.millis(DEFAULT_CYCLE_BUDGET_MILLIS));
            } catch (RuntimeException e) {
                // The reference method refused: no hypothesis fits the recorded observations.
                // That means the model has no account of its own data, and nothing may be
                // written on top of it. The refusal is the finding.
                lastPromotionRefusal = "no procedure was written: the reference method refused "
                        + "on the model's own data (" + e.getMessage() + ")";
                return 0.0;
            }
            boolean fast = session.survivingHypotheses().get(0).evaluate(observation.input());
            if (reference == fast) {
                agreed++;
            }
        }
        return (double) agreed / (double) observations.size();
    }

    /**
     * W53 — the version the next definition of the procedure carries.
     *
     * <p>A procedure's version is never rewritten: the store treats a version as an
     * immutable record. When the rule the procedure encodes changes, the new definition
     * gets the next version, and the old one stays where it is.</p>
     *
     * @return the version
     */
    private String nextProcedureVersion() {
        int highest = 0;
        for (Procedure procedure : store.procedures(WORKSPACE_ID)) {
            if (!PROCEDURE_ID.equals(procedure.id()) || procedure.version() == null
                    || !procedure.version().startsWith("v")) {
                continue;
            }
            try {
                highest = Math.max(highest, Integer.parseInt(procedure.version().substring(1)));
            } catch (NumberFormatException e) {
                // A version this wave does not know the shape of is left alone.
            }
        }
        return "v" + (highest + 1);
    }

    /**
     * W45.0 — the observations that may serve as INDEPENDENT validation data.
     *
     * <p>An observation qualifies only when the model was NOT built from it and it is not a
     * held conflict. The set is computed from the session's own record of what it applied,
     * so it is the same rule the reference method and the fast path use.</p>
     *
     * @param session    the session, holding what the model was built from
     * @param remembered every observation the workspace holds
     * @return the candidates for an independent validation
     */
    private List<Observation> independentValidationCandidates(MicroWorldSession session,
                                                              List<Observation> remembered) {
        Set<String> applied = new java.util.LinkedHashSet<>();
        for (Observation observation : session.appliedObservations()) {
            applied.add(observation.id());
        }
        List<Observation> candidates = new ArrayList<>();
        for (Observation observation : remembered) {
            if (applied.contains(observation.id())) {
                continue;
            }
            if (!observation.constrainsModel()) {
                continue;
            }
            candidates.add(observation);
        }
        return candidates;
    }

    /**
     * W45.0 — restores the persisted regulatory state.
     *
     * <p>ADR-W44-01 lists the drives among the cognitive state the cognitive store persists,
     * and until W45 they were the one item on that list that was not persisted: the state
     * lived in the in-memory adapter, so a restart reset every drive to neutral. The
     * application calls this once, when it starts, and the kernel persists the new state at
     * the end of every cycle.</p>
     *
     * @return the restored state, or null when nothing is persisted
     */
    public RegulatoryState restoreRegulatoryState() {
        RegulatoryState persisted = store.regulatoryState(WORKSPACE_ID);
        if (persisted != null) {
            regulator.restore(persisted);
        }
        return persisted;
    }

    /**
     * The procedure the micro-world family may use, when there is one.
     *
     * <p>W53: the procedure is not only a promoted one. The system writes down the
     * procedure of the settled model — with its standing, in-sample or validated — and a
     * later episode consults it. This is the reader of that record.</p>
     *
     * @return the active procedure, or null when there is none
     */
    private Procedure activeProcedure() {
        for (Procedure procedure : store.procedures(WORKSPACE_ID)) {
            if (PROCEDURE_ID.equals(procedure.id()) && procedure.active()) {
                return procedure;
            }
        }
        return null;
    }

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — asks the world, and records the attempt whatever happens.
     *
     * <p><b>A failure is recorded as a failure.</b> When the world cannot answer, the durable
     * record says {@link ActiveDiscovery.Execution#FAILED} and carries <b>no observation</b>:
     * a probe that did not produce an answer must never leave a record that could be read as
     * one. The failure is then re-thrown, so the cycle's own failure handling closes the
     * episode as a failure rather than as an answer.</p>
     *
     * @param probed             the assignment to ask about
     * @param experiment         the experiment the probe is part of
     * @param world              the world state the probe is made against
     * @param session            the session, which knows what has already been observed
     * @param episodeId          the episode the probe belongs to
     * @param now                the instant of the attempt
     * @param signal             the request the probe is made for
     * @param authorization      the decision that permitted the probe, or null
     * @param priorSurvivingCount how many hypotheses survived before the probe
     * @param probedForecast     the prediction made before the outcome was known
     * @return the observation the world produced
     */
    private io.matrix.cognitive.microworld.Observation probeTheWorld(
            io.matrix.cognitive.microworld.WorldInput probed, Experiment experiment,
            io.matrix.cognitive.worldstate.WorldStateMemory world, MicroWorldSession session,
            String episodeId, String now, CognitiveSignal signal,
            ActiveDiscovery.Authorization authorization, int priorSurvivingCount,
            HypothesisPrediction probedForecast) {
        try {
            return environment.probe(probed);
        } catch (RuntimeException failure) {
            store.recordProbeExecution(new ActiveDiscovery.Execution(
                    "exe-" + episodeId, store.nextSequence(PROBE_SEQUENCE), episodeId, WORKSPACE_ID,
                    world.environmentId(), experiment.id(), probed.key(),
                    ActiveDiscovery.Execution.FAILED, null, null,
                    probedForecast == null ? null : Boolean.toString(probedForecast.value()),
                    probedForecast == null ? null : probedForecast.unanimous(),
                    probedForecast == null ? List.of()
                            : probedForecast.disagreeingHypothesisIds(),
                    "the world did not answer: " + failure.getClass().getSimpleName()
                            + (failure.getMessage() == null ? "" : ": " + failure.getMessage()),
                    priorSurvivingCount,
                    authorization == null ? "" : authorization.id(), signal.id(), now));
            throw failure;
        }
    }

    /**
     * CRJ-01-EA.1 — the observations that an independent channel CONFIRMED.
     *
     * <p>These are the only observations a verdict may rest on. An occurrence with no
     * standing, an occurrence whose standing is unresolved and an occurrence that was
     * refuted are all absent from this list: they are evidence of the system's own
     * readings, and the system's own readings are what the verdict is about.</p>
     *
     * <p><b>CRJ-01-EA.1, the applicability review.</b> A standing is a statement about ONE act
     * of observing, and it is not a statement about the regime a claim is made in. An
     * occurrence that an independent channel confirmed in ANOTHER environment, or in an epoch
     * the world has already moved past, is confirmed — and it is not evidence about the world
     * the family is being judged in. This list therefore keeps only the admitted occurrences
     * whose DURABLE circumstances still apply to the claim made now, and it keeps none of the
     * occurrences that carry no circumstances at all.</p>
     *
     * @param currentRevisionKey the model revision in force when the claim is made
     * @return the admitted observations, each with the assignment and the value it reports
     */
    /**
     * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — one admitted, applicable act of observing, with the
     * identity a verdict must record when it rests on it.
     *
     * @param occurrenceId the identity of the act
     * @param caseId       the canonical case the act observed
     * @param input        the assignment the case is
     * @param lamp         what the act observed
     * @param observedAt   when the act observed it
     */
    private record AdmittedAct(String occurrenceId, String caseId,
                               io.matrix.cognitive.microworld.WorldInput input, boolean lamp,
                               String observedAt) {
    }

    /**
     * The admitted acts whose durable circumstances still apply to the claim made now, each with
     * the occurrence and case identity a verdict records.
     *
     * @param currentRevisionKey the model revision in force when the claim is made
     * @return the admitted acts, oldest first
     */
    private java.util.List<AdmittedAct> admittedActs(String currentRevisionKey) {
        io.matrix.knowledge.KnowledgeStore knowledge = workbench.storeForValidation();
        java.util.Map<String, io.matrix.knowledge.Case> cases = new java.util.LinkedHashMap<>();
        for (io.matrix.knowledge.Case c : knowledge.cases(WORKSPACE_ID)) {
            cases.put(c.id(), c);
        }
        java.util.List<AdmittedAct> out = new java.util.ArrayList<>();
        for (io.matrix.knowledge.ObservationOccurrence occurrence : applicableAdmittedOccurrences(
                knowledge, WORKSPACE_ID,
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                currentEpoch(), currentRevisionKey, modelRevisionBindings())) {
            io.matrix.knowledge.Case c = cases.get(occurrence.caseId());
            if (c == null) {
                continue;
            }
            io.matrix.cognitive.microworld.WorldInput input;
            try {
                input = MicroWorldCodec.parseAssignment(c.conditions(), worldVocabulary());
            } catch (IllegalArgumentException e) {
                continue;
            }
            boolean lamp = c.outcome() != null && c.outcome().contains(MicroWorldCodec.LAMP_ON);
            out.add(new AdmittedAct(occurrence.id(), occurrence.caseId(), input, lamp,
                    occurrence.observedAt()));
        }
        return out;
    }

    private static boolean corroborated(List<WorldAdaptationEvent> observations,
                                        List<AdmittedAct> admitted) {
        return observations.stream().allMatch(row -> admitted.stream().anyMatch(act ->
                act.occurrenceId().equals(row.observationId()) && act.caseId().equals(row.caseId())
                        && act.input().key().equals(row.assignmentKey())
                        && Boolean.toString(act.lamp()).equals(row.observedValue())));
    }

    /**
     * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the EXACT acts the family exclusion rests on.
     *
     * <p>The exclusion is a statement about the whole family: every candidate must be contradicted
     * by an admitted act. This returns, for each candidate, the act that contradicts it — the
     * evidence the verdict actually rests on — and an empty list when the family is NOT excluded.
     * The verdict records exactly these acts, so the reader can revalidate them and a different
     * admitted act in the same context cannot substitute for them.</p>
     *
     * @param acts the admitted, applicable acts
     * @return the acts the exclusion rests on, or an empty list when there is no exclusion
     */
    private java.util.List<io.matrix.cognitive.hypothesis.FamilyVerdictReader.Support>
            familyExclusionSupport(java.util.List<AdmittedAct> acts) {
        io.matrix.cognitive.microworld.HypothesisSpace space = familySpace();
        if (space == null || acts.isEmpty()) {
            return java.util.List.of();
        }
        // Opposite admitted answers at one assignment are a temporal
        // ambiguity. Combining them would exclude every deterministic family
        // by construction and prevent the next authorized investigation.
        java.util.Map<String, Boolean> values = new java.util.HashMap<>();
        for (AdmittedAct act : acts) {
            Boolean previous = values.putIfAbsent(act.input().key(), act.lamp());
            if (previous != null && previous != act.lamp()) return List.of();
        }
        java.util.List<RuleHypothesis> candidates = space.candidates();
        if (candidates.isEmpty()) {
            return java.util.List.of();
        }
        java.util.Map<String, io.matrix.cognitive.hypothesis.FamilyVerdictReader.Support> out =
                new java.util.LinkedHashMap<>();
        for (RuleHypothesis candidate : candidates) {
            boolean contradicted = false;
            for (AdmittedAct act : acts) {
                java.util.Optional<Boolean> value = candidate.valueAt(act.input());
                if (value.isPresent() && value.get() != act.lamp()) {
                    out.putIfAbsent(act.occurrenceId(),
                            new io.matrix.cognitive.hypothesis.FamilyVerdictReader.Support(
                                    act.occurrenceId(), act.caseId(), act.input().key()));
                    contradicted = true;
                    break;
                }
            }
            if (!contradicted) {
                return java.util.List.of();
            }
        }
        return new java.util.ArrayList<>(out.values());
    }

    /**
     * CRJ-01-EA.1 — the candidate space the family verdict is about.
     */
    private io.matrix.cognitive.microworld.HypothesisSpace familySpace() {
        if (worldModelPolicy != null) {
            return worldModelPolicy.effectiveSpace();
        }
        return adaptationPolicy == null ? null : adaptationPolicy.effectiveSpace();
    }

    /**
     * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — whether a family verdict that is
     * CURRENTLY APPLICABLE refutes the family of the version in force.
     *
     * <p>"Currently applicable" is the whole point: the ledger is append-only, so a verdict
     * recorded in an epoch the world has moved past, or against a revision the revision in force
     * does not descend from, is history and must not change what the system answers. The epoch
     * comparison and the revision lineage are the standing layer's own rules, reused here rather
     * than re-invented.</p>
     *
     * @param active the version in force, when there is one
     * @return true when an applicable, reasoned verdict refutes the family in force
     */
    private boolean applicableFamilyRefutation(WorldModelRevision active) {
        if (active == null || worldModelPolicy == null) {
            return false;
        }
        if (io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation.DISPOSITION
                .equals(active.disposition())) {
            return false;
        }
        // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the prediction path and the preparation path use
        // the SAME decision. The reader revalidates the exact acts the verdict records, so a
        // verdict whose recorded support no longer stands abstains on NEITHER path, and a verdict
        // that an unrelated admitted act happens to accompany abstains on neither path either.
        return io.matrix.cognitive.hypothesis.FamilyVerdictReader.read(store,
                workbench.storeForValidation(), WORKSPACE_ID, worldModelPolicy.modelId(),
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                currentEpoch(), worldVocabulary()).present();
    }

    /**
     * CRJ-01-EA.1 — whether the family verdict has already been recorded in this epoch.
     *
     * <p>The ledger is append-only, and a verdict that is recorded once per cycle would say
     * the same thing many times. The verdict is a fact about the evidence, and a fact is
     * recorded once.</p>
     */
    private boolean familyVerdictAlreadyRecorded(WorldAdaptationMechanism adaptation) {
        for (WorldAdaptationEvent event : adaptation.events()) {
            if (WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(event.kind())) {
                return true;
            }
        }
        return false;
    }

    /**
     * CRJ-01-EA.1 — configures the independent measurement channel.
     *
     * <p><b>Why this is a configuration and not a construction argument.</b> The channel is a
     * property of the DEPLOYMENT, not of a cycle: the same chain serves the whole
     * installation, and whether it has an independent instrument is a fact about the
     * laboratory, not about the request. A construction argument would put it in every
     * signature of every call site, and a signature nobody remembers is a rule nobody
     * enforces.</p>
     *
     * @param witness               the channel, or null for none
     * @param primaryFailureDomainId the failure domain of the primary channel
     * @param principals            the principals that may request a measurement, or empty
     */
    public void occurrenceWitness(io.matrix.knowledge.standing.OccurrenceWitness witness,
            String primaryFailureDomainId,
            java.util.Set<String> principals) {
        this.occurrenceWitness = witness;
        this.primaryFailureDomainId = primaryFailureDomainId == null || primaryFailureDomainId.isBlank()
                ? "primary-channel" : primaryFailureDomainId;
        this.witnessPrincipals = principals == null ? java.util.Set.of() : java.util.Set.copyOf(principals);
    }

    /**
     * CRJ-01-EA.1 — the attestation the kernel builds from what its channel measured.
     *
     * <p>The identifier is DERIVED from the occurrence, the channel and the measurement, so
     * that the same measurement of the same occurrence is the same attestation: it is written
     * once, and a replayed request does not produce a second verdict.</p>
     */
    private io.matrix.knowledge.standing.EvidenceAttestation attestationFor(
            io.matrix.knowledge.standing.WitnessReading reading, String occurrenceId, String caseId,
            io.matrix.cognitive.worldstate.WorldStateMemory world, String modelRevisionId,
            String reportedValue, String now) {
        String attestationId = "att-" + io.matrix.knowledge.Ids.digest(occurrenceId + "|"
                + reading.sourceId() + "|" + reading.outcome().name() + "|"
                + String.valueOf(reading.measuredValue()));
        return new io.matrix.knowledge.standing.EvidenceAttestation(attestationId, WORKSPACE_ID,
                occurrenceId, caseId, reading.sourceId(), reading.failureDomainId(),
                reading.measuredValue(), world.environmentId(), currentEpoch(),
                modelRevisionId, witnessPrincipal, currentSignalId(),
                verdictOf(reading, reportedValue), now,
                // The ASSIGNMENT the channel measured. The channel says which assignment it
                // answered for, and the layer that holds both sides compares it with the
                // assignment the occurrence observed.
                reading.assignmentKey());
    }

    /**
     * CRJ-01-EA.1 — the key of a model REVISION.
     *
     * <p>The model and its version, as one name. A binding that named only the model would
     * be satisfied by every revision of it, and a revision that cannot be told apart from
     * another is not a binding at all.</p>
     *
     * @param revision the revision, when there is one
     * @return the key of the revision, or null when there is none
     */
    private static String revisionKey(WorldModelRevision revision) {
        return revision == null ? null : revision.id() + "@" + revision.version();
    }

    /**
     * CRJ-01-EA.1 — the verdict of the comparison between the measurement and the observation.
     *
     * <p>The CHANNEL reports what it measured and nothing more: a channel that knew what the
     * primary channel said would be checking itself against the thing it is supposed to
     * check. The comparison is therefore made HERE, where both sides are in hand, and it is
     * made once: the measurement is either the value the observation reports or it is not.</p>
     *
     * @param reading        what the channel measured
     * @param reportedValue  the value the observation reports
     * @return the outcome the attestation carries
     */
    private static io.matrix.knowledge.standing.AttestationOutcome verdictOf(
            io.matrix.knowledge.standing.WitnessReading reading, String reportedValue) {
        if (reading.outcome() == io.matrix.knowledge.standing.AttestationOutcome.FAILED
                || reading.outcome() == io.matrix.knowledge.standing.AttestationOutcome.AMBIGUOUS) {
            return reading.outcome();
        }
        String measured = reading.measuredValue() == null ? "" : reading.measuredValue().trim();
        String reported = reportedValue == null ? "" : reportedValue.trim();
        return measured.equalsIgnoreCase(reported)
                ? io.matrix.knowledge.standing.AttestationOutcome.CONFIRMED
                : io.matrix.knowledge.standing.AttestationOutcome.CONTRADICTED;
    }

    /**
     * CRJ-01-EA.1 — the context the observation was made in, against which the measurement is
     * judged applicable.
     */
    private io.matrix.knowledge.standing.OccurrenceContext occurrenceContext(
            io.matrix.cognitive.microworld.Observation observed, String occurrenceId, String caseId,
            io.matrix.cognitive.worldstate.WorldStateMemory world, String modelRevisionId,
            String assignmentKey) {
        return new io.matrix.knowledge.standing.OccurrenceContext(occurrenceId, caseId, WORKSPACE_ID,
                observed.lamp() ? "true" : "false", world.environmentId(), currentEpoch(),
                modelRevisionId, primaryFailureDomainId, assignmentKey,
                applicableRevisions(modelRevisionId));
    }

    /**
     * CRJ-01-EA.1 — the revisions under which a measurement about this occurrence may be made.
     *
     * <p>The occurrence's own revision, and the revisions that REPLACED it while the world
     * stood still. A model-only revision does not change the world, so a measurement made
     * under one is still about the world the occurrence observed; a revision of another epoch
     * or another environment is not, and the lineage says so.</p>
     *
     * @param revisionKey the key of the revision the occurrence was observed under
     * @return the applicable revision keys
     */
    private java.util.List<String> applicableRevisions(String revisionKey) {
        if (revisionKey == null || revisionKey.isBlank()) {
            return java.util.List.of();
        }
        return java.util.List.copyOf(io.matrix.knowledge.standing.ModelRevisionLineage
                .applicableTo(revisionKey, modelRevisionBindings()));
    }

    /**
     * CRJ-01-EA.1 — every durable revision of the model, as the standing layer sees it.
     *
     * @return the revisions of the workspace's model, in the order the store returns them
     */
    private java.util.List<io.matrix.knowledge.standing.ModelRevisionBinding> modelRevisionBindings() {
        java.util.List<io.matrix.knowledge.standing.ModelRevisionBinding> bindings =
                new java.util.ArrayList<>();
        for (WorldModelRevision revision : store.worldModelRevisions(WORKSPACE_ID)) {
            bindings.add(new io.matrix.knowledge.standing.ModelRevisionBinding(revision.id(),
                    revision.version(), revision.parentVersion(), revision.epoch(),
                    revision.environmentId()));
        }
        return bindings;
    }

    /**
     * CRJ-01-EA.1 — the ADMITTED occurrences that may certify a claim made in a given context.
     *
     * <p>This is the whole selection rule of the certification paths, in one place and without
     * any parsing: an occurrence must stand ADMITTED, and its durable circumstances must still
     * apply to the claim. A legacy occurrence carries no circumstances and therefore certifies
     * nothing; an occurrence of another environment or of a superseded epoch certifies nothing
     * about this one; and an occurrence observed under a revision the current model revision
     * does not descend from is not evidence about the model in force.</p>
     *
     * @param knowledge          the store the occurrences and their circumstances are read from
     * @param workspaceId        the workspace
     * @param environmentId      the environment the claim is made of
     * @param epoch              the epoch the claim is made in
     * @param currentRevisionKey the model revision in force when the claim is made
     * @param revisions          every durable revision of the model
     * @return the occurrences that may be used as current certification, oldest first
     */
    static java.util.List<io.matrix.knowledge.ObservationOccurrence> applicableAdmittedOccurrences(
            io.matrix.knowledge.KnowledgeStore knowledge, String workspaceId, String environmentId,
            String epoch, String currentRevisionKey,
            java.util.List<io.matrix.knowledge.standing.ModelRevisionBinding> revisions) {
        java.util.List<io.matrix.knowledge.ObservationOccurrence> out = new java.util.ArrayList<>();
        for (io.matrix.knowledge.ObservationOccurrence occurrence : knowledge.occurrences(workspaceId)) {
            if (knowledge.standingOf(workspaceId, occurrence.id())
                    != io.matrix.knowledge.standing.OccurrenceStanding.ADMITTED) {
                continue;
            }
            io.matrix.knowledge.OccurrenceBinding binding =
                    knowledge.occurrenceBinding(workspaceId, occurrence.id());
            java.util.Set<String> applicable = binding == null ? java.util.Set.of()
                    : io.matrix.knowledge.standing.ModelRevisionLineage.applicableTo(
                            binding.modelRevisionId(), revisions);
            if (!io.matrix.knowledge.standing.OccurrenceApplicability.judge(binding, environmentId,
                    epoch, currentRevisionKey, applicable).certifies()) {
                continue;
            }
            out.add(occurrence);
        }
        return out;
    }

    /**
     * CRJ-01-EA.1 — the request the current cycle belongs to.
     *
     * <p>The attestation is bound to a request, and the request is what the episode belongs
     * to. The kernel knows the episode; the episode is what the request opened.</p>
     */
    private String currentSignalId() {
        return currentEpisodeId == null ? "" : currentEpisodeId;
    }

    /**
     * CRJ-01-EA.1 — closes the authority of a probe, if one was issued.
     *
     * <p>An authority is a permission with a lifetime, and the lifetime is the episode. A
     * permission that stays open after the episode that issued it has ended is a permission
     * nobody can account for, so it is closed when the episode closes — on the normal path,
     * on the refusal path and on the failure path.</p>
     *
     * @param authorization the decision that was made, or null when none was
     * @param now           the instant of the close
     */
    private void closeProbeAuthority(ActiveDiscovery.Authorization authorization, String now) {
        if (authorization == null || authorization.authorisedBy() == null
                || authorization.authorisedBy().isBlank()) {
            return;
        }
        try {
            store.closeTask(WORKSPACE_ID, authorization.authorisedBy(),
                    CognitiveTask.STATUS_COMPLETED, now);
        } catch (RuntimeException e) {
            // The episode's own close must not fail because the authority's close did. The
            // failure is left in the exception: the authority stays open, and a reader who
            // finds it open learns that the close did not happen.
        }
    }

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — the decision about a probe, and the record of it.
     *
     * @param decision      the decision the gate made
     * @param authorization the durable record of the decision, or null when the correction is
     *                      switched off and no decision was made at all
     */
    private record AuthorizationOutcome(ActiveDiscovery.Decision decision,
                                        ActiveDiscovery.Authorization authorization) {
    }

    /**
     * CRJ-01 / ACTIVE-DISCOVERY — decides whether a probe may run, and records the decision.
     *
     * <p><b>The order is the point.</b> The authority is issued, the authority is read back
     * from the store, the gate decides, and the decision is written down — all of it BEFORE
     * the world is asked. A decision that is recorded after the probe would be a description
     * of what happened and not an authorization of it.</p>
     *
     * <p><b>Reading the authority back is not ceremony.</b> The issuer may hand back an
     * authority it never recorded; the store is the only thing that can say whether an
     * authority exists, and an authority that is not recorded was never issued.</p>
     *
     * @param experiment the experiment the probe is part of
     * @param probed     the assignment the probe would try
     * @param world      the world state the probe is made against
     * @param session    the session, which knows what has already been observed
     * @param episodeId  the episode the probe belongs to
     * @param now        the instant of the decision
     * @param signal     the request the probe is made for
     * @return the decision and its record
     */
    private AuthorizationOutcome authorizeProbe(Experiment experiment, WorldInput probed,
                                                io.matrix.cognitive.worldstate.WorldStateMemory world,
                                                MicroWorldSession session, String episodeId,
                                                String now, CognitiveSignal signal) {
        if (!enforceProbeAuthorization) {
            // The RED path: the code as it was before the correction. No authority is issued,
            // no decision is made, and none is recorded — a probe that happens without a
            // decision is exactly the defect this wave removes.
            return new AuthorizationOutcome(ActiveDiscovery.Decision.open(), null);
        }
        io.matrix.contract.Action action = probeIssuer == null ? null
                : probeIssuer.issue(store, episodeId, now, experiment, probed, world.revision());
        CognitiveTask recorded = action == null ? null
                : store.task(WORKSPACE_ID, action.authorisedBy());
        // The ISSUED authority is read back from the store — what the issuer BOUND the
        // permission to — and not taken from the candidate's own description of itself. A
        // record that describes itself is not evidence of what it was permitted to do.
        ActiveDiscovery.Authority binding = action == null ? null
                : store.probeAuthority(WORKSPACE_ID, action.authorisedBy());
        ActiveDiscovery.Decision decision = ActiveDiscovery.decide(action, recorded, binding,
                WORKSPACE_ID, world.environmentId(), experiment.id(), probed.key(),
                world.revision());
        long bound = -1L;
        if (action != null && action.parameters().get(ActiveDiscovery.PARAMETER_STATE_REVISION)
                != null) {
            try {
                bound = Long.parseLong(
                        String.valueOf(action.parameters().get(ActiveDiscovery.PARAMETER_STATE_REVISION)));
            } catch (NumberFormatException notARevision) {
                bound = -1L;
            }
        }
        ActiveDiscovery.Authorization record = new ActiveDiscovery.Authorization(
                "aut-" + episodeId, store.nextSequence(PROBE_SEQUENCE), episodeId, WORKSPACE_ID,
                world.environmentId(), experiment.id(), probed.key(),
                bound, world.revision(),
                action == null ? "" : action.id(),
                action == null ? "" : action.kind(),
                action == null || action.authorisedBy() == null ? "" : action.authorisedBy(),
                action == null || action.requiredCapability() == null ? ""
                        : action.requiredCapability(),
                recorded == null ? "" : recorded.status(),
                recorded == null ? List.of() : recorded.allowedActions(),
                decision.code(), decision.detail(), now);
        store.recordProbeAuthorization(record);
        return new AuthorizationOutcome(decision, record);
    }

    /**
     * The bounded internal task that a prediction error generates.
     *
     * <p>The W44 directive §13 requires a self-generated task to say why it was initiated, what
     * it serves, what it is expected to be worth, what it costs, how it is finished, how it is
     * stopped, what it may do and what it may not. Every one of those is a field of the record,
     * and the two that bound the task — the budget and the stop condition — are what keep it
     * from running indefinitely.</p>
     *
     * <p>The allowed actions are an ALLOW-LIST of one: probe the micro-world. The task cannot
     * reach anything else, and it cannot reach outside the sandbox at all.</p>
     */
    private CognitiveTask investigationTask(String episodeId, String now) {
        return new CognitiveTask("tsk-" + episodeId, WORKSPACE_ID,
                "prediction-error",
                "the prediction and the observation disagree, and no cause has been established",
                "keep the model consistent with the evidence it has collected",
                "an explanation that would let the model be revised rather than merely doubted",
                "one bounded probe inside the micro-world",
                "a cause is established, or the task is stopped",
                "the wall-clock budget is exhausted",
                List.of("probe-microworld"),
                DEFAULT_CYCLE_BUDGET_MILLIS,
                CognitiveTask.STATUS_OPEN, now, null);
    }

    /**
     * The claim that carries the micro-world's model.
     *
     * <p>The claim is found by its proposition rather than created afresh on every cycle, so
     * that the evidence of one cycle accumulates on ONE claim and a restart does not start a
     * parallel history.</p>
     */
    private Claim modelClaim() {
        KnowledgeStore store = workbench.storeForValidation();
        for (Claim claim : store.claims(WORKSPACE_ID)) {
            if (MODEL_CLAIM_PROPOSITION.equals(claim.proposition())) {
                return claim;
            }
        }
        return workbench.recordClaim(WORKSPACE_ID, MODEL_CLAIM_PROPOSITION,
                MODEL_CLAIM_SCOPE, "the model's own hypothesis");
    }

    /** The claims of the micro-world workspace, for the diagnostic surface. */
    public List<Claim> modelClaims() {
        return workbench.storeForValidation().claims(WORKSPACE_ID);
    }

    /** The evidence recorded on the micro-world's model. */
    public List<Evidence> modelEvidence() {
        return workbench.storeForValidation().evidence(WORKSPACE_ID);
    }

    /** The cases — the observations with their conditions — the model was built from. */
    public List<io.matrix.knowledge.Case> modelCases() {
        return workbench.storeForValidation().cases(WORKSPACE_ID);
    }

    /** A summary of the cognitive state, for the diagnostic surface. */
    public Map<String, Object> summary() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("workspace", WORKSPACE_ID);
        out.put("claims", modelClaims().size());
        out.put("evidence", modelEvidence().size());
        out.put("predictions", store.predictions(WORKSPACE_ID).size());
        out.put("errors", store.errors(WORKSPACE_ID).size());
        out.put("procedures", store.procedures(WORKSPACE_ID).size());
        out.put("tasks", store.tasks(WORKSPACE_ID).size());
        return out;
    }
}
