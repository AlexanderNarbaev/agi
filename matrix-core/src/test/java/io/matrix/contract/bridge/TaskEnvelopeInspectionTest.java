package io.matrix.contract.bridge;

import io.matrix.contract.Correlation;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static io.matrix.contract.bridge.BridgeCapability.INFERENCE_REQUEST;
import static io.matrix.contract.bridge.BridgeCapability.INFERENCE_RESPONSE;
import static io.matrix.contract.bridge.BridgeTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class TaskEnvelopeInspectionTest {
    private static final BridgeSigner SIGNER = new HmacBridgeSigner(SECRET);
    private static final TaskEnvelopeInspection POLICY = new TaskEnvelopeInspection(
            SENDER_ID, SIGNER, Set.of(INFERENCE_RESPONSE), BridgeBudget.DEFAULT_MAX_MESSAGE_BYTES);

    private static BridgeEnvelope sample() {
        CognitiveTaskResponse answer = new CognitiveTaskResponse(
                "task", REQUEST_ID, Correlation.ofRequest("correlation"), "hash", SENDER_ID,
                "brain.cognitive-inference", "v1", CognitiveTaskResponse.Status.IN_PROGRESS,
                null, null, null, List.of(), null, null, List.of(), List.of(), List.of(),
                List.of(), provenance(), "in progress", null, null, "busy", SENT_AT);
        return signedEnvelope(envelope(BridgePayload.ofTaskResponse(answer, provenance()), REQUEST_ID));
    }

    @Test
    void readsOnlyTheNamedSignedSampleWithCurrentRights() {
        BridgeEnvelope sample = sample();
        assertEquals(CognitiveTaskResponse.Status.IN_PROGRESS,
                POLICY.read(sample, REQUEST_ID, INFERENCE_RESPONSE).orElseThrow().taskResponse().status());
        assertTrue(POLICY.read(sample, "other", INFERENCE_RESPONSE).isEmpty());
        assertTrue(POLICY.read(sample, REQUEST_ID, INFERENCE_REQUEST).isEmpty());
        assertTrue(POLICY.read(sample.withSignature(sample.sign(OTHER_SECRET)),
                REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
        assertTrue(POLICY.read(signedCancellation(), REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
        assertTrue(new TaskEnvelopeInspection("other", SIGNER, Set.of(INFERENCE_RESPONSE), 4096)
                .read(sample, REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
        assertTrue(new TaskEnvelopeInspection(SENDER_ID, null, Set.of(INFERENCE_RESPONSE), 4096)
                .read(sample, REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
        EnumSet<BridgeCapability> mutable = EnumSet.noneOf(BridgeCapability.class);
        var revoked = new TaskEnvelopeInspection(SENDER_ID, SIGNER, mutable, 4096);
        mutable.add(INFERENCE_RESPONSE);
        assertTrue(revoked.read(sample, REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
    }

    @Test
    void rejectsMalformedOrNonCanonicalSignedDocumentsAndEnforcesTheByteBound() {
        BridgeEnvelope valid = sample();
        for (String body : List.of("{", valid.payload() + "{}", valid.payload() + " ",
                new BridgePayloadCodec().encode(payload()))) {
            BridgeEnvelope changed = signedEnvelope(new BridgeEnvelope(BridgeProtocol.NAME,
                    BridgeProtocol.VERSION, REQUEST_ID, SENT_AT, SENDER_ID, INFERENCE_RESPONSE, body, null));
            assertTrue(POLICY.read(changed, REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
        }
        int size = valid.canonicalBytes().length;
        assertTrue(new TaskEnvelopeInspection(SENDER_ID, SIGNER, Set.of(INFERENCE_RESPONSE), size)
                .read(valid, REQUEST_ID, INFERENCE_RESPONSE).isPresent());
        assertTrue(new TaskEnvelopeInspection(SENDER_ID, SIGNER, Set.of(INFERENCE_RESPONSE), size - 1)
                .read(valid, REQUEST_ID, INFERENCE_RESPONSE).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> new TaskEnvelopeInspection(SENDER_ID, SIGNER, Set.of(INFERENCE_RESPONSE), 0));
    }
}
