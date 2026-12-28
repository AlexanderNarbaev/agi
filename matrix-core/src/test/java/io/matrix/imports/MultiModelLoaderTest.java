package io.matrix.imports;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Multi-model chain loader test: scans the local models/external/
 * directory, loads every safetensors, and combines them into ONE
 * BooleanChainRunner. Verifies:
 *   - layer count = sum across models (not fixed)
 *   - neuron count = sum across models
 *   - chain is non-empty if at least one model loaded
 */
class MultiModelLoaderTest {

    @Test
    void loadFromModelsExternalCombinesAllSafetensors() throws Exception {
        Path root = ImportFixtures.externalDirectory();
        MultiModelLoader.LoadResult result = MultiModelLoader.loadFromDirectory(root);
        System.out.println("[MultiModelLoader] models=" + result.entries().size()
                + " totalLayers=" + result.totalLayers()
                + " totalNeurons=" + result.totalNeurons());
        for (var e : result.entries()) {
            System.out.println("  - " + e.name() + ": " + e.layers()
                    + " layers, " + e.neurons() + " neurons");
        }
        assertThat(result.isEmpty()).as("at least one model should load").isFalse();
        assertThat(result.totalLayers()).isGreaterThan(0);
        assertThat(result.totalNeurons()).isGreaterThan(0);
        // combined chain is a single instance
        assertThat(result.chain().layerCount()).isEqualTo(result.totalLayers());
    }

    @Test
    void emptyResultWhenNoSafetensors() {
        // empty list → empty result with reason
        MultiModelLoader.LoadResult result =
                MultiModelLoader.loadAll(List.of());
        assertThat(result.isEmpty()).isTrue();
        assertThat(result.totalLayers()).isZero();
        assertThat(result.totalNeurons()).isZero();
    }

    @Test
    void emptyResultWhenModelsDirectoryMissing() {
        MultiModelLoader.LoadResult result =
                MultiModelLoader.loadFromDirectory(Path.of("/no/such/path"));
        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void layerCountIsNotFixed() throws Exception {
        Path root = ImportFixtures.externalDirectory();
        MultiModelLoader.LoadResult result = MultiModelLoader.loadFromDirectory(root);
        // the layer count comes from the actual models — no hardcoded "24"
        int totalFromModels = result.entries().stream().mapToInt(MultiModelLoader.ModelEntry::layers).sum();
        assertThat(result.chain().layerCount())
                .as("layer count is auto-discovered from loaded models")
                .isEqualTo(totalFromModels);
    }
}
