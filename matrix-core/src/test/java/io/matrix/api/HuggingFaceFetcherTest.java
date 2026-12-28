package io.matrix.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link HuggingFaceFetcher} — RUN 54 HF integration.
 */
class HuggingFaceFetcherTest {

    @TempDir
    Path tmp;

    private HuggingFaceFetcher fetcher;

    @BeforeEach
    void setUp() throws IOException {
        fetcher = new HuggingFaceFetcher("Qwen/Qwen2.5-0.5B-Instruct", tmp);
    }

    @Test
    void modelIdAndCacheDirAreExposed() {
        assertThat(fetcher.modelId()).isEqualTo("Qwen/Qwen2.5-0.5B-Instruct");
        assertThat(fetcher.cacheDir()).isEqualTo(tmp);
    }

    @Test
    void isAvailableReturnsFalseForEmptyCache() {
        assertThat(fetcher.isAvailable()).isFalse();
    }

    @Test
    void isAvailableReturnsTrueWhenAllArtifactsPresent() throws IOException {
        Files.writeString(tmp.resolve("config.json"), "{}");
        Files.writeString(tmp.resolve("model.safetensors"), "fake weights");
        // Re-check (cache state was set to false on init).
        HuggingFaceFetcher fresh = new HuggingFaceFetcher("test/model", tmp);
        assertThat(fresh.isAvailable()).isTrue();
    }

    @Test
    void isAvailableTrueWithBinInsteadOfSafetensors() throws IOException {
        Files.writeString(tmp.resolve("config.json"), "{}");
        Files.writeString(tmp.resolve("model.bin"), "fake weights");
        HuggingFaceFetcher fresh = new HuggingFaceFetcher("test/model", tmp);
        assertThat(fresh.isAvailable()).isTrue();
    }

    @Test
    void isAvailableFalseWithoutConfig() throws IOException {
        Files.writeString(tmp.resolve("model.safetensors"), "fake weights");
        HuggingFaceFetcher fresh = new HuggingFaceFetcher("test/model", tmp);
        assertThat(fresh.isAvailable()).isFalse();
    }

    @Test
    void fetchFailureCountStartsAtZero() {
        assertThat(fetcher.fetchFailureCount()).isZero();
    }

    @Test
    void downloadCountStartsAtZero() {
        assertThat(fetcher.downloadCount()).isZero();
    }

    private HuggingFaceFetcher withFixture(String command) throws IOException {
        Path executable = tmp.resolve("hf-fixture");
        Files.writeString(executable, """
                #!/bin/sh
                echo synthetic-stdout
                echo synthetic-stderr >&2
                test "$1" = download && test "$2" = fixture/model && test "$3" = --local-dir || exit 91
                echo invoked >> "$4/attempts"
                """ + command);
        assertThat(executable.toFile().setExecutable(true, true)).isTrue();
        var candidate = new HuggingFaceFetcher("fixture/model", tmp.resolve("cache"), executable.toString());
        candidate.launchArguments = new String[0];
        return candidate;
    }

    @Test
    void fetchReportsLastOutputOnFailure() throws IOException {
        var candidate = withFixture("exit 17");
        candidate.downloadOnStartup = true;
        candidate.onStart(null);
        assertThat(candidate.lastOutput()).isEqualTo("CLI_EXIT_17");
        assertThat(candidate.downloadCount()).isZero();
        assertThat(candidate.fetchFailureCount()).isOne();
        assertThat(candidate.isAvailable()).isFalse();
    }

    @Test
    void startupIsReadOnlyByDefaultEvenWhenTheCacheIsMissing() throws IOException {
        var candidate = withFixture("exit 1");
        candidate.onStart(null);
        assertThat(candidate.cacheDir()).doesNotExist();
        assertThat(candidate.lastOutput()).isNull();
        assertThat(candidate.fetchFailureCount()).isZero();
    }

    @Test
    void serverGrantDoesNotAuthorizeAnyCliCommand() throws IOException {
        var candidate = withFixture("exit 1");
        candidate.downloadOnStartup = true;
        for (String command : new String[]{"train-all", "simulate", "--help"}) {
            candidate.launchArguments = new String[]{command};
            candidate.onStart(null);
        }
        assertThat(candidate.cacheDir()).doesNotExist();
    }

    @Test
    void approvedStartupChecksBothFilesAndReusesTheCache() throws IOException {
        var candidate = withFixture("touch \"$4/config.json\" \"$4/model.safetensors\"");
        candidate.downloadOnStartup = true;
        candidate.onStart(null);
        candidate.onStart(null);
        assertThat(candidate.lastOutput()).isEqualTo("CACHE_READY");
        assertThat(candidate.downloadCount()).isOne();
        assertThat(Files.readAllLines(candidate.cacheDir().resolve("attempts"))).containsExactly("invoked");
        Files.delete(candidate.cacheDir().resolve("model.safetensors"));
        assertThat(candidate.isAvailable()).isFalse();
    }

    @Test
    void successfulProcessWithoutWeightsIsStillAFailure() throws IOException {
        var candidate = withFixture("exit 0");
        candidate.downloadOnStartup = true;
        candidate.onStart(null);
        assertThat(candidate.lastOutput()).isEqualTo("CACHE_INCOMPLETE");
        assertThat(candidate.downloadCount()).isZero();
        assertThat(candidate.fetchFailureCount()).isOne();
    }

    @Test
    void isAvailableDetectsAlreadyDownloadedModel() throws IOException {
        // Simulate the actual download scenario: config + safetensors present.
        Files.createDirectories(tmp);
        Files.writeString(tmp.resolve("config.json"), "{\"model_type\":\"qwen2\"}");
        Files.writeString(tmp.resolve("model.safetensors"), "fake binary weights");
        HuggingFaceFetcher fresh = new HuggingFaceFetcher("Qwen/Qwen2.5-0.5B-Instruct", tmp);
        assertThat(fresh.isAvailable())
                .as("when both config.json and model.safetensors present, isAvailable=true")
                .isTrue();
    }
}
