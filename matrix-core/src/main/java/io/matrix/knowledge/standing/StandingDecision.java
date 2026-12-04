package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — the verdict of the standing policy on one attestation.
 *
 * <p><b>Why the verdict carries a code and a reason.</b> "Rejected" alone does not say WHY,
 * and the reasons are not the same for the reader: a rejected occurrence because a witness
 * CONTRADICTED it is a statement about the world; a rejected occurrence because the
 * adjudication was MISBOUND is a statement about the request, and nothing about the world
 * follows from it. A durable record that cannot tell those apart would let a procedural
 * mistake be read later as a scientific finding. The code is the short, stable name of the
 * reason and the reason is the sentence a reader can audit.</p>
 *
 * <p><b>Why a decision may be inadmissible.</b> A decision that refuses a submission — because
 * it was bound to another occurrence, or because nobody was entitled to make it — is NOT a
 * verdict about the occurrence. Writing it as the occurrence's standing would let a
 * procedural mistake condemn a correct observation, and a reader of the durable record would
 * later read a mistake as a finding. An inadmissible decision therefore carries no standing to
 * write: it says that this submission was never evidence about this occurrence, and nothing
 * else.</p>
 *
 * @param standing   the standing the occurrence receives
 * @param code       the stable name of the reason
 * @param reason     the sentence a reader can audit
 * @param admissible whether the decision may be written as the occurrence's standing
 */
public record StandingDecision(OccurrenceStanding standing, String code, String reason,
        boolean admissible) {

    public StandingDecision {
        if (standing == null) {
            throw new IllegalArgumentException("a standing decision must say what it decides");
        }
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("a standing decision must carry a code");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("a standing decision must carry a reason");
        }
    }

    /** A decision that may be written as the standing of the occurrence. */
    public static StandingDecision of(OccurrenceStanding standing, String code, String reason) {
        return new StandingDecision(standing, code, reason, true);
    }

    /** A decision that refuses the submission and carries no standing. */
    public static StandingDecision refusing(String code, String reason) {
        return new StandingDecision(OccurrenceStanding.REJECTED, code, reason, false);
    }

    /** Whether this decision certifies the occurrence. */
    public boolean certifies() {
        return admissible && standing.certifies();
    }
}
