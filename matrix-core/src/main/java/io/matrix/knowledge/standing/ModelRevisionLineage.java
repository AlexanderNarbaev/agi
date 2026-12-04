package io.matrix.knowledge.standing;

import java.util.ArrayList;
import java.util.LinkedHashSet;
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
     * The revisions under which a measurement about the given occurrence may be made.
     *
     * @param occurrenceRevisionKey the key of the revision the occurrence was observed under
     * @param revisions             every revision of the model, in any order
     * @return the keys of the revisions that are applicable to that occurrence
     */
    public static Set<String> applicableTo(String occurrenceRevisionKey,
            List<ModelRevisionBinding> revisions) {
        Set<String> applicable = new LinkedHashSet<>();
        if (occurrenceRevisionKey == null || occurrenceRevisionKey.isBlank()
                || revisions == null) {
            return applicable;
        }
        ModelRevisionBinding origin = null;
        for (ModelRevisionBinding revision : revisions) {
            if (revision.key().equals(occurrenceRevisionKey)) {
                origin = revision;
                break;
            }
        }
        if (origin == null) {
            return applicable;
        }
        applicable.add(origin.key());
        for (ModelRevisionBinding candidate : revisions) {
            if (candidate.key().equals(origin.key())) {
                continue;
            }
            if (!origin.epoch().equals(candidate.epoch())
                    || !origin.environmentId().equals(candidate.environmentId())) {
                continue;
            }
            if (descendsFrom(candidate, origin, revisions)) {
                applicable.add(candidate.key());
            }
        }
        return applicable;
    }

    /**
     * Whether one revision descends from another through the chain of replacements.
     *
     * @param candidate  the revision that may be a descendant
     * @param origin     the revision that may be an ancestor
     * @param revisions  every revision of the model
     * @return true when the chain of parents leads from the candidate to the origin
     */
    private static boolean descendsFrom(ModelRevisionBinding candidate,
            ModelRevisionBinding origin, List<ModelRevisionBinding> revisions) {
        List<String> seen = new ArrayList<>();
        String parent = candidate.parentVersion();
        while (parent != null && !parent.isBlank() && seen.add(parent)) {
            if (parent.equals(origin.version())) {
                return true;
            }
            String next = null;
            for (ModelRevisionBinding revision : revisions) {
                if (revision.version().equals(parent) && revision.id().equals(candidate.id())) {
                    next = revision.parentVersion();
                    break;
                }
            }
            parent = next;
        }
        return false;
    }
}
