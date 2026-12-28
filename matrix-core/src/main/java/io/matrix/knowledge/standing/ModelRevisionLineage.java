package io.matrix.knowledge.standing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeSet;
import java.util.List;
import java.util.Set;

/**
 * CRJ-01-EA.1 — the revisions a measurement about ONE occurrence may be made under.
 *
 * <p><b>What the question is.</b> An occurrence was observed under one revision of the model.
 * A measurement made later may be made under a LATER revision — and it is still about the
 * same world, because the world did not change when the model did. The measurement is there
 * fore valid. A measurement made under a revision that is not a successor of the occurrence's
 * own revision is about a different lineage of the model, and nothing in the record ties it
 * to this occurrence: it is not evidence about this occurrence.</p>
 *
 * <p><b>Why the successor relation is a CHAIN and not a number.</b> A revision names the
 * version it replaced, so the chain is explicit and a reader can walk it. Comparing version
 * NUMBERS would be a guess about an order that the record does not state: "v10" is not
 * necessarily after "v9", and the record says which one replaced which.</p>
 *
 * <p><b>Why the epoch and the environment are part of the answer.</b> A successor revision
 * that belongs to another epoch, or to another environment, describes a regime in which the
 * world may have changed under the observation. Such a revision is NOT applicable, and the
 * epoch check of the policy says the same thing in its own words.</p>
 */
public final class ModelRevisionLineage {

    private ModelRevisionLineage() {
    }

    /**
     * Shared applicability rule. A version name is local to a model. Every edge must
     * remain in the same context, even when the two ends of a longer path match.
     * Conflicting declarations are unusable regardless of their input order.
     */
    public static Set<String> continuousSuccessors(String originKey,
            List<ModelRevisionBinding> revisions) {
        if (originKey == null || revisions == null) {
            return Set.of();
        }
        Map<String, ModelRevisionBinding> unique = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (ModelRevisionBinding row : revisions) {
            if (row == null) return Set.of();
            ModelRevisionBinding old = unique.putIfAbsent(row.key(), row);
            if (old != null && !old.equals(row)) {
                ambiguous.add(row.key());
            }
        }
        ambiguous.forEach(unique::remove);
        ModelRevisionBinding origin = unique.get(originKey);
        if (origin == null || origin.environmentId().isBlank()) {
            return Set.of();
        }
        Map<String, List<String>> children = new HashMap<>();
        for (ModelRevisionBinding row : unique.values()) {
            if (origin.id().equals(row.id()) && origin.epoch().equals(row.epoch())
                    && origin.environmentId().equals(row.environmentId())
                    && row.parentVersion() != null && !row.parentVersion().isBlank()) {
                children.computeIfAbsent(row.parentVersion(), k -> new ArrayList<>()).add(row.key());
            }
        }
        var pending = new ArrayDeque<String>();
        pending.add(originKey);
        Set<String> found = new TreeSet<>();
        while (!pending.isEmpty()) {
            String key = pending.remove();
            if (!found.add(key)) {
                // Each distinct version has a single parent. A revisit implies a cycle.
                return Set.of();
            }
            pending.addAll(children.getOrDefault(unique.get(key).version(), List.of()));
        }
        return java.util.Collections.unmodifiableSet(found);
    }

    /**
     * The revisions under which a measurement about the given occurrence may be made.
     *
     * @param occurrenceRevisionKey the key of the revision the occurrence was observed under
     * @param revisions             every revision of the model, in any order
     * @return the keys of the revisions that are applicable to that occurrence
     */
    public static Set<String> applicableTo(String occurrenceRevisionKey,
            List<ModelRevisionBinding> revisions) {
        return continuousSuccessors(occurrenceRevisionKey, revisions);
    }
}
