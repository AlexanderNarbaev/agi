package io.matrix.contract.bridge;

import java.util.Optional;
import java.util.Set;

/**
 * Reads a signed W53 sample for the offline recovery studies. The caller supplies the
 * expected peer and the local grant snapshot separately from the sample. A readable
 * message still needs live admission, budget, deduplication and semantic review.
 * No receiver, sink, counters or ledger are involved here.
 */
public final class TaskEnvelopeInspection {
    private final String peer;
    private final BridgeSigner verifier;
    private final Set<BridgeCapability> grants;
    private final int maxBytes;
    private final BridgePayloadCodec codec = new BridgePayloadCodec();

    public TaskEnvelopeInspection(String peer, BridgeSigner verifier, Set<BridgeCapability> grants,
                                  int maxBytes) {
        if (peer == null || peer.isBlank() || maxBytes <= 0) {
            throw new IllegalArgumentException("a peer and a positive message bound are required");
        }
        this.peer = peer;
        this.verifier = verifier;
        this.grants = grants == null ? Set.of() : Set.copyOf(grants);
        this.maxBytes = maxBytes;
    }

    public boolean granted(BridgeCapability kind) {
        return kind != null && kind.grantedBy(grants);
    }

    /** Requires the canonical form so trailing data and repeated JSON keys cannot be discarded. */
    public Optional<BridgePayload> read(BridgeEnvelope message, String requestId, BridgeCapability kind) {
        if (message == null || verifier == null
                || (kind != BridgeCapability.INFERENCE_REQUEST && kind != BridgeCapability.INFERENCE_RESPONSE)
                || !granted(kind) || message.kind() != kind
                || !BridgeProtocol.NAME.equals(message.protocol())
                || message.version() != BridgeProtocol.VERSION
                || !message.requestId().equals(requestId) || !peer.equals(message.senderId())
                || (long) message.payload().length() + message.requestId().length()
                    + message.sentAt().length() + message.senderId().length() > maxBytes
                || message.signature() == null || message.signature().length() > maxBytes
                || message.canonicalBytes().length > maxBytes || !message.verify(verifier)) {
            return Optional.empty();
        }
        try {
            BridgePayload decoded = codec.decode(message.payload());
            if (decoded.kind() != kind || !decoded.hasProvenance()
                    || !message.payload().equals(codec.encode(decoded))) {
                return Optional.empty();
            }
            return Optional.of(decoded);
        } catch (BridgeProtocolException invalid) {
            return Optional.empty();
        }
    }
}
