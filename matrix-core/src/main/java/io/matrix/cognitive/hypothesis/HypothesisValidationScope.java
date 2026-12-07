package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — the DURABLE SCOPE of a separate validation
 * partition, and the rule that keeps it separate.
 *
 * <h2>The defect this closes</h2>
 *
 * <p>The previous handoff measured a repeatable counterexample: in a configuration that needs a
 * REPEATED observation — a transient fault whose corrected act must be obtained by asking the same
 * permitted corner again — the acquisition spent its probes on OTHER corners and the separate
 * validation partition was consumed <b>before</b> the prediction commitment could be written, so
 * the chain refused with {@code NO_SEPARATE_VALIDATION}. P3 requires BOTH "commit predictions before
 * observing outcomes" AND "use separate validation data before promotion", and neither is
 * reachable while the acquisition is free to spend the validation partition.</p>
 *
 * <h2>What this adds, and what it does not</h2>
 *
 * <p>A durable declaration that names the assignments held back for the separate validation
 * partition, and a read that reports which of them are STILL held. An assignment is held until a
 * durable construction-and-commitment row exists for the model: the hold is released by the
 * commitment and by nothing else, so the predictions for those assignments are committed before
 * their outcomes can exist.</p>
 *
 * <p>It adds no witness authority, no trust policy a caller can select and no new probe authority:
 * a held assignment is simply removed from the acquisition's scope, exactly as a reserved
 * assignment is. It names no corner, no fixture and no expected answer — the assignments come from
 * whoever declares the scope, and the mechanism only keeps them out of the selection until a
 * commitment exists. It is gated by {@link HypothesisFormationEnablement} and, with no declaration
 * in the ledger, every existing route behaves exactly as it did.</p>
 */
public final class HypothesisValidationScope {

    /** The ledger kind of the durable declaration of a separate validation partition. */
    public static final String KIND = "HYPOTHESIS_VALIDATION_SCOPE";

    private HypothesisValidationScope() {
    }

    /**
     * A durable declaration of the assignments held back for separate validation.
     *
     * @param event       the durable ledger row
     * @param assignments the assignments the declaration holds
     */
    public record Declaration(WorldAdaptationEvent event, List<String> assignments) {

        public Declaration {
            assignments = assignments == null ? List.of() : List.copyOf(assignments);
        }
    }

    /**
     * Declares, durably, the assignments held back for the SEPARATE validation partition.
     *
     * <p>The declaration is written through the existing single writer and takes a durable position
     * of its own. It authorizes nothing: it only narrows the acquisition's scope until a
     * commitment row exists.</p>
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param assignments the assignments held for separate validation
     * @param episodeId   the episode the declaration belongs to
     * @param now         the instant, supplied by the caller; no clock is read here
     * @return the declaration
     */
    public static Declaration declare(CognitiveStore store, String workspaceId, String modelId,
                                      List<String> assignments, String episodeId, String now) {
        HypothesisFormationEnablement.require("the declaration of a separate validation scope");
        if (store == null) {
            throw new IllegalArgumentException("a scope declaration needs the durable store");
        }
        if (workspaceId == null || workspaceId.isBlank() || modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("a scope declaration must name the workspace and the "
                    + "model");
        }
        List<String> held = new ArrayList<>();
        if (assignments != null) {
            for (String assignment : assignments) {
                if (assignment == null || assignment.isBlank()) {
                    throw new IllegalArgumentException("a scope declaration cannot hold a blank "
                            + "assignment");
                }
                if (!held.contains(assignment)) {
                    held.add(assignment);
                }
            }
        }
        if (held.isEmpty()) {
            throw new IllegalArgumentException("a scope declaration must hold at least one "
                    + "assignment; a declaration that holds nothing holds nothing back");
        }
        // The declaration is a SCOPE and not a claim about a version: it is normally declared
        // BEFORE the acquisition has established a durable version, so a model with no version in
        // force yet is a legitimate case and not a refusal.
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        String environmentId = active == null ? "" : active.environmentId();
        String epoch = active == null ? "" : active.epoch();
        String version = active == null ? "" : active.version();
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + modelId + "-hfvs-" + episodeId, workspaceId, modelId,
                store.nextSequence(ActiveDiscovery.SEQUENCE), environmentId,
                epoch, "", "", "", KIND, "", "", "", "", "", version,
                String.join("|", held),
                "the assignments " + held + " are held back for the SEPARATE validation partition: "
                        + "the acquisition may not spend them, and they are released only by a "
                        + "durable construction-and-commitment row, so the candidates' predictions "
                        + "for them are committed before their outcomes can exist",
                "the hold is a scope, not an authority: it removes assignments from the "
                        + "acquisition's selection and grants no probe",
                "the declared domain of the model " + modelId, now);
        store.recordWorldAdaptationEvent(event);
        return new Declaration(event, held);
    }

    /**
     * The assignments that are STILL held for separate validation.
     *
     * <p>Empty when nothing was declared, and empty once a durable commitment row exists after the
     * declaration: the commitment is what releases the hold, so the acquisition can only spend the
     * validation partition after the predictions for it are in the record.</p>
     *
     * <p><b>What releases the hold, and what does not.</b> Only a commitment that</p>
     * <ol>
     *   <li>is durably LATER than the declaration,</li>
     *   <li>reads back STRICTLY — a malformed row, a row that mixes the legacy comma encoding with
     *       the current one, or a row with a trailing candidate separator is not a commitment and
     *       releases nothing,</li>
     *   <li>is APPLICABLE — it names the version, epoch and environment in force, so a commitment
     *       about another version, epoch or environment is history and releases nothing, and</li>
     *   <li>is OVER THE HELD PARTITION — it commits predictions for every assignment the declaration
     *       holds, so a commitment about other corners releases nothing</li>
     * </ol>
     *
     * <p>Any other row leaves the hold exactly where it was. The previous rule released the hold on
     * the mere EXISTENCE of a later commitment row, so a row that could not be read, that belonged
     * to another regime, or that committed nothing about the held partition opened the validation
     * partition to the acquisition before any prediction for it was in the record.</p>
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @return the held assignment keys, in declaration order
     */
    public static Set<String> heldAssignments(CognitiveStore store, String workspaceId,
                                              String modelId) {
        Set<String> out = new LinkedHashSet<>();
        if (store == null || workspaceId == null || modelId == null) {
            return out;
        }
        WorldAdaptationEvent declaration = null;
        boolean grammarRequired = false;
        List<WorldAdaptationEvent> events = store.worldAdaptationEvents(workspaceId, modelId);
        for (WorldAdaptationEvent event : events) {
            if (KIND.equals(event.kind())) {
                declaration = event;
            }
            grammarRequired |= HypothesisFormationServedScope.KIND.equals(event.kind())
                    || HypothesisFormationGrammarDeclaration.KIND.equals(event.kind());
        }
        if (declaration == null) {
            return out;
        }
        List<String> declared = new ArrayList<>();
        if (declaration.state() != null && !declaration.state().isBlank()) {
            for (String key : declaration.state().split("\\|")) {
                if (!key.isBlank()) {
                    declared.add(key.trim());
                }
            }
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        DeclaredGrammar grammar = grammarRequired
                ? HypothesisFormationGrammarDeclaration.recover(store, workspaceId, modelId).grammar()
                : null;
        WorldAdaptationEvent event = latestCommitment(events, active);
        if (event != null && releasesHold(event, Set.copyOf(declared), grammar, grammarRequired)) {
            return out;
        }
        out.addAll(declared);
        return out;
    }

    static WorldAdaptationEvent latestCommitment(List<WorldAdaptationEvent> events,
                                                  WorldModelRevision active) {
        if (active == null) {
            return null;
        }
        WorldAdaptationEvent latest = null;
        for (WorldAdaptationEvent event : events) {
            if (KIND.equals(event.kind())) {
                latest = null;
            } else if (HypothesisFormationChain.KIND_COMMITMENT.equals(event.kind())
                    && event.modelVersion() != null && event.epoch() != null
                    && event.environmentId() != null
                    && Objects.equals(event.modelVersion(), active.version())
                    && Objects.equals(event.epoch(), active.epoch())
                    && Objects.equals(event.environmentId(), active.environmentId())) {
                latest = event;
            }
        }
        return latest;
    }

    static boolean releasesHold(WorldAdaptationEvent event, Set<String> held,
                                DeclaredGrammar grammar, boolean grammarRequired) {
        HypothesisValidationRequirement.Committed commitment =
                HypothesisValidationRequirement.parse(event.state());
        return commitment != null
                && Set.copyOf(commitment.assignments()).equals(held)
                && (!grammarRequired || (grammar != null && matchesGrammar(commitment, grammar)));
    }

    private static boolean matchesGrammar(HypothesisValidationRequirement.Committed commitment,
                                          DeclaredGrammar grammar) {
        for (String id : commitment.candidateIds()) {
            if (grammar.signatureOfId(id) == null) {
                return false;
            }
            var table = grammar.candidateFromId(id).truthTable();
            for (String assignment : commitment.assignments()) {
                if (!Objects.equals(table.get(assignment), commitment.prediction(assignment, id))) {
                    return false;
                }
            }
        }
        return true;
    }

}
