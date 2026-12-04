package io.matrix.knowledge;

/**
 * CRJ-01-EA.1 — the circumstances ONE act of observing was made in.
 *
 * <p><b>Why this record exists.</b> A measurement is judged against the context of the
 * occurrence it is about, and until now that context could not be RECONSTRUCTED from the
 * durable state: the occurrence row carried the case, the episode and the disposition, but not
 * the assignment that was observed, nor the epoch, nor the environment, nor the revision of
 * the model that was in force. A writer that wanted to submit a measurement therefore had to
 * supply those facts itself, and a submission that supplied them wrongly would have been
 * compared with itself — the submission would have defined the context it was judged in.</p>
 *
 * <p><b>Why the facts are written with the occurrence.</b> They are facts about the ACT of
 * observing, known at the moment it happened, and they are written in the same transaction as
 * the occurrence itself. A later writer reads them back and judges the measurement against
 * what actually happened, instead of against what the submission claims happened.</p>
 *
 * <p><b>Why the legacy rows have no binding.</b> The columns are NULL for the occurrences
 * that predate them. That is not a gap to be filled with a guess: an occurrence whose
 * assignment is unknown cannot be compared with a measurement, and the conservative answer to
 * an unknown assignment is that the question stays open.</p>
 *
 * @param workspaceId     the workspace
 * @param occurrenceId    the occurrence
 * @param caseId          the canonical case the occurrence observed
 * @param assignmentKey   the assignment the occurrence observed
 * @param environmentId   the environment it was observed in
 * @param epoch           the epoch it was observed in
 * @param modelRevisionId the model revision that was in force, when it is known
 */
public record OccurrenceBinding(
        String workspaceId,
        String occurrenceId,
        String caseId,
        String assignmentKey,
        String environmentId,
        String epoch,
        String modelRevisionId) {

    public OccurrenceBinding {
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("an occurrence binding must name its workspace");
        }
        if (occurrenceId == null || occurrenceId.isBlank()) {
            throw new IllegalArgumentException("an occurrence binding must name its occurrence");
        }
        assignmentKey = assignmentKey == null ? "" : assignmentKey;
        environmentId = environmentId == null ? "" : environmentId;
        epoch = epoch == null ? "" : epoch;
        modelRevisionId = modelRevisionId == null ? "" : modelRevisionId;
    }

    /** Whether this binding says enough to judge a measurement against it. */
    public boolean isComplete() {
        return !assignmentKey.isBlank();
    }
}
