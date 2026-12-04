package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — what an independent channel is asked to measure.
 *
 * <p>The request carries the circumstances of the measurement and nothing else. In
 * particular it carries NO expected answer: a channel that is told what the answer should be
 * is not a measurement but an echo, and a certificate that rests on an echo proves nothing.
 * The request also carries no label of the experiment, no membership of a family and no
 * identity of an arm, because a channel that knows which arm it is in can be tuned to the arm
 * and stops being independent of it.</p>
 *
 * @param assignmentKey the canonical key of the assignment being measured
 * @param environmentId the environment the measurement is made in
 * @param epoch         the epoch the measurement is made in
 * @param caseId        the canonical case the measurement is about, when it is known
 */
public record WitnessRequest(String assignmentKey, String environmentId, String epoch, String caseId) {

    public WitnessRequest {
        if (assignmentKey == null || assignmentKey.isBlank()) {
            throw new IllegalArgumentException("a witness request must name the assignment it measures");
        }
        if (environmentId == null || environmentId.isBlank()) {
            throw new IllegalArgumentException("a witness request must name its environment");
        }
    }
}
