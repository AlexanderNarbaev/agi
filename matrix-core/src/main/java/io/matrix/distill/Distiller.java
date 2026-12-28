package io.matrix.distill;

import io.matrix.bir.Bir;
import io.matrix.bir.BirForm;
import io.matrix.bir.BirLimits;
import io.matrix.bir.TtForm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SPEC-001. One Boolean function per teacher coordinate. A capture is keyed by
 * the bits visible to the executable table, including when raw samples differ.
 */
public final class Distiller {
    private static final int MAX_TABLE_BITS = 20;

    /** Unmeasured candidates retain a structural digest but expose neither a scored table nor a score. */
    public record Output(int index, String structuralHash, TtForm table, int matches, Double score) {}

    public record Assessment(List<Output> outputs, int trainingKeys, int unseenKeys, String status) {
        public Assessment {
            outputs = List.copyOf(outputs);
        }

        public boolean measured() {
            return unseenKeys > 0 && "MEASURED".equals(status);
        }

        /** All coordinates have the same denominator. Per-output counts remain authoritative. */
        public Double mean() {
            if (!measured()) return null;
            return outputs.stream().mapToLong(Output::matches).sum() / ((double) unseenKeys * outputs.size());
        }
    }

    private final int inputBits;
    private final double threshold;
    private final Map<Integer, boolean[]> samples = new LinkedHashMap<>();
    private int width;
    private int captures;
    private boolean conflict;

    public Distiller(int inputBits, double threshold) {
        if (inputBits < 1 || inputBits > MAX_TABLE_BITS || !Double.isFinite(threshold)) {
            throw new IllegalArgumentException("invalid table arity or threshold");
        }
        this.inputBits = inputBits;
        this.threshold = threshold;
    }

    private int key(long[] input) {
        if (input == null || input.length == 0) throw new IllegalArgumentException("missing packed input");
        return (int) (input[0] & ((1L << inputBits) - 1));
    }

    public void capture(long[] input, float[] activations) {
        int index = key(input);
        if (activations == null || activations.length == 0 || activations.length > BirLimits.maxLiterals()
                || (width != 0 && activations.length != width)) {
            throw new IllegalArgumentException("inconsistent activation width");
        }
        boolean[] labels = new boolean[activations.length];
        for (int i = 0; i < labels.length; i++) {
            if (!Float.isFinite(activations[i])) throw new IllegalArgumentException("non-finite activation");
            labels[i] = activations[i] > threshold;
        }
        boolean[] previous = samples.putIfAbsent(index, labels);
        if (previous != null && !Arrays.equals(previous, labels)) conflict = true;
        captures++;
        width = labels.length;
    }

    /** Scalar synthesis only. Multiple coordinates require an explicit selection. */
    public Bir synthesize(String provenance) {
        if (samples.isEmpty()) throw new IllegalStateException("no activations captured");
        if (width != 1) throw new IllegalStateException("select a teacher output or use assess");
        return synthesizeOutput(provenance, 0);
    }

    public TtForm synthesizeOutput(String provenance, int output) {
        if (conflict) throw new IllegalStateException("conflicting labels for one input");
        if (output < 0 || output >= width) throw new IllegalArgumentException("unknown output");
        return table(List.copyOf(samples.keySet()), output, provenance);
    }

    private TtForm table(List<Integer> keys, int output, String provenance) {
        long[] words = new long[((1 << inputBits) + Long.SIZE - 1) / Long.SIZE];
        for (int index : keys) {
            if (samples.get(index)[output]) words[index / Long.SIZE] |= 1L << (index % Long.SIZE);
        }
        return new TtForm(inputBits, words, provenance, 1.0);
    }

    /**
     * H-009 split by distinct keys in first-capture order. The entire label vector
     * stays on one side. No output can train on another output's evaluation key.
     */
    public Assessment assess(String provenance) {
        if (samples.isEmpty()) throw new IllegalStateException("no activations captured");
        if (conflict) return new Assessment(List.of(), 0, 0, "CONFLICTING_LABELS");
        var keys = List.copyOf(samples.keySet());
        int train = Math.max(1, keys.size() * 7 / 10);
        int unseen = keys.size() - train;
        String status = unseen > 0 ? "MEASURED" : "INSUFFICIENT";
        List<Output> outputs = new ArrayList<>(width);
        for (int channel = 0; channel < width; channel++) {
            String source = provenance + ",output=" + channel + ",training=" + train
                    + ",unseen=" + unseen + ",evaluation=" + status;
            TtForm fitted = table(keys.subList(0, train), channel, source);
            long[] out = new long[1];
            int matched = 0;
            for (int key : keys.subList(train, keys.size())) {
                fitted.eval(new long[]{key}, out);
                if ((out[0] != 0) == samples.get(key)[channel]) matched++;
            }
            Double score = unseen == 0 ? null : (double) matched / unseen;
            if (score != null && score < 1.0) {
                fitted = TtForm.lossy(inputBits, fitted.table(), source, score);
            }
            String digest = java.util.HexFormat.of().formatHex(fitted.contentHash());
            outputs.add(new Output(channel, digest, score == null ? null : fitted, matched, score));
        }
        return new Assessment(outputs, train, unseen, status);
    }

    /** Explicit holdout for a scalar table. Refuse overlap, aliases and ambiguous labels. */
    public double fidelity(Bir distilled, long[][] testInputs, float[][] expectedActivations) {
        if (width != 1 || conflict || !(distilled instanceof BirForm form) || form.inputBits() != inputBits
                || form.outputBits() != 1 || testInputs == null || expectedActivations == null
                || testInputs.length == 0 || testInputs.length != expectedActivations.length) {
            throw new IllegalArgumentException("a scalar model and a non-empty aligned holdout are required");
        }
        var seen = new HashSet<Integer>();
        int correct = 0;
        for (int i = 0; i < testInputs.length; i++) {
            int index = key(testInputs[i]);
            float[] label = expectedActivations[i];
            if (samples.containsKey(index) || !seen.add(index)) {
                throw new IllegalArgumentException("overlapping or duplicate evaluation key");
            }
            if (label == null || label.length != 1 || !Float.isFinite(label[0])) {
                throw new IllegalArgumentException("one finite label required");
            }
            long[] out = new long[1];
            form.eval(testInputs[i], out);
            if ((out[0] != 0) == (label[0] > threshold)) correct++;
        }
        return (double) correct / testInputs.length;
    }

    public int capturedCount() { return captures; }
}
