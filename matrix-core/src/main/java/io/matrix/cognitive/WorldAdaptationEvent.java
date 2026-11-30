package io.matrix.cognitive;

import java.util.List;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — one durable event of a world model adapting to a world
 * that changed.
 *
 * <h2>Why a separate ledger</h2>
 *
 * <p>The durable world model of the WORLD-MODEL-REVISION wave answers one question: <b>which
 * candidate rules still fit the observations this model was built from</b>. It does not answer
 * the question this experiment asks: <b>what happened when the world stopped being the world
 * the model was built for</b>.</p>
 *
 * <p>Those are different questions, and they have different vocabularies. The version chain
 * says <i>narrowed</i>, <i>exhausted</i>, <i>conflicted</i>. The question of a changed world has
 * at least six answers that mean six different things, and a reader who is told only "the model
 * did not move" cannot tell them apart:</p>
 *
 * <ul>
 *   <li>{@link #KIND_PREDICTION_DISCREPANCY} — the world disagreed with a <b>settled</b>
 *       prediction. That is a fact about the world and the model, and nothing more: a
 *       persistent rule change, a transient fault of the instrument and a wrong prior all
 *       produce it;</li>
 *   <li>{@link #KIND_INSTRUMENT_STANDING} — a repeat of the question showed the world
 *       <b>reverting</b>. The discrepancy was a transient fault, the model's standing is
 *       unaffected, and the model does not move;</li>
 *   <li>{@link #KIND_INSUFFICIENT_EVIDENCE} — the evidence does not decide. The observations
 *       that would separate "the world changed" from "the instrument is unreliable" are either
 *       missing or contradictory, and the honest state is the refusal to decide;</li>
 *   <li>{@link #KIND_FAMILY_MISSPECIFICATION} — the verified evidence excludes <b>every</b>
 *       candidate of the family. The prior is refuted, not the world, and the family is not
 *       enlarged to hide the fact;</li>
 *   <li>{@link #KIND_CANDIDATE_CHANGE} — the world changed and a rule of the frozen family
 *       explains the new regime. This is a <b>candidate</b>: it is not in force yet;</li>
 *   <li>{@link #KIND_ESTABLISHED_CHANGE} — the change is <b>established</b>: a new epoch is in
 *       force and the model of that epoch is the successor of the model of the old one.</li>
 * </ul>
 *
 * <p>Those six are recorded separately, and separately from the model states, so that a reader
 * of the ledger can tell <i>what the world did</i> from <i>what the model believes</i>. The
 * two ledgers are not merged: the version chain says which candidates survive, and this ledger
 * says which regime the world is in.</p>
 *
 * <h2>Why an append-only event log</h2>
 *
 * <p>Every row is an event that happened, and no row is ever rewritten. The state of the
 * adaptation is <b>derived</b> by replaying the log: which epoch is in force, which
 * observations belong to it, what may constrain the model of that epoch, and whether an
 * investigation is outstanding. A row that said "this observation is held" and a row that said
 * "this observation is admissible" are two facts about two moments, and a mechanism that
 * overwrote the first with the second would have erased the decision that was made in
 * between.</p>
 *
 * <p>The one thing the log does record about an observation is which <b>epoch</b> it belongs
 * to, and that is the fact a changed world forces: an observation made under the old rule
 * says nothing about the new one, and an observation made under the new rule must not be
 * silenced by the constraints the old rule produced. The epoch of an observation is therefore
 * part of the observation's identity, not a mutable attribute of it.</p>
 *
 * <h2>What a row carries</h2>
 *
 * <ul>
 *   <li>the <b>identity</b> of the model, of the workspace and of the environment;</li>
 *   <li>the <b>epoch</b> the event belongs to, and the epoch it establishes (with the
 *       <b>boundary</b> at which the new epoch starts);</li>
 *   <li>the <b>kind</b> — one of the values above, or one of the supporting records;</li>
 *   <li>the <b>assignment</b> the event is about and the values involved: what the model
 *       predicted, what the world said, and what was observed;</li>
 *   <li>the <b>model version</b> the event was computed against;</li>
 *   <li>the <b>reason</b> in words and the <b>assumptions</b> and <b>scope</b> the event
 *       claims.</li>
 * </ul>
 */
public record WorldAdaptationEvent(
        String id,
        String workspaceId,
        String modelId,
        long sequence,
        String environmentId,
        String epoch,
        String epochParent,
        String epochBoundarySequence,
        String regimeId,
        String kind,
        String assignmentKey,
        String predictedValue,
        String observedValue,
        String observationId,
        String caseId,
        String modelVersion,
        String state,
        String reason,
        String assumptions,
        String scope,
        String recordedAt) {

    /** An observation attributed to an epoch. */
    public static final String KIND_OBSERVATION = "OBSERVATION";

    /** The trusted announcement that a world entered a new regime. */
    public static final String KIND_ANNOUNCEMENT = "ANNOUNCEMENT";

    /** The world disagreed with a settled prediction. */
    public static final String KIND_PREDICTION_DISCREPANCY = "PREDICTION_DISCREPANCY";

    /** A repeat of the question showed the world reverting: the model's standing is unaffected. */
    public static final String KIND_INSTRUMENT_STANDING = "INSTRUMENT_STANDING";

    /** The evidence does not decide, and the mechanism refuses to decide. */
    public static final String KIND_INSUFFICIENT_EVIDENCE = "INSUFFICIENT_EVIDENCE";

    /**
     * The kind of the record that says the investigation's BUDGET ran out.
     *
     * <p>It is a variant of the INSUFFICIENT EVIDENCE state and not a seventh state: the
     * evidence did not decide, and the reason the mechanism stopped looking is that the
     * investigation spent the probes it was allowed to spend. It is a separate kind because
     * a reader must be able to tell "this measure did not decide" from "we stopped
     * looking", and because it <b>closes</b> the open question — the investigation is over —
     * while an ordinary insufficiency does not.</p>
     */
    public static final String KIND_BUDGET_EXHAUSTED = "BUDGET_EXHAUSTED";

    /** Every candidate of the family is excluded by the verified evidence. */
    public static final String KIND_FAMILY_MISSPECIFICATION = "FAMILY_MISSPECIFICATION";

    /** A rule of the frozen family explains the new regime: a candidate, not yet in force. */
    public static final String KIND_CANDIDATE_CHANGE = "CANDIDATE_CHANGE";

    /** The change is established and a new epoch is in force. */
    public static final String KIND_ESTABLISHED_CHANGE = "ESTABLISHED_CHANGE";

    /** An authorised repeat of a discrepant question, recorded as the discriminating measure. */
    public static final String KIND_DISCRIMINATION = "DISCRIMINATION";

    /** The epoch a model is in before the world has ever been found to have changed. */
    public static final String EPOCH_INITIAL = "e1";

    public WorldAdaptationEvent {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("an adaptation event needs an identity");
        }
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("an adaptation event needs a workspace");
        }
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("an adaptation event needs a model identity");
        }
        if (kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("an adaptation event needs a kind");
        }
        reason = reason == null ? "" : reason;
        assumptions = assumptions == null ? "" : assumptions;
        scope = scope == null ? "" : scope;
        state = state == null ? "" : state;
        epoch = epoch == null || epoch.isBlank() ? EPOCH_INITIAL : epoch;
        regimeId = regimeId == null ? "" : regimeId;
    }

    /** Whether this event establishes a new epoch. */
    public boolean establishesEpoch() {
        return KIND_ESTABLISHED_CHANGE.equals(kind);
    }

    /** Whether this event is one of the six adaptation states the mechanism tells apart. */
    public boolean isAdaptationState() {
        return List.of(KIND_PREDICTION_DISCREPANCY, KIND_INSTRUMENT_STANDING,
                KIND_INSUFFICIENT_EVIDENCE, KIND_FAMILY_MISSPECIFICATION, KIND_CANDIDATE_CHANGE,
                KIND_ESTABLISHED_CHANGE).contains(kind);
    }

    /**
     * The content of the event, WITHOUT the timestamp.
     *
     * <p>The timestamp says WHEN a row was written; the content says WHAT it says. A repeated
     * write of the same event is the same event, so the timestamp is excluded — the same rule
     * the world-model version follows, for the same reason.</p>
     *
     * @return the comparable content
     */
    public List<String> content() {
        return List.of(id, workspaceId, modelId, Long.toString(sequence), environmentId, epoch,
                epochParent == null ? "" : epochParent,
                epochBoundarySequence == null ? "" : epochBoundarySequence,
                regimeId,
                kind, assignmentKey == null ? "" : assignmentKey,
                predictedValue == null ? "" : predictedValue,
                observedValue == null ? "" : observedValue,
                observationId == null ? "" : observationId,
                caseId == null ? "" : caseId,
                modelVersion == null ? "" : modelVersion,
                state == null ? "" : state,
                reason, assumptions, scope);
    }
}
