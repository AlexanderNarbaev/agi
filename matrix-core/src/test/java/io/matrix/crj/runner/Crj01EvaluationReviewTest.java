package io.matrix.crj.runner;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.crj.microworld.LampTruthOracle;
import io.matrix.knowledge.acquisition.DocumentImporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.matrix.crj.runner.Crj01EvaluationReview.*;
import static io.matrix.crj.runner.Crj01PartitionReview.*;
import static org.junit.jupiter.api.Assertions.*;

class Crj01EvaluationReviewTest {
    private final ObjectMapper json = new ObjectMapper();
    private final Map<Pin, String> pins = new EnumMap<>(Pin.class);
    private final Map<Role, Assignment> roles = new EnumMap<>(Role.class);

    Crj01EvaluationReviewTest() {
        for (Pin pin : Pin.values()) pins.put(pin, "a".repeat(64));
        for (Role role : Role.values()) {
            roles.put(role, new Assignment(role.name(), "fixture-model", role.name(),
                    "isolated fixture", Exposure.ASSIGNED_MATERIAL_ONLY, "self-report", "synthetic"));
        }
    }

    private byte[] plan(Mode mode, int threshold, int budgetB) throws Exception {
        return json.writeValueAsBytes(new Manifest(mode, "fixture", "b".repeat(40), "c".repeat(40),
                pins, roles, "controls", "fixture-builder", "1.0.0", "2026-11-22",
                Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe), List.of("A", "B", "C"),
                Map.of("A", ComputeBudget.millis(100), "B", ComputeBudget.millis(budgetB),
                        "C", ComputeBudget.millis(100)), 3, 5, pilotSeeds(), threshold,
                true, true, true, true));
    }

    private Receipt receipt(byte[] bytes, long first) throws Exception {
        return new Receipt(Crj01FreezeRecord.sha256(bytes), Role.FREEZING_REVIEWER.name(),
                2, first, "fixture", "b".repeat(40), "c".repeat(40), Map.copyOf(pins));
    }

    @Test
    void publicationIsNecessaryAndADigestCannotCreateIsolation() throws Exception {
        var check = Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe);
        byte[] original = plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100);
        assertEquals(Status.RECORD_CONSISTENT, inspect(original, receipt(original, 3), check).status());
        assertEquals(Status.DEV_ONLY, inspect(plan(Mode.DEV, 2, 100), null, check).status());
        assertEquals(Status.BLOCKED, inspect(original, null, check).status());
        assertEquals(Status.VOID, inspect(original, receipt(original, 2), check).status());
        assertEquals(Status.VOID, inspect(original, receipt(original, 3),
                new LampTruthOracle().crosscheck(Map.of())).status());
        roles.put(Role.CASE_AUTHOR, roles.get(Role.IMPLEMENTER));
        byte[] overlap = plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100);
        assertEquals("CHANGED_FREEZE", inspect(overlap, receipt(original, 3), check).reason());
        assertEquals("ROLE_OVERLAP_OR_EXPOSURE", inspect(overlap, receipt(overlap, 3), check).reason());
    }

    @Test
    void devTrafficCannotConsumeReservedSeedsOrChangeThePilot() throws Exception {
        assertEquals(18, pilotSeeds().size());
        var runner = new Crj01DomainBRunner(ComputeBudget.millis(100));
        assertThrows(IllegalArgumentException.class, () -> runner.run(Crj01DomainBRunner.DEV_EPISODES + 1));
        var plan = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(
                plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100));
        plan.withArray("episodeSeeds").set(0, com.fasterxml.jackson.databind.node.LongNode.valueOf(1001L));
        byte[] reused = json.writeValueAsBytes(plan);
        assertEquals(Status.VOID, inspect(reused, receipt(reused, 3),
                Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe)).status());
    }

    @Test
    void missingScorerUnequalBudgetAndRetunedThresholdRemainIneligible() throws Exception {
        var check = Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe);
        for (byte[] plan : List.of(plan(Mode.SINGLE_OWNER_AI_ASSISTED, 1, 100),
                plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 90))) {
            assertEquals(Status.VOID, inspect(plan, receipt(plan, 3), check).status());
        }
        pins.remove(Pin.SCORER);
        byte[] incomplete = plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100);
        assertEquals(Status.BLOCKED, inspect(incomplete, receipt(incomplete, 3), check).status());
    }

    // Synthetic data, not an evaluation set. The validator consumes the regular
    // corpus manifest shape and obtains claims from the production importer.
    private Path inputs(Path dir, boolean leak) throws Exception {
        Path input = Files.createDirectory(dir.resolve("inputs"));
        String fact = "The chamber is cylindrical.";
        byte[] raw = (fact + "\n").getBytes(StandardCharsets.UTF_8);
        String digest = Crj01FreezeRecord.sha256(raw);
        Files.write(input.resolve(digest), raw);
        var entry = json.createObjectNode();
        entry.put("file", "example.txt").put("format", "TXT").put("language", "en")
                .put("licence", "fixture").put("licenceUrl", "https://example.invalid/licence")
                .put("sourceUrl", "https://example.invalid/source").put("revision", "fixture")
                .put("accessedAt", "2026-12-28").put("attribution", "synthetic control")
                .put("bytes", raw.length).put("sha256", digest);
        byte[] corpus = json.writeValueAsBytes(Map.of("entries", List.of(entry)));
        Files.write(input.resolve("corpus-manifest.json"), corpus);
        pins.put(Pin.THIRD_CORPUS_MANIFEST, Crj01FreezeRecord.sha256(corpus));

        var old = new EnumMap<Previous, History>(Previous.class);
        for (var group : Previous.values()) {
            old.put(group, new History(List.of("archive " + group), Set.of("prior claim"),
                    Set.of("archive"), Set.of(leak && group == Previous.TRAINING ? digest : "0".repeat(64))));
        }
        String workspace = "fixture";
        var span = new Span(digest, DocumentImporter.sourceId(workspace, digest),
                DocumentImporter.claimId(workspace, digest, fact), 0, fact);
        var cases = new ArrayList<Item>();
        for (int i = 0; i < pilotSeeds().size(); i++) {
            cases.add(new Item("case-" + i, Kind.values()[i % Kind.values().length],
                    "Example " + i + " question?", "key-" + i, List.of(span)));
        }
        byte[] dataset = json.writerWithDefaultPrettyPrinter().writeValueAsBytes(
                new Crj01PilotReview.Dataset("fixture", 3, workspace, old, cases));
        Files.write(input.resolve("dataset.json"), dataset);
        pins.put(Pin.FULL_FILE, Crj01FreezeRecord.sha256(dataset));
        pins.put(Pin.DATASET, Crj01FreezeRecord.sha256(
                (json.writeValueAsString(cases) + "\n").getBytes(StandardCharsets.UTF_8)));
        for (Pin pin : Pin.values()) {
            if (pin == Pin.FULL_FILE || pin == Pin.DATASET || pin == Pin.THIRD_CORPUS_MANIFEST) continue;
            byte[] bytes = ("fixture " + pin).getBytes(StandardCharsets.UTF_8);
            Files.write(input.resolve(pin.name()), bytes);
            pins.put(pin, Crj01FreezeRecord.sha256(bytes));
        }
        publishFixture(input, Mode.SINGLE_OWNER_AI_ASSISTED);
        return input;
    }

    private void publishFixture(Path input, Mode mode) throws Exception {
        byte[] published = plan(mode, 2, 100);
        Files.write(input.resolve("manifest.json"), published);
        json.writeValue(input.resolve("receipt.json").toFile(), receipt(published, 3));
    }

    @Test
    void reproducesImportAndRequiresANewPrivateDirectory(@TempDir Path dir) throws Exception {
        Path input = inputs(dir, false);
        Path scratch = dir.resolve("scratch");
        var result = Crj01PilotReview.inspect(input, scratch);
        assertTrue(result.consistent(), result::toString);
        assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(scratch)));
        assertTrue(Files.isRegularFile(scratch.resolve("workspace.sqlite")));
        assertFalse(Crj01PilotReview.inspect(input, scratch).consistent());
        assertFalse(Crj01PilotReview.inspect(input, input.resolve("output")).consistent());
        assertFalse(Files.exists(input.resolve("output")));
        assertEquals(result, Crj01PilotReview.inspect(input, dir.resolve("repeat")));
    }

    @Test
    void agreeingPublicRecordsCannotExcuseAChangedInput(@TempDir Path dir) throws Exception {
        Path input = inputs(dir, false);
        Path scratch = dir.resolve("scratch");
        try (var files = Files.list(input)) {
            for (Path file : files.sorted().toList()) {
                if (Set.of("manifest.json", "receipt.json").contains(file.getFileName().toString())) continue;
                byte[] before = Files.readAllBytes(file);
                byte[] after = before.clone();
                after[0] ^= 1;
                Files.write(file, after);
                var result = Crj01PilotReview.inspect(input, scratch);
                assertFalse(result.consistent(), file::toString);
                assertFalse(Files.exists(scratch));
                Files.write(file, before);
            }
        }
        // Recompute the public record and the receipt together, keeping only
        // the independently derived compact case digest wrong.
        pins.put(Pin.DATASET, "0".repeat(64));
        publishFixture(input, Mode.SINGLE_OWNER_AI_ASSISTED);
        assertEquals(List.of("MISMATCH_DATASET"), Crj01PilotReview.inspect(input, scratch).issues());
        assertFalse(Files.exists(scratch));
    }

    @Test
    void matchingDigestsDoNotOverrideTrainingOverlap(@TempDir Path dir) throws Exception {
        Path input = inputs(dir, true);
        assertEquals(List.of("REUSED_DOCUMENT"),
                Crj01PilotReview.inspect(input, dir.resolve("scratch")).issues());
    }

    @Test
    void publicCheckPrecedesPrivateReadsAndDiagnosticsContainNoGold(@TempDir Path dir) throws Exception {
        Path input = inputs(dir, false);
        Path scratch = dir.resolve("scratch");
        publishFixture(input, Mode.DEV);
        Files.delete(input.resolve("dataset.json"));
        assertEquals(List.of("INSPECTED_INPUTS"), Crj01PilotReview.inspect(input, scratch).issues());
        byte[] malformed = "{\"private control text\":".getBytes(StandardCharsets.UTF_8);
        Files.write(input.resolve("dataset.json"), malformed);
        pins.put(Pin.FULL_FILE, Crj01FreezeRecord.sha256(malformed));
        publishFixture(input, Mode.SINGLE_OWNER_AI_ASSISTED);
        var error = assertThrows(IllegalStateException.class, () ->
                Crj01PilotReview.main(new String[]{input.toString(), scratch.toString()}));
        assertEquals("UNREADABLE_OR_INVALID_INPUT", error.getMessage());
        assertNull(error.getCause());
        assertFalse(Files.exists(scratch));
    }
}
