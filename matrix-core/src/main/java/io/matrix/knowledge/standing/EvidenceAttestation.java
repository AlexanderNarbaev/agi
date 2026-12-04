package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — ONE act of independent measurement, bound to ONE occurrence.
 *
 * <p><b>What an attestation is.</b> It is the record that a second channel, with its own
 * identity and its own failure domain, measured the same thing the occurrence reports, at the
 * same moment, in the same environment, in the same epoch, under the same model revision, and
 * that the measurement was requested by an identified principal in an identified request.</p>
 *
 * <p><b>Why every binding is here and not implied.</b> Authentication is not correctness: a
 * signed message from a trusted channel says who sent it, not that the world was as reported.
 * Authorization is not evidence: the fact that a principal was allowed to ask does not make the
 * answer right. Durability is not admissibility: the fact that the record survived a restart
 * does not make it applicable. Repetition is not independence: the same channel asked twice
 * says one thing twice. Every one of those is a way to mistake the FORM of evidence for its
 * substance, and the only defence is to bind the substance explicitly — hence the occurrence,
 * the case, the environment, the epoch, the revision, the principal and the request are all
 * carried here rather than inferred from context.</p>
 *
 * <p><b>Why the failure domain is carried.</b> Two channels with different names may fail
 * together: common instrumentation, common calibration, common supervision, common upstream
 * data. Independence is therefore a claim about a FAILURE DOMAIN, not about an identity, and
 * the domain is the thing the policy compares. Two channels that share a domain are one piece
 * of evidence however many names they wear.</p>
 *
 * <p><b>Why the model revision is carried but does not disqualify.</b> A model revision does
 * not necessarily invalidate evidence about an unchanged world: the world did not change
 * because the model did. The revision is therefore part of the binding — the record says which
 * revision was in force — but a difference in revision alone does not make the evidence
 * inapplicable. The ENVIRONMENT and the EPOCH do: a change there means the world, or the
 * regime, may have changed under the observation.</p>
 *
 * <p><b>Why the assignment is carried.</b> A measurement is a measurement OF something: the
 * channel measured one assignment of the world, and a record that does not say which one
 * cannot be compared with the assignment the occurrence observed. The assignment is therefore
 * part of the binding, and a measurement of another assignment is not evidence about this
 * occurrence at all — it is evidence about a different corner of the world, and admitting it
 * here would certify a fact nobody measured.</p>
 *
 * @param attestationId    the stable identifier of this attestation; unique
 * @param workspaceId      the workspace
 * @param occurrenceId     the occurrence this attestation is about
 * @param caseId           the canonical case that occurrence observed
 * @param sourceId         the identity of the measuring channel
 * @param failureDomainId  the failure domain the channel belongs to
 * @param measuredValue    the value the channel measured, when it measured one
 * @param environmentId    the environment the measurement was made in
 * @param epoch            the epoch the measurement was made in
 * @param modelRevisionId  the model revision that was in force, when it is known
 * @param principal        the authorised principal the measurement was requested by
 * @param requestId        the request the measurement belongs to
 * @param outcome          what the channel says
 * @param recordedAt       when the attestation was recorded
 * @param measuredAssignment the assignment the channel MEASURED
 */
public record EvidenceAttestation(
        String attestationId,
        String workspaceId,
        String occurrenceId,
        String caseId,
        String sourceId,
        String failureDomainId,
        String measuredValue,
        String environmentId,
        String epoch,
        String modelRevisionId,
        String principal,
        String requestId,
        AttestationOutcome outcome,
        String recordedAt,
        String measuredAssignment) {

    public EvidenceAttestation {
        if (attestationId == null || attestationId.isBlank()) {
            throw new IllegalArgumentException("an attestation id must not be blank");
        }
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("an attestation workspace id must not be blank");
        }
        if (occurrenceId == null || occurrenceId.isBlank()) {
            throw new IllegalArgumentException("an attestation must name the occurrence it is about");
        }
        if (caseId == null || caseId.isBlank()) {
            throw new IllegalArgumentException("an attestation must name the case it is about");
        }
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("an attestation must name the channel that produced it");
        }
        if (failureDomainId == null || failureDomainId.isBlank()) {
            throw new IllegalArgumentException("an attestation must name the failure domain of its channel");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("an attestation must say what its channel found");
        }
        if (recordedAt == null || recordedAt.isBlank()) {
            throw new IllegalArgumentException("an attestation must say when it was recorded");
        }
        if (outcome.carriesMeasurement() && (measuredValue == null || measuredValue.isBlank())) {
            throw new IllegalArgumentException("an attestation that carries a measurement must carry a value");
        }
    }

    /**
     * The legacy shape of an attestation: a measurement that does not name the assignment it
     * was made at.
     *
     * <p><b>Why the legacy shape is kept.</b> Records written before the assignment binding
     * existed are LEGACY EVIDENCE, and they are not to be rewritten: a record that named an
     * assignment it never measured would be a falsification of the past. Such a record is
     * therefore admitted into existence with NO assignment binding, and the policy leaves the
     * question open when it meets one — an unbound measurement settles nothing, and nothing
     * about it is invented to make it settle something.</p>
     *
     * @param attestationId    the stable identifier of this attestation
     * @param workspaceId      the workspace
     * @param occurrenceId     the occurrence this attestation is about
     * @param caseId           the canonical case that occurrence observed
     * @param sourceId         the identity of the measuring channel
     * @param failureDomainId  the failure domain the channel belongs to
     * @param measuredValue    the value the channel measured, when it measured one
     * @param environmentId    the environment the measurement was made in
     * @param epoch            the epoch the measurement was made in
     * @param modelRevisionId  the model revision that was in force, when it is known
     * @param principal        the authorised principal the measurement was requested by
     * @param requestId        the request the measurement belongs to
     * @param outcome          what the channel says
     * @param recordedAt       when the attestation was recorded
     */
    public EvidenceAttestation(String attestationId, String workspaceId, String occurrenceId,
            String caseId, String sourceId, String failureDomainId, String measuredValue,
            String environmentId, String epoch, String modelRevisionId, String principal,
            String requestId, AttestationOutcome outcome, String recordedAt) {
        this(attestationId, workspaceId, occurrenceId, caseId, sourceId, failureDomainId,
                measuredValue, environmentId, epoch, modelRevisionId, principal, requestId,
                outcome, recordedAt, "");
    }

    /** The prefix of the identifiers this layer derives for attestations. */
    public static final String ID_PREFIX = "att-";

    /**
     * Whether this attestation says the same thing as another one.
     *
     * <p>The comparison covers everything the record binds. A reused attestation id with a
     * different content is a conflict, never a silent overwrite: an attestation id names one
     * measurement, and a store that let it name two would let a caller rewrite the past.</p>
     *
     * @param other the attestation to compare with
     * @return true when the two carry the same content
     */
    public boolean sameContentAs(EvidenceAttestation other) {
        return other != null
                && attestationId.equals(other.attestationId())
                && workspaceId.equals(other.workspaceId())
                && occurrenceId.equals(other.occurrenceId())
                && caseId.equals(other.caseId())
                && sourceId.equals(other.sourceId())
                && failureDomainId.equals(other.failureDomainId())
                && equal(measuredValue, other.measuredValue())
                && equal(environmentId, other.environmentId())
                && equal(epoch, other.epoch())
                && equal(modelRevisionId, other.modelRevisionId())
                && equal(principal, other.principal())
                && equal(requestId, other.requestId())
                && outcome == other.outcome()
                && equal(recordedAt, other.recordedAt())
                && equal(measuredAssignment, other.measuredAssignment());
    }

    /** Whether two strings say the same thing, treating a null as an empty string. */
    private static boolean equal(String left, String right) {
        return (left == null ? "" : left).equals(right == null ? "" : right);
    }
}
