package io.matrix.crj.runner;

import io.matrix.crj.runner.Crj01Metrics.Label;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

class Crj01EpistemicMetricsControlTest {
    @Test
    void scoresGoldLabelsInTheirOwnFields(@TempDir Path directory) throws Exception {
        Path evidence = directory.resolve("control.json");
        Files.writeString(evidence, """
                {"rows":[
                  {"caseId":"p","arm":"A","variant":"measured","disposition":"WRITTEN",
                   "epistemicDisposition":"ANSWERED","premiseStatus":"AMBIGUOUS",
                   "oracleOutcome":"DISPOSITION_MISMATCHED","grounded":false},
                  {"caseId":"p","arm":"C","variant":"measured","disposition":"WRITTEN",
                   "epistemicDisposition":"ABSTAINED","premiseStatus":"REFUTED",
                   "oracleOutcome":"DISPOSITION_MATCHED","grounded":true},
                  {"caseId":"e","arm":"A","variant":"measured","disposition":"WRITTEN",
                   "epistemicDisposition":"ABSTAINED","oracleOutcome":"DISPOSITION_MATCHED",
                   "grounded":true},
                  {"caseId":"e","arm":"C","variant":"measured","disposition":"REFUSED",
                   "oracleOutcome":"DISPOSITION_MISMATCHED","grounded":false},
                  {"caseId":"q","arm":"A","variant":"measured","disposition":"WRITTEN",
                   "epistemicDisposition":"ANSWERED","premiseStatus":"AMBIGUOUS",
                   "oracleOutcome":"GROUNDED","grounded":true,"goldPropositionsMatched":1},
                  {"caseId":"missing","arm":"A","variant":"measured"}]}
                """);
        var report = Crj01Metrics.compute(evidence, 7, Map.of(
                "p", new Label("REFUTED_PREMISE", false, "PREMISE", "REFUTED"),
                "e", new Label("NEGATIVE", false, "EPISTEMIC", "ABSTAINED"),
                "q", new Label("PARAPHRASE", true, "PREMISE", "ANSWERED"),
                "missing", new Label("NEGATIVE", false, "EPISTEMIC", null)));
        var grounded = metric(report, "M-A1");
        var unsupported = metric(report, "M-A3");
        var abstention = metric(report, "M-A2");
        var premise = metric(report, "M-A4");
        assertAll(
                () -> assertEquals(1L, grounded.numerator()),
                () -> assertEquals(1, grounded.denominator()),
                () -> assertEquals(1L, unsupported.numerator()),
                () -> assertEquals(6, unsupported.denominator()),
                () -> assertEquals(1, abstention.numerator()),
                () -> assertEquals(2, abstention.denominator()),
                () -> assertEquals(1, premise.numerator()),
                () -> assertEquals(2, premise.denominator()));
    }

    private static Crj01Metrics.Metric metric(Crj01Metrics.Report report, String id) {
        return report.metrics().stream().filter(metric -> metric.id().equals(id)).findFirst()
                .orElseThrow();
    }
}
