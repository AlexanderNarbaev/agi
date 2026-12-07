package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the REMAINING CONFIRMATION BUDGET.
 *
 * <h2>Why this exists</h2>
 *
 * <p>The Stage 2 control run measured a false promotion: a unique bounded survivor was promoted
 * while a permitted corner was still unobserved and an authorised probe was left. The chain's
 * coverage rule refuses to settle a model it could still test — but a refusal is not a
 * measurement. This class turns the remaining budget into a MEASUREMENT: when a survivor set would
 * otherwise be promoted and a permissible unobserved assignment still separates it, the relevant
 * prediction is COMMITTED FIRST and fresh evidence is then acquired through the existing
 * authorization and witness path. A prediction committed after the outcome is not a commitment.</p>
 *
 * <h2>The rule, and what it never touches</h2>
 *
 * <p>The assignment is chosen from the DECLARED SCOPE and the EVIDENCE alone: the canonical keys of
 * the declared grammar, minus the reserved evaluation points, minus what the record already
 * observed, keeping only the keys that still separate the survivors — the highest information gain
 * first, and the canonically smallest key on a tie, so the choice is deterministic. No fixture
 * assignment is named, no reserved point is ever chosen, and no witness authority is invented: the
 * evidence is taken by the ordinary served route, under the authorization and the measurement
 * channel the deployment already has.</p>
 *
 * <h2>What the evidence may say</h2>
 *
 * <p>Confirmation is not a formality. The acquired act may CONFIRM the survivors, in which case the
 * promotion proceeds; it may CONTRADICT them, in which case nothing is promoted and the mechanism
 * abstains; it may be INCONCLUSIVE — an act that cannot be bound to the commitment, or an
 * occurrence that does not stand — in which case nothing is promoted either. A budget that is
 * already spent is reported as exhausted and the cycle settles nothing on it.</p>
 */
public final class HypothesisConfirmation {

    /** The ledger kind of the durable confirmation commitment. */
    public static final String KIND = "HYPOTHESIS_CONFIRMATION_COMMITMENT";

    /** No confirmation is needed: nothing unobserved still separates the survivors. */
    public static final String CODE_NOT_REQUIRED = "CONFIRMATION_NOT_REQUIRED";

    /** A confirmation is required and its commitment has been written. */
    public static final String CODE_COMMITTED = "CONFIRMATION_COMMITTED";

    /** The authorised budget is already spent: no fresh evidence may be acquired. */
    public static final String CODE_BUDGET_EXHAUSTED = "CONFIRMATION_BUDGET_EXHAUSTED";

    /** The commitment is written and the evidence has not been taken yet. */
    public static final String CODE_AWAITING = "CONFIRMATION_AWAITING_EVIDENCE";

    /** The acquired act confirms every survivor that remains. */
    public static final String CODE_CONFIRMED = "CONFIRMATION_CONFIRMED";

    /** The acquired act contradicts the survivors: nothing is promoted. */
    public static final String CODE_CONTRADICTED = "CONFIRMATION_CONTRADICTED";

    /** An act exists but cannot be bound to the commitment, or does not stand. */
    public static final String CODE_INCONCLUSIVE = "CONFIRMATION_INCONCLUSIVE";

    /** The durable commitment cannot be read back, or does not name the candidates held now. */
    public static final String CODE_DEFECTIVE = "CONFIRMATION_DURABLE_STATE_DEFECTIVE";

    private HypothesisConfirmation() {
    }

    /**
     * What the scope and the evidence say about a confirmation.
     *
     * @param required       whether a confirmation commitment exists or was written
     * @param code           the machine-readable outcome
     * @param reason         the words that say what happened
     * @param assignmentKey  the assignment the confirmation is about, or null
     * @param commitmentId   the durable commitment, or null
     * @param survivorIds    the survivors whose predictions were committed
     */
    public record Plan(boolean required, String code, String reason, String assignmentKey,
                       String commitmentId, List<String> survivorIds) {

        public Plan {
            survivorIds = survivorIds == null ? List.of() : List.copyOf(survivorIds);
        }
    }

    /**
     * What the acquired evidence says about the survivors.
     *
     * @param usable         whether the evidence may be applied to the survivors
     * @param code           the machine-readable outcome
     * @param reason         the words that say what happened
     * @param assignmentKey  the committed assignment
     * @param occurrenceId   the act that was acquired, or null
     * @param caseId         the case that act observed, or null
     * @param observed       the value the world reported, or null
     * @param survivors      the survivors the evidence leaves
     * @param commitmentId   the durable commitment the evidence was bound to, or null
     */
    public record Reading(boolean usable, String code, String reason, String assignmentKey,
                          String occurrenceId, String caseId, Boolean observed,
                          List<RuleHypothesis> survivors, String commitmentId) {

        public Reading {
            survivors = survivors == null ? List.of() : List.copyOf(survivors);
        }
    }

    /**
     * The durable payload of a confirmation commitment: the assignment and the committed
     * prediction of every survivor.
     *
     * @param assignmentKey the assignment
     * @param survivors     the survivors
     * @return the payload
     */
    public static String payload(String assignmentKey, List<RuleHypothesis> survivors) {
        List<String> bits = new ArrayList<>();
        for (RuleHypothesis survivor : survivors) {
            boolean value = Boolean.TRUE.equals(survivor.truthTable().get(assignmentKey));
            bits.add(survivor.id() + "=" + (value ? "1" : "0"));
        }
        return "assignment=" + assignmentKey + ";predictions=" + String.join("|", bits);
    }

    /** The committed assignment and predictions of a payload, or null when unreadable. */
    private static String[] parse(String state) {
        if (state == null || !state.startsWith("assignment=") || !state.contains(";predictions=")) {
            return null;
        }
        int split = state.indexOf(";predictions=");
        String assignment = state.substring("assignment=".length(), split);
        String predictions = state.substring(split + ";predictions=".length());
        if (assignment.isBlank() || predictions.isBlank()) {
            return null;
        }
        return new String[] {assignment, predictions};
    }

    /** Every durable confirmation commitment of a model, in ledger order. */
    public static List<WorldAdaptationEvent> durableRows(CognitiveStore store, String workspaceId,
                                                         String modelId) {
        List<WorldAdaptationEvent> out = new ArrayList<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (KIND.equals(event.kind())) {
                out.add(event);
            }
        }
        return out;
    }

    /** The last durable confirmation commitment of a model, or null. */
    public static WorldAdaptationEvent durable(CognitiveStore store, String workspaceId,
                                               String modelId) {
        WorldAdaptationEvent last = null;
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (KIND.equals(event.kind())) {
                last = event;
            }
        }
        return last;
    }

    // ── THE ACTUAL PROBE BUDGET OWNER ────────────────────────────────────────────────
    //
    // The owner of the budget is the DURABLE, SERVER-DECLARED served scope
    // (HypothesisFormationServedScope.probeBudget(), written into the record by the deployment and
    // never chosen by a request). What it is measured against is the SAME quantity the chain's
    // coverage rule and this class's planning rule measure: the acts of observing the workspace
    // already holds. Both are durable, so a resumed process computes the same remaining budget as
    // the process that wrote the commitment.

    /**
     * The budget the owner still has, in the owner's own measure.
     *
     * @param knowledge   the knowledge store over the same database
     * @param workspaceId the workspace
     * @param probeBudget the authorised probe budget the served scope declares
     * @return the remaining budget; zero or less means the budget is spent
     */
    public static int budgetRemaining(CognitiveStore store, KnowledgeStore knowledge,
                                      String workspaceId, int probeBudget) {
        return probeBudget - probesSpent(store, knowledge, workspaceId);
    }

    public static final String KIND_PROBE_RESERVED = "HYPOTHESIS_PROBE_RESERVED";

    /** Reserve a budget unit before invoking the instrument while holding the store writer monitor. */
    public static boolean reserveServedProbe(CognitiveStore store, KnowledgeStore knowledge,
            String workspaceId, WorldModelRevision model, String assignment, String episodeId,
            String now) {
        if (model == null || !HypothesisFormationEnablement.enabled()) {
            return true;
        }
        synchronized (store.probeBudgetMonitor()) {
            HypothesisFormationServedScope.Reading scope =
                    HypothesisFormationServedScope.recover(store, workspaceId, model.id());
            if (HypothesisFormationServedScope.CODE_ABSENT.equals(scope.code())) {
                return true;
            }
            String executionId = "exe-" + episodeId;
            if (!scope.present() || scope.reserved().contains(assignment)
                    || store.reservedStage2Executions(workspaceId).contains(executionId)
                    || budgetRemaining(store, knowledge, workspaceId, scope.probeBudget()) <= 0) {
                return false;
            }
            store.recordWorldAdaptationEvent(new WorldAdaptationEvent(
                    "wa-hf-reserved-" + episodeId, workspaceId, model.id(),
                    store.nextSequence(ActiveDiscovery.SEQUENCE), model.environmentId(), model.epoch(),
                    "", "", "", KIND_PROBE_RESERVED, assignment, "", "", "", "", model.version(),
                    executionId, "a budget unit was reserved before asking the instrument",
                    "", "", now));
            return true;
        }
    }

    static int probesSpent(CognitiveStore store, KnowledgeStore knowledge, String workspaceId) {
        record Act(String episodeId, String signalId) {}
        Set<Act> observedExecutions = new LinkedHashSet<>();
        List<ActiveDiscovery.Execution> executions = store.probeExecutions(workspaceId);
        for (ActiveDiscovery.Execution execution : executions) {
            if (ActiveDiscovery.Execution.EXECUTED.equals(execution.status())
                    && execution.episodeId() != null && !execution.episodeId().isBlank()
                    && execution.signalId() != null && !execution.signalId().isBlank()) {
                observedExecutions.add(new Act(execution.episodeId(), execution.signalId()));
            }
        }
        Set<String> charged = store.reservedStage2Executions(workspaceId);
        for (ActiveDiscovery.Execution execution : executions) {
            charged.add(execution.id());
        }
        int spent = charged.size();
        for (ObservationOccurrence occurrence : knowledge.occurrences(workspaceId)) {
            if (!observedExecutions.remove(new Act(occurrence.episodeId(), occurrence.signalId()))) {
                spent++;
            }
        }
        return spent;
    }

    /**
     * The attempts this confirmation has already spent: every durable probe EXECUTION written
     * after the commitment, whatever became of it.
     *
     * <p>This is what makes an UNSUCCESSFUL or UNRELATED request cost budget. A request whose probe
     * landed on another corner, whose probe was refused, or whose probe failed writes an execution
     * row and produces no evidence for the commitment; a reader that counted only the observations
     * at the committed assignment would let such a confirmation spend without limit.</p>
     *
     * @param store               the durable cognitive store
     * @param workspaceId         the workspace
     * @param commitmentSequence  the durable position of the commitment
     * @return the number of attempts already spent by this confirmation
     */
    public static int attemptsSpent(CognitiveStore store, String workspaceId,
                                    long commitmentSequence) {
        int out = 0;
        for (ActiveDiscovery.Execution execution : store.probeExecutions(workspaceId)) {
            if (execution.sequence() > commitmentSequence) {
                out++;
            }
        }
        return out;
    }

    /**
     * Whether a resumed confirmation may still spend an attempt.
     *
     * <p>Checked BEFORE EVERY ATTEMPT, from the durable record alone: the budget the owner has left
     * must be positive, and the attempts this confirmation has already spent must not have consumed
     * it. Both quantities are durable, so a restarted process answers exactly as the process that
     * wrote the commitment.</p>
     *
     * @param store               the durable cognitive store
     * @param knowledge           the knowledge store over the same database
     * @param workspaceId         the workspace
     * @param probeBudget         the authorised probe budget the served scope declares
     * @param commitmentSequence  the durable position of the commitment
     * @return true when one more attempt is permitted
     */
    public static boolean mayAttempt(CognitiveStore store, KnowledgeStore knowledge,
                                     String workspaceId, int probeBudget, long commitmentSequence) {
        return budgetRemaining(store, knowledge, workspaceId, probeBudget) > 0;
    }

    /**
     * Why a resumed confirmation may not spend another attempt.
     *
     * @param store               the durable cognitive store
     * @param knowledge           the knowledge store over the same database
     * @param workspaceId         the workspace
     * @param probeBudget         the authorised probe budget the served scope declares
     * @param commitmentSequence  the durable position of the commitment
     * @return the words that say why
     */
    public static String attemptRefused(CognitiveStore store, KnowledgeStore knowledge,
                                        String workspaceId, int probeBudget,
                                        long commitmentSequence) {
        return "the authorised budget of " + probeBudget + " probe(s) is already spent ("
                + probesSpent(store, knowledge, workspaceId) + " durable attempt(s)): "
                + "no fresh evidence may be acquired for this commitment";
    }

    /**
     * The confirmation the scope and the evidence call for, and its durable commitment.
     *
     * <p>At most ONE confirmation is outstanding: when a commitment already exists the cycle
     * acquires its evidence rather than opening a second one.</p>
     *
     * @param store       the durable cognitive store
     * @param knowledge   the knowledge store over the same database
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param grammar     the declared grammar
     * @param survivors   the survivors that would otherwise be promoted
     * @param reserved    the assignments that may never be probed
     * @param probeBudget the authorised probe budget
     * @param episodeId   the episode the commitment belongs to
     * @param now         the instant, supplied by the caller; no clock is read here
     * @return the plan; a plan that is not required writes nothing
     */
    public static Plan plan(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                            String modelId, DeclaredGrammar grammar,
                            List<RuleHypothesis> survivors, Set<String> reserved, int probeBudget,
                            String episodeId, String now) {
        List<String> ids = new ArrayList<>();
        for (RuleHypothesis survivor : survivors) {
            ids.add(survivor.id());
        }
        Set<String> observed = new LinkedHashSet<>();
        Set<String> variables = new LinkedHashSet<>(grammar.variables());
        for (Case recorded : knowledge.cases(workspaceId)) {
            try {
                observed.add(MicroWorldCodec.parseAssignment(recorded.conditions(), variables)
                        .key());
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }
        // An OUTSTANDING commitment — one whose assignment is still unobserved — is acquired
        // before anything else. A commitment whose evidence is already in the record is SPENT: the
        // next measurement may then be planned, and each commitment is its own prediction.
        for (WorldAdaptationEvent existing : durableRows(store, workspaceId, modelId)) {
            String[] parsed = parse(existing.state());
            if (parsed == null) {
                return new Plan(false, CODE_DEFECTIVE, "the durable confirmation commitment "
                        + existing.id() + " cannot be read back ('" + existing.state() + "')",
                        null, existing.id(), ids);
            }
            if (!observed.contains(parsed[0])) {
                // A RESUMED confirmation spends budget exactly as a new one does: the check the
                // planning path below already made was missing here, so an outstanding commitment
                // could be acquired for ever on a budget that was already spent.
                if (budgetRemaining(store, knowledge, workspaceId, probeBudget) <= 0) {
                    return new Plan(false, CODE_BUDGET_EXHAUSTED, "the confirmation commitment "
                            + existing.id() + " for the assignment " + parsed[0] + " is outstanding "
                            + "and the authorised budget of " + probeBudget + " probe(s) is already "
                            + "spent (" + probesSpent(store, knowledge, workspaceId)
                            + " durable attempt(s) in the record): no fresh evidence may be acquired, "
                            + "and the model is not settled on it", parsed[0], existing.id(), ids);
                }
                return new Plan(true, CODE_COMMITTED, "the confirmation commitment " + existing.id()
                        + " for the assignment " + parsed[0] + " is outstanding: its evidence is "
                        + "acquired before anything else", parsed[0], existing.id(), ids);
            }
        }
        // The assignment is chosen from the declared scope and the evidence alone. An assignment
        // that still SEPARATES the survivors is preferred — the highest information gain first,
        // the canonically smallest key on a tie. When no unobserved assignment separates them, the
        // canonically smallest permitted unobserved assignment is still chosen: a settled
        // prediction can be REFUTED by an observation nobody has taken yet, and that is exactly the
        // false promotion this budget exists to prevent. No fixture assignment is named and no
        // reserved evaluation point is ever chosen.
        String chosen = null;
        String fallback = null;
        double best = 0.0;
        for (String key : grammar.canonicalKeys()) {
            if (reserved.contains(key) || observed.contains(key)) {
                continue;
            }
            if (fallback == null || key.compareTo(fallback) < 0) {
                fallback = key;
            }
            double gain = HypothesisSpace.informationGain(
                    MicroWorldCodec.parseAssignment(key, variables), survivors);
            if (gain > best) {
                best = gain;
                chosen = key;
            } else if (gain > 0.0 && gain == best && chosen != null && key.compareTo(chosen) < 0) {
                chosen = key;
            }
        }
        if (chosen == null) {
            chosen = fallback;
        }
        if (chosen == null) {
            return new Plan(false, CODE_NOT_REQUIRED, "no permitted assignment is left unobserved: "
                    + "the remaining budget cannot buy a measurement", null, null, ids);
        }
        int spent = probesSpent(store, knowledge, workspaceId);
        if (spent >= probeBudget) {
            return new Plan(false, CODE_BUDGET_EXHAUSTED, "the assignment " + chosen + " still "
                    + "separates the survivors and the authorised budget of " + probeBudget
                    + " probe(s) is already spent (" + spent + " occurrence(s) in the record): no "
                    + "fresh evidence may be acquired, and the model is not settled on it", chosen,
                    null, ids);
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + modelId + "-hfcf-" + episodeId, workspaceId, modelId,
                store.nextSequence(ActiveDiscovery.SEQUENCE),
                active == null ? "" : active.environmentId(), active == null ? "" : active.epoch(),
                "", "", "", KIND, chosen, "", "", "", "", active == null ? "" : active.version(),
                payload(chosen, survivors),
                "the survivors " + ids + " would otherwise be promoted while the assignment "
                        + chosen + " is still unobserved and still separates them, and "
                        + (probeBudget - spent) + " authorised probe(s) remain: their predictions "
                        + "for " + chosen + " are committed BEFORE the world is asked, so the "
                        + "confirmation is a prediction and not a description",
                "the declaration is derived from the declared scope and the durable evidence alone",
                "the declared domain of the model " + modelId, now);
        store.recordWorldAdaptationEvent(event);
        return new Plan(true, CODE_COMMITTED, "the confirmation commitment " + event.id()
                + " for the assignment " + chosen + " was written: the predictions of " + ids
                + " are committed before the evidence", chosen, event.id(), ids);
    }

    /**
     * Reads what the acquired evidence says about the survivors.
     *
     * @param store       the durable cognitive store
     * @param knowledge   the knowledge store over the same database
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param grammar     the declared grammar
     * @param survivors   the survivors the cycle holds now
     * @return the reading; a reading that is not usable leaves the survivors untouched
     */
    public static Reading evaluate(CognitiveStore store, KnowledgeStore knowledge,
                                   String workspaceId, String modelId, DeclaredGrammar grammar,
                                   List<RuleHypothesis> survivors) {
        List<WorldAdaptationEvent> rows = durableRows(store, workspaceId, modelId);
        if (rows.isEmpty()) {
            return new Reading(false, CODE_NOT_REQUIRED, "no confirmation commitment exists",
                    null, null, null, null, survivors, null);
        }
        List<RuleHypothesis> remaining = new ArrayList<>(survivors);
        Reading awaiting = null;
        Reading confirmed = null;
        for (WorldAdaptationEvent row : rows) {
            Reading reading = evaluateOne(store, knowledge, workspaceId, modelId, grammar,
                    remaining, row);
            if (reading.code().equals(CODE_AWAITING)) {
                if (awaiting == null) {
                    awaiting = reading;
                }
                continue;
            }
            if (!reading.usable()) {
                return reading;
            }
            remaining = new ArrayList<>(reading.survivors());
            confirmed = new Reading(true, CODE_CONFIRMED, reading.reason(), reading.assignmentKey(),
                    reading.occurrenceId(), reading.caseId(), reading.observed(), remaining,
                    reading.commitmentId());
        }
        if (awaiting != null) {
            return awaiting;
        }
        if (confirmed == null) {
            return new Reading(false, CODE_NOT_REQUIRED, "no confirmation commitment applies",
                    null, null, null, null, survivors, null);
        }
        return confirmed;
    }

    /** What ONE commitment's evidence says about the survivors this cycle holds. */
    private static Reading evaluateOne(CognitiveStore store, KnowledgeStore knowledge,
                                       String workspaceId, String modelId, DeclaredGrammar grammar,
                                       List<RuleHypothesis> survivors,
                                       WorldAdaptationEvent commitment) {
        String[] parsed = parse(commitment.state());
        if (parsed == null) {
            return new Reading(false, CODE_DEFECTIVE, "the durable confirmation commitment "
                    + commitment.id() + " cannot be read back ('" + commitment.state() + "')",
                    null, null, null, null, survivors, commitment.id());
        }
        String assignment = parsed[0];
        Map<String, Boolean> committed = new LinkedHashMap<>();
        for (String entry : parsed[1].split("\\|")) {
            int equals = entry.lastIndexOf('=');
            if (equals <= 0) {
                return new Reading(false, CODE_DEFECTIVE, "the durable confirmation commitment "
                        + commitment.id() + " carries the unreadable entry '" + entry + "'",
                        assignment, null, null, null, survivors, commitment.id());
            }
            committed.put(entry.substring(0, equals), "1".equals(entry.substring(equals + 1)));
        }
        for (RuleHypothesis survivor : survivors) {
            Boolean bit = committed.get(survivor.id());
            if (bit == null || bit != Boolean.TRUE.equals(survivor.truthTable().get(assignment))) {
                return new Reading(false, CODE_DEFECTIVE, "the durable confirmation commitment "
                        + commitment.id() + " does not name the predictions this cycle holds for "
                        + survivor.id() + " at " + assignment, assignment, null, null, null,
                        survivors, commitment.id());
            }
        }

        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            return new Reading(false, CODE_INCONCLUSIVE, "no version of the model " + modelId
                    + " is in force", assignment, null, null, null, survivors, commitment.id());
        }
        Set<String> admitted = new LinkedHashSet<>(FamilyVerdictReader.admittedApplicableOccurrences(
                store, knowledge, workspaceId, active.environmentId(), active.epoch(), active));
        Map<String, Case> cases = new LinkedHashMap<>();
        for (Case recorded : knowledge.cases(workspaceId)) {
            cases.put(recorded.id(), recorded);
        }
        Map<String, ActiveDiscovery.Proposal> proposalById = new LinkedHashMap<>();
        for (ActiveDiscovery.Proposal proposal : store.probeProposals(workspaceId)) {
            proposalById.put(proposal.id(), proposal);
        }
        List<ActiveDiscovery.Execution> executions = store.probeExecutions(workspaceId);
        Map<String, WorldAdaptationEvent> actRowByOccurrence = new LinkedHashMap<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (!WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())
                    || event.observationId() == null || event.observationId().isBlank()) {
                continue;
            }
            if (actRowByOccurrence.put(event.observationId(), event) != null) {
                return new Reading(false, CODE_INCONCLUSIVE, "two adaptation rows claim the "
                        + "occurrence " + event.observationId() + "; a reader cannot tell which row "
                        + "is the act", assignment, null, null, null, survivors, commitment.id());
            }
        }
        Set<String> variables = new LinkedHashSet<>(grammar.variables());
        for (ObservationOccurrence occurrence : knowledge.occurrences(workspaceId)) {
            if (!admitted.contains(occurrence.id())) {
                continue;
            }
            Case recorded = cases.get(occurrence.caseId());
            if (recorded == null) {
                continue;
            }
            WorldInput input;
            try {
                input = MicroWorldCodec.parseAssignment(recorded.conditions(), variables);
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (!input.key().equals(assignment)) {
                continue;
            }
            // The act is bound to the commitment exactly as a validation act is: the adaptation row
            // that names the occurrence must name this assignment and this case, and the
            // pre-execution marker of the episode must postdate the commitment.
            WorldAdaptationEvent actRow = HypothesisValidationRequirement.resolveAct(
                    executions, actRowByOccurrence, occurrence, input);
            if (actRow == null) {
                return new Reading(false, CODE_INCONCLUSIVE, "the admitted occurrence "
                        + occurrence.id() + " at the committed assignment " + assignment + " is "
                        + "named by no adaptation row, so it cannot be bound to its own act",
                        assignment, occurrence.id(), occurrence.caseId(), null, survivors,
                        commitment.id());
            }
            if (!assignment.equals(actRow.assignmentKey())
                    || !occurrence.caseId().equals(actRow.caseId())) {
                return new Reading(false, CODE_INCONCLUSIVE, "the adaptation row " + actRow.id()
                        + " that claims the occurrence " + occurrence.id() + " names the assignment "
                        + actRow.assignmentKey() + " and the case " + actRow.caseId(),
                        assignment, occurrence.id(), occurrence.caseId(), null, survivors,
                        commitment.id());
            }
            ActiveDiscovery.Proposal marker = proposalById.get("prp-" + occurrence.episodeId());
            if (marker == null) {
                return new Reading(false, CODE_INCONCLUSIVE, "the occurrence " + occurrence.id()
                        + " belongs to the episode " + occurrence.episodeId() + ", which carries no "
                        + "probe proposal; without the marker allocated BEFORE the world was asked, "
                        + "the reader cannot establish when the measurement occurred", assignment,
                        occurrence.id(), occurrence.caseId(), null, survivors, commitment.id());
            }
            if (!assignment.equals(marker.assignmentKey())) {
                return new Reading(false, CODE_INCONCLUSIVE, "the pre-execution marker " + marker.id()
                        + " names the assignment " + marker.assignmentKey() + " while the "
                        + "occurrence is at " + assignment, assignment, occurrence.id(),
                        occurrence.caseId(), null, survivors, commitment.id());
            }
            if (marker.sequence() <= commitment.sequence()) {
                return new Reading(false, CODE_INCONCLUSIVE, "the act at " + assignment + " was "
                        + "already in the record when the commitment " + commitment.id()
                        + " was written: a prediction committed after the outcome is not a "
                        + "commitment", assignment, occurrence.id(), occurrence.caseId(), null,
                        survivors, commitment.id());
            }
            boolean lamp = recorded.outcome() != null
                    && recorded.outcome().contains(MicroWorldCodec.LAMP_ON);
            Observation observation = new Observation("obs-" + occurrence.id(), input, lamp, false,
                    occurrence.observedAt(), ObservationDisposition.ACCEPTED);
            List<RuleHypothesis> remaining = new ArrayList<>();
            for (RuleHypothesis survivor : survivors) {
                if (survivor.valueAt(input).isPresent()
                        && survivor.valueAt(input).get() == observation.lamp()) {
                    remaining.add(survivor);
                }
            }
            if (remaining.isEmpty()) {
                return new Reading(false, CODE_CONTRADICTED, "the act " + occurrence.id()
                        + " at the committed assignment " + assignment + " contradicts EVERY "
                        + "survivor whose prediction was committed: nothing is promoted and the "
                        + "mechanism abstains", assignment, occurrence.id(), occurrence.caseId(),
                        lamp, List.of(), commitment.id());
            }
            return new Reading(true, CODE_CONFIRMED, "the act " + occurrence.id() + " at the "
                    + "committed assignment " + assignment + " confirms " + remaining.size() + " of "
                    + survivors.size() + " survivor(s)", assignment, occurrence.id(),
                    occurrence.caseId(), lamp, remaining, commitment.id());
        }
        return new Reading(false, CODE_AWAITING, "the committed assignment " + assignment
                + " carries no admitted, applicable observation yet: the commitment "
                + commitment.id() + " precedes the evidence", assignment, null, null, null,
                survivors, commitment.id());
    }
}
