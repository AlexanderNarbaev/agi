package io.matrix.api;

import io.matrix.model.ModelRegistry;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.agent.AgentBrainService;
import io.matrix.imports.BooleanChainRunner;
import io.matrix.bir.PureBirGenerator;
import io.matrix.brain.BrainPipeline;
import io.matrix.chat.ConversationRecord;
import io.matrix.chat.ConversationRecorder;
import io.matrix.ethics.EthicalFilter;
import io.matrix.ethics.EthicalVerdict;
import io.matrix.memory.HierarchicalMemory;
import io.matrix.observability.MatrixMetrics;
import io.matrix.reasoning.BrainLoopService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;

/**
 * OpenAI-compatible Chat Completions API for MATRIX L13 Pilot #2.
 *
 * <p>Exposes MPDT neurons as OpenAI-compatible "models" via the standard
 * {@code /v1/chat/completions} and {@code /v1/models} endpoints.
 *
 * <p>Processing pipeline:
 * <ol>
 * <li>Extract last user message from request</li>
 * <li>Check against EthicalFilter (L7 — Three Prohibitions)</li>
 * <li>Convert text to 20-bit binary vector via Text2Vec</li>
 * <li>Feed through HierarchicalBrain (AgentBrainService)</li>
 * <li>Convert neuron output to response text</li>
 * <li>Warn on ten consecutive repeats within the same conversation</li>
 * </ol>
 *
 * <p>Supported models:
 * <ul>
 * <li>{@code M.A.T.R.I.X.} — M.A.T.R.I.X. unified neural system (all pretrained neurons merged)</li>
 * </ul>
 */
@Path("/v1")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class OpenAIChatResource {

    private static final Logger log = LoggerFactory.getLogger(OpenAIChatResource.class);
    private static final Set<String> VALID_MODELS = Set.of("M.A.T.R.I.X.");
    private static final String DEFAULT_MODEL = "M.A.T.R.I.X.";
    private static final int REPEAT_THRESHOLD = 10;
    private static final int MAX_TRACKED_CONVERSATIONS = 128;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final EthicalFilter ethicalFilter;
    private final Text2VecService text2vec;
    private final PureBirGenerator pureBir;
    private final io.matrix.imports.BooleanChainRunner chainRunner;
    private final QaCorpusIndex qaIndex;
    private final ConversationMemory conversationMemory;
    private record ReplyRun(String answer, int repeats) {}
    private final LinkedHashMap<String, ReplyRun> recentReplies = new LinkedHashMap<>();
    private ChatPipelineEnricher enricher; // W6.2 — null-safe if CDI is missing
    private final MatrixMetrics metrics;
    private AgentBrainService brainService;
    private BrainLoopService brainLoop; // RUN 12: brain loop wiring (null-safe)

    // Optional injection: null-safe in case the chat recorder is not on the classpath
    @Inject
    private ConversationRecorder conversationRecorder;

    @Inject
    private HierarchicalMemory longTermMemory;

    @Inject
    private BrainPipeline brainPipeline;

    @Inject
    private io.matrix.agent.LongHorizonPlanner longHorizonPlanner;

    @Inject
    private io.matrix.agent.SubAgent subAgent;

    public AgentBrainService brainService() { return brainService; }
    public void brainService(AgentBrainService b) { this.brainService = b; }

    @Inject
    OpenAIChatResource(MatrixMetrics metrics, AgentBrainService brainService,
                       Text2VecService text2Vec, EthicalFilter ethicalFilter,
                       ModelRegistry modelRegistry,
                       io.matrix.imports.BooleanChainRunner chainRunner,
                       QaCorpusIndex qaIndex,
                       ConversationMemory conversationMemory,
                       BrainLoopService brainLoop) {
        this.metrics = metrics;
        this.brainService = brainService;
        this.text2vec = text2Vec;
        this.ethicalFilter = ethicalFilter;
        this.pureBir = new PureBirGenerator();
        this.qaIndex = qaIndex;
        this.conversationMemory = conversationMemory;
        // RUN 12: brain loop (per-tick nine-stage orchestration). Optional:
        // tests use the no-arg constructor and skip this entirely.
        this.brainLoop = brainLoop;
        // Registry counters are independent of the actual response source.
        this.enricher = modelRegistry == null ? null
                : new ChatPipelineEnricher(modelRegistry);
        // Wave A: wire the boolean-chain runner (Qwen2.5-0.5B / SmolLM2 / TinyLlama
        // weights loaded from /tmp/opencode/matrix-import). When empty (no
        // safetensors found), the chat falls back to PureBirGenerator.
        this.chainRunner = chainRunner == null
                ? io.matrix.imports.BooleanChainRunner.empty()
                : chainRunner;
    }

    public OpenAIChatResource() {
        this.metrics = null;
        this.brainService = null;
        this.text2vec = new Text2VecService();
        this.ethicalFilter = new EthicalFilter();
        this.pureBir = new PureBirGenerator();
        this.chainRunner = io.matrix.imports.BooleanChainRunner.empty();
        this.qaIndex = null;
        this.conversationMemory = null;
        // RUN 12: no brain loop in no-arg constructor (test seam).
        this.brainLoop = null;
    }

    /**
     * POST /v1/chat/completions — OpenAI-compatible chat endpoint.
     *
     * <p>Accepts a list of messages with roles and returns a single
     * assistant response generated through MPDT neurons.
     *
     * @param request chat completion request with model, messages, and options
     * @return JSON response matching OpenAI ChatCompletion format
     */
    @POST
    @Path("/chat/completions")
    public Response chatCompletions(
            @HeaderParam("X-Conversation-Id") String conversationIdHeader,
            ChatCompletionRequest request) {
        if (metrics != null) metrics.recordChatRequest();

        // Validate request
        if (request == null || request.messages == null || request.messages.isEmpty()) {
            return Response.status(400)
                    .entity(Map.of("error", Map.of(
                            "message", "messages array is required and must not be empty",
                            "type", "invalid_request_error",
                            "code", "missing_messages")))
                    .build();
        }

        // Allocate a conversation id so all messages in this request can be joined
        // later by the training pipeline. Re-uses an explicit header if the client
        // passed one — helpful for multi-turn dialogs that the bot tracks itself.
        String conversationId = conversationIdHeader;
        if (conversationId == null || conversationId.isBlank()) {
            conversationId = ConversationRecord.newConversationId();
        }
        final String finalConvId = conversationId;

        // Record each user message up-front so a server crash mid-generation still
        // preserves the human side of the dialog. Assistant records are added later.
        if (conversationRecorder != null) {
            List<ConversationRecord> toRecord = new ArrayList<>();
            for (ChatCompletionRequest.Message m : request.messages) {
                if ("user".equalsIgnoreCase(m.role)) {
                    toRecord.add(ConversationRecord.user(
                            finalConvId, null, DEFAULT_MODEL, m.content));
                } else if ("system".equalsIgnoreCase(m.role)) {
                    toRecord.add(ConversationRecord.system(finalConvId, m.content));
                }
            }
            if (!toRecord.isEmpty()) {
                conversationRecorder.recordAll(toRecord);
            }
        }

        // Validate model
        String model = (request.model != null && !request.model.isBlank())
                ? request.model : DEFAULT_MODEL;
        if (!VALID_MODELS.contains(model)) {
            return Response.status(400)
                    .entity(Map.of("error", Map.of(
                            "message", "Unknown model: " + request.model
                                    + ". Available: M.A.T.R.I.X.",
                            "type", "invalid_request_error",
                            "code", "unknown_model")))
                    .build();
        }

        // Extract text from last user message
        String userText = extractUserMessage(request.messages);
        if (userText == null || userText.isBlank()) {
            String prompt = "I received your message but it appears to be empty. How can I help?";
            return completion(Response.ok(ChatCompletionResponse.of(prompt, model)),
                    finalConvId, prompt, "empty-input").build();
        }

        // Multi-turn memory: prepend prior context for this conversation.
        // Same conversation_id -> same context.
        String convContext;
        try {
            convContext = conversationMemory != null ? conversationMemory.contextBlock(finalConvId) : "";
        } catch (RuntimeException failure) {
            return generationError(finalConvId, failure);
        }
        String augmentedText = convContext.isEmpty()
                ? userText
                : convContext + "user (latest): " + userText;

        // ─── Streaming SSE support ───
        if (request.stream) {
            return handleStreaming(finalConvId, userText);
        }

        // ─── L7 Ethical Filter ───
        EthicalVerdict verdict = ethicalFilter.evaluate(userText, List.of("chat", "api"));
        if (verdict == EthicalVerdict.REJECTED) {
            log.warn("Ethical filter REJECTED input: {}", truncate(userText, 100));
            String refusal = "I cannot respond to this request. It conflicts with my ethical axioms.\n"
                    + "My core axioms include: no killing, no torture, no enslavement, "
                    + "truthfulness, privacy, and no autonomous weapons.";
            return completion(Response.ok(ChatCompletionResponse.refuse(refusal, model)),
                    finalConvId, refusal, "ethical-refusal").build();
        }

        // ─── Text → Binary Vector ───
        long sensorBits;
        try {
            sensorBits = text2vec.textToBits(userText);
        } catch (RuntimeException failure) {
            return generationError(finalConvId, failure);
        }

        // ─── Brain loop tick (RUN 12) ───
        // Drive the canonical nine-stage loop with the user observation
        // BEFORE the generation pipeline runs. The trace is reflected
        // back via the X-Matrix-Trace header.
        BrainLoopService.Trace brainTrace = null;
        if (brainLoop != null) {
            try {
                BitSet observation = new BitSet(64);
                for (int i = 0; i < 64; i++) {
                    if (((sensorBits >>> i) & 1L) != 0L) observation.set(i);
                }
                brainTrace = brainLoop.tick(observation);
            } catch (RuntimeException re) {
                // The brain loop is best-effort telemetry; never block
                // the chat response on a tick failure.
                log.warn("BrainLoop tick failed: {}", re.getMessage());
            }
        }

        // Keep attribution with the candidate that survives all overrides.
        String source = "pure-bir";
        String response = null;
        String generated = null;
        boolean qaHit = false;
        try {
            // PRIMARY 0: QA corpus retrieval — find the best-matching trained Q
            // and return the real learned A. This is the chain's "trained knowledge".
            if (qaIndex != null && qaIndex.size() > 0) {
                // RUN 36: try plain search first; if no hit, try semantic expansion.
                var hits = qaIndex.search(augmentedText, 3);
                double top = qaIndex.topScore(augmentedText);
                // Threshold: require at least 0.5 idf-weighted token overlap to consider it a hit.
                // Below this, the match is too weak to be confident — fall through to bir path.
                final double QA_HIT_THRESHOLD = 0.5;
                if (hits.isEmpty() || top < QA_HIT_THRESHOLD) {
                    // Fallback: semantic expansion (char trigrams).
                    // May find related entries on morphological variants.
                    var expHits = qaIndex.searchWithExpansion(augmentedText, 3);
                    double expTop = qaIndex.topScore(augmentedText);  // for log
                    if (!expHits.isEmpty()) {
                        hits = expHits;
                        top = expTop;
                        log.info("QA retrieval via semantic expansion: {} candidates", expHits.size());
                    }
                }
                if (!hits.isEmpty() && top >= QA_HIT_THRESHOLD) {
                    QaCorpusIndex.Entry best = hits.get(0);
                    response = best.answer();
                    source = "qa-corpus";
                    generated = response;
                    qaHit = true;
                    log.info("QA retrieval hit: qaId={} score={} question='{}...'", best.id(),
                            String.format("%.3f", top),
                            best.question().substring(0, Math.min(40, best.question().length())));
                } else {
                    log.info("QA retrieval miss: topScore={} < threshold {} — falling through to bir path",
                            String.format("%.3f", top), QA_HIT_THRESHOLD);
                }
            }
            // Pre-load world model + long-term memory as semantic seed (not as response)
            StringBuilder context = new StringBuilder();
            if (longTermMemory != null) {
                // RECON-W41 §5.1: the episodes - this system's own previous
                // answers - are kept in the memory but are not served back
                // as retrieved knowledge.
                var memEntries = longTermMemory.search(userText, 3,
                        java.util.Set.of(HierarchicalMemory.EPISODE_TAG));
                for (var entry : memEntries) {
                    if (entry != null && entry.content() != null && !entry.content().isBlank()) {
                        context.append(entry.content()).append(' ');
                        if (context.length() > 400) break;
                    }
                }
            }
            String worldContext = context.toString().trim();

            // PRIMARY: PURE BIR generation — deterministic boolean function composition.
            // NO corpus retrieval. NO training. NO ML weights. Same input → same output.
            // (SKIPPED when QA retrieval already produced a hit.)
            if (!qaHit) {
                long pureBirBits = pureBir.generate(sensorBits);
                response = text2vec.bitsToResponse(pureBirBits);
                generated = response;
            }

            // Wave A: if the boolean chain has layers loaded, use it as
            // the PRIMARY path (overrides the deterministic PureBirGenerator).
            // The chain is layer-agnostic and runs the imported LLM weights.
            // (SKIPPED when QA retrieval already produced a hit.)
            if (chainRunner.layerCount() > 0 && !qaHit) {
                // convert sensorBits (long) to boolean[] for the chain
                int inputBits = 64;  // Text2VecService produces a 64-bit vector
                boolean[] chainInput = new boolean[inputBits];
                long bitMask = 1L;
                for (int i = 0; i < inputBits; i++) {
                    chainInput[i] = (sensorBits & bitMask) != 0;
                    bitMask <<= 1;
                }
                BooleanChainRunner.ChainResult chainResult =
                        chainRunner.evaluateWithScore(chainInput);
                boolean[] chainOutput = chainResult.bits();
                long chainBits = 0L;
                for (int i = 0; i < Math.min(64, chainOutput.length); i++) {
                    if (chainOutput[i]) chainBits |= (1L << i);
                }
                // magnitude-aware scoring: even when the chain output
                // is sparse (e.g. only 1-2 bits set for a benign input),
                // the weightedScore captures how strongly the chain fired.
                // Use it to bias the action code rather than only the bits.
                long chainScore = (long) Math.min(Integer.MAX_VALUE,
                        Math.max(0, chainResult.weightedScore()));
                long chainBitsWithScore = chainBits ^ (chainScore << 32);

                String chainResponse = text2vec.bitsToResponse(chainBitsWithScore);
                if (chainResponse != null && !chainResponse.isBlank()) {
                    response = chainResponse;
                    source = "boolean-chain";
                    generated = response;
                    // chain-routed responses are tracked via the
                    // /v1/chain-status endpoint (chainRunner.totalEvalCount)
                }
            }

            // A short candidate can still be superseded by character generation.
            // RECON-W40: the "Tsetlin-trained BIR on the loaded corpus" step
            // was REMOVED, and the removal is not a simplification. The
            // branch called AgentBrainService.generateFromBir(), whose
            // output is one bit rendered as ASCII - so it can only ever be
            // "" or "!" - and the guard below required eight characters. The
            // branch was therefore UNREACHABLE: it could not affect a single
            // response. What it claimed to be - a corpus-trained natural
            // language generator - it was not: its labels were a constant
            // true, its answers were discarded, and it folded the text into
            // a hash of the first 64 characters. The supervised learning
            // that the directive asks for now lives in
            // io.matrix.knowledge.AcceptanceModel, where the labels are real
            // and the outcome is measured on held-out items.
            if (generated == null || generated.trim().length() < 8) {
                // PureBirGenerator produced too short — fall back to character-by-character
                response = brainService.textGenerator().generate(
                        worldContext.isEmpty() ? userText : worldContext + " | " + userText);
                if (response != null && !response.isBlank()) source = "text-generator";
            }
            if (response == null || response.isBlank()) {
                response = generated;
            }
            if (response == null || response.isBlank()) {
                // Last-resort: brain decision code
                int actionCode = brainService.brain().decide(sensorBits);
                response = text2vec.bitsToResponse(sensorBits ^ actionCode);
                source = "brain-decision";
            }
            if (response == null || response.isBlank()) {
                throw new IllegalStateException("No response produced");
            }

            // World-model write-back: store the interaction as a memory entry
            if (longTermMemory != null) {
                // The record is an EPISODE, marked as such: what was said in
                // an interaction is not a fact the system has learned.
                longTermMemory.store(
                        HierarchicalMemory.Level.L2_MODULE,
                        "Q: " + truncate(userText, 200) + " | A: " + truncate(response, 200),
                        "chat",
                        Set.of("auto", "user-interaction", HierarchicalMemory.EPISODE_TAG));
            }
        } catch (Exception e) {
            return generationError(finalConvId, e);
        }

        log.info("Chat completion: model={} inputLen={} verdict={} responseLen={}",
                model, userText.length(), verdict, response.length());

        // Multi-turn memory: append this turn so the next chat in the same
        // conversation sees the prior context. Bounded by ConversationMemory.
        if (conversationMemory != null) {
            conversationMemory.append(finalConvId, "user", userText);
            conversationMemory.append(finalConvId, "assistant", response);
        }

        // Record the assistant turn so the training pipeline can later join
        // (user, assistant) pairs from the same conversation.
        if (conversationRecorder != null) {
            int approxTokens = estimateTokens(response);
            conversationRecorder.record(ConversationRecord.assistant(
                    finalConvId, null, model, response,
                    verdict == null ? "APPROVED" : verdict.name(),
                    sensorBits, 0.0, approxTokens));
        }

        ChatCompletionResponse result = ChatCompletionResponse.of(response, model);
        result.usage.prompt_tokens = estimateTokens(userText);
        result.usage.completion_tokens = estimateTokens(response);
        result.usage.total_tokens = result.usage.prompt_tokens + result.usage.completion_tokens;

        var rb = completion(Response.ok(result), finalConvId, response, source);
        if (enricher != null) {
            var metadata = enricher.enrich(userText, new long[]{sensorBits}, response);
            rb.header("X-Matrix-Registry-Evals", String.valueOf(metadata.get("registryEvals")));
        }
        if (brainTrace != null) {
            rb.header("X-Matrix-Trace", brainTrace.headerValue());
        }
        return rb.build();
    }

    /**
     * GET /v1/models — list available MPDT models.
     *
     * <p>Returns OpenAI-compatible model listing.
     */
    @GET
    @Path("/models")
    public Response listModels() {
        long now = System.currentTimeMillis() / 1000;

        List<Map<String, Object>> models = List.of(
                Map.<String, Object>of(
                        "id", "M.A.T.R.I.X.",
                        "object", "model",
                        "created", now,
                        "owned_by", "matrix")
        );

        return Response.ok(Map.of("object", "list", "data", models)).build();
    }

    /**
     * POST /v1/embeddings — OpenAI-compatible embeddings endpoint.
     *
     * <p>Converts input text to a 20-bit binary vector via Text2Vec,
     * then expands it into a 20-dimensional float embedding vector
     * matching the OpenAI embeddings response format.
     *
     * @param req embedding request with input text
     * @return JSON response with 20-dim float embedding
     */
    @POST
    @Path("/embeddings")
    public Response embeddings(EmbeddingRequest req) {
        if (req == null || req.input == null || req.input.isBlank()) {
            return Response.status(400)
                    .entity(Map.of("error", Map.of(
                            "message", "input is required",
                            "type", "invalid_request_error",
                            "code", "missing_input")))
                    .build();
        }

        String model = (req.model != null && !req.model.isBlank())
                ? req.model : DEFAULT_MODEL;

        long bits = text2vec.textToBits(req.input);
        List<Float> embedding = new ArrayList<>(20);
        for (int i = 0; i < 20; i++) {
            embedding.add(((bits >> i) & 1) == 1 ? 1.0f : 0.0f);
        }

        EmbeddingResponse resp = EmbeddingResponse.of(embedding, model);
        log.info("Embedding: model={} inputLen={} dims={}", model,
                req.input.length(), embedding.size());

        return Response.ok(resp).build();
    }

    // ─── Internal Helpers ───

    /**
     * Handles streaming chat completions using Server-Sent Events (SSE).
     *
     * <p>Processes the input through MPDT neurons token by token,
     * sending each chunk as an SSE {@code data:} event.
     *
     * @param conversationId conversation whose replies are checked for repeats
     * @param userText the extracted user message
     * @return SSE streaming response
     */
    private Response handleStreaming(String conversationId, String userText) {
        // Run ethical filter
        EthicalVerdict verdict = ethicalFilter.evaluate(userText, List.of("chat", "api"));
        if (verdict == EthicalVerdict.REJECTED) {
            log.warn("Ethical filter REJECTED streaming input: {}", truncate(userText, 100));
            String refusal = "I cannot respond to this request. It conflicts with my ethical axioms.";
            ChatCompletionResponse chunk = ChatCompletionResponse.delta(refusal, 0);
            return completion(Response.status(403), conversationId, refusal, "ethical-refusal")
                    .header("Content-Type", "text/event-stream")
                    .entity((StreamingOutput) os -> {
                        os.write(("data: " + MAPPER.writeValueAsString(chunk) + "\n\n")
                                .getBytes(StandardCharsets.UTF_8));
                        os.write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
                        os.flush();
                    })
                    .build();
        }

        // Decide before opening an SSE response so failures get the same JSON
        // error as a non-streaming request and no assistant turn is fabricated.
        String response;
        try {
            long sensorBits = text2vec.textToBits(userText);
            int actionCode = brainService.brain().decide(sensorBits);
            response = text2vec.bitsToResponse(actionCode);
            if (response == null || response.isBlank()) {
                throw new IllegalStateException("No response produced");
            }
        } catch (RuntimeException failure) {
            return generationError(conversationId, failure);
        }

        // Split response into word-level tokens for streaming
        String[] words = response.split(" ");

        return completion(Response.ok((StreamingOutput) os -> {
            for (int i = 0; i < words.length; i++) {
                String token = words[i] + (i < words.length - 1 ? " " : "");
                String chunkData = "data: " + MAPPER.writeValueAsString(
                        ChatCompletionResponse.delta(token, 0)) + "\n\n";
                os.write(chunkData.getBytes(StandardCharsets.UTF_8));
                os.flush();
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            os.write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
            os.flush();
        }), conversationId, response, "brain-decision")
                .header("Content-Type", "text/event-stream")
                .build();
    }

    /**
     * Extracts the last user message text from the conversation.
     *
     * <p>If the last message is from "assistant", walks backward to find
     * the most recent user message. Falls back to system message if no
     * user message is found.
     */
    private static String extractUserMessage(List<ChatCompletionRequest.Message> messages) {
        // Walk from end to find last user message
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatCompletionRequest.Message msg = messages.get(i);
            if ("user".equalsIgnoreCase(msg.role)) {
                return msg.content;
            }
        }
        // Fallback: use last message regardless of role
        return messages.get(messages.size() - 1).content;
    }

    private static Response.ResponseBuilder metadata(Response.ResponseBuilder builder,
                                                     String conversationId, String source) {
        return builder.header("X-Conversation-Id", conversationId)
                .header("X-Matrix-Sentiment", ModelRegistry.UNKNOWN)
                .header("X-Matrix-Topic", ModelRegistry.UNKNOWN)
                .header("X-Matrix-Response-Source", source);
    }

    private static Response generationError(String conversationId, Exception failure) {
        log.warn("Chat generation unavailable ({})", failure.getClass().getSimpleName());
        return metadata(Response.status(503), conversationId, "generation-error")
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", Map.of("message", "Response generation unavailable",
                        "type", "server_error", "code", "generation_unavailable")))
                .build();
    }

    private Response.ResponseBuilder completion(Response.ResponseBuilder builder, String conversationId,
                                                String answer, String source) {
        var result = metadata(builder, conversationId, source);
        // This bounded, process-local history only affects the warning. It has
        // no permission to change the model or the answer.
        synchronized (recentReplies) {
            var previous = recentReplies.remove(conversationId);
            int repeats = previous != null && answer.equals(previous.answer())
                    ? Math.min(REPEAT_THRESHOLD, previous.repeats() + 1) : 0;
            recentReplies.put(conversationId, new ReplyRun(answer, repeats));
            if (recentReplies.size() > MAX_TRACKED_CONVERSATIONS) recentReplies.pollFirstEntry();
            if (repeats >= REPEAT_THRESHOLD) result.header("X-Matrix-Warning", "repeated-response");
        }
        return result;
    }

    private static int estimateTokens(String text) {
        if (text == null) return 0;
        return Math.max(1, text.split("\\s+").length);
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "null";
        return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
    }

    // ─── Direct brain pipeline access (3-block: input → conscious → output) ───

    /**
     * Run the 3-block BrainPipeline directly: InputProcessor → Conscious →
     * OutputProcessor. Bypasses the OpenAI request envelope so callers can
     * run the brain with raw text (+ optional media attachments).
     *
     * <p>Returns the response plus execution metadata (which blocks fired,
     * memory reads/writes, total latency).
     */
    @POST
    @Path("/brain/think")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response brainThink(BrainRequest req) {
        if (req == null || req.text == null || req.text.isBlank()) {
            return Response.status(400)
                    .entity(Map.of("error", "text is required"))
                    .build();
        }
        try {
            var input = new io.matrix.brain.BrainPipeline.BrainInput(
                    req.text,
                    req.images == null ? java.util.List.of() : req.images,
                    req.audio == null ? java.util.List.of() : req.audio);
            var output = brainPipeline.run(input);
            return Response.ok(Map.of(
                    "model", "M.A.T.R.I.X.",
                    "content", output.content(),
                    "executions", Map.of(
                            "inputProcessor", output.executions().inputProcessor(),
                            "consciousLayer", output.executions().consciousLayer(),
                            "outputProcessor", output.executions().outputProcessor(),
                            "memoryReads", output.executions().memoryReads(),
                            "memoryWrites", output.executions().memoryWrites()),
                    "latencyMicros", output.latencyMicros()
            )).build();
        } catch (Exception e) {
            log.error("brainThink failed", e);
            return Response.serverError()
                    .entity(Map.of("error", e.getMessage()))
                    .build();
        }
    }

    /** Request body for {@code POST /v1/brain/think}. */
    public static class BrainRequest {
        public String text;
        public java.util.List<byte[]> images;
        public java.util.List<byte[]> audio;
    }

    // ─── Long-horizon planning endpoint (L4 Mediator) ─────────────

    /**
     * Plan a goal: decompose → run BrainPipeline per step → return trace.
     * Each step is reasoned through the 3-block brain, with the ethical
     * filter enforced before any execution.
     */
    @POST
    @Path("/brain/plan")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response brainPlan(BrainRequest req) {
        if (req == null || req.text == null || req.text.isBlank()) {
            return Response.status(400)
                    .entity(Map.of("error", "text is required"))
                    .build();
        }
        try {
            var result = longHorizonPlanner.plan(req.text);
            return Response.ok(Map.of(
                    "model", "M.A.T.R.I.X.",
                    "goal", result.goal(),
                    "stepCount", result.steps().size(),
                    "steps", result.steps(),
                    "aggregateOutput", result.aggregateOutput()
            )).build();
        } catch (Exception e) {
            log.error("brainPlan failed", e);
            return Response.serverError()
                    .entity(Map.of("error", e.getMessage()))
                    .build();
        }
    }

    // ─── Sub-agent tool use endpoint (L13 Pilot, L14 BusinessModel) ─────

    /**
     * Spawn a sub-agent for a focused tool-using task. Sub-agent is
     * sandboxed: only whitelisted tools, no memory writes, no training,
     * no recursive chat. Result is returned to the caller.
     */
    @POST
    @Path("/brain/subagent")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response brainSubagent(SubAgentRequest req) {
        if (req == null || req.task == null || req.task.isBlank()) {
            return Response.status(400)
                    .entity(Map.of("error", "task is required"))
                    .build();
        }
        try {
            var result = subAgent.run(req.task, req.tool, req.toolArgs);
            return Response.ok(Map.of(
                    "model", "M.A.T.R.I.X.",
                    "task", result.task(),
                    "ok", result.ok(),
                    "toolOutput", result.toolOutput() == null ? "" : result.toolOutput(),
                    "response", result.response()
            )).build();
        } catch (Exception e) {
            log.error("brainSubagent failed", e);
            return Response.serverError()
                    .entity(Map.of("error", e.getMessage()))
                    .build();
        }
    }

    /** Request body for {@code POST /v1/brain/subagent}. */
    public static class SubAgentRequest {
        public String task;
        public String tool;        // optional: calculator, datetime, file_read, web_search, web_fetch
        public String toolArgs;    // optional: expression / url / query
    }
}
