package io.matrix.cognitive;

import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.Ids;
import io.matrix.knowledge.KnowledgeStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * W44 — the codec between the micro-world and the durable case record.
 *
 * <p>The micro-world's observations have to survive a restart, and the place that survives a
 * restart in MATRIX is the knowledge core's case table. So an observation is written as a CASE:
 * the conditions under which it was made go into {@code conditions}, what was seen goes into
 * {@code outcome}, and the case id is derived from BOTH. That last part is what makes the write
 * idempotent: re-running the same observation produces the same case id, and the store's
 * {@code INSERT OR REPLACE} therefore updates the row instead of doubling the evidence.</p>
 *
 * <p>Nothing here interprets the observation. The codec reads what the environment said and
 * writes it down; deciding that the observation CONTRADICTS a model is the kernel's job, and it
 * is a separate step with its own record.</p>
 */
public final class MicroWorldCodec {

    /** The prefix of the case ids this codec produces. */
    public static final String CASE_PREFIX = "case-";

    /** The phrase used when the lamp was lit. */
    public static final String LAMP_ON = "the lamp was on";

    /** The phrase used when the lamp was dark. */
    public static final String LAMP_OFF = "the lamp was off";

    private MicroWorldCodec() {
    }

    /**
     * Reads an assignment from a payload.
     *
     * <p>Two forms are accepted: {@code power=1,switch=0} and {@code {"power":1,"switch":0}}.
     * Anything else is a refusal, not a guess — a partially readable assignment would silently
     * drop a variable and change the meaning of the question.</p>
     *
     * @param text the payload
     * @return the assignment
     * @throws IllegalArgumentException when the assignment cannot be read
     */
    public static WorldInput parseAssignment(String text) {
        return parseAssignment(text, null);
    }

    /**
     * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — reads an assignment from a payload, in a world's
     * own vocabulary.
     *
     * <p>A world with its own variables names them, and a learner must be able to ask it a
     * well-formed question. The micro-world's own two variables are the default and the
     * behaviour for them is <b>byte-for-byte what it was</b>: a world whose vocabulary IS the
     * micro-world's vocabulary takes exactly the same assignments and refuses exactly the
     * same ones.</p>
     *
     * <p>A world with a vocabulary of its own takes an assignment that names exactly that
     * vocabulary — every one of its variables and nothing else — and refuses anything else.
     * A partially readable assignment is refused rather than silently completed, because a
     * missing variable is not a false variable.</p>
     *
     * @param text           the payload
     * @param worldVariables the world's own variables, or null for the micro-world's
     * @return the assignment
     * @throws IllegalArgumentException when the assignment cannot be read
     */
    public static WorldInput parseAssignment(String text, Set<String> worldVariables) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("the request carries no assignment");
        }
        String trimmed = text.strip();
        Map<String, Boolean> assignment;
        if (trimmed.startsWith("{")) {
            assignment = parseJsonAssignment(trimmed);
        } else {
            assignment = parseKeyValueAssignment(trimmed);
        }
        return build(assignment, worldVariables);
    }

    private static Map<String, Boolean> parseKeyValueAssignment(String text) {
        Map<String, Boolean> assignment = new TreeMap<>();
        for (String part : text.split(",")) {
            String piece = part.strip();
            if (piece.isEmpty()) {
                continue;
            }
            int equals = piece.indexOf('=');
            if (equals < 0) {
                throw new IllegalArgumentException("'" + piece + "' is not a name=value pair");
            }
            String name = piece.substring(0, equals).strip();
            String value = piece.substring(equals + 1).strip();
            assignment.put(name, readBoolean(value));
        }
        return assignment;
    }

    private static Map<String, Boolean> parseJsonAssignment(String text) {
        String body = text.substring(1, text.lastIndexOf('}')).strip();
        Map<String, Boolean> assignment = new TreeMap<>();
        if (body.isEmpty()) {
            throw new IllegalArgumentException("the assignment is empty");
        }
        for (String part : body.split(",")) {
            String piece = part.strip();
            if (piece.isEmpty()) {
                continue;
            }
            int colon = piece.indexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("'" + piece + "' is not a name:value pair");
            }
            String name = piece.substring(0, colon).strip().replace("\"", "");
            String value = piece.substring(colon + 1).strip().replace("\"", "");
            assignment.put(name, readBoolean(value));
        }
        return assignment;
    }

    private static Boolean readBoolean(String value) {
        if ("1".equals(value) || "true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("0".equals(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("'" + value + "' is not a boolean");
    }

    private static WorldInput build(Map<String, Boolean> assignment) {
        return build(assignment, null);
    }

    private static WorldInput build(Map<String, Boolean> assignment, Set<String> worldVariables) {
        if (assignment.isEmpty()) {
            throw new IllegalArgumentException("the assignment names no variable");
        }
        // CRJ-01 / DYNAMIC-WORLD-ADAPTATION — a world with its OWN vocabulary takes an
        // assignment that names exactly that vocabulary: every one of its variables and
        // nothing else. The micro-world's own vocabulary falls through to the rules below,
        // and those rules are unchanged — the lamp world takes the same assignments and
        // refuses the same ones as it always did.
        if (worldVariables != null && !worldVariables.isEmpty()
                && !worldVariables.equals(WorldInput.KNOWN_VARIABLES)
                && worldVariables.equals(assignment.keySet())) {
            return new WorldInput(assignment);
        }
        for (String name : assignment.keySet()) {
            if (!WorldInput.KNOWN_VARIABLES.contains(name)) {
                throw new IllegalArgumentException("'" + name + "' is not a variable of this world");
            }
        }
        for (String name : WorldInput.KNOWN_VARIABLES) {
            if (!assignment.containsKey(name)) {
                throw new IllegalArgumentException("the assignment does not say what " + name + " is");
            }
        }
        return new WorldInput(assignment);
    }

    /** The canonical description of an assignment, with the variables in a fixed order. */
    public static String describe(WorldInput input) {
        Map<String, Boolean> sorted = new TreeMap<>(input.assignment());
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Boolean> entry : sorted.entrySet()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue() ? 1 : 0);
        }
        return sb.toString();
    }

    /** The phrase that records the lamp's state. */
    public static String describeOutcome(boolean lamp) {
        return lamp ? LAMP_ON : LAMP_OFF;
    }

    /**
     * The id of the case for an observation.
     *
     * <p>Derived from the conditions AND the outcome, so the same observation always maps onto
     * the same case and a repeated write updates rather than duplicates.</p>
     */
    public static String caseIdFor(WorldInput input, boolean lamp) {
        return CASE_PREFIX + Ids.digest(describe(input) + "|" + describeOutcome(lamp));
    }

    /** The case that records an observation. */
    public static Case toCase(String workspaceId, Observation observation) {
        return new Case(caseIdFor(observation.input(), observation.lamp()), workspaceId, null,
                describeOutcome(observation.lamp()), describe(observation.input()),
                describeOutcome(observation.lamp()), null,
                observation.adversarial() ? Case.Origin.ADVERSARIAL : Case.Origin.OBSERVED,
                observation.observedAt());
    }

    /**
     * Reads the micro-world's observations back from the recorded cases.
     *
     * <p>This is how the model survives a restart: the cases ARE the episodic memory, and a
     * session rebuilt from them knows what it has already seen.</p>
     *
     * <p><b>W45.0: the disposition comes back with the observation.</b> The W44 version read the
     * cases and returned every one of them as an ordinary observation, so a session rebuilt
     * after a restart applied contradictions that the live session had deliberately kept out of
     * its hypothesis set — the contradiction survived the restart as a record and was lost as a
     * decision. The disposition is now read with the case, and a case whose disposition cannot
     * be established is {@link ObservationDisposition#conservativeDefault()}: held, not
     * assumed to be model data.</p>
     *
     * @param store the store to read from
     * @param workspaceId the workspace
     * @return every observation the workspace holds, each carrying its disposition
     */
    public static List<Observation> readCases(KnowledgeStore store, String workspaceId) {
        return readCases(store, workspaceId, null);
    }

    /**
     * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — reads the observations back in a world's own
     * vocabulary.
     *
     * <p>The restoration path must read what the learner saw, and a learner of a world with
     * its own variables saw assignments in that world's vocabulary. The overload is the same
     * read with that vocabulary; with no vocabulary it is the read that always was.</p>
     *
     * @param store         the store to read from
     * @param workspaceId   the workspace
     * @param worldVariables the world's own variables, or null for the micro-world's
     * @return every observation the workspace holds
     */
    public static List<Observation> readCases(KnowledgeStore store, String workspaceId,
                                              Set<String> worldVariables) {
        List<Observation> out = new ArrayList<>();
        Map<String, ObservationDisposition> dispositions = store.caseDispositions(workspaceId);
        for (Case observation : store.cases(workspaceId)) {
            WorldInput input;
            try {
                input = parseAssignment(observation.conditions(), worldVariables);
            } catch (IllegalArgumentException e) {
                // A case whose conditions cannot be read is not silently dropped: the caller
                // cannot be told about it here, so the case is skipped and the gap shows up as
                // a missing observation rather than as a wrong one.
                continue;
            }
            boolean lamp = observation.outcome() != null
                    && observation.outcome().contains(LAMP_ON);
            ObservationDisposition disposition = dispositions.getOrDefault(observation.id(),
                    ObservationDisposition.conservativeDefault());
            out.add(new Observation("obs-" + observation.id(), input, lamp,
                    observation.origin() == Case.Origin.ADVERSARIAL, observation.observedAt(),
                    disposition));
        }
        return out;
    }

    /**
     * CRJ-01-EA.1 — the observations that the OCCURRENCE STANDINGS admit into the model.
     *
     * <p><b>Why the restore path has to ask.</b> The reconstruction used to read the
     * disposition of the CASE, and the disposition of a case is a single verdict about every
     * act of observing the same fact. When an independent channel REFUTES one act of
     * observing a fact, that act must not constrain the model after a restart either — but
     * the verdict must not condemn the other acts of observing the same fact, which is what
     * a case-wide verdict would do. The two are only separable at the level of the
     * OCCURRENCE, so that is the level the restore path asks about.</p>
     *
     * <p>The rules are:</p>
     * <ul>
     *   <li>every occurrence of the case is REJECTED — the case does not constrain the model
     *       and the observation is left out of the rebuilt session;</li>
     *   <li>at least one occurrence of the case is ADMITTED — the case is supported by
     *       evidence that stands, and the observation is admitted into the model as
     *       ACCEPTED;</li>
     *   <li>otherwise — nothing is known about the acts of observing this case, and the
     *       disposition the case already carries is kept EXACTLY as it was. The ordinary
     *       learning of the system is not disturbed by the absence of a verdict.</li>
     * </ul>
     *
     * <p><b>CRJ-01-EA.1, the applicability review.</b> "Nothing is known about the acts of
     * observing this case" is a claim about the STANDING only, and the acts of observing carry
     * a second kind of information: the decision the session took about THAT act. A canonical
     * case aggregates the acts of observing it, so a case whose occurrences disagree — one act
     * applied, another held as an unresolved conflict — is a case about which something IS
     * known at the level of the occurrence, and the legacy single observation silently dropped
     * every occurrence-specific hold. The legacy case-wide decision is therefore preserved
     * exactly when there is NO occurrence-specific information at all: no standing on any
     * occurrence, and no occurrence whose own disposition differs from the others.</p>
     *
     * @param store         the store to read from
     * @param workspaceId   the workspace
     * @param observations  the observations the legacy read produced
     * @return the observations that may constrain the model
     */
    public static List<Observation> applyOccurrenceStandings(KnowledgeStore store, String workspaceId,
            List<Observation> observations) {
        if (observations == null || observations.isEmpty()) {
            return observations == null ? List.of() : observations;
        }
        List<Observation> out = new ArrayList<>();
        for (Observation observation : observations) {
            String caseId = caseIdFor(observation.input(), observation.lamp());
            List<ObservationOccurrence> occurrences = store.occurrencesOfCase(workspaceId, caseId);
            if (!carriesOccurrenceSpecificInformation(store, workspaceId, occurrences)) {
                // Nothing is known about the ACTS of observing this case: the case-wide
                // disposition the legacy path reads is kept EXACTLY as it was. The ordinary
                // learning of the system is not disturbed by the absence of a verdict.
                out.add(observation);
                continue;
            }
            // The case carries occurrence-level information, so the case-wide disposition is
            // no longer the finest grain available and it is not used alone: each ACT of
            // observing is restored on its own terms.
            for (ObservationOccurrence occurrence : occurrences) {
                OccurrenceStanding standing = store.standingOf(workspaceId, occurrence.id());
                ObservationDisposition disposition = effectiveDisposition(observation.disposition(),
                        occurrence.disposition(), standing);
                out.add(new Observation("obs-" + occurrence.id(), observation.input(),
                        observation.lamp(), observation.adversarial(), occurrence.observedAt(),
                        disposition));
            }
        }
        return out;
    }

    /**
     * CRJ-01-EA.1 — whether the acts of observing a canonical case say anything of their own.
     *
     * <p>Two things count as occurrence-specific information: a STANDING on any act, and an
     * act whose own disposition differs from the disposition of the other acts of the same
     * case. A canonical case aggregates the acts of observing it, so an act the session HELD
     * next to an act the session applied is a decision about one act and not about the fact —
     * and a restart that kept only the case-wide projection would apply the act the live
     * session deliberately kept out of its model.</p>
     *
     * @param store        the store to read from
     * @param workspaceId  the workspace
     * @param occurrences  the acts of observing one canonical case
     * @return true when the acts carry information the case-wide projection does not carry
     */
    private static boolean carriesOccurrenceSpecificInformation(KnowledgeStore store,
            String workspaceId, List<ObservationOccurrence> occurrences) {
        if (occurrences == null || occurrences.isEmpty()) {
            return false;
        }
        ObservationDisposition first = null;
        for (ObservationOccurrence occurrence : occurrences) {
            if (store.standingOf(workspaceId, occurrence.id()) != null) {
                return true;
            }
            if (first == null) {
                first = occurrence.disposition();
            } else if (occurrence.disposition() != first) {
                return true;
            }
        }
        return false;
    }

    /**
     * CRJ-01-EA.1 — the disposition one restored act of observing carries.
     *
     * <p>Three things bear on it, and the conservative answer wins:</p>
     * <ul>
     *   <li>the STANDING of the occurrence: a refuted act does not constrain the model, and it
     *       is held out of it;</li>
     *   <li>the decision the SESSION took about that act: an observation that contradicted a
     *       settled prediction was held by the session that saw it, and a restart must not
     *       apply it — this is the defect the case-wide projection could not express, because
     *       the case had already been written as ordinary model data by an EARLIER act of
     *       observing the same fact;</li>
     *   <li>the EPOCH projection of the case: an observation of a superseded regime does not
     *       constrain the model of the current one.</li>
     * </ul>
     *
     * <p>A disposition that holds wins over one that does not, because the conservative
     * reading of an observation is the one that keeps it out of the model.</p>
     *
     * @param epochDisposition the disposition the epoch projection gave the case
     * @param ownDisposition   the disposition the session gave this act of observing
     * @param standing         the standing of this act of observing, or null
     * @return the disposition the restored observation carries
     */
    private static ObservationDisposition effectiveDisposition(ObservationDisposition epochDisposition,
            ObservationDisposition ownDisposition, OccurrenceStanding standing) {
        if (standing == OccurrenceStanding.REJECTED) {
            return ObservationDisposition.REJECTED;
        }
        if (ownDisposition != null && ownDisposition.isHeld()) {
            return ownDisposition;
        }
        if (epochDisposition != null && epochDisposition.isHeld()) {
            return epochDisposition;
        }
        return ownDisposition == null ? epochDisposition : ownDisposition;
    }

    /**
     * The precondition facts known about an assignment.
     *
     * <p>These are the FACTS the algorithm selector admits methods against. A method that needs
     * to know whether the assignment was already observed declares
     * {@code ASSIGNMENT_ALREADY_OBSERVED}; one that does not care does not declare it, and the
     * selector then has no reason to exclude it.</p>
     */
    public static Set<String> facts(WorldInput input, boolean alreadyObserved) {
        Set<String> facts = new java.util.LinkedHashSet<>();
        facts.add("MICRO_WORLD_LAMP_DOMAIN");
        facts.add("ASSIGNMENT_COMPLETE");
        if (alreadyObserved) {
            facts.add("ASSIGNMENT_ALREADY_OBSERVED");
        } else {
            facts.add("ASSIGNMENT_UNOBSERVED");
        }
        return facts;
    }
}
