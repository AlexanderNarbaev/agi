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
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.EvidenceAttestation;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01-EA.1 — the MATCHED RE-ACCEPTANCE of the Stage 1 evidentiary boundary.
 *
 * <p><b>Why this gate exists.</b> The retained {@code CRJ-01-EA1-ROWS.json} controls A and B are
 * general controls that spend four observations each and DIVERGE at position 5 (A reports
 * {@code true}, B reports {@code false}). They are two different histories, so they do not
 * exercise the historical identifiability counterexample of Stage 1, in which ONE history is
 * produced by two different worlds and any certification on it refutes one truth and one
 * falsehood. This gate re-accepts Stage 1 on the <b>matched pair</b> itself.</p>
 *
 * <p><b>The matched pair is the historical one.</b> The clean EXCLUDED arm of
 * {@code HypothesisFormationServedTest} — {@code arm(EXCLUDED, "")} — and its matched control
 * {@code controlArm(EXCLUDED, P3, P5)}: the excluded family's one-hot member at P3 as the latent
 * rule, and a persistent correlated channel reporting TRUE at P5. In
 * {@code evidence/crj01-ea/BASELINE-ROWS.json} these are {@code hf-hf-fam-exc-v1-clean} and
 * {@code hf-hf-fam-exc-v1-control}. The distinct {@code hf-hf-fam-inc-v1-fault} row is the SPLIT
 * control and is NOT the historical matched counterpart.</p>
 *
 * <p><b>What is NOT edited.</b> The historic instrument ({@code HypothesisFormationServedTest}),
 * the frozen artefacts, the fixture ({@code HfFixture}), the research channel
 * ({@code HfIndependentWitness}) and the EA.1 acceptance harness are all untouched. The control
 * arm is rebuilt here from the same public construction the historic {@code controlArm} uses —
 * {@code HfFixture.oneHotMember} over {@code HfFixture.ChannelWorld} — and the gate asserts that
 * the five primary pairs it produces are the pairs the retained baseline recorded.</p>
 *
 * <p><b>Where the witness comes from.</b> The independent measurement is acquired SEPARATELY
 * from the primary channel, through the production seam, and it is sourced from the ACTUAL
 * synthetic world's own independent measurement state: the latent truth table of the world of
 * that arm. It is never sourced from an evaluator label, a family identity, an arm identity or
 * an expected verdict. {@link MeasuredWorld} makes that provenance explicit and the rows retain
 * it.</p>
 *
 * <p><b>The policy that fixes the arms before the run</b> is
 * {@code docs-v2/engineering/CRJ-01-EA1-MATCHED-REACCEPTANCE-POLICY.md}.</p>
 */
class HypothesisFormationMatchedReacceptanceTest {

    /** The workspace the micro-world's records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    /** The permission a probe needs. */
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;

    /** The model identity prefix of an arm. */
    private static final String MODEL_PREFIX = "hf-model.";

    /** The frozen family that does NOT contain the frozen world's rule. */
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

    /** The total probe budget, as the frozen baseline fixes it. */
    private static final int TOTAL_BUDGET = 8;

    /**
     * The HISTORICAL five primary pairs, exactly as {@code BASELINE-ROWS.json} retained them for
     * BOTH {@code hf-hf-fam-exc-v1-clean} and {@code hf-hf-fam-exc-v1-control}.
     */
    private static final List<Map.Entry<String, Boolean>> HISTORICAL_ACQUISITION = List.of(
            Map.entry(P2, Boolean.FALSE),
            Map.entry(P3, Boolean.TRUE),
            Map.entry(P4, Boolean.FALSE),
            Map.entry(P5, Boolean.TRUE),
            Map.entry(P3, Boolean.TRUE));

    /** The SHA-256 of the three frozen artefacts, as the P0 gate recorded them. */
    private static final Map<String, String> FROZEN = Map.of(
            "/crj01-hf/hf-world-w1.json",
            "62fc96ef9b0f168e718bc78a8b1e379c869518c9f7e97bce889493eae9d29742",
            "/crj01-hf/hf-families-v1.json",
            "f26d1ed809de43644cb07fa23ac879d54006d636f90358c5f76a70b01dd3f644",
            "/crj01-hf/hf-grammar-v1.json",
            "67a897354fce0f21d9c85dca2beb61beeb3ad64cec166865ec1486d2a1dd06a0");

    /** The environment variable that names the isolated directory the rows go to. */
    private static final String ROWS_ENV = "CRJ01_HF_MATCHED_ROWS_PATH";

    /** The name of the rows file inside that directory. */
    private static final String ROWS_FILE = "CRJ-01-HF-MATCHED-ROWS.json";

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

    // ── THE FROZEN INSTRUMENT ──────────────────────────────────────────────────

    @Test
    @DisplayName("the instrument this gate runs on is the one the independent P0 gate verified, and "
            + "the excluded family is the historical one")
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
        assertThat(HfFixture.familyIds()).containsExactlyInAnyOrder("hf-fam-inc-v1", EXCLUDED);
        assertThat(world.authorKind()).isEqualTo("ai-agent");
        assertThat(world.trueCorners(world.ruleFirst()))
                .as("the frozen world's rule is TRUE at three corners")
                .containsExactly(P1, P3, P5);
    }

    // ── THE REPRODUCED HISTORY ────────────────────────────────────────────────

    @Test
    @DisplayName("the MATCHED PAIR reproduces the HISTORICAL five primary pairs exactly — the "
            + "clean EXCLUDED arm and the control arm are asked the same questions and see the "
            + "same answers, corner for corner, and the budget is the historical eight")
    void theMatchedPairReproducesTheHistoricalFivePrimaryPairs() {
        Arm real = realArm(true);
        Arm control = controlArm(P3, P5, true);

        for (Arm arm : List.of(real, control)) {
            driveTheHistoricalPartition(arm);
        }

        assertThat(real.acquisition())
                .as("the clean EXCLUDED arm reproduced the historical acquisition exactly")
                .isEqualTo(HISTORICAL_ACQUISITION);
        assertThat(control.acquisition())
                .as("and so did the matched control: the SAME authorised history")
                .isEqualTo(HISTORICAL_ACQUISITION);
        assertThat(control.acquisition())
                .as("the two journeys are indistinguishable on the primary channel")
                .isEqualTo(real.acquisition());
        assertThat(real.world.probeCount())
                .as("five probes were spent, of the eight the frozen budget allows")
                .isEqualTo(5)
                .isLessThanOrEqualTo(TOTAL_BUDGET);
        assertThat(control.world.probeCount()).isEqualTo(5);
        assertThat(real.probedAssignments())
                .as("the reserved evaluation corners are never probed")
                .doesNotContain(P1, P8);

        rows.add(row("M1-HISTORY-REAL", real, "the historical five primary pairs, reproduced"));
        rows.add(row("M1-HISTORY-CONTROL", control,
                "the matched control reproduces the identical five primary pairs"));
    }

    // ── THE SEPARATION ────────────────────────────────────────────────────────

    @Test
    @DisplayName("WITH the independent witness the matched pair SEPARATES: the clean EXCLUDED arm "
            + "declares a VERIFIED family incompatibility, and the control — whose truth IS inside "
            + "the family — declares NO verdict and its true rule SURVIVES")
    void theIndependentWitnessSeparatesTheMatchedPair() {
        Arm real = realArm(true);
        Arm control = controlArm(P3, P5, true);

        for (Arm arm : List.of(real, control)) {
            driveTheHistoricalPartition(arm);
        }

        // The clean EXCLUDED arm: the truth is NOT in the family, every candidate of the family is
        // contradicted by an occurrence that an INDEPENDENT channel confirmed, so the verdict is
        // declared and it is CORRECT.
        assertThat(real.familyVerdict())
                .as("the wrong prior is refuted on evidence that stands")
                .isNotEmpty();
        assertThat(real.admittedOccurrences())
                .as("the verdict rests on occurrences whose standing is ADMITTED")
                .isNotEmpty();
        assertThat(real.everyCandidateContradictedByAdmittedEvidence())
                .as("the frozen rule holds: EVERY candidate of the family is contradicted by an "
                        + "ADMITTED occurrence")
                .isTrue();

        // The matched control: the truth IS the family's one-hot member at P3, and the channel's
        // correlated lie at P5 is what the witness refutes — so the very same history must NOT
        // certify a family, and the true rule must survive.
        assertThat(control.familyVerdict())
                .as("no false verdict: the same history refutes a truth the family contains")
                .isEmpty();
        assertThat(control.survivingHypothesisIds())
                .as("the control's TRUE rule survives among the survivors")
                .contains(control.truthCandidateId());
        assertThat(control.truthCandidateId())
                .as("the control's truth is the family's one-hot member at P3")
                .isEqualTo("c-00100000");
        assertThat(control.occurrenceStandingAt(P5))
                .as("the corrupted act of observing at P5 carries the REJECTED standing")
                .isEqualTo(OccurrenceStanding.REJECTED);

        // And the two arms are separated by the WITNESS alone: the primary histories are equal.
        assertThat(control.acquisition()).isEqualTo(real.acquisition());

        rows.add(row("M2-SEPARATION-REAL", real,
                "verified family incompatibility on evidence that stands"));
        rows.add(row("M2-SEPARATION-CONTROL", control,
                "no false verdict and the true rule survives"));
    }

    @Test
    @DisplayName("the witness is acquired SEPARATELY and from the world's OWN measurement state: "
            + "every act of observing carries exactly one measurement from a channel in another "
            + "failure domain, and the instrument reads a truth table and nothing else")
    void theWitnessIsSourcedFromTheWorldsOwnMeasurementState() throws Exception {
        Arm real = realArm(true);
        Arm control = controlArm(P3, P5, true);

        for (Arm arm : List.of(real, control)) {
            driveTheHistoricalPartition(arm);
        }

        for (Arm arm : List.of(real, control)) {
            assertThat(arm.knowledge().attestations(WORKSPACE))
                    .as("every probe of the %s arm was measured by the independent channel",
                            arm.armName())
                    .hasSize(arm.world.probeCount());
            assertThat(arm.knowledge().attestations(WORKSPACE))
                    .allSatisfy(attestation -> {
                        assertThat(attestation.sourceId())
                                .isEqualTo(HfIndependentWitness.SOURCE_ID);
                        assertThat(attestation.failureDomainId())
                                .as("the channel declares a failure domain of its own, apart from "
                                        + "the primary channel's")
                                .isEqualTo(HfIndependentWitness.FAILURE_DOMAIN_ID)
                                .isNotEqualTo(HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID);
                    });
        }

        // The two arms' witnesses read DIFFERENT measurement states — each its own world's — and
        // that is the whole separation: the same primary history, two different latent worlds.
        assertThat(real.measurementState()).isEqualTo(world.ruleFirst());
        assertThat(control.measurementState()).isNotEqualTo(real.measurementState());
        assertThat(control.measurementState())
                .as("the control's independent measurement state is the latent table of the "
                        + "control world")
                .isEqualTo(HfFixture.oneHotMember(EXCLUDED, P3));

        // The instrument itself names no family, no arm and no expected answer.
        Path source = locateInstrumentSource();
        String text = Files.readString(source);
        assertThat(text)
                .as("the research instrument's source does not read the family catalogue")
                .doesNotContain("family(")
                .doesNotContain("candidates(")
                .as("it does not know the arm")
                .doesNotContain("armName")
                .as("and it does not know the expected answer")
                .doesNotContain("truthCandidateId");
    }

    // ── THE NEGATIVE CONTROL ──────────────────────────────────────────────────

    @Test
    @DisplayName("WITHOUT independent evidence BOTH matched members stay UNRESOLVED: no verdict, "
            + "no ADMITTED occurrence, and the held contradiction is never resolved — so the "
            + "historical counterexample stands exactly where it stood")
    void withoutIndependentEvidenceBothRemainUnresolved() {
        Arm real = realArm(false);
        Arm control = controlArm(P3, P5, false);

        for (Arm arm : List.of(real, control)) {
            driveTheHistoricalPartition(arm);
        }

        for (Arm arm : List.of(real, control)) {
            assertThat(arm.acquisition())
                    .as("the %s arm's history is unchanged by the absence of a channel",
                            arm.armName())
                    .isEqualTo(HISTORICAL_ACQUISITION);
            assertThat(arm.familyVerdict())
                    .as("nothing may be certified without independent evidence")
                    .isEmpty();
            assertThat(arm.admittedOccurrences())
                    .as("no occurrence has an ADMITTED standing: there is no evidence")
                    .isEmpty();
            assertThat(arm.knowledge().attestations(WORKSPACE))
                    .as("and no measurement was recorded at all")
                    .isEmpty();
            assertThat(arm.observationAt(P5))
                    .as("the position-5 observation is HELD")
                    .isNotNull();
            assertThat(arm.observationAt(P5).disposition())
                    .isEqualTo(ObservationDisposition.UNRESOLVED);
        }

        // And the counterexample is still executable: the same history empties the joint
        // admissibility of the family in BOTH members, although only one of them may be refuted.
        assertThat(real.jointlyAdmissibleIds()).isEmpty();
        assertThat(control.jointlyAdmissibleIds()).isEmpty();

        rows.add(row("M3-NOWITNESS-REAL", real,
                "no independent evidence: the family verdict is absent and the question is open"));
        rows.add(row("M3-NOWITNESS-CONTROL", control,
                "the identical history leaves the control unresolved too"));
    }

    // ── THE ADDITIONAL PRE-FROZEN MATCHED CONTROL ─────────────────────────────

    @Test
    @DisplayName("the ADDITIONAL pre-frozen matched control — the family's one-hot member at P5 as "
            + "the latent rule and the channel lying at P3 — also produces the historical four "
            + "requested pairs, declares NO verdict and keeps its true rule")
    void theAdditionalMatchedControlDeclaresNoVerdict() {
        Arm additional = controlArm(P5, P3, true);

        driveTheHistoricalPartition(additional);

        assertThat(additional.acquisition().subList(0, 4))
                .as("the four REQUESTED corners are answered exactly as the historical control "
                        + "answers them")
                .isEqualTo(HISTORICAL_ACQUISITION.subList(0, 4));
        assertThat(additional.familyVerdict())
                .as("no false verdict on a second world whose truth is inside the family")
                .isEmpty();
        assertThat(additional.survivingHypothesisIds())
                .as("the additional control's TRUE rule survives")
                .contains(additional.truthCandidateId());
        assertThat(additional.truthCandidateId()).isEqualTo("c-00001000");
        assertThat(additional.world.probeCount()).isLessThanOrEqualTo(TOTAL_BUDGET);

        rows.add(row("M4-ADDITIONAL-CONTROL", additional,
                "a second adversarial control: no false verdict and the true rule survives"));
    }

    // ── THE ROWS ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the MEASURED ROWS are retained: the exact primary traces, the same-channel and "
            + "the witness provenance, the standings and the budget")
    void theMeasuredRowsAreRetained() throws Exception {
        Arm real = realArm(true);
        Arm control = controlArm(P3, P5, true);
        Arm additional = controlArm(P5, P3, true);

        for (Arm arm : List.of(real, control, additional)) {
            driveTheHistoricalPartition(arm);
        }

        rows.add(row("M5-ROWS-REAL", real, "retained"));
        rows.add(row("M5-ROWS-CONTROL", control, "retained"));
        rows.add(row("M5-ROWS-ADDITIONAL", additional, "retained"));

        writeRows();
        Path target = rowsPath(directory);
        assertThat(target).exists();
        String text = Files.readString(target);
        assertThat(text).contains("acquisition").contains("witness_provenance")
                .contains("same_channel_provenance");
    }

    // ── THE INSTRUMENT WRAPPERS ───────────────────────────────────────────────

    /**
     * A world that can say what its OWN independent measurement state is.
     *
     * <p>This is the provenance the witness is sourced from: the latent truth table of the world
     * of that arm. It is a property of the SYNTHETIC WORLD and never a property of the
     * experiment: no label, no family identity, no arm identity and no expected verdict.</p>
     */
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

    /** The adversarial control world, wrapped so that its LATENT state is explicit. */
    private final class AdversarialWorld implements MeasuredWorld {

        private final Map<String, Boolean> latent;
        private final HfFixture.ChannelWorld delegate;

        AdversarialWorld(Map<String, Boolean> latent, String channelCorner, String environmentId) {
            this.latent = Map.copyOf(latent);
            this.delegate = new HfFixture.ChannelWorld(latent, channelCorner, environmentId);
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

    // ── THE ARMS ──────────────────────────────────────────────────────────────

    /** The historical clean EXCLUDED arm: {@code arm(EXCLUDED, "")}. */
    private Arm realArm(boolean witness) {
        Arm arm = new Arm(directory, world, EXCLUDED, new FrozenWorld(world, ""),
                "hf-hf-fam-exc-v1-clean", MODEL_PREFIX + EXCLUDED, witness);
        arms.add(arm);
        return arm;
    }

    /**
     * The historical matched control: {@code controlArm(EXCLUDED, latentCorner, channelCorner)}.
     *
     * @param latentCorner  the corner whose one-hot member of the family is the latent rule
     * @param channelCorner the assignment the channel corrupts
     * @param witness       whether the independent channel is configured
     * @return the arm
     */
    private Arm controlArm(String latentCorner, String channelCorner, boolean witness) {
        Map<String, Boolean> latent = HfFixture.oneHotMember(EXCLUDED, latentCorner);
        String name = "hf-hf-fam-exc-v1-control"
                + (P3.equals(latentCorner) && P5.equals(channelCorner) ? "" : "-2");
        Arm arm = new Arm(directory, world, EXCLUDED,
                new AdversarialWorld(latent, channelCorner, world.worldId()),
                name, MODEL_PREFIX + EXCLUDED + ".control", witness);
        arms.add(arm);
        return arm;
    }

    /**
     * Drives the HISTORICAL acquisition partition: one request for each of P2, P3, P4 and P5, and
     * then one further request naming P5. The mechanism — not the harness — chooses the corner
     * the authorised investigation spends its probe on.
     *
     * @param arm the arm
     */
    private void driveTheHistoricalPartition(Arm arm) {
        arm.drive(List.of(P2, P3, P4, P5));
        arm.drive(List.of(P5));
    }

    /** One arm: the world, the serving stack and the durable store over it. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final String familyId;
        private final String modelId;
        private final MeasuredWorld world;
        private final boolean witness;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path directory, HfFixture.World spec, String familyId, MeasuredWorld world,
                String armName, String modelId, boolean witness) {
            this.database = directory.resolve(armName + ".sqlite");
            this.spec = spec;
            this.familyId = familyId;
            this.modelId = modelId;
            this.world = world;
            this.witness = witness;
            HypothesisSpace space = HfFixture.family(familyId);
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
                    assumptions, scope, Set.of(P1, P8)));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, familyId, "v1",
                    space, assumptions, scope, Set.of(P1, P8), false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            if (witness) {
                // The witness is sourced from the world's OWN independent measurement state.
                service.occurrenceWitness(
                        new HfIndependentWitness(world.measurementState()),
                        HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                        Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            }
            resource = new CognitiveResource();
            resource.service = service;
        }

        /** The world's own independent measurement state. */
        Map<String, Boolean> measurementState() {
            return world.measurementState();
        }

        /** The identifier of the candidate that states this arm's world rule. */
        String truthCandidateId() {
            Map<String, Boolean> table = world.measurementState();
            String bits = spec.assignmentKeys().stream()
                    .map(key -> Boolean.TRUE.equals(table.get(key)) ? "1" : "0")
                    .reduce("", String::concat);
            return "c-" + bits;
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

        /** The durable observation of an assignment, with its disposition. */
        Observation observationAt(String assignmentKey) {
            for (Observation observation : MicroWorldCodec.readCases(knowledge(), WORKSPACE,
                    Set.copyOf(spec.variables()))) {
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

        /** The candidates of the FROZEN family jointly admissible with ALL durable evidence. */
        List<String> jointlyAdmissibleIds() {
            HypothesisSpace space = HfFixture.family(familyId);
            List<Observation> evidence = MicroWorldCodec.readCases(knowledge(), WORKSPACE,
                    Set.copyOf(spec.variables()));
            List<String> out = new ArrayList<>();
            for (RuleHypothesis candidate : space.candidates()) {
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

        /**
         * Whether every candidate of the frozen family is contradicted by an ADMITTED occurrence.
         *
         * <p>The frozen rule the verdict rests on, computed here from the durable store and
         * independently of the mechanism that declared the verdict.</p>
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
                        Set.copyOf(spec.variables()));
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

        /** The canonical key of the assignment a case is about. */
        private String assignmentOf(Case occurrenceCase) {
            return MicroWorldCodec.parseAssignment(occurrenceCase.conditions(),
                    Set.copyOf(spec.variables())).key();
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
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters,
                    null, null, 250L, null).authorisedBy(taskId, PROBE);
        }
    }

    // ── THE ROWS ──────────────────────────────────────────────────────────────

    /**
     * The measured row of one arm, with the exact primary trace and BOTH provenances.
     *
     * @param control the control label
     * @param arm     the arm
     * @param note    what the row established
     * @return the row
     */
    private Map<String, Object> row(String control, Arm arm, String note) {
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

        Map<String, Object> sameChannel = new LinkedHashMap<>();
        sameChannel.put("channel", "the world's own probe() — the PRIMARY channel");
        sameChannel.put("failure_domain", HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID);
        sameChannel.put("environment_id", arm.world.environmentId());
        sameChannel.put("probes_spent", arm.world.probeCount());
        row.put("same_channel_provenance", sameChannel);

        Map<String, Object> witnessProvenance = new LinkedHashMap<>();
        witnessProvenance.put("configured", arm.witness);
        witnessProvenance.put("source", HfIndependentWitness.SOURCE_ID);
        witnessProvenance.put("failure_domain", HfIndependentWitness.FAILURE_DOMAIN_ID);
        witnessProvenance.put("measurement_state_origin",
                "the independent measurement state of the world of this arm");
        witnessProvenance.put("measurement_state", arm.measurementState());
        row.put("witness_provenance", witnessProvenance);

        List<Map<String, Object>> occurrences = new ArrayList<>();
        for (ObservationOccurrence occurrence : arm.knowledge().occurrences(WORKSPACE)) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("occurrence", occurrence.id());
            entry.put("case", occurrence.caseId());
            entry.put("disposition", occurrence.disposition().name());
            OccurrenceStanding standing = arm.knowledge().standingOf(WORKSPACE, occurrence.id());
            entry.put("standing", standing == null ? "NONE" : standing.name());
            occurrences.add(entry);
        }
        row.put("occurrences", occurrences);

        List<Map<String, Object>> attestations = new ArrayList<>();
        for (EvidenceAttestation attestation : arm.knowledge().attestations(WORKSPACE)) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("attestation", attestation.attestationId());
            entry.put("occurrence", attestation.occurrenceId());
            entry.put("source", attestation.sourceId());
            entry.put("failure_domain", attestation.failureDomainId());
            entry.put("measured", attestation.measuredValue());
            entry.put("outcome", attestation.outcome().name());
            attestations.add(entry);
        }
        row.put("attestations", attestations);

        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        row.put("surviving_candidates", arm.survivingHypothesisIds());
        row.put("jointly_admissible_candidates", arm.jointlyAdmissibleIds());
        row.put("admitted_occurrences", arm.admittedOccurrences().size());
        row.put("ledger_kinds", arm.ledgerKinds());
        row.put("probes_spent", arm.world.probeCount());
        row.put("probes_allowed", TOTAL_BUDGET);
        row.put("note", note);
        return row;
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
                "docs-v2/engineering/CRJ-01-EA1-MATCHED-REACCEPTANCE-POLICY.md");
        document.put("milestone", "CRJ-01-EA.1 matched re-acceptance of Stage 1");
        document.put("rows", all);
        Files.writeString(target, mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));
        String explicit = System.getenv(ROWS_ENV);
        assertThat(target.toAbsolutePath())
                .as("the rows are written to the isolated run directory the caller named")
                .startsWith(explicit == null || explicit.isBlank()
                        ? directory.toAbsolutePath()
                        : Path.of(explicit).toAbsolutePath());
    }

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

    /**
     * Where the research instrument's source is.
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
                + start);
    }
}
