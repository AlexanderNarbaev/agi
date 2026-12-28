package io.matrix.distill;

import io.matrix.bir.Bir;
import io.matrix.bir.TtForm;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DistillerTest {

    @Test
    void distillSingleOutput() {
        var d = new Distiller(2, 0.5);
        // Teacher: AND gate (both inputs > 0.5)
        d.capture(new long[]{0}, new float[]{0.0f});
        d.capture(new long[]{1}, new float[]{0.0f});
        d.capture(new long[]{2}, new float[]{0.0f});
        d.capture(new long[]{3}, new float[]{1.0f});

        Bir bir = d.synthesize("and-distilled");
        assertNotNull(bir);
        assertEquals(2, bir.inputBits());

        long[] out = new long[1];
        ((TtForm) bir).eval(new long[]{0}, out); assertEquals(0, out[0]);
        ((TtForm) bir).eval(new long[]{3}, out); assertEquals(1, out[0]);
    }

    @Test
    void distillMultiOutput() {
        var d = new Distiller(2, 0.5);
        d.capture(new long[]{0}, new float[]{0.0f, 1.0f});
        d.capture(new long[]{1}, new float[]{1.0f, 0.0f});
        d.capture(new long[]{2}, new float[]{1.0f, 1.0f});
        d.capture(new long[]{3}, new float[]{0.0f, 0.0f});

        assertThrows(IllegalStateException.class, () -> d.synthesize("multi-distilled"));
        for (int channel = 0; channel < 2; channel++) {
            var table = d.synthesizeOutput("explicit", channel);
            long[] actual = new long[1];
            table.eval(new long[]{0}, actual);
            assertEquals(channel, actual[0]);
            table.eval(new long[]{1}, actual);
            assertEquals(1 - channel, actual[0]);
        }
        var result = d.assess("multi");
        assertEquals(2, result.trainingKeys());
        assertEquals(2, result.unseenKeys());
        assertEquals(2, result.outputs().size());
        assertEquals(0.5, result.mean());
    }

    @Test
    void fidelityMeasurement() {
        var d = new Distiller(2, 0.5);
        d.capture(new long[]{0}, new float[]{0});
        d.capture(new long[]{1}, new float[]{1});
        Bir bir = d.synthesize("test");
        assertEquals(0.5, d.fidelity(bir, new long[][]{{2}, {3}}, new float[][]{{0.5f}, {1}}));
        assertThrows(IllegalArgumentException.class,
                () -> d.fidelity(bir, new long[][]{{2}, {6}}, new float[][]{{0}, {0}}));
    }

    @Test
    void agreementOnCapturedInputsCannotDistinguishTwoTeachersThatDifferElsewhere() {
        var d = new Distiller(2, 0.5);
        d.capture(new long[]{0}, new float[]{0.5f});
        d.capture(new long[]{1}, new float[]{1.0f});
        var table = d.synthesize("two-samples");
        assertThrows(IllegalArgumentException.class,
                () -> d.fidelity(table, new long[][]{{0}, {1}}, new float[][]{{0.5f}, {1.0f}}));

        // Both teachers gave the readings above. Their unseen labels are complements.
        long[][] unseen = {{2}, {3}};
        double first = d.fidelity(table, unseen, new float[][]{{0.0f}, {0.0f}});
        double second = d.fidelity(table, unseen, new float[][]{{1.0f}, {1.0f}});
        assertEquals(1.0, first + second);
        assertEquals(2, d.capturedCount());
    }

    @Test
    void emptyCaptureThrows() {
        var d = new Distiller(2, 0.5);
        assertThrows(IllegalStateException.class, () -> d.synthesize("empty"));
    }
    @Test
    void validationCannotReuseTheCapturedBitsWithDifferentPadding() {
        var d = new Distiller(2, 0.5);
        d.capture(new long[]{1}, new float[]{1});
        var table = d.synthesize("aliased");
        assertThrows(IllegalArgumentException.class,
                () -> d.fidelity(table, new long[][]{{5}}, new float[][]{{1}}));
        assertThrows(IllegalArgumentException.class,
                () -> d.fidelity(table, new long[0][], new float[0][]));
        assertThrows(IllegalArgumentException.class,
                () -> d.fidelity(table, new long[][]{{2}}, new float[][]{{1, 0}}));
    }

    @Test
    void noCoordinateCanBorrowAValidationInputOrScore() {
        var d = new Distiller(3, 0.5);
        d.capture(new long[]{0}, new float[]{0, 1});
        d.capture(new long[]{8}, new float[]{0, 1});
        var insufficient = d.assess("one");
        assertFalse(insufficient.measured());
        assertNull(insufficient.mean());
        assertNull(insufficient.outputs().getFirst().score());
        assertNull(insufficient.outputs().getFirst().table());
        assertFalse(insufficient.outputs().getFirst().structuralHash().isEmpty());
        d.capture(new long[]{1}, new float[]{1, 0});
        d.capture(new long[]{2}, new float[]{1, 0});
        var result = d.assess("two");
        assertTrue(result.measured());
        assertEquals(2, result.trainingKeys());
        assertEquals(1, result.unseenKeys());
        assertEquals(0.0, result.outputs().getFirst().score());
        assertEquals(1.0, result.outputs().getLast().score());
        for (var output : result.outputs()) {
            assertEquals(output.score(), output.table().fidelity());
            assertTrue(output.table().provenance().contains("output=" + output.index()));
        }
    }

    @Test
    void conflictingAndInvalidLabelsCannotSupportAnAssessment() {
        var d = new Distiller(2, 0.5);
        d.capture(new long[]{1}, new float[]{0});
        assertThrows(IllegalArgumentException.class, () -> d.capture(new long[]{2}, new float[]{1, 0}));
        assertThrows(IllegalArgumentException.class, () -> d.capture(new long[]{2}, new float[]{Float.NaN}));
        assertEquals(1, d.capturedCount());
        d.capture(new long[]{5}, new float[]{1});
        d.capture(new long[]{2}, new float[]{0});
        assertEquals("CONFLICTING_LABELS", d.assess("conflict").status());
        assertNull(d.assess("conflict").mean());
        assertThrows(IllegalStateException.class, () -> d.synthesize("conflict"));
    }

    @Test
    void tensorRowsPreserveAllLabelsAndRejectMisalignedBatches() {
        float[][] vector = {{0, 1}, {1, 0}};
        assertArrayEquals(vector, OnnxActivationTeacher.activationRows(vector, 2));
        assertArrayEquals(new float[][]{{3}, {4}}, OnnxActivationTeacher.activationRows(new float[]{3, 4}, 2));
        assertThrows(IllegalArgumentException.class, () -> OnnxActivationTeacher.activationRows(vector, 1));
        assertThrows(IllegalArgumentException.class, () -> OnnxActivationTeacher.activationRows(new float[2][0], 2));
        assertThrows(IllegalArgumentException.class,
                () -> OnnxActivationTeacher.activationRows(new float[][]{{1}, {1, 2}}, 2));
    }
}
