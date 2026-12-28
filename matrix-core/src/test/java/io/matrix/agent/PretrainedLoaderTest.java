package io.matrix.agent;

import io.matrix.neuron.TruthTable;
import io.matrix.simulation.AgentBrain;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PretrainedLoaderTest {

    private final PretrainedLoader loader = new PretrainedLoader();

    /**
     * CONSTITUTION VII.1: Python scripts in {@code scripts/} are research-only.
     * Tests that invoke Python via ProcessBuilder require the
     * {@code matrix.research.enabled} system property to be set.
     */
    private static final boolean RESEARCH_ENABLED =
            Boolean.getBoolean("matrix.research.enabled");

    @BeforeAll
    static void checkResearchMode() {
        if (!RESEARCH_ENABLED) {
            System.out.println("[CONSTITUTION VII.1] Skipping Python-dependent tests. "
                    + "Set -Dmatrix.research.enabled=true to run.");
        }
    }

    @Test
    void testEmptyDirReturnsEmptyList() throws Exception {
        Path emptyFile = Files.createTempFile("empty", ".avro");
        try {
            Files.delete(emptyFile);
            assertThatThrownBy(() -> loader.loadTruthTables(emptyFile))
                    .isInstanceOf(java.io.IOException.class);
        } finally {
            Files.deleteIfExists(emptyFile);
        }
    }

    private static void runDemo(Path dir, int layers) throws Exception {
        assumeTrue(RESEARCH_ENABLED, "CONSTITUTION VII.1: requires -Dmatrix.research.enabled=true");
        Path script = Path.of("scripts/pretrain_neurons.py");
        if (!Files.isRegularFile(script)) script = Path.of("..").resolve(script);
        Path log = dir.resolve("pretrain.log");
        Process process = new ProcessBuilder("python3", script.toString(), "--demo",
                "--k", "8", "--neurons-per-layer", "10", "--layers", Integer.toString(layers),
                "--output-dir", dir.toString(), "--seed", "42")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertThat(process.waitFor(120, TimeUnit.SECONDS)).as("pretraining deadline").isTrue();
            assertThat(process.exitValue()).as("pretraining: %s", Files.readString(log)).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly().waitFor();
        }
    }

    @Test
    void testLoadTruthTablesFromDemoOutput(@TempDir Path dir) throws Exception {
        runDemo(dir, 2);
        List<TruthTable> tables0 = loader.loadLayer(dir, "SmolLM2-135M-synth", 0);
        List<TruthTable> tables1 = loader.loadLayer(dir, "SmolLM2-135M-synth", 1);
        assertThat(tables0).hasSize(10);
        assertThat(tables1).hasSize(10);
        assertThat(tables0.get(0).k()).isEqualTo(8);
    }

    @Test
    void testLoadPretrainedBrain(@TempDir Path dir) throws Exception {
        runDemo(dir, 1);
        AgentBrain brain = loader.loadPretrainedBrain(dir.toString(), 0);
        assertThat(brain).isNotNull();
        assertThat(brain.nNeuron()).isNotNull();
        assertThat(brain.sNeuron()).isNotNull();
        assertThat(brain.wNeuron()).isNotNull();
        assertThat(brain.eNeuron()).isNotNull();
    }

    @Test
    void testTruthTableToTreeRoundtrip() {
        var rng = new java.util.Random(42);
        TruthTable original = TruthTable.random(6, rng);
        var tree = PretrainedLoader.truthTableToTree(original);

        for (int i = 0; i < (1 << 6); i++) {
            var bs = java.util.BitSet.valueOf(new long[]{i});
            assertThat(tree.evaluate(bs)).isEqualTo(original.evaluate(i));
        }
    }
}
