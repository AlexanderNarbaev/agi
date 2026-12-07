package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION: the PRIOR FAMILY the served
 * model starts from, declared by the server and preserved in the durable record.
 *
 * <h2>Why a prior is declared and then recovered</h2>
 *
 * <p>A model has to start somewhere: a restriction is a prior, and a prior has to be nameable. The
 * served cycle may not take a prior from a caller — a request that could name the family the model
 * starts from could name the answer — so the family is read from the JVM's own configuration, the
 * same trust model as {@link HypothesisFormationEnablement}, and written into the durable record
 * the first time it is used. From then on the durable declaration is the prior: a cold start
 * rebuilds the SAME family from the record, and a server-side declaration that disagrees with the
 * durable one is refused.</p>
 *
 * <p>The identifiers are read as what they are — a prefix and one truth bit per canonical key of
 * the declared grammar — so the family is rebuilt from the record and the grammar alone, with no
 * fixture, no candidate list and no truth table handed in.</p>
 *
 * <p>It adds no probe authority, no witness authority and no route: it reads configuration, writes
 * one ledger row through the existing single writer, and reads it back.</p>
 */
public final class HypothesisFormationServedPrior {

    /** The ledger kind of the durable prior declaration. */
    public static final String KIND = "HYPOTHESIS_SERVED_PRIOR";

    /** The system property that declares the prior family to this process. */
    public static final String PROPERTY = "matrix.hypothesisFormation.research.prior";

    /** The environment variable that declares the prior family to this process. */
    public static final String ENVIRONMENT = "MATRIX_HYPOTHESIS_FORMATION_RESEARCH_PRIOR";

    /** No prior is declared to this process and none exists in the record. */
    public static final String CODE_ABSENT = "PRIOR_NOT_DECLARED";

    /** A durable prior exists and no server-side declaration disagrees with it. */
    public static final String CODE_RECOVERED = "PRIOR_RECOVERED";

    /** The durable prior cannot be read back, or cannot be rebuilt under the declared grammar. */
    public static final String CODE_DEFECTIVE = "PRIOR_DURABLE_STATE_DEFECTIVE";

    /** The server-side declaration and the durable declaration are different priors. */
    public static final String CODE_MISMATCHED = "PRIOR_DECLARATION_MISMATCHED";

    private HypothesisFormationServedPrior() {
    }

    /**
     * The outcome of reading the prior this process may use.
     *
     * @param present      whether a prior is available
     * @param code         the machine-readable outcome
     * @param reason       the words that say what happened
     * @param familyId     the identity of the family
     * @param familyVersion the version of the family
     * @param candidateIds the identifiers of the family's members, in declaration order
     * @param space        the family rebuilt from the identifiers, or null
     * @param row          the durable row the prior was read from, or null
     */
    public record Reading(boolean present, String code, String reason, String familyId,
                          String familyVersion, List<String> candidateIds, HypothesisSpace space,
                          WorldAdaptationEvent row) {

        public Reading {
            candidateIds = candidateIds == null ? List.of() : List.copyOf(candidateIds);
        }
    }

    /**
     * The prior this process declares for itself, as a raw payload, or null.
     *
     * @return the declared payload, or null
     */
    public static String serverDeclared() {
        String value = System.getProperty(PROPERTY);
        if (value == null || value.isBlank()) {
            value = System.getenv(ENVIRONMENT);
        }
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * The durable definition of a prior, as a ledger payload.
     *
     * @param familyId      the identity of the family
     * @param familyVersion the version of the family
     * @param candidateIds  the identifiers of the family's members
     * @return the payload
     */
    public static String payload(String familyId, String familyVersion, List<String> candidateIds) {
        return "family=" + familyId + ";version=" + familyVersion
                + ";candidates=" + String.join("|", candidateIds);
    }

    /**
     * Reads a prior from a declaration payload, WITHOUT rebuilding it.
     *
     * @param payload the payload
     * @return the fields, or null when the payload is unreadable
     */
    public static Reading parse(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (String part : payload.split(";")) {
            int equals = part.indexOf('=');
            if (equals <= 0) {
                return null;
            }
            String name = part.substring(0, equals).trim();
            if (fields.containsKey(name)) {
                return null;
            }
            fields.put(name, part.substring(equals + 1).trim());
        }
        if (fields.size() != 3 || !fields.containsKey("family") || !fields.containsKey("version")
                || !fields.containsKey("candidates")) {
            return null;
        }
        if (fields.get("family").isBlank() || fields.get("version").isBlank()) {
            return null;
        }
        List<String> ids = new ArrayList<>();
        for (String id : fields.get("candidates").split("\\|")) {
            String trimmed = id.trim();
            if (trimmed.isEmpty() || ids.contains(trimmed)) {
                return null;
            }
            ids.add(trimmed);
        }
        if (ids.isEmpty()) {
            return null;
        }
        return new Reading(true, CODE_RECOVERED, "the prior " + payload + " was read",
                fields.get("family"), fields.get("version"), ids, null, null);
    }

    /** Every durable prior row of a model, in ledger order. */
    public static List<WorldAdaptationEvent> durableRows(CognitiveStore store, String workspaceId,
                                                         String modelId) {
        List<WorldAdaptationEvent> out = new ArrayList<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (KIND.equals(event.kind())) {
                out.add(event);
            }
        }
        return out;
    }

    /**
     * The prior this process may use: the durable declaration, checked against the server-side
     * one when this process declares one, and rebuilt under the declared grammar.
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param grammar     the grammar whose canonical keys the identifiers' bits denote
     * @return the reading; a refusal names what the record does not support
     */
    public static Reading recover(CognitiveStore store, String workspaceId, String modelId,
                                  DeclaredGrammar grammar) {
        List<WorldAdaptationEvent> rows = durableRows(store, workspaceId, modelId);
        WorldAdaptationEvent row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
        String declared = serverDeclared();
        for (int index = 1; index < rows.size(); index++) {
            String earlier = rows.get(index - 1).state();
            String later = rows.get(index).state();
            if (earlier == null || !earlier.equals(later)) {
                return new Reading(false, CODE_DEFECTIVE, "the model " + modelId + " carries "
                        + rows.size() + " durable prior declarations and "
                        + rows.get(index - 1).id() + " and " + rows.get(index).id()
                        + " are not the same prior", "", "", List.of(), null, null);
            }
        }
        if (row == null) {
            if (declared == null) {
                return new Reading(false, CODE_ABSENT, "no prior is declared to this process and "
                        + "no durable prior exists for the model " + modelId, "", "", List.of(),
                        null, null);
            }
            return new Reading(false, CODE_ABSENT, "this process declares a prior but no durable "
                    + "prior exists for the model " + modelId + "; the first use writes it", "",
                    "", List.of(), null, null);
        }
        Reading parsed = parse(row.state());
        if (parsed == null) {
            return new Reading(false, CODE_DEFECTIVE, "the durable prior " + row.id()
                    + " cannot be read back ('" + row.state() + "'); a prior that cannot be "
                    + "recovered is not a prior", "", "", List.of(), null, row);
        }
        Reading server = declared == null ? null : parse(declared);
        if (declared != null && server == null) {
            return new Reading(false, CODE_ABSENT, "the prior declared to this process ('"
                    + declared + "') cannot be read back; no prior is available", "", "", List.of(),
                    null, row);
        }
        if (server != null && (!server.familyId().equals(parsed.familyId())
                || !server.familyVersion().equals(parsed.familyVersion())
                || !server.candidateIds().equals(parsed.candidateIds()))) {
            return new Reading(false, CODE_MISMATCHED, "this process declares " + declared
                    + " while the durable prior " + row.id() + " is " + row.state()
                    + "; the prior of the model may not change under a record that was made under "
                    + "another one", "", "", List.of(), null, row);
        }
        List<RuleHypothesis> candidates = new ArrayList<>();
        for (String id : parsed.candidateIds()) {
            try {
                candidates.add(candidateFromId(grammar, id));
            } catch (IllegalArgumentException e) {
                return new Reading(false, CODE_DEFECTIVE, "the durable prior " + row.id()
                        + " names the candidate " + id + ", which does not denote a rule of the "
                        + "declared grammar (" + e.getMessage() + ")", "", "", List.of(), null, row);
            }
        }
        HypothesisSpace space = new HypothesisSpace(grammar.variables(), candidates);
        return new Reading(true, CODE_RECOVERED, "the prior " + row.state()
                + " was recovered from the durable declaration " + row.id(), parsed.familyId(),
                parsed.familyVersion(), parsed.candidateIds(), space, row);
    }

    /**
     * Writes the durable declaration of this process's prior, unless one already exists.
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param grammar     the declared grammar
     * @param episodeId   the episode the declaration belongs to
     * @param now         the instant, supplied by the caller; no clock is read here
     * @return the reading of the prior this process may use
     */
    public static Reading declare(CognitiveStore store, String workspaceId, String modelId,
                                  DeclaredGrammar grammar, String episodeId, String now) {
        HypothesisFormationEnablement.require("the durable declaration of the served hypothesis-"
                + "formation prior");
        Reading existing = recover(store, workspaceId, modelId, grammar);
        if (existing.present() || CODE_DEFECTIVE.equals(existing.code())
                || CODE_MISMATCHED.equals(existing.code())) {
            // A defective or disagreeing record is never repaired by writing over it.
            return existing;
        }
        Reading parsed = parse(serverDeclared());
        if (parsed == null) {
            return new Reading(false, CODE_ABSENT, "no readable prior is declared to this process; "
                    + "set -D" + PROPERTY + " or the environment variable " + ENVIRONMENT
                    + " to family=<id>;version=<v>;candidates=<id>|<id>", "", "", List.of(), null,
                    null);
        }
        // The declaration is refused BEFORE anything is written when the identifiers do not
        // denote rules of the declared grammar: a prior that cannot be rebuilt is not a prior.
        for (String id : parsed.candidateIds()) {
            try {
                candidateFromId(grammar, id);
            } catch (IllegalArgumentException e) {
                return new Reading(false, CODE_DEFECTIVE, "the declared prior names the candidate "
                        + id + ", which does not denote a rule of the declared grammar ("
                        + e.getMessage() + "); nothing was written", "", "", List.of(), null, null);
            }
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        String environmentId = active == null ? "" : active.environmentId();
        String epoch = active == null ? "" : active.epoch();
        String version = active == null ? "" : active.version();
        String state = payload(parsed.familyId(), parsed.familyVersion(), parsed.candidateIds());
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + modelId + "-hfsp-" + episodeId, workspaceId, modelId,
                store.nextSequence(ActiveDiscovery.SEQUENCE), environmentId, epoch, "", "", "",
                KIND, "", "", "", "", "", version, state,
                "this process declares the prior family of the served model: " + state
                        + "; it is the family every later version is built from and it is "
                        + "recovered from this row on a cold start",
                "the declaration is server-side configuration, not a request",
                "the declared domain of the model " + modelId, now);
        store.recordWorldAdaptationEvent(event);
        return recover(store, workspaceId, modelId, grammar);
    }

    /**
     * The rule an identifier denotes: a prefix and one truth bit per canonical key of the grammar.
     *
     * <p>The prefix is NOT required to be the grammar's own candidate prefix: a prior family's
     * members are named by whoever declared the family, and the identifier's BITS are what denote
     * the rule. An identifier whose bit count is not the number of canonical keys, or that carries
     * a character other than 0 or 1, denotes nothing and is refused.</p>
     *
     * @param grammar the declared grammar
     * @param id      the identifier
     * @return the rule the identifier denotes
     */
    public static RuleHypothesis candidateFromId(DeclaredGrammar grammar, String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a prior identifier must not be blank");
        }
        List<String> keys = grammar.canonicalKeys();
        String bits = id;
        int prefixEnd = id.length() - keys.size();
        if (prefixEnd < 1) {
            throw new IllegalArgumentException("the identifier " + id + " is shorter than the "
                    + keys.size() + " canonical keys of the declared grammar");
        }
        bits = id.substring(prefixEnd);
        Map<String, Boolean> table = new LinkedHashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            char bit = bits.charAt(index);
            if (bit != '0' && bit != '1') {
                throw new IllegalArgumentException("the identifier " + id + " carries '" + bit
                        + "' where a truth bit belongs");
            }
            table.put(keys.get(index), bit == '1');
        }
        return new RuleHypothesis(id, grammar.outcomeVariable()
                + " is true at the assignments " + bits + " of the declared domain", table, 0, 0);
    }
}
