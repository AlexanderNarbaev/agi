package io.matrix.brain.runtime.research;

import io.matrix.brain.runtime.EpisodeFeatureExtractor;
import io.matrix.brain.runtime.EpisodeQuarantine;
import io.matrix.brain.runtime.EpisodeRole;
import io.matrix.brain.runtime.EpisodicLog.Entry;
import io.matrix.brain.runtime.KMaxEnforcer;
import io.matrix.brain.runtime.research.LearningWindowExperiment.*;
import io.matrix.tsetlin.TsetlinTrainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.matrix.brain.runtime.research.ArithmeticOutcome.*;
import static io.matrix.brain.runtime.research.LearningWindowExperiment.Feature.*;
import static io.matrix.brain.runtime.research.LearningWindowExperiment.Fold.*;
import static io.matrix.brain.runtime.research.LearningWindowExperiment.Status.*;
import static io.matrix.brain.runtime.research.LearningWindowExperiment.Target.*;
import static io.matrix.brain.runtime.research.LearningWindowExperiment.Window.*;
import static org.junit.jupiter.api.Assertions.*;

class LearningWindowExperimentTest {
    @TempDir Path dir;
    private Path log;
    private Path ledger;

    @BeforeEach
    void prepare() throws IOException {
        log = dir.resolve("episodes.ndjson");
        ledger = Files.createFile(EpisodeQuarantine.defaultLedgerPath(log));
    }

    private static Entry row(String id, String input, String reply, double confidence) {
        return new Entry(id, input, reply, confidence, true, List.of(), 0, EpisodeRole.ORGANIC);
    }

    private void write(List<Entry> rows) throws IOException {
        Files.write(log, rows.stream().map(Entry::toJson).toList());
    }

    @Test
    void arithmeticJudgesTheAssertionAgainstItsOwnQuestion() {
        assertEquals(CORRECT, check("What is 100 minus 7?", "100 - 7 = 93"));
        assertEquals(CORRECT, check("Compute 6 times -7", "-42"));
        assertEquals(CORRECT, check("8 divided by 2", "4"));
        assertEquals(CORRECT, check("999999999 * 999999999", "999999998000000001"));
        assertEquals(CORRECT, check("What is 009 plus 3?", "3 + 9 = 12"));
        assertEquals(INCORRECT, check("3 + 5", "1 + 7 = 8"));
        assertEquals(INCORRECT, check("3 + 5", "3 + 5 = 9"));
        assertEquals(INCORRECT, check("3 - 5", "2"));
        assertEquals(UNKNOWN, check("1 / 0", "0"));
        assertEquals(UNKNOWN, check("1 / 2", "0"));
        assertEquals(UNKNOWN, check("3 + 5 + 7", "8"));
        assertEquals(UNKNOWN, check("3 + 5", "8 or 9"));
        assertEquals(UNKNOWN, check("1000000000 + 4", "0"));
        assertEquals(REFUSED, check("3 + 5", " "));
    }

    @Test
    void everySourceBitFoldsAsItDoesInTheProductionTrainer() {
        TsetlinTrainer trainer = RepresentationComparison.trainer(0);
        long[] words = new long[4];
        for (int i = 0; i < 256; i++) {
            int word = i / 64;
            words[word] = 1L << (i % 64);
            assertArrayEquals(new long[]{trainer.packForTest(words)}, RepresentationComparison.fold(words));
            words[word] = 0;
        }
        // Identical positions in different lanes cancel, including the top lane of the last word.
        assertArrayEquals(new long[]{0}, RepresentationComparison.fold(new long[]{1L << 15, 0, 0, Long.MIN_VALUE}));
        long[][] varying = {{0, 0, 0, 0}, {1L << 63, 1, 0, 1L << 63}};
        assertEquals(List.of(63, 64, 255), RepresentationComparison.varyingBits(varying, 256));
        assertArrayEquals(new long[]{7}, RepresentationComparison.project(varying[1], new int[]{63, 64, 255}));
    }

    @Test
    void organicAdmissionPrecedesTrainingAndScoring() throws IOException {
        List<Entry> entries = new ArrayList<>();
        for (EpisodeRole role : EpisodeRole.values()) {
            entries.add(new Entry(role.name(), "2+2", "4", 0.9, true, List.of(), 0, role));
        }
        entries.add(row("q", "3+3", "quarantined response", 0.9));
        write(entries);
        Files.writeString(ledger, new EpisodeQuarantine.Event(
                EpisodeQuarantine.Op.QUARANTINE, "q", "research", 1L).toJson());
        String before = Files.readString(log);
        String ledgerBefore = Files.readString(ledger);
        LearningWindowExperiment study = new LearningWindowExperiment(log, Set.of());
        assertEquals(entries.size() - 1, study.excluded());
        assertEquals(new Confusion(1, 0, 0, 0), study.audit().proxyAgainstArithmetic());
        assertEquals(List.of("ORGANIC"), study.run(new Mode(TAIL, C_XOR_FOLD,
                CHECKED_ARITHMETIC, TEXT_256)).sample().selectedIds());
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of("q")));
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of("EVALUATION")));
        assertEquals(before, Files.readString(log));
        assertEquals(ledgerBefore, Files.readString(ledger));

        var signals = LearningLabelExperiment.readObservations(log,
                new StoreGroundingVerifier(Map.of("fact", "unrelated sentence")));
        var quarantined = signals.stream().filter(s -> "q".equals(s.observationId()))
                .findFirst().orElseThrow();
        assertTrue(quarantined.labelled());
        assertFalse(LearningLabelExperiment.learningEligible(quarantined));
        assertTrue(signals.stream().anyMatch(s ->
                "EVALUATION".equals(s.observationId()) && "EXCLUDED".equals(s.learningDisposition())));
        var audit = LearningLabelExperiment.report(List.of(quarantined), 42L, 1);
        assertEquals(List.of(quarantined), audit.signals());
        assertEquals(0, audit.facts().get("labelled"));
        assertTrue(audit.validatedRows().stream().allMatch(r -> r.trainSize() == 0 && r.testSize() == 0));
    }

    @Test
    void freshScratchControlsCannotEnterAnAdmittedCohort() {
        var control = signal(LearningLabelExperiment.SCRATCH_CONTROL);
        var admitted = signal("ADMITTED");
        assertFalse(LearningLabelExperiment.learningEligible(control));
        assertTrue(LearningLabelExperiment.learningEligible(admitted));
        assertThrows(IllegalArgumentException.class,
                () -> LearningLabelExperiment.report(List.of(admitted, control), 42L, 1));
    }

    private static OutcomeSignal signal(String disposition) {
        return new OutcomeSignal(disposition, "fixture", "input", "reply", 0.9, true,
                OutcomeSignal.Provenance.PREDICTION, OutcomeSignal.Provenance.VALIDATION,
                OutcomeSignal.Provenance.LEARNING, OutcomeSignal.Provenance.EVALUATION,
                OutcomeSignal.Outcome.GROUNDED, "fixture", "evidence", disposition, 0, 0, "", false);
    }

    @Test
    void incompleteCopiesAndAmbiguousIdentitiesFailClosed() throws IOException {
        Entry one = row("one", "4+7", "11", 1);
        write(List.of(one, one));
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of()));
        write(List.of(one, row("two", "What is 7 plus 4?", "10", 0.4)));
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of("two")));
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of("absent")));
        Files.writeString(log, "{");
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of()));
        write(List.of(one));
        Files.writeString(ledger, "{");
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of()));
        assertThrows(IllegalStateException.class, () -> LearningLabelExperiment.readObservations(
                log, new StoreGroundingVerifier(Map.of())));
        Files.delete(ledger);
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of()));
    }

    @Test
    void storageDefaultsCannotCreateNegativeLabelsOrReleaseQuarantine() throws IOException {
        String valid = row("one", "1 + 2", "3", 0.7).toJson();
        for (String invalid : List.of(
                valid.replace("\"confidence\":0.7,", ""),
                valid.replace("0.7", "\"missing\""),
                valid.replace("\"accepted\":true,", ""),
                valid.replace("\"organic\"", "\"organic\",\"role\":\"evaluation\""))) {
            assertNotEquals(valid, invalid);
            Files.writeString(log, invalid);
            assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of()));
        }
        Files.writeString(log, valid);
        Files.writeString(ledger, "{\"op\":\"RELEASE\",\"id\":\"one\",\"op\":\"QUARANTINE\"}");
        assertThrows(IllegalArgumentException.class, () -> new LearningWindowExperiment(log, Set.of()));
    }

    @Test
    void confidenceIsASeparateTargetAndMissingEvidenceHasNoBinaryVerdict() throws IOException {
        write(List.of(
                row("tp", "5 - 1", "4", 0.7), row("fp", "5 - 2", "4", 1),
                row("tn", "5 - 3", "3", 0), row("fn", "5 - 4", "1", 0.4),
                row("unknown", "where?", "here", 1), row("refused", "2+2", "", 1)));
        var study = new LearningWindowExperiment(log, Set.of());
        assertEquals(new OutcomeAudit(new Confusion(1, 1, 1, 1), 1, 1), study.audit());
        assertFalse(study.audit().meetsSizeFloor());
        var checked = study.run(new Mode(TAIL, C_XOR_FOLD, CHECKED_ARITHMETIC, TEXT_256));
        assertEquals(NO_HOLDOUT_LABELS, checked.status());
        assertEquals(4, checked.sample().eligible());
        var proxy = study.run(new Mode(TAIL, C_XOR_FOLD, RETRIEVAL_PROXY, TEXT_256));
        assertEquals(6, proxy.sample().eligible());
        assertThrows(IllegalArgumentException.class, () ->
                new Mode(TAIL, C_XOR_FOLD, CHECKED_ARITHMETIC, PIPELINE_CONTROL));
    }

    @Test
    void deterministicWindowsRespectTheCapAndPreserveTheMinorityWhenRequested() throws IOException {
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            entries.add(row("row-" + i, i + "+1", Integer.toString(i + 1), i == 0 ? 0.1 : 1));
        }
        write(entries);
        var study = new LearningWindowExperiment(log, Set.of());
        for (Window window : Window.values()) {
            var mode = new Mode(window, C_XOR_FOLD, RETRIEVAL_PROXY, TEXT_256);
            var result = study.run(mode);
            assertEquals(result, new LearningWindowExperiment(log, Set.of()).run(mode));
            var sample = result.sample();
            assertTrue(sample.meetsSizeFloor());
            assertEquals(399, sample.positives());
            assertEquals(KMaxEnforcer.K_MAX, Set.copyOf(sample.selectedIds()).size());
            if (window == TAIL) {
                assertEquals(SINGLE_TRAINING_CLASS, result.status());
                assertEquals("row-380", sample.selectedIds().getFirst());
                assertEquals(20, sample.selectedPositives());
            } else if (window == STRATIFIED) {
                assertEquals(NO_HOLDOUT_LABELS, result.status());
                assertEquals("row-0", sample.selectedIds().getFirst());
                assertEquals(19, sample.selectedPositives());
            }
        }
        assertTrue(study.audit().meetsSizeFloor());
        var comparison = LearningLabelExperiment.compareWindows(log, Set.of(), RETRIEVAL_PROXY, TEXT_256);
        assertEquals(Window.values().length * Fold.values().length, comparison.size());
        for (var result : comparison) assertEquals(study.run(result.mode()), result);
    }

    @Test
    void policyARejectsTheDeclaredWidthAndPolicyBNeverTruncates() throws IOException {
        StringBuilder sentence = new StringBuilder();
        for (int i = 0; i < 180; i++) sentence.append(" diverse").append(i);
        Entry first = row("a", "short", "reply", 0.1);
        Entry second = row("b", sentence.toString(), "reply", 1);
        write(List.of(first, second, row("c", "held", "reply", 1)));
        var study = new LearningWindowExperiment(log, Set.of("c"));
        var a = study.run(new Mode(TAIL, A_REJECT_WIDE, RETRIEVAL_PROXY, TEXT_256));
        assertEquals(WIDE_SOURCE, a.status());
        assertTrue(a.scores().isEmpty());
        var b = study.run(new Mode(TAIL, B_INFORMATIVE, RETRIEVAL_PROXY, TEXT_256));
        assertEquals(PROJECTION_EXCEEDS_WIDTH, b.status());
        var extractor = new EpisodeFeatureExtractor();
        assertEquals(TsetlinTrainer.countInformativeBits(
                new long[][]{extractor.encode(first), extractor.encode(second)}, 256),
                b.varyingTrainBits().size());
        assertTrue(b.scores().isEmpty());
        var control = study.run(new Mode(TAIL, A_REJECT_WIDE, RETRIEVAL_PROXY, PIPELINE_CONTROL));
        assertEquals(SINGLE_HOLDOUT_CLASS, control.status());
        assertTrue(control.scores().orElseThrow().prediction().balancedAccuracy().isEmpty());
    }

    @Test
    void controlUsesBothPipelineFieldsAndTextNeverSeesThem() {
        Entry accepted = row("a", "2+3", "5", 0.7);
        Entry refused = new Entry("b", "2+3", "5", 0.7, false, List.of(), 0, EpisodeRole.ORGANIC);
        Entry below = row("c", "2+3", "5", 0.69);
        assertArrayEquals(TEXT_256.encode(accepted), TEXT_256.encode(refused));
        assertArrayEquals(TEXT_256.encode(accepted), TEXT_256.encode(below));
        assertEquals(1L, PIPELINE_CONTROL.encode(accepted)[0] ^ PIPELINE_CONTROL.encode(refused)[0]);
        assertEquals(1L << 7, PIPELINE_CONTROL.encode(accepted)[0] ^ PIPELINE_CONTROL.encode(below)[0]);
    }

    @Test
    void aStudyWithoutCheckedRepliesCannotReturnAnArithmeticScore() throws IOException {
        write(List.of(row("q", "outside scope", "unsupported", 0.2)));
        var result = new LearningWindowExperiment(log, Set.of())
                .run(new Mode(UNIFORM, C_XOR_FOLD, CHECKED_ARITHMETIC, TEXT_256));
        assertEquals(NO_TRAINING_LABELS, result.status());
        assertEquals(List.of(), result.sample().selectedIds());
        assertTrue(result.scores().isEmpty());
        assertTrue(new Confusion(0, 0, 0, 0).balancedAccuracy().isEmpty());
        assertEquals(0.5, new Confusion(1, 1, 1, 1).balancedAccuracy().orElseThrow());
    }

    @Test
    void heldOutRepliesCanChangeTheScoreButNeverFitTheProjection() throws IOException {
        List<Entry> data = new ArrayList<>(List.of(row("a", "1+2", "3", 0.1),
                row("b", "1+3", "5", 1), row("c", "1+4", "5", 0.1),
                row("d", "1+5", "7", 1)));
        Set<String> heldOut = Set.of("c", "d");
        write(data);
        var study = new LearningWindowExperiment(log, heldOut);
        for (Fold fold : List.of(B_INFORMATIVE, C_XOR_FOLD)) {
            var mode = new Mode(STRATIFIED, fold, CHECKED_ARITHMETIC, TEXT_256);
            var result = study.run(mode);
            assertEquals(DESCRIPTIVE_ONLY, result.status());
            assertEquals(List.of("a", "b"), result.sample().selectedIds());
            assertEquals(List.of("c", "d"), result.sample().scoredIds());
            assertEquals(2, result.scores().orElseThrow().prediction().count());
            assertEquals(2, result.scores().orElseThrow().shuffledControl().count());
            var loss = result.scores().orElseThrow().trainingLoss();
            assertTrue(loss.distinctRaw() >= loss.distinctPacked());
            if (fold == B_INFORMATIVE) assertEquals(loss.distinctRaw(), loss.distinctPacked());
            assertEquals(new Confusion(0, 0, 1, 1), result.scores().orElseThrow().majority());
            assertEquals(result, study.run(mode));
            data.set(2, row("c", "1+4", "6", 1));
            write(data);
            var changed = new LearningWindowExperiment(log, heldOut).run(mode);
            assertEquals(SINGLE_HOLDOUT_CLASS, changed.status());
            assertEquals(result.sample(), changed.sample());
            assertEquals(result.varyingTrainBits(), changed.varyingTrainBits());
            assertEquals(0, changed.scores().orElseThrow().prediction().tp());
            assertEquals(0, changed.scores().orElseThrow().prediction().fn());
        }
    }
}
