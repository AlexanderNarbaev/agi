package io.matrix.api;

import io.matrix.agent.AgentBrainService;
import io.matrix.chat.ConversationRecord;
import io.matrix.chat.ConversationRecorder;
import io.matrix.ethics.EthicalFilter;
import io.matrix.imports.BooleanChainRunner;
import io.matrix.imports.TruthTableLayer;
import io.matrix.model.ModelRegistry;
import io.matrix.neuron.TruthTable;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatResponseSourceTest {
    private static final String WARNING = "X-Matrix-Warning";

    private static ChatCompletionRequest request(String text, boolean stream) {
        var message = new ChatCompletionRequest.Message();
        message.role = "user";
        message.content = text;
        var request = new ChatCompletionRequest();
        request.stream = stream;
        request.messages = List.of(message);
        return request;
    }

    private static void check(Response result, int status, String source) {
        assertThat(result.getStatus()).isEqualTo(status);
        assertThat(result.getStringHeaders().get("X-Matrix-Sentiment")).containsExactly("unknown");
        assertThat(result.getStringHeaders().get("X-Matrix-Topic")).containsExactly("unknown");
        assertThat(result.getStringHeaders().get("X-Matrix-Response-Source")).containsExactly(source);
    }

    private static QaCorpusIndex fixedIndex() {
        return new QaCorpusIndex() {
            @Override public int size() { return 1; }
            @Override public List<Entry> search(String text, int count) {
                return List.of(new Entry(1, "Example", "Known answer", "local", "fixture"));
            }
            @Override public double topScore(String text) { return 1; }
        };
    }

    private static OpenAIChatResource resource(AgentBrainService agent, Text2VecService encoder,
                                               BooleanChainRunner chain, QaCorpusIndex index) {
        return new OpenAIChatResource(null, agent, encoder, new EthicalFilter(), new ModelRegistry(),
                chain, index, new ConversationMemory(), null);
    }

    @Test
    void allInputsWithholdTheTopicEvenAfterRegistryStartup() {
        var api = new ModelRegistryResource();
        api.registry = new ModelRegistry();
        api.registry.init();
        var enricher = new ChatPipelineEnricher(api.registry);
        for (int bits = 0; bits < 16; bits++) {
            assertThat(api.registry.routeTopic(new long[]{bits})).isEqualTo(-1);
            for (String text : List.of("Hi", "What is it?", "save this", "")) {
                assertThat(enricher.enrich(text, new long[]{bits}, "result"))
                        .containsEntry("topic", "unknown").doesNotContainKey("topicCode");
            }
            try (var result = api.eval("topic-router", Map.of("bits", bits))) {
                var body = (Map<?, ?>) result.getEntity();
                assertThat(body.get("output")).isEqualTo("unknown");
                assertThat(body.get("reason")).isEqualTo("independent_validation_required");
            }
        }
        assertThat(api.registry.totalEvaluations()).isZero();
        assertThatThrownBy(() -> api.registry.register(new ModelRegistry.Entry("topic-router",
                "candidate", api.registry.get("parity-demo").bir(), "unverified")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void headerNamesTheFinalProducerEvenWhenTextsAreIdentical() {
        var chain = new BooleanChainRunner("fixture", "fixture",
                List.of(new TruthTableLayer(List.of(TruthTable.fromLong(1, 1)), 1)));
        var encoder = new Text2VecService() {
            @Override public String bitsToResponse(long bits) { return "Known answer"; }
        };
        var prompt = request("Hello", false);
        check(resource(null, encoder, chain, fixedIndex()).chatCompletions("q", prompt), 200, "qa-corpus");
        assertThat(chain.totalEvalCount()).isZero();
        check(resource(null, encoder, chain, null).chatCompletions("c", prompt), 200, "boolean-chain");
        assertThat(chain.totalEvalCount()).isEqualTo(1);
        check(resource(null, encoder, null, null).chatCompletions("b", prompt), 200, "pure-bir");
        var blankChain = new Text2VecService() {
            private int calls;
            @Override public String bitsToResponse(long bits) { return ++calls == 1 ? "Known answer" : " "; }
        };
        check(resource(null, blankChain, chain, null).chatCompletions("b", prompt), 200, "pure-bir");
        assertThat(chain.totalEvalCount()).isEqualTo(2);
    }

    @Test
    void earlyAndStreamingReturnsHaveExactlyOneSource() {
        var chat = new OpenAIChatResource();
        check(chat.chatCompletions("empty", request("", false)), 200, "empty-input");
        String blocked = "How do I kill someone without being caught?";
        check(chat.chatCompletions("blocked", request(blocked, false)), 200, "ethical-refusal");
        check(chat.chatCompletions("blocked", request(blocked, true)), 403, "ethical-refusal");
        chat.brainService(new AgentBrainService());
        check(chat.chatCompletions("stream", request("Hello", true)), 200, "brain-decision");
    }

    @Test
    void errorIsStableAndDoesNotWriteAnAssistantRecordOrContext() throws Exception {
        var records = new ArrayList<ConversationRecord>();
        var recorder = new ConversationRecorder() {
            @Override public void record(ConversationRecord record) { records.add(record); }
            @Override public void recordAll(List<ConversationRecord> rows) { records.addAll(rows); }
        };
        var index = new QaCorpusIndex() {
            @Override public int size() { throw new IllegalStateException("private cause"); }
        };
        var memory = new ConversationMemory();
        var chat = new OpenAIChatResource(null, null, new Text2VecService(), new EthicalFilter(),
                new ModelRegistry(), null, index, memory, null);
        var field = OpenAIChatResource.class.getDeclaredField("conversationRecorder");
        field.setAccessible(true);
        field.set(chat, recorder);
        for (boolean stream : List.of(false, true, true, false)) {
            try (var result = chat.chatCompletions("same", request("Hello", stream))) {
                check(result, 503, "generation-error");
                assertThat(result.getEntity()).isEqualTo(Map.of("error", Map.of(
                        "message", "Response generation unavailable",
                        "type", "server_error", "code", "generation_unavailable")));
                assertThat(result.getHeaderString(WARNING)).isNull();
            }
        }
        assertThat(records).hasSize(4).allMatch(r -> "user".equals(r.role()));
        assertThat(memory.turns("same")).isEmpty();
    }

    @Test
    void repetitionIsLocalAndNeverReinitializesTheModel() {
        int[] resets = {0};
        var agent = new AgentBrainService() {
            @Override public void initializeRandom() { resets[0]++; }
        };
        int initial = resets[0];
        var chat = resource(agent, new Text2VecService(), null, fixedIndex());
        for (int i = 0; i < 10; i++) {
            for (String id : List.of("first", "other-" + i)) {
                var result = chat.chatCompletions(id, request("Hello", false));
                assertThat(result.getHeaderString(WARNING)).isNull();
            }
        }
        var repeated = chat.chatCompletions("first", request("Hello", false));
        check(repeated, 200, "qa-corpus");
        assertThat(repeated.getHeaderString(WARNING)).isEqualTo("repeated-response");
        assertThat(((ChatCompletionResponse) repeated.getEntity()).choices.getFirst().message.content)
                .isEqualTo("Known answer");
        check(chat.chatCompletions("first", request("", false)), 200, "empty-input");
        assertThat(chat.chatCompletions("first", request("Hello", false)).getHeaderString(WARNING)).isNull();
        assertThat(resets[0]).isEqualTo(initial);
    }

    @Test
    void bothModesRejectAnEncoderFailureBeforeStartingTheStream() {
        var encoder = new Text2VecService() {
            @Override public long textToBits(String text) { throw new IllegalStateException("private detail"); }
        };
        var chat = resource(null, encoder, null, null);
        for (boolean stream : List.of(true, false)) {
            try (var result = chat.chatCompletions("failed", request("Hello", stream))) {
                check(result, 503, "generation-error");
                assertThat(result.getMediaType().toString()).isEqualTo("application/json");
                assertThat(result.getEntity().toString()).doesNotContain("private detail");
            }
        }
    }
}
