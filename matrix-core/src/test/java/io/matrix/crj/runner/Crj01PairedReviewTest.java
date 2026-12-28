package io.matrix.crj.runner;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.crj.runner.Crj01ArmRunner.Case;
import io.matrix.crj.runner.Crj01ArmRunner.Row;
import io.matrix.crj.runner.Crj01ArmRunner.Split;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static io.matrix.crj.runner.Crj01PairedReview.*;
import static io.matrix.crj.runner.Crj01PairedReview.Series.*;
import static org.junit.jupiter.api.Assertions.*;

class Crj01PairedReviewTest {
    private static final long SEED = 17L;
    private static final String DIGEST = "a".repeat(64);

    private static Case target(String id, String field, String expected) {
        boolean positive = expected.equals("ANSWERED");
        return new Case(id, positive ? "POSITIVE" : "NEGATIVE", "INTRODUCTORY",
                "question " + id, expected, "fixture", DIGEST, List.of("gold " + id),
                List.of("id " + id), "fresh-" + id, positive, field, positive ? null : "source-" + id);
    }

    private static Split positives() {
        return new Split("fixture", "1", List.of(target("z", "PREMISE", "ANSWERED"),
                target("a", "PREMISE", "ANSWERED"), target("y", "PREMISE", "ANSWERED"),
                target("b", "PREMISE", "ANSWERED")));
    }

    private static Row trial(Series series, Case item, boolean correct) {
        String method = switch (series) {
            case A -> "report.journey.reference.v1";
            case B_NOVEL, B_REPEAT -> "report.journey.replay.v1";
            case C -> "procedure.report.procedure.fixture";
        };
        boolean novel = series == B_NOVEL;
        String action = novel ? "REFUSED" : series == B_REPEAT ? "REPLAYED" : "WRITTEN";
        String epistemic = novel ? "" : item.positive() ? "ANSWERED" : "ABSTAINED";
        String premise = !novel && "PREMISE".equals(item.expectedField()) && !item.positive()
                ? item.expectedDisposition() : "";
        String outcome = item.positive() ? (correct ? "GROUNDED" : "UNGROUNDED")
                : (correct ? "DISPOSITION_MATCHED" : "DISPOSITION_MISMATCHED");
        return new Row(item.id(), series.arm, series.variant, novel ? "" : method, action,
                epistemic, premise, correct, outcome, "adjudication", novel ? List.of() : List.of("id"),
                novel ? 0 : 1, correct && item.positive() ? 1 : 0, 12, 9, novel, !novel,
                novel ? "" : DIGEST, novel ? "" : "VERIFY", 2,
                novel ? "MISSING_RETAINED_REPLAY | refused: {error=no_method_for_request, detail=no replay}" : "measured", null);
    }

    private static List<Row> schedule(Split split) {
        List<Row> rows = new ArrayList<>();
        for (Case item : split.cases()) rows.add(trial(A, item, item.id().equals("b")));
        for (Case item : split.cases()) {
            rows.add(trial(B_NOVEL, item, false));
            rows.add(trial(B_REPEAT, item, true));
        }
        for (Case item : split.cases()) rows.add(trial(C, item, !item.id().equals("b")));
        return rows;
    }

    @Test
    void preservesSeedOrderAndKeepsTheTwoCaseMarginSeparateFromInference() {
        var split = positives();
        var rows = schedule(split);
        Review report = review(split, rows, SEED);
        assertEquals(Status.DESCRIPTIVE_ONLY, report.status());
        assertEquals(report, review(split, rows, SEED));
        assertEquals(List.of(A, B_NOVEL, B_REPEAT), report.differences().stream()
                .map(Difference::comparator).toList());
        var versusA = report.differences().getFirst();
        assertEquals(3, versusA.wins());
        assertEquals(1, versusA.losses());
        assertEquals(0.5, versusA.estimate());
        assertEquals("0.625000", versusA.exactMcNemarP());
        assertTrue(versusA.powerLimitation().contains("unattainable"));
        assertEquals(new Margin(2, 2, 3), report.margin());
        assertTrue(report.margin().reachedAgainstBoth());
        assertFalse(new Margin(2, 3, 1).reachedAgainstBoth());
        assertEquals(-1, report.differences().getLast().netCases());
        assertEquals(new Count(3, 4), report.summaries().getLast().groundedAnswers());
        assertEquals(new Count(1, 4), report.summaries().getLast().unsupportedAnswers());
        assertEquals(new Count(0, 4), report.summaries().get(1).unsupportedAnswers());
        assertEquals(4, report.summaries().get(1).refused());
        assertEquals(4, report.summaries().get(1).inapplicable());
        assertEquals(new Count(0, 0), report.summaries().get(2).verifiedWrites());
        assertEquals(new Count(4, 4), report.summaries().getLast().verifiedWrites());
        assertEquals(48, report.summaries().getFirst().wallNanos());
        assertTrue(report.notInstrumented().contains("calibration"));
        rows.clear();
        assertEquals(16, report.rows().size());
    }

    @Test
    void oracleProvenanceFailureAndCorrectRefusalAreDistinctFromLabelAgreement() {
        var split = new Split("negatives", "1", List.of(
                target("e", "EPISTEMIC", "ABSTAINED"),
                target("p", "PREMISE", "REFUTED"),
                target("c", "PREMISE", "CONTRADICTORY")));
        var rows = schedule(split);
        rows.set(10, new Row("p", "C", "measured", "", "REFUSED", "",
                "REFUTED", true, "DISPOSITION_MATCHED", "source named",
                List.of(), 0, 0, 1, 1, false, false, "", "", 0, "refutation", null));
        var report = review(split, rows, SEED);
        assertEquals(Status.DESCRIPTIVE_ONLY, report.status());
        var a = report.summaries().getFirst();
        var c = report.summaries().getLast();
        assertEquals(new Count(0, 3), a.correct());
        assertEquals(new Count(2, 2), a.premiseStatuses());
        assertEquals(new Count(3, 3), c.correct());
        assertEquals(new Count(1, 1), c.abstentions());
        assertEquals(1, c.refused());
        assertNull(c.groundedAnswers().rate());
        assertEquals(new Count(null, 1), c.sourcedConflicts());
        assertNull(c.sourcedConflicts().rate());
        assertEquals(new Count(0, 3), c.unsupportedAnswers());
        assertEquals(new Count(2, 2), c.verifiedWrites());
    }

    @Test
    void rejectsUnsupportedCreditAndInconsistentCitationCounts() {
        var split = positives();
        var rows = schedule(split);
        for (var row : List.of(
                observation("UNGROUNDED", false, List.of("id"), 1, 1),
                observation("GROUNDED", true, List.of("id"), 2, 1),
                observation("GROUNDED", true, List.of("id", "id"), 2, 2),
                observation("GROUNDED", true, List.of("id", "other"), 2, 2))) {
            rows.set(0, row);
            withheld(split, rows, Status.INVALID_EVIDENCE);
        }
        rows.set(0, observation("GROUNDED", true, List.of("id", "id"), 2, 1));
        assertEquals(Status.DESCRIPTIVE_ONLY, review(split, rows, SEED).status());
    }

    private static Row observation(String verdict, boolean grounded, List<String> ids,
                                   int citations, int matched) {
        return new Row("z", "A", "measured", "report.journey.reference.v1",
                "WRITTEN", "ANSWERED", "", grounded, verdict, "adjudication",
                ids, citations, matched, 1, 1, false, true, DIGEST, "VERIFY", 0, "fixture", null);
    }

    @Test
    void neverIntersectOrOverwriteTheTwoSidesOfAPair() {
        Split split = positives();
        List<Row> rows = schedule(split);
        Collections.swap(rows, 0, 1);
        withheld(split, rows, Status.INVALID_EVIDENCE);
        rows.set(0, rows.get(1));
        withheld(split, rows, Status.INVALID_EVIDENCE);
        rows.removeLast();
        withheld(split, rows, Status.INVALID_EVIDENCE);
        withheld(new Split("empty", "1", List.of()), List.of(), Status.INVALID_EVIDENCE);
        var repeated = new Split("repeated", "1", List.of(split.cases().getFirst(), split.cases().getFirst()));
        withheld(repeated, schedule(repeated), Status.INVALID_EVIDENCE);
    }

    @Test
    void crashesUnrelatedRefusalsAndBrokenGoldRetainEveryRowWithoutAnEffectEstimate() {
        Split split = positives();
        List<Row> rows = schedule(split);
        rows.set(0, failed("CRASHED", "timeout"));
        withheld(split, rows, Status.INCOMPLETE_TRIAL);
        rows.set(0, failed("UNGROUNDED", null));
        withheld(split, rows, Status.INCOMPLETE_TRIAL);
        for (String defect : List.of("CORPUS_CHANGED", "GOLD_NOT_IN_CORPUS")) {
            rows.set(0, failed(defect, null));
            withheld(split, rows, Status.INVALID_EVIDENCE);
        }
        rows.set(0, new Row("z", "A", "measured", "report.journey.reference.v1",
                "WRITTEN", "ANSWERED", "", true, "UNGROUNDED", "no match",
                List.of(), 0, 0, 1, 1, false, false, "", "", 0, "inconsistent", null));
        withheld(split, rows, Status.INVALID_EVIDENCE);
    }

    private static Row failed(String verdict, String error) {
        return new Row("z", "A", "measured", "", "REFUSED", "", "", false,
                verdict, "fixture reason", List.of(), 0, 0, 3, 2, true, false, "", "",
                0, "permission missing", error);
    }

    private static void withheld(Split split, List<Row> rows, Status status) {
        var report = review(split, rows, SEED);
        assertEquals(status, report.status());
        assertEquals(rows, report.rows());
        assertFalse(report.issues().isEmpty());
        assertTrue(report.summaries().isEmpty());
        assertTrue(report.differences().isEmpty());
        assertNull(report.margin());
    }

    @Test
    void rejectsMissingOrDuplicatedMeasurementsAndMismatchedDataset(@TempDir Path dir) throws Exception {
        var split = positives();
        String json = new ObjectMapper().writeValueAsString(Map.of("domain", "A",
                "arms", List.of("A", "B", "C"), "dataset", split.name(),
                "datasetVersion", split.version(), "rows", schedule(split)));
        Path file = dir.resolve("trial.json");
        Files.writeString(file, json);
        assertEquals(review(split, schedule(split), SEED), read(split, file, SEED));
        Files.writeString(file, json.replace("\"domain\":\"A\"", "\"domain\":\"B\""));
        assertEquals(Status.INVALID_EVIDENCE, read(split, file, SEED).status());
        for (String broken : List.of(json.replace("\"wallNanos\":12,", ""),
                json.replace("\"cpuNanos\":9", "\"cpuNanos\":9,\"cpuNanos\":9"))) {
            assertNotEquals(json, broken);
            Files.writeString(file, broken);
            assertThrows(IOException.class, () -> read(split, file, SEED));
        }
    }

    @Test
    void legacyDevRemainsDescriptiveOnly() throws Exception {
        Path directory = RepositoryPaths.root().resolve("docs-v2/engineering");
        Split dev = Crj01ArmRunner.readSplit(directory.resolve("CRJ-01-DEV-SPLIT.json"));
        var report = read(dev, directory.resolve("CRJ-01-EVIDENCE.json"), SEED);
        assertEquals(Status.DESCRIPTIVE_ONLY, report.status(), report.issues().toString());
        assertEquals(dev.cases().size() * 4, report.rows().size());
        assertEquals(6, report.summaries().getFirst().groundedAnswers().denominator());
        assertNull(report.summaries().getFirst().abstentions().rate());
    }

    @Test
    void aDeniedRequestCannotBecomeANovelCacheMissByClearingTheFlag() {
        var split = positives();
        for (var reason : List.of("permission denied", "{error=method_refused, detail=permission denied}")) {
            var rows = schedule(split);
            rows.set(split.cases().size(), new Row("z", "B", "novel", "", "REFUSED", "", "",
                    false, "UNGROUNDED", "fixture reason", List.of(), 0, 0, 3, 2, false, false,
                    "", "", 0, reason, null));
            withheld(split, rows, Status.INVALID_EVIDENCE);
        }
    }
}
