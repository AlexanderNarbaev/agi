package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION: the SCOPE of the served cycle,
 * declared by the server and preserved in the durable record.
 *
 * <h2>Why the scope is declared and then recovered</h2>
 *
 * <p>The bounded cycle needs three things that are neither answers nor candidates and yet define
 * what the experiment IS: the assignments held back for the separate validation partition, the
 * assignments that may never be probed, and the probe budget the promotion's coverage rule is
 * measured against. A caller of the served route may not choose any of them — a request that could
 * name the validation partition could name the answers it is about to be scored on — so they are
 * read from the JVM's own configuration, the same trust model as
 * {@link HypothesisFormationEnablement}, and written into the durable record the first time they
 * are used.</p>
 *
 * <p>From then on the DURABLE declaration is the scope. A cold start recovers it, so the exact
 * definition and the exact scope survive a restart; and a server-side declaration that disagrees
 * with the durable one is REFUSED rather than silently replacing it, because a cycle that quietly
 * changed its partition would make every earlier number incomparable.</p>
 *
 * <p>The HOLD itself is written through the existing {@link HypothesisValidationScope} mechanic, so
 * the acquisition's scope is narrowed by exactly the mechanism that already exists and is released
 * by exactly the commitment that already releases it. This class adds no probe authority, no
 * witness authority and no route.</p>
 */
public final class HypothesisFormationServedScope {

    /** The ledger kind of the durable served scope. */
    public static final String KIND = "HYPOTHESIS_SERVED_SCOPE";

    /** The system property that declares the scope to this process. */
    public static final String PROPERTY = "matrix.hypothesisFormation.research.scope";

    /** The environment variable that declares the scope to this process. */
    public static final String ENVIRONMENT = "MATRIX_HYPOTHESIS_FORMATION_RESEARCH_SCOPE";

    /** No scope is declared to this process and none exists in the record. */
    public static final String CODE_ABSENT = "SCOPE_NOT_DECLARED";

    /** A durable scope exists and no server-side declaration disagrees with it. */
    public static final String CODE_RECOVERED = "SCOPE_RECOVERED";

    /** The durable scope cannot be read back. */
    public static final String CODE_DEFECTIVE = "SCOPE_DURABLE_STATE_DEFECTIVE";

    /** The server-side declaration and the durable declaration are different scopes. */
    public static final String CODE_MISMATCHED = "SCOPE_DECLARATION_MISMATCHED";

    private HypothesisFormationServedScope() {
    }

    /**
     * The outcome of reading the scope this process may use.
     *
     * @param present     whether a scope is available
     * @param code        the machine-readable outcome
     * @param reason      the words that say what happened
     * @param held        the assignments held back for separate validation, in declaration order
     * @param reserved    the assignments that may never be probed
     * @param probeBudget the authorised probe budget of the cycle
     * @param row         the durable row the scope was read from, or null
     */
    public record Reading(boolean present, String code, String reason, List<String> held,
                          Set<String> reserved, int probeBudget, WorldAdaptationEvent row) {

        public Reading {
            held = held == null ? List.of() : List.copyOf(held);
            reserved = reserved == null ? Set.of() : Set.copyOf(reserved);
        }
    }

    /**
     * The scope this process declares for itself, as a raw payload, or null.
     *
     * <p>The value is read from the system property or the environment variable and from nothing
     * else: no request, header, stored flag or per-workspace setting can select it.</p>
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
     * The durable definition of a scope, as a ledger payload.
     *
     * @param held        the held validation assignments
     * @param reserved    the reserved assignments
     * @param probeBudget the authorised probe budget
     * @return the payload
     */
    public static String payload(List<String> held, Set<String> reserved, int probeBudget) {
        // The reserved assignments are written in a CANONICAL order, so the payload of a scope is
        // a function of the scope and not of the iteration order of the set that carried it.
        List<String> ordered = new ArrayList<>(reserved);
        java.util.Collections.sort(ordered);
        return "held=" + String.join("|", held)
                + ";reserved=" + String.join("|", ordered)
                + ";budget=" + probeBudget;
    }

    /**
     * Reads a scope from a declaration payload.
     *
     * @param payload the payload
     * @return the scope, or null when the payload is unreadable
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
        if (fields.size() != 3 || !fields.containsKey("held") || !fields.containsKey("reserved")
                || !fields.containsKey("budget")) {
            return null;
        }
        List<String> held = split(fields.get("held"));
        Set<String> reserved = new LinkedHashSet<>(split(fields.get("reserved")));
        if (held.isEmpty()) {
            return null;
        }
        int budget;
        try {
            budget = Integer.parseInt(fields.get("budget"));
        } catch (NumberFormatException e) {
            return null;
        }
        if (budget < 1) {
            return null;
        }
        for (String key : held) {
            if (reserved.contains(key)) {
                return null;
            }
        }
        return new Reading(true, CODE_RECOVERED, "the scope " + payload + " was read", held,
                reserved, budget, null);
    }

    /** Every durable served-scope row of a model, in ledger order. */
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
     * The scope this process may use: the durable declaration, checked against the server-side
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
        String declared = serverDeclared();
        for (int index = 1; index < rows.size(); index++) {
            String earlier = rows.get(index - 1).state();
            String later = rows.get(index).state();
            if (earlier == null || !earlier.equals(later)) {
                return new Reading(false, CODE_DEFECTIVE, "the model " + modelId + " carries "
                        + rows.size() + " durable served-scope declarations and "
                        + rows.get(index - 1).id() + " and " + rows.get(index).id()
                        + " are not the same scope", List.of(), Set.of(), 0, null);
            }
        }
        if (row == null) {
            if (declared == null) {
                return new Reading(false, CODE_ABSENT, "no scope is declared to this process and "
                        + "no durable served scope exists for the model " + modelId, List.of(),
                        Set.of(), 0, null);
            }
            return new Reading(false, CODE_ABSENT, "this process declares a scope but no durable "
                    + "served scope exists for the model " + modelId + "; the first use writes it",
                    List.of(), Set.of(), 0, null);
        }
        Reading durable = parse(row.state());
        if (durable == null) {
            return new Reading(false, CODE_DEFECTIVE, "the durable served scope " + row.id()
                    + " cannot be read back ('" + row.state() + "'); a scope that cannot be "
                    + "recovered is not a scope", List.of(), Set.of(), 0, row);
        }
        // The server-side declaration is compared CANONICALLY: what matters is the scope it
        // denotes, not the order in which the process happened to write the reserved keys.
        Reading server = declared == null ? null : parse(declared);
        if (declared != null && server == null) {
            return new Reading(false, CODE_ABSENT, "the scope declared to this process ('"
                    + declared + "') cannot be read back; no scope is available", List.of(),
                    Set.of(), 0, row);
        }
        if (server != null && !payload(server.held(), server.reserved(), server.probeBudget())
                .equals(payload(durable.held(), durable.reserved(), durable.probeBudget()))) {
            return new Reading(false, CODE_MISMATCHED, "this process declares " + declared
                    + " while the durable served scope " + row.id() + " is " + row.state()
                    + "; the partition of the experiment may not change under a record that was "
                    + "made under another one", List.of(), Set.of(), 0, row);
        }
        return new Reading(true, CODE_RECOVERED, "the scope " + row.state()
                + " was recovered from the durable declaration " + row.id(), durable.held(),
                durable.reserved(), durable.probeBudget(), row);
    }

    /**
     * Writes the durable declaration of this process's scope, unless one already exists.
     *
     * <p>The hold itself is declared through {@link HypothesisValidationScope#declare}, so the
     * acquisition's scope is narrowed by the existing mechanism and released by the existing
     * commitment. An existing durable served scope is never rewritten.</p>
     *
     * @param store       the durable cognitive store
     * @param workspaceId the workspace
     * @param modelId     the model
     * @param episodeId   the episode the declaration belongs to
     * @param now         the instant, supplied by the caller; no clock is read here
     * @return the reading of the scope this process may use
     */
    public static Reading declare(CognitiveStore store, String workspaceId, String modelId,
                                  String episodeId, String now) {
        HypothesisFormationEnablement.require("the durable declaration of the served hypothesis-"
                + "formation scope");
        Reading existing = recover(store, workspaceId, modelId);
        if (existing.present() || CODE_DEFECTIVE.equals(existing.code())
                || CODE_MISMATCHED.equals(existing.code())) {
            // A defective or disagreeing record is never repaired by writing over it.
            return existing;
        }
        String declared = serverDeclared();
        Reading parsed = parse(declared);
        if (parsed == null) {
            return new Reading(false, CODE_ABSENT, "no readable scope is declared to this process; "
                    + "set -D" + PROPERTY + " or the environment variable " + ENVIRONMENT
                    + " to held=<k>|<k>;reserved=<k>|<k>;budget=<n>", List.of(), Set.of(), 0, null);
        }
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        String environmentId = active == null ? "" : active.environmentId();
        String epoch = active == null ? "" : active.epoch();
        String version = active == null ? "" : active.version();
        String state = payload(parsed.held(), parsed.reserved(), parsed.probeBudget());
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + modelId + "-hfss-" + episodeId, workspaceId, modelId,
                store.nextSequence(ActiveDiscovery.SEQUENCE), environmentId, epoch, "", "", "",
                KIND, "", "", "", "", "", version, state,
                "this process declares the scope of the served bounded cycle: " + state
                        + "; it is the partition every later cycle is made under and it is "
                        + "recovered from this row on a cold start",
                "the declaration is server-side configuration, not a request",
                "the declared domain of the model " + modelId, now);
        store.recordWorldAdaptationEvent(event);
        // The HOLD is the existing mechanism's own row; the served scope only records what the
        // partition IS, and the hold is what keeps the acquisition out of it.
        boolean holdDeclared = false;
        for (WorldAdaptationEvent candidate : store.worldAdaptationEvents(workspaceId, modelId)) {
            if (HypothesisValidationScope.KIND.equals(candidate.kind())) {
                holdDeclared = true;
            }
        }
        if (!holdDeclared) {
            HypothesisValidationScope.declare(store, workspaceId, modelId, parsed.held(), episodeId,
                    now);
        }
        return new Reading(true, CODE_RECOVERED, "the scope " + state
                + " was written as the durable declaration " + event.id(), parsed.held(),
                parsed.reserved(), parsed.probeBudget(), event);
    }

    private static List<String> split(String value) {
        List<String> out = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return out;
        }
        for (String key : value.split("\\|")) {
            String trimmed = key.trim();
            if (trimmed.isEmpty() || out.contains(trimmed)) {
                return new ArrayList<>();
            }
            out.add(trimmed);
        }
        return out;
    }
}
