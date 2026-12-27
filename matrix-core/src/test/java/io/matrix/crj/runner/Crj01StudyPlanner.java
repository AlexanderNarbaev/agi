package io.matrix.crj.runner;

import io.matrix.cognitive.algorithms.AlgorithmDecision;
import io.matrix.cognitive.algorithms.CostLedger;
import io.matrix.cognitive.algorithms.ProblemRequest;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportProcedureMethod;

import java.util.ArrayList;
import java.util.List;

/** Single-arm admission with the ordinary typed selector. No prior trial timings
 * enter this decision. CPU, peak memory and actual overruns require external accounting. */
final class Crj01StudyPlanner extends ReportJourneyPlanner {
    private boolean missingReplay;

    boolean missingReplay() { return missingReplay; }

    @Override
    public Plan plan(ProblemRequest request, String forced, List<JourneyMethod> offered) {
        missingReplay = ReportJourneyMethod.REPLAY_ID.equals(forced)
                && request.payload() instanceof io.matrix.cognitive.report.ReportJourney.Problem problem
                && problem.retained() == null && !request.fact(ReportJourneyMethod.FACT_IDENTITY_COMMITTED);
        List<JourneyMethod> choices = new ArrayList<>();
        choices.add(ReportJourneyMethod.reference());
        choices.add(ReportJourneyMethod.replay());
        for (var method : offered) {
            if (!(method instanceof ReportProcedureMethod learned)) {
                throw new IllegalArgumentException("unregistered report method in DEV study");
            }
            // Strip any machine-specific timing saved at validation.
            choices.add(new ReportProcedureMethod(learned.procedure()));
        }
        if (forced != null) choices.removeIf(method -> !forced.equals(method.capability().id()));
        var selector = new ReportJourneyPlanner(new CostLedger(), choices);
        var chosen = selector.plan(request);
        var status = chosen.decision().status();
        if (status != AlgorithmDecision.Status.COMPLETED
                && status != AlgorithmDecision.Status.REUSED_PROCEDURE) {
            return new Plan(null, chosen.decision(), forced);
        }
        return new Plan(chosen.method(), chosen.decision(), forced);
    }
}
