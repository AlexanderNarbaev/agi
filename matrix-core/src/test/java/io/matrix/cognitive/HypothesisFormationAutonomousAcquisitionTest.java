package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — the AUTONOMOUS ACQUISITION comparison, run
 * SEPARATELY from the fixed-evidence A–D comparison.
 *
 * <p><b>What this is not.</b> It is not a re-run of the frozen fixed-evidence comparison and it does
 * not touch it: {@code HypothesisFormationStage2Test} still drives the historical partition and
 * still reports its own rows under its own labels. This file measures the question the fixed
 * evidence cannot answer — what each mechanism does when the EVIDENCE ITSELF is chosen by a rule —
 * under one budget, one acquisition rule and one evaluation.</p>
 *
 * <p><b>The acquisition rule</b> is deterministic, evidence-based and general: at each step the arm
 * requests the permitted, non-reserved, not-yet-observed assignment with the largest information
 * gain over the candidates it currently holds, ties broken by canonical order. It names no corner,
 * no fixture and no expected answer, and it may never request a reserved assignment.</p>
 *
 * <p><b>Comparable eligibility for D.</b> Arm D is not counted as a construction-only baseline: its
 * own blind enumeration is filtered by the SAME separate validation evidence, promoted through the
 * SAME activation, and scored on the SAME untouched corners after a restart. What differs between C
 * and D is the work done to reach the candidates, and that is what the rows report.</p>
 *
 * <p><b>Witness cost is reported separately</b> from the probe budget: the number of acts of
 * observing that the independent channel was asked to attest.</p>
 */
class HypothesisFormationAutonomousAcquisitionTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String EXCLUDED = "hf-fam-exc-v1";
    private static final String SUCCESSOR_FAMILY = "hf-fam-exc-v1+generated-1";
    private static final String SUCCESSOR_VERSION = "v1";
    private static final String P1 = "alpha=0,beta=0,gamma=0";
    private static final String P8 = "alpha=1,beta=1,gamma=1";
    private static final Set<String> RESERVED = Set.of(P1, P8);
    private static final int BUDGET = 8;
    private static final int LEARNING_PROBES = 6;
    private static final String INSTANT = "2026-12-06T00:00:00Z";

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
        String evidence = System.getenv("CRJ01_HF_CHAIN_A_EVIDENCE_PATH");
        if (evidence != null && !evidence.isBlank()) {
            Path target = Path.of(evidence);
            Files.createDirectories(target);
            Files.writeString(target.resolve("CRJ-01-HF-STAGE2-AUTONOMOUS-ROWS.json"),
                    new ObjectMapper().writerWithDefaultPrettyPrinter()
                            .writeValueAsString(rows));
        }
    }

    @Test
    @DisplayName("under one budget, one acquisition rule and one evaluation, the bounded "
            + "construction (C) and the blind enumeration (D) are compared with comparable "
            + "validation, promotion and post-restart scoring, and the witness cost is reported "
            + "separately")
    void theAutonomousAcquisitionComparison() {
        Arm c = arm("hf-auto-c", "hf-model." + EXCLUDED, EXCLUDED, HfFixture.family(EXCLUDED));
        Arm d = arm("hf-auto-d", "hf-model." + EXCLUDED, EXCLUDED, HfFixture.family(EXCLUDED));

        // ── the acquisition, identical in both arms ───────────────────────────
        for (Arm arm : List.of(c, d)) {
            for (int step = 0; step < LEARNING_PROBES; step++) {
                String next = nextAssignment(arm, HfFixture.family(EXCLUDED).candidates());
                if (next == null) {
                    break;
                }
                arm.drive(next);
            }
        }
        assertThat(c.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
        assertThat(d.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
        assertThat(c.probedAssignments()).isEqualTo(d.probedAssignments());
        assertThat(c.world.probeCount()).isLessThanOrEqualTo(BUDGET);

        // ── arm C: the chain ─────────────────────────────────────────────────
        // the validation partition is chosen by the SAME rule, over the prior family's candidates
        HypothesisFormationChain.Preparation preparationC = prepareWithChosenValidation(c);
        Map<String, Object> rowC = row("C-AUTONOMOUS", c, preparationC);

        // ── arm D: the blind enumeration, with the SAME validation and promotion ─
        Map<String, Object> rowD = runBaseline(d);

        rows.add(rowC);
        rows.add(rowD);
        assertThat(rows).hasSize(2);
    }

    // ── ARM C ────────────────────────────────────────────────────────────────

    private HypothesisFormationChain.Preparation prepareWithChosenValidation(Arm arm) {
        // The chain needs its validation partition BEFORE it constructs, because it commits the
        // candidates' predictions for those assignments before they are observed. The partition is
        // therefore the two permitted, unobserved assignments the rule ranks highest over the
        // PRIOR family's candidates — a deterministic, evidence-based choice that names no corner.
        List<String> validation = rankedUnobserved(arm, HfFixture.family(EXCLUDED).candidates(), 2);
        HypothesisFormationChain.Request request = new HypothesisFormationChain.Request(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, grammar(),
                learningKeys(arm), validation, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, BUDGET,
                "ep-auto-c", INSTANT);
        HypothesisFormationChain.Preparation preparation = HypothesisFormationChain.prepare(request);
        if (!preparation.prepared()) {
            return preparation;
        }
        for (String corner : validation) {
            arm.drive(corner);
        }
        HypothesisFormationChain.Validation validated =
                HypothesisFormationChain.validate(preparation.value());
        HypothesisSuccessorActivation.Decision decision = preparation.value() == null ? null
                : HypothesisFormationChain.promote(preparation.value(), validated);
        this.lastDecision = decision;
        this.lastValidation = validated;
        this.lastValidationKeys = validation;
        return preparation;
    }

    private HypothesisSuccessorActivation.Decision lastDecision;
    private HypothesisFormationChain.Validation lastValidation;
    private List<String> lastValidationKeys = List.of();

    private Map<String, Object> row(String label, Arm arm,
                                    HypothesisFormationChain.Preparation preparation) {
        Map<String, Object> row = baseRow(label, arm);
        row.put("prepared", preparation.prepared());
        row.put("code", preparation.code());
        row.put("reason", preparation.reason());
        if (preparation.prepared()) {
            row.put("candidates", preparation.value().candidateIds());
            row.put("validation_keys", lastValidationKeys);
            row.put("survivors", lastValidation.survivors().stream()
                    .map(RuleHypothesis::id).toList());
            row.put("promotion_code", lastDecision.code());
            row.put("activated", lastDecision.activated());
            if (lastDecision.activated()) {
                row.put("evaluation", restartAndScore(arm, lastDecision.revision()));
            }
        }
        return row;
    }

    // ── ARM D ────────────────────────────────────────────────────────────────

    private Map<String, Object> runBaseline(Arm arm) {
        Map<String, Object> row = baseRow("D-AUTONOMOUS", arm);
        List<Observation> evidence = admissible(arm, learningKeys(arm));
        Baseline baseline = enumerateTheWholeGrammar(evidence);
        row.put("terms_enumerated", baseline.termsEnumerated());
        row.put("forms_examined", baseline.formsExamined());
        row.put("forms_consistent", baseline.formsConsistent());
        row.put("candidates", baseline.candidateIds());
        if (baseline.candidates().isEmpty()) {
            row.put("activated", false);
            row.put("promotion_code", HypothesisSuccessorActivation.CODE_ABSTAINED);
            return row;
        }
        List<String> validation = rankedUnobserved(arm, baseline.candidates(), 2);
        // The baseline commits its predictions for the validation assignments DURABLY, before it
        // observes them — the same commitment the chain writes, so that the promotion it attempts
        // rests on separate validation evidence and not on the enumeration alone.
        io.matrix.cognitive.hypothesis.HypothesisValidationCommitment.commit(arm.store(), WORKSPACE,
                arm.modelId, baseline.candidates(), validation, "ep-auto-d", INSTANT);
        for (String corner : validation) {
            arm.drive(corner);
        }
        HypothesisSpace space = new HypothesisSpace(grammar().variables(), baseline.candidates());
        List<RuleHypothesis> survivors = space.consistentWith(admissible(arm, validation));
        row.put("validation_keys", validation);
        row.put("survivors", survivors.stream().map(RuleHypothesis::id).toList());
        if (survivors.isEmpty()) {
            row.put("activated", false);
            row.put("promotion_code", HypothesisSuccessorActivation.CODE_ABSTAINED);
            return row;
        }
        HypothesisSpace successorSpace = new HypothesisSpace(grammar().variables(), survivors);
        HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId), SUCCESSOR_FAMILY,
                SUCCESSOR_VERSION, successorSpace, survivors, RESERVED,
                "the baseline's own candidates, validated by the same separate evidence",
                "the declared domain", "the blind enumeration of the whole declared grammar",
                "ep-auto-d", INSTANT, List.of());
        row.put("promotion_code", decision.code());
        row.put("activated", decision.activated());
        if (decision.activated()) {
            row.put("evaluation", restartAndScore(arm, decision.revision()));
        }
        return row;
    }

    private List<Map<String, Object>> restartAndScore(Arm arm, WorldModelRevision successor) {
        arm.restart();
        List<Map<String, Object>> out = new ArrayList<>();
        for (String corner : List.of(P1, P8)) {
            out.add(arm.score(corner));
        }
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).version())
                .isEqualTo(successor.version());
        return out;
    }

    // ── THE ACQUISITION RULE ─────────────────────────────────────────────────

    /** The permitted, unobserved assignment with the largest information gain; null when none. */
    private String nextAssignment(Arm arm, List<RuleHypothesis> candidates) {
        List<String> ranked = rankedUnobserved(arm, candidates, 1);
        return ranked.isEmpty() ? null : ranked.get(0);
    }

    private List<String> rankedUnobserved(Arm arm, List<RuleHypothesis> candidates, int count) {
        Set<String> observed = arm.observedCorners();
        List<String> keys = new ArrayList<>(grammar().canonicalKeys());
        Map<String, Double> gain = new TreeMap<>();
        for (String key : keys) {
            if (RESERVED.contains(key) || observed.contains(key)) {
                continue;
            }
            gain.put(key, HypothesisSpace.informationGain(HfFixture.assignmentOf(key), candidates));
        }
        List<String> ranked = new ArrayList<>(gain.keySet());
        ranked.sort((left, right) -> {
            int byGain = Double.compare(gain.get(right), gain.get(left));
            return byGain != 0 ? byGain : left.compareTo(right);
        });
        return ranked.subList(0, Math.min(count, ranked.size()));
    }

    private List<String> learningKeys(Arm arm) {
        List<String> out = new ArrayList<>();
        for (String key : arm.probedAssignments()) {
            if (!out.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    private List<Observation> admissible(Arm arm, List<String> keys) {
        List<Observation> out = new ArrayList<>();
        for (String key : keys) {
            for (io.matrix.knowledge.ObservationOccurrence occurrence
                    : arm.knowledge().occurrences(WORKSPACE)) {
                if (arm.knowledge().standingOf(WORKSPACE, occurrence.id())
                        != io.matrix.knowledge.standing.OccurrenceStanding.ADMITTED) {
                    continue;
                }
                for (io.matrix.knowledge.Case recorded : arm.knowledge().cases(WORKSPACE)) {
                    if (!recorded.id().equals(occurrence.caseId())) {
                        continue;
                    }
                    WorldInput input = MicroWorldCodec.parseAssignment(recorded.conditions(),
                            new LinkedHashSet<>(world.variables()));
                    if (!input.key().equals(key)) {
                        continue;
                    }
                    boolean lamp = recorded.outcome() != null
                            && recorded.outcome().contains(MicroWorldCodec.LAMP_ON);
                    out.add(new Observation("obs-" + occurrence.id(), input, lamp, false,
                            occurrence.observedAt(), ObservationDisposition.ACCEPTED));
                }
            }
        }
        return out;
    }

    private Map<String, Object> baseRow(String label, Arm arm) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("arm", label);
        row.put("probes_spent", arm.world.probeCount());
        row.put("probed_assignments", arm.probedAssignments());
        row.put("witness_attestations", arm.knowledge().occurrences(WORKSPACE).size());
        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        return row;
    }

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    // ── THE BLIND ENUMERATIVE BASELINE ───────────────────────────────────────

    private record Baseline(int termsEnumerated, int formsExamined, int formsConsistent,
                            List<RuleHypothesis> candidates) {

        List<String> candidateIds() {
            return candidates.stream().map(RuleHypothesis::id).toList();
        }
    }

    private static Baseline enumerateTheWholeGrammar(List<Observation> evidence) {
        DeclaredGrammar grammar = grammar();
        List<String> keys = grammar.canonicalKeys();
        List<String> literals = grammar.literals();
        int[] literalMasks = new int[literals.size()];
        for (int index = 0; index < literals.size(); index++) {
            literalMasks[index] = maskOfLiteral(literals.get(index), keys);
        }
        List<Integer> termMasks = new ArrayList<>();
        int terms = 0;
        for (int size = 1; size <= grammar.maxLiterals(); size++) {
            for (List<Integer> combination : combinations(literals.size(), size)) {
                terms++;
                int mask = 0xFFFFFFFF;
                for (int literalIndex : combination) {
                    mask &= literalMasks[literalIndex];
                }
                termMasks.add(mask);
            }
        }
        int trueMask = 0;
        int falseMask = 0;
        for (Observation observation : evidence) {
            int index = keys.indexOf(observation.assignmentKey());
            if (index < 0) {
                continue;
            }
            if (observation.lamp()) {
                trueMask |= 1 << index;
            } else {
                falseMask |= 1 << index;
            }
        }
        Map<String, RuleHypothesis> bySignature = new LinkedHashMap<>();
        int forms = 0;
        int consistent = 0;
        for (int size = 1; size <= grammar.maxTerms(); size++) {
            for (List<Integer> combination : combinations(termMasks.size(), size)) {
                forms++;
                int mask = 0;
                for (int termIndex : combination) {
                    mask |= termMasks.get(termIndex);
                }
                if ((trueMask & ~mask) != 0) {
                    continue;
                }
                if ((mask & falseMask) != 0) {
                    continue;
                }
                consistent++;
                StringBuilder signature = new StringBuilder(keys.size());
                for (int index = 0; index < keys.size(); index++) {
                    signature.append(((mask >> index) & 1) == 1 ? '1' : '0');
                }
                String id = grammar.candidateId(signature.toString());
                bySignature.putIfAbsent(signature.toString(), grammar.candidateFromId(id));
            }
        }
        return new Baseline(terms, forms, consistent, List.copyOf(bySignature.values()));
    }

    private static int maskOfLiteral(String literal, List<String> keys) {
        int separator = literal.indexOf('=');
        String name = literal.substring(0, separator);
        boolean value = "1".equals(literal.substring(separator + 1));
        int mask = 0;
        for (int index = 0; index < keys.size(); index++) {
            for (String part : keys.get(index).split(",")) {
                int equals = part.indexOf('=');
                if (equals > 0 && part.substring(0, equals).trim().equals(name)
                        && ("1".equals(part.substring(equals + 1).trim()) == value)) {
                    mask |= 1 << index;
                }
            }
        }
        return mask;
    }

    private static List<List<Integer>> combinations(int count, int size) {
        List<List<Integer>> out = new ArrayList<>();
        if (size <= 0 || size > count) {
            return out;
        }
        int[] indices = new int[size];
        for (int index = 0; index < size; index++) {
            indices[index] = index;
        }
        while (true) {
            List<Integer> combination = new ArrayList<>(size);
            for (int index : indices) {
                combination.add(index);
            }
            out.add(combination);
            int position = size - 1;
            while (position >= 0 && indices[position] == count - size + position) {
                position--;
            }
            if (position < 0) {
                return out;
            }
            indices[position]++;
            for (int next = position + 1; next < size; next++) {
                indices[next] = indices[next - 1] + 1;
            }
        }
    }

    // ── THE ARM ──────────────────────────────────────────────────────────────

    private Arm arm(String armName, String modelId, String familyId, HypothesisSpace space) {
        Arm arm = new Arm(directory.resolve(armName + ".sqlite"), world, modelId, familyId, space);
        arms.add(arm);
        return arm;
    }

    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final String modelId;
        private final String familyId;
        private final HypothesisSpace space;
        private final HfFixture.World2 world;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database, HfFixture.World spec, String modelId, String familyId,
            HypothesisSpace space) {
            this.database = database;
            this.spec = spec;
            this.modelId = modelId;
            this.familyId = familyId;
            this.space = space;
            this.world = new HfFixture.World2(spec);
            build(space, familyId, "v1");
        }

        private void build(HypothesisSpace policySpace, String policyFamily,
                           String policyVersion) {
            String assumptions = "the family " + policyFamily + " is the learner's PRIOR";
            String scope = "the domain of the world " + spec.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, policyFamily,
                    policyVersion, policySpace, assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, policyFamily,
                    policyVersion, policySpace, assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(spec.ruleFirst()),
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        /** Restarts the stack over the SAME durable database with the policy the record names. */
        void restart() {
            WorldModelRevision active = store().activeWorldModelRevision(WORKSPACE, modelId);
            close();
            // The space is rebuilt from the DURABLE identifiers and the declared grammar — the
            // same reconstruction a cold process performs; no candidate object is carried over.
            build(new HypothesisSpace(grammar().variables(),
                    active.survivingHypothesisIds().stream()
                            .map(grammar()::candidateFromId).toList()),
                    active.familyId(), active.familyVersion());
        }

        void drive(String assignment) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            if (response.getStatus() != 200) {
                throw new IllegalStateException("the served route refused " + assignment + ": "
                        + response.getEntity());
            }
        }

        Map<String, Object> score(String assignmentKey) {
            int probesBefore = world.probeCount();
            resource.observe(new CognitiveResource.ObserveRequest(assignmentKey));
            Prediction last = null;
            for (Prediction prediction : store().predictions(WORKSPACE)) {
                if (("lamp@" + assignmentKey).equals(prediction.subject())) {
                    last = prediction;
                }
            }
            String value = last == null ? null : last.predictedValue();
            boolean truth = Boolean.TRUE.equals(spec.ruleFirst().get(assignmentKey));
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
            entry.put("outcome", outcome);
            entry.put("probes_spent_by_the_request", world.probeCount() - probesBefore);
            return entry;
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
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters, null, null,
                    250L, null).authorisedBy(taskId, PROBE);
        }
    }
}
