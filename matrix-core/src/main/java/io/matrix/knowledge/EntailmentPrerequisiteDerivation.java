package io.matrix.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * CRJ-01 / ANSWER-NECESSITY — the prerequisite semantics over the exact-entailment family.
 *
 * <p><b>What this is.</b> The same prerequisite semantics the document family uses — what a task
 * <b>needs</b>, what <b>carries</b> it, what an <b>alternative sufficient set</b> is, and what a
 * missing or invalidated prerequisite looks like — applied to the workspace's other family: the
 * <b>exact entailment</b> path of {@link EntailmentChecker}.
 *
 * <p><b>Why this family.</b> Its outcomes are <b>independently checkable</b>: the checker
 * enumerates every valuation of the atoms it is given and answers
 * {@link DerivationStatus#DERIVED_VALID}, {@link DerivationStatus#DERIVED_INVALID} or
 * {@link DerivationStatus#UNDECIDED} and nothing else. There is no score, no threshold and no
 * judgement in it, so a disagreement about what a task needs is a disagreement about the
 * semantics and not about a number.
 *
 * <p><b>Why this is not a second kernel.</b> It produces the <b>same</b>
 * {@link TaskPrerequisites} record and the <b>same</b> {@link EvidenceRequirement} records, it
 * is judged by the <b>same</b> {@link PrerequisiteAssessment}, and it uses the <b>same</b>
 * {@link EntailmentChecker} the knowledge store already uses. What differs is the family the
 * evidence comes from: documents hold claims a reader may or may not reach, and a theory holds
 * premises whose <b>validity</b> is decided exactly.
 *
 * <p><b>The mapping.</b> The goal stands for the task's answer, a fact stands for an item of
 * evidence, a rule stands for the recorded inference, and the scope stands for the set of items
 * a competence holds. A requirement's {@code sourceId} is the <b>atom</b> it names, because the
 * atom is the provenance of that item in this family.
 */
public final class EntailmentPrerequisiteDerivation {

    /** The checker that decides every verdict. */
    private final EntailmentChecker checker;

    /**
     * @param checker the checker; the default one when null
     */
    public EntailmentPrerequisiteDerivation(EntailmentChecker checker) {
        this.checker = checker == null ? new EntailmentChecker() : checker;
    }

    /**
     * The prerequisites of an entailment task.
     *
     * @param taskKey    the task's key
     * @param goal       the atom the task must establish
     * @param candidates every atom the task may be done with
     * @param rules      the recorded rules of the theory
     * @return the prerequisites
     */
    public TaskPrerequisites derive(String taskKey, String goal, List<String> candidates,
            List<Derivation> rules) {
        List<String> available = candidates == null ? List.of() : List.copyOf(candidates);
        List<Derivation> theory = rules == null ? List.of() : List.copyOf(rules);
        if (goal == null || goal.isBlank()) {
            return TaskPrerequisites.none(taskKey, "the task names no goal, so it has no "
                    + "evidence to require", TaskPrerequisites.ENTAILMENT_DEPENDENCY);
        }
        if (available.isEmpty()) {
            return TaskPrerequisites.none(taskKey, "the task names no candidate premise, so it "
                    + "has no evidence to require", TaskPrerequisites.ENTAILMENT_DEPENDENCY);
        }
        DerivationStatus verdict = checker.entails(goal, available, theory);
        if (verdict == DerivationStatus.UNDECIDED) {
            return TaskPrerequisites.none(taskKey, "the theory carries more atoms than the "
                    + "checker will enumerate over, so the task's prerequisites cannot be "
                    + "decided and the honest answer is UNDECIDED",
                    TaskPrerequisites.ENTAILMENT_DEPENDENCY);
        }

        // ── THE ROUTES — every rule that reaches the goal is a route to it ───────────────
        // A rule the workspace records as INVALID is not a route to the goal: it is the record
        // of an inference that did not hold, and an invalidated premise cannot silently
        // reactivate. A rule that HOLDS is a route; a rule the workspace records as INVALID
        // is a broken account, and it is reported rather than passed over.
        List<List<String>> routes = new ArrayList<>();
        List<Derivation> reaching = new ArrayList<>();
        List<Derivation> recordedInvalid = new ArrayList<>();
        for (Derivation rule : theory) {
            if (!goal.equals(rule.conclusionClaimId()) || rule.premiseClaimIds().isEmpty()) {
                continue;
            }
            if (rule.status() == DerivationStatus.DERIVED_INVALID) {
                recordedInvalid.add(rule);
                continue;
            }
            reaching.add(rule);
            List<String> route = routeOf(rule);
            if (!routes.contains(route)) {
                routes.add(route);
            }
        }
        if (routes.isEmpty() && recordedInvalid.isEmpty()) {
            // THE DEPENDENCY IS NOT RECORDED — no inference reaches the goal at all. The
            // theory says nothing about what the goal rests on, and the ABSENCE of that
            // record is not evidence that the goal is unestablished.
            return TaskPrerequisites.none(taskKey, "the theory holds no rule that reaches the "
                    + "goal, so the task has no evidence that could carry it",
                    TaskPrerequisites.ENTAILMENT_DEPENDENCY);
        }
        if (routes.isEmpty()) {
            // EVERY ACCOUNT OF THE GOAL IS RECORDED AS INVALID — the workspace's own record
            // says the inference did not hold. That is a known-invalid prerequisite and not
            // the absence of one.
            return TaskPrerequisites.invalidated(taskKey,
                    "every rule that reaches the goal is recorded as an inference that did not "
                            + "hold, so the evidence the task needs is not established",
                    TaskPrerequisites.ENTAILMENT_DEPENDENCY);
        }

        // ── THE MINIMAL SET — each route, reduced to what it still needs ─────────────────
        List<List<String>> reduced = new ArrayList<>();
        for (List<String> route : routes) {
            reduced.add(reduce(goal, route, theory));
        }
        List<String> minimal = reduced.get(0);
        List<EvidenceRequirement> necessary = requirements(minimal, "the goal does not follow "
                + "without this premise");

        // ── THE ALTERNATIVES — another route to the same goal ────────────────────────────
        List<List<EvidenceRequirement>> alternatives = new ArrayList<>();
        for (int index = 1; index < reduced.size(); index++) {
            List<EvidenceRequirement> alternative = requirements(reduced.get(index),
                    "this premise takes the place of the one that was removed");
            if (!alternative.isEmpty()) {
                alternatives.add(alternative);
            }
        }
        String reason = "the goal follows from " + minimal.size() + " premise(s) of one route, "
                + "and " + alternatives.size() + " alternative route(s) would do the same job";
        if (verdict == DerivationStatus.DERIVED_INVALID) {
            // THE CANDIDATES DO NOT CARRY THE WHOLE ROUTE — the goal does not follow from
            // them alone. The requirement set is still the route's premises, so that the
            // assessment can NAME the premise the scope lacks; and the reason says what is
            // true.
            reason = reason + "; the goal does not follow from the candidate premises alone, "
                    + "so the scope does not carry the whole set the goal needs";
        }
        if (!recordedInvalid.isEmpty()) {
            // THE ACCOUNTS DISAGREE — one rule reaches the goal and holds, and another reaches
            // it and is recorded as invalid. The theory cannot show that the goal rests on one
            // account rather than the other.
            //
            // The requirement set is NOT emptied: the account that still holds carries it, and
            // the scope that carries that account may do the task on it. What the dispute
            // forbids is the incumbent's fallback, which knows nothing about the accounts — and
            // an empty requirement set would have handed the scope straight back to it.
            reason = reason + "; the theory holds " + (routes.size() + recordedInvalid.size())
                    + " account(s) of the goal and they do not all hold, so the evidence the task "
                    + "needs is disputed";
            return TaskPrerequisites.conflicting(taskKey, necessary, alternatives, reason,
                    TaskPrerequisites.ENTAILMENT_DEPENDENCY);
        }
        return new TaskPrerequisites(taskKey, necessary, alternatives, List.of(goal),
                TaskPrerequisites.ENTAILMENT_DEPENDENCY, reason, PrerequisiteOutcome.SUFFICIENT);
    }

    /**
     * The premises of a rule, without repetition.
     *
     * @param rule the rule
     * @return its premises
     */
    private static List<String> routeOf(Derivation rule) {
        List<String> route = new ArrayList<>();
        for (String premise : rule.premiseClaimIds()) {
            if (!route.contains(premise)) {
                route.add(premise);
            }
        }
        return route;
    }

    /**
     * The premises a route still needs: every premise whose removal stops the goal from
     * following.
     *
     * @param goal   the goal
     * @param route  the route's premises
     * @param theory the whole theory
     * @return the premises the route still needs
     */
    private List<String> reduce(String goal, List<String> route, List<Derivation> theory) {
        List<String> current = new ArrayList<>(route);
        for (String premise : route) {
            List<String> trial = new ArrayList<>(current);
            trial.remove(premise);
            if (trial.isEmpty()) {
                continue;
            }
            if (checker.entails(goal, trial, theory) == DerivationStatus.DERIVED_VALID) {
                current = trial;
            }
        }
        return current;
    }

    /**
     * The requirements of a set of premises.
     *
     * @param premises the premises
     * @param reason   why each of them is required
     * @return the requirements
     */
    private static List<EvidenceRequirement> requirements(List<String> premises, String reason) {
        List<EvidenceRequirement> requirements = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String premise : premises) {
            if (!seen.add(premise)) {
                continue;
            }
            requirements.add(new EvidenceRequirement(premise, premise, premise,
                    ClaimStatus.SUPPORTED, reason));
        }
        return List.copyOf(requirements);
    }
}
