package io.matrix.cognitive;

import io.matrix.cognitive.microworld.Experiment;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.contract.Action;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * CRJ-01 / ACTIVE-DISCOVERY — the authorization of a probe, and the durable record of the
 * journey that a probe is part of.
 *
 * <p><b>What this is for.</b> The micro-world's {@link io.matrix.cognitive.microworld.MicroWorldEnvironment#probe}
 * performs an experiment with <b>no permission check at all</b>: the session proposes an
 * assignment and the world is asked, and nothing between the two asks whether the system was
 * allowed to. The prior milestone named this as the integration gap <b>M1</b>
 * ({@code docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md} §6.5) and named a second
 * one next to it: <b>M2</b>, the proposal and its rationale are held in the session and are
 * nowhere in the durable episode record, so a reader cannot check afterwards <em>which</em>
 * assignment the system chose and <em>why</em>.</p>
 *
 * <p><b>What this class does NOT do.</b> It does not build an environment, it does not run a
 * probe, it does not own a store and it does not invent a permission. It uses the contracts the
 * product already has: an {@link Action} names what is to be done and under whose authority
 * ({@link Action#authorisedBy(String, String)}), a {@link CognitiveTask} carries the allow-list
 * that says what its bearer may do, and the {@link CognitiveStore} keeps the record. The gate
 * below is the missing check between them — the one the {@link Action} contract already
 * promises (<em>"It is checked before the action runs, not after"</em>) and that no production
 * path performed.</p>
 *
 * <h2>The three refusals</h2>
 * <p>The gate refuses for three different reasons, and the reasons are different failures with
 * different repairs, so they are not merged into one:</p>
 * <ul>
 *   <li><b>{@link #REFUSED_UNAUTHORIZED}</b> — there is no authority, the authority was never
 *       recorded, it is not open, or its allow-list does not permit the probe. <b>The repair is
 *       a decision</b>: the system was not permitted to ask.</li>
 *   <li><b>{@link #REFUSED_MISMATCHED}</b> — the authority exists and permits the probe, but it
 *       binds a <em>different</em> environment, experiment or assignment than the one the probe
 *       is about. <b>The repair is to bind the right one</b>: an authority for one experiment
 *       does not carry another.</li>
 *   <li><b>{@link #REFUSED_STALE}</b> — the authority was issued against a state of the world
 *       that the world has left behind. <b>The repair is to issue a fresh one</b>: a grant does
 *       not outlive the state it was made for.</li>
 * </ul>
 *
 * <p><b>What the gate does NOT refuse, and why.</b> It does not refuse a probe of an
 * assignment that has already been observed. The served path re-probes an assignment on
 * purpose in one case — a confirmation the regulation asked for — and a refusal there would
 * turn a deliberate measurement into a dead end. The protection against a REPLAY is elsewhere
 * and it is stronger: the case id is derived from the observation's CONTENT, so a second
 * observation of the same assignment under the same conditions is the SAME case with another
 * occurrence and not a new observation, and a repeated request under the same idempotency key
 * is answered from the record without doing any work.</p>
 *
 * <h2>What a refusal guarantees</h2>
 * <p>A refusal is decided <b>before</b> the environment is touched. The world is never asked,
 * no observation is produced, and the durable record of the episode says that the execution was
 * skipped. That is the property the preregistration's falsifier <b>F6</b> measures: the
 * environment's own probe counter must not advance across a refusal.</p>
 */
public final class ActiveDiscovery {

    /** The probe is permitted. */
    public static final String ALLOWED = "ALLOWED";

    /**
     * The name of the durable sequence counter the probe journey's records share.
     *
     * <p><b>Why it is named here and not in the kernel.</b> The corpus route writes into the
     * <b>same</b> five tables and the <b>same</b> counter, so that the durable order of a
     * corpus acquisition episode and the durable order of a micro-world probe episode are
     * proved by the same mechanism. A second counter would have been a second order, and a
     * second order is a second thing to prove.</p>
     */
    public static final String SEQUENCE = "cognitive.probe";

    /** There is no authority, or the authority does not permit the probe. */
    public static final String REFUSED_UNAUTHORIZED = "REFUSED_UNAUTHORIZED";

    /** The authority binds a different environment, experiment or assignment. */
    public static final String REFUSED_MISMATCHED = "REFUSED_MISMATCHED";

    /** The authority was issued against a state the world has left behind. */
    public static final String REFUSED_STALE = "REFUSED_STALE";

    /**
     * The permission a probe needs.
     *
     * <p>It is the action's own kind: the {@link CognitiveTask} allow-list names the actions it
     * permits, and a probe is permitted by the entry {@code PROBE}. The allow-list is an
     * allow-list and not a description — an action that is not named in it is not authorised.</p>
     *
     * <p><b>It is NOT the same permission as the investigation task's.</b> The cognitive
     * kernel's investigation task carries {@code "probe-microworld"} — the permission of a
     * task that is allowed to investigate — and this one is {@code "PROBE"}, the
     * <em>kind</em> of action the authority was issued for. Two names for two different
     * things; a reader who takes them for one thing is reading a permission that does not
     * exist.</p>
     */
    public static final String PERMISSION_PROBE = Action.KIND_PROBE;

    /** The parameter of an action that names the experiment the probe is part of. */
    public static final String PARAMETER_EXPERIMENT = "experimentId";

    /** The parameter of an action that names the assignment the probe tries. */
    public static final String PARAMETER_ASSIGNMENT = "assignmentKey";

    /** The parameter of an action that names the state revision the probe was issued against. */
    public static final String PARAMETER_STATE_REVISION = "stateRevision";

    /**
     * The rationale rests on the EXPECTED INFORMATION GAIN of the assignment.
     *
     * <p>The measure the micro-world itself computes: the expected fraction of the surviving
     * hypotheses that one probe of the assignment would eliminate.</p>
     */
    public static final String RATIONALE_INFORMATION_GAIN = "INFORMATION_GAIN";

    /**
     * The rationale rests on the DISCRIMINATION — how evenly the survivors split.
     *
     * <p>The measure the micro-world does not compute and this wave does not add: it is
     * recorded so that a reader can see that the second measure is degenerate on this world
     * rather than being unable to tell which measure the rationale used.</p>
     */
    public static final String RATIONALE_DISCRIMINATION = "DISCRIMINATION";

    private ActiveDiscovery() {
    }

    /**
     * The gate's answer: whether the probe may run, and why not.
     *
     * @param allowed whether the probe may run
     * @param code    the decision's name
     * @param detail  why, in words a reader can act on
     */
    public record Decision(boolean allowed, String code, String detail) {

        public Decision {
            code = code == null ? "" : code;
            detail = detail == null ? "" : detail;
        }

        /** The probe is permitted. */
        public static Decision open() {
            return new Decision(true, ALLOWED, "the probe is authorised for this environment, "
                    + "experiment, assignment and state revision");
        }

        /** The probe is refused, with the reason. */
        public static Decision closed(String code, String detail) {
            return new Decision(false, code, detail);
        }
    }

    /**
     * The issuer of an authority for a probe.
     *
     * <p><b>The authority does not come from the caller.</b> A request that carried its own
     * permission would be a caller widening its own permission, which is the failure the
     * product's own capability contract exists to make impossible
     * ({@code io.matrix.contract.bridge.BridgeCapability}). The issuer is therefore part of the
     * serving wiring, and it decides what the system is permitted to ask — the request only
     * says what it wants answered.</p>
     */
    public interface Issuer {

        /**
         * Issues the authority for one probe, and records it durably.
         *
         * @param store         the store the authority is recorded in
         * @param episodeId     the episode the probe belongs to
         * @param now           the instant the authority is issued at
         * @param experiment    the experiment the probe is part of
         * @param assignment    the assignment the probe tries
         * @param stateRevision the revision of the world state the authority is issued against
         * @return the authorised action
         */
        Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                     WorldInput assignment, long stateRevision);
    }

    /**
     * The issuer the micro-world's served path uses.
     *
     * <p>It issues <b>one bounded authority per episode</b>, whose allow-list names the probe and
     * nothing else, and it records that authority before the probe is attempted — so an
     * authority that was never recorded is an authority that was never issued, and the gate can
     * refuse it.</p>
     */
    public static final class MicroWorldIssuer implements Issuer {

        /** The origin the issued authority carries. */
        public static final String ORIGIN = "active-discovery";

        private final String workspaceId;
        private final long budgetMillis;

        /**
         * @param workspaceId  the workspace the authority belongs to
         * @param budgetMillis the budget the authority grants
         */
        public MicroWorldIssuer(String workspaceId, long budgetMillis) {
            this.workspaceId = Objects.requireNonNull(workspaceId, "workspaceId");
            this.budgetMillis = budgetMillis;
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now, Experiment experiment,
                            WorldInput assignment, long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            CognitiveTask authority = new CognitiveTask(taskId, workspaceId, ORIGIN,
                    "the surviving hypotheses do not settle the assignment, and the experiment "
                            + "proposes one that separates them",
                    "keep the model consistent with the evidence it has collected",
                    "one bounded probe inside the bound environment",
                    "one bounded probe inside the bound environment",
                    "the probe is executed, refused or stopped",
                    "the wall-clock budget is exhausted",
                    List.of(PERMISSION_PROBE), budgetMillis, CognitiveTask.STATUS_OPEN, now, null);
            store.recordTask(authority);
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            String actionId = "act-probe-" + episodeId;
            // The ISSUED authority is written down here, before the probe is attempted. The
            // gate reads this back and compares it with the probe it is about to run; the
            // Action the issuer returns is only the candidate, and a candidate is not
            // evidence of what it was permitted to do.
            store.recordProbeAuthority(new Authority(taskId, workspaceId, environmentId(),
                    experiment.id(), assignment.key(), stateRevision, actionId, PERMISSION_PROBE,
                    now));
            return Action.probe(actionId, environmentId(), parameters, budgetMillis)
                    .authorisedBy(taskId, PERMISSION_PROBE);
        }

        /**
         * The environment this issuer binds its authorities to.
         *
         * @return the environment id
         */
        public static String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    /**
     * The ISSUED authority: what the issuer bound the permission to.
     *
     * <p><b>This is the record the gate trusts, and the trust is the point.</b> The
     * {@link Action} the issuer returns is a <em>candidate</em>: it describes itself, and a
     * record that describes itself is not evidence. The issuer therefore writes down, in the
     * store, what the permission is actually bound to — the workspace, the environment, the
     * experiment, the assignment, the state revision, the action and the capability — and the
     * gate reads <b>that</b> back and compares it with the probe it is about to run. The
     * candidate's own fields are then checked against the issued authority, so a candidate that
     * describes itself differently from the authority that was issued for it is refused.</p>
     *
     * <p><b>Why the grant alone is not enough.</b> The {@link CognitiveTask} is the permission:
     * it says who may do what, in which workspace, and while it is open. It does not say
     * <em>which</em> experiment, <em>which</em> assignment and <em>which</em> state revision
     * the permission was granted for — and a permission that does not bind those is a
     * permission to do anything the kind allows, which is exactly the permission the gate
     * exists to refuse.</p>
     *
     * @param authorityId         the identity of the authority — the task it was issued as
     * @param workspaceId         the workspace the authority belongs to
     * @param environmentId       the environment the authority is bound to
     * @param experimentId        the experiment the authority is bound to
     * @param assignmentKey       the assignment the authority is bound to
     * @param boundStateRevision  the revision of the world state the authority was issued against
     * @param actionId            the identity of the action the authority was issued for
     * @param capability          the capability the authority grants
     * @param issuedAt            the instant the authority was issued at
     */
    public record Authority(String authorityId, String workspaceId, String environmentId,
                            String experimentId, String assignmentKey, long boundStateRevision,
                            String actionId, String capability, String issuedAt) {

        public Authority {
            authorityId = authorityId == null ? "" : authorityId;
            workspaceId = workspaceId == null ? "" : workspaceId;
            environmentId = environmentId == null ? "" : environmentId;
            experimentId = experimentId == null ? "" : experimentId;
            assignmentKey = assignmentKey == null ? "" : assignmentKey;
            actionId = actionId == null ? "" : actionId;
            capability = capability == null ? "" : capability;
            issuedAt = issuedAt == null ? "" : issuedAt;
        }
    }

    /**
     * Decides whether a probe may run.
     *
     * <p><b>The order of the checks is the order of the failures.</b> An absent authority is
     * reported as absent, not as a mismatch: a reader who is told "the authority binds a
     * different assignment" when there is no authority at all is being told about a problem the
     * reader does not have.</p>
     *
     * @param action                   the action the probe would be
     * @param recordedAuthority        the authority the store holds under the action's
     *                                 {@code authorisedBy}, or null when it holds none
     * @param environmentId            the environment the probe would act on
     * @param experimentId             the experiment the probe is part of
     * @param assignmentKey            the assignment the probe would try
     * @param currentStateRevision     the revision of the world state now
     * @return the decision
     */
    public static Decision decide(Action action, CognitiveTask recordedAuthority,
                                  Authority recordedBinding, String expectedWorkspace,
                                  String environmentId, String experimentId, String assignmentKey,
                                  long currentStateRevision) {
        return decide(action, recordedAuthority, recordedBinding, expectedWorkspace,
                environmentId, experimentId, assignmentKey, currentStateRevision, PERMISSION_PROBE,
                Action.KIND_PROBE);
    }

    /**
     * Decides whether an action of a given kind and capability may run.
     *
     * <p><b>Why the kind and the capability are parameters.</b> The gate is <b>one</b> gate, and
     * a second gate for a second kind of action would be a second permission check — the thing
     * this class exists to prevent. The probe's own permission is the default, and a route that
     * acquires evidence rather than probing a world states <b>which</b> permission it needs;
     * everything else about the decision is unchanged and is decided by the same code.</p>
     *
     * @param action                   the action that would be
     * @param recordedAuthority        the authority the store holds under the action's
     *                                 {@code authorisedBy}, or null when it holds none
     * @param recordedBinding          the binding the store holds, or null when it holds none
     * @param expectedWorkspace        the workspace the action would happen in
     * @param environmentId            the environment the action would act on
     * @param experimentId             the experiment the action is part of
     * @param assignmentKey            the assignment the action would try
     * @param currentStateRevision     the revision of the state now
     * @param requiredCapability       the capability the action needs
     * @param requiredKind             the kind of action the authority was issued for
     * @return the decision
     */
    public static Decision decide(Action action, CognitiveTask recordedAuthority,
                                  Authority recordedBinding, String expectedWorkspace,
                                  String environmentId, String experimentId, String assignmentKey,
                                  long currentStateRevision, String requiredCapability,
                                  String requiredKind) {
        if (action == null) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "there is no authority for this probe: nothing was issued for it");
        }
        if (recordedAuthority == null) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + action.authorisedBy() + " is not recorded in the workspace; "
                            + "an authority that was never recorded was never issued, and the "
                            + "probe is not permitted");
        }
        if (recordedBinding == null) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + recordedAuthority.id() + " is recorded but binds nothing; "
                            + "a permission that names no experiment, assignment and state "
                            + "revision is a permission to do anything its kind allows, and that "
                            + "is not a permission");
        }
        if (!requiredKind.equals(action.kind())) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the action is a " + action.kind() + " and not a "
                            + requiredKind + "; the authority was issued for that kind of "
                            + "action and permits no other kind of action");
        }
        if (action.authorisedBy() == null || action.authorisedBy().isBlank()) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the action names no authority; a probe without an authority is not permitted");
        }
        if (!action.authorisedBy().equals(recordedAuthority.id())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the authority " + recordedAuthority.id() + " does not authorise the action "
                            + "which names " + action.authorisedBy());
        }
        if (!recordedBinding.authorityId().equals(recordedAuthority.id())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the binding " + recordedBinding.authorityId() + " does not belong to the "
                            + "authority " + recordedAuthority.id() + " it was read under");
        }
        if (!CognitiveTask.STATUS_OPEN.equals(recordedAuthority.status())) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + recordedAuthority.id() + " is "
                            + recordedAuthority.status() + " and not open; a closed authority "
                            + "permits nothing");
        }
        // ── THE WORKSPACE ───────────────────────────────────────────────────────────
        // A permission of ANOTHER workspace is not a permission here. The task is the grant
        // and it carries its workspace; the binding carries the workspace the issuer was
        // working in; the request carries the workspace the probe would happen in. All three
        // must be the same one.
        if (!Objects.equals(expectedWorkspace, recordedAuthority.workspaceId())) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + recordedAuthority.id() + " belongs to the workspace "
                            + recordedAuthority.workspaceId() + " and not to "
                            + expectedWorkspace + "; a permission of another workspace is not a "
                            + "permission here");
        }
        if (!Objects.equals(expectedWorkspace, recordedBinding.workspaceId())) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + recordedBinding.authorityId() + " was issued for the "
                            + "workspace " + recordedBinding.workspaceId() + " and not for "
                            + expectedWorkspace);
        }
        if (!Objects.equals(recordedAuthority.workspaceId(), recordedBinding.workspaceId())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the authority " + recordedAuthority.id() + " belongs to the workspace "
                            + recordedAuthority.workspaceId() + " and the binding issued under "
                            + "it names the workspace " + recordedBinding.workspaceId());
        }
        // ── THE CAPABILITY ─────────────────────────────────────────────────────────
        // The probe's permission is ONE name. A capability that merely happens to be in the
        // grant's allow-list is not the probe's permission: the gate asks for the permission
        // the probe needs and nothing else may satisfy it.
        String capability = action.requiredCapability();
        if (capability == null || capability.isBlank()) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the action names no capability; the permission a probe needs cannot be "
                            + "assumed");
        }
        if (!requiredCapability.equals(capability)) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the action needs the capability " + capability + " and the action's "
                            + "permission is " + requiredCapability + "; the gate does not accept "
                            + "another capability under this authority");
        }
        if (!requiredCapability.equals(recordedBinding.capability())) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + recordedBinding.authorityId() + " grants the capability "
                            + recordedBinding.capability() + " and not " + requiredCapability);
        }
        if (!recordedAuthority.allowedActions().contains(requiredCapability)) {
            return Decision.closed(REFUSED_UNAUTHORIZED,
                    "the authority " + recordedAuthority.id() + " permits "
                            + String.join(", ", recordedAuthority.allowedActions())
                            + " and the action needs " + requiredCapability
                            + "; an action that is not named in the allow-list is not authorised");
        }
        // ── THE ISSUED BINDING ─────────────────────────────────────────────────────
        // Everything below is read from the ISSUED authority, not from the candidate's own
        // description of itself.
        if (!Objects.equals(recordedBinding.actionId(), action.id())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the authority " + recordedBinding.authorityId() + " was issued for the "
                            + "action " + recordedBinding.actionId() + " and the probe would be "
                            + "the action " + action.id());
        }
        if (!Objects.equals(recordedBinding.environmentId(), environmentId)) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the authority binds the environment " + recordedBinding.environmentId()
                            + " and the probe would act on " + environmentId
                            + "; an authority for one environment does not carry another");
        }
        if (!Objects.equals(recordedBinding.experimentId(), experimentId)) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the authority binds the experiment " + recordedBinding.experimentId()
                            + " and the probe is part of " + experimentId
                            + "; an authority for one experiment does not carry another");
        }
        if (!Objects.equals(recordedBinding.assignmentKey(), assignmentKey)) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the authority binds the assignment " + recordedBinding.assignmentKey()
                            + " and the probe would try " + assignmentKey
                            + "; an authority for one assignment does not carry another");
        }
        if (recordedBinding.boundStateRevision() != currentStateRevision) {
            return Decision.closed(REFUSED_STALE,
                    "the authority was issued against the state revision "
                            + recordedBinding.boundStateRevision()
                            + " and the world state is now at revision " + currentStateRevision
                            + "; a grant does not outlive the state it was made for");
        }
        // ── THE CANDIDATE MAY NOT DESCRIBE ITSELF DIFFERENTLY ──────────────────────
        // The issued binding is the truth. A candidate that says something else about
        // itself than the authority issued for it says is refused, whatever it says.
        if (!Objects.equals(action.target(), recordedBinding.environmentId())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the action names the environment " + action.target() + " and the authority "
                            + "issued for it binds " + recordedBinding.environmentId());
        }
        if (!Objects.equals(action.parameters().get(PARAMETER_EXPERIMENT),
                recordedBinding.experimentId())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the action names the experiment " + action.parameters().get(PARAMETER_EXPERIMENT)
                            + " and the authority issued for it binds "
                            + recordedBinding.experimentId());
        }
        if (!Objects.equals(action.parameters().get(PARAMETER_ASSIGNMENT),
                recordedBinding.assignmentKey())) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the action names the assignment " + action.parameters().get(PARAMETER_ASSIGNMENT)
                            + " and the authority issued for it binds "
                            + recordedBinding.assignmentKey());
        }
        String bound = String.valueOf(action.parameters().get(PARAMETER_STATE_REVISION));
        if (!bound.equals(Long.toString(recordedBinding.boundStateRevision()))) {
            return Decision.closed(REFUSED_MISMATCHED,
                    "the action names the state revision " + bound + " and the authority issued "
                            + "for it binds " + recordedBinding.boundStateRevision());
        }
        return Decision.open();
    }

    // ── the durable record ───────────────────────────────────────────────────

    /**
     * What the system proposed, before anything was probed.
     *
     * <p>This is the record gap <b>M2</b> names: the proposal and its rationale were held in
     * the session and were nowhere in the durable episode record, so a reader could not check
     * afterwards which assignment the system chose and why. The record carries the proposal,
     * the rationale, the model the proposal was made against and <b>both</b> prior
     * predictions — the forecast for the assignment the probe will try and the forecast for
     * the assignment the caller asked about — each with the assignment it is about.</p>
     *
     * <p><b>Why the two predictions are kept apart.</b> They are two different questions: "what
     * do you believe about the assignment I asked about" and "what do you believe about the
     * assignment you are about to probe". On the fourth step of the journey they are two
     * different assignments, and a record that carried one value under one name would make a
     * reader guess which is which. The names say which is which, and each carries its own
     * assignment key.</p>
     *
     * <p><b>Why the record is written BEFORE the probe.</b> The proposal's durable position
     * is lower than the execution's, and the prediction it carries is the prediction the
     * outcome is later compared with. The order of the journey is therefore read from the
     * persisted record and not from the order in which the code happened to run — which is
     * what makes falsifier <b>F3</b> (the prediction was explicit and prior) a falsifier and
     * not a claim.</p>
     *
     * @param id                      the identity of the proposal
     * @param sequence                the durable position of the proposal
     * @param episodeId               the episode the proposal belongs to
     * @param workspaceId             the workspace the proposal belongs to
     * @param environmentId           the environment the proposal was made against
     * @param experimentId            the identity of the proposed experiment
     * @param assignmentKey           the assignment the proposal names
     * @param stateRevision           the revision of the world state the proposal was made against
     * @param expectedInformationGain the gain the proposal expected, as the session computed it
     * @param rationaleKind           which measure the rationale rests on
     * @param rationale               the rationale the proposal carried
     * @param priorSurvivingHypothesisIds the hypotheses that survived before the probe
     * @param priorSurvivingCount     how many survived before the probe
     * @param modelId                  the identity of the model the proposal was computed from,
     *                                or the empty string when no versioned model is in force
     * @param modelVersion             the version of that model, or the empty string
     * @param probedPredictionAssignmentKey the assignment the probe's own prediction is about
     * @param probedPredictionValue   what the model predicted for the probed assignment, or null
     * @param probedPredictionUnanimous whether that prediction was unanimous, or null
     * @param probedDisagreeingHypothesisIds the hypotheses that disagreed with that prediction
     * @param probedSplitTrue          how many survivors predict TRUE at the probed assignment
     * @param probedSplitFalse         how many survivors predict FALSE at the probed assignment
     * @param requestedPredictionAssignmentKey the assignment the caller's prediction is about
     * @param requestedPredictionValue what the model predicted for the requested assignment,
     *                                or null when it predicted nothing
     * @param requestedPredictionUnanimous whether that prediction was unanimous, or null
     * @param requestedDisagreeingHypothesisIds the hypotheses that disagreed with that prediction
     * @param signalId                the request the proposal was made for
     * @param recordedAt              the instant the proposal was recorded
     */
    public record Proposal(String id, long sequence, String episodeId, String workspaceId,
                           String environmentId, String experimentId, String assignmentKey,
                           long stateRevision, double expectedInformationGain, String rationaleKind,
                           String rationale,
                           List<String> priorSurvivingHypothesisIds, int priorSurvivingCount,
                           String modelId, String modelVersion,
                           String probedPredictionAssignmentKey, String probedPredictionValue,
                           Boolean probedPredictionUnanimous,
                           List<String> probedDisagreeingHypothesisIds,
                           int probedSplitTrue, int probedSplitFalse,
                           String requestedPredictionAssignmentKey,
                           String requestedPredictionValue, Boolean requestedPredictionUnanimous,
                           List<String> requestedDisagreeingHypothesisIds, String signalId,
                           String recordedAt) {

        public Proposal {
            priorSurvivingHypothesisIds =
                    List.copyOf(priorSurvivingHypothesisIds == null ? List.of()
                            : priorSurvivingHypothesisIds);
            probedDisagreeingHypothesisIds =
                    List.copyOf(probedDisagreeingHypothesisIds == null ? List.of()
                            : probedDisagreeingHypothesisIds);
            requestedDisagreeingHypothesisIds =
                    List.copyOf(requestedDisagreeingHypothesisIds == null ? List.of()
                            : requestedDisagreeingHypothesisIds);
            rationale = rationale == null ? "" : rationale;
            rationaleKind = rationaleKind == null ? "" : rationaleKind;
            modelId = modelId == null ? "" : modelId;
            modelVersion = modelVersion == null ? "" : modelVersion;
        }

        /**
         * Whether the two measures of purposiveness are DEGENERATE on this step.
         *
         * <p><b>What "degenerate" means here.</b> The information gain is the same for every
         * candidate assignment, and the survivors split exactly evenly on the assignment that
         * was chosen. A metric that cannot rank the candidates cannot CHOOSE, and a split
         * that is always even cannot DISCRIMINATE between two hypotheses of different
         * plausibility. On such a world "purposeful" is a documented tie-break and not a
         * discriminating choice, and the record says so rather than letting the reader
         * infer a discrimination the world does not contain.</p>
         *
         * @return true when the gain is the maximum and the split is even
         */
        public boolean purposivenessIsDegenerate() {
            return probedSplitTrue == probedSplitFalse
                    && probedSplitTrue + probedSplitFalse == priorSurvivingCount;
        }
    }

    /**
     * The decision about a probe: whether it was permitted, and under which authority.
     *
     * @param id                    the identity of the decision
     * @param sequence              the durable position of the decision
     * @param episodeId             the episode the decision belongs to
     * @param workspaceId           the workspace the decision belongs to
     * @param environmentId         the environment the probe would act on
     * @param experimentId          the experiment the probe is part of
     * @param assignmentKey         the assignment the probe would try
     * @param boundStateRevision    the revision the authority was issued against
     * @param currentStateRevision  the revision of the world state at the gate
     * @param actionId              the identity of the action the probe would be
     * @param actionKind            the kind of that action
     * @param authorisedBy          the authority the action names
     * @param requiredCapability    the capability the action needs
     * @param authorityStatus       the status of the recorded authority
     * @param authorityAllowedActions the allow-list of the recorded authority
     * @param decision              the decision's name
     * @param detail                why, in words a reader can act on
     * @param recordedAt            the instant the decision was recorded
     */
    public record Authorization(String id, long sequence, String episodeId, String workspaceId,
                                String environmentId, String experimentId, String assignmentKey,
                                long boundStateRevision, long currentStateRevision, String actionId,
                                String actionKind, String authorisedBy, String requiredCapability,
                                String authorityStatus, List<String> authorityAllowedActions,
                                String decision, String detail, String recordedAt) {

        public Authorization {
            authorityAllowedActions = List.copyOf(authorityAllowedActions == null ? List.of()
                    : authorityAllowedActions);
            decision = decision == null ? "" : decision;
            detail = detail == null ? "" : detail;
        }

        /** Whether the probe was permitted. */
        public boolean permitted() {
            return ALLOWED.equals(decision);
        }
    }

    /**
     * What happened to the probe — the RAW ACTUAL OBSERVATION.
     *
     * <p><b>The prediction and the observation are two different fields and they never become
     * one.</b> The predicted value is what the model said before the outcome was known; the
     * observed value is what the world answered. A record that carried only one of them could
     * be read either way, and the difference between a forecast and a fact is the whole
     * subject of this journey.</p>
     *
     * <p><b>What this record deliberately does NOT carry.</b> It carries no case, no
     * post-observation survivor count and no settled rule. It is written the moment the world
     * answers, and at that moment none of those three is true: the observation has not been
     * committed, and a row that claimed a committed case and a narrowed model would be
     * claiming something that may never happen. The durable applied revision is a
     * <b>separate</b> record — {@link Revision} — and it exists only once the observation was
     * committed.</p>
     *
     * <p><b>What is never rolled back.</b> The world was asked and the world answered: that is
     * a fact about the world and it stays in this record whatever happens to the commit that
     * follows it. A failure after the probe does not erase the answer, and this wave does not
     * claim that it does.</p>
     *
     * @param id                    the identity of the execution
     * @param sequence              the durable position of the execution
     * @param episodeId             the episode the execution belongs to
     * @param workspaceId           the workspace the execution belongs to
     * @param environmentId         the environment that was probed
     * @param experimentId          the experiment the probe was part of
     * @param assignmentKey         the assignment that was probed
     * @param status                {@link #EXECUTED}, {@link #NOT_EXECUTED} or {@link #FAILED}
     * @param observationId         the identity of the observation, or null when none was produced
     * @param observedLamp          what the world answered, or null when it was not asked
     * @param predictedLamp         what the model predicted BEFORE the outcome was known
     * @param predictionUnanimous   whether that prediction was unanimous, or null
     * @param predictedDisagreeingHypothesisIds the hypotheses that disagreed with that
     *                               prediction — the disagreement is named, not merely counted
     * @param discrepancy           why the prediction and the outcome disagree, or null
     * @param priorSurvivingCount   how many hypotheses survived before the observation
     * @param authorizationId       the decision that permitted the probe
     * @param signalId              the request the probe was made for
     * @param recordedAt            the instant the execution was recorded
     */
    public record Execution(String id, long sequence, String episodeId, String workspaceId,
                            String environmentId, String experimentId, String assignmentKey,
                            String status, String observationId, Boolean observedLamp,
                            String predictedLamp, Boolean predictionUnanimous,
                            List<String> predictedDisagreeingHypothesisIds, String discrepancy,
                            int priorSurvivingCount, String authorizationId, String signalId,
                            String recordedAt) {

        /** The probe ran and the world answered. */
        public static final String EXECUTED = "EXECUTED";

        /** The probe was refused or skipped: the world was not asked. */
        public static final String NOT_EXECUTED = "NOT_EXECUTED";

        /** The probe was attempted and failed: the world was asked and did not answer. */
        public static final String FAILED = "FAILED";

        public Execution {
            status = status == null ? "" : status;
            predictedDisagreeingHypothesisIds = List.copyOf(
                    predictedDisagreeingHypothesisIds == null ? List.of()
                            : predictedDisagreeingHypothesisIds);
            discrepancy = discrepancy == null ? null : discrepancy;
        }

        /** Whether the world was actually asked. */
        public boolean executed() {
            return EXECUTED.equals(status);
        }
    }

    /**
     * The DURABLE APPLIED REVISION — what the observation became.
     *
     * <p><b>This record exists only after the observation was committed.</b> Its presence is
     * the evidence that the commit happened, and its absence is the evidence that it did
     * not. That is the whole reason it is separate from the
     * {@link Execution}: the execution is written the moment the world answers, and it says
     * nothing about what became durable, because at that moment nothing has.</p>
     *
     * <p>The case id, the survivor count after the observation and the rule the model settled
     * on are the three facts that only exist once the observation is committed. A reader who
     * wants to know whether the model was really revised looks HERE and not at the
     * execution.</p>
     *
     * @param id                    the identity of the revision
     * @param sequence              the durable position of the revision
     * @param episodeId             the episode the revision belongs to
     * @param workspaceId           the workspace the revision belongs to
     * @param executionId           the execution this revision answers
     * @param environmentId         the environment that was probed
     * @param experimentId          the experiment the probe was part of
     * @param assignmentKey         the assignment that was probed
     * @param caseId                the durable case the observation became
     * @param postSurvivingCount    how many hypotheses survived after the observation
     * @param settledStatement      the rule the model settled on, or null when it has not settled
     * @param disposition           what the observation may be believed for
     * @param recordedAt            the instant the revision was recorded
     */
    public record Revision(String id, long sequence, String episodeId, String workspaceId,
                            String executionId, String environmentId, String experimentId,
                            String assignmentKey, String caseId, int postSurvivingCount,
                            String settledStatement, String disposition, String recordedAt) {

        public Revision {
            settledStatement = settledStatement == null ? null : settledStatement;
            disposition = disposition == null ? "" : disposition;
        }
    }
}
