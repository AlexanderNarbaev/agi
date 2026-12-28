package io.matrix.brain.runtime;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.distill.Distiller;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * RECON-W5 Step 2/3 — DistillationLedger.
 *
 * <p>Append-only NDJSON ledger of every distillation run: input, size, eval
 * deltas, duration, artifact hashes. Legacy measurements and held-out
 * assessments are summarized separately
 * (docs-v2/research/DISTILLATION-LEDGER.md).</p>
 */
public final class DistillationLedger {

    private static final java.util.logging.Logger LOG =
            java.util.logging.Logger.getLogger(DistillationLedger.class.getName());

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    /** Optional on disk for historical entries. Matches are ordered by teacher coordinate. */
    public record Evaluation(String status, int trainingKeys, int unseenKeys, List<Integer> matches) {
        public Evaluation {
            matches = List.copyOf(matches);
            if (trainingKeys < 0 || unseenKeys < 0) throw new IllegalArgumentException("negative key count");
            if ("MEASURED".equals(status)) {
                if (trainingKeys == 0 || unseenKeys == 0 || matches.isEmpty()
                        || matches.stream().anyMatch(n -> n < 0 || n > unseenKeys)) {
                    throw new IllegalArgumentException("invalid held-out counts");
                }
            } else if (!List.of("INSUFFICIENT", "CONFLICTING_LABELS", "NOT_EVALUATED").contains(status)
                    || unseenKeys != 0 || !matches.isEmpty()) {
                throw new IllegalArgumentException("invalid unmeasured result");
            }
        }

        public static Evaluation from(Distiller.Assessment result) {
            return new Evaluation(result.status(), result.trainingKeys(), result.unseenKeys(),
                    result.measured() ? result.outputs().stream().map(Distiller.Output::matches).toList() : List.of());
        }

        public Double mean() {
            return matches.isEmpty() ? null
                    : matches.stream().mapToLong(Integer::longValue).sum() / ((double) matches.size() * unseenKeys);
        }
    }

    /**
     * RECON-W34.4 UNITS. This record mixes quantities in different units and the names alone
     * were not enough to stop them being swapped:
     *
     * <ul>
     *   <li>{@code inputBits} — BYTES of input data consumed by the run.</li>
     *   <li>{@code samplesUsed} — COUNT of samples the run consumed. NOT bytes.</li>
     * </ul>
     *
     * {@code total_inputs_bytes} sums {@code inputBits}. {@code inputsCount()} returns
     * {@code samplesUsed}. An earlier revision had both writers passing them the other way
     * round, which made a byte total report a sample count and vice versa.
     *
     * <p>Historical fields: sourceId, datasetOrPattern, inputBits, samplesUsed,
     * hdcPromoted, birClausesSynthesized, tsetlinLiterals, fidelity,
     * durationMs, timestamp (epoch ms), artifactHash. */
    public record Entry(
        String sourceId,
        String datasetOrPattern,
        int inputBits,
        int samplesUsed,
        int hdcPromoted,
        int birClausesSynthesized,
        int tsetlinLiterals,
        Double fidelity,
        long durationMs,
        long timestampMs,
        String artifactHash,
        Evaluation evaluation
    ) {
        public Entry {
            if (evaluation != null) {
                if (!java.util.Objects.equals(fidelity, evaluation.mean())
                        || (long) evaluation.trainingKeys() + evaluation.unseenKeys() > samplesUsed
                        || (evaluation.unseenKeys() > 0 && evaluation.matches().size() != birClausesSynthesized)) {
                    throw new IllegalArgumentException("inconsistent per-output evaluation");
                }
            } else if (fidelity == null || !Double.isFinite(fidelity)) {
                throw new IllegalArgumentException("missing historical fidelity");
            }
        }

        public Entry(String sourceId, String datasetOrPattern, int inputBits, int samplesUsed, int hdcPromoted,
                     int birClausesSynthesized, int tsetlinLiterals, double fidelity,
                     long durationMs, long timestampMs, String artifactHash) {
            this(sourceId, datasetOrPattern, inputBits, samplesUsed, hdcPromoted, birClausesSynthesized,
                    tsetlinLiterals, fidelity, durationMs, timestampMs, artifactHash, null);
        }

        // Back-compat aliases for older callers (renamed fields).
        public String source() { return sourceId; }
        public int samples() { return samplesUsed; }
        public Double evalDelta() { return fidelity; }
        public int birClauses() { return birClausesSynthesized; }
        public int inputsCount() { return samplesUsed; }
        public int birClausesInduced() { return birClausesSynthesized; }
    }

    private final Path ledgerPath;

    public DistillationLedger(Path ledgerPath) {
        this.ledgerPath = ledgerPath;
    }

    public Path path() { return ledgerPath; }

    /** Three-field usage rows predate complete records. They can never supply a score. */
    private static final class Usage {
        int runs;
        int skipped;
        long bytes;
        long samples;
    }

    private List<Entry> entries(Usage usage) throws java.io.IOException {
        List<Entry> rows = new ArrayList<>();
        if (!Files.exists(ledgerPath)) return rows;
        for (String line : Files.readAllLines(ledgerPath)) {
            if (line.isBlank()) continue;
            try {
                var node = JSON.readTree(line);
                if (node.size() == 3 && node.path("sourceId").isTextual()
                        && node.path("inputBits").isIntegralNumber() && node.path("inputBits").canConvertToInt()
                        && node.path("samplesUsed").isIntegralNumber() && node.path("samplesUsed").canConvertToInt()
                        && node.path("inputBits").intValue() >= 0 && node.path("samplesUsed").intValue() >= 0) {
                    usage.runs++;
                    usage.bytes += node.get("inputBits").intValue();
                    usage.samples += node.get("samplesUsed").intValue();
                    continue;
                }
                for (String key : List.of("inputBits", "samplesUsed", "hdcPromoted", "birClausesSynthesized",
                        "tsetlinLiterals", "durationMs", "timestampMs")) {
                    if (!node.path(key).isIntegralNumber()) throw new IllegalArgumentException("invalid " + key);
                }
                if (!node.path("fidelity").isNumber() && !node.path("fidelity").isNull()) {
                    throw new IllegalArgumentException("invalid fidelity");
                }
                if (node.hasNonNull("evaluation")) {
                    var evaluation = node.path("evaluation");
                    if (!evaluation.path("trainingKeys").isIntegralNumber()
                            || !evaluation.path("unseenKeys").isIntegralNumber()
                            || !evaluation.path("matches").isArray()) {
                        throw new IllegalArgumentException("invalid evaluation counts");
                    }
                    for (var matches : evaluation.path("matches")) {
                        if (!matches.isIntegralNumber()) throw new IllegalArgumentException("non-integer matches");
                    }
                }
                rows.add(JSON.treeToValue(node, Entry.class));
            } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException corrupt) {
                usage.skipped++;
                LOG.warning("Ignoring malformed distillation ledger entry " + usage.skipped + " in " + ledgerPath);
            }
        }
        return rows;
    }

    public synchronized java.util.Map<String, Object> summary() {
        var out = new java.util.LinkedHashMap<String, Object>();
        Usage usage = new Usage();
        boolean failed = false;
        List<Entry> rows;
        try {
            rows = entries(usage);
        } catch (java.io.IOException unreadable) {
            rows = List.of();
            failed = true;
        }
        out.put("runs", rows.size() + usage.runs);
        out.put("usage_only_runs", usage.runs);
        out.put("total_inputs_bytes", usage.bytes + rows.stream().mapToLong(Entry::inputBits).sum());
        out.put("total_inputs_count", usage.samples + rows.stream().mapToLong(Entry::samplesUsed).sum());
        out.put("total_hdc_promoted", rows.stream().mapToLong(Entry::hdcPromoted).sum());
        out.put("total_bir_clauses_induced", rows.stream().mapToLong(Entry::birClausesSynthesized).sum());
        out.put("total_tsetlin_automata_updated", rows.stream().mapToLong(Entry::tsetlinLiterals).sum());
        // Keep the historical metric separate. An old scalar was not a disjoint assessment.
        var legacy = rows.stream().filter(e -> e.evaluation() == null).mapToDouble(Entry::fidelity).summaryStatistics();
        var measured = rows.stream().filter(e -> e.evaluation() != null && e.fidelity() != null)
                .mapToDouble(Entry::fidelity).summaryStatistics();
        out.put("legacy_runs", legacy.getCount());
        if (legacy.getCount() > 0) out.put("mean_eval_delta", legacy.getAverage());
        out.put("held_out_runs", measured.getCount());
        if (measured.getCount() > 0) out.put("held_out_mean", measured.getAverage());
        out.put("unmeasured_runs", rows.size() - measured.getCount() - legacy.getCount());
        out.put("path", ledgerPath.toString());
        if (usage.skipped > 0 || failed) {
            System.err.println("[DistillationLedger] PARTIAL summary: rows skipped=" + usage.skipped
                    + ", read failed=" + failed);
            out.put("partial", true);
            out.put("unparsed_lines", usage.skipped);
            out.put("read_failed", failed);
        }
        return out;
    }

    public synchronized int size() {
        if (!Files.exists(ledgerPath)) return 0;
        try {
            int count = 0;
            for (String line : Files.readAllLines(ledgerPath)) {
                if (line.isBlank() || !line.startsWith("{")) continue;
                count++;
            }
            return count;
        } catch (java.io.IOException t) {
            return -1;
        }
    }

    public synchronized void record(Entry e) throws java.io.IOException {
        append(e);
    }

    public synchronized void append(Entry e) throws java.io.IOException {
        Files.writeString(ledgerPath, JSON.writeValueAsString(e) + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public synchronized List<Entry> readAll() throws java.io.IOException {
        return entries(new Usage());
    }
}
