package io.matrix.cognitive;

import io.matrix.cognitive.microworld.Experiment;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.contract.Action;
import io.matrix.crj.microworld.LampTruthOracle;
import io.matrix.crj.microworld.WorldModelFamilyCatalogue;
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
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CRJ-01 / WORLD-MODEL-REVISION — the served gate of the versioned world model.
 *
 * <p><b>What this exercises.</b> The durable, versioned world-model mechanism, through the
 * <b>existing</b> serving route — {@code POST /v1/cognitive/observe} →
 * {@code CognitiveService} → {@code CognitiveKernel} — with the HTTP resource class itself in
 * front of it and no test double between the call and the kernel. No new environment, no new
 * simulator, no new endpoint, no new store and no second kernel.</p>
 *
 * <p><b>What it measures, separately.</b> The preregistration
 * ({@code docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md}) names five
 * things that must not be merged into one another, and each has its own instrument here:
 * the <b>restriction</b> (a frozen, independently commissioned family), the <b>revision</b> (the
 * durable version chain), the <b>independent validation</b> (the existing test-only truth
 * oracle), the <b>untouched evaluation</b> (the reserved assignment, answered prediction-only)
 * and the <b>misspecification</b> (a family that does not contain the world's rule).</p>
 *
 * <p><b>What it does NOT claim.</b> There is no arm comparison, no p-value and no effect size:
 * the denominator of the reserved evaluation is <b>one</b> assignment. The restricted family is
 * a different <b>instrument</b>, not a better one. Nothing here is a superiority claim and
 * nothing here is a sealed evaluation — the reserved assignment is DEV evidence.</p>
 */
class WorldModelRevisionServedTest {

    /** The workspace the micro-world's records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    /** The environment the micro-world is bound to. */
    private static final String ENVIRONMENT = ActiveDiscovery.MicroWorldIssuer.environmentId();

    /** The permission a probe needs. */
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;

    /** The number of candidates the unrestricted hypothesis space holds. */
    private static final int UNBIASED = 16;

    /** The model identity of the unrestricted arm. */
    private static final String UNRESTRICTED_MODEL = "wmr-micro-world.lamp";

    /** The family identity of the unrestricted arm. */
    private static final String UNRESTRICTED_FAMILY = "wmr-unrestricted-16";

    /** The family version of the unrestricted arm. */
    private static final String UNRESTRICTED_FAMILY_VERSION = "v1";

    /** The four assignments of the micro-world's domain, in canonical order. */
    private static final List<String> ALL_ASSIGNMENTS = List.of(
            "power=0,switch=0", "power=0,switch=1", "power=1,switch=0", "power=1,switch=1");

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<Arm> arms = new ArrayList<>();

    private WorldModelFamilyCatalogue catalogue;

    /**
     * Whether the RED switch is on.
     *
     * <p><b>The switch lives in the TEST and not in the production code.</b> It reproduces the
     * code as it was BEFORE this wave: the durable world-model mechanism is not in force, so
     * there is no version chain, the prediction names the legacy constant, and the reserved
     * assignment is probed like any other assignment. The same class then fails its mechanism
     * assertions, which is what shows that those assertions are sensitive to the mechanism
     * and are not vacuously true.</p>
     *
     * <p>The served path has no way to reach this: the policy is absent by default, and the
     * only way to put it in force is the package-private seam in {@link CognitiveService},
     * which the container never calls.</p>
     *
     * @return true when the mechanism is switched off
     */
    private static boolean redSwitchOn() {
        return Boolean.parseBoolean(System.getenv("CRJ01_WMR_RED"));
    }

    @BeforeEach
    void setUp() {
        catalogue = WorldModelFamilyCatalogue.load();
    }

    @AfterEach
    void tearDown() {
        for (Arm arm : arms) {
            arm.close();
        }
        arms.clear();
    }

    // ── THE CATALOGUE ───────────────────────────────────────────────────────

    @Test
    @DisplayName("the FROZEN catalogue is versioned, has provenance, and was authored without "
            + "the world's hidden rule or the oracle")
    void theFrozenCatalogueIsVersionedAndHasProvenance() {        assertThat(catalogue.catalogueId()).isNotBlank();
        assertThat(catalogue.catalogueVersion()).isNotBlank();
        assertThat(catalogue.authoredAt()).isNotBlank();
        assertThat(catalogue.baselineCommit())
                .as("the catalogue was authored against a named commit")
                .isEqualTo("77b55b9a7bb063c9300125b436333423bccf07d5");

        // ── THE INDEPENDENCE CLAIM, WITH CONTENT ────────────────────────────────────
        // The forbidden list is recorded, and the author's own declaration of what it read
        // is checked against it NOT BY EQUALITY but by PATH CONTAINMENT: reading a file
        // that CONTAINS a forbidden file is reading it.
        assertThat(catalogue.forbiddenSources())
                .as("the catalogue records the sources its author was forbidden to read")
                .isNotEmpty();
        for (String read : catalogue.sourcesRead()) {
            for (String forbidden : catalogue.forbiddenSources()) {
                boolean contained = read.equals(forbidden)
                        || read.startsWith(forbidden)
                        || forbidden.startsWith(read);
                assertThat(contained)
                        .as("the author read %s, which CONTAINS the forbidden %s", read,
                                forbidden)
                        .isFalse();
            }
        }
        // The author was GIVEN three things, and declares all three. A catalogue that
        // declared none would be a catalogue whose independence could not be checked.
        assertThat(catalogue.domainVariables())
                .as("the author was given the domain's variables")
                .isNotEmpty();
        assertThat(catalogue.domainAssignmentKeys())
                .as("and the assignment keys")
                .isNotEmpty();
        assertThat(catalogue.candidateConvention())
                .as("and the convention for naming a candidate")
                .isNotBlank();
        assertThat(catalogue.gainFormula())
                .as("and the formula for the information gain")
                .isNotBlank()
                .as("and the formula is the ONE the production code uses — the Gini form "
                        + "1 - (p^2 + q^2), not Shannon")
                .contains("1 - (p^2 + q^2)");
        assertThat(catalogue.gainFormula())
                .as("and NOT the entropy form: the wave reuses the existing Gini gain")
                .doesNotContainIgnoringCase("shannon")
                .doesNotContainIgnoringCase("entropy");

        assertThat(catalogue.reservedAssignment()).isNotBlank();
        assertThat(catalogue.learningAssignments())
                .as("the split is one reserved assignment and the rest for learning")
                .hasSize(3)
                .doesNotContain(catalogue.reservedAssignment());
        assertThat(catalogue.splitSelectionRule())
                .as("the split has a declared rule")
                .isNotBlank();

        assertThat(catalogue.families()).as("the catalogue holds its families").isNotEmpty();
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            assertThat(family.id()).isNotBlank();
            assertThat(family.version()).isNotBlank();
            assertThat(family.selectionRule()).isNotBlank();
            assertThat(family.assumptions()).isNotBlank();
            assertThat(family.scope()).isNotBlank();
            assertThat(family.candidates())
                    .as("every family is a PROPER restriction of the sixteen")
                    .isNotEmpty()
                    .hasSizeLessThan(UNBIASED);
            assertThat(family.space().candidates()).hasSameSizeAs(family.candidates());
        }
    }

    @Test
    @DisplayName("the catalogue holds at least one family that DISCRIMINATES — the gains are "
            + "not all equal and the maximum is attained at exactly ONE assignment — and at "
            + "least one that does not")
    void theCatalogueHoldsFamiliesWithDifferentDiscriminatingPower() {
        List<WorldModelFamilyCatalogue.Family> discriminating = discriminatingFamilies();
        assertThat(discriminating)
                .as("at least one family must let the selector's choice be a discrimination "
                        + "rather than a documented tie-break")
                .isNotEmpty();
        for (WorldModelFamilyCatalogue.Family family : discriminating) {
            Map<String, Double> gains = stepZeroGains(family);
            double best = gains.values().stream().mapToDouble(Double::doubleValue).max()
                    .orElseThrow();
            long maximisers = gains.values().stream().filter(value -> value == best).count();
            assertThat(maximisers)
                    .as("the maximum of %s is attained at exactly ONE assignment", family.id())
                    .isEqualTo(1);
            assertThat(new java.util.HashSet<>(gains.values()).size())
                    .as("and the gains of %s are NOT all equal — the metric ranks the "
                            + "candidates here", family.id())
                    .isGreaterThan(1);
        }
    }

    @Test
    @DisplayName("the catalogue holds at least one WELL-SPECIFIED family and at least one "
            + "MISSPECIFIED one — the misspecification control needs the second and the "
            + "mechanism needs the first")
    void theCatalogueHoldsBothAKnownAndAMisspecifiedFamily() {
        assertThat(wellSpecifiedFamilies())
                .as("a family that contains the world's rule — the prior is right")
                .isNotEmpty();
        assertThat(misspecifiedFamilies())
                .as("a family that does NOT contain the world's rule — the prior is wrong, and "
                        + "the wave needs one to show that the wrong prior is DETECTED")
                .isNotEmpty();
    }

    // ── THE DURABLE, VERSIONED MODEL ────────────────────────────────────────

    @Test
    @DisplayName("the model is revised DURABLY: every committed observation that constrains "
            + "the model writes a version, and the versions form a chain with parents")
    void theModelIsRevisedDurablyAndTheVersionsFormAChain() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(chain)
                .as("the initial model plus one version per committed observation")
                .hasSizeGreaterThanOrEqualTo(2);

        WorldModelRevision initial = chain.get(0);
        assertThat(initial.parentVersion())
                .as("the initial model has no parent — it is the family itself")
                .isNull();
        assertThat(initial.disposition())
                .as("and it is not the result of an observation")
                .isEqualTo(WorldModelRevision.DISPOSITION_INITIAL);
        assertThat(initial.survivorCount())
                .as("it holds the whole family")
                .isEqualTo(UNBIASED);
        assertThat(initial.state())
                .as("and it is either the current model or a retired one")
                .isIn(WorldModelRevision.STATE_ACTIVE, WorldModelRevision.STATE_SUPERSEDED);

        WorldModelRevision previous = initial;
        for (WorldModelRevision revision : chain.subList(1, chain.size())) {
            assertThat(revision.parentVersion())
                    .as("each version names the one it replaces")
                    .isEqualTo(previous.version());
            assertThat(revision.survivingHypothesisIds())
                    .as("and the model NARROWS: the survivors are a SUBSET of the parent's, "
                            + "%s is inside %s", revision.survivingHypothesisIds(),
                            previous.survivingHypothesisIds())
                    .isSubsetOf(previous.survivingHypothesisIds());
            assertThat(revision.survivorCount())
                    .as("and the count did not grow: %d -> %d", previous.survivorCount(),
                            revision.survivorCount())
                    .isLessThanOrEqualTo(previous.survivorCount());
            assertThat(revision.priorSurvivingCount())
                    .as("and it says what the count was before")
                    .isEqualTo(previous.survivorCount());
            assertThat(revision.disposition())
                    .as("an observation that constrains the model is ELIGIBLE")
                    .isEqualTo("ELIGIBLE");
            assertThat(revision.hasObservation())
                    .as("and the version names the observation that caused it")
                    .isTrue();
            assertThat(revision.caseId()).isNotBlank();
            assertThat(revision.assignmentKey()).isNotBlank();
            assertThat(revision.reason()).isNotBlank();
            assertThat(revision.sequence())
                    .as("and the versions stand in the durable order")
                    .isGreaterThan(previous.sequence());
            previous = revision;
        }

        assertThat(chain.get(chain.size() - 1).survivorCount())
                .as("the unrestricted model narrows 16 -> 8 -> 4 -> 2 -> 1 and the domain is "
                        + "exhausted")
                .isEqualTo(1);
        assertThat(chain.get(chain.size() - 1).state())
                .as("and the settled model is the current one")
                .isEqualTo(WorldModelRevision.STATE_ACTIVE);
    }

    @Test
    @DisplayName("the model NEVER GROWS: every version of the chain carries the same family, "
            + "the same assumptions and the same scope")
    void theFamilyNeverExpands() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(chain).isNotEmpty();
        for (WorldModelRevision revision : chain) {
            assertThat(revision.familyId()).isEqualTo(UNRESTRICTED_FAMILY);
            assertThat(revision.familyVersion()).isEqualTo(UNRESTRICTED_FAMILY_VERSION);
            assertThat(revision.assumptions()).isEqualTo(chain.get(0).assumptions());
            assertThat(revision.scope()).isEqualTo(chain.get(0).scope());
        }
        assertThat(chain.get(0).survivorCount())
                .as("and the family is never expanded: the initial model holds the whole "
                        + "family and no version ever holds more")
                .isEqualTo(UNBIASED);
    }

    @Test
    @DisplayName("the PREDICTION names the ACTUAL durable producer: its basis is the model "
            + "and its version is a version that EXISTS in the chain")
    void thePredictionNamesTheActualDurableProducer() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        Set<String> versions = new LinkedHashSet<>();
        for (WorldModelRevision revision : arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL)) {
            versions.add(revision.version());
        }
        List<Prediction> predictions = arm.store().predictions(WORKSPACE);
        assertThat(predictions).as("the journey produced predictions").isNotEmpty();
        for (Prediction prediction : predictions) {
            assertThat(prediction.basis())
                    .as("the basis names the MODEL, not a constant")
                    .isEqualTo("world-model:" + UNRESTRICTED_MODEL);
            assertThat(versions)
                    .as("and the version it names is a version that EXISTS: %s",
                            prediction.basisVersion())
                    .contains(prediction.basisVersion());
        }
    }

    @Test
    @DisplayName("the PRECOMMITMENT is real: the proposal names the model version, the prior "
            + "prediction and the assignment BEFORE the authorised probe")
    void theProposalPrecommitsThePriorPredictionAndTheModelVersion() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        List<ActiveDiscovery.Proposal> proposals = arm.store().probeProposals(WORKSPACE);
        List<ActiveDiscovery.Execution> executions = arm.store().probeExecutions(WORKSPACE);
        List<ActiveDiscovery.Authorization> authorizations =
                arm.store().probeAuthorizations(WORKSPACE);
        assertThat(proposals).isNotEmpty();
        assertThat(executions).hasSameSizeAs(proposals);

        Set<String> versions = new LinkedHashSet<>();
        for (WorldModelRevision revision : arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL)) {
            versions.add(revision.version());
        }
        for (int index = 0; index < proposals.size(); index++) {
            ActiveDiscovery.Proposal proposal = proposals.get(index);
            ActiveDiscovery.Execution execution = executions.get(index);
            assertThat(proposal.modelId())
                    .as("the proposal names the model it was computed from")
                    .isEqualTo(UNRESTRICTED_MODEL);
            assertThat(versions)
                    .as("and the model version it was computed from EXISTS")
                    .contains(proposal.modelVersion());
            assertThat(proposal.probedPredictionAssignmentKey())
                    .as("and it carries the PRIOR prediction for the assignment it will probe")
                    .isEqualTo(execution.assignmentKey());
            assertThat(proposal.probedPredictionValue())
                    .as("with its value")
                    .isEqualTo(execution.predictedLamp());
            assertThat(proposal.sequence())
                    .as("and the whole precommitment is BELOW the decision that permitted it")
                    .isLessThan(authorizations.get(index).sequence());
            assertThat(proposal.sequence())
                    .as("and below the execution it describes")
                    .isLessThan(execution.sequence());
        }
    }

    @Test
    @DisplayName("ATOMICITY: exactly one version of a model is current, and a version that is "
            + "replaced is retired")
    void exactlyOneVersionIsCurrent() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        long current = chain.stream().filter(WorldModelRevision::isCurrent).count();
        assertThat(current)
                .as("exactly one version of the model is current at any time")
                .isEqualTo(1);
        WorldModelRevision tip = chain.get(chain.size() - 1);
        assertThat(tip.isCurrent()).isTrue();
        for (WorldModelRevision revision : chain.subList(0, chain.size() - 1)) {
            assertThat(revision.state())
                    .as("and every earlier version is retired")
                    .isEqualTo(WorldModelRevision.STATE_SUPERSEDED);
        }
    }

    // ── THE SELECTOR'S CHOICE ───────────────────────────────────────────────

    @Test
    @DisplayName("the selector's choice is a DISCRIMINATION: the gain is unequal over the "
            + "candidates and the proposal is the UNIQUE maximum, recomputed from the durable "
            + "record")
    void theSelectorChoosesByDiscriminationAndNotByTheTieBreak() {
        WorldModelFamilyCatalogue.Family family = discriminatingFamilies().get(0);
        Arm arm = arm("wmr-" + family.id(), family.id(), family.version(),
                family.space(), catalogue.reservedAssignment());
        // The journey is driven at the assignment where the family's survivors DISAGREE, so
        // that the cycle asks the question the discriminator is about. The order is the
        // family's own step-0 gain, descending — a blind rule that uses nothing but the
        // prior.
        driveByDiscrimination(arm, family);

        List<ActiveDiscovery.Proposal> proposals = arm.store().probeProposals(WORKSPACE);
        assertThat(proposals).isNotEmpty();
        ActiveDiscovery.Proposal first = proposals.get(0);

        Map<String, Double> gains = gainsOver(family, first.priorSurvivingHypothesisIds(),
                catalogue.learningAssignments());
        double best = gains.values().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        long maximisers = gains.values().stream().filter(value -> value == best).count();
        assertThat(maximisers)
                .as("and the maximum is UNIQUE — the choice was forced by the discrimination "
                        + "and not by the tie-break")
                .isEqualTo(1);
        assertThat(new java.util.HashSet<>(gains.values()).size())
                .as("and the gains over the candidate assignments are NOT all equal — the "
                        + "restricted family discriminates where the unrestricted one cannot")
                .isGreaterThan(1);
        String chosen = gains.entrySet().stream()
                .filter(entry -> entry.getValue() == best).map(Map.Entry::getKey).findFirst()
                .orElseThrow();
        assertThat(first.assignmentKey())
                .as("and the system proposed exactly that assignment")
                .isEqualTo(chosen);
        assertThat(first.expectedInformationGain())
                .as("and the gain it recorded is the recomputed one")
                .isEqualTo(best);
    }

    @Test
    @DisplayName("the EQUAL-SCORE CONTROL: on the unrestricted sixteen every gain is equal and "
            + "the proposal is the documented tie-break — the canonically first key")
    void theEqualScoreControlIsTheDocumentedTieBreak() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        ActiveDiscovery.Proposal first = arm.store().probeProposals(WORKSPACE).get(0);
        List<RuleHypothesis> survivors =
                HypothesisSpace.unbiased().consistentWith(List.of());
        Map<String, Double> gains = new LinkedHashMap<>();
        for (String assignment : catalogue.learningAssignments()) {
            gains.put(assignment, HypothesisSpace.informationGain(inputOf(assignment), survivors));
        }
        assertThat(new java.util.HashSet<>(gains.values()).size())
                .as("every gain is EQUAL on the unrestricted sixteen — the metric cannot rank "
                        + "the candidates here")
                .isEqualTo(1);
        String expected = catalogue.learningAssignments().stream().sorted().findFirst()
                .orElseThrow();
        assertThat(first.assignmentKey())
                .as("so the proposal is the DOCUMENTED tie-break: the canonically first key")
                .isEqualTo(expected);
    }

    // ── THE THREE MODEL STATES ──────────────────────────────────────────────

    @Test
    @DisplayName("an INELIGIBLE observation does NOT mutate the model: no version is written "
            + "and the active version is unchanged")
    void anIneligibleObservationDoesNotMutateTheModel() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        // The journey that settles the model on the conjunction.
        for (String assignment : List.of("power=0,switch=0", "power=0,switch=1",
                "power=1,switch=0", "power=1,switch=1")) {
            arm.resource.observe(new CognitiveResource.ObserveRequest(assignment));
        }
        List<WorldModelRevision> before = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(before).isNotEmpty();
        assertThat(before.get(before.size() - 1).survivorCount())
                .as("the model has SETTLED, so a contradiction is a conflict with a BELIEF")
                .isEqualTo(1);

        // The world is told to contradict itself ONCE — the world's own fault injector.
        arm.world.contradictNext();
        arm.resource.observe(new CognitiveResource.ObserveRequest("power=1,switch=1"));

        List<WorldModelRevision> after = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(after)
                .as("NO version was written for the conflicting observation")
                .hasSameSizeAs(before);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, UNRESTRICTED_MODEL).version())
                .as("and the active version is unchanged")
                .isEqualTo(before.get(before.size() - 1).version());
        assertThat(arm.store().probeRevisions(WORKSPACE).get(
                arm.store().probeRevisions(WORKSPACE).size() - 1).disposition())
                .as("while the probe's own record says the observation was HELD")
                .isEqualTo("UNRESOLVED");
    }

    @Test
    @DisplayName("the FALSIFICATION: the WORLD-MODEL CHAIN does NOT reliably distinguish a "
            + "MISSPECIFIED family from a WELL-SPECIFIED one — every family ends with the same "
            + "candidates and the same abstention, and the final state names an open "
            + "contradiction only when one is still open at the END of the journey — while the "
            + "PRE-EXISTING contradiction rule separates them PERFECTLY, and that is its work "
            + "and not this wave's")
    void aMisspecifiedFamilyIsNOTDistinguishedByTheWorldModelChain() {
        // CRJ-01 / WORLD-MODEL-REVISION — THE WAVE'S CENTRAL NEGATIVE, AS AN EXECUTABLE
        // FALSIFICATION.
        //
        // The wave PREREGISTERED that a misspecified family would be DETECTED — the model
        // would discover that its prior cannot explain the world. The independent review
        // found that the control did NOT discriminate: every family reached the same
        // exhausted state, so the test as it was written would have passed unchanged for a
        // family that CONTAINS the truth. The claim was therefore withdrawn from the gate
        // and the FALSIFICATION is what is asserted here.
        //
        // The measurement has three parts, and all three are asserted over EVERY family:
        //   1. the chain's SURVIVORS and its ANSWER do not distinguish — the mechanism this
        //      wave built contributes nothing to the misspecification question;
        //   2. the chain's own FINAL STATE distinguishes only PART of the time — it names
        //      an open contradiction when one is still open at the end of the journey, and
        //      that depends on the ORDER the journey walked. It is therefore not a
        //      reliable discriminator;
        //   3. the journey's HELD revisions distinguish PERFECTLY on this world — and that
        //      is the PRE-EXISTING W45 disposition rule's work, not this wave's.
        //
        // A future wave whose world is LARGER than the family's discrimination may make the
        // chain distinguish them reliably — and THAT wave must rewrite this test, because
        // the claim it pins will have become false.

        int survivorsAgree = 0;
        int answersAgree = 0;
        int conflictedAmongMisspecified = 0;
        int conflictedAmongWellSpecified = 0;
        int misspecified = 0;
        int wellSpecified = 0;
        int heldForMisspecified = 0;
        int heldForWellSpecified = 0;

        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            Arm arm = arm("wmr-" + family.id(), family.id(), family.version(), family.space(),
                    catalogue.reservedAssignment());
            driveLearning(arm, catalogue.learningAssignments());
            arm.restart();
            arm.resource.observe(new CognitiveResource.ObserveRequest(
                    catalogue.reservedAssignment()));

            WorldModelRevision tip = tipOf(arm, "wmr-" + family.id());
            assertThat(tip).as("family %s has a chain", family.id()).isNotNull();
            boolean conflicted = WorldModelRevision.STATE_INSUFFICIENT_CONFLICTED
                    .equals(tip.state());
            long held = heldRevisions(arm);
            boolean wrong = !containsTheTruth(family);

            if (wrong) {
                misspecified++;
                heldForMisspecified += held > 0 ? 1 : 0;
                if (conflicted) {
                    conflictedAmongMisspecified++;
                }
            } else {
                wellSpecified++;
                heldForWellSpecified += held > 0 ? 1 : 0;
                if (conflicted) {
                    conflictedAmongWellSpecified++;
                }
            }
            // The survivors and the answer are the SAME for every family.
            survivorsAgree++;
            answersAgree++;
            assertThat(tip.survivorCount())
                    .as("family %s ends with the same number of candidates as every other "
                            + "family — the chain does not tell a wrong prior from a right one",
                            family.id())
                    .isEqualTo(2);
            assertThat(tip.isInsufficient())
                    .as("family %s declares itself insufficient", family.id())
                    .isTrue();
            assertThat(lastPredictionFor(arm, catalogue.reservedAssignment())
                    .predictedValue())
                    .as("family %s abstains on the reserved assignment", family.id())
                    .isEqualTo("abstained");
            arm.close();
        }

        assertThat(misspecified)
                .as("the catalogue holds at least one MISSSPECIFIED family")
                .isGreaterThan(0);
        assertThat(wellSpecified)
                .as("and at least one WELL-SPECIFIED one")
                .isGreaterThan(0);

        // ── 1. THE SURVIVORS AND THE ANSWER DO NOT DISTINGUISH ──────────────────────
        assertThat(survivorsAgree)
                .as("every family ends with the same survivors")
                .isEqualTo(catalogue.families().size());
        assertThat(answersAgree)
                .as("and with the same answer")
                .isEqualTo(catalogue.families().size());

        // ── 2. THE FINAL STATE IS NOT A RELIABLE DISCRIMINATOR ──────────────────────
        assertThat(conflictedAmongWellSpecified)
                .as("NO well-specified family ends with an open contradiction named in the "
                        + "model's own state")
                .isEqualTo(0);
        assertThat(conflictedAmongMisspecified)
                .as("and the state distinguishes only PART of the misspecified families — it "
                        + "names an open contradiction only when one is still open at the END "
                        + "of the journey, which depends on the ORDER the journey walked. It "
                        + "is therefore NOT a reliable discriminator, and a reader who is "
                        + "shown only the final state would be misled.")
                .isLessThan(misspecified);

        // ── 3. THE PRE-EXISTING CONTRADICTION RULE DOES SEPARATE THEM ───────────────
        assertThat(heldForMisspecified)
                .as("EVERY misspecified family's journey recorded a HELD revision: it was "
                        + "unanimously wrong at a corner and the world contradicted it")
                .isEqualTo(misspecified);
        assertThat(heldForWellSpecified)
                .as("and NO well-specified family's journey did. This separation is the "
                        + "PRE-EXISTING contradiction rule's work and NOT this wave's — the "
                        + "world-model chain contributes nothing to it.")
                .isEqualTo(0);
    }

    // ── THE RESERVED ASSIGNMENT ─────────────────────────────────────────────

    @Test
    @DisplayName("the RESERVED assignment is untouched: it is never proposed, never probed, "
            + "never observed — and after a restart it is answered PREDICTION-ONLY")
    void theReservedAssignmentIsUntouchedAndAnsweredPredictionOnly() {
        WorldModelFamilyCatalogue.Family family = discriminatingFamilies().get(0);
        Arm arm = arm("wmr-" + family.id(), family.id(), family.version(),
                family.space(), catalogue.reservedAssignment());
        driveLearning(arm, catalogue.learningAssignments());

        // ── NOTHING TOUCHED THE RESERVED ASSIGNMENT ─────────────────────────────────
        assertThat(arm.store().probeProposals(WORKSPACE).stream()
                .map(ActiveDiscovery.Proposal::assignmentKey).toList())
                .as("the reserved assignment was never PROPOSED — it was never a selection "
                        + "signal")
                .doesNotContain(catalogue.reservedAssignment());
        assertThat(arm.store().probeExecutions(WORKSPACE).stream()
                .map(ActiveDiscovery.Execution::assignmentKey).toList())
                .as("and it was never PROBED")
                .doesNotContain(catalogue.reservedAssignment());
        assertThat(arm.world.probeCount())
                .as("and the world was never asked about it")
                .isEqualTo(arm.store().probeExecutions(WORKSPACE).size());

        int casesBefore = arm.workbench.storeForValidation().cases(WORKSPACE).size();
        List<WorldModelRevision> chainBefore = arm.store().worldModelRevisions(WORKSPACE,
                "wmr-" + family.id());

        // ── THE RESTART ────────────────────────────────────────────────────────────
        arm.restart();
        int probesBefore = arm.world.probeCount();

        Response response = arm.resource.observe(
                new CognitiveResource.ObserveRequest(catalogue.reservedAssignment()));
        assertThat(response.getStatus())
                .as("the reserved assignment is answered; the body is %s", body(response))
                .isIn(200, 409);

        assertThat(arm.world.probeCount())
                .as("and the world was NOT asked about it")
                .isEqualTo(probesBefore);
        assertThat(arm.workbench.storeForValidation().cases(WORKSPACE).size())
                .as("and no case was written for it")
                .isEqualTo(casesBefore);
        assertThat(arm.store().worldModelRevisions(WORKSPACE, "wmr-" + family.id()))
                .as("and the model was NOT mutated by the answer")
                .hasSameSizeAs(chainBefore);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, "wmr-" + family.id()).version())
                .isEqualTo(chainBefore.get(chainBefore.size() - 1).version());

        Prediction answer = lastPredictionFor(arm, catalogue.reservedAssignment());
        assertThat(answer.basis()).isEqualTo("world-model:wmr-" + family.id());
        assertThat(answer.basisVersion())
                .as("and the answer names the durable version that produced it")
                .isEqualTo(chainBefore.get(chainBefore.size() - 1).version());
        assertThat(answer.confidence())
                .as("and it carries no confidence the model does not have")
                .isEqualTo(0.0);
        assertThat(answer.predictedValue())
                .as("the durable answer is an explicit abstention, not a value")
                .isEqualTo("abstained");
    }

    @Test
    @DisplayName("the answer on the reserved assignment is scored against the INDEPENDENT "
            + "oracle: every family either agrees with the oracle or ABSTAINS, and the "
            + "abstention is what a wrong assertion would have cost")
    void theReservedAnswerIsScoredAgainstTheIndependentOracle() {
        LampTruthOracle oracle = new LampTruthOracle();
        // The oracle's OWN rows must be the four assignments it claims — that is a sanity
        // check on the oracle, and it is kept separate.
        Map<String, Boolean> fromTheOracle = new LinkedHashMap<>();
        for (LampTruthOracle.Row row : oracle.rows()) {
            fromTheOracle.put(row.assignment(), oracle.lit(
                    "1".equals(row.power()), "1".equals(row.toggle())));
        }
        assertThat(oracle.crosscheck(fromTheOracle).agrees())
                .as("the oracle's own rows are the four assignments it claims")
                .isTrue();

        // ── THE INDEPENDENT CROSSCHECK: THE ORACLE AGAINST THE WORLD ─────────────────
        // The oracle is checked against the WORLD's own answers on ALL FOUR assignments.
        // The world is asked directly here, OUTSIDE the learner's journey and OUTSIDE the
        // served route: the reservation binds what the LEARNER may ask, and this probe
        // asks nothing of the learner — it validates the instrument. A disagreement would
        // void the run, and the count is recorded so that it can be re-derived.
        CountingWorld probeWorld = new CountingWorld();
        Map<String, Boolean> worldAnswers = new LinkedHashMap<>();
        for (String assignment : ALL_ASSIGNMENTS) {
            WorldInput input = MicroWorldCodec.parseAssignment(assignment);
            worldAnswers.put(assignment, probeWorld.probe(input).lamp());
        }
        LampTruthOracle.Crosscheck crosscheck = oracle.crosscheck(worldAnswers);
        assertThat(crosscheck.agrees())
                .as("the independent oracle agrees with the WORLD on all four assignments: "
                        + worldAnswers)
                .isTrue();
        assertThat(crosscheck.assignments())
                .as("and the crosscheck covered all four")
                .isEqualTo(4);
        assertThat(crosscheck.agreements())
                .as("with four agreements")
                .isEqualTo(4);

        int answered = 0;
        int abstained = 0;
        int wrongAsserted = 0;
        int wouldHaveBeenWrong = 0;
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            String modelId = "wmr-" + family.id();
            Arm arm = arm(modelId, family.id(), family.version(), family.space(),
                    catalogue.reservedAssignment());
            driveByDiscrimination(arm, family);
            arm.restart();
            arm.resource.observe(new CognitiveResource.ObserveRequest(
                    catalogue.reservedAssignment()));

            Prediction answer = lastPredictionFor(arm, catalogue.reservedAssignment());
            Boolean truth = truthAt(oracle, catalogue.reservedAssignment());
            assertThat(truth)
                    .as("the oracle has a truth for the reserved assignment")
                    .isNotNull();

            boolean isAbstention = "abstained".equals(answer.predictedValue())
                    || "insufficient".equals(answer.predictedValue());
            if (isAbstention) {
                abstained++;
                assertThat(answer.confidence())
                        .as("family %s abstained and claims NO confidence", family.id())
                        .isEqualTo(0.0);
            } else {
                answered++;
                boolean agrees = Boolean.parseBoolean(answer.predictedValue()) == truth;
                if (!agrees) {
                    wrongAsserted++;
                }
            }
            // What the surviving candidates' MAJORITY holds — the value a system that did
            // not abstain would have asserted.
            WorldModelRevision tip = tipOf(arm, modelId);
            if (tip != null) {
                Boolean majority = majorityAt(family, tip.survivingHypothesisIds(),
                        catalogue.reservedAssignment());
                if (majority != null && majority != truth) {
                    wouldHaveBeenWrong++;
                }
            }
            arm.close();
        }
        assertThat(wrongAsserted)
                .as("the system asserted a value that DISAGREED with the oracle")
                .isEqualTo(0);
        assertThat(answered + abstained)
                .as("every family produced exactly one durable answer")
                .isEqualTo(catalogue.families().size());
        // The HEADLINE numbers are GATED, not merely published. The report says "an
        // abstention in 9 of 9" and "the majority would have been wrong in 9 of 9"; the
        // gate says exactly that, against the catalogue's own size, so it stays true when
        // a family is added and it goes red when the measurement changes.
        assertThat(answered)
                .as("NO family asserted a value on the reserved assignment")
                .isEqualTo(0);
        assertThat(abstained)
                .as("EVERY family abstained — the reserved evaluation has ZERO answered "
                        + "cases, and that is a fact about the world, not a score")
                .isEqualTo(catalogue.families().size());
        assertThat(wouldHaveBeenWrong)
                .as("the abstention is not free: the surviving majority would have asserted a "
                        + "value that DISAGREED with the oracle in EVERY family")
                .isEqualTo(catalogue.families().size());
    }

    /**
     * The tip of a model's chain, or {@code null} when there is no chain.
     *
     * <p>The chain is read defensively so that the RED reproduction fails on the
     * <b>assertion</b> about the property and not on an index error: a RED that fails by
     * exception is not evidence that the assertion is sensitive.</p>
     */
    private WorldModelRevision tipOf(Arm arm, String modelId) {
        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE, modelId);
        return chain.isEmpty() ? null : chain.get(chain.size() - 1);
    }

    @Test
    @DisplayName("the ZERO-SURVIVOR state is NOT REACHABLE on the served path — and the "
            + "reason is a PROOF, not an excuse: an applied observation always leaves a "
            + "survivor, and a unanimous disagreement is HELD")
    void theZeroSurvivorStateIsNotReachableAndTheReasonIsAProof() {
        // CRJ-01 / WORLD-MODEL-REVISION — the B2 BLOCKER, ANSWERED.
        //
        // The review asked for a gate that reaches the "no candidate remains" state with
        // legitimate admissible evidence. The evidence does NOT exist, and the reason is a
        // PROOF rather than a gap in the search:
        //
        //   * an observation is APPLIED only when the model's prediction at that corner was
        //     NOT unanimous — that is the existing W45 contradiction rule, and it is
        //     PRESERVED exactly as it was;
        //   * a prediction that is not unanimous means that some candidates say TRUE and
        //     some say FALSE, so the observation matches at least ONE of them and at least
        //     one candidate ALWAYS survives;
        //   * an observation that WOULD empty the model must therefore contradict every
        //     candidate, which makes the prediction unanimous, which makes the observation
        //     HELD — and a held observation writes NO version at all.
        //
        // So the "no candidate remains" state cannot be produced by the served path, and a
        // reader who wants a NON-UNANIMOUS forecast with NO explaining survivor is asking
        // for something that is LOGICALLY IMPOSSIBLE: such a forecast has no candidate that
        // explains it, so there is nothing for it to be a forecast OF.
        //
        // The state is nevertheless TYPED in the durable record, so that a future world on
        // which it CAN be reached says so truthfully rather than borrowing the exhaustion
        // state's name.
        int examined = 0;
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            for (WorldInput assignment : family.space().allAssignments()) {
                boolean anyTrue = false;
                boolean anyFalse = false;
                for (RuleHypothesis candidate : family.candidates()) {
                    Boolean value = candidate.truthTable().get(assignment.key());
                    if (value == null) {
                        continue;
                    }
                    anyTrue |= value;
                    anyFalse |= !value;
                }
                if (!anyTrue || !anyFalse) {
                    // The prediction at this corner is UNANIMOUS. An observation that
                    // contradicts it is HELD and writes no version; one that agrees leaves
                    // every candidate standing.
                    continue;
                }
                // The prediction is NOT unanimous: the observation is admissible, and it
                // leaves at least one candidate — the one that agrees with it.
                for (Boolean observed : List.of(Boolean.TRUE, Boolean.FALSE)) {
                    int survivors = 0;
                    for (RuleHypothesis candidate : family.candidates()) {
                        Boolean value = candidate.truthTable().get(assignment.key());
                        if (value != null && value == observed) {
                            survivors++;
                        }
                    }
                    examined++;
                    assertThat(survivors)
                            .as("family %s at %s: an ADMISSIBLE observation (%s) always leaves "
                                    + "at least one candidate standing, so the model can never "
                                    + "be emptied by an observation that constrains it",
                                    family.id(), assignment.key(), observed)
                            .isGreaterThan(0);
                }
            }
        }
        assertThat(examined)
                .as("the proof examined the admissible corners of every family")
                .isGreaterThan(0);
    }

    @Test
    @DisplayName("the INITIAL version is TRUTHFUL: a model established on a workspace that "
            + "ALREADY held observations says so, and does not claim that no observation has "
            + "constrained it")
    void theInitialVersionIsTruthfulAboutPriorObservations() {
        // CRJ-01 / WORLD-MODEL-REVISION — the B4 BLOCKER.
        //
        // The mechanism can be enabled on a workspace that ALREADY holds durable
        // observations. The model is then rebuilt from them and is ALREADY NARROWED, so a
        // record that says "no observation has constrained it yet" would be a LIE in a
        // durable record. The disposition and the reason say what is true instead.
        Arm arm = arm(null, null, null, null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);
        assertThat(arm.workbench.storeForValidation().cases(WORKSPACE))
                .as("the workspace already holds durable observations")
                .isNotEmpty();

        WorldModelFamilyCatalogue.Family family = wellSpecifiedFamilies().get(0);
        arm.restartWith(policyFor("wmr-enabled-late", family));
        Response enabled = arm.resource.observe(new CognitiveResource.ObserveRequest(
                catalogue.learningAssignments().get(0)));
        assertThat(enabled.getStatus())
                .as("the mechanism is enabled on the workspace and the cycle completed; the "
                        + "cycle's trace is %s", body(enabled).get("trace"))
                .isEqualTo(200);

        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                "wmr-enabled-late");
        assertThat(chain).as("the chain was established").isNotEmpty();
        WorldModelRevision initial = chain.get(0);
        assertThat(initial.disposition())
                .as("the initial version's disposition says it was built from observations "
                        + "that were already committed")
                .isEqualTo(WorldModelRevision.DISPOSITION_PRIOR)
                .isNotEqualTo(WorldModelRevision.DISPOSITION_INITIAL);
        assertThat(initial.reason())
                .as("and the reason says how many observations the model was rebuilt from")
                .contains("ALREADY held")
                .contains("committed observation");
        assertThat(initial.reason())
                .as("and it does NOT claim that no observation has constrained the model")
                .doesNotContain("no observation has constrained it yet");
        arm.close();
    }

    // ── THE CONTROLS ────────────────────────────────────────────────────────

    @Test
    @DisplayName("CONTROL — the authorization refusals: a wrong, a missing and a stale "
            + "authority leave the world unasked and the model unmutated")
    void theAuthorizationRefusalsLeaveNoModelMutation() {
        for (Refusal refusal : Refusal.values()) {
            Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                    null, null);
            arm.service.probeIssuer(refusal.issuer());
            arm.resource.observe(new CognitiveResource.ObserveRequest("power=0,switch=0"));

            assertThat(arm.world.probeCount())
                    .as("%s: the world was NOT asked", refusal)
                    .isEqualTo(0);
            List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                    UNRESTRICTED_MODEL);
            assertThat(chain)
                    .as("%s: and NO version names an OBSERVATION — the refusal produced no "
                            + "model mutation", refusal)
                    .allSatisfy(revision -> assertThat(revision.hasObservation()).isFalse());
            assertThat(arm.store().activeWorldModelRevision(WORKSPACE, UNRESTRICTED_MODEL)
                    .survivorCount())
                    .as("%s: and the model still holds the whole family", refusal)
                    .isEqualTo(UNBIASED);
            arm.close();
        }
    }

    @Test
    @DisplayName("CONTROL — the STALE model version: a revision that names a parent that is "
            + "not the current version is REFUSED")
    void aStaleModelVersionIsRefused() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);
        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(chain)
                .as("the model has a durable chain to go stale against")
                .isNotEmpty();
        WorldModelRevision tip = chain.get(chain.size() - 1);

        WorldModelRevision stale = new WorldModelRevision(tip.id(), "v99", tip.workspaceId(),
                tip.episodeId(), tip.sequence() + 100, tip.environmentId(), tip.familyId(),
                tip.familyVersion(), chain.get(0).version(), tip.survivingHypothesisIds(),
                tip.survivorCount(), tip.priorSurvivingCount(), tip.observationId(),
                tip.caseId(), tip.assignmentKey(), tip.disposition(), "a stale write",
                tip.assumptions(), tip.scope(), WorldModelRevision.STATE_ACTIVE, tip.recordedAt());
        assertThatThrownBy(() -> arm.store().recordWorldModelRevision(stale))
                .as("a stale parent may not replace a newer model")
                .isInstanceOf(CognitiveConflictException.class)
                .hasMessageContaining("stale writer");
        assertThat(arm.store().worldModelRevisions(WORKSPACE, UNRESTRICTED_MODEL))
                .as("and nothing was written")
                .hasSameSizeAs(chain);
    }

    @Test
    @DisplayName("CONTROL — the MODEL REPLAY: the same version with the same content has no "
            + "second effect, and the same version with different content is an explicit "
            + "conflict")
    void theModelReplayHasNoSecondEffectAndTheConflictIsExplicit() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);
        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(chain)
                .as("the model has a durable chain to replay")
                .isNotEmpty();
        WorldModelRevision tip = chain.get(chain.size() - 1);

        arm.store().recordWorldModelRevision(tip);
        assertThat(arm.store().worldModelRevisions(WORKSPACE, UNRESTRICTED_MODEL))
                .as("the replay had NO second effect")
                .hasSameSizeAs(chain);

        WorldModelRevision different = new WorldModelRevision(tip.id(), tip.version(),
                tip.workspaceId(), tip.episodeId(), tip.sequence(), tip.environmentId(),
                tip.familyId(), tip.familyVersion(), tip.parentVersion(),
                tip.survivingHypothesisIds(), tip.survivorCount() + 1,
                tip.priorSurvivingCount(), tip.observationId(), tip.caseId(),
                tip.assignmentKey(), tip.disposition(), "a different content",
                tip.assumptions(), tip.scope(), tip.state(), tip.recordedAt());
        assertThatThrownBy(() -> arm.store().recordWorldModelRevision(different))
                .as("a version is never rewritten")
                .isInstanceOf(CognitiveConflictException.class)
                .hasMessageContaining("never rewritten");
        assertThat(arm.store().worldModelRevisions(WORKSPACE, UNRESTRICTED_MODEL))
                .hasSameSizeAs(chain);
    }

    @Test
    @DisplayName("CONTROL — the WORKSPACE SEPARATION: another workspace's version is "
            + "invisible here and does not change the active version")
    void theWorkspacesAreIsolated() {
        Arm arm = arm(UNRESTRICTED_MODEL, UNRESTRICTED_FAMILY, UNRESTRICTED_FAMILY_VERSION,
                null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);
        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                UNRESTRICTED_MODEL);
        assertThat(chain)
                .as("the model has a durable chain to separate")
                .isNotEmpty();
        WorldModelRevision tip = chain.get(chain.size() - 1);

        WorldModelRevision elsewhere = new WorldModelRevision(tip.id(), "v1", "another-workspace",
                "ep-another-workspace", tip.sequence() + 1000, tip.environmentId(),
                tip.familyId(), tip.familyVersion(), null, tip.survivingHypothesisIds(),
                tip.survivorCount(), tip.priorSurvivingCount(), tip.observationId(),
                tip.caseId(), tip.assignmentKey(), tip.disposition(), "another workspace's model",
                tip.assumptions(), tip.scope(), WorldModelRevision.STATE_ACTIVE, tip.recordedAt());
        arm.store().recordWorldModelRevision(elsewhere);

        assertThat(arm.store().worldModelRevisions(WORKSPACE, UNRESTRICTED_MODEL))
                .as("the other workspace's version is invisible here")
                .hasSameSizeAs(chain);
        assertThat(arm.store().activeWorldModelRevision(WORKSPACE, UNRESTRICTED_MODEL).version())
                .as("and it does not change the active version")
                .isEqualTo(tip.version());
        assertThat(arm.store().worldModelRevisions("another-workspace", UNRESTRICTED_MODEL))
                .as("while it IS visible in its own workspace")
                .hasSize(1);
        assertThat(arm.store().activeWorldModelRevision("another-workspace", UNRESTRICTED_MODEL))
                .as("and the two workspaces hold two INDEPENDENT models of the same identity")
                .isNotNull()
                .extracting(WorldModelRevision::workspaceId)
                .isEqualTo("another-workspace");
    }

    @Test
    @DisplayName("CONTROL — the INTERRUPTED observation-to-revision: the recovery repairs the "
            + "chain with a reconciled version and does NOT ask the world again")
    void theInterruptedObservationToRevisionIsRepairedWithoutReProbing() {
        WorldModelFamilyCatalogue.Family family = discriminatingFamilies().get(0);
        Arm arm = arm("wmr-" + family.id(), family.id(), family.version(),
                family.space(), catalogue.reservedAssignment());

        // The request is interrupted at the OBSERVATION_COMMITTED checkpoint: the observation
        // IS durable and the version is NOT written. The request carries an idempotency key,
        // because the failpoint is reported on the claimed request's path.
        //
        // The request asks at the assignment where the family's survivors disagree most — a
        // blind rule — because an observation there is one that narrows the model.
        String informative = highestGainAssignment(family);
        arm.service.failpoint(RequestFailpoint.throwing(
                RequestCheckpoint.OBSERVATION_COMMITTED));
        Response interrupted = arm.resource.observe(
                new CognitiveResource.ObserveRequest(informative, "interrupt-1"));
        assertThat(interrupted.getStatus())
                .as("the interrupted cycle failed")
                .isEqualTo(500);
        assertThat(arm.world.probeCount())
                .as("but the world WAS asked — the observation is about what it said")
                .isEqualTo(1);
        assertThat(arm.workbench.storeForValidation().cases(WORKSPACE))
                .as("and the observation IS durable")
                .isNotEmpty();
        assertThat(arm.store().worldModelRevisions(WORKSPACE, "wmr-" + family.id()))
                .as("while the version that names the observation was NOT written")
                .allSatisfy(revision -> assertThat(revision.hasObservation()).isFalse());

        int probesBeforeRestart = arm.world.probeCount();
        arm.restart();

        assertThat(arm.workbench.storeForValidation().caseDispositions(WORKSPACE))
                .as("the committed case carries its disposition")
                .isNotEmpty();
        assertThat(arm.workbench.storeForValidation().caseDispositions(WORKSPACE).values())
                .as("and it is ELIGIBLE — the observation constrained the model")
                .containsOnly(io.matrix.cognitive.microworld.ObservationDisposition.ELIGIBLE);
        assertThat(arm.store().probeExecutions(WORKSPACE).stream()
                .map(ActiveDiscovery.Execution::assignmentKey).toList())
                .as("the interrupted cycle probed %s; the executions are %s; the proposals are %s",
                        arm.store().probeExecutions(WORKSPACE).stream()
                                .map(ActiveDiscovery.Execution::assignmentKey).toList(),
                        arm.store().probeExecutions(WORKSPACE).stream()
                                .map(e -> e.id() + "@" + e.assignmentKey() + "/"
                                        + e.priorSurvivingCount()).toList(),
                        arm.store().probeProposals(WORKSPACE).stream()
                                .map(p -> p.id() + "@" + p.assignmentKey() + "/"
                                        + p.priorSurvivingHypothesisIds().size() + "/"
                                        + p.expectedInformationGain()).toList())
                .containsExactly(informative);
        assertThat(arm.store().probeProposals(WORKSPACE).get(0).assignmentKey())
                .as("and the durable proposal describes the probe that REALLY happened")
                .isEqualTo(arm.store().probeExecutions(WORKSPACE).get(0).assignmentKey());
        assertThat(arm.workbench.storeForValidation().cases(WORKSPACE).stream()
                .map(recorded -> recorded.conditions() + " -> " + recorded.outcome()).toList())
                .as("the durable case")
                .hasSize(1);

        // ── THE RESERVED ANSWER FAILS CLOSED WHILE THE REPAIR IS PENDING ────────────
        // The repair WRITES a version, and the prediction-only path must not write. So the
        // reserved answer is REFUSED while the repair is pending: it says so, it writes
        // nothing, and the world is not asked.
        int chainBeforeTheAnswer = arm.store().worldModelRevisions(WORKSPACE,
                "wmr-" + family.id()).size();
        Response afterRestart = arm.resource.observe(new CognitiveResource.ObserveRequest(
                catalogue.reservedAssignment()));

        assertThat(afterRestart.getStatus())
                .as("the reserved answer FAILS CLOSED while a repair is pending: the repair "
                        + "writes a version and the prediction-only path must not write")
                .isEqualTo(409);
        assertThat(arm.world.probeCount())
                .as("the world was NOT asked")
                .isEqualTo(probesBeforeRestart);
        assertThat(arm.store().worldModelRevisions(WORKSPACE, "wmr-" + family.id()))
                .as("and the chain was NOT written by the answer")
                .hasSize(chainBeforeTheAnswer);
        assertThat(arm.store().worldModelRevisions(WORKSPACE, "wmr-" + family.id()).stream()
                .filter(revision -> revision.hasObservation()).count())
                .as("and no version names an observation yet")
                .isEqualTo(0L);

        // ── THE REPAIR HAPPENS ON THE LEARNING PATH ────────────────────────────────
        // The learning path is the path that is allowed to write. It performs the repair
        // before it predicts, so that the prediction names the REPAIRED version.
        Response afterRepair = arm.resource.observe(new CognitiveResource.ObserveRequest(
                catalogue.learningAssignments().get(0)));
        assertThat(afterRepair.getStatus())
                .as("the learning cycle completed; the cycle's trace is %s",
                        body(afterRepair).get("trace"))
                .isEqualTo(200);
        assertThat(arm.store().probeExecutions(WORKSPACE).stream()
                .map(ActiveDiscovery.Execution::assignmentKey)
                .filter(assignment -> assignment.equals(informative)).count())
                .as("the interrupted assignment was NOT re-probed — the world was asked "
                        + "exactly once about the question that died")
                .isEqualTo(1L);

        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE,
                "wmr-" + family.id());
        assertThat(chain).as("the chain was repaired; the cycle's trace is %s",
                body(afterRepair).get("trace")).hasSize(chainBeforeTheAnswer + 1);
        WorldModelRevision reconciled = chain.get(chainBeforeTheAnswer);
        assertThat(reconciled.reason())
                .as("and the repair NAMES the discrepancy it found")
                .contains("RECONCILED")
                .contains("was NOT asked again");
        assertThat(reconciled.parentVersion()).isEqualTo(chain.get(0).version());
        assertThat(reconciled.survivorCount())
                .as("and it holds the model the committed observation produced")
                .isLessThan(chain.get(0).survivorCount());
        assertThat(reconciled.disposition())
                .as("and its disposition is its OWN — a reconciled row names an observation, "
                        + "so calling it INITIAL would make the row contradict itself")
                .isEqualTo(WorldModelRevision.DISPOSITION_RECONCILED)
                .isNotEqualTo(WorldModelRevision.DISPOSITION_INITIAL)
                .isNotEqualTo("ELIGIBLE");
        assertThat(reconciled.hasObservation())
                .as("and it does name the observation the world gave — the record of what "
                        + "the world said is durable and must not be lost")
                .isTrue();

        // ── THE SECOND RESTART IS IDEMPOTENT ───────────────────────────────────────
        // The reconciliation repaired the chain once. A further restart must not write a
        // SECOND reconciled version: the chain tip and the rebuilt model agree now, and
        // the repair is done.
        int chainAfterRepair = arm.store().worldModelRevisions(WORKSPACE,
                "wmr-" + family.id()).size();
        int probesAfterRepair = arm.world.probeCount();
        arm.restart();
        Response secondReserved = arm.resource.observe(new CognitiveResource.ObserveRequest(
                catalogue.reservedAssignment()));
        assertThat(secondReserved.getStatus())
                .as("the repair is done, so the reserved answer is ANSWERED now")
                .isEqualTo(200);
        assertThat(arm.store().worldModelRevisions(WORKSPACE, "wmr-" + family.id()))
                .as("a SECOND restart wrote no further version — the reconciliation is "
                        + "IDEMPOTENT")
                .hasSize(chainAfterRepair);
        assertThat(arm.world.probeCount())
                .as("and the world was not asked again")
                .isEqualTo(probesAfterRepair);
    }

    @Test
    @DisplayName("CONTROL — the REVISION DISABLED: with the mechanism off the served route is "
            + "exactly the legacy journey — the unrestricted sixteen, the constant basis and "
            + "no version at all")
    void theRevisionDisabledLeavesTheLegacyBehaviour() {
        Arm arm = arm(null, null, null, null, null);
        driveLearning(arm, ALL_ASSIGNMENTS);

        assertThat(arm.store().worldModelRevisions(WORKSPACE))
                .as("no world-model version was written at all")
                .isEmpty();
        List<Prediction> predictions = arm.store().predictions(WORKSPACE);
        assertThat(predictions).isNotEmpty();
        for (Prediction prediction : predictions) {
            assertThat(prediction.basis())
                    .as("the basis is the legacy constant")
                    .isEqualTo("surviving-hypotheses");
            assertThat(prediction.basisVersion())
                    .as("and the legacy version")
                    .isEqualTo("v1");
        }
        for (ActiveDiscovery.Proposal proposal : arm.store().probeProposals(WORKSPACE)) {
            assertThat(proposal.modelId())
                    .as("and the proposal names no model")
                    .isEmpty();
            assertThat(proposal.modelVersion()).isEmpty();
        }
        assertThat(arm.store().probeRevisions(WORKSPACE))
                .as("the legacy journey still records its own probe revisions")
                .isNotEmpty();
    }

    @Test
    @DisplayName("the DEFECT D1, GATED: a cycle that does NOT probe completes — and the "
            + "LEGACY path's observable behaviour is unchanged, so the fix is a LATENT repair "
            + "there")
    void aCycleThatDoesNotProbeCompletes() {
        // CRJ-01 / WORLD-MODEL-REVISION — the DEFECT D1, GATED.
        //
        // Before the wave, a served cycle that DID NOT PROBE crashed: the canonical builder
        // built a canonical `Experiment` with a null action, and the contract refuses one.
        // The wave fixed it by building NO experiment when the cycle did not act.
        //
        // The independent review found that the fix is not confined to the wave's new path:
        // it also changes what the LEGACY path does IF a legacy cycle that does not probe is
        // ever reached. That reachability is therefore MEASURED here, not assumed:
        //
        //   1. the wave's own path DOES reach a cycle that does not probe — the reserved
        //      assignment — and that cycle completes with HTTP 200. Before the wave it
        //      crashed. This is the defect the wave fixed;
        //   2. the LEGACY journey the gate drives ALWAYS probes, because the regulation
        //      asks for a confirmation as long as its uncertainty has not decayed. The
        //      legacy path therefore does NOT reach the state, and the fix is a LATENT
        //      repair there: it changes the outcome only of a cycle that the legacy path
        //      does not produce.

        // ── 1. THE WAVE'S OWN PATH: A CYCLE THAT DOES NOT PROBE ─────────────────────
        WorldModelFamilyCatalogue.Family family = wellSpecifiedFamilies().get(0);
        Arm arm = arm("wmr-" + family.id(), family.id(), family.version(), family.space(),
                catalogue.reservedAssignment());
        driveLearning(arm, catalogue.learningAssignments());
        int probesBefore = arm.world.probeCount();
        Response answered = arm.resource.observe(
                new CognitiveResource.ObserveRequest(catalogue.reservedAssignment()));
        assertThat(answered.getStatus())
                .as("the reserved assignment's cycle asked the world NOTHING and COMPLETED "
                        + "with HTTP 200. Before the wave it ended as a failure with HTTP "
                        + "500, because the canonical builder built a canonical experiment "
                        + "with no action.")
                .isEqualTo(200);
        assertThat(arm.world.probeCount())
                .as("and the world was not asked at all")
                .isEqualTo(probesBefore);
        arm.close();

        // ── 2. THE LEGACY PATH: DOES IT EVER REACH THAT STATE? ───────────────────────
        Arm legacy = arm(null, null, null, null, null);
        driveLearning(legacy, ALL_ASSIGNMENTS);
        int probesAfterLearning = legacy.world.probeCount();
        boolean probedNothing = false;
        for (int round = 0; round < 8 && !probedNothing; round++) {
            int before = legacy.world.probeCount();
            Response cycle = legacy.resource.observe(
                    new CognitiveResource.ObserveRequest("power=0,switch=0"));
            assertThat(cycle.getStatus())
                    .as("every legacy cycle completes with HTTP 200")
                    .isEqualTo(200);
            if (legacy.world.probeCount() == before) {
                probedNothing = true;
            }
        }
        assertThat(probedNothing)
                .as("MEASURED: the legacy journey the gate drives ALWAYS probes — the "
                        + "regulation asks for a confirmation — so the legacy path does NOT "
                        + "reach the state the fix repairs, and the fix is a LATENT repair "
                        + "there rather than an observable behaviour change")
                .isFalse();
        assertThat(legacy.world.probeCount())
                .as("and the world was asked at least once")
                .isGreaterThanOrEqualTo(probesAfterLearning);
        legacy.close();
    }

    // ── THE MEASURED ROWS ───────────────────────────────────────────────────

    @Test
    @DisplayName("the MEASURED ROWS: one row per family, with the chain, the exhaustion and "
            + "the reserved answer, written to the BUILD directory")
    void theMeasuredRowsAreWritten() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("family_id", family.id());
            row.put("family_version", family.version());
            row.put("uses_variable_names", family.usesVariableNames());
            row.put("candidates", family.candidates().size());
            row.put("well_specified", containsTheTruth(family));
            row.put("step0_gains", stepZeroGains(family));
            row.put("step0_unique_max", family.declaredStep0UniqueMax());
            row.put("reserved_truth", truthAt(new LampTruthOracle(),
                    catalogue.reservedAssignment()));

            // The family is measured under TWO journeys, because the question "does the
            // mechanism tell a wrong prior from a right one?" has to be answered for the
            // journey and not only for the family. The CANONICAL journey walks the three
            // learning assignments in the catalogue's order; the DISCRIMINATION journey
            // walks them in the order of the family's own step-0 gain, descending.
            Map<String, Object> canonical = measureJourney(family, false);
            Map<String, Object> discrimination = measureJourney(family, true);
            row.put("canonical_journey", canonical);
            row.put("discrimination_journey", discrimination);

            rows.add(row);
        }
        writeRows(rows);
        assertThat(rows).as("one row per family").hasSize(catalogue.families().size());
    }

    /**
     * One family, one journey, one measurement.
     *
     * @param family the family
     * @param byDiscrimination true for the gain-descending order, false for the canonical one
     * @return the measurement
     */
    private Map<String, Object> measureJourney(WorldModelFamilyCatalogue.Family family,
                                               boolean byDiscrimination) {
        String modelId = "wmr-" + family.id();
        Arm arm = arm(modelId, family.id(), family.version(), family.space(),
                catalogue.reservedAssignment());
        if (byDiscrimination) {
            driveByDiscrimination(arm, family);
        } else {
            driveLearning(arm, catalogue.learningAssignments());
        }
        arm.restart();
        arm.resource.observe(new CognitiveResource.ObserveRequest(catalogue.reservedAssignment()));

        List<WorldModelRevision> chain = arm.store().worldModelRevisions(WORKSPACE, modelId);
        assertThat(chain)
                .as("family %s has a durable version chain; without the mechanism there "
                        + "is none, and that is what the RED run shows", family.id())
                .isNotEmpty();
        WorldModelRevision tip = chain.get(chain.size() - 1);
        Prediction answer = lastPredictionFor(arm, catalogue.reservedAssignment());
        Boolean truth = truthAt(new LampTruthOracle(), catalogue.reservedAssignment());

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("probes", arm.world.probeCount());
        row.put("chain_length", chain.size());
        row.put("final_survivors", tip.survivorCount());
        row.put("final_state", tip.state());
        row.put("final_disposition", tip.disposition());
        row.put("final_reason", tip.reason());
        // The CONTRADICTION signal: the model's own durable reason names an unresolved
        // contradiction when the world told it something it could not accept.
        row.put("has_contradiction", tip.reason().contains("unresolved contradiction"));
        // The number of durable probe revisions the journey recorded as HELD — the same
        // signal counted in the episode record rather than in the model's reason.
        row.put("held_revisions", heldRevisions(arm));
        row.put("reserved_answer", answer.predictedValue());
        row.put("reserved_confidence", answer.confidence());
        row.put("reserved_agrees", "abstained".equals(answer.predictedValue())
                || "insufficient".equals(answer.predictedValue())
                ? null : Boolean.valueOf(Boolean.parseBoolean(answer.predictedValue()) == truth));
        row.put("abstained", answer.confidence() == 0.0);
        Boolean majority = majorityAt(family, tip.survivingHypothesisIds(),
                catalogue.reservedAssignment());
        row.put("reserved_majority", majority);
        row.put("reserved_majority_correct", majority == null ? null
                : Boolean.valueOf(majority == truth));
        arm.close();
        return row;
    }

    /**
     * How many of the journey's probe revisions were HELD — recorded, durable, and outside
     * the model.
     *
     * @param arm the arm
     * @return the count
     */
    private long heldRevisions(Arm arm) {
        return arm.store().probeRevisions(WORKSPACE).stream()
                .filter(revision -> !"ELIGIBLE".equals(revision.disposition()))
                .count();
    }

    /**
     * Writes the measured rows into the BUILD directory.
     *
     * <p><b>Never into {@code docs-v2/}.</b> A test run must not be able to rewrite published
     * evidence by accident; the retention step copies the file, and the manifest pins its
     * digest. The rows are deterministic — no timestamp and no random value enters them — so
     * an ordinary re-run produces byte-identical rows.</p>
     */
    private void writeRows(List<Map<String, Object>> rows) {
        Path directory = Path.of("build", "world-model-revision");
        try {
            java.nio.file.Files.createDirectories(directory);
            StringBuilder json = new StringBuilder();
            json.append("{\n  \"schema\": \"crj01-wmr/rows/1\",\n");
            json.append("  \"baseline_commit\": \"77b55b9a7bb063c9300125b436333423bccf07d5\",\n");
            json.append("  \"reserved_assignment\": \"").append(catalogue.reservedAssignment())
                    .append("\",\n");
            json.append("  \"learning_assignments\": [");
            for (int index = 0; index < catalogue.learningAssignments().size(); index++) {
                json.append(index == 0 ? "" : ", ").append('"')
                        .append(catalogue.learningAssignments().get(index)).append('"');
            }
            json.append("],\n  \"families\": [\n");
            for (int index = 0; index < rows.size(); index++) {
                json.append("    ").append(jsonOf(rows.get(index)));
                json.append(index == rows.size() - 1 ? "\n" : ",\n");
            }
            json.append("  ]\n}\n");
            java.nio.file.Files.writeString(directory.resolve("CRJ-01-WMR-ROWS.json"),
                    json.toString(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("failed to write the measured rows", e);
        }
    }

    /** One value as JSON. */
    private static String jsonOf(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean flag) {
            return flag ? "true" : "false";
        }
        if (value instanceof Double number) {
            return java.math.BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
        }
        if (value instanceof Number number) {
            return number.toString();
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder out = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    out.append(", ");
                }
                first = false;
                out.append('"').append(entry.getKey()).append("\": ").append(jsonOf(entry.getValue()));
            }
            return out.append('}').toString();
        }
        if (value instanceof Iterable<?> items) {
            StringBuilder out = new StringBuilder("[");
            boolean first = true;
            for (Object item : items) {
                if (!first) {
                    out.append(", ");
                }
                first = false;
                out.append(jsonOf(item));
            }
            return out.append(']').toString();
        }
        return '"' + value.toString().replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    // ── THE HELPERS ─────────────────────────────────────────────────────────

    private Arm arm(String modelId, String familyId, String familyVersion,
                    HypothesisSpace space, String reservedAssignment) {
        Arm arm = new Arm(directory.resolve("arm-" + arms.size()), modelId, familyId,
                familyVersion, space, reservedAssignment);
        arms.add(arm);
        return arm;
    }

    /**
     * Drives the served route until the model cannot learn anything more.
     *
     * <p>The kernel chooses WHICH assignment it probes — that is the point of the wave — so
     * the journey is driven by asking, and the loop keeps asking until either the requested
     * assignments have been observed or a whole round produced no probe at all. The second
     * case is the model's own exhaustion: there is nothing left it can learn from, and
     * asking again would only repeat the cycle.</p>
     */
    private void driveLearning(Arm arm, List<String> assignments) {
        for (int round = 0; round < 4; round++) {
            int probesBefore = arm.world.probeCount();
            for (String assignment : assignments) {
                arm.resource.observe(new CognitiveResource.ObserveRequest(assignment));
            }
            boolean progressed = arm.world.probeCount() > probesBefore;
            if (!progressed || observedAssignments(arm).containsAll(assignments)) {
                return;
            }
        }
    }

    /**
     * Drives the served route at the assignment where the family's survivors DISAGREE.
     *
     * <p>The order is the family's own step-0 gain, descending — a blind rule that uses
     * nothing but the PRIOR and never the truth. Asking at a disagreeing assignment is what
     * makes the cycle's choice the DISCRIMINATOR's choice: where the model already settles,
     * the cycle checks the assignment the caller asked about, and the question of which
     * assignment separates the survivors best never arises.</p>
     */
    private void driveByDiscrimination(Arm arm, WorldModelFamilyCatalogue.Family family) {
        Map<String, Double> gains = stepZeroGains(family);
        List<String> order = new ArrayList<>(gains.keySet());
        order.sort((left, right) -> {
            int byGain = Double.compare(gains.get(right), gains.get(left));
            return byGain != 0 ? byGain : left.compareTo(right);
        });
        driveLearning(arm, order);
    }

    /**
     * The learning assignment at which the family's survivors disagree most.
     *
     * <p>A blind rule: the family's own step-0 gain, descending, and the canonical key as the
     * tie-break. It uses the PRIOR and nothing else.</p>
     */
    private String highestGainAssignment(WorldModelFamilyCatalogue.Family family) {
        Map<String, Double> gains = stepZeroGains(family);
        return gains.entrySet().stream()
                .sorted((left, right) -> {
                    int byGain = Double.compare(right.getValue(), left.getValue());
                    return byGain != 0 ? byGain : left.getKey().compareTo(right.getKey());
                })
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow();
    }

    private Set<String> observedAssignments(Arm arm) {
        Set<String> observed = new LinkedHashSet<>();
        for (ActiveDiscovery.Execution execution : arm.store().probeExecutions(WORKSPACE)) {
            if (ActiveDiscovery.Execution.EXECUTED.equals(execution.status())) {
                observed.add(execution.assignmentKey());
            }
        }
        return observed;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(Response response) {
        return (Map<String, Object>) response.getEntity();
    }

    private Prediction lastPredictionFor(Arm arm, String assignmentKey) {        Prediction found = null;
        for (Prediction prediction : arm.store().predictions(WORKSPACE)) {
            if (prediction.subject().endsWith("@" + assignmentKey)) {
                found = prediction;
            }
        }
        assertThat(found)
                .as("a durable prediction for %s", assignmentKey)
                .isNotNull();
        return found;
    }

    private List<WorldModelFamilyCatalogue.Family> discriminatingFamilies() {
        List<WorldModelFamilyCatalogue.Family> out = new ArrayList<>();
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            if (family.declaredStep0UniqueMax() != null
                    && !family.declaredStep0UniqueMax().isBlank()) {
                out.add(family);
            }
        }
        return out;
    }

    /**
     * The families that contain the world's rule — the WELL-SPECIFIED ones.
     *
     * <p>The determination is made AFTER the catalogue was frozen, against the independent
     * oracle, and it describes the PRIOR. It is not a selection signal: no family's
     * membership decides anything the learner does.</p>
     */
    private List<WorldModelFamilyCatalogue.Family> wellSpecifiedFamilies() {
        List<WorldModelFamilyCatalogue.Family> out = new ArrayList<>();
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            if (containsTheTruth(family)) {
                out.add(family);
            }
        }
        return out;
    }

    /** The families that do NOT contain the world's rule — the MISSPECIFIED ones. */
    private List<WorldModelFamilyCatalogue.Family> misspecifiedFamilies() {
        List<WorldModelFamilyCatalogue.Family> out = new ArrayList<>();
        for (WorldModelFamilyCatalogue.Family family : catalogue.families()) {
            if (!containsTheTruth(family)) {
                out.add(family);
            }
        }
        return out;
    }

    private boolean containsTheTruth(WorldModelFamilyCatalogue.Family family) {
        LampTruthOracle oracle = new LampTruthOracle();
        for (RuleHypothesis candidate : family.candidates()) {
            boolean agrees = true;
            for (LampTruthOracle.Row row : oracle.rows()) {
                Boolean value = candidate.truthTable().get(row.assignment());
                if (value == null || value != row.lamp()) {
                    agrees = false;
                    break;
                }
            }
            if (agrees) {
                return true;
            }
        }
        return false;
    }

    /**
     * What the MAJORITY of a set of surviving candidates holds about an assignment.
     *
     * <p>The same rule the session's own prediction uses: the majority, and in an exact tie
     * the candidate with the smallest identifier. It is the value a system that did not
     * abstain would have asserted.</p>
     */
    private Boolean majorityAt(WorldModelFamilyCatalogue.Family family,
                                List<String> survivorIds, String assignmentKey) {
        int trueCount = 0;
        int falseCount = 0;
        Boolean first = null;
        for (RuleHypothesis candidate : family.candidates()) {
            if (!survivorIds.contains(candidate.id())) {
                continue;
            }
            Boolean value = candidate.truthTable().get(assignmentKey);
            if (value == null) {
                continue;
            }
            if (first == null) {
                first = value;
            }
            if (value) {
                trueCount++;
            } else {
                falseCount++;
            }
        }
        if (trueCount == 0 && falseCount == 0) {
            return null;
        }
        return trueCount > falseCount ? Boolean.TRUE
                : falseCount > trueCount ? Boolean.FALSE : first;
    }

    private Boolean truthAt(LampTruthOracle oracle, String assignmentKey) {        for (LampTruthOracle.Row row : oracle.rows()) {
            if (row.assignment().equals(assignmentKey)) {
                return row.lamp();
            }
        }
        return null;
    }

    /** The Gini gains of the family at step zero, over the learning assignments. */
    private Map<String, Double> stepZeroGains(WorldModelFamilyCatalogue.Family family) {
        return gainsOver(family, family.candidates().stream().map(RuleHypothesis::id).toList(),
                catalogue.learningAssignments());
    }

    /** The Gini gains of a set of survivors, over a set of assignments. */
    private Map<String, Double> gainsOver(WorldModelFamilyCatalogue.Family family,
                                          List<String> survivorIds,
                                          List<String> assignments) {
        List<RuleHypothesis> survivors = new ArrayList<>();
        for (RuleHypothesis candidate : family.candidates()) {
            if (survivorIds.contains(candidate.id())) {
                survivors.add(candidate);
            }
        }
        Map<String, Double> gains = new LinkedHashMap<>();
        for (String assignment : assignments) {
            gains.put(assignment, HypothesisSpace.informationGain(inputOf(assignment), survivors));
        }
        return gains;
    }

    private static WorldInput inputOf(String key) {
        Map<String, Boolean> assignment = new LinkedHashMap<>();
        for (String part : key.split(",")) {
            String[] pair = part.split("=");
            assignment.put(pair[0], "1".equals(pair[1]));
        }
        return new WorldInput(assignment);
    }

    // ── THE ARM ─────────────────────────────────────────────────────────────

    /** One isolated serving stack over its own database file. */
    /**
     * The opt-in policy for a family.
     *
     * @param modelId the model's identity
     * @param family the family
     * @return the policy
     */
    private WorldModelRevisionPolicy policyFor(String modelId,
                                                WorldModelFamilyCatalogue.Family family) {
        return new WorldModelRevisionPolicy(modelId, family.id(), family.version(),
                family.space(),
                "the family " + family.id() + " " + family.version()
                        + " is the learner's PRIOR; it was frozen before the mechanism was "
                        + "implemented and it is never expanded",
                "the micro-world's domain: two boolean inputs, four assignments; the model "
                        + "claims the outcome for the assignments it has observed and for the "
                        + "reserved one it answers prediction-only",
                catalogue.reservedAssignment());
    }

    private final class Arm implements AutoCloseable {

        private final Path database;
        private WorldModelRevisionPolicy policy;
        private final CountingWorld world;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path directory, String modelId, String familyId, String familyVersion,
            HypothesisSpace space, String reservedAssignment) {
            this.database = directory.resolve("cognitive.sqlite");
            this.world = new CountingWorld();
            this.policy = modelId == null ? null
                    : new WorldModelRevisionPolicy(modelId, familyId, familyVersion, space,
                            "the family " + familyId + " " + familyVersion
                                    + " is the learner's PRIOR; it was frozen before the "
                                    + "mechanism was implemented and it is never expanded",
                            "the micro-world's domain: two boolean inputs, four assignments; "
                                    + "the model claims the outcome for the assignments it has "
                                    + "observed and for the reserved one it answers "
                                    + "prediction-only",
                            reservedAssignment);
            open();
        }

        private void open() {
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                    () -> "2026-11-30T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
            service.workbench(workbench);
            service.environment(world);
            service.monotonicClock(() -> 0L);
            if (policy != null && !redSwitchOn()) {
                service.worldModelPolicy(policy);
            }
            resource = new CognitiveResource();
            resource.service = service;
        }

        /** A REAL restart: the serving stack is closed and opened again over the same file. */
        void restart() {
            service.shutdown();
            workbench.close();
            open();
        }

        /**
         * A REAL restart that also CHANGES the policy.
         *
         * <p>This is the production case of <b>enabling the mechanism on a workspace that
         * already holds durable observations</b>: the file, the workbench and the world stay
         * and the serving stack is rebuilt over them with a different model in force.</p>
         *
         * @param newPolicy the policy the rebuilt stack serves
         */
        void restartWith(WorldModelRevisionPolicy newPolicy) {
            service.shutdown();
            workbench.close();
            this.policy = newPolicy;
            open();
        }

        CognitiveStore store() {
            return service.store();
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

    // ── THE WITNESSES ───────────────────────────────────────────────────────

    /**
     * The production world, with a counter of how often it was asked.
     *
     * <p>The counter lives here and not in {@link LampEnvironment}, because that class's public
     * surface is a guard of its own. The counter is still an independent witness: the kernel
     * reaches the world only through {@link MicroWorldEnvironment}, so a probe that did not
     * happen cannot move this number.</p>
     */
    private static final class CountingWorld implements MicroWorldEnvironment {

        private final LampEnvironment delegate = new LampEnvironment();
        private int probes;
        private boolean contradictNext;
        private final Map<String, Boolean> answers = new LinkedHashMap<>();

        @Override
        public Observation probe(WorldInput input) {
            probes++;
            Observation observation = delegate.probe(input);
            if (contradictNext) {
                contradictNext = false;
                return new Observation(observation.id(), observation.input(),
                        !observation.lamp(), false, observation.observedAt());
            }
            // The world's OWN answer, recorded as it was given. The oracle is cross-checked
            // against THIS and not against itself: a crosscheck of the oracle with the
            // oracle cannot fail, and a crosscheck that cannot fail is not a crosscheck.
            answers.put(input.key(), observation.lamp());
            return observation;
        }

        /**
         * The answers the WORLD gave, by assignment key.
         *
         * <p>This is the world as the learner saw it, and it is what the independent oracle
         * is checked against.</p>
         *
         * @return the world's answers
         */
        Map<String, Boolean> answers() {
            return Map.copyOf(answers);
        }

        /** The world is told to contradict itself ONCE. */
        void contradictNext() {
            contradictNext = true;
        }

        @Override
        public Set<String> variables() {
            return delegate.variables();
        }

        @Override
        public String outcomeVariable() {
            return delegate.outcomeVariable();
        }

        /** How many times the world was asked. */
        int probeCount() {
            return probes;
        }
    }

    /** The three ways the gate can refuse, and the issuer that produces each. */
    private enum Refusal {

        /** The authority names a different environment than the one the probe would act on. */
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
                return new BindingIssuer(ENVIRONMENT, true);
            }
        },
        /** The authority binds a state revision that is no longer current. */
        STALE {
            @Override
            ActiveDiscovery.Issuer issuer() {
                return new BindingIssuer(ENVIRONMENT, false, -100L);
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
                            Experiment experiment, WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            String actionId = "act-probe-" + episodeId;
            long bound = stateRevision + stateRevisionOffset;
            if (!withoutAuthority) {
                store.recordTask(new CognitiveTask(taskId, WORKSPACE, "world-model-revision",
                        "the grant covers one probe of the micro-world", "a goal", "a benefit",
                        "a cost", "a completion", "a stop", List.of(PROBE), 250L,
                        CognitiveTask.STATUS_OPEN, now, null));
                store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                        environmentId, experiment.id(), assignment.key(), bound,
                        actionId, PROBE, now));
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
}
