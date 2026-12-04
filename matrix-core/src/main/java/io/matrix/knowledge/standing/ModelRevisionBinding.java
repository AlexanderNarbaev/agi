package io.matrix.knowledge.standing;

/**
 * CRJ-01-EA.1 — ONE durable revision of the world model, as the standing layer sees it.
 *
 * <p><b>Why the standing layer has its own small record.</b> The standing layer must be able
 * to ask which revisions are successors of which, and it must be able to ask it without
 * depending on the cognitive layer that produces the revisions: a dependency in that
 * direction would make the epistemic rule depend on the machinery it is supposed to judge.
 * This record carries the three facts the question needs — the identity of the model, the
 * version, and the version it replaced — and nothing else.</p>
 *
 * <p><b>Why the identity and the version are one key.</b> "The model" is not a revision: the
 * same model is revised over and over, and a binding that named only the model would be
 * satisfied by every revision of it, which is the same defect this wave removes. The key of
 * a revision is therefore the pair, written {@code id@version}.</p>
 *
 * @param id            the identity of the model the revision belongs to
 * @param version       the version of the model this revision is
 * @param parentVersion the version this revision replaced, when it replaced one
 * @param epoch         the epoch the revision belongs to
 * @param environmentId the environment the revision is bound to
 */
public record ModelRevisionBinding(
        String id,
        String version,
        String parentVersion,
        String epoch,
        String environmentId) {

    public ModelRevisionBinding {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a model revision must name its model");
        }
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("a model revision must name its version");
        }
        epoch = epoch == null ? "" : epoch;
        environmentId = environmentId == null ? "" : environmentId;
    }

    /** The key of this revision: the model and the version, as one name. */
    public String key() {
        return id + "@" + version;
    }
}
