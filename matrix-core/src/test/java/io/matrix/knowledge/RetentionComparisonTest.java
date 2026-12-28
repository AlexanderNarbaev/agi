package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RetentionComparisonTest {
    @TempDir Path directory;

    private Map<String, Object> experiment(int limit) {
        var sequence = new java.util.concurrent.atomic.AtomicInteger();
        var report = RetentionExperiment.run(() -> KnowledgeWorkbench.at(
                directory.resolve("arm-" + sequence.incrementAndGet() + ".sqlite").toString()),
                "photosynthesis", limit);
        return LearningWorkbenchResource.retentionResult("photosynthesis", report);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> section(Map<String, Object> response, String key) {
        assertThat(response).containsKey(key);
        return (Map<String, Object>) response.get(key);
    }

    @Test void thereIsNoMeanWithoutLaterAttempts() {
        var response = experiment(1);
        var common = section(response, "retentionComparison");
        assertThat(common.get("conceptIds")).isEqualTo(List.of());
        assertThat(common.get("baselineMean")).isNull();
        assertThat(common.get("consolidationMean")).isNull();
        assertThat(common.get("reason")).asString().contains("Insufficient data");
        for (String side : List.of("baseline", "consolidation")) {
            var arm = section(response, side);
            assertThat(arm).containsEntry("conceptsMeasured", 0).containsEntry("conceptsAvailable", 5)
                    .containsEntry("theRetentionEvidence", 0);
            assertThat((List<?>) arm.get("retentionByConcept")).hasSize(5);
        }
    }

    @Test void aMeasuredZeroCountsButAConceptMeasuredByOnlyOneMethodDoesNot() {
        var response = experiment(3);
        var common = section(response, "retentionComparison");
        assertThat((List<?>) common.get("conceptIds")).hasSize(1);
        assertThat(common).containsEntry("baselineMean", 0.0).containsEntry("consolidationMean", 0.429);
        assertThat(section(response, "baseline")).containsEntry("conceptsMeasured", 1);
        assertThat(section(response, "consolidation")).containsEntry("conceptsMeasured", 2);
    }

    @Test void attemptsAreSummedButConceptsHaveEqualWeight() {
        var response = experiment(20);
        assertThat(section(response, "baseline")).containsEntry("theRetentionEvidence", 38);
        assertThat(section(response, "consolidation")).containsEntry("theRetentionEvidence", 41);
        var common = section(response, "retentionComparison");
        assertThat((List<?>) common.get("conceptIds")).hasSize(5);
        assertThat((Double) common.get("baselineMean")).isCloseTo(0.8714, within(1e-10));
        assertThat((Double) common.get("consolidationMean")).isCloseTo(0.7958, within(1e-10));
        assertThat(common).doesNotContainKey("winner");
    }
}
