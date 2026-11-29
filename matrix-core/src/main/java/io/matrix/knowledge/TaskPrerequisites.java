package io.matrix.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * CRJ-01 / EPISTEMIC-NECESSITY — what a task needs, derived experimentally.
 *
 * <p><b>What this is.</b> The evidence a task cannot be done without, derived from the
 * workspace's own reading of that task. It is <b>not</b> a list of the claims a reading
 * reached: a reading reaches what is <i>relevant</i>, and a task needs what is
 * <i>necessary</i>, and the two are different. The previous milestone measured the difference
 * — a scope that held the first cited claim was admitted while the answer it served was missing
 * a claim the answer needed — and this record is the other side of that measurement.</p>
 *
 * <p><b>How it is derived.</b> By <b>leave-one-source-out ablation</b> of the workspace's own
 * reading:</p>
 * <ol>
 *   <li>the <b>reference answer</b> is the workspace's own reading of the task over the whole
 *       view;</li>
 *   <li>{@code P} is the set of propositions that answer states, and {@code D} is the set of
 *       sources that hold a claim stating a proposition of {@code P};</li>
 *   <li>{@code S*} is the <b>inclusion-minimal</b> subset of {@code D} that still reproduces
 *       {@code P} — computed by dropping, one source at a time in a fixed order, every source
 *       whose removal leaves {@code P} intact;</li>
 *   <li>a claim of the reference answer is a <b>requirement</b> iff its source is in
 *       {@code S*} <b>and</b> its proposition is not stated by any claim of {@code S*} without
 *       that source — that is, iff the source cannot be dropped;</li>
 *   <li>a requirement whose proposition is <b>also</b> stated by a claim of another source
 *       that can carry it alone yields an <b>alternative sufficient set</b>.</li>
 * </ol>
 *
 * <p><b>Why sources and not claims.</b> A competence's scope is a set of <b>sources</b>, so a
 * requirement that could only be expressed at the claim level would not answer the question the
 * scope is asked. Ablating at the source level asks the question the scope asks: which
 * documents does this task actually rest on.</p>
 *
 * <p><b>What this does NOT contain.</b> No threshold, no coverage number, no confidence, no
 * oracle label and no case identifier. The derivation sees the workspace and nothing else.</p>
 *
 * @param taskKey             the task this belongs to: the question, the level and the view's
 *                            fingerprint, so a derivation is never reused for another task
 * @param necessary           the requirements that are jointly necessary
 * @param alternatives        the other sufficient sets, each a set of requirements
 * @param referencePropositions the propositions the reference answer stated
 * @param derivedBy           how the set was derived, in words
 * @param reason              why the set is what it is, in words a reader can act on
 * @param outcome             what the derivation came to: whether it could be made at all,
 *                            whether it produced a sufficient set, whether the answer's
 *                            dependency was found broken, or whether the accounts disagree
 */
public record TaskPrerequisites(
        String taskKey,
        List<EvidenceRequirement> necessary,
        List<List<EvidenceRequirement>> alternatives,
        List<String> referencePropositions,
        String derivedBy,
        String reason,
        PrerequisiteOutcome outcome) {

    /** The name of the derivation, so that a reader can see how the set was produced. */
    public static final String DERIVATION =
            "leave-one-source-out ablation of the workspace's own reading";

    /**
     * The name of the answer-dependency derivation.
     *
     * <p><b>What this is.</b> The task's necessary evidence read from the workspace's own
     * <b>recorded structure</b> — the inferences the workspace holds — rather than from the reach
     * of the workspace's own reading. A claim the answer carries but that no recorded inference
     * depends upon is <b>evidence</b>, not a requirement; and a premise the reading never reached
     * is still a requirement, because the conclusion rests on it.</p>
     */
    public static final String ANSWER_DEPENDENCY =
            "the answer's recorded dependency: the workspace's own valid inferences";

    /**
     * The name of the entailment derivation.
     *
     * <p><b>What this is.</b> The task's necessary evidence decided by the <b>exact</b>
     * entailment checker: the minimal set of premises from which the goal follows, and every
     * other set that does the same job. The outcomes are independently checkable, because the
     * checker enumerates every valuation and answers VALID, INVALID or UNDECIDED and nothing
     * else.</p>
     */
    public static final String ENTAILMENT_DEPENDENCY =
            "the exact entailment of the goal from the candidate premises";

    public TaskPrerequisites {
        necessary = List.copyOf(necessary == null ? List.of() : necessary);
        List<List<EvidenceRequirement>> copied = new ArrayList<>();
        for (List<EvidenceRequirement> alternative : alternatives == null ? List.<List<EvidenceRequirement>>of()
                : alternatives) {
            copied.add(List.copyOf(alternative == null ? List.of() : alternative));
        }
        alternatives = List.copyOf(copied);
        referencePropositions =
                List.copyOf(referencePropositions == null ? List.of() : referencePropositions);
        derivedBy = derivedBy == null ? DERIVATION : derivedBy;
        reason = reason == null ? "" : reason;
        outcome = outcome == null
                ? (necessary.isEmpty() ? PrerequisiteOutcome.UNAVAILABLE
                        : PrerequisiteOutcome.SUFFICIENT)
                : outcome;
    }

    /**
     * The record as it was before the outcome was recorded.
     *
     * <p><b>Why the older shape still works.</b> The outcome is inferred from the set: a
     * derivation that produced requirements produced a sufficient set, and a derivation that
     * produced none could not decide. **This constructor is not a way of saying "unavailable"
     * about a derivation that ran** — a caller that means that says so with
     * {@link #none(String, String, String)} or with the seven-argument form.</p>
     *
     * @param taskKey              the task
     * @param necessary            the requirements
     * @param alternatives         the other sufficient sets
     * @param referencePropositions the propositions the reference answer stated
     * @param derivedBy            how the set was derived
     * @param reason               why the set is what it is
     */
    public TaskPrerequisites(String taskKey, List<EvidenceRequirement> necessary,
            List<List<EvidenceRequirement>> alternatives, List<String> referencePropositions,
            String derivedBy, String reason) {
        this(taskKey, necessary, alternatives, referencePropositions, derivedBy, reason,
                (necessary == null || necessary.isEmpty()) ? PrerequisiteOutcome.UNAVAILABLE
                        : PrerequisiteOutcome.SUFFICIENT);
    }

    /**
     * Every sufficient set: the necessary one and the alternatives.
     *
     * @return the sufficient sets, the necessary one first
     */
    public List<List<EvidenceRequirement>> sufficientSets() {
        List<List<EvidenceRequirement>> sets = new ArrayList<>();
        if (!necessary.isEmpty()) {
            sets.add(necessary);
        }
        sets.addAll(alternatives);
        return List.copyOf(sets);
    }

    /**
     * The requirement that names a claim.
     *
     * @param claimId the claim's identifier
     * @return the requirement, or null when the set does not name it
     */
    public EvidenceRequirement requirement(String claimId) {
        if (claimId == null) {
            return null;
        }
        for (EvidenceRequirement requirement : necessary) {
            if (requirement.claimId().equals(claimId)) {
                return requirement;
            }
        }
        for (List<EvidenceRequirement> alternative : alternatives) {
            for (EvidenceRequirement requirement : alternative) {
                if (requirement.claimId().equals(claimId)) {
                    return requirement;
                }
            }
        }
        return null;
    }

    /**
     * The claim identifiers of every requirement of every sufficient set.
     *
     * @return the identifiers
     */
    public Set<String> claimIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (EvidenceRequirement requirement : necessary) {
            ids.add(requirement.claimId());
        }
        for (List<EvidenceRequirement> alternative : alternatives) {
            for (EvidenceRequirement requirement : alternative) {
                ids.add(requirement.claimId());
            }
        }
        return Set.copyOf(ids);
    }

    /**
     * The prerequisites of a task the workspace cannot answer at all.
     *
     * <p><b>The outcome is UNAVAILABLE and not INVALIDATED.</b> An empty set here means the
     * derivation <b>could not be made</b> — and the absence of derivation metadata is <b>not</b>
     * evidence that the task's evidence is invalid. A caller that has <b>found</b> the evidence
     * invalid says so with {@link #invalidated(String, String, String)}.</p>
     *
     * @param taskKey the task
     * @param reason  why the task has no requirements
     * @return the empty set, with the reason
     */
    public static TaskPrerequisites none(String taskKey, String reason) {
        return new TaskPrerequisites(taskKey, List.of(), List.of(), List.of(), DERIVATION, reason,
                PrerequisiteOutcome.UNAVAILABLE);
    }

    /**
     * The prerequisites of a task the workspace cannot answer at all, named by the derivation
     * that could not produce them.
     *
     * @param taskKey   the task
     * @param reason    why the task has no requirements
     * @param derivedBy how the set was derived, in words
     * @return the empty set, with the reason
     */
    public static TaskPrerequisites none(String taskKey, String reason, String derivedBy) {
        return new TaskPrerequisites(taskKey, List.of(), List.of(), List.of(), derivedBy, reason,
                PrerequisiteOutcome.UNAVAILABLE);
    }

    /**
     * The prerequisites of a task whose evidence the derivation found <b>invalid</b>.
     *
     * <p><b>Why this is not {@link #none(String, String)}.</b> The empty set of
     * {@code none} says the derivation could not be made, and the incumbent's verdict then
     * stands. The empty set of <b>this</b> says the derivation <b>ran</b> and found that a
     * premise the answer rests on has been withdrawn — and a scope whose evidence is known
     * invalid must <b>not</b> be admitted by that fallback.</p>
     *
     * @param taskKey   the task
     * @param reason    why the task's evidence cannot be relied upon
     * @param derivedBy how the set was derived, in words
     * @return the empty set, with the reason and the INVALIDATED outcome
     */
    public static TaskPrerequisites invalidated(String taskKey, String reason, String derivedBy) {
        return new TaskPrerequisites(taskKey, List.of(), List.of(), List.of(), derivedBy, reason,
                PrerequisiteOutcome.INVALIDATED);
    }

    /**
     * The prerequisites of a task whose evidence the accounts disagree about.
     *
     * <p><b>Why the requirement set is not emptied.</b> A conflict says that the accounts of the
     * conclusion <b>do not all hold</b> — one of them still does. The account that holds carries
     * the requirement set, and a scope that carries it may do the task on it. An empty set here
     * would have handed the scope straight back to the incumbent's fallback, which knows nothing
     * about the accounts, and the fallback is exactly what a conflict must not reach.</p>
     *
     * @param taskKey      the task
     * @param necessary    the requirements the account that holds carries
     * @param alternatives the other sufficient sets, each a set of requirements
     * @param reason       why the accounts disagree
     * @param derivedBy    how the set was derived, in words
     * @return the set, with the reason and the CONFLICTING outcome
     */
    public static TaskPrerequisites conflicting(String taskKey, List<EvidenceRequirement> necessary,
            List<List<EvidenceRequirement>> alternatives, String reason, String derivedBy) {
        return new TaskPrerequisites(taskKey, necessary, alternatives, List.of(), derivedBy, reason,
                PrerequisiteOutcome.CONFLICTING);
    }
}
