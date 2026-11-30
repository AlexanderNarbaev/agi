package io.matrix.cognitive;

import io.matrix.cognitive.microworld.HypothesisSpace;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * CRJ-01 / WORLD-MODEL-REVISION — the opt-in configuration of the durable world-model
 * mechanism.
 *
 * <h2>Why the mechanism is opt-in</h2>
 *
 * <p>The mechanism adds a durable artefact, a version chain and a different prediction basis.
 * Every one of those changes what a reader of the record sees, so the wave that introduces it
 * is a <b>DEV mechanism wave</b> and the mechanism is <b>off unless an operator asked for
 * it</b>. With no policy the kernel behaves exactly as it did before: the unrestricted sixteen
 * candidates, the constant prediction basis, no row in the new table.</p>
 *
 * <p>The policy is <b>not</b> a permission. It widens nothing: the probe's authorization gate
 * is unconditional on the served route, and a policy cannot make a probe happen without the
 * gate's decision. The policy says which <b>model</b> the cycle reasons with and how that
 * model's versions are recorded — nothing about whether the cycle may act.</p>
 *
 * <h2>What the policy carries</h2>
 *
 * <ul>
 *   <li>the <b>model identity</b> the durable versions are keyed by;</li>
 *   <li>the <b>family identity and version</b> the model was built from — a restriction is a
 *       prior, and a prior has to be nameable;</li>
 *   <li>the <b>hypothesis space</b> itself; {@code null} means the production
 *       {@link HypothesisSpace#unbiased()} — the unrestricted sixteen — and the default is
 *       deliberately the <b>unrestricted</b> space;</li>
 *   <li>the <b>assumptions</b> and the <b>scope</b> the family claims, which every durable
 *       version repeats, so that a reader of a version knows what the model is a model
 *       <b>of</b>;</li>
 *   <li>the <b>reserved assignment</b> — the assignment that is never probed, never used for
 *       selection or learning, and answered prediction-only. {@code null} reserves
 *       nothing.</li>
 * </ul>
 *
 * <p>The family is <b>never</b> expanded by the mechanism: the space the policy names is the
 * space every version is built from, and the mechanism adds candidates to nothing.</p>
 */
public record WorldModelRevisionPolicy(
        String modelId,
        String familyId,
        String familyVersion,
        HypothesisSpace space,
        String assumptions,
        String scope,
        Set<String> reservedAssignmentKeys) {

    /**
     * A policy with the OLD shape — ONE reserved assignment.
     *
     * <p>The predecessor wave reserved exactly one assignment, and that is still what this
     * constructor means. The set-shaped policy exists because a wave with more than one
     * held-out assignment must be able to reserve all of them, and the reservation has to be
     * the SAME in every arm of an experiment — a disabled arm that can reach a held-out
     * assignment the enabled arms may not is not a matched arm.</p>
     *
     * @param modelId       the model identity
     * @param familyId      the frozen family identity
     * @param familyVersion the frozen family's version
     * @param space         the candidate space
     * @param assumptions   the model's assumptions
     * @param scope         the model's scope
     * @param reserved      the one reserved assignment key
     */
    public WorldModelRevisionPolicy(String modelId, String familyId, String familyVersion,
                                    HypothesisSpace space, String assumptions, String scope,
                                    String reserved) {
        this(modelId, familyId, familyVersion, space, assumptions, scope,
                reserved == null || reserved.isBlank() ? Set.of() : Set.of(reserved));
    }

    public WorldModelRevisionPolicy {
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("the world model needs an identity");
        }
        if (familyId == null || familyId.isBlank()) {
            throw new IllegalArgumentException("the family needs an identity");
        }
        if (familyVersion == null || familyVersion.isBlank()) {
            throw new IllegalArgumentException("the family needs a version");
        }
        assumptions = assumptions == null ? "" : assumptions;
        scope = scope == null ? "" : scope;
        reservedAssignmentKeys = reservedAssignmentKeys == null || reservedAssignmentKeys.isEmpty()
                ? Set.of() : Set.copyOf(reservedAssignmentKeys);
    }

    /**
     * The hypothesis space the model is built from.
     *
     * <p>The unrestricted sixteen when the policy names none: the restriction is opt-in and so
     * is the deviation from the production default.</p>
     *
     * @return the space
     */
    public HypothesisSpace effectiveSpace() {
        return space == null ? HypothesisSpace.unbiased() : space;
    }

    /**
     * The assignments the learner may never propose.
     *
     * <p>An empty set when nothing is reserved.</p>
     *
     * @return the reserved assignment keys
     */
    public Set<String> reservedAssignments() {
        if (reservedAssignmentKeys == null || reservedAssignmentKeys.isEmpty()) {
            return Set.of();
        }
        Set<String> reserved = new LinkedHashSet<>();
        reserved.addAll(reservedAssignmentKeys);
        return Set.copyOf(reserved);
    }

    /**
     * Whether this assignment is reserved.
     *
     * @param assignmentKey the canonical assignment key
     * @return true when the assignment may never be probed
     */
    public boolean isReserved(String assignmentKey) {
        return assignmentKey != null && reservedAssignments().contains(assignmentKey);
    }

    /**
     * The basis a prediction made from this model carries.
     *
     * <p>The basis names the <b>model</b> — not the mechanism that produced the number — and the
     * version is the durable version of that model. A prediction whose basis cannot be named is
     * not auditable and must not be made.</p>
     *
     * @return the basis string
     */
    public String basis() {
        return "world-model:" + modelId;
    }
}
