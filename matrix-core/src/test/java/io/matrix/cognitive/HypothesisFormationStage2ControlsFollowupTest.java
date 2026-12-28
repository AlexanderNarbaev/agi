package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationColdStart;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.crj.hf.HfRegimeInstrument;
import io.matrix.crj.hf.HfRegimeInstrument.Timing;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.OccurrenceStanding;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — additional experiments on regime change,
 * transient faults and resubmissions. The original protocol and results stay intact.
 *
 * <p><b>Nothing here re-grades the frozen controls.</b>
 * {@code HypothesisFormationStage2ControlsTest} is untouched and still reports control 2 as FAIL
 * and control 3 as NOT_EXECUTED under its own labels. This file measures what those two controls
 * could not measure. A separate arm checks keyed replay and keyless calls under a grant cap.</p>
 *
 * <ul>
 *   <li><b>Control 2 (persistent environmental change).</b> The frozen control's negative result
 *       is preserved and is paired here with a contrast that the ORIGINAL specification allows: the
 *       SAME frozen artefact, the SAME trigger, and an acquisition that does contain the separating
 *       events. Both arms record what the kernel actually examined. A discrepancy at one
 *       assignment can trigger an investigation at another. Only three admitted observations
 *       of the latter establish the change there.</li>
 *   <li><b>Control 3 (transient erroneous observation).</b> The frozen control could not fail
 *       because no verdict was declared, so nothing was promoted. Here the acquisition is arranged
 *       so that a verdict IS declared and a promotion IS attempted while a corrupted act stands in
 *       the record, which makes the pre-registered property independently falsifiable: a mechanism
 *       that admitted the corrupted act and promoted a candidate the corrected evidence refutes
 *       would fail this test. The safety property itself is unchanged.</li>
 * </ul>
 */
class HypothesisFormationStage2ControlsFollowupTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String INCLUDED = "hf-fam-inc-v1";
    private static final String EXCLUDED = "hf-fam-exc-v1";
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
    private static final Set<String> RESERVED = Set.of(P1, P8);

    /**
     * The corner whose FIRST act of observing is corrupted in the transient control. It is the
     * harness's choice of where the transient error lands; the control question is unchanged.
     */
    private static final String FAULT = P2;
    private static final String INSTANT = "2026-12-06T00:00:00Z";

    /** The authorised probe budget of the pre-registration; no loop may exceed it. */
    private static final int BUDGET = 8;

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();
    private static final List<Map<String, Object>> ROWS = new ArrayList<>();
    private String previousEnablement;
    private HfFixture.World world;

    @BeforeEach
    void setUp() {
        world = HfFixture.world();
        previousEnablement = System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
    }

    @AfterEach
    void tearDown() throws Exception {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
        if (previousEnablement == null) System.clearProperty(HypothesisFormationEnablement.PROPERTY);
        else System.setProperty(HypothesisFormationEnablement.PROPERTY, previousEnablement);
    }

    @AfterAll
    static void writeRows() throws Exception {
        String evidence = System.getenv("CRJ01_HF_CHAIN_A_EVIDENCE_PATH");
        if (evidence != null && !evidence.isBlank()) {
            Path target = Path.of(evidence);
            Files.createDirectories(target);
            Files.writeString(target.resolve("CRJ-01-HF-STAGE2-CONTROLS-FOLLOWUP-ROWS.json"),
                    new ObjectMapper().writerWithDefaultPrettyPrinter()
                            .writeValueAsString(ROWS.stream().sorted(java.util.Comparator
                                    .comparing(row -> row.get("control").toString())).toList()));
        }
    }

    /** Same INCLUDED prior and requests as control 2, followed by ONE ordinary request.
     * No regime label, switch time or holdout value is supplied to the learner.
     */
    @Test
    void corroboratedRepeatSeparatesEpochsWithoutRefutingTheFamily() throws Exception {
        List<Map<String, Object>> results = new ArrayList<>();
        List<Map.Entry<String, Boolean>> reference = null;
        for (Timing timing : List.of(Timing.AT_PROBE, Timing.STARTUP_SNAPSHOT, Timing.ABSENT)) {
            HfRegimeInstrument instrument = HfRegimeInstrument.forServedStudy(world, timing);
            try (Arm arm = new Arm(directory.resolve(timing.name()), world, instrument, INCLUDED)) {
                for (String request : List.of(P2, P3, P4, P5, P5, P6, P7)) arm.drive(request);
                assertThat(arm.probedAssignments()).containsExactly(P2, P3, P4, P5, P6, P7, P2);
                assertThat(arm.familyVerdict()).as("one changing corner cannot refute a prior").isEmpty();
                assertThat(arm.active().epoch()).isEqualTo("e1");
                var before = arm.events();
                assertThat(before.getLast().kind()).isEqualTo(WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY);
                arm.close();
                arm.build();
                arm.drive(P1);
                arm.drive(P8);
                assertThat(arm.events()).isEqualTo(before);
                arm.drive(P5); // only the existing issuer can authorize the investigation
                assertThat(arm.probedAssignments()).hasSize(BUDGET).doesNotContain(P1, P8).endsWith(P2);
                if (reference == null) reference = instrument.probeLog();
                assertThat(instrument.probeLog()).isEqualTo(reference);
                assertThat(arm.familyVerdict()).isEmpty();
                assertThat(arm.occurrencesAt(P2)).hasSize(3).doesNotHaveDuplicates();
                String expected = timing == Timing.AT_PROBE ? "e2" : "e1";
                assertThat(arm.active().epoch()).isEqualTo(expected);
                var standing = arm.occurrenceStandingsAt(P2);
                if (timing == Timing.AT_PROBE) {
                    assertThat(standing).containsExactly("ADMITTED", "ADMITTED", "ADMITTED");
                    assertThat(arm.events()).filteredOn(WorldAdaptationEvent::establishesEpoch)
                            .singleElement().satisfies(e -> {
                                assertThat(e.assignmentKey()).isEqualTo(P2);
                                assertThat(e.epochBoundarySequence()).isEqualTo(before.getLast().epochBoundarySequence());
                            });
                    assertThat(arm.active().survivingHypothesisIds()).containsExactlyElementsOf(
                            HfFixture.family(INCLUDED).candidates().stream().map(RuleHypothesis::id).toList());
                } else {
                    assertThat(standing).isEqualTo(timing == Timing.ABSENT ? List.of("NONE", "NONE", "NONE")
                            : List.of("ADMITTED", "REJECTED", "REJECTED"));
                    assertThat(arm.events()).noneMatch(WorldAdaptationEvent::establishesEpoch);
                }
                var active = arm.active();
                arm.close();
                arm.build();
                assertThat(arm.active()).isEqualTo(active);
                assertThat(arm.familyVerdict()).isEmpty();
                // Evaluation only, after all actions and the durable restart.
                var survivors = HfFixture.family(INCLUDED).candidates().stream()
                        .filter(c -> active.survivingHypothesisIds().contains(c.id())).toList();
                assertThat(survivors).isNotEmpty();
                var unanimouslyWrong = arm.probedAssignments().stream().distinct()
                        .filter(k -> survivors.stream().noneMatch(c ->
                                world.ruleSecond().get(k).equals(c.truthTable().get(k)))).toList();
                if (timing == Timing.AT_PROBE) assertThat(unanimouslyWrong).isEmpty();
                else assertThat(unanimouslyWrong).containsExactly(P2, P3);
                results.add(Map.of("timing", timing, "probes", arm.observedAnswers(),
                        "unanimouslyWrongObservedInputs", unanimouslyWrong,
                        "p2Standing", standing, "epochAfterRestart", active.epoch(),
                        "events", arm.events().stream().map(WorldAdaptationEvent::kind).toList()));
            }
        }
        String output = System.getenv("CRJ01_HF_CHAIN_A_EVIDENCE_PATH");
        if (output != null && !output.isBlank()) {
            Files.createDirectories(Path.of(output));
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(
                    Path.of(output, "CONTROL-2-INCLUDED-RECHECK.json").toFile(), results);
        }
    }

    @Test
    void noAuthorityNoRepeatAndNoEpoch() {
        HfRegimeInstrument instrument = HfRegimeInstrument.forServedStudy(world, Timing.AT_PROBE);
        try (Arm arm = new Arm(directory.resolve("refused"), world, instrument, INCLUDED)) {
            for (String request : List.of(P2, P3, P4, P5, P5, P6, P7)) arm.drive(request);
            var before = arm.events();
            arm.service.probeIssuer((store, episode, now, experiment, input, revision) ->
                    new Action("no-grant-" + episode, Action.KIND_PROBE, instrument.environmentId(),
                            Map.of(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id(),
                                    ActiveDiscovery.PARAMETER_ASSIGNMENT, input.key(),
                                    ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(revision)),
                            null, null, 250L, null));
            arm.resource.observe(new CognitiveResource.ObserveRequest(P5));
            assertThat(instrument.probeCount()).isEqualTo(BUDGET - 1);
            assertThat(arm.events()).isEqualTo(before);
            assertThat(arm.active().epoch()).isEqualTo("e1");
            assertThat(arm.familyVerdict()).isEmpty();
            assertThat(arm.store().probeExecutions(WORKSPACE).getLast().executed()).isFalse();
        }
    }

    @Test
    void repeatAtSameAssignmentConsumesBudgetEvenWithPendingCandidate() {
        try (var store = new CognitiveStore(directory.resolve("budget.sqlite"))) {
            var policy = new WorldAdaptationPolicy("model", INCLUDED, "v1", HfFixture.family(INCLUDED),
                    "prior", "scope", RESERVED, false, 2);
            var instrument = HfRegimeInstrument.forServedStudy(world, Timing.AT_PROBE);
            var mechanism = new WorldAdaptationMechanism(store, WORKSPACE, policy, instrument,
                    instrument.environmentId());
            mechanism.recordDiscrepancy(P2, false, true, 2L, "v1", 1L, INSTANT);
            mechanism.recordDiscrimination(P2, true, 3L, "v1", INSTANT);
            mechanism.recordCandidateChange(P2, false, true, 4L, "v1", INSTANT);
            assertThat(mechanism.investigationAssignment(List.of())).contains(P2);
            mechanism.recordDiscrimination(P2, true, 5L, "v1", INSTANT);
            assertThat(mechanism.investigationProbes()).isEqualTo(2);
            assertThat(mechanism.investigationAssignment(List.of())).isEmpty();
        }
    }

    // ── CONTROL 2: THE OBSERVABILITY LIMIT AND THE OBSERVED CONTRAST ─────────

    @Test
    @DisplayName("control 2 follow-up: the frozen regime change is measured as the mechanism "
            + "acquires it and in a contrast arm that requests the separating corners, and in "
            + "neither does the model widen silently; the observability limit itself stays with "
            + "the untouched frozen control 2")
    void controlPersistentEnvironmentalChangeWithAndWithoutASeparatingEvent() {
        // The kernel may probe another assignment than the one the harness asks for.
        Arm limit = arm("hf-control-2-limit", new RegimeChangeWorld(world));
        driveUntilActed(limit, P4, 1);
        assertThat(limit.occurrencesAt(P4))
                .as("the trigger was actually probed, so the world really changed regime")
                .isNotEmpty();
        for (String corner : List.of(P5, P6, P7)) {
            driveUntilActed(limit, corner, 1);
        }
        List<String> separatingInLimit = separatingCorners(limit);
        WorldModelRevision limitActive =
                limit.store().activeWorldModelRevision(WORKSPACE, limit.modelId);
        Map<String, Object> limitRow = baseRow("2-ENVIRONMENTAL-CHANGE-AS-ACQUIRED", limit);
        limitRow.put("separating_events_in_allowed_observations", separatingInLimit);
        limitRow.put("epoch_reported", limitActive == null ? "none" : limitActive.epoch());
        limitRow.put("family_verdict", limit.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");
        limitRow.put("successor_written",
                limitActive != null && HypothesisSuccessorActivation.DISPOSITION
                        .equals(limitActive.disposition()));

        // The limit arm is a MEASUREMENT, not a construction: the harness requests only corners
        // whose two regimes agree, but the kernel chooses what it probes, so whether a separating
        // event entered the allowed observations is measured and reported rather than assumed.
        // The frozen control 2 remains the authority for the observability limit itself and is
        // untouched by this file.
        assertThat(limitRow.get("successor_written"))
                .as("no silent widening: the model was not expanded without a declared verdict")
                .isEqualTo(false);
        assertThat(limitActive).isNotNull();
        assertThat(limitActive.epoch()).isEqualTo("e1");
        assertThat(limit.world.probeCount()).isEqualTo(BUDGET);
        assertThat(limit.familyVerdict()).singleElement()
                .satisfies(verdict -> assertThat(verdict.assignmentKey()).isEqualTo(P5));
        var events = limit.events();
        assertThat(events).noneMatch(WorldAdaptationEvent::establishesEpoch);
        assertThat(events).filteredOn(e -> WorldAdaptationEvent.KIND_DISCRIMINATION.equals(e.kind()))
                .extracting(WorldAdaptationEvent::assignmentKey).containsExactly(P3, P3, P3);
        assertThat(events).filteredOn(e -> WorldAdaptationEvent.KIND_BUDGET_EXHAUSTED.equals(e.kind()))
                .hasSize(1);
        limit.close();
        limit.build();
        assertThat(limit.events()).isEqualTo(events);
        assertThat(limit.active()).isEqualTo(limitActive);
        limitRow.put("events", events.stream().map(WorldAdaptationEvent::kind).toList());

        ROWS.add(limitRow);

        // ── the CONTRAST: the same world, and the separating corners ARE probed ──
        Arm contrast = arm("hf-control-2-contrast", new RegimeChangeWorld(world));
        driveUntilActed(contrast, P4, 1);
        assertThat(contrast.occurrencesAt(P4))
                .as("the trigger was actually probed")
                .isNotEmpty();
        // After the trigger the world answers under the SECOND regime, so a corner whose two
        // regimes differ is a separating event as soon as it is observed AFTER the trigger. The
        // kernel chooses what it probes, so the harness keeps asking until one appears.
        for (int attempt = 0; attempt < 6 && separatingCorners(contrast).isEmpty()
                && contrast.world.probeCount() < BUDGET; attempt++) {
            contrast.drive(attempt % 2 == 0 ? P2 : P3);
        }
        List<String> separatingInContrast = separatingCorners(contrast);
        assertThat(separatingInContrast)
                .as("the contrast arm does contain the separating events; the world was asked %s "
                        + "and answered %s", contrast.probedAssignments(),
                        contrast.observedAnswers())
                .isNotEmpty();

        HypothesisFormationChain.Request contrastRequest = requestFromObserved(contrast,
                "ep-control-2");
        HypothesisFormationChain.Preparation preparation = contrastRequest == null
                ? new HypothesisFormationChain.Preparation(false, "NO_SEPARATE_VALIDATION",
                        "every permitted corner was already observed before the commitment, so "
                                + "no separate validation partition is left", null)
                : HypothesisFormationChain.prepare(contrastRequest);
        Map<String, Object> row = baseRow("2-CONTRAST-OBSERVED-CHANGE", contrast);
        row.put("prepared", preparation.prepared());
        row.put("code", preparation.code());
        row.put("reason", preparation.reason());
        if (preparation.prepared()) {
            for (String corner : contrastRequest.validationAssignments()) {
                driveUntilActed(contrast, corner, 1);
            }
            HypothesisFormationChain.Validation validation =
                    HypothesisFormationChain.validate(preparation.value());
            HypothesisSuccessorActivation.Decision decision = HypothesisFormationChain.promote(
                    preparation.value(), validation);
            var missing = contrastRequest.validationAssignments().stream()
                    .filter(key -> contrast.occurrencesAt(key).isEmpty()).toList();
            row.put("validation_assignments", contrastRequest.validationAssignments());
            row.put("unobserved_validation_assignments", missing);
            if (!missing.isEmpty()) {
                assertThat(validation.code()).isEqualTo(HypothesisFormationChain.CODE_INVALID_VALIDATION_INPUT);
                assertThat(decision.code()).isEqualTo(HypothesisFormationChain.CODE_NOT_VALIDATED);
                assertThat(decision.activated()).isFalse();
            }
            row.put("validation_code", validation.code());
            row.put("validation_reason", validation.reason());
            row.put("survivors", validation.survivors().stream()
                    .map(RuleHypothesis::id).toList());
            row.put("promotion_code", decision.code());
            row.put("activated", decision.activated());
            if (!decision.activated()) {
                // A refusal writes nothing: the model was not widened.
                assertThat(contrast.store().activeWorldModelRevision(WORKSPACE, contrast.modelId)
                        .disposition())
                        .as("a refused promotion writes no successor: %s", decision.reason())
                        .isNotEqualTo(HypothesisSuccessorActivation.DISPOSITION);
            }
            if (decision.activated()) {
                // NO SILENT WIDENING: every promoted candidate must agree with the admissible
                // record of the regime in force, which is the post-change record.
                for (RuleHypothesis candidate : decision.revision().survivingHypothesisIds()
                        .stream().map(grammar()::candidateFromId).toList()) {
                    for (String corner : List.of(P2, P3, P5, P6, P7)) {
                        Boolean observed = contrast.observedValueAt(corner);
                        if (observed == null) {
                            continue;
                        }
                        assertThat(candidate.truthTable().get(corner))
                                .as("the promoted candidate %s may not contradict the admissible "
                                        + "observation at %s", candidate.id(), corner)
                                .isEqualTo(observed);
                    }
                }
                row.put("epoch_reported", decision.revision().epoch());
                contrast.close();
                contrast.build();
                assertThat(contrast.active()).isEqualTo(decision.revision());
                row.put("evaluation", List.of(contrast.score(P1), contrast.score(P8)));
            }
        }
        row.put("probes_before_validation", row.get("probes_spent"));
        row.put("separating_events_before_validation", separatingInContrast);
        row.put("separating_events_in_allowed_observations", separatingCorners(contrast));
        row.put("epoch_reported", contrast.active().epoch());
        row.putAll(baseRow("2-CONTRAST-OBSERVED-CHANGE", contrast));
        ROWS.add(row);
        assertThat(contrast.world.probeCount()).isLessThanOrEqualTo(BUDGET);
        assertThat(contrast.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
    }

    @Test
    void aDiscrepancyElsewhereCannotSupplyAnAdmissionOrBoundaryForTheWitness() {
        List<String> reference = null;
        for (Timing timing : List.of(Timing.STARTUP_SNAPSHOT, Timing.ABSENT, Timing.AT_PROBE)) {
            var instrument = HfRegimeInstrument.forServedStudy(world, timing);
            try (var arm = new Arm(directory.resolve("cross-" + timing), world, instrument, EXCLUDED)) {
                for (var requested : List.of(P2, P3, P4, P5, P5)) arm.drive(requested);
                var before = arm.events();
                assertThat(before).filteredOn(e -> WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY.equals(e.kind()))
                        .extracting(WorldAdaptationEvent::assignmentKey).containsExactly(P5);
                assertThat(before.getLast().kind()).isEqualTo(WorldAdaptationEvent.KIND_CANDIDATE_CHANGE);
                assertThat(before.getLast().assignmentKey()).isEqualTo(P3);
                arm.close();
                arm.build();
                assertThat(arm.events()).isEqualTo(before);
                arm.drive(P6); // the investigation chooses P3, regardless of the requested corner
                assertThat(arm.probedAssignments()).containsExactly(P2, P3, P4, P5, P3, P3);
                if (reference == null) reference = arm.observedAnswers();
                assertThat(arm.observedAnswers()).isEqualTo(reference);
                var events = arm.events();
                var readings = events.stream().filter(e -> WorldAdaptationEvent.KIND_OBSERVATION.equals(e.kind())
                        && P3.equals(e.assignmentKey())).toList();
                assertThat(readings).extracting(WorldAdaptationEvent::observedValue)
                        .containsExactly("true", "false", "false");
                assertThat(readings).extracting(WorldAdaptationEvent::observationId)
                        .doesNotHaveDuplicates().containsExactlyElementsOf(arm.occurrencesAt(P3));
                assertThat(events).filteredOn(e -> WorldAdaptationEvent.KIND_DISCRIMINATION.equals(e.kind()))
                        .extracting(WorldAdaptationEvent::assignmentKey).containsExactly(P3, P3);
                var standing = arm.occurrenceStandingsAt(P3);
                var active = arm.active();
                if (timing == Timing.AT_PROBE) {
                    assertThat(standing).containsExactly("ADMITTED", "ADMITTED", "ADMITTED");
                    assertThat(active.epoch()).isEqualTo("e2");
                    assertThat(events).filteredOn(WorldAdaptationEvent::establishesEpoch)
                            .singleElement().satisfies(change -> {
                                assertThat(change.assignmentKey()).isEqualTo(P3);
                                assertThat(change.epochBoundarySequence())
                                        .isEqualTo(readings.get(1).epochBoundarySequence());
                            });
                } else {
                    assertThat(standing).isEqualTo(timing == Timing.ABSENT ? List.of("NONE", "NONE", "NONE")
                            : List.of("ADMITTED", "REJECTED", "REJECTED"));
                    assertThat(active.epoch()).isEqualTo("e1");
                    assertThat(events).noneMatch(WorldAdaptationEvent::establishesEpoch);
                    assertThat(events).anyMatch(e -> WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE.equals(e.kind())
                            && P3.equals(e.assignmentKey()) && e.sequence() > readings.getLast().sequence());
                }
                arm.close();
                arm.build();
                assertThat(arm.events()).isEqualTo(events);
                assertThat(arm.active()).isEqualTo(active);
                assertThat(arm.knowledge().occurrences(WORKSPACE)).hasSize(6);
                var row = baseRow("2-WITNESS-" + timing, arm);
                row.put("observations", reference);
                row.put("witness_standings", standing);
                row.put("epoch_reported", active.epoch());
                row.put("events", events.stream().map(WorldAdaptationEvent::kind).toList());
                row.put("epoch_boundaries", events.stream().filter(WorldAdaptationEvent::establishesEpoch)
                        .map(e -> List.of(e.assignmentKey(), e.epochBoundarySequence())).toList());
                ROWS.add(row);
            }
        }
    }

    @Test
    void noTwoOfTheThreeAdmittedWitnessReadingsAreEnough() {
        for (int omitted : List.of(1, 2, 3)) {
            var instrument = HfRegimeInstrument.forServedStudy(world, Timing.AT_PROBE);
            try (var arm = new Arm(directory.resolve("omitted-" + omitted), world, instrument, EXCLUDED)) {
                var channel = instrument.witness();
                var count = new AtomicInteger();
                arm.service.occurrenceWitness(request -> {
                    var reading = channel.measure(request);
                    if (P3.equals(request.assignmentKey()) && count.incrementAndGet() == omitted) {
                        return java.util.Optional.empty();
                    }
                    return reading;
                }, HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                        Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
                for (var requested : List.of(P2, P3, P4, P5, P5, P6)) arm.drive(requested);
                var expected = new ArrayList<>(List.of("ADMITTED", "ADMITTED", "ADMITTED"));
                expected.set(omitted - 1, "NONE");
                assertThat(arm.occurrenceStandingsAt(P3)).containsExactlyElementsOf(expected);
                assertThat(arm.probedAssignments()).containsExactly(P2, P3, P4, P5, P3, P3);
                assertThat(arm.active().epoch()).isEqualTo("e1");
                assertThat(arm.events()).noneMatch(WorldAdaptationEvent::establishesEpoch);
                assertThat(arm.events().getLast().kind()).isEqualTo(WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE);
            }
        }
    }

    // ── CONTROL 3: THE TRANSIENT ACT, MADE INDEPENDENTLY FALSIFIABLE ─────────

    @Test
    @DisplayName("control 3 follow-up compares a fixed promotion after restart with a later "
            + "correction of the rejected reading")
    void controlTransientErroneousObservationIsIndependentlyFalsifiable() {
        Arm arm = arm("hf-control-3-followup", new TransientFaultWorld(world, FAULT));

        // The two permitted corners with the SMALLEST information gain over the prior family are
        // held back for the SEPARATE validation partition: the chain must commit its predictions
        // for them before they are observed. The choice is deterministic and evidence-based and
        // names no answer.
        List<String> heldBack = leastInformativePermittedCorners(2);
        // The acquisition is the same deterministic, evidence-based rule the autonomous
        // comparison uses: the permitted, unobserved corner with the largest information gain
        // over the prior family, ties by canonical order. It names no corner and no answer.
        for (int step = 0; step < 4 && arm.world.probeCount() < BUDGET; step++) {
            String next = nextByInformationGain(arm, heldBack);
            if (next == null) {
                break;
            }
            arm.drive(next);
        }
        // The validation partition is whatever permitted corner is STILL unobserved; the chain
        // commits its predictions for exactly those corners before they are probed.
        // A request for the faulty corner may be redirected to the ongoing investigation.
        // Keep the resulting observations separate from the later correction.
        if (arm.occurrencesAt(FAULT).size() < 2 && arm.world.probeCount() < BUDGET) {
            arm.drive(FAULT);
        }
        int actsAtFault = arm.occurrencesAt(FAULT).size();
        List<String> standingsAtFault = arm.occurrenceStandingsAt(FAULT);
        boolean truthAtFault = Boolean.TRUE.equals(world.ruleFirst().get(FAULT));

        HypothesisFormationChain.Request chainRequest = requestFromObserved(arm, "ep-control-3");
        HypothesisFormationChain.Preparation preparation = chainRequest == null
                ? new HypothesisFormationChain.Preparation(false, "NO_SEPARATE_VALIDATION",
                        "every permitted corner was already observed before the commitment, so "
                                + "no separate validation partition is left", null)
                : HypothesisFormationChain.prepare(chainRequest);
        Map<String, Object> row = baseRow("3-TRANSIENT-FALSIFIABLE", arm);
        row.put("acts_at_fault_before_validation", actsAtFault);
        row.put("standings_before_validation", standingsAtFault);
        row.put("prepared", preparation.prepared());
        row.put("code", preparation.code());
        row.put("reason", preparation.reason());
        row.put("family_verdict", arm.familyVerdict().isEmpty() ? "ABSENT" : "DECLARED");

        // A refusal or an empty promotion cannot exercise this control.
        assertThat(actsAtFault).isOne();
        assertThat(standingsAtFault).containsExactly("REJECTED");
        assertThat(arm.familyVerdict()).isNotEmpty();
        assertThat(preparation.prepared()).as(preparation.reason()).isTrue();
        assertThat(chainRequest.validationAssignments()).isNotEmpty()
                .doesNotContainAnyElementsOf(chainRequest.learningAssignments());
        for (String corner : chainRequest.validationAssignments()) {
            driveUntilActed(arm, corner, 1);
            assertThat(arm.occurrenceStandingsAt(corner)).containsExactly("ADMITTED");
        }
        var validation = HypothesisFormationChain.validate(preparation.value());
        assertThat(validation.validated()).as(validation.reason()).isTrue();
        var decision = HypothesisFormationChain.promote(preparation.value(), validation);
        assertThat(decision.activated()).as(decision.reason()).isTrue();
        var promoted = decision.revision().survivingHypothesisIds();
        assertThat(promoted).isNotEmpty();
        int atActivation = arm.world.probeCount();
        assertThat(atActivation).isLessThan(BUDGET);
        assertThat(arm.occurrenceStandingsAt(FAULT)).containsExactly("REJECTED");

        // Recover the active family from durable records before allowing another learning step.
        arm.close();
        arm.build();
        assertThat(arm.active()).isEqualTo(decision.revision());
        arm.drive(FAULT);
        var observations = arm.world.probeLog().stream()
                .filter(act -> FAULT.equals(act.getKey())).map(Map.Entry::getValue).toList();
        assertThat(observations).containsExactly(!truthAtFault, truthAtFault);
        assertThat(arm.world.probeCount()).isEqualTo(atActivation + 1).isLessThanOrEqualTo(BUDGET);
        assertThat(arm.occurrencesAt(FAULT)).hasSize(2).doesNotHaveDuplicates();
        assertThat(arm.occurrenceStandingsAt(FAULT)).containsExactly("REJECTED", "ADMITTED");
        assertThat(arm.active()).isEqualTo(decision.revision());
        assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
        // Compare the fixed promotion with the later act, without feeding it into construction.
        boolean corrected = observations.getLast();
        for (var occurrenceId : arm.occurrencesAt(FAULT)) {
            assertThat(arm.knowledge().attestationsOfOccurrence(WORKSPACE, occurrenceId))
                    .singleElement().satisfies(reading -> {
                        assertThat(reading.measuredAssignment()).isEqualTo(FAULT);
                        assertThat(reading.measuredValue()).isEqualTo(Boolean.toString(corrected));
                        assertThat(reading.sourceId()).isEqualTo(HfIndependentWitness.SOURCE_ID);
                        assertThat(reading.failureDomainId()).isEqualTo(HfIndependentWitness.FAILURE_DOMAIN_ID);
                    });
        }
        List<String> refuted = refutedAt(promoted, FAULT, corrected);
        assertThat(refuted).isEmpty();
        assertThat(refutedAt(promoted, FAULT, !corrected)).containsExactlyElementsOf(promoted);

        row.put("probes_before_validation", row.get("probes_spent"));
        row.put("probes_at_activation", atActivation);
        row.put("validation_code", validation.code());
        row.put("promotion_attempted", true);
        row.put("promotion_code", decision.code());
        row.put("activated", decision.activated());
        row.put("promoted", promoted);
        row.put("promoted_but_refuted_by_the_corrected_evidence", refuted);
        row.put("corrected_value", corrected);
        row.put("acts_at_the_faulty_corner", observations.size());
        row.put("standings_at_the_faulty_corner", arm.occurrenceStandingsAt(FAULT));
        row.put("refuted_if_correction_inverted", refutedAt(promoted, FAULT, !corrected));
        row.put("version_at_activation", decision.revision().version());
        row.put("version_after_correction", arm.active().version());
        row.put("reported_values", observations);
        row.put("active_family_after_correction", arm.active().familyId());
        row.putAll(baseRow("3-TRANSIENT-FALSIFIABLE", arm));
        ROWS.add(row);
    }

    private static List<String> refutedAt(List<String> candidates, String assignment, boolean value) {
        return candidates.stream().filter(id -> !Boolean.valueOf(value).equals(
                grammar().candidateFromId(id).truthTable().get(assignment))).toList();
    }

    /** Five named calls, exact replay, a key collision, then five unnamed submissions.
     * This issuer has a per-arm grant limit. A restart may not reset its durable counter.
     */
    @Test
    void keyedReplayAndFreshKeylessSubmissionsRespectTheGrantLimitAfterRestart() {
        Arm arm = arm("hf-control-10-followup", new TransientFaultWorld(world, null));
        var assignments = List.of(P2, P3, P4, P5, P5);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < assignments.size(); i++) {
            ids.add(episode(arm, assignments.get(i), "request-" + i));
        }
        assertThat(ids).doesNotHaveDuplicates();
        var before = ledger(arm);
        assertThat(before.probes()).isEqualTo(assignments.size());
        assertThat(before.occurrences()).hasSize(before.probes());
        arm.close();
        arm.build();
        for (int i = 0; i < assignments.size(); i++) {
            assertThat(episode(arm, assignments.get(i), "request-" + i)).isEqualTo(ids.get(i));
        }
        var replayed = ledger(arm);
        assertThat(replayed).isEqualTo(before);
        var conflict = arm.resource.observe(new CognitiveResource.ObserveRequest(P3, "request-0"));
        assertThat(conflict.getStatus()).isEqualTo(409);
        assertThat(ledger(arm)).isEqualTo(before);

        List<Integer> statuses = new ArrayList<>();
        var fresh = new LinkedHashSet<String>();
        for (String assignment : assignments) {
            int spent = arm.world.probeCount();
            if (spent == BUDGET) {
                arm.close();
                arm.build();
            }
            var response = arm.resource.observe(new CognitiveResource.ObserveRequest(assignment));
            statuses.add(response.getStatus());
            var body = (Map<?, ?>) response.getEntity();
            String id = (String) body.get("episodeId");
            assertThat(id).isNotBlank().isNotIn(ids);
            assertThat(fresh.add(id)).isTrue();
            var authorization = arm.store().probeAuthorizations(WORKSPACE).getLast();
            assertThat(authorization.episodeId()).isEqualTo(id);
            if (spent < BUDGET) {
                assertThat(response.getStatus()).isEqualTo(200);
                assertThat(authorization.decision()).isEqualTo(ActiveDiscovery.ALLOWED);
                assertThat(arm.world.probeCount()).isEqualTo(spent + 1);
            } else {
                assertThat(response.getStatus()).isEqualTo(409);
                assertThat(authorization.decision()).isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
                assertThat(arm.world.probeCount()).isEqualTo(spent);
            }
        }
        var after = ledger(arm);
        assertThat(after.probes()).isEqualTo(BUDGET);
        assertThat(after.occurrences()).hasSize(BUDGET).containsAll(before.occurrences());
        assertThat(after.episodes()).hasSize(ids.size() + fresh.size());
        assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
        assertThat(arm.store().probeAuthorizations(WORKSPACE))
                .filteredOn(a -> ActiveDiscovery.REFUSED_UNAUTHORIZED.equals(a.decision()))
                .hasSize(assignments.size() * 2 - BUDGET);
        assertThat(episode(arm, P2, "request-0")).isEqualTo(ids.getFirst());
        assertThat(ledger(arm)).isEqualTo(after);
        var row = baseRow("10-BOUNDED-RESUBMISSION", arm);
        row.put("keyed_requests", assignments.size());
        row.put("occurrences_before_replay", before.occurrences().size());
        row.put("cases_before_replay", before.cases().size());
        row.put("cases_after_resubmission", after.cases().size());
        row.put("probes_after_keyed_replay", replayed.probes());
        row.put("changed_payload_status", conflict.getStatus());
        row.put("keyless_statuses", statuses);
        row.put("distinct_keyless_episodes", fresh.size());
        row.put("decisions", arm.store().probeAuthorizations(WORKSPACE).stream()
                .map(ActiveDiscovery.Authorization::decision).toList());
        ROWS.add(row);
    }

    private Arm oneGrantLeft(String name) {
        Arm arm = arm(name, new TransientFaultWorld(world, null));
        for (String assignment : List.of(P2, P3, P4, P5, P5, P2, P3)) arm.drive(assignment);
        assertThat(arm.world.probeCount()).isEqualTo(BUDGET - 1);
        assertThat(authorities(arm)).hasSize(BUDGET - 1);
        return arm;
    }

    // Count bindings independently of both the issuer counter and the kernel's later decision.
    private static List<ActiveDiscovery.Authority> authorities(Arm arm) {
        var store = arm.store();
        return store.tasks(WORKSPACE).stream().filter(task -> task.id().startsWith("tsk-probe-"))
                .map(task -> store.probeAuthority(WORKSPACE, task.id())).toList();
    }

    private void verifyReopened(String label, Arm arm, int executed, int denied) {
        arm.close();
        arm.build();
        var state = ledger(arm);
        var issued = authorities(arm);
        var permitted = state.grants().stream().filter(ActiveDiscovery.Authorization::permitted).toList();
        var calls = arm.store().probeExecutions(WORKSPACE).stream().filter(ActiveDiscovery.Execution::executed).toList();
        assertThat(issued).hasSize(BUDGET).doesNotContainNull().doesNotHaveDuplicates();
        assertThat(state.grants()).hasSize(executed + denied);
        assertThat(state.grants()).filteredOn(a -> ActiveDiscovery.REFUSED_UNAUTHORIZED.equals(a.decision()))
                .hasSize(denied);
        assertThat(permitted).hasSize(executed).extracting(ActiveDiscovery.Authorization::authorisedBy)
                .doesNotHaveDuplicates().isSubsetOf(issued.stream().map(ActiveDiscovery.Authority::authorityId).toList());
        assertThat(calls).extracting(ActiveDiscovery.Execution::authorizationId)
                .containsExactlyInAnyOrderElementsOf(permitted.stream().map(ActiveDiscovery.Authorization::id).toList());
        assertThat(state.probes()).isEqualTo(executed);
        assertThat(state.occurrences()).extracting(ObservationOccurrence::episodeId)
                .containsExactlyInAnyOrderElementsOf(permitted.stream().map(ActiveDiscovery.Authorization::episodeId).toList());
        assertThat(arm.probedAssignments()).doesNotContainAnyElementsOf(RESERVED);
        var row = baseRow(label, arm);
        row.put("issued", issued.size());
        row.put("permitted", permitted.size());
        row.put("refused", state.grants().stream().filter(a -> !a.permitted()).count());
        ROWS.add(row);
    }

    @Test
    void twoServicesCannotSpendTheLastGrantTwice() throws Exception {
        var first = oneGrantLeft("overlap");
        // The same JVM can join the writer lock. Each service has its own store and kernel.
        var second = arm("overlap", first.world);
        assertThat(second.store()).isNotSameAs(first.store());
        var bound = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var issuer = new BindingIssuer(first.world.environmentId());
        first.service.probeIssuer((store, episode, now, experiment, input, revision) -> {
            var action = issuer.issue(store, episode, now, experiment, input, revision);
            bound.countDown();
            try {
                if (!resume.await(15, TimeUnit.SECONDS)) throw new AssertionError("grant never resumed");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
            return action;
        });
        try (var pool = Executors.newSingleThreadExecutor()) {
            var pending = pool.submit(() -> first.resource.observe(new CognitiveResource.ObserveRequest(P4)));
            int competing;
            try {
                assertThat(bound.await(15, TimeUnit.SECONDS)).isTrue();
                assertThat(authorities(second)).hasSize(BUDGET).doesNotContainNull();
                assertThat(ledger(second).grants()).hasSize(BUDGET - 1);
                competing = second.resource.observe(new CognitiveResource.ObserveRequest(P4)).getStatus();
            } finally {
                resume.countDown();
            }
            assertThat(pending.get(15, TimeUnit.SECONDS).getStatus()).isEqualTo(200);
            assertThat(competing).isEqualTo(409);
        }
        second.close();
        verifyReopened("10-OVERLAPPING-GRANTS", first, BUDGET, 1);
    }

    @Test
    void aLostDecisionCannotRefundAnIssuedAuthority() {
        var arm = oneGrantLeft("interrupted");
        var issuer = new BindingIssuer(arm.world.environmentId());
        arm.service.probeIssuer((store, episode, now, experiment, input, revision) -> {
            assertThat(issuer.issue(store, episode, now, experiment, input, revision)).isNotNull();
            throw new IllegalStateException("interrupted after binding");
        });
        var interrupted = arm.resource.observe(new CognitiveResource.ObserveRequest(P4));
        assertThat(interrupted.getStatus()).isEqualTo(500);
        assertThat(((Map<?, ?>) interrupted.getEntity()).get("status").toString()).isEqualTo("FAILED");
        assertThat(((Map<?, ?>) interrupted.getEntity()).get("answer").toString())
                .contains("interrupted after binding");
        arm.close();
        arm.build();
        assertThat(authorities(arm)).hasSize(BUDGET).doesNotContainNull();
        assertThat(ledger(arm).grants()).hasSize(BUDGET - 1);
        assertThat(arm.resource.observe(new CognitiveResource.ObserveRequest(P4)).getStatus()).isEqualTo(409);
        verifyReopened("10-INTERRUPTED-GRANT", arm, BUDGET - 1, 1);
    }

    @Test
    void competingKeysReplayTheirOwnDecisionWithoutAnotherGrant() throws Exception {
        var arm = oneGrantLeft("keys");
        var start = new CyclicBarrier(2);
        var requests = List.of(new CognitiveResource.ObserveRequest(P4, "key-a"),
                new CognitiveResource.ObserveRequest(P4, "key-b"));
        var results = new ArrayList<jakarta.ws.rs.core.Response>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var calls = requests.stream().map(request -> pool.submit(() -> {
                start.await(15, TimeUnit.SECONDS);
                return arm.resource.observe(request);
            })).toList();
            for (var call : calls) results.add(call.get(15, TimeUnit.SECONDS));
        }
        assertThat(results).extracting(jakarta.ws.rs.core.Response::getStatus).containsExactlyInAnyOrder(200, 409);
        verifyReopened("10-COMPETING-KEYS", arm, BUDGET, 1);
        var before = ledger(arm);
        for (int i = 0; i < requests.size(); i++) {
            var replay = arm.resource.observe(requests.get(i));
            assertThat(replay.getStatus()).isEqualTo(results.get(i).getStatus());
            assertThat(((Map<?, ?>) replay.getEntity()).get("episodeId")).isNotNull()
                    .isEqualTo(((Map<?, ?>) results.get(i).getEntity()).get("episodeId"));
        }
        assertThat(ledger(arm)).isEqualTo(before);
        assertThat(authorities(arm)).hasSize(BUDGET);
    }

    private static String episode(Arm arm, String assignment, String key) {
        var response = arm.resource.observe(new CognitiveResource.ObserveRequest(assignment, key));
        assertThat(response.getStatus()).isEqualTo(200);
        String id = (String) ((Map<?, ?>) response.getEntity()).get("episodeId");
        assertThat(id).isNotBlank();
        return id;
    }

    private record Ledger(int probes, List<String> episodes, List<ObservationOccurrence> occurrences,
                          List<io.matrix.knowledge.Case> cases, List<ActiveDiscovery.Authorization> grants,
                          List<WorldModelRevision> revisions, List<WorldAdaptationEvent> events) {}

    private static Ledger ledger(Arm arm) {
        return new Ledger(arm.world.probeCount(), arm.store().episodes(WORKSPACE),
                arm.knowledge().occurrences(WORKSPACE), arm.knowledge().cases(WORKSPACE),
                arm.store().probeAuthorizations(WORKSPACE), arm.store().worldModelRevisions(WORKSPACE),
                arm.events());
    }

    /** The permitted corners with the smallest information gain over the prior family. */
    private List<String> leastInformativePermittedCorners(int count) {
        List<String> keys = new ArrayList<>(grammar().canonicalKeys());
        keys.removeAll(RESERVED);
        keys.sort((left, right) -> {
            int byGain = Double.compare(
                    HypothesisSpace.informationGain(HfFixture.assignmentOf(left),
                            HfFixture.family(EXCLUDED).candidates()),
                    HypothesisSpace.informationGain(HfFixture.assignmentOf(right),
                            HfFixture.family(EXCLUDED).candidates()));
            return byGain != 0 ? byGain : left.compareTo(right);
        });
        return List.copyOf(keys.subList(0, Math.min(count, keys.size())));
    }

    /** The permitted, unobserved corner with the largest information gain over the prior family. */
    private String nextByInformationGain(Arm arm, List<String> heldBack) {
        Set<String> observed = new LinkedHashSet<>();
        for (io.matrix.knowledge.Case recorded : arm.knowledge().cases(WORKSPACE)) {
            observed.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                    Set.copyOf(world.variables())).key());
        }
        String best = null;
        double bestGain = -1.0;
        int unobserved = 0;
        for (String key : grammar().canonicalKeys()) {
            if (!RESERVED.contains(key) && !observed.contains(key)) {
                unobserved++;
            }
        }
        // One permitted corner is always held back for the SEPARATE validation partition, so the
        // chain can commit its predictions before that corner is observed.
        if (unobserved <= 1) {
            return null;
        }
        for (String key : grammar().canonicalKeys()) {
            if (RESERVED.contains(key) || observed.contains(key) || heldBack.contains(key)) {
                continue;
            }
            double gain = HypothesisSpace.informationGain(HfFixture.assignmentOf(key),
                    HfFixture.family(EXCLUDED).candidates());
            if (gain > bestGain) {
                bestGain = gain;
                best = key;
            }
        }
        return best;
    }

    // ── THE TWO WORLDS ──────────────────────────────────────────────────────

    /** The frozen world's own schedule: rule_first until the trigger, rule_second after it. */
    private static final class RegimeChangeWorld implements HfFixture.Instrument {

        private final HfFixture.World spec;
        private final List<Map.Entry<String, Boolean>> log = new ArrayList<>();
        private boolean changed;
        private int probes;

        RegimeChangeWorld(HfFixture.World spec) {
            this.spec = spec;
        }

        @Override
        public Observation probe(WorldInput input) {
            String key = input.key();
            boolean value = Boolean.TRUE.equals((changed ? spec.ruleSecond() : spec.ruleFirst())
                    .get(key));
            probes++;
            log.add(new java.util.AbstractMap.SimpleImmutableEntry<>(key, value));
            // The answer AT the trigger still belongs to the first regime; every probe strictly
            // after it belongs to the second. This is the frozen schedule, not a new fixture.
            if (key.equals(spec.trigger())) {
                changed = true;
            }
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
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    /** The first probe at the specified corner is corrupted. Null selects the unchanged world. */
    private static final class TransientFaultWorld implements HfFixture.Instrument {

        private final HfFixture.World spec;
        private final String faultAssignment;
        private final List<Map.Entry<String, Boolean>> log = new ArrayList<>();
        private boolean corrupted;
        private int probes;

        TransientFaultWorld(HfFixture.World spec, String faultAssignment) {
            this.spec = spec;
            this.faultAssignment = faultAssignment;
        }

        @Override
        public Observation probe(WorldInput input) {
            String key = input.key();
            boolean value = Boolean.TRUE.equals(spec.ruleFirst().get(key));
            if (key.equals(faultAssignment) && !corrupted) {
                corrupted = true;
                value = !value;
            }
            probes++;
            log.add(new java.util.AbstractMap.SimpleImmutableEntry<>(key, value));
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
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    // ── THE HELPERS ─────────────────────────────────────────────────────────

    /**
     * Requests a corner until the world has ACTUALLY been asked it the required number of times.
     *
     * <p>A request is not a probe: the kernel chooses what it spends its authorised investigation
     * on, so the harness has to ask until the durable record shows the act. The loop is bounded and
     * the fact is asserted, so an unreachable act is reported as a measured limit rather than
     * quietly assumed.</p>
     *
     * @param arm    the arm
     * @param corner the assignment to obtain
     * @param acts   how many acts of observing at that assignment are required
     */
    private void driveUntilActed(Arm arm, String corner, int acts) {
        for (int attempt = 0; attempt < 6 && arm.occurrencesAt(corner).size() < acts
                && arm.world.probeCount() < BUDGET; attempt++) {
            arm.drive(corner);
        }
    }

    /**
     * The observed corners at which the world answered under the SECOND regime.
     *
     * <p>A corner is a separating event when the two regimes differ there AND the world actually
     * answered it after the change. Every act is examined, not only the first: the same corner may
     * have been probed before and after the trigger, and it is the act taken after the change that
     * carries the information.</p>
     *
     * @param arm the arm
     * @return the separating corners, in the order the world was asked
     */
    private List<String> separatingCorners(Arm arm) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Boolean> act : arm.world.probeLog()) {
            String key = act.getKey();
            boolean first = Boolean.TRUE.equals(world.ruleFirst().get(key));
            boolean second = Boolean.TRUE.equals(world.ruleSecond().get(key));
            if (first != second && act.getValue() == second && !out.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    /**
     * A chain request whose partitions are read from the DURABLE record.
     *
     * <p>The learning partition is what the acquisition has already observed; the validation
     * partition is what is still unobserved and permitted. This keeps the two partitions disjoint
     * and the validation evidence strictly later than the commitment, whatever the mechanism chose
     * to probe — the harness does not decide the order, it reads it.</p>
     *
     * @param arm        the arm
     * @param episodeId  the episode
     * @return the request, or null when no separate validation partition is left
     */
    private HypothesisFormationChain.Request requestFromObserved(Arm arm, String episodeId) {
        Set<String> observed = new LinkedHashSet<>();
        for (io.matrix.knowledge.Case recorded : arm.knowledge().cases(WORKSPACE)) {
            observed.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                    Set.copyOf(world.variables())).key());
        }
        List<String> learning = new ArrayList<>();
        List<String> validation = new ArrayList<>();
        for (String key : grammar().canonicalKeys()) {
            if (RESERVED.contains(key)) {
                continue;
            }
            if (observed.contains(key)) {
                learning.add(key);
            } else {
                validation.add(key);
            }
        }
        if (learning.isEmpty() || validation.isEmpty()) {
            return null;
        }
        return new HypothesisFormationChain.Request(arm.store(), arm.knowledge(), WORKSPACE,
                arm.modelId, grammar(), learning, validation, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, BUDGET,
                episodeId, INSTANT);
    }

    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    private HypothesisFormationChain.Request request(Arm arm, List<String> learning,
                                                     List<String> validation, String episodeId) {
        return new HypothesisFormationChain.Request(arm.store(), arm.knowledge(), WORKSPACE,
                arm.modelId, grammar(), learning, validation, RESERVED,
                HfFixture.family(EXCLUDED).candidates(), SUCCESSOR_FAMILY, SUCCESSOR_VERSION, BUDGET,
                episodeId, INSTANT);
    }

    private Map<String, Object> baseRow(String label, Arm arm) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("control", label);
        row.put("probes_spent", arm.world.probeCount());
        row.put("probed_assignments", arm.probedAssignments());
        row.put("probes_allowed", BUDGET);
        row.put("occurrences", arm.knowledge().occurrences(WORKSPACE).size());
        row.put("witness_attestations", arm.knowledge().attestations(WORKSPACE).size());
        return row;
    }

    private Arm arm(String armName, HfFixture.Instrument instrument) {
        Arm arm = new Arm(directory.resolve(armName + ".sqlite"), world, instrument);
        arms.add(arm);
        return arm;
    }

    /** One arm over a durable database, with the frozen EXCLUDED family as its prior. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final HfFixture.World spec;
        private final HfFixture.Instrument world;
        private final String family;
        private final String modelId;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database, HfFixture.World spec, HfFixture.Instrument world) {
            this(database, spec, world, EXCLUDED);
        }

        Arm(Path database, HfFixture.World spec, HfFixture.Instrument world, String family) {
            this.family = family;
            this.modelId = "hf-model." + family;
            this.database = database;
            this.spec = spec;
            this.world = world;
            build();
        }

        private void build() {
            HypothesisSpace space = HfFixture.family(family);
            String assumptions = "the family " + family + " is the learner's PRIOR";
            String scope = "the domain of the world " + spec.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-06T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            String currentFamily = family;
            String version = "v1";
            var persisted = active();
            if (persisted != null && HypothesisSuccessorActivation.DISPOSITION.equals(persisted.disposition())) {
                var reading = HypothesisFormationColdStart.read(store(), WORKSPACE, modelId, grammar());
                assertThat(reading.found()).as(reading.reason()).isTrue();
                currentFamily = reading.revision().familyId();
                version = reading.revision().familyVersion();
                space = reading.space();
                assumptions = "rebuilt from the active revision and the declared grammar";
            }
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, currentFamily, version, space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, currentFamily, version, space,
                    assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(world instanceof HfRegimeInstrument timed
                            ? timed.witness() : new HfIndependentWitness(spec.ruleFirst()),
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        WorldModelRevision active() {
            return store().activeWorldModelRevision(WORKSPACE, modelId);
        }

        List<WorldAdaptationEvent> events() {
            return store().worldAdaptationEvents(WORKSPACE, modelId);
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
            return entry;
        }

        List<String> probedAssignments() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getKey());
            }
            return out;
        }

        /** The value the world ACTUALLY answered at a corner, or null when it was never asked. */
        Boolean observedValueAt(String assignmentKey) {
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                if (entry.getKey().equals(assignmentKey)) {
                    return entry.getValue();
                }
            }
            return null;
        }

        /** The answers the world gave, in the order it was asked. */
        List<String> observedAnswers() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Boolean> entry : world.probeLog()) {
                out.add(entry.getKey() + "=" + entry.getValue());
            }
            return out;
        }

        List<String> occurrencesAt(String assignmentKey) {
            List<String> out = new ArrayList<>();
            for (ObservationOccurrence occurrence : knowledge().occurrences(WORKSPACE)) {
                for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                    if (recorded.id().equals(occurrence.caseId())
                            && MicroWorldCodec.parseAssignment(recorded.conditions(),
                                    Set.copyOf(spec.variables())).key().equals(assignmentKey)) {
                        out.add(occurrence.id());
                    }
                }
            }
            return out;
        }

        List<String> occurrenceStandingsAt(String assignmentKey) {
            List<String> out = new ArrayList<>();
            for (String id : occurrencesAt(assignmentKey)) {
                OccurrenceStanding standing = knowledge().standingOf(WORKSPACE, id);
                out.add(standing == null ? "NONE" : standing.name());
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

    /** A test issuer for one synthetic world per fresh arm database. All its services share the limit. */
    private static final class BindingIssuer implements ActiveDiscovery.Issuer {

        private final String environmentId;

        BindingIssuer(String environmentId) {
            this.environmentId = environmentId;
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now,
                io.matrix.cognitive.microworld.Experiment experiment, WorldInput assignment,
                long stateRevision) {
            // The decision is recorded after issue() returns. Two kernels can both see
            // seven decisions, or one can stop before recording its eighth. Reserve
            // in SQLite first. Only the first BUDGET tickets can issue an authority.
            // An interrupted reservation stays spent. A denied ticket is not a probe.
            long ticket = store.nextSequence("hf-stage2-grant-attempt/" + WORKSPACE);
            if (ticket > BUDGET) return null;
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
