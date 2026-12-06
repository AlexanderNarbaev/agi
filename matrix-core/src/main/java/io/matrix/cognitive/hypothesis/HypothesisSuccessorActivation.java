package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.KnowledgeStore;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the atomic activation of a promoted successor.
 *
 * <h2>What it writes</h2>
 *
 * <p>Exactly one durable successor version of the SAME model, plus the ledger events that say why
 * it exists, written together in ONE transaction through the existing single writer
 * ({@link CognitiveStore#activateEpoch}). The version identifier and the durable positions are
 * allocated BEFORE that transaction opens, so a concurrent writer could take the same version and
 * the activation would then fail on the store's immutable-record conflict rather than silently
 * overwrite anything; the single-writer guarantee is the deployment's, and this class does not
 * claim to strengthen it. The model identifier does not change, the epoch does not
 * change and the environment does not change: the world did not move, the model did. Keeping the
 * identifier and the parent link is what makes the earlier measurements still applicable — the
 * revision lineage is a chain of replacements, and a successor that changed the identifier would
 * silently orphan every admitted occurrence the promotion rests on.</p>
 *
 * <h2>What it refuses</h2>
 *
 * <ul>
 *   <li>no supported candidate — the mechanism ABSTAINS and nothing is written;</li>
 *   <li>no predecessor, or a predecessor that is no longer the active version — a promotion is a
 *       decision about the version in force, not about a version someone remembers;</li>
 *   <li>a successor already promoted from this predecessor — an exact replay writes nothing;</li>
 *   <li>a promoted set that the durable record does not reproduce — the successor is replayed
 *       against the durable admissible observations and the promotion is refused when the replay
 *       disagrees with what was promoted. The activation therefore never widens a model beyond what
 *       the record supports, and it never reads the world.</li>
 * </ul>
 *
 * <h2>Why the state is computed and never assumed</h2>
 *
 * <p>A successor with several surviving candidates is not a settled model. Its state is computed the
 * way the kernel computes it: one candidate is ACTIVE, several candidates that a permitted probe can
 * still narrow are ACTIVE, and several candidates that no permitted probe can narrow are
 * INSUFFICIENT — exhausted when no contradiction is open, conflicted when one is. A reader who finds
 * a successor with two candidates and a state of ACTIVE has found a record that claims more than it
 * can support.</p>
 */
public final class HypothesisSuccessorActivation {

    /** The disposition of a version that a promotion wrote. */
    public static final String DISPOSITION = "HYPOTHESIS_FORMATION";

    /** The ledger kind that records the construction the promotion came from. */
    public static final String KIND_CONSTRUCTION = "HYPOTHESIS_CONSTRUCTION";

    /** The ledger kind that records the promotion itself. */
    public static final String KIND_PROMOTION = "CANDIDATE_PROMOTION";

    /** The successor was activated. */
    public static final String CODE_ACTIVATED = "ACTIVATED";

    /** Nothing was supported well enough to promote: the mechanism abstains. */
    public static final String CODE_ABSTAINED = "ABSTAINED_NO_SUPPORTED_CANDIDATE";

    /** There is no version to promote from. */
    public static final String CODE_NO_PREDECESSOR = "NO_PREDECESSOR";

    /** The version named is not the version in force. */
    public static final String CODE_STALE_PREDECESSOR = "STALE_PREDECESSOR";

    /** This predecessor has already been promoted; an exact replay writes nothing. */
    public static final String CODE_ALREADY_PROMOTED = "ALREADY_PROMOTED";

    /** The durable record does not reproduce the promoted candidate set. */
    public static final String CODE_REPLAY_MISMATCH = "REPLAY_MISMATCH";

    /** The version in force is itself a promoted successor and no new construction record exists. */
    public static final String CODE_PREDECESSOR_NOT_ELIGIBLE = "PREDECESSOR_NOT_ELIGIBLE";

    private HypothesisSuccessorActivation() {
    }

    /**
     * The outcome of an activation attempt.
     *
     * @param activated whether anything was written
     * @param code      the machine-readable outcome
     * @param reason    the words that say what happened
     * @param revision  the version that was written, or null
     * @param events    the ledger events that were written, or an empty list
     */
    public record Decision(boolean activated, String code, String reason,
                           WorldModelRevision revision, List<WorldAdaptationEvent> events) {

        public Decision {
            events = events == null ? List.of() : List.copyOf(events);
        }
    }

    /**
     * Promotes a validated candidate set into a durable successor version.
     *
     * @param store                 the single writer of the cognitive database
     * @param knowledge             the knowledge store over the same database file
     * @param workspaceId           the workspace
     * @param modelId               the model; it does NOT change, so the lineage survives
     * @param predecessor           the version in force that this promotion replaces
     * @param successorFamilyId     the identifier of the successor family
     * @param successorFamilyVersion the version of the successor family
     * @param successorSpace        the space the successor is defined over
     * @param promoted              the candidates the validation evidence supports
     * @param reservedAssignmentKeys the assignments no probe may narrow the model on
     * @param assumptions           the assumptions of the successor
     * @param scope                 the scope of the successor
     * @param provenance            the words that say how the candidates were constructed
     * @param episodeId             the episode the promotion belongs to
     * @param now                   the instant, supplied by the caller; no clock is read here
     * @return the decision; nothing is written when it refuses
     */
    public static Decision activate(CognitiveStore store, KnowledgeStore knowledge,
                                    String workspaceId, String modelId,
                                    WorldModelRevision predecessor,
                                    String successorFamilyId, String successorFamilyVersion,
                                    HypothesisSpace successorSpace,
                                    List<RuleHypothesis> promoted,
                                    Set<String> reservedAssignmentKeys,
                                    String assumptions, String scope, String provenance,
                                    String episodeId, String now) {
        return activate(store, knowledge, workspaceId, modelId, predecessor, successorFamilyId,
                successorFamilyVersion, successorSpace, promoted, reservedAssignmentKeys,
                assumptions, scope, provenance, episodeId, now, List.of());
    }

    /**
     * An additional durable provenance row that must be written in the SAME transaction as the
     * successor version.
     *
     * <p>The Stage 2 component run wrote the construction and the promotion together and left the
     * VALIDATION decision outside the transaction. A promotion whose validation record is a
     * separate write can be observed without it, and a reader cannot then tell a validated
     * successor from an unvalidated one. The rows below are therefore allocated their durable
     * positions inside the activation itself and are committed with it or not at all.</p>
     *
     * @param kind          the ledger kind of the row
     * @param assignmentKey the assignment the row is about, or {@code ""}
     * @param observationId the observation the row is about, or {@code ""}
     * @param caseId        the case the row is about, or {@code ""}
     * @param reason        the words that say what the row records
     */
    public record Provenance(String kind, String assignmentKey, String observationId, String caseId,
                             String reason) {

        public Provenance {
            if (kind == null || kind.isBlank()) {
                throw new IllegalArgumentException("a provenance row must name its kind");
            }
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("a provenance row must say what it records");
            }
            assignmentKey = assignmentKey == null ? "" : assignmentKey;
            observationId = observationId == null ? "" : observationId;
            caseId = caseId == null ? "" : caseId;
        }
    }

    /**
     * Promotes a validated candidate set into a durable successor version, writing additional
     * provenance rows in the SAME transaction through the single writer.
     *
     * @param store                 the single writer of the cognitive database
     * @param knowledge             the knowledge store over the same database file
     * @param workspaceId           the workspace
     * @param modelId               the model; it does NOT change, so the lineage survives
     * @param predecessor           the version in force that this promotion replaces
     * @param successorFamilyId     the identifier of the successor family
     * @param successorFamilyVersion the version of the successor family
     * @param successorSpace        the space the successor is defined over
     * @param promoted              the candidates the validation evidence supports
     * @param reservedAssignmentKeys the assignments no probe may narrow the model on
     * @param assumptions           the assumptions of the successor
     * @param scope                 the scope of the successor
     * @param provenance            the words that say how the candidates were constructed
     * @param episodeId             the episode the promotion belongs to
     * @param now                   the instant, supplied by the caller; no clock is read here
     * @param additionalProvenance  extra ledger rows committed with the successor, or empty
     * @return the decision; nothing is written when it refuses
     */
    public static Decision activate(CognitiveStore store, KnowledgeStore knowledge,
                                    String workspaceId, String modelId,
                                    WorldModelRevision predecessor,
                                    String successorFamilyId, String successorFamilyVersion,
                                    HypothesisSpace successorSpace,
                                    List<RuleHypothesis> promoted,
                                    Set<String> reservedAssignmentKeys,
                                    String assumptions, String scope, String provenance,
                                    String episodeId, String now,
                                    List<Provenance> additionalProvenance) {
        if (store == null || knowledge == null) {
            throw new IllegalArgumentException("an activation needs both stores");
        }
        if (workspaceId == null || workspaceId.isBlank() || modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("an activation must name the workspace and the model");
        }
        if (successorSpace == null) {
            throw new IllegalArgumentException("an activation needs the successor space");
        }
        List<RuleHypothesis> promotedCandidates = promoted == null ? List.of() : promoted;
        if (promotedCandidates.isEmpty()) {
            return new Decision(false, CODE_ABSTAINED,
                    "no constructed candidate is supported well enough to be promoted; the "
                            + "mechanism retains the uncertainty and abstains, and no version was "
                            + "written", null, List.of());
        }
        if (predecessor == null) {
            return new Decision(false, CODE_NO_PREDECESSOR,
                    "there is no version in force to promote from; a promotion replaces a version "
                            + "and cannot invent one", null, List.of());
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null || !active.version().equals(predecessor.version())) {
            return new Decision(false, CODE_STALE_PREDECESSOR,
                    "the version named as the predecessor is " + predecessor.version()
                            + " while the version in force is "
                            + (active == null ? "none" : active.version())
                            + "; a promotion is a decision about the version in force", null,
                    List.of());
        }
        if (DISPOSITION.equals(active.disposition())
                && successorFamilyId != null && successorFamilyId.equals(active.familyId())) {
            return new Decision(false, CODE_ALREADY_PROMOTED,
                    "the predecessor " + predecessor.version() + " has already been promoted to "
                            + "the family " + successorFamilyId + " at version " + active.version()
                            + "; an exact replay writes nothing", null, List.of());
        }
        if (DISPOSITION.equals(active.disposition())) {
            // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — a promotion FROM a successor.
            //
            // The host review named this false success: an activation that is called with the
            // NOW-ACTIVE successor as its predecessor, another episode and another provenance
            // string, and reports a promotion. Nothing in the durable record says that a second
            // candidate decision was ever constructed, so this API refuses it. A further
            // promotion from a successor needs a NEW durable construction record, and the
            // construction record is written by the chain, not by this method; a caller that
            // wants one must go through the chain, which binds the record before it promotes.
            return new Decision(false, CODE_PREDECESSOR_NOT_ELIGIBLE,
                    "the version in force " + active.version() + " is itself a promoted successor "
                            + "(family " + active.familyId() + "); promoting from it into the "
                            + "family " + successorFamilyId + " would report a candidate decision "
                            + "the durable record does not contain. A further promotion needs a "
                            + "new durable construction record, which this API does not accept",
                    null, List.of());
        }

        // ── CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) ──────────────────────────
        // THE SEPARATE, APPLICABLE VALIDATION, as a property of the ACTIVATION and not of one
        // orchestration. With the research/dev enablement on, no successor is written unless the
        // durable record carries a construction-and-commitment row that applies to the version in
        // force and admitted, applicable validation evidence of exactly that committed scope taken
        // AFTER the commitment. With the enablement off nothing here runs and the activation
        // behaves exactly as the frozen component run measured.
        WorldAdaptationEvent consumedCommitment = null;
        if (HypothesisFormationEnablement.enabled()) {
            HypothesisValidationRequirement.Reading reading =
                    HypothesisValidationRequirement.verify(store, knowledge, workspaceId, modelId,
                            predecessor, promotedCandidates,
                            new LinkedHashSet<>(successorSpace.variables()));
            if (!reading.satisfied()) {
                return new Decision(false, reading.code(), reading.reason(), null, List.of());
            }
            consumedCommitment = reading.commitment();
            // The validation provenance this activation is about to write must name the EXACT
            // occurrence and case the reader bound: a row that names another occurrence, or none,
            // would record a validation that did not happen.
            List<Provenance> extra0 = additionalProvenance == null ? List.of()
                    : List.copyOf(additionalProvenance);
            for (Provenance row : extra0) {
                if (!HypothesisFormationChain.KIND_VALIDATION.equals(row.kind())) {
                    continue;
                }
                HypothesisValidationRequirement.Provenance bound = null;
                for (HypothesisValidationRequirement.Provenance candidate : reading.provenance()) {
                    if (candidate.assignmentKey().equals(row.assignmentKey())) {
                        bound = candidate;
                    }
                }
                if (bound == null || !bound.occurrenceId().equals(row.observationId())
                        || !bound.caseId().equals(row.caseId())) {
                    return new Decision(false,
                            HypothesisValidationRequirement.CODE_MISMATCHED_ROW,
                            "the validation provenance row for " + row.assignmentKey()
                                    + " names the occurrence '" + row.observationId() + "' and the "
                                    + "case '" + row.caseId() + "' while the reader bound "
                                    + (bound == null ? "no act at all"
                                            : "the occurrence " + bound.occurrenceId()
                                                    + " of the case " + bound.caseId())
                                    + "; a promotion records the validation that happened",
                            null, List.of());
                }
            }
        }

        List<Observation> remembered = MicroWorldCodec.readCases(knowledge, workspaceId,
                new LinkedHashSet<>(successorSpace.variables()));
        List<Observation> projected = MicroWorldCodec.applyOccurrenceStandings(knowledge,
                workspaceId, remembered);
        List<Observation> admissible = new ArrayList<>();
        List<String> held = new ArrayList<>();
        for (Observation observation : projected) {
            if (observation.constrainsModel()) {
                admissible.add(observation);
            } else {
                held.add(observation.assignmentKey());
            }
        }
        List<RuleHypothesis> replayed = successorSpace.consistentWith(admissible);
        List<String> replayedIds = new ArrayList<>();
        for (RuleHypothesis candidate : replayed) {
            replayedIds.add(candidate.id());
        }
        List<String> promotedIds = new ArrayList<>();
        for (RuleHypothesis candidate : promotedCandidates) {
            promotedIds.add(candidate.id());
        }
        // The comparison is by TRUTH TABLE, not by identifier: an identifier is a name a caller
        // chose, and a caller that passed a candidate whose id matches but whose table differs
        // would otherwise slip past a guard whose whole purpose is semantic.
        List<Map<String, Boolean>> replayedTables = new ArrayList<>();
        for (RuleHypothesis candidate : replayed) {
            replayedTables.add(candidate.truthTable());
        }
        List<Map<String, Boolean>> promotedTables = new ArrayList<>();
        for (RuleHypothesis candidate : promotedCandidates) {
            promotedTables.add(candidate.truthTable());
        }
        if (!new LinkedHashSet<>(replayedTables).equals(new LinkedHashSet<>(promotedTables))
                || !new LinkedHashSet<>(replayedIds).equals(new LinkedHashSet<>(promotedIds))) {
            return new Decision(false, CODE_REPLAY_MISMATCH,
                    "the promoted candidate set " + promotedIds + " is not what the durable record "
                            + "reproduces over the successor space: the replay holds " + replayedIds
                            + " from " + admissible.size() + " admissible observation(s). A "
                            + "promotion may not differ from what the record supports — neither "
                            + "wider nor narrower, and neither in name nor in meaning",
                    null, List.of());
        }

        Set<String> observed = new LinkedHashSet<>();
        for (Observation observation : admissible) {
            observed.add(observation.assignmentKey());
        }
        Set<String> reserved = reservedAssignmentKeys == null ? Set.of()
                : new LinkedHashSet<>(reservedAssignmentKeys);
        String state = stateOf(successorSpace, replayed, observed, reserved, held);

        String version = store.nextWorldModelVersion(workspaceId, modelId);
        // Every durable position is unique inside its table, so the successor takes a position
        // strictly after the version it replaces and the two ledger events take positions of
        // their own. A promotion that reused a position would collide with the record it is
        // supposed to extend.
        long sequence = nextSequenceAbove(store, predecessor.sequence());
        long constructionSequence = nextSequenceAbove(store, sequence);
        long promotionSequence = nextSequenceAbove(store, constructionSequence);
        String reason = "the family " + predecessor.familyId() + " " + predecessor.familyVersion()
                + " was refuted by admissible evidence and the bounded construction over the "
                + "declared grammar produced " + promotedIds.size() + " candidate(s) that the "
                + "separate validation evidence supports; " + provenance;
        WorldModelRevision successor = new WorldModelRevision(modelId, version, workspaceId,
                episodeId, sequence, predecessor.environmentId(), predecessor.epoch(),
                successorFamilyId, successorFamilyVersion, predecessor.version(), replayedIds,
                replayedIds.size(), predecessor.survivorCount(), null, null, null, DISPOSITION,
                reason, assumptions, scope, state, now);
        List<WorldAdaptationEvent> events = new ArrayList<>(List.of(
                new WorldAdaptationEvent("wa-" + modelId + "-hfc-" + version, workspaceId, modelId,
                        constructionSequence, predecessor.environmentId(), predecessor.epoch(), "",
                        "", "", KIND_CONSTRUCTION, "", "", "", "", "", version, "", provenance,
                        assumptions, scope, now),
                new WorldAdaptationEvent("wa-" + modelId + "-hfp-" + version, workspaceId, modelId,
                        promotionSequence, predecessor.environmentId(), predecessor.epoch(), "", "",
                        "", KIND_PROMOTION, "", "", "", "", "", version, "",
                        "the promoted candidates are " + replayedIds + "; the predecessor "
                                + predecessor.version() + " is replaced and the model abstains "
                                + "where the promoted candidates disagree",
                        assumptions, scope, now)));
        List<Provenance> extra = additionalProvenance == null ? List.of()
                : List.copyOf(additionalProvenance);
        long bound = promotionSequence;
        int index = 0;
        for (Provenance row : extra) {
            long extraSequence = nextSequenceAbove(store, bound);
            bound = extraSequence;
            events.add(new WorldAdaptationEvent("wa-" + modelId + "-hfx-" + version + "-" + index,
                    workspaceId, modelId, extraSequence, predecessor.environmentId(),
                    predecessor.epoch(), "", "", "", row.kind(), row.assignmentKey(), "", "",
                    row.observationId(), row.caseId(), version, "", row.reason(), assumptions,
                    scope, now));
            index++;
        }
        if (consumedCommitment != null) {
            long consumedSequence = nextSequenceAbove(store, bound);
            events.add(new WorldAdaptationEvent("wa-" + modelId + "-hfv-" + version, workspaceId,
                    modelId, consumedSequence, predecessor.environmentId(), predecessor.epoch(), "",
                    "", "", HypothesisValidationRequirement.KIND_CONSUMED, "", "", "", "", "",
                    version, consumedCommitment.id(),
                    "this activation consumed the commitment " + consumedCommitment.id()
                            + ": its committed predictions and the separate validation evidence "
                            + "taken after them are spent, and no later promotion may reuse them",
                    assumptions, scope, now));
        }
        // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the served integration acceptance. The
        // predecessor and the consumption of the commitment are re-checked INSIDE the
        // transaction, so a writer that moved the version in force between this method's checks
        // and the write cannot produce a second successor from the same predecessor, and a
        // commitment cannot be consumed twice.
        final WorldAdaptationEvent consumed = consumedCommitment;
        CognitiveStore.Precondition guard = () -> {
            WorldModelRevision inForce = store.activeWorldModelRevision(workspaceId, modelId);
            if (inForce == null || !inForce.version().equals(predecessor.version())) {
                return false;
            }
            if (consumed == null) {
                return true;
            }
            for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
                if (HypothesisValidationRequirement.KIND_CONSUMED.equals(event.kind())
                        && consumed.id().equals(event.state())) {
                    return false;
                }
            }
            return true;
        };
        store.activateEpoch(successor, events, guard);
        return new Decision(true, CODE_ACTIVATED, reason, successor, events);
    }

    /**
     * The next durable position strictly above a bound.
     *
     * <p>The store's counter is monotonic, but a version written by an earlier process — or by a
     * caller that supplied its own position — may already sit at the counter's next value, and the
     * durable positions are unique inside their tables. The counter is therefore advanced until it
     * is past the bound, and the loop is bounded so that a counter that cannot advance fails loudly
     * instead of spinning.</p>
     *
     * @param store the store
     * @param bound the position the new record must be strictly after
     * @return the position
     */
    private static long nextSequenceAbove(CognitiveStore store, long bound) {
        long sequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
        for (int attempt = 0; attempt < 64 && sequence <= bound; attempt++) {
            sequence = store.nextSequence(ActiveDiscovery.SEQUENCE);
        }
        if (sequence <= bound) {
            throw new IllegalStateException("the durable position counter did not advance past "
                    + bound + "; a promotion cannot take a position that is already taken");
        }
        return sequence;
    }

    /**
     * The state of a successor, computed the way the kernel computes the state of a version.
     *
     * @param space     the successor space
     * @param survivors the candidates that survive the admissible record
     * @param observed  the assignments the admissible record covers
     * @param reserved  the assignments no probe may narrow the model on
     * @param held      the assignments whose observation does not constrain the model
     * @return the durable state
     */
    private static String stateOf(HypothesisSpace space, List<RuleHypothesis> survivors,
                                  Set<String> observed, Set<String> reserved, List<String> held) {
        if (survivors.isEmpty()) {
            return WorldModelRevision.STATE_INSUFFICIENT_NO_SURVIVOR;
        }
        if (survivors.size() == 1) {
            return WorldModelRevision.STATE_ACTIVE;
        }
        for (WorldInput assignment : space.allAssignments()) {
            if (observed.contains(assignment.key()) || reserved.contains(assignment.key())) {
                continue;
            }
            if (HypothesisSpace.informationGain(assignment, survivors) > 0.0) {
                return WorldModelRevision.STATE_ACTIVE;
            }
        }
        return held.isEmpty() ? WorldModelRevision.STATE_INSUFFICIENT_EXHAUSTED
                : WorldModelRevision.STATE_INSUFFICIENT_CONFLICTED;
    }
}
