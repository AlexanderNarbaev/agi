package io.matrix.knowledge.standing;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContinuousRevisionLineageTest {
    private static ModelRevisionBinding row(String id, String version, String parent, String epoch) {
        return new ModelRevisionBinding(id, version, parent, epoch, "lamp");
    }

    @Test
    void sharedVersionNamesAndAnIntermediateEpochCannotTransferStanding() {
        var rows = List.of(row("m", "a", null, "e"), row("m", "b", "a", "e"),
                row("m", "c", "b", "e"), row("other", "d", "a", "e"),
                row("m", "d", "a", "old"), row("m", "f", "d", "e"),
                new ModelRevisionBinding("m", "g", "a", "e", "other"),
                row("m", "h", "g", "e"));
        for (var order : List.of(rows, rows.reversed())) {
            assertEquals(Set.of("m@a", "m@b", "m@c"),
                    ModelRevisionLineage.continuousSuccessors("m@a", order));
            assertEquals(Set.of("m@a", "m@b", "m@c"),
                    ModelRevisionLineage.applicableTo("m@a", order));
        }
    }

    @Test
    @org.junit.jupiter.api.Timeout(5)
    void legacyTraversalAlsoStopsOnAnUnrelatedParentCycle() {
        assertEquals(Set.of("m@origin"), ModelRevisionLineage.applicableTo("m@origin",
                List.of(row("m", "origin", null, "e"), row("m", "c", "b", "e"),
                        row("m", "b", "c", "e"))));
    }

    @Test
    void cyclesAndConflictsCannotBeResolvedByInputOrder() {
        var root = row("m", "a", null, "e");
        var b = row("m", "b", "a", "e");
        assertEquals(Set.of(), ModelRevisionLineage.continuousSuccessors("m@a",
                List.of(b, row("m", "a", "b", "e"))));
        var conflict = List.of(root, b, row("m", "b", "x", "e"), row("m", "c", "b", "e"));
        assertEquals(Set.of("m@a"), ModelRevisionLineage.continuousSuccessors("m@a", conflict));
        assertEquals(Set.of(), ModelRevisionLineage.continuousSuccessors("m@b", conflict.reversed()));
        assertEquals(Set.of("m@a", "m@b"),
                ModelRevisionLineage.continuousSuccessors("m@a", List.of(root, root, b)));
    }
}
