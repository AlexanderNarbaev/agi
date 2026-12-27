package io.matrix.api.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.api.brain.BrainCycle;
import io.matrix.api.brain.ExplainTrace;
import io.matrix.contract.Correlation;
import io.matrix.contract.Provenance;
import io.matrix.contract.bridge.BridgeCapability;
import io.matrix.contract.bridge.BridgeEnvelope;
import io.matrix.contract.bridge.BridgeEnvelopeCodec;
import io.matrix.contract.bridge.BridgePayload;
import io.matrix.contract.bridge.BridgePayloadCodec;
import io.matrix.contract.bridge.HmacBridgeSigner;
import io.matrix.contract.bridge.BridgeProtocol;
import io.matrix.contract.bridge.CognitiveTaskRequest;
import io.matrix.contract.bridge.CognitiveTaskResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** In-process delivery against a disposable inbox, with no network or production brain. */
class TaskBridgeReleaseTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    /** The shared secret of the tests. */
    private static final byte[] SECRET =
            "the-bridge-secret-of-the-tests".getBytes(StandardCharsets.UTF_8);

    /** The instant the fixtures claim. */
    private static final String NOW = "2026-11-09T12:00:00Z";

    @TempDir
    Path directory;

    /** A request for the bounded cognitive inference. */
    private static CognitiveTaskRequest request(String requestId, String input) {
        return new CognitiveTaskRequest(
                BridgeProtocol.VERSION,
                "tsk-" + requestId,
                requestId,
                new Correlation("corr-" + requestId, "ep-parent", "ep-" + requestId, requestId),
                "ep-parent",
                "chain-a-epistemic-core",
                CognitiveCapability.COGNITIVE_INFERENCE,
                CognitiveCapability.COGNITIVE_INFERENCE_VERSION,
                CognitiveTaskRequest.Kind.COGNITIVE_INFERENCE,
                input,
                Map.of(),
                List.of(),
                "cognitive-task-response/v1",
                CognitiveTaskRequest.DEFAULT_BUDGET_MILLIS,
                CognitiveTaskRequest.DEFAULT_DEADLINE_MILLIS,
                4096,
                CognitiveTaskRequest.MAX_REMOTE_HOPS,
                Provenance.of("chain-a", NOW),
                "hash-" + requestId + "-" + input,
                null);
    }

    /**
     * The signed envelope that carries a task request — the body the publisher sends and
     * the receiver reads.
     *
     * @param request the request
     * @return the encoded envelope
     */
    private static String envelopeOf(CognitiveTaskRequest request) {
        BridgePayloadCodec payloadCodec = new BridgePayloadCodec();
        BridgeEnvelope unsigned = new BridgeEnvelope(BridgeProtocol.NAME,
                BridgeProtocol.VERSION, request.requestId(), NOW, "chain-a-epistemic-core",
                BridgeCapability.INFERENCE_REQUEST,
                payloadCodec.encode(BridgePayload.ofTaskRequest(request,
                        Provenance.of("chain-a", NOW))), null);
        BridgeEnvelope signed = unsigned.withSignature(
                unsigned.sign(new HmacBridgeSigner(SECRET)));
        return new BridgeEnvelopeCodec().encode(signed);
    }

    /** A brain that counts how many times it was asked to think. */
    private static final class CountingBrain implements BrainCycle {

        private final AtomicInteger calls = new AtomicInteger();

        private Runnable onStart = () -> {};

        @Override
        public CycleResult cycle(String input, String context, String model) {
            calls.incrementAndGet();
            onStart.run();
            return new CycleResult("the answer to " + input, 0.75, 5L, true,
                    List.of("BIR", "HDC"));
        }

        @Override
        public ExplainTrace buildExplain(String explainId) {
            return null;
        }
    }

    private static CognitiveTaskResponse response(JsonNode root) {
        BridgeEnvelope signed = new BridgeEnvelopeCodec().decode(root.path("response").toString());
        assertThat(signed.verify(SECRET)).isTrue();
        return new BridgePayloadCodec().decode(signed.payload()).taskResponse();
    }

    @Test
    void conflictingOrUnauthenticatedDeliveryCannotReadTheStoredAnswer() throws Exception {
        try (RemoteTaskStore store = new RemoteTaskStore(directory.resolve("tasks.sqlite"))) {
            CountingBrain brain = new CountingBrain();
            TaskBridge bridge = new TaskBridge(store, CognitiveCapability.standard(brain),
                    SECRET, () -> NOW);
            String body = envelopeOf(request("req-1", "original"));
            JsonNode first = JSON.readTree(bridge.answer(body));
            assertThat(first.has("report")).isTrue();
            assertThat(response(first).result()).isEqualTo("the answer to original");

            JsonNode conflict = JSON.readTree(bridge.answer(envelopeOf(request("req-1", "other"))));
            assertThat(conflict.path("status").asText()).isEqualTo("REFUSED");
            assertThat(conflict.has("response")).isFalse();
            assertThat(conflict.has("report")).isFalse();

            BridgeEnvelopeCodec codec = new BridgeEnvelopeCodec();
            BridgeEnvelope unsigned = codec.decode(body).withSignature(null);
            JsonNode unverified = JSON.readTree(bridge.answer(codec.encode(unsigned)));
            assertThat(unverified.has("response")).isFalse();
            assertThat(unverified.has("report")).isFalse();

            JsonNode replay = JSON.readTree(bridge.answer(body));
            assertThat(response(replay)).isEqualTo(response(first));
            assertThat(replay.has("report")).isTrue();
            assertThat(brain.calls.get()).isEqualTo(1);
        }
    }

    @Test
    void onlyAnAcceptedRowCanBeClaimedOnce() throws Exception {
        try (RemoteTaskStore store = new RemoteTaskStore(directory.resolve("tasks.sqlite"))) {
            store.admit(request("req-2", "early"), "digest-2", NOW);
            store.cancel("req-2", NOW);
            assertThrows(SQLException.class, () -> store.markRunning("req-2", NOW));
            assertThrows(SQLException.class,
                    () -> store.markCompleted("req-2", "{}", null, false, NOW));
            assertThat(store.find("req-2").orElseThrow().state())
                    .isEqualTo(RemoteTaskStore.State.CANCELLED);
            store.admit(request("req-3", "live"), "digest-3", NOW);
            store.markRunning("req-3", NOW);
            assertThrows(SQLException.class, () -> store.markRunning("req-3", NOW));
            assertThat(store.find("req-3").orElseThrow().state())
                    .isEqualTo(RemoteTaskStore.State.RUNNING);
        }
    }

    @Test
    void cancellationDuringExecutionPreservesLocalAnswerAndReleasesOnlyStatus() throws Exception {
        String body = envelopeOf(request("req-4", "withdrawn"));
        CountingBrain brain = new CountingBrain();
        Path path = directory.resolve("tasks.sqlite");
        try (RemoteTaskStore store = new RemoteTaskStore(path)) {
            brain.onStart = () -> {
                try {
                    assertThat(store.cancel("req-4", NOW)).contains(RemoteTaskStore.State.RUNNING);
                } catch (SQLException e) {
                    throw new AssertionError(e);
                }
            };
            TaskBridge bridge = new TaskBridge(store, CognitiveCapability.standard(brain),
                    SECRET, () -> NOW);
            JsonNode first = JSON.readTree(bridge.answer(body));
            assertCancelled(first);
            RemoteTaskStore.Row row = store.find("req-4").orElseThrow();
            assertThat(row.state()).isEqualTo(RemoteTaskStore.State.CANCELLED);
            CognitiveTaskResponse local = JSON.readValue(row.resultJson(), CognitiveTaskResponse.class);
            assertThat(local.status()).isEqualTo(CognitiveTaskResponse.Status.CANCELLED);
            assertThat(local.result()).isEqualTo("the answer to withdrawn");
            assertThat(row.effectCommitted()).isFalse();
        }
        try (RemoteTaskStore store = new RemoteTaskStore(path)) {
            TaskBridge reopened = new TaskBridge(store, CognitiveCapability.standard(brain),
                    SECRET, () -> NOW);
            JsonNode replay = JSON.readTree(reopened.answer(body));
            assertThat(replay.path("status").asText()).isEqualTo("REFUSED");
            assertCancelled(replay);
            assertThat(brain.calls.get()).isEqualTo(1);
        }
    }

    @Test
    void cancelledLegacyRowWithCompletedJsonCanOnlyReturnCancellation() throws Exception {
        CognitiveTaskRequest request = request("req-5", "legacy");
        String body = envelopeOf(request);
        CountingBrain brain = new CountingBrain();
        String cached;
        try (RemoteTaskStore first = new RemoteTaskStore(directory.resolve("first.sqlite"))) {
            TaskBridge bridge = new TaskBridge(first, CognitiveCapability.standard(brain),
                    SECRET, () -> NOW);
            bridge.answer(body);
            cached = first.find(request.requestId()).orElseThrow().resultJson();
            assertThat(JSON.readTree(cached).path("status").asText()).isEqualTo("COMPLETED");
        }
        try (RemoteTaskStore legacy = new RemoteTaskStore(directory.resolve("legacy.sqlite"))) {
            legacy.admit(request, new BridgeEnvelopeCodec().decode(body).payloadDigest(), NOW);
            legacy.markRunning(request.requestId(), NOW);
            legacy.markTerminal(request.requestId(), RemoteTaskStore.State.CANCELLED,
                    "withdrawn", cached, NOW);
            TaskBridge bridge = new TaskBridge(legacy, CognitiveCapability.standard(brain),
                    SECRET, () -> NOW);
            assertCancelled(JSON.readTree(bridge.answer(body)));
            assertThat(brain.calls.get()).isEqualTo(1);
        }
    }

    private static void assertCancelled(JsonNode answer) {
        CognitiveTaskResponse status = response(answer);
        assertThat(status.status()).isEqualTo(CognitiveTaskResponse.Status.CANCELLED);
        assertThat(status.result()).isNull();
        assertThat(status.confidence()).isNull();
        assertThat(status.trace()).isEmpty();
        assertThat(answer.has("report")).isFalse();
    }
}
