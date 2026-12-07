package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.HypothesisSpace;
import java.util.List;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — what an ordinary COLD START is allowed to
 * know about a promoted successor.
 *
 * <h2>The defect this closes</h2>
 *
 * <p>The Stage 2 component run restarted the arm by handing the rebuilt stack the successor
 * {@link HypothesisSpace} the harness still held in memory. That proves the version survives; it
 * does not prove that a process which never saw the construction can serve the successor. This
 * reader is the whole of what a cold start may use: the durable active revision and the frozen
 * declared grammar. No candidate list, no in-memory construction, no evaluator input.</p>
 *
 * <p>It works because the declared identifier convention IS the semantic rule: an identifier is
 * the prefix followed by one truth bit per canonical assignment key, so the meaning of a candidate
 * is recoverable from the durable revision and the grammar alone. A candidate whose identifier the
 * grammar cannot denote is refused rather than guessed at — a cold reader that accepted an
 * un-denotable identifier would be inventing a model.</p>
 */
public final class HypothesisFormationColdStart {

    /** No successor is in force for this model. */
    public static final String CODE_NO_SUCCESSOR = "NO_ACTIVE_SUCCESSOR";

    /** The version in force holds a candidate the declared grammar cannot denote. */
    public static final String CODE_INVALID_DURABLE_CANDIDATE = "INVALID_DURABLE_CANDIDATE";

    private HypothesisFormationColdStart() {
    }

    /**
     * What a cold start read.
     *
     * @param found    whether a successor was found and reconstructed
     * @param code     the machine-readable outcome
     * @param reason   the words that say what happened
     * @param revision the durable version in force, or null
     * @param space    the space the durable identifiers denote, or null
     */
    public record Reading(boolean found, String code, String reason, WorldModelRevision revision,
                          HypothesisSpace space) {
    }

    /**
     * Rebuilds the successor space from the durable active revision and the declared grammar.
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param grammar     the frozen declared grammar
     * @return the reading; a refusal returns no space
     */
    public static Reading read(CognitiveStore store, String workspaceId, String modelId,
                               DeclaredGrammar grammar) {
        if (store == null || grammar == null) {
            throw new IllegalArgumentException("a cold start needs the store and the grammar");
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            return new Reading(false, CODE_NO_SUCCESSOR, "no version of the model " + modelId
                    + " is in force", null, null);
        }
        if (!HypothesisSuccessorActivation.DISPOSITION.equals(active.disposition())) {
            return new Reading(false, CODE_NO_SUCCESSOR, "the version in force " + active.version()
                    + " has the disposition '" + active.disposition() + "' and is not a promoted "
                    + "successor; a cold start does not invent one", active, null);
        }
        List<String> ids = active.survivingHypothesisIds();
        if (ids == null || ids.isEmpty()) {
            return new Reading(false, CODE_INVALID_DURABLE_CANDIDATE, "the successor "
                    + active.version() + " holds no candidate", active, null);
        }
        try {
            return new Reading(true, "REBUILT", "the successor " + active.version() + " of the "
                    + "family " + active.familyId() + " " + active.familyVersion() + " was "
                    + "rebuilt from " + ids.size() + " durable identifier(s) and the declared "
                    + "grammar alone", active, grammar.spaceFromIds(ids));
        } catch (IllegalArgumentException e) {
            return new Reading(false, CODE_INVALID_DURABLE_CANDIDATE, "the successor "
                    + active.version() + " holds a candidate the declared grammar cannot denote: "
                    + e.getMessage(), active, null);
        }
    }
}
