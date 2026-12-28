package io.matrix;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Exercise the actual Quarkus image, with test-only Redis and PostgreSQL. */
@EnabledIfEnvironmentVariable(named = "MATRIX_TEST_NATIVE_RUNNER", matches = ".+")
class NativeSmokeTest {

    @TempDir Path work;

    static ProcessBuilder runner(Path work, int port, String... args) throws java.io.IOException {
        Path image = Path.of(System.getenv("MATRIX_TEST_NATIVE_RUNNER")).toAbsolutePath();
        assertThat(Files.isExecutable(image)).as("native runner %s", image).isTrue();
        var command = new ArrayList<>(List.of(image.toString(), "-Duser.home=" + work,
                "-Dmatrix.snapshot.dir=" + work.resolve("snapshots")));
        command.addAll(List.of(args));
        var process = new ProcessBuilder(command).directory(work.toFile())
                .redirectErrorStream(true).redirectOutput(work.resolve("runner.log").toFile());
        var env = process.environment();
        var inherited = new java.util.HashMap<>(env);
        env.clear();
        for (String key : List.of("PATH", "LANG", "DB_HOST", "DB_USER", "DB_PASS", "DB_PORT",
                "MATRIX_TEST_REDIS_URI")) {
            if (inherited.containsKey(key)) env.put(key, inherited.get(key));
        }
        assertThat(env).containsKeys("MATRIX_TEST_REDIS_URI", "DB_HOST", "DB_PORT", "DB_PASS");
        env.put("REDIS_URI", env.remove("MATRIX_TEST_REDIS_URI"));
        // Never launch a real downloader in the smoke fixture, even if an observer regresses.
        Path stub = work.resolve("hf");
        if (!Files.exists(stub)) {
            Files.writeString(stub, "#!/bin/sh\n: > hf-attempted\nexit 1\n");
            assertThat(stub.toFile().setExecutable(true, true)).isTrue();
        }
        env.put("PATH", work + java.io.File.pathSeparator + env.getOrDefault("PATH", ""));
        env.put("HOME", work.toString());
        env.put("QUARKUS_HTTP_HOST", "127.0.0.1");
        env.put("QUARKUS_HTTP_PORT", Integer.toString(port));
        env.put("MATRIX_SECURITY_MODE", "LOCAL_ONLY");
        env.put("MATRIX_KNOWLEDGE_PATH", work.resolve("knowledge.sqlite").toString());
        env.put("MATRIX_AUTO_TRAIN_ENABLED", "false");
        env.put("QUARKUS_OTEL_SDK_DISABLED", "true");
        return process;
    }

    private String invoke(String... args) throws Exception {
        return invokeWithExit(0, args);
    }

    private String invokeWithExit(int expected, String... args) throws Exception {
        Process p = runner(work, 0, args).start();
        try {
            assertThat(p.waitFor(45, TimeUnit.SECONDS)).as("native CLI deadline").isTrue();
            String output = Files.readString(work.resolve("runner.log"));
            assertThat(p.exitValue()).as("CLI output %s", output).isEqualTo(expected);
            if (MatrixTopCommand.isTrainingCommand(args)) {
                assertThat(output).doesNotContain("attempting fetch", "DropFolderWatcher: ready",
                        "Training Service started", "CDI: programmatic lookup problem");
            }
            return output;
        } finally {
            if (p.isAlive()) p.destroyForcibly().waitFor();
        }
    }

    @Test
    void trainingPermissionsAreEnforcedByTheAugmentedCli() throws Exception {
        Path history = Files.createDirectories(work.resolve("data/conversations")).resolve("sample.ndjson");
        Files.writeString(history, """
                {"conversationId":"sample","role":"user","content":"What is two plus two?","timestamp":"2026-01-01T00:00:00Z"}
                {"conversationId":"sample","role":"assistant","content":"The answer is four.","timestamp":"2026-01-01T00:00:01Z","ethicalVerdict":"APPROVED"}
                """);
        Path pairs = work.resolve("models/training_data/auto_generated.jsonl");
        assertThat(invoke("train-all", "--help")).contains("--allow-download", "--allow-write-pairs");
        assertThat(invokeWithExit(2, "train-all", "--weights-only")).contains("requires --allow-download");
        assertThat(invokeWithExit(2, "train-all", "--pairs-only")).contains("requires --allow-write-pairs");
        assertThat(pairs).doesNotExist();
        assertThat(work.resolve("hf-attempted")).doesNotExist();
        assertThat(work.resolve("data/chain_state.json")).doesNotExist();
        invoke("train-all", "--pairs-only", "--allow-write-pairs");
        assertThat(Files.readAllLines(pairs)).singleElement().asString().contains("The answer is four.");
        invoke("train-all", "--pairs-only", "--allow-write-pairs");
        assertThat(Files.readAllLines(pairs)).hasSize(1);
        assertThat(work.resolve("hf-attempted")).doesNotExist();
    }

    @Test
    void shouldPrintHelp() throws Exception {
        assertThat(invoke("--help")).contains("Usage: matrix").contains("MATRIX");
    }

    @Test
    void shouldRunSimulate() throws Exception {
        assertThat(invoke("simulate", "-g", "1", "-p", "2")).contains("GridWorld simulation complete");
    }

    @Test
    void shouldRunEvolution() throws Exception {
        assertThat(invoke("evolution", "-g", "1", "-p", "2")).contains("Evolution complete");
    }
}
