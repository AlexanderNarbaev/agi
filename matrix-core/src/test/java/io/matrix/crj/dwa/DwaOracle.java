package io.matrix.crj.dwa;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the <b>independent ground truth</b> of the two worlds.
 *
 * <p><b>What this class is.</b> It is the ground truth of the experiment, written out
 * <b>literally</b>. Every one of the eight canonical assignments of each world is present as a
 * constant row, for each of the two regimes, and nothing else is stored: there is no expression
 * here from which the tables could have been computed, and no reference to any class that
 * implements a world. Concretely:</p>
 *
 * <ul>
 *   <li>W1 ({@code dwa-w1}, variables {@code alpha, beta, gamma}) obeys a <b>conjunction</b>
 *       before the change — TRUE at exactly {@code alpha=0,beta=1,gamma=0} — and a second
 *       <b>conjunction</b> after it — TRUE at exactly {@code alpha=1,beta=0,gamma=1}.</li>
 *   <li>W2 ({@code dwa-w2}, variables {@code north, south, east}) obeys a <b>parity</b> before
 *       the change — TRUE exactly where an odd number of inputs are ON — and a
 *       <b>disjunction</b> after it — TRUE everywhere except {@code east=1,north=0,south=0}.</li>
 * </ul>
 *
 * <p><b>Why it is written this way.</b> The world specifications are frozen artefacts, and the
 * world implementations read them at run time. If the oracle also read the specifications, it
 * would not be a witness at all: it would be a second view of the same bytes, and a mistake in
 * the parser, in the schedule, or in the world itself would be invisible, because both sides
 * would move together. Writing the tables out key by key here means the truth exists in two
 * independent forms — as a JSON artefact and as Java constants — and the experiment can hold
 * them against each other.</p>
 *
 * <p><b>How it is used, and the cross-check that makes it binding.</b> The oracle is
 * <b>cross-checked against the WORLD at run time</b>, before any arm is scored: the harness
 * probes the world, collects the answers it actually produced, and compares them with
 * {@link #truthAt(String, String)} on every canonical assignment of every regime. The two must
 * agree everywhere; a disagreement is not scored and is not smoothed into a nicer number — it
 * voids the run, and the mismatch is itself a finding. The oracle does not ask the world
 * anything and cannot: it does not know that a world exists. The two meet in exactly one
 * place, and that place is the comparison of data.</p>
 *
 * <p><b>What it is NOT, and where it lives.</b> This class is <b>never</b> part of the product's
 * logic. It lives in the <b>test tree</b>, it imports nothing from {@code io.matrix.*} beyond
 * its own package, it depends on nothing but the JDK, and the learner's model never sees it,
 * never loads it and never calls it. It is the measuring instrument, not the system under
 * test.</p>
 *
 * <p><b>Blinding.</b> The author of this oracle was given the two frozen world specifications —
 * because a scorer must know the truth — and nothing else: not the learner's model, not the
 * mechanism, not the hypothesis families, not how the families fit. The reserved instances were
 * not chosen by this author; they are a structural rule over the domain (the first and the last
 * canonical key), applied blind to the truth, and the same oracle serves both the mechanism
 * under test and any baseline it is compared against.</p>
 *
 * <p><b>Ordering guarantees.</b> {@link #rows()} lists the rows of both regimes, initial regime
 * first, and inside a regime in canonical key order; {@link #assignmentKeys()} lists the eight
 * canonical keys in ascending order; {@link #regimeIds()} lists the initial regime first. The
 * canonical key of an assignment names the world's variables in <b>alphabetical</b> order,
 * joined by {@code ,}, each value written as {@code 0} or {@code 1}.</p>
 */
public final class DwaOracle {

    /**
     * The truth of one world under one regime, at one assignment.
     *
     * <p>A row is a fact, not a view: it names the world, the regime, the assignment and the
     * value, so a row can be quoted on its own in a finding.</p>
     */
    public static final class Row {

        private final String worldId;
        private final String regimeId;
        private final String assignmentKey;
        private final boolean value;

        /**
         * A row.
         *
         * @param worldId       the world's identity
         * @param regimeId      the regime the row belongs to
         * @param assignmentKey the canonical key of the assignment
         * @param value         the outcome of the world at that assignment
         */
        Row(String worldId, String regimeId, String assignmentKey, boolean value) {
            this.worldId = worldId;
            this.regimeId = regimeId;
            this.assignmentKey = assignmentKey;
            this.value = value;
        }

        /** The world's identity. */
        public String worldId() {
            return worldId;
        }

        /** The regime this row belongs to. */
        public String regimeId() {
            return regimeId;
        }

        /** The canonical key of the assignment this row is about. */
        public String assignmentKey() {
            return assignmentKey;
        }

        /** The outcome of the world at that assignment, under that regime. */
        public boolean value() {
            return value;
        }

        @Override
        public String toString() {
            return worldId + " " + regimeId + " " + assignmentKey + " -> " + value;
        }
    }

    /** The first world's identity. */
    public static final String W1_ID = "dwa-w1";

    /** The second world's identity. */
    public static final String W2_ID = "dwa-w2";

    /** The regime a world is in before its change. */
    public static final String W1_INITIAL_REGIME = "dwa-w1:regime-1";

    /** The regime a world is in after its change. */
    public static final String W1_CHANGED_REGIME = "dwa-w1:regime-2";

    /** The regime a world is in before its change. */
    public static final String W2_INITIAL_REGIME = "dwa-w2:regime-1";

    /** The regime a world is in after its change. */
    public static final String W2_CHANGED_REGIME = "dwa-w2:regime-2";

    /** The oracle of world W1. */
    private static final DwaOracle W1 = new DwaOracle(
            W1_ID,
            W1_INITIAL_REGIME,
            W1_CHANGED_REGIME,
            w1InitialTable(),
            w1ChangedTable(),
            List.of(
                    "alpha=0,beta=0,gamma=0",
                    "alpha=0,beta=0,gamma=1",
                    "alpha=0,beta=1,gamma=0",
                    "alpha=0,beta=1,gamma=1",
                    "alpha=1,beta=0,gamma=0",
                    "alpha=1,beta=0,gamma=1",
                    "alpha=1,beta=1,gamma=0",
                    "alpha=1,beta=1,gamma=1"));

    /** The oracle of world W2. */
    private static final DwaOracle W2 = new DwaOracle(
            W2_ID,
            W2_INITIAL_REGIME,
            W2_CHANGED_REGIME,
            w2InitialTable(),
            w2ChangedTable(),
            List.of(
                    "east=0,north=0,south=0",
                    "east=0,north=0,south=1",
                    "east=0,north=1,south=0",
                    "east=0,north=1,south=1",
                    "east=1,north=0,south=0",
                    "east=1,north=0,south=1",
                    "east=1,north=1,south=0",
                    "east=1,north=1,south=1"));

    private final String worldId;
    private final List<String> regimeIds;
    private final Map<String, Map<String, Boolean>> tables;
    private final List<String> assignmentKeys;

    private DwaOracle(String worldId,
                      String initialRegimeId,
                      String changedRegimeId,
                      Map<String, Boolean> initialTable,
                      Map<String, Boolean> changedTable,
                      List<String> assignmentKeys) {
        this.worldId = worldId;
        this.regimeIds = List.of(initialRegimeId, changedRegimeId);
        Map<String, Map<String, Boolean>> byRegime = new LinkedHashMap<>();
        byRegime.put(initialRegimeId, initialTable);
        byRegime.put(changedRegimeId, changedTable);
        this.tables = Collections.unmodifiableMap(byRegime);
        this.assignmentKeys = List.copyOf(assignmentKeys);
    }

    /**
     * The truth of this world under one regime, at one assignment.
     *
     * @param regimeId      the regime to answer in
     * @param assignmentKey the canonical key of the assignment
     * @return the outcome of the world at that assignment, under that regime
     */
    public boolean truthAt(String regimeId, String assignmentKey) {
        Map<String, Boolean> table = tables.get(regimeId);
        if (table == null) {
            throw new IllegalStateException("the world " + worldId + " has no regime "
                    + regimeId);
        }
        Boolean value = table.get(assignmentKey);
        if (value == null) {
            throw new IllegalStateException("the world " + worldId + " says nothing about "
                    + assignmentKey + " under " + regimeId);
        }
        return value;
    }

    /**
     * Every row of this world, under BOTH regimes, in canonical key order.
     *
     * <p>The initial regime comes first; inside a regime the rows follow the canonical key
     * order. The list has sixteen entries for a three-variable world.</p>
     *
     * @return the rows
     */
    public List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (String regimeId : regimeIds) {
            for (String key : assignmentKeys) {
                out.add(new Row(worldId, regimeId, key, truthAt(regimeId, key)));
            }
        }
        return List.copyOf(out);
    }

    /**
     * The world's identity.
     *
     * @return the world's id
     */
    public String worldId() {
        return worldId;
    }

    /**
     * The regime ids, initial first.
     *
     * @return the two regime ids
     */
    public List<String> regimeIds() {
        return regimeIds;
    }

    /**
     * The canonical assignment keys of this world's domain, in sorted order.
     *
     * @return the eight canonical keys
     */
    public List<String> assignmentKeys() {
        return assignmentKeys;
    }

    /**
     * Whether the two regimes DISAGREE at this assignment.
     *
     * <p>This is the measurement of whether an assignment can tell the two regimes apart: an
     * assignment on which the regimes agree carries no information about the change, however
     * the world is probed there.</p>
     *
     * @param assignmentKey the canonical key of the assignment
     * @return whether the initial and the changed regime answer differently there
     */
    public boolean regimesDifferAt(String assignmentKey) {
        return truthAt(regimeIds.get(0), assignmentKey)
                != truthAt(regimeIds.get(1), assignmentKey);
    }

    /**
     * The oracle of world W1.
     *
     * @return the oracle of {@code dwa-w1}
     */
    public static DwaOracle w1() {
        return W1;
    }

    /**
     * The oracle of world W2.
     *
     * @return the oracle of {@code dwa-w2}
     */
    public static DwaOracle w2() {
        return W2;
    }

    /**
     * W1 before the change: a conjunction, TRUE at exactly {@code alpha=0,beta=1,gamma=0}.
     *
     * @return the eight literal rows
     */
    private static Map<String, Boolean> w1InitialTable() {
        Map<String, Boolean> table = new LinkedHashMap<>();
        table.put("alpha=0,beta=0,gamma=0", Boolean.FALSE);
        table.put("alpha=0,beta=0,gamma=1", Boolean.FALSE);
        table.put("alpha=0,beta=1,gamma=0", Boolean.TRUE);
        table.put("alpha=0,beta=1,gamma=1", Boolean.FALSE);
        table.put("alpha=1,beta=0,gamma=0", Boolean.FALSE);
        table.put("alpha=1,beta=0,gamma=1", Boolean.FALSE);
        table.put("alpha=1,beta=1,gamma=0", Boolean.FALSE);
        table.put("alpha=1,beta=1,gamma=1", Boolean.FALSE);
        return Collections.unmodifiableMap(table);
    }

    /**
     * W1 after the change: a conjunction, TRUE at exactly {@code alpha=1,beta=0,gamma=1}.
     *
     * @return the eight literal rows
     */
    private static Map<String, Boolean> w1ChangedTable() {
        Map<String, Boolean> table = new LinkedHashMap<>();
        table.put("alpha=0,beta=0,gamma=0", Boolean.FALSE);
        table.put("alpha=0,beta=0,gamma=1", Boolean.FALSE);
        table.put("alpha=0,beta=1,gamma=0", Boolean.FALSE);
        table.put("alpha=0,beta=1,gamma=1", Boolean.FALSE);
        table.put("alpha=1,beta=0,gamma=0", Boolean.FALSE);
        table.put("alpha=1,beta=0,gamma=1", Boolean.TRUE);
        table.put("alpha=1,beta=1,gamma=0", Boolean.FALSE);
        table.put("alpha=1,beta=1,gamma=1", Boolean.FALSE);
        return Collections.unmodifiableMap(table);
    }

    /**
     * W2 before the change: parity, TRUE where an odd number of inputs are ON.
     *
     * @return the eight literal rows
     */
    private static Map<String, Boolean> w2InitialTable() {
        Map<String, Boolean> table = new LinkedHashMap<>();
        table.put("east=0,north=0,south=0", Boolean.FALSE);
        table.put("east=0,north=0,south=1", Boolean.TRUE);
        table.put("east=0,north=1,south=0", Boolean.TRUE);
        table.put("east=0,north=1,south=1", Boolean.FALSE);
        table.put("east=1,north=0,south=0", Boolean.TRUE);
        table.put("east=1,north=0,south=1", Boolean.FALSE);
        table.put("east=1,north=1,south=0", Boolean.FALSE);
        table.put("east=1,north=1,south=1", Boolean.TRUE);
        return Collections.unmodifiableMap(table);
    }

    /**
     * W2 after the change: a disjunction, FALSE only at {@code east=1,north=0,south=0}.
     *
     * @return the eight literal rows
     */
    private static Map<String, Boolean> w2ChangedTable() {
        Map<String, Boolean> table = new LinkedHashMap<>();
        table.put("east=0,north=0,south=0", Boolean.TRUE);
        table.put("east=0,north=0,south=1", Boolean.TRUE);
        table.put("east=0,north=1,south=0", Boolean.TRUE);
        table.put("east=0,north=1,south=1", Boolean.TRUE);
        table.put("east=1,north=0,south=0", Boolean.FALSE);
        table.put("east=1,north=0,south=1", Boolean.TRUE);
        table.put("east=1,north=1,south=0", Boolean.TRUE);
        table.put("east=1,north=1,south=1", Boolean.TRUE);
        return Collections.unmodifiableMap(table);
    }
}
