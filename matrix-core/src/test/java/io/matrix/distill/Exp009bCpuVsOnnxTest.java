package io.matrix.distill;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EXP-009B: дистилляция активаций ONNX-учителя (FFN 16→64→GELU→64→1) в BIR
 * и измерение инференса на CPU. Single-run JVM; НЕ JMH-grade.
 */
class Exp009bCpuVsOnnxTest {

    private static final int BITS = 16;
    private static final int N = 2000;
    private static final int HISTORICAL_OFFSET = N / 2;
    private static final int CALIBRATION = N * 7 / 10;
    private static final int FIRST_SEED = 42;
    private static final int SEED_COUNT = 5;

    @Test
    void distillAndMeasure() throws Exception {
        Path model = java.util.stream.Stream.of(
                        Path.of("../models/teacher/teacher_ffn16.onnx"),
                        Path.of("models/teacher/teacher_ffn16.onnx"))
                .filter(Files::isRegularFile)
                .findFirst()
                .orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(model != null,
                "teacher .onnx не сгенерирован — запустите scripts/gen_teacher_onnx.py");

        Random rnd = new Random(FIRST_SEED);
        long[] inputs = new long[N];
        for (int i = 0; i < N; i++) {
            inputs[i] = rnd.nextLong() & 0xFFFFL;
        }

        try (OnnxActivationTeacher teacher = new OnnxActivationTeacher(model)) {
            float[][] batch = new float[N][];
            for (int i = 0; i < N; i++) {
                batch[i] = OnnxActivationTeacher.unpackFeatures(inputs[i], BITS);
            }

            long t0 = System.nanoTime();
            float[] acts = teacher.inferBatch(batch);
            long t1 = System.nanoTime();

            // Медиана активаций как порог бинаризации.
            float[] sorted = acts.clone();
            Arrays.sort(sorted);
            double median = sorted[N / 2];

            Distiller d = new Distiller(BITS, median);
            for (int i = 0; i < N; i++) {
                d.capture(new long[]{inputs[i]}, new float[]{acts[i]});
            }
            io.matrix.bir.Bir bir = d.synthesize("exp009b");

            long t2 = System.nanoTime();
            io.matrix.bir.BirForm form = (io.matrix.bir.BirForm) bir;
            long[] in = new long[1];
            long[] out = new long[1];
            for (int i = 0; i < N; i++) {
                in[0] = inputs[i];
                form.eval(in, out);
            }
            long t3 = System.nanoTime();

            // Historical agreement on the last half of the training batch.
            // Preserve the original >= comparison at the median for reproduction.
            int agree = 0, total = N - HISTORICAL_OFFSET;
            float[][] testBatch = new float[total][];
            for (int i = 0; i < total; i++) testBatch[i] = batch[HISTORICAL_OFFSET + i];
            float[] teacherReplay = teacher.inferBatch(testBatch);
            for (int i = 0; i < total; i++) {
                in[0] = inputs[HISTORICAL_OFFSET + i];
                form.eval(in, out);
                boolean birBit = out[0] != 0;
                // Эталон: знак активации учителя относительно порога.
                boolean tBit = teacherReplay[i] >= median;
                if (birBit == tBit) agree++;
            }
            double agreement = agree / (double) total;

            double ortCpuMs = (t1 - t0) / 1e6;
            double birMs = (t3 - t2) / 1e6;

            System.out.printf(
                    "EXP009B ortCpuMs=%.3f birMs=%.3f speedupBirOverOrt=%.2fx historicalInSampleAgreement=%.4f%n",
                    ortCpuMs, birMs, ortCpuMs / Math.max(birMs, 1e-9), agreement);

            assertThat(agreement).isGreaterThan(0.95);
            for (int seed = FIRST_SEED; seed < FIRST_SEED + SEED_COUNT; seed++) {
                measureUnseen(teacher, seed);
            }
        }
    }

    /**
     * H-009 DEV. Check the measurement protocol separately from the research target.
     * The historical fit above has already seen the evaluation inputs. This run
     * freezes the threshold and the artifact before asking for evaluation labels.
     */
    private static void measureUnseen(OnnxActivationTeacher teacher, int seed) throws Exception {
        long[] keys = new Random(seed).ints(0, 1 << BITS).distinct().limit(N).asLongStream().toArray();
        assertThat(keys).hasSize(N).doesNotHaveDuplicates();
        float[][] train = features(keys, 0, CALIBRATION);
        float[] labels = teacher.inferBatch(train);
        assertThat(labels).hasSize(CALIBRATION);
        float[] sorted = labels.clone();
        Arrays.sort(sorted);
        double threshold = sorted[sorted.length / 2];
        var distiller = new Distiller(BITS, threshold);
        for (int i = 0; i < CALIBRATION; i++) {
            assertThat(Float.isFinite(labels[i])).isTrue();
            distiller.capture(new long[]{keys[i]}, new float[]{labels[i]});
        }
        var form = (io.matrix.bir.BirForm) distiller.synthesize("exp009b-dev-" + seed);
        assertThat(distiller.capturedCount()).isEqualTo(CALIBRATION);

        float[] expected = teacher.inferBatch(features(keys, CALIBRATION, N));
        assertThat(expected).hasSize(N - CALIBRATION);
        long[][] inputs = new long[expected.length][1];
        float[][] outputs = new float[expected.length][1];
        int matched = 0;
        int teacherPositive = 0;
        int predictedPositive = 0;
        long[] bit = new long[1];
        for (int i = 0; i < expected.length; i++) {
            assertThat(Float.isFinite(expected[i])).isTrue();
            inputs[i][0] = keys[CALIBRATION + i];
            outputs[i][0] = expected[i];
            form.eval(inputs[i], bit);
            boolean actual = bit[0] != 0;
            boolean positive = expected[i] > threshold;
            if (actual) predictedPositive++;
            if (positive) teacherPositive++;
            if (actual == positive) matched++;
        }
        assertThat(teacherPositive).isBetween(1, expected.length - 1);
        assertThat(distiller.fidelity(form, inputs, outputs)).isEqualTo((double) matched / expected.length);
        System.out.printf("EXP009B_DEV seed=%d training=%d unseen=%d matched=%d teacherPositive=%d "
                        + "predictedPositive=%d constantFalseMatches=%d%n", seed, CALIBRATION,
                expected.length, matched, teacherPositive, predictedPositive, expected.length - teacherPositive);
    }

    private static float[][] features(long[] keys, int start, int end) {
        float[][] batch = new float[end - start][];
        for (int i = start; i < end; i++) {
            batch[i - start] = OnnxActivationTeacher.unpackFeatures(keys[i], BITS);
        }
        return batch;
    }

    /** Проба CUDA Execution Provider: печатает причину недоступности (статус GPU-инференса). */
    @Test
    void cudaProviderProbe() {
        try (var so = new ai.onnxruntime.OrtSession.SessionOptions()) {
            so.addCUDA();
            System.out.println("EXP009B cudaEP=available");
        } catch (ai.onnxruntime.OrtException t) {
            System.out.println("EXP009B cudaEP=unavailable reason=" + t.getMessage());
        }
    }
}
