package io.matrix.cognitive;

import java.util.List;

/**
 * CRJ-01 / WORLD-MODEL-REVISION — one durable version of a world model.
 *
 * <h2>Why a version and not a row</h2>
 *
 * <p>A world model is revised by an observation, and a revision does not replace the model it
 * revised: it stands <b>beside</b> it. The repository already has this shape — a procedure and a
 * learned claim are keyed by the pair {@code (id, version)}, and the rule there is explicit: *a
 * re-validation is a new version beside the old one, never an edit of it*. This record follows
 * that rule, with the same {@code "v" + n} version convention.</p>
 *
 * <p>The consequence is that a reader can ask, of any answer the system gave, <b>which version
 * of the model produced it</b> — and the answer is a durable row, not a constant in the code.
 * The kernel wrote the constant {@code "surviving-hypotheses"}, {@code "v1"} into every
 * prediction for as long as the prediction record existed; that named no model and no version of
 * one, and this record is what makes the naming possible.</p>
 *
 * <h2>What a version carries</h2>
 *
 * <ul>
 *   <li>the <b>identity</b> of the model, of the workspace, of the environment and of the
 *       <b>family</b> the model was built from, each with its version;</li>
 *   <li>the <b>parent</b> version it replaces — the chain is a chain, and a reader can walk it;</li>
 *   <li>the <b>survivors</b> and how many there were before;</li>
 *   <li>the <b>provenance</b> of the observation that caused it: which observation, which case,
 *       which assignment, which episode, at which durable position;</li>
 *   <li>the <b>disposition</b> — the existing {@link io.matrix.cognitive.microworld.ObservationDisposition}
 *       that says whether the observation was allowed to constrain the model — and the
 *       <b>reason</b> in words;</li>
 *   <li>the <b>assumptions</b> and the <b>scope</b> the model claims, so that a reader knows what
 *       the model is a model <b>of</b>;</li>
 *   <li>the <b>state</b>: whether this version is the current one, a retired one, or the one that
 *       declares the model <b>insufficient</b>.</li>
 * </ul>
 *
 * <h2>The states</h2>
 *
 * <p>{@link #STATE_ACTIVE} is the current model. {@link #STATE_SUPERSEDED} is a version that a
 * later one replaced.</p>
 *
 * <p>The three states that say the model cannot answer are TYPED, and they say three
 * <b>different</b> things. The distinction matters because they call for different actions and
 * because a reader who is told only "the model is insufficient" cannot tell which of them
 * happened.</p>
 *
 * <ul>
 *   <li>{@link #STATE_INSUFFICIENT_NO_SURVIVOR} — <b>no candidate of the family remains</b>
 *       consistent with what the world actually did. The prior is <b>refuted</b> in the strong
 *       sense: everything the family proposed has been contradicted.</li>
 *   <li>{@link #STATE_INSUFFICIENT_EXHAUSTED} — candidates remain, but <b>no observation the
 *       system is permitted to make</b> can narrow the model further. The prior is not refuted;
 *       the system's <b>permissions</b> are exhausted.</li>
 *   <li>{@link #STATE_INSUFFICIENT_CONFLICTED} — candidates remain, no permitted observation can
 *       narrow the model, <b>and</b> a contradiction the world produced is still <b>open</b>: an
 *       observation was recorded and held and does not constrain the model. This is a
 *       <b>different</b> situation from a clean exhaustion, and it is the one the
 *       <b>pre-existing</b> contradiction rule produces.</li>
 * </ul>
 *
 * <p>All three make the model abstain rather than settle on something it cannot support. They
 * are told apart by the durable state and by the reason in words, so that a later reader can
 * tell which happened without re-deriving it.</p>
 */
public record WorldModelRevision(
        String id,
        String version,
        String workspaceId,
        String episodeId,
        long sequence,
        String environmentId,
        String epoch,
        String familyId,
        String familyVersion,
        String parentVersion,
        List<String> survivingHypothesisIds,
        int survivorCount,
        int priorSurvivingCount,
        String observationId,
        String caseId,
        String assignmentKey,
        String disposition,
        String reason,
        String assumptions,
        String scope,
        String state,
        String recordedAt) {

    /** The version that is the current model. */
    public static final String STATE_ACTIVE = "ACTIVE";

    /** The version that a later version replaced. */
    public static final String STATE_SUPERSEDED = "SUPERSEDED";

    /**
     * The state of a model that cannot answer.
     *
     * <p>This is the base name. The three typed states below carry it as a prefix, and a
     * reader that matches on the prefix still finds them; a reader that wants the exact
     * distinction reads the typed name.</p>
     */
    public static final String STATE_INSUFFICIENT = "INSUFFICIENT";

    /** The state of a model that has NO candidate left: its family has been refuted. */
    public static final String STATE_INSUFFICIENT_NO_SURVIVOR = "INSUFFICIENT_NO_SURVIVOR";

    /** The state of a model that has candidates but no permitted probe can narrow it. */
    public static final String STATE_INSUFFICIENT_EXHAUSTED = "INSUFFICIENT_EXHAUSTED";

    /** The state of an exhausted model that also holds an OPEN contradiction. */
    public static final String STATE_INSUFFICIENT_CONFLICTED = "INSUFFICIENT_CONFLICTED";

    /** The disposition of the initial model: it was not produced by an observation. */
    public static final String DISPOSITION_INITIAL = "INITIAL";

    /**
     * The disposition of the initial model of a workspace that ALREADY held observations.
     *
     * <p>The mechanism can be enabled on a workspace that already has durable observations —
     * that is the ordinary production case. The model is then rebuilt from those observations
     * and is ALREADY NARROWED, so calling it {@code INITIAL} and saying "no observation has
     * constrained it yet" would be a false statement in a durable record. This disposition
     * says what is true: the model was built from observations that were already committed,
     * and the count before them was never recorded because the mechanism was not in force
     * then.</p>
     */
    public static final String DISPOSITION_PRIOR = "PRIOR";

    /**
     * The disposition of a version that was NOT produced by a fresh observation.
     *
     * <p>A reconciled version is written after a request died between the durable commit of
     * an observation and the write of the version that observation should have produced. It
     * therefore NAMES that observation — the record of what the world said is durable and
     * must not be lost — but it was not produced by a fresh probe, and calling it
     * {@code INITIAL} would say "no observation constrained this", which is false. A
     * disposition of its own keeps the row from contradicting itself: {@link
     * #hasObservation()} is true and the disposition says so.</p>
     */
    public static final String DISPOSITION_RECONCILED = "RECONCILED";

    /**
     * The disposition of a version that ESTABLISHED A NEW EPOCH.
     *
     * <p>CRJ-01 / DYNAMIC-WORLD-ADAPTATION. A version produced by an observation NARROWS the
     * model: its survivors are a subset of its parent's. A version that establishes a new epoch
     * does the opposite — the new regime may need a rule that the old regime's observations had
     * excluded, and the model of the new epoch starts from the whole frozen family. The two
     * kinds of version therefore carry different dispositions, and a reader that checks "the
     * survivors are a subset of the parent's" checks it against the versions that claim to
     * narrow.</p>
     */
    public static final String DISPOSITION_EPOCH = "EPOCH";

    /**
     * The version without an epoch.
     *
     * <p>The shape of the record before the adaptation wave added the epoch. It is kept so that
     * a caller that does not reason about epochs keeps compiling and keeps meaning the same
     * thing: a version that names no epoch is a version of the initial one.</p>
     *
     * @param id                  the model's identity
     * @param version             the version
     * @param workspaceId         the workspace
     * @param episodeId           the episode that produced it
     * @param sequence            the durable position
     * @param environmentId       the environment the model is bound to
     * @param familyId            the family the model was built from
     * @param familyVersion       the family's version
     * @param parentVersion       the version it replaces
     * @param survivingHypothesisIds the surviving candidates
     * @param survivorCount       how many survive
     * @param priorSurvivingCount how many survived before
     * @param observationId       the observation that caused it
     * @param caseId              the case that recorded the observation
     * @param assignmentKey       the assignment the observation was made under
     * @param disposition         the disposition
     * @param reason              the reason in words
     * @param assumptions         the assumptions the model claims
     * @param scope               the scope the model claims
     * @param state               the lifecycle state
     * @param recordedAt          when it was written
     */
    public WorldModelRevision(String id, String version, String workspaceId, String episodeId,
                               long sequence, String environmentId, String familyId,
                               String familyVersion, String parentVersion,
                               List<String> survivingHypothesisIds, int survivorCount,
                               int priorSurvivingCount, String observationId, String caseId,
                               String assignmentKey, String disposition, String reason,
                               String assumptions, String scope, String state, String recordedAt) {
        this(id, version, workspaceId, episodeId, sequence, environmentId, "", familyId,
                familyVersion, parentVersion, survivingHypothesisIds, survivorCount,
                priorSurvivingCount, observationId, caseId, assignmentKey, disposition, reason,
                assumptions, scope, state, recordedAt);
    }

    public WorldModelRevision {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a world model revision needs a model identity");
        }
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("a world model revision needs a version");
        }
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("a world model revision needs a workspace");
        }
        survivingHypothesisIds = survivingHypothesisIds == null
                ? List.of() : List.copyOf(survivingHypothesisIds);
        reason = reason == null ? "" : reason;
        assumptions = assumptions == null ? "" : assumptions;
        scope = scope == null ? "" : scope;
        state = state == null ? STATE_ACTIVE : state;
        disposition = disposition == null ? "" : disposition;
        epoch = epoch == null ? "" : epoch;
    }

    /** Whether this version is the one the model currently is. */
    public boolean isCurrent() {
        return STATE_ACTIVE.equals(state) || isInsufficient();
    }

    /** Whether this version declares the model insufficient. */
    public boolean isInsufficient() {
        return state != null && state.startsWith(STATE_INSUFFICIENT);
    }

    /**
     * Whether this version was produced by an observation.
     *
     * <p>The initial model of a family was not: it is the family itself, before anything was
     * observed. A reader that cannot tell the two apart cannot tell what an observation did.</p>
     *
     * @return true when the version names the observation that caused it
     */
    public boolean hasObservation() {
        return observationId != null && !observationId.isBlank();
    }

    /**
     * The content of the version, WITHOUT the lifecycle state and WITHOUT the timestamp.
     *
     * <p>The state is the one column that moves: a version is inserted active and is retired
     * when its successor arrives. Everything else is written once and never rewritten, and this
     * comparison is what makes a repeated write of the same version a no-op rather than a
     * second effect, and a write of the same version with different content an explicit
     * conflict.</p>
     *
     * <p><b>The timestamp is excluded on purpose.</b> A retry is the SAME version written
     * again, and a retry carries a new timestamp — comparing the timestamp would turn every
     * honest retry into a conflict, which is the opposite of what idempotency means. The
     * timestamp says WHEN a row was written; the content says WHAT it says, and it is the
     * content that a reader compares.</p>
     *
     * @return the comparable content
     */
    public List<String> content() {
        return List.of(version, workspaceId, episodeId, Long.toString(sequence), environmentId,
                epoch == null ? "" : epoch,
                familyId, familyVersion, parentVersion == null ? "" : parentVersion,
                String.join(",", survivingHypothesisIds), Integer.toString(survivorCount),
                Integer.toString(priorSurvivingCount),
                observationId == null ? "" : observationId,
                caseId == null ? "" : caseId,
                assignmentKey == null ? "" : assignmentKey,
                disposition, reason, assumptions, scope);
    }
}
