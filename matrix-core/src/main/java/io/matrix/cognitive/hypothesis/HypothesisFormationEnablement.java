package io.matrix.cognitive.hypothesis;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — the explicit research/dev enablement of the
 * Chain A orchestration path and of the refutation-aware abstention of the prediction path.
 *
 * <h2>Why an enablement exists at all</h2>
 *
 * <p>The Stage 2 component run measured two things that must not become production defaults by
 * accident: an orchestration path that turns a durable family verdict into an activated successor,
 * and a prediction path that keeps answering from a prior its own ledger has refuted. Both are
 * research/dev capabilities of this milestone. Neither is a production trust decision, neither
 * widens any authority, and neither may be switched on from a request: the gate is read from the
 * JVM's own configuration, so a caller of the served route cannot select it.</p>
 *
 * <p>The gate is deliberately NOT an externally selectable trust policy. There is no request
 * parameter, no header, no database flag and no per-workspace setting: only the system property
 * {@value #PROPERTY} or the environment variable {@value #ENVIRONMENT}, both of which are fixed
 * before the process starts. A deployment that does not set either runs exactly the behaviour the
 * frozen Stage 2 component run measured.</p>
 *
 * <p>No clock and no randomness is read here; the value is a configuration fact.</p>
 */
public final class HypothesisFormationEnablement {

    /** The system property that enables the research/dev path. */
    public static final String PROPERTY = "matrix.hypothesisFormation.research.enabled";

    /** The environment variable that enables the research/dev path. */
    public static final String ENVIRONMENT = "MATRIX_HYPOTHESIS_FORMATION_RESEARCH_ENABLED";

    private HypothesisFormationEnablement() {
    }

    /**
     * Whether the research/dev hypothesis-formation path is enabled in this process.
     *
     * @return true only when the property or the environment variable says {@code true}
     */
    public static boolean enabled() {
        String property = System.getProperty(PROPERTY);
        if (property != null && !property.isBlank()) {
            return Boolean.parseBoolean(property.trim());
        }
        String environment = System.getenv(ENVIRONMENT);
        return environment != null && Boolean.parseBoolean(environment.trim());
    }

    /**
     * Refuses to run when the research/dev path is not enabled.
     *
     * @param what the capability that is being refused, for the message
     * @throws IllegalStateException when the path is not enabled
     */
    public static void require(String what) {
        if (!enabled()) {
            throw new IllegalStateException(what + " is a research/dev capability of CRJ-01 "
                    + "HYPOTHESIS-FORMATION Stage 2 and it is NOT enabled in this process; set -D"
                    + PROPERTY + "=true (or the environment variable " + ENVIRONMENT + "=true) to "
                    + "enable it. No request, header or stored flag can enable it.");
        }
    }
}
