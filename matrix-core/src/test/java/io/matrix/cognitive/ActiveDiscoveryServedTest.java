package io.matrix.cognitive;

import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.algorithms.ValidationKind;
import io.matrix.cognitive.microworld.Experiment;
import io.matrix.cognitive.microworld.HypothesisPrediction;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.MicroWorldSession;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.contract.Action;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeWorkbench;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / ACTIVE-DISCOVERY — the served regression of the active-discovery journey.
 *
 * <p><b>What this exercises.</b> The journey the prior milestone specified, over the
 * <b>existing</b> micro-world and through the <b>existing</b> serving route — the HTTP
 * resource class itself, with no test double in front of it
 * ({@code POST /v1/cognitive/observe} → {@code CognitiveService} → {@code CognitiveKernel}).
 * No new environment, no new simulator, no new endpoint and no new store.</p>
 *
 * <p><b>What it measures, separately.</b> The preregistration
 * ({@code docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md}) asks for five
 * quantities that must not be merged into one another:</p>
 * <ol>
 *   <li><b>the uncertainty</b> — how many hypotheses survived, and how many of them
 *       disagreed;</li>
 *   <li><b>the prediction correctness</b> — and, <b>separately</b>, the disagreement;</li>
 *   <li><b>the model narrowing</b> — the survivors before and after each observation;</li>
 *   <li><b>the post-revision consistency</b> — whether the settled rule agrees with the
 *       world on the data the model was built from;</li>
 *   <li><b>the durable state</b> — what the store holds, and in what order, after a real
 *       restart.</li>
 * </ol>
 *
 * <p><b>What it does NOT claim.</b> There is no arm comparison, no p-value and no effect size
 * here. During the journey there were two observations out of sample relative to the model of
 * the moment — the proposal's and the held-out one — but only <b>one</b> of them is
 * out-of-sample relative to the <b>pre-revision</b> model, which is the model the revision
 * is measured against, and after that revision the domain is exhausted and there is none at
 * all. The discordant-pair denominator of the exact McNemar binomial is therefore at most
 * one and the test is arithmetically out of reach. The promotion is an <b>in-sample</b> one
 * and the record says so. The two measures of purposiveness are <b>degenerate</b> on this
 * world and the degeneration is asserted, not hidden.</p>
 *
 * <p><b>The RED reproduction.</b> The same class, run with the environment variable
 * {@code CRJ01_DISCOVERY_RED=true}, builds the kernel <b>without</b> the authorization
 * correction: the probe then happens with no decision attached to it, which is the defect
 * this wave removes. The retained RED XML is that run; the retained GREEN XML is this one.</p>
 */
class ActiveDiscoveryServedTest {

    /** The workspace the micro-world's records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    /** The first training assignment — the model's basis. */
    private static final String TRAINING_FIRST = "power=0,switch=0";

    /** The second training assignment — the model's basis. */
    private static final String TRAINING_SECOND = "power=0,switch=1";

    /** The assignment the SYSTEM proposed — the purposeful probe. */
    private static final String PROPOSAL = "power=1,switch=0";

    /** The held-out assignment — the independently obtained observation. */
    private static final String HELD_OUT = "power=1,switch=1";

    /** The same assignment, written differently. It is the SAME assignment. */
    private static final String HELD_OUT_REPHRASED = "power=1, switch=1";

    /** The rule the model settles on after the held-out observation. */
    private static final String CONJUNCTION = "lamp is true exactly when power=1,switch=1";

    /** The environment the micro-world is bound to. */
    private static final String ENVIRONMENT = ActiveDiscovery.MicroWorldIssuer.environmentId();

    /** The permission a probe needs. */
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;

    /** The number of candidates the unbiased hypothesis space holds. */
    private static final int UNBIASED = 16;

    @TempDir
    Path directory;

    private KnowledgeWorkbench workbench;
    private CognitiveService service;
    private CognitiveResource resource;
    private CountingWorld world;
    private final AtomicInteger tokens = new AtomicInteger();

    /**
     * Whether the RED switch is on.
     *
     * <p><b>The switch lives in the TEST and not in the production code.</b> The served path's
     * gate is unconditional: there is no environment variable, no system property and no
     * configuration that turns it off, because a deployment whose authorization is a setting
     * is a deployment whose authorization is not a property. The switch exists only so that
     * the RED reproduction can run the mechanism as it was before the correction — and the
     * only thing that can read it is this class.</p>
     *
     * @return true when the correction is switched off
     */
    private static boolean redSwitchOn() {
        return Boolean.parseBoolean(System.getenv("CRJ01_DISCOVERY_RED"));
    }

    @BeforeEach
    void setUp() {
        Path database = directory.resolve("cognitive.sqlite");
        workbench = KnowledgeWorkbench.at(database.toString());
        service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                () -> "2026-11-30T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
        service.workbench(workbench);
        // The world is the PRODUCTION one, and the test watches it through a counter. The
        // counter is the witness that does not depend on the kernel's bookkeeping: a probe
        // that was refused must leave it where it was, and a reader who wants to know
        // whether an effect happened can read it rather than believing the record that
        // claims there was none. The PRODUCTION class is not changed to provide it — its
        // public surface is a guard of its own (LampEnvironmentTest: "THE RULE DOES NOT
        // LEAK"), and a test does not get to widen it.
        world = new CountingWorld();
        service.environment(world);
        // The cycle's DEADLINE is measured against a monotonic clock, and this test replaces
        // it with one that does not move. The budget is a resource boundary and not a
        // cognitive input, and a regression that is about the journey must not become a
        // regression about how loaded the machine was when it ran. The budget itself is
        // exercised by the suite that owns it.
        service.monotonicClock(() -> 0L);
        // ── THE RED SWITCH ──────────────────────────────────────────────────────────
        // With CRJ01_DISCOVERY_RED=true the SAME test runs against the kernel as it was
        // before the correction: the probe happens with no decision attached to it. The
        // switch is here, in the test, and nowhere else — the served path has no way to
        // turn its gate off.
        if (redSwitchOn()) {
            service.kernelWithoutProbeAuthorization();
        }
        resource = new CognitiveResource();
        resource.service = service;
    }

    @AfterEach
    void tearDown() {
        if (service != null) {
            service.shutdown();
        }
        if (workbench != null) {
            workbench.close();
        }
    }

    // ── the journey ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("the journey runs on the SERVED route: the model is built from two "
            + "observations, the system proposes a third, and the held-out observation "
            + "settles the rule")
    void theJourneyRunsOnTheServedRoute() {
        runJourney();

        assertThat(world.probeCount())
                .as("the world was asked exactly four times — one per assignment of its "
                        + "domain, and no more")
                .isEqualTo(4);

        List<ActiveDiscovery.Proposal> proposals = store().probeProposals(WORKSPACE);
        List<ActiveDiscovery.Authorization> authorizations = store().probeAuthorizations(WORKSPACE);
        List<ActiveDiscovery.Execution> executions = store().probeExecutions(WORKSPACE);

        assertThat(proposals).as("every proposal is in the durable record (M2)").hasSize(4);
        assertThat(authorizations).as("every probe carries an authorization decision (M1)")
                .hasSize(4);
        assertThat(executions).hasSize(4);

        // ── THE ORDER, read from the persisted record and not from the code path ────────
        List<ActiveDiscovery.Revision> revisions = store().probeRevisions(WORKSPACE);
        for (int index = 0; index < 4; index++) {
            ActiveDiscovery.Proposal proposal = proposals.get(index);
            ActiveDiscovery.Authorization authorization = authorizations.get(index);
            ActiveDiscovery.Execution execution = executions.get(index);
            assertThat(proposal.episodeId()).isEqualTo(authorization.episodeId());
            assertThat(authorization.episodeId()).isEqualTo(execution.episodeId());
            assertThat(proposal.sequence())
                    .as("the proposal is recorded before the decision about it")
                    .isLessThan(authorization.sequence());
            assertThat(authorization.sequence())
                    .as("the decision is recorded before the execution it permitted")
                    .isLessThan(execution.sequence());
            assertThat(execution.sequence())
                    .as("and the execution is recorded before the DURABLE APPLIED REVISION "
                            + "it answers")
                    .isLessThan(revisions.get(index).sequence());
            assertThat(authorization.permitted())
                    .as("the probe of %s was authorised", execution.assignmentKey())
                    .isTrue();
        }
        assertThat(proposals.get(3).sequence())
                .as("and the next proposal comes after the previous execution")
                .isGreaterThan(executions.get(2).sequence());

        // ── F3 — THE PREDICTION WAS EXPLICIT AND PRIOR ─────────────────────────────────
        // The prediction the outcome is compared with is in the PROPOSAL, and the proposal
        // was recorded before the probe. This is read from the persisted record alone: the
        // reader never has to look at the code path to learn that the prediction came first.
        for (int index = 0; index < 4; index++) {
            ActiveDiscovery.Proposal proposal = proposals.get(index);
            ActiveDiscovery.Execution execution = executions.get(index);
            assertThat(proposal.probedPredictionAssignmentKey())
                    .as("the proposal names the assignment its own prediction is about")
                    .isEqualTo(execution.assignmentKey());
            assertThat(proposal.probedPredictionValue())
                    .as("and carries the value the model predicted BEFORE the world answered")
                    .isEqualTo(execution.predictedLamp());
            assertThat(proposal.probedPredictionUnanimous())
                    .as("and whether that prediction was unanimous")
                    .isEqualTo(execution.predictionUnanimous());
            assertThat(proposal.probedDisagreeingHypothesisIds())
                    .as("and WHICH candidates disagreed with it")
                    .isEqualTo(execution.predictedDisagreeingHypothesisIds());
        }

        // ── THE FOUR ASSIGNMENTS AND THEIR ROLES ─────────────────────────────────────
        assertThat(executions.stream().map(ActiveDiscovery.Execution::assignmentKey).toList())
                .as("the training set, the system's proposal and the held-out observation, "
                        + "in the order the journey consumed them")
                .containsExactly(TRAINING_FIRST, TRAINING_SECOND, PROPOSAL, HELD_OUT);
        assertThat(proposals.get(2).assignmentKey())
                .as("the system PROPOSED the third assignment")
                .isEqualTo(PROPOSAL);
        assertThat(executions.get(2).assignmentKey())
                .as("and the probe it ran is the assignment the proposal named — the purpose "
                        + "holds")
                .isEqualTo(PROPOSAL);

        // ── THE UNCERTAINTY, MEASURED SEPARATELY FROM THE NARROWING ──────────────────
        assertThat(proposals.stream().map(ActiveDiscovery.Proposal::priorSurvivingCount)
                .toList())
                .as("the uncertainty before each probe")
                .containsExactly(UNBIASED, 8, 4, 2);
        assertThat(proposals.get(2).requestedPredictionAssignmentKey())
                .as("the prediction the CALLER asked about is about the requested assignment")
                .isEqualTo(HELD_OUT);
        assertThat(proposals.get(2).requestedPredictionUnanimous())
                .as("and it was NOT unanimous")
                .isFalse();
        assertThat(proposals.get(2).requestedDisagreeingHypothesisIds())
                .as("and the candidates that disagreed with it are NAMED")
                .hasSize(2);
        assertThat(proposals.get(2).probedPredictionAssignmentKey())
                .as("the prediction the PROBE rests on is about the probed assignment, and the "
                        + "two are kept apart")
                .isEqualTo(PROPOSAL);
        assertThat(proposals.get(2).probedPredictionUnanimous())
                .as("and the probe's own prediction was a disagreement too")
                .isFalse();

        // ── THE MODEL NARROWING, MEASURED SEPARATELY ─────────────────────────────────
        // The narrowing is a property of the DURABLE APPLIED REVISION, not of the raw
        // observation: the revision exists only because the observation was committed.
        assertThat(revisions).as("one durable revision per committed observation").hasSize(4);
        assertThat(revisions.stream().map(ActiveDiscovery.Revision::postSurvivingCount).toList())
                .as("the model narrows 16 -> 8 -> 4 -> 2 -> 1")
                .containsExactly(8, 4, 2, 1);
        assertThat(revisions.get(3).settledStatement())
                .as("and the revision settles on the conjunction")
                .isEqualTo(CONJUNCTION);
        assertThat(revisions.get(3).caseId())
                .as("and the observation became a durable case")
                .isNotBlank();

        // ── THE PREDICTION CORRECTNESS, AND THE DISAGREEMENT, SEPARATELY ──────────────
        ActiveDiscovery.Execution heldOut = executions.get(3);
        assertThat(heldOut.predictedLamp())
                .as("the prior prediction at the held-out assignment was the tie-break's: the "
                        + "first surviving hypothesis is the always-false one")
                .isEqualTo("false");
        assertThat(heldOut.observedLamp())
                .as("and the world answered true")
                .isTrue();
        assertThat(heldOut.discrepancy())
                .as("so the discrepancy is RECORDED — a prediction is never turned into an "
                        + "observed fact")
                .isNotNull()
                .contains("predicted lamp=false")
                .contains("answered lamp=true");
        assertThat(heldOut.predictionUnanimous())
                .as("and the prediction was a disagreement, not a belief")
                .isFalse();
        assertThat(heldOut.predictedDisagreeingHypothesisIds())
                .as("with the disagreeing hypothesis named")
                .hasSize(1);
        assertThat(heldOut.observationId())
                .as("the observation itself is a separate fact")
                .isNotBlank();

        // ── CONTROL N9 — THE REPHRASED ASSIGNMENT IS THE SAME ASSIGNMENT ──────────────
        assertThat(executions.stream().map(ActiveDiscovery.Execution::assignmentKey).toList())
                .as("a rephrased request is normalised to the canonical assignment key — it "
                        + "is not a new assignment and not a new observation")
                .doesNotContain(HELD_OUT_REPHRASED)
                .contains(HELD_OUT);
        assertThat(workbench.storeForValidation().cases(WORKSPACE).stream()
                .map(recorded -> recorded.conditions()).toList())
                .as("and no case carries the rephrased spelling")
                .doesNotContain(HELD_OUT_REPHRASED)
                .allMatch(conditions -> conditions.matches("power=[01],switch=[01]"));
        assertThat(workbench.storeForValidation().cases(WORKSPACE))
                .as("one case per assignment of the domain — four, and no more")
                .hasSize(4);

        writeRows(proposals, authorizations, executions, store().probeRevisions(WORKSPACE));
    }

    @Test
    @DisplayName("the promotion is an IN-SAMPLE one and the independent post-revision "
            + "evaluation is NOT EXERCISED — the domain is exhausted")
    void thePromotionIsAnInSampleOne() {
        runJourney();

        List<Procedure> procedures = store().procedures(WORKSPACE);
        assertThat(procedures).as("one procedure was promoted").hasSize(1);
        Procedure promoted = procedures.get(0);
        assertThat(promoted.validationKind())
                .as("the promotion does NOT rest on independent evidence")
                .isEqualTo(ValidationKind.IN_SAMPLE);
        assertThat(promoted.validationAgreement())
                .as("the post-revision consistency, measured over the model's own data")
                .isEqualTo(1.0);
        assertThat(promoted.validationNote())
                .as("and the note says exactly what the agreement rests on")
                .contains("case(s) the model was built from")
                .contains("0 observation(s) the model was not built from");
        assertThat(promoted.validationNote())
                .as("so the empty denominator is stated, not hidden")
                .contains("the environment's input domain is exhausted");
    }

    @Test
    @DisplayName("the two measures of purposiveness are DEGENERATE on this world, and the "
            + "proposal is a documented tie-break")
    void thePurposivenessMeasuresAreDegenerate() {
        runJourney();

        List<ActiveDiscovery.Proposal> proposals = store().probeProposals(WORKSPACE);
        assertThat(proposals.stream()
                .map(ActiveDiscovery.Proposal::expectedInformationGain).toList())
                .as("MEASURE ONE — the expected information gain is 0.5 for EVERY unobserved "
                        + "assignment at EVERY step: the metric cannot rank them on this world")
                .containsOnly(0.5);
        assertThat(proposals.stream()
                .map(proposal -> proposal.probedSplitTrue() + "/" + proposal.probedSplitFalse())
                .toList())
                .as("MEASURE TWO — the survivors split EXACTLY evenly on the assignment that "
                        + "was chosen, so the discrimination measure cannot rank them either")
                .containsExactly("8/8", "4/4", "2/2", "1/1");
        assertThat(proposals).allSatisfy(proposal ->
                assertThat(proposal.purposivenessIsDegenerate())
                        .as("both measures are degenerate at this step")
                        .isTrue());
        assertThat(proposals).allSatisfy(proposal ->
                assertThat(proposal.rationaleKind())
                        .as("and the record says WHICH measure the rationale rests on")
                        .isEqualTo(ActiveDiscovery.RATIONALE_INFORMATION_GAIN));
        assertThat(proposals).allSatisfy(proposal ->
                assertThat(proposal.rationale())
                        .as("the rationale is not empty, and it names the hypotheses on both "
                                + "sides")
                        .isNotBlank()
                        .contains("surviving hypotheses"));
        assertThat(proposals.get(2).assignmentKey())
                .as("the proposal is the canonical-key tie-break — the first unobserved "
                        + "assignment")
                .isEqualTo(PROPOSAL);
    }

    // ── the durable state, and the restart ───────────────────────────────────

    @Test
    @DisplayName("the durable record of the journey survives a REAL restart of the serving "
            + "stack, and its order is still there")
    void theDurableRecordSurvivesARestart() {
        runJourney();

        List<ActiveDiscovery.Proposal> before = store().probeProposals(WORKSPACE);
        List<ActiveDiscovery.Authorization> authorizationsBefore =
                store().probeAuthorizations(WORKSPACE);
        List<ActiveDiscovery.Execution> executionsBefore = store().probeExecutions(WORKSPACE);
        assertThat(before).hasSize(4);

        // ── THE RESTART: the serving stack is closed and opened again over the same file ─
        service.shutdown();
        workbench.close();
        workbench = KnowledgeWorkbench.at(directory.resolve("cognitive.sqlite").toString());
        CognitiveStore reopened = new CognitiveStore(directory.resolve("cognitive.sqlite"));

        try {
            List<ActiveDiscovery.Proposal> after = reopened.probeProposals(WORKSPACE);
            List<ActiveDiscovery.Authorization> authorizationsAfter =
                    reopened.probeAuthorizations(WORKSPACE);
            List<ActiveDiscovery.Execution> executionsAfter = reopened.probeExecutions(WORKSPACE);
            List<ActiveDiscovery.Revision> revisionsAfter = reopened.probeRevisions(WORKSPACE);

            assertThat(after).as("the proposals survived the restart").hasSameSizeAs(before);
            assertThat(authorizationsAfter).as("and the decisions did too")
                    .hasSameSizeAs(authorizationsBefore);
            assertThat(executionsAfter).as("and the executions did too")
                    .hasSameSizeAs(executionsBefore);
            assertThat(revisionsAfter).as("and the durable applied revisions did too")
                    .hasSameSizeAs(store().probeRevisions(WORKSPACE));

            for (int index = 0; index < 4; index++) {
                assertThat(after.get(index).id()).isEqualTo(before.get(index).id());
                assertThat(after.get(index).sequence()).isEqualTo(before.get(index).sequence());
                assertThat(after.get(index).rationale())
                        .as("the rationale survived too — it was never in the durable record")
                        .isEqualTo(before.get(index).rationale());
                assertThat(executionsAfter.get(index).sequence())
                        .as("and the order is still the order")
                        .isEqualTo(executionsBefore.get(index).sequence());
                assertThat(after.get(index).sequence())
                        .isLessThan(authorizationsAfter.get(index).sequence());
                assertThat(authorizationsAfter.get(index).sequence())
                        .isLessThan(executionsAfter.get(index).sequence());
                assertThat(executionsAfter.get(index).sequence())
                        .as("and the durable applied revision comes after the execution it "
                                + "answers — after the restart as well")
                        .isLessThan(revisionsAfter.get(index).sequence());
            }
            assertThat(reopened.probeRevisions(WORKSPACE).get(3).settledStatement())
                    .as("the durable applied revision survived")
                    .isEqualTo(CONJUNCTION);
            assertThat(executionsAfter.get(3).observedLamp())
                    .as("and the raw observation is still an observation")
                    .isTrue();
        } finally {
            reopened.close();
        }
    }

    // ── the controls ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("CONTROL N1 — the unauthorised probe: the probe is NOT executed, the episode "
            + "ends in a refusal that names the missing authorization, and the world is not "
            + "asked")
    void theUnauthorisedProbeIsRefusedWithoutAnEffect() {
        service.probeIssuer(new UnrecordedIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus())
                .as("the episode ends in a refusal")
                .isEqualTo(409);
        assertThat(body(response).get("status")).isEqualTo("REFUSED");
        assertThat(String.valueOf(body(response).get("answer")))
                .as("and the refusal NAMES the missing authorization")
                .contains("The probe was refused")
                .contains("not recorded in the workspace");

        assertThat(world.probeCount())
                .as("the world was not asked — the counter the world keeps itself")
                .isZero();
        assertThat(store().probeAuthorizations(WORKSPACE))
                .as("and the decision is in the durable record")
                .hasSize(1);
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(store().probeExecutions(WORKSPACE))
                .as("the execution is recorded as SKIPPED, not as a success")
                .hasSize(1);
        ActiveDiscovery.Execution skipped = store().probeExecutions(WORKSPACE).get(0);
        assertThat(skipped.status()).isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
        assertThat(skipped.observationId()).isNull();
        assertThat(skipped.observedLamp()).isNull();
        assertThat(service.store().predictions(WORKSPACE))
                .as("the prediction was still written — the refusal stops the probe, not the "
                        + "record")
                .isNotEmpty();
        assertThat(workbench.storeForValidation().cases(WORKSPACE))
                .as("and NO observation was produced")
                .isEmpty();
    }

    @Test
    @DisplayName("CONTROL N2 — the mismatched authority: an authority that binds a different "
            + "environment is refused, and the world is not asked")
    void theMismatchedAuthorityIsRefusedWithoutAnEffect() {
        service.probeIssuer(new MismatchedIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(String.valueOf(body(response).get("answer")))
                .contains("The probe was refused")
                .contains("does not carry another");
        assertThat(world.probeCount()).isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N3 — the stale authority: a grant issued against a state the world "
            + "has left behind is refused, and the world is not asked")
    void theStaleAuthorityIsRefusedWithoutAnEffect() {
        service.probeIssuer(new StaleIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(String.valueOf(body(response).get("answer")))
                .contains("The probe was refused")
                .contains("does not outlive the state it was made for");
        assertThat(world.probeCount()).isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_STALE);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N15 — the observation that was NEVER COMMITTED: the raw observation "
            + "stays in the durable record, the applied revision does not exist, and a RESUME "
            + "does not probe the world a second time")
    void theObservationThatWasNeverCommittedIsRecordedTruthfully() {
        // The failpoint is the product's own contract for failing a request at an exact
        // point of its lifecycle: it throws AFTER the world has answered and BEFORE the
        // observation is committed. That is exactly the window in which a record could
        // claim a durable revision that never happened.
        CognitiveService failing = new CognitiveService(() -> "token-" + tokens.incrementAndGet(),
                () -> "2026-11-30T00:00:0" + (tokens.incrementAndGet() % 10) + "Z",
                RequestFailpoint.throwing(RequestCheckpoint.EXPERIMENT_EXECUTED));
        failing.workbench(workbench);
        failing.environment(world);
        failing.monotonicClock(() -> 0L);
        CognitiveResource failingResource = new CognitiveResource();
        failingResource.service = failing;

        Response response = failingResource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST, "fail-key"));

        assertThat(response.getStatus())
                .as("the cycle failed at the injected point")
                .isEqualTo(500);
        assertThat(world.probeCount())
                .as("the world WAS asked — and the answer is a fact that is not rolled back")
                .isEqualTo(1);

        // ── THE RAW OBSERVATION IS THERE ────────────────────────────────────────────
        List<ActiveDiscovery.Execution> executions = store().probeExecutions(WORKSPACE);
        assertThat(executions).as("the raw observation was recorded").hasSize(1);
        ActiveDiscovery.Execution raw = executions.get(0);
        assertThat(raw.status()).isEqualTo(ActiveDiscovery.Execution.EXECUTED);
        assertThat(raw.observedLamp())
                .as("and it says what the world actually answered")
                .isFalse();
        assertThat(raw.observationId()).isNotBlank();
        assertThat(raw.priorSurvivingCount()).isEqualTo(16);

        // ── AND THE DURABLE APPLIED REVISION IS NOT ────────────────────────────────
        assertThat(store().probeRevisions(WORKSPACE))
                .as("there is NO durable applied revision: the observation was never "
                        + "committed, and the record does not pretend otherwise")
                .isEmpty();
        assertThat(workbench.storeForValidation().cases(WORKSPACE))
                .as("and no case was written")
                .isEmpty();

        // ── AND THE TRUTH SURVIVES A RESTART ──────────────────────────────────────
        CognitiveStore reopened = new CognitiveStore(directory.resolve("cognitive.sqlite"));
        try {
            assertThat(reopened.probeExecutions(WORKSPACE))
                    .as("after a real restart the raw observation is still there")
                    .hasSize(1);
            assertThat(reopened.probeExecutions(WORKSPACE).get(0).observedLamp())
                    .isFalse();
            assertThat(reopened.probeRevisions(WORKSPACE))
                    .as("and the applied revision is still absent — the record did not change "
                            + "its mind because the process came back")
                    .isEmpty();
        } finally {
            reopened.close();
        }

        // ── AND A RESUME DOES NOT PROBE THE WORLD A SECOND TIME ────────────────────
        Response resumed = failingResource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST, "fail-key"));
        assertThat(resumed.getStatus())
                .as("the resumed request is answered")
                .isEqualTo(500);
        assertThat(body(resumed).get("episodeId"))
                .as("and it names the FIRST episode: the request's own durable record is "
                        + "what answers it")
                .isEqualTo(body(response).get("episodeId"));
        assertThat(world.probeCount())
                .as("and the world was NOT asked a second time")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("CONTROL N16 — the same assignment asked twice under TWO different "
            + "idempotency keys: the case is the SAME case, and the observation is not "
            + "duplicated")
    void theSameAssignmentUnderTwoKeysIsOneCaseAndNotADuplicatedObservation() {
        Response first = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST, "key-one"));
        Response second = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST, "key-two"));

        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(second.getStatus()).isEqualTo(200);
        assertThat(world.probeCount())
                .as("the world was asked twice — they are two logical requests")
                .isEqualTo(2);

        // The second request asks for an assignment the model has ALREADY seen, and the
        // system does not observe it again: it probes its OWN next proposal. The observation
        // set stays a SET — no assignment becomes two cases.
        List<Case> cases = workbench.storeForValidation().cases(WORKSPACE);
        assertThat(cases.stream().map(Case::conditions).distinct().count())
                .as("no assignment was observed twice as two cases")
                .isEqualTo(cases.size());
        assertThat(cases)
                .as("and the case ids are distinct")
                .extracting(Case::id)
                .doesNotHaveDuplicates();
        assertThat(store().probeRevisions(WORKSPACE))
                .as("both probes produced a durable applied revision")
                .hasSize(2);
        assertThat(store().probeRevisions(WORKSPACE).get(0).caseId())
                .as("and they name DIFFERENT cases — the second probe was of another "
                        + "assignment, not a duplicate of the first")
                .isNotEqualTo(store().probeRevisions(WORKSPACE).get(1).caseId());
    }

    @Test
    @DisplayName("CONTROL N10 — the grant of ANOTHER capability: the gate accepts the probe's "
            + "own permission and no other, and the world is not asked")
    void aGrantOfAnotherCapabilityIsRefusedWithoutAnEffect() {
        service.probeIssuer(new WrongCapabilityIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(String.valueOf(body(response).get("answer")))
                .as("the refusal names the permission the probe needs")
                .contains("The probe was refused")
                .contains(ActiveDiscovery.PERMISSION_PROBE);
        assertThat(world.probeCount())
                .as("the world was not asked — a real permission is not the probe's permission")
                .isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N11 — the grant of ANOTHER workspace: a permission of another "
            + "workspace is not a permission here, and the world is not asked")
    void aGrantOfAnotherWorkspaceIsRefusedWithoutAnEffect() {
        service.probeIssuer(new ForeignWorkspaceIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(String.valueOf(body(response).get("answer")))
                .as("the refusal says the authority is not recorded IN THIS workspace")
                .contains("The probe was refused")
                .contains("not recorded in the workspace");
        assertThat(world.probeCount()).isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N12 — the grant that binds NOTHING: a permission that names no "
            + "experiment, assignment and state revision is refused, and the world is not asked")
    void aGrantThatBindsNothingIsRefusedWithoutAnEffect() {
        service.probeIssuer(new UnboundIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(String.valueOf(body(response).get("answer")))
                .as("the refusal says that the authority binds nothing")
                .contains("The probe was refused")
                .contains("binds nothing");
        assertThat(world.probeCount()).isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N13 — the candidate that describes itself differently from the "
            + "authority issued for it is refused, and the world is not asked")
    void aCandidateThatDescribesItselfDifferentlyIsRefusedWithoutAnEffect() {
        service.probeIssuer(new SelfDescribingIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(world.probeCount()).isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .as("the ISSUED authority wins over the candidate's own description")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N14 — the candidate that is a DIFFERENT action from the one issued "
            + "for is refused, and the world is not asked")
    void aCandidateThatIsAnotherActionIsRefusedWithoutAnEffect() {
        service.probeIssuer(new WrongActionIssuer());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(world.probeCount()).isZero();
        assertThat(store().probeAuthorizations(WORKSPACE).get(0).decision())
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);
        assertThat(store().probeExecutions(WORKSPACE).get(0).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
    }

    @Test
    @DisplayName("CONTROL N4 — the replayed request: the repeated delivery of an idempotency "
            + "key returns the first outcome and does NO work")
    void theReplayedRequestDoesNoWork() {
        Response first = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST, "pilot-key-1"));
        assertThat(first.getStatus()).isEqualTo(200);
        int probesAfterFirst = world.probeCount();
        assertThat(probesAfterFirst).isEqualTo(1);

        Response replay = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST, "pilot-key-1"));

        assertThat(replay.getStatus()).isEqualTo(200);
        assertThat(body(replay).get("episodeId"))
                .as("the replay names the FIRST episode")
                .isEqualTo(body(first).get("episodeId"));
        assertThat(world.probeCount())
                .as("and the world was not asked a second time")
                .isEqualTo(probesAfterFirst);
        assertThat(store().probeExecutions(WORKSPACE))
                .as("no second execution was recorded")
                .hasSize(1);
    }

    @Test
    @DisplayName("CONTROL N6 — without the revision the model does not settle and nothing is "
            + "promoted: the fourth probe is refused, so the fourth observation is never "
            + "obtained")
    void withoutTheRevisionNothingSettles() {
        // The grant covers the training set and the proposal, and NOT the held-out
        // assignment. The journey therefore runs to the end and the revision never happens.
        service.probeIssuer(new RestrictedIssuer(Set.of(TRAINING_FIRST, TRAINING_SECOND, PROPOSAL)));

        assertThat(resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST)).getStatus()).isEqualTo(200);
        assertThat(resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_SECOND)).getStatus()).isEqualTo(200);
        assertThat(resource.observe(
                new CognitiveResource.ObserveRequest(HELD_OUT)).getStatus()).isEqualTo(200);
        Response fourth = resource.observe(
                new CognitiveResource.ObserveRequest(HELD_OUT));

        assertThat(fourth.getStatus())
                .as("the held-out observation is refused")
                .isEqualTo(409);
        assertThat(world.probeCount())
                .as("so the world was asked three times and not four")
                .isEqualTo(3);

        List<ActiveDiscovery.Execution> executions = store().probeExecutions(WORKSPACE);
        assertThat(executions).hasSize(4);
        assertThat(store().probeRevisions(WORKSPACE).get(2).postSurvivingCount())
                .as("after the proposal the model still holds two candidates")
                .isEqualTo(2);
        assertThat(executions.get(3).status())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
        assertThat(store().probeRevisions(WORKSPACE))
                .as("and there is NO durable applied revision for the refused probe — the "
                        + "revision exists only for a committed observation")
                .hasSize(3);
        assertThat(store().procedures(WORKSPACE))
                .as("so nothing was promoted — the promotion rests on the revision")
                .isEmpty();
    }

    @Test
    @DisplayName("CONTROL N8 — a failed probe leaves a record that is NOT a success and "
            + "carries NO observation")
    void aFailedProbeFabricatesNothing() {
        service.environment(new FailingEnvironment());

        Response response = resource.observe(
                new CognitiveResource.ObserveRequest(TRAINING_FIRST));

        assertThat(response.getStatus())
                .as("the cycle failed")
                .isEqualTo(500);
        assertThat(body(response).get("status")).isEqualTo("FAILED");

        List<ActiveDiscovery.Execution> executions = store().probeExecutions(WORKSPACE);
        assertThat(executions).as("the attempt is in the durable record").hasSize(1);
        ActiveDiscovery.Execution failed = executions.get(0);
        assertThat(failed.status()).isEqualTo(ActiveDiscovery.Execution.FAILED);
        assertThat(failed.observationId())
                .as("and it carries NO observation — a failed probe fabricates nothing")
                .isNull();
        assertThat(failed.observedLamp()).isNull();
        assertThat(failed.discrepancy())
                .as("and it says why it failed")
                .isNotNull()
                .contains("the world did not answer");
        assertThat(workbench.storeForValidation().cases(WORKSPACE))
                .as("no case was written for an observation that never happened")
                .isEmpty();
        assertThat(store().probeAuthorizations(WORKSPACE))
                .as("and the authorization WAS decided before the attempt")
                .hasSize(1);
    }

    @Test
    @DisplayName("CONTROL N7 — a conflicting observation on the SERVED route is HELD rather "
            + "than absorbed: the model stands, the disagreement is recorded, and the durable "
            + "record says so")
    void aConflictingObservationIsHeldRatherThanAbsorbed() {
        // The journey first: the model settles on the conjunction.
        runJourney();
        List<ActiveDiscovery.Execution> before = store().probeExecutions(WORKSPACE);
        assertThat(before).hasSize(4);
        assertThat(store().probeRevisions(WORKSPACE).get(3).settledStatement())
                .as("the model has SETTLED, so a contradiction is a conflict with a BELIEF")
                .isEqualTo(CONJUNCTION);

        // The world is told to contradict itself ONCE. It is the world's own fault injector,
        // not a second rule: the next answer is the opposite of what the rule says.
        world.contradictNext();

        // The regulation now asks for evidence — the uncertainty rose during the journey —
        // so the served path probes again, and the probe is the one that meets the
        // contradiction.
        Response after = resource.observe(
                new CognitiveResource.ObserveRequest(HELD_OUT));
        assertThat(after.getStatus()).isEqualTo(200);

        List<ActiveDiscovery.Execution> executions = store().probeExecutions(WORKSPACE);
        assertThat(executions).as("the served path probed once more").hasSize(5);
        ActiveDiscovery.Execution conflicting = executions.get(4);
        assertThat(conflicting.priorSurvivingCount())
                .as("the model held one survivor before the contradiction")
                .isEqualTo(1);
        ActiveDiscovery.Revision conflictingRevision = store().probeRevisions(WORKSPACE).get(4);
        assertThat(conflictingRevision.postSurvivingCount())
                .as("and the model was NOT rewritten: it still holds the one survivor it had — "
                        + "the survivor count does NOT change across a conflicting observation")
                .isEqualTo(conflicting.priorSurvivingCount());
        assertThat(conflicting.discrepancy())
                .as("the disagreement is RECORDED, not dropped")
                .isNotNull()
                .contains("the model predicted lamp=");

        List<ErrorSignal> errors = store().errors(WORKSPACE);
        assertThat(errors)
                .as("and a prediction error was recorded")
                .isNotEmpty();
        ErrorSignal error = errors.get(errors.size() - 1);
        assertThat(error.disposition())
                .as("as an UNRESOLVED one — the cause is not established")
                .isEqualTo(ErrorSignal.Disposition.UNRESOLVED);
        assertThat(error.caseIds())
                .as("and it names the case the contradiction became")
                .isNotEmpty();
        assertThat(workbench.storeForValidation().caseDispositions(WORKSPACE).values())
                .as("the case carries the disposition that says the observation does NOT "
                        + "constrain the active model")
                .contains(io.matrix.cognitive.microworld.ObservationDisposition.UNRESOLVED);
    }

    @Test
    @DisplayName("the gate refuses for every reason it names, and each reason is a different "
            + "failure")
    void theGateRefusesForEveryReasonItNames() {
        CognitiveTask authority = new CognitiveTask("tsk-1", WORKSPACE, "active-discovery",
                "because", "a goal", "a benefit", "a cost", "a completion", "a stop",
                List.of(PROBE), 250L, CognitiveTask.STATUS_OPEN, "2026-11-30T00:00:00Z", null);
        Action action = action("act-1", "tsk-1", ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L);
        ActiveDiscovery.Authority binding = binding("tsk-1", WORKSPACE, ENVIRONMENT, "exp-1",
                TRAINING_FIRST, 7L, "act-1", PROBE);

        assertThat(ActiveDiscovery.decide(action, authority, binding, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L))
                .as("everything matches")
                .matches(decision -> decision.allowed());

        assertThat(ActiveDiscovery.decide(null, authority, binding, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L).code())
                .as("no authority at all")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(ActiveDiscovery.decide(action, null, binding, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L).code())
                .as("an authority that was never recorded")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(ActiveDiscovery.decide(action, authority, null, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L).code())
                .as("an authority that binds nothing")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(ActiveDiscovery.decide(action, authority, binding, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 8L).code())
                .as("a state revision the world has left behind")
                .isEqualTo(ActiveDiscovery.REFUSED_STALE);
        assertThat(ActiveDiscovery.decide(action, authority, binding, WORKSPACE,
                "micro-world.other", "exp-1", TRAINING_FIRST, 7L).code())
                .as("a different environment")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);
        assertThat(ActiveDiscovery.decide(action, authority, binding, WORKSPACE, ENVIRONMENT,
                "exp-2", TRAINING_FIRST, 7L).code())
                .as("a different experiment")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);
        assertThat(ActiveDiscovery.decide(action, authority, binding, WORKSPACE, ENVIRONMENT,
                "exp-1", PROPOSAL, 7L).code())
                .as("a different assignment")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);
        assertThat(ActiveDiscovery.decide(action, closedAuthority(), binding, WORKSPACE,
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L).code())
                .as("an authority that is not open")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(ActiveDiscovery.decide(action, narrowAuthority(), binding, WORKSPACE,
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L).code())
                .as("an authority whose allow-list does not permit the probe")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
    }

    @Test
    @DisplayName("the gate accepts the probe's OWN permission and no other, and it binds the "
            + "workspace the probe would happen in")
    void theGateAcceptsTheProbesOwnPermissionAndNoOther() {
        CognitiveTask authority = new CognitiveTask("tsk-1", WORKSPACE, "active-discovery",
                "because", "a goal", "a benefit", "a cost", "a completion", "a stop",
                List.of(PROBE), 250L, CognitiveTask.STATUS_OPEN, "2026-11-30T00:00:00Z", null);
        Action action = action("act-1", "tsk-1", ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L);
        ActiveDiscovery.Authority binding = binding("tsk-1", WORKSPACE, ENVIRONMENT, "exp-1",
                TRAINING_FIRST, 7L, "act-1", PROBE);

        // A grant that names ANOTHER capability — one that is really a permission, the
        // investigation task's own — is still not the probe's permission.
        CognitiveTask otherCapability = new CognitiveTask("tsk-1", WORKSPACE,
                "active-discovery", "because", "a goal", "a benefit", "a cost", "a completion",
                "a stop", List.of("probe-microworld"), 250L, CognitiveTask.STATUS_OPEN,
                "2026-11-30T00:00:00Z", null);
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, "exp-1");
        parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, TRAINING_FIRST);
        parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, "7");
        Action otherAction = Action.probe("act-1", ENVIRONMENT, parameters, 250L)
                .authorisedBy("tsk-1", "probe-microworld");
        ActiveDiscovery.Authority otherBinding = binding("tsk-1", WORKSPACE, ENVIRONMENT, "exp-1",
                TRAINING_FIRST, 7L, "act-1", "probe-microworld");

        assertThat(ActiveDiscovery.decide(otherAction, otherCapability, otherBinding, WORKSPACE,
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L).code())
                .as("a capability that is in the allow-list and is not the probe's permission")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
        assertThat(ActiveDiscovery.decide(action, authority, binding, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L).allowed())
                .as("and the probe's own permission IS accepted")
                .isTrue();

        // A grant of ANOTHER workspace is not a permission here.
        CognitiveTask foreign = new CognitiveTask("tsk-1", "micro-world.foreign",
                "active-discovery", "because", "a goal", "a benefit", "a cost", "a completion",
                "a stop", List.of(PROBE), 250L, CognitiveTask.STATUS_OPEN, "2026-11-30T00:00:00Z",
                null);
        ActiveDiscovery.Authority foreignBinding = binding("tsk-1", "micro-world.foreign",
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L, "act-1", PROBE);
        assertThat(ActiveDiscovery.decide(action, foreign, foreignBinding, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L).code())
                .as("a grant of another workspace")
                .isEqualTo(ActiveDiscovery.REFUSED_UNAUTHORIZED);
    }

    @Test
    @DisplayName("the gate reads the ISSUED authority and not the candidate's own description "
            + "of itself")
    void theGateReadsTheIssuedAuthorityAndNotTheCandidate() {
        CognitiveTask authority = new CognitiveTask("tsk-1", WORKSPACE, "active-discovery",
                "because", "a goal", "a benefit", "a cost", "a completion", "a stop",
                List.of(PROBE), 250L, CognitiveTask.STATUS_OPEN, "2026-11-30T00:00:00Z", null);

        // The candidate describes itself perfectly; the authority issued for it binds
        // something else. The authority wins.
        Action candidate = action("act-1", "tsk-1", ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L);
        ActiveDiscovery.Authority other = binding("tsk-1", WORKSPACE, ENVIRONMENT, "exp-2",
                TRAINING_FIRST, 7L, "act-1", PROBE);
        assertThat(ActiveDiscovery.decide(candidate, authority, other, WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 7L).code())
                .as("the issued authority binds another experiment than the candidate names")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);

        ActiveDiscovery.Authority otherAssignment = binding("tsk-1", WORKSPACE, ENVIRONMENT,
                "exp-1", PROPOSAL, 7L, "act-1", PROBE);
        assertThat(ActiveDiscovery.decide(candidate, authority, otherAssignment, WORKSPACE,
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L).code())
                .as("the issued authority binds another assignment than the candidate names")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);

        ActiveDiscovery.Authority otherAction = binding("tsk-1", WORKSPACE, ENVIRONMENT, "exp-1",
                TRAINING_FIRST, 7L, "act-somebody-else", PROBE);
        assertThat(ActiveDiscovery.decide(candidate, authority, otherAction, WORKSPACE,
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L).code())
                .as("the issued authority was issued for another action")
                .isEqualTo(ActiveDiscovery.REFUSED_MISMATCHED);

        ActiveDiscovery.Authority otherRevision = binding("tsk-1", WORKSPACE, ENVIRONMENT,
                "exp-1", TRAINING_FIRST, 6L, "act-1", PROBE);
        assertThat(ActiveDiscovery.decide(candidate, authority, otherRevision, WORKSPACE,
                ENVIRONMENT, "exp-1", TRAINING_FIRST, 7L).code())
                .as("the issued authority was issued against another state revision")
                .isEqualTo(ActiveDiscovery.REFUSED_STALE);
    }

    // ── the helpers ──────────────────────────────────────────────────────────

    /**
     * Runs the journey: two training observations, the system's proposal, and the held-out
     * observation that revises the model.
     */
    private void runJourney() {
        assertThat(resource.observe(new CognitiveResource.ObserveRequest(TRAINING_FIRST))
                .getStatus()).isEqualTo(200);
        assertThat(resource.observe(new CognitiveResource.ObserveRequest(TRAINING_SECOND))
                .getStatus()).isEqualTo(200);
        // The caller asks about the held-out assignment — REPHRASED, with a space after the
        // comma. It is the same assignment, and it must be recorded as the same assignment.
        // The SYSTEM probes its own proposal.
        assertThat(resource.observe(
                new CognitiveResource.ObserveRequest(HELD_OUT_REPHRASED)).getStatus())
                .isEqualTo(200);
        // Now the held-out assignment is the only one left, so the system proposes it.
        assertThat(resource.observe(new CognitiveResource.ObserveRequest(HELD_OUT)).getStatus())
                .isEqualTo(200);
    }

    /**
     * Writes the journey's measured rows into the build directory.
     *
     * <p><b>The rows are deterministic</b> — no timestamp, no wall clock and no random value
     * enters them — so an ordinary re-run produces byte-identical rows, and the retained
     * evidence is therefore immutable on a re-run in the only sense that matters: the
     * numbers do not move because the machine was busy. The rows are written into the BUILD
     * directory and never into {@code docs-v2/}: the retention step copies them, so a test
     * run can never rewrite published evidence by accident.</p>
     *
     * @param proposals      the proposals the journey made
     * @param authorizations the decisions about them
     * @param executions     the executions
     */
    private void writeRows(List<ActiveDiscovery.Proposal> proposals,
                            List<ActiveDiscovery.Authorization> authorizations,
                            List<ActiveDiscovery.Execution> executions,
                            List<ActiveDiscovery.Revision> revisions) {
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"wave\": \"CRJ-01 / ACTIVE-DISCOVERY\",\n");
        json.append("  \"scope\": \"MECHANISM-ONLY PILOT, N=1 - the lamp world's four "
                + "assignments, no comparative claim\",\n");
        json.append("  \"rows\": [\n");
        for (int index = 0; index < executions.size(); index++) {
            ActiveDiscovery.Proposal proposal = proposals.get(index);
            ActiveDiscovery.Authorization authorization = authorizations.get(index);
            ActiveDiscovery.Execution execution = executions.get(index);
            json.append("    {");
            json.append("\"step\": ").append(index + 1);
            json.append(", \"assignmentKey\": \"").append(execution.assignmentKey()).append("\"");
            json.append(", \"experimentId\": \"").append(proposal.experimentId()).append("\"");
            json.append(", \"proposedAssignmentKey\": \"").append(proposal.assignmentKey())
                    .append("\"");
            json.append(", \"expectedInformationGain\": ")
                    .append(proposal.expectedInformationGain());
            json.append(", \"priorSurvivingCount\": ").append(proposal.priorSurvivingCount());
            json.append(", \"postSurvivingCount\": ")
                    .append(revisions.get(index).postSurvivingCount());
            json.append(", \"requestedPredictionAssignmentKey\": ")
                    .append(quote(proposal.requestedPredictionAssignmentKey()));
            json.append(", \"requestedPredictionValue\": ")
                    .append(quote(proposal.requestedPredictionValue()));
            json.append(", \"requestedPredictionUnanimous\": ")
                    .append(proposal.requestedPredictionUnanimous() == null ? "null"
                            : proposal.requestedPredictionUnanimous().toString());
            json.append(", \"requestedDisagreeingCount\": ")
                    .append(proposal.requestedDisagreeingHypothesisIds().size());
            json.append(", \"probedPredictionAssignmentKey\": ")
                    .append(quote(proposal.probedPredictionAssignmentKey()));
            json.append(", \"probedPredictionValue\": ")
                    .append(quote(proposal.probedPredictionValue()));
            json.append(", \"probedPredictionUnanimous\": ")
                    .append(proposal.probedPredictionUnanimous() == null ? "null"
                            : proposal.probedPredictionUnanimous().toString());
            json.append(", \"probedSplitTrue\": ").append(proposal.probedSplitTrue());
            json.append(", \"probedSplitFalse\": ").append(proposal.probedSplitFalse());
            json.append(", \"rationaleKind\": ").append(quote(proposal.rationaleKind()));
            json.append(", \"predictedLamp\": ").append(quote(execution.predictedLamp()));
            json.append(", \"predictionUnanimous\": ")
                    .append(execution.predictionUnanimous() == null ? "null"
                            : execution.predictionUnanimous().toString());
            json.append(", \"observedLamp\": ")
                    .append(execution.observedLamp() == null ? "null"
                            : execution.observedLamp().toString());
            json.append(", \"discrepancy\": ").append(quote(execution.discrepancy()));
            json.append(", \"settledStatement\": ")
                    .append(quote(revisions.get(index).settledStatement()));
            json.append(", \"caseId\": ").append(quote(revisions.get(index).caseId()));
            json.append(", \"revisionSequence\": ").append(revisions.get(index).sequence());
            json.append(", \"disposition\": ").append(quote(revisions.get(index).disposition()));
            json.append(", \"authorizationDecision\": \"").append(authorization.decision())
                    .append("\"");
            json.append(", \"executionStatus\": \"").append(execution.status()).append("\"");
            json.append(", \"proposalSequence\": ").append(proposal.sequence());
            json.append(", \"authorizationSequence\": ").append(authorization.sequence());
            json.append(", \"executionSequence\": ").append(execution.sequence());
            json.append("}").append(index + 1 < executions.size() ? "," : "").append("\n");
        }
        json.append("  ]\n}\n");
        try {
            Path directory = Path.of("build", "active-discovery");
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("CRJ-01-ACTIVE-DISCOVERY-ROWS.json"),
                    json.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("the journey's rows could not be written", e);
        }
    }

    /** A JSON string, or null. */
    private static String quote(String value) {
        return value == null ? "null"
                : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** The cognitive store the served path writes through. */
    private CognitiveStore store() {
        return service.store();
    }

    /** The body of a response. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(Response response) {
        return (Map<String, Object>) response.getEntity();
    }

    /** The four assignments of the lamp world. */
    private static List<WorldInput> allAssignments() {
        List<WorldInput> inputs = new ArrayList<>();
        for (String key : List.of(TRAINING_FIRST, TRAINING_SECOND, PROPOSAL, HELD_OUT)) {
            inputs.add(MicroWorldCodec.parseAssignment(key));
        }
        return inputs;
    }

    /** Records an authority under its identity, with the permissions it grants. */
    private static void record(CognitiveStore store, String taskId, String now,
                               List<String> permissions) {
        store.recordTask(new CognitiveTask(taskId, WORKSPACE, "active-discovery",
                "the grant under test", "a goal", "a benefit", "a cost", "a completion",
                "a stop", permissions, 250L, CognitiveTask.STATUS_OPEN, now, null));
    }

    /** An action that binds one probe to one authority. */
    private static Action action(String actionId, String taskId, String environmentId,
                                 String experimentId, String assignmentKey, long stateRevision) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experimentId);
        parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignmentKey);
        parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
        return Action.probe(actionId, environmentId, parameters, 250L).authorisedBy(taskId, PROBE);
    }

    /** The issued authority the gate reads back. */
    private static ActiveDiscovery.Authority binding(String authorityId, String workspaceId,
                                                     String environmentId, String experimentId,
                                                     String assignmentKey, long stateRevision,
                                                     String actionId, String capability) {
        return new ActiveDiscovery.Authority(authorityId, workspaceId, environmentId, experimentId,
                assignmentKey, stateRevision, actionId, capability, "2026-11-30T00:00:00Z");
    }

    /** An authority that has been closed. */
    private static CognitiveTask closedAuthority() {
        return new CognitiveTask("tsk-1", WORKSPACE, "active-discovery", "because", "a goal",
                "a benefit", "a cost", "a completion", "a stop", List.of(PROBE), 250L,
                CognitiveTask.STATUS_STOPPED, "2026-11-30T00:00:00Z", "2026-11-30T00:00:01Z");
    }

    /** An authority that does not permit the probe. */
    private static CognitiveTask narrowAuthority() {
        return new CognitiveTask("tsk-1", WORKSPACE, "active-discovery", "because", "a goal",
                "a benefit", "a cost", "a completion", "a stop", List.of("PROBE-TRAINING"), 250L,
                CognitiveTask.STATUS_OPEN, "2026-11-30T00:00:00Z", null);
    }

    // ── the test doubles ─────────────────────────────────────────────────────

    /**
     * An issuer that hands back an authority it never recorded.
     *
     * <p>The store is the only thing that can say whether an authority exists, and an
     * authority that is not recorded was never issued.</p>
     */
    private static final class UnrecordedIssuer implements ActiveDiscovery.Issuer {
        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            return action("act-probe-" + episodeId, "tsk-probe-" + episodeId, ENVIRONMENT,
                    experiment.id(), assignment.key(), stateRevision);
        }
    }

    /**
     * An issuer whose authority binds a different environment.
     *
     * <p>The authority IS recorded — it exists, it is open and it permits the probe. What is
     * wrong with it is the environment it binds, and that is a different failure from an
     * authority that does not exist.</p>
     */
    private static final class MismatchedIssuer implements ActiveDiscovery.Issuer {
        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            record(store, taskId, now, List.of(PROBE));
            String actionId = "act-probe-" + episodeId;
            // The ISSUED authority binds a different environment. The gate reads THIS — the
            // binding the issuer wrote down — and not the candidate's description of itself.
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    "micro-world.other", experiment.id(), assignment.key(), stateRevision,
                    actionId, PROBE, now));
            return action(actionId, taskId, "micro-world.other", experiment.id(),
                    assignment.key(), stateRevision);
        }
    }

    /**
     * An issuer whose authority was issued against a state the world has left behind.
     *
     * <p>The authority exists and permits the probe; it is only bound to a revision that is
     * not the current one.</p>
     */
    private static final class StaleIssuer implements ActiveDiscovery.Issuer {
        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            record(store, taskId, now, List.of(PROBE));
            String actionId = "act-probe-" + episodeId;
            // The ISSUED authority was bound to a revision the world has left behind.
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    ENVIRONMENT, experiment.id(), assignment.key(), stateRevision - 1L, actionId,
                    PROBE, now));
            return action(actionId, taskId, ENVIRONMENT, experiment.id(), assignment.key(),
                    stateRevision - 1L);
        }
    }

    /**
     * An issuer whose authority permits a NAMED set of assignments and nothing else.
     *
     * <p>The authority is recorded under a per-episode identity, and its allow-list names the
     * permission of the probe only when the assignment is one the grant covers.</p>
     */
    private static final class RestrictedIssuer implements ActiveDiscovery.Issuer {

        private final Set<String> permitted;

        RestrictedIssuer(Set<String> permitted) {
            this.permitted = Set.copyOf(permitted);
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            String permission = permitted.contains(assignment.key()) ? PROBE : "PROBE-TRAINING";
            store.recordTask(new CognitiveTask(taskId, WORKSPACE, "active-discovery",
                    "the grant covers a named set of assignments", "a goal", "a benefit",
                    "a cost", "a completion", "a stop", List.of(permission), 250L,
                    CognitiveTask.STATUS_OPEN, now, null));
            String actionId = "act-probe-" + episodeId;
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    ENVIRONMENT, experiment.id(), assignment.key(), stateRevision, actionId,
                    permission, now));
            return action(actionId, taskId, ENVIRONMENT, experiment.id(), assignment.key(),
                    stateRevision);
        }
    }

    /**
     * An issuer whose grant permits a DIFFERENT capability — one that IS in the allow-list.
     *
     * <p><b>This is the control that separates "the gate accepts any capability the grant
     * names" from "the gate accepts the probe's permission and nothing else".</b> The
     * investigation task's own permission is {@code probe-microworld}; a grant that names it
     * and an action that asks for it are self-consistent, and they are still not a probe's
     * permission.</p>
     */
    private static final class WrongCapabilityIssuer implements ActiveDiscovery.Issuer {

        /** The investigation task's own permission — a real permission, and not this one. */
        static final String OTHER_CAPABILITY = "probe-microworld";

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            record(store, taskId, now, List.of(OTHER_CAPABILITY));
            String actionId = "act-probe-" + episodeId;
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    ENVIRONMENT, experiment.id(), assignment.key(), stateRevision, actionId,
                    OTHER_CAPABILITY, now));
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return Action.probe(actionId, ENVIRONMENT, parameters, 250L)
                    .authorisedBy(taskId, OTHER_CAPABILITY);
        }
    }

    /**
     * An issuer whose grant belongs to ANOTHER workspace.
     *
     * <p>A permission of another workspace is not a permission here, whatever it permits.</p>
     */
    private static final class ForeignWorkspaceIssuer implements ActiveDiscovery.Issuer {

        /** The workspace the grant belongs to. */
        static final String OTHER_WORKSPACE = "micro-world.foreign";

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            store.recordTask(new CognitiveTask(taskId, OTHER_WORKSPACE, "active-discovery",
                    "the grant under test", "a goal", "a benefit", "a cost", "a completion",
                    "a stop", List.of(PROBE), 250L, CognitiveTask.STATUS_OPEN, now, null));
            String actionId = "act-probe-" + episodeId;
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, OTHER_WORKSPACE,
                    ENVIRONMENT, experiment.id(), assignment.key(), stateRevision, actionId,
                    PROBE, now));
            return action(actionId, taskId, ENVIRONMENT, experiment.id(), assignment.key(),
                    stateRevision);
        }
    }

    /**
     * An issuer that records the grant but binds NOTHING.
     *
     * <p>The task exists and permits the probe; what does not exist is the binding that says
     * which experiment, which assignment and which state revision the permission was granted
     * for. A permission that binds nothing is a permission to do anything its kind allows.</p>
     */
    private static final class UnboundIssuer implements ActiveDiscovery.Issuer {
        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            record(store, taskId, now, List.of(PROBE));
            return action("act-probe-" + episodeId, taskId, ENVIRONMENT, experiment.id(),
                    assignment.key(), stateRevision);
        }
    }

    /**
     * An issuer whose CANDIDATE describes itself differently from the authority issued for it.
     *
     * <p>The issued binding is the truth. A candidate that says another experiment than the
     * one it was issued for is refused — not because the gate believes the candidate, but
     * because the gate compares the two and they disagree.</p>
     */
    private static final class SelfDescribingIssuer implements ActiveDiscovery.Issuer {
        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            record(store, taskId, now, List.of(PROBE));
            String actionId = "act-probe-" + episodeId;
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    ENVIRONMENT, experiment.id(), assignment.key(), stateRevision, actionId,
                    PROBE, now));
            // The candidate names ANOTHER experiment than the authority it was issued for.
            return action(actionId, taskId, ENVIRONMENT, "exp-somebody-else", assignment.key(),
                    stateRevision);
        }
    }

    /**
     * An issuer whose CANDIDATE is a different action from the one issued for.
     *
     * <p>The authority was issued for one action; the probe would be another. An authority
     * does not travel from one action to another.</p>
     */
    private static final class WrongActionIssuer implements ActiveDiscovery.Issuer {
        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            record(store, taskId, now, List.of(PROBE));
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    ENVIRONMENT, experiment.id(), assignment.key(), stateRevision,
                    "act-issued-" + episodeId, PROBE, now));
            return action("act-candidate-" + episodeId, taskId, ENVIRONMENT, experiment.id(),
                    assignment.key(), stateRevision);
        }
    }

    /**
     * The production world, with a counter of how often it was asked.
     *
     * <p>The counter lives here and not in {@link LampEnvironment}, because that class's public
     * surface is a guard of its own: a test that widens it to make its own life easier
     * weakens a guard that exists for a reason. The counter is still an independent witness:
     * the kernel can only reach the world through {@link MicroWorldEnvironment}, so a probe
     * that did not happen cannot move this number.</p>
     */
    private static final class CountingWorld implements MicroWorldEnvironment {

        private final LampEnvironment delegate = new LampEnvironment();
        private int probes;
        private boolean contradictNext;

        @Override
        public Observation probe(WorldInput input) {
            probes++;
            Observation observation = delegate.probe(input);
            if (contradictNext) {
                contradictNext = false;
                return new Observation(observation.id(), observation.input(),
                        !observation.lamp(), false, observation.observedAt());
            }
            return observation;
        }

        /** The world's own fault injector, forwarded so that the conflict control can use it. */
        Observation adversarialProbe(WorldInput input) {
            return delegate.adversarialProbe(input);
        }

        /**
         * The world is told to contradict itself ONCE.
         *
         * <p>This is the world's own fault injector and not a second rule: the next answer is
         * the opposite of what the rule says, and the answer after that is the rule again.</p>
         */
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

    /**
     * A world that does not answer.
     *
     * <p>This is the fault-injection instrument of the failure-ordering control. It is a test
     * double and not a second world: it answers nothing, so that the kernel's own handling of
     * a probe that produced no answer can be read from the durable record.</p>
     */
    private static final class FailingEnvironment implements MicroWorldEnvironment {

        private final LampEnvironment delegate = new LampEnvironment();

        @Override
        public Observation probe(WorldInput input) {
            throw new IllegalStateException("the world is silent");
        }

        @Override
        public Set<String> variables() {
            return delegate.variables();
        }

        @Override
        public String outcomeVariable() {
            return delegate.outcomeVariable();
        }
    }
}
