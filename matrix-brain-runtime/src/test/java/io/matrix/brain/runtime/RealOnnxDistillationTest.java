package io.matrix.brain.runtime;

import io.matrix.bir.BirRegistry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.io.File;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RECON-W14 — Verify the ONNX-distillation pathway is wired end-to-end.
 *
 * <p>Requires a real .onnx file at data/models/teacher/teacher.onnx (generated
 * by scripts/gen_teacher_onnx.py, seeded, deterministic, ~5 KB).
 * Test runs only if the file exists; otherwise it is a no-op skip.</p>
 */
class RealOnnxDistillationTest {

    private static boolean teacherExists() {
        File f = new File("data/models/teacher/teacher.onnx");
        return f.isFile() && f.length() > 0;
    }

    @Test
    @EnabledIf("teacherExists")
    void distill_from_real_onnx_teacher_registers_rules() throws Exception {
        BirRegistry reg = new BirRegistry();
        DistillationPipeline pipe = new DistillationPipeline(42L, reg);
        Path onnx = Path.of("data/models/teacher/teacher.onnx");
        DistillationPipeline.RunResult r = pipe.distillFromOnnxTeacher(
            "real-onnx-teacher", onnx, 16, 32);
        assertThat(r.samplesUsed()).isEqualTo(32);
        assertThat(r.fidelity()).isBetween(0.0, 1.0);
        assertThat(r.provenance()).contains("engine=OnnxActivationTeacher")
            .contains("engine=Distiller.assess").contains("engine=BirRegistry.register");
        // A scalar teacher produces one function, independent of the number of samples.
        assertThat(r.assessment().outputs()).hasSize(1);
        assertThat(r.assessment().trainingKeys()).isPositive();
        assertThat(r.assessment().unseenKeys()).isPositive();
        assertThat(r.assessment().trainingKeys() + r.assessment().unseenKeys()).isLessThanOrEqualTo(32);
        assertThat(reg.listAll()).singleElement().satisfies(entry -> {
            assertThat(entry.bir()).isSameAs(r.distilledBir());
            assertThat(entry.phi()).isEqualTo(r.fidelity());
            assertThat(entry.provenance()).contains("output=0", "evaluation=MEASURED");
        });
    }

    @Test
    void distill_from_missing_onnx_throws_clean_error() {
        BirRegistry reg = new BirRegistry();
        DistillationPipeline pipe = new DistillationPipeline(42L, reg);
        Path fake = Path.of("data/models/does-not-exist.onnx");
        try {
            pipe.distillFromOnnxTeacher("fake", fake, 16, 4);
            assertThat(false).as("expected IOException").isTrue();
        } catch (java.io.IOException ex) {
            assertThat(ex.getMessage()).contains("ONNX teacher not found");
        }
    }
}
