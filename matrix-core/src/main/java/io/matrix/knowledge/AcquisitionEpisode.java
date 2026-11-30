package io.matrix.knowledge;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.CognitiveTask;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.report.WorkspaceFingerprint;
import io.matrix.contract.Action;
import io.matrix.knowledge.ClaimWarrant;
import io.matrix.knowledge.DerivationStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / INFORMATION-GUIDED ACQUISITION — the served acquisition episode.
 *
 * <p><b>What this is.</b> The corpus journey asks the workspace for the evidence it is
 * missing, and until this wave the request was <b>reported and never disposed of</b>: the four
 * refusals of {@link EvidenceAcquisition} were dead code on the served path. This class is the
 * episode that <b>disposes</b> of the request, on the served path, and writes down what
 * happened in the order it happened.</p>
 *
 * <h2>The order</h2>
 * <p>Four records, in one durable order, in the <b>existing</b> probe tables:</p>
 * <ol>
 *   <li>the <b>proposal</b> — what would be acquired, why, and what it is expected to show.
 *       It carries the competing accounts, the gain the choice was made on and the
 *       <b>prediction</b>, which is committed before anything is disclosed.</li>
 *   <li>the <b>authorization</b> — the decision whether the acquisition <b>may be attempted
 *       at all</b>. It is made by the <b>same</b> gate the cognitive route uses
 *       ({@link ActiveDiscovery#decide}), against the <b>persisted issued authority</b>, and it
 *       is made <b>before</b> the offer is evaluated.</li>
 *   <li>the <b>execution</b> — the <b>raw actual outcome</b> of the offer: what was offered,
 *       through which channel, what was predicted, what was observed and whether they
 *       disagreed. It says nothing about what became durable.</li>
 *   <li>the <b>revision</b> — what <b>became durable</b>. It exists only after the observation
 *       was committed, and it names the case the acquisition became and what that case may be
 *       believed for.</li>
 * </ol>
 *
 * <h2>The effect</h2>
 * <p>The disposition of the offer <b>changes the workspace's own epistemic record</b>:</p>
 * <ul>
 *   <li>a <b>fulfilled</b> acquisition is recorded as <b>ordinary model data</b> — the evidence
 *       was admitted and it may constrain the model;</li>
 *   <li>a <b>conflicting</b> acquisition is recorded as an <b>unresolved</b> observation: it is
 *       held, it is visible, it is durable and it <b>never</b> constrains the model. A
 *       conflict is <b>not</b> absorbed by counting the evidence;</li>
 *   <li>other refusals create neither an observation case nor an applied revision.</li>
 * </ul>
 *
 * <p>The production store reserves {@code ACCEPTED} and {@code REJECTED} for reviewed cases.
 * A conflicting offer can be retained as {@code UNRESOLVED} pending adjudication.</p>
 *
 * <p>That is the whole effect, and it is a <b>model</b> effect and not a note: a reader of the
 * workspace can see what the acquisition did, and the disposition of the case says whether it
 * may be believed for.</p>
 *
 * <h2>What this class does NOT do</h2>
 * <p>It does not import anything, it does not adjudicate a conflict, and it does not widen a
 * scope. It decides <b>which</b> evidence to offer (through
 * {@link InformationGuidedAcquisition}), asks the <b>existing</b> offer whether that evidence
 * may be counted, and writes down what the answer was.</p>
 */
public final class AcquisitionEpisode {

    /** The origin the issued authority carries. */
    public static final String ORIGIN = "information-guided-acquisition";

    /**
     * The disposition of a request that was ALREADY DISPOSED OF.
     *
     * <p>It is a disposition of its own and not a repeat of the first run's answer: the
     * replay asked nothing, offered nothing and wrote nothing, and the record must say
     * that rather than report an answer the second run did not receive.</p>
     */
    public static final String ALREADY_DISPOSED = "ALREADY_DISPOSED";

    /** The budget the issued authority grants, in milliseconds. */
    public static final long BUDGET_MILLIS = 250L;

    private AcquisitionEpisode() {
    }

    /**
     * What the episode did.
     *
     * @param requestId                the acquisition request the episode answers
     * @param candidateId              the candidate the criterion chose
     * @param rationale                why the criterion chose it
     * @param discriminating           whether the choice was a discriminating one
     * @param expectedInformationGain  the gain the choice was made on, in bits
     * @param predictedDisposition     the disposition predicted BEFORE the outcome was known
     * @param predictedProbability     the forecast the prediction was made from
     * @param disposition              what the offer decided
     * @param reason                   why the offer decided that
     * @param discrepancy              why the prediction and the outcome disagree, or null
     * @param caseId                   the case the acquisition became, or null
     * @param caseDisposition          what the case may be believed for
     * @param accountCount             how many accounts the conflict holds
     * @param proposalSequence         the durable position of the proposal
     * @param authorizationSequence    the durable position of the authorization
     * @param executionSequence        the durable position of the execution
     * @param revisionSequence         the durable position of the revision, or -1 when none
     * @param revisionApplied          whether the observation became durable
     */
    public record Outcome(String requestId, String candidateId, String rationale,
            boolean discriminating, double expectedInformationGain, String predictedDisposition,
            double predictedProbability, String disposition, String reason, String discrepancy,
            String caseId, String caseDisposition, int accountCount, long proposalSequence,
            long authorizationSequence, long executionSequence, long revisionSequence,
            boolean revisionApplied) {

        public Outcome {
            requestId = requestId == null ? "" : requestId;
            candidateId = candidateId == null ? "" : candidateId;
            // THE CASE IS OPTIONAL AND IT IS NEVER NULL. An offer that creates no case —
            // an unauthorised, stale or unverified one — leaves the case id EMPTY, and a
            // reader must not have to distinguish "no case" from "the field is unset".
            caseId = caseId == null ? "" : caseId;
            caseDisposition = caseDisposition == null ? "" : caseDisposition;
            rationale = rationale == null ? "" : rationale;
            predictedDisposition = predictedDisposition == null ? "" : predictedDisposition;
            disposition = disposition == null ? "" : disposition;
            reason = reason == null ? "" : reason;
            caseDisposition = caseDisposition == null ? "" : caseDisposition;
        }

        /** Whether the offer was fulfilled. */
        public boolean fulfilled() {
            return EvidenceAcquisition.FULFILLED.equals(disposition);
        }

        /** Whether the prediction and the outcome disagreed. */
        public boolean discrepancyRecorded() {
            return discrepancy != null && !discrepancy.isBlank();
        }
    }

    /**
     * Runs one acquisition episode.
     *
     * @param workbench the workspace the episode belongs to
     * @param store     the store the episode is recorded in
     * @param view      the workspace as it is now
     * @param request   the request the episode answers
     * @param episodeId the episode the journey belongs to
     * @param now       the instant the episode is recorded at — supplied, never read from a clock
     * @param policy    which policy chooses among the candidates
     * @return what the episode did
     */
    public static Outcome run(KnowledgeWorkbench workbench, CognitiveStore store,
            KnowledgeSnapshot view, EvidenceAcquisitionRequest request, String episodeId,
            String now, InformationGuidedAcquisition.Policy policy) {
        return run(workbench, store, view, request, episodeId, now, policy, List.of());
    }

    /**
     * Runs one acquisition episode, under an order the caller supplied.
     *
     * @param workbench the workspace the episode belongs to
     * @param store     the store the episode is recorded in
     * @param view      the workspace as it is now
     * @param request   the request the episode answers
     * @param episodeId the episode the journey belongs to
     * @param now       the instant the episode is recorded at — supplied, never read from a clock
     * @param policy    which policy chooses among the candidates
     * @param order     the ordered candidate identifiers the caller supplied — the passive
     *                  stream or the instrument's seeded permutation
     * @return what the episode did
     */
    public static Outcome run(KnowledgeWorkbench workbench, CognitiveStore store,
            KnowledgeSnapshot view, EvidenceAcquisitionRequest request, String episodeId,
            String now, InformationGuidedAcquisition.Policy policy, List<String> order) {
        return run(workbench, store, view, request, episodeId, now, policy, order,
                List.of(EvidenceAcquisitionRequest.CHANNEL_LEARNING));
    }

    /**
     * Runs one acquisition episode, under an order the caller supplied and under the
     * operator's list of channels the acquisition is authorised on.
     *
     * @param workbench the workspace the episode belongs to
     * @param store     the store the episode is recorded in
     * @param view      the workspace as it is now
     * @param request   the request the episode answers
     * @param episodeId the episode the journey belongs to
     * @param now       the instant the episode is recorded at — supplied, never read from a clock
     * @param policy    which policy chooses among the candidates
     * @param order     the ordered candidate identifiers the caller supplied
     * @param authorisedChannels the channels the OPERATOR authorised the acquisition on. An
     *                           empty list authorises nothing, and the gate then refuses —
     *                           which is the fail-closed path, and it is reached by
     *                           configuration rather than by a manufactured denial
     * @return what the episode did
     */
    public static Outcome run(KnowledgeWorkbench workbench, CognitiveStore store,
            KnowledgeSnapshot view, EvidenceAcquisitionRequest request, String episodeId,
            String now, InformationGuidedAcquisition.Policy policy, List<String> order,
            List<String> authorisedChannels) {
        if (request == null) {
            return new Outcome("", "", "there was no request to answer", false, 0.0, "", 0.0,
                    "NO_REQUEST", "there was no request to answer", null, null, "", 0, -1, -1, -1,
                    -1, false);
        }
        if (store == null) {
            // WITHOUT A STORE THERE IS NOWHERE TO RECORD THE EPISODE, and an acquisition
            // that cannot be recorded cannot be audited. The episode refuses rather than
            // acquires into a record that does not exist.
            return new Outcome(request.requestId(), "",
                    "there is no store to record the acquisition in, so nothing was acquired",
                    false, 0.0, "", 0.0, "NO_STORE",
                    "there is no store to record the acquisition in", null, null, "", 0, -1, -1,
                    -1, -1, false);
        }
        InformationGuidedAcquisition.Policy rule = policy == null
                ? InformationGuidedAcquisition.Policy.SYSTEM_SELECTED : policy;
        List<String> supplied = order == null ? List.of() : order;
        // ── THE IDEMPOTENT REPLAY ─────────────────────────────────────────────────
        //
        // A request that has already been disposed of is NOT disposed of again. The
        // journey's writer is idempotent on the request's identity, and the acquisition
        // must be idempotent with it: a replayed request issues NO new authority, writes NO
        // new probe record and commits NO second observation. The recorded outcome of the
        // first run is the outcome of the replay.
        for (ActiveDiscovery.Execution recorded : store == null
                ? List.<ActiveDiscovery.Execution>of()
                : store.probeExecutions(request.workspaceId())) {
            if (request.requestId().equals(recorded.experimentId())) {
                // THE REPLAY'S DISPOSITION IS ITS OWN. It is NOT the first run's
                // disposition dressed up as a new answer: nothing was asked, nothing was
                // offered and nothing became durable, and the record says exactly that.
                return new Outcome(request.requestId(), recorded.assignmentKey(),
                        "the request was already disposed of (execution " + recorded.id()
                                + "); the replay asked nothing, offered nothing and issued no "
                                + "authority, and it wrote nothing",
                        false, 0.0, recorded.predictedLamp() == null ? "" : recorded.predictedLamp(),
                        0.0, ALREADY_DISPOSED,
                        "the request was already disposed of", recorded.discrepancy(), null, "",
                        0, -1, -1, -1, -1, false);
            }
        }
        if (rule == InformationGuidedAcquisition.Policy.SEEDED_RANDOM && supplied.isEmpty()) {
            // THE ARM COULD NOT RUN. That is reported as the arm's result — NOT EXERCISED —
            // and it is not reported as a score of zero.
            return new Outcome(request.requestId(), "", "the seeded-random arm needs the order "
                    + "the evaluation instrument drew, and none was supplied", false, 0.0, "",
                    0.0, "NOT_EXERCISED", "the seeded-random arm needs the order the evaluation "
                    + "instrument drew, and none was supplied", null, null, "", 0, -1, -1, -1, -1,
                    false);
        }
        // ── THE FRESH CURRENT STATE ──────────────────────────────────────────────
        //
        // The binding the authorization is checked against must be the CURRENT state of the
        // workspace, not a snapshot handed in from outside. The episode therefore reads the
        // workspace again, and every binding it records is derived from THAT reading.
        KnowledgeSnapshot current = view;
        if (workbench != null) {
            try {
                current = workbench.workspace(request.workspaceId());
            } catch (RuntimeException absent) {
                current = view;
            }
        }
        InformationGuidedAcquisition.Conflict conflict =
                InformationGuidedAcquisition.relevantConflict(current, request);
        List<InformationGuidedAcquisition.Account> accounts = conflict == null
                ? List.of()
                : conflict.accounts();
        List<InformationGuidedAcquisition.Candidate> candidates =
                InformationGuidedAcquisition.candidatesOf(current, conflict, request.channel());
        // THE REQUEST'S OWN EVIDENCE IS A CANDIDATE TOO.
        //
        // The candidates the conflict offers are the claims that bear on the contest, and a
        // claim that bears on the contest is not necessarily the claim the request asked for.
        // The offer answers a REQUEST, and the offer refuses an evidence that carries none of
        // the request's requirements — so a pool that held only the contest's claims would
        // make the refusal the answer to every question, and the criterion's choice would
        // never be about anything the request wanted.
        //
        // The pool is therefore the union: what the contest offers and what the request names.
        // The union is deduplicated by candidate identifier, so a claim that is both is
        // weighed once.
        for (InformationGuidedAcquisition.Candidate candidate :
                requirementCandidates(current, request)) {
            boolean known = false;
            for (InformationGuidedAcquisition.Candidate present : candidates) {
                if (present.candidateId().equals(candidate.candidateId())) {
                    known = true;
                    break;
                }
            }
            if (!known) {
                candidates.add(candidate);
            }
        }
        candidates.sort((left, right) -> left.candidateId().compareTo(right.candidateId()));
        InformationGuidedAcquisition.Choice choice =
                InformationGuidedAcquisition.select(rule, accounts, candidates, supplied);
        if (choice == null) {
            return new Outcome(request.requestId(), "", "the workspace offers no candidate "
                    + "evidence for this request", false, 0.0, "", 0.0, "NO_CANDIDATE",
                    "the workspace offers no candidate evidence for this request", null, null, "",
                    accounts.size(), -1, -1, -1, -1, false);
        }
        InformationGuidedAcquisition.Candidate chosen = chosen(candidates, choice);
        // ── THE PREDICTION, committed before anything is disclosed ─────────────────
        double forecast = InformationGuidedAcquisition.predictedFulfilmentProbability(accounts,
                chosen);
        String predicted = InformationGuidedAcquisition.predictedDisposition(forecast);
        // ── THE STATE BINDING — of the CURRENT state ─────────────────────────────
        long binding = stateBinding(current);
        // ── THE PROPOSAL — durable, first ────────────────────────────────────────
        long proposalSequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
        store.recordProbeProposal(new ActiveDiscovery.Proposal(
                "prp-" + episodeId + "-" + request.requestId(), proposalSequence, episodeId,
                request.workspaceId(), InformationGuidedAcquisition.ENVIRONMENT_CORPUS,
                request.requestId(), chosen.candidateId(), binding,
                choice.expectedInformationGain(), choice.rationaleKind(), choice.rationale(),
                accountIds(accounts), accounts.size(),
                // CRJ-01 / WORLD-MODEL-REVISION — the corpus journey reasons over claims, not
                // over a versioned world model, so it names no model and no version.
                "", "",
                chosen.candidateId(), predicted, null,
                chosen.refutesAccountIds(), chosen.supportsAccountIds().size(),
                chosen.refutesAccountIds().size(), request.requestId(), predicted, null,
                chosen.refutesAccountIds(), request.requestId(), now));
        // ── THE AUTHORIZATION — the same gate, before the offer is evaluated ────
        String taskId = "tsk-acquire-" + episodeId;
        String actionId = "act-acquire-" + episodeId;
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, request.requestId());
        parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, chosen.candidateId());
        parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(binding));
        Action candidate = new Action(actionId, Action.KIND_OBSERVE,
                InformationGuidedAcquisition.ENVIRONMENT_CORPUS, parameters, null, null,
                BUDGET_MILLIS, null).authorisedBy(taskId,
                        InformationGuidedAcquisition.PERMISSION_ACQUIRE);
        CognitiveTask grant = new CognitiveTask(taskId, request.workspaceId(), ORIGIN,
                "the request " + request.requestId() + " asks for the evidence the workspace is "
                        + "missing, and the criterion chose the candidate that separates the "
                        + "competing accounts",
                "the evidence the question needs is admitted to the model",
                "one bounded acquisition of the evidence the request names",
                "the acquisition is fulfilled, refused or stopped",
                "the acquisition is fulfilled or refused",
                "the offer of the evidence is disposed of",
                grantedCapabilities(request, authorisedChannels), BUDGET_MILLIS,
                CognitiveTask.STATUS_OPEN, now, null);
        store.recordTask(grant);
        store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, request.workspaceId(),
                InformationGuidedAcquisition.ENVIRONMENT_CORPUS, request.requestId(),
                chosen.candidateId(), binding, actionId,
                InformationGuidedAcquisition.PERMISSION_ACQUIRE, now));
        CognitiveTask recordedGrant = store.task(request.workspaceId(), taskId);
        ActiveDiscovery.Authority recordedBinding =
                store.probeAuthority(request.workspaceId(), taskId);
        ActiveDiscovery.Decision decision = ActiveDiscovery.decide(candidate, recordedGrant,
                recordedBinding, request.workspaceId(),
                InformationGuidedAcquisition.ENVIRONMENT_CORPUS, request.requestId(),
                chosen.candidateId(), binding,
                InformationGuidedAcquisition.PERMISSION_ACQUIRE, Action.KIND_OBSERVE);
        long authorizationSequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
        store.recordProbeAuthorization(new ActiveDiscovery.Authorization(
                "aut-" + episodeId + "-" + request.requestId(), authorizationSequence, episodeId,
                request.workspaceId(), InformationGuidedAcquisition.ENVIRONMENT_CORPUS,
                request.requestId(), chosen.candidateId(), binding, binding, actionId,
                Action.KIND_OBSERVE, taskId,
                InformationGuidedAcquisition.PERMISSION_ACQUIRE,
                recordedGrant == null ? "" : recordedGrant.status(),
                recordedGrant == null ? List.of() : recordedGrant.allowedActions(),
                decision.code(), decision.detail(), now));
        // ── THE FAIL-ONCE POINT ──────────────────────────────────────────────────
        //
        // The authorization was refused, so the acquisition does NOT happen: the candidate's
        // evidence is NOT looked up, the offer is NOT evaluated, NO observation is committed
        // and NO revision is written. The world was not asked and nothing became durable
        // except the record that says so — a NOT_EXECUTED execution and the authorization
        // that refused it.
        if (!decision.allowed()) {
            long refusedSequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
            store.recordProbeExecution(new ActiveDiscovery.Execution(
                    "exe-" + episodeId + "-" + request.requestId(), refusedSequence, episodeId,
                    request.workspaceId(), InformationGuidedAcquisition.ENVIRONMENT_CORPUS,
                    request.requestId(), chosen.candidateId(),
                    ActiveDiscovery.Execution.NOT_EXECUTED, null, null, predicted, null,
                    chosen.refutesAccountIds(), decision.detail(), accounts.size(),
                    "aut-" + episodeId + "-" + request.requestId(), request.requestId(), now));
            store.closeTask(request.workspaceId(), taskId, CognitiveTask.STATUS_COMPLETED, now);
            return new Outcome(request.requestId(), chosen.candidateId(),
                    "the acquisition was NOT authorised, so no evidence was looked up, no offer "
                            + "was evaluated and nothing became durable",
                    choice.discriminating(), choice.expectedInformationGain(), predicted,
                    forecast, "NOT_EXECUTED",
                    "the authorization refused the acquisition: " + decision.detail(),
                    null, null, "", accounts.size(), proposalSequence, authorizationSequence,
                    refusedSequence, -1, false);
        }
        // ── THE OFFER — the existing decision function, and nothing else ────────
        //
        // The evidence OFFERED is the requirement the request names, and the offer decides
        // whether it may be counted. A requirement the workspace does NOT hold is still
        // OFFERED — with the requirement's own proposition — so that the offer can refuse it
        // as UNVERIFIED, which is the truthful answer: a claim the workspace does not hold
        // cannot stand as evidence of what the workspace knows. The episode does not judge
        // it; it offers it and lets the offer answer.
        List<Claim> offered = claimsOf(current, chosen.claimIds(), chosen.canonicalKey(), now);
        EvidenceAcquisition.Fulfilment fulfilment = EvidenceAcquisition.offer(request,
                request.channel(), offered, view);
        // THE RAW RECORD ALWAYS NAMES THE ANSWER. The field is the free text of the
        // execution, and a reader of the durable record must be able to see WHICH
        // disposition the offer reached — a discrepancy alone would name it only when the
        // criterion and the offer disagreed.
        String discrepancy = fulfilment.disposition().equals(predicted)
                ? "the offer answered " + fulfilment.disposition()
                : "the criterion predicted " + predicted + " and the offer answered "
                        + fulfilment.disposition();
        // ── THE EXECUTION — the raw actual outcome, nothing about durability ────
        long executionSequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
        store.recordProbeExecution(new ActiveDiscovery.Execution(
                "exe-" + episodeId + "-" + request.requestId(), executionSequence, episodeId,
                request.workspaceId(), InformationGuidedAcquisition.ENVIRONMENT_CORPUS,
                request.requestId(), chosen.candidateId(), ActiveDiscovery.Execution.EXECUTED,
                null, fulfilment.fulfilled(), predicted, null, chosen.refutesAccountIds(),
                discrepancy, accounts.size(), "aut-" + episodeId + "-" + request.requestId(),
                request.requestId(), now));
        // ── THE REVISION — only after the observation was committed ─────────────
        String caseId = "acq-" + episodeId + "-" + request.requestId();
        ObservationDisposition disposition = dispositionOf(fulfilment.disposition());
        String reason = fulfilment.reason();
        boolean admitted = false;
        boolean held = false;
        // THE ARM WITH THE REVISION SWITCHED OFF.
        //
        // The acquisition is authorised and offered exactly as it is under the
        // system-selected arm — the arm differs in ONE thing only, and it is this — but the
        // observation is not applied to the workspace's own model, so nothing becomes durable
        // and the later task cannot benefit from what was acquired. The execution is still
        // written: the offer happened, and the record says so.
        boolean applyRevision =
                rule != InformationGuidedAcquisition.Policy.SYSTEM_SELECTED_NO_REVISION;
        // ── WHAT BECOMES DURABLE — and what does NOT ─────────────────────────────
        //
        // ONLY A FULFILLED OFFER IS AN APPLIED REVISION. The evidence was admitted, and it
        // may constrain the model.
        //
        // A CONFLICTING offer is RETAINED AS AN ATTRIBUTED UNRESOLVED CASE — it is kept, it
        // is visible, it is durable and it constrains NOTHING — and it is kept SEPARATE from
        // the applied revision: there is no applied revision for a conflicting offer.
        //
        // The OTHER REFUSALS CREATE NOTHING. An unauthorised, stale or unverified offer
        // leaves no observation at all: it would be evidence the workspace never accepted,
        // and a case that constrains nothing but is still in the record is a case a reader
        // can mistake for evidence.
        if (applyRevision && workbench != null && !offered.isEmpty()) {
            if (EvidenceAcquisition.FULFILLED.equals(fulfilment.disposition())) {
                workbench.recordObservation(request.workspaceId(), offered.get(0).id(),
                        "the acquisition of the evidence the request " + request.requestId()
                                + " asked for: " + fulfilment.reason(),
                        "the request " + request.requestId() + " offered " + offered.size()
                                + " claim(s) through " + request.channel(),
                        false, caseId, ObservationDisposition.ELIGIBLE, reason, episodeId,
                        request.requestId());
                admitted = true;
            } else if (EvidenceAcquisition.REFUSED_CONFLICTING.equals(fulfilment.disposition())) {
                workbench.recordObservation(request.workspaceId(), offered.get(0).id(),
                        "the acquisition of the evidence the request " + request.requestId()
                                + " asked for was REFUSED as conflicting and is HELD: "
                                + fulfilment.reason(),
                        "the request " + request.requestId() + " offered " + offered.size()
                                + " claim(s) through " + request.channel(),
                        true, caseId, ObservationDisposition.UNRESOLVED, reason, episodeId,
                        request.requestId());
                held = true;
            }
        }
        long revisionSequence = -1L;
        if (admitted) {
            revisionSequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
            store.recordProbeRevision(new ActiveDiscovery.Revision(
                    "rev-" + episodeId + "-" + request.requestId(), revisionSequence, episodeId,
                    request.workspaceId(), "exe-" + episodeId + "-" + request.requestId(),
                    InformationGuidedAcquisition.ENVIRONMENT_CORPUS, request.requestId(),
                    chosen.candidateId(), caseId,
                    accounts.isEmpty() ? 0 : accounts.size(),
                    fulfilment.fulfilled() ? "the acquisition was fulfilled and the evidence is "
                            + "ordinary model data" : null,
                    disposition.name(), now));
        }
        store.closeTask(request.workspaceId(), taskId, CognitiveTask.STATUS_COMPLETED, now);
        return new Outcome(request.requestId(), chosen.candidateId(), choice.rationale(),
                choice.discriminating(), choice.expectedInformationGain(), predicted, forecast,
                fulfilment.disposition(), reason, discrepancy,
                admitted || held ? caseId : null,
                admitted ? ObservationDisposition.ELIGIBLE.name()
                        : (held ? ObservationDisposition.UNRESOLVED.name() : ""),
                accounts.size(), proposalSequence, authorizationSequence,
                executionSequence, revisionSequence, admitted);
    }

    /**
     * The capabilities the grant carries — the acquisition's capability, and ONLY when the
     * operator authorised the acquisition on the request's channel.
     *
     * <p><b>Why the grant does not simply assert what it needs.</b> A grant that grants
     * itself the capability it requires makes the gate a tautology: the decision can never
     * be anything but "allowed", and a gate that cannot refuse is not a gate. The operator's
     * channel list is the real authority, and the request's channel is what it is checked
     * against — so an operator who did not authorise the channel produces a REAL denial
     * through the served path.</p>
     *
     * @param request            the request
     * @param authorisedChannels the channels the operator authorised
     * @return the capabilities the grant carries
     */
    private static List<String> grantedCapabilities(EvidenceAcquisitionRequest request,
            List<String> authorisedChannels) {
        if (request == null || authorisedChannels == null) {
            return List.of();
        }
        String channel = request.channel();
        for (String authorised : authorisedChannels) {
            if (authorised != null && authorised.equals(channel)) {
                return List.of(InformationGuidedAcquisition.PERMISSION_ACQUIRE);
            }
        }
        return List.of();
    }

    /**
     * The candidates the request's own requirements offer, when the workspace holds no conflict
     * about the request.
     *
     * @param view    the workspace as it is now
     * @param request the request
     * @return the candidates, in the canonical order
     */
    private static List<InformationGuidedAcquisition.Candidate> requirementCandidates(
            KnowledgeSnapshot view, EvidenceAcquisitionRequest request) {
        List<InformationGuidedAcquisition.Candidate> candidates = new ArrayList<>();
        if (view == null) {
            return candidates;
        }
        for (EvidenceRequirement requirement : request.missing()) {
            boolean held = false;
            for (Claim claim : view.claims()) {
                if (!claim.id().equals(requirement.claimId())) {
                    continue;
                }
                held = true;
                String sourceId = claim.introducedBySourceId();
                candidates.add(new InformationGuidedAcquisition.Candidate(
                        "candidate-" + claim.id(), claim.proposition(), request.question(),
                        List.of(), List.of(),
                        List.of(claim.id()), sourceId == null ? List.of() : List.of(sourceId), 1,
                        1, request.channel(), InformationGuidedAcquisition.PERMISSION_ACQUIRE,
                        "the claim " + claim.id() + " is the requirement the request names"));
            }
            if (!held) {
                // ── THE REQUIREMENT THE WORKSPACE DOES NOT HOLD ──────────────────────
                //
                // A request may name a requirement the workspace does not hold — that is what
                // an OBSERVATION is for. The candidate is then built from the requirement
                // itself, and the OFFER decides: a claim the workspace does not hold cannot
                // stand as evidence of what the workspace knows, and the offer refuses it as
                // UNVERIFIED. The episode offers it; it does not judge it.
                candidates.add(new InformationGuidedAcquisition.Candidate(
                        "candidate-" + requirement.claimId(), requirement.proposition(),
                        request.question(), List.of(), List.of(),
                        List.of(requirement.claimId()), List.of(), 1, 1, request.channel(),
                        InformationGuidedAcquisition.PERMISSION_ACQUIRE,
                        "the requirement " + requirement.claimId() + " is the requirement the "
                                + "request names, and the workspace does not hold it"));
            }
        }
        candidates.sort((left, right) -> left.candidateId().compareTo(right.candidateId()));
        return candidates;
    }

    /**
     * The candidate the choice names.
     *
     * @param candidates the candidates
     * @param choice     the choice
     * @return the candidate
     */
    private static InformationGuidedAcquisition.Candidate chosen(
            List<InformationGuidedAcquisition.Candidate> candidates,
            InformationGuidedAcquisition.Choice choice) {
        for (InformationGuidedAcquisition.Candidate candidate : candidates) {
            if (candidate.candidateId().equals(choice.candidateId())) {
                return candidate;
            }
        }
        return candidates.get(0);
    }

    /**
     * The identifiers of the accounts.
     *
     * @param accounts the accounts
     * @return their identifiers
     */
    private static List<String> accountIds(List<InformationGuidedAcquisition.Account> accounts) {
        List<String> ids = new ArrayList<>();
        for (InformationGuidedAcquisition.Account account : accounts) {
            ids.add(account.accountId());
        }
        return ids;
    }

    /**
     * The claims of the workspace that a candidate names.
     *
     * @param view     the workspace as it is now
     * @param claimIds the claims' identifiers
     * @return the claims
     */
    private static List<Claim> claimsOf(KnowledgeSnapshot view, List<String> claimIds,
            String proposition, String now) {
        List<Claim> claims = new ArrayList<>();
        for (String claimId : claimIds) {
            Claim held = null;
            if (view != null) {
                for (Claim claim : view.claims()) {
                    if (claim.id().equals(claimId)) {
                        held = claim;
                        break;
                    }
                }
            }
            if (held != null) {
                claims.add(held);
                continue;
            }
            // THE REQUIREMENT THE WORKSPACE DOES NOT HOLD. It is offered with the
            // proposition the request named and with no source of the workspace's, and the
            // offer refuses it as UNVERIFIED — which is the truthful answer and the one the
            // request's own kind demands.
            if (proposition != null && !proposition.isBlank()) {
                claims.add(new Claim(claimId,
                        view == null ? "" : view.workspaceId(), "unheld-requirement",
                        proposition, null, null, ClaimStatus.SUPPORTED, 0.0, 1, null,
                        "the request's own requirement", "none", ClaimWarrant.NONE,
                        DerivationStatus.NOT_DERIVED, now, now));
            }
        }
        return claims;
    }

    /**
     * The disposition a refused or fulfilled offer leaves its case in.
     *
     * <p><b>Why a refusal leaves the case UNRESOLVED and not REJECTED.</b> The production
     * state machine says that a case cannot be <b>born</b> ACCEPTED or REJECTED: those two
     * states say that a <b>review</b> happened, and the writing of an observation is not a
     * review. The store enforces that rule, and it enforced it against this class the first
     * time the class ran: a refused acquisition raised
     * {@code ObservationConflictException} and the episode died before it could write its
     * revision.</p>
     *
     * <p>The rule is right and the episode has to live inside it. A refusal is not a
     * judgement about the evidence — nobody reviewed it and nobody decided it was false — so
     * it cannot be a REJECTED case. It is an acquisition that did not become model data, and
     * the state that says exactly that is {@link ObservationDisposition#UNRESOLVED}: the case is
     * visible, durable and it <b>never</b> constrains the model until somebody reviews it.
     * That is the conservative default the disposition itself declares, and it is the state
     * a contradiction lives in — so a refusal and a conflict are held the same way, which is
     * the honest reading: neither of them is model data.</p>
     *
     * <p>What tells the refusals apart is not the disposition but the <b>reason</b> the offer
     * gave and the <b>raw execution record</b> that carries the offer's own disposition, and
     * both of those are durable.</p>
     *
     * @param disposition the offer's disposition
     * @return the disposition
     */
    static ObservationDisposition dispositionOf(String disposition) {
        if (EvidenceAcquisition.FULFILLED.equals(disposition)) {
            return ObservationDisposition.ELIGIBLE;
        }
        if (EvidenceAcquisition.REFUSED_CONFLICTING.equals(disposition)) {
            return ObservationDisposition.UNRESOLVED;
        }
        // THE OTHER REFUSALS GET NO CASE AT ALL. An unauthorised, stale or unverified offer
        // creates nothing: it is evidence the workspace never accepted, and a case that
        // constrains nothing yet still stands in the record is a case a reader can mistake
        // for evidence.
        return null;
    }

    /**
     * The binding the authority is issued against.
     *
     * <p><b>What this is.</b> The corpus route has no world-state revision counter, so the
     * state a grant is bound to is the <b>workspace's own fingerprint</b>, and the binding is
     * a stable digest of it. A grant does not outlive the state it was made for: a workspace
     * that changed after the grant was issued no longer matches the digest, and the gate
     * refuses the stale grant. The digest is a <b>binding</b> and not a revision counter, and it
     * is read as such.</p>
     *
     * @param view the workspace as it is now
     * @return the binding
     */
    static long stateBinding(KnowledgeSnapshot view) {
        String fingerprint = WorkspaceFingerprint.of(view, null);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(fingerprint.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int index = 0; index < 8; index++) {
                hex.append(String.format("%02x", bytes[index]));
            }
            return Long.parseUnsignedLong(hex.toString(), 16);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required and is present", impossible);
        }
    }
}
