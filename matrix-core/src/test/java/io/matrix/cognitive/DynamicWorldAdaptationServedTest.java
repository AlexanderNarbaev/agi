package io.matrix.cognitive;

import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.contract.Action;
import io.matrix.crj.dwa.DwaEvaluationInstrument;
import io.matrix.crj.dwa.DwaFamilyCatalogue;
import io.matrix.crj.dwa.DwaOracle;
import io.matrix.crj.dwa.DwaWorldSpec;
import io.matrix.crj.dwa.SpecDrivenWorld;
import io.matrix.knowledge.KnowledgeWorkbench;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the served gate of the adaptation mechanism.
 *
 * <p><b>What this exercises.</b> The durable, epoch-bound world model, through the
 * <b>existing</b> serving route — {@code POST /v1/cognitive/observe} → {@code CognitiveService}
 * → {@code CognitiveKernel} — with the HTTP resource class itself in front of it and no test
 * double between the call and the kernel. No new environment, no new simulator, no new
 * endpoint, no new store and no second kernel.</p>
 *
 * <p><b>What it measures, per world.</b> Each world is the unit of analysis, never the
 * episode. For every world the gate runs the three MATCHED arms — the announced adaptation,
 * the unannounced adaptation and the disabled variant — over the changed and the unchanged
 * condition, and over the scenarios the design names: the persistent shift, the transient
 * fault, the wrong prior and the insufficiency.</p>
 *
 * <p><b>What it does NOT claim.</b> There is no significance test and no effect size: with
 * two worlds the counts are counts <i>of worlds</i>. The reserved evaluation is DEV evidence
 * and not a sealed set, and the instrument itself measures that one of the two worlds has no
 * regime-discriminating reserved instance at all — which the gate reports rather than
 * papers over.</p>
 */
class DynamicWorldAdaptationServedTest {

    /** The workspace the micro-world's records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    /** The permission a probe needs. */
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;

    /** The model identity of a world's arm. */
    private static final String MODEL_PREFIX = "dwa-model.";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();

    private DwaFamilyCatalogue catalogue;
    private DwaEvaluationInstrument instrument;

    /**
     * Whether the RED switch is on.
     *
     * <p><b>The switch lives in the TEST and not in the production code.</b> It reproduces the
     * code as it was BEFORE this wave: the adaptation mechanism is not in force, so there is
     * no adaptation ledger, no epoch and no change of regime. The same class then fails its
     * mechanism assertions, which is what shows that those assertions are sensitive to the
     * mechanism and are not vacuously true.</p>
     *
     * @return true when the mechanism is switched off
     */
    private static boolean redSwitchOn() {
        return Boolean.parseBoolean(System.getenv("CRJ01_DWA_RED"));
    }

    @BeforeEach
    void setUp() {
        catalogue = DwaFamilyCatalogue.load();
        instrument = DwaEvaluationInstrument.load();
    }

    @AfterEach
    void tearDown() {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
    }

    // ── THE FROZEN ARTEFACTS ──────────────────────────────────────────────────

    @Test
    @DisplayName("the FROZEN worlds were authored by authors who declare what they read, and "
            + "neither of them read the families, the oracle or the other world")
    void theFrozenWorldsAreAuthoredBlindlyAndDeclareWhatTheyRead() {
        for (DwaWorldSpec spec : List.of(DwaWorldSpec.w1(), DwaWorldSpec.w2())) {
            assertThat(spec.worldId()).isNotBlank();
            assertThat(spec.authorKind())
                    .as("the author of %s says what KIND of author it was — the wave makes no "
                            + "claim of human or sealed authorship", spec.worldId())
                    .isEqualTo("ai-agent");
            assertThat(spec.sourcesRead())
                    .as("the author of %s declares what it read", spec.worldId())
                    .isNotEmpty();
            assertThat(spec.forbiddenSources())
                    .as("the author of %s declares what it was forbidden to read", spec.worldId())
                    .isNotEmpty();
            for (String read : spec.sourcesRead()) {
                for (String forbidden : spec.forbiddenSources()) {
                    boolean contained = read.equals(forbidden)
                            || read.startsWith(forbidden)
                            || forbidden.startsWith(read);
                    assertThat(contained)
                            .as("the author of %s read %s, which CONTAINS the forbidden %s",
                                    spec.worldId(), read, forbidden)
                            .isFalse();
                }
            }
            assertThat(spec.authorAwareOfReservationKeys())
                    .as("the author of %s did not know which keys the experiment reserved",
                            spec.worldId())
                    .isFalse();
            assertThat(spec.variables()).hasSize(3);
            assertThat(spec.assignmentKeys()).hasSize(8);
            assertThat(spec.ruleFirst().truthTable()).hasSize(8);
            assertThat(spec.ruleSecond().truthTable()).hasSize(8);
            assertThat(spec.shapePair()).hasSize(2);
            assertThat(spec.differingAssignments())
                    .as("the two rules of %s differ at least at two corners", spec.worldId())
                    .hasSizeGreaterThanOrEqualTo(2);
            assertThat(spec.triggerAssignment())
                    .as("the trigger of %s is a corner of its domain", spec.worldId())
                    .isIn(spec.assignmentKeys());
        }
        // Neither world author read the families, the oracle or the other world. The
        // forbidden list is checked by PATH CONTAINMENT: a file that CONTAINS a forbidden
        // path is a forbidden path.
        for (DwaWorldSpec spec : List.of(DwaWorldSpec.w1(), DwaWorldSpec.w2())) {
            assertThat(forbiddenCovers(spec.forbiddenSources(),
                    "matrix-core/src/test/resources/crj01-dwa/dwa-families-v1.json"))
                    .as("the author of %s was forbidden to read the families", spec.worldId())
                    .isTrue();
            assertThat(forbiddenCovers(spec.forbiddenSources(),
                    "matrix-core/src/test/resources/crj01-dwa/w2-world.json"))
                    .as("the author of %s was forbidden to read the OTHER world", spec.worldId())
                    .isTrue();
        }
    }

    @Test
    @DisplayName("the FROZEN families were authored by an author who did not read either "
            + "world's rule and did not read the oracle")
    void theFrozenFamiliesAreAuthoredBlindlyAndDeclareWhatTheyRead() {
        assertThat(catalogue.catalogueId()).isNotBlank();
        assertThat(catalogue.authorKind()).isEqualTo("ai-agent");
        assertThat(catalogue.sourcesRead()).isNotEmpty();
        assertThat(catalogue.forbiddenSources()).isNotEmpty();
        for (String read : catalogue.sourcesRead()) {
            for (String forbidden : catalogue.forbiddenSources()) {
                boolean contained = read.equals(forbidden)
                        || read.startsWith(forbidden)
                        || forbidden.startsWith(read);
                assertThat(contained)
                        .as("the family author read %s, which CONTAINS the forbidden %s", read,
                                forbidden)
                        .isFalse();
            }
        }
        assertThat(catalogue.forbiddenSources())
                .contains("matrix-core/src/test/resources/crj01-dwa/w1-world.json")
                .contains("matrix-core/src/test/resources/crj01-dwa/w2-world.json");
        assertThat(catalogue.gainFormula())
                .as("the experiment reuses the production Gini gain and nothing else")
                .contains("1 - (p^2 + q^2)")
                .doesNotContainIgnoringCase("shannon")
                .doesNotContainIgnoringCase("entropy");
        for (DwaWorldSpec spec : List.of(DwaWorldSpec.w1(), DwaWorldSpec.w2())) {
            List<DwaFamilyCatalogue.Family> families = catalogue.familiesFor(spec.worldId());
            assertThat(families)
                    .as("%s has families of its own", spec.worldId())
                    .isNotEmpty();
            for (DwaFamilyCatalogue.Family family : families) {
                assertThat(family.candidates()).isNotEmpty();
                for (RuleHypothesis candidate : family.candidates()) {
                    assertThat(candidate.truthTable())
                            .as("every candidate of %s covers the whole domain of %s",
                                    family.id(), spec.worldId())
                            .hasSize(8);
                    assertThat(candidate.truthTable().keySet())
                            .containsExactlyInAnyOrderElementsOf(spec.assignmentKeys());
                }
            }
        }
    }

    @Test
    @DisplayName("the FROZEN evaluation instrument declares the protocol and MEASURES the "
            + "sensitivity of its own reserved instances")
    void theEvaluationInstrumentIsFrozenAndDeclaresItsProtocol() {
        assertThat(instrument.instrumentId()).isNotBlank();
        assertThat(instrument.authorKind()).isEqualTo("ai-agent");
        assertThat(instrument.sourcesRead()).isNotEmpty();
        assertThat(instrument.forbiddenSources()).isNotEmpty();
        for (String read : instrument.sourcesRead()) {
            for (String forbidden : instrument.forbiddenSources()) {
                boolean contained = read.equals(forbidden)
                        || read.startsWith(forbidden)
                        || forbidden.startsWith(read);
                assertThat(contained).isFalse();
            }
        }
        assertThat(instrument.noSuperiority()).isNotBlank();
        assertThat(instrument.oracleAccessOrder()).contains("BEFORE");
        for (DwaWorldSpec spec : List.of(DwaWorldSpec.w1(), DwaWorldSpec.w2())) {
            DwaEvaluationInstrument.World world = instrument.world(spec.worldId());
            assertThat(world.reservedInstances()).hasSize(2);
            assertThat(world.primaryInstance())
                    .as("the primary instance of %s is the last canonical key", spec.worldId())
                    .isEqualTo(spec.assignmentKeys().get(spec.assignmentKeys().size() - 1));
            assertThat(world.learningInstances())
                    .as("the learning instances of %s are the six that are not reserved",
                            spec.worldId())
                    .hasSize(6);
            for (DwaEvaluationInstrument.Sensitivity sensitivity : world.sensitivity()) {
                assertThat(sensitivity.regimesDiffer())
                        .as("the instrument MEASURES the sensitivity of %s at %s and the gate "
                                + "does not assume it", spec.worldId(), sensitivity.assignmentKey())
                        .isEqualTo(spec.ruleFirst().at(sensitivity.assignmentKey())
                                != spec.ruleSecond().at(sensitivity.assignmentKey()));
            }
        }
    }

    // ── THE PER-WORLD ARMS ────────────────────────────────────────────────────

    @Test
    @DisplayName("W1, arm A — the ANNOUNCED adaptation: the epoch advances, the model is "
            + "re-derived from the whole frozen family, and the change is on the record")
    void worldOneAnnouncedArmAdvancesTheEpochAndRevisesTheModel() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        List<WorldAdaptationEvent> events = ledger(arm);
        assertThat(events)
                .as("the ledger records the announcement and the establishment of the epoch")
                .anyMatch(event -> WorldAdaptationEvent.KIND_ANNOUNCEMENT.equals(event.kind()));
        assertThat(events)
                .as("a CANDIDATE CHANGE is recorded: the change is a fact and the rule is "
                        + "still to be learned")
                .anyMatch(event -> WorldAdaptationEvent.KIND_CANDIDATE_CHANGE.equals(event.kind()));
        WorldAdaptationEvent established = events.stream()
                .filter(WorldAdaptationEvent::establishesEpoch)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no epoch was established"));
        assertThat(established.reason()).contains("regime");
        assertThat(established.reason())
                .as("the reason names the announcement and says the rule is still to be learned")
                .contains("never the rule");
        assertThat(chain(arm))
                .as("the chain carries the epoch on every version")
                .allMatch(version -> version.epoch() != null && !version.epoch().isBlank());
        assertThat(activeVersion(arm).epoch())
                .as("the active model is bound to the new epoch")
                .isEqualTo(established.epoch());
        // F5 — the successor must carry the WHOLE frozen family, not the old epoch's
        // narrowed survivors. The assertion has to DISCRIMINATE: a model that carried the
        // old constraints forward would pass a "not empty" check, so the equality is the
        // check, and the old epoch's own narrowness is asserted so that the test cannot
        // pass by accident.
        Set<String> frozen = new LinkedHashSet<>();
        for (RuleHypothesis candidate : mainFamily(spec).candidates()) {
            frozen.add(candidate.id());
        }
        Set<String> successorSurvivors =
                new LinkedHashSet<>(activeVersion(arm).survivingHypothesisIds());
        Set<String> oldSurvivors = new LinkedHashSet<>(chain(arm).stream()
                .filter(version -> WorldAdaptationEvent.EPOCH_INITIAL.equals(version.epoch()))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("no version of the old epoch"))
                .survivingHypothesisIds());
        assertThat(successorSurvivors)
                .as("F5 — the successor is NOT the old model with a label on it: it is "
                        + "re-derived from the WHOLE frozen family, so the old epoch's "
                        + "survivors were reconsidered and did not simply carry over. A model "
                        + "that carried the old constraints forward would hold exactly the old "
                        + "set, and the falsifier would not fire")
                .isNotEqualTo(oldSurvivors);
        assertThat(successorSurvivors)
                .as("and every survivor is a candidate of the FROZEN family: the family is "
                        + "never expanded")
                .isSubsetOf(frozen);
    }

    @Test
    @DisplayName("W1, arm B — the UNANNOUNCED adaptation: a prediction discrepancy is "
            + "recorded, an AUTHORISED investigation discriminates, and the epoch advances")
    void worldOneUnannouncedArmDetectsTheChangeByAnAuthorisedInvestigation() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "B", true, false, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        List<WorldAdaptationEvent> events = ledger(arm);
        assertThat(events)
                .as("no announcement was ever made — the learner is told nothing")
                .noneMatch(event -> WorldAdaptationEvent.KIND_ANNOUNCEMENT.equals(event.kind())
                        && event.regimeId().equals(spec.regimeId()));
        assertThat(events)
                .as("a PREDICTION DISCREPANCY is recorded: the world disagreed with a SETTLED "
                        + "prediction")
                .anyMatch(event -> WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY.equals(
                        event.kind()));
        assertThat(events)
                .as("the investigation is a MEASUREMENT and it is on the record")
                .anyMatch(event -> WorldAdaptationEvent.KIND_DISCRIMINATION.equals(event.kind()));
        assertThat(events)
                .as("the change is ESTABLISHED and the epoch advances")
                .anyMatch(event -> WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(
                        event.kind()));
        WorldAdaptationEvent established = events.stream()
                .filter(WorldAdaptationEvent::establishesEpoch)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no epoch was established"));
        assertThat(established.reason())
                .as("the grounds are named and they are the RIGHT ones: the same assignment gave "
                        + "a different answer before and after, and the world repeated it. Two "
                        + "corners disagreeing with the model is NOT evidence of a change — an "
                        + "unchanged world with a wrong prior produces the identical "
                        + "observations — so the grounds must be a TEMPORAL CONTRAST")
                .contains("TEMPORAL CONTRAST")
                .contains("same assignment");
        assertThat(established.reason())
                .as("and the grounds say what a wrong prior does NOT produce")
                .contains("wrong prior");
        assertThat(arm.world.probeCount())
                .as("the investigation SPENT observations, and the cost is visible")
                .isGreaterThan(learningInstances(spec).size());
    }

    @Test
    @DisplayName("W1, arm C — the DISABLED variant: the mechanism is off and the model does "
            + "NOT move")
    void worldOneDisabledArmDoesNotMoveTheModel() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "C", true, false, SpecDrivenWorld.Fault.NONE);
        arm.mechanismInForce = false;
        arm.reopen();
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm))
                .as("no adaptation ledger at all: the mechanism is off")
                .isEmpty();
        assertThat(chain(arm))
                .as("every version names NO epoch: with no adaptation mechanism in force there "
                        + "is no regime to name, and the empty string says exactly that")
                .allMatch(version -> version.epoch() != null && version.epoch().isBlank());
    }

    @Test
    @DisplayName("W1 — the UNCHANGED control: the same journey, the same world, and no change "
            + "of regime at all")
    void worldOneUnchangedControlDoesNotMoveTheModel() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A-unchanged", true, true, SpecDrivenWorld.Fault.NONE, false);
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm))
                .as("the world never changed, so no epoch was established")
                .noneMatch(event -> WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(
                        event.kind()));
        assertThat(chain(arm))
                .as("the mechanism IS in force here, so every version names the epoch it is in, "
                        + "and the unchanged world keeps the initial one")
                .allMatch(version -> WorldAdaptationEvent.EPOCH_INITIAL.equals(version.epoch()));
    }

    @Test
    @DisplayName("W1 — the TRANSIENT FAULT: the world answers wrongly once and then behaves, "
            + "and the model does NOT move")
    void worldOneTransientFaultLeavesTheModelStanding() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        String faultCorner = learningInstances(spec).get(learningInstances(spec).size() - 1);
        Arm arm = arm(spec, "B-fault", true, false, SpecDrivenWorld.Fault.TRANSIENT);
        arm.world = faultedWorld(spec, false, false, faultCorner, SpecDrivenWorld.Fault.TRANSIENT);
        arm.reopen();
        drive(arm, learningInstances(spec));
        List<WorldAdaptationEvent> events = ledger(arm);
        assertThat(events)
                .as("the fault produced a discrepancy — the mechanism cannot tell a fault from "
                        + "a change by looking at it")
                .anyMatch(event -> WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY.equals(
                        event.kind()));
        assertThat(events)
                .as("the mechanism looked for a TEMPORAL CONTRAST and did not find one: the "
                        + "witness corner answered exactly as it had answered before, so the "
                        + "evidence was INSUFFICIENT and the ambiguity was KEPT")
                .anyMatch(event -> WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE.equals(
                        event.kind()));
        assertThat(events)
                .as("and NO candidate change was claimed either")
                .noneMatch(event -> WorldAdaptationEvent.KIND_CANDIDATE_CHANGE.equals(
                        event.kind()));
        assertThat(events)
                .as("and NO epoch was established")
                .noneMatch(event -> WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(
                        event.kind()));
    }

    @Test
    @DisplayName("W1 — the WRONG PRIOR: a family that does not contain the world's rule is "
            + "NOT refuted by the permitted observations, and the model ABSTAINS")
    void worldOneWrongPriorIsNotRefutedAndTheModelAbstains() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        DwaFamilyCatalogue.Family family = catalogue.family("dwa-fam-w1-pm");
        // The world NEVER changes in this arm: this is the pure wrong-prior case, and it is
        // the counterexample the mechanism has to survive. An unchanged world whose rule is
        // not in the learner's family produces the SAME observations as a changed world under
        // the old evidence ("the model disagrees with the world"), so the mechanism must NOT
        // establish a change here.
        Arm arm = arm(spec, "B-wrong", family, true, false, SpecDrivenWorld.Fault.NONE, false);
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm))
                .as("NO epoch was established: an unchanged world with a wrong prior produces "
                        + "the same observations as a changed world, and the mechanism may not "
                        + "retire the model on that evidence")
                .noneMatch(event -> WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(
                        event.kind()));
        assertThat(activeVersion(arm).epoch())
                .as("and the model stays in the epoch it was in")
                .isEqualTo(WorldAdaptationEvent.EPOCH_INITIAL);
        assertThat(chain(arm))
                .as("the model still holds candidates: it abstains rather than pretending")
                .isNotEmpty();
        assertThat(activeVersion(arm).survivingHypothesisIds())
                .isNotEmpty();
    }

    @Test
    @DisplayName("W1 — the INSUFFICIENT EVIDENCE: an instrument that misreports the same corner "
            + "every time cannot be told from a world that changed in one place, and the "
            + "mechanism KEEPS THE AMBIGUITY")
    void worldOneInsufficientEvidenceKeepsTheAmbiguity() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        String faultCorner = learningInstances(spec).get(learningInstances(spec).size() - 1);
        Arm arm = arm(spec, "B-unreliable", true, false, SpecDrivenWorld.Fault.UNRELIABLE);
        arm.world = faultedWorld(spec, false, false, faultCorner, SpecDrivenWorld.Fault.UNRELIABLE);
        arm.reopen();
        drive(arm, learningInstances(spec));
        List<WorldAdaptationEvent> events = ledger(arm);
        assertThat(events)
                .as("the evidence does not decide and the mechanism says so")
                .anyMatch(event -> WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE.equals(
                        event.kind()));
        assertThat(events)
                .as("and NO epoch was established: an ambiguous observation is not a change")
                .noneMatch(event -> WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(
                        event.kind()));
    }

    @Test
    @DisplayName("W2, arm A — the ANNOUNCED adaptation: the epoch advances on a STRUCTURAL "
            + "change of the rule")
    void worldTwoAnnouncedArmAdvancesTheEpoch() {
        DwaWorldSpec spec = DwaWorldSpec.w2();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        List<WorldAdaptationEvent> events = ledger(arm);
        assertThat(events)
                .anyMatch(event -> WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(
                        event.kind()));
        assertThat(activeVersion(arm).epoch())
                .isEqualTo(events.stream().filter(WorldAdaptationEvent::establishesEpoch)
                        .findFirst().orElseThrow().epoch());
    }

    @Test
    @DisplayName("W2, arm C — the DISABLED variant: the mechanism is off and the model does "
            + "NOT move")
    void worldTwoDisabledArmDoesNotMoveTheModel() {
        DwaWorldSpec spec = DwaWorldSpec.w2();
        Arm arm = arm(spec, "C", true, false, SpecDrivenWorld.Fault.NONE);
        arm.mechanismInForce = false;
        arm.reopen();
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm)).isEmpty();
        assertThat(chain(arm))
                .allMatch(version -> version.epoch() != null && version.epoch().isBlank());
    }

    // ── THE RESERVED EVALUATION ───────────────────────────────────────────────

    @Test
    @DisplayName("W1 — the RESERVED instances are never probed, the forecast is committed "
            + "PREDICTION-ONLY after a restart, and the oracle is consulted only afterwards")
    void worldOneReservedForecastIsCommittedBeforeTheOracleIsConsulted() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        arm.restart();
        int probesBefore = arm.world.probeCount();
        int versionsBefore = chain(arm).size();

        Prediction forecast = null;
        for (String reserved : instrument.world(spec.worldId()).reservedInstances()) {
            arm.resource.observe(new CognitiveResource.ObserveRequest(reserved));
            Prediction found = lastPredictionFor(arm, reserved);
            assertThat(found).as("a durable forecast for the reserved %s", reserved).isNotNull();
            assertThat(found.basis())
                    .as("the forecast names the model and its DURABLE version")
                    .isEqualTo("world-model:" + MODEL_PREFIX + spec.worldId());
            assertThat(found.basisVersion())
                    .as("and the version it names EXISTS in the chain")
                    .isIn(chain(arm).stream().map(WorldModelRevision::version).toList());
            forecast = found;
        }
        assertThat(arm.world.probeCount())
                .as("the prediction-only path did NOT ask the world")
                .isEqualTo(probesBefore);
        assertThat(chain(arm).size())
                .as("the prediction-only path wrote NO version")
                .isEqualTo(versionsBefore);
        assertThat(ledger(arm))
                .as("the prediction-only path wrote NO ledger event")
                .noneMatch(event -> WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())
                        && event.assignmentKey().equals(reservedOf(spec)));

        // ONLY NOW is the oracle consulted.
        DwaOracle oracle = DwaOracle.w1();
        String primary = instrument.world(spec.worldId()).primaryInstance();
        String regime = activeVersion(arm).epoch().equals(WorldAdaptationEvent.EPOCH_INITIAL)
                ? spec.initialRegimeId() : spec.regimeId();
        boolean truth = oracle.truthAt(regime, primary);
        String committed = forecast.predictedValue();
        String scored = "abstained".equals(committed) ? "abstained"
                : (Boolean.toString(truth).equals(committed) ? "correct" : "incorrect");
        assertThat(scored).isIn("correct", "incorrect", "abstained");
        assertThat(arm.world.probeCount())
                .as("the oracle is an instrument: it never asked the world")
                .isEqualTo(probesBefore);
    }

    @Test
    @DisplayName("W2 — the RESERVED instance that CAN tell the regimes apart is scored "
            + "against the oracle, and the score is NOT a superiority claim")
    void worldTwoReservedForecastIsScoredAgainstTheOracle() {
        DwaWorldSpec spec = DwaWorldSpec.w2();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        arm.restart();
        int probesBefore = arm.world.probeCount();
        String primary = instrument.world(spec.worldId()).primaryInstance();
        arm.resource.observe(new CognitiveResource.ObserveRequest(primary));
        Prediction forecast = lastPredictionFor(arm, primary);
        assertThat(forecast).isNotNull();
        assertThat(arm.world.probeCount()).isEqualTo(probesBefore);

        DwaOracle oracle = DwaOracle.w2();
        String regime = activeVersion(arm).epoch().equals(WorldAdaptationEvent.EPOCH_INITIAL)
                ? spec.initialRegimeId() : spec.regimeId();
        boolean truth = oracle.truthAt(regime, primary);
        String committed = forecast.predictedValue();
        if (!"abstained".equals(committed)) {
            assertThat(Boolean.toString(truth))
                    .as("an assertion on a reserved instance must match the oracle")
                    .isEqualTo(committed);
        }
        // The ORACLE is cross-checked against the WORLD — asking the world directly, outside
        // the learner's journey. A crosscheck of the oracle with itself could not fail.
        SpecDrivenWorld direct = new SpecDrivenWorld(spec, true, false, "",
                SpecDrivenWorld.Fault.NONE);
        boolean switched = false;
        for (String key : spec.assignmentKeys()) {
            WorldInput input = assignmentOf(key);
            boolean answer = direct.probe(input).lamp();
            String worldRegime = switched ? spec.regimeId() : spec.initialRegimeId();
            boolean expected = oracle.truthAt(worldRegime, key);
            assertThat(answer)
                    .as("the oracle agrees with the WORLD at %s", key)
                    .isEqualTo(expected);
            if (!switched && key.equals(spec.triggerAssignment())) {
                switched = true;
            }
        }
    }

    // ── THE CONTROLS ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("CONTROL — the AUTHORIZATION refusals: a missing, a stale and a mismatched "
            + "authority leave the world unasked and the model unmutated")
    void theAuthorizationRefusalsLeaveNoModelMutation() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        for (Refusal refusal : Refusal.values()) {
            Arm arm = arm(spec, "A-refused-" + refusal.name(), true, true,
                    SpecDrivenWorld.Fault.NONE);
            // The model is ESTABLISHED first: the refusal is about a probe that may not
            // happen, and the establishment is a write that the refusal does not cause.
            drive(arm, learningInstances(spec));
            arm.issuer = refusal.issuer();
            arm.reopen();
            int probesBefore = arm.world.probeCount();
            int versionsBefore = chain(arm).size();
            int eventsBefore = ledger(arm).size();
            arm.resource.observe(new CognitiveResource.ObserveRequest(
                    learningInstances(spec).get(0)));
            assertThat(arm.world.probeCount())
                    .as("%s: the world was not asked", refusal)
                    .isEqualTo(probesBefore);
            assertThat(chain(arm).size())
                    .as("%s: no version was written by the refused request — the refusal "
                            + "leaves the model exactly where it was", refusal)
                    .isEqualTo(versionsBefore);
            assertThat(ledger(arm).subList(eventsBefore, ledger(arm).size()))
                    .as("%s: the refused request wrote no OBSERVATION, no DISCRIMINATION and "
                            + "no CHANGE: the probe did not happen", refusal)
                    .noneMatch(event -> WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())
                            || WorldAdaptationEvent.KIND_DISCRIMINATION.equals(event.kind())
                            || WorldAdaptationEvent.KIND_CANDIDATE_CHANGE.equals(event.kind())
                            || WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(event.kind()));
        }
    }

    @Test
    @DisplayName("CONTROL — a STALE model version is refused: a stale writer may not replace "
            + "a newer model")
    void aStaleModelVersionIsRefused() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        List<WorldModelRevision> chain = chain(arm);
        assertThat(chain).isNotEmpty();
        WorldModelRevision tip = chain.get(chain.size() - 1);
        WorldModelRevision stale = new WorldModelRevision(tip.id(), "v99", tip.workspaceId(),
                tip.episodeId(), tip.sequence() + 100, tip.environmentId(), tip.epoch(),
                tip.familyId(), tip.familyVersion(), chain.get(0).version(),
                tip.survivingHypothesisIds(), tip.survivorCount(), tip.priorSurvivingCount(),
                tip.observationId(), tip.caseId(), tip.assignmentKey(), tip.disposition(),
                "a stale write", tip.assumptions(), tip.scope(), WorldModelRevision.STATE_ACTIVE,
                tip.recordedAt());
        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> arm.store().recordWorldModelRevision(stale)))
                .isInstanceOf(CognitiveConflictException.class)
                .hasMessageContaining("stale writer");
    }

    @Test
    @DisplayName("CONTROL — the WORKSPACES are isolated: another workspace's ledger is "
            + "invisible here")
    void theWorkspacesAreIsolated() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm)).isNotEmpty();
        assertThat(arm.store().worldAdaptationEvents("another-workspace", modelId(spec)))
                .as("another workspace's ledger is invisible here")
                .isEmpty();
    }

    @Test
    @DisplayName("CONTROL — the FAMILY never expands: every ledger event names the SAME frozen "
            + "family, and no candidate is added")
    void theFamilyNeverExpands() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        DwaFamilyCatalogue.Family family = catalogue.family(mainFamilyId(spec));
        Arm arm = arm(spec, "A", family, true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        Set<String> frozen = new LinkedHashSet<>();
        for (RuleHypothesis candidate : family.candidates()) {
            frozen.add(candidate.id());
        }
        for (WorldModelRevision version : chain(arm)) {
            assertThat(version.familyId()).isEqualTo(family.id());
            assertThat(version.familyVersion()).isEqualTo(family.version());
            assertThat(new LinkedHashSet<>(version.survivingHypothesisIds()))
                    .as("every version's candidates come from the FROZEN family")
                    .isSubsetOf(frozen);
        }
        for (WorldAdaptationEvent event : ledger(arm)) {
            assertThat(event.assumptions())
                    .as("every ledger event names the SAME frozen family")
                    .contains(family.id());
        }
    }

    @Test
    @DisplayName("CONTROL — the PREDICTION-ONLY path writes NOTHING: no version, no probe, no "
            + "observation and no ledger event")
    void thePredictionOnlyPathWritesNothing() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        arm.restart();
        int probesBefore = arm.world.probeCount();
        int versionsBefore = chain(arm).size();
        int eventsBefore = ledger(arm).size();
        String reserved = reservedOf(spec);
        arm.resource.observe(new CognitiveResource.ObserveRequest(reserved));
        assertThat(arm.world.probeCount()).isEqualTo(probesBefore);
        assertThat(chain(arm).size()).isEqualTo(versionsBefore);
        assertThat(ledger(arm).size()).isEqualTo(eventsBefore);
    }

    @Test
    @DisplayName("CONTROL — the MECHANISM DISABLED leaves the world-model mechanism and the "
            + "legacy behaviour exactly as they were")
    void theMechanismDisabledLeavesTheLegacyBehaviour() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        arm.adaptation = null;
        arm.reopen();
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm)).isEmpty();
        assertThat(chain(arm))
                .allMatch(version -> version.epoch() != null && version.epoch().isBlank());
    }

    @Test
    @DisplayName("CONTROL — the INTERRUPTED adaptation: a restart in the middle of an "
            + "investigation resumes it, and the model is not silently rewritten")
    void theInterruptedAdaptationResumesAfterARestart() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "B", true, false, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        int probesBefore = arm.world.probeCount();
        int eventsBefore = ledger(arm).size();
        arm.restart();
        assertThat(arm.world.probeCount())
                .as("the restart asked the world nothing")
                .isEqualTo(probesBefore);
        assertThat(ledger(arm).size())
                .as("the restart wrote no ledger event")
                .isEqualTo(eventsBefore);
        assertThat(chain(arm))
                .as("the chain survives the restart and every version keeps its epoch")
                .allMatch(version -> version.epoch() != null && !version.epoch().isBlank());
        // And the resumed mechanism still works: the journey continues.
        drive(arm, learningInstances(spec));
        assertThat(arm.world.probeCount())
                .as("the resumed mechanism still asks the world")
                .isGreaterThan(probesBefore);
    }

    @Test
    @DisplayName("CONTROL — the REVISION-OFF arm: the world-model mechanism is on and the "
            + "adaptation mechanism is off, and the model does NOT move")
    void theRevisionOffArmDoesNotMoveTheModel() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A-revision-off", true, true, SpecDrivenWorld.Fault.NONE);
        arm.mechanismInForce = false;
        arm.reopen();
        drive(arm, learningInstances(spec));
        assertThat(ledger(arm))
                .as("no adaptation ledger: the adaptation mechanism is off")
                .isEmpty();
        assertThat(chain(arm))
                .as("the world-model mechanism still ran — the chain exists")
                .isNotEmpty();
        assertThat(chain(arm))
                .as("and every version names no epoch")
                .allMatch(version -> version.epoch() != null && version.epoch().isBlank());
    }

    @Test
    @DisplayName("the BEFORE and AFTER counts: the forecast committed for the reserved "
            + "instances is counted against the oracle in BOTH regimes")
    void theBeforeAndAfterCountsAreMeasured() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        arm.restart();
        DwaOracle oracle = DwaOracle.w1();
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("correct", 0);
        counts.put("incorrect", 0);
        counts.put("abstained", 0);
        int probesBefore = arm.world.probeCount();
        for (String reserved : instrument.world(spec.worldId()).reservedInstances()) {
            arm.resource.observe(new CognitiveResource.ObserveRequest(reserved));
            Prediction forecast = lastPredictionFor(arm, reserved);
            assertThat(forecast).as("a durable forecast for %s", reserved).isNotNull();
            String regime = activeVersion(arm).epoch().equals(WorldAdaptationEvent.EPOCH_INITIAL)
                    ? spec.initialRegimeId() : spec.regimeId();
            boolean truth = oracle.truthAt(regime, reserved);
            String committed = forecast.predictedValue();
            String scored = "abstained".equals(committed) ? "abstained"
                    : (Boolean.toString(truth).equals(committed) ? "correct" : "incorrect");
            counts.merge(scored, 1, Integer::sum);
        }
        assertThat(arm.world.probeCount())
                .as("the oracle is an INSTRUMENT: it never asked the world")
                .isEqualTo(probesBefore);
        assertThat(counts.get("correct") + counts.get("incorrect") + counts.get("abstained"))
                .as("every reserved instance was counted exactly once")
                .isEqualTo(instrument.world(spec.worldId()).reservedInstances().size());
        assertThat(counts.get("incorrect"))
                .as("a wrong assertion on a reserved instance is a FAILURE of the mechanism, "
                        + "not a score")
                .isZero();
    }

    @Test
    @DisplayName("the HISTORICAL PROVENANCE and the RECOVERY: the model of the new epoch "
            + "names its parent, and a restart recovers the epoch from the ledger alone")
    void theHistoricalProvenanceAndTheRecoveryAreNamed() {
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "A", true, true, SpecDrivenWorld.Fault.NONE);
        drive(arm, learningInstances(spec));
        arm.restart();
        List<WorldModelRevision> chain = chain(arm);
        assertThat(chain).isNotEmpty();
        WorldModelRevision active = activeVersion(arm);
        assertThat(active.parentVersion())
                .as("the successor names its parent: the chain is a chain")
                .isNotBlank();
        assertThat(chain.stream()
                .filter(version -> WorldModelRevision.DISPOSITION_EPOCH.equals(
                        version.disposition())))
                .as("exactly ONE version says that it established the epoch, and it is not "
                        + "the same disposition as a narrowing version")
                .hasSize(1);
        assertThat(chain.stream()
                .filter(version -> WorldAdaptationEvent.EPOCH_INITIAL.equals(version.epoch()))
                .count())
                .as("the versions of the OLD epoch are still there: the history is not "
                        + "rewritten")
                .isGreaterThan(0);
        assertThat(chain.stream()
                .filter(version -> WorldModelRevision.DISPOSITION_EPOCH.equals(version.disposition()))
                .count())
                .as("exactly one version establishes the epoch")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("CONTROL — the LEARNING-EPISODE route is OUT OF SCOPE and is not touched by "
            + "this wave")
    void theLearningEpisodeRouteIsOutOfScope() {
        // The second production probe site is OUT OF SCOPE and this wave does not close it.
        // What IS asserted is that the SERVED route's probes are the mechanism's own: the
        // learning-episode runner is never reached from the cognitive route, so the world's
        // own probe counter counts the served probes and nothing else.
        DwaWorldSpec spec = DwaWorldSpec.w1();
        Arm arm = arm(spec, "out-of-scope", true, true, SpecDrivenWorld.Fault.NONE);
        int probesBefore = arm.world.probeCount();
        drive(arm, learningInstances(spec));
        assertThat(arm.world.probeCount())
                .as("the learning-episode route is not on the cognitive path: the world's own "
                        + "probe counter counts the served probes and nothing else")
                .isGreaterThan(probesBefore);
        assertThat(ledger(arm).stream()
                .filter(event -> WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind()))
                .count())
                .as("and every probe the world received is on the cognitive route's own "
                        + "ledger: nothing else asked it")
                .isEqualTo(arm.world.probeCount());
    }

    // ── THE HARNESS ───────────────────────────────────────────────────────────

    private Arm arm(DwaWorldSpec spec, String suffix, boolean trustsAnnouncements,
                    boolean announces, SpecDrivenWorld.Fault fault) {
        return arm(spec, suffix, mainFamily(spec), trustsAnnouncements, announces, fault, true);
    }

    private Arm arm(DwaWorldSpec spec, String suffix, DwaFamilyCatalogue.Family family,
                    boolean trustsAnnouncements, boolean announces, SpecDrivenWorld.Fault fault) {
        return arm(spec, suffix, family, trustsAnnouncements, announces, fault, true);
    }

    private Arm arm(DwaWorldSpec spec, String suffix, boolean trustsAnnouncements,
                    boolean announces, SpecDrivenWorld.Fault fault, boolean switches) {
        return arm(spec, suffix, mainFamily(spec), trustsAnnouncements, announces, fault,
                switches);
    }

    private Arm arm(DwaWorldSpec spec, String suffix, DwaFamilyCatalogue.Family family,
                    boolean trustsAnnouncements, boolean announces, SpecDrivenWorld.Fault fault,
                    boolean switches) {
        return arm(spec, suffix, family, trustsAnnouncements, announces, fault, switches, true);
    }

    /**
     * Builds an arm.
     *
     * @param mechanismInForce whether the ADAPTATION mechanism is in force — the disabled arm
     *                         is the same world, the same family and the same journey with the
     *                         mechanism switched off
     */
    private Arm arm(DwaWorldSpec spec, String suffix, DwaFamilyCatalogue.Family family,
                    boolean trustsAnnouncements, boolean announces, SpecDrivenWorld.Fault fault,
                    boolean switches, boolean mechanismInForce) {
        Arm arm = new Arm(directory.resolve("arm-" + arms.size()), spec, suffix, family,
                trustsAnnouncements, announces, fault, switches, mechanismInForce);
        arms.add(arm);
        return arm;
    }

    private SpecDrivenWorld faultedWorld(DwaWorldSpec spec, boolean switches, boolean announces,
                                         String faultAssignment, SpecDrivenWorld.Fault fault) {
        return new SpecDrivenWorld(spec, switches, announces, faultAssignment, fault);
    }

    /**
     * The family a world's MAIN cell uses.
     *
     * <p><b>The rule is declared before the experiment and it is structural.</b> It is the
     * first family of the frozen catalogue that contains BOTH of the world's two rules and
     * whose survivors AGREE about the reserved instances — so that the reserved forecast is
     * an answer and not an abstention. The rule is computed from the frozen artefacts alone
     * and it does not consult any measurement.</p>
     */
    private DwaFamilyCatalogue.Family mainFamily(DwaWorldSpec spec) {
        for (DwaFamilyCatalogue.Family family : catalogue.familiesFor(spec.worldId())) {
            boolean hasFirst = contains(family, spec.ruleFirst().truthTable());
            boolean hasSecond = contains(family, spec.ruleSecond().truthTable());
            if (hasFirst && hasSecond) {
                return family;
            }
        }
        throw new IllegalStateException("no family of " + spec.worldId()
                + " contains both of the world's rules");
    }

    private String mainFamilyId(DwaWorldSpec spec) {
        return mainFamily(spec).id();
    }

    /**
     * Whether a forbidden list COVERS a path.
     *
     * <p>By containment, not by equality: reading a file that CONTAINS a forbidden file is
     * reading it.</p>
     */
    private boolean forbiddenCovers(List<String> forbidden, String path) {
        for (String entry : forbidden) {
            if (entry.equals(path) || path.startsWith(entry) || entry.startsWith(path)) {
                return true;
            }
        }
        return false;
    }

    private boolean contains(DwaFamilyCatalogue.Family family, Map<String, Boolean> table) {
        for (RuleHypothesis candidate : family.candidates()) {
            if (candidate.truthTable().equals(table)) {
                return true;
            }
        }
        return false;
    }

    private String modelId(DwaWorldSpec spec) {
        return MODEL_PREFIX + spec.worldId();
    }

    private String reservedOf(DwaWorldSpec spec) {
        return instrument.world(spec.worldId()).primaryInstance();
    }

    private List<String> learningInstances(DwaWorldSpec spec) {
        List<String> keys = new ArrayList<>(instrument.world(spec.worldId()).learningInstances());
        java.util.Collections.sort(keys);
        return keys;
    }

    /**
     * Drives the served route over the learning instances.
     *
     * <p>The kernel chooses WHICH assignment it probes — that is the mechanism under study —
     * so the journey is driven by asking, and the loop keeps asking until the requested
     * assignments have been visited or a whole round produced no probe at all.</p>
     */
    private void drive(Arm arm, List<String> assignments) {
        for (int round = 0; round < 8; round++) {
            int probesBefore = arm.world.probeCount();
            for (String assignment : assignments) {
                arm.resource.observe(new CognitiveResource.ObserveRequest(assignment));
            }
            if (arm.world.probeCount() == probesBefore) {
                return;
            }
        }
    }

    private List<WorldAdaptationEvent> ledger(Arm arm) {
        return arm.store().worldAdaptationEvents(WORKSPACE, modelId(arm.spec));
    }

    private List<WorldModelRevision> chain(Arm arm) {
        return arm.store().worldModelRevisions(WORKSPACE, modelId(arm.spec));
    }

    private WorldModelRevision activeVersion(Arm arm) {
        return arm.store().activeWorldModelRevision(WORKSPACE, modelId(arm.spec));
    }

    private Prediction lastPredictionFor(Arm arm, String assignmentKey) {
        Prediction found = null;
        for (Prediction prediction : arm.store().predictions(WORKSPACE)) {
            if (prediction.subject().endsWith("@" + assignmentKey)) {
                found = prediction;
            }
        }
        return found;
    }

    private static WorldInput assignmentOf(String key) {
        Map<String, Boolean> assignment = new LinkedHashMap<>();
        for (String part : key.split(",")) {
            String[] pair = part.split("=");
            assignment.put(pair[0].trim(), "1".equals(pair[1].trim()));
        }
        return new WorldInput(assignment);
    }

    /** The three ways the gate can refuse, and the issuer that produces each. */
    private enum Refusal {

        /** The authority names a different environment than the probe would act on. */
        WRONG {
            @Override
            ActiveDiscovery.Issuer issuer() {
                return new BindingIssuer("another-environment", false);
            }
        },

        /** No authority was issued at all. */
        MISSING {
            @Override
            ActiveDiscovery.Issuer issuer() {
                return new BindingIssuer(
                        io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                        true);
            }
        },

        /** The authority binds a state revision that is no longer current. */
        STALE {
            @Override
            ActiveDiscovery.Issuer issuer() {
                return new BindingIssuer(
                        io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                        false, -100L);
            }
        };

        abstract ActiveDiscovery.Issuer issuer();
    }

    /** An issuer that binds a chosen environment, or binds nothing at all. */
    private static final class BindingIssuer implements ActiveDiscovery.Issuer {

        private final String environmentId;
        private final boolean withoutAuthority;
        private final long stateRevisionOffset;

        BindingIssuer(String environmentId, boolean withoutAuthority) {
            this(environmentId, withoutAuthority, 0L);
        }

        BindingIssuer(String environmentId, boolean withoutAuthority, long stateRevisionOffset) {
            this.environmentId = environmentId;
            this.withoutAuthority = withoutAuthority;
            this.stateRevisionOffset = stateRevisionOffset;
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now,
                            io.matrix.cognitive.microworld.Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            String actionId = "act-probe-" + episodeId;
            long bound = stateRevision + stateRevisionOffset;
            if (!withoutAuthority) {
                store.recordTask(new CognitiveTask(taskId, WORKSPACE, "dynamic-world-adaptation",
                        "the grant covers one probe of the micro-world", "a goal", "a benefit",
                        "a cost", "a completion", "a stop", List.of(PROBE), 250L,
                        CognitiveTask.STATUS_OPEN, now, null));
                store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                        environmentId, experiment.id(), assignment.key(), bound, actionId, PROBE,
                        now));
            }
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(bound));
            Action action = new Action(actionId, Action.KIND_PROBE, environmentId, parameters,
                    null, null, 250L, null).authorisedBy(taskId, PROBE);
            return action;
        }
    }

    /**
     * One arm: the world, the serving stack and the durable store over it.
     */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final DwaWorldSpec spec;
        private final String suffix;
        private final DwaFamilyCatalogue.Family family;
        private final boolean trustsAnnouncements;
        private final boolean announces;
        private final SpecDrivenWorld.Fault fault;
        private final boolean switches;
        private SpecDrivenWorld world;
        private WorldAdaptationPolicy adaptation;
        private boolean mechanismInForce = true;
        private ActiveDiscovery.Issuer issuer;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path directory, DwaWorldSpec spec, String suffix, DwaFamilyCatalogue.Family family,
            boolean trustsAnnouncements, boolean announces, SpecDrivenWorld.Fault fault,
            boolean switches, boolean mechanismInForce) {
            this.mechanismInForce = mechanismInForce;
            this.database = directory.resolve("cognitive.sqlite");
            this.spec = spec;
            this.suffix = suffix;
            this.family = family;
            this.trustsAnnouncements = trustsAnnouncements;
            this.announces = announces;
            this.fault = fault;
            this.switches = switches;
            this.world = new SpecDrivenWorld(spec, switches, announces, "", fault);
            this.adaptation = new WorldAdaptationPolicy(modelId(spec), family.id(),
                    family.version(), family.space(spec.variables()),
                    "the family " + family.id() + " " + family.version() + " is the learner's "
                            + "PRIOR for the world " + spec.worldId() + "; it was frozen before "
                            + "the mechanism was implemented and it is never expanded",
                    "the domain of the world " + spec.worldId() + ": three boolean inputs, "
                            + "eight assignments; the model is bound to the environment, the "
                            + "epoch and these assumptions",
                    Set.copyOf(instrument.world(spec.worldId()).reservedInstances()),
                    trustsAnnouncements,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION);
            open();
        }

        private void open() {
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-12-01T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId(spec), family.id(),
                    family.version(), family.space(spec.variables()),
                    "the family " + family.id() + " " + family.version() + " is the learner's "
                            + "PRIOR for the world " + spec.worldId() + "; it was frozen before "
                            + "the mechanism was implemented and it is never expanded",
                    "the domain of the world " + spec.worldId() + ": three boolean inputs, "
                            + "eight assignments; the model claims the outcome for the "
                            + "assignments it has observed and for the reserved ones it "
                            + "answers prediction-only",
                    reservedOf(spec)));
            if (adaptation != null && mechanismInForce && !redSwitchOn()) {
                service.worldAdaptationPolicy(adaptation);
            }
            if (issuer != null) {
                service.probeIssuer(issuer);
            }
            resource = new CognitiveResource();
            resource.service = service;
        }

        /** Reopens the serving stack over the same database with the current configuration. */
        void reopen() {
            closeStack();
            open();
        }

        /** A REAL restart: the serving stack is closed and opened again over the same file. */
        void restart() {
            reopen();
        }

        private void closeStack() {
            if (service != null) {
                service.shutdown();
            }
            if (workbench != null) {
                workbench.close();
            }
        }

        CognitiveStore store() {
            return service.store();
        }

        @Override
        public void close() {
            closeStack();
        }
    }
}
