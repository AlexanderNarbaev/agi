package io.matrix.api.bridge;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.api.bridge.PeerRecoveryStudy.Finding;
import io.matrix.api.bridge.PeerRecoveryStudy.Mode;
import io.matrix.api.bridge.PeerRecoveryStudy.Snapshot;
import io.matrix.api.bridge.RemoteTaskStore.State;
import io.matrix.contract.Correlation;
import io.matrix.contract.Provenance;
import io.matrix.contract.bridge.BridgeCapability;
import io.matrix.contract.bridge.BridgeEnvelope;
import io.matrix.contract.bridge.BridgePayload;
import io.matrix.contract.bridge.BridgePayloadCodec;
import io.matrix.contract.bridge.BridgeProtocol;
import io.matrix.contract.bridge.CognitiveTaskRequest;
import io.matrix.contract.bridge.CognitiveTaskResponse;
import io.matrix.contract.bridge.HmacBridgeSigner;
import io.matrix.contract.bridge.TaskEnvelopeInspection;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.matrix.api.bridge.PeerRecoveryStudy.afterRestart;
import static io.matrix.api.bridge.PeerRecoveryStudy.duplicate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PeerRecoveryStudyTest {
    private static final String AT = "2026-12-27T10:00:00Z";
    private static final String SENDER = "chain-a-epistemic-core";
    private static final HmacBridgeSigner SIGNER = new HmacBridgeSigner("synthetic study key");
    private static final TaskEnvelopeInspection POLICY = new TaskEnvelopeInspection(
            SENDER, SIGNER, Set.of(BridgeCapability.INFERENCE_REQUEST), 4096);
    private static final Mode RETENTION = Mode.HYPOTHETICAL_RETAINED_REQUEST;
    private static final CognitiveTaskRequest REQUEST = request("lamp", "v1");
    private static final BridgeEnvelope SAVED = signed(REQUEST);

    @Test
    void onlyHypotheticalRetentionCanProposeFreshAdmissionAndNeverFromADigest() {
        Snapshot beforeStart = snapshot(State.ACCEPTED, null, false);
        assertEquals(Finding.DIGEST_CANNOT_RECONSTRUCT,
                afterRestart(Mode.DIGEST_ONLY, beforeStart, POLICY, SAVED));
        assertEquals(Finding.REPORT_UNFINISHED_FAILURE,
                afterRestart(Mode.REPORT_LOSS, beforeStart, POLICY, SAVED));
        assertEquals(Finding.INVALID_MESSAGE, afterRestart(RETENTION, beforeStart, POLICY, null));
        assertEquals(Finding.REQUIRES_FRESH_ADMISSION, afterRestart(RETENTION, beforeStart, POLICY, SAVED));
        assertEquals(Finding.DUPLICATE_IN_PROGRESS, duplicate(beforeStart, POLICY, SAVED));
    }

    @Test
    void aMissingCommitFlagCannotClearTheCrashWindow() {
        for (boolean flag : List.of(false, true)) {
            Snapshot running = snapshot(State.RUNNING, null, flag);
            assertEquals(Finding.UNKNOWN_EFFECT, afterRestart(RETENTION, running, POLICY, SAVED));
        }
        assertEquals(Finding.UNKNOWN_EFFECT, afterRestart(RETENTION,
                snapshot(State.ACCEPTED, null, true), POLICY, SAVED));
        assertEquals(Finding.INCONSISTENT_ROW, afterRestart(RETENTION,
                snapshot(State.ACCEPTED, "unexpected result", false), POLICY, SAVED));
        for (State state : State.values()) {
            if (state.terminal()) {
                for (Mode mode : Mode.values()) {
                    assertEquals(Finding.KEEP_TERMINAL,
                            afterRestart(mode, snapshot(state, null, false), null, null));
                }
            }
        }
    }

    @Test
    void identicalIdsAndClaimedHashesCannotHideAChangedInput() {
        Snapshot beforeStart = snapshot(State.ACCEPTED, null, false);
        BridgeEnvelope changed = signed(request("door", "v1"));
        assertEquals(Finding.IDENTITY_CONFLICT, afterRestart(RETENTION, beforeStart, POLICY, changed));
        assertEquals(Finding.IDENTITY_CONFLICT, duplicate(beforeStart, POLICY, changed));
        assertEquals(Finding.INVALID_MESSAGE, duplicate(beforeStart, POLICY, SAVED.withSignature("00")));
        var revoked = new TaskEnvelopeInspection(SENDER, SIGNER,
                Set.of(BridgeCapability.INFERENCE_CANCEL), 4096);
        assertEquals(Finding.NO_CURRENT_GRANT, afterRestart(RETENTION, beforeStart, revoked, SAVED));
        assertEquals(Finding.NO_CURRENT_GRANT, duplicate(beforeStart, revoked, SAVED));
    }

    @Test
    void currentWithdrawalDeadlineVersionAndUtf8BudgetConstrainTheProposal() {
        var row = snapshot(State.ACCEPTED, null, false).row();
        assertEquals(Finding.WITHDRAWN, afterRestart(RETENTION, new Snapshot(row, true, 0), POLICY, SAVED));
        assertEquals(Finding.OUT_OF_BUDGET, afterRestart(RETENTION,
                new Snapshot(row, false, REQUEST.deadlineMillis()), POLICY, SAVED));
        assertThrows(IllegalArgumentException.class, () -> new Snapshot(row, false, -1));
        CognitiveTaskRequest different = request("lamp", "v2");
        assertEquals(Finding.UNSUPPORTED, afterRestart(RETENTION,
                snapshot(different, State.ACCEPTED, null, false), POLICY, signed(different)));
        CognitiveTaskRequest tooLarge = request("лампа", "v1");
        assertEquals(Finding.OUT_OF_BUDGET, afterRestart(RETENTION,
                snapshot(tooLarge, State.ACCEPTED, null, false), POLICY, signed(tooLarge)));
    }

    @Test
    void replayNeedsAnIntactBoundCompletionAndCancellationOverridesStoredJson() throws Exception {
        var result = new CognitiveTaskResponse(REQUEST.taskId(), REQUEST.requestId(),
                REQUEST.correlation(), REQUEST.payloadHash(), "chain-b-brain-runtime",
                REQUEST.requiredCapability(), REQUEST.capabilityVersion(),
                CognitiveTaskResponse.Status.COMPLETED, "lit", null, null, List.of(), null, null,
                List.of(), List.of(), List.of(), List.of(), Provenance.of("chain-b", AT),
                "test fixture", 2L, "trace", null, AT);
        String json = new ObjectMapper().writeValueAsString(result);
        assertEquals(Finding.REPLAY_RESULT_CANDIDATE,
                duplicate(snapshot(State.COMPLETED, json, true), POLICY, SAVED));
        assertEquals(Finding.REPLAY_STATUS_ONLY,
                duplicate(snapshot(State.CANCELLED, json, false), POLICY, SAVED));
        assertEquals(Finding.REPLAY_STATUS_ONLY,
                duplicate(snapshot(State.FAILED, null, false), POLICY, SAVED));
        for (String damaged : List.of("{", "null", json + "{}", json.replace("hash-req", "wrong"))) {
            assertEquals(Finding.INCONSISTENT_ROW,
                    duplicate(snapshot(State.COMPLETED, damaged, false), POLICY, SAVED));
        }
    }

    private static CognitiveTaskRequest request(String text, String version) {
        return new CognitiveTaskRequest(BridgeProtocol.VERSION, "task", "req",
                new Correlation("corr", "parent", "episode", "req"), "parent", SENDER,
                CognitiveCapability.COGNITIVE_INFERENCE, version,
                CognitiveTaskRequest.Kind.COGNITIVE_INFERENCE, text, Map.of(), List.of(),
                "cognitive-task-response/v1", 10, 20, 5, 1, Provenance.of(SENDER, AT),
                "hash-req", null);
    }

    private static BridgeEnvelope signed(CognitiveTaskRequest request) {
        String body = new BridgePayloadCodec().encode(BridgePayload.ofTaskRequest(request,
                request.provenance()));
        BridgeEnvelope message = new BridgeEnvelope(BridgeProtocol.NAME, BridgeProtocol.VERSION,
                request.requestId(), AT, SENDER, BridgeCapability.INFERENCE_REQUEST, body, null);
        return message.withSignature(message.sign(SIGNER));
    }

    private static Snapshot snapshot(State state, String result, boolean flag) {
        return snapshot(REQUEST, state, result, flag);
    }

    private static Snapshot snapshot(CognitiveTaskRequest request, State state, String result, boolean flag) {
        var row = new RemoteTaskStore.Row(request.requestId(), request.taskId(), signed(request).payloadDigest(),
                request.payloadHash(), request.requiredCapability(), request.capabilityVersion(), state,
                result, state == State.COMPLETED ? "trace" : null, null, flag, AT, AT, null);
        return new Snapshot(row, false, 0);
    }
}
