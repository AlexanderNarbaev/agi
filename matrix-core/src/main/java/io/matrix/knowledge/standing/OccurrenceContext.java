package io.matrix.knowledge.standing;

import java.util.List;

/**
 * CRJ-01-EA.1 — the context an occurrence was observed in, against which an attestation is
 * judged applicable.
 *
 * <p><b>Why the context is a separate thing from the attestation.</b> The attestation says
 * what a channel measured and where it measured it; the context says what the occurrence
 * claims and the circumstances it was made in. Applicability is a comparison BETWEEN the two,
 * and a comparison needs both sides. Keeping them apart is also what lets the same channel be
 * re-used honestly: a measurement made in another environment is not wrong, it is about a
 * different environment, and the record of that fact belongs to the attestation.</p>
 *
 * <p><b>Why the primary failure domain is here.</b> The question "is this independent?" cannot
 * be answered by the attestation alone: it asks whether the attesting channel fails together
 * with the channel the occurrence came from. The occurrence knows its own channel, so the
 * context carries that channel's failure domain. A null value means the domain was never
 * declared, and the conservative answer to an undeclared domain is that independence cannot be
 * shown.</p>
 *
 * <p><b>Why the ASSIGNMENT is here.</b> An occurrence observes ONE assignment of the world,
 * and a measurement is a measurement OF one assignment. The context carries the assignment
 * the occurrence observed, because that is the fact against which a measurement's own
 * assignment is compared. Without it there is nothing to compare, and the conservative
 * answer to a measurement whose assignment cannot be established is that it settles nothing.</p>
 *
 * <p><b>Why the APPLICABLE REVISIONS are here, and why they are a list.</b> The revision of
 * the model that was in force when the occurrence was observed is one revision; a measurement
 * made LATER, under a revision the model produced while the world stood still, is about the
 * same world and stays valid — the world did not change because the model did. The list says
 * which revisions those are, and the caller that holds the durable revision chain is the one
 * that may fill it. A revision that is in neither the occurrence's own revision nor the
 * applicable list is a revision this occurrence never had, and a measurement made under it is
 * not evidence about this occurrence.</p>
 *
 * @param occurrenceId          the occurrence
 * @param caseId                the canonical case it observed
 * @param workspaceId           the workspace
 * @param reportedValue         the value the occurrence reports
 * @param environmentId         the environment it was observed in
 * @param epoch                 the epoch it was observed in
 * @param modelRevisionId       the model revision that was in force, when it is known
 * @param primaryFailureDomainId the failure domain of the channel the occurrence came from
 * @param observedAssignment    the assignment the occurrence observed
 * @param applicableModelRevisionIds the revisions under which a measurement about this
 *                                  occurrence may be made: the occurrence's own revision and
 *                                  the model-only successors of it
 */
public record OccurrenceContext(
        String occurrenceId,
        String caseId,
        String workspaceId,
        String reportedValue,
        String environmentId,
        String epoch,
        String modelRevisionId,
        String primaryFailureDomainId,
        String observedAssignment,
        List<String> applicableModelRevisionIds) {

    public OccurrenceContext {
        if (occurrenceId == null || occurrenceId.isBlank()) {
            throw new IllegalArgumentException("an occurrence context must name its occurrence");
        }
        if (caseId == null || caseId.isBlank()) {
            throw new IllegalArgumentException("an occurrence context must name its case");
        }
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("an occurrence context must name its workspace");
        }
        applicableModelRevisionIds = applicableModelRevisionIds == null
                ? List.of() : List.copyOf(applicableModelRevisionIds);
    }

    /**
     * The legacy shape of a context: one that names no assignment and no applicable revision.
     *
     * <p>It is kept so that a record of the past stays readable and so that a caller that has
     * nothing to declare declares nothing. A measurement judged against such a context is not
     * admitted: the assignment the occurrence observed is unknown, and the conservative answer
     * to an unknown assignment is that the measurement settles nothing.</p>
     *
     * @param occurrenceId           the occurrence
     * @param caseId                 the canonical case it observed
     * @param workspaceId            the workspace
     * @param reportedValue          the value the occurrence reports
     * @param environmentId          the environment it was observed in
     * @param epoch                  the epoch it was observed in
     * @param modelRevisionId        the model revision that was in force, when it is known
     * @param primaryFailureDomainId the failure domain of the channel the occurrence came from
     */
    public OccurrenceContext(String occurrenceId, String caseId, String workspaceId,
            String reportedValue, String environmentId, String epoch, String modelRevisionId,
            String primaryFailureDomainId) {
        this(occurrenceId, caseId, workspaceId, reportedValue, environmentId, epoch,
                modelRevisionId, primaryFailureDomainId, "", List.of());
    }

    /**
     * Whether a measurement made under this revision may be about this occurrence.
     *
     * @param revisionId the revision the measurement was made under
     * @return true when the revision is the occurrence's own or an applicable successor of it
     */
    public boolean appliesToRevision(String revisionId) {
        if (revisionId == null || revisionId.isBlank()) {
            return false;
        }
        if (revisionId.equals(modelRevisionId)) {
            return true;
        }
        return applicableModelRevisionIds.contains(revisionId);
    }
}
