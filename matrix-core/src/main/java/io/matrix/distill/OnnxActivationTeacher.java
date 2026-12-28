package io.matrix.distill;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * OnnxActivationTeacher — activation source for SPEC-001 Этап B distillation,
 * backed by an exported ONNX teacher model (ONNX Runtime уже в classpath).
 *
 * <p>Contract: модель принимает тензор {@code [batch, inputBits]} float и
 * возвращает один тензор {@code [batch]} или {@code [batch, outputs]}.
 * Дистиллятор бинаризует активации порогом.
 *
 * <p>NOTE: реальный учитель .onnx экспортируется оффлайн
 * (scripts/gen_teacher_onnx.py создаёт крошечный FFN для EXP-009B).
 */
public final class OnnxActivationTeacher implements AutoCloseable {

    private final OrtEnvironment env;
    private final OrtSession session;
    private final String inputName;

    public OnnxActivationTeacher(Path modelPath) throws Exception {
        if (!Files.isRegularFile(modelPath)) {
            throw new IllegalArgumentException(
                    "teacher model not found: " + modelPath
                            + " — сгенерируйте scripts/gen_teacher_onnx.py (BLOCKED-EXT: teacher-model)");
        }
        this.env = OrtEnvironment.getEnvironment();
        this.session = env.createSession(modelPath.toString());
        this.inputName = session.getInputNames().iterator().next();
    }

    /** Пакетный инференс: {@code batch[r][c]} float-признаки → активация на строку. */
    public float[] inferBatch(float[][] batch) throws Exception {
        float[][] rows = inferOutputs(batch);
        float[] result = new float[batch.length];
        for (int i = 0; i < rows.length; i++) {
            if (rows[i].length != 1) throw new IllegalArgumentException("use inferOutputs for vector labels");
            result[i] = rows[i][0];
        }
        return result;
    }

    /** One complete activation vector per input. Never flatten a vector to its first component. */
    public float[][] inferOutputs(float[][] batch) throws Exception {
        try (OnnxTensor t = OnnxTensor.createTensor(env, batch);
             var result = session.run(Map.of(inputName, t))) {
            if (result.size() != 1) throw new IllegalArgumentException("expected one output tensor");
            return activationRows(result.get(0).getValue(), batch.length);
        }
    }

    static float[][] activationRows(Object value, int batchSize) {
        if (value instanceof float[][] rows && rows.length == batchSize && batchSize > 0) {
            int width = rows[0].length;
            for (float[] row : rows) {
                if (width == 0 || row.length != width) throw new IllegalArgumentException("inconsistent output width");
            }
            return rows;
        }
        if (value instanceof float[] flat && flat.length == batchSize && batchSize > 0) {
            float[][] rows = new float[flat.length][1];
            for (int i = 0; i < flat.length; i++) rows[i][0] = flat[i];
            return rows;
        }
        throw new IllegalArgumentException("unsupported or misaligned teacher output");
    }

    /** Признаки из упакованного слова LSB-first: бит i = признак i. */
    public static float[] unpackFeatures(long packed, int bits) {
        float[] f = new float[bits];
        for (int b = 0; b < bits; b++) {
            f[b] = (packed >>> b) & 1L;
        }
        return f;
    }

    @Override
    public void close() throws Exception {
        session.close();
    }
}
