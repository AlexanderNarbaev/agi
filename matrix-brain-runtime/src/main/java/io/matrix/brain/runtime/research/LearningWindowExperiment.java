package io.matrix.brain.runtime.research;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.brain.runtime.EpisodeFeatureExtractor;
import io.matrix.brain.runtime.EpisodeRole;
import io.matrix.brain.runtime.EpisodicLog;
import io.matrix.brain.runtime.EpisodicLog.Entry;
import io.matrix.brain.runtime.KMaxEnforcer;
import io.matrix.brain.runtime.LearningAdmission;
import io.matrix.tsetlin.TsetlinTrainer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static io.matrix.brain.runtime.research.RepresentationComparison.TRAINER_BITS;

/**
 * Offline comparison on one frozen, explicitly organic snapshot. No store, model
 * export or promotion. Holdout IDs must be fixed before studying any labels.
 * Counts describe this copy only. Small or selected logs cannot establish bias.
 */
public final class LearningWindowExperiment {
    public enum Window { TAIL, UNIFORM, STRATIFIED }
    public enum Fold { A_REJECT_WIDE, B_INFORMATIVE, C_XOR_FOLD }
    public enum Target { RETRIEVAL_PROXY, CHECKED_ARITHMETIC }
    public enum Feature {
        TEXT_256(EpisodeFeatureExtractor.DEFAULT_DIM),
        /** Deliberately contains the ingredients of the proxy. Instrument control only. */
        PIPELINE_CONTROL(11);

        private final int bits;
        Feature(int bits) { this.bits = bits; }

        long[] encode(Entry entry) {
            if (this == TEXT_256) {
                // Normalize before entering the encoder, whose default locale is host-dependent.
                return new EpisodeFeatureExtractor(bits).encode(
                        (entry.input() + " " + entry.reply()).toLowerCase(Locale.ROOT));
            }
            long trace = entry.accepted() ? 1L : 0L;
            for (int i = 1; i <= 10; i++) {
                if (entry.confidence() >= i / 10.0) trace |= 1L << i;
            }
            return new long[]{trace};
        }
    }

    public record Mode(Window window, Fold fold, Target target, Feature feature) {
        public Mode {
            Objects.requireNonNull(window);
            Objects.requireNonNull(fold);
            Objects.requireNonNull(target);
            Objects.requireNonNull(feature);
            if (feature == Feature.PIPELINE_CONTROL && target != Target.RETRIEVAL_PROXY) {
                throw new IllegalArgumentException("Pipeline control is restricted to the proxy");
            }
        }
    }

    public enum Status {
        NO_TRAINING_LABELS, WIDE_SOURCE, PROJECTION_EXCEEDS_WIDTH, SINGLE_TRAINING_CLASS,
        NO_HOLDOUT_LABELS, SINGLE_HOLDOUT_CLASS, DESCRIPTIVE_ONLY
    }

    public record Confusion(int tp, int fp, int tn, int fn) {
        public int count() { return tp + fp + tn + fn; }

        public OptionalDouble balancedAccuracy() {
            if (tp + fn == 0 || tn + fp == 0) return OptionalDouble.empty();
            return OptionalDouble.of(((double) tp / (tp + fn) + (double) tn / (tn + fp)) / 2);
        }
    }

    /** The prediction is the production proxy. The reference is arithmetic correctness. */
    public record OutcomeAudit(Confusion proxyAgainstArithmetic, int unknown, int refused) {
        /** C1 diagnosis §7.2 sample floor. This says nothing about representativeness. */
        public boolean meetsSizeFloor() { return proxyAgainstArithmetic.count() >= 200; }
    }

    public record Sample(int eligible, int positives, List<String> selectedIds,
                         int selectedPositives, List<String> scoredIds, long trainerSeed) {
        public Sample {
            selectedIds = List.copyOf(selectedIds);
            scoredIds = List.copyOf(scoredIds);
        }

        /** C1 diagnosis §7.3 sample floor for the label-specific training population. */
        public boolean meetsSizeFloor() { return eligible >= 400; }
    }

    /** Distinct values and values carrying both labels, measured on the selected rows only. */
    public record Loss(int distinctRaw, int distinctPacked, int mixedRaw, int mixedPacked) {}

    public record Scores(Confusion prediction, Confusion majority, Confusion shuffledControl,
                         int shuffledLabelsMoved, Loss trainingLoss) {}

    public record Result(Mode mode, Status status, Sample sample, List<Integer> varyingTrainBits,
                         Optional<Scores> scores) {
        public Result { varyingTrainBits = List.copyOf(varyingTrainBits); }
    }

    private final int excluded;
    private final List<Row> training;
    private final List<Row> holdout;

    private record Row(Entry entry, ArithmeticOutcome outcome) {
        boolean proxy() {
            return entry.accepted()
                    && entry.confidence() >= LearningLabelExperiment.PRODUCTION_LABEL_CONFIDENCE;
        }

        boolean labelled(Target target) {
            return target == Target.RETRIEVAL_PROXY || outcome == ArithmeticOutcome.CORRECT
                    || outcome == ArithmeticOutcome.INCORRECT;
        }

        boolean positive(Target target) {
            return target == Target.RETRIEVAL_PROXY ? proxy() : outcome == ArithmeticOutcome.CORRECT;
        }
    }

    /**
     * Load a frozen snapshot. The sibling ledger must be supplied even when empty, so a
     * partial copy cannot silently release quarantine. Untagged history is excluded.
     * The split is by ID with a second check for repeated or equivalent inputs.
     */
    public LearningWindowExperiment(Path logCopy, Set<String> holdoutIds) {
        Set<String> reserved = Set.copyOf(holdoutIds);
        EpisodicLog log = new EpisodicLog(logCopy);
        if (!Files.isRegularFile(logCopy) || !Files.isRegularFile(log.quarantine().path())) {
            throw new IllegalArgumentException("Provide the copied log and its quarantine ledger");
        }
        List<Entry> all = log.readAll();
        List<Entry> admitted = LearningAdmission.admitted(all, log.quarantine());
        if (log.lastSkippedLines() != 0 || !log.quarantine().readable()) {
            throw new IllegalArgumentException("Incomplete log or quarantine ledger");
        }
        // The storage readers deliberately tolerate missing fields. Missing confidence
        // would silently turn into a negative label. Duplicate roles or operations can
        // also make a parser choose the wrong provenance or quarantine state.
        requireAgreement(logCopy, all, LearningWindowExperiment::agrees);
        requireAgreement(log.quarantine().path(), log.quarantine().events(), (json, event) ->
                event.id().equals(json.path("id").textValue())
                        && event.op().name().equalsIgnoreCase(json.path("op").textValue()));
        Set<String> ids = new HashSet<>();
        for (Entry entry : all) {
            if (entry.id().isBlank() || !ids.add(entry.id())) {
                throw new IllegalArgumentException("Missing or duplicated episode identity");
            }
        }

        List<Row> train = new ArrayList<>();
        List<Row> test = new ArrayList<>();
        Set<String> trainKeys = new HashSet<>();
        Set<String> testKeys = new HashSet<>();
        for (Entry entry : admitted) {
            if (entry.role() == null || !entry.role().organic()) continue;
            if (entry.input().isBlank() || !Double.isFinite(entry.confidence())
                    || entry.confidence() < 0 || entry.confidence() > 1) {
                throw new IllegalArgumentException("Invalid organic observation");
            }
            boolean held = reserved.contains(entry.id());
            (held ? testKeys : trainKeys).add(ArithmeticOutcome.inputKey(entry.input()));
            (held ? test : train).add(new Row(entry,
                    ArithmeticOutcome.check(entry.input(), entry.reply())));
        }
        if (test.size() != reserved.size() || !java.util.Collections.disjoint(trainKeys, testKeys)) {
            throw new IllegalArgumentException("Ineligible holdout or overlapping inputs");
        }
        training = List.copyOf(train);
        holdout = List.copyOf(test);
        excluded = all.size() - training.size() - holdout.size();
    }

    private static boolean agrees(JsonNode json, Entry entry) {
        if (!entry.id().equals(json.path("id").textValue())
                || entry.role() != EpisodeRole.parse(json.path("role").textValue())) return false;
        if (entry.role() == null || !entry.role().organic()) return true;
        return entry.input().equals(json.path("input").textValue())
                && entry.reply().equals(json.path("reply").textValue())
                && json.path("confidence").isNumber()
                && entry.confidence() == json.path("confidence").doubleValue()
                && json.path("accepted").isBoolean()
                && entry.accepted() == json.path("accepted").booleanValue();
    }

    private static <T> void requireAgreement(Path path, List<T> rows, BiPredicate<JsonNode, T> agrees) {
        ObjectMapper parser = new ObjectMapper()
                .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        int index = 0;
        try (var reader = Files.newBufferedReader(path)) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank()) continue;
                if (index >= rows.size() || !agrees.test(parser.readTree(line), rows.get(index++))) {
                    throw new IllegalArgumentException("Missing or ambiguous snapshot fields");
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Unreadable or malformed snapshot", e);
        }
        if (index != rows.size()) throw new IllegalArgumentException("Incomplete snapshot");
    }

    public int excluded() { return excluded; }

    /** Arithmetic validation of the training population, without exposing held-out labels. */
    public OutcomeAudit audit() {
        List<Row> checked = labelled(training, Target.CHECKED_ARITHMETIC);
        int refused = (int) training.stream().filter(r -> r.outcome == ArithmeticOutcome.REFUSED).count();
        return new OutcomeAudit(score(checked, Target.CHECKED_ARITHMETIC, Row::proxy),
                training.size() - checked.size() - refused, refused);
    }

    /** Run one registered arm against the same reserved inputs, without changing the snapshot. */
    public Result run(Mode mode) {
        Target target = mode.target;
        List<Row> eligible = labelled(training, target);
        List<Row> selected = select(eligible, mode.window, target);
        List<Row> test = labelled(holdout, target);
        KMaxEnforcer.enforce(selected.size());
        List<String> ids = identities(selected);
        long seed = seed(ids);
        Sample sample = new Sample(eligible.size(), positives(eligible, target),
                ids, positives(selected, target), identities(test), seed);

        long[][] raw = selected.stream().map(r -> mode.feature.encode(r.entry)).toArray(long[][]::new);
        List<Integer> varying = RepresentationComparison.varyingBits(raw, mode.feature.bits);
        Status status = status(mode, sample, varying.size(), test, target);
        if (status != Status.DESCRIPTIVE_ONLY && status != Status.SINGLE_HOLDOUT_CLASS) {
            return new Result(mode, status, sample, varying, Optional.empty());
        }

        boolean[] labels = new boolean[selected.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = selected.get(i).positive(target);
        boolean[] shuffled = labels.clone();
        RepresentationComparison.shuffle(shuffled, seed);
        int moved = 0;
        for (int i = 0; i < labels.length; i++) if (labels[i] != shuffled[i]) moved++;

        int[] positions = varying.stream().mapToInt(Integer::intValue).toArray();
        long[][] packed = new long[raw.length][];
        int[] indices = new int[raw.length];
        for (int i = 0; i < raw.length; i++) {
            indices[i] = i;
            packed[i] = encode(raw[i], mode.fold, positions);
        }
        Loss loss = new Loss(RepresentationComparison.distinctValues(raw, indices),
                RepresentationComparison.distinctValues(packed, indices),
                RepresentationComparison.crossLabelCollisions(raw, indices, labels),
                RepresentationComparison.crossLabelCollisions(packed, indices, labels));
        boolean majority = sample.selectedPositives * 2 > selected.size();
        Scores scores = new Scores(
                fitAndScore(packed, labels, seed, mode, positions, test),
                score(test, target, row -> majority),
                fitAndScore(packed, shuffled, seed, mode, positions, test), moved, loss);
        return new Result(mode, status, sample, varying, Optional.of(scores));
    }

    private static Status status(Mode mode, Sample sample, int varying, List<Row> test, Target target) {
        if (sample.selectedIds.isEmpty()) return Status.NO_TRAINING_LABELS;
        if (mode.fold == Fold.A_REJECT_WIDE && mode.feature.bits > TRAINER_BITS) {
            return Status.WIDE_SOURCE;
        }
        if (mode.fold == Fold.B_INFORMATIVE && varying > TRAINER_BITS) {
            return Status.PROJECTION_EXCEEDS_WIDTH;
        }
        if (sample.selectedPositives == 0 || sample.selectedPositives == sample.selectedIds.size()) {
            return Status.SINGLE_TRAINING_CLASS;
        }
        if (test.isEmpty()) return Status.NO_HOLDOUT_LABELS;
        int positives = positives(test, target);
        return positives == 0 || positives == test.size()
                ? Status.SINGLE_HOLDOUT_CLASS : Status.DESCRIPTIVE_ONLY;
    }

    private static long[] encode(long[] raw, Fold fold, int[] positions) {
        return switch (fold) {
            case A_REJECT_WIDE -> raw;
            case B_INFORMATIVE -> RepresentationComparison.project(raw, positions);
            case C_XOR_FOLD -> RepresentationComparison.fold(raw);
        };
    }

    private static Confusion fitAndScore(long[][] inputs, boolean[] labels, long seed,
                                         Mode mode, int[] positions, List<Row> test) {
        TsetlinTrainer trainer = RepresentationComparison.trainer(seed);
        trainer.trainBatch(inputs, labels, RepresentationComparison.EPOCHS);
        return score(test, mode.target, row ->
                trainer.predict(encode(mode.feature.encode(row.entry), mode.fold, positions)[0]));
    }

    private static Confusion score(List<Row> rows, Target target, Predicate<Row> prediction) {
        int tp = 0, fp = 0, tn = 0, fn = 0;
        for (Row row : rows) {
            if (prediction.test(row)) {
                if (row.positive(target)) tp++; else fp++;
            } else {
                if (row.positive(target)) fn++; else tn++;
            }
        }
        return new Confusion(tp, fp, tn, fn);
    }

    private static List<Row> labelled(List<Row> rows, Target target) {
        return rows.stream().filter(row -> row.labelled(target)).toList();
    }

    private static int positives(List<Row> rows, Target target) {
        return (int) rows.stream().filter(row -> row.positive(target)).count();
    }

    private static List<String> identities(List<Row> rows) {
        return rows.stream().map(row -> row.entry.id()).toList();
    }

    /** Rank by a fixed digest of unique IDs for sampling without replacement, then restore log order. */
    private static List<Row> select(List<Row> rows, Window window, Target target) {
        int k = KMaxEnforcer.K_MAX;
        if (rows.size() <= k) return rows;
        if (window == Window.TAIL) return rows.subList(rows.size() - k, rows.size());

        record Ranked(Row row, String rank) {}
        MessageDigest digest = digest();
        List<Ranked> ordered = rows.stream().map(row -> new Ranked(row, HexFormat.of().formatHex(
                digest.digest(row.entry.id().getBytes(StandardCharsets.UTF_8)))))
                .sorted(Comparator.comparing(Ranked::rank).thenComparing(r -> r.row.entry.id()))
                .toList();
        int positives = positives(rows, target);
        int posLeft = k, negLeft = k;
        if (window == Window.STRATIFIED && positives > 0 && positives < rows.size()) {
            // Approximate the empirical proportion, reserving one seat for each class.
            posLeft = Math.clamp(Math.round((double) k * positives / rows.size()), 1, k - 1);
            negLeft = k - posLeft;
        }
        Set<String> selected = new HashSet<>();
        for (Ranked candidate : ordered) {
            if (selected.size() == k) break;
            if (candidate.row.positive(target)) {
                if (posLeft == 0) continue;
                posLeft--;
            } else {
                if (negLeft == 0) continue;
                negLeft--;
            }
            selected.add(candidate.row.entry.id());
        }
        return rows.stream().filter(row -> selected.contains(row.entry.id())).toList();
    }

    private static long seed(List<String> ids) {
        MessageDigest digest = digest();
        for (String id : ids) {
            byte[] bytes = id.getBytes(StandardCharsets.UTF_8);
            digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
            digest.update(bytes);
        }
        return ByteBuffer.wrap(digest.digest()).getLong();
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException(absent);
        }
    }
}
