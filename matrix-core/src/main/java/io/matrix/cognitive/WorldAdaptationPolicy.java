package io.matrix.cognitive;

import io.matrix.cognitive.microworld.HypothesisSpace;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the opt-in configuration of the adaptation mechanism.
 *
 * <h2>What this policy is, and what it is not</h2>
 *
 * <p>The mechanism adds a second durable artefact — the adaptation ledger — and one new
 * behaviour on the served route: when the world disagrees with a <b>settled</b> prediction, the
 * mechanism may spend an <b>authorised</b> observation to find out what the disagreement
 * means, and it may establish a new <b>epoch</b> when the evidence justifies one.</p>
 *
 * <p><b>The policy is not a permission.</b> It widens nothing: the probe's authorization gate
 * is unconditional on the served route, and every probe the mechanism causes — including the
 * investigation probes — goes through that same gate exactly as the learning probes do. The
 * policy says which <b>model</b> the cycle reasons with, which <b>epoch</b> it is in, and how
 * much the mechanism is allowed to spend on discrimination.</p>
 *
 * <p><b>The policy does not grant the family any new candidate.</b> The family is frozen
 * before the mechanism exists, it is never expanded, and a change the family cannot represent
 * is an <b>insufficiency</b> — not a licence to add candidates. The mechanism's own record of
 * that fact is the {@link WorldAdaptationEvent#KIND_FAMILY_MISSPECIFICATION} event.</p>
 *
 * <h2>The trusted announcement</h2>
 *
 * <p>A world may announce that it has entered a new regime. The announcement carries the
 * <b>regime identity</b> and nothing else — never the rule, never a corner, never an
 * outcome. It is <b>trusted</b> in the sense that the mechanism does not spend observations
 * checking it: a world that announces a regime is taken to have changed regime, and the
 * mechanism's job is to work out what the new regime <b>is</b>, which it does from
 * observations made after the change.</p>
 *
 * <p>An unannounced world is the harder case, and it is a separate arm of the experiment: the
 * mechanism must find the change by itself, and it must distinguish a <b>persistent rule
 * change</b> from a <b>transient fault</b> and from a <b>wrong prior</b>. Where the
 * observations cannot separate them, the mechanism keeps the ambiguity and abstains.</p>
 */
public record WorldAdaptationPolicy(
        String modelId,
        String familyId,
        String familyVersion,
        HypothesisSpace space,
        String assumptions,
        String scope,
        Set<String> reservedAssignmentKeys,
        boolean trustsAnnouncements,
        int maxProbesPerInvestigation,
        String environmentId) {

    /**
     * A policy with the OLD shape — no environment binding.
     *
     * <p>A blank environment id means the mechanism <b>cannot</b> check where an announcement
     * came from, and that is stated rather than assumed: the announcement is then trusted but
     * <b>unbound</b>, and the ledger says that too.</p>
     *
     * @param modelId       the model identity
     * @param familyId      the frozen family identity
     * @param familyVersion the frozen family's version
     * @param space         the candidate space
     * @param assumptions   the model's assumptions
     * @param scope         the model's scope
     * @param reserved      the reserved assignment keys
     * @param trusts        whether announcements are trusted
     * @param budget        the investigation budget
     */
    public WorldAdaptationPolicy(String modelId, String familyId, String familyVersion,
                                  HypothesisSpace space, String assumptions, String scope,
                                  Set<String> reserved, boolean trusts, int budget) {
        this(modelId, familyId, familyVersion, space, assumptions, scope, reserved, trusts,
                budget, "");
    }

    /**
     * Whether the mechanism can check where an announcement came from.
     *
     * @return true when the policy names the environment the model is bound to
     */
    public boolean environmentBound() {
        return environmentId != null && !environmentId.isBlank();
    }

    /** The number of probes a single investigation may spend when the policy does not say. */
    public static final int DEFAULT_MAX_PROBES_PER_INVESTIGATION = 3;

    public WorldAdaptationPolicy {
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("the adaptation policy needs a model identity");
        }
        if (familyId == null || familyId.isBlank()) {
            throw new IllegalArgumentException("the adaptation policy needs a family identity");
        }
        if (familyVersion == null || familyVersion.isBlank()) {
            throw new IllegalArgumentException("the adaptation policy needs a family version");
        }
        assumptions = assumptions == null ? "" : assumptions;
        scope = scope == null ? "" : scope;
        reservedAssignmentKeys = reservedAssignmentKeys == null || reservedAssignmentKeys.isEmpty()
                ? Set.of() : Set.copyOf(reservedAssignmentKeys);
        if (maxProbesPerInvestigation <= 0) {
            maxProbesPerInvestigation = DEFAULT_MAX_PROBES_PER_INVESTIGATION;
        }
        environmentId = environmentId == null ? "" : environmentId;
    }

    /**
     * The hypothesis space the model is built from.
     *
     * @return the space
     */
    public HypothesisSpace effectiveSpace() {
        return space == null ? HypothesisSpace.unbiased() : space;
    }

    /**
     * The assignments the learner may never propose.
     *
     * @return the reserved assignment keys
     */
    public Set<String> reservedAssignments() {
        return reservedAssignmentKeys;
    }

    /**
     * Whether this assignment is reserved.
     *
     * @param assignmentKey the canonical assignment key
     * @return true when the assignment may never be probed
     */
    public boolean isReserved(String assignmentKey) {
        return assignmentKey != null && reservedAssignmentKeys.contains(assignmentKey);
    }

    /**
     * The reason the mechanism writes into a ledger row.
     *
     * @return the reason prefix
     */
    public String reasonPrefix() {
        return "the family " + familyId + " " + familyVersion
                + " is the learner's PRIOR for the model " + modelId
                + "; it was frozen before the mechanism was implemented and it is never expanded";
    }

    /**
     * The scope the mechanism writes into a ledger row.
     *
     * @return the scope
     */
    public String scopeText() {
        return scope.isBlank() ? "the model " + modelId + " in the environment it is bound to"
                : scope;
    }

    /**
     * The reserved assignments together with the ones the world-model policy reserves.
     *
     * @param other the other policy's reserved assignments
     * @return the union
     */
    public Set<String> reservedAssignmentsWith(Set<String> other) {
        Set<String> all = new LinkedHashSet<>(reservedAssignmentKeys);
        if (other != null) {
            all.addAll(other);
        }
        return Set.copyOf(all);
    }
}
