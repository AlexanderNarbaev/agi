package io.matrix.imports;

import io.matrix.neuron.TruthTable;
import org.junit.jupiter.api.Test;

import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Project real weights into truth tables. A missing model aborts the case
 * before projection. A failed tensor read or projection fails the case
 * even if earlier tensors already produced neurons.
 */
class WeightImportEndToEndIT {

    @Test
    void projectAllTensorsIntoTruthTableNeurons() throws Exception {
        Path safetensors = ImportFixtures.projectionModel();
        SafetensorsReader reader = new SafetensorsReader();
        TensorProjector projector = new TensorProjector(1 << 14);

        SafetensorsReader.Header header = reader.readHeader(safetensors);
        long totalNeurons = 0;
        long totalTensors = 0;
        long totalElements = 0;
        long totalBytes = 0;
        Map<String, Integer> perTensorNeurons = new HashMap<>();

        boolean includeEmbedHead = "true".equals(
                System.getenv("MATRIX_IMPORT_INCLUDE_EMBED"));

        System.out.println("[W7.1] importing: " + safetensors);

        try (FileChannel ch = FileChannel.open(safetensors)) {
            for (String tensorName : header.tensorNames()) {
                if (!includeEmbedHead && (tensorName.contains("embed_tokens")
                        || tensorName.contains("lm_head"))) {
                    continue;
                }
                SafetensorsReader.Tensor t = reader.loadTensor(ch, header, tensorName);
                if (t.data().length == 0) continue;
                TensorProjector.Projection p = projector.project(t);
                if (p.neuronCount() > 0) {
                    perTensorNeurons.put(t.name(), p.neuronCount());
                    totalNeurons += p.neuronCount();
                    totalElements += t.data().length;
                }
                totalTensors++;
                totalBytes += (long) t.data().length * 4;
            }
        }

        String modelName = safetensors.getParent().getFileName().toString();
        System.out.println("[W7.1] =======================================");
        System.out.println("[W7.1] model:           " + modelName);
        System.out.println("[W7.1] tensors:         " + totalTensors + " of "
                + header.tensorNames().size());
        System.out.println("[W7.1] float elements: " + totalElements
                + " (" + (totalBytes / 1_000_000) + " MB)");
        System.out.println("[W7.1] total neurons:   " + totalNeurons);
        System.out.println("[W7.1] top-10 tensors by neuron count:");
        perTensorNeurons.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(10)
                .forEach(e -> System.out.println("[W7.1]   "
                        + e.getKey() + " → " + e.getValue() + " neurons"));
        System.out.println("[W7.1] =======================================");

        assertThat(totalNeurons).isGreaterThan(0L);
    }

    /** Iterate every available safetensors and project each (cross-model diversity check). */
    @Test
    void projectAcrossAllAvailableModels() throws Exception {
        SafetensorsReader reader = new SafetensorsReader();
        TensorProjector projector = new TensorProjector(1 << 14);
        long grandTotal = 0;
        int modelsProcessed = 0;
        for (Path modelFile : ImportFixtures.projectionModels()) {
            long neurons = 0;
            long tensors = 0;
            try (FileChannel ch = FileChannel.open(modelFile)) {
                SafetensorsReader.Header header = reader.readHeader(modelFile);
                for (String tn : header.tensorNames()) {
                    if (tn.contains("embed_tokens") || tn.contains("lm_head")) continue;
                    try {
                        SafetensorsReader.Tensor t = reader.loadTensor(ch, header, tn);
                        if (t.data().length == 0) continue;
                        TensorProjector.Projection p = projector.project(t);
                        neurons += p.neuronCount();
                        tensors++;
                    } catch (IllegalArgumentException unsupported) {
                        throw new IllegalArgumentException("Cannot project " + tn, unsupported);
                    }
                }
            }
            String modelName = modelFile.getParent().getFileName().toString();
            System.out.println("[W7.1 cross-model] " + modelName
                    + ": " + tensors + " tensors → " + neurons + " neurons");
            assertThat(neurons).as("projected neurons in %s", modelName).isPositive();
            grandTotal += neurons;
            modelsProcessed++;
        }
        System.out.println("[W7.1 cross-model] total across "
                + modelsProcessed + " models: " + grandTotal + " neurons");
        assertThat(grandTotal).isPositive();
        assertThat(modelsProcessed).isGreaterThan(0);
    }

    @Test
    void verifySampleNeuronIsQueryable() throws Exception {
        Path safetensors = ImportFixtures.projectionModel();

        SafetensorsReader reader = new SafetensorsReader();
        TensorProjector projector = new TensorProjector(1 << 14);
        SafetensorsReader.Header header = reader.readHeader(safetensors);

        try (FileChannel ch = FileChannel.open(safetensors)) {
            // pick the first tensor with enough elements to fill a TT
            for (String tensorName : header.tensorNames()) {
                SafetensorsReader.Tensor t = reader.loadTensor(ch, header, tensorName);
                if (t.data().length < 32) continue;
                TensorProjector.Projection p = projector.project(t);
                if (p.neuronCount() == 0) continue;

                // query the first neuron at a few inputs to verify it
                // is a real, callable TruthTable
                TruthTable first = p.truthTables().get(0);
                int k = first.k();
                for (int i = 0; i < Math.min(8, 1 << k); i++) {
                    boolean result = first.evaluate(i);
                    // the projection threshold means about half are 1
                    if (i > 4) break;
                }
                System.out.println("[W7.1] verified sample neuron from tensor="
                        + tensorName + " k=" + k);
                assertThat(first.k()).isBetween(1, 20);
                return;
            }
        }
        throw new AssertionError("No queryable neuron in " + safetensors);
    }
}
