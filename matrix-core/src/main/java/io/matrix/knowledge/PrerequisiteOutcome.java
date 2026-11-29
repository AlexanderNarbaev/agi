package io.matrix.knowledge;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — what the derivation of a task's prerequisites came to.
 *
 * <p><b>Why this exists.</b> The prior milestone's derivation could only say two things: it
 * produced a set of requirements, or it produced <b>nothing</b>. Both were written the same way
 * — an empty requirement list — and the rule that read them could therefore not tell
 * <b>"the derivation could not be made"</b> from <b>"the derivation ran and found that the
 * premise the answer rests on has been withdrawn"</b>. The rule fell back to the incumbent's
 * verdict in both cases, and the fallback is <b>unsafe</b> in the second: a scope whose
 * evidence is <b>known invalid</b> was admitted because a source was still present.
 *
 * <p>This enum is the missing distinction. It is <b>four</b> values, and each one has a
 * <b>different production signal</b>:</p>
 *
 * <ul>
 *   <li>{@link #UNAVAILABLE} — <b>the derivation could not be made.</b> The workspace holds no
 *       recorded inference about this task, or its own reading reaches nothing, or the theory is
 *       past the checker's budget. <b>This is the absence of derivation metadata, and the absence
 *       of metadata is NOT evidence of invalidity.</b> The rule cannot decide, and the
 *       incumbent's verdict stands — exactly as the prior milestone's convention said.</li>
 *   <li>{@link #SUFFICIENT} — <b>the derivation ran and produced a sufficient set.</b> The scope
 *       is then measured against that set: carried → served; not carried → refused with the
 *       missing requirements <b>named</b>.</li>
 *   <li>{@link #INVALIDATED} — <b>the derivation ran and found the dependency broken.</b> A
 *       premise the answer's conclusion rests on has been <b>withdrawn</b>
 *       ({@link ClaimStatus#SUPERSEDED} or {@link ClaimStatus#REFUTED}, i.e.
 *       {@link EpistemicPolicy#isWithdrawn}), so the recorded inference that would carry the
 *       answer's evidence <b>no longer holds</b>. <b>This is a known-invalid prerequisite, and it
 *       must not pass through the incumbent's fallback.</b></li>
 *   <li>{@link #CONFLICTING} — <b>the derivation ran and found the accounts disagree.</b> Two
 *       recorded inferences bear on the same conclusion of the answer and they do not both hold
 *       — one holds and the other does not — or a claim the answer's dependency rests on is
 *       {@link ClaimStatus#CONTESTED}, or the workspace itself records a
 *       {@link Contradiction} between two of the claims the answer's evidence rests on. The
 *       workspace cannot show that the answer rests on one account rather than the other, and it
 *       says so — <b>but it does not refuse a scope that carries one whole intact account.</b>
 *       The dispute is a fact about the workspace, and the scope that carries a route which
 *       still holds may serve the task on it; what the dispute forbids is the
 *       <b>incumbent's fallback</b>, which knows nothing about the accounts at all.</li>
 * </ul>
 *
 * <p><b>The two errors this enum exists to prevent.</b> A <b>known invalid</b> prerequisite must
 * not pass via the anchor fallback, and <b>absence of derivation metadata</b> must not be treated
 * as evidence of invalidity. The first is what {@link #INVALIDATED} is for; the second is what
 * {@link #UNAVAILABLE} is for. The asymmetry between them is the whole content of this enum, and
 * it is tested in both directions.</p>
 *
 * <p><b>The two families compute {@link #INVALIDATED} against different references, and this
 * enum does not hide that.</b> The <b>document</b> family re-checks every recorded inference
 * over the workspace's <b>live claims</b>, so its `INVALIDATED` says "a premise the answer rests
 * on was <b>taken back</b>, and no other account of that conclusion holds". The
 * <b>exact-entailment</b> family trusts the workspace's <b>own recorded verdict</b>
 * ({@link DerivationStatus#DERIVED_INVALID}), so its `INVALIDATED` says "every rule that reaches
 * the goal is <b>recorded</b> as an inference that did not hold". <b>The same name, two different
 * facts.</b> What the two families share is the outcome vocabulary, the record and the decision
 * rule — not the reference the outcome is computed against.</p>
 *
 * <p><b>What this enum is not.</b> It is not a confidence, not a score, not a threshold and not a
 * policy. It says what the derivation <b>found</b>, and the rule decides what to do with it.</p>
 */
public enum PrerequisiteOutcome {

    /** The derivation could not be made — the absence of metadata, not evidence of invalidity. */
    UNAVAILABLE,

    /** The derivation ran and produced a sufficient set of the task's evidence. */
    SUFFICIENT,

    /** The derivation ran and found the answer's dependency broken by a withdrawn premise. */
    INVALIDATED,

    /** The derivation ran and found that the accounts of the answer's evidence disagree. */
    CONFLICTING;

    /**
     * Whether the derivation came to anything at all.
     *
     * @return whether the outcome carries a decided result
     */
    public boolean decided() {
        return this != UNAVAILABLE;
    }

    /**
     * Whether the outcome says the answer's evidence cannot be relied upon at all.
     *
     * <p><b>Only {@link #INVALIDATED} forbids.</b> An invalidated dependency is one whose
     * <b>only</b> account rests on a premise the workspace took back: there is nothing left for
     * the answer to rest on, and a scope whose evidence is known invalid must not pass through
     * the incumbent's fallback.</p>
     *
     * <p><b>{@link #CONFLICTING} does not forbid, and the difference is deliberate.</b> A
     * conflict means that the workspace's accounts <b>do not all hold</b> — one of them still
     * does. A scope that carries that one whole intact account can do the task, and refusing it
     * because a <b>rival</b> account could not be checked is the over-strictness the independent
     * adversarial review of 2026-11-29 measured. The conflict is therefore <b>reported</b> — in
     * the outcome and in the reason — and the requirement set decides, exactly as it does for
     * {@link #SUFFICIENT}. What a conflict forbids is the incumbent's fallback, because the
     * fallback knows nothing about the accounts.</p>
     *
     * @return whether the outcome forbids serving the task
     */
    public boolean forbids() {
        return this == INVALIDATED;
    }
}
