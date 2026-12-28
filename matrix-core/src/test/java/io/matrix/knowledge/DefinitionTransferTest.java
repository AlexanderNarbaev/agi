package io.matrix.knowledge;

import io.matrix.knowledge.acquisition.DocumentImporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefinitionTransferTest {
    @TempDir Path directory;

    private void add(KnowledgeStore store, String name) throws Exception {
        var file = directory.resolve("h2-" + name + ".md");
        try (var in = getClass().getResourceAsStream("/crj01-h2/" + file.getFileName())) {
            Files.copy(in, file);
        }
        new DocumentImporter(store).importDocument("sender", file, "en");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void twoTransfersPreserveSourceBoundDefinitionsWithoutExpandingSearch(boolean reverse) throws Exception {
        Path db = directory.resolve("library.sqlite");
        List<ConceptDefinition> original;
        try (var store = new KnowledgeStore(db)) {
            var files = List.of("deep-trenches", "hydrothermal-vents", "magnetic-anomalies", "spreading-rate");
            for (String file : reverse ? files.reversed() : files) add(store, file);
            original = store.conceptDefinitions("sender");
            assertThat(original).hasSize(3);
            KnowledgeTransfer.transfer(store, "sender", "recipient");
            KnowledgeTransfer.transfer(store, "recipient", "next");
        }
        try (var store = new KnowledgeStore(db)) {
            assertThat(store.conceptDefinitions("sender")).isEqualTo(original);
            for (String space : List.of("recipient", "next")) {
                var snapshot = store.exportWorkspace(space);
                assertThat(snapshot.claims()).hasSize(59);
                assertThat(snapshot.concepts()).allMatch(c -> c.definition() == null);
                var copied = store.conceptDefinitions(space);
                assertThat(copied).hasSize(3);
                for (var definition : original) {
                    var source = store.sources("sender").stream()
                            .filter(s -> s.id().equals(definition.sourceId())).findFirst().orElseThrow();
                    var id = DocumentImporter.claimId(space, source.contentHash(), definition.definition());
                    var claim = snapshot.claims().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
                    assertThat(claim.conceptId()).isNotEqualTo(definition.conceptId());
                    assertThat(claim.introducedBySourceId()).isNotEqualTo(definition.sourceId());
                    assertThat(id).isNotEqualTo(definition.claimId());
                    assertThat(copied).contains(new ConceptDefinition(space, claim.conceptId(), definition.definition(),
                            claim.introducedBySourceId(), definition.startOffset(), definition.endOffset(), id,
                            definition.extractionMethod(), definition.recordedAt()));
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"source", "claim", "concept", "quotation", "occupied"})
    void inconsistentOrOccupiedDefinitionRefusesBeforeCreatingRecipient(String field) throws Exception {
        Path db = directory.resolve("invalid.sqlite");
        try (var store = new KnowledgeStore(db)) {
            add(store, "deep-trenches");
            add(store, "spreading-rate");
            var original = store.conceptDefinitions("sender");
            assertThat(original).hasSize(2);
            var a = original.getFirst();
            var b = original.getLast();
            var changed = new ConceptDefinition(field.equals("occupied") ? "recipient" : "sender",
                    field.equals("concept") ? "orphan" : a.conceptId(),
                    field.equals("quotation") ? b.definition() : a.definition(),
                    field.equals("source") ? b.sourceId() : a.sourceId(), a.startOffset(), a.endOffset(),
                    field.equals("claim") ? b.claimId() : a.claimId(), a.extractionMethod(), a.recordedAt());
            store.saveConceptDefinition(changed);
            var before = store.conceptDefinitions("recipient");
            var sender = store.conceptDefinitions("sender");
            assertThatThrownBy(() -> KnowledgeTransfer.transfer(store, "sender", "recipient"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(store.workspaces()).doesNotContain("recipient");
            assertThat(store.sources("recipient")).isEmpty();
            assertThat(store.conceptDefinitions("recipient")).isEqualTo(before);
            assertThat(store.conceptDefinitions("sender")).isEqualTo(sender);
        }
    }

    @Test
    void anAbsentLegacyClaimKeyRequiresASingleMatchingSourceAndConcept() throws Exception {
        try (var store = new KnowledgeStore(directory.resolve("legacy.sqlite"))) {
            add(store, "deep-trenches");
            var d = store.conceptDefinitions("sender").getFirst();
            store.saveConceptDefinition(new ConceptDefinition("sender", d.conceptId(), d.definition(), d.sourceId(),
                    d.startOffset(), d.endOffset(), null, d.extractionMethod(), d.recordedAt()));
            KnowledgeTransfer.transfer(store, "sender", "recipient");
            var copy = store.conceptDefinitions("recipient").getFirst();
            assertThat(store.conceptDefinitions("sender").getFirst().claimId()).isNull();
            assertThat(store.claims("recipient")).anyMatch(c -> c.id().equals(copy.claimId())
                    && c.conceptId().equals(copy.conceptId()) && c.introducedBySourceId().equals(copy.sourceId())
                    && c.proposition().equals(copy.definition()));
        }
    }

    @Test
    void twoSupportedCandidatesCannotFillAMissingClaimKey() throws Exception {
        try (var store = new KnowledgeStore(directory.resolve("ambiguous.sqlite"))) {
            add(store, "deep-trenches");
            var d = store.conceptDefinitions("sender").getFirst();
            var c = store.claims("sender").stream().filter(row -> row.id().equals(d.claimId())).findFirst().orElseThrow();
            var duplicate = new Claim("second", c.workspaceId(), c.conceptId(), c.proposition(), c.scope(),
                    c.context(), c.status(), c.confidence(), c.version(), c.introducedBySourceId(),
                    c.extractionMethod(), c.validationMethod(), c.warrant(), c.derivationStatus(),
                    c.createdAt(), c.updatedAt());
            var support = new Evidence("second-link", "sender", duplicate.id(), d.sourceId(),
                    EvidenceRelation.SUPPORTS, d.definition(), 100, d.recordedAt());
            store.applyChanges("sender", new KnowledgeChanges(List.of(), List.of(duplicate),
                    List.of(support), List.of(), List.of()));
            store.saveConceptDefinition(new ConceptDefinition("sender", d.conceptId(), d.definition(), d.sourceId(),
                    d.startOffset(), d.endOffset(), null, d.extractionMethod(), d.recordedAt()));
            assertThatThrownBy(() -> KnowledgeTransfer.transfer(store, "sender", "recipient"))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("source definition");
            assertThat(store.workspaces()).doesNotContain("recipient");
            store.saveConceptDefinition(d);
            KnowledgeTransfer.transfer(store, "sender", "recipient");
            assertThat(store.conceptDefinitions("recipient").getFirst().claimId())
                    .isEqualTo(DocumentImporter.claimId("recipient", store.sources("sender").getFirst().contentHash(),
                            d.definition()));
        }
    }

    @Test
    void failedDefinitionInsertRollsBackTheWholeGraph() throws Exception {
        Path db = directory.resolve("rollback.sqlite");
        try (var store = new KnowledgeStore(db)) {
            add(store, "deep-trenches");
        }
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + db);
             var statement = connection.createStatement()) {
            statement.execute("CREATE TRIGGER interrupt_copy BEFORE INSERT ON concept_definition "
                    + "WHEN NEW.workspace_id = 'recipient' BEGIN SELECT RAISE(ABORT, 'fixture'); END");
        }
        try (var store = new KnowledgeStore(db)) {
            assertThatThrownBy(() -> KnowledgeTransfer.transfer(store, "sender", "recipient"))
                    .isInstanceOf(IllegalStateException.class).hasRootCauseInstanceOf(java.sql.SQLException.class)
                    .hasStackTraceContaining("fixture");
        }
        try (var store = new KnowledgeStore(db)) {
            assertThat(store.workspaces()).doesNotContain("recipient");
            assertThat(store.sources("recipient")).isEmpty();
            assertThat(store.claims("recipient")).isEmpty();
            assertThat(store.conceptDefinitions("recipient")).isEmpty();
            assertThat(store.conceptDefinitions("sender")).hasSize(1);
        }
    }
}
