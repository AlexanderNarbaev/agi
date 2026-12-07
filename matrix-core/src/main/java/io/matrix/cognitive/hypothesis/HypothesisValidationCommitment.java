package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.RuleHypothesis;
import java.util.ArrayList;
import java.util.List;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — the durable construction-and-commitment
 * row, for a candidate set a caller already holds.
 *
 * <h2>Why this exists</h2>
 *
 * <p>{@link HypothesisFormationChain} writes the commitment for the candidates IT constructs. A
 * baseline that enumerates its own candidates — the blind enumeration of arm D — must be able to
 * commit its predictions for the validation assignments BEFORE it observes them, or the promotion
 * it attempts has no separate validation behind it. This class writes exactly the row the chain
 * writes, in the same format, through the same single writer, so that one reader
 * ({@link HypothesisValidationRequirement}) governs both.</p>
 *
 * <p>It adds no witness authority, no probe authority and no trust policy: it writes a ledger row
 * that names candidates and predictions, and it is gated by {@link HypothesisFormationEnablement}.
 * A caller cannot use it to widen a model — an activation still refuses unless the committed scope
 * is followed by admissible validation evidence.</p>
 */
public final class HypothesisValidationCommitment {

    private HypothesisValidationCommitment() {
    }

    /**
     * Writes the durable commitment of a candidate set's predictions for the validation
     * assignments, BEFORE those assignments are observed.
     *
     * @param store                 the durable cognitive store
     * @param workspaceId           the workspace
     * @param modelId               the model
     * @param candidates            the candidates whose predictions are committed
     * @param validationAssignments the assignments the predictions are committed for
     * @param episodeId             the episode the commitment belongs to
     * @param now                   the instant, supplied by the caller; no clock is read here
     * @return the durable row
     */
    public static WorldAdaptationEvent commit(CognitiveStore store, String workspaceId,
                                              String modelId, List<RuleHypothesis> candidates,
                                              List<String> validationAssignments, String episodeId,
                                              String now) {
        HypothesisFormationEnablement.require("the durable commitment of validation predictions");
        if (store == null) {
            throw new IllegalArgumentException("a commitment needs the durable store");
        }
        if (workspaceId == null || workspaceId.isBlank() || modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("a commitment must name the workspace and the model");
        }
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalArgumentException("a commitment must name at least one candidate");
        }
        if (validationAssignments == null || validationAssignments.isEmpty()) {
            throw new IllegalArgumentException("a commitment must name at least one validation "
                    + "assignment; a commitment with no validation scope validates nothing");
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            throw new IllegalStateException("no version of the model " + modelId + " is in force; a "
                    + "commitment is made against the version it will be validated for");
        }
        List<String> ids = new ArrayList<>();
        for (RuleHypothesis candidate : candidates) {
            ids.add(candidate.id());
        }
        String payload = HypothesisValidationRequirement.payload(ids, candidates,
                validationAssignments);
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + modelId + "-hfcm-" + episodeId, workspaceId, modelId,
                store.nextSequence(ActiveDiscovery.SEQUENCE), active.environmentId(), active.epoch(),
                "", "", "", HypothesisFormationChain.KIND_COMMITMENT, "", "", "", "", "",
                active.version(), payload,
                "the predictions of " + ids.size() + " candidate(s) for the validation assignments "
                        + validationAssignments + " are committed here, before any observation of "
                        + "those assignments exists",
                "the declared domain of the model " + modelId,
                "the validation assignments " + validationAssignments, now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }
}
