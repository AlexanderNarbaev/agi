package io.matrix.imports;

import io.matrix.bir.TtForm;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BitLinearProjectorTest {
    @Test
    void everyCellMatchesTheDenseProjectionIncludingTiesAndPadding() {
        int width = 14;
        float[] data = new float[width * 6 + 9];
        int[] masks = {0, 1, 0x1000, 0x2000, 0x3fff, 0x2aaa, 0x155};
        for (int i = 0; i < data.length; i++) {
            data[i] = (masks[i / width] & (1 << (i % width))) != 0 ? 2 : i % 2 == 0 ? -1 : -0.0f;
        }
        double sumAbs = 0;
        for (float v : data) sumAbs += Math.abs(v);
        var projection = new BitLinearProjector(4096).project(
                new SafetensorsReader.Tensor("block", "F32", new int[]{data.length}, data));
        assertThat(projection.absmean()).isEqualTo((float) (sumAbs / data.length));
        assertThat(projection.neuronCount()).isEqualTo(masks.length);
        Arrays.fill(data, 1);
        long prefix = 0;
        for (int i = 0; i < masks.length; i++) {
            long[] expected = new long[256];
            for (int cell = 0; cell < 16384; cell++) {
                int matches = 0;
                for (int j = 0; j < width; j++) {
                    if (((cell >> j) & 1) == ((masks[i] >> j) & 1)) matches++;
                }
                if (matches > width / 2) {
                    expected[cell >>> 6] |= 1L << (cell & 63);
                    if (cell < 4096) prefix++;
                }
            }
            TtForm form = projection.neurons().get(i);
            assertThat(form.k()).isEqualTo(width);
            assertThat(form.provenance()).isEqualTo("BitLinear/block/" + i);
            assertThat(form.table()).containsExactly(expected);
            assertThat(projection.neurons().get(i)).isSameAs(form);
        }
        assertThat(projection.packedBits()).isEqualTo(prefix);
        assertThatThrownBy(() -> projection.neurons().get(masks.length)).isInstanceOf(IndexOutOfBoundsException.class);
        var dense = new BitLinearProjector.Projection("block", projection.shape(), projection.absmean(),
                data.length, List.copyOf(projection.neurons()), masks.length);
        assertThat(dense.packedBits()).isEqualTo(prefix);
    }

    @Test
    void emptyTensorsProduceNoNeurons() {
        var empty = new BitLinearProjector().project(
                new SafetensorsReader.Tensor("empty", "F32", new int[]{0}, new float[0]));
        assertThat(empty.neurons()).isEmpty();
        assertThat(empty.packedBits()).isZero();
    }
}
