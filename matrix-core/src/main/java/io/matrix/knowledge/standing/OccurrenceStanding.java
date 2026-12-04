package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — the epistemic standing of ONE occurrence of a canonical case.
 *
 * <p><b>Why an occurrence has a standing of its own.</b> The canonical case is the IDENTITY of
 * a fact: "the lamp was on under power=1,switch=1" is the same case in every later episode, and
 * that identity is what makes learning possible at all. But a case is not an act of observing.
 * Two episodes may see the same fact through channels that fail differently, and the two acts
 * may deserve different verdicts: one may be well corroborated and the other may be the only
 * reason the model went wrong. A verdict that lives on the case cannot say that — it is one
 * verdict for every act of seeing the same fact, so a single bad act condemns every act and a
 * single good act launders them all.</p>
 *
 * <p><b>Why this is not {@code ObservationDisposition}.</b> The disposition answers "may this
 * observation constrain the active model", and it is the model's own bookkeeping: a session
 * decides it from the prediction history it has, and it may be wrong. The standing answers a
 * different question: "does an INDEPENDENT piece of evidence support this act of observing, and
 * is it still applicable". Standing is therefore never inferred from agreement with the prior,
 * from repetition of the same channel, or from the fact that the observation was recorded.
 * Absence of a standing is not a rejection — it is the absence of evidence, and the ordinary
 * behaviour of the system continues exactly as before it.</p>
 *
 * <p><b>The states.</b></p>
 * <ul>
 *   <li>{@link #ADMITTED} — an independent, attributable and applicable piece of evidence
 *       supports this occurrence. The occurrence may constrain the model, and an elimination
 *       that rests on it may be called VERIFIED.</li>
 *   <li>{@link #REJECTED} — an independent piece of evidence contradicts this occurrence, or
 *       the adjudication itself was not admissible. The occurrence is kept in the history and
 *       it does NOT constrain the model. Only THIS occurrence is rejected: the other
 *       occurrences of the same canonical case keep whatever standing they have.</li>
 *   <li>{@link #UNRESOLVED} — the evidence exists but does not settle the question: it failed,
 *       it was ambiguous, it came from the same failure domain, it was bound to another
 *       environment or epoch, or no independent evidence was available at all. The occurrence
 *       stays what it was — it is neither certified nor condemned, and no verification may
 *       rest on it.</li>
 * </ul>
 *
 * <p><b>Why UNRESOLVED is the conservative default.</b> A record whose standing cannot be
 * established is UNRESOLVED, exactly as a record whose disposition cannot be established is
 * UNRESOLVED in the micro-world. The asymmetry is deliberate: an unknown standing must never
 * become a certificate.</p>
 */
public enum OccurrenceStanding {

    /** An independent and applicable piece of evidence supports this occurrence. */
    ADMITTED,

    /** An independent piece of evidence contradicts this occurrence, or the adjudication was inadmissible. */
    REJECTED,

    /** The evidence does not settle the question. Nothing may be certified on this basis. */
    UNRESOLVED;

    /**
     * Whether this standing lets the occurrence constrain the active model.
     *
     * <p>Only an ADMITTED occurrence carries that power. A REJECTED one must not, and an
     * UNRESOLVED one must not either: the provisional behaviour of the system is preserved by
     * letting the observation constrain the model EXACTLY AS BEFORE, and the difference is
     * that no verification may be claimed on its basis.</p>
     *
     * @return true when the occurrence may constrain the model
     */
    public boolean constrainsModel() {
        return this == ADMITTED;
    }

    /**
     * Whether this standing is a certified refutation of the occurrence.
     *
     * @return true when the occurrence has been refuted by independent evidence
     */
    public boolean refutes() {
        return this == REJECTED;
    }

    /**
     * Whether this standing may carry a VERIFIED elimination.
     *
     * <p>Only an ADMITTED occurrence may: a verified elimination is a claim about the world,
     * and it needs evidence that stands on its own. An UNRESOLVED occurrence is ordinary
     * learning and nothing more.</p>
     *
     * @return true when a verified elimination may rest on this standing
     */
    public boolean certifies() {
        return this == ADMITTED;
    }

    /**
     * The standing of an occurrence whose standing cannot be established.
     *
     * @return {@link #UNRESOLVED}
     */
    public static OccurrenceStanding conservativeDefault() {
        return UNRESOLVED;
    }
}
