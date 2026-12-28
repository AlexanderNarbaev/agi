package io.matrix.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.agent.AgentBrainService;
import io.matrix.model.ModelRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SentimentBoundaryTest {
    @Test
    void neitherConstructionNorStartupGrantsQuality() {
        var reg = new ModelRegistry();
        var enrich = new ChatPipelineEnricher(reg);
        for (int phase = 0; phase < 2; phase++) {
            if (phase == 1) reg.init();
            for (int bit : List.of(0, 1)) {
                var meta = enrich.enrich("same message", new long[]{bit}, "same answer");
                assertThat(meta).containsEntry("sentiment", "unknown").containsKey("topic");
            }
        }
        assertThat(reg.totalEvaluations()).isEqualTo(4); // Only routing was evaluated.
    }

    @Test
    void ordinaryAndStreamingResponsesWithholdTheLabel() {
        var resource = new OpenAIChatResource();
        resource.brainService(new AgentBrainService());
        for (boolean streaming : List.of(false, true)) {
            var message = new ChatCompletionRequest.Message();
            message.role = "user";
            message.content = "Hello, how are you?";
            var request = new ChatCompletionRequest();
            request.model = "M.A.T.R.I.X.";
            request.stream = streaming;
            request.messages = List.of(message);
            try (var response = resource.chatCompletions(null, request)) {
                assertThat(response.getStatus()).isEqualTo(200);
                assertThat(response.getHeaderString("X-Matrix-Sentiment")).isEqualTo("unknown");
            }
        }
    }

    @Test
    void theArchivedTableIsExactlyOddParityAndRequiresAnExplicitDemo() throws Exception {
        var reg = new ModelRegistry();
        reg.init();
        String archive = "/distilled-models/sentiment-classifier.json";
        try (var in = getClass().getResourceAsStream(archive)) {
            assertThat(in).isNotNull();
            var model = new ObjectMapper().readTree(in);
            String table = model.path("tableHex").asText();
            assertThat(table).hasSize(1 << 16);
            assertThat(reg.names()).contains("parity-demo").doesNotContain(model.path("name").asText());
            long[] input = new long[1];
            for (int i = 0; i < table.length(); i++) {
                input[0] = i;
                int parity = Integer.bitCount(i) & 1;
                if (table.charAt(i) != '0' + parity || reg.eval("parity-demo", input)[0] != parity) {
                    throw new AssertionError("Parity mismatch at " + i);
                }
            }
        }
    }

    @Test
    void theRegistryDoesNotPublishAPredictionOrAllowAnAliasToAuthorizeIt() {
        var api = new ModelRegistryResource();
        api.registry = new ModelRegistry();
        api.registry.init();
        for (String name : List.of("sentiment-classifier", "sentiment-classifier/distilbert-sst2-coverage")) {
            try (var response = api.eval(name, Map.of("bits", 1))) {
                assertThat(response.getStatus()).isEqualTo(200);
                var data = (Map<?, ?>) response.getEntity();
                assertThat(data.get("output")).isEqualTo("unknown");
                assertThat(data.get("reason")).isEqualTo("independent_validation_required");
            }
            assertThatThrownBy(() -> api.registry.eval(name, new long[]{1}))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> api.registry.register(new ModelRegistry.Entry(
                    name, "unreviewed", api.registry.get("topic-router").bir(), "candidate")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(api.registry.totalEvaluations()).isZero();
        try (var response = api.eval("parity-demo", Map.of("bits", 1))) {
            var data = (Map<?, ?>) response.getEntity();
            assertThat(data.get("mode")).isEqualTo("demonstration");
            assertThat(data.get("output")).isEqualTo(1L);
        }
    }
}
