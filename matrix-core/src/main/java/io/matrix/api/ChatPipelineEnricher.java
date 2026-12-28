package io.matrix.api;

import io.matrix.model.ModelRegistry;

import java.util.Map;

/** Report availability without running a demo or inferring a topic from sensor bits. */
public final class ChatPipelineEnricher {
    private final ModelRegistry registry;

    public ChatPipelineEnricher(ModelRegistry registry) {
        this.registry = registry;
    }

    /** Retain the existing API for callers that supply text and features. */
    public Map<String, Object> enrich(String userText, long[] inputBits, String response) {
        return Map.of("sentiment", ModelRegistry.UNKNOWN, "topic", ModelRegistry.UNKNOWN,
                "registryEvals", registry == null ? 0L : registry.totalEvaluations());
    }
}
