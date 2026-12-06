package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION: the grammar the application
 * declares for itself, and the durable record that preserves its exact definition and scope.
 *
 * <h2>Why the grammar is declared by the server and recovered from the record</h2>
 *
 * <p>The bounded construction needs to know HOW a rule may be built — the variables, the outcome,
 * the bounds and the identifier prefix. That is not an answer and not a family, but it is still a
 * definition of the search, so it may not be chosen by a caller of the served route: a grammar a
 * request could select would be an externally selectable trust authority. It is therefore read from
 * the JVM's own configuration — the same trust model as {@link HypothesisFormationEnablement} — and
 * it is written into the durable record the first time it is used.</p>
 *
 * <p>From then on the DURABLE declaration is the definition. A later process recovers the grammar
 * from the record, so a cold start reconstructs the same search space; and a server-side
 * declaration that disagrees with the durable one is REFUSED rather than silently replacing it,
 * because a search that quietly changed its bounds would make every earlier number incomparable.</p>
 *
 * <p>It adds no witness authority, no probe authority and no route: it reads configuration, writes
 * one ledger row through the existing single writer, and reads it back.</p>
 */
public final class HypothesisFormationGrammarDeclaration {

    /** The ledger kind of the durable grammar declaration. */
    public static final String KIND = "HYPOTHESIS_GRAMMAR_DECLARATION";

    /** The system property that declares the grammar to this process. */
    public static final String PROPERTY = "matrix.hypothesisFormation.research.grammar";

    /** The environment variable that declares the grammar to this process. */
    public static final String ENVIRONMENT = "MATRIX_HYPOTHESIS_FORMATION_RESEARCH_GRAMMAR";

    /** No grammar is declared to this process. */
    public static final String CODE_ABSENT = "GRAMMAR_NOT_DECLARED";

    /** A durable declaration exists and no server-side declaration disagrees with it. */
    public static final String CODE_RECOVERED = "GRAMMAR_RECOVERED";

    /** The durable declaration cannot be read back. */
    public static final String CODE_DEFECTIVE = "GRAMMAR_DURABLE_STATE_DEFECTIVE";

    /** The server-side declaration and the durable declaration are different definitions. */
    public static final String CODE_MISMATCHED = "GRAMMAR_DECLARATION_MISMATCHED";

    private HypothesisFormationGrammarDeclaration() {
    }

    /**
     * The outcome of reading the grammar this process may use.
     *
     * @param present whether a grammar is available
     * @param code    the machine-readable outcome
     * @param reason  the words that say what happened
     * @param grammar the grammar, or null
     */
    public record Reading(boolean present, String code, String reason, DeclaredGrammar grammar) {
    }

    /**
     * The grammar this process declares for itself, or null when it declares none.
     *
     * <p>The value is read from the system property or the environment variable and from nothing
     * else: no request, header, stored flag or per-workspace setting can select it.</p>
     *
     * @return the declared grammar, or null
     */
    public static DeclaredGrammar serverDeclared() {
        String value = System.getProperty(PROPERTY);
        if (value == null || value.isBlank()) {
            value = System.getenv(ENVIRONMENT);
        }
        if (value == null || value.isBlank()) {
            return null;
        }
        return parse(value.trim());
    }

    /**
     * The durable definition of a grammar, as a ledger payload.
     *
     * @param grammar the grammar
     * @return the payload
     */
    public static String payload(DeclaredGrammar grammar) {
        return "variables=" + String.join(",", grammar.variables())
                + ";outcome=" + grammar.outcomeVariable()
                + ";maxTerms=" + grammar.maxTerms()
                + ";maxLiterals=" + grammar.maxLiterals()
                + ";prefix=" + grammar.idPrefix();
    }

    /**
     * Reads a grammar from a declaration payload.
     *
     * @param payload the payload
     * @return the grammar, or null when the payload is unreadable
     */
    public static DeclaredGrammar parse(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (String part : payload.split(";")) {
            int equals = part.indexOf('=');
            if (equals <= 0) {
                return null;
            }
            fields.put(part.substring(0, equals).trim(), part.substring(equals + 1).trim());
        }
        for (String required : List.of("variables", "outcome", "maxTerms", "maxLiterals",
                "prefix")) {
            if (!fields.containsKey(required) || fields.get(required).isBlank()) {
                return null;
            }
        }
        List<String> variables = new ArrayList<>();
        for (String name : fields.get("variables").split(",")) {
            if (name.isBlank()) {
                return null;
            }
            variables.add(name.trim());
        }
        try {
            return new DeclaredGrammar(variables, fields.get("outcome"),
                    Integer.parseInt(fields.get("maxTerms")),
                    Integer.parseInt(fields.get("maxLiterals")), fields.get("prefix"));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Writes the durable declaration of this process's grammar, unless one already exists.
     *
     * <p>An existing declaration is never rewritten: the durable definition is the record every
     * earlier construction was made under. A process that declares nothing gets the ABSENT reading
     * and writes nothing — the declaration is a configuration fact, not a requirement.</p>
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param episodeId   the episode the declaration belongs to
     * @param now         the instant, supplied by the caller; no clock is read here
     * @return the reading of the grammar this process may use
     */
    public static Reading declare(CognitiveStore store, String workspaceId, String modelId,
                                  String episodeId, String now) {
        HypothesisFormationEnablement.require("the durable declaration of the hypothesis-formation "
                + "grammar");
        Reading existing = recover(store, workspaceId, modelId);
        if (existing.present() || existing.code().equals(CODE_DEFECTIVE)
                || existing.code().equals(CODE_MISMATCHED)) {
            return existing;
        }
        DeclaredGrammar grammar = serverDeclared();
        if (grammar == null) {
            return new Reading(false, CODE_ABSENT, "no readable grammar is declared to this "
                    + "process; set -D" + PROPERTY + " or the environment variable " + ENVIRONMENT
                    + " to variables=<a,b>;outcome=<o>;maxTerms=<n>;maxLiterals=<n>;prefix=<p>",
                    null);
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + modelId + "-hfg-" + episodeId, workspaceId, modelId,
                store.nextSequence(ActiveDiscovery.SEQUENCE),
                active == null ? "" : active.environmentId(), active == null ? "" : active.epoch(),
                "", "", "", KIND, "", "", "", "", "", active == null ? "" : active.version(),
                payload(grammar),
                "this process declares the grammar of the bounded construction: " + payload(grammar)
                        + "; it is the definition every later construction is made under and it is "
                        + "recovered from this row on a cold start",
                "the declaration is server-side configuration, not a request",
                "the declared domain of the model " + modelId, now);
        store.recordWorldAdaptationEvent(event);
        return recover(store, workspaceId, modelId);
    }

    /**
     * The durable grammar declaration of a model, or null.
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @return the durable row, or null
     */
    public static WorldAdaptationEvent durable(CognitiveStore store, String workspaceId,
                                               String modelId) {
        WorldAdaptationEvent last = null;
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (KIND.equals(event.kind())) {
                last = event;
            }
        }
        return last;
    }

    /**
     * Every durable grammar declaration of a model, in ledger order.
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @return the durable rows; empty when none exists
     */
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
     * The grammar this process may use: the durable declaration, checked against the server-side
     * one when this process declares one.
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @return the reading; a refusal names what the record does not support
     */
    public static Reading recover(CognitiveStore store, String workspaceId, String modelId) {
        List<WorldAdaptationEvent> rows = durableRows(store, workspaceId, modelId);
        WorldAdaptationEvent row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
        DeclaredGrammar declared = serverDeclared();
        // Two durable declarations that are not the SAME definition mean the record no longer
        // says what the search was: a reader cannot tell which one the earlier numbers were made
        // under, so the record is defective and the cycle refuses rather than picking one.
        for (int index = 1; index < rows.size(); index++) {
            String earlier = rows.get(index - 1).state();
            String later = rows.get(index).state();
            if (earlier == null || !earlier.equals(later)) {
                return new Reading(false, CODE_DEFECTIVE, "the model " + modelId + " carries "
                        + rows.size() + " durable grammar declarations and the definitions "
                        + rows.get(index - 1).id() + " and " + rows.get(index).id()
                        + " are not the same; a definition that changed in the record is not a "
                        + "definition", null);
            }
        }
        if (row == null) {
            if (declared == null) {
                return new Reading(false, CODE_ABSENT, "no grammar is declared to this process and "
                        + "no durable declaration exists for the model " + modelId, null);
            }
            return new Reading(false, CODE_ABSENT, "this process declares a grammar but no durable "
                    + "declaration exists for the model " + modelId + "; the first use writes it",
                    null);
        }
        DeclaredGrammar durableGrammar = parse(row.state());
        if (durableGrammar == null) {
            return new Reading(false, CODE_DEFECTIVE, "the durable grammar declaration " + row.id()
                    + " cannot be read back ('" + row.state() + "'); a definition that cannot be "
                    + "recovered is not a definition", null);
        }
        if (declared != null && !payload(declared).equals(payload(durableGrammar))) {
            return new Reading(false, CODE_MISMATCHED, "this process declares "
                    + payload(declared) + " while the durable declaration " + row.id() + " is "
                    + payload(durableGrammar) + "; the definition of the search may not change "
                    + "under a record that was made under another one", null);
        }
        return new Reading(true, CODE_RECOVERED, "the grammar " + payload(durableGrammar)
                + " was recovered from the durable declaration " + row.id(), durableGrammar);
    }
}
