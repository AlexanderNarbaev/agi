package io.matrix.imports;

import io.matrix.api.QwenModelAdapter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * CDI producer for {@link BooleanChainRunner} (Wave A).
 *
 * <p>Loads the chain from a configurable safetensors path at startup.
 * If the path is not set or doesn't exist, returns {@link
 * BooleanChainRunner#empty()} — the chat will fall back to
 * PureBirGenerator.
 *
 * <p>Configuration (application.properties):
 * <pre>
 *   matrix.chain.path=/path/to/model.safetensors
 *   matrix.chain.prefix=model          # default: "model"
 *   matrix.chain.budget=16384          # default: 1<<14
 * </pre>
 *
 * <p>The runner is layer-agnostic — it auto-discovers the number of
 * layers from the model's tensor names (no hardcoded "24").
 */
@ApplicationScoped
public class BooleanChainProducer {

    private static final Logger log = LoggerFactory.getLogger(BooleanChainProducer.class);

    @ConfigProperty(name = "matrix.chain.path", defaultValue = "")
    java.util.Optional<String> configuredPath;

    @ConfigProperty(name = "matrix.chain.prefix", defaultValue = "model")
    String prefix;

    @ConfigProperty(name = "matrix.chain.budget", defaultValue = "16384")
    int budget;

    @ConfigProperty(name = "matrix.qwen.model-path", defaultValue = "models/hf_cache/qwen05b")
    String qwenModelPath;

    @Inject
    PanamaNativeBridge panamaBridge;

    /** RUN 58 — Qwen model adapter (metadata for the chain). */
    private QwenModelAdapter qwenAdapter;

    // Direct calls from diagnostics and the state store bypass CDI's producer
    // scope. They must observe the same active runner as the serving path.
    private BooleanChainRunner active;

    @Produces
    @ApplicationScoped
    public synchronized BooleanChainRunner runner() {
        if (active == null) {
            active = build();
            log.info("Boolean chain initialized with {} layers and {} neurons",
                    active.layerCount(), active.totalNeurons());
        }
        return active;
    }

    /** Read the current files for startup or explicit reload. The caller publishes the result. */
    public BooleanChainRunner build() {
        // RUN 58: log Qwen model metadata at build time.
        if (qwenAdapter == null) {
            qwenAdapter = new QwenModelAdapter(Path.of(qwenModelPath));
            if (qwenAdapter.available) {
                log.info("QwenModelAdapter: {}", qwenAdapter.summary());
            } else {
                log.warn("QwenModelAdapter: model not available at {} (chain distillation source)",
                        qwenModelPath);
            }
        }
        try {
            if (configuredPath.isEmpty()) return autoDetect();
            Path p = Path.of(configuredPath.get());
            if (!Files.isRegularFile(p)) {
                log.warn("matrix.chain.path does not exist: {} — runner empty", p);
                return BooleanChainRunner.empty();
            }
            return FullChainLoader.loadAll(p, budget, prefix);
        } catch (SafetensorsReader.DuplicateTensorName duplicate) {
            // Stop discovery at the conflicting set. Trying another root here
            // could silently activate a different model. Keep keys out of logs.
            log.warn("Boolean chain disabled (duplicate_tensor_name). Correct the weights and reload.");
            return BooleanChainRunner.duplicateRejected();
        }
    }

    /** RUN 58 — get the Qwen model adapter (for diagnostics). */
    public QwenModelAdapter getQwenAdapter() {
        if (qwenAdapter == null) {
            qwenAdapter = new QwenModelAdapter(Path.of(qwenModelPath));
        }
        return qwenAdapter;
    }

    List<Path> modelRoots() {
        return List.of(
                Path.of("/tmp/opencode/matrix-import"),
                Path.of("models/external"),
                Path.of("models/external/qwen2.5-0.5b"));
    }

    private BooleanChainRunner autoDetect() {
        for (Path root : modelRoots()) {
            if (!Files.isDirectory(root)) continue;
            MultiModelLoader.LoadResult result = MultiModelLoader.loadFromDirectory(root);
            if (result.isEmpty()) continue;
            log.info("loaded {} model(s) — totalLayers={} totalNeurons={}",
                    result.entries().size(), result.totalLayers(), result.totalNeurons());
            BooleanChainRunner chain = result.chain();
            // Wire Panama native bridge for fast evaluation
            try {
                if (panamaBridge != null && panamaBridge.isLoaded()) {
                    java.util.List<long[]> tables = new java.util.ArrayList<>();
                    int k = 0;
                    for (TruthTableLayer layer : chain.layers()) {
                        k = layer.k();
                        for (io.matrix.neuron.TruthTable neuron : layer.neurons()) {
                            java.util.BitSet bs = neuron.table();
                            int cells = 1 << neuron.k();
                            int longs = (cells + 63) / 64;
                            long[] packed = new long[longs];
                            for (int i = 0; i < cells; i++) {
                                if (bs.get(i)) packed[i / 64] |= (1L << (i % 64));
                            }
                            tables.add(packed);
                        }
                    }
                    chain.setPanamaBridge(panamaBridge);
                    chain.setNativeTables(tables, k);
                    chain.setUseNative(true);
                    log.info("Panama bridge wired — native eval enabled ({} tables, k={})",
                            tables.size(), k);
                } else {
                    log.info("Panama bridge not available — using pure-Java eval");
                }
            } catch (Throwable t) {
                log.warn("Panama bridge wiring skipped: {}", t.getMessage());
            }
            return chain;
        }
        log.warn("no safetensors found; chain runner empty");
        return BooleanChainRunner.empty();
    }

}
