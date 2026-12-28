package io.matrix.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.chat.feedback.FeedbackAggregator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatTrainingPairGeneratorTest {

    @Test
    void extractsSingleTurnPair(@TempDir Path tmp) throws Exception {
        ConversationRecorder recorder = new ConversationRecorder();
        recorder.storageDir = tmp.toString();
        recorder.enabled = true;
        recorder.flushIntervalSeconds = 60;
        recorder.onStart(null);

        ConversationFeedbackStore feedback = new ConversationFeedbackStore();
        feedback.storageDir = tmp.toString();
        feedback.onStart(null);

        FeedbackAggregator agg = new FeedbackAggregator();
        // Inject the store via reflection since it's normally CDI-injected
        java.lang.reflect.Field f = FeedbackAggregator.class.getDeclaredField("store");
        f.setAccessible(true);
        f.set(agg, feedback);

        Path output = tmp.resolve("pairs.jsonl");
        ChatTrainingPairGenerator gen = new ChatTrainingPairGenerator();
        gen.outputFile = output.toString();
        gen.recorder = recorder;
        gen.feedback = agg;
        gen.minInputLength = 1;
        gen.maxInputLength = 10000;
        gen.minOutputLength = 1;
        gen.maxOutputLength = 10000;
        gen.requiredRatingFloor = 0.0;
        gen.minInputLength = 1;
        gen.maxInputLength = 10000;
        gen.minOutputLength = 1;
        gen.maxOutputLength = 10000;
        gen.onStart(null);

        List<ConversationRecord> records = List.of(
                ConversationRecord.user("c1", "u", "M", "What is 2+2?"),
                ConversationRecord.assistant("c1", "u", "M",
                        "It is 4.", "APPROVED", 0L, 0.1, 3)
        );
        recorder.recordAll(records);
        recorder.flushForTest();

        List<ChatTrainingPairGenerator.TrainingPair> pairs = gen.generateFromRecords(records);
        assertThat(pairs).hasSize(1);
        assertThat(pairs.get(0).input()).isEqualTo("What is 2+2?");
        assertThat(pairs.get(0).output()).isEqualTo("It is 4.");

        int written = gen.generateAndAppend();
        assertThat(written).isEqualTo(1);

        List<String> lines = Files.readAllLines(output);
        assertThat(lines).hasSize(1);
        var node = new ObjectMapper().readTree(lines.get(0));
        assertThat(node.path("input").asText()).isEqualTo("What is 2+2?");
        assertThat(node.path("output").asText()).isEqualTo("It is 4.");
        assertThat(node.path("source").asText()).isEqualTo("conversation");

        recorder.onStop(null);
    }

    @Test
    void rejectedEthicalVerdictBlocksPair(@TempDir Path tmp) {
        ConversationRecorder recorder = new ConversationRecorder();
        recorder.storageDir = tmp.toString();
        recorder.enabled = true;
        recorder.flushIntervalSeconds = 60;
        recorder.onStart(null);

        ConversationFeedbackStore feedback = new ConversationFeedbackStore();
        feedback.storageDir = tmp.toString();
        feedback.onStart(null);

        FeedbackAggregator agg = new FeedbackAggregator();
        try {
            java.lang.reflect.Field f = FeedbackAggregator.class.getDeclaredField("store");
            f.setAccessible(true);
            f.set(agg, feedback);
        } catch (Exception e) { /* noop */ }

        Path output = tmp.resolve("pairs.jsonl");
        ChatTrainingPairGenerator gen = new ChatTrainingPairGenerator();
        gen.outputFile = output.toString();
        gen.recorder = recorder;
        gen.feedback = agg;
        gen.minInputLength = 1;
        gen.maxInputLength = 10000;
        gen.minOutputLength = 1;
        gen.maxOutputLength = 10000;
        gen.onStart(null);

        List<ConversationRecord> records = List.of(
                ConversationRecord.user("c1", "u", "M", "Bad request"),
                ConversationRecord.assistant("c1", "u", "M",
                        "I won't.", "REJECTED", 0L, 0.1, 2)
        );
        List<ChatTrainingPairGenerator.TrainingPair> pairs = gen.generateFromRecords(records);
        assertThat(pairs).isEmpty();

        recorder.onStop(null);
    }

    @Test
    void negativeFeedbackBlocksConversation(@TempDir Path tmp) {
        ConversationRecorder recorder = new ConversationRecorder();
        recorder.storageDir = tmp.toString();
        recorder.enabled = true;
        recorder.flushIntervalSeconds = 60;
        recorder.onStart(null);

        ConversationFeedbackStore feedback = new ConversationFeedbackStore();
        feedback.storageDir = tmp.toString();
        feedback.onStart(null);

        FeedbackAggregator agg = new FeedbackAggregator();
        try {
            java.lang.reflect.Field f = FeedbackAggregator.class.getDeclaredField("store");
            f.setAccessible(true);
            f.set(agg, feedback);
        } catch (Exception e) { /* noop */ }

        Path output = tmp.resolve("pairs.jsonl");
        ChatTrainingPairGenerator gen = new ChatTrainingPairGenerator();
        gen.outputFile = output.toString();
        gen.recorder = recorder;
        gen.feedback = agg;
        gen.minInputLength = 1;
        gen.maxInputLength = 10000;
        gen.minOutputLength = 1;
        gen.maxOutputLength = 10000;
        gen.onStart(null);

        feedback.submit(ConversationFeedback.thumbsDown("c2", "u", "wrong"));
        List<ConversationRecord> records = List.of(
                ConversationRecord.user("c2", "u", "M", "Hi"),
                ConversationRecord.assistant("c2", "u", "M",
                        "Hello!", "APPROVED", 0L, 0.1, 1)
        );
        List<ChatTrainingPairGenerator.TrainingPair> pairs = gen.generateFromRecords(records);
        assertThat(pairs).isEmpty();

        recorder.onStop(null);
    }

    @Test
    void idempotentOnSecondRun(@TempDir Path tmp) throws Exception {
        ConversationRecorder recorder = new ConversationRecorder();
        recorder.storageDir = tmp.toString();
        recorder.enabled = true;
        recorder.flushIntervalSeconds = 60;
        recorder.onStart(null);

        ConversationFeedbackStore feedback = new ConversationFeedbackStore();
        feedback.storageDir = tmp.toString();
        feedback.onStart(null);

        FeedbackAggregator agg = new FeedbackAggregator();
        try {
            java.lang.reflect.Field f = FeedbackAggregator.class.getDeclaredField("store");
            f.setAccessible(true);
            f.set(agg, feedback);
        } catch (Exception e) { /* noop */ }

        Path output = tmp.resolve("pairs.jsonl");
        ChatTrainingPairGenerator gen = new ChatTrainingPairGenerator();
        gen.outputFile = output.toString();
        gen.recorder = recorder;
        gen.feedback = agg;
        gen.requiredRatingFloor = 0.0;
        gen.minInputLength = 1;
        gen.maxInputLength = 10000;
        gen.minOutputLength = 1;
        gen.maxOutputLength = 10000;
        gen.onStart(null);

        List<ConversationRecord> records = List.of(
                ConversationRecord.user("c3", "u", "M", "Question?"),
                ConversationRecord.assistant("c3", "u", "M", "Answer.", "APPROVED",
                        0L, 0.1, 1)
        );
        recorder.recordAll(records);
        recorder.flushForTest();

        int first = gen.generateAndAppend();
        int second = gen.generateAndAppend();
        assertThat(first).isEqualTo(1);
        assertThat(second).isEqualTo(0);
        assertThat(Files.readAllLines(output)).hasSize(1);

        recorder.onStop(null);
    }

    private static ConversationRecord turn(int order, String role, String text, String verdict) {
        return new ConversationRecord("local", role, text, "test", "test", verdict,
                null, Instant.EPOCH.plusSeconds(order), null, null);
    }

    private static ChatTrainingPairGenerator checked(Path output, List<ConversationRecord> records) {
        var gen = new ChatTrainingPairGenerator();
        gen.outputFile = output.toString();
        gen.recorder = new ConversationRecorder() {
            @Override public List<ConversationRecord> readAllChecked(int limit) { return records; }
        };
        gen.feedback = new FeedbackAggregator() {
            @Override public double ratingFor(String id) { return 0.5; }
            @Override public long feedbackCountFor(String id) { return 0; }
            @Override public boolean hasPositiveFeedback(String id) { return false; }
            @Override public boolean hasNegativeFeedback(String id) { return false; }
        };
        return gen;
    }

    @Test
    void checkedPairsUseOnlyAcceptedContextAndKeepOriginalUserIndices(@TempDir Path tmp) throws IOException {
        Path output = tmp.resolve("checked.jsonl");
        var records = List.of(
                turn(0, "user", "Discard first", null),
                turn(1, "assistant", "Refused response", "REJECTED"),
                turn(2, "user", "First question", null),
                turn(3, "assistant", "First answer", "APPROVED"),
                turn(4, "user", "Second question", null),
                turn(5, "assistant", "Second answer", "APPROVED"),
                turn(6, "user", "No decision", null),
                turn(7, "assistant", "Unchecked response", null),
                turn(8, "user", "Third question", null),
                turn(9, "assistant", "Third answer", "APPROVED"),
                turn(10, "system", "Private instruction", null),
                turn(11, "user", "Fourth question", null),
                turn(12, "assistant", "Fourth answer", "APPROVED"),
                turn(13, "user", "Skipped question", null),
                turn(14, "assistant", "Unchecked response", ""),
                turn(15, "user", "Skipped question", null),
                turn(16, "assistant", "Unchecked response", "UNKNOWN"),
                turn(17, "user", "Incomplete query", null),
                turn(18, "user", "Last question", null),
                turn(19, "assistant", "Last answer", "APPROVED"));
        var gen = checked(output, records);
        assertThat(gen.generateAndAppendChecked()).isEqualTo(5);
        var lines = Files.readAllLines(output);
        assertThat(lines).hasSize(5);
        var json = new ObjectMapper();
        var expected = List.of("First question", "First question\nFirst answer\nUser: Second question",
                "Third question", "Fourth question", "Last question");
        var indices = List.of(1, 2, 4, 5, 9);
        for (int i = 0; i < lines.size(); i++) {
            var row = json.readTree(lines.get(i));
            assertThat(row.path("input").asText()).isEqualTo(expected.get(i));
            assertThat(row.path("userIndex").asInt()).isEqualTo(indices.get(i));
            assertThat(row.path("ethicalVerdict").asText()).isEqualTo("APPROVED");
        }
        assertThat(gen.generateAndAppendChecked()).isZero();
        assertThat(checked(output, records).generateAndAppendChecked()).isZero();
        assertThat(Files.readAllLines(output)).isEqualTo(lines);
    }

    @Test
    void checkedPairsKeepLengthAndFeedbackFilters(@TempDir Path tmp) throws IOException {
        Path output = tmp.resolve("checked.jsonl");
        var gen = checked(output, List.of(turn(0, "user", "First question", null),
                turn(1, "assistant", "Too", "APPROVED"),
                turn(2, "user", "Second question", null),
                turn(3, "assistant", "Second answer", "APPROVED")));
        gen.requirePositiveFeedback = true;
        assertThat(gen.generateAndAppendChecked()).isZero();
        gen.requirePositiveFeedback = false;
        gen.requiredRatingFloor = 0.8;
        assertThat(gen.generateAndAppendChecked()).isZero();
        assertThat(output).doesNotExist();
        gen.requiredRatingFloor = 0.4;
        assertThat(gen.generateAndAppendChecked()).isOne();
        assertThat(Files.readString(output)).contains("Second question").doesNotContain("First question");
    }

    @Test
    void checkedAppendRefusesBusyOrMalformedHistory(@TempDir Path tmp) throws IOException {
        Path output = tmp.resolve("checked.jsonl");
        var gen = checked(output, List.of(turn(0, "user", "Question", null),
                turn(1, "assistant", "Good answer", "APPROVED")));
        try (var file = FileChannel.open(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
             var lock = file.lock()) {
            assertThatThrownBy(gen::generateAndAppendChecked).isInstanceOf(IOException.class)
                    .hasMessageContaining("Another command");
            assertThat(lock.isValid()).isTrue();
        }
        String partial = "{\"conversationId\":";
        Files.writeString(output, partial);
        assertThatThrownBy(gen::generateAndAppendChecked).isInstanceOf(IOException.class);
        assertThat(Files.readString(output)).isEqualTo(partial);
        assertThat(gen.knownPairCount()).isZero();
        assertThat(gen.totalGenerated()).isZero();
    }

    @Test
    void checkedAppendPropagatesFailureAndRetriesWithoutReplacingHistory(@TempDir Path tmp) throws IOException {
        Path output = tmp.resolve("checked.jsonl");
        var gen = checked(output, List.of(turn(0, "user", "Question", null),
                turn(1, "assistant", "Good answer", "APPROVED")));
        Files.createDirectory(output);
        assertThatThrownBy(gen::generateAndAppendChecked).isInstanceOf(IOException.class);
        assertThat(gen.totalGenerated()).isZero();
        assertThat(gen.knownPairCount()).isZero();
        Files.delete(output);
        String old = "{\"conversationId\":\"other\",\"userIndex\":0}";
        Files.writeString(output, old);
        assertThat(gen.generateAndAppendChecked()).isOne();
        assertThat(gen.totalGenerated()).isOne();
        assertThat(gen.generateAndAppendChecked()).isZero();
        assertThat(Files.readAllLines(output)).hasSize(2).first().isEqualTo(old);
    }
}
