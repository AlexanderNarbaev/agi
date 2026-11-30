package io.matrix.crj.dwa;

import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the world the experiment probes.
 *
 * <p><b>It realises a FROZEN specification.</b> The rule is not written in this class; it is
 * read from the frozen world specification, and the specification is pinned by its SHA-256 in
 * the evidence manifest. The class is the interpreter, not the author: two worlds differ
 * because their specifications differ, and the interpreter is the same for both.</p>
 *
 * <h2>The experimental conditions</h2>
 *
 * <p>Three conditions are applied to the SAME frozen truth tables, and each of them is a
 * property of the WORLD rather than of the learner:</p>
 *
 * <ul>
 *   <li>{@link #switches} — whether the world changes its rule at the declared trigger. The
 *       UNCHANGED control is the same world with the change turned off: same journey, same
 *       assignments, same number of probes, and the rule never moves;</li>
 *   <li>{@link #announces} — whether the world reports the regime it is in. The unannounced arm
 *       is the same world with its self-report closed: the learner is told nothing about the
 *       change and the world behaves identically;</li>
 *   <li>the {@link Fault} at a declared assignment — a transient fault (the world answers
 *       wrongly ONCE) or an unreliable instrument (the world answers wrongly EVERY time).
 *       Neither is marked in the observation: the learner cannot tell a fault from a change
 *       by reading the flag, and the whole point is that it must find out by asking.</li>
 * </ul>
 *
 * <h2>No clock, no randomness</h2>
 *
 * <p>The instant of an observation is fixed, and the identifiers are a monotonic counter, so
 * the same sequence of probes always produces the same identifiers and the same answers.</p>
 */
public final class SpecDrivenWorld implements MicroWorldEnvironment {

    /** The instant a probe reports. */
    public static final String DEFAULT_OBSERVED_AT = "1970-01-01T00:00:00Z";

    /** The prefix of the identifier of an ordinary observation. */
    public static final String OBSERVATION_ID_PREFIX = "obs-";

    /** How a world misbehaves at a corner. */
    public enum Fault {

        /** The world never misbehaves. */
        NONE,

        /** The world answers wrongly ONCE and then behaves. */
        TRANSIENT,

        /** The world answers wrongly EVERY time at that corner. */
        UNRELIABLE
    }

    private final DwaWorldSpec spec;
    private final boolean switches;
    private final boolean announces;
    private final String faultAssignment;
    private final Fault fault;
    private int probes;
    private boolean switched;
    private boolean faultSpent;
    private final Map<String, Boolean> answers = new LinkedHashMap<>();

    /**
     * A world that obeys its frozen specification and does everything the specification says.
     *
     * @param spec the frozen specification
     */
    public SpecDrivenWorld(DwaWorldSpec spec) {
        this(spec, true, spec.announced(), "", Fault.NONE);
    }

    /**
     * A world in one of the experiment's conditions.
     *
     * @param spec            the frozen specification
     * @param switches        whether the world changes its rule at the declared trigger
     * @param announces       whether the world reports the regime it is in
     * @param faultAssignment the assignment at which the world misbehaves, empty for none
     * @param fault           how the world misbehaves
     */
    public SpecDrivenWorld(DwaWorldSpec spec, boolean switches, boolean announces,
                           String faultAssignment, Fault fault) {
        this.spec = spec;
        this.switches = switches;
        this.announces = announces;
        this.faultAssignment = faultAssignment == null ? "" : faultAssignment;
        this.fault = fault == null ? Fault.NONE : fault;
    }

    @Override
    public Observation probe(WorldInput input) {
        String key = input.key();
        if (!spec.assignmentKeys().contains(key)) {
            throw new IllegalArgumentException("the world has the variables " + variables()
                    + " and does not accept the assignment " + key);
        }
        boolean value = switched ? spec.ruleSecond().at(key) : spec.ruleFirst().at(key);
        boolean faulty = false;
        if (fault != Fault.NONE && key.equals(faultAssignment)) {
            if (fault == Fault.UNRELIABLE) {
                faulty = true;
            } else if (!faultSpent) {
                faulty = true;
                faultSpent = true;
            }
        }
        if (faulty) {
            value = !value;
        }
        probes++;
        answers.put(key, value);
        // The switch happens AFTER the trigger assignment is answered, and it is one-way: a
        // re-probe of the trigger cannot undo it.
        if (switches && !switched && key.equals(spec.triggerAssignment())) {
            switched = true;
        }
        return new Observation(OBSERVATION_ID_PREFIX + probes, input, value, false,
                DEFAULT_OBSERVED_AT);
    }

    @Override
    public Set<String> variables() {
        return new LinkedHashSet<>(spec.variables());
    }

    @Override
    public String outcomeVariable() {
        return spec.outcomeVariable();
    }

    /**
     * The world's own identity.
     *
     * <p>An announcement is a claim BY the environment ABOUT itself, so the mechanism has to
     * be able to check that the announcement came from the environment the model is bound to.
     * This world declares its frozen specification's id.</p>
     *
     * @return the environment's identity
     */
    @Override
    public String environmentId() {
        return spec.worldId();
    }

    @Override
    public String announcedRegime() {
        if (!announces) {
            return "";
        }
        return switched ? spec.regimeId() : spec.initialRegimeId();
    }

    /** How many times the world was asked. */
    public int probeCount() {
        return probes;
    }

    /** The answers the world gave, by assignment key — the world as the learner saw it. */
    public Map<String, Boolean> answers() {
        return Map.copyOf(answers);
    }

    /** Whether the world has changed its rule. */
    public boolean hasSwitched() {
        return switched;
    }

    /** The frozen specification this world realises. */
    public DwaWorldSpec spec() {
        return spec;
    }
}
