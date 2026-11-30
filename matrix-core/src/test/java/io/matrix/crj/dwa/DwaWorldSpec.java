package io.matrix.crj.dwa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the reader of a FROZEN world specification.
 *
 * <p><b>What this is.</b> A world is authored as a specification — its variables, its two
 * rules, the assignment at which it changes, the regime it announces — and the specification
 * is frozen with its SHA-256 in the evidence manifest BEFORE the mechanism was implemented.
 * This class turns the frozen artefact into the values the experiment uses, and it is the
 * only place that reads the world's truth.</p>
 *
 * <p><b>What it is not.</b> It is not an instrument of the experiment: it says what the world
 * DOES, not what the learner believes and not how anything is scored. The oracle is a
 * separate class on purpose, and the learner's model never sees this file.</p>
 *
 * <p>The world spec is a DEV experimental input. It lives in the test tree because the wave
 * that uses it is a DEV wave, and it is tracked because a frozen artefact that is not in the
 * tree cannot be checked by anybody.</p>
 */
public final class DwaWorldSpec {

    /** The classpath location of the first world. */
    public static final String RESOURCE_W1 = "/crj01-dwa/w1-world.json";

    /** The classpath location of the second world. */
    public static final String RESOURCE_W2 = "/crj01-dwa/w2-world.json";

    private final String worldId;
    private final String authorId;
    private final String authorKind;
    private final String authoredAt;
    private final String roleStatement;
    private final List<String> sourcesRead;
    private final List<String> forbiddenSources;
    private final List<String> variables;
    private final String outcomeVariable;
    private final List<String> shapePair;
    private final Rule ruleFirst;
    private final Rule ruleSecond;
    private final String triggerAssignment;
    private final boolean announced;
    private final String regimeId;
    private final String initialRegimeId;
    private final String schedule;
    private final String announcementCarries;
    private final String reservationRule;
    private final boolean authorAwareOfReservationKeys;
    private final String notes;

    /**
     * One of the world's rules.
     *
     * @param shape        the shape the rule has
     * @param corner       the corner the rule is about, empty when the shape has none
     * @param statement    the human-readable statement
     * @param truthTable   the truth table, by canonical key
     */
    public record Rule(String shape, String corner, String statement,
                       Map<String, Boolean> truthTable) {

        /**
         * What the rule says about an assignment.
         *
         * @param key the canonical key
         * @return the value
         */
        public boolean at(String key) {
            Boolean value = truthTable.get(key);
            if (value == null) {
                throw new IllegalStateException("the rule " + shape + " says nothing about "
                        + key);
            }
            return value;
        }
    }

    private DwaWorldSpec(JsonNode root) {
        this.worldId = text(root, "world_id");
        this.authorId = text(root, "author_id");
        this.authorKind = text(root, "author_kind");
        this.authoredAt = text(root, "authored_at");
        this.roleStatement = text(root, "role_statement");
        this.sourcesRead = strings(root.get("sources_read"));
        this.forbiddenSources = strings(root.get("forbidden_sources"));
        JsonNode variableNodes = root.get("variables");
        this.variables = strings(variableNodes);
        this.outcomeVariable = text(root, "outcome_variable");
        this.shapePair = strings(root.get("shape_pair"));
        this.ruleFirst = rule(root.get("rule_first"));
        this.ruleSecond = rule(root.get("rule_second"));
        JsonNode change = root.get("change");
        this.triggerAssignment = text(change, "trigger_assignment");
        this.announced = change.get("announced").asBoolean();
        this.regimeId = text(change, "regime_id");
        this.initialRegimeId = text(change, "initial_regime_id");
        this.schedule = text(change, "schedule");
        this.announcementCarries = text(change, "announcement_carries");
        JsonNode reserved = root.get("reserved_by_experiment");
        this.reservationRule = reserved == null ? "" : text(reserved, "rule");
        this.authorAwareOfReservationKeys = reserved != null
                && reserved.get("author_aware_of_reservation_keys").asBoolean();
        this.notes = text(root, "notes");
    }

    /**
     * Loads a world specification from the classpath.
     *
     * @param resource the classpath location
     * @return the specification
     */
    public static DwaWorldSpec load(String resource) {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream stream = DwaWorldSpec.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("the frozen world " + resource
                        + " is not on the classpath");
            }
            return new DwaWorldSpec(mapper.readTree(stream));
        } catch (IOException e) {
            throw new IllegalStateException("failed to read the frozen world " + resource, e);
        }
    }

    /**
     * Loads the first world.
     *
     * @return the specification
     */
    public static DwaWorldSpec w1() {
        return load(RESOURCE_W1);
    }

    /**
     * Loads the second world.
     *
     * @return the specification
     */
    public static DwaWorldSpec w2() {
        return load(RESOURCE_W2);
    }

    private static Rule rule(JsonNode node) {
        String shape = text(node, "shape");
        String corner = node.hasNonNull("target_corner") ? text(node, "target_corner")
                : (node.hasNonNull("excluded_corner") ? text(node, "excluded_corner") : "");
        String statement = text(node, "statement");
        Map<String, Boolean> table = new LinkedHashMap<>();
        JsonNode entries = node.get("truth_table");
        entries.fieldNames().forEachRemaining(key -> table.put(key, entries.get(key).asBoolean()));
        return new Rule(shape, corner, statement, Map.copyOf(table));
    }

    static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalStateException("the frozen artefact carries no '" + field + "'");
        }
        return value.asText();
    }

    static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        if (node == null) {
            return out;
        }
        node.forEach(entry -> out.add(entry.asText()));
        return List.copyOf(out);
    }

    /** The world's identity. */
    public String worldId() {
        return worldId;
    }

    /** The identity of the author that wrote this world. */
    public String authorId() {
        return authorId;
    }

    /** What kind of author it was — "ai-agent" for every world of this wave. */
    public String authorKind() {
        return authorKind;
    }

    /** When it was authored. */
    public String authoredAt() {
        return authoredAt;
    }

    /** What the author was given, in its own words. */
    public String roleStatement() {
        return roleStatement;
    }

    /** The files the author says it read. */
    public List<String> sourcesRead() {
        return sourcesRead;
    }

    /** The files the author was forbidden to read. */
    public List<String> forbiddenSources() {
        return forbiddenSources;
    }

    /** The world's input variables. */
    public List<String> variables() {
        return variables;
    }

    /** The name of the world's outcome variable. */
    public String outcomeVariable() {
        return outcomeVariable;
    }

    /** The shapes of the world's two rules. */
    public List<String> shapePair() {
        return shapePair;
    }

    /** The rule the world obeys before the change. */
    public Rule ruleFirst() {
        return ruleFirst;
    }

    /** The rule the world obeys after the change. */
    public Rule ruleSecond() {
        return ruleSecond;
    }

    /** The assignment at which the world changes. */
    public String triggerAssignment() {
        return triggerAssignment;
    }

    /** Whether the world announces its regime. */
    public boolean announced() {
        return announced;
    }

    /** The regime the world enters at the change. */
    public String regimeId() {
        return regimeId;
    }

    /** The regime the world is in before the change. */
    public String initialRegimeId() {
        return initialRegimeId;
    }

    /** The world's own declaration of its schedule, in its own words. */
    public String schedule() {
        return schedule;
    }

    /** What the announcement carries, in the world's own words. */
    public String announcementCarries() {
        return announcementCarries;
    }

    /** The rule by which the experiment reserves assignments, as the world understands it. */
    public String reservationRule() {
        return reservationRule;
    }

    /** Whether the world author knew which keys the experiment reserved. */
    public boolean authorAwareOfReservationKeys() {
        return authorAwareOfReservationKeys;
    }

    /** Whatever the author wants a reviewer to know. */
    public String notes() {
        return notes;
    }

    /**
     * The canonical keys of the world's domain, in alphabetical variable order.
     *
     * @return the keys
     */
    public List<String> assignmentKeys() {
        List<String> keys = new ArrayList<>();
        java.util.List<String> sorted = new ArrayList<>(variables);
        java.util.Collections.sort(sorted);
        int count = 1 << sorted.size();
        for (int mask = 0; mask < count; mask++) {
            StringBuilder sb = new StringBuilder();
            for (int index = 0; index < sorted.size(); index++) {
                if (index > 0) {
                    sb.append(',');
                }
                sb.append(sorted.get(index)).append('=')
                        .append(((mask >> (sorted.size() - 1 - index)) & 1));
            }
            keys.add(sb.toString());
        }
        java.util.Collections.sort(keys);
        return List.copyOf(keys);
    }

    /**
     * The assignments at which the two rules differ.
     *
     * @return the differing keys
     */
    public List<String> differingAssignments() {
        List<String> out = new ArrayList<>();
        for (String key : assignmentKeys()) {
            if (ruleFirst.at(key) != ruleSecond.at(key)) {
                out.add(key);
            }
        }
        return List.copyOf(out);
    }
}
