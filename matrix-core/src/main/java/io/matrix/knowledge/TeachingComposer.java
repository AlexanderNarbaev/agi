package io.matrix.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Composes a teaching sequence for a concept (owner directive §9 Stage 6,
 * §30).
 *
 * <p>The plan is built from the representations the workspace already holds,
 * ordered from the least to the most advanced account, and it starts with
 * the prerequisites the concept declares. When a proof is on hold, a
 * concept-wide explanation can mix current and retired claims. In that
 * case each remaining step quotes a single established claim.
 *
 * <p>The composer never sees the assessment that will measure the teaching.
 * That is deliberate: a lesson tuned against the test is a lesson that
 * measures nothing.
 */
public final class TeachingComposer {

    private final KnowledgeSnapshot snapshot;
    private final AssessmentDataset dataset;

    public TeachingComposer(KnowledgeSnapshot snapshot, AssessmentDataset dataset) {
        this.snapshot = snapshot;
        this.dataset = dataset;
    }

    /** Compose a plan for a concept at a target level. */
    public TeachingPlan compose(String conceptId, AbstractionLevel targetLevel) {
        Concept concept = concept(conceptId);
        List<TeachingStep> steps = new ArrayList<>();

        KnowledgeSnapshot current = SourceRevisionView.project(snapshot, null);
        boolean affected = AssessmentGenerator.affectedConcepts(snapshot, current).contains(conceptId);
        List<Representation> representations = affected ? List.of() : current.representations().stream()
                .filter(r -> r.conceptId().equals(conceptId))
                .sorted(java.util.Comparator.comparingInt(r -> r.level().ordinal()))
                .toList();

        int order = 1;
        for (Representation representation : representations) {
            if (representation.level().ordinal() > targetLevel.ordinal()) {
                continue;
            }
            steps.add(new TeachingStep(order++, representation.level(), conceptId,
                    representation.statement(),
                    exerciseFor(concept, representation),
                    checkFor(concept, representation),
                    sourcesFor(current, conceptId)));
        }

        if (steps.isEmpty()) {
            for (Claim claim : current.claims()) {
                if (!claim.conceptId().equals(conceptId) || !claim.isEstablished()
                        || SourceRevisionView.awaitingRevalidation(claim)) continue;
                List<String> support = current.evidence().stream()
                        .filter(row -> row.claimId().equals(claim.id()) && row.relation() == EvidenceRelation.SUPPORTS)
                        .map(Evidence::sourceId).distinct().toList();
                steps.add(new TeachingStep(order++, AbstractionLevel.INTRODUCTORY, conceptId,
                        claim.proposition(), "State the claim in your own words.",
                        "Name the source that supports it.", support));
            }
        }

        List<String> prerequisites = snapshot.prerequisites().stream()
                .filter(p -> p.conceptId().equals(conceptId))
                .map(p -> p.requiresConceptId())
                .distinct()
                .toList();

        Set<String> sourceIds = new LinkedHashSet<>();
        for (TeachingStep step : steps) {
            sourceIds.addAll(step.sourceIds());
        }

        String warning = null;
        if (steps.isEmpty()) {
            warning = affected ? "No confirmed steps remain. The evidence needs revalidation."
                    : "No confirmed teaching step is available for this concept.";
        } else if (affected) {
            warning = "Only confirmed steps are shown. Other material needs revalidation.";
        }
        return new TeachingPlan(conceptId, concept.name(), targetLevel, steps, prerequisites,
                List.copyOf(sourceIds), dataset == null ? "none" : dataset.id(),
                dataset == null ? 0 : dataset.version(), warning);
    }

    private Concept concept(String conceptId) {
        for (Concept concept : snapshot.concepts()) {
            if (concept.id().equals(conceptId)) {
                return concept;
            }
        }
        throw new IllegalArgumentException("No concept " + conceptId);
    }

    private static List<String> sourcesFor(KnowledgeSnapshot current, String conceptId) {
        Set<String> claimIds = new LinkedHashSet<>();
        for (Claim claim : current.claims()) {
            if (claim.conceptId().equals(conceptId)) {
                claimIds.add(claim.id());
            }
        }
        Set<String> sourceIds = new LinkedHashSet<>();
        for (Evidence evidence : current.evidence()) {
            if (claimIds.contains(evidence.claimId())) {
                sourceIds.add(evidence.sourceId());
            }
        }
        return List.copyOf(sourceIds);
    }

    private static String exerciseFor(Concept concept, Representation representation) {
        return "In your own words, explain to a colleague why "
                + concept.name().toLowerCase(java.util.Locale.ROOT) + " matters, using the account above.";
    }

    private static String checkFor(Concept concept, Representation representation) {
        return "Name one situation in which the account above does not apply, and say why.";
    }
}
