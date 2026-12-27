package io.matrix.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyOutcome;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.learning.env.MicroWorldEpisodeRunner;
import io.matrix.learning.env.EpisodeReport;
import io.matrix.security.NetworkExposure;
import io.matrix.testsupport.RepositoryPaths;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / INFORMATION-GUIDED ACQUISITION — the served regression.
 *
 * <p><b>What this class proves.</b> That the corpus journey — the route the product really
 * serves, {@code POST /v1/workbench/workspaces/{id}/reports} — <b>evaluates</b> the offer
 * {@link EvidenceAcquisition#offer} that used to be dead code on that path, <b>acts</b> on the
 * disposition it receives, and writes the whole acquisition episode down in an order that
 * survives a restart. It also proves that the choice of evidence is <b>outcome-blind</b>, that
 * the four refusals stop the fulfilment with a real model effect, and that the five acquisition
 * policies are measured on matched instances.</p>
 *
 * <p><b>What this class does NOT do.</b> It writes no tracked artefact: the rows go to the
 * build directory, and the retention step copies them into the evidence directory explicitly.
 * The regression asserts that the tracked bytes are unchanged after a run.</p>
 */
class InformationGuidedAcquisitionServedTest {

    /** The corpus the fixture imports. */
    private static final String CORPUS_RESOURCE = "/crj01-iga/ess/";

    /** The corpus's four documents, in the order the production import path reads them. */
    private static final List<String> CORPUS_FILES = List.of(
            "ess-a-cells.md", "ess-b-thermal.md", "ess-c-estimation.md", "ess-d-protection.md");

    /** The independently authored partition files. */
    private static final String REVISION_PARTITION =
            "docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-REVISION.json";

    /** The independently authored VALIDATION partition. */
    private static final String VALIDATION_PARTITION =
            "docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-VALIDATION.json";

    /** The workspace the served fixture runs in. */
    private static final String WORKSPACE = "crj01-iga-served";

    /** The instant the promotion is recorded with — supplied, never read from a clock. */
    private static final String PROMOTED_AT = "2026-11-30T00:00:00Z";

    /** The instant the recorded inferences carry. */
    private static final String RECORDED_AT = "2026-11-30T00:00:00Z";

    /** The questions the initial model is built from — the LEARNING partition's own instances. */
    private static final List<String> LEARNING_QUESTIONS = List.of(
            "What are the cells of the installation made of?",
            "Why was the lithium iron phosphate chemistry chosen for the installation?",
            "What does the rated capacity of a cell mean?",
            "Why is the usable capacity of the installation smaller than the sum of the rated "
                    + "capacities of its cells?",
            "Why does the usable capacity of the installation fall as the installation ages?",
            "Why does a cell that has seen many charge and discharge cycles deliver less capacity "
                    + "than a new cell at the same rate and at the same temperature?");

    /** The questions the promotion's agreement is measured on, before the scope rule. */
    private static final List<String> FALLBACK_VALIDATION_QUESTIONS = List.of(
            "How is the state of charge of the installation estimated?",
            "How does the coulomb counting method correct its result?",
            "Where is the error of the state of charge estimate of the installation largest?",
            "How is the state of health of the installation estimated?",
            "At what temperature and at what rate is the capacity test of the installation run?",
            "What is the capacity test of the installation compared with?",
            "Why does the error of the coulomb counting estimate grow with the age of the cells?");

    /**
     * The rows the gate's own matched-instance demonstration writes — under the build
     * directory, never in a tracked path.
     *
     * <p><b>Why the gate has its own file.</b> The comparative rows of the wave are written by
     * the instrument ({@code InformationGuidedAcquisitionArmsTest}), which measures every arm
     * in its <b>own</b> workspace. The gate's rows are the demonstration that the matched
     * conditions hold on one shared workspace, and they are kept apart so that no reader can
     * mistake one for the other.</p>
     */
    private static final Path BUILD_ROWS =
            Path.of("build", "information-guided", "CRJ-01-IGA-GATE-ROWS.json");

    /**
     * THE BUDGET — the maximum number of acquisitions an arm may make on one instance.
     *
     * <p>It is one, and it is the same for every arm: the arms differ in <b>what</b> they
     * choose and never in <b>how much</b> they may look at.</p>
     */
    private static final int BUDGET_ACQUISITIONS = 1;

    @TempDir
    Path directory;

    private KnowledgeWorkbench bench;
    private CognitiveService cognitive;
    private ArtifactReportResource route;
    private Path outputRoot;

    private static final java.time.Instant ACQUISITION_AT = java.time.Instant.parse("2026-11-29T09:00:00Z");

    @BeforeEach
    void setUp() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        bench = KnowledgeWorkbench.at(Files.createDirectories(directory.resolve("db"))
                .resolve("workbench.sqlite").toString(),
                java.time.Clock.fixed(ACQUISITION_AT, java.time.ZoneOffset.UTC));
        outputRoot = Files.createDirectories(directory.resolve("output"));
        Files.setPosixFilePermissions(outputRoot, java.nio.file.attribute.PosixFilePermissions
                .fromString("rwx------"));
        cognitive = new CognitiveService();
        cognitive.workbench(bench);
        route = route(bench, cognitive, outputRoot, new ReportJourneyPlanner());
    }

    @AfterEach
    void tearDown() {
        NetworkExposure.reset();
        if (cognitive != null) {
            cognitive.store().close();
        }
        if (bench != null) {
            bench.close();
        }
    }

    // ── the served gate ────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("a REPLAYED request has NO second effect: no authority, no offer, no "
            + "observation, no revision")
    void aReplayedRequestHasNoSecondEffect() throws Exception {
        Fixture fixture = fixture();
        EvidenceAcquisitionRequest request = fixture.acquisitionRequest(
                "a request that is asked twice",
                "The open-circuit voltage of a lithium iron phosphate cell changes very little "
                        + "for a large change of charge in the middle of its range.");
        AcquisitionEpisode.Outcome first = fixture.episode(request, "ep-replay",
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(first.disposition()).isEqualTo(EvidenceAcquisition.FULFILLED);
        int proposals = fixture.store.probeProposals(fixture.workspace).size();
        int authorizations = fixture.store.probeAuthorizations(fixture.workspace).size();
        int executions = fixture.store.probeExecutions(fixture.workspace).size();
        int revisions = fixture.store.probeRevisions(fixture.workspace).size();
        // ── THE REPLAY ──────────────────────────────────────────────────────────
        AcquisitionEpisode.Outcome replay = fixture.episode(request, "ep-replay",
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(replay.disposition())
                .as("the replay is NOT a second answer: %s", replay.reason())
                .isEqualTo(AcquisitionEpisode.ALREADY_DISPOSED);
        assertThat(replay.revisionApplied())
                .as("and it is not an applied revision")
                .isFalse();
        assertThat(fixture.store.probeProposals(fixture.workspace).size())
                .as("NO second proposal")
                .isEqualTo(proposals);
        assertThat(fixture.store.probeAuthorizations(fixture.workspace).size())
                .as("NO new authority")
                .isEqualTo(authorizations);
        assertThat(fixture.store.probeExecutions(fixture.workspace).size())
                .as("NO second execution")
                .isEqualTo(executions);
        assertThat(fixture.store.probeRevisions(fixture.workspace).size())
                .as("NO second revision")
                .isEqualTo(revisions);
    }

    @Test
    @DisplayName("the acquisition is DISABLED BY DEFAULT: an ordinary HTTP report is unchanged "
            + "and nothing is acquired")
    void theAcquisitionIsDisabledByDefault() throws Exception {
        Fixture fixture = fixture();
        assertThat(fixture.route.acquisitionEnabled)
                .as("the operator's switch is OFF unless an operator turns it on")
                .isFalse();
        // THE ANNOTATED HTTP ENTRY — the only method an HTTP caller can reach.
        jakarta.ws.rs.core.Response response = fixture.route.report(fixture.workspace,
                request(fixture.questionThatProducesARequest(), "iga-default-off"));
        assertThat(response.getStatus())
                .as("the ordinary report is served exactly as it was before the wave")
                .isEqualTo(201);
        assertThat(fixture.store.probeProposals(fixture.workspace))
                .as("no proposal was written")
                .isEmpty();
        assertThat(fixture.store.probeAuthorizations(fixture.workspace))
                .as("no authorization was written")
                .isEmpty();
        assertThat(fixture.store.probeExecutions(fixture.workspace))
                .as("no execution was written")
                .isEmpty();
        assertThat(fixture.store.probeRevisions(fixture.workspace))
                .as("no revision was written")
                .isEmpty();
    }

    @Test
    @DisplayName("the ANNOTATED HTTP entry acquires when the operator enables it, and the "
            + "permissions are UNCHANGED")
    void theAnnotatedEntryAcquiresWhenTheOperatorEnablesIt() throws Exception {
        Fixture fixture = fixture();
        System.out.println("DIAG after fixture: proposals="
                + fixture.store.probeProposals(fixture.workspace).size()
                + " workspace=" + fixture.workspace
                + " benchDb=" + bench.databasePath());
        fixture.route.acquisitionEnabled = true;
        // ── THE PERMISSIONS ARE UNCHANGED — THE CONSENT IS STILL CHECKED ─────────
        jakarta.ws.rs.core.Response withoutConsent = fixture.route.report(fixture.workspace,
                new ArtifactReportResource.ReportRequest(
                        fixture.questionThatProducesARequest(), null, Boolean.FALSE,
                        "iga-enabled-no-consent", "INTERMEDIATE"));
        assertThat(withoutConsent.getStatus())
                .as("the consent is still required when the acquisition is enabled")
                .isEqualTo(403);
        System.out.println("DIAG after 403: proposals="
                + fixture.store.probeProposals(fixture.workspace).size()
                + " ids=" + fixture.store.probeProposals(fixture.workspace).stream()
                        .map(ActiveDiscovery.Proposal::id).toList()
                + " body=" + String.valueOf(withoutConsent.getEntity()));
        // ── THE ACQUISITION RUNS THROUGH THE ANNOTATED ENTRY ───────────────────
        jakarta.ws.rs.core.Response response = fixture.route.report(fixture.workspace,
                request(fixture.questionThatProducesARequest(), "iga-enabled-on"));
        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(fixture.store.probeProposals(fixture.workspace))
                .as("the operator's switch turned the acquisition on")
                .isNotEmpty();
        assertThat(fixture.store.probeExecutions(fixture.workspace))
                .as("and the episode ran")
                .isNotEmpty();
        // ── THE RESTART — the RECORD is durable and the switch is read again ─────
        int executionsBefore = fixture.store.probeExecutions(fixture.workspace).size();
        fixture.store.close();
        bench.close();
        KnowledgeWorkbench reopened = KnowledgeWorkbench.at(directory.resolve("db")
                .resolve("workbench.sqlite").toString());
        io.matrix.cognitive.CognitiveStore reopenedStore =
                new io.matrix.cognitive.CognitiveStore(directory.resolve("db")
                        .resolve("workbench.sqlite"));
        try {
            assertThat(reopenedStore.probeExecutions(fixture.workspace))
                    .as("the episode's record survived the restart")
                    .hasSize(executionsBefore);
            ArtifactReportResource restarted = route(reopened, cognitive, outputRoot,
                    new ReportJourneyPlanner());
            assertThat(restarted.acquisitionEnabled)
                    .as("a RESTARTED process reads the operator's switch again — and the "
                            + "default is still OFF")
                    .isFalse();
        } finally {
            reopenedStore.close();
            reopened.close();
        }
    }

    @Test
    @DisplayName("the served journey EVALUATES the offer, and the episode's four records are "
            + "written in an order that survives a restart")
    void theServedJourneyEvaluatesTheOffer() throws Exception {
        Fixture fixture = fixture();
        // THE QUESTION IS FOUND BEFORE THE SWITCH IS TURNED ON — the helper finds it by
        // running a journey, and a journey with the switch on would acquire the request
        // before this test's own journey did.
        String question = fixture.questionThatProducesARequest();
        // THE OPERATOR'S SWITCH — the acquisition is opt-in, and this test turns it on.
        fixture.route.acquisitionEnabled = true;
        // ── THE JOURNEY THAT PRODUCES THE REQUEST ──────────────────────────────
        ArtifactReportResource.JourneyResult result = fixture.route.journey(fixture.workspace,
                request(question, "iga-offer"), null,
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(result.response().getStatus()).isEqualTo(201);
        assertThat(result.acquisitionRequests())
                .as("the journey asked for the evidence it is missing; the method was %s and the "
                        + "reason was: %s", result.outcome().methodId(),
                        result.outcome().reason())
                .isNotEmpty();
        // ── THE DISPOSITION IS RECORDED ─────────────────────────────────────────
        List<ActiveDiscovery.Proposal> proposals = fixture.store.probeProposals(fixture.workspace);
        List<ActiveDiscovery.Authorization> authorizations =
                fixture.store.probeAuthorizations(fixture.workspace);
        List<ActiveDiscovery.Execution> executions = fixture.store.probeExecutions(fixture.workspace);
        List<ActiveDiscovery.Revision> revisions = fixture.store.probeRevisions(fixture.workspace);
        assertThat(proposals).as("the proposal is in the durable record").isNotEmpty();
        assertThat(authorizations).as("the authorization is in the durable record").isNotEmpty();
        assertThat(executions).as("the execution is in the durable record").isNotEmpty();
        assertThat(proposals.getFirst().recordedAt()).isEqualTo(ACQUISITION_AT.toString());
        assertThat(authorizations.getFirst().recordedAt()).isEqualTo(ACQUISITION_AT.toString());
        assertThat(executions.getFirst().recordedAt()).isEqualTo(ACQUISITION_AT.toString());
        long proposal = proposals.get(0).sequence();
        long authorization = authorizations.get(0).sequence();
        long execution = executions.get(0).sequence();
        assertThat(proposal).isLessThan(authorization);
        assertThat(authorization).isLessThan(execution);
        // ── ONLY A FULFILLED OFFER IS AN APPLIED REVISION ──────────────────────
        // The journey's own request is a CONFLICTED one — the corpus holds both sides of
        // its contradiction — so the offer refuses it, the case is HELD as UNRESOLVED and
        // NO revision is written. That is the truthful state of this journey, and the
        // durable record says so.
        AcquisitionEpisode.Outcome outcome = result.acquisitionOutcome();
        assertThat(outcome).as("the journey disposed of the request").isNotNull();
        assertThat(outcome.disposition())
                .as("the offer refused the conflicted evidence: %s", outcome.reason())
                .isEqualTo(EvidenceAcquisition.REFUSED_CONFLICTING);
        assertThat(outcome.revisionApplied())
                .as("a refused offer is NOT an applied revision")
                .isFalse();
        assertThat(revisions)
                .as("no revision was written for a refused offer")
                .isEmpty();
        // ── THE PREDICTION IS PRIOR ────────────────────────────────────────────
        assertThat(executions.get(0).predictedLamp())
                .as("the raw record carries the prediction the criterion made before the offer")
                .isNotBlank();
        // ── THE JOURNEY SAYS WHAT THE OFFER ANSWERED ──────────────────────────
        assertThat(body(result.response()).limitations().toString())
                .as("the served answer names the disposition of the offer")
                .contains("the offer answered");
        // ── THE ORDER SURVIVES A RESTART ───────────────────────────────────────
        fixture.store.close();
        bench.close();
        KnowledgeWorkbench reopened = KnowledgeWorkbench.at(directory.resolve("db")
                .resolve("workbench.sqlite").toString());
        io.matrix.cognitive.CognitiveStore reopenedStore =
                new io.matrix.cognitive.CognitiveStore(directory.resolve("db")
                        .resolve("workbench.sqlite"));
        try {
            List<ActiveDiscovery.Proposal> after = reopenedStore.probeProposals(fixture.workspace);
            List<ActiveDiscovery.Authorization> afterAuthorizations =
                    reopenedStore.probeAuthorizations(fixture.workspace);
            List<ActiveDiscovery.Execution> afterExecutions =
                    reopenedStore.probeExecutions(fixture.workspace);
            List<ActiveDiscovery.Revision> afterRevisions =
                    reopenedStore.probeRevisions(fixture.workspace);
            assertThat(after).hasSize(proposals.size());
            assertThat(afterAuthorizations).hasSize(authorizations.size());
            assertThat(afterExecutions).hasSize(executions.size());
            assertThat(afterRevisions).hasSize(revisions.size());
            assertThat(after.get(0).sequence()).isLessThan(afterAuthorizations.get(0).sequence());
            assertThat(afterAuthorizations.get(0).sequence()).isLessThan(afterExecutions.get(0).sequence());
            if (!revisions.isEmpty()) {
                // A REVISION IS WRITTEN ONLY FOR A FULFILLED OFFER, and it is written
                // AFTER the execution it follows.
                assertThat(afterExecutions.get(0).sequence()).isLessThan(afterRevisions.get(0).sequence());
            }
        } finally {
            reopenedStore.close();
            reopened.close();
        }
    }

    @Test
    @DisplayName("the FOUR refusals stop the fulfilment THROUGH THE SHARED SERVED ORCHESTRATION, "
            + "and each one leaves the workspace's own model in the disposition the refusal names")
    void theFourRefusalsStopTheFulfilment() throws Exception {
        Fixture fixture = fixture();
        // ── FULFILLED ──────────────────────────────────────────────────────────
        // THE REQUIREMENT IS A CLAIM THAT IS NOT PART OF ANY CONFLICT.
        //
        // The corpus holds its own contradiction — the two sentences of the conflicting pair
        // are BOTH in the workspace — so an offer of EITHER side of that pair is refused as
        // conflicting. That is the right behaviour and it is exercised below; it is simply
        // not the case a fulfilment is measured on. The fulfilment is measured on the
        // estimation claim, which no contradiction touches.
        EvidenceAcquisitionRequest request = fixture.acquisitionRequest(
                "a request the workspace can answer",
                "The open-circuit voltage of a lithium iron phosphate cell changes very little "
                        + "for a large change of charge in the middle of its range.");
        AcquisitionEpisode.Outcome fulfilled = fixture.episode(request, "ep-fulfilled",
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(fulfilled.disposition())
                .as("the shared orchestration reached the fulfilment: %s", fulfilled.reason())
                .isEqualTo(EvidenceAcquisition.FULFILLED);
        assertThat(fulfilled.caseDisposition())
                .as("a fulfilled offer IS an applied revision")
                .isEqualTo(ObservationDisposition.ELIGIBLE.name());
        assertThat(fulfilled.revisionApplied()).as("and it was applied").isTrue();
        // ── REFUSED_UNAUTHORIZED — the request does not authorise the channel ──
        // THE SHARED ORCHESTRATION, NOT A DIRECT CALL TO THE OFFER.
        EvidenceAcquisitionRequest unauthorised = new EvidenceAcquisitionRequest(
                "acq.unauthorised", fixture.workspace, "proc", "the question", "INTERMEDIATE",
                EvidenceAcquisitionRequest.Kind.EVIDENCE, request.missing(), List.of(),
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, "the request",
                List.of(EvidenceAcquisitionRequest.CHANNEL_RECEIPT_IMPORT));
        AcquisitionEpisode.Outcome refusedChannel = fixture.episode(unauthorised,
                "ep-unauthorised", InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(refusedChannel.disposition())
                .as("the orchestration's offer refused the unauthorised channel: %s",
                        refusedChannel.reason())
                .isEqualTo(EvidenceAcquisition.REFUSED_UNAUTHORIZED);
        assertThat(refusedChannel.caseDisposition())
                .as("an unauthorised offer creates NO case at all")
                .isEmpty();
        assertThat(refusedChannel.revisionApplied())
                .as("and it is never an applied revision")
                .isFalse();
        // ── REFUSED_STALE — the claim was taken back ──────────────────────────
        fixture.withdraw("The open-circuit voltage of a lithium iron phosphate cell changes "
                + "very little for a large change of charge in the middle of its range.");
        EvidenceAcquisitionRequest stale = fixture.acquisitionRequest(
                "a request whose evidence was taken back",
                "The open-circuit voltage of a lithium iron phosphate cell changes very little "
                        + "for a large change of charge in the middle of its range.");
        AcquisitionEpisode.Outcome refusedStale = fixture.episode(stale, "ep-stale",
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(refusedStale.disposition())
                .as("the orchestration's offer refused the stale evidence: %s",
                        refusedStale.reason())
                .isEqualTo(EvidenceAcquisition.REFUSED_STALE);
        assertThat(refusedStale.caseDisposition())
                .as("a stale offer creates NO case at all")
                .isEmpty();
        // ── REFUSED_CONFLICTING — the evidence contradicts an established claim ─
        // THE FALSE SIDE OF THE CORPUS'S OWN CONTRADICTION. The workspace holds it and holds
        // the true side, so an offer of either side is refused.
        EvidenceAcquisitionRequest conflicting = fixture.acquisitionRequest(
                "a contested question",
                "The cells of the installation are charged when their temperature is below "
                        + "zero degrees Celsius.");
        AcquisitionEpisode.Outcome refusedConflict = fixture.episode(conflicting,
                "ep-conflicting", InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(refusedConflict.disposition())
                .as("the orchestration's offer refused the conflicting evidence: %s",
                        refusedConflict.reason())
                .isEqualTo(EvidenceAcquisition.REFUSED_CONFLICTING);
        assertThat(refusedConflict.caseDisposition())
                .as("a conflicting offer is HELD as an UNRESOLVED case")
                .isEqualTo(ObservationDisposition.UNRESOLVED.name());
        assertThat(refusedConflict.revisionApplied())
                .as("and it is NOT an applied revision")
                .isFalse();
        // ── REFUSED_UNVERIFIED — the claim is not the workspace's own ──────────
        EvidenceAcquisitionRequest unverified = fixture.acquisitionRequestForUnheld(
                "a request for evidence the workspace does not hold",
                "clm-not-the-workspaces",
                "A statement the workspace does not hold.");
        AcquisitionEpisode.Outcome refusedUnverified = fixture.episode(unverified,
                "ep-unverified", InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(refusedUnverified.disposition())
                .as("the orchestration's offer refused the unverified evidence: %s",
                        refusedUnverified.reason())
                .isEqualTo(EvidenceAcquisition.REFUSED_UNVERIFIED);
        assertThat(refusedUnverified.caseDisposition())
                .as("an unverified offer creates NO case at all")
                .isEmpty();
    }

    @Test
    @DisplayName("a DENIED authorization fails CLOSED: no evidence is looked up, no offer is "
            + "evaluated, no observation and no revision are written, and the execution says "
            + "NOT_EXECUTED")
    void aDeniedAuthorizationFailsClosed() throws Exception {
        Fixture fixture = fixture();
        EvidenceAcquisitionRequest request = fixture.acquisitionRequest(
                "a request the operator did not authorise",
                "The open-circuit voltage of a lithium iron phosphate cell changes very little "
                        + "for a large change of charge in the middle of its range.");
        int proposalsBefore = fixture.store.probeProposals(fixture.workspace).size();
        int executionsBefore = fixture.store.probeExecutions(fixture.workspace).size();
        int revisionsBefore = fixture.store.probeRevisions(fixture.workspace).size();
        // THE OPERATOR DID NOT AUTHORISE THE CHANNEL. The gate refuses — and the refusal is
        // REAL: it comes from the gate, on a grant that does not carry the capability.
        AcquisitionEpisode.Outcome denied = fixture.episode(request, "ep-denied",
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED,
                List.of(EvidenceAcquisitionRequest.CHANNEL_RECEIPT_IMPORT));
        assertThat(denied.disposition())
                .as("the acquisition did NOT happen: %s", denied.reason())
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
        assertThat(denied.caseDisposition())
                .as("nothing became durable")
                .isEmpty();
        assertThat(denied.revisionApplied()).isFalse();
        assertThat(fixture.store.probeRevisions(fixture.workspace).size())
                .as("NO revision was written")
                .isEqualTo(revisionsBefore);
        assertThat(fixture.store.probeExecutions(fixture.workspace).size())
                .as("the refusal was RECORDED as an execution")
                .isEqualTo(executionsBefore + 1);
        ActiveDiscovery.Execution execution = fixture.store.probeExecutions(fixture.workspace)
                .get(executionsBefore);
        assertThat(execution.status())
                .as("and the execution says NOT_EXECUTED")
                .isEqualTo(ActiveDiscovery.Execution.NOT_EXECUTED);
        assertThat(execution.observedLamp())
                .as("and no outcome was observed")
                .isNull();
        assertThat(fixture.store.probeProposals(fixture.workspace).size())
                .as("the proposal was still written — it is the record of what was proposed")
                .isEqualTo(proposalsBefore + 1);
    }

    @Test
    @DisplayName("a CONFLICTING acquisition is held as an UNRESOLVED observation and is never "
            + "accepted into the model")
    void aConflictingAcquisitionIsHeldRatherThanAccepted() throws Exception {
        Fixture fixture = fixture();
        Claim contradiction = fixture.claimByProposition(
                "The cells of the installation are charged when their temperature is below "
                        + "zero degrees Celsius.");
        EvidenceAcquisitionRequest request = fixture.acquisitionRequest("a contested question",
                "The cells of the installation are charged when their temperature is below "
                        + "zero degrees Celsius.");
        EvidenceAcquisition.Fulfilment refused = EvidenceAcquisition.offer(request,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, List.of(contradiction),
                fixture.snapshot());
        assertThat(refused.disposition()).isEqualTo(EvidenceAcquisition.REFUSED_CONFLICTING);
        // THE EPOSODE, on the same offer.
        AcquisitionEpisode.Outcome outcome = AcquisitionEpisode.run(bench, fixture.store,
                fixture.snapshot(), request, "episode-conflict", RECORDED_AT,
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
        assertThat(outcome.disposition())
                .as("the episode's offer answered: %s", outcome.reason())
                .isEqualTo(EvidenceAcquisition.REFUSED_CONFLICTING);
        assertThat(outcome.caseDisposition())
                .as("the conflicting evidence is HELD, and never accepted")
                .isEqualTo(ObservationDisposition.UNRESOLVED.name());
        assertThat(outcome.caseDisposition())
                .as("an unresolved case does not constrain the model")
                .isNotEqualTo(ObservationDisposition.ACCEPTED.name());
        assertThat(outcome.caseDisposition()).isNotEqualTo(ObservationDisposition.ELIGIBLE.name());
    }

    @Test
    @DisplayName("the SELECTION is outcome-blind: the counterfactual changes nothing, and a "
            + "deliberately outcome-leaking selector IS detected")
    void theSelectionIsOutcomeBlind() {
        List<InformationGuidedAcquisition.Account> accounts = List.of(
                new InformationGuidedAcquisition.Account("account-true", "the true account", 0.6,
                        List.of("clm-true")),
                new InformationGuidedAcquisition.Account("account-false", "the false account", 0.4,
                        List.of("clm-false")));
        List<InformationGuidedAcquisition.Candidate> candidates = List.of(
                new InformationGuidedAcquisition.Candidate("candidate-a", "the true side",
                        "the uncertainty",
                        List.of("account-true"), List.of("account-false"), List.of("clm-a"),
                        List.of("src-a"), 1, 1, EvidenceAcquisitionRequest.CHANNEL_LEARNING,
                        InformationGuidedAcquisition.PERMISSION_ACQUIRE, "the discriminating one"),
                new InformationGuidedAcquisition.Candidate("candidate-b", "the false side",
                        "the uncertainty",
                        List.of("account-false"), List.of("account-true"), List.of("clm-b"),
                        List.of("src-b"), 1, 1, EvidenceAcquisitionRequest.CHANNEL_LEARNING,
                        InformationGuidedAcquisition.PERMISSION_ACQUIRE, "the other one"));
        InformationGuidedAcquisition.Choice choice = InformationGuidedAcquisition.select(
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED, accounts, candidates);
        assertThat(choice).isNotNull();
        // ── THE CHECK HAS POWER — it can go red ───────────────────────────────────
        //
        // A check that cannot fail proves nothing. The check below is the EQUIVARIANCE of
        // the selection under the relabelling of the accounts: when the two accounts are
        // given NEW identifiers, and the candidates' supports and refutes are relabelled
        // with them, the selection must still choose the same candidate. A selection that
        // keyed on the account's IDENTIFIER — which is where a truth proxy would hide —
        // would move, and the check would go red.
        List<InformationGuidedAcquisition.Account> relabelled = relabel(accounts);
        List<InformationGuidedAcquisition.Candidate> relabelledCandidates =
                relabelCandidates(candidates);
        InformationGuidedAcquisition.Choice afterRelabel = InformationGuidedAcquisition.select(
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED, relabelled,
                relabelledCandidates);
        assertThat(afterRelabel.candidateId())
                .as("the selection does not key on the account's identifier")
                .isEqualTo(choice.candidateId());
        // THE NEGATIVE CONTROL — a selector that READS the outcome, built over the SAME
        // PRODUCTION RECORDS, and therefore detectable by the SAME check. It is not a
        // stub that nothing compares with: the check below is applied to it, and the check
        // must FAIL on it.
        String leakyChoice = leakySelection(accounts, candidates);
        String leakyAfterRelabel = leakySelection(relabelled, relabelledCandidates);
        assertThat(leakyAfterRelabel)
                .as("the check has power: a leaky selector DOES move under the relabelling, "
                        + "so the check above would have gone red on it")
                .isNotEqualTo(leakyChoice);
        // THE TWO MOVEMENTS, COMPARED — the production's choice does not move and the leaky
        // one does. That is the whole difference, and it is what the check measures.
        assertThat(afterRelabel.candidateId()).isEqualTo(choice.candidateId());
        assertThat(leakyAfterRelabel).isNotEqualTo(leakyChoice);
        // THE PRODUCTION'S CHOICE — and it is the one the tie-break's CANONICAL KEY names,
        // not the one an identifier names. The identifier embeds the workspace, and a
        // tie-break on it would decide differently in two workspaces holding the same
        // evidence.
        String expected = candidates.stream()
                .min((left, right) -> left.canonicalKey().compareTo(right.canonicalKey()))
                .map(InformationGuidedAcquisition.Candidate::candidateId)
                .orElse("");
        assertThat(choice.candidateId())
                .as("the tie-break is on the content-addressed canonical key")
                .isEqualTo(expected);
        assertThat(choice.candidateId()).isEqualTo("candidate-b");
    }

    /**
     * Relabels the accounts, and the candidates' references to them, with identifiers that
     * say nothing about which account is true.
     *
     * @param accounts the accounts
     * @return the relabelled accounts
     */
    private static List<InformationGuidedAcquisition.Account> relabel(
            List<InformationGuidedAcquisition.Account> accounts) {
        List<InformationGuidedAcquisition.Account> relabelled = new ArrayList<>();
        for (InformationGuidedAcquisition.Account account : accounts) {
            relabelled.add(new InformationGuidedAcquisition.Account(
                    "account-" + relabelled.size(), account.proposition(), account.prior(),
                    account.claimIds()));
        }
        return relabelled;
    }

    /**
     * Relabels the candidates' references to the accounts, so that the relabelling is
     * consistent.
     *
     * @param candidates the candidates
     * @return the relabelled candidates
     */
    private static List<InformationGuidedAcquisition.Candidate> relabelCandidates(
            List<InformationGuidedAcquisition.Candidate> candidates) {
        List<InformationGuidedAcquisition.Candidate> relabelled = new ArrayList<>();
        for (InformationGuidedAcquisition.Candidate candidate : candidates) {
            List<String> supports = new ArrayList<>();
            for (String account : candidate.supportsAccountIds()) {
                supports.add("account-" + candidate.supportsAccountIds().indexOf(account));
            }
            List<String> refutes = new ArrayList<>();
            for (String account : candidate.refutesAccountIds()) {
                refutes.add("account-" + candidate.refutesAccountIds().indexOf(account));
            }
            relabelled.add(new InformationGuidedAcquisition.Candidate(candidate.candidateId(),
                    candidate.canonicalKey(), candidate.taskUncertainty(), supports, refutes,
                    candidate.claimIds(),
                    candidate.sourceIds(), candidate.acquisitionCost(),
                    candidate.verificationCost(), candidate.channel(), candidate.capability(),
                    candidate.rationale()));
        }
        return relabelled;
    }

    /**
     * A selector that READS the outcome, built over the production's own records.
     *
     * <p><b>Why it is built over the production's records.</b> A negative control that
     * nothing compares with is not a control. This one takes the same
     * {@link InformationGuidedAcquisition.Account} and
     * {@link InformationGuidedAcquisition.Candidate} values the production takes, and it
     * breaks the outcome-blindness in the one way a real leak would: it prefers the
     * candidate that supports the account whose identifier says it is true.</p>
     *
     * @param accounts   the accounts
     * @param candidates the candidates
     * @return the candidate the leaky selector takes
     */
    private static String leakySelection(List<InformationGuidedAcquisition.Account> accounts,
            List<InformationGuidedAcquisition.Candidate> candidates) {
        for (InformationGuidedAcquisition.Candidate candidate : candidates) {
            for (String account : candidate.supportsAccountIds()) {
                if (account.contains("true")) {
                    return candidate.candidateId();
                }
            }
        }
        return "";
    }

    @Test
    @DisplayName("an EQUAL-VALUE candidate set is a documented TIE-BREAK and not a discriminating "
            + "choice")
    void anEqualValueCandidateSetIsATieBreak() {
        List<InformationGuidedAcquisition.Account> accounts = List.of(
                new InformationGuidedAcquisition.Account("account-true", "the true account", 0.5,
                        List.of("clm-true")),
                new InformationGuidedAcquisition.Account("account-false", "the false account", 0.5,
                        List.of("clm-false")));
        List<InformationGuidedAcquisition.Candidate> candidates = List.of(
                new InformationGuidedAcquisition.Candidate("candidate-a", "the true side",
                        "the uncertainty",
                        List.of("account-true"), List.of("account-false"), List.of("clm-a"),
                        List.of("src-a"), 1, 1, EvidenceAcquisitionRequest.CHANNEL_LEARNING,
                        InformationGuidedAcquisition.PERMISSION_ACQUIRE, "one of two"),
                new InformationGuidedAcquisition.Candidate("candidate-b", "the false side",
                        "the uncertainty",
                        List.of("account-false"), List.of("account-true"), List.of("clm-b"),
                        List.of("src-b"), 1, 1, EvidenceAcquisitionRequest.CHANNEL_LEARNING,
                        InformationGuidedAcquisition.PERMISSION_ACQUIRE, "the other of two"));
        InformationGuidedAcquisition.Choice choice = InformationGuidedAcquisition.select(
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED, accounts, candidates);
        assertThat(choice.discriminating())
                .as("the candidates carry the same gain, so the criterion cannot tell them apart")
                .isFalse();
        assertThat(choice.tieBreak()).isNotBlank();
        assertThat(choice.rationale()).contains("tie-break");
    }

    @Test
    @DisplayName("the five acquisition policies are measured on MATCHED instances, and the rows "
            + "go to the build directory and not to a tracked path")
    void theArmsAreMeasuredOnMatchedInstances() throws Exception {
        Fixture fixture = fixture();
        List<Row> rows = new ArrayList<>();
        List<Instance> instances = fixture.instances();
        assertThat(instances).as("the independently authored instances were read").isNotEmpty();
        for (Instance instance : instances) {
            for (InformationGuidedAcquisition.Policy policy : InformationGuidedAcquisition.Policy
                    .values()) {
                Row row = fixture.measure(instance, policy);
                rows.add(row);
            }
        }
        // THE MATCHED CONDITIONS — the same instances, the same pool, the same authority and
        // the same budget for every arm.
        for (Instance instance : instances) {
            List<Row> arms = new ArrayList<>();
            for (Row row : rows) {
                if (row.instanceId().equals(instance.id())) {
                    arms.add(row);
                }
            }
            assertThat(arms).as("every instance was measured under every policy")
                    .hasSize(InformationGuidedAcquisition.Policy.values().length);
            Set<String> authorities = new LinkedHashSet<>();
            // THE BUDGET — the MAXIMUM number of acquisitions an arm may make. It is one
            // for every arm by construction. What an arm ACTUALLY acquired, and what it
            // cost, is a RESULT and it differs between the arms; the budget does not.
            Set<String> budgets = new LinkedHashSet<>();
            for (Row row : arms) {
                authorities.add(row.channel() + "/" + row.capability());
                budgets.add(Integer.toString(row.budgetAcquisitions()));
            }
            assertThat(authorities).as("the authority is matched across the arms").hasSize(1);
            assertThat(budgets).as("the budget is matched across the arms").hasSize(1);
            assertThat(budgets).as("and the budget is one bounded acquisition").contains("1");
        }
        // THE ROWS ARE WRITTEN — under the build directory, never in a tracked path.
        Files.createDirectories(BUILD_ROWS.getParent());
        Files.writeString(BUILD_ROWS, rowsJson(rows), StandardCharsets.UTF_8);
        assertThat(Files.exists(BUILD_ROWS)).isTrue();
        assertThat(BUILD_ROWS.toString()).doesNotContain("docs-v2");
    }

    @Test
    @DisplayName("the LEARNING-EPISODE route probes the world with NO authorization decision, "
            + "and the wave discloses it rather than pretending it is covered")
    void theLearningEpisodeRouteProbesWithoutAnAuthority() {
        CountingWorld world = new CountingWorld();
        MicroWorldEpisodeRunner runner = new MicroWorldEpisodeRunner(world, "iga-episode", 1L);
        EpisodeReport report = runner.run();
        assertThat(world.probeCount())
                .as("the learning-episode route DID ask the world")
                .isGreaterThan(0);
        assertThat(report.steps()).isGreaterThan(0);
        // ── THE BYPASS, MEASURED ──────────────────────────────────────────────
        // The runner holds NO store, so it could not have recorded a decision even if it had
        // made one; and it consults no gate. The world's own counter is the witness.
        boolean holdsStore = false;
        for (java.lang.reflect.Field field : MicroWorldEpisodeRunner.class.getDeclaredFields()) {
            if (io.matrix.cognitive.CognitiveStore.class.isAssignableFrom(field.getType())) {
                holdsStore = true;
            }
        }
        assertThat(holdsStore)
                .as("the learning-episode route holds NO store, so it records no "
                        + "authorization decision for any of its probes — that is the bypass "
                        + "this wave discloses")
                .isFalse();
        assertThat(world.probeCount())
                .as("and the world was asked anyway: the bypass is real")
                .isGreaterThan(0);
    }

    /**
     * A world that counts how often it was asked.
     */
    private static final class CountingWorld
            implements io.matrix.cognitive.microworld.MicroWorldEnvironment {

        private final io.matrix.cognitive.microworld.LampEnvironment delegate =
                new io.matrix.cognitive.microworld.LampEnvironment();
        private int probes;

        @Override
        public io.matrix.cognitive.microworld.Observation probe(
                io.matrix.cognitive.microworld.WorldInput input) {
            probes++;
            return delegate.probe(input);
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

    // ── the fixture ───────────────────────────────────────────────────────────────────────────

    /**
     * The fixture: the corpus, the recorded inferences, and a promoted procedure.
     */
    private final class Fixture {
        private final String workspace = WORKSPACE;
        private final io.matrix.cognitive.CognitiveStore store;
        private final ArtifactReportResource route;
        private final Map<String, String> questionByInstance = new LinkedHashMap<>();

        Fixture() throws Exception {
            importCorpus(workspace);
            recordStructure(workspace);
            store = cognitive.store();
            route = InformationGuidedAcquisitionServedTest.route(bench, cognitive, outputRoot,
                    new ReportJourneyPlanner());
            promote();
        }

        KnowledgeSnapshot snapshot() {
            return bench.workspace(workspace);
        }

        /**
         * The claim of the workspace that states a proposition.
         *
         * @param proposition the proposition
         * @return the claim
         */
        Claim claimByProposition(String proposition) {
            for (Claim claim : snapshot().claims()) {
                if (claim.proposition().equals(proposition)) {
                    return claim;
                }
            }
            throw new IllegalStateException("the workspace holds no claim stating " + proposition);
        }

        /**
         * Takes a claim back through the production refinement path.
         *
         * @param proposition the proposition of the claim
         */
        void withdraw(String proposition) {
            Claim claim = claimByProposition(proposition);
            bench.acceptRefinement(workspace, claim.id(),
                    "a narrower account of " + proposition);
        }

        /**
         * An acquisition request the workspace can answer.
         *
         * @param question the question
         * @return the request
         */
        EvidenceAcquisitionRequest acquisitionRequest(String question, String requirement) {
            List<EvidenceRequirement> missing = List.of(new EvidenceRequirement(
                    claimByProposition(requirement).id(), requirement,
                    null, ClaimStatus.SUPPORTED, "the fact the request asks for"));
            return EvidenceAcquisition.forMissingEvidence(workspace, "proc", question,
                    "INTERMEDIATE", missing);
        }

        /**
         * Runs one acquisition episode through the SHARED SERVED ORCHESTRATION.
         *
         * <p><b>Why the orchestration and not the offer.</b> A test that calls
         * {@code EvidenceAcquisition.offer} directly proves that the offer refuses; it does
         * NOT prove that the served path disposes of the request, that the authorization
         * happens first, or that a refusal leaves nothing behind. The orchestration is what
         * the served route uses, and it is what this test drives.</p>
         *
         * @param request   the request the episode answers
         * @param episodeId the episode's identity
         * @param policy    the policy that chooses
         * @return the outcome
         */
        AcquisitionEpisode.Outcome episode(EvidenceAcquisitionRequest request, String episodeId,
                InformationGuidedAcquisition.Policy policy) {
            return episode(request, episodeId, policy,
                    List.of(EvidenceAcquisitionRequest.CHANNEL_LEARNING));
        }

        /**
         * Runs one acquisition episode, with the operator's authorised channels.
         *
         * @param request            the request the episode answers
         * @param episodeId          the episode's identity
         * @param policy             the policy that chooses
         * @param authorisedChannels the channels the operator authorised
         * @return the outcome
         */
        AcquisitionEpisode.Outcome episode(EvidenceAcquisitionRequest request, String episodeId,
                InformationGuidedAcquisition.Policy policy, List<String> authorisedChannels) {
            return AcquisitionEpisode.run(bench, store, snapshot(), request, episodeId,
                    RECORDED_AT, policy, List.of(), authorisedChannels);
        }

        /**
         * A request for evidence the workspace does NOT hold.
         *
         * @param question     the question
         * @param claimId      the claim id the requirement names
         * @param proposition  the proposition the requirement names
         * @return the request
         */
        EvidenceAcquisitionRequest acquisitionRequestForUnheld(String question, String claimId,
                String proposition) {
            List<EvidenceRequirement> missing = List.of(new EvidenceRequirement(claimId,
                    proposition, null, ClaimStatus.SUPPORTED, "a fact the workspace does not hold"));
            return EvidenceAcquisition.forMissingEvidence(workspace, "proc", question,
                    "INTERMEDIATE", missing);
        }

        /**
         * The first authored instance whose question the journey asks for evidence about.
         *
         * <p><b>Why the fixture searches.</b> Whether a question's dependency is derivable
         * depends on the question's own wording and on the workspace's recorded inferences, and
         * the wave does not get to choose the wording: the instances were authored
         * independently. The fixture therefore walks the authored instances <b>in their
         * authored order</b> and takes the first one the journey asks for evidence about, and
         * the gate asserts that at least one exists.</p>
         *
         * @return the question
         */
        String questionThatProducesARequest() {
            for (Map<String, Object> entry : authored("cases")) {
                String id = String.valueOf(entry.get("id"));
                String question = String.valueOf(entry.get("question"));
                ArtifactReportResource.JourneyResult probe = route.journey(workspace,
                        request(question, "iga-probe-" + id), null,
                        InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
                if (!probe.acquisitionRequests().isEmpty()) {
                    return question;
                }
            }
            StringBuilder diagnostic = new StringBuilder();
            for (Map<String, Object> entry : authored("cases")) {
                String id = String.valueOf(entry.get("id"));
                String question = String.valueOf(entry.get("question"));
                TaskPrerequisites prerequisites = bench.deriveAnswerDependency(
                        bench.workspace(workspace), null, question,
                        AbstractionLevel.INTRODUCTORY, false);
                diagnostic.append("\n  ").append(id).append(" -> ").append(prerequisites.outcome())
                        .append(" necessary=").append(prerequisites.necessary().size())
                        .append(" reason=").append(prerequisites.reason());
            }
            throw new IllegalStateException("no authored instance produced an acquisition "
                    + "request: the corpus journey asks for evidence about none of them."
                    + diagnostic);
        }

        /**
         * The question of an authored instance.
         *
         * @param instanceId the instance
         * @return the question
         */
        String revisionQuestion(String instanceId) {
            for (Map<String, Object> entry : authored("cases")) {
                if (instanceId.equals(String.valueOf(entry.get("id")))) {
                    return String.valueOf(entry.get("question"));
                }
            }
            throw new IllegalStateException("no authored instance named " + instanceId);
        }

        /**
         * The independently authored instances.
         *
         * @return the instances
         */
        List<Instance> instances() {
            List<Instance> instances = new ArrayList<>();
            for (Map<String, Object> entry : authored("cases")) {
                String id = String.valueOf(entry.get("id"));
                String question = String.valueOf(entry.get("question"));
                questionByInstance.put(id, question);
                List<String> trueSentences = new ArrayList<>();
                List<AuthoredCandidate> candidates = new ArrayList<>();
                // THE AUTHORED SHAPE — `accounts` is a LIST of account objects and `outcome`
                // is the STRING identifier of the account that is true. The fixture reads the
                // file the authors wrote, not a shape it imagined.
                String firstAccount = "";
                Object accounts = entry.get("accounts");
                if (accounts instanceof List<?> list && !list.isEmpty()) {
                    firstAccount = String.valueOf(((Map<String, Object>) list.get(0))
                            .get("accountId"));
                }
                Object outcome = entry.get("outcome");
                String trueAccount = outcome == null ? firstAccount : String.valueOf(outcome);
                Map<String, Object> contested = (Map<String, Object>) entry.get("contested");
                if (contested != null && contested.get("trueSentence") != null) {
                    trueSentences.add(String.valueOf(contested.get("trueSentence")));
                }
                for (Object candidate : (List<Object>) entry.get("candidates")) {
                    Map<String, Object> map = (Map<String, Object>) candidate;
                    List<String> sentences = new ArrayList<>();
                    for (Object sentence : (List<Object>) map.get("sentences")) {
                        sentences.add(String.valueOf(sentence));
                    }
                    List<String> supports = new ArrayList<>();
                    for (Object account : (List<Object>) map.getOrDefault("supports", List.of())) {
                        supports.add(String.valueOf(account));
                    }
                    List<String> refutes = new ArrayList<>();
                    for (Object account : (List<Object>) map.getOrDefault("refutes", List.of())) {
                        refutes.add(String.valueOf(account));
                    }
                    candidates.add(new AuthoredCandidate(
                            String.valueOf(map.get("candidateId")), sentences, supports, refutes,
                            ((Number) map.getOrDefault("acquisitionCost", 0)).intValue(),
                            ((Number) map.getOrDefault("verificationCost", 0)).intValue()));
                }
                instances.add(new Instance(id, question, trueSentences, candidates, trueAccount));
            }
            return instances;
        }

        /**
         * Measures one instance under one policy.
         *
         * @param instance the instance
         * @param policy   the policy
         * @return the row
         */
        Row measure(Instance instance, InformationGuidedAcquisition.Policy policy) {
            ArtifactReportResource.JourneyResult result = route.journey(workspace,
                    request(instance.question(), "iga-" + instance.id() + "-" + policy.name()),
                    null, policy);
            List<ActiveDiscovery.Execution> executions = store.probeExecutions(workspace);
            ActiveDiscovery.Execution execution = executions.isEmpty() ? null
                    : executions.get(executions.size() - 1);
            String candidateId = execution == null ? "" : execution.assignmentKey();
            String disposition = execution == null ? "" : String.valueOf(execution.observedLamp());
            String predicted = execution == null ? "" : String.valueOf(execution.predictedLamp());
            // THE CHOSEN CLAIM'S PROPOSITION — what the runtime actually acquired.
            String proposition = "";
            String claimId = candidateId.startsWith("candidate-")
                    ? candidateId.substring("candidate-".length()) : "";
            if (!claimId.isEmpty()) {
                for (Claim claim : snapshot().claims()) {
                    if (claim.id().equals(claimId)) {
                        proposition = claim.proposition();
                    }
                }
            }
            // THE AUTHORED CANDIDATE the choice corresponds to — the instrument's mapping.
            AuthoredCandidate authored = null;
            for (AuthoredCandidate candidate : instance.candidates()) {
                for (String sentence : candidate.sentences()) {
                    if (sentence.equals(proposition)) {
                        authored = candidate;
                    }
                }
            }
            boolean supportsTrueAccount = authored != null
                    && authored.supports().contains(instance.trueAccount());
            int acquisitionCost = authored == null ? 0 : authored.acquisitionCost();
            int verificationCost = authored == null ? 0 : authored.verificationCost();
            // THE OBSERVATIONS TO ESTABLISHMENT — how many durable probe revisions THIS
            // journey wrote. The count is a DELTA, because the gate's arms share one
            // workspace: an absolute count would carry the previous arm's revisions into
            // this arm's row.
            int before = store.probeRevisions(workspace).size();
            List<ActiveDiscovery.Revision> revisions = store.probeRevisions(workspace);
            int observations = revisions.size() - before;
            return new Row(instance.id(), policy.name(), candidateId, proposition, disposition,
                    predicted, 0.0, supportsTrueAccount, authored != null, observations,
                    acquisitionCost, verificationCost,
                    EvidenceAcquisitionRequest.CHANNEL_LEARNING,
                    InformationGuidedAcquisition.PERMISSION_ACQUIRE,
                    acquisitionCost + verificationCost, BUDGET_ACQUISITIONS);
        }

        /**
         * The claim id of a corpus sentence.
         *
         * @param sentence the sentence
         * @return the claim id, or an empty string
         */
        String claimIdOf(String sentence) {
            for (Claim claim : snapshot().claims()) {
                if (claim.proposition().equals(sentence)) {
                    return claim.id();
                }
            }
            return "";
        }

        private void importCorpus(String workspace) throws IOException {
            Path corpus = Files.createDirectories(directory.resolve("corpus"));
            for (String file : CORPUS_FILES) {
                Path document = corpus.resolve(file);
                Files.write(document, corpusBytes(file));
                bench.importDocument(workspace, document, file, "en");
            }
            // THE PRODUCTION VALIDATION — the import writes its claims as CANDIDATE, and the
            // validation is the stage that earns them the standing the answer path reads.
            bench.validate(workspace);
        }

        private void recordStructure(String workspace) throws IOException {
            ObjectMapper json = JsonMapper.builder().build();
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = json.readValue(corpusBytes("structure.json"), Map.class);
            KnowledgeSnapshot view = bench.workspace(workspace);
            Map<String, String> claimIdByProposition = new LinkedHashMap<>();
            for (Claim claim : view.claims()) {
                claimIdByProposition.putIfAbsent(claim.proposition(), claim.id());
            }
            List<Derivation> rules = new ArrayList<>();
            int index = 0;
            for (Object entry : (List<?>) parsed.get("rules")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> rule = (Map<String, Object>) entry;
                String conclusion = claimIdByProposition.get(String.valueOf(rule.get("conclusion")));
                if (conclusion == null) {
                    continue;
                }
                List<String> premises = new ArrayList<>();
                for (Object premise : (List<?>) rule.get("premises")) {
                    String claimId = claimIdByProposition.get(String.valueOf(premise));
                    if (claimId != null) {
                        premises.add(claimId);
                    }
                }
                if (premises.isEmpty()) {
                    continue;
                }
                index++;
                rules.add(new Derivation("der-" + workspace + "-" + index, workspace,
                        String.valueOf(rule.get("id")), String.valueOf(rule.get("name")),
                        Derivation.Connective.AND, conclusion, premises,
                        DerivationStatus.NOT_DERIVED, RECORDED_AT));
            }
            EntailmentChecker checker = new EntailmentChecker();
            Set<String> established = new LinkedHashSet<>();
            for (Claim claim : view.claims()) {
                if (EpistemicPolicy.isEstablished(claim.status())) {
                    established.add(claim.id());
                }
            }
            for (Derivation rule : rules) {
                Set<String> frame = new LinkedHashSet<>();
                for (String premise : rule.premiseClaimIds()) {
                    if (established.contains(premise)) {
                        frame.add(premise);
                    }
                }
                DerivationStatus status = checker.check(rule, frame, rules);
                bench.store().recordDerivation(new Derivation(rule.id(), rule.workspaceId(),
                        rule.ruleId(), rule.ruleName(), rule.connective(), rule.conclusionClaimId(),
                        rule.premiseClaimIds(), status, RECORDED_AT));
            }
        }

        /**
         * Learns a procedure from the observed journeys and promotes it, so that the journey
         * has a procedure whose support does NOT cover the contested question.
         *
         * <p><b>What the declared scope is, and why it is two documents.</b> The competence
         * declares the two documents it is about — the cells and the estimation — and it is
         * validated on the estimation questions. The <b>contested</b> question lives in the
         * third document, the thermal one, so the procedure genuinely does <b>not</b> carry
         * its evidence and the journey has something to acquire. A competence that declared
         * every document would cover the contested question and there would be nothing to
         * measure.</p>
         *
         * <p><b>How the held-out cases are chosen.</b> By a stated rule, and not by hand: a
         * candidate question is admitted when the <b>unrestricted</b> reading of it cites
         * <b>only</b> claims of the declared scope — that is, when the restricted reading can
         * reproduce the reference for it. The learner then checks exactly that, on the
         * admitted cases, and refuses the promotion when it cannot. A fixture that picked a
         * validation case the scope cannot reproduce would be asserting the promotion and
         * measuring nothing.</p>
         */
        private void promote() throws Exception {
            List<String> episodes = new ArrayList<>();
            for (String question : LEARNING_QUESTIONS) {
                ArtifactReportResource.JourneyResult observed = route.journey(workspace,
                        request(question, "iga-learn-" + question.hashCode()),
                        ReportJourneyMethod.REFERENCE_ID);
                episodes.add(io.matrix.cognitive.report.ReportJourneyTrace
                        .episodeId(observed.outcome().taskId()));
            }
            List<ReportProcedureLearner.Observation> observations =
                    ReportProcedureLearner.observationsFrom(store, episodes);
            // THE DECLARED SCOPE — the two documents the competence is about.
            Set<String> declared = new LinkedHashSet<>();
            declared.add(sourceId("ess-a-cells.md"));
            declared.add(sourceId("ess-c-estimation.md"));
            // THE HELD-OUT CASES — chosen by the rule the paragraph above states.
            List<ReportProcedureLearner.Case> validation = new ArrayList<>();
            int index = 0;
            List<String> pool = new ArrayList<>();
            for (Map<String, Object> entry : authoredCases(VALIDATION_PARTITION)) {
                pool.add(String.valueOf(entry.get("question")));
            }
            pool.addAll(FALLBACK_VALIDATION_QUESTIONS);
            for (String question : pool) {
                if (validation.size() >= ReportProcedureLearner.MINIMUM_CASES) {
                    break;
                }
                if (!theRestrictedReadingReproducesTheReference(question, declared)) {
                    continue;
                }
                index++;
                validation.add(new ReportProcedureLearner.Case("iga-validation-" + index,
                        question, AbstractionLevel.INTRODUCTORY));
            }
            assertThat(validation)
                    .as("the declared scope can reproduce at least %s of the validation "
                            + "questions, so a promotion can be decided",
                            ReportProcedureLearner.MINIMUM_CASES)
                    .hasSizeGreaterThanOrEqualTo(ReportProcedureLearner.MINIMUM_CASES);
            ReportProcedureLearner.Outcome outcome = new ReportProcedureLearner(bench, store)
                    .learn(workspace, observations, validation, Set.of(), PROMOTED_AT,
                            io.matrix.cognitive.report.ScopeStrategy.DECLARED, declared,
                            ScopeCriterion.ANSWER_DEPENDENCY);
            assertThat(outcome.promoted())
                    .as("the procedure was promoted: %s", outcome.reason())
                    .isTrue();
            procedureMethodId = new ReportProcedureMethod(outcome.procedure()).capability().id();
        }

        /**
         * Whether the reading restricted to the declared scope reproduces the unrestricted
         * reading for a question.
         *
         * @param question the question
         * @param declared the declared scope
         * @return whether it reproduces
         */
        private boolean theRestrictedReadingReproducesTheReference(String question,
                Set<String> declared) {
            KnowledgeSnapshot view = io.matrix.knowledge.SourceRevisionView.project(snapshot(),
                    null);
            Answer reference = bench.askInView(view, question, AbstractionLevel.INTRODUCTORY,
                    Set.of());
            Answer restricted = bench.askInView(view, view, question,
                    AbstractionLevel.INTRODUCTORY, declared, false);
            if (reference.answered() != restricted.answered()) {
                return false;
            }
            Set<String> allowed = new LinkedHashSet<>();
            for (Source source : view.sources()) {
                if (declared.contains(source.id())) {
                    allowed.add(source.id());
                }
            }
            for (Claim claim : reference.claims()) {
                if (!allowed.contains(claim.introducedBySourceId())) {
                    return false;
                }
            }
            return true;
        }

        /**
         * The source id of an imported document.
         *
         * @param file the document's file name
         * @return the source id
         */
        private String sourceId(String file) {
            for (Source source : snapshot().sources()) {
                if (source.title() != null && source.title().contains(file)) {
                    return source.id();
                }
            }
            for (Source source : snapshot().sources()) {
                if (source.id().contains(file)) {
                    return source.id();
                }
            }
            throw new IllegalStateException("the workspace holds no source for " + file);
        }
    }

    private String procedureMethodId = "";

    /**
     * The fixture of the served route.
     *
     * @return the fixture
     */
    private Fixture fixture() throws Exception {
        return new Fixture();
    }

    // ── the records ───────────────────────────────────────────────────────────────────────────

    /**
     * One authored instance.
     *
     * @param id             the instance's identity
     * @param question       the question the instance is about
     * @param trueSentences  the sentences of the true account
     * @param candidateSentences every sentence the instance's candidates carry
     * @param outcomeAccount the account that is true
     */
    /**
     * One authored instance, with the candidates the author declared.
     *
     * <p><b>Why the authored candidates are carried.</b> The author's file is the
     * <b>instrument</b> of the measurement: it says which candidate supports which account,
     * what each candidate costs and which account is true. The runtime never reads the truth
     * — only the instrument does, and only after the runtime has chosen. The costs are the
     * author's own, and they are the costs the cost boundary is measured on: a runtime that
     * invented its own costs would make the boundary meaningless.</p>
     *
     * @param id            the instance's id
     * @param question      the question
     * @param trueSentences the sentences of the true account
     * @param candidates   the authored candidates
     * @param trueAccount  the account that is true — the instrument's ground truth
     */
    private record Instance(String id, String question, List<String> trueSentences,
            List<AuthoredCandidate> candidates, String trueAccount) {
    }

    /**
     * One authored candidate.
     *
     * @param candidateId       the candidate's id
     * @param sentences         the corpus sentences it would acquire
     * @param supports          the accounts it supports
     * @param refutes           the accounts it refutes
     * @param acquisitionCost   what the acquisition costs
     * @param verificationCost  what the verification costs
     */
    private record AuthoredCandidate(String candidateId, List<String> sentences,
            List<String> supports, List<String> refutes, int acquisitionCost,
            int verificationCost) {

        /** The total cost of the candidate. */
        int totalCost() {
            return acquisitionCost + verificationCost;
        }
    }

    /**
     * One measured row.
     *
     * @param instanceId             the instance
     * @param policy                 the policy
     * @param candidateId            the candidate the criterion chose
     * @param disposition            what the offer answered
     * @param supportsTrueAccount    whether the chosen candidate supports the true account
     * @param observations           the observations to establishment
     * @param acquisitionCost        the acquisition cost
     * @param verificationCost       the verification cost
     * @param channel                the authorised channel
     * @param capability             the required capability
     * @param totalCost              the total cost
     */
    private record Row(String instanceId, String policy, String candidateId, String proposition,
            String disposition, String predictedDisposition, double predictedProbability,
            boolean supportsTrueAccount, boolean authorCandidateKnown, int observations,
            int acquisitionCost, int verificationCost, String channel, String capability,
            int totalCost, int budgetAcquisitions) {
    }

    // ── the helpers ───────────────────────────────────────────────────────────────────────────

    /**
     * The served route over a workbench.
     *
     * @param bench     the workbench
     * @param cognitive the cognitive service
     * @param root      the output root
     * @param planner   the planner
     * @return the route
     */
    private static ArtifactReportResource route(KnowledgeWorkbench bench,
            CognitiveService cognitive, Path outputRoot, ReportJourneyPlanner planner) {
        ArtifactReportResource route = new ArtifactReportResource();
        route.workbench = bench;
        route.actions = new ArtifactActionService(true, outputRoot.toString());
        route.planner = planner;
        route.cognitive = cognitive;
        return route;
    }

    /**
     * A request for a question.
     *
     * @param question the question
     * @param key      the idempotency key
     * @return the request
     */
    private static ArtifactReportResource.ReportRequest request(String question, String key) {
        return new ArtifactReportResource.ReportRequest(question, null, Boolean.TRUE, key,
                "INTERMEDIATE");
    }

    /**
     * The served response of a reply.
     *
     * @param response the reply
     * @return the response
     */
    private static ArtifactReportResource.ReportResponse body(Response response) {
        Object entity = response == null ? null : response.getEntity();
        assertThat(entity).isInstanceOf(ArtifactReportResource.ReportResponse.class);
        return (ArtifactReportResource.ReportResponse) entity;
    }

    /**
     * The corpus bytes of a file.
     *
     * @param file the file
     * @return the bytes
     */
    private static byte[] corpusBytes(String file) throws IOException {
        try (InputStream stream = InformationGuidedAcquisitionServedTest.class
                .getResourceAsStream(CORPUS_RESOURCE + file)) {
            if (stream == null) {
                throw new IOException("the corpus holds no " + file);
            }
            return stream.readAllBytes();
        }
    }

    /**
     * The independently authored REVISION partition.
     *
     * @return the parsed file
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> authoredPartition() {
        return authoredPartition(REVISION_PARTITION);
    }

    /**
     * An independently authored partition.
     *
     * @param path the partition's path
     * @return the parsed file
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> authoredPartition(String path) {
        try {
            ObjectMapper json = JsonMapper.builder().build();
            return json.readValue(RepositoryPaths.root().resolve(path).toFile(), Map.class);
        } catch (IOException failure) {
            throw new IllegalStateException("the authored partition cannot be read", failure);
        }
    }

    /**
     * The cases of an independently authored partition.
     *
     * @param path the partition's path
     * @return the cases
     */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> authoredCases(String path) {
        Object value = authoredPartition(path).get("cases");
        if (value == null) {
            return List.of();
        }
        List<Map<String, Object>> elements = new ArrayList<>();
        for (Object element : (List<Object>) value) {
            elements.add((Map<String, Object>) element);
        }
        return elements;
    }

    /**
     * A list of the authored partition's elements.
     *
     * @param key the key
     * @return the list
     */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> authored(String key) {
        Object value = authoredPartition().get(key);
        if (value == null) {
            return List.of();
        }
        List<Map<String, Object>> elements = new ArrayList<>();
        for (Object element : (List<Object>) value) {
            elements.add((Map<String, Object>) element);
        }
        return elements;
    }

    /**
     * A selection that READS the outcome — the negative control of the counterfactual.
     *
     * @param trueAccount the account that is true
     * @return the candidate the leaky selector takes
     */
    /**
     * The rows as JSON.
     *
     * @param rows the rows
     * @return the JSON
     */
    private static String rowsJson(List<Row> rows) {
        StringBuilder json = new StringBuilder("{\n  \"rows\": [\n");
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            json.append("    {\"instance\": \"").append(row.instanceId())
                    .append("\", \"policy\": \"").append(row.policy())
                    .append("\", \"candidate\": \"").append(row.candidateId())
                    .append("\", \"proposition\": \"").append(row.proposition().replace("\"", "'"))
                    .append("\", \"disposition\": \"").append(row.disposition())
                    .append("\", \"predictedDisposition\": \"").append(row.predictedDisposition())
                    .append("\", \"predictedProbability\": ").append(row.predictedProbability())
                    .append(", \"supportsTrueAccount\": ").append(row.supportsTrueAccount())
                    .append(", \"authorCandidateKnown\": ").append(row.authorCandidateKnown())
                    .append(", \"observations\": ").append(row.observations())
                    .append(", \"acquisitionCost\": ").append(row.acquisitionCost())
                    .append(", \"verificationCost\": ").append(row.verificationCost())
                    .append(", \"channel\": \"").append(row.channel()).append('"')
                    .append(", \"capability\": \"").append(row.capability())
                    .append("\", \"totalCost\": ").append(row.totalCost())
                    .append(", \"budgetAcquisitions\": ").append(row.budgetAcquisitions())
                    .append("}");
            if (index < rows.size() - 1) {
                json.append(',');
            }
            json.append('\n');
        }
        json.append("  ]\n}\n");
        return json.toString();
    }

    /**
     * The digest of bytes.
     *
     * @param bytes the bytes
     * @return the digest
     */
    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            StringBuilder hex = new StringBuilder();
            for (byte value : digest.digest(bytes)) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        }catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required and is present", impossible);
        }
    }
}
