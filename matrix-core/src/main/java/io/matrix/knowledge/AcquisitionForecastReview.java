package io.matrix.knowledge;

import io.matrix.knowledge.InformationGuidedAcquisition.Policy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Offline Q-AD-II-01 control for one specified policy and corpus at a time.
 * Scores the committed estimate of offer fulfilment against a constant rate
 * derived only from the separate development split. No new acquisition,
 * unobserved counterfactual, fitted policy or claim of independent truth.
 */
public final class AcquisitionForecastReview {
    private AcquisitionForecastReview() {}

    public enum Mode { COMMITTED_PRIOR, DEVELOPMENT_FREQUENCY, ABSTAIN }
    public record Result(Mode mode, Policy policy, int developmentOffers, int evaluationOffers,
                         int excludedDevelopment, int excludedEvaluation,
                         Calibration.Report calibration) {
        public Result(Mode mode, int developmentOffers, int evaluationOffers,
                      int excludedDevelopment, int excludedEvaluation, Calibration.Report calibration) {
            this(mode, Policy.SYSTEM_SELECTED, developmentOffers, evaluationOffers,
                    excludedDevelopment, excludedEvaluation, calibration);
        }
    }

    /** The original entry keeps the system-selected, revision-enabled contract. */
    public static Result compare(Mode mode, List<AcquisitionEpisode.Outcome> development,
                                 List<AcquisitionEpisode.Outcome> evaluation) {
        return compare(mode, Policy.SYSTEM_SELECTED, development, evaluation);
    }

    /**
     * Both splits must come from the declared acquisition policy. An outcome has no policy
     * field, so the caller supplies it from the run manifest. Never infer a no-revision
     * control from missing durable effects, which could also reflect an interrupted run.
     */
    public static Result compare(Mode mode, Policy policy, List<AcquisitionEpisode.Outcome> development,
                                 List<AcquisitionEpisode.Outcome> evaluation) {
        Objects.requireNonNull(mode);
        Objects.requireNonNull(policy);
        var fit = index(development);
        var held = index(evaluation);
        if (!java.util.Collections.disjoint(fit.keySet(), held.keySet())) {
            throw new IllegalArgumentException("the same request occurs in both splits");
        }
        var training = fit.values().stream().filter(row -> executed(row, policy)).toList();
        var test = held.values().stream().filter(row -> executed(row, policy)).toList();
        int positives = (int) training.stream().filter(AcquisitionEpisode.Outcome::fulfilled).count();
        List<Calibration.Forecast> predictions = new ArrayList<>();
        for (var row : test) {
            if (mode == Mode.ABSTAIN || mode == Mode.DEVELOPMENT_FREQUENCY && training.isEmpty()) continue;
            double estimate = mode == Mode.COMMITTED_PRIOR ? row.predictedProbability()
                    : (double) positives / training.size();
            predictions.add(new Calibration.Forecast(row.requestId(), estimate, row.fulfilled()));
        }
        return new Result(mode, policy, training.size(), test.size(), development.size() - training.size(),
                evaluation.size() - test.size(), predictions.isEmpty() ? null : Calibration.measure(predictions));
    }

    private static Map<String, AcquisitionEpisode.Outcome> index(List<AcquisitionEpisode.Outcome> rows) {
        var ordered = new TreeMap<String, AcquisitionEpisode.Outcome>();
        for (var row : rows) {
            if (row.requestId().isBlank()) throw new IllegalArgumentException("missing request identity");
            if (AcquisitionEpisode.ALREADY_DISPOSED.equals(row.disposition())) {
                if (row.executionSequence() >= 0 || !hasNoEffect(row)) {
                    throw new IllegalArgumentException("a replay carried a new effect");
                }
                // Keep even a replay-only identity in the overlap check.
                ordered.putIfAbsent(row.requestId(), row);
                continue;
            }
            var previous = ordered.put(row.requestId(), row);
            if (previous != null && !AcquisitionEpisode.ALREADY_DISPOSED.equals(previous.disposition())) {
                throw new IllegalArgumentException("duplicate primary request");
            }
        }
        return ordered;
    }

    private static boolean hasNoEffect(AcquisitionEpisode.Outcome row) {
        return !row.revisionApplied() && row.revisionSequence() == -1
                && row.caseId().isEmpty() && row.caseDisposition().isEmpty();
    }

    private static boolean consistentEffect(AcquisitionEpisode.Outcome row, Policy policy) {
        if (policy == Policy.SYSTEM_SELECTED_NO_REVISION) {
            return hasNoEffect(row);
        }
        if (row.fulfilled()) {
            return row.revisionApplied() && row.revisionSequence() > row.executionSequence()
                    && !row.caseId().isBlank() && "ELIGIBLE".equals(row.caseDisposition());
        }
        if (EvidenceAcquisition.REFUSED_CONFLICTING.equals(row.disposition())) {
            return !row.revisionApplied() && row.revisionSequence() == -1
                    && !row.caseId().isBlank() && "UNRESOLVED".equals(row.caseDisposition());
        }
        return hasNoEffect(row);
    }

    private static boolean executed(AcquisitionEpisode.Outcome row, Policy policy) {
        if (Set.of(AcquisitionEpisode.ALREADY_DISPOSED, "NOT_EXECUTED", "NO_STORE",
                "NO_CANDIDATE", "NOT_EXERCISED").contains(row.disposition())) {
            if (!hasNoEffect(row)) {
                throw new IllegalArgumentException("non-execution carried evidence");
            }
            return false;
        }
        if (!Set.of(EvidenceAcquisition.FULFILLED, EvidenceAcquisition.REFUSED_CONFLICTING,
                    EvidenceAcquisition.REFUSED_UNVERIFIED, EvidenceAcquisition.REFUSED_STALE,
                    EvidenceAcquisition.REFUSED_UNAUTHORIZED).contains(row.disposition())
                || row.candidateId().isBlank() || row.proposalSequence() < 0
                || row.proposalSequence() >= row.authorizationSequence()
                || row.authorizationSequence() >= row.executionSequence()
                || !consistentEffect(row, policy)
                || !Double.isFinite(row.predictedProbability()) || row.predictedProbability() < 0
                || row.predictedProbability() > 1 || !row.predictedDisposition().equals(
                        InformationGuidedAcquisition.predictedDisposition(row.predictedProbability()))) {
            throw new IllegalArgumentException("inconsistent offer record");
        }
        return true;
    }
}
