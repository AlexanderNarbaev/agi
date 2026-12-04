package io.matrix.crj.hf;

import io.matrix.knowledge.standing.OccurrenceWitness;
import io.matrix.knowledge.standing.WitnessReading;
import io.matrix.knowledge.standing.WitnessRequest;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * CRJ-01-EA.1 — the INDEPENDENT MEASUREMENT CHANNEL of the acceptance harness.
 *
 * <p><b>What this class is.</b> A second instrument that measures the SAME micro-world as the
 * primary channel does, and that measures it by its own means: it reads the world's own truth
 * table — the physical fact of the world, which is not a belief of anybody — and reports what
 * it finds. It is the instrument a laboratory would put next to the primary channel: a
 * photodiode that does not consult the lamp.</p>
 *
 * <p><b>What it must not do, and how that is guaranteed.</b> It must not read the family
 * catalogue, it must not know which candidate the model believes, and it must not know which
 * experimental arm it is in. Those are the three ways a "witness" stops being a witness and
 * becomes an echo of the prior. The guarantees here are STRUCTURAL, not promises:</p>
 * <ul>
 *   <li>the class holds a truth TABLE and nothing else — it has no field that could carry a
 *       label, an expectation or an arm identity;</li>
 *   <li>the only thing it is asked is the assignment key, and it answers from the table, so it
 *       cannot be tuned to a family or to an arm even in principle;</li>
 *   <li>an assignment it cannot read is a FAILURE and not a guess: an absent instrument that
 *       is allowed to guess is an instrument that manufactures evidence.</li>
 * </ul>
 *
 * <p><b>Why the reading says CONFIRMED when the channel merely measured.</b> The channel does
 * not know what the primary channel reported — it must not, or it would be comparing itself to
 * the thing it is supposed to check. So it reports that it MEASURED a value, and the standing
 * policy — which holds both sides — decides whether the measurement agrees with the
 * observation or contradicts it. The outcome of a reading that carries a measurement is
 * therefore the channel's own state ({@link AttestationOutcome#FAILED} and
 * {@link AttestationOutcome#AMBIGUOUS} mean "no evidence"), never a verdict about the
 * observation.</p>
 *
 * <p><b>Why the failure domain is a constructor argument.</b> Independence is a claim about a
 * failure domain and not about a name, so the channel must be able to declare a domain other
 * than its own — including the primary channel's domain, which is what the FALSE-INDEPENDENCE
 * control needs.</p>
 *
 * <p><b>Why the behaviour can be switched.</b> A channel that failed or that could not decide
 * produces no evidence, and the absence of evidence must never be read as agreement. The
 * behaviour switch exists so that the control can be exercised on the served route, in the
 * same wiring as every other arm.</p>
 */
public final class HfIndependentWitness implements OccurrenceWitness {

    /** The identity this channel declares for itself. */
    public static final String SOURCE_ID = "hf-witness-photodiode";

    /** The failure domain this channel declares by default: its own, apart from the primary. */
    public static final String FAILURE_DOMAIN_ID = "hf-independent-photodiode";

    /** The failure domain of the PRIMARY channel — the domain that is NOT independent. */
    public static final String PRIMARY_CHANNEL_DOMAIN_ID = "primary-channel";

    /** What the channel does when it is asked to measure. */
    public enum Behaviour {

        /** The channel measures and reports what it finds. */
        MEASURE,

        /** The channel cannot measure: it produces no evidence at all. */
        FAIL,

        /** The channel measures but cannot decide: it produces no evidence at all. */
        AMBIGUOUS
    }

    /** The world's own truth table — the physical fact, not a belief. */
    private final Map<String, Boolean> truthTable;

    /** The identity this channel declares. */
    private final String sourceId;

    /** The failure domain this channel declares. */
    private final String failureDomainId;

    /** What the channel does when it is asked to measure. */
    private Behaviour behaviour = Behaviour.MEASURE;

    /**
     * A channel that measures the world's own truth table.
     *
     * @param truthTable the world's truth table, keyed by the canonical assignment key
     */
    public HfIndependentWitness(Map<String, Boolean> truthTable) {
        this(truthTable, SOURCE_ID, FAILURE_DOMAIN_ID);
    }

    /**
     * A channel with its own identity and its own declared failure domain.
     *
     * @param truthTable       the world's truth table, keyed by the canonical assignment key
     * @param sourceId         the identity the channel declares
     * @param failureDomainId  the failure domain the channel declares
     */
    public HfIndependentWitness(Map<String, Boolean> truthTable, String sourceId,
            String failureDomainId) {
        if (truthTable == null || truthTable.isEmpty()) {
            throw new IllegalArgumentException("an independent channel needs the truth table of "
                    + "the world it measures");
        }
        this.truthTable = Map.copyOf(new LinkedHashMap<>(truthTable));
        this.sourceId = sourceId;
        this.failureDomainId = failureDomainId;
    }

    /**
     * Sets what the channel does when it is asked to measure.
     *
     * @param behaviour the behaviour
     * @return this channel
     */
    public HfIndependentWitness behaviour(Behaviour behaviour) {
        this.behaviour = behaviour == null ? Behaviour.MEASURE : behaviour;
        return this;
    }

    /** What the channel does when it is asked to measure. */
    public Behaviour behaviour() {
        return behaviour;
    }

    /** The identity this channel declares. */
    public String sourceId() {
        return sourceId;
    }

    /** The failure domain this channel declares. */
    public String failureDomainId() {
        return failureDomainId;
    }

    /**
     * Measures the assignment, if this channel can measure it.
     *
     * <p><b>The whole method is the independence claim.</b> It is handed an assignment and
     * nothing else — no expected value, no family, no arm — and it answers from the truth
     * table. It cannot be tuned to the experiment, because it never learns anything about
     * it.</p>
     *
     * @param request what to measure and in which circumstances
     * @return the reading, never empty: a channel that has nothing to say says so
     */
    @Override
    public Optional<WitnessReading> measure(WitnessRequest request) {
        if (request == null) {
            return Optional.of(WitnessReading.failed("", sourceId, failureDomainId,
                    "no request: the channel measured nothing"));
        }
        if (behaviour == Behaviour.FAIL) {
            return Optional.of(WitnessReading.failed(request.assignmentKey(), sourceId, failureDomainId,
                    "the channel was asked for " + request.assignmentKey() + " and it could not "
                            + "measure it: there is no evidence either way"));
        }
        if (behaviour == Behaviour.AMBIGUOUS) {
            return Optional.of(WitnessReading.ambiguous(request.assignmentKey(), sourceId, failureDomainId,
                    "the channel was asked for " + request.assignmentKey() + " and it measured but "
                            + "could not decide: there is no evidence either way"));
        }
        Boolean value = truthTable.get(request.assignmentKey());
        if (value == null) {
            // An assignment the channel cannot read is a FAILURE and never a guess.
            return Optional.of(WitnessReading.failed(request.assignmentKey(), sourceId, failureDomainId,
                    "the channel does not measure the assignment " + request.assignmentKey()
                            + ": there is no evidence either way"));
        }
        return Optional.of(WitnessReading.measured(
                request.assignmentKey(),
                Boolean.TRUE.equals(value) ? "true" : "false",
                sourceId, failureDomainId,
                "the channel measured " + request.assignmentKey() + " directly in the failure "
                        + "domain '" + failureDomainId + "'"));
    }
}
