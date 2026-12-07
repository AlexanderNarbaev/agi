package io.matrix.cognitive;

import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.HypothesisConfirmation;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisFormationGrammarDeclaration;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedPrior;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedScope;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.standing.OccurrenceWitness;
import io.matrix.knowledge.standing.WitnessReading;
import io.matrix.knowledge.standing.WitnessRequest;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the REMAINING CONFIRMATION BUDGET.
 *
 * <p>The control run measured a false promotion: a bounded survivor was promoted while a permitted
 * corner was still unobserved and an authorised probe was left. These tests measure what the
 * served cycle does with that budget instead: the survivors' predictions for the assignment that is
 * still unobserved are COMMITTED FIRST, the evidence is then acquired through the ordinary served
 * route under the existing authorization and measurement channel, and the promotion happens only
 * if that evidence confirms them.</p>
 *
 * <p><b>The world is a test instrument and nothing else.</b> Its truth table is chosen so that the
 * evidence leaves exactly ONE bounded survivor — the control-6 shape — and so that the survivor
 * predicts a value at the one permitted corner nobody has observed. The RULE names no corner: it
 * derives the assignment from the declared scope and the durable evidence, which is what the
 * assertions below check.</p>
 */
class HypothesisFormationConfirmationTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String MODEL = "hf-model.conf";
    private static final String FAMILY = "hf-fam-conf-v1";

    private static final String P1 = "alpha=0,beta=0,gamma=0";
    private static final String P2 = "alpha=0,beta=0,gamma=1";
    private static final String P3 = "alpha=0,beta=1,gamma=0";
    private static final String P4 = "alpha=0,beta=1,gamma=1";
    private static final String P5 = "alpha=1,beta=0,gamma=0";
    private static final String P6 = "alpha=1,beta=0,gamma=1";
    private static final String P7 = "alpha=1,beta=1,gamma=0";
    private static final String P8 = "alpha=1,beta=1,gamma=1";

    private static final List<String> LEARNING = List.of(P2, P3, P4);
    private static final List<String> VALIDATION = List.of(P6, P7);

    private static final String GRAMMAR =
            "variables=alpha,beta,gamma;outcome=beacon;maxTerms=1;maxLiterals=2;prefix=g-";
    private static final String PRIOR =
            "family=" + FAMILY + ";version=v1;candidates=c-01000000";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final AtomicInteger episodes = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();

    @BeforeEach
    void setUp() {
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
        System.setProperty(HypothesisFormationServedLifecycle.MODEL_PROPERTY, MODEL);
        System.setProperty(HypothesisFormationGrammarDeclaration.PROPERTY, GRAMMAR);
        System.setProperty(HypothesisFormationServedPrior.PROPERTY, PRIOR);
    }

    @AfterEach
    void tearDown() {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        System.clearProperty(HypothesisFormationServedLifecycle.MODEL_PROPERTY);
        System.clearProperty(HypothesisFormationGrammarDeclaration.PROPERTY);
        System.clearProperty(HypothesisFormationServedPrior.PROPERTY);
        System.clearProperty(HypothesisFormationServedScope.PROPERTY);
    }

    // ── 1. GENUINE CONFIRMATION ─────────────────────────────────────────────

    @Test
    @DisplayName("the survivors' prediction for the unobserved permitted assignment is COMMITTED "
            + "before the world is asked, and a confirming act is followed by the promotion")
    void aGenuineConfirmationIsFollowedByThePromotion() {
        Arm arm = arm("hf-confirmation-green", 8);
        HypothesisFormationServedCycle.Outcome required = prepareAndRequireConfirmation(arm);

        WorldAdaptationEvent commitment = HypothesisConfirmation.durable(arm.store(), WORKSPACE,
                MODEL);
        assertThat(commitment).as("the confirmation commitment is durable").isNotNull();
        assertThat(commitment.assignmentKey())
                .as("the rule chose the one permitted assignment nobody has observed")
                .isEqualTo(P5);
        assertThat(commitment.state()).contains("assignment=" + P5).contains("predictions=");
        assertThat(arm.observedCorners())
                .as("the commitment precedes the evidence")
                .doesNotContain(P5);

        // The world answers what the committed prediction says.
        arm.truth.put(P5, committedValue(commitment));
        arm.observe(P5);

        HypothesisFormationServedCycle.Outcome promoted = run(arm);
        assertThat(promoted.code()).as("the confirmation was followed by the promotion: %s",
                promoted.reason())
                .isEqualTo(HypothesisFormationServedCycle.CODE_PROMOTED);
        assertThat(promoted.revision()).isNotNull();
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, MODEL).disposition())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation
                        .DISPOSITION);
        assertThat(arm.ledgerKinds()).contains(HypothesisConfirmation.KIND);
    }

    // ── 2. CONTRADICTION ────────────────────────────────────────────────────

    @Test
    @DisplayName("a contradicting confirmation act promotes NOTHING and the mechanism abstains")
    void aContradictingConfirmationActPromotesNothing() {
        Arm arm = arm("hf-confirmation-red", 8);
        prepareAndRequireConfirmation(arm);
        WorldAdaptationEvent commitment = HypothesisConfirmation.durable(arm.store(), WORKSPACE,
                MODEL);

        // The world answers the OPPOSITE of the committed prediction.
        arm.truth.put(P5, !committedValue(commitment));
        arm.observe(P5);

        HypothesisFormationServedCycle.Outcome outcome = run(arm);
        assertThat(outcome.code()).as("the contradiction refuses the promotion: %s",
                outcome.reason())
                .isEqualTo(HypothesisFormationServedCycle.CODE_CONFIRMATION_CONTRADICTED);
        assertThat(outcome.revision()).isNull();
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, MODEL).disposition())
                .as("no successor was written")
                .isNotEqualTo(io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation
                        .DISPOSITION);
        assertThat(arm.ledgerKinds())
                .as("no construction or promotion row was written")
                .doesNotContain("HYPOTHESIS_CONSTRUCTION", "CANDIDATE_PROMOTION");
    }

    // ── 3. THE EXHAUSTED BUDGET ─────────────────────────────────────────────

    @Test
    @DisplayName("an authorised budget that is already spent settles NOTHING: the cycle reports the "
            + "exhaustion and writes no successor")
    void anExhaustedBudgetSettlesNothing() {
        Arm arm = arm("hf-confirmation-budget", 5);
        arm.drive(LEARNING);
        assertThat(run(arm).code()).isEqualTo(HypothesisFormationServedCycle.CODE_PREPARED);
        arm.driveUntilObserved(VALIDATION);

        HypothesisFormationServedCycle.Outcome outcome = run(arm);
        assertThat(outcome.code()).as("the budget is spent: %s", outcome.reason())
                .isEqualTo(HypothesisFormationServedCycle.CODE_CONFIRMATION_BUDGET_EXHAUSTED);
        assertThat(outcome.revision()).isNull();
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, MODEL).disposition())
                .isNotEqualTo(io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation
                        .DISPOSITION);
        assertThat(arm.ledgerKinds()).doesNotContain(HypothesisConfirmation.KIND);
    }

    // ── 4. INCONCLUSIVE EVIDENCE ────────────────────────────────────────────

    @Test
    @DisplayName("confirmation evidence that cannot be bound to its own act is INCONCLUSIVE: "
            + "nothing is promoted")
    void unboundConfirmationEvidenceIsInconclusive() {
        Arm arm = arm("hf-confirmation-inconclusive", 8);
        prepareAndRequireConfirmation(arm);
        WorldAdaptationEvent commitment = HypothesisConfirmation.durable(arm.store(), WORKSPACE,
                MODEL);
        arm.truth.put(P5, committedValue(commitment));
        arm.observe(P5);

        // A second adaptation row claims the same act: a reader cannot tell which row is the act.
        String occurrenceId = arm.occurrenceAt(P5);
        assertThat(occurrenceId).isNotNull();
        arm.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                "wa-" + MODEL + "-dup-" + arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                WORKSPACE, MODEL, arm.store().nextSequence(ActiveDiscovery.SEQUENCE), "", "", "",
                "", "", WorldAdaptationEvent.KIND_OBSERVATION, P5, "", "", occurrenceId,
                "case-not-the-one", arm.store().activeWorldModelRevision(WORKSPACE, MODEL).version(),
                "", "a second row claiming the same act", "a test", "a test",
                "2026-12-06T00:00:00Z"));

        HypothesisFormationServedCycle.Outcome outcome = run(arm);
        assertThat(outcome.code()).as("the unbound evidence promotes nothing: %s", outcome.reason())
                .isEqualTo(HypothesisFormationServedCycle.CODE_CONFIRMATION_INCONCLUSIVE);
        assertThat(outcome.revision()).isNull();
    }

    // ── 5. THE LIFECYCLE ACQUIRES THROUGH THE ORDINARY SERVED ROUTE ─────────

    @Test
    @DisplayName("the research-enabled lifecycle acquires the confirmation evidence through the "
            + "ORDINARY served route, under the existing authorization and witness, and reports "
            + "where the measurement was acquired")
    void theLifecycleAcquiresTheConfirmationThroughTheServedRoute() {
        Arm arm = arm("hf-confirmation-lifecycle", 8);
        arm.drive(LEARNING);
        assertThat(run(arm).code()).isEqualTo(HypothesisFormationServedCycle.CODE_PREPARED);
        arm.driveUntilObserved(VALIDATION);
        arm.truth.put(P5, true);

        HypothesisFormationServedLifecycle.Report report =
                HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        assertThat(report.confirmationAssignment())
                .as("the lifecycle acquired the committed assignment: %s", report.cycleReason())
                .isEqualTo(P5);
        assertThat(report.acquisitionRequests())
                .as("the evidence was acquired by served requests, not by a new authority")
                .isPositive();
        assertThat(report.acquisitionLog()).contains(P5);
        assertThat(arm.observedCorners())
                .as("the measurement is in the durable record")
                .contains(P5);
        assertThat(arm.ledgerKinds()).contains(HypothesisConfirmation.KIND);
        assertThat(report.cycleCode())
                .as("the cycle answered the confirmation: %s", report.cycleReason())
                .isIn(HypothesisFormationServedCycle.CODE_PROMOTED,
                        HypothesisFormationServedCycle.CODE_CONFIRMATION_CONTRADICTED);
    }

    // ── THE HELPERS ──────────────────────────────────────────────────────────

    private Arm arm(String name, int budget) {
        System.setProperty(HypothesisFormationServedScope.PROPERTY,
                "held=" + P6 + "|" + P7 + ";reserved=" + P1 + "|" + P8 + ";budget=" + budget);
        Arm arm = new Arm(directory.resolve(name + ".sqlite"));
        arms.add(arm);
        HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        return arm;
    }

    private HypothesisFormationServedCycle.Outcome run(Arm arm) {
        return HypothesisFormationServedCycle.run(arm.store(), arm.knowledge(), WORKSPACE, MODEL,
                "ep-conf-" + episodes.incrementAndGet(), "2026-12-06T00:00:00Z");
    }

    /** Drives the learning and the validation evidence and returns the confirmation outcome. */
    private HypothesisFormationServedCycle.Outcome prepareAndRequireConfirmation(Arm arm) {
        arm.drive(LEARNING);
        assertThat(run(arm).code()).isEqualTo(HypothesisFormationServedCycle.CODE_PREPARED);
        arm.driveUntilObserved(VALIDATION);
        HypothesisFormationServedCycle.Outcome outcome = run(arm);
        assertThat(outcome.code()).as("a confirmation is required: %s", outcome.reason())
                .isEqualTo(HypothesisFormationServedCycle.CODE_CONFIRMATION_REQUIRED);
        assertThat(outcome.confirmationCommitmentId()).isNotBlank();
        return outcome;
    }

    /** The value the committed prediction of the FIRST survivor carries at the assignment. */
    private static boolean committedValue(WorldAdaptationEvent commitment) {
        String state = commitment.state();
        int split = state.indexOf(";predictions=");
        String first = state.substring(split + ";predictions=".length()).split("\\|")[0];
        return first.endsWith("=1");
    }

    // ── THE ARM ──────────────────────────────────────────────────────────────

    private final class Arm implements AutoCloseable {

        private final Path database;
        private final Map<String, Boolean> truth = new LinkedHashMap<>();
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database) {
            this.database = database;
            for (String key : List.of(P1, P2, P3, P4, P5, P6, P7, P8)) {
                truth.put(key, false);
            }
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(new TruthWorld(truth));
            service.monotonicClock(() -> 0L);
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new LiveWitness(truth),
                    "primary-channel", Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        void observe(String assignment) {
            resource.observe(new CognitiveResource.ObserveRequest(assignment));
        }

        void drive(List<String> assignments) {
            for (String assignment : assignments) {
                jakarta.ws.rs.core.Response response =
                        resource.observe(new CognitiveResource.ObserveRequest(assignment));
                if (response.getStatus() != 200) {
                    throw new IllegalStateException("the served route refused " + assignment + ": "
                            + response.getEntity());
                }
            }
        }

        void driveUntilObserved(List<String> assignments) {
            for (int round = 0; round < 12; round++) {
                Set<String> observed = observedCorners();
                List<String> missing = new ArrayList<>();
                for (String assignment : assignments) {
                    if (!observed.contains(assignment)) {
                        missing.add(assignment);
                    }
                }
                if (missing.isEmpty()) {
                    return;
                }
                drive(missing);
            }
        }

        Set<String> observedCorners() {
            Set<String> out = new LinkedHashSet<>();
            for (io.matrix.knowledge.Case c : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(c.conditions(),
                        Set.of("alpha", "beta", "gamma")).key());
            }
            return out;
        }

        String occurrenceAt(String assignment) {
            for (io.matrix.knowledge.ObservationOccurrence occurrence
                    : knowledge().occurrences(WORKSPACE)) {
                for (io.matrix.knowledge.Case c : knowledge().cases(WORKSPACE)) {
                    if (!c.id().equals(occurrence.caseId())) {
                        continue;
                    }
                    try {
                        if (MicroWorldCodec.parseAssignment(c.conditions(),
                                Set.of("alpha", "beta", "gamma")).key().equals(assignment)) {
                            return occurrence.id();
                        }
                    } catch (IllegalArgumentException e) {
                        // not an observation of this domain
                    }
                }
            }
            return null;
        }

        List<String> ledgerKinds() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, MODEL)) {
                out.add(event.kind());
            }
            return out;
        }

        CognitiveService service() {
            return service;
        }

        KnowledgeWorkbench workbench() {
            return workbench;
        }

        CognitiveStore store() {
            return service.store();
        }

        KnowledgeStore knowledge() {
            return workbench.storeForValidation();
        }

        @Override
        public void close() {
            if (service != null) {
                service.shutdown();
                service = null;
            }
            if (workbench != null) {
                workbench.close();
                workbench = null;
            }
        }
    }

    /** A world whose truth table the test holds; it is an instrument and nothing else. */
    private static final class TruthWorld implements MicroWorldEnvironment {

        private final Map<String, Boolean> truth;
        private int probes;

        TruthWorld(Map<String, Boolean> truth) {
            this.truth = truth;
        }

        @Override
        public Observation probe(WorldInput input) {
            probes++;
            Boolean value = truth.get(input.key());
            if (value == null) {
                throw new IllegalStateException("the test world does not know " + input.key());
            }
            return new Observation("obs-world-" + probes, input, value, false,
                    "1970-01-01T00:00:00Z");
        }

        @Override
        public Set<String> variables() {
            return new LinkedHashSet<>(List.of("alpha", "beta", "gamma"));
        }

        @Override
        public String outcomeVariable() {
            return "beacon";
        }

        @Override
        public String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    /** The independent channel of this test: it measures the same world, in its own domain. */
    private static final class LiveWitness implements OccurrenceWitness {

        private static final String SOURCE = "conf-witness-photodiode";
        private static final String DOMAIN = "conf-independent-photodiode";

        private final Map<String, Boolean> truth;

        LiveWitness(Map<String, Boolean> truth) {
            this.truth = truth;
        }

        @Override
        public Optional<WitnessReading> measure(WitnessRequest request) {
            Boolean value = truth.get(request.assignmentKey());
            if (value == null) {
                return Optional.of(WitnessReading.failed(request.assignmentKey(), SOURCE, DOMAIN,
                        "the channel does not measure " + request.assignmentKey()));
            }
            return Optional.of(WitnessReading.measured(request.assignmentKey(),
                    Boolean.TRUE.equals(value) ? "true" : "false", SOURCE, DOMAIN,
                    "the channel measured " + request.assignmentKey() + " directly"));
        }
    }

    /** An issuer that binds the chosen environment, so that every probe is authorised. */
    private static final class BindingIssuer implements ActiveDiscovery.Issuer {

        private final String environmentId;

        BindingIssuer(String environmentId) {
            this.environmentId = environmentId;
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now,
                io.matrix.cognitive.microworld.Experiment experiment, WorldInput assignment,
                long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            String actionId = "act-probe-" + episodeId;
            store.recordTask(new CognitiveTask(taskId, WORKSPACE, "hypothesis-formation",
                    "the grant covers one probe of the micro-world", "a goal", "a benefit",
                    "a cost", "a completion", "a stop", List.of(PROBE), 250L,
                    CognitiveTask.STATUS_OPEN, now, null));
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    environmentId, experiment.id(), assignment.key(), stateRevision, actionId,
                    PROBE, now));
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters, null, null,
                    250L, null).authorisedBy(taskId, PROBE);
        }
    }
}
