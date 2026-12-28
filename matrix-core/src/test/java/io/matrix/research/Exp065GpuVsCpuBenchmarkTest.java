package io.matrix.research;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtSession;
import io.matrix.api.OnnxRuntimeAdapter;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EXP-MATRIX.38 — GPU vs CPU ONNX inference benchmark (RUN 65).
 *
 * <p>Compares two Qwen2.5-0.5B session configurations. Provider registration
 * and the requested device do not prove where each operator executed.
 */
class Exp065GpuVsCpuBenchmarkTest {

    private static Path findOnnxModel() {
        Path[] candidates = {
                Path.of("models/onnx/qwen05b/model.onnx"),
                Path.of("../models/onnx/qwen05b/model.onnx"),
                Path.of("../../models/onnx/qwen05b/model.onnx")
        };
        for (Path p : candidates) {
            if (Files.exists(p)) return p;
        }
        Path cwd = Path.of(".").toAbsolutePath();
        for (int i = 0; i < 5; i++) {
            Path p = cwd.resolve("models/onnx/qwen05b/model.onnx");
            if (Files.exists(p)) return p;
            cwd = cwd.getParent();
            if (cwd == null) break;
        }
        return null;
    }

    @Test
    void benchmarkGpuVsCpu() throws Exception {
        Path model = findOnnxModel();
        org.junit.jupiter.api.Assumptions.assumeTrue(model != null, "Qwen ONNX model missing");

        List<Long> gpuMs = runBenchmark(model, true, 10);
        List<Long> cpuMs = runBenchmark(model, false, 10);

        long gpuP50 = percentile(gpuMs, 0.5);
        long gpuP99 = percentile(gpuMs, 0.99);
        long cpuP50 = percentile(cpuMs, 0.5);
        long cpuP99 = percentile(cpuMs, 0.99);

        System.out.printf("[BENCH] GPU requested p50=%dms p99=%dms%n", gpuP50, gpuP99);
        System.out.printf("[BENCH] CPU requested p50=%dms p99=%dms%n", cpuP50, cpuP99);

        assertThat(gpuMs).hasSize(10);
        assertThat(cpuMs).hasSize(10);
        assertThat(gpuP50).isGreaterThan(0);
        assertThat(cpuP50).isGreaterThan(0);
    }

    private List<Long> runBenchmark(Path model, boolean gpu, int iters) throws Exception {
        OnnxRuntimeAdapter adapter = new OnnxRuntimeAdapter(model);
        try {
            adapter.setUseGpu(gpu);
            assertThat(adapter.load()).as("load ONNX model with gpu=%s", gpu).isTrue();
            java.lang.reflect.Field sessionField = OnnxRuntimeAdapter.class.getDeclaredField("session");
            sessionField.setAccessible(true);
            OrtSession session = (OrtSession) sessionField.get(adapter);
            runOnce(session);
            var diagnostic = adapter.gpuDiagnostic();
            System.out.printf("[BENCH] requestedGpu=%b state=%s fallback=%b%n",
                    gpu, diagnostic.state(), diagnostic.fallbackUsed());
            List<Long> times = new ArrayList<>();
            for (int i = 0; i < iters; i++) {
                times.add(runOnce(session));
            }
            return times;
        } finally {
            adapter.close();
        }
    }

    private long runOnce(OrtSession session) throws Exception {
        long seqLen = 8;
        long[][] inputIdsData = {{1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L}};
        long[][] attentionMaskData = {{1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L}};
        long[][] positionIdsData = {{0L, 1L, 2L, 3L, 4L, 5L, 6L, 7L}};

        try (OnnxTensor inputIds = OnnxTensor.createTensor(
                    ai.onnxruntime.OrtEnvironment.getEnvironment(),
                    java.nio.LongBuffer.wrap(inputIdsData[0]),
                    new long[]{1, seqLen});
             OnnxTensor attentionMask = OnnxTensor.createTensor(
                    ai.onnxruntime.OrtEnvironment.getEnvironment(),
                    java.nio.LongBuffer.wrap(attentionMaskData[0]),
                    new long[]{1, seqLen});
             OnnxTensor positionIds = OnnxTensor.createTensor(
                    ai.onnxruntime.OrtEnvironment.getEnvironment(),
                    java.nio.LongBuffer.wrap(positionIdsData[0]),
                    new long[]{1, seqLen})) {

            long t0 = System.nanoTime();
            try (var results = session.run(java.util.Map.of(
                    "input_ids", inputIds,
                    "attention_mask", attentionMask,
                    "position_ids", positionIds))) {
                results.get(0);
                return (System.nanoTime() - t0) / 1_000_000L;
            }
        }
    }

    private long percentile(List<Long> sortedTimes, double p) {
        if (sortedTimes.isEmpty()) return 0;
        int idx = (int) Math.min(sortedTimes.size() - 1, p * sortedTimes.size());
        java.util.Collections.sort(sortedTimes);
        return sortedTimes.get(idx);
    }
}
