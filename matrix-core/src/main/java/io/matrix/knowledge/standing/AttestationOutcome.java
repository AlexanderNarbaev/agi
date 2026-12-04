package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — what an independent measurement channel says about an occurrence.
 *
 * <p><b>Why the outcome is separate from the measured value.</b> A channel that failed, or one
 * that could not decide, produces no measurement at all, and a system that treats "no answer"
 * as "the answer is what I expected" turns an absent instrument into evidence. The four states
 * keep the difference: two of them carry a measurement and two of them explicitly do not.</p>
 *
 * <p>The names say what they mean:</p>
 * <ul>
 *   <li>{@link #CONFIRMED} — the channel measured the value the occurrence reports.</li>
 *   <li>{@link #CONTRADICTED} — the channel measured a different value.</li>
 *   <li>{@link #FAILED} — the channel could not measure. There is no evidence.</li>
 *   <li>{@link #AMBIGUOUS} — the channel measured but could not decide. There is no evidence.</li>
 * </ul>
 *
 * <p><b>Why FAILED and AMBIGUOUS are not the same as CONTRADICTED.</b> A contradiction is
 * evidence and it is acted upon; a failure is the absence of evidence and it is not. Treating a
 * failure as a contradiction would let a broken instrument condemn a correct observation, and
 * treating it as a confirmation would let a broken instrument certify anything.</p>
 */
public enum AttestationOutcome {

    /**
     * The channel produced a measurement, and nobody has compared it with the observation yet.
     *
     * <p>This is what a CHANNEL reports. A channel that knows what the primary channel said
     * would be comparing itself to the thing it is supposed to check, and it would be one
     * channel wearing two hats. The comparison belongs to the layer that holds both sides —
     * the kernel and the standing policy — and until it is made, the measurement carries no
     * verdict.</p>
     */
    MEASURED,

    /** The channel measured the value the occurrence reports. */
    CONFIRMED,

    /** The channel measured a value other than the one the occurrence reports. */
    CONTRADICTED,

    /** The channel could not measure. No evidence was produced. */
    FAILED,

    /** The channel measured but could not decide. No evidence was produced. */
    AMBIGUOUS;

    /**
     * Whether this outcome carries a measurement at all.
     *
     * @return true when a measurement was produced
     */
    public boolean carriesMeasurement() {
        return this == MEASURED || this == CONFIRMED || this == CONTRADICTED;
    }
}
