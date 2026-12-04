package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — the failure domain a measuring channel belongs to.
 *
 * <p><b>Why a source needs a failure domain and not only a name.</b> Independence is not a
 * property of a name. Two instruments with different identifiers may share a power supply, a
 * calibration procedure, a supervisor, an upstream data path or a software library, and when
 * they do they fail TOGETHER: the second reading is not a second piece of evidence, it is the
 * first one read twice. The only honest statement of independence is therefore a statement
 * about the failure domain, and the domain is what the policy compares when it decides
 * whether an attestation may count.</p>
 *
 * <p><b>Why the domain is declared rather than discovered.</b> A system cannot verify from the
 * inside that two channels fail independently — that is a laboratory assumption, made
 * explicitly and outside the code. What the code can do is refuse to count two channels that
 * were DECLARED to share a domain, and to record the declaration so that a later reader can see
 * which assumption a certificate rested on. The declaration is the honest form of the claim:
 * "these two channels are independent because the laboratory arranged it so, and here is the
 * arrangement".</p>
 *
 * <p><b>Why the reliability class is carried.</b> Not every channel is a measurement
 * instrument. A report from a person, a derivation from another observation and a direct
 * measurement are different kinds of thing, and the class says which kind this is. The class
 * is recorded, not used to rank sources by themselves: nothing here claims that one class is
 * better than another, only that they are not interchangeable.</p>
 *
 * @param sourceId        the channel this declaration is about
 * @param workspaceId     the workspace
 * @param failureDomainId the failure domain the channel belongs to
 * @param reliability     the class of the channel
 * @param recordedAt      when the declaration was recorded
 */
public record SourceFailureDomain(
        String sourceId,
        String workspaceId,
        String failureDomainId,
        Reliability reliability,
        String recordedAt) {

    public SourceFailureDomain {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("a failure domain must name the source it is about");
        }
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("a failure domain must name its workspace");
        }
        if (failureDomainId == null || failureDomainId.isBlank()) {
            throw new IllegalArgumentException("a failure domain must be named");
        }
        if (reliability == null) {
            throw new IllegalArgumentException("a failure domain must say what kind of channel it is");
        }
        if (recordedAt == null || recordedAt.isBlank()) {
            throw new IllegalArgumentException("a failure domain must say when it was recorded");
        }
    }

    /**
     * The classes of measuring channel.
     *
     * <p>They are a distinction, not a ranking. Nothing in this layer says that a direct
     * measurement is better than a report; it says that a report and a measurement are not the
     * same kind of evidence and must not be counted as if they were.</p>
     */
    public enum Reliability {

        /** A channel that measures the world directly and independently of the primary channel. */
        INDEPENDENT_MEASUREMENT,

        /** The primary channel of the system: the one whose own readings the model is built on. */
        PRIMARY_CHANNEL,

        /** A channel whose kind is not declared. Nothing may be certified on it. */
        UNDECLARED
    }
}
