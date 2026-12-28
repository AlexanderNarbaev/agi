package io.matrix.crj.evidence;

import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.crj.runner.Crj01FreezeRecord;
import io.matrix.knowledge.EpistemicPolicy;
import io.matrix.knowledge.EvidenceRelation;
import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.SourceRevisionView;
import io.matrix.knowledge.acquisition.DocumentImporter;
import io.matrix.knowledge.acquisition.TextDocumentExtractor;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/** Independent reimport of the public H2 files. No requests, learning or score changes. */
class CRJ01H2ClaimLocationsTest {
    private static final String SPACE = "h2-isolated";
    private static final List<String> FILES = List.of("h2-magnetic-anomalies.md",
            "h2-spreading-rate.md", "h2-deep-trenches.md", "h2-hydrothermal-vents.md");

    private record Reading(String file, String sourceId, String proposition, String status,
                           ClaimLocationReview location) {}

    @Test
    void reopensAndChecksEveryPublicClaim(@TempDir Path directory) throws Exception {
        var json = JsonMapper.builder().build();
        var root = RepositoryPaths.root();
        byte[] split = Files.readAllBytes(root.resolve("docs-v2/engineering/CRJ-01-H2-DEV-SPLIT.json"));
        var data = json.readTree(split);
        assertThat(data.required("sealed").asBoolean(true)).isFalse();
        Map<String, String> pins = new TreeMap<>();
        for (var item : data.required("cases")) {
            String file = item.required("corpusFile").asText();
            String pin = item.required("corpusSha256").asText();
            assertThat(pins.computeIfAbsent(file, key -> pin)).isEqualTo(pin);
        }
        assertThat(pins.keySet()).containsExactlyInAnyOrderElementsOf(FILES);
        String database = directory.resolve("audit.sqlite").toString();
        Map<String, Reading> first;
        try (var bench = KnowledgeWorkbench.at(database)) {
            for (String file : FILES) {
                Path path = directory.resolve(file);
                try (var in = getClass().getResourceAsStream("/crj01-h2/" + file)) {
                    Files.copy(in, path);
                }
                assertThat(DocumentImporter.sha256(Files.readAllBytes(path))).isEqualTo(pins.get(file));
                bench.importDocument(SPACE, path, file, "en");
            }
            first = inspect(directory, pins, bench.workspace(SPACE));
        }
        try (var bench = KnowledgeWorkbench.at(database)) {
            var reopened = inspect(directory, pins, bench.workspace(SPACE));
            assertThat(reopened).isEqualTo(first);
            var draft = Crj01FreezeRecord.draft(root, "CRJ-01-H2-LOCATIONS.json");
            json.writerWithDefaultPrettyPrinter().writeValue(draft.toFile(), new TreeMap<>(Map.of(
                    "sealed", false, "splitSha256", DocumentImporter.sha256(split),
                    "workspace", SPACE, "documents", pins, "claims", reopened)));
        }
    }

    private static Map<String, Reading> inspect(Path directory, Map<String, String> pins,
                                                 KnowledgeSnapshot archive) throws Exception {
        var view = SourceRevisionView.project(archive, null);
        var evidence = new DocumentEvidence(directory, view);
        Map<String, Reading> result = new TreeMap<>();
        assertThat(view.sources()).hasSize(FILES.size());
        for (String file : FILES) {
            String digest = pins.get(file);
            var source = evidence.source(file, digest);
            String text = TextDocumentExtractor.normalize(Files.readString(directory.resolve(file)));
            int size = text.codePointCount(0, text.length());
            var claims = view.claims().stream().filter(c -> source.id().equals(c.introducedBySourceId())).toList();
            assertThat(claims).isNotEmpty();
            for (var claim : claims) {
                assertThat(claim.workspaceId()).isEqualTo(SPACE);
                assertThat(claim.id()).isEqualTo(DocumentImporter.claimId(SPACE, digest, claim.proposition()));
                assertThat(EpistemicPolicy.isCitable(claim.status())).isTrue();
                assertThat(SourceRevisionView.awaitingRevalidation(claim)).isFalse();
                assertThat(view.evidence()).anyMatch(e -> SPACE.equals(e.workspaceId())
                        && e.relation() == EvidenceRelation.SUPPORTS && claim.id().equals(e.claimId())
                        && source.id().equals(e.sourceId()) && claim.proposition().equals(e.excerpt()));
                var check = ClaimLocationReview.inspect(text, claim.proposition(), claim.context());
                var literal = check.uniqueLiteral();
                assertThat(literal).as(claim.id()).isNotNull();
                // Keep the known final-segment overrun visible. A future exact interval also passes.
                assertThat(check.stored()).isNotNull();
                assertThat(check.stored().start()).isLessThanOrEqualTo(literal.start());
                assertThat(check.stored().end()).isBetween(literal.end(), size + 1L);
                assertThat(result.put(claim.id(), new Reading(file, source.id(), claim.proposition(),
                        claim.status().name(), check))).isNull();
            }
        }
        assertThat(result).hasSize(view.claims().size());
        return result;
    }
}
