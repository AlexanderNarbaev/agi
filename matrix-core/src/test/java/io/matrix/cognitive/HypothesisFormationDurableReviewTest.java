package io.matrix.cognitive;

import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.ObservationOccurrence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the P3 DURABLE EVIDENCE REVIEW.
 *
 * <p>Acceptance remains open on the validation commitment reader and on the occurrence binding.
 * This file inspects the ACTUAL durable identifiers of an act of observing, so that the reader's
 * claims are checked against what the record really carries rather than against what it was
 * assumed to carry.</p>
 */
class HypothesisFormationDurableReviewTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String EXCLUDED = "hf-fam-exc-v1";
    private static final String P1 = "alpha=0,beta=0,gamma=0";
    private static final String P2 = "alpha=0,beta=0,gamma=1";
    private static final String P3 = "alpha=0,beta=1,gamma=0";
    private static final String P4 = "alpha=0,beta=1,gamma=1";
    private static final String P5 = "alpha=1,beta=0,gamma=0";
    private static final String P6 = "alpha=1,beta=0,gamma=1";
    private static final String P7 = "alpha=1,beta=1,gamma=0";
    private static final String P8 = "alpha=1,beta=1,gamma=1";
    private static final Set<String> RESERVED = Set.of(P1, P8);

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

    @Test
    @DisplayName("INSPECTION: what the durable record actually carries for one act of observing, "
            + "and for a REPEATED act of the same case")
    void theActualDurableIdentifiersOfAnActOfObserving() {
        Arm arm = arm("hf-durable-review");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        // The SAME assignment, observed again: the world answers the same value, so the CANONICAL
        // CASE is the same row and only the ACT differs.
        arm.drive(P2);

        StringBuilder report = new StringBuilder();
        report.append("=== OCCURRENCES (knowledge store) ===\n");
        for (ObservationOccurrence occurrence : arm.knowledge().occurrences(WORKSPACE)) {
            report.append("id=").append(occurrence.id())
                    .append(" case=").append(occurrence.caseId())
                    .append(" episode=").append(occurrence.episodeId())
                    .append(" signal=").append(occurrence.signalId())
                    .append(" source=").append(occurrence.sourceId())
                    .append(" evidence=").append(occurrence.evidenceId())
                    .append(" at=").append(occurrence.observedAt())
                    .append(" standing=").append(arm.knowledge().standingOf(WORKSPACE, occurrence.id()))
                    .append('\n');
        }
        report.append("=== LEDGER OBSERVATION EVENTS (cognitive store) ===\n");
        for (WorldAdaptationEvent event : arm.store().worldAdaptationEvents(WORKSPACE, arm.modelId)) {
            if (!WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())) {
                continue;
            }
            report.append("id=").append(event.id())
                    .append(" seq=").append(event.sequence())
                    .append(" assignment=").append(event.assignmentKey())
                    .append(" observationId=").append(event.observationId())
                    .append(" caseId=").append(event.caseId())
                    .append(" boundary=").append(event.epochBoundarySequence())
                    .append(" at=").append(event.recordedAt())
                    .append('\n');
        }
        System.err.println(report);

        // The premise of the repeated-case scenario: TWO acts of observing share ONE canonical
        // case, because the world answered the same value at the same assignment twice.
        List<String> caseIds = new ArrayList<>();
        for (ObservationOccurrence occurrence : arm.knowledge().occurrences(WORKSPACE)) {
            if (!caseIds.contains(occurrence.caseId())) {
                caseIds.add(occurrence.caseId());
            }
        }
        boolean repeated = false;
        for (String caseId : caseIds) {
            if (arm.knowledge().occurrencesOfCase(WORKSPACE, caseId).size() > 1) {
                repeated = true;
            }
        }
        assertThat(repeated)
                .as("at least one canonical case carries two acts of observing")
                .isTrue();
    }

    // ── 1. THE OLD, COMMA-SEPARATED ENCODING ────────────────────────────────

    /**
     * A commitment written by aeb59c4c, in the EXACT old grammar, over a retained multi-assignment
     * commitment: the pairs are the ones the retained controls rows record for the frozen arm C
     * candidates at the two validation assignments. The old grammar joins entries with ',' and an
     * assignment key itself contains ',', so the row cannot be read back unambiguously — and the
     * reader must say so instead of guessing.
     */
    private static final String RETAINED_OLD_PAYLOAD =
            "candidates=g-10101010|g-10101111|g-00101111;commit="
                    + "alpha=1,beta=0,gamma=1:g-10101010=0,"
                    + "alpha=1,beta=0,gamma=1:g-10101111=1,"
                    + "alpha=1,beta=0,gamma=1:g-00101111=1,"
                    + "alpha=1,beta=1,gamma=0:g-10101010=1,"
                    + "alpha=1,beta=1,gamma=0:g-10101111=1,"
                    + "alpha=1,beta=1,gamma=0:g-00101111=1";

    @Test
    @DisplayName("READER: the retained comma-separated commitment is RECOVERED — both "
            + "assignments and all six committed bits — while an incomplete or malformed row is "
            + "refused rather than guessed")
    void theRetainedCommaSeparatedCommitmentIsRecovered() {
        io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.Committed legacy =
                io.matrix.cognitive.hypothesis.HypothesisValidationRequirement
                        .parse(RETAINED_OLD_PAYLOAD);
        assertThat(legacy)
                .as("the retained encoding is recoverable: every pair ends with "
                        + "':<committedCandidateId>=<0|1>' and an assignment key never contains "
                        + "':'")
                .isNotNull();
        assertThat(legacy.candidateIds())
                .containsExactly("g-10101010", "g-10101111", "g-00101111");
        assertThat(legacy.assignments())
                .as("BOTH assignments are recovered")
                .containsExactly("alpha=1,beta=0,gamma=1", "alpha=1,beta=1,gamma=0");
        // ALL SIX bits are recovered.
        assertThat(legacy.prediction("alpha=1,beta=0,gamma=1", "g-10101010")).isFalse();
        assertThat(legacy.prediction("alpha=1,beta=0,gamma=1", "g-10101111")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=0,gamma=1", "g-00101111")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=1,gamma=0", "g-10101010")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=1,gamma=0", "g-10101111")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=1,gamma=0", "g-00101111")).isTrue();

        // The new encoding reads identically.
        String strict = "candidates=g-10101010|g-10101111;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0;alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1;alpha=1,beta=1,gamma=0:g-10101111=1";
        io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.Committed read =
                io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.parse(strict);
        assertThat(read).isNotNull();
        assertThat(read.candidateIds()).containsExactly("g-10101010", "g-10101111");
        assertThat(read.assignments())
                .containsExactly("alpha=1,beta=0,gamma=1", "alpha=1,beta=1,gamma=0");
        assertThat(read.prediction("alpha=1,beta=0,gamma=1", "g-10101010")).isFalse();
        assertThat(read.prediction("alpha=1,beta=1,gamma=0", "g-10101111")).isTrue();

        // Incomplete: one committed pair is missing — refused, not guessed.
        String incomplete = "candidates=g-10101010|g-10101111;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0;alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1";
        assertThat(io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.parse(incomplete))
                .as("an incomplete commitment is refused")
                .isNull();

        // Malformed: text that ends no committed pair — refused.
        String malformed = "candidates=g-10101010|g-10101111;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0;alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1;alpha=1,beta=1,gamma=0:g-10101111=1;trailing";
        assertThat(io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.parse(malformed))
                .as("text that ends no committed pair is refused")
                .isNull();
        assertThat(io.matrix.cognitive.hypothesis.HypothesisValidationRequirement
                .parse("candidates=g-10101010")).isNull();
    }

    // ── 2. THE COMMITTED PREDICTION BITS ────────────────────────────────────

    @Test
    @DisplayName("BITS: a promoted candidate whose prediction at a committed assignment differs "
            + "from the COMMITTED bit is refused, even though it carries a committed candidate id "
            + "and agrees with the validation observation")
    void changedPredictionsUnderTheSameCandidateIdAreRefused() {
        Arm arm = arm("hf-durable-bits");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        List<io.matrix.cognitive.microworld.RuleHypothesis> committed =
                HfFixture.family(EXCLUDED).candidates();
        io.matrix.cognitive.hypothesis.HypothesisValidationCommitment.commit(arm.store(), WORKSPACE,
                arm.modelId, committed, List.of(P6, P7), "ep-bits", "2026-12-06T00:00:00Z");
        driveUntilObserved(arm, List.of(P6, P7));

        // A candidate that carries a COMMITTED identifier but a different truth table, chosen so
        // that it agrees with what the world answered at the validation assignments.
        io.matrix.cognitive.microworld.RuleHypothesis forged = forgedToMatchTheWorld(arm, committed);
        HypothesisSpace space = new HypothesisSpace(grammar().variables(), List.of(forged));
        HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                arm.store(), arm.knowledge(), WORKSPACE, arm.modelId,
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId),
                EXCLUDED + "+generated-1", "v1", space, List.of(forged), RESERVED,
                "an assumption", "a scope", "a provenance", "ep-bits-activation",
                "2026-12-06T00:00:00Z", List.of());
        assertThat(decision.activated()).isFalse();
        assertThat(decision.code())
                .as("the promoted candidate's prediction is not the prediction that was "
                        + "committed: %s", decision.reason())
                .isEqualTo(io.matrix.cognitive.hypothesis.HypothesisValidationRequirement
                        .CODE_WRONG_SCOPE);
    }

    /**
     * A candidate that carries the identifier of a committed candidate and whose table agrees with
     * the world's own answers at the validation assignments — so that no observation refutes it —
     * but whose predictions are therefore NOT the committed ones.
     */
    private io.matrix.cognitive.microworld.RuleHypothesis forgedToMatchTheWorld(
            Arm arm, List<io.matrix.cognitive.microworld.RuleHypothesis> committed) {
        // A committed candidate whose COMMITTED prediction differs from what the world answers at
        // a validation assignment, so that rewriting the table to the world's answers necessarily
        // changes a committed prediction.
        io.matrix.cognitive.microworld.RuleHypothesis base = null;
        for (io.matrix.cognitive.microworld.RuleHypothesis candidate : committed) {
            for (String key : List.of(P6, P7)) {
                if (!Boolean.valueOf(world.ruleFirst().get(key))
                        .equals(candidate.truthTable().get(key))) {
                    base = candidate;
                }
            }
            if (base != null) {
                break;
            }
        }
        assertThat(base).as("a committed candidate whose committed prediction differs from the "
                + "world's answer at a validation assignment").isNotNull();
        java.util.Map<String, Boolean> table = new java.util.LinkedHashMap<>(base.truthTable());
        for (String key : List.of(P6, P7)) {
            table.put(key, world.ruleFirst().get(key));
        }
        return new io.matrix.cognitive.microworld.RuleHypothesis(base.id(), base.statement(), table,
                0, 0);
    }

    // ── 3. THE EXACT ACT ────────────────────────────────────────────────────

    @Test
    @DisplayName("ACT BINDING: the writer persists the exact occurrence identity on the "
            + "adaptation row, and the reader binds an occurrence to its OWN act — a later act "
            + "sharing the canonical case cannot make an earlier one count as fresh")
    void postCommitOrderingIsBoundToTheExactAct() {
        Arm arm = arm("hf-durable-act");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        assertThat(arm.actsAt(P3)).as("one act at the corner that will be repeated").isEqualTo(1);

        // The commitment covers P3 — the corner the mechanism will measure AGAIN — and P7.
        io.matrix.cognitive.hypothesis.HypothesisValidationCommitment.commit(arm.store(), WORKSPACE,
                arm.modelId, HfFixture.family(EXCLUDED).candidates(), List.of(P3, P7), "ep-act",
                "2026-12-06T00:00:00Z");
        driveUntilObserved(arm, List.of(P7));
        // A REPEATED act at P3 with the SAME answer: one canonical case, two acts, and the first of
        // them predates the commitment. A request is not a probe, so the loop asks until the
        // durable record shows the second act.
        for (int attempt = 0; attempt < 8 && arm.actsAt(P3) < 2; attempt++) {
            arm.drive(attempt % 2 == 0 ? P2 : P3);
        }
        assertThat(arm.actsAt(P3))
                .as("the repeated act at the committed assignment really happened")
                .isGreaterThanOrEqualTo(2);

        io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.Reading reading =
                io.matrix.cognitive.hypothesis.HypothesisValidationRequirement.verify(
                        arm.store(), arm.knowledge(), WORKSPACE, arm.modelId,
                        arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId),
                        survivorsOf(arm, List.of(P3, P7)),
                        new java.util.LinkedHashSet<>(grammar().variables()));
        assertThat(reading.satisfied())
                .as("a post-commit act exists at every committed assignment: %s", reading.reason())
                .isTrue();
        // THE EXACTNESS: two acts share the canonical case at P3, and only the later one postdates
        // the commitment. A reader that grouped ledger rows by case would count BOTH as fresh and
        // report three validation observations; the bound reader reports one per assignment.
        assertThat(reading.reason())
                .as("exactly one post-commit act is counted per committed assignment, and the "
                        + "pre-commit act that shares its canonical case is not laundered")
                .contains("2 admitted, applicable validation observation(s)");
    }

    /**
     * The committed candidates that the ADMITTED evidence at the committed assignments leaves
     * standing — the set a promotion would carry, so that the reader is asked about a promotion
     * its own evidence supports rather than about a refuted family.
     */
    private List<io.matrix.cognitive.microworld.RuleHypothesis> survivorsOf(Arm arm,
            List<String> keys) {
        List<io.matrix.cognitive.microworld.Observation> evidence = new ArrayList<>();
        for (ObservationOccurrence occurrence : arm.knowledge().occurrences(WORKSPACE)) {
            if (arm.knowledge().standingOf(WORKSPACE, occurrence.id())
                    != io.matrix.knowledge.standing.OccurrenceStanding.ADMITTED) {
                continue;
            }
            for (io.matrix.knowledge.Case recorded : arm.knowledge().cases(WORKSPACE)) {
                if (!recorded.id().equals(occurrence.caseId())) {
                    continue;
                }
                WorldInput input = MicroWorldCodec.parseAssignment(recorded.conditions(),
                        Set.copyOf(world.variables()));
                if (!keys.contains(input.key())) {
                    continue;
                }
                boolean lamp = recorded.outcome() != null
                        && recorded.outcome().contains(MicroWorldCodec.LAMP_ON);
                evidence.add(new io.matrix.cognitive.microworld.Observation(
                        "obs-" + occurrence.id(), input, lamp, false, occurrence.observedAt(),
                        io.matrix.cognitive.microworld.ObservationDisposition.ACCEPTED));
            }
        }
        return new HypothesisSpace(grammar().variables(), HfFixture.family(EXCLUDED).candidates())
                .consistentWith(evidence);
    }

    private void driveUntilObserved(Arm arm, List<String> corners) {
        for (int attempt = 0; attempt < 8 && !arm.observedCorners().containsAll(corners);
                attempt++) {
            for (String corner : corners) {
                arm.drive(corner);
            }
        }
        assertThat(arm.observedCorners()).containsAll(corners);
    }

    private String caseConditions(Arm arm, ObservationOccurrence occurrence) {
        for (io.matrix.knowledge.Case recorded : arm.knowledge().cases(WORKSPACE)) {
            if (recorded.id().equals(occurrence.caseId())) {
                return recorded.conditions();
            }
        }
        return "";
    }

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    private Arm arm(String armName) {
        Arm arm = new Arm(directory.resolve(armName + ".sqlite"));
        arms.add(arm);
        return arm;
    }

    /** One arm over a durable database, with the frozen EXCLUDED family as its prior. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final String modelId = "hf-model." + EXCLUDED;
        private final HfFixture.World2 runtime;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database) {
            this.database = database;
            this.runtime = new HfFixture.World2(world);
            build();
        }

        private void build() {
            HypothesisSpace space = HfFixture.family(EXCLUDED);
            String assumptions = "the family " + EXCLUDED + " is the learner's PRIOR";
            String scope = "the domain of the world " + world.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(runtime);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(world.ruleFirst()),
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        void drive(String assignment) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            if (response.getStatus() != 200) {
                throw new IllegalStateException("the served route refused " + assignment + ": "
                        + response.getEntity());
            }
        }

        /** The number of ACTS of observing the durable record holds at one assignment. */
        int actsAt(String assignmentKey) {
            int out = 0;
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                    if (recorded.id().equals(occurrence.caseId())
                            && MicroWorldCodec.parseAssignment(recorded.conditions(),
                                    Set.copyOf(world.variables())).key().equals(assignmentKey)) {
                        out++;
                    }
                }
            }
            return out;
        }

        java.util.Set<String> observedCorners() {
            java.util.Set<String> out = new java.util.LinkedHashSet<>();
            for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        Set.copyOf(world.variables())).key());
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
            java.util.Map<String, Object> parameters = new java.util.LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters, null, null,
                    250L, null).authorisedBy(taskId, PROBE);
        }
    }
}
