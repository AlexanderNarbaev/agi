package io.matrix.cognitive;

import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.FamilyVerdictReader;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the EXACT VERDICT SUPPORT.
 *
 * <p>A verdict is a claim that the family is excluded BY ITS OWN EVIDENCE. The writer records the
 * exact acts of observing the exclusion rests on — occurrence, case and assignment — and this
 * reader revalidates every one of them: the occurrence must be in the record, it must stand
 * ADMITTED now, its case must be the recorded case, that case must be the recorded assignment, and
 * its environment, epoch and revision lineage must still apply to the claim made now.</p>
 *
 * <p><b>The counterexample this closes</b> was measured on the previous tree and is preserved in
 * {@code /commission/evidence/stage2-packaged-bridge/} (the {@code MEASURED LIMIT} case of the
 * earlier run of this class): a verdict naming an unverified act passed whenever an UNRELATED
 * admitted observation shared the model context. It is the second test below.</p>
 *
 * <p>The same decision is used by the preparation path and by the prediction path: both read
 * through {@link FamilyVerdictReader#read}.</p>
 */
class HypothesisFormationVerdictApplicabilityTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String FAMILY = "hf-fam-exc-v1";
    private static final String MODEL = "hf-model." + FAMILY;
    private static final String SUCCESSOR_FAMILY = "hf-fam-exc-v1+generated-1";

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
    }

    @AfterEach
    void tearDown() {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
    }

    // ── 1. THE POSITIVE CASE: the exact support is recorded and revalidated ──

    @Test
    @DisplayName("the writer records the EXACT acts the exclusion rests on, and the reader "
            + "revalidates each of them — occurrence, case, assignment, standing, environment, "
            + "epoch and revision lineage")
    void theMechanismRecordsTheExactSupportAndTheReaderRevalidatesIt() {
        Arm arm = arm("hf-verdict-exact-support");
        arm.drive(LEARNING);

        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, MODEL);
        WorldAdaptationEvent verdict = arm.verdict();
        assertThat(verdict).isNotNull();

        List<FamilyVerdictReader.Support> recorded = FamilyVerdictReader.parseSupport(verdict.state());
        assertThat(recorded).as("the verdict records its support: '%s'", verdict.state())
                .isNotNull()
                .isNotEmpty();
        assertThat(verdict.observationId())
                .as("the row's own occurrence field is the primary act of the exclusion")
                .isEqualTo(recorded.get(0).occurrenceId());
        assertThat(verdict.caseId()).isEqualTo(recorded.get(0).caseId());

        FamilyVerdictReader.Reading reading = FamilyVerdictReader.read(arm.store(), arm.knowledge(),
                WORKSPACE, MODEL, active.environmentId(), active.epoch(), variables());
        assertThat(reading.present()).as("the verdict applies: %s", reading.reason()).isTrue();
        assertThat(reading.code()).isEqualTo(FamilyVerdictReader.CODE_APPLICABLE);
        assertThat(reading.verdict().admittedOccurrenceIds())
                .as("the support is EXACTLY the recorded acts, in record order")
                .containsExactlyElementsOf(recorded.stream()
                        .map(FamilyVerdictReader.Support::occurrenceId).toList());
        for (FamilyVerdictReader.Support entry : recorded) {
            assertThat(arm.knowledge().standingOf(WORKSPACE, entry.occurrenceId()))
                    .as("the act %s stands ADMITTED", entry.occurrenceId())
                    .isEqualTo(io.matrix.knowledge.standing.OccurrenceStanding.ADMITTED);
        }
    }

    // ── 2. THE PRESERVED COUNTEREXAMPLE ─────────────────────────────────────

    @Test
    @DisplayName("an UNRELATED admitted act in the same context does not substitute for the "
            + "recorded support: a verdict naming an act that does not stand is refused, and so is "
            + "one that names the wrong case or the wrong assignment")
    void anUnrelatedAdmittedActDoesNotSubstituteForTheRecordedSupport() {
        Arm arm = arm("hf-verdict-unrelated-act");
        arm.drive(LEARNING);
        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, MODEL);
        WorldAdaptationEvent original = arm.verdict();
        List<FamilyVerdictReader.Support> recorded =
                FamilyVerdictReader.parseSupport(original.state());
        assertThat(recorded).isNotNull();
        FamilyVerdictReader.Support real = recorded.get(0);

        // (a) an act that is not in the record at all, while other admitted acts exist
        arm.writeVerdict(active.environmentId(), active.epoch(), active.version(),
                "the family is refuted by the act occ-not-admitted-at-all",
                P8, "occ-not-admitted-at-all", "case-not-admitted-at-all",
                FamilyVerdictReader.supportPayload(List.of(new FamilyVerdictReader.Support(
                        "occ-not-admitted-at-all", "case-not-admitted-at-all", P8))));
        FamilyVerdictReader.Reading unrelated = FamilyVerdictReader.read(arm.store(),
                arm.knowledge(), WORKSPACE, MODEL, active.environmentId(), active.epoch(),
                variables());
        assertThat(unrelated.present())
                .as("the counterexample is closed: %s", unrelated.reason()).isFalse();
        assertThat(unrelated.code()).isEqualTo(FamilyVerdictReader.CODE_UNSUPPORTED);

        // (b) a REAL admitted act, but the recorded case is not the case it observed
        arm.writeVerdict(active.environmentId(), active.epoch(), active.version(),
                "the family is refuted", real.assignmentKey(), real.occurrenceId(),
                "case-that-is-not-the-one", FamilyVerdictReader.supportPayload(List.of(
                        new FamilyVerdictReader.Support(real.occurrenceId(),
                                "case-that-is-not-the-one", real.assignmentKey()))));
        FamilyVerdictReader.Reading wrongCase = FamilyVerdictReader.read(arm.store(),
                arm.knowledge(), WORKSPACE, MODEL, active.environmentId(), active.epoch(),
                variables());
        assertThat(wrongCase.present()).isFalse();
        assertThat(wrongCase.code()).isEqualTo(FamilyVerdictReader.CODE_UNSUPPORTED);

        // (c) a REAL admitted act and its REAL case, but the recorded assignment is another one
        arm.writeVerdict(active.environmentId(), active.epoch(), active.version(),
                "the family is refuted", P8, real.occurrenceId(), real.caseId(),
                FamilyVerdictReader.supportPayload(List.of(new FamilyVerdictReader.Support(
                        real.occurrenceId(), real.caseId(), P8))));
        FamilyVerdictReader.Reading wrongAssignment = FamilyVerdictReader.read(arm.store(),
                arm.knowledge(), WORKSPACE, MODEL, active.environmentId(), active.epoch(),
                variables());
        assertThat(wrongAssignment.present()).isFalse();
        assertThat(wrongAssignment.code()).isEqualTo(FamilyVerdictReader.CODE_UNSUPPORTED);
    }

    // ── 3. THE WRONG CONTEXT ────────────────────────────────────────────────

    @Test
    @DisplayName("a verdict of another epoch, another model version, another environment, or with "
            + "no words, does not apply")
    void aVerdictOfAnotherContextIsHistory() {
        Arm arm = arm("hf-verdict-context");
        arm.drive(LEARNING);
        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, MODEL);
        WorldAdaptationEvent verdict = arm.verdict();
        List<FamilyVerdictReader.Support> recorded =
                FamilyVerdictReader.parseSupport(verdict.state());
        String support = FamilyVerdictReader.supportPayload(recorded);

        // another EPOCH
        FamilyVerdictReader.Reading otherEpoch = FamilyVerdictReader.read(arm.store(),
                arm.knowledge(), WORKSPACE, MODEL, active.environmentId(), "e-not-this-one",
                variables());
        assertThat(otherEpoch.present()).isFalse();
        assertThat(otherEpoch.code()).isEqualTo(FamilyVerdictReader.CODE_SUPERSEDED);

        // another ENVIRONMENT: the recorded acts no longer apply to the claim made now
        FamilyVerdictReader.Reading otherEnvironment = FamilyVerdictReader.read(arm.store(),
                arm.knowledge(), WORKSPACE, MODEL, "an-environment-that-is-not-this-one",
                active.epoch(), variables());
        assertThat(otherEnvironment.present()).isFalse();
        assertThat(otherEnvironment.code()).isEqualTo(FamilyVerdictReader.CODE_UNSUPPORTED);

        // another MODEL VERSION
        arm.writeVerdict(active.environmentId(), active.epoch(), "v-not-this-one",
                "the family is refuted", verdict.assignmentKey(), recorded.get(0).occurrenceId(),
                recorded.get(0).caseId(), support);
        FamilyVerdictReader.Reading otherVersion = FamilyVerdictReader.read(arm.store(),
                arm.knowledge(), WORKSPACE, MODEL, active.environmentId(), active.epoch(),
                variables());
        assertThat(otherVersion.present()).isFalse();
        assertThat(otherVersion.code()).isEqualTo(FamilyVerdictReader.CODE_SUPERSEDED);

        // a verdict with NO WORDS
        arm.writeVerdict(active.environmentId(), active.epoch(), active.version(), "",
                verdict.assignmentKey(), recorded.get(0).occurrenceId(), recorded.get(0).caseId(),
                support);
        FamilyVerdictReader.Reading noWords = FamilyVerdictReader.read(arm.store(), arm.knowledge(),
                WORKSPACE, MODEL, active.environmentId(), active.epoch(), variables());
        assertThat(noWords.present()).isFalse();
        assertThat(noWords.code()).isEqualTo(FamilyVerdictReader.CODE_UNSUPPORTED);
    }

    // ── 4. THE REPLAY ───────────────────────────────────────────────────────

    @Test
    @DisplayName("a verdict that has already been answered is not replayed: once a validated "
            + "successor is in force the refuted prior is history, and reading it again says so")
    void aVerdictThatHasAlreadyBeenAnsweredIsNotReplayed() {
        Arm arm = arm("hf-verdict-replay");
        arm.drive(LEARNING);
        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, MODEL);
        assertThat(FamilyVerdictReader.read(arm.store(), arm.knowledge(), WORKSPACE, MODEL,
                active.environmentId(), active.epoch(), variables()).present())
                .as("before the answer the verdict applies")
                .isTrue();

        arm.answer(active);
        FamilyVerdictReader.Reading first = FamilyVerdictReader.read(arm.store(), arm.knowledge(),
                WORKSPACE, MODEL, active.environmentId(), active.epoch(), variables());
        assertThat(first.present()).isFalse();
        assertThat(first.code()).isEqualTo(FamilyVerdictReader.CODE_SUPERSEDED);
        FamilyVerdictReader.Reading second = FamilyVerdictReader.read(arm.store(), arm.knowledge(),
                WORKSPACE, MODEL, active.environmentId(), active.epoch(), variables());
        assertThat(second.code())
                .as("the replay of the same verdict answers exactly as the first read did")
                .isEqualTo(first.code());
    }

    // ── 5. THE LEGACY ROW ───────────────────────────────────────────────────

    @Test
    @DisplayName("a LEGACY verdict row — one written before the acts were bound to the verdict — "
            + "stays readable as history and authorises NO construction")
    void aLegacyVerdictRowAuthorisesNothing() {
        Arm arm = arm("hf-verdict-legacy");
        arm.drive(LEARNING);
        WorldModelRevision active = arm.store().activeWorldModelRevision(WORKSPACE, MODEL);
        WorldAdaptationEvent verdict = arm.verdict();

        // The same verdict, written the way the record used to write it: no support payload.
        arm.writeVerdict(active.environmentId(), active.epoch(), active.version(), verdict.reason(),
                verdict.assignmentKey(), "", "", "");
        FamilyVerdictReader.Reading legacy = FamilyVerdictReader.read(arm.store(), arm.knowledge(),
                WORKSPACE, MODEL, active.environmentId(), active.epoch(), variables());
        assertThat(legacy.present()).isFalse();
        assertThat(legacy.code()).isEqualTo(FamilyVerdictReader.CODE_LEGACY);

        // … and the PREPARATION path refuses it with the reader's own code.
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
        HypothesisFormationChain.Preparation preparation = HypothesisFormationChain.prepare(
                arm.request("ep-legacy"));
        assertThat(preparation.prepared()).isFalse();
        assertThat(preparation.code()).isEqualTo(FamilyVerdictReader.CODE_LEGACY);
        assertThat(arm.store().worldAdaptationEvents(WORKSPACE, MODEL))
                .as("a legacy verdict writes no commitment")
                .noneMatch(event -> HypothesisFormationChain.KIND_COMMITMENT.equals(event.kind()));
    }

    // ── 6. THE ABSENT VERDICT ───────────────────────────────────────────────

    @Test
    @DisplayName("a model with no verdict in its ledger has NO verdict: the reader does not invent one")
    void aModelWithoutAVerdictHasNone() {
        Arm arm = arm("hf-verdict-absent");
        FamilyVerdictReader.Reading reading = FamilyVerdictReader.read(arm.store(), arm.knowledge(),
                WORKSPACE, MODEL, "", "", variables());
        assertThat(reading.present()).isFalse();
        assertThat(reading.code()).isEqualTo(FamilyVerdictReader.CODE_ABSENT);
    }

    private Set<String> variables() {
        return new LinkedHashSet<>(List.of("alpha", "beta", "gamma"));
    }

    // ── THE ARM ──────────────────────────────────────────────────────────────

    private Arm arm(String name) {
        Arm arm = new Arm(directory.resolve(name + ".sqlite"));
        arms.add(arm);
        return arm;
    }

    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World2 world;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database) {
            this.database = database;
            this.world = new HfFixture.World2(HypothesisFormationVerdictApplicabilityTest.this.world);
            String assumptions = "the family " + FAMILY + " is the learner's PRIOR";
            String scope = "the domain of the world";
            HypothesisSpace space = HfFixture.family(FAMILY);
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(MODEL, FAMILY, "v1", space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(MODEL, FAMILY, "v1", space,
                    assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(
                            HypothesisFormationVerdictApplicabilityTest.this.world.ruleFirst()),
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

        WorldAdaptationEvent verdict() {
            WorldAdaptationEvent last = null;
            for (WorldAdaptationEvent event : store().worldAdaptationEvents(WORKSPACE, MODEL)) {
                if (WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(event.kind())) {
                    last = event;
                }
            }
            return last;
        }

        /** Writes another verdict row that NAMES the acts it claims to rest on. */
        void writeVerdict(String environmentId, String epoch, String modelVersion, String reason,
                          String assignmentKey, String observationId, String caseId, String state) {
            store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                    "wa-" + MODEL + "-verdict-" + store().nextSequence(ActiveDiscovery.SEQUENCE),
                    WORKSPACE, MODEL, store().nextSequence(ActiveDiscovery.SEQUENCE),
                    environmentId, epoch, "", "", "", WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION,
                    assignmentKey, "", "", observationId, caseId, modelVersion, state,
                    reason, "a verdict written by this test",
                    "the domain of the world", INSTANT));
        }

        /** Puts a validated successor in force: the verdict has been ANSWERED. */
        void answer(WorldModelRevision active) {
            store().recordWorldModelRevision(new WorldModelRevision(MODEL, "v-answered",
                    WORKSPACE, "ep-answered", store().nextSequence(ActiveDiscovery.SEQUENCE),
                    active.environmentId(), active.epoch(), SUCCESSOR_FAMILY, "v1",
                    active.version(), active.survivingHypothesisIds(), active.survivorCount(),
                    active.priorSurvivingCount(), "", "", "", HypothesisSuccessorActivation.DISPOSITION,
                    "the model was answered by a promoted successor", active.assumptions(),
                    active.scope(), WorldModelRevision.STATE_ACTIVE, INSTANT));
        }

        HypothesisFormationChain.Request request(String episodeId) {
            return new HypothesisFormationChain.Request(store(), knowledge(), WORKSPACE, MODEL,
                    new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-"),
                    LEARNING, VALIDATION, RESERVED, HfFixture.family(FAMILY).candidates(),
                    SUCCESSOR_FAMILY, "v1", 8, episodeId, INSTANT);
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
