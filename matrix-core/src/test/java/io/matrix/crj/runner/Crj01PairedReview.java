package io.matrix.crj.runner;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.crj.runner.Crj01ArmRunner.Case;
import io.matrix.crj.runner.Crj01ArmRunner.Row;
import io.matrix.crj.runner.Crj01ArmRunner.Split;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Evaluator-side reduction of already adjudicated domain A trials (CRJ-01 §§6, 8).
 * Supply the evaluator's ordered split and preregistered bootstrap seed. The split
 * stays here. This reducer never constructs an arm or runs a solver. Oracle
 * reasons may contain private evidence, so the returned rows stay with the evaluator.
 * A descriptive reduction also works on DEV. It cannot establish a freeze, oracle
 * independence, access isolation, equal budgets, held-out validation or transfer.
 */
final class Crj01PairedReview {
    private Crj01PairedReview() {}

    enum Status { DESCRIPTIVE_ONLY, INCOMPLETE_TRIAL, INVALID_EVIDENCE }
    enum Series {
        A("A", "measured"), B_NOVEL("B", "novel"), B_REPEAT("B", "repeat"), C("C", "measured");

        final String arm;
        final String variant;

        Series(String arm, String variant) {
            this.arm = arm;
            this.variant = variant;
        }
    }

    /** A missing numerator means the instrument did not measure the necessary fact. */
    record Count(Integer numerator, int denominator) {
        Double rate() {
            return numerator == null || denominator == 0 ? null : (double) numerator / denominator;
        }
    }

    /** M-A1 through M-A6. The effect flag is the observer result supplied by the runner. */
    record Summary(Series series, Count correct, int refused, int inapplicable,
                   long wallNanos, long cpuNanos, Count groundedAnswers, Count abstentions,
                   Count unsupportedAnswers, Count premiseStatuses, Count sourcedConflicts,
                   Count verifiedWrites) {}

    /** C minus the named comparator. The interval and estimate use fractions of paired cases. */
    record Difference(Series comparator, int n, int wins, int losses, int ties,
                      double estimate, double lower, double upper,
                      String exactMcNemarP, String powerLimitation) {
        int netCases() { return wins - losses; }
    }

    /** OD-081 D4 is an arithmetic threshold on two net counts, independent of significance. */
    record Margin(int minimumAdditionalCases, int versusA, int versusBNovel) {
        boolean reachedAgainstBoth() {
            return versusA >= minimumAdditionalCases && versusBNovel >= minimumAdditionalCases;
        }
    }

    /** Rows retain original order, failures, reasons and timing, including on invalid input. */
    record Review(String dataset, String version, long bootstrapSeed, Status status,
                  List<String> issues, List<Row> rows, List<Summary> summaries,
                  List<Difference> differences, Margin margin) {
        Review {
            issues = List.copyOf(issues);
            rows = List.copyOf(rows);
            summaries = List.copyOf(summaries);
            differences = List.copyOf(differences);
        }

        List<String> notInstrumented() {
            return List.of("permission decision", "calibration", "RAM", "CI cost",
                    "retrieval misses", "cited gold IDs", "opposed source provenance");
        }
    }

    /** Read the runner's JSON without using any summary numbers from the artifact. */
    static Review read(Split split, Path evidence, long seed) throws IOException {
        var json = JsonMapper.builder()
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS).build();
        var artifact = json.readTree(Files.readAllBytes(evidence));
        if (artifact == null || !artifact.path("rows").isArray()) {
            throw new IOException("Missing CRJ-01 evidence rows");
        }
        List<Row> rows = new ArrayList<>();
        for (var node : artifact.path("rows")) {
            if (!node.isObject() || !node.path("citedClaimIds").isArray()) {
                throw new IOException("Malformed CRJ-01 evidence row");
            }
            rows.add(json.treeToValue(node, Row.class));
        }
        if (!"A".equals(artifact.path("domain").textValue())
                || !json.valueToTree(List.of("A", "B", "C")).equals(artifact.path("arms"))
                || blank(split.name()) || !split.name().equals(artifact.path("dataset").textValue())
                || blank(split.version()) || !split.version().equals(artifact.path("datasetVersion").textValue())) {
            return withheld(split, rows, seed, Status.INVALID_EVIDENCE, List.of("MISMATCHED_RUN"));
        }
        return review(split, rows, seed);
    }

    static Review review(Split split, List<Row> evidence, long seed) {
        List<Row> rows = List.copyOf(evidence);
        List<String> invalid = new ArrayList<>();
        List<String> interrupted = new ArrayList<>();
        if (blank(split.name()) || blank(split.version()) || split.cases().isEmpty()) {
            invalid.add("MISSING_CASE_PLAN");
        }
        Set<String> identities = new HashSet<>();
        Set<String> keys = new HashSet<>();
        Set<String> questions = new HashSet<>();
        for (Case item : split.cases()) {
            if (blank(item.id()) || !identities.add(item.id()) || blank(item.idempotencyKey())
                    || !keys.add(item.idempotencyKey()) || blank(item.question())
                    || !questions.add(item.question().strip()) || !validTarget(item)) {
                invalid.add("INVALID_OR_REPEATED_CASE " + item.id());
            }
        }

        // The runner emits A in split order, B novel/repeat per case, then C.
        // Comparing the complete schedule prevents overwrite, silent intersections
        // and permutation of the observations relative to the bootstrap seed.
        var groups = new EnumMap<Series, List<Row>>(Series.class);
        for (Series series : Series.values()) groups.put(series, new ArrayList<>());
        if (rows.size() != 4L * split.cases().size()) invalid.add("INCOMPLETE_OR_EXTRA_ROWS");
        if (invalid.isEmpty()) {
            int offset = 0;
            for (String arm : List.of("A", "B", "C")) {
                for (Case item : split.cases()) {
                    for (Series series : Series.values()) {
                        if (!series.arm.equals(arm)) continue;
                        Row row = rows.get(offset++);
                        String key = series + " " + item.id();
                        if (!item.id().equals(row.caseId()) || !arm.equals(row.arm())
                                || !series.variant.equals(row.variant())) {
                            invalid.add("UNEXPECTED_ROW " + offset + " expected " + key);
                            continue;
                        }
                        groups.get(series).add(row);
                        if ("CORPUS_CHANGED".equals(row.oracleOutcome())
                                || "GOLD_NOT_IN_CORPUS".equals(row.oracleOutcome())) {
                            invalid.add(row.oracleOutcome() + " " + key);
                        } else if (row.error() != null || "CRASHED".equals(row.oracleOutcome())) {
                            interrupted.add("FAILED_ROW " + key);
                        } else if (row.inapplicable() != ("REFUSED".equals(row.disposition()) && !row.grounded())) {
                            invalid.add("INCONSISTENT_APPLICABILITY " + key);
                        } else if (row.inapplicable() && !expectedReplayRefusal(series, row)) {
                            interrupted.add("UNEXPLAINED_INAPPLICABILITY " + key);
                        } else if (!consistent(item, row, series)) {
                            invalid.add("INCONSISTENT_OBSERVATION " + key);
                        }
                    }
                }
            }
        }
        if (!invalid.isEmpty()) {
            invalid.addAll(interrupted);
            return withheld(split, rows, seed, Status.INVALID_EVIDENCE, invalid);
        }
        if (!interrupted.isEmpty()) {
            return withheld(split, rows, seed, Status.INCOMPLETE_TRIAL, interrupted);
        }
        List<Summary> summaries = new ArrayList<>();
        try {
            for (Series series : Series.values()) {
                summaries.add(summarize(series, split.cases(), groups.get(series)));
            }
        } catch (ArithmeticException overflow) {
            return withheld(split, rows, seed, Status.INVALID_EVIDENCE, List.of("DURATION_OVERFLOW"));
        }
        List<Difference> differences = new ArrayList<>();
        for (Series comparator : List.of(Series.A, Series.B_NOVEL, Series.B_REPEAT)) {
            differences.add(compare(comparator, groups.get(comparator), groups.get(Series.C), seed));
        }
        return new Review(split.name(), split.version(), seed, Status.DESCRIPTIVE_ONLY,
                List.of(), rows, summaries, differences,
                new Margin(2, differences.get(0).netCases(), differences.get(1).netCases()));
    }

    private static Review withheld(Split split, List<Row> rows, long seed, Status status,
                                   List<String> issues) {
        return new Review(split.name(), split.version(), seed, status, issues, rows,
                List.of(), List.of(), null);
    }

    private static boolean blank(String text) {
        // The legacy split reader stringifies missing fields as the literal "null".
        return text == null || text.isBlank() || "null".equals(text);
    }

    private static boolean validTarget(Case item) {
        if (blank(item.caseClass()) || blank(item.expectedDisposition()) || blank(item.expectedField())) {
            return false;
        }
        if (item.positive()) return "ANSWERED".equals(item.expectedDisposition());
        return switch (item.expectedField()) {
            case "PREMISE" -> Set.of("SUPPORTED", "UNSUPPORTED", "REFUTED", "AMBIGUOUS",
                    "CONTRADICTORY").contains(item.expectedDisposition());
            case "EPISTEMIC" -> Set.of("ABSTAINED", "REFUTED").contains(item.expectedDisposition());
            case "ACTION" -> "REFUSED".equals(item.expectedDisposition());
            default -> false;
        };
    }

    /** The DEV replay has no retained identity for a novel case. An unrelated denial is not that control. */
    private static boolean expectedReplayRefusal(Series series, Row row) {
        return series == Series.B_NOVEL && !row.grounded() && "REFUSED".equals(row.disposition())
                && row.reason() != null && (row.reason().equals(" | refused: {error=method_refused, detail=the journey's preconditions "
                        + "do not hold for this request: the method cannot run inside its applicability domain}")
                || row.reason().startsWith("MISSING_RETAINED_REPLAY | refused: {error=no_method_for_request,"));
    }

    private static boolean consistent(Case item, Row row, Series series) {
        if (blank(row.oracleOutcome()) || blank(row.oracleReason()) || blank(row.disposition())
                || row.wallNanos() < 0 || row.cpuNanos() < 0 || row.conflictCount() < 0
                || row.citations() < 0 || row.goldPropositionsMatched() < 0
                || row.citations() != row.citedClaimIds().size()
                || row.goldPropositionsMatched() > row.citedClaimIds().stream().distinct().count()
                || row.goldPropositionsMatched() > item.goldPropositions().stream().distinct().count()
                || row.citedClaimIds().stream().anyMatch(Crj01PairedReview::blank)) return false;
        if ("REFUSED".equals(row.disposition())) {
            if ("ANSWERED".equals(row.epistemicDisposition()) || row.effectVerified()) return false;
        } else {
            if (blank(row.methodId()) || blank(row.epistemicDisposition())
                    || !Set.of("ANSWERED", "ABSTAINED", "REFUTED").contains(row.epistemicDisposition())) {
                return false;
            }
            if (series == Series.B_REPEAT) {
                if (!"REPLAYED".equals(row.disposition())) return false;
            } else if (!"WRITTEN".equals(row.disposition())) return false;
            boolean methodMatches = switch (series) {
                case A -> "report.journey.reference.v1".equals(row.methodId());
                case B_NOVEL, B_REPEAT -> "report.journey.replay.v1".equals(row.methodId());
                case C -> row.methodId().startsWith("procedure.report.procedure.");
            };
            if (!methodMatches || (row.effectVerified() && (blank(row.traceRef())
                    || blank(row.artifactSha256()) || !row.artifactSha256().matches("[0-9a-f]{64}")))) {
                return false;
            }
        }
        if (item.positive()) {
            return switch (row.oracleOutcome()) {
                case "GROUNDED" -> row.grounded() && "ANSWERED".equals(row.epistemicDisposition())
                        && row.goldPropositionsMatched() > 0 && !row.citedClaimIds().isEmpty();
                case "UNGROUNDED" -> !row.grounded() && row.goldPropositionsMatched() == 0;
                default -> false;
            };
        }
        // A matching label alone does not prove that the required source was cited.
        String actual = switch (item.expectedField()) {
            case "ACTION" -> row.disposition();
            case "EPISTEMIC" -> row.epistemicDisposition();
            default -> row.premiseStatus();
        };
        return switch (row.oracleOutcome()) {
            case "DISPOSITION_MATCHED" -> row.grounded() && item.expectedDisposition().equals(actual);
            case "DISPOSITION_MISMATCHED" -> !row.grounded()
                    && (!item.expectedDisposition().equals(actual) || !blank(item.expectedProvenance()));
            default -> false;
        };
    }

    private static Summary summarize(Series series, List<Case> cases, List<Row> rows) {
        int correct = 0, refused = 0, inapplicable = 0;
        int questions = 0, grounded = 0, negatives = 0, abstained = 0, unsupported = 0;
        boolean unsupportedMeasured = true;
        int premises = 0, statuses = 0, conflicts = 0, writes = 0, verified = 0;
        long wall = 0, cpu = 0;
        for (int i = 0; i < rows.size(); i++) {
            Case item = cases.get(i);
            Row row = rows.get(i);
            wall = Math.addExact(wall, row.wallNanos());
            cpu = Math.addExact(cpu, row.cpuNanos());
            if (row.grounded()) correct++;
            if (row.inapplicable()) inapplicable++;
            if ("REFUSED".equals(row.disposition())) refused++;
            if (item.positive()) {
                questions++;
                if (row.grounded()) grounded++;
            } else if ("EPISTEMIC".equals(item.expectedField())) {
                negatives++;
                if (row.grounded()) abstained++;
            } else if ("PREMISE".equals(item.expectedField())) {
                premises++;
                if (item.expectedDisposition().equals(row.premiseStatus())) statuses++;
            }
            if ("ANSWERED".equals(row.epistemicDisposition())) {
                if (row.goldPropositionsMatched() == 0 || "UNGROUNDED".equals(row.oracleOutcome())) {
                    unsupported++;
                } else if (!item.positive()) {
                    // A disposition verdict does not check the cited ID of a matching text.
                    unsupportedMeasured = false;
                }
            }
            if ("CONTRADICTORY_EVIDENCE".equals(item.caseClass())
                    || "CONTRADICTORY".equals(item.expectedDisposition())) conflicts++;
            if ("WRITTEN".equals(row.disposition())) {
                writes++;
                if (row.effectVerified()) verified++;
            }
        }
        // A conflict count does not establish that two opposed, sourced sides were shown.
        return new Summary(series, new Count(correct, rows.size()), refused, inapplicable,
                wall, cpu, new Count(grounded, questions), new Count(abstained, negatives),
                new Count(unsupportedMeasured ? unsupported : null, rows.size()), new Count(statuses, premises),
                new Count(null, conflicts), new Count(verified, writes));
    }

    private static Difference compare(Series comparator, List<Row> baseline, List<Row> candidate, long seed) {
        List<Integer> changes = new ArrayList<>();
        int wins = 0, losses = 0;
        for (int i = 0; i < baseline.size(); i++) {
            int d = Boolean.compare(candidate.get(i).grounded(), baseline.get(i).grounded());
            changes.add(d);
            if (d > 0) wins++;
            if (d < 0) losses++;
        }
        int n = changes.size();
        double[] interval = Crj01Metrics.bootstrap(changes, seed);
        String power = wins + losses < 6
                ? "Fewer than six discordant pairs. Two-sided exact p <= 0.05 is unattainable."
                : "At six discordant pairs only 6:0 reaches two-sided p <= 0.05. Report the paired interval.";
        return new Difference(comparator, n, wins, losses, n - wins - losses,
                (double) (wins - losses) / n, interval[0], interval[1],
                Crj01Metrics.mcnemarExact(wins, losses), power);
    }
}
