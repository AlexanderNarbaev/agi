package io.matrix.knowledge.concept;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.knowledge.AbstractionLevel;
import io.matrix.knowledge.Answer;
import io.matrix.knowledge.Claim;
import io.matrix.knowledge.EpistemicPolicy;
import io.matrix.knowledge.KnowledgeRetriever;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.OfflineCitationReview;
import io.matrix.knowledge.OfflineCitationReview.Mode;
import io.matrix.knowledge.OfflineEvidenceComparison;
import io.matrix.knowledge.acquisition.AcquisitionCycle;
import io.matrix.knowledge.acquisition.ClasspathCorpus;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** EPISTEMIC.13 diagnostic on the already inspected C2A v1 split. Never changes the live floor. */
class CitationPathTest {
    private static final int REVIEW_BUDGET = 1;
    private static final String WORKSPACE = "c2a-heldout-plate-tectonics";
    private static final String SPLIT = "docs-v2/engineering/C2A-HELDOUT-SET.json";
    private static final String SHA = "bbb3d2ad630ec610df3dbaae3ec10978d6cbbe740e13604dfd827b56b6872d77";

    // A standalone retrieval can differ from a conversational request for multiple reasons.
    // Do not attribute a divergence to any particular downstream step.
    enum Stage { CITED, RETRIEVED_ONLY, NOT_CITABLE, BELOW_FLOOR, NO_DIRECT_MATCH, UNRESOLVED }

    /** Ranks are one-based. Zero means absent. Coverage is null without a direct scored match. */
    record Trace(String caseId, String claimId, boolean answered, boolean cited,
                 int zeroFloorRank, int defaultRank, Double coverage, Stage stage,
                 int zeroFloorClaims, int defaultClaims, int servedClaims) {}

    record Review(String caseId, boolean eligible, List<OfflineCitationReview.Selection> selections) {}

    record Measurement(String splitSha256, int questions, int negativeAbstentions,
                       double coverageFloor, int reviewBudget, List<Trace> rows, List<Review> reviews) {}

    @Test
    void recordsEachRequiredClaimAcrossTheThreeReadings(@TempDir Path directory) throws Exception {
        var root = RepositoryPaths.root();
        var json = JsonMapper.builder().build();
        var split = Files.readAllBytes(root.resolve(SPLIT));
        assertEquals(SHA, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(split)));
        var cases = json.readTree(split).required("cases");
        double floor = KnowledgeRetriever.configuredMinimumCoverage();
        var rows = new ArrayList<Trace>();
        var reviews = new ArrayList<Review>();
        Set<String> negatives = new HashSet<>();
        Set<String> questions = new HashSet<>();
        Set<String> pairs = new HashSet<>();
        var pool = ClasspathCorpus.extract(AcquisitionCycle.RESEARCH_POOL);
        try (var bench = KnowledgeWorkbench.at(directory.resolve("citation.sqlite").toString())) {
            for (var entry : pool.entries()) {
                var receipt = bench.importDocument(WORKSPACE, entry.path(), entry.file(), entry.language());
                assertEquals(entry.sha256(), receipt.source().contentHash(), entry.file());
            }
            var snapshot = bench.workspace(WORKSPACE);
            Map<String, Claim> claims = new LinkedHashMap<>();
            for (Claim claim : snapshot.claims()) assertNull(claims.put(claim.id(), claim));
            var normal = new KnowledgeRetriever(snapshot, floor);
            var diagnostic = new KnowledgeRetriever(snapshot, RetrievalExperiment.RANKING_FLOOR);
            for (JsonNode item : cases) {
                String id = item.required("id").asText();
                assertTrue(questions.add(id), "Duplicate question " + id);
                String question = item.required("question").asText();
                var level = AbstractionLevel.valueOf(item.required("level").asText());
                // Preserve the conversation order. Both isolated retrievals use the raw question.
                Answer served = bench.ask(WORKSPACE, question, level);
                String kind = item.required("kind").asText();
                if ("NEGATIVE".equals(kind)) {
                    assertFalse(served.answered(), id);
                    assertTrue(served.claims().isEmpty() && served.sources().isEmpty(), id);
                    negatives.add(id);
                }
                if (!"POSITIVE".equals(kind) && !"NEGATIVE".equals(kind)) continue;
                // No gold or acquisition request enters any selection.
                var input = new OfflineEvidenceComparison.Input(snapshot, question, level, floor,
                        REVIEW_BUDGET, null, 0);
                var report = OfflineEvidenceComparison.compare(input);
                assertTrue(report.acquisitionProposals().isEmpty());
                var review = report.citations();
                var standard = ids(normal.answer(question, level));
                verifySelection(id, review, standard, claims);
                reviews.add(new Review(id, review.reviewEligible(), review.selections()));
                if (!"POSITIVE".equals(kind)) continue;
                var zero = ids(diagnostic.answer(question, level));
                var scores = normal.relevance(question).coverage();
                for (var expected : item.required("goldClaims")) {
                    String claimId = expected.required("claimId").asText();
                    assertTrue(pairs.add(id + "/" + claimId), "Repeated gold in " + id);
                    var claim = claims.get(claimId);
                    assertNotNull(claim, id);
                    assertEquals(expected.required("sourceId").asText(), claim.introducedBySourceId(), id);
                    assertEquals(expected.required("proposition").asText(), claim.proposition(), id);
                    boolean cited = served.claims().stream().anyMatch(c -> claim.id().equals(c.id())
                            && claim.proposition().equals(c.proposition())
                            && claim.introducedBySourceId().equals(c.introducedBySourceId()));
                    Double coverage = scores.get(claimId);
                    var stage = classify(cited, standard.contains(claimId), zero.contains(claimId),
                            EpistemicPolicy.isCitable(claim.status()), coverage, floor);
                    if (stage == Stage.BELOW_FLOOR) {
                        // Change only this retriever's cutoff. No global property or workspace update.
                        var at = new KnowledgeRetriever(snapshot, coverage);
                        var above = new KnowledgeRetriever(snapshot, Math.nextUp(coverage));
                        assertTrue(ids(at.answer(question, level)).contains(claimId), id);
                        assertFalse(ids(above.answer(question, level)).contains(claimId), id);
                    }
                    rows.add(new Trace(id, claimId, served.answered(), cited, zero.indexOf(claimId) + 1,
                            standard.indexOf(claimId) + 1, coverage, stage,
                            zero.size(), standard.size(), served.claims().size()));
                }
            }
        } finally {
            try (var files = Files.list(pool.directory())) {
                for (var file : files.toList()) Files.delete(file);
            }
            Files.delete(pool.directory());
        }
        assertEquals(38, questions.size());
        assertEquals(6, negatives.size());
        assertEquals(25, reviews.size());
        assertEquals(33, rows.size());
        assertEquals(19, rows.stream().map(Trace::caseId).distinct().count());
        assertEquals(floor, KnowledgeRetriever.configuredMinimumCoverage());
        var out = Files.createDirectories(root.resolve("matrix-core/build/epistemic"));
        var artifact = Files.createTempDirectory(out, "citation-").resolve("paths.json");
        var measurement = new Measurement(SHA, questions.size(), negatives.size(), floor,
                REVIEW_BUDGET, List.copyOf(rows), List.copyOf(reviews));
        json.writerWithDefaultPrettyPrinter().writeValue(artifact.toFile(), measurement);
        assertEquals(measurement, json.readValue(artifact.toFile(), Measurement.class));
    }

    private static void verifySelection(String id, OfflineCitationReview.Report review,
                                        List<String> standard, Map<String, Claim> claims) {
        var seen = EnumSet.noneOf(Mode.class);
        var reported = new HashSet<String>();
        for (var row : review.rows()) {
            if (row.citedByRetriever()) reported.add(row.claimId());
        }
        assertEquals(new HashSet<>(standard), reported, id);
        for (var selection : review.selections()) {
            assertTrue(seen.add(selection.mode()), id);
            var extra = selection.additionalReviewIds();
            if (selection.mode() == Mode.REFERENCE || !review.reviewEligible()) {
                assertTrue(extra.isEmpty(), id);
            }
            assertTrue(extra.size() <= REVIEW_BUDGET, id);
            for (var candidate : extra) {
                assertFalse(reported.contains(candidate), id);
                assertTrue(EpistemicPolicy.isEstablished(claims.get(candidate).status()), id);
            }
        }
        assertEquals(EnumSet.allOf(Mode.class), seen, id);
    }

    private static Stage classify(boolean cited, boolean standard, boolean zero, boolean citable,
                                  Double coverage, double floor) {
        if (cited) return Stage.CITED;
        if (!citable) return Stage.NOT_CITABLE;
        if (standard) return Stage.RETRIEVED_ONLY;
        if (coverage == null && !zero) return Stage.NO_DIRECT_MATCH;
        if (zero && coverage != null && coverage < floor) return Stage.BELOW_FLOOR;
        return Stage.UNRESOLVED;
    }

    @Test
    void aDiagnosticRankAloneCannotEstablishTheStageOfLoss() {
        double floor = KnowledgeRetriever.DEFAULT_MINIMUM_COVERAGE;
        double below = Math.nextDown(floor);
        assertAll(
                () -> assertEquals(Stage.CITED, classify(true, false, false, true, null, floor)),
                () -> assertEquals(Stage.NOT_CITABLE, classify(false, false, false, false, below, floor)),
                () -> assertEquals(Stage.RETRIEVED_ONLY, classify(false, true, true, true, floor, floor)),
                () -> assertEquals(Stage.BELOW_FLOOR, classify(false, false, true, true, below, floor)),
                () -> assertEquals(Stage.NO_DIRECT_MATCH, classify(false, false, false, true, null, floor)),
                () -> assertEquals(Stage.UNRESOLVED, classify(false, false, true, true, floor, floor)),
                () -> assertEquals(Stage.UNRESOLVED, classify(false, false, true, true, null, floor)));
    }

    private static List<String> ids(Answer answer) {
        return answer.claims().stream().map(Claim::id).toList();
    }
}
