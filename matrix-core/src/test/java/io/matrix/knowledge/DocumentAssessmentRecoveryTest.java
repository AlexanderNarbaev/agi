package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocumentAssessmentRecoveryTest {
    @TempDir Path dir;

    @Test
    void interruptedPairKeepsDocumentAndBlocksEvenCachedItemsAcrossRestart() throws Exception {
        String db = dir.resolve("workspace.sqlite").toString();
        String id = "photosynthesis";
        Path file = Files.writeString(dir.resolve("notes.txt"),
                "The thylakoid membrane is the site of the light-dependent reactions of photosynthesis.");
        try (var bench = KnowledgeWorkbench.at(db);
             var connection = DriverManager.getConnection("jdbc:sqlite:" + db);
             var sql = connection.createStatement()) {
            bench.loadBundledPackage(id);
            var prior = bench.dataset(id);
            assertThat(prior.items()).isNotEmpty();
            int sources = bench.workspace(id).sources().size();
            sql.execute("""
                    CREATE TRIGGER fail_pair BEFORE INSERT ON assessment_item
                    WHEN NEW.held_out = 1 AND NEW.workspace_id = 'photosynthesis'
                    BEGIN SELECT RAISE(ABORT, 'private fixture'); END
                    """);
            var result = bench.importDocument(id, file, null);
            assertThat(result.skipped()).contains("ASSESSMENT_PREPARATION_INCOMPLETE");
            assertThat(bench.workspace(id).sources()).hasSize(sources + 1);
            try (var rows = sql.executeQuery("SELECT COUNT(*) FROM assessment_item")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getInt(1)).isZero();
            }
            assertThatThrownBy(() -> bench.dataset(id)).hasMessage("ASSESSMENT_PREPARATION_INCOMPLETE");
            assertThatThrownBy(() -> bench.assess(id, prior.items().getFirst().id(), "answer", 1.0, "trial"))
                    .hasMessage("ASSESSMENT_PREPARATION_INCOMPLETE");
            assertThat(bench.dataset("other").items()).isEmpty();
        }
        try (var bench = KnowledgeWorkbench.at(db);
             var connection = DriverManager.getConnection("jdbc:sqlite:" + db);
             var sql = connection.createStatement()) {
            assertThatThrownBy(() -> bench.dataset(id)).hasMessage("ASSESSMENT_PREPARATION_INCOMPLETE");
            assertThatThrownBy(() -> bench.generateAssessment(id)).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> bench.dataset(id)).hasMessage("ASSESSMENT_PREPARATION_INCOMPLETE");
            sql.execute("DROP TRIGGER fail_pair");
            var generated = bench.generateAssessment(id);
            assertThat(generated.items()).isNotEmpty();
            assertThat(bench.dataset(id).items()).extracting(AssessmentItem::id)
                    .containsAll(generated.items().stream().map(AssessmentItem::id).toList());
        }
        try (var bench = KnowledgeWorkbench.at(db)) {
            assertThat(bench.dataset(id).items()).anyMatch(item -> item.id().startsWith("gen-"));
        }
    }

    @Test
    void v25KeepsExistingContentAndAPendingSnapshotCannotReleaseANewerImport() throws Exception {
        Path db = dir.resolve("upgrade.sqlite");
        String id = "photosynthesis";
        Path document = Files.writeString(dir.resolve("notes.txt"),
                "The thylakoid membrane is the site of the light-dependent reactions of photosynthesis.");
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            bench.loadBundledPackage(id);
        }
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + db);
             var sql = connection.createStatement()) {
            sql.execute("DROP TABLE assessment_preparation");
            sql.execute("UPDATE schema_meta SET value='25' WHERE key='version'");
        }
        try (var store = new KnowledgeStore(db)) {
            assertThat(store.schemaVersion()).isEqualTo(26);
            assertThat(store.concepts(id)).isNotEmpty();
            assertThat(store.preparation(id).pending()).isFalse();
            var importer = new io.matrix.knowledge.acquisition.DocumentImporter(store);
            importer.importDocument(id, document, "notes.txt", null, true);
            var previous = store.preparation(id);
            var snapshot = store.takeWorkspaceSnapshot(id, WorkspaceSnapshot.Kind.MANUAL, "2026-12-28T00:00:00Z");
            Path next = Files.writeString(dir.resolve("next.txt"),
                    "ATP synthase is the enzyme that uses the proton gradient to make ATP.");
            importer.importDocument(id, next, "next.txt", null, true);
            assertThatThrownBy(() -> store.completePreparation(id, java.util.List.of(), previous.revision()))
                    .hasMessageContaining("changed");
            assertThat(store.preparation(id).pending()).isTrue();
            store.restoreWorkspaceSnapshot(snapshot.id(), "2026-12-28T00:01:00Z");
            assertThat(store.preparation(id)).isEqualTo(previous);
            assertThat(store.preparation(id).pending()).isTrue();
        }
    }

    @Test
    void refusedDocumentLeavesNoMarkerAndIgnoredRowRequiresAnExplicitRetry() throws Exception {
        String db = dir.resolve("retry.sqlite").toString();
        String id = "native-document";
        Path file = Files.writeString(dir.resolve("notes.txt"),
                "Paleomagnetic measurements of cooling lava reveal the direction of the field "
                        + "at the time the lava hardened.");
        try (var bench = KnowledgeWorkbench.at(db);
             var connection = DriverManager.getConnection("jdbc:sqlite:" + db);
             var sql = connection.createStatement()) {
            assertThatThrownBy(() -> bench.importDocument(id, file, "notes.invalid", "en"))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(bench.dataset(id).items()).isEmpty();
            sql.execute("""
                    CREATE TRIGGER ignored BEFORE INSERT ON assessment_item
                    WHEN NEW.held_out = 1 BEGIN SELECT RAISE(IGNORE); END
                    """);
            var partial = bench.importWithAssessment(id, file, "notes.txt", "en");
            assertThat(partial.ready()).isFalse();
            assertThatThrownBy(() -> bench.dataset(id)).hasMessage("ASSESSMENT_PREPARATION_INCOMPLETE");
            sql.execute("DROP TRIGGER ignored");
            var retry = bench.importWithAssessment(id, file, "notes.txt", "en");
            assertThat(retry.ready()).isTrue();
            assertThat(retry.document().source().sourceId()).isEqualTo(partial.document().source().sourceId());
            assertThat(bench.workspace(id).sources()).hasSize(1);
            assertThat(bench.dataset(id).items()).isNotEmpty().hasSize(retry.assessment().items().size());
        }
    }
}
