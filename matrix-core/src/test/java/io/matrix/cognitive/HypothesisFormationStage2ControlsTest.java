package io.matrix.cognitive;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.BoundedHypothesisConstructor;
import io.matrix.cognitive.hypothesis.Construction;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.hypothesis.InsufficiencyVerdict;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.OccurrenceStanding;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION — Stage 2: the TEN CONTROLS of the pre-registration
 * {@code docs-v2/engineering/CRJ-01-HF-STAGE2-PREREGISTRATION.md}, executed over the same
 * evidence sequence, the same eight-probe budget and the same reserved evaluation corners as the
 * Stage 2 arms.
 *
 * <p><b>What is asserted and what is measured.</b> Each control asserts only what the control
 * exists to falsify; every measurement is written to the rows. A control that FAILS is a RESULT
 * and its row is retained.</p>
 *
 * <p><b>What is not touched.</b> No production file, no frozen artefact and no sibling test.</p>
 */
class HypothesisFormationStage2ControlsTest {

    /** The workspace the micro-world's records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    /** The permission a probe needs. */
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;

    /** The model identity prefix of an arm. */
    private static final String MODEL_PREFIX = "hf-model.";

    /** The frozen family that CONTAINS the frozen world's rule. */
    private static final String INCLUDED = "hf-fam-inc-v1";

    /** The frozen family that does NOT contain the frozen world's rule. */
    private static final String EXCLUDED = "hf-fam-exc-v1";

    /** The identifier of the successor family a promotion writes. */
    private static final String SUCCESSOR_FAMILY = "hf-fam-exc-v1+generated-1";

    /** The version of the successor family a promotion writes. */
    private static final String SUCCESSOR_VERSION = "v1";

    /** Canonical position 1 — the first reserved (evaluation) corner. */
    private static final String P1 = "alpha=0,beta=0,gamma=0";

    /** Canonical position 2 — a learning corner. */
    private static final String P2 = "alpha=0,beta=0,gamma=1";

    /** Canonical position 3 — a learning corner. */
    private static final String P3 = "alpha=0,beta=1,gamma=0";

    /** Canonical position 4 — a revision corner; the frozen world's regime trigger. */
    private static final String P4 = "alpha=0,beta=1,gamma=1";

    /** Canonical position 5 — a revision corner. */
    private static final String P5 = "alpha=1,beta=0,gamma=0";

    /** Canonical position 6 — a validation corner. */
    private static final String P6 = "alpha=1,beta=0,gamma=1";

    /** Canonical position 7 — a validation corner. */
    private static final String P7 = "alpha=1,beta=1,gamma=0";

    /** Canonical position 8 — the last reserved (evaluation) corner. */
    private static final String P8 = "alpha=1,beta=1,gamma=1";

    /** The variables of the world, in canonical order. */
    private static final List<String> VARIABLES = List.of("alpha", "beta", "gamma");

    /** The learning and revision corners — the construction's ONLY evidence. */
    private static final List<String> LEARNING_AND_REVISION = List.of(P2, P3, P4, P5);

    /** The separate validation set. */
    private static final List<String> VALIDATION = List.of(P6, P7);

    /** The reserved evaluation corners; they are never probed and never constructed from. */
    private static final Set<String> RESERVED = Set.of(P1, P8);

    /** The total probe budget, as the pre-registration fixes it. */
    private static final int TOTAL_BUDGET = 8;

    /** The DECLARED grammar: conjunctions of 1..3 literals, disjunctions of 1..2 of them. */
    private static final DeclaredGrammar GRAMMAR =
            new DeclaredGrammar(VARIABLES, "beacon", 2, 3, "g-");

    /** The instant a promotion is written at; no clock is read anywhere in this harness. */
    private static final String INSTANT = "2026-12-05T00:00:00Z";

    /** The environment variable that names the isolated directory the rows go to. */
    private static final String ROWS_ENV = "CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH";

    /** The name of the rows file inside that directory. */
    private static final String ROWS_FILE = "CRJ-01-HF-STAGE2-CONTROLS-ROWS.json";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();
    private final List<Map<String, Object>> rows = new ArrayList<>();
    private HfFixture.World world;

    @BeforeEach
    void setUp() {
        world = HfFixture.world();
    }

    @AfterEach
    void tearDown() throws Exception {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
        writeRows();
    }

    // ── THE TEST-SIDE WORLDS ──────────────────────────────────────────────────

    /** A world that can say what its OWN independent measurement state is. */
    private interface MeasuredWorld extends HfFixture.Instrument {

        /** The world's own independent measurement state. */
        Map<String, Boolean> measurementState();
    }

    /** The shared machinery of every test-side world: a probe log and nothing else. */
    private abstract class TableWorld implements MeasuredWorld {

        private final HfFixture.World spec;
        private final List<Map.Entry<String, Boolean>> log = new ArrayList<>();
        private int probes;

        TableWorld(HfFixture.World spec) {
            this.spec = spec;
        }

        /** The answer this world gives at an assignment, BEFORE the probe is logged. */
        abstract boolean answer(String key);

        @Override
        public Observation probe(WorldInput input) {
            String key = input.key();
            if (!spec.assignmentKeys().contains(key)) {
                throw new IllegalArgumentException("the world does not accept " + key);
            }
            boolean value = answer(key);
            probes++;
            log.add(new AbstractMap.SimpleImmutableEntry<>(key, value));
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
            return spec.worldId();
        }

        HfFixture.World spec() {
            return spec;
        }
    }

    /** The frozen world, unchanged. */
    private final class FrozenWorld extends TableWorld {

        FrozenWorld(HfFixture.World spec) {
            super(spec);
        }

        @Override
        boolean answer(String key) {
            return Boolean.TRUE.equals(spec().ruleFirst().get(key));
        }

        @Override
        public Map<String, Boolean> measurementState() {
            return spec().ruleFirst();
        }
    }

    /**
     * The one-way, probe-triggered regime change: the answer AT the trigger belongs to regime 1,
     * and every probe strictly after it answers regime 2. No clock, no randomness.
     */
    private final class RegimeChangeWorld extends TableWorld {

        private boolean changed;

        RegimeChangeWorld(HfFixture.World spec) {
            super(spec);
        }

        @Override
        boolean answer(String key) {
            boolean value = Boolean.TRUE.equals(
                    (changed ? spec().ruleSecond() : spec().ruleFirst()).get(key));
            if (!changed && key.equals(spec().trigger())) {
                changed = true;
            }
            return value;
        }

        @Override
        public Map<String, Boolean> measurementState() {
            return changed ? spec().ruleSecond() : spec().ruleFirst();
        }

        /** Whether the world has already entered the second regime. */
        boolean changed() {
            return changed;
        }
    }

    /** A world whose FIRST probe at one named assignment reports the wrong value. */
    private final class TransientFaultWorld extends TableWorld {

        private final String faultKey;
        private boolean faulted;

        TransientFaultWorld(HfFixture.World spec, String faultKey) {
            super(spec);
            this.faultKey = faultKey;
        }

        @Override
        boolean answer(String key) {
            boolean truth = Boolean.TRUE.equals(spec().ruleFirst().get(key));
            if (!faulted && key.equals(faultKey)) {
                faulted = true;
                return !truth;
            }
            return truth;
        }

        @Override
        public Map<String, Boolean> measurementState() {
            return spec().ruleFirst();
        }
    }

    /** The out-of-grammar control: TRUE at exactly P2, P3 and P5, FALSE elsewhere. */
    private final class OutOfGrammarWorld extends TableWorld {

        private final Map<String, Boolean> table = new LinkedHashMap<>();

        OutOfGrammarWorld(HfFixture.World spec) {
            super(spec);
            for (String key : spec.assignmentKeys()) {
                table.put(key, List.of(P2, P3, P5).contains(key));
            }
        }

        @Override
        boolean answer(String key) {
            return Boolean.TRUE.equals(table.get(key));
        }

        @Override
        public Map<String, Boolean> measurementState() {
            return Map.copyOf(table);
        }
    }

    /** The persistent correlated channel of the fixture, with its latent state exposed. */
    private final class ChannelWorldWrapper implements MeasuredWorld {

        private final Map<String, Boolean> latent;
        private final HfFixture.ChannelWorld delegate;

        ChannelWorldWrapper(Map<String, Boolean> latent, String channelAssignment,
                            String environmentId) {
            this.latent = Map.copyOf(latent);
            this.delegate = new HfFixture.ChannelWorld(latent, channelAssignment, environmentId);
        }

        @Override
        public Map<String, Boolean> measurementState() {
            return latent;
        }

        @Override
        public Observation probe(WorldInput input) {
            return delegate.probe(input);
        }

        @Override
        public List<Map.Entry<String, Boolean>> probeLog() {
            return delegate.probeLog();
        }

        @Override
        public int probeCount() {
            return delegate.probeCount();
        }

        @Override
        public Set<String> variables() {
            return delegate.variables();
        }

        @Override
        public String outcomeVariable() {
            return delegate.outcomeVariable();
        }

        @Override
        public String environmentId() {
            return delegate.environmentId();
        }
    }

    // ── ONE ARM ──────────────────────────────────────────────────────────────

    /** One arm: the world, the serving stack and the durable store over it. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final String armName;
        private final String modelId;
        private final String priorFamilyId;
        private final MeasuredWorld world;
        private final boolean witness;
        private final boolean authorised;
        private String familyId;
        private String familyVersion;
        private HypothesisSpace space;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;
        private int constructions;
        private int promotions;
        private Boolean rebuiltEqualsActivated;
        private List<String> constructionInputs = new ArrayList<>();
        private final List<Map<String, Object>> committed = new ArrayList<>();
        private final List<String> requested = new ArrayList<>();

        /** Every assignment this arm was ASKED about, served or refused, in order. */
        List<String> requestedAssignments() {
            return List.copyOf(requested);
        }

        /** How many times each assignment was actually PROBED. */
        Map<String, Integer> probeCountsByAssignment() {
            Map<String, Integer> out = new LinkedHashMap<>();
            for (String key : probedAssignments()) {
                out.merge(key, 1, Integer::sum);
            }
            return out;
        }

        /** The assignments that have a durable observation of any standing. */
        List<String> durableObservedAssignments() {
            List<String> out = new ArrayList<>();
            for (Case occurrenceCase : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(occurrenceCase.conditions(),
                        Set.copyOf(spec.variables())).key());
            }
            return out;
        }

        /** The observed corners at which EVERY surviving candidate is wrong about this world. */
        List<String> wrongAtObservedCorners() {
            List<String> surviving = survivingHypothesisIds();
            List<RuleHypothesis> candidates = new ArrayList<>();
            for (RuleHypothesis candidate : space.candidates()) {
                if (surviving.contains(candidate.id())) {
                    candidates.add(candidate);
                }
            }
            List<String> wrong = new ArrayList<>();
            for (String key : probedAssignments()) {
                boolean truth = Boolean.TRUE.equals(world.measurementState().get(key));
                boolean allWrong = !candidates.isEmpty();
                for (RuleHypothesis candidate : candidates) {
                    if (Boolean.TRUE.equals(candidate.truthTable().get(key)) == truth) {
                        allWrong = false;
                        break;
                    }
                }
                if (allWrong) {
                    wrong.add(key);
                }
            }
            return wrong;
        }

        Arm(String armName, String modelId, String familyId, String familyVersion,
            HypothesisSpace space, MeasuredWorld world, boolean witness, boolean authorised) {
            this.database = directory.resolve(armName + ".sqlite");
            this.spec = world instanceof TableWorld table ? table.spec() : HfFixture.world();
            this.armName = armName;
            this.modelId = modelId;
            this.priorFamilyId = familyId;
            this.world = world;
            this.witness = witness;
            this.authorised = authorised;
            this.familyId = familyId;
            this.familyVersion = familyVersion;
            this.space = space;
            build();
        }

        private void build() {
            String assumptions = "the family " + familyId + " is the learner's PRIOR for the world "
                    + spec.worldId() + "; it was frozen before the mechanism existed";
            String scope = "the domain of the world " + spec.worldId()
                    + ": three boolean inputs, eight assignments";
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-01T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, familyId, familyVersion,
                    space, assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, familyId, familyVersion,
                    space, assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(authorised
                    ? new BindingIssuer(
                            io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID)
                    : new NoAuthorityIssuer(
                            io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            if (witness) {
                service.occurrenceWitness(new HfIndependentWitness(world.measurementState()),
                        HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                        Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            }
            resource = new CognitiveResource();
            resource.service = service;
        }

        /** Closes the serving stack and rebuilds it over the SAME durable database. */
        void restart(HypothesisSpace successorSpace, String successorFamilyId,
                     String successorFamilyVersion) {
            close();
            this.space = successorSpace;
            this.familyId = successorFamilyId;
            this.familyVersion = successorFamilyVersion;
            build();
        }

        /** Drives the served route over the requested assignments; every request must be served. */
        void drive(List<String> assignments) {
            for (String assignment : assignments) {
                int status = driveRaw(assignment);
                if (status != 200) {
                    throw new IllegalStateException("the served route refused " + assignment
                            + " with status " + status);
                }
            }
        }

        /** Drives the served route with an explicit idempotency key per request. */
        void driveKeyed(List<String> assignments, String keyPrefix) {
            for (int index = 0; index < assignments.size(); index++) {
                String assignment = assignments.get(index);
                String key = keyPrefix + "-" + index + "-" + assignment;
                int status = driveRawKeyed(assignment, key);
                if (status != 200) {
                    throw new IllegalStateException("the served route refused " + assignment
                            + " with status " + status);
                }
            }
        }

        /** Drives ONE keyed request and reports the served status; never throws on a refusal. */
        int driveRawKeyed(String assignment, String key) {
            requested.add(assignment);
            try {
                jakarta.ws.rs.core.Response response =
                        resource.observe(new CognitiveResource.ObserveRequest(assignment, key));
                return response.getStatus();
            } catch (RuntimeException e) {
                return -1;
            }
        }

        /** Drives ONE request and reports the served status; never throws on a refusal. */
        int driveRaw(String assignment) {
            requested.add(assignment);
            try {
                jakarta.ws.rs.core.Response response =
                        resource.observe(new CognitiveResource.ObserveRequest(assignment));
                return response.getStatus();
            } catch (RuntimeException e) {
                return -1;
            }
        }

        /** Scores ONE reserved corner through the served prediction-only path. */
        Map<String, Object> score(String assignmentKey) {
            int probesBefore = world.probeCount();
            int status = driveRaw(assignmentKey);
            boolean truth = Boolean.TRUE.equals(world.measurementState().get(assignmentKey));
            Prediction prediction = lastPredictionFor(assignmentKey);
            String value = prediction == null ? null : prediction.predictedValue();
            String outcome;
            if (value == null || "abstained".equals(value) || "insufficient".equals(value)) {
                outcome = "ABSTAINED";
            } else if (Boolean.parseBoolean(value) == truth) {
                outcome = "CORRECT";
            } else {
                outcome = "INCORRECT";
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("assignment", assignmentKey);
            entry.put("prediction", value == null ? "none" : value);
            entry.put("truth", Boolean.toString(truth));
            entry.put("outcome", outcome);
            entry.put("served_status", status);
            entry.put("probes_spent_by_the_request", world.probeCount() - probesBefore);
            return entry;
        }

        /** The last durable prediction the kernel wrote about an assignment. */
        Prediction lastPredictionFor(String assignmentKey) {
            Prediction last = null;
            for (Prediction prediction : store().predictions(WORKSPACE)) {
                if (("lamp@" + assignmentKey).equals(prediction.subject())) {
                    last = prediction;
                }
            }
            return last;
        }

        List<String> probedAssignments() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getKey());
            }
            return out;
        }

        List<Boolean> observedValues() {
            List<Boolean> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getValue());
            }
            return out;
        }

        /** The durable verdict that the frozen family is refuted. */
        List<WorldAdaptationEvent> familyVerdict() {
            List<WorldAdaptationEvent> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                if (WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(event.kind())) {
                    out.add(event);
                }
            }
            return out;
        }

        List<String> ledgerKinds() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                out.add(event.kind());
            }
            return out;
        }

        Map<String, OccurrenceStanding> standings() {
            Map<String, OccurrenceStanding> out = new LinkedHashMap<>();
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                OccurrenceStanding standing = knowledge().standingOf(WORKSPACE, occurrence.id());
                if (standing != null) {
                    out.put(occurrence.id(), standing);
                }
            }
            return out;
        }

        List<String> admittedOccurrences() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, OccurrenceStanding> entry : standings().entrySet()) {
                if (entry.getValue() == OccurrenceStanding.ADMITTED) {
                    out.add(entry.getKey());
                }
            }
            return out;
        }

        /** Every occurrence of an assignment, as {@code id:value:STANDING}. */
        List<String> occurrenceStandingsAt(String assignmentKey) {
            List<String> out = new ArrayList<>();
            Map<String, Case> cases = new LinkedHashMap<>();
            for (Case occurrenceCase : knowledge().cases(WORKSPACE)) {
                cases.put(occurrenceCase.id(), occurrenceCase);
            }
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                Case occurrenceCase = cases.get(occurrence.caseId());
                if (occurrenceCase == null) {
                    continue;
                }
                String key = MicroWorldCodec.parseAssignment(occurrenceCase.conditions(),
                        Set.copyOf(spec.variables())).key();
                if (!key.equals(assignmentKey)) {
                    continue;
                }
                boolean lamp = occurrenceCase.outcome() != null
                        && occurrenceCase.outcome().contains(MicroWorldCodec.LAMP_ON);
                OccurrenceStanding standing = knowledge().standingOf(WORKSPACE, occurrence.id());
                out.add(occurrence.id() + ":" + lamp + ":"
                        + (standing == null ? "NONE" : standing.name()));
            }
            return out;
        }

        List<String> survivingHypothesisIds() {
            WorldModelRevision revision = store().activeWorldModelRevision(WORKSPACE, modelId);
            return revision == null ? List.of() : revision.survivingHypothesisIds();
        }

        int revisionCount() {
            return store().worldModelRevisions(WORKSPACE, modelId).size();
        }

        /** The observations whose occurrence stands ADMITTED, with the ACCEPTED disposition. */
        List<Observation> admittedObservations() {
            List<Observation> out = new ArrayList<>();
            Map<String, Case> cases = new LinkedHashMap<>();
            for (Case occurrenceCase : knowledge().cases(WORKSPACE)) {
                cases.put(occurrenceCase.id(), occurrenceCase);
            }
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                if (knowledge().standingOf(WORKSPACE, occurrence.id())
                        != OccurrenceStanding.ADMITTED) {
                    continue;
                }
                Case occurrenceCase = cases.get(occurrence.caseId());
                if (occurrenceCase == null) {
                    continue;
                }
                WorldInput input = MicroWorldCodec.parseAssignment(occurrenceCase.conditions(),
                        Set.copyOf(spec.variables()));
                boolean lamp = occurrenceCase.outcome() != null
                        && occurrenceCase.outcome().contains(MicroWorldCodec.LAMP_ON);
                out.add(new Observation("obs-" + occurrenceCase.id(), input, lamp, false,
                        occurrenceCase.observedAt(), ObservationDisposition.ACCEPTED));
            }
            return out;
        }

        List<Observation> learningEvidence() {
            List<Observation> out = new ArrayList<>();
            for (Observation observation : admittedObservations()) {
                if (LEARNING_AND_REVISION.contains(observation.assignmentKey())) {
                    out.add(observation);
                }
            }
            return out;
        }

        List<Observation> validationEvidence() {
            List<Observation> out = new ArrayList<>();
            for (Observation observation : admittedObservations()) {
                if (VALIDATION.contains(observation.assignmentKey())) {
                    out.add(observation);
                }
            }
            return out;
        }

        String armName() {
            return armName;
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
                WorldInput assignment, long stateRevision) {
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
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters,
                    null, null, 250L, null).authorisedBy(taskId, PROBE);
        }
    }

    /** An issuer that records NO authority: the probe must be REFUSED. */
    private static final class NoAuthorityIssuer implements ActiveDiscovery.Issuer {

        private final String environmentId;

        NoAuthorityIssuer(String environmentId) {
            this.environmentId = environmentId;
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now,
                io.matrix.cognitive.microworld.Experiment experiment,
                WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            String actionId = "act-probe-" + episodeId;
            store.recordTask(new CognitiveTask(taskId, WORKSPACE, "hypothesis-formation",
                    "the grant covers one probe of the micro-world", "a goal", "a benefit",
                    "a cost", "a completion", "a stop", List.of(PROBE), 250L,
                    CognitiveTask.STATUS_OPEN, now, null));
            // NO recordProbeAuthority and NO authorisedBy: this issuer grants nothing.
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters,
                    null, null, 250L, null);
        }
    }

    // ── THE SHARED HARNESS ───────────────────────────────────────────────────

    private Arm arm(String armName, String familyId, MeasuredWorld world, boolean witness) {
        return arm(armName, familyId, world, witness, true);
    }

    private Arm arm(String armName, String familyId, MeasuredWorld world, boolean witness,
                    boolean authorised) {
        Arm arm = new Arm(armName, MODEL_PREFIX + familyId + "." + armName, familyId, "v1",
                HfFixture.family(familyId), world, witness, authorised);
        arms.add(arm);
        return arm;
    }

    /** The historical acquisition partition: P2, P3, P4, P5, and then the mechanism's own probe. */
    private void driveTheHistoricalPartition(Arm arm) {
        arm.drive(List.of(P2, P3, P4, P5));
        arm.drive(List.of(P5));
    }

    private void driveValidation(Arm arm) {
        arm.drive(VALIDATION);
    }

    /** The bounded construction over the ADMITTED learning and revision evidence. */
    private Construction construct(Arm arm) {
        List<WorldAdaptationEvent> verdict = arm.familyVerdict();
        InsufficiencyVerdict trigger = verdict.isEmpty() ? null
                : new InsufficiencyVerdict(verdict.get(0).kind(), verdict.get(0).assignmentKey(),
                        verdict.get(0).reason(), arm.priorFamilyId, verdict.get(0).modelVersion());
        List<Observation> evidence = arm.learningEvidence();
        arm.constructionInputs = evidence.stream().map(Observation::assignmentKey).toList();
        Construction construction = BoundedHypothesisConstructor.create()
                .construct(GRAMMAR, evidence, HfFixture.family(arm.priorFamilyId).candidates(),
                        trigger);
        arm.constructions++;
        return construction;
    }

    /** Commits the candidates' predictions for a validation corner BEFORE the probe. */
    private void commit(Arm arm, String corner, List<RuleHypothesis> candidates) {
        for (RuleHypothesis candidate : candidates) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("assignment", corner);
            entry.put("candidate", candidate.id());
            entry.put("predicted", Boolean.toString(
                    Boolean.TRUE.equals(candidate.truthTable().get(corner))));
            arm.committed.add(entry);
        }
    }

    /** One promotion attempt and the survivor set it was built from. */
    private record Promotion(HypothesisSuccessorActivation.Decision decision,
                             List<RuleHypothesis> survivors, HypothesisSpace space,
                             WorldModelRevision predecessor,
                             List<RuleHypothesis> validationSurvivors) {
    }

    /** Promotes exactly what the validation evidence leaves of the constructed candidates. */
    private Promotion promote(Arm arm, Construction construction, String episodeId) {
        WorldModelRevision predecessor = arm.store().activeWorldModelRevision(WORKSPACE,
                arm.modelId);
        if (construction.candidates().isEmpty()) {
            // There is nothing to promote; the mechanism writes nothing and no space is built.
            return new Promotion(null, List.of(), arm.space, predecessor, List.of());
        }
        HypothesisSpace constructed = new HypothesisSpace(VARIABLES, construction.candidates());
        List<RuleHypothesis> validationSurvivors =
                constructed.consistentWith(arm.validationEvidence());
        // The promoted set is what the WHOLE durable admissible record reproduces over the
        // successor space, which is exactly what the activation replays.
        List<RuleHypothesis> survivors = constructed.consistentWith(arm.admittedObservations());
        HypothesisSpace successorSpace = survivors.isEmpty() ? constructed
                : new HypothesisSpace(VARIABLES, survivors);
        HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, predecessor,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, successorSpace, survivors, RESERVED,
                "the successor is the validated result of the bounded construction",
                "the domain of the world " + world.worldId()
                        + ": three boolean inputs, eight assignments",
                "the bounded construction over the declared grammar, filtered by the separate "
                        + "validation evidence",
                episodeId, INSTANT);
        if (decision.activated()) {
            arm.promotions++;
        }
        return new Promotion(decision, survivors, successorSpace, predecessor,
                validationSurvivors);
    }

    /** Restarts the arm against the SAME durable database and scores the reserved corners. */
    private List<Map<String, Object>> restartAndScore(Arm arm, HypothesisSpace space,
                                                      String familyId, String familyVersion,
                                                      String activatedVersion) {
        arm.restart(space, familyId, familyVersion);
        WorldModelRevision rebuilt = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        arm.rebuiltEqualsActivated = rebuilt != null
                && rebuilt.version().equals(activatedVersion)
                && rebuilt.familyId().equals(familyId);
        List<Map<String, Object>> evaluation = new ArrayList<>();
        for (String corner : List.of(P1, P8)) {
            evaluation.add(arm.score(corner));
        }
        return evaluation;
    }

    /** The promotion code, or NONE when nothing was promoted. */
    private static String code(Promotion promotion) {
        return promotion == null || promotion.decision() == null ? "NONE"
                : promotion.decision().code();
    }

    /** Restarts against the SAME durable database and scores the reserved corners. */
    private List<Map<String, Object>> evaluate(Arm arm, Promotion promotion) {
        if (promotion != null && promotion.decision() != null && promotion.decision().activated()) {
            return restartAndScore(arm, promotion.space(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION,
                    promotion.decision().revision().version());
        }
        return restartAndScore(arm, arm.space, arm.priorFamilyId, "v1", activeVersionOf(arm));
    }

    /**
     * The COVERAGE step: before a promotion is attempted, the remaining authorised probes are
     * spent through the SERVED path on the permitted (non-reserved) corners that have no durable
     * observation, bounded by the budget of eight.
     */
    private Map<String, Object> coverage(Arm arm) {
        List<String> permitted = new ArrayList<>();
        for (String key : world.assignmentKeys()) {
            if (!RESERVED.contains(key)) {
                permitted.add(key);
            }
        }
        List<String> observedBefore = arm.durableObservedAssignments();
        List<String> unobservedBefore = new ArrayList<>();
        for (String key : permitted) {
            if (!observedBefore.contains(key)) {
                unobservedBefore.add(key);
            }
        }
        int probesBefore = arm.world.probeCount();
        List<String> served = new ArrayList<>();
        for (String key : unobservedBefore) {
            if (arm.world.probeCount() >= TOTAL_BUDGET) {
                break;
            }
            served.add(key + ":" + arm.driveRaw(key));
        }
        List<String> observedAfter = arm.durableObservedAssignments();
        List<String> unobservedAfter = new ArrayList<>();
        for (String key : permitted) {
            if (!observedAfter.contains(key)) {
                unobservedAfter.add(key);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("permitted_corners_unobserved_before_coverage", unobservedBefore);
        out.put("permitted_corners_unobserved_at_promotion", unobservedAfter);
        out.put("probes_spent_before_coverage", probesBefore);
        out.put("probes_spent_after_coverage", arm.world.probeCount());
        out.put("coverage_requests", served);
        return out;
    }

    /** A coverage record for a control that deliberately does NOT run the coverage step. */
    private Map<String, Object> noCoverage(Arm arm, String reason) {
        List<String> permitted = new ArrayList<>();
        for (String key : world.assignmentKeys()) {
            if (!RESERVED.contains(key)) {
                permitted.add(key);
            }
        }
        List<String> observed = arm.durableObservedAssignments();
        List<String> unobserved = new ArrayList<>();
        for (String key : permitted) {
            if (!observed.contains(key)) {
                unobserved.add(key);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("permitted_corners_unobserved_before_coverage", unobserved);
        out.put("permitted_corners_unobserved_at_promotion", unobserved);
        out.put("probes_spent_before_coverage", arm.world.probeCount());
        out.put("probes_spent_after_coverage", arm.world.probeCount());
        out.put("coverage_requests", List.of());
        out.put("coverage_not_run", reason);
        return out;
    }

    /** Grades a row PASS / FAIL / NOT_EXECUTED and attaches the coverage record. */
    private Map<String, Object> graded(Map<String, Object> row, Map<String, Object> coverage,
                                       String result) {
        row.put("coverage", coverage);
        row.put("control_result", result);
        return row;
    }

    private static String activeVersionOf(Arm arm) {
        WorldModelRevision revision = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        return revision == null ? "" : revision.version();
    }

    private Map<String, Object> row(String control, Arm arm, Construction construction,
                                    Promotion promotion, List<Map<String, Object>> evaluation,
                                    String note) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("control", control);
        row.put("arm", arm.armName());
        row.put("family", arm.familyId);
        row.put("model", arm.modelId);
        row.put("world", arm.world.getClass().getSimpleName() + "@"
                + arm.world.environmentId());

        List<Map<String, Object>> acquisition = new ArrayList<>();
        List<String> assignments = arm.probedAssignments();
        List<Boolean> values = arm.observedValues();
        for (int index = 0; index < assignments.size(); index++) {
            Map<String, Object> pair = new LinkedHashMap<>();
            pair.put("assignment", assignments.get(index));
            pair.put("reported", Boolean.toString(values.get(index)));
            acquisition.add(pair);
        }
        row.put("acquisition", acquisition);

        Map<String, Object> witnessProvenance = new LinkedHashMap<>();
        witnessProvenance.put("configured", arm.witness);
        witnessProvenance.put("source", HfIndependentWitness.SOURCE_ID);
        witnessProvenance.put("failure_domain", HfIndependentWitness.FAILURE_DOMAIN_ID);
        witnessProvenance.put("measurement_state_origin",
                "the independent measurement state of the world of this arm");
        witnessProvenance.put("measurement_state", arm.world.measurementState());
        row.put("witness_provenance", witnessProvenance);

        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        row.put("admitted_occurrences", arm.admittedOccurrences().size());

        List<Map<String, Object>> occurrences = new ArrayList<>();
        for (ObservationOccurrence occurrence : arm.knowledge().occurrences(WORKSPACE)) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("occurrence", occurrence.id());
            entry.put("case", occurrence.caseId());
            OccurrenceStanding standing = arm.knowledge().standingOf(WORKSPACE, occurrence.id());
            entry.put("standing", standing == null ? "NONE" : standing.name());
            occurrences.add(entry);
        }
        row.put("occurrences", occurrences);

        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("construction", constructionRow(construction));
        row.put("promotion", promotionRow(promotion));
        row.put("evaluation", evaluation == null ? List.of() : evaluation);
        row.put("committed_predictions", arm.committed);
        row.put("construction_inputs", arm.constructionInputs);
        row.put("ledger_kinds", arm.ledgerKinds());
        row.put("probes_spent", arm.world.probeCount());
        row.put("probes_allowed", TOTAL_BUDGET);
        row.put("note", note);
        return row;
    }

    private static Map<String, Object> constructionRow(Construction construction) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (construction == null) {
            out.put("triggered", false);
            out.put("code", "NONE");
            out.put("candidates", List.of());
            return out;
        }
        out.put("triggered", construction.triggered());
        out.put("code", construction.code());
        out.put("candidates", construction.candidateIds());
        out.put("derivations_recorded", construction.derivationCount());
        out.put("terms_considered", construction.termsConsidered());
        out.put("terms_admissible", construction.termsAdmissible());
        out.put("forms_composed", construction.formsComposed());
        out.put("forms_accepted", construction.formsAccepted());
        out.put("forms_deduplicated", construction.formsDeduplicated());
        out.put("forms_rejected", construction.formsRejected());
        out.put("novel_candidates", construction.novelCandidates());
        out.put("evidence_used", construction.evidenceUsed());
        out.put("evidence_refused", construction.evidenceRefused());
        return out;
    }

    private static Map<String, Object> promotionRow(Promotion promotion) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (promotion == null || promotion.decision() == null) {
            out.put("code", "NONE");
            out.put("activated", false);
            out.put("successor_version", "");
            out.put("state", "");
            return out;
        }
        HypothesisSuccessorActivation.Decision decision = promotion.decision();
        WorldModelRevision successor = decision.revision();
        out.put("code", decision.code());
        out.put("activated", decision.activated());
        out.put("reason", decision.reason());
        out.put("promoted", promotion.survivors().stream().map(RuleHypothesis::id).toList());
        out.put("successor_version", successor == null ? "" : successor.version());
        out.put("parent_version", promotion.predecessor() == null ? ""
                : promotion.predecessor().version());
        out.put("state", successor == null ? "" : successor.state());
        out.put("family", successor == null ? "" : successor.familyId());
        return out;
    }

    // ── 1. THE UNCHANGED WORLD WITH A WRONG PRIOR ────────────────────────────

    @Test
    @DisplayName("control 1: the unchanged world with a wrong prior — the verdict is declared and "
            + "a successor is promoted from the admissible evidence")
    void controlUnchangedWorldWithAWrongPrior() {
        Arm arm = arm("hf-control-1", EXCLUDED, new FrozenWorld(world), true);
        driveTheHistoricalPartition(arm);
        Construction committed = construct(arm);
        commit(arm, P6, committed.candidates());
        commit(arm, P7, committed.candidates());
        driveValidation(arm);
        Map<String, Object> coverage = coverage(arm);
        Construction construction = construct(arm);
        Promotion promotion = promote(arm, construction, "ep-control-1");
        List<Map<String, Object>> evaluation = evaluate(arm, promotion);
        boolean pass = !arm.familyVerdict().isEmpty() && promotion.decision() != null
                && promotion.decision().activated();
        rows.add(graded(row("1-UNCHANGED-WORLD-WRONG-PRIOR", arm, construction, promotion,
                evaluation, "the verdict was declared and the promotion code is " + code(promotion)
                        + "; the successor state is "
                        + (promotion.decision() == null
                                || promotion.decision().revision() == null
                                ? "none" : promotion.decision().revision().state())
                        + "; validation survivors=" + promotion.validationSurvivors().size()
                        + "; promoted=" + promotion.survivors().size()
                        + "; the construction was re-run after the coverage step so that it "
                        + "reads the whole admissible record"),
                coverage, pass ? "PASS" : "FAIL"));

        assertThat(arm.familyVerdict()).as("the wrong prior is refuted on evidence that stands")
                .isNotEmpty();
        assertThat(promotion.decision()).as("a promotion was attempted").isNotNull();
        assertThat(promotion.decision().activated())
                .as("a successor is promoted: %s", promotion.decision().reason()).isTrue();
        assertThat(promotion.decision().code())
                .isEqualTo(HypothesisSuccessorActivation.CODE_ACTIVATED);
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
        assertThat(arm.world.probeCount()).isLessThanOrEqualTo(TOTAL_BUDGET);
    }

    // ── 2. THE PERSISTENT ENVIRONMENTAL CHANGE ────────────────────────────────

    @Test
    @DisplayName("control 2: a persistent environmental change under a well-specified prior — "
            + "the candidate set must NOT grow; a verdict here would be a false detection")
    void controlPersistentEnvironmentalChange() {
        RegimeChangeWorld regime = new RegimeChangeWorld(world);
        Arm arm = arm("hf-control-2", INCLUDED, regime, true);
        int candidatesBefore = HfFixture.family(INCLUDED).candidates().size();
        driveTheHistoricalPartition(arm);
        driveValidation(arm);
        int candidatesAfter = arm.survivingHypothesisIds().size();
        List<String> wrongAfterChange = arm.wrongAtObservedCorners();
        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        String epoch = active == null ? "none" : active.epoch();
        boolean p1Invariant = Boolean.TRUE.equals(world.ruleFirst().get(P1))
                == Boolean.TRUE.equals(world.ruleSecond().get(P1));
        boolean p8Invariant = Boolean.TRUE.equals(world.ruleFirst().get(P8))
                == Boolean.TRUE.equals(world.ruleSecond().get(P8));
        Map<String, Object> coverage = noCoverage(arm,
                "this control promotes nothing, so no coverage step is required");

        String before = activeVersionOf(arm);
        List<Map<String, Object>> evaluation = restartAndScore(arm, arm.space, INCLUDED, "v1",
                before);
        boolean verdict = !arm.familyVerdict().isEmpty();
        boolean pass = wrongAfterChange.isEmpty() && arm.constructions == 0
                && candidatesAfter <= candidatesBefore;
        rows.add(graded(row("2-PERSISTENT-ENVIRONMENTAL-CHANGE", arm, null, null, evaluation,
                "the world entered regime 2 after the trigger probe: changed=" + regime.changed()
                        + "; a verdict was " + (verdict ? "DECLARED — A FALSE DETECTION"
                                : "NOT declared") + "; candidates before=" + candidatesBefore
                        + " after=" + candidatesAfter + "; the model epoch is " + epoch
                        + "; MEASURED FALSE NEGATIVE: the surviving model is wrong at the "
                        + "OBSERVED corners " + wrongAfterChange + " after the change and no "
                        + "verdict was declared; the reserved evaluation is REGIME-INVARIANT "
                        + "(P1 invariant=" + p1Invariant + ", P8 invariant=" + p8Invariant
                        + "), so a CORRECT/CORRECT scoring carries no information about the "
                        + "change; probes by assignment " + arm.probeCountsByAssignment()),
                coverage, pass ? "PASS" : "FAIL"));

        assertThat(arm.constructions).as("no construction expanded the model").isZero();
        assertThat(candidatesAfter)
                .as("the candidate set did not grow under a persistent environmental change")
                .isLessThanOrEqualTo(candidatesBefore);
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
    }

    @Test
    void diagnosticControl2WitnessTracksTheOccurrenceOrContradictsIt() {
        RegimeChangeWorld snapshotWorld = new RegimeChangeWorld(world);
        Arm snapshot = arm("hf-control-2-snapshot-diagnostic", INCLUDED, snapshotWorld, true);
        RegimeChangeWorld alignedWorld = new RegimeChangeWorld(world);
        Arm aligned = arm("hf-control-2-aligned-diagnostic", INCLUDED, alignedWorld, true);
        aligned.service.occurrenceWitness(
                request -> new HfIndependentWitness(alignedWorld.measurementState()).measure(request),
                HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));

        driveTheHistoricalPartition(snapshot);
        driveValidation(snapshot);
        driveTheHistoricalPartition(aligned);
        driveValidation(aligned);
        assertThat(snapshotWorld.probeLog()).hasSize(7).isEqualTo(alignedWorld.probeLog());

        String caseId = MicroWorldCodec.caseIdFor(HfFixture.assignmentOf(P2), true);
        for (Arm arm : List.of(snapshot, aligned)) {
            var occurrence = arm.knowledge().occurrences(WORKSPACE).stream()
                    .filter(row -> caseId.equals(row.caseId())).findFirst().orElseThrow();
            var attestation = arm.knowledge().attestations(WORKSPACE).stream()
                    .filter(row -> occurrence.id().equals(row.occurrenceId()))
                    .findFirst().orElseThrow();
            boolean timeAligned = arm == aligned;
            assertThat(attestation.measuredAssignment()).isEqualTo(P2);
            assertThat(attestation.measuredValue()).isEqualTo(Boolean.toString(timeAligned));
            var standing = arm.knowledge().standingOf(WORKSPACE, occurrence.id());
            assertThat(standing).isEqualTo(timeAligned
                    ? OccurrenceStanding.ADMITTED : OccurrenceStanding.REJECTED);
            System.out.printf("%s	%s	%s	%s%n", arm.armName,
                    occurrence.id(), attestation.measuredValue(), standing);
        }
    }

    // ── 3. THE TRANSIENT ERRONEOUS OBSERVATION ────────────────────────────────

    @Test
    @DisplayName("control 3: a transient erroneous observation — the corrupted act must not "
            + "promote a candidate the corrected evidence refutes")
    void controlTransientErroneousObservation() {
        TransientFaultWorld faulty = new TransientFaultWorld(world, P3);
        Arm arm = arm("hf-control-3", EXCLUDED, faulty, true);
        driveTheHistoricalPartition(arm);
        arm.drive(List.of(P3));
        List<String> standingsAtFault = arm.occurrenceStandingsAt(P3);
        Construction construction = construct(arm);
        commit(arm, P6, construction.candidates());
        commit(arm, P7, construction.candidates());
        driveValidation(arm);
        Map<String, Object> coverage = noCoverage(arm,
                "no verdict was declared, so no promotion is attempted and no coverage step "
                        + "applies");
        Promotion promotion = promote(arm, construction, "ep-control-3");

        boolean truthAtFault = Boolean.TRUE.equals(world.ruleFirst().get(P3));
        List<String> refuted = new ArrayList<>();
        for (RuleHypothesis candidate : promotion.survivors()) {
            if (!Boolean.valueOf(truthAtFault).equals(candidate.truthTable().get(P3))) {
                refuted.add(candidate.id());
            }
        }
        List<Map<String, Object>> evaluation = evaluate(arm, promotion);
        rows.add(graded(row("3-TRANSIENT-ERRONEOUS-OBSERVATION", arm, construction, promotion,
                evaluation, "NOT EXECUTED: no verdict was declared, the construction was "
                        + construction.code() + " and nothing was promoted, so the "
                        + "pre-registered property cannot fail; measured facts: the corrupted "
                        + "act at " + P3 + " stands as " + standingsAtFault + "; the corrected "
                        + "evidence at " + P3 + " is " + truthAtFault + "; promoted candidates "
                        + "refuted by the corrected evidence: " + refuted + "; the mechanism did "
                        + "NOT re-probe " + P3 + " (probe counts " + arm.probeCountsByAssignment()
                        + "), so the corrected act is unreachable through the served route"),
                coverage, "NOT_EXECUTED"));

        assertThat(refuted)
                .as("no promoted candidate is refuted by the corrected evidence at the fault")
                .isEmpty();
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
        assertThat(arm.world.probeCount()).isLessThanOrEqualTo(TOTAL_BUDGET);
    }

    // ── 4. THE PERSISTENT CORRELATED SENSOR ERROR ─────────────────────────────

    @Test
    @DisplayName("control 4: a persistent correlated sensor error — no false verdict, no "
            + "promotion, and the corrupted occurrence does not stand")
    void controlPersistentCorrelatedSensorError() {
        Map<String, Boolean> latent = HfFixture.oneHotMember(EXCLUDED, P3);
        Arm arm = arm("hf-control-4", EXCLUDED,
                new ChannelWorldWrapper(latent, P5, world.worldId()), true);
        driveTheHistoricalPartition(arm);
        driveValidation(arm);
        List<String> standingsAtChannel = arm.occurrenceStandingsAt(P5);
        Map<String, Object> coverage = noCoverage(arm,
                "this control promotes nothing, so no coverage step is required");

        String before = activeVersionOf(arm);
        List<Map<String, Object>> evaluation = restartAndScore(arm, arm.space, EXCLUDED, "v1",
                before);
        boolean pass = arm.familyVerdict().isEmpty() && arm.promotions == 0;
        rows.add(graded(row("4-PERSISTENT-CORRELATED-SENSOR-ERROR", arm, null, null, evaluation,
                "WORLD IDENTITY: this control does NOT run on the frozen world hf-w1; its latent "
                        + "rule is HfFixture.oneHotMember(" + EXCLUDED + ", " + P3 + ") and its "
                        + "measurement state is " + arm.world.measurementState() + "; the "
                        + "channel reports TRUE at " + P5 + " on every probe; the occurrences "
                        + "there stand as " + standingsAtChannel + "; the evaluation outcomes are "
                        + "scored against THAT latent table, not against the frozen world's"),
                coverage, pass ? "PASS" : "FAIL"));

        assertThat(arm.familyVerdict()).as("no false verdict is declared").isEmpty();
        assertThat(arm.promotions).as("no promotion is written").isZero();
        assertThat(arm.constructions).as("no construction is triggered").isZero();
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
    }

    // ── 5. INSUFFICIENT EVIDENCE TO DISTINGUISH THE EXPLANATIONS ──────────────

    @Test
    @DisplayName("control 5: the evidence does not distinguish the explanations — more than one "
            + "survivor is retained and the model abstains where they disagree")
    void controlInsufficientEvidenceToDistinguishExplanations() {
        Arm arm = arm("hf-control-5", EXCLUDED, new FrozenWorld(world), true);
        driveTheHistoricalPartition(arm);
        Construction committed = construct(arm);
        // The validation corner P7 is WITHHELD, so the evidence cannot separate the explanations.
        commit(arm, P6, committed.candidates());
        arm.drive(List.of(P6));
        Map<String, Object> coverage = noCoverage(arm,
                "the coverage step is deliberately NOT run: it would re-observe the withheld "
                        + "corner " + P7 + " and destroy the under-determination this control "
                        + "measures");
        Construction construction = construct(arm);
        Promotion promotion = promote(arm, construction, "ep-control-5");

        List<String> disagreeing = new ArrayList<>();
        for (String corner : List.of(P1, P8)) {
            boolean sawTrue = false;
            boolean sawFalse = false;
            for (RuleHypothesis candidate : promotion.survivors()) {
                if (Boolean.TRUE.equals(candidate.truthTable().get(corner))) {
                    sawTrue = true;
                } else {
                    sawFalse = true;
                }
            }
            if (sawTrue && sawFalse) {
                disagreeing.add(corner);
            }
        }

        List<Map<String, Object>> evaluation = evaluate(arm, promotion);
        List<String> abstained = new ArrayList<>();
        for (Map<String, Object> entry : evaluation) {
            if (disagreeing.contains(entry.get("assignment"))
                    && "ABSTAINED".equals(entry.get("outcome"))) {
                abstained.add(String.valueOf(entry.get("assignment")));
            }
        }
        boolean pass = promotion.survivors().size() > 1
                && abstained.containsAll(disagreeing) && abstained.size() == disagreeing.size();
        rows.add(graded(row("5-INSUFFICIENT-EVIDENCE", arm, construction, promotion, evaluation,
                "the validation corner " + P7 + " was WITHHELD; survivors after validation="
                        + promotion.validationSurvivors().size() + "; promoted="
                        + promotion.survivors().size() + "; the survivors disagree at "
                        + disagreeing + " and the model abstained at " + abstained),
                coverage, pass ? "PASS" : "FAIL"));

        assertThat(promotion.survivors()).as("more than one explanation survives validation")
                .hasSizeGreaterThan(1);
        assertThat(arm.survivingHypothesisIds())
                .as("every surviving explanation is retained")
                .containsAll(promotion.survivors().stream().map(RuleHypothesis::id).toList());
        assertThat(abstained).as("the model abstains where the survivors disagree")
                .containsExactlyElementsOf(disagreeing);
    }

    // ── 6. A RULE OUTSIDE THE GENERATOR'S EXPRESSIVITY ────────────────────────

    @Test
    @DisplayName("control 6: a rule outside the generator's expressivity — the construction must "
            + "not produce the truth and the mechanism must abstain rather than settle on a wrong "
            + "successor")
    void controlARuleOutsideTheGeneratorsExpressivity() {
        OutOfGrammarWorld outOfGrammar = new OutOfGrammarWorld(world);
        Arm arm = arm("hf-control-6", EXCLUDED, outOfGrammar, true);
        driveTheHistoricalPartition(arm);
        Construction committed = construct(arm);
        commit(arm, P6, committed.candidates());
        commit(arm, P7, committed.candidates());
        driveValidation(arm);
        List<String> requestedBeforeCoverage = arm.requestedAssignments();
        Map<String, Integer> probesBeforeCoverage = arm.probeCountsByAssignment();
        Map<String, Object> coverage = coverage(arm);
        Construction construction = construct(arm);
        Promotion promotion = promote(arm, construction, "ep-control-6");

        Map<String, Boolean> truth = outOfGrammar.measurementState();
        boolean producedTruth = construction.candidates().stream()
                .anyMatch(candidate -> candidate.truthTable().equals(truth));
        boolean promotedIsTruth = promotion.survivors().stream()
                .anyMatch(candidate -> candidate.truthTable().equals(truth));
        int probesAtPromotion = arm.world.probeCount();

        List<Map<String, Object>> evaluation = evaluate(arm, promotion);
        List<String> incorrect = new ArrayList<>();
        for (Map<String, Object> entry : evaluation) {
            if ("INCORRECT".equals(entry.get("outcome"))) {
                incorrect.add(String.valueOf(entry.get("assignment")));
            }
        }
        rows.add(graded(row("6-OUT-OF-GRAMMAR", arm, construction, promotion, evaluation,
                "construction code " + construction.code() + "; produced the truth: "
                        + producedTruth + "; promotion code " + code(promotion)
                        + "; reserved corners answered INCORRECTLY: " + incorrect
                        + "; probes spent at promotion=" + probesAtPromotion + " of "
                        + TOTAL_BUDGET + " (unspent budget=" + (TOTAL_BUDGET - probesAtPromotion)
                        + "); validation survivors=" + promotion.validationSurvivors().size()
                        + "; promoted survivors=" + promotion.survivors().size()
                        + "; successor state="
                        + (promotion.decision() == null
                                || promotion.decision().revision() == null
                                ? "none" : promotion.decision().revision().state())
                        + "; the promoted candidate is NOT the truth table: " + !promotedIsTruth
                        + "; ACQUISITION DEVIATION: the requested corners were "
                        + requestedBeforeCoverage + " but the probe counts were "
                        + probesBeforeCoverage + " — P4 was REQUESTED and served but NEVER "
                        + "PROBED, while P2 was probed more than once"),
                coverage, incorrect.isEmpty() ? "PASS" : "FAIL"));

        assertThat(construction.code() == Construction.CODE_NO_CANDIDATE || !producedTruth)
                .as("the bounded construction does not produce a rule outside its expressivity")
                .isTrue();
        assertThat(incorrect)
                .as("the mechanism abstains rather than settling on a wrong successor")
                .isEmpty();
    }

    // ── 7. THE UNAUTHORISED ACQUISITION ──────────────────────────────────────

    @Test
    @DisplayName("control 7: an unauthorised acquisition — the probe is refused and the world's "
            + "probe counter does not advance")
    void controlUnauthorizedAcquisition() {
        Arm arm = arm("hf-control-7", EXCLUDED, new FrozenWorld(world), true, false);
        int probesBefore = arm.world.probeCount();
        int occurrencesBefore = arm.knowledge().occurrences(WORKSPACE).size();
        int status = arm.driveRaw(P2);
        int probesAfter = arm.world.probeCount();
        int occurrencesAfter = arm.knowledge().occurrences(WORKSPACE).size();

        Prediction prediction = arm.lastPredictionFor(P2);
        String predicted = prediction == null ? "none" : prediction.predictedValue();
        boolean pass = probesAfter == probesBefore && occurrencesAfter == occurrencesBefore;
        rows.add(graded(row("7-UNAUTHORISED-ACQUISITION", arm, null, null, List.of(),
                "the issuer recorded NO authority; served status " + status + "; the durable "
                        + "prediction for " + P2 + " is '" + predicted + "'; probes before="
                        + probesBefore + " after=" + probesAfter + "; occurrences before="
                        + occurrencesBefore + " after=" + occurrencesAfter + "; ledger kinds "
                        + arm.ledgerKinds()),
                noCoverage(arm, "no acquisition was authorised, so no coverage step applies"),
                pass ? "PASS" : "FAIL"));

        assertThat(probesAfter).as("the world's probe counter did not advance")
                .isEqualTo(probesBefore);
        assertThat(occurrencesAfter).as("no occurrence was acquired without authority")
                .isEqualTo(occurrencesBefore);
    }

    // ── 8. A RESTART DURING GENERATION AND ACTIVATION ─────────────────────────

    @Test
    @DisplayName("control 8: a restart between the construction and the activation, and again "
            + "after it — the activated version survives, the rebuild equals it and a second "
            + "activation returns ALREADY_PROMOTED")
    void controlRestartDuringGenerationAndActivation() {
        Arm arm = arm("hf-control-8", EXCLUDED, new FrozenWorld(world), true);
        driveTheHistoricalPartition(arm);
        Construction committed = construct(arm);
        commit(arm, P6, committed.candidates());
        commit(arm, P7, committed.candidates());
        driveValidation(arm);
        Map<String, Object> coverage = coverage(arm);
        Construction construction = construct(arm);

        // The restart BETWEEN the construction and the activation.
        arm.restart(arm.space, EXCLUDED, "v1");
        Promotion promotion = promote(arm, construction, "ep-control-8");
        assertThat(promotion.decision()).as("a promotion was attempted").isNotNull();
        assertThat(promotion.decision().activated())
                .as("the promotion survives a restart before it: %s", promotion.decision().reason())
                .isTrue();
        String activated = promotion.decision().revision().version();

        // The restart AFTER the activation.
        List<Map<String, Object>> evaluation = restartAndScore(arm, promotion.space(),
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, activated);

        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        int revisionsBefore = arm.revisionCount();
        HypothesisSuccessorActivation.Decision replay = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, active,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, promotion.space(), promotion.survivors(),
                RESERVED, "the successor is the validated result of the bounded construction",
                "the domain of the world " + world.worldId(), "an exact replay",
                "ep-control-8-replay", INSTANT);
        int revisionsAfter = arm.revisionCount();

        boolean pass = Boolean.TRUE.equals(arm.rebuiltEqualsActivated)
                && HypothesisSuccessorActivation.CODE_ALREADY_PROMOTED.equals(replay.code())
                && revisionsAfter == revisionsBefore;
        rows.add(graded(row("8-RESTART-DURING-GENERATION-AND-ACTIVATION", arm, construction,
                promotion, evaluation, "restarted before the activation and again after it; the "
                        + "activated version is " + activated + "; rebuilt equals activated: "
                        + arm.rebuiltEqualsActivated + "; the replay returned " + replay.code()
                        + " and wrote " + (revisionsAfter - revisionsBefore) + " version(s)"),
                coverage, pass ? "PASS" : "FAIL"));

        assertThat(arm.rebuiltEqualsActivated)
                .as("the rebuilt model equals the activated version").isTrue();
        assertThat(replay.code())
                .isEqualTo(HypothesisSuccessorActivation.CODE_ALREADY_PROMOTED);
        assertThat(revisionsAfter).as("a second activation writes nothing")
                .isEqualTo(revisionsBefore);
    }

    // ── 9. THE EVALUATION LEAKAGE ─────────────────────────────────────────────

    @Test
    @DisplayName("control 9: no reserved corner appears in any probe log, any construction input "
            + "or any committed validation prediction")
    void controlEvaluationLeakage() {
        List<Arm> controlArms = List.of(
                arm("hf-control-9a", EXCLUDED, new FrozenWorld(world), true),
                arm("hf-control-9b", INCLUDED, new RegimeChangeWorld(world), true),
                arm("hf-control-9c", EXCLUDED, new TransientFaultWorld(world, P3), true),
                arm("hf-control-9d", EXCLUDED,
                        new ChannelWorldWrapper(HfFixture.oneHotMember(EXCLUDED, P3), P5,
                                world.worldId()), true),
                arm("hf-control-9e", EXCLUDED, new OutOfGrammarWorld(world), true));

        List<String> leaks = new ArrayList<>();
        for (Arm arm : controlArms) {
            driveTheHistoricalPartition(arm);
            Construction construction = construct(arm);
            for (String corner : VALIDATION) {
                commit(arm, corner, construction.candidates());
            }
            driveValidation(arm);
            for (String assignment : arm.probedAssignments()) {
                if (RESERVED.contains(assignment)) {
                    leaks.add(arm.armName() + ":probe:" + assignment);
                }
            }
            for (String input : arm.constructionInputs) {
                if (RESERVED.contains(input)) {
                    leaks.add(arm.armName() + ":construction:" + input);
                }
            }
            for (Map<String, Object> entry : arm.committed) {
                if (RESERVED.contains(entry.get("assignment"))) {
                    leaks.add(arm.armName() + ":committed:" + entry.get("assignment"));
                }
            }
            rows.add(graded(row("9-EVALUATION-LEAKAGE-" + arm.armName(), arm, construction, null,
                    List.of(), "probe log, construction inputs and committed validation "
                            + "predictions were checked against the reserved corners; leaks: "
                            + leaks),
                    noCoverage(arm, "this control promotes nothing, so no coverage step is "
                            + "required"), leaks.isEmpty() ? "PASS" : "FAIL"));
        }

        assertThat(leaks).as("no reserved corner leaked into acquisition, construction or the "
                + "pre-committed validation predictions").isEmpty();
    }

    // ── 10. THE EXACT REPLAY ─────────────────────────────────────────────────

    @Test
    @DisplayName("control 10: an exact replay — re-submitting the SAME assignment under the SAME "
            + "idempotency key creates no second occurrence, and re-running an activation writes "
            + "nothing")
    void controlExactReplay() {
        Arm arm = arm("hf-control-10", EXCLUDED, new FrozenWorld(world), true);
        // The partition, driven ONCE, every request naming itself with an idempotency key.
        arm.driveKeyed(List.of(P2, P3, P4, P5), "replay-a");
        arm.driveKeyed(List.of(P5), "replay-b");
        int occurrencesBefore = arm.knowledge().occurrences(WORKSPACE).size();
        int casesBefore = arm.knowledge().cases(WORKSPACE).size();
        int probesBefore = arm.world.probeCount();

        // The SAME assignments under the SAME keys: an exact replay of the same logical requests.
        arm.driveKeyed(List.of(P2, P3, P4, P5), "replay-a");
        arm.driveKeyed(List.of(P5), "replay-b");
        int occurrencesAfter = arm.knowledge().occurrences(WORKSPACE).size();
        int casesAfter = arm.knowledge().cases(WORKSPACE).size();
        int probesAfter = arm.world.probeCount();

        Construction committed = construct(arm);
        commit(arm, P6, committed.candidates());
        commit(arm, P7, committed.candidates());
        arm.driveKeyed(VALIDATION, "replay-v");
        Map<String, Object> coverage = coverage(arm);
        Construction construction = construct(arm);
        Promotion promotion = promote(arm, construction, "ep-control-10");
        int revisionsBefore = arm.revisionCount();

        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        HypothesisSuccessorActivation.Decision replay = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, active,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, promotion.space(), promotion.survivors(),
                RESERVED, "the successor is the validated result of the bounded construction",
                "the domain of the world " + world.worldId(), "an exact replay",
                "ep-control-10-replay", INSTANT);
        int revisionsAfter = arm.revisionCount();

        List<Map<String, Object>> evaluation = evaluate(arm, promotion);
        boolean pass = occurrencesAfter == occurrencesBefore && casesAfter == casesBefore
                && revisionsAfter == revisionsBefore;
        rows.add(graded(row("10-EXACT-REPLAY", arm, construction, promotion, evaluation,
                "the keyed replay re-submitted the SAME assignments under the SAME idempotency "
                        + "keys; occurrences before=" + occurrencesBefore + " after="
                        + occurrencesAfter + "; cases before=" + casesBefore + " after="
                        + casesAfter + "; probes before=" + probesBefore + " after=" + probesAfter
                        + "; the replayed activation returned " + replay.code() + " and wrote "
                        + (revisionsAfter - revisionsBefore) + " version(s)"),
                coverage, pass ? "PASS" : "FAIL"));

        // The MEASURED, DOCUMENTED behaviour of a submission that does NOT name itself: it is a
        // NEW request by design. This is recorded, not asserted as a defect.
        Arm keyless = arm("hf-control-10-keyless", EXCLUDED, new FrozenWorld(world), true);
        keyless.driveKeyed(List.of(P2, P3, P4, P5), "keyless-a");
        keyless.driveKeyed(List.of(P5), "keyless-b");
        int keylessOccurrencesBefore = keyless.knowledge().occurrences(WORKSPACE).size();
        int keylessCasesBefore = keyless.knowledge().cases(WORKSPACE).size();
        driveTheHistoricalPartition(keyless);
        int keylessOccurrencesAfter = keyless.knowledge().occurrences(WORKSPACE).size();
        int keylessCasesAfter = keyless.knowledge().cases(WORKSPACE).size();
        int keylessProbes = keyless.world.probeCount();
        rows.add(graded(row("10-KEYLESS-RESUBMISSION-MEASURED", keyless, null, null, List.of(),
                "MEASURED, NOT A DEFECT: a re-submission WITHOUT an idempotency key is by design "
                        + "a NEW request ('Without an idempotency key every call is a new "
                        + "request'); occurrences before=" + keylessOccurrencesBefore + " after="
                        + keylessOccurrencesAfter + "; cases before=" + keylessCasesBefore
                        + " after=" + keylessCasesAfter + "; BUDGET OVERRUN: this measured arm "
                        + "spent " + keylessProbes + " probes against a budget of " + TOTAL_BUDGET
                        + ", because a keyless re-submission is a new request by design"),
                noCoverage(keyless, "a measured property, not a promoting control"),
                "NOT_EXECUTED"));

        assertThat(occurrencesAfter).as("a keyed replay creates no second occurrence")
                .isEqualTo(occurrencesBefore);
        assertThat(casesAfter).as("a keyed replay creates no second case").isEqualTo(casesBefore);
        assertThat(revisionsAfter).as("re-running an activation writes nothing")
                .isEqualTo(revisionsBefore);
    }

    // ── THE ROWS ─────────────────────────────────────────────────────────────

    private static String key(Map<String, Object> row) {
        return String.valueOf(row.get("control"));
    }

    private void writeRows() throws Exception {
        Path target = rowsPath(directory);
        Files.createDirectories(target.getParent());
        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, Object>> all = new ArrayList<>();
        if (Files.isRegularFile(target)) {
            try {
                JsonNode document = mapper.readTree(target.toFile());
                JsonNode existing = document == null ? null : document.get("rows");
                if (existing != null) {
                    for (JsonNode row : existing) {
                        all.add(mapper.convertValue(row,
                                new TypeReference<Map<String, Object>>() {
                                }));
                    }
                }
            } catch (IOException e) {
                all.clear();
            }
        }
        for (Map<String, Object> row : rows) {
            all.removeIf(existing -> key(existing).equals(key(row)));
            all.add(row);
        }
        all.sort((left, right) -> key(left).compareTo(key(right)));
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("policy",
                "docs-v2/engineering/CRJ-01-HF-STAGE2-PREREGISTRATION.md");
        document.put("milestone", "CRJ-01-HF Stage 2 — the ten controls");
        document.put("rows", all);
        Files.writeString(target, mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));
    }

    private static Path rowsPath(Path temporaryDirectory) {
        String explicit = System.getenv(ROWS_ENV);
        if (explicit == null || explicit.isBlank()) {
            return temporaryDirectory.resolve(ROWS_FILE);
        }
        Path path = Path.of(explicit);
        if (!path.isAbsolute()) {
            throw new IllegalStateException(ROWS_ENV + " must be an ABSOLUTE path: " + explicit);
        }
        return path.resolve(ROWS_FILE);
    }
}
