package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeStore;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION: the bounded preparation,
 * validation and promotion on the ordinary, explicitly research-enabled application lifecycle.
 *
 * <h2>What this is</h2>
 *
 * <p>The chain's own rules — scoped preparation, separate validation, atomic promotion — placed on
 * the application's ordinary lifecycle. It reads ONLY what the process already trusts: the durable
 * record, the grammar the server declared for itself
 * ({@link HypothesisFormationGrammarDeclaration}), the scope the server declared
 * ({@link HypothesisFormationServedScope}) and the prior the server declared
 * ({@link HypothesisFormationServedPrior}). It takes no candidate list, no grammar, no partition,
 * no prior and no budget from a caller, it opens no route, and it grants no authority: every probe
 * it causes is still issued by the existing issuer under the existing authorization.</p>
 *
 * <h2>Why a cycle may RESUME</h2>
 *
 * <p>The chain's own ordering forbids a single call from doing everything: the predictions for the
 * validation partition are COMMITTED before the validation observations may exist, so the
 * validation evidence can only be taken afterwards, by the ordinary served route. A process that
 * starts cold therefore finds a durable commitment and nothing else, and the cycle rebuilds the
 * prepared chain FROM THE RECORD — the commitment's own payload names the candidates and their
 * committed predictions, and the grammar rebuilds each candidate from its identifier. No candidate
 * list is handed to a resuming process, and a commitment that cannot be read back, or whose
 * candidates do not denote rules of the declared grammar, is refused rather than guessed at.</p>
 *
 * <h2>When it is inert</h2>
 *
 * <p>It does nothing at all unless the research/dev enablement is on AND a grammar, a scope and a
 * prior are available to this process. With the enablement off, or with any of them missing, the
 * ordinary route is exactly what it was — which is what keeps the normal disabled route and every
 * earlier measurement intact. An inert outcome writes nothing.</p>
 */
public final class HypothesisFormationServedCycle {

    /** Nothing was done: the research/dev path is not enabled in this process. */
    public static final String CODE_DISABLED = "SERVED_CYCLE_DISABLED";

    /** Nothing was done: no grammar is available to this process. */
    public static final String CODE_NO_GRAMMAR = "SERVED_CYCLE_NO_GRAMMAR";

    /** Nothing was done: no durable scope is available to this process. */
    public static final String CODE_NO_SCOPE = "SERVED_CYCLE_NO_SCOPE";

    /** Nothing was done: no prior family is available to this process. */
    public static final String CODE_NO_PRIOR = "SERVED_CYCLE_NO_PRIOR";

    /** The construction and its commitment were written. */
    public static final String CODE_PREPARED = "SERVED_CYCLE_PREPARED";

    /** A successor was activated. */
    public static final String CODE_PROMOTED = "SERVED_CYCLE_PROMOTED";

    /** The cycle ran and the record did not support anything yet. */
    public static final String CODE_WAITING = "SERVED_CYCLE_WAITING";

    /** The durable state the cycle needs exists and cannot be read back. */
    public static final String CODE_DEFECTIVE = "SERVED_CYCLE_DURABLE_STATE_DEFECTIVE";

    /** A confirmation commitment was written and its evidence has not been acquired yet. */
    public static final String CODE_CONFIRMATION_REQUIRED = "SERVED_CYCLE_CONFIRMATION_REQUIRED";

    /** The acquired confirmation act contradicts the survivors: nothing is promoted. */
    public static final String CODE_CONFIRMATION_CONTRADICTED =
            "SERVED_CYCLE_CONFIRMATION_CONTRADICTED";

    /** The confirmation evidence cannot be bound to the commitment: nothing is promoted. */
    public static final String CODE_CONFIRMATION_INCONCLUSIVE =
            "SERVED_CYCLE_CONFIRMATION_INCONCLUSIVE";

    /** The authorised budget is spent and an unobserved assignment still separates the survivors. */
    public static final String CODE_CONFIRMATION_BUDGET_EXHAUSTED =
            "SERVED_CYCLE_CONFIRMATION_BUDGET_EXHAUSTED";

    /**
     * The outcome of one served cycle.
     *
     * @param code         the machine-readable outcome
     * @param reason       the words that say what happened
     * @param candidateIds the candidates the cycle constructed or recovered, or an empty list
     * @param survivors    the candidates the validation left, or an empty list
     * @param revision     the successor that was written, or null
     * @param commitmentId the durable commitment the cycle prepared or resumed, or null
     */
    public record Outcome(String code, String reason, List<String> candidateIds,
                          List<String> survivors, WorldModelRevision revision,
                          String commitmentId, String confirmationAssignment,
                          String confirmationCommitmentId) {

        public Outcome {
            candidateIds = candidateIds == null ? List.of() : List.copyOf(candidateIds);
            survivors = survivors == null ? List.of() : List.copyOf(survivors);
        }

        public Outcome(String code, String reason, List<String> candidateIds,
                       List<String> survivors, WorldModelRevision revision, String commitmentId) {
            this(code, reason, candidateIds, survivors, revision, commitmentId, null, null);
        }
    }

    private HypothesisFormationServedCycle() {
    }

    /**
     * Runs one served cycle against the durable record.
     *
     * <p>When the record carries no commitment the cycle PREPARES: it derives the partitions from
     * the durable scope and from what the record already observed, and it lets the chain write its
     * commitment. When the record already carries a commitment the cycle RESUMES: it rebuilds the
     * prepared chain from the record and lets the chain validate and promote.</p>
     *
     * @param store       the durable cognitive store (the single writer)
     * @param knowledge   the knowledge store over the same database
     * @param workspaceId the workspace
     * @param modelId     the model, named by the server's own configuration
     * @param episodeId   the episode the cycle belongs to, supplied by the lifecycle
     * @param now         the instant, supplied by the caller; no clock is read here
     * @return the outcome; an inert outcome writes nothing
     */
    public static Outcome run(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                              String modelId, String episodeId, String now) {
        if (!HypothesisFormationEnablement.enabled()) {
            return inert(CODE_DISABLED, "the research/dev path is not enabled in this process");
        }
        HypothesisFormationGrammarDeclaration.Reading grammar =
                HypothesisFormationGrammarDeclaration.recover(store, workspaceId, modelId);
        if (!grammar.present()) {
            return inert(grammar.code().equals(HypothesisFormationGrammarDeclaration.CODE_DEFECTIVE)
                    ? CODE_DEFECTIVE : CODE_NO_GRAMMAR, grammar.reason());
        }
        HypothesisFormationServedScope.Reading scope =
                HypothesisFormationServedScope.recover(store, workspaceId, modelId);
        if (!scope.present()) {
            return inert(scope.code().equals(HypothesisFormationServedScope.CODE_DEFECTIVE)
                    ? CODE_DEFECTIVE : CODE_NO_SCOPE, scope.reason());
        }
        HypothesisFormationServedPrior.Reading prior =
                HypothesisFormationServedPrior.recover(store, workspaceId, modelId,
                        grammar.grammar());
        if (!prior.present()) {
            return inert(prior.code().equals(HypothesisFormationServedPrior.CODE_DEFECTIVE)
                    ? CODE_DEFECTIVE : CODE_NO_PRIOR, prior.reason());
        }

        DeclaredGrammar declared = grammar.grammar();
        List<String> learning = new ArrayList<>();
        for (String key : declared.canonicalKeys()) {
            if (scope.held().contains(key) || scope.reserved().contains(key)) {
                continue;
            }
            if (observed(knowledge, workspaceId, declared, key)) {
                learning.add(key);
            }
        }
        List<String> validation = scope.held();
        if (learning.isEmpty() || validation.isEmpty()) {
            return inert(CODE_WAITING, "the durable record holds " + learning.size()
                    + " learning assignment(s) and " + validation.size() + " held validation "
                    + "assignment(s); a cycle needs both");
        }

        WorldAdaptationEvent commitment = lastCommitment(store, workspaceId, modelId);
        if (commitment == null) {
            return prepare(store, knowledge, workspaceId, modelId, declared, learning, validation,
                    scope, prior, episodeId, now);
        }
        return resume(store, knowledge, workspaceId, modelId, declared, learning, validation, scope,
                prior, commitment, episodeId, now);
    }

    /** Prepares a chain: the chain reads the verdict, constructs and commits. */
    private static Outcome prepare(CognitiveStore store, KnowledgeStore knowledge,
                                   String workspaceId, String modelId, DeclaredGrammar grammar,
                                   List<String> learning, List<String> validation,
                                   HypothesisFormationServedScope.Reading scope,
                                   HypothesisFormationServedPrior.Reading prior, String episodeId,
                                   String now) {
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            return inert(CODE_WAITING, "no version of the model " + modelId + " is in force; the "
                    + "served cycle does not create the model it reasons about");
        }
        HypothesisFormationChain.Request request = new HypothesisFormationChain.Request(store,
                knowledge, workspaceId, modelId, grammar, learning, validation, scope.reserved(),
                prior.space().candidates(), successorFamilyId(store, workspaceId, modelId, active),
                SUCCESSOR_FAMILY_VERSION, scope.probeBudget(), episodeId, now);
        HypothesisFormationChain.Preparation preparation = HypothesisFormationChain.prepare(request);
        if (!preparation.prepared()) {
            return new Outcome(CODE_WAITING, "the chain did not prepare: " + preparation.code()
                    + " — " + preparation.reason(), List.of(), List.of(), null, null);
        }
        HypothesisFormationChain.Prepared prepared = preparation.value();
        // The commitment released the hold; the validation assignments only become observable
        // afterwards, through the ordinary served route, so the promotion happens on a later cycle.
        return new Outcome(CODE_PREPARED, preparation.reason(), prepared.candidateIds(), List.of(),
                null, prepared.commitment().id());
    }

    /** Rebuilds a prepared chain from the durable commitment, then validates and promotes it. */
    private static Outcome resume(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                                  String modelId, DeclaredGrammar grammar, List<String> learning,
                                  List<String> validation,
                                  HypothesisFormationServedScope.Reading scope,
                                  HypothesisFormationServedPrior.Reading prior,
                                  WorldAdaptationEvent commitment, String episodeId, String now) {
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            return inert(CODE_WAITING, "no version of the model " + modelId + " is in force; the "
                    + "commitment " + commitment.id() + " has nothing to be promoted against");
        }
        if (!active.version().equals(commitment.modelVersion())) {
            return inert(CODE_WAITING, "the commitment " + commitment.id() + " was made under the "
                    + "version " + commitment.modelVersion() + " and the version in force is "
                    + active.version() + "; a commitment does not survive the model it was made "
                    + "under");
        }
        HypothesisValidationRequirement.Read read =
                HypothesisValidationRequirement.read(commitment.state());
        if (read.committed() == null) {
            return inert(CODE_DEFECTIVE, "the durable commitment " + commitment.id()
                    + " cannot be read back (" + read.code() + " — " + read.reason()
                    + "); a commitment that cannot be recovered is not a commitment");
        }
        List<RuleHypothesis> candidates = new ArrayList<>();
        for (String id : read.committed().candidateIds()) {
            try {
                candidates.add(grammar.candidateFromId(id));
            } catch (IllegalArgumentException e) {
                return inert(CODE_DEFECTIVE, "the durable commitment " + commitment.id()
                        + " names the candidate " + id + ", which does not denote a rule of the "
                        + "declared grammar (" + e.getMessage() + ")");
            }
        }
        FamilyVerdictReader.Reading verdict = FamilyVerdictReader.read(store, knowledge, workspaceId,
                modelId, active.environmentId(), active.epoch(),
                new LinkedHashSet<>(grammar.variables()));
        if (!verdict.present()) {
            return inert(CODE_WAITING, "the verdict that triggered the commitment " + commitment.id()
                    + " no longer applies (" + verdict.code() + " — " + verdict.reason() + ")");
        }
        Construction construction = new Construction(candidates, List.of(), true,
                Construction.CODE_CONSTRUCTED, "recovered from the durable commitment "
                        + commitment.id() + "; no candidate list was handed to this process and the "
                        + "work counters of the original construction were not re-derived",
                0, 0, 0, 0, candidates.size(), 0, 0, 0, 0, 0);
        HypothesisFormationChain.Request request = new HypothesisFormationChain.Request(store,
                knowledge, workspaceId, modelId, grammar, learning, validation, scope.reserved(),
                prior.space().candidates(), successorFamilyId(store, workspaceId, modelId, active),
                SUCCESSOR_FAMILY_VERSION, scope.probeBudget(), episodeId, now);
        HypothesisFormationChain.Prepared prepared = new HypothesisFormationChain.Prepared(request,
                verdict.verdict(), construction, commitment, active);
        return validateAndPromote(prepared);
    }

    /**
     * Validates a prepared chain, applies the confirmation evidence when one exists, and promotes.
     *
     * <p>The remaining permitted budget is a MEASUREMENT and not a refusal: when the promotion
     * would settle a model that a permissible unobserved assignment could still separate, the
     * cycle commits the survivors' predictions for that assignment FIRST and reports that the
     * evidence must be acquired. A confirmation act that contradicts the survivors promotes
     * nothing; one that cannot be bound to the commitment promotes nothing either; and a budget
     * that is already spent settles nothing.</p>
     *
     * @param prepared the prepared chain
     * @return the outcome
     */
    public static Outcome validateAndPromote(HypothesisFormationChain.Prepared prepared) {
        HypothesisFormationChain.Validation validation =
                HypothesisFormationChain.validate(prepared);
        if (!validation.validated()) {
            return new Outcome(CODE_WAITING, "the committed validation evidence is not there yet: "
                    + validation.code() + " — " + validation.reason(), prepared.candidateIds(),
                    List.of(), null, prepared.commitment().id());
        }
        HypothesisFormationChain.Request request = prepared.request();
        List<RuleHypothesis> survivors = new ArrayList<>(validation.survivors());

        // ── an outstanding confirmation, and what its evidence says ───────────
        if (HypothesisConfirmation.durable(request.store(), request.workspaceId(),
                request.modelId()) != null) {
            HypothesisConfirmation.Reading reading = HypothesisConfirmation.evaluate(
                    request.store(), request.knowledge(), request.workspaceId(), request.modelId(),
                    request.grammar(), survivors);
            if (reading.code().equals(HypothesisConfirmation.CODE_AWAITING)) {
                boolean exhausted = HypothesisConfirmation.budgetRemaining(request.store(),
                        request.knowledge(), request.workspaceId(), request.probeBudget()) <= 0;
                return new Outcome(exhausted ? CODE_CONFIRMATION_BUDGET_EXHAUSTED
                        : CODE_CONFIRMATION_REQUIRED,
                        exhausted ? "the authorised probe budget is spent: " + reading.reason()
                                : reading.reason(),
                        prepared.candidateIds(), ids(survivors), null,
                        prepared.commitment().id(), reading.assignmentKey(),
                        reading.commitmentId());
            }
            if (!reading.usable()) {
                String code = reading.code().equals(HypothesisConfirmation.CODE_CONTRADICTED)
                        ? CODE_CONFIRMATION_CONTRADICTED : CODE_CONFIRMATION_INCONCLUSIVE;
                return new Outcome(code, reading.reason(), prepared.candidateIds(), ids(survivors),
                        null, prepared.commitment().id(), reading.assignmentKey(),
                        reading.commitmentId());
            }
            survivors = new ArrayList<>(reading.survivors());
        }

        if (survivors.isEmpty()) {
            return new Outcome(CODE_CONFIRMATION_CONTRADICTED, "the confirmation evidence leaves "
                    + "no survivor: nothing is promoted and the mechanism abstains",
                    prepared.candidateIds(), List.of(), null, prepared.commitment().id());
        }

        // ── the remaining budget is a MEASUREMENT, and it comes BEFORE the promotion ──────
        // A survivor set that would otherwise be promoted while a permissible assignment is still
        // unobserved has not been tested: the predictions for that assignment are committed first
        // and the evidence is acquired through the existing authorization and witness path. Only
        // when nothing permitted is left unobserved does the cycle promote.
        HypothesisConfirmation.Plan plan = HypothesisConfirmation.plan(request.store(),
                request.knowledge(), request.workspaceId(), request.modelId(), request.grammar(),
                survivors, request.reservedAssignments(), request.probeBudget(),
                request.episodeId(), request.now());
        if (plan.required()) {
            return new Outcome(CODE_CONFIRMATION_REQUIRED, plan.reason(), prepared.candidateIds(),
                    ids(survivors), null, prepared.commitment().id(), plan.assignmentKey(),
                    plan.commitmentId());
        }
        if (plan.code().equals(HypothesisConfirmation.CODE_BUDGET_EXHAUSTED)) {
            return new Outcome(CODE_CONFIRMATION_BUDGET_EXHAUSTED, plan.reason(),
                    prepared.candidateIds(), ids(survivors), null, prepared.commitment().id(),
                    plan.assignmentKey(), plan.commitmentId());
        }
        if (plan.code().equals(HypothesisConfirmation.CODE_DEFECTIVE)) {
            return new Outcome(CODE_DEFECTIVE, plan.reason(), prepared.candidateIds(),
                    ids(survivors), null, prepared.commitment().id());
        }

        HypothesisFormationChain.Validation applied = new HypothesisFormationChain.Validation(true,
                "VALIDATED", validation.reason() + "; the confirmation evidence left "
                        + survivors.size() + " survivor(s)", survivors, validation.occurrenceIds(),
                validation.caseIds());
        HypothesisSuccessorActivation.Decision decision =
                HypothesisFormationChain.promote(prepared, applied);
        if (decision.activated()) {
            return new Outcome(CODE_PROMOTED, decision.reason(), prepared.candidateIds(),
                    ids(survivors), decision.revision(), prepared.commitment().id());
        }
        return new Outcome(CODE_WAITING, "the promotion was refused: " + decision.code() + " — "
                + decision.reason(), prepared.candidateIds(), ids(survivors), null,
                prepared.commitment().id());
    }

    private static List<String> ids(List<RuleHypothesis> candidates) {
        List<String> out = new ArrayList<>();
        for (RuleHypothesis candidate : candidates) {
            out.add(candidate.id());
        }
        return out;
    }

    /** The version of the successor family: the family in force and the count of generated ones. */
    private static final String SUCCESSOR_FAMILY_VERSION = "v1";

    /**
     * The identity of the successor family, derived from the record and never chosen by a caller.
     *
     * <p>It is the family in force plus the ordinal of the successor this cycle would produce, so
     * a resuming process derives the SAME identity from the SAME record.</p>
     */
    private static String successorFamilyId(CognitiveStore store, String workspaceId, String modelId,
                                            WorldModelRevision active) {
        int generated = 0;
        for (WorldModelRevision revision : store.worldModelRevisions(workspaceId, modelId)) {
            if (HypothesisSuccessorActivation.DISPOSITION.equals(revision.disposition())) {
                generated++;
            }
        }
        return active.familyId() + "+generated-" + (generated + 1);
    }

    /** The last durable construction-and-commitment row of a model, or null. */
    private static WorldAdaptationEvent lastCommitment(CognitiveStore store, String workspaceId,
                                                       String modelId) {
        WorldAdaptationEvent last = null;
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (HypothesisFormationChain.KIND_COMMITMENT.equals(event.kind())) {
                last = event;
            }
        }
        return last;
    }

    /** Whether the durable record carries an observation at one assignment. */
    private static boolean observed(KnowledgeStore knowledge, String workspaceId,
                                    DeclaredGrammar grammar, String key) {
        Set<String> variables = new LinkedHashSet<>(grammar.variables());
        for (Case recorded : knowledge.cases(workspaceId)) {
            try {
                if (MicroWorldCodec.parseAssignment(recorded.conditions(), variables).key()
                        .equals(key)) {
                    return true;
                }
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }
        return false;
    }

    private static Outcome inert(String code, String reason) {
        return new Outcome(code, reason, List.of(), List.of(), null, null);
    }
}
