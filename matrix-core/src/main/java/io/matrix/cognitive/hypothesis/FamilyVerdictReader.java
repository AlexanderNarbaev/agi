package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.OccurrenceBinding;
import io.matrix.knowledge.standing.ModelRevisionBinding;
import io.matrix.knowledge.standing.ModelRevisionLineage;
import io.matrix.knowledge.standing.OccurrenceApplicability;
import io.matrix.knowledge.standing.OccurrenceStanding;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — the CURRENT, applicable family verdict, read
 * from the durable record only.
 *
 * <h2>Why a reader exists</h2>
 *
 * <p>The Stage 2 component run built its trigger in the test harness: the harness scanned the
 * ledger, picked a {@code FAMILY_MISSPECIFICATION} row and turned it into an
 * {@link InsufficiencyVerdict} with the arm's own family id. That is a component demonstration. A
 * reachable path has to answer three questions the harness did not ask, and it has to answer them
 * from the durable record alone:</p>
 *
 * <ol>
 *   <li><b>Is there a verdict at all?</b> An absent verdict must refuse, not construct.</li>
 *   <li><b>Is it still applicable?</b> The ledger is append-only, so an old verdict stays in it
 *       forever. A verdict recorded in an epoch the world has moved past, or against a model
 *       version that is no longer the version in force, or one that a validated successor has
 *       already answered, is HISTORY and not a trigger. This is the distinction the arm-B
 *       negative result turns on: currently applicable verified refutation versus old or
 *       irrelevant verdicts.</li>
 *   <li><b>What does it rest on?</b> The verdict row itself carries no occurrence reference, so the
 *       support is re-derived here with the standing layer's own rules — an occurrence must stand
 *       {@link OccurrenceStanding#ADMITTED} and its durable circumstances must still apply to the
 *       claim made now. A verdict with no admissible occurrence support is refused: a construction
 *       triggered by a verdict nothing stands behind would be a construction from nothing.</li>
 * </ol>
 *
 * <p>Nothing here reads a world, an oracle, an evaluator or a caller-supplied candidate. It reads
 * the ledger, the revision chain and the occurrence standings.</p>
 */
public final class FamilyVerdictReader {

    /** No family verdict exists for this model. */
    public static final String CODE_ABSENT = "VERDICT_ABSENT";

    /** A verdict exists but no longer applies to the claim made now. */
    public static final String CODE_SUPERSEDED = "VERDICT_SUPERSEDED";

    /** A verdict exists and applies. */
    public static final String CODE_APPLICABLE = "VERDICT_APPLICABLE";

    /** A verdict applies but no admitted occurrence supports it any more. */
    public static final String CODE_UNSUPPORTED = "VERDICT_UNSUPPORTED";

    private FamilyVerdictReader() {
    }

    /**
     * A family verdict that applies to the claim made now, with the admitted occurrences it rests
     * on.
     *
     * @param event                the durable ledger row
     * @param familyId             the family the verdict refuted, taken from the version in force
     * @param admittedOccurrenceIds the admitted, applicable occurrences that support it
     */
    public record Verdict(WorldAdaptationEvent event, String familyId,
                          List<String> admittedOccurrenceIds) {

        public Verdict {
            admittedOccurrenceIds = admittedOccurrenceIds == null ? List.of()
                    : List.copyOf(admittedOccurrenceIds);
        }

        /** The trigger record the bounded construction is gated on. */
        public InsufficiencyVerdict trigger() {
            return new InsufficiencyVerdict(event.kind(), event.assignmentKey(), event.reason(),
                    familyId, event.modelVersion());
        }
    }

    /**
     * The outcome of reading the current verdict.
     *
     * @param present whether an applicable, supported verdict was found
     * @param code    the machine-readable outcome
     * @param reason  the words that say what happened
     * @param verdict the verdict, or null
     */
    public record Reading(boolean present, String code, String reason, Verdict verdict) {
    }

    /**
     * Reads the current applicable family verdict for a model.
     *
     * @param store         the durable cognitive store
     * @param knowledge     the knowledge store over the same database
     * @param workspaceId   the workspace
     * @param modelId       the model
     * @param environmentId the environment the claim is made of
     * @param currentEpoch  the epoch in force
     * @return the reading; {@link #CODE_ABSENT} and {@link #CODE_SUPERSEDED} refuse
     */
    public static Reading read(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                               String modelId, String environmentId, String currentEpoch) {
        if (store == null || knowledge == null) {
            throw new IllegalArgumentException("a verdict reading needs both stores");
        }
        List<WorldAdaptationEvent> verdicts = new ArrayList<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(event.kind())) {
                verdicts.add(event);
            }
        }
        if (verdicts.isEmpty()) {
            return new Reading(false, CODE_ABSENT, "no FAMILY_MISSPECIFICATION verdict exists for "
                    + "the model " + modelId + "; a construction is triggered by an established "
                    + "insufficiency and not by a suspicion", null);
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            return new Reading(false, CODE_SUPERSEDED, "a verdict exists for the model " + modelId
                    + " but no version of that model is in force; a verdict about a version that "
                    + "is not the version in force is history", null);
        }
        if (HypothesisSuccessorActivation.DISPOSITION.equals(active.disposition())) {
            return new Reading(false, CODE_SUPERSEDED, "the verdict for the model " + modelId
                    + " has already been answered: the version in force " + active.version()
                    + " is a validated successor (" + active.familyId() + "); the refuted prior is "
                    + "history and the successor answers", null);
        }
        WorldAdaptationEvent last = verdicts.get(verdicts.size() - 1);
        if (currentEpoch != null && !currentEpoch.isBlank()
                && !currentEpoch.equals(last.epoch())) {
            return new Reading(false, CODE_SUPERSEDED, "the last verdict was recorded in the epoch "
                    + last.epoch() + " while the epoch in force is " + currentEpoch
                    + "; a verdict about a regime the world has moved past is history", null);
        }
        if (last.modelVersion() == null || !last.modelVersion().equals(active.version())) {
            return new Reading(false, CODE_SUPERSEDED, "the last verdict was recorded against the "
                    + "version " + last.modelVersion() + " while the version in force is "
                    + active.version() + "; a verdict about a version that is no longer in force "
                    + "is history", null);
        }
        if (last.reason() == null || last.reason().isBlank()) {
            return new Reading(false, CODE_UNSUPPORTED, "the verdict for the model " + modelId
                    + " states no reason; a verdict that does not say what it rests on cannot "
                    + "trigger a construction", null);
        }
        List<String> support = admittedApplicableOccurrences(store, knowledge, workspaceId,
                environmentId, currentEpoch, active);
        if (support.isEmpty()) {
            return new Reading(false, CODE_UNSUPPORTED, "the verdict for the model " + modelId
                    + " is not supported by any occurrence that stands ADMITTED and whose durable "
                    + "circumstances still apply to the claim made now; a construction triggered "
                    + "by a verdict nothing stands behind would construct from nothing", null);
        }
        return new Reading(true, CODE_APPLICABLE, "the verdict of " + last.id() + " applies to the "
                + "version " + active.version() + " in force and rests on " + support.size()
                + " admitted, applicable occurrence(s)", new Verdict(last, active.familyId(),
                support));
    }

    /**
     * The admitted occurrences whose durable circumstances still apply to a claim made now.
     *
     * <p>This is the standing layer's own rule, applied here rather than re-invented: an occurrence
     * must stand ADMITTED, and {@link OccurrenceApplicability} must certify it for this
     * environment, this epoch and this revision lineage.</p>
     *
     * @param store         the durable cognitive store
     * @param knowledge     the knowledge store
     * @param workspaceId   the workspace
     * @param environmentId the environment the claim is made of
     * @param epoch         the epoch in force
     * @param active        the version in force
     * @return the identifiers of the supporting occurrences, oldest first
     */
    public static List<String> admittedApplicableOccurrences(CognitiveStore store,
            KnowledgeStore knowledge, String workspaceId, String environmentId, String epoch,
            WorldModelRevision active) {
        List<ModelRevisionBinding> revisions = new ArrayList<>();
        for (WorldModelRevision revision : store.worldModelRevisions(workspaceId)) {
            revisions.add(new ModelRevisionBinding(revision.id(), revision.version(),
                    revision.parentVersion(), revision.epoch(), revision.environmentId()));
        }
        String currentRevisionKey = active.id() + "@" + active.version();
        List<String> out = new ArrayList<>();
        for (ObservationOccurrence occurrence : knowledge.occurrences(workspaceId)) {
            if (knowledge.standingOf(workspaceId, occurrence.id()) != OccurrenceStanding.ADMITTED) {
                continue;
            }
            OccurrenceBinding binding = knowledge.occurrenceBinding(workspaceId, occurrence.id());
            Set<String> applicable = binding == null ? Set.of()
                    : new LinkedHashSet<>(ModelRevisionLineage.applicableTo(
                            binding.modelRevisionId(), revisions));
            if (OccurrenceApplicability.judge(binding, environmentId, epoch, currentRevisionKey,
                    applicable).certifies()) {
                out.add(occurrence.id());
            }
        }
        return List.copyOf(out);
    }
}
