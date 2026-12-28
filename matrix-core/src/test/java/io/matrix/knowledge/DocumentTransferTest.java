package io.matrix.knowledge;

import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.knowledge.acquisition.DocumentImporter;
import io.matrix.security.NetworkExposure;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A receiving workspace must be able to use the transferred document as evidence. */
class DocumentTransferTest {
    private static final String FILE = "h2-magnetic-anomalies.md";
    private static final String QUESTION = "Given that a magnetometer of the type used on research vessels "
            + "cannot detect a field change of a few nanoTesla, what does a survey of the anomalies "
            + "of the Pacific basin require?";
    private static final String AT = "2026-12-28T00:00:00Z";

    @TempDir Path directory;

    @AfterEach
    void resetNetwork() {
        NetworkExposure.reset();
    }

    private Path document() throws Exception {
        Path file = directory.resolve(FILE);
        try (var in = getClass().getResourceAsStream("/crj01-h2/" + FILE)) {
            Files.copy(in, file);
        }
        return file;
    }

    private void move(KnowledgeWorkbench bench, String from, String to) {
        var resource = new LearningWorkbenchResource();
        resource.workbench = bench;
        try (var response = resource.transfer(from, to)) {
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void reportStillNamesTheReceiversOwnRefutingObservation(boolean selected) throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        String db = directory.resolve("report.sqlite").toString();
        try (var bench = KnowledgeWorkbench.at(db)) {
            var source = bench.importDocument("sender", document(), "en").source();
            if (selected) {
                bench.selectSourceRevision(new SourceRevisionSelection("start", "sender", "magnetism",
                        source.sourceId(), source.contentHash(), null));
            }
            move(bench, "sender", "receiver");
            move(bench, "receiver", "next");
        }
        try (var bench = KnowledgeWorkbench.at(db)) {
            var original = refutation(bench, "sender");
            var moved = refutation(bench, "receiver");
            var next = refutation(bench, "next");
            assertThat(List.of(original, moved, next))
                    .extracting(ArtifactReportResource.RefutingObservation::observationClaimId).doesNotHaveDuplicates();
            for (var row : List.of(moved, next)) {
                assertThat(row.sourceSha256()).isEqualTo(original.sourceSha256());
                assertThat(row.excerpt()).isEqualTo(original.excerpt());
                assertThat(row.segmentSpan()).isEqualTo(original.segmentSpan());
            }
        }
    }

    private ArtifactReportResource.RefutingObservation refutation(KnowledgeWorkbench bench, String space)
            throws Exception {
        var output = Files.createDirectory(directory.resolve(space),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        var route = new ArtifactReportResource();
        route.workbench = bench;
        route.budget = new ComputeBudget(30_000, 30_000, 0, 0);
        route.actions = new ArtifactActionService(true, output.toString());
        route.planner = new ReportJourneyPlanner();
        route.cognitive = new CognitiveService();
        route.cognitive.workbench(bench);
        try (var store = route.cognitive.store();
             var response = route.report(space, new ArtifactReportResource.ReportRequest(
                     QUESTION, null, true, "report-" + space, "INTRODUCTORY"))) {
            assertThat(response.getStatus()).isEqualTo(201);
            var premise = ((ArtifactReportResource.ReportResponse) response.getEntity()).premise();
            assertThat(premise.status()).isEqualTo("REFUTED");
            assertThat(premise.refutingObservations()).hasSize(1);
            var proof = premise.refutingObservations().getFirst();
            assertThat(proof.sourceId()).isEqualTo(DocumentImporter.sourceId(space, proof.sourceSha256()));
            assertThat(proof.observationClaimId())
                    .isEqualTo(DocumentImporter.claimId(space, proof.sourceSha256(), proof.excerpt()));
            assertThat(bench.workspace(space).evidence()).anyMatch(e -> e.id().equals(proof.evidenceId())
                    && e.sourceId().equals(proof.sourceId()) && e.claimId().equals(proof.observationClaimId())
                    && e.excerpt().equals(proof.excerpt()) && e.relation() == EvidenceRelation.SUPPORTS);
            return proof;
        }
    }

    @Test
    void reimportOfTheSameBytesPreservesEveryDocumentKey() throws Exception {
        var path = document();
        var db = directory.resolve("repeat.sqlite").toString();
        try (var bench = KnowledgeWorkbench.at(db)) {
            bench.importDocument("sender", path, "en");
            move(bench, "sender", "receiver");
        }
        try (var bench = KnowledgeWorkbench.at(db)) {
            var first = bench.workspace("receiver");
            var source = first.sources().getFirst();
            assertThat(first.claims()).hasSize(18);
            assertThat(first.representations()).isNotEmpty();
            bench.importDocument("receiver", path, "en");
            var second = bench.workspace("receiver");
            assertThat(keys(second)).isEqualTo(keys(first));
            assertThat(second.claims()).allMatch(c -> SourceObservation.resolve(second, c, source.id()).isPresent());
        }
    }

    private static List<Set<String>> keys(KnowledgeSnapshot view) {
        return List.of(view.sources().stream().map(Source::id).collect(Collectors.toSet()),
                view.concepts().stream().map(Concept::id).collect(Collectors.toSet()),
                view.claims().stream().map(Claim::id).collect(Collectors.toSet()),
                view.evidence().stream().map(Evidence::id).collect(Collectors.toSet()),
                view.representations().stream().map(Representation::id).collect(Collectors.toSet()));
    }

    @Test
    void anOccupiedDocumentKeyRefusesTheTransferBeforeCreatingTheReceiver() throws Exception {
        var db = directory.resolve("conflict.sqlite");
        try (var store = new KnowledgeStore(db)) {
            var source = new DocumentImporter(store).importDocument("sender", document(), "en").source();
            var occupied = new Source(DocumentImporter.sourceId("receiver", source.contentHash()), "third",
                    SourceKind.PUBLICATION, "Other", "other", 50, 50, "Other", AT, null, null);
            store.applyChanges("third", new KnowledgeChanges(List.of(occupied), List.of(), List.of(),
                    List.of(), List.of()));
            assertThatThrownBy(() -> KnowledgeTransfer.transfer(store, "sender", "receiver"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(store.exportWorkspace("third").sources()).containsExactly(occupied);
            assertThat(store.workspaces()).doesNotContain("receiver");
            assertThat(store.isWorkspaceEmpty("receiver")).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void matchingTextAndDigestCannotCreateAMissingObservation(boolean manualSource) {
        var text = "The lighthouse displays a violet signal.";
        var hash = DocumentImporter.sha256(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var sourceId = manualSource ? "manual" : DocumentImporter.sourceId("sender", hash);
        var claimId = manualSource ? DocumentImporter.claimId("sender", hash, text) : "manual";
        var concept = new Concept("concept", "sender", "lighthouse", text, "test", AT);
        var source = new Source(sourceId, "sender", SourceKind.PUBLICATION, "station", "station",
                90, 90, text, AT, hash, null);
        var claim = new Claim(claimId, "sender", concept.id(), text, null,
                ClaimSpan.format("file", io.matrix.contract.Provenance.Span.characters(0, text.length())),
                ClaimStatus.VERIFIED, 1, 1, sourceId, "fixture", "fixture", ClaimWarrant.TESTIMONY,
                DerivationStatus.NOT_DERIVED, AT, AT);
        var link = new Evidence("support", "sender", claimId, sourceId, EvidenceRelation.SUPPORTS, text, 95, AT);
        var original = new KnowledgeSnapshot("sender", "source", List.of(concept), List.of(source),
                List.of(claim), List.of(link), List.of(), List.of(), List.of(), AT);
        assertThat(SourceObservation.resolve(original, claim, sourceId)).isEmpty();
        var moved = KnowledgeTransfer.rekey(original, "receiver");
        assertThat(SourceObservation.resolve(moved, moved.claims().getFirst(), moved.sources().getFirst().id()))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aDocumentLinkNeverSubstitutesForTheInferencesOwnRule(boolean proof) throws Exception {
        var file = directory.resolve("station.txt");
        String fact = "The lighthouse produces a violet signal at night.";
        String basis = "The harbour is the home of the coastal rescue fleet.";
        Files.writeString(file, fact + "\n\n" + basis);
        Path db = directory.resolve("inference.sqlite");
        KnowledgeSnapshot original;
        try (var store = new KnowledgeStore(directory.resolve("fixture.sqlite"))) {
            new DocumentImporter(store).importDocument("sender", file, "en");
            original = store.exportWorkspace("sender");
        }
        var claims = original.claims().stream().map(c -> !fact.equals(c.proposition()) ? c :
                new Claim(c.id(), c.workspaceId(), c.conceptId(), fact, c.scope(), c.context(),
                        ClaimStatus.VERIFIED, 1, c.version(), c.introducedBySourceId(), c.extractionMethod(),
                        "fixture", ClaimWarrant.INFERRED, DerivationStatus.DERIVED_VALID, AT, AT)).toList();
        String target = claims.stream().filter(c -> fact.equals(c.proposition())).findFirst().orElseThrow().id();
        String root = claims.stream().filter(c -> basis.equals(c.proposition())).findFirst().orElseThrow().id();
        var rule = new Derivation("proof", "sender", "signal", "signal", Derivation.Connective.IMPLIES, target,
                List.of(root), DerivationStatus.DERIVED_VALID, AT);
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(new KnowledgeSnapshot("sender", "signals", original.concepts(), original.sources(),
                    claims, original.evidence(), original.representations(), List.of(), List.of(),
                    proof ? List.of(rule) : List.of(), List.of(), List.of(), AT));
            KnowledgeTransfer.transfer(store, "sender", "receiver");
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var archive = bench.workspace("receiver");
            var transferred = archive.claims().stream().filter(c -> fact.equals(c.proposition()))
                    .findFirst().orElseThrow();
            assertThat(transferred.derivationStatus()).isEqualTo(DerivationStatus.DERIVED_VALID);
            assertThat(SourceObservation.resolve(archive, transferred, transferred.introducedBySourceId())).isPresent();
            var response = bench.ask("receiver", "What signal does the lighthouse produce?",
                    AbstractionLevel.INTRODUCTORY);
            assertThat(response.answered()).isEqualTo(proof);
            if (!proof) assertThat(response.abstentionReason()).contains("rule");
            var exercises = bench.generateAssessment("receiver").items();
            assertThat(exercises.stream().anyMatch(i -> i.conceptId().equals(transferred.conceptId())))
                    .isEqualTo(proof);
            assertThat(exercises).anyMatch(i -> !i.conceptId().equals(transferred.conceptId()));
        }
    }

    @Test
    void versionsWithTheSameFileNameKeepBothOfTheirLocalObservations() throws Exception {
        var db = directory.resolve("history.sqlite").toString();
        var file = directory.resolve("gauge.txt");
        var first = "The sensor measures the temperature of the water every ten minutes.";
        var second = "The sensor measures the pressure of the water every ten minutes.";
        try (var bench = KnowledgeWorkbench.at(db)) {
            var old = bench.importDocument("sender", Files.writeString(file, first), "en").source();
            bench.selectSourceRevision(new SourceRevisionSelection("a", "sender", "gauge",
                    old.sourceId(), old.contentHash(), null));
            var replacement = bench.importDocument("sender", Files.writeString(file, second), "en").source();
            bench.selectSourceRevision(new SourceRevisionSelection("b", "sender", "gauge",
                    replacement.sourceId(), replacement.contentHash(), "a"));
            move(bench, "sender", "receiver");
        }
        try (var bench = KnowledgeWorkbench.at(db)) {
            var archive = bench.workspace("receiver");
            assertThat(archive.sources()).hasSize(2);
            assertThat(archive.sourceRevisionSelections()).hasSize(2)
                    .extracting(SourceRevisionSelection::eventId).doesNotContain("a", "b");
            for (var event : archive.sourceRevisionSelections()) {
                var view = SourceRevisionView.project(archive, event.eventId());
                assertThat(view.claims()).hasSize(1);
                var local = SourceObservation.resolve(view, view.claims().getFirst(), event.sourceId()).orElseThrow();
                assertThat(local.source().contentHash()).isEqualTo(event.contentHash());
                assertThat(local.support().excerpt()).isEqualTo(event.previousEventId() == null ? first : second);
            }
            assertThat(SourceRevisionView.project(archive, null).claims())
                    .extracting(Claim::proposition).containsExactly(second);
        }
    }
}
