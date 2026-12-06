package io.matrix.cognitive;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.Construction;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.FamilyVerdictReader;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — CHAIN A, the orchestration the host review
 * required, and the process-level cold start.
 *
 * <p><b>This is an ADDITIONAL experiment.</b> It does not modify, re-label or re-grade the frozen
 * Stage 2 component run: {@code HypothesisFormationStage2Test} and
 * {@code HypothesisFormationStage2ControlsTest} are untouched, their rows keep their labels, and
 * nothing here rewrites a pre-registered expectation. What this file measures is what the component
 * run could not: a reachable orchestration that reads the verdict, the evidence and the candidates
 * from the DURABLE record, commits its validation predictions before the validation observations
 * exist, refuses the inputs it must refuse, and is then scored by a SEPARATE OPERATING-SYSTEM
 * PROCESS that holds nothing but the durable database and the frozen declared grammar.</p>
 *
 * <p><b>What is RED here and stays RED.</b> The arm-B negative result of the component run — a
 * verified family refutation standing in the ledger while the prediction-only path still answers
 * from the refuted prior — is re-measured here in both states: with the research/dev enablement OFF
 * the incorrect answer is still produced (the original RED is preserved and reproducible), and with
 * it ON the ordinary prediction path abstains. The old-verdict case is measured separately: a
 * verdict of a superseded epoch must NOT change what the system answers.</p>
 */
class HypothesisFormationChainATest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String EXCLUDED = "hf-fam-exc-v1";
    private static final String INCLUDED = "hf-fam-inc-v1";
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

    // ── 1. THE ENABLEMENT ────────────────────────────────────────────────────

    @Test
    @DisplayName("the Chain A orchestration is a research/dev capability and refuses to run "
            + "without the explicit enablement; no request can switch it on")
    void theChainRefusesWithoutTheResearchEnablement() {
        Arm arm = arm("hf-chain-off", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        assertThat(HypothesisFormationEnablement.enabled()).isFalse();
        assertThatThrownBy(() -> HypothesisFormationChain.prepare(request(arm, "ep-off")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("research/dev capability");
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, arm.modelId))
                .as("nothing was written by the refused chain")
                .noneMatch(event -> HypothesisFormationChain.KIND_COMMITMENT.equals(event.kind()));
    }

    // ── 2. THE GREEN PATH, END TO END, WITH A REAL PROCESS BOUNDARY ──────────

    @Test
    @DisplayName("Chain A: the durable verdict triggers the construction, the predictions are "
            + "committed before the validation observations exist, the successor is promoted "
            + "atomically with its provenance, and a SEPARATE PROCESS rebuilt from the durable "
            + "record alone scores the untouched assignments without probing or mutating")
    void chainAConstructsValidatesPromotesAndIsScoredByASeparateProcess() throws Exception {
        Arm arm = arm("hf-chain-a", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);

        // ── the verdict must be in the durable ledger, read by the chain itself ──
        assertThat(arm.familyVerdict()).isNotEmpty();
        HypothesisFormationChain.Preparation preparation =
                HypothesisFormationChain.prepare(request(arm, "ep-chain-a"));
        assertThat(preparation.prepared()).as("the chain prepared: %s", preparation.reason())
                .isTrue();
        HypothesisFormationChain.Prepared prepared = preparation.value();
        assertThat(prepared.construction().code()).isEqualTo(Construction.CODE_CONSTRUCTED);
        assertThat(prepared.construction().candidateIds()).isNotEmpty();
        assertThat(prepared.verdict().admittedOccurrenceIds())
                .as("the verdict is bound to admitted, applicable occurrence support")
                .isNotEmpty();

        // ── the commitment is DURABLE and PRECEDES the validation observations ──
        List<WorldAdaptationEvent> commitments = new ArrayList<>();
        for (WorldAdaptationEvent event : arm.store().worldAdaptationEvents(WORKSPACE,
                arm.modelId)) {
            if (HypothesisFormationChain.KIND_COMMITMENT.equals(event.kind())) {
                commitments.add(event);
            }
        }
        assertThat(commitments).hasSize(1);
        assertThat(commitments.get(0).state())
                .as("the durable row names the candidates and their committed predictions")
                .contains("candidates=")
                .contains("commit=");
        for (String corner : VALIDATION) {
            assertThat(commitments.get(0).state()).contains(corner + ":");
        }
        assertThat(arm.observedCorners())
                .as("no validation observation exists when the commitment is written")
                .doesNotContainAnyElementsOf(VALIDATION);

        // ── the validation evidence, taken afterwards through the served route ──
        driveValidation(arm);
        HypothesisFormationChain.Validation validation = HypothesisFormationChain.validate(prepared);
        assertThat(validation.validated()).as("the validation inputs are admissible: %s",
                validation.reason()).isTrue();
        assertThat(validation.survivors()).isNotEmpty();

        HypothesisSuccessorActivation.Decision decision =
                HypothesisFormationChain.promote(prepared, validation);
        assertThat(decision.activated()).as("the promotion is activated: %s", decision.reason())
                .isTrue();
        WorldModelRevision successor = decision.revision();
        assertThat(successor.id()).isEqualTo(arm.modelId);
        assertThat(successor.familyId()).isEqualTo(SUCCESSOR_FAMILY);
        assertThat(successor.disposition()).isEqualTo(HypothesisSuccessorActivation.DISPOSITION);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).version())
                .isEqualTo(successor.version());

        // ── the provenance is in the SAME transaction as the version ───────────
        List<String> kinds = arm.ledgerKinds();
        assertThat(kinds).contains(HypothesisFormationChain.KIND_COMMITMENT,
                HypothesisSuccessorActivation.KIND_CONSTRUCTION,
                HypothesisSuccessorActivation.KIND_PROMOTION,
                HypothesisFormationChain.KIND_VALIDATION);
        assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);

        // ── THE PROCESS BOUNDARY ──────────────────────────────────────────────
        arm.close();
        Path out = directory.resolve("cold-start.json");
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        for (String argument : java.lang.management.ManagementFactory.getRuntimeMXBean()
                .getInputArguments()) {
            if (!argument.startsWith("-javaagent") && !argument.startsWith("-agentlib")) {
                command.add(argument);
            }
        }
        command.add("-D" + HypothesisFormationEnablement.PROPERTY + "=true");
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(HypothesisFormationColdStartMain.class.getName());
        command.add(arm.database.toString());
        command.add(arm.modelId);
        command.add(out.toString());
        command.add(String.join(";", RESERVED));
        command.add(String.join(";", List.of(P1, P8)));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String log = new String(process.getInputStream().readAllBytes());
        int status = process.waitFor();
        assertThat(status).as("the cold-start process exited cleanly; its output was:%n%s", log)
                .isZero();

        String evidence = System.getenv("CRJ01_HF_CHAIN_A_EVIDENCE_PATH");
        if (evidence != null && !evidence.isBlank()) {
            Path target = Path.of(evidence);
            Files.createDirectories(target);
            Files.copy(out, target.resolve("cold-start-process.json"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(target.resolve("cold-start-process.log"), log);
        }
        JsonNode document = new ObjectMapper().readTree(out.toFile());
        assertThat(document.get("found").asBoolean()).isTrue();
        assertThat(document.get("active_version").asText()).isEqualTo(successor.version());
        assertThat(document.get("active_family").asText()).isEqualTo(SUCCESSOR_FAMILY);
        assertThat(document.get("rebuilt_candidate_ids"))
                .as("the successor was rebuilt from the durable identifiers and the grammar alone")
                .isNotEmpty();
        assertThat(document.get("probe_attempts").asInt())
                .as("the cold-start scoring asked the world NOTHING")
                .isZero();
        assertThat(document.get("revisions_after").asInt())
                .as("scoring wrote no version")
                .isEqualTo(document.get("revisions_before").asInt());
        assertThat(document.get("events_after").asInt())
                .as("scoring wrote no ledger row")
                .isEqualTo(document.get("events_before").asInt());
        JsonNode scored = document.get("scored");
        assertThat(scored).hasSize(2);
        Map<String, String> answers = new LinkedHashMap<>();
        for (JsonNode entry : scored) {
            answers.put(entry.get("assignment").asText(), entry.get("prediction").asText());
        }
        boolean truthAtP1 = Boolean.TRUE.equals(world.ruleFirst().get(P1));
        boolean truthAtP8 = Boolean.TRUE.equals(world.ruleFirst().get(P8));
        for (Map.Entry<String, String> answer : answers.entrySet()) {
            String value = answer.getValue();
            if ("abstained".equals(value) || "insufficient".equals(value) || "none".equals(value)) {
                continue;
            }
            boolean truth = answer.getKey().equals(P1) ? truthAtP1 : truthAtP8;
            assertThat(Boolean.parseBoolean(value))
                    .as("the cold-start answer at %s is not INCORRECT", answer.getKey())
                    .isEqualTo(truth);
        }
        assertThat(answers).containsKeys(P1, P8);
        assertThat(answers.get(P1))
                .as("the two promoted candidates disagree at P1, so the cold-start answer is an "
                        + "ABSTENTION and not a value")
                .isEqualTo("abstained");
        assertThat(answers.get(P8))
                .as("the two promoted candidates agree at P8, so the cold-start answer is the "
                        + "value, and it is the correct one")
                .isEqualTo(Boolean.toString(truthAtP8));
    }

    // ── 3. THE REFUSALS ──────────────────────────────────────────────────────

    @Test
    @DisplayName("the chain refuses an ABSENT verdict, an OVERLAPPING partition, a validation "
            + "assignment that is already observed, a MISSING validation input and a candidate "
            + "whose identifier does not denote its truth table")
    void theChainRefusesWhatItMustRefuse() {
        Arm absent = arm("hf-chain-absent", MODEL(EXCLUDED), EXCLUDED,
                HfFixture.family(EXCLUDED));
        HypothesisFormationChain.Preparation refused =
                HypothesisFormationChain.prepare(request(absent, "ep-absent"));
        assertThat(refused.prepared()).isFalse();
        assertThat(refused.code()).isEqualTo(FamilyVerdictReader.CODE_ABSENT);

        Arm arm = arm("hf-chain-refuse", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);

        // an overlapping partition
        HypothesisFormationChain.Request overlapping = new HypothesisFormationChain.Request(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, grammar(),
                List.of(P2, P3, P4, P5, P6), VALIDATION, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8,
                "ep-overlap", INSTANT);
        assertThat(HypothesisFormationChain.prepare(overlapping).code())
                .isEqualTo(HypothesisFormationChain.CODE_PARTITION_INVALID);

        // a reserved assignment inside a partition
        HypothesisFormationChain.Request reservedInPartition = new HypothesisFormationChain.Request(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, grammar(),
                LEARNING, List.of(P6, P1), RESERVED, HfFixture.family(EXCLUDED).candidates(),
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8, "ep-reserved", INSTANT);
        assertThat(HypothesisFormationChain.prepare(reservedInPartition).code())
                .isEqualTo(HypothesisFormationChain.CODE_PARTITION_INVALID);

        // an assignment outside the declared domain
        HypothesisFormationChain.Request unknown = new HypothesisFormationChain.Request(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, grammar(),
                LEARNING, List.of(P6, "delta=1"), RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8,
                "ep-unknown", INSTANT);
        assertThat(HypothesisFormationChain.prepare(unknown).code())
                .isEqualTo(HypothesisFormationChain.CODE_UNKNOWN_ASSIGNMENT);

        // a prepared chain whose validation input is MISSING
        HypothesisFormationChain.Preparation prepared =
                HypothesisFormationChain.prepare(request(arm, "ep-missing"));
        assertThat(prepared.prepared()).isTrue();
        HypothesisFormationChain.Validation missing =
                HypothesisFormationChain.validate(prepared.value());
        assertThat(missing.validated()).isFalse();
        assertThat(missing.code())
                .isEqualTo(HypothesisFormationChain.CODE_INVALID_VALIDATION_INPUT);

        // a candidate whose identifier does not denote its truth table
        driveValidation(arm);
        HypothesisFormationChain.Validation validated =
                HypothesisFormationChain.validate(prepared.value());
        assertThat(validated.validated()).isTrue();
        List<RuleHypothesis> forged = new ArrayList<>();
        for (RuleHypothesis survivor : validated.survivors()) {
            Map<String, Boolean> table = new LinkedHashMap<>(survivor.truthTable());
            String firstKey = table.keySet().iterator().next();
            table.put(firstKey, !table.get(firstKey));
            forged.add(new RuleHypothesis(survivor.id(), survivor.statement(), table, 0, 0));
        }
        HypothesisFormationChain.Validation tampered = new HypothesisFormationChain.Validation(true,
                validated.code(), validated.reason(), forged);
        HypothesisSuccessorActivation.Decision decision =
                HypothesisFormationChain.promote(prepared.value(), tampered);
        assertThat(decision.activated()).isFalse();
        assertThat(decision.code())
                .isEqualTo(HypothesisFormationChain.CODE_INVALID_DURABLE_CANDIDATE);

        // the same chain, promoted honestly, activates — the refusal above was about the
        // candidate, not about the evidence
        assertThat(HypothesisFormationChain.promote(prepared.value(), validated).activated())
                .isTrue();
    }

    @Test
    @DisplayName("a verdict that a validated successor has already answered is SUPERSEDED and no "
            + "longer triggers a construction")
    void theChainRefusesASupersededVerdict() {
        Arm arm = arm("hf-chain-superseded", MODEL(EXCLUDED), EXCLUDED,
                HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);
        HypothesisFormationChain.Prepared prepared =
                HypothesisFormationChain.prepare(request(arm, "ep-superseded")).value();
        driveValidation(arm);
        HypothesisFormationChain.Validation validation = HypothesisFormationChain.validate(prepared);
        assertThat(HypothesisFormationChain.promote(prepared, validation).activated()).isTrue();

        HypothesisFormationChain.Preparation again =
                HypothesisFormationChain.prepare(request(arm, "ep-superseded-again"));
        assertThat(again.prepared()).isFalse();
        assertThat(again.code()).isEqualTo(FamilyVerdictReader.CODE_SUPERSEDED);
    }

    @Test
    @DisplayName("a validation assignment that already carries an observation is refused: a "
            + "prediction committed after the outcome is not a commitment")
    void theChainRefusesAValidationThatWasAlreadyObserved() {
        Arm arm = arm("hf-chain-late", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);
        driveValidation(arm);
        HypothesisFormationChain.Preparation preparation =
                HypothesisFormationChain.prepare(request(arm, "ep-late"));
        assertThat(preparation.prepared()).isFalse();
        assertThat(preparation.code())
                .isEqualTo(HypothesisFormationChain.CODE_VALIDATION_ALREADY_OBSERVED);
    }

    // ── 4. THE ARM-B SEMANTIC GAP: RED PRESERVED, GREEN MEASURED ─────────────

    @Test
    @DisplayName("arm B: with the enablement OFF the prediction-only path still answers from the "
            + "refuted prior (the original RED, preserved); with it ON the ordinary prediction path "
            + "abstains; and a verdict of a SUPERSEDED epoch changes nothing")
    void thePredictionPathAbstainsFromAnApplicableRefutationAndNotFromAnOldOne() {
        // ── the RED, preserved and reproducible ───────────────────────────────
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        Arm red = arm("hf-arm-b-red", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        red.drive(LEARNING);
        red.drive(VALIDATION);
        assertThat(red.familyVerdict()).as("the prior is refuted on evidence that stands")
                .isNotEmpty();
        Map<String, Object> redScore = red.score(P1);
        assertThat(redScore.get("outcome"))
                .as("with the research/dev guard OFF the refuted prior still answers, and it is "
                        + "WRONG at P1: this is the component run's negative result")
                .isEqualTo("INCORRECT");

        // ── the GREEN ─────────────────────────────────────────────────────────
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
        Arm green = arm("hf-arm-b-green", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        green.drive(LEARNING);
        green.drive(VALIDATION);
        assertThat(green.familyVerdict()).isNotEmpty();
        Map<String, Object> greenScore = green.score(P1);
        assertThat(greenScore.get("outcome"))
                .as("with the guard ON the ordinary prediction path abstains instead of answering "
                        + "from a refuted family")
                .isEqualTo("ABSTAINED");

        // ── an OLD verdict must not change what the system answers ────────────
        Arm old = arm("hf-arm-a-old", MODEL(INCLUDED), INCLUDED, HfFixture.family(INCLUDED));
        old.drive(LEARNING);
        old.drive(VALIDATION);
        WorldModelRevision active = old.store().activeWorldModelRevision(WORKSPACE, old.modelId);
        old.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                "wa-" + old.modelId + "-m-old", WORKSPACE, old.modelId,
                old.store().nextSequence(ActiveDiscovery.SEQUENCE), active.environmentId(),
                "e0", "", "", "", WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION, P2, "", "",
                "", "", active.version(), "",
                "a verdict of a regime the world has moved past; it is history, not a trigger",
                "an assumption", "a scope", INSTANT));
        Map<String, Object> oldScore = old.score(P1);
        assertThat(oldScore.get("outcome"))
                .as("a verdict of a superseded epoch is history: the well-specified family still "
                        + "answers, and answers correctly")
                .isEqualTo("CORRECT");
    }


    /**
     * Drives the served route over the validation corners until every one of them carries a
     * durable observation.
     *
     * <p>The harness only REQUESTS an assignment: the kernel chooses what it spends its authorised
     * investigation on, so a request is not a probe. The loop is bounded and the budget is asserted,
     * so a run that cannot cover the validation partition fails instead of quietly spending more.</p>
     *
     * @param arm the arm
     */
    private void driveValidation(Arm arm) {
        for (int attempt = 0; attempt < 4 && !arm.observedCorners().containsAll(VALIDATION);
                attempt++) {
            arm.drive(VALIDATION);
        }
        assertThat(arm.observedCorners()).containsAll(VALIDATION);
        assertThat(arm.world.probeCount()).isLessThanOrEqualTo(8);
    }


    // ── 5. EXACT REPLAY: THE ORIGINAL KEY AND THE ORIGINAL PAYLOAD ───────────

    @Test
    @DisplayName("exact replay: re-sending the ORIGINAL idempotency key and the ORIGINAL payload "
            + "returns the original answer and changes no durable effect, while a FRESH key on the "
            + "same assignment is a legitimate repeated observation")
    void controlExactReplayResendsTheOriginalKeyAndPayload() {
        Arm arm = arm("hf-chain-replay", MODEL(EXCLUDED), EXCLUDED, HfFixture.family(EXCLUDED));
        String key = "idem-original-1";

        jakarta.ws.rs.core.Response first = arm.observe(P2, key);
        assertThat(first.getStatus()).isEqualTo(200);
        int probesAfterFirst = arm.world.probeCount();
        int casesAfterFirst = arm.knowledge().cases(WORKSPACE).size();
        int occurrencesAfterFirst = arm.knowledge().occurrences(WORKSPACE).size();
        int predictionsAfterFirst = arm.store().predictions(WORKSPACE).size();
        String firstEntity = String.valueOf(first.getEntity());

        // THE REPLAY: the same key AND the same payload.
        jakarta.ws.rs.core.Response replay = arm.observe(P2, key);
        assertThat(replay.getStatus()).as("the replay is answered, not refused").isEqualTo(200);
        assertThat(String.valueOf(replay.getEntity()))
                .as("the replay returns the EXACT original response")
                .isEqualTo(firstEntity);
        assertThat(arm.world.probeCount())
                .as("the replay asked the world nothing")
                .isEqualTo(probesAfterFirst);
        assertThat(arm.knowledge().cases(WORKSPACE)).hasSize(casesAfterFirst);
        assertThat(arm.knowledge().occurrences(WORKSPACE)).hasSize(occurrencesAfterFirst);
        assertThat(arm.store().predictions(WORKSPACE)).hasSize(predictionsAfterFirst);

        // THE LEGITIMATE REPEAT: a distinct logical observation, so a DISTINCT key.
        jakarta.ws.rs.core.Response repeat = arm.observe(P2, "idem-second-observation");
        assertThat(repeat.getStatus()).isEqualTo(200);
        assertThat(arm.world.probeCount())
                .as("a fresh key on the same assignment is a second act of observing")
                .isGreaterThan(probesAfterFirst);
        assertThat(arm.knowledge().occurrences(WORKSPACE).size())
                .as("and it is durably a second occurrence")
                .isGreaterThan(occurrencesAfterFirst);
    }

    @Test
    @DisplayName("activation replay: re-promoting binds the ORIGINAL predecessor and the ORIGINAL "
            + "candidate decision, and calling with the now-active successor and another episode "
            + "does not manufacture a success")
    void activationReplayBindsTheOriginalPredecessorAndCandidateDecision() {
        Arm arm = arm("hf-chain-activation-replay", MODEL(EXCLUDED), EXCLUDED,
                HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);
        HypothesisFormationChain.Prepared prepared =
                HypothesisFormationChain.prepare(request(arm, "ep-replay")).value();
        driveValidation(arm);
        HypothesisFormationChain.Validation validation = HypothesisFormationChain.validate(prepared);
        HypothesisSuccessorActivation.Decision first =
                HypothesisFormationChain.promote(prepared, validation);
        assertThat(first.activated()).isTrue();
        int revisionsAfterFirst = arm.store().worldModelRevisions(WORKSPACE).size();

        // THE REPLAY: the original predecessor and the original candidate decision.
        HypothesisSpace space = new HypothesisSpace(grammar().variables(),
                validation.survivors());
        HypothesisSuccessorActivation.Decision replay = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, prepared.predecessor(),
                SUCCESSOR_FAMILY, SUCCESSOR_VERSION, space, validation.survivors(), RESERVED,
                "a replay", "a scope", "a replay of the original decision", "ep-replay-again",
                INSTANT, List.of());
        assertThat(replay.activated()).as("an exact activation replay writes nothing").isFalse();
        assertThat(arm.store().worldModelRevisions(WORKSPACE)).hasSize(revisionsAfterFirst);

        // THE FALSE SUCCESS the host named: the now-active successor as the predecessor, another
        // episode and another provenance. It must not be reported as a promotion.
        HypothesisSuccessorActivation.Decision falseSuccess = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId),
                SUCCESSOR_FAMILY + "-again", SUCCESSOR_VERSION, space, validation.survivors(),
                RESERVED, "a replay", "a scope", "a different provenance", "ep-other", INSTANT,
                List.of());
        assertThat(falseSuccess.activated()).isFalse();
        assertThat(arm.store().worldModelRevisions(WORKSPACE)).hasSize(revisionsAfterFirst);
    }


    @Test
    @DisplayName("coverage before promotion is a MECHANISM property: while a permitted, "
            + "unobserved assignment could still narrow the validated candidates and the "
            + "authorised budget is unspent, the chain refuses to settle the model")
    void theChainRefusesToSettleAModelItCouldStillTest() {
        Arm arm = arm("hf-chain-coverage", MODEL(EXCLUDED), EXCLUDED,
                HfFixture.family(EXCLUDED));
        arm.drive(LEARNING);
        // A validation partition of ONE corner, so that a permitted corner is deliberately left
        // unobserved. The chain is told the authorised budget of this run is 8.
        List<String> partial = List.of(P6);
        HypothesisFormationChain.Request request = new HypothesisFormationChain.Request(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, grammar(), LEARNING,
                partial, RESERVED, HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY,
                SUCCESSOR_VERSION, 8, "ep-coverage", INSTANT);
        HypothesisFormationChain.Prepared prepared =
                HypothesisFormationChain.prepare(request).value();
        assertThat(prepared).isNotNull();

        for (int attempt = 0; attempt < 4 && !arm.observedCorners().contains(P6); attempt++) {
            arm.drive(partial);
        }
        assertThat(arm.observedCorners()).contains(P6);
        Set<String> unobserved = new LinkedHashSet<>(grammar().canonicalKeys());
        unobserved.removeAll(arm.observedCorners());
        unobserved.removeAll(RESERVED);
        assertThat(unobserved)
                .as("the premise of this control: at least one PERMITTED corner is still "
                        + "unobserved when the promotion is attempted")
                .isNotEmpty();

        HypothesisFormationChain.Validation validation = HypothesisFormationChain.validate(prepared);
        assertThat(validation.validated()).isTrue();
        assertThat(validation.survivors()).isNotEmpty();

        HypothesisSuccessorActivation.Decision refused =
                HypothesisFormationChain.promote(prepared, validation);
        assertThat(refused.activated())
                .as("a permitted, unobserved corner can still separate the survivors and the "
                        + "budget is unspent: %s", refused.reason())
                .isFalse();
        assertThat(refused.code())
                .isEqualTo(HypothesisFormationChain.CODE_NARROWING_EVIDENCE_AVAILABLE);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId).disposition())
                .as("no successor was written")
                .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);

        // The SAME durable construction record, with the budget declared as already spent: the
        // refusal is a property of the remaining budget, not of the record.
        HypothesisFormationChain.Request spent = new HypothesisFormationChain.Request(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId, grammar(), LEARNING,
                partial, RESERVED, HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY,
                SUCCESSOR_VERSION, 1, "ep-coverage", INSTANT);
        HypothesisSuccessorActivation.Decision allowed = HypothesisFormationChain.promote(
                new HypothesisFormationChain.Prepared(spent, prepared.verdict(),
                        prepared.construction(), prepared.commitment(), prepared.predecessor()),
                validation);
        assertThat(allowed.code())
                .as("with the authorised budget spent the coverage refusal no longer fires")
                .isNotEqualTo(HypothesisFormationChain.CODE_NARROWING_EVIDENCE_AVAILABLE);
    }

    // ── THE ARM ──────────────────────────────────────────────────────────────

    private static String MODEL(String familyId) {
        return "hf-model." + familyId;
    }

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    private HypothesisFormationChain.Request request(Arm arm, String episodeId) {
        return new HypothesisFormationChain.Request(arm.store(), arm.knowledge(), WORKSPACE,
                arm.modelId, grammar(), LEARNING, VALIDATION, RESERVED,
                HfFixture.family(arm.familyId).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, 8,
                episodeId, INSTANT);
    }

    private Arm arm(String armName, String modelId, String familyId, HypothesisSpace space) {
        Arm arm = new Arm(directory.resolve(armName + ".sqlite"), world, modelId, familyId, space);
        arms.add(arm);
        return arm;
    }

    /** One arm: the frozen world, the serving stack and the durable store over it. */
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
            build();
        }

        private void build() {
            String assumptions = "the family " + familyId + " is the learner's PRIOR for the world "
                    + spec.worldId();
            String scope = "the domain of the world " + spec.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, familyId, "v1", space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, familyId, "v1", space,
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

        /** One served observation with an explicit idempotency key. */
        jakarta.ws.rs.core.Response observe(String assignment, String idempotencyKey) {
            return resource.observe(new CognitiveResource.ObserveRequest(assignment,
                    idempotencyKey));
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

        /** Scores one reserved corner through the served prediction-only path. */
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

        /** The assignments that carry a durable observation. */
        Set<String> observedCorners() {
            Set<String> out = new LinkedHashSet<>();
            for (io.matrix.knowledge.Case c : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(c.conditions(),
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

        List<String> ledgerKinds() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, modelId)) {
                out.add(event.kind());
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
