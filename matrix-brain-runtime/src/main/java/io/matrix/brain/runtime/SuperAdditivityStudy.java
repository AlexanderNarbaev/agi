package io.matrix.brain.runtime;

import io.matrix.bir.BirRegistry;

import java.util.Locale;

/**
 * Coverage study on a shared two-task panel. Each distinct held-out key
 * creates two obligations (AND and OR). An absent task supplies no correct
 * answers. A gain from coverage alone cannot establish synergy.
 */
public final class SuperAdditivityStudy {

    public record StudyResult(
        int rulesFromA,
        int rulesFromB,
        int rulesFromAB,
        int fidelityA,
        int fidelityB,
        int fidelityAB,
        double superAdditivityDelta,
        String narrative
    ) {}

    public SuperAdditivityStudy() {}

    /** Run the study on a fresh registry. */
    public StudyResult run() {
        // Distill A alone (registry only gets A's rules)
        BirRegistry regA = new BirRegistry();
        DistillationPipeline pipeA = new DistillationPipeline(42L, regA);
        var rA = pipeA.distillFromSyntheticTeacher("source-A", "and", 8, 16);

        // Distill B alone
        BirRegistry regB = new BirRegistry();
        DistillationPipeline pipeB = new DistillationPipeline(42L, regB);
        var rB = pipeB.distillFromSyntheticTeacher("source-B", "or", 8, 16);

        // Distill A then B into a single registry
        BirRegistry regAB = new BirRegistry();
        DistillationPipeline pipeAB1 = new DistillationPipeline(42L, regAB);
        var jointA = pipeAB1.distillFromSyntheticTeacher("source-A", "and", 8, 16);
        DistillationPipeline pipeAB2 = new DistillationPipeline(42L, regAB);
        var jointB = pipeAB2.distillFromSyntheticTeacher("source-B", "or", 8, 16);

        int rulesA = regA.size();
        int rulesB = regB.size();
        int rulesAB = regAB.size();
        // All four fits use the same seed, bit width, sample count and key order.
        int perTask = rA.assessment().unseenKeys();
        for (var run : java.util.List.of(rA, rB, jointA, jointB)) {
            if (!run.assessment().measured() || run.assessment().unseenKeys() != perTask
                    || run.assessment().outputs().size() != 1) {
                throw new IllegalStateException("incomplete teacher comparison");
            }
        }
        int obligations = 2 * perTask;
        int correctA = matches(rA);
        int correctB = matches(rB);
        int correctAB = matches(jointA) + matches(jointB);
        double fA = (double) correctA / obligations;
        double fB = (double) correctB / obligations;
        double fAB = (double) correctAB / obligations;
        double delta = fAB - Math.max(fA, fB);
        String narrative = String.format(Locale.ROOT,
            "rules(A)=%d rules(B)=%d rules(A+B)=%d | panel=%d matches=%d/%d/%d "
                    + "| fidelity(A)=%.4f (B)=%.4f (A+B)=%.4f | coverage delta=%.4f",
            rulesA, rulesB, rulesAB, obligations, correctA, correctB, correctAB, fA, fB, fAB, delta);
        return new StudyResult(rulesA, rulesB, rulesAB, (int) (fA * 10000),
                (int) (fB * 10000), (int) (fAB * 10000), delta, narrative);
    }

    private static int matches(DistillationPipeline.RunResult run) {
        return run.assessment().outputs().getFirst().matches();
    }
}
