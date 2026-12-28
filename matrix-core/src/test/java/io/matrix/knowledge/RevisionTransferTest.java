package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RevisionTransferTest {
    private static final String AT = "2026-12-28T00:00:00Z";
    private static final String TEXT = "Storm warnings require confirmation.";

    private static Source version(String id) {
        return new Source(id, "w", SourceKind.PUBLICATION, id, "coastal-manual", 90, 90, TEXT,
                AT, "hash-" + id, AT);
    }

    private static Claim assertion(String id, String origin) {
        return new Claim(id, "w", "policy", TEXT, origin, null, ClaimStatus.VERIFIED, 1, 1, origin,
                "fixture", "fixture", ClaimWarrant.TESTIMONY, DerivationStatus.NOT_DERIVED, AT, AT);
    }

    private static Representation passage(String id, String source, String previous) {
        return new Representation(id, "w", "policy", AbstractionLevel.INTRODUCTORY, "reader", TEXT, source,
                List.of(), List.of(TEXT), List.of(), List.of(), List.of(), previous, 1, AT);
    }

    private static KnowledgeSnapshot archive() {
        var rule = new KnowledgeRevision("revision", "w", "claim", "a", RevisionKind.CORRECTION,
                "Two passages", List.of(), List.of(), List.of(), List.of(), List.of("second", "first"), AT);
        var imported = new KnowledgeRevision("pack", "w", "concept", "policy", RevisionKind.CORRECTION,
                "Original concept", List.of(), List.of(), List.of(), List.of(), List.of("a"), AT);
        return new KnowledgeSnapshot("w", "manual",
                List.of(new Concept("policy", "w", "Policy", TEXT, "dev", AT)),
                List.of(version("v1"), version("v2")), List.of(assertion("a", "v1"), assertion("b", "v2")),
                List.of(new Evidence("first", "w", "a", "v1", EvidenceRelation.SUPPORTS, "first excerpt", 90, AT),
                        new Evidence("second", "w", "a", "v1", EvidenceRelation.SUPPORTS, "second excerpt", 90, AT),
                        new Evidence("last", "w", "b", "v2", EvidenceRelation.SUPPORTS, TEXT, 90, AT)),
                List.of(passage("old", "v1", null), passage("new", "v2", "old")),
                List.of(), List.of(rule, imported), List.of(),
                List.of(new Contradiction("scope", "w", "a", "b", Contradiction.Kind.INCOMPATIBLE_SCOPE,
                        "manual", AT)), List.of(),
                List.of(new SourceRevisionSelection("head", "w", "policy", "v2", "hash-v2", "root"),
                        new SourceRevisionSelection("root", "w", "policy", "v1", "hash-v1", null)), AT);
    }

    @Test
    void equalLocatorsSentencesAndEvidenceEndpointsStayDistinct(@TempDir Path directory) {
        Path db = directory.resolve("manual.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(archive());
            var extra = new Source("language", "w", SourceKind.PUBLICATION, "Translation", "manual-ru",
                    90, 90, "Текст", AT, "hash-ru", AT, "ru", "markdown");
            store.applyChanges("w", new KnowledgeChanges(List.of(extra), List.of(), List.of(), List.of(), List.of()));
            KnowledgeTransfer.transfer(store, "w", "receiver");
        }
        try (var store = new KnowledgeStore(db)) {
            var moved = store.exportWorkspace("receiver");
            assertThat(store.workspaceSnapshots("receiver")).isEmpty();
            assertThat(moved.sources()).hasSize(3).anyMatch(s -> "ru".equals(s.language())
                    && "markdown".equals(s.format()));
            var old = moved.sources().stream().filter(s -> "hash-v1".equals(s.contentHash())).findFirst().orElseThrow();
            var head = moved.sources().stream().filter(s -> "hash-v2".equals(s.contentHash())).findFirst().orElseThrow();
            assertThat(head.id()).isNotEqualTo(old.id());
            assertThat(moved.claims()).hasSize(2).extracting(Claim::id).doesNotContain("a", "b");
            String a = moved.claims().stream().filter(c -> old.id().equals(c.introducedBySourceId()))
                    .findFirst().orElseThrow().id();
            String b = moved.claims().stream().filter(c -> head.id().equals(c.introducedBySourceId()))
                    .findFirst().orElseThrow().id();
            assertThat(moved.contradictions()).singleElement().satisfies(c -> {
                assertThat(c.id()).isNotEqualTo("scope");
                assertThat(c.claimAId()).isEqualTo(a);
                assertThat(c.claimBId()).isEqualTo(b);
            });
            var byLink = moved.evidence().stream().collect(java.util.stream.Collectors.toMap(Evidence::id,
                    Evidence::excerpt));
            assertThat(moved.revisions()).hasSize(2);
            for (var revision : moved.revisions()) {
                if ("claim".equals(revision.targetType())) {
                    assertThat(revision.targetId()).isEqualTo(a);
                    assertThat(revision.evidenceIds()).extracting(byLink::get)
                            .containsExactly("second excerpt", "first excerpt");
                } else {
                    assertThat(revision.targetId()).isEqualTo(moved.concepts().getFirst().id());
                    assertThat(revision.evidenceIds()).containsExactly(a);
                }
            }
            var prior = moved.representations().stream().filter(r -> old.id().equals(r.scope()))
                    .findFirst().orElseThrow();
            assertThat(moved.representations()).anyMatch(r -> head.id().equals(r.scope())
                    && prior.id().equals(r.refinesRepresentationId()));
            var current = SourceRevisionView.project(moved, null);
            assertThat(current.claims()).singleElement().satisfies(c -> {
                assertThat(c.id()).isEqualTo(b);
                assertThat(SourceRevisionView.awaitingRevalidation(c)).isTrue();
            });
        }
    }

    @Test
    void globalKeyConflictCannotOverwriteAnotherWorkspace(@TempDir Path directory) {
        try (var store = new KnowledgeStore(directory.resolve("collision.sqlite"))) {
            store.importWorkspace(archive());
            var occupant = new Concept(Ids.concept("receiver", "Policy"), "other", "Private", TEXT, "private", AT);
            store.applyChanges("other", KnowledgeChanges.none(), List.of(occupant));
            assertThatThrownBy(() -> KnowledgeTransfer.transfer(store, "w", "receiver"))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("identifier");
            assertThat(store.workspaces()).doesNotContain("receiver");
            assertThat(store.concepts("other")).containsExactly(occupant);
            assertThat(store.isWorkspaceEmpty("receiver")).isTrue();
        }
    }

    @Test
    void aSendersEventIdCannotAddressADifferentRevisionAtTheReceiver(@TempDir Path directory) {
        var source = archive();
        var expected = KnowledgeTransfer.rekey(source, "receiver");
        String destinationRoot = expected.sourceRevisionSelections().stream()
                .filter(e -> e.previousEventId() == null).findFirst().orElseThrow().eventId();
        var events = List.of(new SourceRevisionSelection("root", "w", "policy", "v1", "hash-v1", null),
                new SourceRevisionSelection(destinationRoot, "w", "policy", "v2", "hash-v2", "root"));
        var ambiguous = new KnowledgeSnapshot("w", source.workspaceName(), source.concepts(), source.sources(),
                source.claims(), source.evidence(), source.representations(), source.prerequisites(),
                source.revisions(), source.derivations(), source.contradictions(), source.goals(), events, AT);
        try (var store = new KnowledgeStore(directory.resolve("events.sqlite"))) {
            store.importWorkspace(ambiguous);
            assertThatThrownBy(() -> KnowledgeTransfer.transfer(store, "w", "receiver"))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("reuse a source identifier");
            assertThat(store.workspaces()).containsExactly("w");
            assertThat(store.sourceRevisionSelections("w")).containsExactlyInAnyOrderElementsOf(events);
        }
    }

    @Test
    void onlyOneConnectionCanCreateTheReceiver(@TempDir Path directory) throws Exception {
        Path db = directory.resolve("race.sqlite");
        try (var first = new KnowledgeStore(db); var second = new KnowledgeStore(db);
                var pool = Executors.newFixedThreadPool(2)) {
            first.importWorkspace(archive());
            var start = new CyclicBarrier(2);
            var a = pool.submit(() -> attempt(first, start));
            var b = pool.submit(() -> attempt(second, start));
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(first.workspaceSnapshots("receiver")).isEmpty();
            assertThat(second.sourceRevisionSelections("receiver")).hasSize(2);
            assertThat(second.claims("receiver")).hasSize(2);
        }
    }

    private static boolean attempt(KnowledgeStore store, CyclicBarrier start) throws Exception {
        start.await(10, TimeUnit.SECONDS);
        try {
            KnowledgeTransfer.transfer(store, "w", "receiver");
            return true;
        } catch (IllegalArgumentException denied) {
            assertThat(denied).hasMessageContaining("empty destination");
            return false;
        }
    }
}
