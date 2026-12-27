package io.matrix.cognitive;

import io.matrix.cognitive.hypothesis.TemporalEvidenceReview;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisFormationGrammarDeclaration;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedPrior;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedScope;
import io.matrix.cognitive.hypothesis.HypothesisValidationScope;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfRegimeInstrument;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION on the ordinary, explicitly
 * research-enabled application lifecycle.
 *
 * <p><b>What is different from the earlier Chain A test.</b> That test assembled the serving
 * policy by hand and handed the declared grammar in from the frozen fixture. Here the process
 * declares the grammar, the scope and the prior family as SERVER-SIDE CONFIGURATION, the
 * application's own lifecycle ({@link HypothesisFormationServedLifecycle}) writes them into the
 * durable record and rebuilds the serving policy from the record, and a SEPARATE PROCESS starts
 * with NO declaration at all and recovers the exact definition and scope from the database.</p>
 *
 * <p><b>What is still a laboratory instrument.</b> The world, the probe grant and the independent
 * measurement channel are the wiring of the laboratory, exactly as in the retained Chain A test;
 * they are not policy, they are not the grammar and they are not selectable by a request. Nothing
 * here modifies, re-labels or re-grades the frozen Stage 2 component run or the retained Chain A
 * expectations.</p>
 */
@org.junit.jupiter.api.parallel.ResourceLock(org.junit.jupiter.api.parallel.Resources.SYSTEM_PROPERTIES)
class HypothesisFormationServedCycleTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String FAMILY = "hf-fam-exc-v1";
    private static final String MODEL = "hf-model." + FAMILY;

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

    private static final String GRAMMAR =
            "variables=alpha,beta,gamma;outcome=beacon;maxTerms=2;maxLiterals=3;prefix=g-";
    private static final String SCOPE = "held=" + P6 + "|" + P7 + ";reserved=" + P1 + "|" + P8
            + ";budget=8";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();
    private HfFixture.World world;

    private final Map<String, String> previousProperties = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        for (String key : List.of(HypothesisFormationEnablement.PROPERTY,
                HypothesisFormationServedLifecycle.MODEL_PROPERTY,
                HypothesisFormationGrammarDeclaration.PROPERTY,
                HypothesisFormationServedScope.PROPERTY, HypothesisFormationServedPrior.PROPERTY)) {
            previousProperties.put(key, System.getProperty(key));
        }
        world = HfFixture.world();
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
        System.setProperty(HypothesisFormationServedLifecycle.MODEL_PROPERTY, MODEL);
        System.setProperty(HypothesisFormationGrammarDeclaration.PROPERTY, GRAMMAR);
        System.setProperty(HypothesisFormationServedScope.PROPERTY, SCOPE);
        System.setProperty(HypothesisFormationServedPrior.PROPERTY, priorDeclaration());
    }

    @AfterEach
    void tearDown() {
        try {
            for (Arm arm : arms) arm.close();
        } finally {
            arms.clear();
            previousProperties.forEach((key, original) -> {
                if (original == null) System.clearProperty(key);
                else System.setProperty(key, original);
            });
        }
    }

    /** The prior family, as the SERVER declares it: identifiers and nothing else. */
    private static String priorDeclaration() {
        List<String> ids = new ArrayList<>();
        for (io.matrix.cognitive.microworld.RuleHypothesis candidate
                : HfFixture.family(FAMILY).candidates()) {
            ids.add(candidate.id());
        }
        return "family=" + FAMILY + ";version=v1;candidates=" + String.join("|", ids);
    }

    // ── 1. THE ENABLEMENT ────────────────────────────────────────────────────

    @Test
    void timedWitnessIsPairedWithTheActualProbeOnTheResearchRoute() {
        for (var timing : HfRegimeInstrument.Timing.values()) {
            var sensor = HfRegimeInstrument.forServedStudy(world, timing);
            var arm = new Arm(directory.resolve("timing-" + timing + ".sqlite"), sensor, sensor.witness());
            arms.add(arm);
            assertThat(HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench()).code())
                    .isEqualTo(HypothesisFormationServedLifecycle.CODE_BOOTED);
            arm.drive(List.of(P5, P2));
            var actual = sensor.probeLog();
            assertThat(actual).hasSize(2);
            assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
            if (timing == HfRegimeInstrument.Timing.ABSENT) {
                assertThat(sensor.measurements()).isEmpty();
                continue;
            }
            assertThat(sensor.measurements()).hasSize(actual.size());
            boolean successor = false;
            for (int i = 0; i < actual.size(); i++) {
                String key = actual.get(i).getKey();
                assertThat(sensor.measurements().get(i).assignmentKey()).isEqualTo(key);
                boolean atTransition = key.equals(world.trigger());
                boolean second = timing != HfRegimeInstrument.Timing.STARTUP_SNAPSHOT
                        && (successor || atTransition && timing == HfRegimeInstrument.Timing.AFTER_TRANSITION);
                var state = second ? world.ruleSecond() : world.ruleFirst();
                assertThat(sensor.measurements().get(i).measuredValue()).isEqualTo(state.get(key).toString());
                successor |= atTransition;
            }
        }
    }

    @Test
    void reviewReadsTheLedgerWithoutSpendingAuthorityOrTouchingEvaluation() {
        Arm arm = arm("hf-temporal-review");
        HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        arm.drive(LEARNING);
        var before = arm.probedAssignments();
        var events = arm.store().worldAdaptationEvents(WORKSPACE, MODEL);
        var review = TemporalEvidenceReview.read(arm.store(), arm.knowledge(), WORKSPACE,
                MODEL, TemporalEvidenceReview.Mode.RECHECK_COVERAGE);
        assertThat(review.status()).as(review.reason()).isIn(TemporalEvidenceReview.Status.NO_CONTRAST,
                TemporalEvidenceReview.Status.UNRESOLVED);
        assertThat(review.suggestedAssignment()).isIn(LEARNING);
        assertThat(arm.probedAssignments()).isEqualTo(before);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, MODEL)).isEqualTo(events);
        var unknown = TemporalEvidenceReview.read(arm.store(), arm.knowledge(), WORKSPACE,
                "undeclared", TemporalEvidenceReview.Mode.RECHECK_COVERAGE);
        assertThat(unknown.status()).isEqualTo(TemporalEvidenceReview.Status.INCOMPLETE);
        assertThat(unknown.suggestedAssignment()).isNull();
    }

    @Test
    @DisplayName("the served lifecycle does nothing at all without the explicit research "
            + "enablement, and no request can switch it on")
    void theServedLifecycleIsInertWithoutTheEnablement() {
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        Arm arm = arm("hf-served-off");
        HypothesisFormationServedLifecycle.Report report =
                HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        assertThat(report.code()).isEqualTo(HypothesisFormationServedLifecycle.CODE_DISABLED);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, MODEL)).isEmpty();
        assertThat(arm.knowledge().cases(WORKSPACE)).isEmpty();
    }

    // ── 2. THE SERVED LIFECYCLE, END TO END, WITH A REAL PROCESS BOUNDARY ────

    @Test
    @DisplayName("the ordinary research-enabled boot declares the grammar, the scope and the prior "
            + "durably, prepares from the record alone, and a SEPARATE PROCESS that declares "
            + "NOTHING recovers the exact definition and scope, promotes the successor and scores "
            + "the untouched assignments without probing")
    void theServedLifecyclePreparesAndAColdProcessPromotesAndScores() throws Exception {
        Arm arm = arm("hf-served");

        HypothesisFormationServedLifecycle.Report first =
                HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        assertThat(first.code()).as("the boot ran: %s", first.reason())
                .isEqualTo(HypothesisFormationServedLifecycle.CODE_BOOTED);
        assertThat(first.grammarCode())
                .isEqualTo(HypothesisFormationGrammarDeclaration.CODE_RECOVERED);
        assertThat(first.scopeCode()).isEqualTo(HypothesisFormationServedScope.CODE_RECOVERED);
        assertThat(first.priorCode()).isEqualTo(HypothesisFormationServedPrior.CODE_RECOVERED);
        assertThat(first.policySource()).contains("prior");
        assertThat(first.rebuiltIds()).as("the serving policy carries the declared prior family")
                .isNotEmpty();
        assertThat(first.cycleCode())
                .as("no observation exists yet, so the cycle waits: %s", first.cycleReason())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle
                        .CODE_WAITING);

        // ── the durable declarations exist exactly once ───────────────────────
        assertThat(arm.ledgerKinds()).containsExactlyInAnyOrder(
                HypothesisFormationGrammarDeclaration.KIND,
                HypothesisFormationServedScope.KIND,
                HypothesisFormationServedPrior.KIND,
                HypothesisValidationScope.KIND);

        // ── the learning evidence, taken through the ordinary served route ────
        arm.drive(LEARNING);
        assertThat(arm.observedCorners()).doesNotContainAnyElementsOf(VALIDATION);

        HypothesisFormationServedLifecycle.Report second =
                HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        assertThat(second.cycleCode()).as("the cycle prepared: %s", second.cycleReason())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle
                        .CODE_PREPARED);
        assertThat(second.commitmentId()).isNotBlank();
        assertThat(second.cycleCode()).isNotEqualTo(
                io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle.CODE_PROMOTED);
        assertThat(arm.observedCorners())
                .as("the commitment precedes the validation observations")
                .doesNotContainAnyElementsOf(VALIDATION);
        assertThat(arm.ledgerKinds()).contains(HypothesisFormationChain.KIND_COMMITMENT);

        // ── the validation evidence, taken afterwards through the served route ─
        arm.driveUntilObserved(VALIDATION);
        assertThat(arm.observedCorners())
                .as("the validation evidence is in the durable record after the commitment")
                .containsAll(VALIDATION);
        assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);

        // ── THE PROCESS BOUNDARY: no declaration is handed to the child ───────
        arm.close();
        Path out = directory.resolve("served-cold-start.json");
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
        command.add(HypothesisFormationServedColdStartMain.class.getName());
        command.add(arm.database.toString());
        command.add(MODEL);
        command.add(out.toString());
        command.add(String.join(";", List.of(P1, P8)));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String log = new String(process.getInputStream().readAllBytes());
        int status = process.waitFor();
        assertThat(status).as("the cold-start process exited cleanly; its output was:%n%s", log)
                .isZero();

        String evidence = System.getenv("CRJ01_HF_SERVED_EVIDENCE_PATH");
        if (evidence != null && !evidence.isBlank()) {
            Path target = Path.of(evidence);
            Files.createDirectories(target);
            Files.copy(out, target.resolve("served-cold-start-process.json"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(target.resolve("served-cold-start-process.log"), log);
        }

        JsonNode document = new ObjectMapper().readTree(out.toFile());
        assertThat(document.get("boot_code").asText())
                .isEqualTo(HypothesisFormationServedLifecycle.CODE_BOOTED);
        assertThat(document.get("grammar_code").asText())
                .as("the grammar was recovered from the record, not declared to the process")
                .isEqualTo(HypothesisFormationGrammarDeclaration.CODE_RECOVERED);
        assertThat(document.get("scope_code").asText())
                .isEqualTo(HypothesisFormationServedScope.CODE_RECOVERED);
        assertThat(document.get("prior_code").asText())
                .isEqualTo(HypothesisFormationServedPrior.CODE_RECOVERED);
        assertThat(document.get("cycle_code").asText())
                .as("the resuming cycle promoted: %s", document.get("cycle_reason").asText())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle
                        .CODE_PROMOTED);
        assertThat(document.get("successor_version").asText()).isNotBlank();
        assertThat(document.get("active_family").asText()).contains("+generated-1");
        assertThat(document.get("rebuilt_candidate_ids")).isNotEmpty();

        // ── the separate reports of what the scoring touched ──────────────────
        assertThat(document.get("probe_attempts").asInt())
                .as("the cold process asked the world NOTHING")
                .isZero();
        assertThat(document.get("probes_after").asInt())
                .as("scoring wrote no probe")
                .isEqualTo(document.get("probes_before").asInt());
        assertThat(document.get("probe_proposals_after").asInt())
                .isEqualTo(document.get("probe_proposals_before").asInt());
        assertThat(document.get("observations_after").asInt())
                .as("scoring took no observation")
                .isEqualTo(document.get("observations_before").asInt());
        assertThat(document.get("cases_after").asInt())
                .isEqualTo(document.get("cases_before").asInt());
        assertThat(document.get("revisions_after").asInt())
                .as("scoring wrote no version")
                .isEqualTo(document.get("revisions_before").asInt());
        assertThat(document.get("ledger_after").asInt())
                .as("scoring wrote no ledger row")
                .isEqualTo(document.get("ledger_before").asInt());
        assertThat(document.get("predictions_after").asInt())
                .as("the prediction audit carries the two scored assignments")
                .isEqualTo(document.get("predictions_before").asInt() + 2);

        JsonNode scored = document.get("scored");
        assertThat(scored).hasSize(2);
        Map<String, String> answers = new LinkedHashMap<>();
        for (JsonNode entry : scored) {
            answers.put(entry.get("assignment").asText(), entry.get("prediction").asText());
        }
        assertThat(answers).containsKeys(P1, P8);
        for (Map.Entry<String, String> answer : answers.entrySet()) {
            String value = answer.getValue();
            if ("abstained".equals(value) || "insufficient".equals(value) || "none".equals(value)) {
                continue;
            }
            boolean truth = Boolean.TRUE.equals(world.ruleFirst().get(answer.getKey()));
            assertThat(Boolean.parseBoolean(value))
                    .as("the cold-start answer at %s is not INCORRECT", answer.getKey())
                    .isEqualTo(truth);
        }
    }

    // ── 3. THE DECLARATION THAT DISAGREES WITH THE RECORD ────────────────────

    @Test
    @DisplayName("a server-side declaration that disagrees with the durable one is REFUSED: the "
            + "definition and the scope of the search may not change under a record that was made "
            + "under another one")
    void aDeclarationThatDisagreesWithTheRecordIsRefused() {
        Arm arm = arm("hf-served-mismatch");
        HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        int rowsBefore = arm.store().worldAdaptationEvents(WORKSPACE, MODEL).size();

        System.setProperty(HypothesisFormationGrammarDeclaration.PROPERTY,
                "variables=alpha,beta,gamma;outcome=beacon;maxTerms=3;maxLiterals=3;prefix=g-");
        HypothesisFormationServedLifecycle.Report report =
                HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        assertThat(report.code()).isEqualTo(HypothesisFormationServedLifecycle.CODE_NO_DECLARATION);
        assertThat(report.grammarCode())
                .isEqualTo(HypothesisFormationGrammarDeclaration.CODE_MISMATCHED);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, MODEL))
                .as("a refused declaration writes nothing")
                .hasSize(rowsBefore);
    }

    // ── 4. DEFECTIVE AND MISSING DURABLE STATE ───────────────────────────────

    @Test
    @DisplayName("a durable declaration that cannot be read back, and two durable declarations "
            + "that are not the same definition, are DEFECTIVE state and the cycle refuses them")
    void defectiveDurableStateIsRefused() {
        Arm arm = arm("hf-served-defective");
        HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        int rowsBefore = arm.store().worldAdaptationEvents(WORKSPACE, MODEL).size();

        // A second durable grammar declaration that is NOT the same definition.
        arm.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                "wa-" + MODEL + "-hfg-second", WORKSPACE, MODEL,
                arm.store().nextSequence(ActiveDiscovery.SEQUENCE), "", "", "", "", "",
                HypothesisFormationGrammarDeclaration.KIND, "", "", "", "", "", "",
                "variables=alpha,beta;outcome=beacon;maxTerms=1;maxLiterals=1;prefix=x-",
                "a second definition", "a test", "a test", "2026-12-06T00:00:00Z"));

        HypothesisFormationServedLifecycle.Report report =
                HypothesisFormationServedLifecycle.boot(arm.service(), arm.workbench());
        assertThat(report.code()).isEqualTo(HypothesisFormationServedLifecycle.CODE_NO_DECLARATION);
        assertThat(report.grammarCode())
                .isEqualTo(HypothesisFormationGrammarDeclaration.CODE_DEFECTIVE);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, MODEL))
                .as("a defective record is not repaired by rewriting it")
                .hasSize(rowsBefore + 1);
    }

    @Test
    @DisplayName("an unreadable durable scope is DEFECTIVE state; a process that declares nothing "
            + "and finds nothing writes nothing at all")
    void missingAndUnreadableDurableStateIsRefused() {
        Arm missing = arm("hf-served-missing");
        System.clearProperty(HypothesisFormationGrammarDeclaration.PROPERTY);
        System.clearProperty(HypothesisFormationServedScope.PROPERTY);
        System.clearProperty(HypothesisFormationServedPrior.PROPERTY);
        HypothesisFormationServedLifecycle.Report report =
                HypothesisFormationServedLifecycle.boot(missing.service(), missing.workbench());
        assertThat(report.code()).isEqualTo(HypothesisFormationServedLifecycle.CODE_NO_DECLARATION);
        assertThat(report.grammarCode())
                .isEqualTo(HypothesisFormationGrammarDeclaration.CODE_ABSENT);
        assertThat(missing.store().worldAdaptationEvents(WORKSPACE, MODEL)).isEmpty();

        System.setProperty(HypothesisFormationGrammarDeclaration.PROPERTY, GRAMMAR);
        System.setProperty(HypothesisFormationServedScope.PROPERTY, SCOPE);
        System.setProperty(HypothesisFormationServedPrior.PROPERTY, priorDeclaration());
        Arm unreadable = arm("hf-served-unreadable");
        HypothesisFormationServedLifecycle.boot(unreadable.service(), unreadable.workbench());
        int rowsBefore = unreadable.store().worldAdaptationEvents(WORKSPACE, MODEL).size();
        unreadable.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                "wa-" + MODEL + "-hfss-second", WORKSPACE, MODEL,
                unreadable.store().nextSequence(ActiveDiscovery.SEQUENCE), "", "", "", "", "",
                HypothesisFormationServedScope.KIND, "", "", "", "", "", "",
                "held=;reserved=;budget=zero", "an unreadable scope", "a test", "a test",
                "2026-12-06T00:00:00Z"));
        HypothesisFormationServedLifecycle.Report second =
                HypothesisFormationServedLifecycle.boot(unreadable.service(), unreadable.workbench());
        assertThat(second.code())
                .isEqualTo(HypothesisFormationServedLifecycle.CODE_NO_DECLARATION);
        assertThat(second.scopeCode()).isEqualTo(HypothesisFormationServedScope.CODE_DEFECTIVE);
        assertThat(unreadable.store().worldAdaptationEvents(WORKSPACE, MODEL))
                .hasSize(rowsBefore + 1);
    }

    // ── THE ARM ──────────────────────────────────────────────────────────────

    private Arm arm(String name) {
        Arm arm = new Arm(directory.resolve(name + ".sqlite"));
        arms.add(arm);
        return arm;
    }

    /**
     * One arm: the frozen world and the laboratory wiring over a private database.
     *
     * <p><b>No policy is assembled here.</b> The serving policy is put in force by the
     * application's own lifecycle, from the durable record.</p>
     */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.Instrument world;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database) {
            this(database, new HfFixture.World2(HypothesisFormationServedCycleTest.this.world),
                    new HfIndependentWitness(HypothesisFormationServedCycleTest.this.world.ruleFirst()));
        }

        Arm(Path database, HfFixture.Instrument instrument,
            io.matrix.knowledge.standing.OccurrenceWitness witness) {
            this.database = database;
            this.world = instrument;
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(witness,
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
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

        /**
         * Asks for the validation assignments until the record carries them.
         *
         * <p>One request does not guarantee an observation at the assignment it names: the
         * kernel's own acquisition may spend the request's probe on an authorised discrimination
         * of an earlier discrepancy instead. That is the existing mechanism, not a defect here;
         * the requests are repeated until the record holds the evidence the cycle needs.</p>
         */
        void driveUntilObserved(List<String> assignments) {
            for (int round = 0; round < 12; round++) {
                Set<String> observed = observedCorners();
                List<String> missing = new ArrayList<>();
                for (String assignment : assignments) {
                    if (!observed.contains(assignment)) {
                        missing.add(assignment);
                    }
                }
                if (missing.isEmpty()) {
                    return;
                }
                drive(missing);
            }
        }

        Set<String> observedCorners() {
            Set<String> out = new java.util.LinkedHashSet<>();
            for (io.matrix.knowledge.Case c : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(c.conditions(),
                        Set.copyOf(HypothesisFormationServedCycleTest.this.world.variables()))
                        .key());
            }
            return out;
        }

        List<String> probedAssignments() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getKey());
            }
            return out;
        }

        List<String> ledgerKinds() {
            List<String> out = new ArrayList<>();
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, MODEL)) {
                out.add(event.kind());
            }
            return out;
        }

        CognitiveService service() {
            return service;
        }

        KnowledgeWorkbench workbench() {
            return workbench;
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
