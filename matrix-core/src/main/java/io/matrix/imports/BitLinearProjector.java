package io.matrix.imports;

import io.matrix.neuron.TruthTable;
import io.matrix.bir.TtForm;

import java.nio.channels.FileChannel;
import java.util.AbstractList;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.TreeMap;

/**
 * BitLinear / BitNet-style projector (Wave D, real BitLinear training).
 *
 * <p>Replaces the Wave-7 sign-of-zero projection with the
 * absmean-rescaled sign-of-weight projection used by XNOR-Net and
 * BitNet (Ma et al., 2024):
 *
 * <pre>
 *   absmean = mean(|w_i|)
 *   b_i = sign(w_i) × absmean
 * </pre>
 *
 * <p>This preserves the per-tensor weight scale (mean magnitude),
 * which is critical for downstream inference — sign-of-zero loses
 * the magnitude information and the resulting model is much weaker.
 *
 * <p>Same neuron-packing as TensorProjector: bits are packed into
 * {@link TruthTable}s with k input bits each.
 */
public final class BitLinearProjector {

    /** Output of one tensor projection. */
    public record Projection(
            String tensorName,
            int[] shape,
            float absmean,
            int totalElements,
            List<TtForm> neurons,
            int neuronCount) {

        public long packedBits() {
            if (neurons instanceof SignSlices slices) return slices.prefixCount();
            long total = 0;
            for (TtForm t : neurons) {
                int max = 1 << Math.min(t.k(), 12);
                for (int i = 0; i < max; i++) {
                    long[] in = new long[]{(i & ((1L << t.k()) - 1))};
                    long[] result = io.matrix.bir.BooleanRuntime.evaluate(t, in);
                    if (result.length > 0 && (result[0] & 1L) != 0L) total++;
                }
            }
            return total;
        }
    }

    // Historical BitLinear neurons always use 14 weights. The constructor
    // budget did not select this width. Changing it would change the output.
    private static final int WIDTH = 14;
    private static final int PREFIX_BITS = 12;

    /**
     * Every table is determined by its sign mask. Store that mask at import,
     * then build the immutable table on first use. Never retain source floats.
     */
    private static final class SignSlices extends AbstractList<TtForm> implements RandomAccess {
        private final String tensorName;
        private final short[] signs;
        private final TtForm[] tables;

        SignSlices(String tensorName, short[] signs) {
            this.tensorName = tensorName;
            this.signs = signs;
            this.tables = new TtForm[signs.length];
        }

        @Override public int size() { return signs.length; }

        private static boolean matches(int cell, int mask) {
            return WIDTH - Integer.bitCount(cell ^ mask) > WIDTH / 2;
        }

        @Override
        public synchronized TtForm get(int index) {
            Objects.checkIndex(index, signs.length);
            if (tables[index] == null) {
                long[] bits = new long[(1 << WIDTH) / Long.SIZE];
                int mask = signs[index];
                for (int cell = 0; cell < (1 << WIDTH); cell++) {
                    if (matches(cell, mask)) bits[cell / Long.SIZE] |= 1L << (cell % Long.SIZE);
                }
                tables[index] = new TtForm(WIDTH, bits, "BitLinear/" + tensorName + "/" + index, 1.0);
            }
            return tables[index];
        }

        // packedBits visits only the first 4096 cells. XOR permutes the low
        // twelve bits, so each high-bit prefix has the same count for every
        // low-bit mask. Counting must not materialize every table.
        long prefixCount() {
            int[] counts = new int[1 << (WIDTH - PREFIX_BITS)];
            for (int high = 0; high < counts.length; high++) {
                for (int cell = 0; cell < (1 << PREFIX_BITS); cell++) {
                    if (matches(cell, high << PREFIX_BITS)) counts[high]++;
                }
            }
            long count = 0;
            for (short sign : signs) count += counts[sign >>> PREFIX_BITS];
            return count;
        }
    }

    public BitLinearProjector() { this(1 << 14); }
    public BitLinearProjector(int budgetEntries) {
        if (budgetEntries <= 0) throw new IllegalArgumentException("budget > 0");
    }

    public Projection project(SafetensorsReader.Tensor tensor) {
        Objects.requireNonNull(tensor, "tensor");
        float[] data = tensor.data();
        if (data.length == 0) {
            return new Projection(tensor.name(), tensor.shape(), 0f, 0, List.of(), 0);
        }
        // Positive weights set the low bit first. A short last slice is
        // zero-padded, including ties at zero, exactly as in the dense loop.
        short[] signs = new short[1 + (data.length - 1) / WIDTH];
        double sumAbs = 0;
        for (int index = 0; index < data.length; index++) {
            float weight = data[index];
            sumAbs += Math.abs(weight);
            if (weight > 0) signs[index / WIDTH] |= (short) (1 << (index % WIDTH));
        }
        return new Projection(tensor.name(), tensor.shape(), (float) (sumAbs / data.length), data.length,
                new SignSlices(tensor.name(), signs), signs.length);
    }

    /** Convenience: project an entire safetensors file grouped by layer. */
    public Map<Integer, List<Projection>> projectByLayer(Path safetensors, String prefix) {
        return projectByLayer(safetensors, prefix, Integer.MAX_VALUE);
    }

    /**
     * Project an entire safetensors file grouped by layer, capped at
     * {@code maxTensors} tensors for fast iteration on full models.
     */
    public Map<Integer, List<Projection>> projectByLayer(Path safetensors, String prefix,
                                                          int maxTensors) {
        Objects.requireNonNull(safetensors, "safetensors");
        Objects.requireNonNull(prefix, "prefix");
        Map<Integer, List<Projection>> byLayer = new TreeMap<>();
        try {
            SafetensorsReader reader = new SafetensorsReader();
            SafetensorsReader.Header header = reader.readHeader(safetensors);
            int processed = 0;
            try (FileChannel ch = FileChannel.open(safetensors)) {
                for (String tn : header.tensorNames()) {
                    if (processed >= maxTensors) break;
                    int layer = BooleanChainRunner.extractLayerIndex(tn, prefix);
                    if (layer < 0) continue;
                    if (tn.contains("embed_tokens") || tn.contains("lm_head")) continue;
                    try {
                        SafetensorsReader.Tensor t = reader.loadTensor(ch, header, tn);
                        if (t.data().length == 0) continue;
                        BitLinearProjector.Projection p = project(t);
                        if (p.neuronCount() > 0) {
                            byLayer.computeIfAbsent(layer, k -> new ArrayList<>())
                                    .add(p);
                            processed++;
                        }
                    } catch (java.io.IOException | IllegalArgumentException ignored) {
                        // best-effort; some tensors (bias, layernorm) are
                        // small and produce degenerate absmean
                    }
                }
            }
        } catch (java.io.IOException e) {
            // best-effort
        }
        return byLayer;
    }
}