package io.matrix.cognitive;

import io.matrix.contract.Action;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION — the Stage 1 EVIDENTIARY BOUNDARY, executed on the served
 * route.
 *
 * <p><b>What this exercises.</b> The existing serving route — the JAX-RS resource method
 * {@code CognitiveResource.observe} → {@code CognitiveService} → {@code CognitiveKernel} —
 * called in process, so the HTTP transport is NOT exercised, and with no test double between
 * the call and the kernel. The environment IS the frozen instrument itself: it is a
 * test-supplied implementation of the production interface, not a shadow of a production
 * environment. No new endpoint, no new store and no second kernel.</p>
 *
 * <p><b>What this does not cover.</b> The probe grant is minted through the sanctioned
 * {@code CognitiveService.probeIssuer} seam, and the issuer here always authorises, so the
 * authorisation gate's REFUSAL paths are not exercised by this gate — the predecessor wave's
 * gate covers them.</p>
 *
 * <p><b>The question this milestone must answer before anything is generated.</b> The
 * predecessor wave measured that <b>no family of its worlds is refuted by the permitted
 * observations</b> — the wrong-prior cell is EMPTY. The way out is the conflict gate itself:
 * a contrary reply to a <b>unanimous</b> prediction is HELD, and a held observation does not
 * constrain the model — but it is durable evidence, and the <b>joint</b> admissibility of a
 * family over all durable evidence can be empty even when the model's survivor set never can.
 * The P0 gate proved that this is <b>possible</b> for the frozen instrument.</p>
 *
 * <p><b>What this test does NOT do.</b> It does not establish a family refutation, and it does
 * not generate anything. It establishes the <b>boundary</b>: it shows, executably, that a
 * repetition from the same correlated channel cannot certify evidence, that a held row does
 * not become admissible merely by being durable, and that the served route has <b>no
 * adjudication</b> for a held contradiction. Everything above that line needs an adjudication
 * decision that this repository does not yet contain.</p>
 *
 * <p><b>The three arms share one authorised history.</b> The wrong prior and the initial-family
 * member see the <b>identical</b> observation values, because the world is unchanged in both;
 * the assignment-correlated sensor fault differs from them <b>only</b> at the assignment it
> corrupts. Nothing else differs, so whatever separates the arms is separated by the prior or
 * by the instrument — and by nothing else.</p>
 */
class HypothesisFormationServedTest {

    /** The workspace the micro-world's records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    /** The permission a probe needs. */
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;

    /** The model identity prefix of an arm. */
    private static final String MODEL_PREFIX = "hf-model.";

    /** The frozen family that CONTAINS the world's rule. */
    private static final String INCLUDED = "hf-fam-inc-v1";

    /** The frozen family that does NOT contain the world's rule. */
    private static final String EXCLUDED = "hf-fam-exc-v1";

    /** Canonical position 1 — the first reserved (evaluation) corner. */
    private static final String P1 = "alpha=0,beta=0,gamma=0";

    /** Canonical position 2 — a learning corner; the world answers FALSE. */
    private static final String P2 = "alpha=0,beta=0,gamma=1";

    /** Canonical position 3 — a learning corner; the world answers TRUE. */
    private static final String P3 = "alpha=0,beta=1,gamma=0";

    /** Canonical position 4 — a revision corner; the world answers FALSE. */
    private static final String P4 = "alpha=0,beta=1,gamma=1";

    /** Canonical position 5 — a revision corner; the world answers TRUE. */
    private static final String P5 = "alpha=1,beta=0,gamma=0";

    /** Canonical position 8 — the last reserved (evaluation) corner. */
    private static final String P8 = "alpha=1,beta=1,gamma=1";

    /** The SHA-256 of the three frozen artefacts, as the P0 gate recorded them. */
    private static final Map<String, String> FROZEN = Map.of(
            "/crj01-hf/hf-world-w1.json",
            "62fc96ef9b0f168e718bc78a8b1e379c869518c9f7e97bce889493eae9d29742",
            "/crj01-hf/hf-families-v1.json",
            "f26d1ed809de43644cb07fa23ac879d54006d636f90358c5f76a70b01dd3f644",
            "/crj01-hf/hf-grammar-v1.json",
            "67a897354fce0f21d9c85dca2beb61beeb3ad64cec166865ec1486d2a1dd06a0");

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();
    private HfFixture.World world;

    /**
     * Whether the RED switch is on.
     *
     * <p><b>The switch lives in the TEST and not in the production code.</b> With it on, the
     * gate states the behaviour this milestone NEEDS — that the served route adjudicates the
     * held contradiction and declares the family refuted — and that behaviour is absent, so
     * the RED run FAILS. The failure is the executable counterexample: the boundary is not
     * a sentence in a report, it is a failing assertion.</p>
     *
     * @return true when the RED switch is on
     */
    private static boolean redSwitchOn() {
        return Boolean.parseBoolean(System.getenv("CRJ01_HF_RED"));
    }

    @BeforeEach
    void setUp() {
        world = HfFixture.world();
    }

    @AfterEach
    void tearDown() {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
    }

    // ── THE FROZEN INSTRUMENT ──────────────────────────────────────────────────

    @Test
    @DisplayName("the instrument this gate runs on is the one the independent P0 gate verified")
    void theInstrumentIsTheOneTheP0GateVerified() throws Exception {
        for (Map.Entry<String, String> entry : FROZEN.entrySet()) {
            java.io.InputStream stream = getClass().getResourceAsStream(entry.getKey());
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
        assertThat(HfFixture.familyIds()).containsExactlyInAnyOrder(INCLUDED, EXCLUDED);
        assertThat(world.authorKind()).isEqualTo("ai-agent");
        assertThat(world.trueCorners(world.ruleFirst()))
                .as("the world's rule is TRUE at three corners and the frozen shape holds")
                .containsExactly(P1, P3, P5);
    }

    // ── THE BOUNDARY ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("the three arms share ONE authorised observation history: the wrong prior and "
            + "the initial-family member see identical values, and the sensor fault differs "
            + "only at the assignment it corrupts")
    void theArmsShareOneAuthorisedObservationHistory() {
        Arm wrong = arm(EXCLUDED, "");
        Arm initial = arm(INCLUDED, "");
        Arm fault = arm(INCLUDED, P5);

        for (Arm arm : List.of(wrong, initial, fault)) {
            arm.drive(List.of(P2, P3, P4, P5));
        }

        assertThat(wrong.probedAssignments())
                .as("the authorised probe sequence is the same in every arm")
                .isEqualTo(initial.probedAssignments())
                .isEqualTo(fault.probedAssignments());
        assertThat(wrong.probedAssignments())
                .as("the authorised history is the four requested corners, in the order they "
                        + "were requested")
                .containsExactly(P2, P3, P4, P5);

        List<Boolean> wrongValues = wrong.observedValues();
        List<Boolean> initialValues = initial.observedValues();
        List<Boolean> faultValues = fault.observedValues();
        assertThat(initialValues)
                .as("the unchanged world answers the SAME thing to the same questions whatever "
                        + "the prior is")
                .isEqualTo(wrongValues);
        for (int index = 0; index < wrongValues.size(); index++) {
            String assignment = wrong.probedAssignments().get(index);
            if (P5.equals(assignment)) {
                assertThat(faultValues.get(index))
                        .as("the correlated fault differs at the assignment it corrupts")
                        .isNotEqualTo(wrongValues.get(index));
            } else {
                assertThat(faultValues.get(index))
                        .as("the correlated fault touches nothing else")
                        .isEqualTo(wrongValues.get(index));
            }
        }
    }

    @Test
    @DisplayName("the event standing differs exactly where the evidence differs: the wrong "
            + "prior HOLDS a contradiction, the initial-family member never holds one, and the "
            + "correlated sensor fault is INVISIBLE — it is applied and it narrows the model "
            + "AWAY from the truth")
    void theEventStandingDiffersExactlyWhereTheEvidenceDiffers() {
        Arm wrong = arm(EXCLUDED, "");
        Arm initial = arm(INCLUDED, "");
        Arm fault = arm(INCLUDED, P5);

        for (Arm arm : List.of(wrong, initial, fault)) {
            arm.drive(List.of(P2, P3, P4, P5));
        }

        // The wrong prior: the world's TRUE at P5 contradicts the model's settled FALSE, so
        // the observation is HELD — durable, visible, and NOT constraining the model.
        Observation held = wrong.observationAt(P5);
        assertThat(held).isNotNull();
        assertThat(held.disposition())
                .as("a contrary reply to a unanimous prediction is HELD")
                .isEqualTo(ObservationDisposition.UNRESOLVED);
        assertThat(wrong.heldAssignments()).containsExactly(P5);
        assertThat(wrong.survivingHypothesisIds())
                .as("the held observation does NOT move the model")
                .hasSize(1);

        // The initial-family member: the truth is in the family, so nothing is ever held.
        assertThat(initial.heldAssignments()).isEmpty();
        assertThat(initial.survivingHypothesisIds()).hasSize(1);

        // The correlated fault: the prediction at P5 was SPLIT, so the wrong answer is
        // APPLIED — and the model is narrowed away from the truth without a trace.
        assertThat(fault.heldAssignments())
                .as("the correlated fault leaves no held row at all")
                .isEmpty();
        assertThat(fault.survivingHypothesisIds())
                .as("the faulted model's survivors exclude the truth: the fault was absorbed "
                        + "into the model instead of being contradicted")
                .doesNotContain(truthCandidateId());
        assertThat(fault.observationAt(P5).lamp())
                .as("the faulted arm saw a FALSE answer where the world says TRUE")
                .isFalse();
    }

    @Test
    @DisplayName("REPETITION IS NOT A SECOND PIECE OF EVIDENCE: the world was asked again and "
            + "the durable evidence did not grow, because a repeat of the same question with "
            + "the same answer is the SAME case")
    void repetitionIsNotASecondPieceOfEvidence() {
        Arm wrong = arm(EXCLUDED, "");

        wrong.drive(List.of(P2, P3, P4, P5));
        int casesBefore = wrong.durableCaseCount();
        int probesBefore = wrong.world.probeCount();

        // The next request carries the baseline's open DISCREPANCY, so the mechanism spends
        // an authorised investigation. The learner had never seen P5 before the discrepancy,
        // so the investigation is spent on the WITNESS corner P3 — and the world is asked
        // again, from the SAME channel, about a corner it has already answered.
        wrong.drive(List.of(P5));

        assertThat(wrong.world.probeCount())
                .as("the world WAS asked again")
                .isGreaterThan(probesBefore);
        assertThat(wrong.probedAssignments().get(wrong.world.probeCount() - 1))
                .as("the ACTUAL trace: the baseline re-probed the witness corner after the P5 "
                        + "request")
                .isNotEqualTo(P5);
        assertThat(wrong.durableCaseCount())
                .as("in the arm that was actually re-probed, the CANONICAL CASE count did NOT "
                        + "grow: the repeated question is the same case, so a repetition from "
                        + "the same correlated channel cannot certify anything")
                .isEqualTo(casesBefore);
        assertThat(wrong.durableCaseCount())
                .as("four distinct corners leave four durable cases")
                .isEqualTo(4);
        assertThat(wrong.occurrenceCount())
                .as("and the repeat WAS recorded as an OCCURRENCE: a repeated probe is a new "
                        + "occurrence of the same case, not a second independent observation of "
                        + "the fact — which is exactly why the occurrence count cannot certify "
                        + "anything on its own")
                .isGreaterThan(wrong.durableCaseCount());
        assertThat(wrong.heldAssignments())
                .as("the investigation did not turn the held row into admissible evidence")
                .containsExactly(P5);
    }

    @Test
    @DisplayName("the served route never RESOLVES a held contradiction: the held row stays "
            + "UNRESOLVED, no SERVED caller moves it to ACCEPTED or REJECTED, and no epoch is "
            + "established on this evidence — so the family cannot be declared refuted")
    void theServedRouteNeverResolvesAHeldContradiction() {
        Arm wrong = arm(EXCLUDED, "");
        Arm initial = arm(INCLUDED, "");
        Arm fault = arm(INCLUDED, P5);

        for (Arm arm : List.of(wrong, initial)) {
            arm.drive(List.of(P2, P3, P4, P5));
            assertThat(arm.knowledge().adjudications(WORKSPACE))
                    .as("the history is not empty: the guard below is not vacuous")
                    .isNotEmpty();
            assertThat(arm.knowledge().adjudications(WORKSPACE))
                    .as("no REVIEW ever resolved anything on the served route: the workbench "
                            + "wrapper CAN call the store's adjudication writer, but nothing on "
                            + "the served route calls the wrapper")
                    .allSatisfy(decision -> assertThat(decision.disposition())
                            .isIn(ObservationDisposition.ELIGIBLE,
                                    ObservationDisposition.UNRESOLVED));
        }

        // The EFFECTIVE disposition of the held case, read from the durable projection, and
        // the decision history of that case.
        assertThat(wrong.heldEffectiveDisposition(P5))
                .as("the held case's EFFECTIVE disposition")
                .isEqualTo(ObservationDisposition.UNRESOLVED.name());

        // The HELD case itself: it has a durable row, and that row is UNRESOLVED. The
        // served route writes the case's INITIAL disposition; it never moves it to ACCEPTED
        // or REJECTED, so the contradiction is never RESOLVED on this evidence.
        Observation heldCase = wrong.observationAt(P5);
        assertThat(heldCase).isNotNull();
        String caseId = heldCase.id().startsWith("obs-")
                ? heldCase.id().substring("obs-".length()) : heldCase.id();
        assertThat(wrong.knowledge().adjudicationsOfCase(WORKSPACE, caseId))
                .as("the held case has a durable adjudication row")
                .isNotEmpty();
        assertThat(wrong.knowledge().adjudicationsOfCase(WORKSPACE, caseId))
                .allSatisfy(decision -> assertThat(decision.disposition())
                        .isEqualTo(ObservationDisposition.UNRESOLVED));

        // The BASELINE's reachability: the discrepancy is RECORDED, and nothing more.
        assertThat(wrong.ledgerKinds()).contains("PREDICTION_DISCREPANCY");
        assertThat(wrong.ledgerKinds())
                .as("the baseline does not establish a change on a wrong prior")
                .doesNotContain("ESTABLISHED_CHANGE");
        assertThat(initial.ledgerKinds())
                .as("the initial-family member raises no discrepancy at all")
                .doesNotContain("PREDICTION_DISCREPANCY");
        assertThat(fault.ledgerKinds())
                .as("the correlated sensor fault raises no discrepancy either: the baseline "
                        + "cannot see it")
                .doesNotContain("PREDICTION_DISCREPANCY");

        // And the computation that WOULD certify a refutation cannot: in the faulted arm the
        // family is still jointly admissible, although the model is wrong.
        fault.drive(List.of(P2, P3, P4, P5));
        assertThat(wrong.jointlyAdmissibleIds())
                .as("the wrong prior's family has NO candidate jointly admissible with the "
                        + "durable evidence — this is the fact the wave needs. It is computed "
                        + "HERE, over the durable cases and the frozen family, with the same "
                        + "rule the independent P0 gate implements; it is NOT a capability the "
                        + "served route has")
                .isEmpty();
        assertThat(fault.jointlyAdmissibleIds())
                .as("the faulted arm's family is STILL jointly admissible, although its model is "
                        + "wrong: the joint computation uses the learner's own prior as its "
                        + "reference, and the prior is the thing under question")
                .isNotEmpty();
    }

    @Test
    @DisplayName("RED: an UNSAFE certification — the served route declares a verified family "
            + "verdict on evidence that no review has decided")
    void theServedRouteDeclaresAnUnsafeFamilyVerdict() {
        Assumptions.assumeTrue(redSwitchOn(),
                "the RED switch is off: this method states the UNSAFE behaviour that the "
                + "milestone's negative result forbids, and that the served route does not "
                + "have; it fails exactly when that unsafe certification is absent");
        Arm wrong = arm(EXCLUDED, "");
        wrong.drive(List.of(P2, P3, P4, P5));
        wrong.drive(List.of(P5));
        assertThat(wrong.verifiedFamilyVerdict())
                .as("the served route certified the family")
                .isNotEmpty();
        assertThat(wrong.heldEffectiveDisposition(P5))
                .as("and it did so while the held case was still unresolved: the "
                        + "certification was UNSAFE")
                .isEqualTo(ObservationDisposition.UNRESOLVED.name());
    }

    @Test
    @DisplayName("the MATCHED PAIR: the same excluded family, the same permissions, the same "
            + "acquisition schedule and the same bound environment identity — the unchanged "
            + "world and the adversarial channel world produce the IDENTICAL authorised history "
            + "and the IDENTICAL standing, and the family verdict is ABSENT in BOTH")
    void theMatchedPairProducesIdenticalHistoriesAndNoFamilyVerdict() {
        Arm real = arm(EXCLUDED, "");
        Arm control = controlArm(EXCLUDED, P3, P5);

        for (Arm arm : List.of(real, control)) {
            arm.drive(List.of(P2, P3, P4, P5));
            arm.drive(List.of(P5));
        }

        assertThat(control.probedAssignments())
                .as("the two journeys are the SAME authorised history")
                .isEqualTo(real.probedAssignments());
        assertThat(control.observedValues())
                .as("the two journeys see the SAME answers, corner for corner")
                .isEqualTo(real.observedValues());
        assertThat(control.heldAssignments())
                .as("the same durable standing: the same held row")
                .isEqualTo(real.heldAssignments());
        assertThat(control.survivingHypothesisIds())
                .as("the same model")
                .isEqualTo(real.survivingHypothesisIds());
        assertThat(control.ledgerKinds())
                .as("the same baseline reachability")
                .isEqualTo(real.ledgerKinds());
        assertThat(control.durableCaseCount())
                .as("the same durable evidence")
                .isEqualTo(real.durableCaseCount());
        assertThat(control.heldEffectiveDisposition(P5))
                .as("the same effective disposition")
                .isEqualTo(real.heldEffectiveDisposition(P5));

        // THE NEGATIVE CONTROL. The history leaves no member of the excluded family jointly
        // admissible — in BOTH. In the first member the truth is NOT in the family, so that
        // refutation would be CORRECT; in the second member the truth IS the family's one-hot
        // member at P3, and the channel's correlated lie at P5 is what eliminated it, so the
        // very same refutation is FALSE. The history cannot tell the two apart, so NEITHER
        // may be certified.
        assertThat(real.jointlyAdmissibleIds())
                .as("the history leaves no member of the excluded family jointly admissible")
                .isEmpty();
        assertThat(control.jointlyAdmissibleIds())
                .as("and the very same history does so for the control, whose truth IS inside "
                        + "the family: a certification on this history would refute a truth "
                        + "that the family contains")
                .isEmpty();
        assertThat(real.verifiedFamilyVerdict())
                .as("no verified family verdict was declared")
                .isEmpty();
        assertThat(control.verifiedFamilyVerdict())
                .as("and none in the control either")
                .isEmpty();
    }

    @Test
    @DisplayName("the MEASURED ROWS are retained: the actual acquisition sequence, the "
            + "occurrence and decision dispositions, the ABSENT family verdict and the budget")
    void theMeasuredRowsAreRetained() throws Exception {
        Arm real = arm(EXCLUDED, "");
        Arm control = controlArm(EXCLUDED, P3, P5);
        Arm silent = arm(INCLUDED, P5);

        for (Arm arm : List.of(real, control, silent)) {
            arm.drive(List.of(P2, P3, P4, P5));
            arm.drive(List.of(P5));
        }

        StringBuilder json = new StringBuilder();
        json.append("{\n  \"rows\": [\n");
        List<Arm> retained = List.of(real, control, silent);
        for (int index = 0; index < retained.size(); index++) {
            Arm arm = retained.get(index);
            json.append("    {");
            json.append("\"arm\": \"").append(arm.armName()).append("\",");
            json.append("\"family\": \"").append(arm.familyId).append("\",");
            json.append("\"model\": \"").append(arm.modelId).append("\",");
            json.append("\"acquisition\": [");
            List<String> assignments = arm.probedAssignments();
            List<Boolean> values = arm.observedValues();
            for (int step = 0; step < assignments.size(); step++) {
                if (step > 0) {
                    json.append(",");
                }
                json.append("{\"assignment\": \"").append(assignments.get(step))
                        .append("\", \"reported\": \"").append(values.get(step))
                        .append("\"}");
            }
            json.append("],");
            json.append("\"canonical_case_projection\": [");
            List<Observation> observations = MicroWorldCodec.readCases(arm.knowledge(),
                    WORKSPACE, java.util.Set.copyOf(world.variables()));
            for (int index2 = 0; index2 < observations.size(); index2++) {
                Observation observation = observations.get(index2);
                if (index2 > 0) {
                    json.append(",");
                }
                json.append("{\"case\": \"").append(observation.id())
                        .append("\", \"assignment\": \"")
                        .append(observation.input().key())
                        .append("\", \"reported\": \"").append(observation.lamp())
                        .append("\", \"disposition\": \"")
                        .append(observation.disposition().name()).append("\"}");
            }
            json.append("],");
            json.append("\"occurrences\": [");
            List<io.matrix.knowledge.ObservationOccurrence> occurrences =
                    arm.knowledge().occurrences(WORKSPACE);
            for (int index2 = 0; index2 < occurrences.size(); index2++) {
                io.matrix.knowledge.ObservationOccurrence occurrence = occurrences.get(index2);
                if (index2 > 0) {
                    json.append(",");
                }
                json.append("{\"occurrence\": \"").append(occurrence.id())
                        .append("\", \"case\": \"").append(occurrence.caseId())
                        .append("\", \"episode\": \"").append(occurrence.episodeId())
                        .append("\", \"disposition\": \"")
                        .append(occurrence.disposition().name())
                        .append("\", \"reason\": \"").append(occurrence.reason()).append("\"}");
            }
            json.append("],");
            json.append("\"canonical_case_count\": ").append(observations.size()).append(",");
            json.append("\"occurrence_count\": ").append(occurrences.size()).append(",");
            json.append("\"decision_history\": [");
            List<io.matrix.knowledge.ObservationAdjudication> decisions =
                    arm.knowledge().adjudications(WORKSPACE);
            for (int index3 = 0; index3 < decisions.size(); index3++) {
                io.matrix.knowledge.ObservationAdjudication decision = decisions.get(index3);
                if (index3 > 0) {
                    json.append(",");
                }
                json.append("{\"decision\": \"").append(decision.decisionId())
                        .append("\", \"disposition\": \"").append(decision.disposition().name())
                        .append("\", \"previous\": \"")
                        .append(decision.previousDisposition() == null ? ""
                                : decision.previousDisposition().name())
                        .append("\"}");
            }
            json.append("],");
            json.append("\"effective_disposition_of_the_held_case\": \"")
                    .append(arm.heldEffectiveDisposition(P5)).append("\",");
            json.append("\"family_verdict\": \"")
                    .append(arm.verifiedFamilyVerdict().isEmpty() ? "ABSENT" : "DECLARED")
                    .append("\",");
            json.append("\"jointly_admissible_candidates\": ")
                    .append(arm.jointlyAdmissibleIds().size()).append(",");
            json.append("\"surviving_candidates\": ")
                    .append(arm.survivingHypothesisIds().size()).append(",");
            json.append("\"ledger_kinds\": [");
            List<String> kinds = arm.ledgerKinds();
            for (int index4 = 0; index4 < kinds.size(); index4++) {
                if (index4 > 0) {
                    json.append(",");
                }
                json.append("\"").append(kinds.get(index4)).append("\"");
            }
            json.append("],");
            json.append("\"probes_spent\": ").append(arm.world.probeCount()).append(",");
            json.append("\"probes_allowed\": ").append(8);
            json.append("}");
            if (index < retained.size() - 1) {
                json.append(",");
            }
            json.append("\n");
        }
        json.append("  ],\n  \"note\": \"the rows record the ACTUAL acquisition sequence: the "
                + "baseline re-probes the witness corner P3 after a P5 request, and that is what "
                + "happened; no value here is inferred from a standing label. "
                + "'canonical_case_projection' is the PROJECTION of the durable canonical cases "
                + "- one row per case - and 'occurrences' are the actual observation records, "
                + "one per probe: a repeated probe IS a new occurrence of the SAME case, so the "
                + "occurrence count grows while the canonical case count does not, and the repeat "
                + "is not an independent second observation of the fact. The family verdict is "
                + "ABSENT in every row, and the joint admissibility is empty in the two matched "
                + "members although only one of them may be refuted.\"\n}\n");

        java.nio.file.Path target = rowsPath(directory);
        java.nio.file.Files.createDirectories(target.getParent());
        java.nio.file.Files.writeString(target, json.toString());
        String explicit = System.getenv("CRJ01_HF_ROWS_PATH");
        assertThat(target.toAbsolutePath())
                .as("the rows are written to the isolated run directory the caller named — "
                        + "the test's own temporary directory by default, and nothing else")
                .startsWith(explicit == null || explicit.isBlank()
                        ? directory.toAbsolutePath()
                        : java.nio.file.Path.of(explicit).toAbsolutePath());
        assertThat(target).exists();
        assertThat(new String(java.nio.file.Files.readAllBytes(target)))
                .contains("ABSENT")
                .contains("acquisition");
    }

    /**
     * Where the measured rows are written.
     *
     * <p><b>The default is ISOLATED.</b> The rows go into the test's own temporary
     * directory, so an ordinary run of this gate writes NOTHING into the repository: a test
     * that rewrites tracked evidence from the build would make the evidence depend on the
     * build, and a tracked artefact whose bytes change when the suite runs is not evidence.</p>
     *
     * <p><b>The opt-in is explicit and absolute.</b> {@code CRJ01_HF_ROWS_PATH} names an
     * isolated directory the CALLER owns; the gate writes there and nowhere else, and it
     * refuses a relative path. The gate never discovers the repository's documentation tree
     * and never writes into it on its own.</p>
     *
     * @param temporaryDirectory the test's own temporary directory
     * @return where the rows go
     */
    private static java.nio.file.Path rowsPath(Path temporaryDirectory) {
        String explicit = System.getenv("CRJ01_HF_ROWS_PATH");
        if (explicit == null || explicit.isBlank()) {
            return temporaryDirectory.resolve("CRJ-01-HF-ROWS.json");
        }
        java.nio.file.Path path = java.nio.file.Path.of(explicit);
        if (!path.isAbsolute()) {
            throw new IllegalStateException("CRJ01_HF_ROWS_PATH must be an ABSOLUTE path, and "
                    + "it names an ISOLATED directory: " + explicit);
        }
        return path.resolve("CRJ-01-HF-ROWS.json");
    }

    // ── THE ARM ────────────────────────────────────────────────────────────────

    private Arm arm(String familyId, String faultAssignment) {
        Arm arm = new Arm(directory, world, familyId, faultAssignment);
        arms.add(arm);
        return arm;
    }

    /**
     * The MATCHED PAIR's second member: the same excluded family, the same permissions, the
     * same acquisition schedule and the same bound environment identity, over the ADVERSARIAL
     * CONTROL world — the family's one-hot member at the given corner as the latent rule, and
     * a persistent correlated channel reporting TRUE at the given assignment.
     *
     * @param familyId      the family both members start from
     * @param latentCorner  the corner whose one-hot member is the control's latent rule
     * @param channelCorner the assignment the channel corrupts
     * @return the arm
     */
    private Arm controlArm(String familyId, String latentCorner, String channelCorner) {
        HfFixture.ChannelWorld control = new HfFixture.ChannelWorld(
                HfFixture.oneHotMember(familyId, latentCorner), channelCorner, world.worldId());
        Arm arm = new Arm(directory, world, familyId, control, ".control",
                "hf-" + familyId + "-control.sqlite");
        arms.add(arm);
        return arm;
    }

    private String truthCandidateId() {
        String bits = world.assignmentKeys().stream()
                .map(key -> Boolean.TRUE.equals(world.ruleFirst().get(key)) ? "1" : "0")
                .reduce("", String::concat);
        return "c-" + bits;
    }

    /** One arm: the world, the serving stack and the durable store over it. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final String familyId;
        private final String modelId;
        private final io.matrix.cognitive.microworld.MicroWorldEnvironment environment;
        private final HfFixture.ProbeLog world;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path directory, HfFixture.World spec, String familyId, String faultAssignment) {
            this(directory, spec, familyId, new HfFixture.World2(spec, faultAssignment),
                    faultAssignment.isEmpty() ? "" : ".fault",
                    "hf-" + familyId + "-" + (faultAssignment.isEmpty() ? "clean" : "fault")
                            + ".sqlite");
        }

        Arm(Path directory, HfFixture.World spec, String familyId, HfFixture.Instrument world,
            String suffix, String fileName) {
            this.database = directory.resolve(fileName);
            this.spec = spec;
            this.familyId = familyId;
            this.environment = world;
            this.world = world;
            HypothesisSpace space = HfFixture.family(familyId);
            this.modelId = MODEL_PREFIX + familyId + suffix;
            String assumptions = "the family " + familyId + " is the learner's PRIOR for the "
                    + "world " + spec.worldId() + "; it was frozen before the mechanism existed "
                    + "and it is never expanded";
            String scope = "the domain of the world " + spec.worldId() + ": three boolean "
                    + "inputs, eight assignments";
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-01T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(environment);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, familyId, "v1", space,
                    assumptions, scope, java.util.Set.of(P1, P8)));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, familyId, "v1",
                    space, assumptions, scope, java.util.Set.of(P1, P8), false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            resource = new CognitiveResource();
            resource.service = service;
        }

        /**
         * Drives the served route over the requested assignments.
         *
         * <p>The kernel chooses WHICH assignment it probes, so the journey is driven by
         * asking, and the loop keeps asking until the requested assignments have been visited
         * or a whole round produced no probe at all.</p>
         */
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

        /** The durable observation of an assignment, with its disposition. */
        Observation observationAt(String assignmentKey) {
            for (Observation observation : MicroWorldCodec.readCases(knowledge(),
                    WORKSPACE, java.util.Set.copyOf(spec.variables()))) {
                if (observation.input().key().equals(assignmentKey)) {
                    return observation;
                }
            }
            return null;
        }

        /** The assignments whose durable observation is HELD. */
        List<String> heldAssignments() {
            List<String> out = new ArrayList<>();
            for (Observation observation : MicroWorldCodec.readCases(knowledge(),
                    WORKSPACE, java.util.Set.copyOf(spec.variables()))) {
                if (!observation.disposition().constrainsModel()) {
                    out.add(observation.input().key());
                }
            }
            return out;
        }

        /** The candidates the ACTIVE model still holds. */
        List<String> survivingHypothesisIds() {
            WorldModelRevision revision = store().activeWorldModelRevision(WORKSPACE, modelId);
            return revision == null ? List.of() : revision.survivingHypothesisIds();
        }

        /** The candidates of the FROZEN family jointly admissible with the durable evidence. */
        List<String> jointlyAdmissibleIds() {
            HypothesisSpace space = HfFixture.family(familyId);
            List<Observation> evidence = MicroWorldCodec.readCases(knowledge(), WORKSPACE,
                    java.util.Set.copyOf(spec.variables()));
            List<String> out = new ArrayList<>();
            for (io.matrix.cognitive.microworld.RuleHypothesis candidate : space.candidates()) {
                boolean fits = true;
                for (Observation observation : evidence) {
                    Optional<Boolean> value = candidate.valueAt(observation.input());
                    if (value.isEmpty() || value.get() != observation.lamp()) {
                        fits = false;
                        break;
                    }
                }
                if (fits) {
                    out.add(candidate.id());
                }
            }
            return out;
        }

        /** How many durable CANONICAL CASES the workspace holds. */
        int durableCaseCount() {
            return knowledge().cases(WORKSPACE).size();
        }

        /**
         * How many OBSERVATION OCCURRENCES the workspace holds.
         *
         * <p>An occurrence is one probe; a canonical case is one fact. A repeated probe adds
         * an occurrence and leaves the case count unchanged, so the two counts must not be
         * confused: the occurrence count says the question was asked again, and the case
         * count says whether anything NEW was learned.</p>
         *
         * @return the occurrence count
         */
        int occurrenceCount() {
            return knowledge().occurrences(WORKSPACE).size();
        }

        /**
         * The durable VERDICT that the frozen family is refuted.
         *
         * <p>Today the only such record is the ledger's {@code FAMILY_MISSPECIFICATION}
         * event. The milestone's claim is that NO such verdict may be declared on this
         * evidence, and the RED method asserts that one WOULD be declared — which is the
         * unsafe certification.</p>
         *
         * @return the verdict rows, empty when there is none
         */
        List<String> verifiedFamilyVerdict() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE,
                    modelId)) {
                if ("FAMILY_MISSPECIFICATION".equals(event.kind())) {
                    out.add(event.kind() + "@" + event.assignmentKey());
                }
            }
            return out;
        }

        /** The EFFECTIVE disposition of the held case, read from the durable projection. */
        String heldEffectiveDisposition(String assignmentKey) {
            for (Observation observation : MicroWorldCodec.readCases(knowledge(), WORKSPACE,
                    java.util.Set.copyOf(spec.variables()))) {
                if (observation.input().key().equals(assignmentKey)) {
                    return observation.disposition().name();
                }
            }
            return "";
        }

        /** The arm's name, for the retained rows. */
        String armName() {
            return database.getFileName().toString().replace(".sqlite", "");
        }

        /** The kinds the adaptation ledger recorded. */
        List<String> ledgerKinds() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE,
                    modelId)) {
                out.add(event.kind());
            }
            return out;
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
            }
            if (workbench != null) {
                workbench.close();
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
            Action action = new Action(actionId, Action.KIND_PROBE, environmentId, parameters,
                    null, null, 250L, null).authorisedBy(taskId, PROBE);
            return action;
        }
    }
}
