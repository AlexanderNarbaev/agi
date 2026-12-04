package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — what an independent channel says when it is asked.
 *
 * <p>The reading carries the channel's own identity and the failure domain it declares, so
 * that the policy can ask the only question that matters about independence: does this
 * channel fail together with the one the observation came from? A reading that names no
 * failure domain names no independence either, and the policy treats it as undeclared.</p>
 *
 * <p>The reading carries the outcome as well as the value, because a channel that failed has
 * no value to report, and a system that reads a missing value as "agrees with the prior" turns
 * an absent instrument into evidence.</p>
 *
 * <p><b>Why the reading carries no verdict.</b> A channel that knows what the primary channel
 * reported would be comparing itself to the thing it is supposed to check, and a channel that
 * reports "yes, it agrees" is reporting a comparison it is not entitled to make. The reading
 * therefore says only what the channel itself knows: that it MEASURED a value, or that it
 * could not. Whether the measurement agrees with the observation is decided by the layer that
 * holds both sides.</p>
 *
 * <p><b>Why the reading names the assignment.</b> A measurement is a measurement OF something,
 * and a channel that is asked about one corner and answers about another has measured
 * something else. The reading therefore says which assignment it measured, so that the layer
 * that holds both sides can compare it with the assignment the occurrence observed. A channel
 * that reports a value for an assignment it did not measure would otherwise certify a corner
 * of the world nobody looked at.</p>
 *
 * @param measuredValue    the value the channel measured, when it measured one
 * @param sourceId         the identity of the channel
 * @param failureDomainId  the failure domain the channel declares
 * @param outcome          what the channel says: MEASURED, FAILED or AMBIGUOUS
 * @param note             a sentence the channel adds, when it has one
 * @param assignmentKey    the assignment the channel measured
 */
public record WitnessReading(
        String measuredValue,
        String sourceId,
        String failureDomainId,
        AttestationOutcome outcome,
        String note,
        String assignmentKey) {

    public WitnessReading {
        if (outcome == null) {
            throw new IllegalArgumentException("a witness reading must say what the channel found");
        }
        if (outcome.carriesMeasurement()
                && (measuredValue == null || measuredValue.isBlank())) {
            throw new IllegalArgumentException("a witness reading that carries a measurement must carry a value");
        }
        if (outcome.carriesMeasurement()
                && (sourceId == null || sourceId.isBlank())) {
            throw new IllegalArgumentException("a witness reading must name the channel that produced it");
        }
        if (outcome.carriesMeasurement()
                && (failureDomainId == null || failureDomainId.isBlank())) {
            throw new IllegalArgumentException("a witness reading must declare the failure domain of its channel");
        }
    }

    /**
     * The legacy shape of a reading: one that does not name the assignment it measured.
     *
     * <p>It is kept so that a record of the past stays readable. Such a reading carries no
     * measurement that can be bound to an assignment, and the policy leaves the question open
     * when it meets one.</p>
     *
     * @param measuredValue   the value the channel measured, when it measured one
     * @param sourceId        the identity of the channel
     * @param failureDomainId the failure domain the channel declares
     * @param outcome         what the channel says
     * @param note            a sentence the channel adds, when it has one
     */
    public WitnessReading(String measuredValue, String sourceId, String failureDomainId,
            AttestationOutcome outcome, String note) {
        this(measuredValue, sourceId, failureDomainId, outcome, note, "");
    }

    /** A reading by a channel that measured a value. */
    public static WitnessReading measured(String assignmentKey, String measuredValue, String sourceId,
            String failureDomainId, String note) {
        return new WitnessReading(measuredValue, sourceId, failureDomainId,
                AttestationOutcome.MEASURED, note, assignmentKey);
    }

    /** A reading by a channel that could not measure. */
    public static WitnessReading failed(String assignmentKey, String sourceId, String failureDomainId,
            String note) {
        return new WitnessReading(null, sourceId, failureDomainId, AttestationOutcome.FAILED, note,
                assignmentKey);
    }

    /** A reading by a channel that measured but could not decide. */
    public static WitnessReading ambiguous(String assignmentKey, String sourceId,
            String failureDomainId, String note) {
        return new WitnessReading(null, sourceId, failureDomainId, AttestationOutcome.AMBIGUOUS, note,
                assignmentKey);
    }
}
