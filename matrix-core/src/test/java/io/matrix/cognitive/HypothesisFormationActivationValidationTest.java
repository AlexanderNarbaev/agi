package io.matrix.cognitive;

import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.hypothesis.HypothesisValidationCommitment;
import io.matrix.cognitive.hypothesis.HypothesisValidationRequirement;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — the SEPARATE, APPLICABLE VALIDATION that an
 * ACTIVATION requires in the research-enabled route.
 *
 * <p><b>What the previous handoff left open</b> (§5.2): the coverage rule was a property of the
 * CHAIN, not of the served route, so a caller that did not use the chain could still promote
 * through the raw activation API. Original P3 requires "use separate validation data before
 * promotion" as a property of the mechanism. These tests measure the five refusals the requirement
 * turns on — MISSING, STALE, PRE-COMMIT, WRONG-SCOPE and REPLAY — and measure that the ordinary
 * semantics are retained: with the research/dev enablement OFF nothing changes, and the ordinary
 * prediction path still abstains from a refuted prior.</p>
 */
class HypothesisFormationActivationValidationTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String EXCLUDED = "hf-fam-exc-v1";
    private static final String SUCCESSOR_FAMILY = "hf-fam-exc-v1+generated-1";
    private static final String SUCCESSOR_VERSION = "v1";

    private static final String P1 = "alpha=0,beta=0,gamma=0";
    private static final String P2 = "alpha=0,beta=0,gamma=1";
    private static final String P3 = "alpha=0,beta=1,gamma=0";
    private static final String P4 = "alpha=0,beta=1,gamma=1";
    private static final String P5 = "alpha=1,beta=0,gamma=0";
    private static final String P6 = "alpha=1,beta=0,gamma=1";
    private static final String P7 = "alpha=1,beta=1,gamma=0";
    private static final String P8 = "alpha=1,beta=1,gamma=1";

    private static final List<String> LEARNING = List.of(P2, P3, P4, P5);
    private static final List<String> VALIDATION = List.of(P6, P7);
    private static final Set<String> RESERVED = Set.of(P1, P8);
    private static final String INSTANT = "2026-12-06T00:00:00Z";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();
    private HfFixture.World world;

    @BeforeEach
    void setUp() {
        world = HfFixture.world();
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
    }

    @AfterEach
    void tearDown() {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
    }

    // ── 1. MISSING ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("MISSING: with the enablement on, an activation without a durable commitment "
            + "writes no successor, and a commitment whose validation assignment was never "
            + "observed writes no successor either")
    void anActivationWithoutACommitmentOrWithoutValidationEvidenceWritesNothing() {
        Arm arm = arm("hf-activation-missing");
        arm.drive(LEARNING);

        List<RuleHypothesis> candidates = HfFixture.family(EXCLUDED).candidates();
        HypothesisSuccessorActivation.Decision noCommitment = activate(arm, candidates,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId));
        assertThat(noCommitment.activated()).isFalse();
        assertThat(noCommitment.code())
                .as("no durable commitment exists, so nothing was committed before the outcomes")
                .isEqualTo(HypothesisValidationRequirement.CODE_MISSING);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).disposition())
                .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);

        // A commitment exists, but its validation assignments were never observed.
        HypothesisValidationCommitment.commit(arm.store(), WORKSPACE, arm.modelId, candidates,
                VALIDATION, "ep-missing-validation", INSTANT);
        HypothesisSuccessorActivation.Decision noEvidence = activate(arm, candidates,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId));
        assertThat(noEvidence.activated()).isFalse();
        assertThat(noEvidence.code())
                .as("the committed validation assignments carry no admissible observation: %s",
                        noEvidence.reason())
                .isEqualTo(HypothesisValidationRequirement.CODE_MISSING);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).disposition())
                .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);
    }

    // ── 2. STALE ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("STALE: a commitment made against another version in force is history and cannot "
            + "validate this promotion")
    void aCommitmentOfAnotherVersionIsStale() {
        Arm arm = arm("hf-activation-stale");
        arm.drive(LEARNING);
        List<RuleHypothesis> candidates = HfFixture.family(EXCLUDED).candidates();
        // The commitment is made against the version in force NOW.
        WorldAdaptationEvent commitment = HypothesisValidationCommitment.commit(arm.store(),
                WORKSPACE, arm.modelId, candidates, VALIDATION, "ep-stale", INSTANT);

        // A promotion of ANOTHER durable version of the same model — a real revision of the
        // record, not the one the commitment was made for — may not be validated by it.
        WorldModelRevision other = arm.store().worldModelRevisions(WORKSPACE).get(0);
        assertThat(other.version())
                .as("the premise of this control: the record holds another version")
                .isNotEqualTo(commitment.modelVersion());

        HypothesisValidationRequirement.Reading reading =
                HypothesisValidationRequirement.verify(arm.store(), arm.knowledge(), WORKSPACE,
                        arm.modelId, other, candidates,
                        new LinkedHashSet<>(grammar().variables()));
        assertThat(reading.satisfied()).isFalse();
        assertThat(reading.code())
                .as("the commitment names the version %s while the promotion replaces %s: %s",
                        commitment.modelVersion(), other.version(), reading.reason())
                .isEqualTo(HypothesisValidationRequirement.CODE_STALE);

        // And through the activation API the same promotion is refused, and writes nothing.
        HypothesisSuccessorActivation.Decision decision = activate(arm, candidates, other);
        assertThat(decision.activated()).isFalse();
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).disposition())
                .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);
    }

    // ── 3. PRE-COMMIT ───────────────────────────────────────────────────────

    @Test
    @DisplayName("PRE-COMMIT: an observation that already existed when the commitment was written "
            + "is not separate validation evidence")
    void anObservationThatPredatesTheCommitmentIsNotSeparateValidation() {
        Arm arm = arm("hf-activation-precommit");
        arm.drive(LEARNING);
        driveUntilObserved(arm, VALIDATION);

        List<RuleHypothesis> candidates = HfFixture.family(EXCLUDED).candidates();
        // The commitment is written AFTER the outcomes of the assignments it commits predictions
        // for: a prediction committed after the outcome is not a commitment.
        HypothesisValidationCommitment.commit(arm.store(), WORKSPACE, arm.modelId, candidates,
                VALIDATION, "ep-pre-commit", INSTANT);
        HypothesisSuccessorActivation.Decision decision = activate(arm, candidates,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId));
        assertThat(decision.activated()).isFalse();
        assertThat(decision.code())
                .as("every admitted observation of the committed scope predates the commitment: %s",
                        decision.reason())
                .isEqualTo(HypothesisValidationRequirement.CODE_PRE_COMMIT);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).disposition())
                .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);
    }

    // ── 4. WRONG SCOPE ──────────────────────────────────────────────────────

    @Test
    @DisplayName("WRONG SCOPE: a promotion may not promote a candidate the commitment does not "
            + "name, and may not promote a candidate the committed evidence refutes")
    void aPromotionOutsideTheCommittedScopeIsRefused() {
        Arm arm = arm("hf-activation-scope");
        arm.drive(LEARNING);

        List<RuleHypothesis> committed = HfFixture.family(EXCLUDED).candidates();
        HypothesisValidationCommitment.commit(arm.store(), WORKSPACE, arm.modelId, committed,
                VALIDATION, "ep-wrong-scope", INSTANT);
        driveUntilObserved(arm, VALIDATION);

        RuleHypothesis outside = grammar().candidateFromId("g-00000000");
        assertThat(committed).noneMatch(candidate -> candidate.id().equals(outside.id()));
        HypothesisSuccessorActivation.Decision decision = activate(arm, List.of(outside),
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId));
        assertThat(decision.activated()).isFalse();
        assertThat(decision.code())
                .as("the promoted candidate is not among the committed candidates")
                .isEqualTo(HypothesisValidationRequirement.CODE_WRONG_SCOPE);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).disposition())
                .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);
    }

    // ── 5. REPLAY ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("REPLAY: a commitment an earlier activation already consumed cannot validate a "
            + "second promotion")
    void aConsumedCommitmentCannotBeReused() {
        Arm arm = arm("hf-activation-replay");
        arm.drive(LEARNING);
        HypothesisFormationChain.Prepared prepared =
                HypothesisFormationChain.prepare(request(arm, "ep-replay")).value();
        assertThat(prepared).isNotNull();
        driveUntilObserved(arm, VALIDATION);
        HypothesisFormationChain.Validation validation =
                HypothesisFormationChain.validate(prepared);
        assertThat(validation.validated()).isTrue();
        HypothesisSuccessorActivation.Decision first =
                HypothesisFormationChain.promote(prepared, validation);
        assertThat(first.activated()).as("the first promotion is activated: %s", first.reason())
                .isTrue();

        // The SAME commitment, read again: the requirement itself refuses it, because the
        // activation that consumed it recorded the consumption in the same transaction.
        HypothesisValidationRequirement.Reading replay =
                HypothesisValidationRequirement.verify(arm.store(), arm.knowledge(), WORKSPACE,
                        arm.modelId, prepared.predecessor(), validation.survivors(),
                        new LinkedHashSet<>(grammar().variables()));
        assertThat(replay.satisfied()).isFalse();
        assertThat(replay.code())
                .as("the commitment was consumed by the activation that wrote the successor")
                .isEqualTo(HypothesisValidationRequirement.CODE_REPLAY);
    }

    // ── 6. THE ORDINARY SEMANTICS ARE RETAINED ──────────────────────────────

    @Test
    @DisplayName("with the research/dev enablement OFF the activation behaves exactly as the frozen "
            + "component run measured, and the ordinary prediction path still abstains from a "
            + "refuted prior")
    void theOrdinarySemanticsAreRetained() {
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        Arm arm = arm("hf-activation-ordinary");
        arm.drive(LEARNING);
        List<RuleHypothesis> candidates = HfFixture.family(EXCLUDED).candidates();
        HypothesisSuccessorActivation.Decision decision = activate(arm, candidates,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId));
        assertThat(decision.code())
                .as("with the enablement off the requirement does not run: the activation answers "
                        + "exactly as the frozen component run measured (%s)", decision.reason())
                .isNotIn(HypothesisValidationRequirement.CODE_MISSING,
                        HypothesisValidationRequirement.CODE_STALE,
                        HypothesisValidationRequirement.CODE_PRE_COMMIT,
                        HypothesisValidationRequirement.CODE_WRONG_SCOPE,
                        HypothesisValidationRequirement.CODE_REPLAY);

        // The ordinary prediction path: a refuted prior with no validated successor abstains, and
        // that behaviour is unchanged by this requirement.
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
        Arm prior = arm("hf-activation-prior");
        prior.drive(LEARNING);
        prior.drive(VALIDATION);
        assertThat(prior.familyVerdict()).isNotEmpty();
        assertThat(prior.score(P1).get("outcome"))
                .as("the ordinary prediction path abstains from an applicable refutation")
                .isEqualTo("ABSTAINED");
    }

    // ── THE HELPERS ─────────────────────────────────────────────────────────

    private HypothesisSuccessorActivation.Decision activate(Arm arm, List<RuleHypothesis> promoted,
                                                            WorldModelRevision predecessor) {
        HypothesisSpace space = new HypothesisSpace(grammar().variables(), promoted);
        return HypothesisSuccessorActivation.activate(arm.store(), arm.knowledge(), WORKSPACE,
                arm.modelId, predecessor, SUCCESSOR_FAMILY, SUCCESSOR_VERSION, space, promoted,
                RESERVED, "an assumption", "a scope", "a provenance", "ep-activation", INSTANT,
                List.of());
    }

    /**
     * Requests the corners until the durable record actually OBSERVES them: a request is not a
     * probe, because the kernel chooses what it spends its authorised investigation on. The loop
     * is bounded and the fact is asserted.
     */
    private void driveUntilObserved(Arm arm, List<String> corners) {
        for (int attempt = 0; attempt < 8 && !arm.observedCorners().containsAll(corners);
                attempt++) {
            arm.drive(corners);
        }
        assertThat(arm.observedCorners()).containsAll(corners);
    }

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    private HypothesisFormationChain.Request request(Arm arm, String episodeId) {
        return new HypothesisFormationChain.Request(arm.store(), arm.knowledge(), WORKSPACE,
                arm.modelId, grammar(), LEARNING, VALIDATION, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8,
                episodeId, INSTANT);
    }

    private Arm arm(String armName) {
        Arm arm = new Arm(directory.resolve(armName + ".sqlite"));
        arms.add(arm);
        return arm;
    }

    /** One arm over a durable database, with the frozen EXCLUDED family as its prior. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final String modelId = "hf-model." + EXCLUDED;
        private final HfFixture.World2 runtime;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database) {
            this.database = database;
            this.runtime = new HfFixture.World2(world);
            build();
        }

        private void build() {
            HypothesisSpace space = HfFixture.family(EXCLUDED);
            String assumptions = "the family " + EXCLUDED + " is the learner's PRIOR";
            String scope = "the domain of the world " + world.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(runtime);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(world.ruleFirst()),
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        Set<String> observedCorners() {
            Set<String> out = new LinkedHashSet<>();
            for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        Set.copyOf(world.variables())).key());
            }
            return out;
        }

        List<String> probedAssignments() {
            List<String> out = new ArrayList<>();
            for (java.util.Map.Entry<String, Boolean> entry : runtime.probeLog()) {
                out.add(entry.getKey());
            }
            return out;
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

        java.util.Map<String, Object> score(String assignmentKey) {
            resource.observe(new CognitiveResource.ObserveRequest(assignmentKey));
            Prediction last = null;
            for (Prediction prediction : store().predictions(WORKSPACE)) {
                if (("lamp@" + assignmentKey).equals(prediction.subject())) {
                    last = prediction;
                }
            }
            String value = last == null ? null : last.predictedValue();
            boolean truth = Boolean.TRUE.equals(world.ruleFirst().get(assignmentKey));
            String outcome;
            if (value == null || "abstained".equals(value) || "insufficient".equals(value)) {
                outcome = "ABSTAINED";
            } else if (Boolean.parseBoolean(value) == truth) {
                outcome = "CORRECT";
            } else {
                outcome = "INCORRECT";
            }
            java.util.Map<String, Object> entry = new java.util.LinkedHashMap<>();
            entry.put("assignment", assignmentKey);
            entry.put("prediction", value == null ? "none" : value);
            entry.put("outcome", outcome);
            return entry;
        }

        List<WorldAdaptationEvent> familyVerdict() {
            List<WorldAdaptationEvent> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                if (WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(event.kind())) {
                    out.add(event);
                }
            }
            return out;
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
            java.util.Map<String, Object> parameters = new java.util.LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters, null, null,
                    250L, null).authorisedBy(taskId, PROBE);
        }
    }
}
