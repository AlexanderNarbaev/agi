package io.matrix.crj.microworld;

import io.matrix.cognitive.microworld.Experiment;
import io.matrix.cognitive.microworld.HypothesisPrediction;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldSession;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the <b>executable existing-lamp fixture</b> and its held-out
 * split, for the next ACTIVE-DISCOVERY wave.
 *
 * <p><b>What this is.</b> The next wave's preregistration
 * ({@code docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md}) proposes a journey over
 * the microworld, and it names three gaps. This test establishes <b>that the fixture the wave
 * would run exists, is executable, and has a held-out split</b> — using the <b>existing</b>
 * production classes and <b>without</b> a new simulator, a new environment or a new endpoint.</p>
 *
 * <p><b>What it does NOT do.</b> It does not implement the wave. Nothing here is authorized, no
 * journey endpoint is added, no procedure is promoted and no distinct task is measured before
 * and after a revision. It measures the <b>structure of the environment</b> the wave would run
 * in, so that the wave's preregistration is fixed against a fact rather than a hope.</p>
 *
 * <p><b>The fixture — F-LAMP-1.</b> The world's rule is the conjunction of {@code power} and
 * {@code switch}, and it is private to {@link LampEnvironment}. The four assignments and their
 * expected outputs are:</p>
 *
 * <table>
 *   <caption>the fixture's assignments and the world's answers</caption>
 *   <tr><th>assignment</th><th>expected lamp</th><th>role in the fixture</th></tr>
 *   <tr><td>{@code power=0, switch=0}</td><td>{@code false}</td><td>the learning set</td></tr>
 *   <tr><td>{@code power=0, switch=1}</td><td>{@code false}</td><td>the learning set</td></tr>
 *   <tr><td>{@code power=1, switch=0}</td><td>{@code false}</td><td>the purposeful probe</td></tr>
 *   <tr><td>{@code power=1, switch=1}</td><td>{@code true}</td><td><b>the held-out observation</b></td></tr>
 * </table>
 *
 * <p><b>Why the split is real.</b> The model is built from the two learning observations only.
 * The held-out assignment {@code power=1,switch=1} is <b>never</b> used to build it, and the
 * observation recorded there <b>revises</b> it — the surviving hypotheses go from two to one,
 * and the rule settles. That is the whole of the journey's steps 1 to 5, exercised on the
 * existing classes.</p>
 *
 * <p><b>What the fixture costs, and the limit it fixes.</b> The wave consumes <b>all four</b>
 * assignments of this world. <b>Exactly one independent out-of-sample observation therefore
 * exists</b>, and the wave's comparative claim — the exact McNemar over arms A, B and C on
 * independently authored task instances — is <b>NOT ESTABLISHED</b> by this world: with one
 * instance the discordant-pair denominator is at most one, and the test cannot reach any
 * significance however the arms behave. <b>The lamp world is therefore a MECHANISM-ONLY
 * PILOT</b>, and the comparative test needs an environment with a larger input domain.</p>
 *
 * <p><b>What the fixture also measures, and the wave must not forget.</b> The expected
 * information gain is <b>constant</b> across the unobserved assignments at every step of this
 * world — the unbiased hypothesis space of sixteen Boolean functions over two variables is
 * uniform over the assignments, so the metric cannot rank them. The proposal is therefore
 * decided by the session's <b>documented tie-break</b> (the canonical assignment key), and the
 * rationale it carries names the hypotheses on both sides. <b>Purposefulness on this world is
 * a deterministic tie-break, not a discriminating choice</b>, and the wave's falsifier must say
 * so.</p>
 */
class LampHeldOutSplitTest {

    /** The fixture's four assignments, in the canonical key order the session proposes them in. */
    private static final List<String> KEYS = List.of(
            "power=0,switch=0", "power=0,switch=1", "power=1,switch=0", "power=1,switch=1");

    @Test
    @DisplayName("the fixture's assignments and the world's expected outputs, read from the "
            + "existing environment")
    void theFixtureIsExecutable() {
        LampEnvironment world = new LampEnvironment();
        assertThat(world.probe(WorldInput.of(false, false)).lamp())
                .as("power=0, switch=0 — the lamp is not lit")
                .isFalse();
        assertThat(world.probe(WorldInput.of(false, true)).lamp())
                .as("power=0, switch=1 — the lamp is not lit")
                .isFalse();
        assertThat(world.probe(WorldInput.of(true, false)).lamp())
                .as("power=1, switch=0 — the lamp is not lit")
                .isFalse();
        assertThat(world.probe(WorldInput.of(true, true)).lamp())
                .as("power=1, switch=1 — the lamp IS lit: the rule is the conjunction")
                .isTrue();
    }

    @Test
    @DisplayName("the system's proposals over this world follow the canonical key order, and the "
            + "expected information gain is CONSTANT — the proposal is a documented tie-break")
    void theProposalsAreDeterministic() {
        LampEnvironment world = new LampEnvironment();
        MicroWorldSession session = new MicroWorldSession("fixture-proposals", world);
        List<String> proposed = new ArrayList<>();
        List<Double> gains = new ArrayList<>();
        for (int step = 0; step < 3; step++) {
            // THE GAIN OF EVERY UNOBSERVED ASSIGNMENT, not only of the one the session
            // proposes: the claim the documents make is that the metric cannot RANK the
            // candidates, and that claim is only pinned if every candidate is measured.
            for (WorldInput candidate : HypothesisSpace.unbiased().allAssignments()) {
                if (!session.observedAssignments().contains(candidate.key())) {
                    gains.add(HypothesisSpace.informationGain(candidate,
                            session.survivingHypotheses()));
                }
            }
            Experiment proposal = session.proposeExperiment();
            proposed.add(proposal.assignmentKey());
            session.observe(world.probe(WorldInput.of(
                    "power=1,switch=1".equals(proposal.assignmentKey()),
                    "power=0,switch=1".equals(proposal.assignmentKey()))));
        }
        assertThat(proposed)
                .as("the tie-break is the canonical assignment key, so the proposal of a given "
                        + "state is always the same")
                .containsExactlyElementsOf(KEYS.subList(0, 3));
        assertThat(gains)
                .as("the expected information gain is the SAME for EVERY unobserved assignment "
                        + "at EVERY step — the metric cannot rank them on this world")
                .isNotEmpty()
                .containsOnly(0.5);
    }

    @Test
    @DisplayName("the held-out split: the model is built from two observations, and the third "
            + "observation — the one it was NOT built from — settles the rule")
    void theHeldOutSplitExists() {
        LampEnvironment world = new LampEnvironment();
        MicroWorldSession session = new MicroWorldSession("fixture-split", world);

        // ── THE LEARNING SET — the model's basis ───────────────────────────────────────────
        session.observe(world.probe(WorldInput.of(false, false)));
        session.observe(world.probe(WorldInput.of(false, true)));
        assertThat(session.survivingHypotheses())
                .as("two observations over the unbiased space of sixteen leave four candidates")
                .hasSize(4);

        // ── THE EXPLICIT PREDICTION, at the HELD-OUT assignment ─────────────────────────────
        HypothesisPrediction forecast = session.predict(WorldInput.of(true, true));
        assertThat(forecast.unanimous())
                .as("the model does NOT settle the held-out assignment: the candidates split "
                        + "two against two, so the prediction is a recorded disagreement")
                .isFalse();
        assertThat(forecast.disagreeingHypothesisIds())
                .as("and the disagreement is named")
                .isNotEmpty();

        // ── THE PURPOSEFUL PROBE — the assignment the SYSTEM chose ──────────────────────────
        Experiment proposal = session.proposeExperiment();
        assertThat(proposal.assignmentKey())
                .as("the system's third proposal is the purposeful one")
                .isEqualTo("power=1,switch=0");
        assertThat(proposal.rationale())
                .as("and it carries a rationale")
                .isNotBlank();
        Observation purposeful = world.probe(WorldInput.of(true, false));
        assertThat(purposeful.lamp())
                .as("the world's answer at the purposeful assignment")
                .isFalse();
        session.observe(purposeful);
        assertThat(session.survivingHypotheses())
                .as("the purposeful observation narrows the candidates but does NOT settle the "
                        + "rule: two remain and they disagree at the held-out assignment")
                .hasSize(2);

        // ── THE HELD-OUT OBSERVATION — separately recorded, and it REVISES the model ────────
        Observation independent = world.probe(WorldInput.of(true, true));
        assertThat(independent.lamp())
                .as("the world's answer at the held-out assignment")
                .isTrue();
        int before = session.survivingHypotheses().size();
        session.observe(independent);
        assertThat(session.survivingHypotheses())
                .as("the held-out observation settles the rule: the candidates go from %d to one",
                        before)
                .hasSize(1);
        assertThat(session.survivingHypotheses().get(0).statement())
                .as("and the rule that survives is the conjunction")
                .isEqualTo("lamp is true exactly when power=1,switch=1");
    }

    @Test
    @DisplayName("the wave's limit, measured: this world holds exactly ONE independent "
            + "out-of-sample observation, so the comparative test is NOT ESTABLISHED by it")
    void theWorldHoldsExactlyOneIndependentObservation() {
        LampEnvironment world = new LampEnvironment();
        MicroWorldSession session = new MicroWorldSession("fixture-exhaustion", world);
        HypothesisSpace space = HypothesisSpace.unbiased();
        assertThat(space.allAssignments())
                .as("the domain is four assignments")
                .hasSize(4);

        // The journey consumes: two learning observations, one purposeful probe, one independent
        // observation — four in all.
        session.observe(world.probe(WorldInput.of(false, false)));
        session.observe(world.probe(WorldInput.of(false, true)));
        session.observe(world.probe(WorldInput.of(true, false)));
        assertThat(session.proposeExperiment().assignmentKey())
                .as("with three assignments observed, the only one left is the held-out one")
                .isEqualTo("power=1,switch=1");
        session.observe(world.probe(WorldInput.of(true, true)));

        assertThat(space.allAssignments())
                .as("and now the domain is exhausted: there is no assignment left to probe")
                .hasSize(4);
        assertThat(session.observedAssignments())
                .as("every assignment of this world has been observed")
                .hasSize(4);
    }
}
