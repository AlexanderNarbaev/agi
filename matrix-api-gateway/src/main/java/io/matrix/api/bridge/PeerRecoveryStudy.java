package io.matrix.api.bridge;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.contract.bridge.BridgeCapability;
import io.matrix.contract.bridge.BridgeEnvelope;
import io.matrix.contract.bridge.BridgePayload;
import io.matrix.contract.bridge.BridgeProtocol;
import io.matrix.contract.bridge.CognitiveTaskRequest;
import io.matrix.contract.bridge.CognitiveTaskResponse;
import io.matrix.contract.bridge.TaskEnvelopeInspection;

import java.util.Objects;

/**
 * E3 design study over a caller-supplied inbox snapshot. It neither retains messages
 * nor dispatches them. Only the hypothetical retention arm can consult a saved request.
 * A positive result means a candidate for a fresh gate, never permission to execute.
 */
public final class PeerRecoveryStudy {
    private static final ObjectMapper RESPONSES = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);

    private PeerRecoveryStudy() {
    }

    public enum Mode {
        DIGEST_ONLY, HYPOTHETICAL_RETAINED_REQUEST, REPORT_LOSS
    }

    public enum Finding {
        KEEP_TERMINAL, DIGEST_CANNOT_RECONSTRUCT, REPORT_UNFINISHED_FAILURE,
        UNKNOWN_EFFECT, WITHDRAWN, NO_CURRENT_GRANT, INVALID_MESSAGE, IDENTITY_CONFLICT,
        UNSUPPORTED, OUT_OF_BUDGET, REQUIRES_FRESH_ADMISSION,
        DUPLICATE_IN_PROGRESS, REPLAY_STATUS_ONLY, REPLAY_RESULT_CANDIDATE, INCONSISTENT_ROW
    }

    /** The withdrawal flag lives outside Row in the current inbox. Elapsed time is an input. */
    public record Snapshot(RemoteTaskStore.Row row, boolean withdrawalRecorded, long elapsedMillis) {
        public Snapshot {
            Objects.requireNonNull(row);
            Objects.requireNonNull(row.state());
            if (elapsedMillis < 0) {
                throw new IllegalArgumentException("negative time since issue");
            }
        }
    }

    public static Finding afterRestart(Mode mode, Snapshot snapshot,
                                       TaskEnvelopeInspection policy, BridgeEnvelope retained) {
        Objects.requireNonNull(mode);
        RemoteTaskStore.Row row = snapshot.row();
        if (row.state().terminal()) {
            return Finding.KEEP_TERMINAL;
        }
        if (mode == Mode.DIGEST_ONLY) {
            return Finding.DIGEST_CANNOT_RECONSTRUCT;
        }
        if (mode == Mode.REPORT_LOSS) {
            return Finding.REPORT_UNFINISHED_FAILURE;
        }
        // markRunning precedes the call. A crash can hide its effect before markCompleted.
        if (row.state() == RemoteTaskStore.State.RUNNING || row.effectCommitted()) {
            return Finding.UNKNOWN_EFFECT;
        }
        if (snapshot.withdrawalRecorded()) {
            return Finding.WITHDRAWN;
        }
        if (row.resultJson() != null || row.traceReference() != null || row.refusalReason() != null) {
            return Finding.INCONSISTENT_ROW;
        }
        return inspect(snapshot, policy, retained, false);
    }

    /** An incoming duplicate can retrieve a disposition, never trigger a fresh attempt. */
    public static Finding duplicate(Snapshot snapshot, TaskEnvelopeInspection policy,
                                    BridgeEnvelope delivery) {
        return inspect(snapshot, policy, delivery, true);
    }

    private static Finding inspect(Snapshot snapshot, TaskEnvelopeInspection policy,
                                   BridgeEnvelope message, boolean duplicate) {
        RemoteTaskStore.Row row = snapshot.row();
        if (policy == null || !policy.granted(BridgeCapability.INFERENCE_REQUEST)) {
            return Finding.NO_CURRENT_GRANT;
        }
        BridgePayload payload = policy.read(message, row.requestId(), BridgeCapability.INFERENCE_REQUEST)
                .orElse(null);
        if (payload == null) {
            return Finding.INVALID_MESSAGE;
        }
        CognitiveTaskRequest request = payload.taskRequest();
        if (request.protocolVersion() != BridgeProtocol.VERSION
                || !request.senderId().equals(message.senderId())
                || !request.provenance().equals(payload.provenance())
                || request.payloadHash() == null || request.payloadHash().isBlank()
                || !request.requestId().equals(request.correlation().idempotencyKey())) {
            return Finding.INVALID_MESSAGE;
        }
        // W53's payloadHash can be derived from the id. Compare the full wire digest too.
        if (!request.requestId().equals(row.requestId()) || !request.taskId().equals(row.taskId())
                || !request.payloadHash().equals(row.payloadHash())
                || !message.payloadDigest().equals(row.payloadDigest())
                || !request.requiredCapability().equals(row.capabilityId())
                || !Objects.equals(request.capabilityVersion(), row.capabilityVersion())) {
            return Finding.IDENTITY_CONFLICT;
        }
        if (duplicate && !row.state().terminal()) {
            return row.effectCommitted() || row.resultJson() != null
                    ? Finding.INCONSISTENT_ROW : Finding.DUPLICATE_IN_PROGRESS;
        }
        if (duplicate && row.state() != RemoteTaskStore.State.COMPLETED) {
            // Cancellation can retain the execution's JSON. Never replay it as a success.
            return Finding.REPLAY_STATUS_ONLY;
        }
        if (!CognitiveCapability.COGNITIVE_INFERENCE.equals(request.requiredCapability())
                || !CognitiveCapability.COGNITIVE_INFERENCE_VERSION.equals(request.capabilityVersion())
                || !"cognitive-task-response/v1".equals(request.outputContract())) {
            return Finding.UNSUPPORTED;
        }
        if (!request.withinPayloadLimit()) {
            return Finding.OUT_OF_BUDGET;
        }
        if (duplicate) {
            return inspectCompletion(row, request);
        }
        if (snapshot.elapsedMillis() >= request.deadlineMillis()) {
            return Finding.OUT_OF_BUDGET;
        }
        return Finding.REQUIRES_FRESH_ADMISSION;
    }

    private static Finding inspectCompletion(RemoteTaskStore.Row row, CognitiveTaskRequest request) {
        if (row.resultJson() == null || row.resultJson().isBlank()) {
            return Finding.INCONSISTENT_ROW;
        }
        try {
            CognitiveTaskResponse response = RESPONSES.treeToValue(
                    RESPONSES.readTree(row.resultJson()), CognitiveTaskResponse.class);
            if (response == null || !response.answers(request)
                    || response.status() != CognitiveTaskResponse.Status.COMPLETED
                    || response.result() == null || response.result().isBlank()
                    || !response.correlation().equals(request.correlation())
                    || !response.capabilityId().equals(row.capabilityId())
                    || !Objects.equals(response.capabilityVersion(), row.capabilityVersion())
                    || !Objects.equals(response.traceReference(), row.traceReference())
                    || !"chain-b-brain-runtime".equals(response.responderId())
                    || !"chain-b".equals(response.provenance().origin())
                    || response.provenance().recordedAt() == null
                    || response.provenance().recordedAt().isBlank()) {
                return Finding.INCONSISTENT_ROW;
            }
            return Finding.REPLAY_RESULT_CANDIDATE;
        } catch (JsonProcessingException | IllegalArgumentException malformed) {
            return Finding.INCONSISTENT_ROW;
        }
    }
}
