package io.matrix.api;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Reads the local model cache at server startup. A missing model may be
 * downloaded via the authenticated hf CLI only when the operator explicitly
 * enables matrix.hf.download-on-startup. CLI commands manage their own grants.
 * Cache presence alone does not certify the contents or the model's quality.
 */
public class HuggingFaceFetcher {

    private static final Logger log = LoggerFactory.getLogger(HuggingFaceFetcher.class);

    /** Default model: Qwen2.5-0.5B-Instruct (per CONSTITUTION). */
    public static final String DEFAULT_MODEL = "Qwen/Qwen2.5-0.5B-Instruct";

    /** Default local cache directory. */
    public static final Path DEFAULT_CACHE = Path.of("models/hf_cache/qwen05b");

    private final Path cacheDir;
    private final String modelId;
    private final AtomicReference<String> lastOutput = new AtomicReference<>();
    private final AtomicLong downloadCount = new AtomicLong();
    private final AtomicLong fetchFailureCount = new AtomicLong();
    private final String executable;

    @ConfigProperty(name = "matrix.hf.download-on-startup", defaultValue = "false")
    boolean downloadOnStartup;

    public HuggingFaceFetcher() {
        this(DEFAULT_MODEL, DEFAULT_CACHE);
    }

    public HuggingFaceFetcher(String modelId, Path cacheDir) {
        this(modelId, cacheDir, "hf");
    }

    HuggingFaceFetcher(String modelId, Path cacheDir, String executable) {
        this.executable = executable;
        this.modelId = modelId;
        this.cacheDir = cacheDir;
    }

    /**
     * Check whether the local cache has the model artifacts.
     *
     * @return true if config.json + model.safetensors (or model.bin)
     *         are present
     */
    public synchronized boolean isAvailable() {
        Path config = cacheDir.resolve("config.json");
        Path safetensors = cacheDir.resolve("model.safetensors");
        Path bin = cacheDir.resolve("model.bin");
        boolean hasConfig = Files.isRegularFile(config);
        boolean hasWeights = Files.isRegularFile(safetensors) || Files.isRegularFile(bin);
        return hasConfig && hasWeights;
    }

    /**
     * Download the model via the `hf` CLI. Returns true on success.
     *
     * <p>This shells out to `hf download`, which respects the user's
     * stored credentials (login token, etc.).
     */
    public synchronized boolean fetch() {
        Process process = null;
        try {
            Files.createDirectories(cacheDir);
            // Child output may contain private paths or credentials. Do not
            // pipe it through the application, even when the command fails.
            process = new ProcessBuilder(executable, "download", modelId, "--local-dir", cacheDir.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            process.getOutputStream().close();
            int exit = process.waitFor();
            if (exit != 0) return failed("CLI_EXIT_" + exit);
            if (!isAvailable()) return failed("CACHE_INCOMPLETE");
            lastOutput.set("CACHE_READY");
            downloadCount.incrementAndGet();
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return failed("INTERRUPTED");
        } catch (IOException unavailable) {
            return failed("FETCH_UNAVAILABLE");
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }

    private boolean failed(String reason) {
        lastOutput.set(reason);
        fetchFailureCount.incrementAndGet();
        return false;
    }

    public Path cacheDir() { return cacheDir; }
    public String modelId() { return modelId; }
    /** A status code only. No child output is retained. */
    public String lastOutput() { return lastOutput.get(); }
    public long downloadCount() { return downloadCount.get(); }
    public long fetchFailureCount() { return fetchFailureCount.get(); }

    @jakarta.inject.Inject
    @io.quarkus.runtime.annotations.CommandLineArguments
    String[] launchArguments;

    void onStart(@Observes StartupEvent ev) {
        // MatrixApplication enters HTTP mode only with an empty argument list.
        if (launchArguments == null || launchArguments.length != 0) return;
        if (isAvailable()) {
            log.info("Local Hugging Face cache is available");
        } else if (!downloadOnStartup) {
            log.info("Local Hugging Face cache is incomplete. Startup downloads are disabled.");
        } else if (fetch()) {
            log.info("Hugging Face startup download completed");
        } else {
            log.warn("Hugging Face startup download failed ({})", lastOutput());
        }
    }
}
