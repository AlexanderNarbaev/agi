package io.matrix.knowledge.standing;

import io.matrix.knowledge.OccurrenceBinding;
import java.util.Set;

/**
 * CRJ-01-EA.1 — whether an act of observing may CERTIFY a claim made NOW.
 *
 * <p><b>Why a second rule exists beside the standing.</b> The standing of an occurrence answers
 * one question: did an independent channel confirm THIS act of observing? A verdict about the
 * CURRENT family asks a second question, and the two are not the same: is this act of observing
 * evidence about the regime the claim is about? An occurrence that was observed in another
 * environment, or in an epoch the world has already moved past, is perfectly well confirmed —
 * and it says nothing at all about the world the claim is being made of. Before this rule the
 * certification path read every ADMITTED occurrence of the workspace and parsed it under the
 * CURRENT vocabulary, so a confirmed act of observing from a superseded regime could refute a
 * family of the regime in force.</p>
 *
 * <p><b>Why the circumstances come from the durable record and never from the caller.</b> The
 * binding is written in the same transaction as the occurrence itself, so it is a fact about
 * what happened rather than a claim about it. An occurrence that carries NO binding — a row
 * that predates the circumstances — cannot be compared with anything, and the conservative
 * answer to an unanswerable question is that it does not certify.</p>
 *
 * <p><b>Why a model-only revision does not end the applicability.</b> The world does not change
 * because the model did. An occurrence observed under revision {@code R} stays applicable while
 * the claim is made under {@code R} or under a revision that REPLACED {@code R} without the
 * world moving — which is exactly the set {@link ModelRevisionLineage#applicableTo} computes.
 * A revision of another lineage, another epoch or another environment is not in that set, and
 * the environment and epoch checks below say the same thing in their own words.</p>
 */
public final class OccurrenceApplicability {

    private OccurrenceApplicability() {
    }

    /**
     * The verdict of the applicability question.
     *
     * @param applicable whether the occurrence may certify a claim made now
     * @param code       the reason, so that a reader can tell WHY it does not certify
     */
    public record Verdict(boolean applicable, String code) {

        /** Whether the occurrence may be used as current certification. */
        public boolean certifies() {
            return applicable;
        }
    }

    /**
     * Whether an occurrence may certify a claim made in the given context.
     *
     * @param binding                  the circumstances the occurrence was observed in, or null
     * @param environmentId            the environment the claim is made of
     * @param epoch                    the epoch the claim is made in
     * @param currentRevisionKey       the model revision in force when the claim is made
     * @param applicableRevisionKeys   the revisions applicable to the occurrence's own revision
     * @return the verdict
     */
    public static Verdict judge(OccurrenceBinding binding, String environmentId, String epoch,
            String currentRevisionKey, Set<String> applicableRevisionKeys) {
        if (binding == null) {
            return new Verdict(false, "MISSING_OCCURRENCE_BINDING");
        }
        if (!binding.isComplete() || binding.environmentId().isBlank()) {
            return new Verdict(false, "INCOMPLETE_OCCURRENCE_BINDING");
        }
        if (environmentId == null || !binding.environmentId().equals(environmentId)) {
            return new Verdict(false, "FOREIGN_ENVIRONMENT");
        }
        if (epoch == null || !binding.epoch().equals(epoch)) {
            return new Verdict(false, "SUPERSEDED_EPOCH");
        }
        String boundRevision = binding.modelRevisionId();
        if (boundRevision == null || boundRevision.isBlank()) {
            return new Verdict(false, "MISSING_REVISION_BINDING");
        }
        if (currentRevisionKey == null || currentRevisionKey.isBlank()) {
            return new Verdict(false, "UNKNOWN_CURRENT_REVISION");
        }
        if (applicableRevisionKeys == null || !applicableRevisionKeys.contains(currentRevisionKey)) {
            return new Verdict(false, "REVISION_NOT_APPLICABLE");
        }
        return new Verdict(true, "APPLICABLE");
    }
}
