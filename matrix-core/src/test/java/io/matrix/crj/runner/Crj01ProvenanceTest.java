package io.matrix.crj.runner;

import io.matrix.cognitive.report.ReportJourneyOutcome;
import io.matrix.crj.evidence.DocumentEvidence;
import io.matrix.crj.evidence.SourceSpanOracle;
import io.matrix.knowledge.ArtifactReportResource;
import io.matrix.knowledge.KnowledgeWorkbench;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Crj01ProvenanceTest {
    private static final String FILE = "chamber.txt";
    private static final String FACT = "The chamber contains only argon.";
    private static final String SHA = "1dc114aede865b54d036ec67dcb1ef6357eb340d00049e5132e58e89d1c2c218";

    @Test
    void aSecondDocumentWithTheSameTextCannotEarnCredit(@TempDir Path root) throws Exception {
        var expected = Files.writeString(root.resolve(FILE), FACT + "\n");
        var other = Files.writeString(root.resolve("other.txt"), FACT + "\nThe chamber is cylindrical.\n");
        String workspace = "same-text";
        try (var bench = KnowledgeWorkbench.at(root.resolve("bench.sqlite").toString())) {
            var source = bench.importDocument(workspace, expected, FILE, "en").source();
            var wrong = bench.importDocument(workspace, other, "other.txt", "en").source();
            var claims = bench.workspace(workspace).claims();
            var good = claims.stream().filter(c -> source.sourceId().equals(c.introducedBySourceId())
                    && FACT.equals(c.proposition())).findFirst().orElseThrow();
            var bad = claims.stream().filter(c -> wrong.sourceId().equals(c.introducedBySourceId())
                    && FACT.equals(c.proposition())).findFirst().orElseThrow();
            var gold = new Crj01ArmRunner.Case("same-text", "POSITIVE", "INTRODUCTORY",
                    "What is in the chamber?", "ANSWERED", FILE, SHA, List.of(FACT),
                    List.of(good.id()), "fixture", true, "EPISTEMIC", null);
            var documents = new DocumentEvidence(root, bench.workspace(workspace));
            var answer = response("", List.of());
            var right = new SourceSpanOracle.CitedClaim(good.id(), FACT, "SUPPORTED", source.sourceId());
            var unrelated = new SourceSpanOracle.CitedClaim(bad.id(), FACT, "SUPPORTED", wrong.sourceId());
            for (var suspect : List.of(unrelated,
                    new SourceSpanOracle.CitedClaim(good.id(), FACT, "SUPPORTED", wrong.sourceId()),
                    new SourceSpanOracle.CitedClaim(bad.id(), FACT, "SUPPORTED", source.sourceId()),
                    new SourceSpanOracle.CitedClaim(good.id(), FACT, "SUPPORTED", null),
                    new SourceSpanOracle.CitedClaim(null, FACT, "SUPPORTED", source.sourceId()),
                    new SourceSpanOracle.CitedClaim(good.id(), FACT + " ", "SUPPORTED", source.sourceId()))) {
                var rejected = Crj01ArmRunner.score(gold, answer, List.of(suspect), documents);
                assertFalse(rejected.verdict().grounded(), suspect.toString());
                assertEquals(0, rejected.matched(), suspect.toString());
                assertEquals(1, rejected.citations());
            }
            var mixed = List.of(right, unrelated, right);
            var accepted = Crj01ArmRunner.score(gold, answer, mixed, documents);
            assertTrue(accepted.verdict().grounded());
            assertEquals(1, accepted.matched());
            assertEquals(3, accepted.citations());
            assertThrows(IllegalArgumentException.class, () -> documents.source("other.txt", SHA));
            assertThrows(IllegalArgumentException.class, () -> documents.source(FILE, wrong.contentHash()));

            String foreign = "other-workspace";
            bench.importDocument(foreign, expected, FILE, "en");
            var elsewhere = new DocumentEvidence(root, bench.workspace(foreign));
            var replayed = Crj01ArmRunner.score(gold, answer, List.of(right), elsewhere);
            assertFalse(replayed.verdict().grounded());
            assertEquals(0, replayed.matched());

            Files.writeString(expected, FACT + "\nAltered after import.\n");
            var changed = Crj01ArmRunner.score(gold, answer, mixed, documents);
            assertEquals(SourceSpanOracle.Outcome.CORPUS_CHANGED, changed.verdict().outcome());
            assertEquals(0, changed.matched());
        }
    }

    @Test
    void evaluatesStatusAndManifestBoundProvenanceInSeparateWorkspaces(@TempDir Path root)
            throws Exception {
        Path expected = Files.writeString(root.resolve(FILE), FACT + "\n");
        Path unrelated = Files.writeString(root.resolve("other.txt"), "The chamber is cylindrical.\n");
        String[] sourceIds = new String[2];
        assertAll(
                () -> checkWorkspace(root, "provenance-a", expected, unrelated, sourceIds, 0),
                () -> checkWorkspace(root, "provenance-c", expected, unrelated, sourceIds, 1),
                () -> assertNotEquals(sourceIds[0], sourceIds[1],
                        "canonical IDs must be workspace-local"));
    }

    private static void checkWorkspace(Path root, String workspace, Path expected, Path unrelated,
                                       String[] sourceIds, int index)
            throws Exception {
        try (var bench = KnowledgeWorkbench.at(root.resolve(workspace + ".sqlite").toString())) {
            var source = bench.importDocument(workspace, expected, FILE, "en").source();
            var wrong = bench.importDocument(workspace, unrelated, "other.txt", "en").source();
            sourceIds[index] = source.sourceId();
            assertEquals(SHA, source.contentHash());
            assertNotEquals(source.sourceId(), wrong.sourceId());
            var documents = new DocumentEvidence(root, bench.workspace(workspace));
            var gold = new Crj01ArmRunner.Case("synthetic-refutation", "REFUTED_PREMISE",
                    "INTRODUCTORY", "Since the chamber contains only oxygen, is it empty?",
                    "REFUTED", FILE, SHA, List.of(FACT), List.of(), "fixture", false,
                    "PREMISE", "src-historical-manifest-id");

            assertAll(workspace,
                    () -> assertEquals(SourceSpanOracle.Outcome.DISPOSITION_MATCHED,
                            Crj01ArmRunner.score(gold, response("REFUTED", List.of(source.sourceId())),
                                    List.of(), documents).verdict().outcome(), "correct source"),
                    () -> assertEquals(SourceSpanOracle.Outcome.DISPOSITION_MISMATCHED,
                            Crj01ArmRunner.score(gold, response("REFUTED", List.of(wrong.sourceId())),
                                    List.of(), documents).verdict().outcome(), "unrelated source"),
                    () -> assertEquals(SourceSpanOracle.Outcome.DISPOSITION_MISMATCHED,
                            Crj01ArmRunner.score(gold, response("REFUTED", List.of()),
                                    List.of(), documents).verdict().outcome(), "missing source"),
                    () -> assertEquals(SourceSpanOracle.Outcome.DISPOSITION_MISMATCHED,
                            Crj01ArmRunner.score(gold, response("AMBIGUOUS", List.of(source.sourceId())),
                                    List.of(), documents).verdict().outcome(), "wrong status"));
        }
    }

    private static ArtifactReportResource.JourneyResult response(String status, List<String> sources) {
        var premise = new ArtifactReportResource.PremiseStatus(status, "", "", "", List.of(), sources);
        var body = new ArtifactReportResource.ReportResponse("fixture", "", 1, "WRITTEN", "", "",
                "", List.of(), "ABSTAINED", "", List.of(), List.of(), premise, List.of(), List.of());
        var outcome = new ReportJourneyOutcome("fixture", "", false, "", "WRITTEN", "", "", "",
                "", List.of(), List.of(), false, "", "ABSTAINED", List.of(), status, 0, 0,
                List.of(), List.of());
        return new ArtifactReportResource.JourneyResult(Response.ok(body).build(), outcome);
    }
}
