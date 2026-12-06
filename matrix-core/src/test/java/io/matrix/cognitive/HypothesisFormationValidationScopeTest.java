package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.OccurrenceStanding;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — the TRANSIENT FAULT on the GOVERNED Chain A
 * route, and the validation controls that the previous handoff left open.
 *
 * <p><b>What the previous handoff measured.</b> §5.3 of
 * {@code TERMINAL-stage2-chain-a-final.md}: an earlier configuration of control 3 measured two acts
 * at the faulty corner (REJECTED + ADMITTED), but every permitted corner was already observed
 * before the commitment, so the chain refused with {@code NO_SEPARATE_VALIDATION}. The repeatable
 * counterexample is that when the harness re-requests a corner to obtain a corrected act, the
 * mechanism spends its probes on OTHER corners and the separate validation partition is consumed
 * before the commitment can be written.</p>
 *
 * <p><b>What this file asks.</b> The pre-registered P3 property — commit predictions before
 * observing outcomes, and use separate validation data before promotion — must hold in a
 * configuration that needs a REPEATED observation. So: the same permitted repeat measurement
 * (REJECTED then ADMITTED at the faulty corner) AND at least one disjoint validation observation
 * saved until after the prediction commitment.</p>
 */
class HypothesisFormationValidationScopeTest {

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
    private static final Set<String> RESERVED = Set.of(P1, P8);

    /** The corner whose FIRST act of observing is corrupted; the harness's choice of fault site. */
    private static final String FAULT = P2;
    private static final String INSTANT = "2026-12-06T00:00:00Z";
    private static final int BUDGET = 8;

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();
    private final List<Map<String, Object>> rows = new ArrayList<>();
    private HfFixture.World world;

    @BeforeEach
    void setUp() {
        world = HfFixture.world();
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
    }

    @AfterEach
    void tearDown() throws Exception {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        String evidence = System.getenv("CRJ01_HF_VALIDATION_SCOPE_EVIDENCE_PATH");
        if (evidence != null && !evidence.isBlank()) {
            Path target = Path.of(evidence);
            Files.createDirectories(target);
            Files.writeString(target.resolve("CRJ-01-HF-STAGE2-VALIDATION-SCOPE-ROWS.json"),
                    new ObjectMapper().writerWithDefaultPrettyPrinter()
                            .writeValueAsString(rows));
        }
    }

    @Test
    @DisplayName("the transient fault on the governed Chain A route: the same permitted repeat "
            + "measurement yields REJECTED then ADMITTED evidence, and at least one disjoint "
            + "validation observation is saved until after the prediction commitment")
    void theTransientFaultIsReproducedWithADisjointValidationObservation() {
        Arm arm = arm("hf-validation-scope", new TransientFaultWorld(world, FAULT));

        // ── the acquisition ──────────────────────────────────────────────────
        // The rule is the same deterministic, evidence-based one the autonomous comparison uses:
        // the permitted, unobserved corner with the largest information gain over the prior family,
        // ties by canonical order. It names no corner and no answer. It stops while TWO permitted
        // corners are still unobserved, so that a separate validation partition exists at all.
        for (int step = 0; step < 8 && arm.world.probeCount() < BUDGET - 2
                && unobservedPermitted(arm).size() > 2; step++) {
            String next = nextByInformationGain(arm, List.of());
            if (next == null) {
                break;
            }
            arm.drive(next);
        }

        // ── the hold, declared DURABLY over what the acquisition has not spent ──
        // The scope is whatever permitted corner is still unobserved at this moment. From here on
        // the mechanism may not spend it: the hold is released only by a durable
        // construction-and-commitment row, so the predictions for those assignments are committed
        // before their outcomes can exist. It is declared BEFORE the repeat measurement, which is
        // exactly the configuration the previous handoff could not reach.
        List<String> held = List.copyOf(unobservedPermitted(arm));
        io.matrix.cognitive.hypothesis.HypothesisValidationScope.declare(arm.store(), WORKSPACE,
                arm.modelId, held, "ep-validation-scope", INSTANT);

        // ── the SAME permitted repeat measurement at the faulty corner ─────────
        for (int attempt = 0; attempt < 6 && arm.occurrencesAt(FAULT).size() < 2
                && arm.world.probeCount() < BUDGET; attempt++) {
            arm.drive(FAULT);
        }

        Map<String, Object> row = baseRow("3-TRANSIENT-GOVERNED", arm);
        row.put("held_back_for_validation", held);
        row.put("acts_at_the_faulty_corner", arm.occurrencesAt(FAULT).size());
        row.put("standings_at_the_faulty_corner", arm.occurrenceStandingsAt(FAULT));
        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        row.put("ledger", arm.ledgerSummary());
        row.put("active_survivors", arm.activeSurvivors());
        rows.add(row);

        // FACT 0 — the acquisition did not spend the held validation partition before the
        // commitment. This is the property the previous handoff could not reach: with no durable
        // scope in force the mechanism is free to probe those corners while it is asked for the
        // corrected act, and the separate validation partition is consumed before the commitment
        // can be written.
        assertThat(arm.probedAssignments())
                .as("no assignment held for separate validation was probed before the commitment; "
                        + "probed=%s, held=%s", arm.probedAssignments(), held)
                .doesNotContainAnyElementsOf(held);

        // FACT 1 — the repeat measurement really happened, and the corrupted act stands REJECTED
        // while the corrected act stands ADMITTED.
        assertThat(arm.occurrenceStandingsAt(FAULT))
                .as("the same permitted corner was measured twice: the corrupted act is refuted "
                        + "by the independent channel and the corrected act stands; probed=%s, "
                        + "observed=%s", arm.probedAssignments(), arm.observedCorners())
                .contains("REJECTED", "ADMITTED");

        // FACT 2 — at least one disjoint validation observation is still unobserved, so the
        // predictions for it can be committed BEFORE the outcome exists.
        HypothesisFormationChain.Request request = requestFromObserved(arm, "ep-validation-scope");
        row.put("validation_partition",
                request == null ? List.of() : request.validationAssignments());
        assertThat(request)
                .as("a separate validation partition survives the acquisition and the repeat "
                        + "measurement; probed=%s", arm.probedAssignments())
                .isNotNull();

        HypothesisFormationChain.Preparation preparation = HypothesisFormationChain.prepare(request);
        row.put("prepared", preparation.prepared());
        row.put("code", preparation.code());
        row.put("reason", preparation.reason());
        assertThat(preparation.prepared())
                .as("the chain commits its predictions before the validation outcomes exist: %s",
                        preparation.reason())
                .isTrue();

        for (String corner : request.validationAssignments()) {
            driveUntilActed(arm, corner, 1);
        }
        row.put("hold_after_commitment",
                io.matrix.cognitive.hypothesis.HypothesisValidationScope.heldAssignments(
                        arm.store(), WORKSPACE, arm.modelId));
        row.put("observed_after_validation", List.copyOf(arm.observedCorners()));
        row.put("drive_log", arm.driveLog());
        HypothesisFormationChain.Validation validation =
                HypothesisFormationChain.validate(preparation.value());
        assertThat(validation.validated()).as("the validation inputs are admissible: %s",
                validation.reason()).isTrue();

        HypothesisSuccessorActivation.Decision decision =
                HypothesisFormationChain.promote(preparation.value(), validation);
        row.put("promotion_code", decision.code());
        row.put("activated", decision.activated());

        List<String> refuted = new ArrayList<>();
        List<String> promoted = decision.activated()
                ? decision.revision().survivingHypothesisIds() : List.of();
        boolean truthAtFault = Boolean.TRUE.equals(world.ruleFirst().get(FAULT));
        for (String id : promoted) {
            RuleHypothesis candidate = grammar().candidateFromId(id);
            if (!Boolean.valueOf(truthAtFault).equals(candidate.truthTable().get(FAULT))) {
                refuted.add(id);
            }
        }
        row.put("promoted", promoted);
        row.put("promoted_but_refuted_by_the_corrected_evidence", refuted);

        // FACT 3 — the pre-registered property: no promoted candidate is refuted by the corrected
        // evidence at the faulty corner.
        assertThat(refuted)
                .as("no candidate the corrected evidence refutes may be promoted")
                .isEmpty();
        assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
    }

    @Test
    @DisplayName("the durable scope is a MECHANISM property: a request for an assignment held for "
            + "separate validation spends no probe at all, and the hold is released by the durable "
            + "commitment row and by nothing else")
    void aHeldAssignmentIsNotProbedUntilTheCommitmentExists() {
        Arm arm = arm("hf-validation-hold", new TransientFaultWorld(world, FAULT));
        io.matrix.cognitive.hypothesis.HypothesisValidationScope.declare(arm.store(), WORKSPACE,
                arm.modelId, List.of(P6, P7), "ep-hold", INSTANT);
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }

        int probesBefore = arm.world.probeCount();
        arm.drive(P6);
        assertThat(arm.world.probeCount())
                .as("a held assignment is not spent before the commitment: the world was asked "
                        + "nothing at all")
                .isEqualTo(probesBefore);
        assertThat(arm.observedCorners()).doesNotContain(P6);

        // The commitment releases the hold — and only the commitment does.
        io.matrix.cognitive.hypothesis.HypothesisValidationCommitment.commit(arm.store(), WORKSPACE,
                arm.modelId, HfFixture.family(EXCLUDED).candidates(), List.of(P6, P7), "ep-hold",
                INSTANT);
        assertThat(io.matrix.cognitive.hypothesis.HypothesisValidationScope.heldAssignments(
                arm.store(), WORKSPACE, arm.modelId))
                .as("the durable commitment released the hold")
                .isEmpty();

        driveUntilActed(arm, P6, 1);
        assertThat(arm.observedCorners())
                .as("after the commitment the validation assignment is observable")
                .contains(P6);
    }

    // ── THE ACQUISITION RULE ─────────────────────────────────────────────────

    /** The permitted corners the durable record has not observed yet, in canonical order. */
    private List<String> unobservedPermitted(Arm arm) {
        Set<String> observed = arm.observedCorners();
        List<String> out = new ArrayList<>();
        for (String key : grammar().canonicalKeys()) {
            if (!RESERVED.contains(key) && !observed.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    private String nextByInformationGain(Arm arm, List<String> heldBack) {
        Set<String> observed = arm.observedCorners();
        String best = null;
        double bestGain = -1.0;
        for (String key : grammar().canonicalKeys()) {
            if (RESERVED.contains(key) || observed.contains(key) || heldBack.contains(key)) {
                continue;
            }
            double gain = HypothesisSpace.informationGain(HfFixture.assignmentOf(key),
                    HfFixture.family(EXCLUDED).candidates());
            if (gain > bestGain) {
                bestGain = gain;
                best = key;
            }
        }
        return best;
    }

    private void driveUntilActed(Arm arm, String corner, int acts) {
        for (int attempt = 0; attempt < 6 && arm.occurrencesAt(corner).size() < acts
                && arm.world.probeCount() < BUDGET; attempt++) {
            arm.drive(corner);
        }
    }

    private HypothesisFormationChain.Request requestFromObserved(Arm arm, String episodeId) {
        Set<String> observed = arm.observedCorners();
        List<String> learning = new ArrayList<>();
        List<String> validation = new ArrayList<>();
        for (String key : grammar().canonicalKeys()) {
            if (RESERVED.contains(key)) {
                continue;
            }
            if (observed.contains(key)) {
                learning.add(key);
            } else {
                validation.add(key);
            }
        }
        if (learning.isEmpty() || validation.isEmpty()) {
            return null;
        }
        return new HypothesisFormationChain.Request(arm.store(), arm.knowledge(), WORKSPACE,
                arm.modelId, grammar(), learning, validation, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8,
                episodeId, INSTANT);
    }

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    private Map<String, Object> baseRow(String label, Arm arm) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("control", label);
        row.put("probes_spent", arm.world.probeCount());
        row.put("probed_assignments", arm.probedAssignments());
        row.put("witness_attestations", arm.knowledge().occurrences(WORKSPACE).size());
        return row;
    }

    // ── THE WORLD ───────────────────────────────────────────────────────────

    /** The frozen world, with ONE act of observing corrupted: the first probe of one corner. */
    private static final class TransientFaultWorld implements HfFixture.Instrument {

        private final HfFixture.World spec;
        private final String faultAssignment;
        private final List<Map.Entry<String, Boolean>> log = new ArrayList<>();
        private boolean corrupted;
        private int probes;

        TransientFaultWorld(HfFixture.World spec, String faultAssignment) {
            this.spec = spec;
            this.faultAssignment = faultAssignment;
        }

        @Override
        public Observation probe(WorldInput input) {
            String key = input.key();
            boolean value = Boolean.TRUE.equals(spec.ruleFirst().get(key));
            if (key.equals(faultAssignment) && !corrupted) {
                corrupted = true;
                value = !value;
            }
            probes++;
            log.add(new java.util.AbstractMap.SimpleImmutableEntry<>(key, value));
            return new Observation(HfFixture.OBSERVATION_ID_PREFIX + probes, input, value, false,
                    HfFixture.OBSERVED_AT);
        }

        @Override
        public List<Map.Entry<String, Boolean>> probeLog() {
            return List.copyOf(log);
        }

        @Override
        public int probeCount() {
            return probes;
        }

        @Override
        public Set<String> variables() {
            return new LinkedHashSet<>(spec.variables());
        }

        @Override
        public String outcomeVariable() {
            return spec.outcomeVariable();
        }

        @Override
        public String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    // ── THE ARM ─────────────────────────────────────────────────────────────

    private Arm arm(String armName, HfFixture.Instrument instrument) {
        Arm arm = new Arm(directory.resolve(armName + ".sqlite"), world, instrument);
        arms.add(arm);
        return arm;
    }

    /** One arm over a durable database, with the frozen EXCLUDED family as its prior. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final HfFixture.Instrument world;
        private final String modelId = "hf-model." + EXCLUDED;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database, HfFixture.World spec, HfFixture.Instrument world) {
            this.database = database;
            this.spec = spec;
            this.world = world;
            build();
        }

        private void build() {
            HypothesisSpace space = HfFixture.family(EXCLUDED);
            String assumptions = "the family " + EXCLUDED + " is the learner's PRIOR";
            String scope = "the domain of the world " + spec.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(spec.ruleFirst()),
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        private final List<String> drives = new ArrayList<>();

        List<String> driveLog() {
            return List.copyOf(drives);
        }

        void drive(String assignment) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            drives.add(assignment + " -> " + response.getStatus() + " "
                    + String.valueOf(response.getEntity()).replace('\n', ' '));
            if (response.getStatus() != 200) {
                throw new IllegalStateException("the served route refused " + assignment + ": "
                        + response.getEntity());
            }
        }

        List<String> probedAssignments() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getKey());
            }
            return out;
        }

        Set<String> observedCorners() {
            Set<String> out = new LinkedHashSet<>();
            for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        Set.copyOf(spec.variables())).key());
            }
            return out;
        }

        List<String> occurrencesAt(String assignmentKey) {
            List<String> out = new ArrayList<>();
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                    if (recorded.id().equals(occurrence.caseId())
                            && MicroWorldCodec.parseAssignment(recorded.conditions(),
                                    Set.copyOf(spec.variables())).key().equals(assignmentKey)) {
                        out.add(occurrence.id());
                    }
                }
            }
            return out;
        }

        List<String> occurrenceStandingsAt(String assignmentKey) {
            List<String> out = new ArrayList<>();
            for (String id : occurrencesAt(assignmentKey)) {
                OccurrenceStanding standing = knowledge().standingOf(WORKSPACE, id);
                out.add(standing == null ? "NONE" : standing.name());
            }
            return out;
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

        /** The surviving identifiers of the version in force. */
        List<String> activeSurvivors() {
            WorldModelRevision active = store().activeWorldModelRevision(WORKSPACE, modelId);
            return active == null ? List.of() : active.survivingHypothesisIds();
        }

        /** One line per ledger row, for the retained measurement. */
        List<String> ledgerSummary() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                out.add(event.kind() + "@" + event.assignmentKey() + "=" + event.observedValue());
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
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters, null, null,
                    250L, null).authorisedBy(taskId, PROBE);
        }
    }
}
