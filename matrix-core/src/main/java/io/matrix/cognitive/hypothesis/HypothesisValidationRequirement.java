package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up 2) — the SEPARATE, APPLICABLE VALIDATION that an
 * activation requires, read from the durable record alone.
 *
 * <h2>The defect this closes</h2>
 *
 * <p>The previous handoff left one requirement open (§5.2): the coverage rule was a property of the
 * CHAIN, not of the served route, so a caller that did not use the chain could still promote through
 * the raw activation API. Original P3 requires "use separate validation data before promotion" as a
 * property of the mechanism, not of one orchestration. This class makes it a property of the
 * ACTIVATION: when the research/dev enablement is on, no successor is written unless the durable
 * record shows</p>
 *
 * <ol>
 *   <li>a construction-and-commitment row that applies to the version in force (absent →
 *       {@link #CODE_MISSING}, a row of another version, epoch or environment →
 *       {@link #CODE_STALE});</li>
 *   <li>for every assignment the commitment committed predictions for, an ADMITTED, applicable
 *       observation whose act of observing is DURABLY LATER than the commitment (an observation
 *       that already existed when the commitment was written is not separate validation →
 *       {@link #CODE_PRE_COMMIT});</li>
 *   <li>promoted candidates that are among the committed candidates and that the validation
 *       evidence of exactly that scope does not refute (evidence of another scope, or a set the
 *       committed scope does not support → {@link #CODE_WRONG_SCOPE});</li>
 *   <li>and a commitment that no earlier activation has already consumed
 *       ({@link #CODE_REPLAY}).</li>
 * </ol>
 *
 * <p>It reads the ledger, the cases, the occurrence standings and the revision lineage. It never
 * reads a world, an oracle, an evaluator label or a hidden rule, it takes no candidate list from a
 * caller beyond the set being promoted, and it grants no authority.</p>
 */
public final class HypothesisValidationRequirement {

    /** No durable construction-and-commitment row, or no admissible validation observation. */
    public static final String CODE_MISSING = "SEPARATE_VALIDATION_MISSING";

    /** A commitment exists but does not apply to the version, epoch or environment in force. */
    public static final String CODE_STALE = "SEPARATE_VALIDATION_STALE";

    /** The validation observation existed before the commitment: it is not separate evidence. */
    public static final String CODE_PRE_COMMIT = "SEPARATE_VALIDATION_PRE_COMMIT";

    /** The promoted set is outside the committed scope, or the committed scope refutes it. */
    public static final String CODE_WRONG_SCOPE = "SEPARATE_VALIDATION_WRONG_SCOPE";

    /** The commitment has already been consumed by an earlier activation. */
    public static final String CODE_REPLAY = "SEPARATE_VALIDATION_REPLAY";

    /** The durable row an activation writes to record that a commitment has been consumed. */
    public static final String KIND_CONSUMED = "HYPOTHESIS_VALIDATION_CONSUMED";

    /** The requirement is satisfied. */
    public static final String CODE_SATISFIED = "SEPARATE_VALIDATION_SATISFIED";

    /**
     * The durable row cannot be read back unambiguously — an entry cannot be separated from the
     * next, because the encoding it was written in uses a separator that also occurs inside an
     * assignment key.
     */
    public static final String CODE_AMBIGUOUS = "SEPARATE_VALIDATION_AMBIGUOUS";

    /** The durable row is readable but does not carry every committed pair. */
    public static final String CODE_INCOMPLETE = "SEPARATE_VALIDATION_INCOMPLETE";

    /**
     * The durable record carries no identifier that binds an admitted occurrence to its OWN act of
     * observing, so the reader cannot establish that the act postdates the commitment. The reader
     * FAILS CLOSED: it does not infer freshness from a case-grouped position.
     */
    public static final String CODE_ACT_UNBOUND = "SEPARATE_VALIDATION_ACT_UNBOUND";

    /** More than one durable row claims the same occurrence or the same episode. */
    public static final String CODE_DUPLICATE_ROW = "SEPARATE_VALIDATION_DUPLICATE_ROW";

    /** A durable row that binds an occurrence names a different case or assignment. */
    public static final String CODE_MISMATCHED_ROW = "SEPARATE_VALIDATION_MISMATCHED_ROW";

    private HypothesisValidationRequirement() {
    }

    /**
     * The outcome of checking the requirement.
     *
     * @param satisfied  whether the separate, applicable validation stands
     * @param code       the machine-readable outcome
     * @param reason     the words that say what happened
     * @param commitment the applicable durable commitment, or null
     */
    public record Reading(boolean satisfied, String code, String reason,
                          WorldAdaptationEvent commitment, List<Provenance> provenance) {

        public Reading(boolean satisfied, String code, String reason,
                       WorldAdaptationEvent commitment) {
            this(satisfied, code, reason, commitment, List.of());
        }
    }

    /**
     * The exact occurrence and case a committed assignment was validated on.
     *
     * @param assignmentKey the committed assignment
     * @param occurrenceId  the exact admitted occurrence the validation rests on
     * @param caseId        the canonical case that occurrence observed
     * @param markerSequence the durable position of the PRE-EXECUTION marker of that act
     */
    public record Provenance(String assignmentKey, String occurrenceId, String caseId,
                             long markerSequence) {
    }

    /**
     * The machine-readable payload of a durable construction-and-commitment row.
     *
     * <p>One format for every writer, so that a reader can recover the committed candidates and
     * their committed predictions from the row alone.</p>
     *
     * @param candidateIds          the candidate identifiers, in order
     * @param candidates            the candidates the predictions are read from
     * @param validationAssignments the assignments the predictions are committed for
     * @return the payload
     */
    public static String payload(List<String> candidateIds, List<RuleHypothesis> candidates,
                                 List<String> validationAssignments) {
        StringBuilder builder = new StringBuilder("candidates=");
        builder.append(String.join("|", candidateIds));
        builder.append(";commit=");
        List<String> entries = new ArrayList<>();
        for (String key : validationAssignments) {
            for (RuleHypothesis candidate : candidates) {
                Boolean value = candidate.truthTable().get(key);
                entries.add(key + ":" + candidate.id() + "="
                        + (Boolean.TRUE.equals(value) ? "1" : "0"));
            }
        }
        // Entries are separated by ';' because an assignment key itself contains ',' — a separator
        // that also occurs inside a key would make the row unreadable to the very reader that has
        // to recover the committed predictions from it.
        builder.append(String.join(";", entries));
        return builder.toString();
    }

    /**
     * The committed candidate identifiers, the assignments they were committed for, and the
     * COMMITTED PREDICTION BIT of every (assignment, candidate) pair.
     *
     * @param candidateIds the committed candidate identifiers, in order
     * @param assignments  the committed assignments, in order
     * @param predictions  the committed bits, keyed by assignment and then by candidate id
     */
    public record Committed(List<String> candidateIds, List<String> assignments,
                            Map<String, Map<String, Boolean>> predictions) {

        public Committed {
            candidateIds = candidateIds == null ? List.of() : List.copyOf(candidateIds);
            assignments = assignments == null ? List.of() : List.copyOf(assignments);
            predictions = predictions == null ? Map.of() : Map.copyOf(predictions);
        }

        /** The committed bit of one pair, or null when the pair was not committed. */
        public Boolean prediction(String assignmentKey, String candidateId) {
            Map<String, Boolean> byCandidate = predictions.get(assignmentKey);
            return byCandidate == null ? null : byCandidate.get(candidateId);
        }
    }

    /**
     * The outcome of reading a durable commitment payload.
     *
     * @param code      {@link #CODE_SATISFIED}, {@link #CODE_AMBIGUOUS},
     *                  {@link #CODE_INCOMPLETE} or {@link #CODE_MISSING}
     * @param reason    the words that say what happened
     * @param committed the commitment, or null when the row is refused
     */
    public record Read(String code, String reason, Committed committed) {
    }

    /**
     * Parses a durable commitment payload.
     *
     * @param payload the payload
     * @return the committed candidates, assignments and bits, or null when the row is refused
     */
    public static Committed parse(String payload) {
        return read(payload).committed();
    }

    /**
     * Reads a durable commitment payload STRICTLY.
     *
     * <p>The encoding is {@code candidates=<id>|<id>;commit=<key>:<id>=<0|1>;<key>:<id>=<0|1>}.
     * Every entry must be exactly one pair whose identifier is one of the committed candidates and
     * whose bit is 0 or 1, every pair must appear exactly once, and the pairs must form the full
     * rectangle of committed assignments by committed candidates. An entry that does not have that
     * shape is AMBIGUOUS — which is what an encoding whose separator also occurs inside an
     * assignment key produces — and a readable row that is missing a pair is INCOMPLETE. Neither is
     * guessed at.</p>
     *
     * @param payload the payload
     * @return the reading
     */
    public static Read read(String payload) {
        if (payload == null || !payload.startsWith("candidates=")
                || !payload.contains(";commit=")) {
            return new Read(CODE_MISSING, "the row does not carry a candidates section and a "
                    + "commit section", null);
        }
        String candidates = payload.substring("candidates=".length(), payload.indexOf(";commit="));
        String commit = payload.substring(payload.indexOf(";commit=") + ";commit=".length());
        List<String> ids = new ArrayList<>();
        // The limit -1 keeps a TRAILING separator, which a plain split would silently drop: a row
        // that ends its candidates section with '|' names a candidate that is not there, and a
        // reader that dropped the empty tail would commit a set the row does not carry.
        for (String id : candidates.split("\\|", -1)) {
            if (id.isBlank()) {
                return new Read(CODE_AMBIGUOUS, "the candidates section carries a blank "
                        + "identifier, so the committed set cannot be recovered", null);
            }
            ids.add(id.trim());
        }
        if (ids.isEmpty()) {
            return new Read(CODE_MISSING, "the row commits no candidate", null);
        }
        if (commit.isBlank()) {
            return new Read(CODE_MISSING, "the row commits no prediction", null);
        }
        // Every committed pair ENDS with ":<committedCandidateId>=<0|1>". That terminator is what
        // makes the row recoverable: an assignment key contains ',' but never ':', so the pairs can
        // be separated without guessing where a key ends — which is exactly what a reader that
        // split on the entry separator could not do.
        List<String> keys = new ArrayList<>();
        Map<String, Map<String, Boolean>> predictions = new LinkedHashMap<>();
        // A row is written in ONE encoding. The retained legacy grammar joins its entries with ','
        // and the current grammar joins them with ';'; a row that mixes the two is not a row any
        // writer wrote, and a reader that accepted it would be reading a format that does not exist.
        Character separator = null;
        int cursor = 0;
        while (cursor < commit.length()) {
            int matchStart = -1;
            String matchedId = null;
            char matchedBit = 0;
            for (String id : ids) {
                String tail = ":" + id + "=";
                int at = commit.indexOf(tail, cursor);
                while (at >= 0) {
                    int bitAt = at + tail.length();
                    if (bitAt < commit.length()
                            && (commit.charAt(bitAt) == '0' || commit.charAt(bitAt) == '1')) {
                        if (matchStart < 0 || at < matchStart) {
                            matchStart = at;
                            matchedId = id;
                            matchedBit = commit.charAt(bitAt);
                        } else if (at == matchStart && !id.equals(matchedId)) {
                            return new Read(CODE_AMBIGUOUS, "the pair at position " + at
                                    + " could be read as more than one committed candidate", null);
                        }
                        break;
                    }
                    at = commit.indexOf(tail, at + 1);
                }
            }
            if (matchStart < 0) {
                return new Read(CODE_AMBIGUOUS, "the commit section carries text from position "
                        + cursor + " that ends no committed pair ('"
                        + commit.substring(cursor) + "'); the row cannot be read back "
                        + "unambiguously", null);
            }
            String segment = commit.substring(cursor, matchStart);
            if (cursor > 0) {
                if (segment.isEmpty() || (segment.charAt(0) != ',' && segment.charAt(0) != ';')) {
                    return new Read(CODE_AMBIGUOUS, "the pair at position " + matchStart
                            + " is not separated from the pair before it", null);
                }
                char boundary = segment.charAt(0);
                if (separator == null) {
                    separator = boundary;
                } else if (boundary != separator) {
                    return new Read(CODE_AMBIGUOUS, "the row mixes the entry separators '"
                            + separator + "' and '" + boundary + "': no writer writes a row in two "
                            + "encodings, so the pairs cannot be recovered unambiguously", null);
                }
                segment = segment.substring(1);
            }
            String key = segment;
            if (!isCanonicalAssignment(key)) {
                return new Read(CODE_AMBIGUOUS, "the committed pair at position " + matchStart
                        + " does not name a canonical assignment", null);
            }
            if (!keys.contains(key)) {
                keys.add(key);
            }
            Map<String, Boolean> byCandidate =
                    predictions.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
            if (byCandidate.put(matchedId, matchedBit == '1') != null) {
                return new Read(CODE_AMBIGUOUS, "the pair " + key + " / " + matchedId
                        + " is committed twice", null);
            }
            cursor = matchStart + (":" + matchedId + "=").length() + 1;
        }
        for (String key : keys) {
            Map<String, Boolean> byCandidate = predictions.get(key);
            for (String id : ids) {
                if (!byCandidate.containsKey(id)) {
                    return new Read(CODE_INCOMPLETE, "the commitment carries no prediction for the "
                            + "pair " + key + " / " + id + "; a partial rectangle cannot be "
                            + "validated", null);
                }
            }
        }
        for (String key : predictions.keySet()) {
            if (predictions.get(key).size() != ids.size()) {
                return new Read(CODE_INCOMPLETE, "the commitment at " + key + " does not cover "
                        + "every committed candidate", null);
            }
        }
        return new Read(CODE_SATISFIED, "the commitment names " + ids.size() + " candidate(s) and "
                + keys.size() + " assignment(s) with a committed prediction for every pair",
                new Committed(List.copyOf(ids), List.copyOf(keys), predictions));
    }

    static WorldAdaptationEvent resolveAct(List<ActiveDiscovery.Execution> executions,
            Map<String, WorldAdaptationEvent> rows, ObservationOccurrence occurrence,
            WorldInput input) {
        WorldAdaptationEvent direct = rows.get(occurrence.id());
        if (direct != null) {
            return direct;
        }
        if (occurrence.episodeId() == null || occurrence.episodeId().isBlank()
                || occurrence.signalId() == null || occurrence.signalId().isBlank()) {
            return null;
        }
        WorldAdaptationEvent matched = null;
        for (ActiveDiscovery.Execution execution : executions) {
            if (!ActiveDiscovery.Execution.EXECUTED.equals(execution.status())
                    || !occurrence.episodeId().equals(execution.episodeId())
                    || !occurrence.signalId().equals(execution.signalId())
                    || !input.key().equals(execution.assignmentKey())
                    || execution.observedLamp() == null
                    || !occurrence.caseId().equals(
                            MicroWorldCodec.caseIdFor(input, execution.observedLamp()))) {
                continue;
            }
            WorldAdaptationEvent row = rows.get(execution.observationId());
            if (row == null || !java.util.Objects.equals(row.environmentId(), execution.environmentId())
                    || !execution.observedLamp().toString().equals(row.observedValue())) {
                continue;
            }
            if (matched != null) {
                return null;
            }
            matched = row;
        }
        return matched;
    }

    private static boolean isCanonicalAssignment(String key) {
        String previousName = "";
        for (String token : key.split(",", -1)) {
            int equals = token.indexOf('=');
            if (equals <= 0 || equals != token.length() - 2) {
                return false;
            }
            String name = token.substring(0, equals);
            char bit = token.charAt(equals + 1);
            if (name.compareTo(previousName) <= 0 || !name.equals(name.strip())
                    || name.indexOf(':') >= 0 || name.indexOf(';') >= 0
                    || (bit != '0' && bit != '1')) {
                return false;
            }
            previousName = name;
        }
        return true;
    }

    /**
     * Checks that the durable record carries a separate, applicable validation for the promotion.
     *
     * @param store       the durable cognitive store
     * @param knowledge   the knowledge store over the same database
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param predecessor the version in force the promotion replaces
     * @param promoted    the candidates the promotion would write
     * @param variables   the vocabulary of the domain
     * @return the reading; a refusal names what the record does not contain
     */
    public static Reading verify(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                                 String modelId, WorldModelRevision predecessor,
                                 List<RuleHypothesis> promoted, Set<String> variables) {
        if (store == null || knowledge == null || predecessor == null) {
            throw new IllegalArgumentException("the requirement needs both stores and the version "
                    + "in force");
        }
        List<WorldAdaptationEvent> commitments = new ArrayList<>();
        List<WorldAdaptationEvent> consumed = new ArrayList<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (HypothesisFormationChain.KIND_COMMITMENT.equals(event.kind())) {
                commitments.add(event);
            } else if (KIND_CONSUMED.equals(event.kind())) {
                consumed.add(event);
            }
        }
        if (commitments.isEmpty()) {
            return new Reading(false, CODE_MISSING, "no durable construction-and-commitment row "
                    + "exists for the model " + modelId + "; a promotion without a commitment has "
                    + "no predictions to have been committed before the outcomes, so no separate "
                    + "validation can stand", null);
        }
        WorldAdaptationEvent applicable = null;
        for (WorldAdaptationEvent event : commitments) {
            boolean sameVersion = event.modelVersion() != null
                    && event.modelVersion().equals(predecessor.version());
            boolean sameEpoch = event.epoch() == null
                    || event.epoch().equals(predecessor.epoch());
            boolean sameEnvironment = event.environmentId() == null
                    || event.environmentId().equals(predecessor.environmentId());
            if (sameVersion && sameEpoch && sameEnvironment) {
                applicable = event;
            }
        }
        if (applicable == null) {
            return new Reading(false, CODE_STALE, "a commitment exists for the model " + modelId
                    + " but none of them applies to the version " + predecessor.version()
                    + " in force (epoch " + predecessor.epoch() + ", environment "
                    + predecessor.environmentId() + "); a commitment about another version, epoch "
                    + "or environment is history and cannot validate this promotion", null);
        }
        for (WorldAdaptationEvent event : consumed) {
            if (applicable.id().equals(event.state())) {
                return new Reading(false, CODE_REPLAY, "the commitment " + applicable.id()
                        + " has already been consumed by an earlier activation (row " + event.id()
                        + "); a promotion may not reuse the validation evidence of a decision that "
                        + "was already made", applicable);
            }
        }
        Read row = read(applicable.state());
        if (row.committed() == null) {
            return new Reading(false, row.code(), "the durable commitment " + applicable.id()
                    + " cannot be read back: " + row.reason(), applicable);
        }
        Committed committed = row.committed();
        List<String> promotedIds = new ArrayList<>();
        for (RuleHypothesis candidate : promoted) {
            promotedIds.add(candidate.id());
        }
        for (String id : promotedIds) {
            if (!committed.candidateIds().contains(id)) {
                return new Reading(false, CODE_WRONG_SCOPE, "the promoted candidate " + id
                        + " is not among the candidates the commitment " + applicable.id()
                        + " names (" + committed.candidateIds() + "); a promotion may not promote "
                        + "outside the scope that was committed", applicable);
            }
        }

        // ── the COMMITTED PREDICTION BITS ──────────────────────────────────────
        // The commitment carries what each candidate predicted at each committed assignment. The
        // promoted candidate is the thing the activation will write, so its own prediction at
        // every committed assignment must BE the committed bit: an identifier is a name, and a
        // candidate that carries a committed identifier while predicting something else was never
        // committed.
        for (RuleHypothesis candidate : promoted) {
            for (String key : committed.assignments()) {
                Boolean bit = committed.prediction(key, candidate.id());
                if (bit == null) {
                    return new Reading(false, CODE_INCOMPLETE, "the commitment " + applicable.id()
                            + " carries no prediction for the pair " + key + " / " + candidate.id(),
                            applicable);
                }
                WorldInput input;
                try {
                    input = MicroWorldCodec.parseAssignment(key, variables);
                } catch (IllegalArgumentException e) {
                    return new Reading(false, CODE_WRONG_SCOPE, "the committed assignment " + key
                            + " is not an assignment of the declared vocabulary", applicable);
                }
                if (candidate.valueAt(input).isEmpty()
                        || candidate.valueAt(input).get() != bit) {
                    return new Reading(false, CODE_WRONG_SCOPE, "the promoted candidate "
                            + candidate.id() + " predicts "
                            + candidate.valueAt(input).map(Object::toString).orElse("nothing")
                            + " at the committed assignment " + key + " while the commitment "
                            + applicable.id() + " committed " + bit + "; a promotion binds the "
                            + "predictions that were committed, not a name", applicable);
                }
            }
        }

        // ── the admissible evidence of exactly the committed scope ─────────────
        // Admissibility is judged against the revision lineage of the version NOW in force — the
        // same rule the chain's own validation applies — while the commitment's applicability is
        // judged against the predecessor the promotion replaces.
        WorldModelRevision current = store.activeWorldModelRevision(workspaceId, modelId);
        WorldModelRevision judged = current == null ? predecessor : current;
        Set<String> admitted = new LinkedHashSet<>(FamilyVerdictReader.admittedApplicableOccurrences(
                store, knowledge, workspaceId, judged.environmentId(), judged.epoch(), judged));
        Map<String, io.matrix.knowledge.Case> cases = new LinkedHashMap<>();
        for (io.matrix.knowledge.Case recorded : knowledge.cases(workspaceId)) {
            cases.put(recorded.id(), recorded);
        }
        // ── THE EXACT ACT, AND THE EXACT ORDERING ────────────────────────────
        // The adaptation row that names an occurrence is allocated AFTER the measurement, so its
        // position cannot establish WHEN the measurement occurred: it can only say that the row was
        // written later. The durable marker allocated BEFORE the world is asked is the probe
        // proposal of the episode the occurrence belongs to; an episode carries at most one act of
        // observing, so that marker bounds the measurement from below. The reader therefore binds
        // the occurrence to its own act AND requires the pre-execution marker to postdate the
        // commitment. Duplicate or mismatched rows are refused rather than reconciled.
        // The marker is bound by the proposal's IDENTIFIER, which the writer derives from the
        // episode ("prp-" + episodeId). That binding is unchanged by the correction of the
        // store's proposal reader, which previously transposed the episode and workspace
        // columns and now hands each column to the record's own position; the identifier, the
        // sequence and the assignment this reading depends on were never affected.
        Map<String, ActiveDiscovery.Proposal> proposalById = new LinkedHashMap<>();
        for (ActiveDiscovery.Proposal proposal : store.probeProposals(workspaceId)) {
            proposalById.put(proposal.id(), proposal);
        }
        Map<String, Long> actSequenceByOccurrence = new LinkedHashMap<>();
        List<ActiveDiscovery.Execution> executions = store.probeExecutions(workspaceId);
        Map<String, WorldAdaptationEvent> actRowByOccurrence = new LinkedHashMap<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (!WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())
                    || event.observationId() == null || event.observationId().isBlank()) {
                continue;
            }
            if (actRowByOccurrence.put(event.observationId(), event) != null) {
                return new Reading(false, CODE_DUPLICATE_ROW, "two adaptation rows claim the "
                        + "occurrence " + event.observationId() + "; a reader cannot tell which row "
                        + "is the act", applicable);
            }
            actSequenceByOccurrence.put(event.observationId(), event.sequence());
        }
        List<Observation> validation = new ArrayList<>();
        List<Provenance> provenance = new ArrayList<>();
        for (String key : committed.assignments()) {
            Observation after = null;
            boolean admissible = false;
            for (ObservationOccurrence occurrence : knowledge.occurrences(workspaceId)) {
                if (!admitted.contains(occurrence.id())) {
                    continue;
                }
                io.matrix.knowledge.Case recorded = cases.get(occurrence.caseId());
                if (recorded == null) {
                    continue;
                }
                WorldInput input;
                try {
                    input = MicroWorldCodec.parseAssignment(recorded.conditions(), variables);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (!input.key().equals(key)) {
                    continue;
                }
                admissible = true;
                WorldAdaptationEvent actRow = resolveAct(
                        executions, actRowByOccurrence, occurrence, input);
                if (actRow == null) {
                    return new Reading(false, CODE_ACT_UNBOUND, "the admitted occurrence "
                            + occurrence.id() + " at the committed assignment " + key + " is named "
                            + "by no adaptation row, so it cannot be bound to its own act of "
                            + "observing; the canonical case " + occurrence.caseId() + " is shared "
                            + "by every act of observing the same fact and cannot bind it",
                            applicable);
                }
                if (!key.equals(actRow.assignmentKey())
                        || !occurrence.caseId().equals(actRow.caseId())) {
                    return new Reading(false, CODE_MISMATCHED_ROW, "the adaptation row "
                            + actRow.id() + " that claims the occurrence " + occurrence.id()
                            + " names the assignment " + actRow.assignmentKey() + " and the case "
                            + actRow.caseId() + ", while the occurrence is at " + key + " on the "
                            + "case " + occurrence.caseId() + "; a mismatched row binds nothing",
                            applicable);
                }
                ActiveDiscovery.Proposal marker =
                        proposalById.get("prp-" + occurrence.episodeId());
                if (marker == null) {
                    return new Reading(false, CODE_ACT_UNBOUND, "the occurrence "
                            + occurrence.id() + " belongs to the episode " + occurrence.episodeId()
                            + ", which carries no probe proposal; without the marker allocated "
                            + "BEFORE the world was asked, the reader cannot establish when the "
                            + "measurement occurred", applicable);
                }
                if (!key.equals(marker.assignmentKey())) {
                    return new Reading(false, CODE_MISMATCHED_ROW, "the pre-execution marker "
                            + marker.id() + " of the occurrence " + occurrence.id() + " names the "
                            + "assignment " + marker.assignmentKey() + " while the occurrence is at "
                            + key, applicable);
                }
                if (marker.sequence() > applicable.sequence()) {
                    boolean lamp = recorded.outcome() != null
                            && recorded.outcome().contains(MicroWorldCodec.LAMP_ON);
                    after = new Observation("obs-" + occurrence.id(), input, lamp, false,
                            occurrence.observedAt(), ObservationDisposition.ACCEPTED);
                    provenance.add(new Provenance(key, occurrence.id(), occurrence.caseId(),
                            marker.sequence()));
                }
            }
            if (!admissible) {
                return new Reading(false, CODE_MISSING, "the committed validation assignment " + key
                        + " carries no admitted, applicable observation; a candidate set cannot be "
                        + "validated on evidence that was never taken", applicable);
            }
            if (after == null) {
                return new Reading(false, CODE_PRE_COMMIT, "every admitted observation of the "
                        + "committed validation assignment " + key + " was already in the record "
                        + "when the commitment " + applicable.id() + " was written; a prediction "
                        + "committed after the outcome is not a commitment, and the evidence is "
                        + "not separate", applicable);
            }
            validation.add(after);
        }

        for (RuleHypothesis candidate : promoted) {
            for (Observation observation : validation) {
                if (candidate.valueAt(observation.input()).isPresent()
                        && candidate.valueAt(observation.input()).get() != observation.lamp()) {
                    return new Reading(false, CODE_WRONG_SCOPE, "the promoted candidate "
                            + candidate.id() + " is refuted by the committed validation evidence at "
                            + observation.assignmentKey() + "; the separate validation data of the "
                            + "committed scope does not support it", applicable);
                }
            }
        }
        return new Reading(true, CODE_SATISFIED, "the commitment " + applicable.id() + " applies to "
                + "the version " + predecessor.version() + " in force and is followed by "
                + validation.size() + " admitted, applicable validation observation(s) of the "
                + "committed scope, each bound to its own act and to a pre-execution marker later "
                + "than the commitment", applicable, List.copyOf(provenance));
    }
}
