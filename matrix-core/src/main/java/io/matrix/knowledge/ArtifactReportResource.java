package io.matrix.knowledge;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.actions.ArtifactAction;
import io.matrix.actions.ArtifactActionService;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import io.matrix.actions.ArtifactWriter;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.algorithms.AlgorithmFamilies;
import io.matrix.cognitive.algorithms.AlgorithmRefusalException;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.algorithms.ProblemRequest;
import io.matrix.cognitive.report.ArtifactObserver;
import io.matrix.cognitive.report.LearnedClaim;
import io.matrix.cognitive.report.ReportJourney;
import io.matrix.cognitive.report.ReportJourneyOutcome;
import io.matrix.cognitive.report.WorkspaceFingerprint;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportProcedure;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.cognitive.report.ReportJourneyTrace;
import io.matrix.contract.Provenance;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CONCEPT-TO-ACTION — the one product route that turns a question into a real file.
 *
 * <p><b>What this route is.</b> It asks a workspace a question through the workbench's own
 * retrieval, assembles a report from the answer the workspace gave, and hands that report to
 * the project's existing bounded file action ({@code report.artifact.write}). The bytes come
 * from the workspace's own claims and sources; the route never accepts content, a path, a
 * command or a tool name from the caller.</p>
 *
 * <p><b>What the route is not.</b> It is not a general action interface. There is one
 * action, one destination root and one consent. The root is the server's configuration; the
 * action identity is the server's derivation; the only thing the caller chooses is the
 * question, the name it would like the report to have, and whether it consents.</p>
 *
 * <p><b>What the answer means.</b> The response keeps apart five statements that are easy to
 * confuse: the action executed; the artifact exists and carries the digest that was
 * measured; the answer is supported by the workspace's evidence; a proposition is unresolved;
 * and the report may have come from an earlier request. A report is a <i>record</i> of what
 * the workspace said — it is not evidence for its own contents, and the response says so.</p>
 */
@Path("/v1/workbench/workspaces/{id}/reports")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ArtifactReportResource {

    /**
     * The workbench the route asks.
     *
     * <p>The field is public so that the route can be driven from a test outside this
     * package, the way the container drives it. The container injects it either way.
     */
    @Inject
    public KnowledgeWorkbench workbench;

    /**
     * The bounded action the route hands the report to.
     *
     * <p>The field is public for the same reason as {@link #workbench}.
     */
    @Inject
    public ArtifactActionService actions;

    /**
     * The budget the journey runs under.
     *
     * <p><b>Why this is a field and not a constant.</b> The shipped route runs unbounded:
     * a report is a local write and the server's own limits govern it. But the CRJ-01
     * protocol requires that every arm of a comparison runs under an <b>identical and
     * explicit</b> budget, so that a difference between the arms is a difference between the
     * arms and not between their budgets. An unbounded run cannot be compared with an
     * unbounded run and still answer "what would this have cost".</p>
     *
     * <p>The default is unbounded, so the shipped behaviour is unchanged; a caller that
     * measures sets it before the journey runs. The field is public for the same reason as
     * {@link #workbench}.</p>
     */
    public ComputeBudget budget = ComputeBudget.unbounded();

    /**
     * The kernel's plan for the journey.
     *
     * <p>P2 — the route does not decide how the report is produced. It asks the kernel's
     * planner for a method and a reason, and it stops when the kernel has no method for
     * the request. The planner is public for the same reason as {@link #workbench}: the
     * route is driven from a test the way the container drives it.</p>
     */
    @Inject
    public ReportJourneyPlanner planner;

    /**
     * The kernel's service, whose store holds the journey's trace.
     *
     * <p>The trace is written through the kernel's own durable mechanism — the events of
     * one episode in the cognitive store, which is the store the kernel writes its own
     * cycles into. There is no new database and no new file system authority.</p>
     */
    @Inject
    public CognitiveService cognitive;

    /**
     * Whether the journey consults the trace it left behind.
     *
     * <p>This is the seam the design's no-learning baseline is measured through: the same
     * journey, with the same trace written, but with the retained journey not read back.
     * The comparison against it is what decides whether consulting the trace is worth
     * anything — and the answer has to be measured, not assumed.</p>
     */
    public boolean consultRetainedTrace = true;

    /**
     * THE OPERATOR'S SWITCH FOR THE INFORMATION-GUIDED ACQUISITION.
     *
     * <p><b>Why it is off by default.</b> The acquisition writes to the workspace's own
     * epistemic record: it disposes of an acquisition request, it may commit an observation
     * and it writes four durable probe records. That is a change to what the workspace
     * believes, and an ordinary HTTP report must not acquire anything the operator did not
     * ask for. The switch therefore follows the <b>established</b> mechanism of this
     * repository — the same one the report writer uses — and it is <b>false</b> unless an
     * operator sets it.</p>
     *
     * <p><b>What it does NOT do.</b> It does not widen a permission, a consent, the
     * output-root confinement or the writer's lease. It decides whether the journey
     * <b>acquires</b> at all; every check that stood before it stands unchanged.</p>
     */
    @ConfigProperty(name = ACQUISITION_ENABLED_PROPERTY, defaultValue = "false")
    public boolean acquisitionEnabled = false;

    /** The operator's switch for the information-guided acquisition, off by default. */
    public static final String ACQUISITION_ENABLED_PROPERTY =
            "matrix.knowledge.acquisition.enabled";

    /**
     * THE CHANNELS THE OPERATOR AUTHORISES THE ACQUISITION ON.
     *
     * <p><b>Why the grant does not decide this.</b> The episode's grant must not be able to
     * authorise itself: a grant that asserts the capability it needs makes the gate a
     * tautology and a denial unreachable. The operator's list is the real authority, and a
     * request on a channel the operator did not authorise is <b>refused by the gate</b> — the
     * fail-closed path — and that refusal is reached by configuration, not by a manufactured
     * denial.</p>
     */
    @ConfigProperty(name = ACQUISITION_CHANNELS_PROPERTY,
            defaultValue = "learning.scope_revision")
    public java.util.List<String> acquisitionChannels =
            java.util.List.of(EvidenceAcquisitionRequest.CHANNEL_LEARNING);

    /** The operator's list of channels the acquisition is authorised on. */
    public static final String ACQUISITION_CHANNELS_PROPERTY =
            "matrix.knowledge.acquisition.channels";

    /**
     * The methods the last request offered to the planner.
     *
     * <p><b>Why the route remembers them.</b> A method that was refused carries a diagnosis — why
     * it was refused, and, when the refusal was for a missing prerequisite, the bounded request
     * for the evidence that would settle it. The route already writes that diagnosis into the
     * journey's own record; keeping the offered methods as well lets a caller read the
     * <b>typed</b> record itself, and not only its sentence.</p>
     *
     * <p>The list is empty before the first request.</p>
     */

    /** The JSON the response is written in, and the retained response is kept in. */
    private static final ObjectMapper JSON = new ObjectMapper();


    /** The longest report name the route accepts. */
    private static final int MAX_REPORT_NAME_LENGTH = 128;

    /** The status the route answers when the root's own budget is exhausted. */
    private static final int HTTP_INSUFFICIENT_STORAGE = 507;

    /** The body of a report request. */
    public record ReportRequest(String question, String reportName, Boolean consent,
                                String idempotencyKey, String level, String sourceRevisionEventId) {
        public ReportRequest(String question, String reportName, Boolean consent,
                String idempotencyKey, String level) {
            this(question, reportName, consent, idempotencyKey, level, null);
        }
    }

    /** One cited piece of evidence. */
    public record EvidenceReference(String claimId, String proposition, String status,
                                    String sourceId, String sourceTitle) {
    }

    /**
     * The epistemic status of the question's premise, as the workspace made of it.
     *
     * <p>It is a field of its own, and it is separate from the disposition of the ACTION, from
     * the epistemic status of the ANSWER, from the limitations and from the refusal reasons:
     * a caller that wants to know what the workspace made of the premise reads this, and a
     * caller that wants to know whether the answer was given reads the disposition.
     */
    public record PremiseStatus(String status, String kind, String premise, String reason,
                                 List<String> refutingClaimIds, List<String> refutingSourceIds,
                                 List<RefutingObservation> refutingObservations) {

        public PremiseStatus(String status, String kind, String premise, String reason,
                List<String> refutingClaimIds, List<String> refutingSourceIds) {
            this(status, kind, premise, reason, refutingClaimIds, refutingSourceIds, List.of());
        }

        public PremiseStatus {
            refutingClaimIds = List.copyOf(refutingClaimIds == null ? List.of() : refutingClaimIds);
            refutingSourceIds =
                    List.copyOf(refutingSourceIds == null ? List.of() : refutingSourceIds);
            refutingObservations =
                    List.copyOf(refutingObservations == null ? List.of() : refutingObservations);
        }
    }

    /** The reasoning claim and the exact local observation that supports it. */
    public record RefutingObservation(String canonicalClaimId, String observationClaimId,
            String evidenceId, String sourceId, String sourceSha256, String excerpt,
            Provenance.Span segmentSpan) {
    }

    /** One side of a conflict the corpus holds, with its provenance. */
    public record ConflictSide(String claimId, String proposition, String sourceId,
                                String sourceTitle, String sourceLocator, String detail) {
    }

    /** A conflict the corpus holds: both sides, and the system's refusal to resolve it. */
    public record ConflictReport(String reason, List<ConflictSide> sides) {

        public ConflictReport {
            sides = List.copyOf(sides == null ? List.of() : sides);
        }
    }

    /** One reading of a question that admits several, with its provenance. */
    public record ReadingReport(String reading, List<EvidenceReference> evidence) {

        public ReadingReport {
            evidence = List.copyOf(evidence == null ? List.of() : evidence);
        }
    }

    /** The outcome of a report request. */
    public record ReportResponse(String taskId,
                                 String actionName,
                                 int actionVersion,
                                 String disposition,
                                 String artifactName,
                                 String artifactLocator,
                                 String sha256,
                                 List<EvidenceReference> evidence,
                                 String epistemicDisposition,
                                 String traceReference,
                                 List<String> limitations,
                                 List<String> refusalReasons,
                                 PremiseStatus premise,
                                 List<ConflictReport> conflicts,
                                 List<ReadingReport> readings) {

        public ReportResponse {
            evidence = List.copyOf(evidence == null ? List.of() : evidence);
            limitations = List.copyOf(limitations == null ? List.of() : limitations);
            refusalReasons = List.copyOf(refusalReasons == null ? List.of() : refusalReasons);
            conflicts = List.copyOf(conflicts == null ? List.of() : conflicts);
            readings = List.copyOf(readings == null ? List.of() : readings);
        }

        private ReportResponse withTraceWarning() {
            return withWarnings(List.of("the report was written, but its trace could not be written completely"
                    + " and this run is excluded from learning"));
        }

        private ReportResponse withWarnings(List<String> additional) {
            if (additional.isEmpty()) return this;
            var warnings = new ArrayList<>(limitations);
            warnings.addAll(additional);
            return new ReportResponse(taskId, actionName, actionVersion, disposition, artifactName,
                    artifactLocator, sha256, evidence, epistemicDisposition, traceReference,
                    warnings, refusalReasons, premise, conflicts, readings);
        }
    }

    /**
     * Asks the workspace and writes the report.
     *
     * <p>This is the only method of this resource that carries an HTTP annotation, and
     * the only one an HTTP caller can reach. The method the journey runs is chosen by the
     * kernel from the evidence; nothing in the request can name it.</p>
     *
     * @param workspaceId the workspace the question is addressed to
     * @param request the request
     * @return the outcome
     */
    @POST
    public Response report(@PathParam("id") String workspaceId, ReportRequest request) {
        return run(workspaceId, request, null);
    }

    /**
     * The journey, with the method optionally FORCED.
     *
     * <p>This is the entry point the counterfactual arm of the closed loop runs through:
     * the same request, with the method chosen by somebody else instead of by the
     * evidence.
     *
     * <p><b>This is not an HTTP endpoint.</b> It carries no JAX-RS annotation, the
     * request it takes carries no field a caller could use to name a method, and the
     * annotated {@link #report(String, ReportRequest)} never calls it — the serving path
     * reaches the journey through {@link #run(String, ReportRequest, String)} with no
     * forced method. The forcing exists so that the two arms of the counterfactual
     * differ in exactly one thing: the method.</p>
     *
     * <p><b>What forcing does NOT do.</b> It does not widen anything. The consent, the
     * output-root confinement, the writer's lease and the idempotency are checked
     * before the journey starts, exactly as they are for an ordinary request, and a
     * forced method whose own preconditions do not hold refuses the request.</p>
     *
     * @param workspaceId the workspace the question is addressed to
     * @param request the request
     * @param forcedMethodId the method that must run
     * @return the response and what the journey produced
     */
    public JourneyResult journey(String workspaceId, ReportRequest request,
            String forcedMethodId) {
        return journey(workspaceId, request, forcedMethodId,
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
    }

    /**
     * The journey, with the method optionally FORCED and the acquisition policy optionally
     * chosen.
     *
     * <p><b>What the acquisition policy is.</b> It is the policy that chooses <b>which</b>
     * evidence the journey acquires, and it is the second thing the wave's arms differ in.
     * Like the forced method, it is <b>not</b> an HTTP endpoint and it is <b>not</b> a
     * permission: it changes which evidence is looked at and <b>not</b> whether an
     * unauthorised action may happen. The authorization is checked by the same gate, on the
     * same terms, under every policy.</p>
     *
     * @param workspaceId the workspace the question is addressed to
     * @param request the request
     * @param forcedMethodId the method that must run, or null to let the evidence choose
     * @param acquisitionPolicy the policy that chooses among the candidate acquisitions
     * @return the response and what the journey produced
     */
    public JourneyResult journey(String workspaceId, ReportRequest request, String forcedMethodId,
            InformationGuidedAcquisition.Policy acquisitionPolicy) {
        return journey(workspaceId, request, forcedMethodId, acquisitionPolicy, List.of());
    }

    /**
     * The journey, with the acquisition policy and an order the caller supplied.
     *
     * <p><b>What the order is.</b> It is the ordered list of candidate identifiers the
     * <b>evaluation instrument</b> hands over: the passive stream the arm B locked before the
     * trial, and the permutation the seeded arm D drew with a declared seed. It is
     * <b>not</b> a permission and it is <b>not</b> an HTTP parameter: it changes which
     * evidence is looked at and <b>not</b> whether an unauthorised action may happen. The
     * authorization is checked by the same gate, on the same terms, under every order.</p>
     *
     * @param workspaceId       the workspace the question is addressed to
     * @param request           the request
     * @param forcedMethodId    the method that must run, or null to let the evidence choose
     * @param acquisitionPolicy the policy that chooses among the candidate acquisitions
     * @param candidateOrder    the ordered candidate identifiers the caller supplied
     * @return the response and what the journey produced
     */
    public JourneyResult journey(String workspaceId, ReportRequest request, String forcedMethodId,
            InformationGuidedAcquisition.Policy acquisitionPolicy, List<String> candidateOrder) {
        // THE COLLECTOR — a request-local list. The acquisition metadata a journey produces
        // belongs to THAT journey: the resource keeps no state between requests, so one
        // journey can never see another's acquisition requests.
        List<EvidenceAcquisitionRequest> acquisitions = new ArrayList<>();
        List<AcquisitionEpisode.Outcome> outcomes = new ArrayList<>();
        Response response = run(workspaceId, request, forcedMethodId, acquisitions,
                acquisitionPolicy, candidateOrder, new ArrayList<>(), outcomes);
        return new JourneyResult(response, outcomeOf(workspaceId, request, response),
                List.copyOf(acquisitions), List.copyOf(outcomes));
    }

    /**
     * The journey, as the serving path and the counterfactual both run it.
     *
     * @param workspaceId the workspace the question is addressed to
     * @param request the request
     * @param forcedMethodId the method that must run, or null to let the evidence choose
     * @return the response
     */
    private Response run(String workspaceId, ReportRequest request, String forcedMethodId) {
        return run(workspaceId, request, forcedMethodId, new ArrayList<>(),
                InformationGuidedAcquisition.Policy.SYSTEM_SELECTED, List.of(), new ArrayList<>(),
                new ArrayList<>());
    }

    /**
     * The journey, as the serving path and the counterfactual both run it, collecting the
     * typed acquisition metadata the journey produced.
     *
     * @param workspaceId the workspace the question is addressed to
     * @param request the request
     * @param forcedMethodId the method that must run, or null to let the evidence choose
     * @param acquisitions the collector the journey's acquisition requests go into
     * @param acquisitionPolicy the policy that chooses among the candidate acquisitions
     * @return the response
     */
    private Response run(String workspaceId, ReportRequest request, String forcedMethodId,
            List<EvidenceAcquisitionRequest> acquisitions,
            InformationGuidedAcquisition.Policy acquisitionPolicy) {
        return run(workspaceId, request, forcedMethodId, acquisitions, acquisitionPolicy,
                List.of(), new ArrayList<>(), new ArrayList<>());
    }

    /**
     * The journey, as the serving path and the counterfactual both run it.
     *
     * @param workspaceId the workspace the question is addressed to
     * @param request the request
     * @param forcedMethodId the method that must run, or null to let the evidence choose
     * @param acquisitions the collector the journey's acquisition requests go into
     * @param acquisitionPolicy the policy that chooses among the candidate acquisitions
     * @param acquisitionNotes the collector the journey's acquisition notes go into
     * @return the response
     */
    private Response run(String workspaceId, ReportRequest request, String forcedMethodId,
            List<EvidenceAcquisitionRequest> acquisitions,
            InformationGuidedAcquisition.Policy acquisitionPolicy,
            List<String> candidateOrder) {
        return run(workspaceId, request, forcedMethodId, acquisitions, acquisitionPolicy,
                candidateOrder, new ArrayList<>(), new ArrayList<>());
    }

    /**
     * The journey, as the serving path and the counterfactual both run it, with the order the
     * caller supplied.
     *
     * @param workspaceId       the workspace the question is addressed to
     * @param request           the request
     * @param forcedMethodId    the method that must run, or null to let the evidence choose
     * @param acquisitions      the collector the journey's acquisition requests go into
     * @param acquisitionPolicy the policy that chooses among the candidate acquisitions
     * @param candidateOrder    the ordered candidate identifiers the caller supplied
     * @param acquisitionNotes  the collector the journey's acquisition notes go into
     * @return the response
     */
    private Response run(String workspaceId, ReportRequest request, String forcedMethodId,
            List<EvidenceAcquisitionRequest> acquisitions,
            InformationGuidedAcquisition.Policy acquisitionPolicy,
            List<String> candidateOrder,
            List<String> acquisitionNotes,
            List<AcquisitionEpisode.Outcome> acquisitionOutcomes) {
        if (request == null || request.question() == null || request.question().isBlank()) {
            return refused(400, "question_required", "a question is required");
        }
        if (request.question().length() > ArtifactActionService.MAX_QUESTION_LENGTH) {
            return refused(400, "question_too_long", "the question is longer than "
                    + ArtifactActionService.MAX_QUESTION_LENGTH + " characters");
        }
        if (request.idempotencyKey() != null
                && request.idempotencyKey().length() > ArtifactActionService.MAX_IDEMPOTENCY_KEY_LENGTH) {
            return refused(400, "idempotency_key_too_long", "the idempotency key is longer than "
                    + ArtifactActionService.MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        if (!Boolean.TRUE.equals(request.consent())) {
            // the consent is the caller's own statement that a file may be written; a request
            // without it is refused before anything is read, let alone written
            return refused(403, "consent_required",
                    "the request must carry consent: true — the report is written to the "
                            + "server's output root, and the consent says so");
        }

        ArtifactActionService.Gate gate = actions.gate();
        if (!gate.allowed()) {
            int status = "local_only_action".equals(gate.code()) ? 403 : 503;
            return refused(status, gate.code(), gate.detail());
        }

        if (!workbench.workspaces().contains(workspaceId)) {
            return refused(404, "workspace_not_found", "no workspace named " + workspaceId);
        }

        String identity = actions.identity(workspaceId, request.idempotencyKey(),
                request.question());
        String reportName = request.reportName();
        if (reportName == null || reportName.isBlank()) {
            reportName = actions.defaultReportName(identity);
        } else if (!plainReportName(reportName)) {
            return refused(400, "invalid_report_name",
                    "the report name must be a plain file name ending in .md, without a "
                            + "directory part, a parent reference or a reserved prefix");
        }

        AbstractionLevel level = parseLevel(request.level());

        // ── THE PLAN — the kernel chooses a method and says why ──────────────
        //
        // P2. The route does not decide how the report is produced. Before the workspace
        // is asked, the kernel's selector chooses a method for the request from the
        // registry it owns, and the decision says why. The plan is a PRECONDITION and not
        // an authority: it cannot widen the consent, the output-root confinement or the
        // writer's lease, and it cannot make a request servable that the checks above
        // refused. A request the kernel has no method for is refused here, with a reason —
        // the route does not fall back to "no method chosen" silently.
        if (planner == null) {
            // a route without the kernel's planner has no method to choose; that is a
            // refusal with a reason, not a silent fall back to "no method chosen"
            return refused(422, "no_method_for_request", "the kernel's planner is not "
                    + "available, so no method could be chosen for this request");
        }
        String episodeId = ReportJourneyTrace.episodeId(identity);
        CognitiveStore traceStore = traceStore();
        ReportJourney.Retained retained = traceStore == null || !consultRetainedTrace ? null
                : ReportJourneyTrace.retained(traceStore, episodeId);
        // the workspace is read ONCE: the fingerprint is computed from the snapshot, and the
        // snapshot also says which sources are present — which is what a procedure's
        // applicability domain is checked against
        KnowledgeSnapshot snapshot;
        try {
            snapshot = SourceRevisionView.project(workbench.workspace(workspaceId),
                    request.sourceRevisionEventId());
        } catch (IllegalArgumentException invalidRevision) {
            return refused(400, "invalid_source_revision", invalidRevision.getMessage());
        }
        String fingerprint = WorkspaceFingerprint.of(snapshot, request.sourceRevisionEventId());
        Set<String> facts = journeyFacts(identity, retained, fingerprint, reportName,
                request.question(), level);
        boolean historical = request.sourceRevisionEventId() != null;
        List<Procedure> procedures = historical ? List.of() : proceduresOf(workspaceId);
        facts.addAll(procedureFacts(procedures, snapshot));
        // the LEARNED CLAIMS of the workspace: claims the system has validated, with their
        // provenance. They are evidence, not authority: a claim that is not applicable to
        // the question's concept is not added, and a claim whose source is gone is not added.
        List<LearnedClaim> learnedClaims = historical ? List.of() : learnedClaimsOf(workspaceId);

        ReportJourney.Problem problem = new ReportJourney.Problem(workspaceId, request.question(),
                identity, reportName, level, workbench, actions.writer(), retained, fingerprint,
                learnedClaims, snapshot, historical);
        ProblemRequest planRequest = new ProblemRequest(AlgorithmFamilies.KNOWLEDGE_REPORT, problem,
                facts, budget);
        List<ReportJourneyPlanner.JourneyMethod> offered = procedureMethods(workspaceId, procedures);
        ReportJourneyPlanner.Plan plan = planner.plan(planRequest, forcedMethodId, offered);
        // THE TYPED ACQUISITION METADATA THIS JOURNEY PRODUCED. The planner has just asked
        // every offered procedure whether its preconditions hold, and a procedure that
        // refuses for a MISSING PREREQUISITE says what it needs and through which authorised
        // channel. That is the journey's own metadata and it travels with the journey.
        collectAcquisitions(acquisitions, offered);
        // ── THE INFORMATION-GUIDED ACQUISITION — the offer is evaluated HERE ────
        //
        // The journey asked for the evidence it is missing. Until this wave the request was
        // reported and never disposed of: the four refusals of EvidenceAcquisition were dead
        // code on the served path. The episode now evaluates the offer, acts on its
        // disposition, and writes the whole journey down in the order it happened.
        // ── THE OPERATOR'S SWITCH ───────────────────────────────────────────────
        //
        // The acquisition writes to the workspace's own epistemic record, so it runs only
        // when an operator switched it on. With the switch off — the DEFAULT — the journey
        // is exactly the journey it was before this wave: the request is still COLLECTED
        // and still reported, and nothing is acquired, no observation is committed and no
        // probe record is written.
        if (acquisitionEnabled) {
            acquireEvidence(workspaceId, acquisitions, snapshot, episodeId, acquisitionPolicy,
                    candidateOrder, acquisitionNotes, acquisitionOutcomes);
        }
        if (plan.refused()) {
            return refused(422, "no_method_for_request", plan.reason());
        }
        // WHY A PROCEDURE WAS NOT SELECTED. The decision record says that a candidate was
        // blocked; this says what the block WAS — the evidence the support set carries for
        // this question and the verdict on it — so that a reader of the journey can see the
        // fallback's reason and not only its occurrence.
        List<String> methodNotes = fallbackNotes(offered, plan);
        methodNotes.addAll(acquisitionNotes);

        // ── THE ACTION — the permissioned write, measured ───────────────────
        List<String> launchNotes = plan.launchNotes();
        ReportJourney.Result result;
        try {
            result = planner.measure(plan.method().capability().id(),
                    () -> plan.method().execute(problem, budget));
        } catch (AlgorithmRefusalException refused) {
            // the method refused: its own preconditions do not hold for this request. A
            // forced method is refused exactly like a chosen one — forcing chooses what
            // runs, it does not make the run possible.
            return refused(launchNotes, 422, "method_refused", refused.getMessage());
        } catch (IllegalStateException unusable) {
            return refused(launchNotes, 503, "output_root_unavailable", unusable.getMessage());
        }
        ArtifactWriter.Result written = result.write();
        if (!written.written()) {
            return refused(launchNotes, statusFor(written.disposition()), written.disposition().name(),
                    refusalExplanation(written.disposition()));
        }

        // ── THE OBSERVATION — read by a reader that did not write ────────────
        //
        // The action's own report of success is not the observation. The artifact is
        // measured on its bytes and the append-only index is read, by a reader that
        // shares nothing with the write path but the root. A disagreement between the
        // action's report and the observation is a FAILED effect, and it is recorded as
        // such rather than smoothed over.
        ArtifactObserver.Observation observation;
        try {
            observation = ArtifactObserver.observe(actions.writer(), identity, written.fileName(),
                    written.sha256());
        } catch (IOException unreadable) {
            return refused(launchNotes, 503, "output_root_unavailable",
                    "the artifact could not be read back: " + unreadable.getMessage());
        }

        // ── THE TRACE — what happened, kept where the next task can read it ─
        boolean traceAvailable = traceStore != null;
        // the journey's episode is OPENED before anything is written into it: a trace that
        // lives in an episode nobody opened is a trace no reader can follow, because the
        // store's own listing of the workspace's episodes would not hold it
        if (traceStore != null) {
            try {
                ReportJourneyTrace.ensureEpisode(traceStore, episodeId, workspaceId, identity);
            } catch (RuntimeException unopenable) {
                // the journey continues: an episode that could not be opened is a fact the
                // caller is told, not a reason to refuse a request the workspace can answer
                // — the trace itself is written with the same tolerance
                traceAvailable = false;
            }
        }
        List<CognitiveStore.EventRecord> steps = new ArrayList<>();
        String planDetail = plan.method().capability().id() + ": " + plan.reason()
                + (launchNotes.isEmpty() ? "" : ". " + String.join(". ", launchNotes))
                + (methodNotes.isEmpty() ? "" : "; " + String.join("; ", methodNotes));
        steps.add(new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_PLAN,
                ReportJourneyTrace.ACTOR_PLANNER, planDetail));
        steps.add(new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_PERMISSION,
                ReportJourneyTrace.ACTOR_ROUTE,
                "the caller consented, the gate was open and the output root is the "
                        + "server's own; the plan did not widen either; "
                        + (retained == null ? "no retained journey was found"
                                : "a retained journey was found and consulted")));
        steps.add(new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_ACTION,
                ReportJourneyTrace.ACTOR_ACTION,
                ArtifactAction.NAME + " on " + identity + " produced " + written.disposition().name()
                        + " for " + written.fileName() + " with digest " + written.sha256()));
        steps.add(new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_OBSERVE,
                ReportJourneyTrace.ACTOR_OBSERVER,
                observation.detail() + "; the index holds " + observation.stagedRecords()
                        + " STAGED and " + observation.committedRecords() + " COMMITTED record(s)"));
        steps.add(new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_VERIFY,
                ReportJourneyTrace.ACTOR_OBSERVER,
                observation.verified()
                        ? "the effect is verified: the artifact is there, its digest is the one "
                                + "that was reported, and the index holds exactly one committed "
                                + "record for the identity"
                        : "the effect FAILED: the artifact and the index do not agree with what "
                                + "the action reported"));
        steps.add(new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_RESULT,
                ReportJourneyTrace.ACTOR_ROUTE,
                "the method " + plan.method().capability().id() + " produced "
                        + written.disposition().name()
                        + (result.replayed() ? " by replaying the retained journey" : "")));
        boolean traced = traceAvailable && trace(traceStore, episodeId, steps);
        // A staged rename with matching bytes survives an interrupted index append.
        // It can be returned with a warning, but cannot seed a learned procedure.
        boolean incomplete = observation.matches() && observation.committedRecords() == 0
                && observation.stagedRecords() > 0
                && (written.disposition() == ArtifactWriter.Disposition.WRITTEN_TRACE_INCOMPLETE
                    || written.disposition() == ArtifactWriter.Disposition.REPLAYED);
        if (!observation.verified() && !incomplete) {
            return refused(launchNotes, 503, "artifact_verification_failed",
                    "the file may have been written but its contents or index could not be verified");
        }

        ReportResponse response;
        try {
            response = result.replayed()
                    ? replayedResponse(retained, written)
                    : response(snapshot, learnedClaims, result, written, methodNotes);
        } catch (IllegalStateException unreadable) {
            return refused(launchNotes, 503, "output_root_unavailable", unreadable.getMessage());
        }
        // Only a complete, independently verified journey may enter either
        // learner. Report a late append failure even though the response is immutable.
        if (traced && observation.verified()) {
            var retainedStep = new CognitiveStore.EventRecord(ReportJourneyTrace.PHASE_RETAINED,
                    ReportJourneyTrace.ACTOR_ROUTE,
                    result.replayed() ? "the retained journey was served; the trace is unchanged"
                            : ReportJourneyTrace.payload(new ReportJourney.Retained(
                                    plan.method().capability().id(), request.question(), level.name(),
                                    fingerprint, written.sha256(), written.fileName(), json(response),
                                    historical)));
            traced = trace(traceStore, episodeId, List.of(retainedStep));
        }
        // A later replay has its own estimate. Keep this attempt's launch in
        // the trace and HTTP response, outside the retained answer.
        response = response.withWarnings(launchNotes);
        if (!traced || incomplete) {
            response = response.withTraceWarning();
        }

        int status = written.disposition() == ArtifactWriter.Disposition.REPLAYED ? 200 : 201;
        return Response.status(status).entity(response)
                .header("X-Matrix-Revision-View", fingerprint).build();
    }

    /**
     * The outcome of a journey, measured from what the caller and the file system can see.
     *
     * <p>The measurement is read from the sources a reader would look at: the response the
     * caller received, the artifact on the disk, the writer's index and the trace. The
     * method that ran and the reason it was chosen come from the trace's own plan step —
     * the trace is where the journey recorded why it did what it did, and the outcome is
     * read from there rather than from the code that ran it.</p>
     *
     * @param workspaceId the workspace the question was addressed to
     * @param request the request
     * @param response the response the journey served
     * @return what the journey produced
     */
    private ReportJourneyOutcome outcomeOf(String workspaceId, ReportRequest request,
            Response response) {
        String identity = actions.identity(workspaceId, request.idempotencyKey(),
                request.question());
        String episodeId = ReportJourneyTrace.episodeId(identity);
        CognitiveStore store = traceStore();
        List<io.matrix.cognitive.LearningTrace.Step> steps = store == null ? List.of()
                : ReportJourneyTrace.steps(store, episodeId);
        String planDetail = "";
        for (io.matrix.cognitive.LearningTrace.Step step : steps) {
            if (ReportJourneyTrace.PHASE_PLAN.equals(step.phase())) {
                planDetail = step.detail();
            }
        }
        String methodId = "";
        String reason = "";
        int colon = planDetail.indexOf(": ");
        if (colon > 0) {
            methodId = planDetail.substring(0, colon);
            reason = planDetail.substring(colon + 2);
        }
        List<String> tracePhases = steps.stream()
                .map(io.matrix.cognitive.LearningTrace.Step::phase).toList();

        Object entity = response.getEntity();
        if (!(entity instanceof ReportResponse body)) {
            return new ReportJourneyOutcome(identity, methodId, false, reason,
                    "REFUSED", "", "", "", "", List.of(), tracePhases, false,
                    "the journey was refused and left no artifact", "", List.of(), null, 0, 0,
                    List.of(), List.of(String.valueOf(entity)));
        }
        String bytesDigest = "";
        boolean verified = false;
        String observationDetail = "the artifact could not be read back";
        try {
            ArtifactObserver.Observation observation = ArtifactObserver.observe(actions.writer(),
                    identity, body.artifactName(), body.sha256());
            bytesDigest = observation.sha256() == null ? "" : observation.sha256();
            verified = observation.verified();
            observationDetail = observation.detail();
        } catch (IOException unreadable) {
            observationDetail = "the artifact could not be read back: " + unreadable.getMessage();
        }
        List<String> indexStatuses = new ArrayList<>();
        try {
            for (ArtifactWriter.Record record : actions.writer().readIndex()) {
                if (record.actionId().equals(identity)) {
                    indexStatuses.add(record.status());
                }
            }
        } catch (IOException unreadable) {
            indexStatuses.add("the index could not be read");
        }
        List<String> claimIds = body.evidence().stream()
                .map(EvidenceReference::claimId).toList();
        String premiseStatus = body.premise() == null ? "" : body.premise().status();
        return new ReportJourneyOutcome(identity, methodId, reason.contains("FORCED"), reason,
                body.disposition(), body.artifactName(), body.artifactLocator(), body.sha256(),
                bytesDigest, indexStatuses, tracePhases, verified, observationDetail,
                body.epistemicDisposition(), claimIds, premiseStatus, body.conflicts().size(),
                body.readings().size(), body.limitations(), body.refusalReasons());
    }

    /**
     * The response of a journey and what the journey produced.
     *
     * @param response the response the caller received
     * @param outcome what the journey produced
     */
    public record JourneyResult(Response response, ReportJourneyOutcome outcome,
            List<EvidenceAcquisitionRequest> acquisitionRequests,
            List<AcquisitionEpisode.Outcome> acquisitionOutcomes) {

        /**
         * The result of a journey that produced no acquisition metadata.
         *
         * @param response the response the journey served
         * @param outcome what the journey produced
         */
        public JourneyResult(Response response, ReportJourneyOutcome outcome) {
            this(response, outcome, List.of(), List.of());
        }

        public JourneyResult {
            acquisitionRequests = List.copyOf(
                    acquisitionRequests == null ? List.of() : acquisitionRequests);
            acquisitionOutcomes = List.copyOf(
                    acquisitionOutcomes == null ? List.of() : acquisitionOutcomes);
        }

        /**
         * The outcome of the acquisition the journey disposed of, or null when it disposed of
         * none.
         *
         * @return the outcome, or null
         */
        public AcquisitionEpisode.Outcome acquisitionOutcome() {
            return acquisitionOutcomes.isEmpty() ? null : acquisitionOutcomes.get(0);
        }
    }

    /**
     * Why an offered procedure was not selected.
     *
     * <p>The selector's decision says that a candidate was blocked, and the block is the
     * method's own precondition check. This names what that check found: the evidence the
     * support set carries for THIS question, and the verdict on it. The note is recorded in
     * the journey's plan step and in the response's limitations, so the fallback is
     * auditable from the journey itself and not only from the code.</p>
     *
     * @param offered the methods the request offered
     * @param plan    the plan the kernel made
     * @return the notes, one per procedure that was not selected
     */
    private List<String> fallbackNotes(List<ReportJourneyPlanner.JourneyMethod> offered,
            ReportJourneyPlanner.Plan plan) {
        List<String> notes = new ArrayList<>();
        String selected = plan.method() == null ? "" : plan.method().capability().id();
        for (ReportJourneyPlanner.JourneyMethod method : offered) {
            if (!(method instanceof ReportProcedureMethod procedure)) {
                continue;
            }
            if (procedure.capability().id().equals(selected)) {
                continue;
            }
            SupportAdequacy assessment = procedure.lastAssessment();
            if (assessment == null) {
                // the method was refused for a reason that is not the adequacy's — a
                // presence failure. The reason is still known: the method remembers it.
                String refusal = procedure.lastRefusalReason();
                if (refusal == null || refusal.isBlank()) {
                    continue;
                }
                notes.add("the procedure " + procedure.procedureId() + " was not applicable to "
                        + "this question: " + refusal);
                continue;
            }
            // The note must say WHAT HAPPENED. A procedure that was applicable and simply
            // not selected is NOT "not applicable", and a record that says so would assert
            // something the evidence contradicts — the plan's own reason would then read as
            // an admission of inapplicability in the same breath as "the support set
            // carries the workspace's own evidence".
            notes.add(assessment.applicable()
                    ? "the procedure " + procedure.procedureId() + " was applicable to this "
                            + "question but was not selected: " + assessment.reason()
                    : "the procedure " + procedure.procedureId() + " was not applicable to "
                            + "this question: " + assessment.reason());
            // THE MISSING PREREQUISITE, AS A BOUNDED REQUEST. The refusal says that the
            // scope does not carry the evidence the task needs; the request says WHAT is
            // missing and through WHICH authorised channel it may arrive. A reader who only
            // has the refusal has nothing to do about it.
            EvidenceAcquisitionRequest acquisition = procedure.lastAcquisitionRequest();
            if (acquisition != null) {
                notes.add("the procedure " + procedure.procedureId() + " asked for the evidence "
                        + "this question needs: " + acquisition.summary());
            }
        }
        return notes;
    }

    /**
     * The acquisition episode of every request this journey produced.
     *
     * <p><b>What this does.</b> For each acquisition request the journey produced, it runs
     * the {@link AcquisitionEpisode}: the criterion chooses <b>which</b> evidence to acquire,
     * the <b>existing</b> {@link EvidenceAcquisition#offer} decides whether that evidence may
     * be counted, and the episode writes the four records of the journey down in the order it
     * happened. The disposition is <b>acted upon</b>: a fulfilled acquisition becomes ordinary
     * model data, a conflicting one is <b>held as an unresolved</b> observation and is never
     * accepted. Other refusals create neither an observation case nor an applied revision.</p>
     *
     * <p><b>Why the note is served.</b> A reader of the journey must be able to see what the
     * acquisition did and why, without opening the store: the note names the disposition, the
     * reason and the candidate the criterion chose.</p>
     *
     * @param workspaceId the workspace the journey belongs to
     * @param acquisitions the requests the journey produced
     * @param snapshot the workspace as it is now
     * @param episodeId the episode the journey belongs to
     * @param policy the policy that chooses among the candidate acquisitions
     * @param notes the collector the journey's acquisition notes go into
     */
    private void acquireEvidence(String workspaceId,
            List<EvidenceAcquisitionRequest> acquisitions, KnowledgeSnapshot snapshot,
            String episodeId, InformationGuidedAcquisition.Policy policy,
            List<String> candidateOrder, List<String> notes,
            List<AcquisitionEpisode.Outcome> outcomes) {
        List<String> authorised = acquisitionChannels == null
                ? List.of() : List.copyOf(acquisitionChannels);
        CognitiveStore store = traceStore();
        if (store == null || acquisitions == null || acquisitions.isEmpty()) {
            return;
        }
        String now = workbench.acquisitionRecordedAt();
        for (EvidenceAcquisitionRequest acquisition : acquisitions) {
            AcquisitionEpisode.Outcome outcome;
            try {
                outcome = AcquisitionEpisode.run(workbench, store, snapshot, acquisition,
                        episodeId, now, policy, candidateOrder, authorised);
                outcomes.add(outcome);
            } catch (RuntimeException failure) {
                notes.add("the acquisition of the evidence this question needs did not complete: "
                        + failure.getClass().getSimpleName() + " — " + failure.getMessage());
                continue;
            }
            notes.add("the acquisition of the evidence this question needs chose "
                    + outcome.candidateId() + " and the offer answered "
                    + outcome.disposition() + ": " + outcome.reason()
                    + (outcome.discriminating()
                            ? " the choice separated the competing accounts"
                            : " the choice was a documented tie-break and not a separating one")
                    + " (the criterion predicted " + outcome.predictedDisposition() + ")");
        }
    }

    /**
     * The typed acquisition metadata the offered procedures produced.
     *
     * <p><b>Why this is a collector and not a field.</b> The first version of the journey's
     * acquisition metadata lived in a <b>field of the resource</b> — the last request's
     * offered methods, workspace method objects and all. The resource is long-lived and the
     * methods carry per-request state, so that field was a channel between requests: one
     * journey could read another's methods, and one journey's acquisition request could be
     * handed to the next. The coordinator's acceptance found it. The metadata is now
     * <b>request-local</b>: the journey collects it while it runs and carries it in its
     * result, and the resource keeps nothing.</p>
     *
     * @param acquisitions the collector
     * @param methods the methods this journey offered
     */
    private void collectAcquisitions(List<EvidenceAcquisitionRequest> acquisitions,
            List<ReportJourneyPlanner.JourneyMethod> methods) {
        for (ReportJourneyPlanner.JourneyMethod method : methods) {
            if (!(method instanceof ReportProcedureMethod procedure)) {
                continue;
            }
            EvidenceAcquisitionRequest request = procedure.lastAcquisitionRequest();
            if (request == null) {
                continue;
            }
            boolean already = false;
            for (EvidenceAcquisitionRequest collected : acquisitions) {
                if (collected.requestId().equals(request.requestId())) {
                    already = true;
                    break;
                }
            }
            if (!already) {
                acquisitions.add(request);
            }
        }
    }

    /**
     * The response of a journey that asked the workspace and wrote the report.
     *
     * @param snapshot    the evidence view pinned for this request
     * @param learnedClaims the learned claims available to the request
     * @param result      what the chosen method produced
     * @param written     the writer's own result
     * @param methodNotes reasons that offered procedures were not selected
     * @return the response
     */
    private ReportResponse response(KnowledgeSnapshot snapshot, List<LearnedClaim> learnedClaims,
            ReportJourney.Result result, ArtifactWriter.Result written,
            List<String> methodNotes) {
        Answer answer = result.answer();
        List<EvidenceReference> evidence = new ArrayList<>();
        Map<String, String> sourceTitles = new LinkedHashMap<>();
        for (Source source : answer.sources()) {
            sourceTitles.put(source.id(), source.title());
        }
        if (!snapshot.sourceRevisionSelections().isEmpty()) {
            snapshot.sources().forEach(source -> sourceTitles.putIfAbsent(source.id(), source.title()));
        }
        for (Claim claim : answer.claims()) {
            String sourceId = claim.introducedBySourceId();
            if (!snapshot.sourceRevisionSelections().isEmpty() && !sourceTitles.containsKey(sourceId)) {
                sourceId = null;
            }
            evidence.add(new EvidenceReference(claim.id(), claim.proposition(),
                    String.valueOf(claim.status()), sourceId, sourceTitles.get(sourceId)));
        }

        List<String> limitations = new ArrayList<>(answer.limitations());
        limitations.add("a written report is a record of what the workspace said; it is not "
                + "independent evidence for the propositions it repeats");
        // the LEARNED CLAIMS that contributed are named: a caller that reads the evidence
        // has to be able to tell which of it the retrieval found and which of it the system
        // learned and validated
        for (LearnedClaim learned : learnedClaims) {
            if (answer.claims().stream().anyMatch(claim -> claim.id().equals(learned.claimId()))) {
                limitations.add("the evidence includes the learned claim " + learned.claimId()
                        + ", which the system validated on " + learned.validationCases()
                        + " held-out case(s) against the reference; it is a claim about this "
                        + "workspace, not about the world");
            }
        }
        // the fallback's reason: why a procedure was not applicable to this question, and
        // what the evidence was
        limitations.addAll(methodNotes);
        if (!answer.answered()) {
            limitations.add("the question was not answered; the absence of an answer is the "
                    + "epistemic result, not a defect of the file action");
        }
        List<String> refusals = List.of();
        if (written.disposition() == ArtifactWriter.Disposition.WRITTEN_TRACE_INCOMPLETE) {
            // the artifact IS committed; only its trace line is missing. The caller has to
            // know that the trace is incomplete, because the trace is what a later request
            // replays against.
            refusals = List.of("the report was written, but the trace line that records it "
                    + "could not be appended; the artifact's digest is the record of it");
            limitations.add("the trace of this write is incomplete: the artifact exists and "
                    + "carries the digest below, but the index does not yet name it");
        }

        return new ReportResponse(
                written.actionId(),
                ArtifactAction.NAME,
                ArtifactAction.VERSION,
                written.disposition().name(),
                written.fileName(),
                written.fileName(),
                written.sha256(),
                evidence,
                answer.answered() ? "ANSWERED" : "ABSTAINED",
                "artifact-index:" + written.actionId(),
                limitations,
                refusals,
                premiseStatus(answer, snapshot),
                conflicts(answer),
                readings(answer));
    }

    /**
     * The response of a journey that replayed a retained one.
     *
     * <p>The answer is the one the earlier journey gave, and the artifact is the one that
     * was committed then: the workspace was not asked again, and the file was read from
     * the output root and checked against the digest the trace recorded. The disposition
     * says REPLAYED, because that is what the writer's own rule says about a second
     * write under one identity — one identity, one artifact.</p>
     *
     * @param result   what the replay method produced
     * @param retained what the earlier journey left behind
     * @param written  the writer's own result
     * @return the response
     */
    private ReportResponse replayedResponse(ReportJourney.Retained retained,
            ArtifactWriter.Result written) {
        ReportResponse previous = read(retained.responseJson());
        List<String> limitations = new ArrayList<>(previous.limitations());
        limitations.add("the journey replayed the retained one: the workspace was not asked "
                + "again, and the artifact was read from the output root and checked against "
                + "the digest the trace recorded");
        return new ReportResponse(previous.taskId(), previous.actionName(),
                previous.actionVersion(), written.disposition().name(), written.fileName(),
                written.fileName(), written.sha256(), previous.evidence(),
                previous.epistemicDisposition(), previous.traceReference(), limitations,
                previous.refusalReasons(), previous.premise(), previous.conflicts(),
                previous.readings());
    }

    /**
     * The facts the request establishes about itself.
     *
     * <p>They are the applicability domain of the replay method, and the selector
     * enforces them: a request that does not establish the domain cannot select the
     * replay, and the reference method takes over.</p>
     *
     * @param identity    the action identity
     * @param retained    what the last journey for this identity left behind
     * @param fingerprint the fingerprint of the workspace as it is now
     * @param reportName  the requested report name
     * @return the facts
     */
    /**
     * The workspace's promoted procedures of the report family.
     *
     * <p>A procedure is offered to the kernel only when it is ACTIVE and when it belongs to
     * the family this route serves. The store is the procedure's own durable home, so a
     * procedure that was promoted before a restart is offered again after it.</p>
     *
     * @param workspaceId the workspace the request addresses
     * @return the procedures
     */
    /**
     * The workspace's learned claims.
     *
     * <p>A learned claim is a claim the system validated — its proposition checked to be a
     * span of its source's text, and the reference checked to carry it on held-out questions.
     * The journey may cite one inside its applicability, and the applicability is checked
     * against the workspace as it is now: a claim whose document is gone is a claim about
     * nothing, and it is not offered.</p>
     *
     * @param workspaceId the workspace
     * @return the learned claims
     */
    private List<LearnedClaim> learnedClaimsOf(String workspaceId) {
        CognitiveStore store = traceStore();
        if (store == null) {
            return List.of();
        }
        return new ArrayList<>(store.learnedClaims(workspaceId));
    }

    private List<Procedure> proceduresOf(String workspaceId) {
        CognitiveStore store = traceStore();
        if (store == null) {
            return List.of();
        }
        List<Procedure> procedures = new ArrayList<>();
        for (Procedure procedure : store.procedures(workspaceId)) {
            if (procedure.active() && ReportProcedure.FAMILY.equals(procedure.problemFamily())) {
                procedures.add(procedure);
            }
        }
        return procedures;
    }

    /**
     * The facts the procedures' applicability domains establish.
     *
     * <p>A procedure may be used only inside its verified domain, and its domain is the set
     * of sources its validation covered. The fact is established HERE, against the workspace
     * as it is now: a procedure whose sources are gone is not admissible, and the reference
     * method answers instead.</p>
     *
     * @param procedures the workspace's procedures
     * @param snapshot   the workspace as it is now
     * @return the facts
     */
    private Set<String> procedureFacts(List<Procedure> procedures, KnowledgeSnapshot snapshot) {
        Set<String> facts = new LinkedHashSet<>();
        Set<String> present = snapshot.sources().stream()
                .map(Source::id)
                .collect(java.util.stream.Collectors.toSet());
        for (Procedure procedure : procedures) {
            Set<String> support = ReportProcedure.supportOf(procedure);
            if (!support.isEmpty() && present.containsAll(support)) {
                facts.add(ReportProcedure.supportPresentFact(procedure.id()));
            }
        }
        return facts;
    }

    /**
     * The methods the procedures are offered as.
     *
     * @param procedures the workspace's procedures
     * @return the methods
     */
    private List<ReportJourneyPlanner.JourneyMethod> procedureMethods(String workspaceId,
                                                                         List<Procedure> procedures) {
        List<ReportJourneyPlanner.JourneyMethod> methods = new ArrayList<>();
        CognitiveStore store = traceStore();
        for (Procedure procedure : procedures) {
            // Read this version's calibration on every selection, including
            // after restart. Journey timings are recorded separately.
            Long measuredCost = store == null ? null
                    : store.procedureMeasuredCostNanos(workspaceId, procedure.id(),
                            procedure.version());
            methods.add(new ReportProcedureMethod(procedure, measuredCost));
        }
        return methods;
    }

    private Set<String> journeyFacts(String identity, ReportJourney.Retained retained,
            String fingerprint, String reportName, String question, AbstractionLevel level) {
        Set<String> facts = new LinkedHashSet<>();
        if (retained != null && ReportJourneyMethod.committed(actions.writer(), identity)) {
            facts.add(ReportJourneyMethod.FACT_IDENTITY_COMMITTED);
        }
        if (retained != null && retained.workspaceFingerprint().equals(fingerprint)) {
            facts.add(ReportJourneyMethod.FACT_WORKSPACE_UNCHANGED);
        }
        if (retained != null && retained.fileName().equals(reportName)) {
            facts.add(ReportJourneyMethod.FACT_NAME_UNCHANGED);
        }
        // the retained answer answers one question at one level. The facts are the
        // request's own comparison with the retained record, so the replay is admitted
        // only inside the domain it can state — a different question or a different level
        // is a different request, and the retained answer does not answer it
        if (retained != null && retained.question() != null
                && retained.question().equals(question)) {
            facts.add(ReportJourneyMethod.FACT_QUESTION_UNCHANGED);
        }
        if (retained != null && retained.level() != null
                && retained.level().equals(level.name())) {
            facts.add(ReportJourneyMethod.FACT_LEVEL_UNCHANGED);
        }
        return facts;
    }

    /**
     * The fingerprint of the workspace as it is now.
     *
     * <p>It covers the fields of every claim the workspace holds that can change WHAT the
     * workspace would answer: the claim's identifier, the concept it belongs to, its
     * proposition, its scope, its context, its status and its version. A workspace whose
     * scope or context moved has moved the answer even when the proposition did not, so
     * a journey that read the older one must not be replayed over it.</p>
     *
     * <p>The fields are read one by one rather than through reflection, so that a field
     * added to the claim later cannot silently widen or narrow the fingerprint.</p>
     *
     * @param workspaceId the workspace
     * @return the fingerprint
     */
    private String workspaceFingerprint(String workspaceId) {
        return WorkspaceFingerprint.of(workbench.workspace(workspaceId));
    }

    /**
     * The kernel's store, where the journey's trace is written.
     *
     * <p>It is the store the kernel writes its own cycles into, over the knowledge
     * database the workbench already uses. When it cannot be opened the journey still
     * runs — and the response says that the trace was not kept, because an unkept trace
     * is a fact the caller has to be told.</p>
     *
     * @return the store, or null when it cannot be opened
     */
    private synchronized CognitiveStore traceStore() {
        if (cognitive == null) {
            return null;
        }
        try {
            return cognitive.store();
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    /** A failed batch must not be followed by a successful learning record. */
    private static boolean trace(CognitiveStore store, String episodeId,
            List<CognitiveStore.EventRecord> steps) {
        try {
            ReportJourneyTrace.appendAll(store, episodeId, steps);
            return true;
        } catch (RuntimeException unwritable) {
            return false;
        }
    }

    /**
     * The response, as the retained payload keeps it.
     *
     * @param response the response
     * @return the JSON
     */
    private static String json(ReportResponse response) {
        try {
            return JSON.writeValueAsString(response);
        } catch (IOException e) {
            throw new IllegalStateException("failed to write the response as JSON", e);
        }
    }

    /**
     * The response the retained payload holds.
     *
     * @param payload the JSON
     * @return the response
     */
    private static ReportResponse read(String payload) {
        try {
            return JSON.readValue(payload, ReportResponse.class);
        } catch (IOException e) {
            throw new IllegalStateException("failed to read the retained response", e);
        }
    }

    /**
     * The epistemic status of the question's premise, as the workspace made of it.
     *
     * <p>The claim and source identifiers that refute the premise are named here, because a
     * refusal that does not say WHAT refuted it is a refusal the caller cannot act on.
     *
     * @param answer the answer the workspace gave
     * @return the status, or null when the question asserted no premise
     */
    private PremiseStatus premiseStatus(Answer answer, KnowledgeSnapshot snapshot) {
        PremiseSemantics.Disposition disposition = answer.premise();
        if (disposition == null || disposition.status() == PremiseSemantics.Status.NO_PREMISE) {
            return null;
        }
        List<String> claimIds = new ArrayList<>();
        List<String> sourceIds = new ArrayList<>();
        List<RefutingObservation> observations = new ArrayList<>();
        for (PremiseAssessment.EvidenceRef reference : disposition.evidence()) {
            if (!"CONTRADICTS".equals(reference.relation())) {
                continue;
            }
            Claim canonical = snapshot.claims().stream()
                    .filter(claim -> reference.claimId().equals(claim.id())).findFirst().orElse(null);
            var observation = canonical == null ? java.util.Optional.<SourceObservation>empty()
                    : SourceObservation.resolve(snapshot, canonical, reference.sourceId());
            if (observation.isPresent()) {
                SourceObservation local = observation.get();
                observations.add(new RefutingObservation(reference.claimId(), local.claim().id(),
                        local.support().id(), local.source().id(), local.source().contentHash(),
                        local.support().excerpt(), local.span()));
                claimIds.add(local.claim().id());
                sourceIds.add(local.source().id());
            } else if (snapshot.sourceRevisionSelections().isEmpty() || canonical != null
                    && java.util.Objects.equals(canonical.introducedBySourceId(), reference.sourceId())) {
                claimIds.add(reference.claimId());
                if (reference.sourceId() != null) {
                    sourceIds.add(reference.sourceId());
                }
            }
        }
        return new PremiseStatus(disposition.status().name(), disposition.kind().name(),
                disposition.premise(), disposition.reason(), claimIds, sourceIds, observations);
    }

    /**
     * The conflicts the cited evidence holds, both sides with their provenance.
     *
     * @param answer the answer the workspace gave
     * @return the conflicts
     */
    private List<ConflictReport> conflicts(Answer answer) {
        PremiseSemantics.Disposition disposition = answer.premise();
        if (disposition == null || disposition.conflicts().isEmpty()) {
            return List.of();
        }
        List<ConflictReport> reports = new ArrayList<>();
        for (ClaimConflictDetector.Conflict conflict : disposition.conflicts()) {
            List<ConflictSide> sides = new ArrayList<>();
            for (ClaimConflictDetector.Side side : conflict.sides()) {
                sides.add(new ConflictSide(side.claimId(), side.proposition(), side.sourceId(),
                        side.sourceTitle(),
                        side.sourceLocator() == null ? null : actions.redact(side.sourceLocator()),
                        side.detail()));
            }
            reports.add(new ConflictReport(conflict.reason(), sides));
        }
        return reports;
    }

    /**
     * The readings of a question that admits several, each with its provenance.
     *
     * @param answer the answer the workspace gave
     * @return the readings
     */
    private List<ReadingReport> readings(Answer answer) {
        PremiseSemantics.Disposition disposition = answer.premise();
        if (disposition == null || disposition.readings().isEmpty()) {
            return List.of();
        }
        List<ReadingReport> reports = new ArrayList<>();
        for (PremiseSemantics.Reading reading : disposition.readings()) {
            List<EvidenceReference> evidence = new ArrayList<>();
            for (PremiseAssessment.EvidenceRef reference : reading.evidence()) {
                evidence.add(new EvidenceReference(reference.claimId(), reference.proposition(),
                        reference.claimStatus() == null ? null : reference.claimStatus().name(),
                        reference.sourceId(), reference.sourceTitle()));
            }
            reports.add(new ReadingReport(reading.label(), evidence));
        }
        return reports;
    }

    /**
     * Whether a requested report name is a plain file name.
     *
     * <p>The writer refuses such names too; the route refuses them earlier, so that a
     * traversal attempt is answered as a bad request instead of a write failure.</p>
     */
    private static boolean plainReportName(String name) {
        if (name.isBlank() || name.length() > MAX_REPORT_NAME_LENGTH) {
            return false;
        }
        if (name.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            return false;
        }
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            return false;
        }
        if (name.startsWith(".")) {
            return false;
        }
        return name.endsWith(".md");
    }

    /** The HTTP status a refusal of the writer carries. */
    private static int statusFor(ArtifactWriter.Disposition disposition) {
        return switch (disposition) {
            case REFUSED_IDENTITY, REFUSED_WRITER_CONFLICT -> 409;
            case REFUSED_BUDGET -> HTTP_INSUFFICIENT_STORAGE;
            case REFUSED_OUTSIDE_ROOT, REFUSED_TRAVERSAL, REFUSED_SYMLINK_ESCAPE,
                    REFUSED_UNSUPPORTED_TYPE, REFUSED_TOO_LARGE, REFUSED_INVALID_CONTENT,
                    REFUSED_EMPTY_NAME -> 400;
            case REFUSED_INDEX_CORRUPT, REFUSED_ROOT_REPLACED, REFUSED_WRITE_FAILED -> 500;
            default -> 500;
        };
    }

    /** The level a request asks for. */
    private static AbstractionLevel parseLevel(String raw) {
        if (raw == null || raw.isBlank()) {
            return AbstractionLevel.INTRODUCTORY;
        }
        try {
            return AbstractionLevel.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return AbstractionLevel.INTRODUCTORY;
        }
    }

    /** A refusal, in the shape the route's clients read. */
    private Response refused(int status, String code, String detail) {
        return refused(List.of(), status, code, detail);
    }

    private Response refused(List<String> launchNotes, int status, String code, String detail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", code);
        // the server's filesystem paths are the server's business: a refusal names the
        // file system it refused to write to, and that path does not leave the process
        body.put("detail", actions.redact(detail));
        if (!launchNotes.isEmpty()) body.put("notes", launchNotes);
        return Response.status(status).entity(body).build();
    }

    /**
     * The route's own explanation of a refusal of the bounded action.
     *
     * <p>The writer's reason names the file system it refused to write to; the route
     * states what the refusal MEANS and keeps the path out of the response.</p>
     */
    private String refusalExplanation(ArtifactWriter.Disposition disposition) {
        return switch (disposition) {
            case REFUSED_IDENTITY -> "the report name is already bound to another action "
                    + "identity; one idempotency key names one report";
            case REFUSED_WRITER_CONFLICT -> "another writer holds this output root at this moment";
            case REFUSED_BUDGET -> "the output root's own budget is exhausted";
            case REFUSED_OUTSIDE_ROOT -> "the report name does not address a file inside the "
                    + "authorized root";
            case REFUSED_TRAVERSAL -> "the report name is not a plain file name";
            case REFUSED_SYMLINK_ESCAPE -> "the report name or the trace is a link, and the writer "
                    + "never writes through one";
            case REFUSED_UNSUPPORTED_TYPE -> "the report name must end in .md";
            case REFUSED_TOO_LARGE -> "the report is larger than the writer's bound";
            case REFUSED_INVALID_CONTENT -> "the report's content does not pass the writer's "
                    + "validation";
            case REFUSED_EMPTY_NAME -> "the report name is required";
            case REFUSED_INDEX_CORRUPT -> "the output root's trace is not a readable append-only "
                    + "log, and the writer refuses to act on an unsound trace";
            case REFUSED_ROOT_REPLACED -> "the authorized output root was replaced";
            case REFUSED_WRITE_FAILED -> "the report could not be written";
            default -> "the bounded action refused the write";
        };
    }
}
