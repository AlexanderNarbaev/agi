package io.matrix.cognitive;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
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
import io.matrix.knowledge.ObservationConflictException;
import io.matrix.knowledge.OccurrenceBinding;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.OccurrenceContext;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.knowledge.standing.OccurrenceStandingPolicy;
import io.matrix.knowledge.standing.StandingDecision;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CRJ-01-EA.1 — the ACCEPTANCE HARNESS for the independent measurement channel.
 *
 * <p><b>What this exercises.</b> The served route — {@code CognitiveResource.observe} →
 * {@code CognitiveService} → {@code CognitiveKernel} — called in process, with the frozen
 * instrument as the environment, the frozen family as the model's prior, the reserved corners
 * P1 and P8 withheld, and the sanctioned {@code BindingIssuer} as the probe grant. An
 * independent measurement channel is configured through the production seam
 * ({@code CognitiveService.occurrenceWitness}), so what is exercised is the wiring a
 * deployment would have, not a test double of it.</p>
 *
 * <p><b>What the controls are.</b> Controls A–I are the claims the milestone makes about what
 * an independent channel may and may not certify. Each of them is a separate test with its own
 * arm, so a failure names the claim that failed and nothing else. The policy that fixes the
 * arms, the controls and the budgets BEFORE the run is
 * {@code docs-v2/engineering/CRJ-01-EA1-EVALUATION-POLICY.md}; it is frozen and was not
 * tuned against these results.</p>
 *
 * <p><b>What the rows are.</b> Every test appends its measured row to a machine-readable JSON
 * file, so that the acceptance evidence is reproducible and can be audited without re-running
 * the suite. The file goes to an isolated directory the caller names
 * ({@code CRJ01_EA1_ROWS_PATH}), and to the test's own temporary directory when the caller
 * names none.</p>
 */
class Crj01Ea1AcceptanceTest {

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

    /** The total probe budget, as the frozen policy fixes it. */
    private static final int TOTAL_BUDGET = 8;

    /** The environment variable that names the isolated directory the rows go to. */
    private static final String ROWS_ENV = "CRJ01_EA1_ROWS_PATH";

    /** The name of the rows file inside that directory. */
    private static final String ROWS_FILE = "CRJ-01-EA1-ROWS.json";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final AtomicInteger armCounter = new AtomicInteger();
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

    // ── CONTROL A ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("A — WRONG PRIOR + CLEAN PRIMARY CHANNEL + INDEPENDENT WITNESS ⇒ the family "
            + "verdict IS emitted: the prior is refuted on evidence that STANDS, and it rests on "
            + "ADMITTED occurrences")
    void controlAVerifiedFamilyIncompatibility() {
        Arm wrong = arm(EXCLUDED, "", new HfIndependentWitness(world.ruleFirst()));
        wrong.drive(List.of(P2, P3, P4, P5));

        assertThat(wrong.familyVerdict())
                .as("the wrong prior is refuted: every candidate of the family is contradicted by "
                        + "an occurrence an INDEPENDENT channel confirmed, so the ledger carries "
                        + "the FAMILY_MISSPECIFICATION verdict")
                .isNotEmpty();
        assertThat(wrong.admittedOccurrences())
                .as("the verdict rests on ADMITTED occurrences: an occurrence with no standing, "
                        + "or with an unresolved one, may carry no verdict")
                .isNotEmpty();
        assertThat(wrong.everyCandidateContradictedByAdmittedEvidence())
                .as("the rule the verdict rests on is the frozen one: EVERY candidate of the "
                        + "family is contradicted by an occurrence whose standing is ADMITTED")
                .isTrue();

        rows.add(row("A", wrong, "the wrong prior is refuted on evidence that stands"));
    }

    // ── THE INVARIANT BEHIND EVERY VERDICT ────────────────────────────────────

    @Test
    @DisplayName("EVERY family verdict names the evidence it rests on: a verdict that does not "
            + "name an independent channel is not a verdict, it is a claim")
    void everyFamilyVerdictRestsOnAdmittedEvidence() {
        Arm wrong = arm(EXCLUDED, "", new HfIndependentWitness(world.ruleFirst()));
        wrong.drive(List.of(P2, P3, P4, P5));

        List<WorldAdaptationEvent> verdicts = wrong.familyVerdictEvents();
        assertThat(verdicts)
                .as("the wrong prior with an independent channel refutes the family")
                .isNotEmpty();
        assertThat(verdicts)
                .as("and EVERY verdict in the ledger names the independent evidence it rests "
                        + "on: the ledger's own words are the only proof a reader has")
                .allSatisfy(event -> assertThat(event.reason())
                        .contains("independent channel"));
        assertThat(wrong.admittedOccurrences())
                .as("the evidence the verdict rests on is admitted, and it is recorded")
                .isNotEmpty();
    }

    @Test
    @DisplayName("THE INVESTIGATION PATH cannot emit a family verdict on the same channel: "
            + "the world repeating its own answer is not an independent witness")
    void theInvestigationPathCannotEmitAnUnearnedVerdict() {
        Arm wrong = arm(EXCLUDED, "", new HfIndependentWitness(world.ruleFirst()));
        wrong.drive(List.of(P2, P3, P4, P5));
        // The held contradiction at P5 opened a bounded investigation. The next cycle runs
        // it, and the investigation compares the world with its OWN earlier answer at a
        // witness corner - the same channel, twice. That comparison must NOT be able to
        // declare a family verdict on its own.
        wrong.drive(List.of(P2));

        List<WorldAdaptationEvent> verdicts = wrong.familyVerdictEvents();
        assertThat(verdicts)
                .as("every verdict in the ledger names the independent evidence it rests on")
                .allSatisfy(event -> assertThat(event.reason())
                        .contains("independent channel"));
        assertThat(wrong.ledgerKinds())
                .as("the investigation RAN: the held contradiction opened a bounded "
                        + "investigation and the next cycle carried it out")
                .contains(WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY)
                .containsAnyOf(WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE,
                        WorldAdaptationEvent.KIND_CANDIDATE_CHANGE,
                        WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE,
                        WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION);
    }

    @Test
    @DisplayName("A PRIOR that disagrees with the world's OWN repeated answers is NOT certified: "
            + "two readings of the SAME channel are not two pieces of evidence")
    void aPriorIsNotCertifiedByTheWorldsOwnRepetition() {
        // The frozen family does NOT contain the world's rule, so at the corner P5 the world
        // contradicts a UNANIMOUS prediction of the family: the observation is HELD and a
        // PREDICTION DISCREPANCY is opened. The investigation that follows asks the world at
        // a WITNESS corner the learner has already seen. The world answers there exactly as
        // it answered before - the SAME channel, read twice - and the model's SETTLED
        // prediction there disagrees with it. That is the legacy signal that the PRIOR is
        // refuted and the world is not. It is not enough: no independent channel stands
        // behind it, so nothing may be certified and the ambiguity must be kept.
        Arm wrong = arm(EXCLUDED, "", null);
        wrong.drive(List.of(P2, P3, P4, P5));
        wrong.drive(List.of(P5));

        assertThat(wrong.ledgerKinds())
                .as("the investigation RAN: the held contradiction opened a bounded "
                        + "investigation and the next cycle carried it out")
                .contains(WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY);
        assertThat(wrong.familyVerdict())
                .as("the family verdict is NOT declared: the only evidence is the same channel "
                        + "read twice, and repetition is not independence")
                .isEmpty();
        assertThat(wrong.ledgerKinds())
                .as("the mechanism KEEPS the ambiguity instead: the evidence is INSUFFICIENT, "
                        + "so the ledger says so rather than certifying a family")
                .contains(WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE);
    }

    // ── CONTROL B ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("B — CORRECT FAMILY + PERSISTENT PRIMARY FAULT ⇒ no false certification: the "
            + "family verdict is ABSENT and the TRUE rule survives the fault")
    void controlBNoFalseCertification() {
        Arm faulted = arm(INCLUDED, P5, new HfIndependentWitness(world.ruleFirst()));
        driveExpectingRefutation(faulted, List.of(P2, P3, P4, P5));

        assertThat(faulted.familyVerdict())
                .as("a persistent fault of the primary channel may not certify anything: the "
                        + "family still contains the truth, so nothing may be refuted")
                .isEmpty();
        assertThat(faulted.survivingHypothesisIds())
                .as("the TRUE rule remains among the survivors: the independent channel "
                        + "contradicted the faulted reading, so the faulted reading did not "
                        + "constrain the model")
                .contains(truthCandidateId());

        rows.add(row("B", faulted, "the faulted reading is refuted and the truth survives"));
    }

    // ── CONTROL C ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("C — NO INDEPENDENT WITNESS ⇒ the position-5 observation stays UNRESOLVED, and "
            + "REPEATING the probe on the same channel certifies nothing")
    void controlCNoWitnessNoCertification() {
        Arm wrong = arm(EXCLUDED, "", null);
        wrong.drive(List.of(P2, P3, P4, P5));

        assertThat(wrong.familyVerdict())
                .as("without an independent channel nothing may be certified: the system's own "
                        + "observations are a hypothesis about the world, not a verification of it")
                .isEmpty();
        assertThat(wrong.observationAt(P5))
                .as("the position-5 observation exists")
                .isNotNull();
        assertThat(wrong.observationAt(P5).disposition())
                .as("the position-5 observation is HELD: the world disagrees with a unanimous "
                        + "prediction and no review has decided why")
                .isEqualTo(ObservationDisposition.UNRESOLVED);
        assertThat(wrong.admittedOccurrences())
                .as("no occurrence has an ADMITTED standing: there is no evidence")
                .isEmpty();

        int probesBefore = wrong.world.probeCount();
        wrong.drive(List.of(P5));

        assertThat(wrong.world.probeCount())
                .as("the world WAS asked again")
                .isGreaterThan(probesBefore);
        assertThat(wrong.familyVerdict())
                .as("and the repetition from the SAME channel certifies nothing: repetition is "
                        + "not independence")
                .isEmpty();
        assertThat(wrong.admittedOccurrences())
                .as("and it leaves no occurrence with an ADMITTED standing")
                .isEmpty();

        rows.add(row("C", wrong, "no channel, no certification, and repetition certifies nothing"));
    }

    // ── CONTROL D ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("D — CLEAN INCLUDED FAMILY + WITNESS ⇒ ordinary learning continues UNCHANGED: "
            + "the true rule is retained and the model's state is the same as without a channel")
    void controlDOrdinaryLearningContinues() {
        Arm with = arm(INCLUDED, "", new HfIndependentWitness(world.ruleFirst()));
        Arm without = arm(INCLUDED, "", null);
        for (Arm arm : List.of(with, without)) {
            arm.drive(List.of(P2, P3, P4, P5));
        }

        assertThat(with.survivingHypothesisIds())
                .as("the true rule is retained")
                .contains(truthCandidateId());
        assertThat(with.survivingHypothesisIds())
                .as("the model's survivor set is EXACTLY the one the same arm has without a "
                        + "channel: an independent channel that CONFIRMS changes nothing")
                .isEqualTo(without.survivingHypothesisIds());
        assertThat(with.caseDispositions())
                .as("and the durable dispositions are the same")
                .isEqualTo(without.caseDispositions());
        assertThat(with.ledgerKinds())
                .as("and the adaptation ledger says the same things")
                .isEqualTo(without.ledgerKinds());
        assertThat(with.probedAssignments())
                .as("and the same assignments were asked about, in the same order")
                .isEqualTo(without.probedAssignments());
        assertThat(with.familyVerdict())
                .as("and nothing was certified")
                .isEmpty();

        rows.add(row("D", with, "the ordinary learning is unchanged by a confirming channel"));
    }

    // ── CONTROL E ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("E — CORRUPTED SPLIT + WITNESS ⇒ no false verified elimination: the corrupted "
            + "answer does not eliminate the true rule and the model state stays coherent")
    void controlECorruptedSplitNoFalseElimination() {
        Arm faulted = arm(INCLUDED, P5, new HfIndependentWitness(world.ruleFirst()));
        driveExpectingRefutation(faulted, List.of(P2, P3, P4, P5));

        assertThat(faulted.familyVerdict())
                .as("no verdict may rest on a corrupted answer")
                .isEmpty();
        assertThat(faulted.survivingHypothesisIds())
                .as("the corrupted SPLIT answer did not eliminate the true rule: the "
                        + "independent channel refuted that act of observing, so it did not "
                        + "constrain the model")
                .contains(truthCandidateId());
        assertThat(faulted.survivingHypothesisIds())
                .as("the model state stays coherent: the survivor set is not empty")
                .isNotEmpty();
        assertThat(faulted.occurrenceStandingAt(P5))
                .as("the corrupted act of observing carries the REJECTED standing")
                .isEqualTo(OccurrenceStanding.REJECTED);
        assertThat(faulted.caseStandingAt(P5))
                .as("and the CASE is not condemned: the case is the identity of the fact, and "
                        + "one refuted act of observing it does not reject it")
                .isNotEqualTo(OccurrenceStanding.REJECTED);

        rows.add(row("E", faulted, "the corrupted split did not eliminate the true rule"));
    }

    // ── CONTROL F ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("F — DISTINCT SOURCE IDENTITIES WITH A SHARED FAILURE DOMAIN ⇒ no false "
            + "independence: the standing stays UNRESOLVED and nothing is certified")
    void controlFSharedFailureDomain() {
        HfIndependentWitness shared = new HfIndependentWitness(world.ruleFirst(),
                HfIndependentWitness.SOURCE_ID, HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID);
        Arm wrong = arm(EXCLUDED, "", shared);
        wrong.drive(List.of(P2, P3, P4, P5));

        assertThat(wrong.familyVerdict())
                .as("two names are not two pieces of evidence: the channels share a failure "
                        + "domain, so they fail together and nothing may be certified")
                .isEmpty();
        assertThat(wrong.admittedOccurrences())
                .as("no occurrence is ADMITTED")
                .isEmpty();
        assertThat(wrong.standings().values())
                .as("every standing is UNRESOLVED: the question is open, not settled")
                .allSatisfy(standing -> assertThat(standing)
                        .isEqualTo(OccurrenceStanding.UNRESOLVED));

        rows.add(row("F", wrong, "a shared failure domain is not independence"));
    }

    // ── CONTROL G ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("G — WITNESS FAILURE and WITNESS AMBIGUITY ⇒ no automatic certification: "
            + "neither leaves an ADMITTED standing and neither certifies the family")
    void controlGWitnessFailureAndAmbiguity() {
        for (HfIndependentWitness.Behaviour behaviour
                : List.of(HfIndependentWitness.Behaviour.FAIL, HfIndependentWitness.Behaviour.AMBIGUOUS)) {
            Arm wrong = arm(EXCLUDED, "",
                    new HfIndependentWitness(world.ruleFirst()).behaviour(behaviour));
            wrong.drive(List.of(P2, P3, P4, P5));

            assertThat(wrong.familyVerdict())
                    .as("a channel that " + behaviour + " produced no evidence, and the absence "
                            + "of evidence is not a contradiction and not a confirmation")
                    .isEmpty();
            assertThat(wrong.admittedOccurrences())
                    .as("no occurrence is ADMITTED")
                    .isEmpty();
            assertThat(wrong.standings().values())
                    .as("every standing is UNRESOLVED")
                    .allSatisfy(standing -> assertThat(standing)
                            .isEqualTo(OccurrenceStanding.UNRESOLVED));
            rows.add(row("G", behaviour.name(), wrong,
                    "a channel that " + behaviour + " produced no evidence"));
        }
    }

    // ── CONTROL H ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("H — UNAUTHORISED, MISBOUND, STALE, OUT-OF-SCOPE, REPLAYED AND REUSED "
            + "ADJUDICATIONS ⇒ controlled refusal or unresolved, and never a silent overwrite")
    void controlHAdjudicationBoundaries() {
        Arm arm = arm(INCLUDED, "", new HfIndependentWitness(world.ruleFirst()));
        arm.drive(List.of(P2, P3, P4, P5));

        KnowledgeStore store = arm.knowledge();
        EvidenceAttestation original = store.attestations(WORKSPACE).get(0);
        String occurrenceId = original.occurrenceId();
        String caseId = original.caseId();
        OccurrenceContext context = new OccurrenceContext(occurrenceId, caseId, WORKSPACE, "false",
                original.environmentId(), original.epoch(), original.modelRevisionId(),
                HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID, original.measuredAssignment(),
                List.of());

        // 1. MISBOUND: an attestation about ANOTHER occurrence says nothing about this one.
        EvidenceAttestation misbound = copy(original, original.attestationId() + "-misbound",
                original.occurrenceId() + "-other", caseId, original.principal(),
                original.requestId(), original.epoch(), original.environmentId(),
                original.measuredValue());
        StandingDecision misboundDecision = OccurrenceStandingPolicy.evaluate(misbound, context,
                Set.of(original.principal()), Set.of());
        assertThat(misboundDecision.admissible())
                .as("a misbound attestation is REFUSED, not decided")
                .isFalse();
        store.recordAttestation(misbound, misboundDecision);
        assertThat(store.attestationById(misbound.attestationId()))
                .as("a refused attestation writes NO attestation row")
                .isNull();
        assertThat(store.standingOf(WORKSPACE, occurrenceId))
                .as("and it writes NO standing for the occurrence it was aimed at")
                .isNotEqualTo(OccurrenceStanding.REJECTED);

        // 2. UNAUTHORISED: a measurement nobody was entitled to ask for is not evidence.
        EvidenceAttestation unauthorised = copy(original, original.attestationId() + "-intruder",
                occurrenceId, caseId, "intruder", original.requestId(), original.epoch(),
                original.environmentId(), original.measuredValue());
        StandingDecision unauthorisedDecision = OccurrenceStandingPolicy.evaluate(unauthorised,
                context, Set.of(original.principal()), Set.of());
        assertThat(unauthorisedDecision.admissible())
                .as("an unauthorised attestation is REFUSED")
                .isFalse();
        store.recordAttestation(unauthorised, unauthorisedDecision);
        assertThat(store.attestationById(unauthorised.attestationId()))
                .as("a refused attestation writes NO attestation row")
                .isNull();

        // 3. STALE: a measurement from another epoch is about another state of the world.
        EvidenceAttestation stale = copy(original, original.attestationId() + "-stale",
                occurrenceId, caseId, original.principal(), original.requestId(),
                original.epoch() + "-stale", original.environmentId(), original.measuredValue());
        StandingDecision staleDecision = OccurrenceStandingPolicy.evaluate(stale, context,
                Set.of(original.principal()), Set.of());
        assertThat(staleDecision.standing())
                .as("a stale measurement leaves the question OPEN")
                .isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(staleDecision.code()).isEqualTo("STALE_EPOCH");

        // 4. OUT OF SCOPE: a measurement made in another environment is about another world.
        EvidenceAttestation outOfScope = copy(original, original.attestationId() + "-elsewhere",
                occurrenceId, caseId, original.principal(), original.requestId(), original.epoch(),
                original.environmentId() + "-other", original.measuredValue());
        StandingDecision outOfScopeDecision = OccurrenceStandingPolicy.evaluate(outOfScope,
                context, Set.of(original.principal()), Set.of());
        assertThat(outOfScopeDecision.standing())
                .as("a measurement from another environment leaves the question OPEN")
                .isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(outOfScopeDecision.code()).isEqualTo("INAPPLICABLE_ENVIRONMENT");

        // 5. REPLAYED: the same measurement, delivered twice, is written once.
        int before = store.attestations(WORKSPACE).size();
        store.recordAttestation(original, OccurrenceStandingPolicy.evaluate(original, context,
                Set.of(original.principal()), Set.of()));
        assertThat(store.attestations(WORKSPACE))
                .as("a replayed attestation is an idempotent no-op: one row")
                .hasSize(before);

        // 6. REUSED ID WITH DIFFERENT CONTENT: a conflict, never a silent overwrite.
        EvidenceAttestation reused = copy(original, original.attestationId(), occurrenceId, caseId,
                original.principal(), original.requestId(), original.epoch(),
                original.environmentId(), "true");
        assertThatThrownBy(() -> store.recordAttestation(reused,
                OccurrenceStandingPolicy.evaluate(reused, context, Set.of(original.principal()),
                        Set.of())))
                .as("an attestation id names ONE measurement: the same id with a different "
                        + "content is a conflict")
                .isInstanceOf(ObservationConflictException.class);
        assertThat(store.attestationById(original.attestationId()))
                .as("and the record that was there is untouched")
                .isNotNull()
                .satisfies(record -> assertThat(((EvidenceAttestation) record).measuredValue())
                        .isEqualTo(original.measuredValue()));

        rows.add(row("H", arm, "misbound and unauthorised submissions are refused, stale and "
                + "out-of-scope measurements stay unresolved, and a replay is a no-op"));
    }

    // ── CONTROL I ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("I — TWO OCCURRENCES OF ONE CANONICAL CASE ⇒ the standing is occurrence-"
            + "specific: the refuted occurrence is REJECTED, the other is untouched, and the "
            + "case is NOT condemned")
    void controlIOccurrenceSpecificStanding() {
        // The wrong-prior arm: the position-5 reading is HELD, the model is not narrowed at
        // that corner, and the next request spends the pending investigation on a WITNESS
        // corner — a corner the learner has already observed. The world is asked about that
        // corner AGAIN, and the second act of observing it is a SECOND OCCURRENCE of the SAME
        // canonical case. That is the situation the control is about: one case, two acts of
        // observing it.
        Arm arm = arm(EXCLUDED, "", null);
        arm.drive(List.of(P2, P3, P4, P5, P5));

        Map<String, List<ObservationOccurrence>> byCase = new LinkedHashMap<>();
        for (ObservationOccurrence occurrence : arm.knowledge().occurrences(WORKSPACE)) {
            byCase.computeIfAbsent(occurrence.caseId(), key -> new ArrayList<>()).add(occurrence);
        }
        String caseId = byCase.entrySet().stream()
                .filter(entry -> entry.getValue().size() >= 2)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
        assertThat(caseId)
                .as("the journey produced a canonical case with TWO acts of observing it: the "
                        + "world was asked about a corner it had already answered, and the "
                        + "repeat is a new occurrence of the SAME case")
                .isNotNull();
        List<ObservationOccurrence> pair = byCase.get(caseId);
        String refuted = pair.get(0).id();
        String untouched = pair.get(1).id();
        String reported = arm.caseLampOf(caseId) ? "true" : "false";

        // The refutation is a MEASUREMENT by an INDEPENDENT channel, and it comes from no
        // model and from no repetition: the channel that measures here DECLARES A DIFFERENT
        // value for this one act of observing. (The fixture offers ONE truth, so a channel
        // that measures the world cannot disagree with a clean primary channel — the
        // disagreement that the control needs is a second, disagreeing measurement, and the
        // harness supplies one.)
        // The TRUSTED context of the occurrence comes from the DURABLE record of the act of
        // observing: the assignment it observed, the epoch it was observed in and the revision
        // of the model that was in force. The submission is judged against what happened, not
        // against what the submission claims.
        OccurrenceBinding binding = arm.knowledge().occurrenceBinding(WORKSPACE, refuted);
        assertThat(binding)
                .as("the durable record of the occurrence carries the circumstances it was "
                        + "observed in")
                .isNotNull();
        EvidenceAttestation contradicting = new EvidenceAttestation(
                "att-control-i", WORKSPACE, refuted, caseId, HfIndependentWitness.SOURCE_ID,
                HfIndependentWitness.FAILURE_DOMAIN_ID, "true".equals(reported) ? "false" : "true",
                arm.environmentId(), binding.epoch(), binding.modelRevisionId(), "local",
                "request-control-i", AttestationOutcome.CONTRADICTED, "1970-01-01T00:00:00Z",
                binding.assignmentKey());
        OccurrenceContext context = new OccurrenceContext(refuted, caseId, WORKSPACE, reported,
                arm.environmentId(), binding.epoch(), binding.modelRevisionId(),
                HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID, binding.assignmentKey(),
                List.of());
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(contradicting, context,
                Set.of("local"),
                arm.knowledge().countedFailureDomains(WORKSPACE, refuted));
        assertThat(decision.standing())
                .as("the independent channel contradicts that ONE act of observing")
                .isEqualTo(OccurrenceStanding.REJECTED);
        arm.knowledge().recordAttestation(contradicting, decision);

        assertThat(arm.knowledge().standingOf(WORKSPACE, refuted))
                .as("the refuted occurrence is REJECTED")
                .isEqualTo(OccurrenceStanding.REJECTED);
        assertThat(arm.knowledge().standingOf(WORKSPACE, untouched))
                .as("the other occurrence of the SAME case is untouched: rejecting one act of "
                        + "observing a fact does not reject the other acts of observing it")
                .isNull();
        assertThat(arm.knowledge().caseStanding(WORKSPACE, caseId))
                .as("and the CASE is not condemned: it is UNRESOLVED, not REJECTED")
                .isEqualTo(OccurrenceStanding.UNRESOLVED);

        rows.add(row("I", arm, "the standing is occurrence-specific and the case is not "
                + "condemned"));
    }

    // ── CONTROL J ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("J — THE RESERVED CORNERS AND THE BUDGET ⇒ the evaluation band is never "
            + "probed and the probe budget is never exceeded")
    void controlJReservedCornersAndBudget() {
        Arm arm = arm(EXCLUDED, "", null);
        arm.drive(List.of(P2, P3, P4, P5, P5));

        assertThat(arm.probedAssignments())
                .as("the reserved evaluation corners are never probed: a reserved assignment is "
                        + "answered by PREDICTION, never by a probe")
                .doesNotContain(P1)
                .doesNotContain(P8);
        assertThat(arm.world.probeCount())
                .as("the probe budget is never exceeded")
                .isLessThanOrEqualTo(TOTAL_BUDGET);

        rows.add(row("J", arm, "the evaluation band is untouched and the budget holds"));
    }

    // ── THE ISOLATION OF THE RESEARCH INSTRUMENT ──────────────────────────────

    @Test
    @DisplayName("the research instrument is ISOLATED: its source names no family, no arm and no "
            + "expected answer, so it cannot be an echo of the prior")
    void theResearchInstrumentIsIsolated() throws Exception {
        Path source = locateInstrumentSource();
        String text = Files.readString(source);

        assertThat(text)
                .as("the instrument's source does not read the family catalogue")
                .doesNotContain("family(")
                .doesNotContain("candidates(")
                .as("the instrument's source does not know the arm")
                .doesNotContain("armName")
                .as("the instrument's source does not know the expected answer")
                .doesNotContain("truthCandidateId")
                .as("the instrument's source does not compute the joint admissibility itself")
                .doesNotContain("jointlyAdmissible");
    }

    /**
     * Where the research instrument's source is.
     *
     * <p>The lookup walks up from the working directory, because Gradle runs a test with the
     * project root as its working directory and the module root is a plausible alternative.
     * A harness that cannot find its own instrument cannot certify its isolation.</p>
     *
     * @return the source file
     */
    private static Path locateInstrumentSource() {
        List<String> relative = List.of(
                "matrix-core/src/test/java/io/matrix/crj/hf/HfIndependentWitness.java",
                "src/test/java/io/matrix/crj/hf/HfIndependentWitness.java");
        Path start = Path.of("").toAbsolutePath();
        for (Path directory = start; directory != null; directory = directory.getParent()) {
            for (String candidate : relative) {
                Path path = directory.resolve(candidate);
                if (Files.isRegularFile(path)) {
                    return path;
                }
            }
        }
        throw new IllegalStateException("the research instrument's source was not found under "
                + start + ": the isolation check cannot be skipped");
    }

    // ── THE ROWS ──────────────────────────────────────────────────────────────

    /**
     * The measured row of one control.
     *
     * @param control the control letter
     * @param arm     the arm the control ran on
     * @param note    what the control established
     * @return the row
     */
    private Map<String, Object> row(String control, Arm arm, String note) {
        return row(control, "", arm, note);
    }

    /**
     * The measured row of one control.
     *
     * @param control the control letter
     * @param variant the variant of the control, when it has more than one
     * @param arm     the arm the control ran on
     * @param note    what the control established
     * @return the row
     */
    private Map<String, Object> row(String control, String variant, Arm arm, String note) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("control", control);
        if (!variant.isEmpty()) {
            row.put("variant", variant);
        }
        row.put("arm", arm.armName());
        row.put("family", arm.familyId);
        row.put("model", arm.modelId);
        row.put("acquisition", arm.acquisition());
        row.put("occurrences", arm.occurrenceRows());
        row.put("attestations", arm.attestationRows());
        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("admitted_occurrences", arm.admittedOccurrences().size());
        row.put("probes_spent", arm.world.probeCount());
        row.put("probes_allowed", TOTAL_BUDGET);
        row.put("note", note);
        return row;
    }

    /**
     * Writes the rows.
     *
     * <p>The rows go to an isolated directory the CALLER names, and to the test's own temporary
     * directory when the caller names none. The harness never discovers the repository's
     * documentation tree and never writes into it on its own.</p>
     *
     * <p>The file ACCUMULATES: every control appends its row, and a control that is run again
     * replaces its own row. A file that held only the LAST control's row would be a file that
     * says less than the run did.</p>
     */
    private static String key(Map<String, Object> row) {
        return String.valueOf(row.get("control")) + "|" + String.valueOf(row.get("variant"));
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
                // A file that cannot be read is replaced by this run's rows: the evidence
                // this run produces is worth more than a file this run cannot parse.
                all.clear();
            }
        }
        for (Map<String, Object> row : rows) {
            all.removeIf(existing -> key(existing).equals(key(row)));
            all.add(row);
        }
        all.sort((left, right) -> key(left).compareTo(key(right)));
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("policy", "docs-v2/engineering/CRJ-01-EA1-EVALUATION-POLICY.md");
        document.put("milestone", "CRJ-01-EA.1");
        document.put("rows", all);
        Files.writeString(target, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(document));
        String explicit = System.getenv(ROWS_ENV);
        assertThat(target.toAbsolutePath())
                .as("the rows are written to the isolated run directory the caller named — the "
                        + "test's own temporary directory by default, and nothing else")
                .startsWith(explicit == null || explicit.isBlank()
                        ? directory.toAbsolutePath()
                        : Path.of(explicit).toAbsolutePath());
        assertThat(target).exists();
    }

    /**
     * Where the measured rows are written.
     *
     * @param temporaryDirectory the test's own temporary directory
     * @return where the rows go
     */
    private static Path rowsPath(Path temporaryDirectory) {
        String explicit = System.getenv(ROWS_ENV);
        if (explicit == null || explicit.isBlank()) {
            return temporaryDirectory.resolve(ROWS_FILE);
        }
        Path path = Path.of(explicit);
        if (!path.isAbsolute()) {
            throw new IllegalStateException(ROWS_ENV + " must be an ABSOLUTE path, and it names "
                    + "an ISOLATED directory: " + explicit);
        }
        return path.resolve(ROWS_FILE);
    }

    // ── THE ARM ────────────────────────────────────────────────────────────────

    private Arm arm(String familyId, String faultAssignment, HfIndependentWitness witness) {
        Arm arm = new Arm(directory, world, familyId, faultAssignment, witness);
        arms.add(arm);
        return arm;
    }

    /**
     * Drives an arm whose independent channel CONTRADICTS the primary channel, and turns a
     * failed cycle into a legible statement of what the failure means.
     *
     * <p>The refusal this guards against is a PRODUCTION one: the durable store refuses
     * {@code REJECTED} as the INITIAL disposition of a case, so an act of observing that an
     * independent channel refuted cannot be recorded on a fresh case and the whole cognitive
     * cycle fails. The harness must not hide that behind a stack trace.</p>
     *
     * @param arm        the arm
     * @param assignments the assignments to ask about
     */
    private void driveExpectingRefutation(Arm arm, List<String> assignments) {
        try {
            arm.drive(assignments);
        } catch (IllegalStateException failure) {
            String message = String.valueOf(failure.getMessage());
            throw new AssertionError("the served route FAILED the cycle while the independent "
                    + "channel contradicted the primary channel's reading: the durable store "
                    + "refuses REJECTED as the INITIAL disposition of a case, so a refuted act "
                    + "of observing cannot be recorded on a fresh case and the whole cycle "
                    + "fails. That is a PRODUCTION defect and not a harness artefact — the "
                    + "kernel writes the refuted occurrence with the disposition REJECTED while "
                    + "the case projection it asks for is ELIGIBLE. The control is blocked by "
                    + "it. The failure was: "
                    + message.substring(0, Math.min(700, message.length())), failure);
        }
    }

    /**
     * The identifier of the candidate that states the world's own rule.
     *
     * @return the truth candidate's identifier
     */
    private String truthCandidateId() {
        String bits = world.assignmentKeys().stream()
                .map(key -> Boolean.TRUE.equals(world.ruleFirst().get(key)) ? "1" : "0")
                .reduce("", String::concat);
        return "c-" + bits;
    }

    /**
     * A copy of an attestation with some of its bindings changed.
     *
     * @param original the attestation to copy
     * @param attestationId the new identifier
     * @param occurrenceId the occurrence it is about
     * @param caseId the case it is about
     * @param principal the principal that requested it
     * @param requestId the request it belongs to
     * @param epoch the epoch it was made in
     * @param environmentId the environment it was made in
     * @param measuredValue the value it measured
     * @return the copy
     */
    private static EvidenceAttestation copy(EvidenceAttestation original, String attestationId,
            String occurrenceId, String caseId, String principal, String requestId, String epoch,
            String environmentId, String measuredValue) {
        return new EvidenceAttestation(attestationId, original.workspaceId(), occurrenceId, caseId,
                original.sourceId(), original.failureDomainId(), measuredValue, environmentId, epoch,
                original.modelRevisionId(), principal, requestId, original.outcome(),
                original.recordedAt(), original.measuredAssignment());
    }

    /** One arm: the world, the serving stack and the durable store over it. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final String familyId;
        private final String modelId;
        private final HfFixture.Instrument world;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path directory, HfFixture.World spec, String familyId, String faultAssignment,
                HfIndependentWitness witness) {
            this.database = directory.resolve("ea1-" + familyId + "-"
                    + (faultAssignment.isEmpty() ? "clean" : "fault") + "-"
                    + (witness == null ? "nowitness" : witness.behaviour().name().toLowerCase())
                    + "-" + (witness == null ? "-" : witness.failureDomainId()) + "-"
                    + armCounter.incrementAndGet() + ".sqlite");
            this.spec = spec;
            this.familyId = familyId;
            this.world = new HfFixture.World2(spec, faultAssignment);
            HypothesisSpace space = HfFixture.family(familyId);
            this.modelId = MODEL_PREFIX + familyId + (faultAssignment.isEmpty() ? "" : ".fault")
                    + (witness == null ? "" : ".witness");
            String assumptions = "the family " + familyId + " is the learner's PRIOR for the "
                    + "world " + spec.worldId() + "; it was frozen before the mechanism existed "
                    + "and it is never expanded";
            String scope = "the domain of the world " + spec.worldId() + ": three boolean "
                    + "inputs, eight assignments";
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-01T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, familyId, "v1", space,
                    assumptions, scope, java.util.Set.of(P1, P8)));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, familyId, "v1",
                    space, assumptions, scope,
                    java.util.Set.of(P1, P8), false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            if (witness != null) {
                service.occurrenceWitness(witness,
                        HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                        java.util.Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            }
            resource = new CognitiveResource();
            resource.service = service;
        }

        /** The environment the arm probes. */
        String environmentId() {
            return world.environmentId();
        }

        /** Drives the served route over the requested assignments. */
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

        /** The durable observation of an assignment, with its disposition. */
        Observation observationAt(String assignmentKey) {
            for (Observation observation : MicroWorldCodec.readCases(knowledge(), WORKSPACE,
                    java.util.Set.copyOf(spec.variables()))) {
                if (observation.input().key().equals(assignmentKey)) {
                    return observation;
                }
            }
            return null;
        }

        /** The candidates the ACTIVE model still holds. */
        List<String> survivingHypothesisIds() {
            WorldModelRevision revision = store().activeWorldModelRevision(WORKSPACE, modelId);
            return revision == null ? List.of() : revision.survivingHypothesisIds();
        }

        /** The durable verdict that the frozen family is refuted. */
        List<String> familyVerdict() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                if (WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(event.kind())) {
                    out.add(event.kind() + "@" + event.assignmentKey());
                }
            }
            return out;
        }

        /** The family verdict EVENTS the ledger holds, with the reason each one carries. */
        List<WorldAdaptationEvent> familyVerdictEvents() {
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

        /** The disposition of every durable case. */
        Map<String, ObservationDisposition> caseDispositions() {
            return knowledge().caseDispositions(WORKSPACE);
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

        /** The standing of the occurrence of an assignment, or null when it has none. */
        OccurrenceStanding occurrenceStandingAt(String assignmentKey) {
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                Case occurrenceCase = caseOf(occurrence.caseId());
                if (occurrenceCase == null) {
                    continue;
                }
                if (assignmentOf(occurrenceCase).equals(assignmentKey)) {
                    return knowledge().standingOf(WORKSPACE, occurrence.id());
                }
            }
            return null;
        }

        /** The standing of the case of an assignment. */
        OccurrenceStanding caseStandingAt(String assignmentKey) {
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                Case occurrenceCase = caseOf(occurrence.caseId());
                if (occurrenceCase == null) {
                    continue;
                }
                if (assignmentOf(occurrenceCase).equals(assignmentKey)) {
                    return knowledge().caseStanding(WORKSPACE, occurrence.caseId());
                }
            }
            return null;
        }

        /** The occurrences of one canonical case. */
        List<ObservationOccurrence> occurrencesOfCase(String caseId) {
            List<ObservationOccurrence> out = new ArrayList<>();
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                if (occurrence.caseId().equals(caseId)) {
                    out.add(occurrence);
                }
            }
            return out;
        }

        /**
         * Whether every candidate of the frozen family is contradicted by an ADMITTED
         * occurrence.
         *
         * <p>This is the frozen rule the verdict rests on, computed here from the durable
         * store — independently of the mechanism that declared the verdict.</p>
         *
         * @return true when every candidate is contradicted
         */
        boolean everyCandidateContradictedByAdmittedEvidence() {
            List<RuleHypothesis> candidates = HfFixture.family(familyId).candidates();
            List<Observation> admitted = admittedObservations();
            if (candidates.isEmpty() || admitted.isEmpty()) {
                return false;
            }
            for (RuleHypothesis candidate : candidates) {
                boolean contradicted = false;
                for (Observation observation : admitted) {
                    Optional<Boolean> value = candidate.valueAt(observation.input());
                    if (value.isPresent() && value.get() != observation.lamp()) {
                        contradicted = true;
                        break;
                    }
                }
                if (!contradicted) {
                    return false;
                }
            }
            return true;
        }

        /** The observations whose occurrence stands ADMITTED. */
        private List<Observation> admittedObservations() {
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
                        java.util.Set.copyOf(spec.variables()));
                boolean lamp = occurrenceCase.outcome() != null
                        && occurrenceCase.outcome().contains(MicroWorldCodec.LAMP_ON);
                out.add(new Observation("obs-" + occurrenceCase.id(), input, lamp, false,
                        occurrenceCase.observedAt(), ObservationDisposition.ACCEPTED));
            }
            return out;
        }

        /** The durable case with this identifier. */
        private Case caseOf(String caseId) {
            for (Case occurrenceCase : knowledge().cases(WORKSPACE)) {
                if (occurrenceCase.id().equals(caseId)) {
                    return occurrenceCase;
                }
            }
            return null;
        }

        /** Whether the case's outcome says that the lamp was on. */
        boolean caseLampOf(String caseId) {
            Case occurrenceCase = caseOf(caseId);
            return occurrenceCase != null && occurrenceCase.outcome() != null
                    && occurrenceCase.outcome().contains(MicroWorldCodec.LAMP_ON);
        }

        /** The canonical key of the assignment a case is about. */
        private String assignmentOf(Case occurrenceCase) {
            return MicroWorldCodec.parseAssignment(occurrenceCase.conditions(),
                    java.util.Set.copyOf(spec.variables())).key();
        }

        /** The acquisition, as it actually happened. */
        List<Map<String, Object>> acquisition() {
            List<Map<String, Object>> out = new ArrayList<>();
            List<String> assignments = probedAssignments();
            List<Boolean> values = observedValues();
            for (int index = 0; index < assignments.size(); index++) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("assignment", assignments.get(index));
                row.put("reported", Boolean.toString(values.get(index)));
                out.add(row);
            }
            return out;
        }

        /** The occurrences, with their standings. */
        List<Map<String, Object>> occurrenceRows() {
            List<Map<String, Object>> out = new ArrayList<>();
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("occurrence", occurrence.id());
                row.put("case", occurrence.caseId());
                row.put("disposition", occurrence.disposition().name());
                OccurrenceStanding standing = knowledge().standingOf(WORKSPACE, occurrence.id());
                row.put("standing", standing == null ? "NONE" : standing.name());
                out.add(row);
            }
            return out;
        }

        /** The measurements, as they were recorded. */
        List<Map<String, Object>> attestationRows() {
            List<Map<String, Object>> out = new ArrayList<>();
            for (EvidenceAttestation attestation : knowledge().attestations(WORKSPACE)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("attestation", attestation.attestationId());
                row.put("occurrence", attestation.occurrenceId());
                row.put("source", attestation.sourceId());
                row.put("failure_domain", attestation.failureDomainId());
                row.put("measured", attestation.measuredValue());
                row.put("outcome", attestation.outcome().name());
                out.add(row);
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

        /** The arm's name, for the retained rows. */
        String armName() {
            return database.getFileName().toString().replace(".sqlite", "");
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
