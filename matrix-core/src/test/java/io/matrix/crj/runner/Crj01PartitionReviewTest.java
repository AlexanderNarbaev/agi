package io.matrix.crj.runner;

import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.KnowledgeWorkbench;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.matrix.crj.runner.Crj01PartitionReview.*;
import static org.junit.jupiter.api.Assertions.*;

class Crj01PartitionReviewTest {
    @Test
    void incompleteHistoryAndAReusedQuestionCannotBeMaskedByNewIdentifiers() throws Exception {
        var span = new Span("digest", "source", "claim", -1, "old answer");
        var history = new History(List.of("How do the plates move?"), Set.of("old answer"),
                Set.of("used"), Set.of("digest"));
        var item = new Item("id", Kind.POSITIVE, "HOW do the plates interact?", "used", List.of(span));
        var result = inspect(List.of(item, item), Map.of(Previous.JOURNEY_DEV, history),
                KnowledgeSnapshot.empty("scratch", "fixture"), Map.of("digest", new byte[0]));
        assertTrue(result.issues().containsAll(List.of(Issue.MISSING_HISTORY, Issue.INVALID_SIZE,
                Issue.MISSING_CLASS, Issue.REUSED_ID, Issue.REUSED_KEY, Issue.REPEATED_QUESTION,
                Issue.SHARED_PHRASE, Issue.SHARED_GOLD, Issue.INVALID_SPAN, Issue.REUSED_DOCUMENT,
                Issue.UNBOUND_CLAIM, Issue.UNBOUND_DOCUMENT)));
    }

    @Test
    void structuralReviewChecksAnImportedClaimAtItsExactBytePosition(@TempDir Path dir) throws Exception {
        String fact = "The chamber is cylindrical.";
        var file = Files.writeString(dir.resolve("fixture.txt"), fact + "\n");
        try (var bench = KnowledgeWorkbench.at(dir.resolve("scratch.sqlite").toString())) {
            var receipt = bench.importDocument("fixture", file, "fixture.txt", "en").source();
            var snapshot = bench.workspace("fixture");
            var claim = snapshot.claims().get(0);
            var bytes = Map.of(receipt.contentHash(), Files.readAllBytes(file));
            var span = new Span(receipt.contentHash(), receipt.sourceId(), claim.id(), 0, claim.proposition());
            var groups = new EnumMap<Previous, History>(Previous.class);
            for (var previous : Previous.values()) {
                groups.put(previous, new History(List.of("previous " + previous), Set.of("unrelated"),
                        Set.of("older"), Set.of("0".repeat(64))));
            }
            // Structural fixture only. The semantics and difficulty of the labels require an author.
            List<Item> rows = new ArrayList<>();
            for (int i = 0; i < 18; i++) {
                rows.add(new Item("id-" + i, Kind.values()[i % Kind.values().length],
                        "Example " + i + " query?", "fixture-" + i, List.of(span)));
            }
            assertEquals(List.of(), inspect(rows, groups, snapshot, bytes).issues());
            var moved = new Span(span.digest(), span.sourceId(), "another-claim", 1, span.proposition());
            rows.set(0, new Item("id-0", Kind.POSITIVE, "Example 0 query?", "fixture-0", List.of(moved)));
            assertEquals(List.of(Issue.INVALID_SPAN, Issue.UNBOUND_CLAIM),
                    inspect(rows, groups, snapshot, bytes).issues());
        }
    }

    @Test
    void anIncompleteGroupCannotBorrowAnotherGroupsHistory() throws Exception {
        var groups = new EnumMap<Previous, History>(Previous.class);
        for (var group : Previous.values()) {
            groups.put(group, new History(List.of("prior " + group), Set.of("prior fact"),
                    Set.of("  same-key  "), Set.of("0".repeat(64))));
        }
        groups.put(Previous.TRAINING, new History(List.of("prior training"), Set.of(), Set.of(), Set.of()));
        var item = new Item("item", Kind.POSITIVE, "Fresh question", "same-key", List.of());
        var result = inspect(List.of(item), groups, KnowledgeSnapshot.empty("scratch", "fixture"), Map.of());
        assertTrue(result.issues().containsAll(List.of(Issue.MISSING_HISTORY, Issue.REUSED_KEY)));
    }
}
