package io.matrix.cognitive.microworld;

import java.util.Set;

/**
 * W44.4 — the world the learner probes, seen from the outside.
 *
 * <p><b>The rule stays inside.</b> The environment holds a rule that governs what it answers, and
 * that rule is NOT part of this interface and NOT reachable through it. The only thing a learner
 * can do is ask a question and receive an answer. This is the whole point of the micro-world: a
 * system that is told the rule learns nothing, and a system that can ask the rule what the rule
 * is has learned nothing either.</p>
 *
 * <p>What the interface DOES expose is the world's VOCABULARY — which variables it accepts and
 * what its outcome variable is called. That is not the rule; it is the shape of the questions,
 * and a learner that cannot name the variables cannot ask a well-formed question.</p>
 */
public interface MicroWorldEnvironment {

    /**
     * Asks the world what the outcome variable is for this assignment.
     *
     * <p>This is a PROBE, not a rule. It performs the hidden rule once and reports the result.
     * The rule itself is not returned, not logged and not derivable from the answer.</p>
     *
     * @param input the assignment to try
     * @return the observation the world produced
     */
    Observation probe(WorldInput input);

    /** The input variables this world accepts. */
    Set<String> variables();

    /** The name of the outcome variable, for example {@code "lamp"}. */
    String outcomeVariable();

    /**
     * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the regime this world says it is in.
     *
     * <p><b>The world's own state, and nothing else.</b> A world that changes its rule may
     * ANNOUNCE the regime it entered, and the announcement carries the regime identity and
     * nothing else: never the rule, never a corner, never an outcome. The learner still has to
     * work out what the new regime <b>is</b> from the observations it makes after the
     * announcement.</p>
     *
     * <p>The default is EMPTY, which is what the existing lamp world returns: it does not
     * announce anything, and the existing behaviour of every caller is unchanged. A world that
     * does not announce is not a world that cannot change — it is a world whose change has to
     * be found by observation, which is the harder case and the one the experiment's
     * unannounced arm measures.</p>
     *
     * @return the announced regime, or the empty string when the world announces nothing
     */
    default String announcedRegime() {
        return "";
    }

    /**
     * The identity of the environment that answers.
     *
     * <p>An announcement is a claim made BY an environment ABOUT itself, and a claim has to
     * come from the right speaker to be evidence. The mechanism compares this identity with
     * the one the model is bound to, and refuses an announcement that came from anywhere
     * else. The default is the empty string, which means "this environment declares no
     * identity" — the legacy lamp world, and the behaviour is unchanged.</p>
     *
     * @return the environment's identity, empty when it declares none
     */
    default String environmentId() {
        return "";
    }
}
