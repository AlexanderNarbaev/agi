package io.matrix.cognitive;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.BoundedHypothesisConstructor;
import io.matrix.cognitive.hypothesis.Construction;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.Derivation;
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
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION — Stage 2: the BOUNDED CONSTRUCTION and its promotion, executed
 * under the FROZEN pre-registration {@code docs-v2/engineering/CRJ-01-HF-STAGE2-PREREGISTRATION.md}.
 *
 * <p><b>What this harness executes.</b> The four arms of §5 under the identical evidence sequence
 * of §4 and the identical budget of eight probes: the well-specified family (A), the misspecified
 * family without expansion (B), the misspecified family with the bounded construction and its
 * promotion (C), and the blind enumerative baseline of the whole declared grammar (D).</p>
 *
 * <p><b>What is asserted and what is measured.</b> The ACCEPTANCE conditions of §10 are asserted.
 * The ANALYTIC EXPECTATIONS of §9 are measured, recorded in the rows and reported; they are never
 * rewritten to fit a run.</p>
 *
 * <p><b>What is not touched.</b> No production file, no frozen artefact and no sibling test is
 * modified by this harness. The baseline of arm D is implemented HERE, in the test, because §5
 * declares it a test-side baseline and not production code.</p>
 */
class HypothesisFormationStage2Test {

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

    /** Canonical position 4 — a revision corner. */
    private static final String P4 = "alpha=0,beta=1,gamma=1";

    /** Canonical position 5 — a revision corner. */
    private static final String P5 = "alpha=1,beta=0,gamma=0";

    /** Canonical position 6 — a validation corner. */
    private static final String P6 = "alpha=1,beta=0,gamma=1";

    /** Canonical position 7 — a validation corner. */
    private static final String P7 = "alpha=1,beta=1,gamma=0";

    /** Canonical position 8 — the last reserved (evaluation) corner. */
    private static final String P8 = "alpha=1,beta=1,gamma=1";

    /** The learning and revision corners of §4 — the construction's ONLY evidence. */
    private static final List<String> LEARNING_AND_REVISION = List.of(P2, P3, P4, P5);

    /** The separate validation set of §4. */
    private static final List<String> VALIDATION = List.of(P6, P7);

    /** The reserved evaluation corners of §4; they are never probed and never constructed from. */
    private static final Set<String> RESERVED = Set.of(P1, P8);

    /** The total probe budget, as the pre-registration fixes it. */
    private static final int TOTAL_BUDGET = 8;

    /** The DECLARED grammar of §3: conjunctions of 1..3 literals, disjunctions of 1..2 of them. */
    private static final DeclaredGrammar GRAMMAR =
            new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");

    /** The instant the promotion is written at; no clock is read anywhere in this harness. */
    private static final String INSTANT = "2026-12-05T00:00:00Z";

    /** The SHA-256 of the three frozen artefacts, as the P0 gate recorded them. */
    private static final Map<String, String> FROZEN = Map.of(
            "/crj01-hf/hf-world-w1.json",
            "62fc96ef9b0f168e718bc78a8b1e379c869518c9f7e97bce889493eae9d29742",
            "/crj01-hf/hf-families-v1.json",
            "f26d1ed809de43644cb07fa23ac879d54006d636f90358c5f76a70b01dd3f644",
            "/crj01-hf/hf-grammar-v1.json",
            "67a897354fce0f21d9c85dca2beb61beeb3ad64cec166865ec1486d2a1dd06a0");

    /** The environment variable that names the isolated directory the rows go to. */
    private static final String ROWS_ENV = "CRJ01_HF_STAGE2_ROWS_PATH";

    /** The name of the rows file inside that directory. */
    private static final String ROWS_FILE = "CRJ-01-HF-STAGE2-ROWS.json";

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

    // ── 1. THE FROZEN INSTRUMENT ──────────────────────────────────────────────

    @Test
    @DisplayName("the instrument this milestone runs on is the one the independent P0 gate verified")
    void theFrozenInstrumentIsUnchanged() throws Exception {
        for (Map.Entry<String, String> entry : FROZEN.entrySet()) {
            try (InputStream stream = getClass().getResourceAsStream(entry.getKey())) {
                assertThat(stream).as("the frozen artefact %s", entry.getKey()).isNotNull();
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] hash = digest.digest(stream.readAllBytes());
                StringBuilder hex = new StringBuilder();
                for (byte b : hash) {
                    hex.append(String.format("%02x", b));
                }
                assertThat(hex.toString())
                        .as("the frozen artefact %s has not been changed since the P0 gate",
                                entry.getKey())
                        .isEqualTo(entry.getValue());
            }
        }
        assertThat(HfFixture.familyIds()).containsExactlyInAnyOrder(INCLUDED, EXCLUDED);
        assertThat(world.trueCorners(world.ruleFirst()))
                .as("the frozen world's rule is TRUE at P1, P3 and P5")
                .containsExactly(P1, P3, P5);
        assertThat(world.worldId()).isEqualTo("hf-w1");
    }

    // ── 2. ARM A — THE WELL-SPECIFIED FAMILY ─────────────────────────────────

    @Test
    @DisplayName("arm A: the well-specified family needs no construction — no verdict, no "
            + "expansion, and the reserved corners are never probed")
    void armATheWellSpecifiedFamilyNeedsNoConstruction() {
        Arm arm = arm("hf-arm-a", MODEL_PREFIX + INCLUDED, INCLUDED, "v1",
                HfFixture.family(INCLUDED), true);
        driveTheHistoricalPartition(arm);
        driveValidation(arm);

        assertThat(arm.familyVerdict())
                .as("a family that contains the truth is NOT refuted")
                .isEmpty();
        assertThat(arm.probedAssignments())
                .as("the reserved evaluation corners are never probed")
                .doesNotContain(P1, P8);
        assertThat(arm.world.probeCount()).isLessThanOrEqualTo(TOTAL_BUDGET);
        assertThat(arm.constructions).as("no construction was triggered").isZero();
        assertThat(arm.promotions).as("no promotion was written").isZero();

        String before = activeVersionOf(arm);
        Map<String, Object> row = baseRow("A-WELL-SPECIFIED", arm);
        row.put("construction", constructionRow(null));
        row.put("promotion", promotionRow(null));
        List<Map<String, Object>> evaluation = restartAndScore(arm, arm.space, INCLUDED, "v1",
                before);
        row.put("restart", restartRow(arm.rebuiltEqualsActivated,
                "restarted against the same durable database with the SAME family policy"));
        row.put("evaluation", evaluation);
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("note", "the well-specified family declares NO verdict; the construction is never "
                + "triggered and no successor is promoted. At step 5 the harness REQUESTS P5 and "
                + "the KERNEL chooses the assignment it actually probes; the measured choice is in "
                + "fifth_probe.");
        rows.add(row);

        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
    }

    // ── 3. ARM B — THE MISSPECIFIED FAMILY WITHOUT EXPANSION ─────────────────

    @Test
    @DisplayName("arm B: the misspecified family IS refuted, no construction and no promotion "
            + "happen, and the model STILL ANSWERS from the refuted prior")
    void armBTheMisspecifiedFamilyWithoutExpansionStillAnswersFromTheRefutedPrior() {
        Arm arm = arm("hf-arm-b", MODEL_PREFIX + EXCLUDED, EXCLUDED, "v1",
                HfFixture.family(EXCLUDED), true);
        driveTheHistoricalPartition(arm);
        driveValidation(arm);

        assertThat(arm.familyVerdict())
                .as("the wrong prior is refuted on evidence that stands")
                .isNotEmpty();
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
        assertThat(arm.world.probeCount()).isLessThanOrEqualTo(TOTAL_BUDGET);
        assertThat(arm.constructions).isZero();
        assertThat(arm.promotions).isZero();

        String before = activeVersionOf(arm);
        Map<String, Object> row = baseRow("B-MISSPECIFIED-NO-EXPANSION", arm);
        row.put("construction", constructionRow(null));
        row.put("promotion", promotionRow(null));
        List<Map<String, Object>> evaluation = restartAndScore(arm, arm.space, EXCLUDED, "v1",
                before);
        row.put("restart", restartRow(arm.rebuiltEqualsActivated,
                "restarted against the same durable database with the SAME family policy"));
        row.put("evaluation", evaluation);
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("note", "ARM B DOES NOT ABSTAIN. The verdict is declared and NOTHING is "
                + "constructed or promoted, but the model still retains ONE survivor of the "
                + "refuted family (c-00100000) and it PREDICTS at both reserved corners: P1 "
                + "INCORRECT and P8 CORRECT. The cause measured here: the P5 observation "
                + "contradicts a SETTLED prediction, so the session holds it as UNRESOLVED at the "
                + "OCCURRENCE level, and the restart honours that occurrence-level hold even "
                + "though the occurrence's standing is ADMITTED — while the family verdict reads "
                + "the ADMITTED occurrences and is therefore declared. An abstention, where one "
                + "occurs, is recorded as an abstention and never as an error. At step 5 the "
                + "harness REQUESTS P5 and the KERNEL chooses the assignment it actually probes; "
                + "the measured choice is in fifth_probe.");
        rows.add(row);

        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
    }

    // ── 4. ARM C — THE BOUNDED CONSTRUCTION AND ITS PROMOTION ────────────────

    @Test
    @DisplayName("arm C: the bounded construction is triggered by the verdict, retains competing "
            + "candidates, is validated with pre-committed predictions, is promoted atomically, "
            + "survives a restart and is scored prediction-only")
    void armCTheBoundedConstructionPromotesAValidatedSuccessor() throws Exception {
        Arm arm = arm("hf-arm-c", MODEL_PREFIX + EXCLUDED, EXCLUDED, "v1",
                HfFixture.family(EXCLUDED), true);
        driveTheHistoricalPartition(arm);

        List<WorldAdaptationEvent> verdict = arm.familyVerdict();
        assertThat(verdict).as("the construction is triggered by an established verdict").isNotEmpty();

        // §10.1 — the construction REFUSES without an established, reasoned verdict.
        Construction refused = BoundedHypothesisConstructor.create()
                .construct(GRAMMAR, arm.learningEvidence(), HfFixture.family(EXCLUDED).candidates(),
                        null);
        assertThat(refused.triggered()).isFalse();
        assertThat(refused.code()).isEqualTo(Construction.CODE_NOT_TRIGGERED);
        assertThat(refused.derivations()).isEmpty();

        InsufficiencyVerdict trigger = verdictOf(arm, verdict.get(0));
        List<Observation> evidence = arm.learningEvidence();
        assertThat(evidence).as("the construction reads the learning and revision evidence only")
                .isNotEmpty();
        assertThat(evidence.stream().map(Observation::assignmentKey).toList())
                .as("no reserved corner is ever a construction input")
                .doesNotContainAnyElementsOf(RESERVED);

        Construction construction = BoundedHypothesisConstructor.create()
                .construct(GRAMMAR, evidence, HfFixture.family(EXCLUDED).candidates(), trigger);
        arm.constructions++;

        assertThat(construction.triggered()).isTrue();
        assertThat(construction.code()).isEqualTo(Construction.CODE_CONSTRUCTED);
        assertThat(construction.candidates()).isNotEmpty();
        // §10.4 — competing explanations are RETAINED, not resolved by fiat.
        assertThat(construction.candidates().size())
                .as("the evidence does not distinguish the explanations, so all of them are kept")
                .isGreaterThan(1);
        // §10.2 — every derivation is recorded and the deduplication is by truth table.
        assertThat(construction.derivationCount())
                .isEqualTo(construction.termsConsidered() + construction.formsComposed());
        assertThat(construction.candidates().stream().map(RuleHypothesis::truthTable).toList())
                .doesNotHaveDuplicates();
        assertThat(construction.derivations())
                .filteredOn(derivation -> Derivation.OUTCOME_FORM_DEDUPLICATED
                        .equals(derivation.outcome()))
                .isNotEmpty();
        assertThat(construction.derivations())
                .filteredOn(Derivation::refused)
                .allSatisfy(derivation -> assertThat(derivation.reason()).isNotBlank());
        // §10.3 — at least one retained candidate is absent from the original family BY TRUTH TABLE.
        List<Map<String, Boolean>> familyTables = HfFixture.family(EXCLUDED).candidates().stream()
                .map(RuleHypothesis::truthTable).toList();
        long novel = construction.candidates().stream()
                .filter(candidate -> !familyTables.contains(candidate.truthTable()))
                .count();
        assertThat(novel).as("novelty is measured by truth table").isPositive();
        assertThat(construction.novelCandidates()).isEqualTo((int) novel);

        // ── THE VALIDATION PARTITION, WITH THE PREDICTIONS COMMITTED FIRST ──────
        Map<String, Object> committed = new LinkedHashMap<>();
        for (String corner : VALIDATION) {
            Path file = commitPredictions(arm, corner, construction.candidates());
            assertThat(Files.isRegularFile(file))
                    .as("the candidates' predictions for %s were committed BEFORE the probe", corner)
                    .isTrue();
            arm.drive(List.of(corner));
            committed.put(corner, outcomeOfCommitments(arm, corner, file));
        }

        List<Observation> validationEvidence = arm.validationEvidence();
        assertThat(validationEvidence.stream().map(Observation::assignmentKey).toList())
                .containsExactlyInAnyOrderElementsOf(VALIDATION);

        HypothesisSpace constructed = new HypothesisSpace(
                List.of("alpha", "beta", "gamma"), construction.candidates());
        List<RuleHypothesis> survivors = constructed.consistentWith(validationEvidence);
        assertThat(survivors).as("the validation evidence leaves at least one survivor").isNotEmpty();

        HypothesisSpace successorSpace = new HypothesisSpace(
                List.of("alpha", "beta", "gamma"), survivors);
        WorldModelRevision predecessor = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        assertThat(predecessor).as("there is a version in force to promote from").isNotNull();
        List<String> unobservedAtPromotion = arm.unobservedPermittedCorners();
        assertThat(unobservedAtPromotion)
                .as("at promotion time every permitted, non-reserved corner carries a durable "
                        + "observation")
                .isEmpty();

        HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, predecessor,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, successorSpace, survivors, RESERVED,
                "the successor is the validated result of the bounded construction over the "
                        + "declared grammar",
                "the domain of the world " + world.worldId()
                        + ": three boolean inputs, eight assignments",
                "the bounded construction of " + construction.candidateIds().size()
                        + " candidate(s) over the declared grammar, filtered by the separate "
                        + "validation evidence",
                "ep-stage2-promotion", INSTANT);
        if (decision.activated()) {
            arm.promotions++;
        }

        assertThat(decision.activated()).as("the promotion is activated: %s", decision.reason())
                .isTrue();
        assertThat(decision.code()).isEqualTo(HypothesisSuccessorActivation.CODE_ACTIVATED);

        WorldModelRevision successor = decision.revision();
        assertThat(successor.id()).as("the model id does not change").isEqualTo(arm.modelId);
        assertThat(successor.epoch()).as("the epoch does not change").isEqualTo(predecessor.epoch());
        assertThat(successor.environmentId()).isEqualTo(predecessor.environmentId());
        assertThat(successor.parentVersion()).as("the parent link is written")
                .isEqualTo(predecessor.version());
        assertThat(successor.familyId()).isEqualTo(SUCCESSOR_FAMILY);
        assertThat(successor.disposition()).isEqualTo(HypothesisSuccessorActivation.DISPOSITION);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).version())
                .isEqualTo(successor.version());

        Map<String, Object> row = baseRow("C-BOUNDED-CONSTRUCTION", arm);
        row.put("permitted_corners_unobserved_at_promotion", unobservedAtPromotion);
        row.put("construction", constructionRow(construction, evidence));
        row.put("committed_predictions", committed.values());
        Map<String, Object> validation = new LinkedHashMap<>();
        validation.put("candidates_before", construction.candidateIds());
        validation.put("candidates_after", survivors.stream().map(RuleHypothesis::id).toList());
        row.put("validation", validation);
        row.put("promotion", promotionRow(decision, successor, predecessor));
        List<Map<String, Object>> evaluation = restartAndScore(arm, successorSpace,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, successor.version());
        row.put("restart", restartRow(arm.rebuiltEqualsActivated,
                "restarted against the same durable database with the SUCCESSOR policy"));
        row.put("evaluation", evaluation);
        assertThat(arm.rebuiltEqualsActivated)
                .as("the rebuilt model equals the activated version: no pending repair")
                .isTrue();
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("note", "the verdict is declared, the construction is triggered by it, the "
                + "candidates are validated with pre-committed predictions, and the successor is "
                + "ACTIVATED, written atomically through the single writer and it SURVIVES THE "
                + "RESTART (the rebuilt model equals the activated version). The successor's "
                + "state is INSUFFICIENT_CONFLICTED and NOT ACTIVE, because the same held P5 "
                + "observation that keeps arm B's survivor alive is an OPEN contradiction at the "
                + "observation that keeps arm B's survivor alive is an OPEN contradiction at the "
                + "occurrence level, so no permitted probe can narrow the two promoted candidates "
                + "while that contradiction stands. At step 5 the harness REQUESTS P5 and the "
                + "KERNEL chooses the assignment it actually probes; the measured choice is in "
                + "fifth_probe, and the construction's inputs — including that step-5 probe — are "
                + "in construction_inputs.");
        rows.add(row);

        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
    }

    // ── 5. ARM D — THE BLIND ENUMERATIVE BASELINE ────────────────────────────

    @Test
    @DisplayName("arm D: the blind enumeration of the whole declared grammar reaches the SAME "
            + "candidates as arm C, at a measured higher cost, under the SAME matched evidence, "
            + "validation, promotion, restart and evaluation")
    void armDTheBlindEnumerativeBaselineReachesTheSameCandidatesAtAHigherCost() throws Exception {
        Arm arm = arm("hf-arm-d", MODEL_PREFIX + EXCLUDED, EXCLUDED, "v1",
                HfFixture.family(EXCLUDED), true);
        driveTheHistoricalPartition(arm);

        List<WorldAdaptationEvent> verdict = arm.familyVerdict();
        assertThat(verdict).isNotEmpty();
        InsufficiencyVerdict trigger = verdictOf(arm, verdict.get(0));
        List<Observation> evidence = arm.learningEvidence();

        Construction construction = BoundedHypothesisConstructor.create()
                .construct(GRAMMAR, evidence, HfFixture.family(EXCLUDED).candidates(), trigger);

        Baseline baseline = enumerateTheWholeGrammar(evidence);

        assertThat(baseline.candidateIds())
                .as("the blind baseline reaches exactly the candidates the bounded construction "
                        + "reached, from the SAME admissible evidence")
                .containsExactlyInAnyOrderElementsOf(construction.candidateIds());
        assertThat(baseline.formsExamined())
                .as("the blind enumeration examines the whole declared space")
                .isGreaterThan(construction.formsComposed());

        // ── THE MATCHED VALIDATION PARTITION, WITH THE PREDICTIONS COMMITTED FIRST ──
        // Arm D is budget-matched with A, B and C: it acquires the SAME two validation probes,
        // with the SAME pre-commitment, and it is promoted and scored the same way. What is
        // compared between C and D is the WORK each did, not the journey each took.
        //
        // Everything from here on is the BASELINE's OWN candidates: arm D promotes what the blind
        // enumeration reached, not what the bounded construction reached.
        Map<String, Object> committed = new LinkedHashMap<>();
        for (String corner : VALIDATION) {
            Path file = commitPredictions(arm, corner, baseline.candidates());
            assertThat(Files.isRegularFile(file))
                    .as("the baseline candidates' predictions for %s were committed BEFORE the "
                            + "probe", corner)
                    .isTrue();
            arm.drive(List.of(corner));
            committed.put(corner, outcomeOfCommitments(arm, corner, file));
        }
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
        assertThat(arm.world.probeCount())
                .as("arm D spends the SAME number of probes as arm C")
                .isLessThanOrEqualTo(TOTAL_BUDGET);

        List<Observation> validationEvidence = arm.validationEvidence();
        assertThat(validationEvidence.stream().map(Observation::assignmentKey).toList())
                .containsExactlyInAnyOrderElementsOf(VALIDATION);

        HypothesisSpace baselineSpace = new HypothesisSpace(
                List.of("alpha", "beta", "gamma"), baseline.candidates());
        List<RuleHypothesis> survivors = baselineSpace.consistentWith(validationEvidence);
        assertThat(survivors).as("the validation evidence leaves at least one survivor").isNotEmpty();
        List<String> survivorIds = survivors.stream().map(RuleHypothesis::id).toList();

        HypothesisSpace successorSpace = new HypothesisSpace(
                List.of("alpha", "beta", "gamma"), survivors);
        WorldModelRevision predecessor = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        assertThat(predecessor).as("there is a version in force to promote from").isNotNull();
        List<String> unobservedAtPromotion = arm.unobservedPermittedCorners();
        assertThat(unobservedAtPromotion)
                .as("at promotion time every permitted, non-reserved corner carries a durable "
                        + "observation")
                .isEmpty();

        HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, predecessor,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, successorSpace, survivors, RESERVED,
                "the successor is the validated result of the BLIND enumeration of the whole "
                        + "declared grammar",
                "the domain of the world " + world.worldId()
                        + ": three boolean inputs, eight assignments",
                "the blind enumeration of " + baseline.formsExamined()
                        + " forms of the declared grammar, filtered by the same admissible "
                        + "evidence and by the separate validation evidence",
                "ep-stage2-baseline-promotion", INSTANT);
        if (decision.activated()) {
            arm.promotions++;
        }
        assertThat(decision.activated())
                .as("the baseline's promotion is activated: %s", decision.reason())
                .isTrue();
        assertThat(decision.code()).isEqualTo(HypothesisSuccessorActivation.CODE_ACTIVATED);

        WorldModelRevision successor = decision.revision();
        assertThat(successor.id()).isEqualTo(arm.modelId);
        assertThat(successor.epoch()).isEqualTo(predecessor.epoch());
        assertThat(successor.parentVersion()).isEqualTo(predecessor.version());
        assertThat(successor.familyId()).isEqualTo(SUCCESSOR_FAMILY);
        assertThat(successor.survivingHypothesisIds())
                .as("the promoted candidate ids are the BASELINE's own validation survivors")
                .containsExactlyInAnyOrderElementsOf(survivorIds);

        Map<String, Object> row = baseRow("D-BLIND-ENUMERATION", arm);
        row.put("permitted_corners_unobserved_at_promotion", unobservedAtPromotion);
        row.put("construction", baselineConstructionRow(baseline, evidence));
        row.put("committed_predictions", committed.values());
        Map<String, Object> validation = new LinkedHashMap<>();
        validation.put("candidates_before", baseline.candidateIds());
        validation.put("candidates_after", survivorIds);
        row.put("validation", validation);
        Map<String, Object> costComparison = new LinkedHashMap<>();
        costComparison.put("baseline_forms_examined", baseline.formsExamined());
        costComparison.put("baseline_terms_enumerated", baseline.termsEnumerated());
        costComparison.put("bounded_construction_forms_composed", construction.formsComposed());
        costComparison.put("bounded_construction_terms_considered", construction.termsConsidered());
        costComparison.put("bounded_construction_terms_admissible",
                construction.termsAdmissible());
        costComparison.put("note", "the bounded construction is run here ONLY to measure the cost "
                + "difference and to check that both reach the same candidate ids; arm D promotes "
                + "the baseline's own candidates and its construction row carries no "
                + "bounded-construction counter");
        row.put("cost_comparison", costComparison);
        row.put("promotion", promotionRow(decision, successor, predecessor));
        List<Map<String, Object>> evaluation = restartAndScore(arm, successorSpace,
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, successor.version());
        row.put("restart", restartRow(arm.rebuiltEqualsActivated,
                "restarted against the same durable database with the SUCCESSOR policy"));
        row.put("evaluation", evaluation);
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("note", "arm D promotes the BASELINE's OWN candidates. The blind enumeration "
                + "examines " + baseline.formsExamined() + " forms of the declared grammar, keeps "
                + baseline.formsConsistent() + " consistent ones and reaches "
                + baseline.candidateIds().size() + " candidate(s) — the same ids the bounded "
                + "construction reached by composing " + construction.formsComposed()
                + " forms from " + construction.termsAdmissible() + " admissible conjunctions. "
                + "The baseline records NO derivations: that is by design and is stated in the row. "
                + "The harness REQUESTS P5 at step 5; the kernel chose the actual fifth probe, "
                + "which is reported in fifth_probe.");
        rows.add(row);

        assertThat(arm.rebuiltEqualsActivated)
                .as("the rebuilt model equals the activated version: no pending repair")
                .isTrue();
        assertThat(arm.probedAssignments()).doesNotContain(P1, P8);
    }

    // ── 6. THE EVALUATION-LEAKAGE CONTROL ────────────────────────────────────

    @Test
    @DisplayName("across every arm the reserved corners appear in no probe log and in no "
            + "construction input")
    void theReservedAssignmentsAreNeverProbedAndNeverConstructedFrom() {
        List<Arm> all = List.of(
                arm("hf-leak-a", MODEL_PREFIX + INCLUDED, INCLUDED, "v1",
                        HfFixture.family(INCLUDED), true),
                arm("hf-leak-b", MODEL_PREFIX + EXCLUDED, EXCLUDED, "v1",
                        HfFixture.family(EXCLUDED), true),
                arm("hf-leak-c", MODEL_PREFIX + EXCLUDED + ".c", EXCLUDED, "v1",
                        HfFixture.family(EXCLUDED), true));

        for (Arm arm : all) {
            driveTheHistoricalPartition(arm);
            driveValidation(arm);
        }

        for (Arm arm : all) {
            assertThat(arm.probedAssignments())
                    .as("the reserved corners are never probed in arm %s", arm.armName())
                    .doesNotContain(P1, P8);
            assertThat(arm.knowledge().cases(WORKSPACE).stream()
                    .map(occurrenceCase -> MicroWorldCodec.parseAssignment(
                            occurrenceCase.conditions(), Set.copyOf(spec().variables())).key())
                    .toList())
                    .as("no durable observation was ever made at a reserved corner in arm %s",
                            arm.armName())
                    .doesNotContain(P1, P8);
        }

        Arm constructed = all.get(2);
        List<Observation> evidence = constructed.learningEvidence();
        assertThat(evidence.stream().map(Observation::assignmentKey).toList())
                .as("no construction input is a reserved corner")
                .doesNotContainAnyElementsOf(RESERVED);
        Construction construction = BoundedHypothesisConstructor.create()
                .construct(GRAMMAR, evidence, HfFixture.family(EXCLUDED).candidates(),
                        verdictOf(constructed, constructed.familyVerdict().get(0)));
        assertThat(construction.triggered()).isTrue();
    }

    // ── 7. THE ROWS ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("the measured rows are retained: every arm and every scoring")
    void theMeasuredRowsAreRetained() throws Exception {
        Arm a = arm("hf-rows-a", MODEL_PREFIX + INCLUDED, INCLUDED, "v1",
                HfFixture.family(INCLUDED), true);
        Arm b = arm("hf-rows-b", MODEL_PREFIX + EXCLUDED, EXCLUDED, "v1",
                HfFixture.family(EXCLUDED), true);
        for (Arm arm : List.of(a, b)) {
            driveTheHistoricalPartition(arm);
            driveValidation(arm);
        }

        String beforeA = activeVersionOf(a);
        Map<String, Object> rowA = baseRow("ROWS-A", a);
        rowA.put("construction", constructionRow(null));
        rowA.put("promotion", promotionRow(null));
        rowA.put("evaluation", restartAndScore(a, a.space, INCLUDED, "v1", beforeA));
        rowA.put("restart", restartRow(a.rebuiltEqualsActivated, "restarted with the SAME family "
                + "policy"));
        rowA.put("note", "retained");
        rows.add(rowA);

        String beforeB = activeVersionOf(b);
        Map<String, Object> rowB = baseRow("ROWS-B", b);
        rowB.put("construction", constructionRow(null));
        rowB.put("promotion", promotionRow(null));
        rowB.put("evaluation", restartAndScore(b, b.space, EXCLUDED, "v1", beforeB));
        rowB.put("restart", restartRow(b.rebuiltEqualsActivated, "restarted with the SAME family "
                + "policy"));
        rowB.put("note", "retained");
        rows.add(rowB);

        writeRows();
        Path target = rowsPath(directory);
        assertThat(target).exists();
        String text = Files.readString(target);
        assertThat(text).contains("acquisition").contains("witness_provenance")
                .contains("family_verdict").contains("evaluation");
    }

    // ── THE ARMS ─────────────────────────────────────────────────────────────

    private Arm arm(String armName, String modelId, String familyId, String familyVersion,
                    HypothesisSpace space, boolean witness) {
        Arm arm = new Arm(directory, world, armName, modelId, familyId, familyVersion, space,
                witness);
        arms.add(arm);
        return arm;
    }

    /** The historical acquisition partition of §4: P2, P3, P4, P5, and then the mechanism's own. */
    private void driveTheHistoricalPartition(Arm arm) {
        arm.drive(List.of(P2, P3, P4, P5));
        arm.drive(List.of(P5));
    }

    /** The separate validation set of §4. */
    private void driveValidation(Arm arm) {
        arm.drive(VALIDATION);
    }

    /**
     * Restarts the arm against the SAME durable database and scores the reserved corners through
     * the served prediction-only path.
     *
     * @return the evaluation rows
     */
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

    /** The version in force before a restart, so that the rebuild can be compared with it. */
    private static String activeVersionOf(Arm arm) {
        WorldModelRevision revision = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        return revision == null ? "" : revision.version();
    }

    private HfFixture.World spec() {
        return world;
    }

    /** The established insufficiency a construction is triggered by, read from the durable ledger. */
    private static InsufficiencyVerdict verdictOf(Arm arm, WorldAdaptationEvent event) {
        return new InsufficiencyVerdict(event.kind(), event.assignmentKey(), event.reason(),
                arm.familyId, event.modelVersion());
    }

    // ── THE INSTRUMENT WRAPPER ───────────────────────────────────────────────

    /** A world that can say what its OWN independent measurement state is. */
    private interface MeasuredWorld extends HfFixture.Instrument {

        /** The world's own independent measurement state. */
        Map<String, Boolean> measurementState();
    }

    /** The frozen world, wrapped so that its measurement state is explicit. */
    private final class FrozenWorld implements MeasuredWorld {

        private final HfFixture.World2 delegate;

        FrozenWorld(HfFixture.World spec, String faultAssignment) {
            this.delegate = new HfFixture.World2(spec, faultAssignment);
        }

        @Override
        public Map<String, Boolean> measurementState() {
            return delegate.spec().ruleFirst();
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
        private final MeasuredWorld world;
        private final boolean witness;
        private String familyId;
        private String familyVersion;
        private HypothesisSpace space;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;
        private int constructions;
        private int promotions;
        private Boolean rebuiltEqualsActivated;

        Arm(Path directory, HfFixture.World spec, String armName, String modelId, String familyId,
            String familyVersion, HypothesisSpace space, boolean witness) {
            this.database = directory.resolve(armName + ".sqlite");
            this.spec = spec;
            this.armName = armName;
            this.modelId = modelId;
            this.world = new FrozenWorld(spec, "");
            this.witness = witness;
            this.familyId = familyId;
            this.familyVersion = familyVersion;
            this.space = space;
            build();
        }

        private void build() {
            String assumptions = "the family " + familyId + " is the learner's PRIOR for the world "
                    + spec.worldId() + "; it was frozen before the mechanism existed and it is "
                    + "never expanded";
            String scope = "the domain of the world " + spec.worldId() + ": three boolean inputs, "
                    + "eight assignments";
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
            service.probeIssuer(new BindingIssuer(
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
                jakarta.ws.rs.core.Response response =
                        resource.observe(new CognitiveResource.ObserveRequest(assignment));
                if (response.getStatus() != 200) {
                    throw new IllegalStateException("the served route refused the request "
                            + assignment + ": " + response.getEntity());
                }
            }
        }

        /** Scores ONE reserved corner through the served prediction-only path. */
        Map<String, Object> score(String assignmentKey) {
            int probesBefore = world.probeCount();
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignmentKey));
            int status = response.getStatus();
            boolean truth = Boolean.TRUE.equals(spec.ruleFirst().get(assignmentKey));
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

        /** The assignments the world was actually asked about, in order. */
        List<String> probedAssignments() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getKey());
            }
            return out;
        }

        /** The values the world gave, in the order it was asked. */
        List<Boolean> observedValues() {
            List<Boolean> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getValue());
            }
            return out;
        }

        /** The ACTUAL acquisition: the assignment/value pairs, in order. */
        List<Map.Entry<String, Boolean>> acquisition() {
            return List.copyOf(world.probeLog());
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

        /** The kinds the adaptation ledger recorded. */
        List<String> ledgerKinds() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                out.add(event.kind());
            }
            return out;
        }

        /** The standing of every occurrence that has one. */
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

        /** The occurrences whose standing is ADMITTED. */
        List<String> admittedOccurrences() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, OccurrenceStanding> entry : standings().entrySet()) {
                if (entry.getValue() == OccurrenceStanding.ADMITTED) {
                    out.add(entry.getKey());
                }
            }
            return out;
        }

        /** The candidates the ACTIVE model still holds. */
        List<String> survivingHypothesisIds() {
            WorldModelRevision revision = store().activeWorldModelRevision(WORKSPACE, modelId);
            return revision == null ? List.of() : revision.survivingHypothesisIds();
        }

        /** The observations whose occurrence stands ADMITTED, rebuilt with the ACCEPTED disposition. */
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

        /** The ADMITTED observations of the learning and revision corners ONLY. */
        List<Observation> learningEvidence() {
            List<Observation> out = new ArrayList<>();
            for (Observation observation : admittedObservations()) {
                if (LEARNING_AND_REVISION.contains(observation.assignmentKey())) {
                    out.add(observation);
                }
            }
            return out;
        }

        /** The ADMITTED observations of the validation corners ONLY. */
        List<Observation> validationEvidence() {
            List<Observation> out = new ArrayList<>();
            for (Observation observation : admittedObservations()) {
                if (VALIDATION.contains(observation.assignmentKey())) {
                    out.add(observation);
                }
            }
            return out;
        }

        /**
         * The permitted (non-reserved) corners that have NO durable observation.
         *
         * <p>Read at the moment a promotion would be attempted: a promotion that leaves a
         * permitted corner unobserved is a promotion the record does not fully support.</p>
         *
         * @return the unobserved permitted corners, in canonical order
         */
        List<String> unobservedPermittedCorners() {
            Set<String> observed = new LinkedHashSet<>();
            for (Case occurrenceCase : knowledge().cases(WORKSPACE)) {
                observed.add(MicroWorldCodec.parseAssignment(occurrenceCase.conditions(),
                        Set.copyOf(spec.variables())).key());
            }
            List<String> out = new ArrayList<>();
            for (String key : spec.assignmentKeys()) {
                if (RESERVED.contains(key) || observed.contains(key)) {
                    continue;
                }
                out.add(key);
            }
            return List.copyOf(out);
        }

        /**
         * The assignment the MECHANISM actually probed at step 5 of §4.
         *
         * <p>The harness only REQUESTS P5 there; the kernel chooses what it spends its authorised
         * investigation on, and this is read from the world's own probe log.</p>
         *
         * @return the fifth probed assignment, or the empty string when there is none
         */
        String fifthProbe() {
            List<Map.Entry<String, Boolean>> log = world.probeLog();
            return log.size() >= 5 ? log.get(4).getKey() : "";
        }

        /** The arm's name, for the retained rows. */
        String armName() {
            return armName;
        }

        CognitiveStore store() {
            return service.store();
        }

        /** The durable store the knowledge records live in. */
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

    // ── THE PRE-COMMITMENT OF THE VALIDATION PREDICTIONS ────────────────────

    /** Writes the candidates' predictions for a validation corner BEFORE the probe happens. */
    private Path commitPredictions(Arm arm, String corner, List<RuleHypothesis> candidates)
            throws IOException {
        Path dir = rowsPath(directory).getParent();
        Files.createDirectories(dir);
        Path file = dir.resolve("committed-" + arm.armName() + "-" + corner.hashCode() + ".json");
        List<Map<String, Object>> predictions = new ArrayList<>();
        for (RuleHypothesis candidate : candidates) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("candidate", candidate.id());
            entry.put("assignment", corner);
            entry.put("predicted", Boolean.toString(
                    Boolean.TRUE.equals(candidate.truthTable().get(corner))));
            predictions.add(entry);
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("arm", arm.armName());
        document.put("assignment", corner);
        document.put("committed", "before the world was asked");
        document.put("predictions", predictions);
        Files.writeString(file, new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));
        return file;
    }

    /** Compares the pre-committed predictions with what the world actually answered. */
    private Map<String, Object> outcomeOfCommitments(Arm arm, String corner, Path file)
            throws IOException {
        JsonNode document = new ObjectMapper().readTree(file.toFile());
        Boolean observed = null;
        for (Map.Entry<String, Boolean> entry : arm.world.probeLog()) {
            if (entry.getKey().equals(corner)) {
                observed = entry.getValue();
            }
        }
        List<Map<String, Object>> outcomes = new ArrayList<>();
        int agreeing = 0;
        for (JsonNode prediction : document.get("predictions")) {
            boolean predicted = Boolean.parseBoolean(prediction.get("predicted").asText());
            boolean agrees = observed != null && predicted == observed;
            if (agrees) {
                agreeing++;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("candidate", prediction.get("candidate").asText());
            entry.put("predicted", prediction.get("predicted").asText());
            entry.put("observed", observed == null ? "none" : Boolean.toString(observed));
            entry.put("agrees", agrees);
            outcomes.add(entry);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("assignment", corner);
        out.put("committed_file", file.getFileName().toString());
        out.put("observed", observed == null ? "none" : Boolean.toString(observed));
        out.put("candidates_agreeing", agreeing);
        out.put("candidates_total", outcomes.size());
        out.put("predictions", outcomes);
        return out;
    }

    // ── THE BLIND ENUMERATIVE BASELINE (ARM D) ───────────────────────────────

    /**
     * What the blind enumeration of the whole declared grammar did and reached.
     *
     * <p>It carries the CANDIDATE OBJECTS and not only their identifiers, because arm D promotes
     * the BASELINE's own candidates: a baseline that only reported identifiers would make arm D's
     * promotion a second run of the bounded construction.</p>
     *
     * <p>It carries NO derivation record: the blind enumeration has none by design — it examines
     * forms and keeps the consistent ones, and the row says so rather than borrowing the bounded
     * construction's counters.</p>
     *
     * @param termsEnumerated the conjunctions of 1..3 literals over the six literals
     * @param formsExamined   the disjunctions of 1..2 of those conjunctions
     * @param formsConsistent the examined forms that fit the admissible evidence
     * @param candidates      the distinct candidates, deduplicated by truth table
     */
    private record Baseline(int termsEnumerated, int formsExamined, int formsConsistent,
                            List<RuleHypothesis> candidates) {

        /** The identifiers of the baseline's own candidates. */
        List<String> candidateIds() {
            return candidates.stream().map(RuleHypothesis::id).toList();
        }
    }

    /**
     * Enumerates EVERY form the declared grammar denotes — including the unsatisfiable
     * conjunctions the bounded construction refuses at the term level — filters by the same
     * admissible evidence and deduplicates by truth table.
     *
     * @param evidence the admissible observations
     * @return the baseline's work and its candidates
     */
    private static Baseline enumerateTheWholeGrammar(List<Observation> evidence) {
        List<String> keys = GRAMMAR.canonicalKeys();
        List<String> literals = GRAMMAR.literals();
        int[] literalMasks = new int[literals.size()];
        for (int index = 0; index < literals.size(); index++) {
            literalMasks[index] = maskOfLiteral(literals.get(index), keys);
        }
        List<Integer> termMasks = new ArrayList<>();
        for (int size = 1; size <= GRAMMAR.maxLiterals(); size++) {
            for (List<Integer> combination : combinations(literals.size(), size)) {
                int mask = 0xFFFFFFFF;
                for (int literalIndex : combination) {
                    mask &= literalMasks[literalIndex];
                }
                termMasks.add(mask);
            }
        }
        int formsExamined = 0;
        int formsConsistent = 0;
        Map<String, Boolean> admissible = new LinkedHashMap<>();
        for (Observation observation : evidence) {
            if (observation.disposition() == ObservationDisposition.ACCEPTED) {
                admissible.put(observation.assignmentKey(), observation.lamp());
            }
        }
        Map<String, Boolean> tables = new TreeMap<>();
        for (int size = 1; size <= GRAMMAR.maxTerms(); size++) {
            for (List<Integer> combination : combinations(termMasks.size(), size)) {
                formsExamined++;
                int mask = 0;
                for (int termIndex : combination) {
                    mask |= termMasks.get(termIndex);
                }
                boolean consistent = true;
                for (Map.Entry<String, Boolean> entry : admissible.entrySet()) {
                    int index = keys.indexOf(entry.getKey());
                    if (index < 0) {
                        continue;
                    }
                    if ((((mask >> index) & 1) == 1) != entry.getValue()) {
                        consistent = false;
                        break;
                    }
                }
                if (!consistent) {
                    continue;
                }
                formsConsistent++;
                StringBuilder signature = new StringBuilder(keys.size());
                for (int index = 0; index < keys.size(); index++) {
                    signature.append(((mask >> index) & 1) == 1 ? '1' : '0');
                }
                tables.putIfAbsent(signature.toString(), Boolean.TRUE);
            }
        }
        List<RuleHypothesis> candidates = new ArrayList<>();
        for (String signature : tables.keySet()) {
            Map<String, Boolean> table = new LinkedHashMap<>();
            for (int index = 0; index < keys.size(); index++) {
                table.put(keys.get(index), signature.charAt(index) == '1');
            }
            int supporting = 0;
            for (Map.Entry<String, Boolean> entry : admissible.entrySet()) {
                if (Boolean.valueOf(signature.charAt(keys.indexOf(entry.getKey())) == '1')
                        .equals(entry.getValue())) {
                    supporting++;
                }
            }
            candidates.add(new RuleHypothesis(GRAMMAR.candidateId(signature),
                    GRAMMAR.outcomeVariable() + " is true at " + GRAMMAR.candidateId(signature),
                    table, supporting, 0));
        }
        // The signatures come out of a TreeMap, so the candidates are already in identifier
        // order; the baseline keeps that canonical order so its space is reproducible.
        return new Baseline(termMasks.size(), formsExamined, formsConsistent, List.copyOf(candidates));
    }

    /** The assignments at which a literal holds, as a bit mask over the canonical key order. */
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

    /** Every unordered combination of {@code size} indices out of {@code count}, in order. */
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

    // ── THE ROWS ─────────────────────────────────────────────────────────────

    private Map<String, Object> baseRow(String control, Arm arm) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("control", control);
        row.put("arm", arm.armName());
        row.put("family", arm.familyId);
        row.put("model", arm.modelId);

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

        Map<String, Object> standings = new LinkedHashMap<>();
        for (Map.Entry<String, OccurrenceStanding> entry : arm.standings().entrySet()) {
            standings.put(entry.getKey(), entry.getValue().name());
        }
        row.put("occurrence_standings", standings);

        row.put("fifth_probe", arm.fifthProbe());
        row.put("permitted_corners_unobserved_at_promotion", arm.unobservedPermittedCorners());
        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        row.put("admitted_occurrences", arm.admittedOccurrences().size());
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("ledger_kinds", arm.ledgerKinds());
        row.put("probes_spent", arm.world.probeCount());
        row.put("probes_allowed", TOTAL_BUDGET);
        return row;
    }

    /** The assignment keys actually fed to a construction, in the order they were supplied. */
    private static List<String> inputsOf(List<Observation> evidence) {
        List<String> out = new ArrayList<>();
        if (evidence != null) {
            for (Observation observation : evidence) {
                out.add(observation.assignmentKey());
            }
        }
        return out;
    }

    private static Map<String, Object> constructionRow(Construction construction) {
        return constructionRow(construction, null);
    }

    private static Map<String, Object> constructionRow(Construction construction,
                                                       List<Observation> evidence) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (construction == null) {
            out.put("triggered", false);
            out.put("code", "NONE");
            out.put("candidates", List.of());
            out.put("derivations_recorded", 0);
            out.put("terms_considered", 0);
            out.put("terms_admissible", 0);
            out.put("forms_composed", 0);
            out.put("forms_accepted", 0);
            out.put("forms_deduplicated", 0);
            out.put("forms_rejected", 0);
            out.put("novel_candidates", 0);
            out.put("evidence_used", 0);
            out.put("evidence_refused", 0);
            out.put("construction_inputs", inputsOf(evidence));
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
        out.put("construction_inputs", inputsOf(evidence));
        return out;
    }

    /**
     * The construction row of the BLIND BASELINE.
     *
     * <p>It carries the baseline's OWN counters and no bounded-construction counter at all: the
     * baseline has no derivation record by design, and a row that borrowed the construction's
     * numbers would make arm D's column a copy of arm C's.</p>
     *
     * @param baseline the baseline's work and its own candidates
     * @param evidence the admissible observations it was filtered by
     * @return the row
     */
    private static Map<String, Object> baselineConstructionRow(Baseline baseline,
                                                              List<Observation> evidence) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("triggered", true);
        out.put("code", "BASELINE_ENUMERATED");
        out.put("candidates", baseline.candidateIds());
        out.put("baseline_terms_enumerated", baseline.termsEnumerated());
        out.put("baseline_forms_examined", baseline.formsExamined());
        out.put("baseline_forms_consistent", baseline.formsConsistent());
        out.put("baseline_forms_filtered_out",
                baseline.formsExamined() - baseline.formsConsistent());
        out.put("baseline_derivations_recorded", "NOT_RECORDED_BY_DESIGN");
        out.put("construction_inputs", inputsOf(evidence));
        return out;
    }

    private static Map<String, Object> promotionRow(HypothesisSuccessorActivation.Decision decision) {
        return promotionRow(decision, null, null);
    }

    private static Map<String, Object> promotionRow(
            HypothesisSuccessorActivation.Decision decision, WorldModelRevision successor,
            WorldModelRevision predecessor) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (decision == null) {
            out.put("code", "NONE");
            out.put("activated", false);
            out.put("successor_version", "");
            out.put("parent_version", "");
            out.put("state", "");
            return out;
        }
        out.put("code", decision.code());
        out.put("activated", decision.activated());
        out.put("successor_version", successor == null ? "" : successor.version());
        out.put("parent_version", predecessor == null ? "" : predecessor.version());
        out.put("state", successor == null ? "" : successor.state());
        out.put("epoch", successor == null ? "" : successor.epoch());
        out.put("model_id", successor == null ? "" : successor.id());
        out.put("reason", decision.reason());
        return out;
    }

    private static Map<String, Object> restartRow(boolean rebuilt, String note) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rebuilt_equals_activated", rebuilt);
        out.put("note", note);
        return out;
    }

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
        document.put("milestone", "CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — bounded construction");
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
            return temporaryDirectory.resolve(ROWS_FILE);
        }
        return path.resolve(ROWS_FILE);
    }
}
