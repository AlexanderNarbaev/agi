package io.matrix.knowledge.standing;

import java.util.Optional;

/**
 * CRJ-01-EA.1 — the seam an independent measurement channel is reached through.
 *
 * <p><b>Why the seam exists in production code.</b> The boundary between the system's own
 * observation and an independent measurement is a boundary of TRUST, and a trust boundary that
 * exists only in a test cannot be reasoned about in production code. The seam is therefore
 * declared here, in the layer that owns the standing rule, and it is declared WITHOUT any
 * implementation: the production system has no independent channel, and the absence of one is
 * a legitimate, ordinary configuration.</p>
 *
 * <p><b>Why the absence of a channel is not a failure.</b> With no channel configured, no
 * attestation is made, no occurrence acquires a standing, and the system behaves exactly as it
 * did before this layer existed: the provisional learning, the case identity and the legacy
 * decisions are all preserved. What is lost is only the ability to CERTIFY anything, and that
 * is the correct loss — an uncertified system that knows it is uncertified is worth more than
 * a certified one that cannot say why.</p>
 *
 * <p><b>Why the interface carries no expectation.</b> {@link WitnessRequest} carries the
 * assignment and the circumstances and nothing else. An interface whose argument contained
 * the expected answer would make every implementation a copy of the prior, and an
 * implementation that cannot be fooled is not a measurement at all.</p>
 */
public interface OccurrenceWitness {

    /**
     * Measures the assignment, if this channel can measure it.
     *
     * @param request what to measure and in which circumstances
     * @return the reading, or empty when this channel has nothing to say about the request
     */
    Optional<WitnessReading> measure(WitnessRequest request);
}
