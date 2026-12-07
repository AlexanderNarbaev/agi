package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.OccurrenceBinding;
import io.matrix.knowledge.standing.ModelRevisionBinding;
import io.matrix.knowledge.standing.ModelRevisionLineage;
import io.matrix.knowledge.standing.OccurrenceApplicability;
import io.matrix.knowledge.standing.OccurrenceStanding;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
 *       already answered, is HISTORY and not a trigger.</li>
 *   <li><b>What EXACT act does it rest on?</b> The verdict row records the acts of observing that
 *       exclude the family — the occurrence identity, the case and the assignment of each — and
 *       this reader REVALIDATES every one of them: the occurrence must exist, it must stand
 *       {@link OccurrenceStanding#ADMITTED} NOW, its case must be the recorded case, that case must
 *       be the recorded assignment, and its durable circumstances (environment, epoch, revision
 *       lineage) must still apply to the claim made now.</li>
 * </ol>
 *
 * <h2>Why "some admitted evidence" is not enough</h2>
 *
 * <p>The bridge follow-up measured the counterexample this closes: a verdict that named an
 * unverified act passed whenever an UNRELATED admitted observation shared the model context. A
 * verdict is a claim that the family is excluded BY ITS OWN EVIDENCE, so a different admitted act
 * in the same context must not substitute for the recorded support — an exclusion nothing in the
 * record still stands behind is not an exclusion. A row written before this rule carries no
 * recorded support at all: it stays readable as HISTORY and it does not authorise a construction.</p>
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

    /** A verdict applies but the support it records does not revalidate. */
    public static final String CODE_UNSUPPORTED = "VERDICT_UNSUPPORTED";

    /** A verdict row records no exact support: it is history and authorises nothing. */
    public static final String CODE_LEGACY = "VERDICT_SUPPORT_NOT_RECORDED";

    /** The prefix of the durable payload that records the exact support. */
    public static final String SUPPORT_PREFIX = "support=";

    private FamilyVerdictReader() {
    }

    /**
     * One act of observing a verdict records as its support.
     *
     * @param occurrenceId  the identity of the act
     * @param caseId        the canonical case the act observed
     * @param assignmentKey the canonical assignment the case is
     */
    public record Support(String occurrenceId, String caseId, String assignmentKey) {

        public Support {
            if (occurrenceId == null || occurrenceId.isBlank()) {
                throw new IllegalArgumentException("a recorded support must name the act it is");
            }
            caseId = caseId == null ? "" : caseId;
            assignmentKey = assignmentKey == null ? "" : assignmentKey;
        }
    }

    /**
     * A family verdict that applies to the claim made now, with the exact acts it rests on.
     *
     * @param event                 the durable ledger row
     * @param familyId              the family the verdict refuted, taken from the version in force
     * @param admittedOccurrenceIds the RECORDED acts, each revalidated by this reader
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
     * The durable payload that records the exact support of a verdict.
     *
     * <p>The writer and the reader share this one definition: an entry is
     * {@code <occurrenceId>:<caseId>:<assignmentKey>} and entries are separated by {@code |}. A
     * canonical assignment key contains commas and equals signs and never a colon.</p>
     *
     * @param support the acts the exclusion rests on
     * @return the payload
     */
    public static String supportPayload(List<Support> support) {
        List<String> entries = new ArrayList<>();
        for (Support entry : support) {
            entries.add(entry.occurrenceId() + ":" + entry.caseId() + ":" + entry.assignmentKey());
        }
        return SUPPORT_PREFIX + String.join("|", entries);
    }

    /**
     * Reads the exact support a verdict row records.
     *
     * @param state the row's payload
     * @return the recorded acts, or null when the row records none
     */
    public static List<Support> parseSupport(String state) {
        if (state == null || !state.startsWith(SUPPORT_PREFIX)) {
            return null;
        }
        String body = state.substring(SUPPORT_PREFIX.length());
        if (body.isBlank()) {
            return null;
        }
        List<Support> out = new ArrayList<>();
        for (String entry : body.split("\\|")) {
            String[] parts = entry.split(":", 3);
            if (parts.length != 3 || parts[0].isBlank() || parts[2].isBlank()) {
                return null;
            }
            Support support = new Support(parts[0].trim(), parts[1].trim(), parts[2].trim());
            if (out.contains(support)) {
                return null;
            }
            out.add(support);
        }
        return out.isEmpty() ? null : List.copyOf(out);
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
        return read(store, knowledge, workspaceId, modelId, environmentId, currentEpoch, null);
    }

    /**
     * Reads the current applicable family verdict for a model, in a world's own vocabulary.
     *
     * <p>The vocabulary is a PARSING fact and not a decision: it says how a recorded case's
     * conditions are read into an assignment. The decision is the same one in every caller.</p>
     *
     * @param store         the durable cognitive store
     * @param knowledge     the knowledge store over the same database
     * @param workspaceId   the workspace
     * @param modelId       the model
     * @param environmentId the environment the claim is made of
     * @param currentEpoch  the epoch in force
     * @param variables     the world's variables, or null for the micro-world's own
     * @return the reading; {@link #CODE_ABSENT} and {@link #CODE_SUPERSEDED} refuse
     */
    public static Reading read(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                               String modelId, String environmentId, String currentEpoch,
                               Set<String> variables) {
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

        // ── THE EXACT SUPPORT ────────────────────────────────────────────────
        List<Support> recorded = parseSupport(last.state());
        if (recorded == null) {
            return new Reading(false, CODE_LEGACY, "the verdict " + last.id() + " records no exact "
                    + "support: it was written before the acts of observing were bound to the "
                    + "verdict, so nothing in the record says WHICH act excludes the family. It "
                    + "stays readable as history and it authorises no construction", null);
        }
        List<ModelRevisionBinding> revisions = new ArrayList<>();
        for (WorldModelRevision revision : store.worldModelRevisions(workspaceId)) {
            revisions.add(new ModelRevisionBinding(revision.id(), revision.version(),
                    revision.parentVersion(), revision.epoch(), revision.environmentId()));
        }
        String currentRevisionKey = active.id() + "@" + active.version();
        Map<String, ObservationOccurrence> occurrences = new LinkedHashMap<>();
        for (ObservationOccurrence occurrence : knowledge.occurrences(workspaceId)) {
            occurrences.put(occurrence.id(), occurrence);
        }
        Map<String, Case> cases = new LinkedHashMap<>();
        for (Case durableCase : knowledge.cases(workspaceId)) {
            cases.put(durableCase.id(), durableCase);
        }
        List<String> support = new ArrayList<>();
        for (Support entry : recorded) {
            ObservationOccurrence occurrence = occurrences.get(entry.occurrenceId());
            if (occurrence == null) {
                return unsupported(last, "it names the act " + entry.occurrenceId()
                        + ", which is not in the record");
            }
            if (knowledge.standingOf(workspaceId, occurrence.id()) != OccurrenceStanding.ADMITTED) {
                return unsupported(last, "the act " + entry.occurrenceId() + " does not stand "
                        + "ADMITTED now (it stands "
                        + knowledge.standingOf(workspaceId, occurrence.id()) + ")");
            }
            if (!entry.caseId().isBlank() && !entry.caseId().equals(occurrence.caseId())) {
                return unsupported(last, "the act " + entry.occurrenceId() + " observed the case "
                        + occurrence.caseId() + " and the verdict records the case "
                        + entry.caseId());
            }
            Case observed = cases.get(occurrence.caseId());
            if (observed == null) {
                return unsupported(last, "the case " + occurrence.caseId() + " of the act "
                        + entry.occurrenceId() + " is not in the record");
            }
            String key;
            try {
                key = MicroWorldCodec.parseAssignment(observed.conditions(), variables).key();
            } catch (IllegalArgumentException e) {
                return unsupported(last, "the case " + occurrence.caseId() + " of the act "
                        + entry.occurrenceId() + " is not an observation of the declared domain");
            }
            if (!key.equals(entry.assignmentKey())) {
                return unsupported(last, "the case " + occurrence.caseId() + " of the act "
                        + entry.occurrenceId() + " is the assignment " + key
                        + " and the verdict records the assignment " + entry.assignmentKey());
            }
            OccurrenceBinding binding = knowledge.occurrenceBinding(workspaceId, occurrence.id());
            Set<String> applicable = binding == null ? Set.of()
                    : new LinkedHashSet<>(ModelRevisionLineage.applicableTo(
                            binding.modelRevisionId(), revisions));
            if (!OccurrenceApplicability.judge(binding, environmentId, currentEpoch,
                    currentRevisionKey, applicable).certifies()) {
                return unsupported(last, "the act " + entry.occurrenceId() + " no longer applies to "
                        + "the claim made now: its environment, epoch or revision lineage is not "
                        + "the one in force");
            }
            support.add(occurrence.id());
        }
        return new Reading(true, CODE_APPLICABLE, "the verdict of " + last.id() + " applies to the "
                + "version " + active.version() + " in force and rests on the exact "
                + support.size() + " recorded act(s) of observing, each revalidated: "
                + support, new Verdict(last, active.familyId(), support));
    }

    private static Reading unsupported(WorldAdaptationEvent last, String what) {
        return new Reading(false, CODE_UNSUPPORTED, "the verdict " + last.id() + " does not "
                + "revalidate: " + what + ". A different admitted act in the same context does not "
                + "substitute for the recorded support", null);
    }

    /**
     * The admitted occurrences whose durable circumstances still apply to a claim made now.
     *
     * <p>This is the standing layer's own rule, applied here rather than re-invented: an occurrence
     * must stand ADMITTED, and {@link OccurrenceApplicability} must certify it for this
     * environment, this epoch and this revision lineage. It is NOT the support of a verdict — a
     * verdict's support is the exact acts it records — and it is kept because the construction
     * reads the admissible evidence of the workspace through it.</p>
     *
     * @param store         the durable cognitive store
     * @param knowledge     the knowledge store over the same database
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
