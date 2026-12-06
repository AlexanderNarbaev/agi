package io.matrix.cognitive;

import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.contract.Action;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION ACCEPTANCE, first bounded pass:
 * the ATOMIC WRITER properties of a promotion.
 *
 * <p>The review names three properties to verify before anything else is built on them: that a
 * promotion leaves NO durable partial state when a later event insertion fails, that the
 * predecessor and the consumption of a commitment are checked TRANSACTIONALLY rather than before
 * the transaction opens, and that duplicate or mismatched rows are rejected. This file measures
 * each of them.</p>
 */
class HypothesisFormationAtomicWriterTest {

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

    // ── 1. THE ROLLBACK PATH ────────────────────────────────────────────────

    @Test
    @DisplayName("ROLLBACK: when a LATER event insertion fails, the promotion leaves NO durable "
            + "partial state — no successor version and none of the earlier ledger rows")
    void aFailedLaterEventLeavesNoPartialState() {
        Arm arm = arm("hf-atomic-rollback");
        for (String corner : LEARNING) {
            arm.drive(corner);
        }
        WorldModelRevision predecessor = arm.store().activeWorldModelRevision(WORKSPACE,
                arm.modelId);
        List<RuleHypothesis> promoted = HfFixture.family(EXCLUDED).candidates();
        HypothesisSpace space = new HypothesisSpace(grammar().variables(), promoted);

        int revisionsBefore = arm.store().worldModelRevisions(WORKSPACE).size();
        List<WorldAdaptationEvent> eventsBefore =
                arm.store().worldAdaptationEvents(WORKSPACE, arm.modelId);

        // A later event whose identifier is ALREADY taken by a row of DIFFERENT content: the
        // insertion of that later row fails, after the successor and the earlier rows were written
        // inside the same transaction.
        WorldAdaptationEvent clash = eventsBefore.get(0);
        WorldAdaptationEvent poisoned = new WorldAdaptationEvent(clash.id(), WORKSPACE,
                arm.modelId, arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                predecessor.environmentId(), predecessor.epoch(), "", "", "",
                "HYPOTHESIS_CONSTRUCTION", "", "", "", "", "", predecessor.version(), "",
                "a later row that collides with an existing identifier", "an assumption", "a scope",
                INSTANT);

        String version = arm.store().nextWorldModelVersion(WORKSPACE, arm.modelId);
        WorldModelRevision successor = new WorldModelRevision(arm.modelId, version, WORKSPACE,
                "ep-atomic", arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                predecessor.environmentId(), predecessor.epoch(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION,
                predecessor.version(), List.of(promoted.get(0).id()), 1, predecessor.survivorCount(),
                null, null, null, HypothesisSuccessorActivation.DISPOSITION, "a reason",
                "an assumption", "a scope", WorldModelRevision.STATE_ACTIVE, INSTANT);
        WorldAdaptationEvent first = new WorldAdaptationEvent("wa-" + arm.modelId + "-hfc-" + version,
                WORKSPACE, arm.modelId, arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                predecessor.environmentId(), predecessor.epoch(), "", "", "",
                HypothesisSuccessorActivation.KIND_CONSTRUCTION, "", "", "", "", "", version, "",
                "the construction row", "an assumption", "a scope", INSTANT);

        assertThatThrownBy(() -> arm.store().activateEpoch(successor, List.of(first, poisoned)))
                .as("the later insertion fails")
                .isInstanceOf(RuntimeException.class);

        assertThat(arm.store().worldModelRevisions(WORKSPACE))
                .as("no successor version was left behind by the failed transaction")
                .hasSize(revisionsBefore);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, arm.modelId))
                .as("no earlier ledger row of the failed transaction survived either")
                .hasSize(eventsBefore.size());
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).version())
                .as("the version in force is unchanged")
                .isEqualTo(predecessor.version());
    }

    // ── 2. THE TRANSACTIONAL COMPARE-AND-SET ────────────────────────────────

    @Test
    @DisplayName("COMPARE-AND-SET: a promotion whose predecessor is no longer the version in force, "
            + "or whose commitment has already been consumed, is refused INSIDE the transaction "
            + "and writes nothing")
    void thePredecessorAndTheConsumptionAreCheckedInsideTheTransaction() {
        Arm arm = arm("hf-atomic-cas");
        for (String corner : LEARNING) {
            arm.drive(corner);
        }
        WorldModelRevision predecessor = arm.store().activeWorldModelRevision(WORKSPACE,
                arm.modelId);
        List<RuleHypothesis> promoted = HfFixture.family(EXCLUDED).candidates();
        HypothesisSpace space = new HypothesisSpace(grammar().variables(), promoted);
        int revisionsBefore = arm.store().worldModelRevisions(WORKSPACE).size();
        int eventsBefore = arm.store().worldAdaptationEvents(WORKSPACE, arm.modelId).size();

        // A precondition that says the version in force is NOT the predecessor: the store refuses
        // inside the transaction, so nothing at all is written.
        CognitiveStore.Precondition stale = () -> {
            WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE,
                    arm.modelId);
            return active != null && !active.version().equals(predecessor.version());
        };
        String version = arm.store().nextWorldModelVersion(WORKSPACE, arm.modelId);
        WorldModelRevision successor = new WorldModelRevision(arm.modelId, version, WORKSPACE,
                "ep-cas", arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                predecessor.environmentId(), predecessor.epoch(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION,
                predecessor.version(), List.of(promoted.get(0).id()), 1, predecessor.survivorCount(),
                null, null, null, HypothesisSuccessorActivation.DISPOSITION, "a reason",
                "an assumption", "a scope", WorldModelRevision.STATE_ACTIVE, INSTANT);
        WorldAdaptationEvent row = new WorldAdaptationEvent("wa-" + arm.modelId + "-hfc-" + version,
                WORKSPACE, arm.modelId, arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                predecessor.environmentId(), predecessor.epoch(), "", "", "",
                HypothesisSuccessorActivation.KIND_CONSTRUCTION, "", "", "", "", "", version, "",
                "the construction row", "an assumption", "a scope", INSTANT);

        assertThatThrownBy(() -> arm.store().activateEpoch(successor, List.of(row), stale))
                .isInstanceOf(RuntimeException.class);
        assertThat(arm.store().worldModelRevisions(WORKSPACE)).hasSize(revisionsBefore);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, arm.modelId))
                .hasSize(eventsBefore);

        // A precondition that holds lets the SAME transaction through: the guard is a check and
        // not a blanket refusal.
        CognitiveStore.Precondition holds = () -> true;
        arm.store().activateEpoch(successor, List.of(row), holds);
        assertThat(arm.store().worldModelRevisions(WORKSPACE)).hasSize(revisionsBefore + 1);
    }

    // ── 3. PROVENANCE BOUND TO THE EXACT OCCURRENCE AND CASE ────────────────

    @Test
    @DisplayName("PROVENANCE: a validation provenance row that names another occurrence, or none, "
            + "is refused — a promotion records the validation that happened")
    void validationProvenanceIsBoundToTheExactOccurrenceAndCase() {
        Arm arm = arm("hf-atomic-provenance");
        for (String corner : LEARNING) {
            arm.drive(corner);
        }
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Prepared prepared =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.prepare(
                        chainRequest(arm, "ep-provenance")).value();
        assertThat(prepared).isNotNull();
        driveUntilObserved(arm, VALIDATION);
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Validation validation =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.validate(prepared);
        assertThat(validation.validated()).isTrue();

        // The honest promotion, with the provenance the chain itself supplies.
        HypothesisSuccessorActivation.Decision honest =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.promote(prepared,
                        validation);
        assertThat(honest.activated())
                .as("the chain's own provenance names the bound occurrence and case: %s",
                        honest.reason())
                .isTrue();

        // A promotion that writes a validation row naming ANOTHER occurrence is refused.
        Arm forged = arm("hf-atomic-provenance-forged");
        for (String corner : LEARNING) {
            forged.drive(corner);
        }
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Prepared other =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.prepare(
                        chainRequest(forged, "ep-provenance-forged")).value();
        driveUntilObserved(forged, VALIDATION);
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Validation otherValidation =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.validate(other);
        HypothesisSpace space = new HypothesisSpace(grammar().variables(),
                otherValidation.survivors());
        List<HypothesisSuccessorActivation.Provenance> rows = new ArrayList<>();
        for (String key : VALIDATION) {
            rows.add(new HypothesisSuccessorActivation.Provenance(
                    io.matrix.cognitive.hypothesis.HypothesisFormationChain.KIND_VALIDATION, key,
                    "occ-not-the-bound-one", "case-not-the-bound-one", "a forged validation row"));
        }
        HypothesisSuccessorActivation.Decision refused = HypothesisSuccessorActivation.activate(
                forged.store(), forged.knowledge(), WORKSPACE, forged.modelId, other.predecessor(),
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, space, otherValidation.survivors(), RESERVED,
                "an assumption", "a scope", "a provenance", "ep-forged", INSTANT, rows);
        assertThat(refused.activated()).isFalse();
        assertThat(refused.code())
                .as("the provenance does not name the bound occurrence and case: %s",
                        refused.reason())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisValidationRequirement
                        .CODE_MISMATCHED_ROW);
    }

    // ── 4. DUPLICATE ROWS ───────────────────────────────────────────────────

    @Test
    @DisplayName("DUPLICATE: two adaptation rows claiming the same occurrence are refused — a "
            + "reader cannot tell which row is the act")
    void duplicateRowsClaimingOneOccurrenceAreRefused() {
        Arm arm = arm("hf-atomic-duplicate");
        for (String corner : LEARNING) {
            arm.drive(corner);
        }
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Prepared prepared =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.prepare(
                        chainRequest(arm, "ep-duplicate")).value();
        driveUntilObserved(arm, VALIDATION);
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Validation validation =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.validate(prepared);
        String occurrence = validation.occurrenceIds().get(VALIDATION.get(0));
        assertThat(occurrence).isNotBlank();

        // A SECOND adaptation row that claims the same occurrence.
        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        arm.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                "wa-" + arm.modelId + "-dup-" + occurrence, WORKSPACE, arm.modelId,
                arm.store().nextSequence(ActiveDiscovery.SEQUENCE), active.environmentId(),
                active.epoch(), "", "", "", WorldAdaptationEvent.KIND_OBSERVATION,
                VALIDATION.get(0), "", "true", occurrence, "case-dup", active.version(),
                "ELIGIBLE", "a second row claiming the same occurrence", "an assumption", "a scope",
                INSTANT));

        io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.Reading reading =
                io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.verify(
                        arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, prepared.predecessor(),
                        validation.survivors(), new LinkedHashSet<>(grammar().variables()));
        assertThat(reading.satisfied()).isFalse();
        assertThat(reading.code())
                .as("two rows claim one occurrence: %s", reading.reason())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisValidationRequirement
                        .CODE_DUPLICATE_ROW);
    }

    // ── 5. THE SCOPED RESERVATION RELEASE AND THE STRICT GRAMMAR ────────────

    @Test
    @DisplayName("in the SAME evidence model: a held assignment is not spent before the durable "
            + "commitment releases it, and a candidate whose identifier does not denote its truth "
            + "table is refused")
    void theScopedReservationReleaseAndTheStrictGrammar() {
        Arm arm = arm("hf-atomic-scope");
        io.matrix.cognitive.hypothesis.HypothesisValidationScope.declare(arm.store(), WORKSPACE,
                arm.modelId, VALIDATION, "ep-scope", INSTANT);
        for (String corner : LEARNING) {
            arm.drive(corner);
        }
        int probesBefore = arm.runtime.probeCount();
        arm.drive(P6);
        assertThat(arm.runtime.probeCount())
                .as("the held assignment is not spent before the commitment")
                .isEqualTo(probesBefore);

        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Prepared prepared =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.prepare(
                        chainRequest(arm, "ep-scope")).value();
        assertThat(prepared).isNotNull();
        assertThat(io.matrix.cognitive.hypothesis.HypothesisValidationScope.heldAssignments(
                arm.store(), WORKSPACE, arm.modelId))
                .as("the durable commitment released the hold")
                .isEmpty();

        // The STRICT GRAMMAR: a candidate whose identifier does not denote the truth table it
        // carries is refused at promotion.
        driveUntilObserved(arm, VALIDATION);
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Validation validation =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.validate(prepared);
        List<RuleHypothesis> forged = new ArrayList<>();
        for (RuleHypothesis survivor : validation.survivors()) {
            java.util.Map<String, Boolean> table = new java.util.LinkedHashMap<>(survivor.truthTable());
            String firstKey = table.keySet().iterator().next();
            table.put(firstKey, !table.get(firstKey));
            forged.add(new RuleHypothesis(survivor.id(), survivor.statement(), table, 0, 0));
        }
        io.matrix.cognitive.hypothesis.HypothesisFormationChain.Validation tampered =
                new io.matrix.cognitive.hypothesis.HypothesisFormationChain.Validation(true,
                        validation.code(), validation.reason(), forged,
                        validation.occurrenceIds(), validation.caseIds());
        HypothesisSuccessorActivation.Decision decision =
                io.matrix.cognitive.hypothesis.HypothesisFormationChain.promote(prepared, tampered);
        assertThat(decision.activated()).isFalse();
        assertThat(decision.code())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisFormationChain
                        .CODE_INVALID_DURABLE_CANDIDATE);
    }

    private io.matrix.cognitive.hypothesis.HypothesisFormationChain.Request chainRequest(Arm arm,
            String episodeId) {
        return new io.matrix.cognitive.hypothesis.HypothesisFormationChain.Request(arm.store(),
                arm.knowledge(), WORKSPACE, arm.modelId, grammar(), LEARNING, VALIDATION, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8,
                episodeId, INSTANT);
    }

    private void driveUntilObserved(Arm arm, List<String> corners) {
        for (int attempt = 0; attempt < 8 && !arm.observedCorners().containsAll(corners);
                attempt++) {
            for (String corner : corners) {
                arm.drive(corner);
            }
        }
        assertThat(arm.observedCorners()).containsAll(corners);
    }

    // ── THE HELPERS ─────────────────────────────────────────────────────────

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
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

        void drive(String assignment) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            if (response.getStatus() != 200) {
                throw new IllegalStateException("the served route refused " + assignment + ": "
                        + response.getEntity());
            }
        }

        java.util.Set<String> observedCorners() {
            java.util.Set<String> out = new LinkedHashSet<>();
            for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        Set.copyOf(world.variables())).key());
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
                io.matrix.cognitive.microworld.Experiment experiment,
                io.matrix.cognitive.microworld.WorldInput assignment, long stateRevision) {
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
