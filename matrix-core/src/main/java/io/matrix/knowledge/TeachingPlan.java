package io.matrix.knowledge;

import java.util.List;

/**
 * A structured sequence of explanations, exercises and assessments intended
 * for another learner (owner directive §14, §30).
 *
 * <p>The plan names the dataset version it was built against, so a later
 * measurement can say which version of which questions it answers.
 */
@io.quarkus.runtime.annotations.RegisterForReflection
public record TeachingPlan(
        String conceptId,
        String conceptName,
        AbstractionLevel targetLevel,
        List<TeachingStep> steps,
        List<String> prerequisiteConceptIds,
        List<String> sourceIds,
        String datasetId,
        int datasetVersion,
        String warning) {

    public TeachingPlan(String conceptId, String conceptName, AbstractionLevel targetLevel,
                        List<TeachingStep> steps, List<String> prerequisiteConceptIds,
                        List<String> sourceIds, String datasetId, int datasetVersion) {
        this(conceptId, conceptName, targetLevel, steps, prerequisiteConceptIds, sourceIds,
                datasetId, datasetVersion, null);
    }

    public TeachingPlan {
        steps = List.copyOf(steps == null ? List.of() : steps);
        prerequisiteConceptIds = List.copyOf(prerequisiteConceptIds == null ? List.of() : prerequisiteConceptIds);
        sourceIds = List.copyOf(sourceIds == null ? List.of() : sourceIds);
    }

    /** The number of steps in the plan. */
    public int size() {
        return steps.size();
    }
}
