package io.matrix.knowledge;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Deterministic identifiers for knowledge records.
 *
 * <p>Determinism is a product requirement, not a convenience: importing the
 * same pack twice must produce the SAME identifiers, so a second import
 * updates the existing records instead of creating a parallel copy of the
 * workspace. It also makes a knowledge package portable — the identifiers
 * travel with the content, so a workspace exported from one machine keeps its
 * identity when it is imported into another.
 *
 * <p>The identifier is a readable slug plus a short digest of the natural
 * key, so two different concepts with similar names never collide and a
 * human can still recognise what an identifier refers to.
 */
public final class Ids {

    private Ids() {
    }

    public static String concept(String workspaceId, String name) {
        return "c-" + slug(name) + "-" + digest(workspaceId + "|" + name);
    }

    public static String claim(String workspaceId, String conceptId, String proposition) {
        return "cl-" + digest(workspaceId + "|" + conceptId + "|" + proposition);
    }

    public static String source(String workspaceId, SourceKind kind, String locator) {
        return "s-" + slug(kind.name().toLowerCase(Locale.ROOT)) + "-" + digest(workspaceId + "|" + kind + "|" + locator);
    }

    /**
     * The identifier of the source a REFINEMENT rests on.
     *
     * <p><b>W51 §6 — THE IDENTITY OF A SOURCE IS NEVER ITS LOCATOR.</b> The
     * W50 evaluation measured that the refinement's source identifier was
     * derived from the locator, and that the locator of every imported
     * document is the constant "the whole document" — so every refinement
     * in a workspace derived the SAME identifier, and the second revision
     * overwrote the first revision's source record in place. Five claims
     * followed that record to a document they were not read from.
     *
     * <p>The identity of a refinement's source is therefore derived from
     * WHAT it is: the source it refines and the proposition it carries.
     * Two refinements of two different documents are two records, and two
     * refinements of the same document are two records as well.
     *
     * @param workspaceId the workspace
     * @param kind the kind of the source
     * @param refinedSourceId the source the refinement was read from
     * @param proposition the proposition the refinement carries
     * @return the identifier
     */
    public static String refinementSource(String workspaceId, SourceKind kind, String refinedSourceId,
                                          String proposition) {
        return "s-" + slug(kind.name().toLowerCase(Locale.ROOT)) + "-"
                + digest(workspaceId + "|" + kind + "|" + refinedSourceId + "|" + proposition);
    }

    /** Document links use workspace-bound endpoints, including corroboration added by validation. */
    public static String documentEvidence(String claimId, String sourceId) {
        return digest(claimId + "|evidence|" + sourceId);
    }

    /** A document can have one representation for each concept and level. */
    public static String documentRepresentation(String workspaceId, String conceptId,
                                                AbstractionLevel level, String sourceId) {
        return digest(workspaceId + "|representation|" + conceptId + "|" + level.name() + "|" + sourceId);
    }

    public static String evidence(String workspaceId, String claimId, String sourceId) {
        return "e-" + digest(workspaceId + "|" + claimId + "|" + sourceId);
    }

    public static String representation(String workspaceId, String conceptId,
                                        AbstractionLevel level, String statement) {
        return "r-" + digest(workspaceId + "|" + conceptId + "|" + level + "|" + statement);
    }

    /** The deterministic id of an asked question, keyed by its canonical form. */
    public static String askedQuestion(String workspaceId, String canonicalKey) {
        return slug("aq-" + workspaceId + "-" + canonicalKey);
    }

    public static String revision(String workspaceId, String targetId,
                                  RevisionKind kind, String summary) {
        return "rev-" + digest(workspaceId + "|" + targetId + "|" + kind + "|" + summary);
    }

    private static String slug(String raw) {
        if (raw == null || raw.isBlank()) {
            return "x";
        }
        StringBuilder sb = new StringBuilder();
        boolean lastDash = true;
        for (char ch : raw.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(ch)) {
                sb.append(ch);
                lastDash = false;
            } else if (!lastDash) {
                sb.append('-');
                lastDash = true;
            }
        }
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '-') {
            sb.setLength(sb.length() - 1);
        }
        if (sb.length() > 40) {
            sb.setLength(40);
        }
        return sb.length() == 0 ? "x" : sb.toString();
    }

    /** FNV-1a over the UTF-8 bytes, rendered as eight hex characters. */
    /**
     * A short, stable digest of a piece of text.
     *
     * <p>RECON-W41: used as the content hash of a source's excerpt, so that a
     * source can say WHICH material it was read from, and two readings of
     * the same material hash the same. Deterministic, no wall-clock, no
     * randomness.
     */
    public static String digest(String raw) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : raw.getBytes(StandardCharsets.UTF_8)) {
            hash ^= (b & 0xff);
            hash *= 0x100000001b3L;
        }
        return Long.toHexString(hash & 0xffffffffL);
    }
}
