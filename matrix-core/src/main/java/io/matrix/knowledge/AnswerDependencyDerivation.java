package io.matrix.knowledge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / ANSWER-NECESSITY — derives what a task's ANSWER depends on, from the workspace's own
 * recorded structure.
 *
 * <p><b>Why this exists.</b> The previous milestone derived the task's necessary evidence by
 * <b>leave-one-source-out ablation of the workspace's own reading</b>. That derivation can only
 * see what the <b>reading</b> would lose, and it therefore makes two mistakes that the
 * milestone's §9 named as its next open questions:</p>
 *
 * <ol>
 *   <li>an <b>incidental</b> dependency — a claim the reading reaches although the answer does
 *       not rest on it — is kept as a requirement, because removing it would change the
 *       <i>reading</i>;</li>
 *   <li>a <b>necessary premise the reading never reached</b> is not required at all, because the
 *       reading's own proposition set does not contain it.</li>
 * </ol>
 *
 * <p><b>What this class does instead.</b> It reads the workspace's <b>recorded derivations</b> —
 * the inferences the workspace itself holds, each a premise set, a connective, a conclusion and
 * a verdict — and asks what the <b>answer</b> rests on:</p>
 *
 * <ol>
 *   <li>the <b>reference answer</b> is the workspace's own reading of the task over the whole
 *       view, and {@code A} is the set of claims that answer carries;</li>
 *   <li>the workspace's <b>rules</b> are its recorded derivations;</li>
 *   <li>a rule is <b>valid</b> iff the production entailment checker
 *       ({@link EntailmentChecker}) says it holds over the workspace's <b>established</b>
 *       claims. The verdict is <b>re-checked</b>, never taken on trust: a rule whose premise has
 *       been taken back is no longer valid, because its premise is no longer established;</li>
 *   <li>the <b>dependency</b> is the closure of {@code A} under the valid rules: a valid rule
 *       that concludes a claim of the closure contributes its premises;</li>
 *   <li>the <b>requirements</b> are the premises the answer's conclusions rest on — and a claim
 *       of the answer that <b>no valid rule depends upon</b> is <b>evidence, not a
 *       requirement</b>: it is carried with the answer and it is not demanded of the scope;</li>
 *   <li>when two different rules reach the same conclusion, each premise set is a
 *       <b>sufficient set</b> of its own, and the second is an <b>alternative sufficient
 *       set</b>.</li>
 * </ol>
 *
 * <p><b>What it never reads.</b> A word of the question, a concept name, a domain, a case
 * identifier, a confidence number or a coverage threshold. It reads no <b>text</b> at all: the
 * only inputs are the workspace as it is, the question's own text, and the retriever's own
 * numbers.</p>
 *
 * <p><b>What it is not.</b> It is not a threshold, not a relevance rule, not a confidence rule,
 * not a provenance rule and not an applicability rule. A requirement's source decides whether a
 * scope <b>carries</b> it and never whether the claim is <b>required</b>.</p>
 */
public final class AnswerDependencyDerivation {

    /** The workbench the derivation reads through. */
    private final KnowledgeWorkbench workbench;

    /** The checker that re-verifies every recorded rule. */
    private final EntailmentChecker checker;

    /**
     * Whether a broken dependency is <b>reported</b>.
     *
     * <p><b>Why this is an input.</b> The RED reproduction has to show the defect as it stood
     * before the correction: the derivation ran, it found that the premise the answer rests on
     * had been withdrawn, and it <b>said nothing</b> — so the rule could not tell that from the
     * absence of a derivation and fell back to the incumbent, which admitted the scope. With the
     * reporting switched off, the derivation returns exactly what it returned then: an empty set
     * that means "the dependency could not be derived". <b>Every workbench the product builds
     * reports.</b></p>
     */
    private final boolean reportingEnabled;

    /**
     * @param workbench the workbench the derivation reads through
     */
    public AnswerDependencyDerivation(KnowledgeWorkbench workbench) {
        this(workbench, true);
    }

    /**
     * @param workbench       the workbench the derivation reads through
     * @param reportingEnabled whether a broken dependency is reported
     */
    public AnswerDependencyDerivation(KnowledgeWorkbench workbench, boolean reportingEnabled) {
        if (workbench == null) {
            throw new IllegalArgumentException("workbench must not be null");
        }
        this.workbench = workbench;
        this.checker = new EntailmentChecker();
        this.reportingEnabled = reportingEnabled;
    }

    /**
     * Derives the evidence the task's answer depends on.
     *
     * @param view        the workspace as it is
     * @param statistics  the view whose claims define the relevance statistics; null means the
     *                    view itself
     * @param question    the question
     * @param level       the abstraction level the answer would be asked for
     * @param historical  whether the reading would be a historical one
     * @return the task's answer dependency
     */
    public TaskPrerequisites derive(KnowledgeSnapshot view, KnowledgeSnapshot statistics,
            String question, AbstractionLevel level, boolean historical) {
        if (view == null) {
            return none("", "there is no view to derive the answer's evidence "
                    + "from");
        }
        String workspaceId = view.workspaceId();
        String taskKey = taskKey(view, question, level);
        DialogueContext context = historical ? new DialogueContext(workspaceId)
                : workbench.context(workspaceId);
        String expanded = context.expand(question);
        String asked = expanded.equals(question) ? question : expanded;
        KnowledgeSnapshot statisticsView = statistics == null ? view : statistics;
        KnowledgeStatistics statisticsIndex = workbench.statisticsOf(workspaceId, statisticsView);
        double floor = KnowledgeRetriever.configuredMinimumCoverage();
        Map<String, float[]> bindings = historical ? Map.of() : workbench.weakenedBindings(workspaceId);

        // ── THE REFERENCE ANSWER ─────────────────────────────────────────────────────────
        // A is the set of claims the workspace's own reading of this task carries. It is the
        // reference answer: the workspace's own account of the task, over the whole view.
        KnowledgeStatistics viewStatistics = workbench.statisticsOf(workspaceId, view);
        KnowledgeRetriever workspaceReader = new KnowledgeRetriever(view, statisticsView,
                viewStatistics, statisticsIndex, floor, bindings);
        KnowledgeRetriever.Relevance reference = workspaceReader.relevance(asked);
        List<String> cited = reference.relevantClaimIds();
        if (cited.isEmpty()) {
            return none(taskKey, "the workspace's own reading of this question "
                    + "reaches no claim that may be cited, so the task has no answer whose "
                    + "evidence could be named");
        }
        Map<String, Claim> claimsById = claimsById(view);
        Set<String> answered = new LinkedHashSet<>(cited);

        // ── THE WORKSPACE'S OWN RULES, RE-VERIFIED ───────────────────────────────────────
        // A recorded verdict says what the check said WHEN IT RAN. A premise that has been
        // taken back since then is no longer established, and a rule that rests on it no
        // longer holds — so every rule is re-checked against the workspace as it is NOW.
        List<Derivation> rules = view.derivations();
        if (rules.isEmpty()) {
            return none(taskKey, "the workspace holds no recorded inference, "
                    + "so the answer's dependency is not recorded and cannot be derived");
        }

        // ── THE RULES THAT BEAR ON THIS ANSWER ──────────────────────────────────────────
        // The DEPENDENCY STRUCTURE of the answer is the reachability over the recorded rules:
        // a rule bears on the answer when its conclusion is a claim the answer carries, or a
        // premise of such a rule — and that is a TRANSITIVE relation, because a rule's premise
        // may itself be the conclusion of another rule.
        //
        // The traversal is over EVERY recorded rule, not only over the ones that hold, and it
        // is not restricted to the claims the reading happened to cite. **That is the whole
        // point.** A premise the reading never reached is still a requirement, and an account
        // that rests on a withdrawn premise is broken even when the account's conclusion is
        // two steps away from the answer. A traversal that stopped at the cited claims would
        // miss exactly that, and the withdrawn premise would fall out of the requirement set
        // without anyone noticing — which is the defect this derivation exists to close.
        Structure structure = structure(rules, answered);
        List<Derivation> bearing = structure.rules();
        if (bearing.isEmpty()) {
            return none(taskKey, "the workspace holds no recorded inference "
                    + "that reaches a claim this answer carries, so the answer's dependency is "
                    + "not recorded and cannot be derived");
        }
        List<Derivation> valid = validRules(view, rules);

        // ── THE ACCOUNTS OF THE ANSWER'S EVIDENCE ────────────────────────────────────────
        // The answer carries claims, and each of those claims has an account: the recorded
        // inference that says what it rests on. An account that no longer holds is a finding
        // about the workspace, and the derivation has to REPORT it instead of quietly
        // dropping the premise and carrying on with a smaller requirement set.
        //
        // Three findings, and they are told apart: an account whose premise was TAKEN BACK
        // and whose conclusion has no account left that holds (INVALIDATED — the evidence was
        // retracted); an account whose conclusion is carried by another account that still holds
        // (CONFLICTING — the accounts disagree, and the dispute is reported); and an account
        // whose premises were never established (UNAVAILABLE — the rule cannot decide, and the
        // absence of evidence is not evidence of invalidity).
        PrerequisiteOutcome outcome = PrerequisiteOutcome.SUFFICIENT;
        String account = null;
        Account finding = reportingEnabled
                ? accounts(bearing, valid, claimsById, structure.reached(), view.contradictions())
                : null;
        if (finding != null) {
            outcome = finding.outcome();
            account = finding.reason();
        }
        if (outcome == PrerequisiteOutcome.UNAVAILABLE) {
            // THE RULE CANNOT DECIDE. No account of the answer's evidence holds, and none of
            // them was refuted — the workspace has simply not established the premises. The
            // honest answer is that the dependency could not be derived, and the incumbent's
            // verdict stands: the absence of derivation metadata is NOT evidence of
            // invalidity.
            if (!reportingEnabled) {
                return none(taskKey, "the workspace holds no recorded inference that reaches a "
                        + "claim this answer carries with a premise that is still established, so "
                        + "the answer's dependency is not recorded and cannot be derived");
            }
            return none(taskKey, account);
        }

        // ── THE CLOSURE — what the answer's claims rest on ──────────────────────────────
        // D is the closure of A under the valid rules: if a valid rule concludes a claim of
        // D, its premises join D. A premise the reading never reached still joins D — the
        // answer rests on it whether or not the reading found it.
        Set<String> closure = new LinkedHashSet<>(answered);
        Set<String> derived = new LinkedHashSet<>();
        List<String> worklist = new ArrayList<>(answered);
        while (!worklist.isEmpty()) {
            String current = worklist.remove(worklist.size() - 1);
            for (Derivation rule : valid) {
                if (!rule.conclusionClaimId().equals(current)) {
                    continue;
                }
                derived.add(current);
                for (String premise : rule.premiseClaimIds()) {
                    Claim premiseClaim = claimsById.get(premise);
                    if (premiseClaim == null || !EpistemicPolicy.isCitable(premiseClaim.status())) {
                        continue;
                    }
                    if (closure.add(premise)) {
                        worklist.add(premise);
                    }
                }
            }
        }

        if (derived.isEmpty() && outcome == PrerequisiteOutcome.SUFFICIENT) {
            // THE DEPENDENCY IS NOT DERIVABLE — no recorded inference that bears on this answer
            // reaches a claim it can carry. The empty requirement list says that the rule could
            // not decide; it does NOT say that the evidence is invalid, because nothing was
            // taken back.
            if (!reportingEnabled) {
                // THE STATE BEFORE THE CORRECTION — the derivation ran, found the dependency
                // broken, and said nothing, so the rule could not tell that from the absence
                // of a derivation. The RED reproduction walks exactly this path.
                return none(taskKey, "the workspace holds no recorded inference that reaches a "
                        + "claim this answer carries with a premise that is still established, so "
                        + "the answer's dependency is not recorded and cannot be derived");
            }
            return none(taskKey, "no recorded inference that bears on this answer reaches a claim "
                    + "the workspace can carry, so the answer's dependency cannot be derived");
        }

        // ── THE ROUTES — the premise sets a conclusion can rest on ───────────────────────
        // A conclusion two different rules reach has more than one sufficient set of
        // premises: the first route is what the answer must carry, the others are the
        // ALTERNATIVES.
        Map<String, List<Set<String>>> routes = new LinkedHashMap<>();
        for (String conclusion : derived) {
            routes.put(conclusion, routesOf(conclusion, valid, derived, routes,
                    new LinkedHashSet<>()));
        }

        // ── THE REQUIREMENTS — the base claims of the first route of every conclusion ─────
        // A premise that is itself the conclusion of a rule contributes ITS route, not
        // itself: what the workspace must hold is the base of the account, not an
        // intermediate conclusion. A claim of the answer that no valid rule depends upon is
        // evidence, not a requirement: it is carried with the answer and it is not demanded
        // of the scope.
        List<String> conclusions = new ArrayList<>(derived);
        Set<String> base = new LinkedHashSet<>();
        for (String conclusion : conclusions) {
            List<Set<String>> conclusionRoutes = routes.get(conclusion);
            if (conclusionRoutes == null || conclusionRoutes.isEmpty()) {
                continue;
            }
            for (String member : conclusionRoutes.get(0)) {
                base.addAll(baseOf(member, derived, routes, new LinkedHashSet<>()));
            }
        }

        List<EvidenceRequirement> necessary = requirements(view, claimsById, new ArrayList<>(base));
        if (necessary.isEmpty() && outcome != PrerequisiteOutcome.SUFFICIENT) {
            // ── THE FINDING SURVIVES AN EMPTY REQUIREMENT SET ────────────────────────────
            // The accounts were classified above, and that classification is a FACT ABOUT THE
            // WORKSPACE: a premise the answer rests on was taken back, and no other account of
            // the conclusion holds. Returning "the derivation could not decide" here would
            // hand the scope straight back to the incumbent's fallback — and the fallback is
            // exactly what a known invalid prerequisite must not reach.
            //
            // The independent adversarial review of 2026-11-29 demonstrated this path on the
            // milestone's own corpus: two premises withdrawn, the classification computed as
            // INVALIDATED, the requirement set empty — and the rule ADMITTING the scope with
            // the reason "the incumbent's verdict stands". The defect this milestone exists to
            // close was re-entering through this branch.
            String emptyReason = "the answer's recorded dependency names no claim the workspace "
                    + "can carry, so the task's evidence cannot be derived"
                    + (account == null ? "" : "; " + account);
            if (outcome.forbids()) {
                return new TaskPrerequisites(taskKey, List.of(), List.of(),
                        propositions(claimsById, cited), TaskPrerequisites.ANSWER_DEPENDENCY,
                        emptyReason, outcome);
            }
            return TaskPrerequisites.conflicting(taskKey, List.of(), List.of(), emptyReason,
                    TaskPrerequisites.ANSWER_DEPENDENCY);
        }
        if (necessary.isEmpty()) {
            // The base of the account names no claim the workspace can carry, and nothing was
            // found against the accounts: that is a dependency that cannot be derived into a
            // requirement set — and it is NOT a finding of invalidity: nothing was taken back,
            // the workspace simply holds no claim the account can be stated in terms of.
            if (!reportingEnabled) {
                return none(taskKey, "the answer's recorded dependency names no claim the "
                        + "workspace can carry, so the task's evidence cannot be derived");
            }
            return none(taskKey, "the answer's recorded dependency names no claim the workspace "
                    + "can carry, so the task's evidence cannot be derived");
        }

        // ── THE ALTERNATIVES — another route to the same conclusion ─────────────────────
        // A conclusion two rules reach has a second sufficient set of premises. A scope that
        // carries the second route is adequate without carrying every requirement of the
        // first: the answer rests on one route or the other, not on both.
        List<List<EvidenceRequirement>> alternatives = new ArrayList<>();
        for (String conclusion : conclusions) {
            List<Set<String>> conclusionRoutes = routes.get(conclusion);
            if (conclusionRoutes == null || conclusionRoutes.size() < 2) {
                continue;
            }
            List<EvidenceRequirement> necessaryRoute = new ArrayList<>();
            for (String member : conclusionRoutes.get(0)) {
                for (String baseClaim : baseOf(member, derived, routes, new LinkedHashSet<>())) {
                    EvidenceRequirement requirement = requirementOf(claimsById, baseClaim);
                    if (requirement != null) {
                        necessaryRoute.add(requirement);
                    }
                }
            }
            for (int index = 1; index < conclusionRoutes.size(); index++) {
                List<EvidenceRequirement> alternative = new ArrayList<>();
                for (String member : conclusionRoutes.get(index)) {
                    for (String baseClaim : baseOf(member, derived, routes, new LinkedHashSet<>())) {
                        EvidenceRequirement requirement = requirementOf(claimsById, baseClaim);
                        if (requirement != null) {
                            alternative.add(requirement);
                        }
                    }
                }
                if (alternative.isEmpty() || sameSet(alternative, necessaryRoute)) {
                    continue;
                }
                alternatives.add(List.copyOf(alternative));
            }
        }

        // ── THE ALTERNATIVE OF A STATED CONCLUSION ─────────────────────────────────────
        // A requirement's proposition is ALSO stated by an ACTIVE claim of another source:
        // then a scope that carries that other source carries the evidence of that
        // requirement without carrying the source the requirement came from. The
        // alternative set is the necessary set with that one requirement carried by the
        // other source — the scope need not carry the first route in full.
        Set<String> necessarySources = new LinkedHashSet<>();
        for (EvidenceRequirement requirement : necessary) {
            necessarySources.add(requirement.sourceId());
        }
        for (EvidenceRequirement requirement : necessary) {
            for (Claim other : view.claims()) {
                if (other.id().equals(requirement.claimId())
                        || other.introducedBySourceId() == null
                        || necessarySources.contains(other.introducedBySourceId())
                        || !EpistemicPolicy.isCitable(other.status())) {
                    continue;
                }
                if (!other.proposition().equals(requirement.proposition())) {
                    continue;
                }
                List<EvidenceRequirement> alternative = new ArrayList<>();
                for (EvidenceRequirement one : necessary) {
                    if (one.claimId().equals(requirement.claimId())) {
                        continue;
                    }
                    alternative.add(one);
                }
                alternative.add(new EvidenceRequirement(other.id(), other.proposition(),
                        other.introducedBySourceId(), other.status(),
                        "the source " + other.introducedBySourceId() + " states the same evidence "
                                + "as the source " + requirement.sourceId() + " did"));
                alternatives.add(List.copyOf(alternative));
                break;
            }
        }

        String reason = "the workspace's own reading of this question carries " + answered.size()
                + " claim(s); " + valid.size() + " of the " + rules.size() + " recorded inference(s) "
                + "are valid over the workspace's established claims, " + derived.size()
                + " of them reach a claim this answer carries, and the answer therefore rests on "
                + necessary.size() + " premise(s)";

        // ── THE ACCOUNTS THAT DISAGREE ───────────────────────────────────────────────────
        // The finding about the accounts of the answer's evidence was made before the closure
        // was computed — and it is carried into the reason, so that a reader can see WHY the
        // scope was refused and not only that it was.
        if (account != null) {
            reason = reason + "; " + account;
        }
        if (outcome.forbids()) {
            // THE UNIFORM FORM. An invalidated outcome carries NO requirement set: the evidence
            // the answer rests on cannot be relied upon, and a requirement set built on it
            // would ask the scope for evidence that is not evidence any more. The served
            // acquisition path decides whether to ask for evidence by the requirement set
            // being empty, and it must not raise a request for the premises of a dependency
            // that has just been declared unusable.
            //
            // A CONFLICTING outcome is NOT here: the dispute is reported, the account that
            // still holds carries the requirement set, and the scope is measured against it —
            // never against the incumbent, which knows nothing about the accounts.
            return new TaskPrerequisites(taskKey, List.of(), List.of(),
                    propositions(claimsById, cited), TaskPrerequisites.ANSWER_DEPENDENCY, reason,
                    outcome);
        }
        return new TaskPrerequisites(taskKey, necessary, alternatives,
                propositions(claimsById, cited), TaskPrerequisites.ANSWER_DEPENDENCY, reason,
                outcome);
    }

    /**
     * The rules that bear on an answer: a rule whose conclusion is a claim the answer carries,
     * or a premise of such a rule — TRANSITIVELY.
     *
     * <p><b>Why the traversal is transitive and over every recorded rule.</b> Two reasons, and
     * both of them are the defect this derivation exists to close.</p>
     *
     * <p><b>First: over every recorded rule, not only over the ones that hold.</b> A rule that no
     * longer holds is exactly what this derivation has to report. If the set were computed over
     * the valid rules alone, a broken rule would simply not be there — and the derivation would
     * say "the workspace holds no recorded inference", which is a statement about <b>absence</b>
     * where the truth is <b>invalidation</b>.</p>
     *
     * <p><b>Second: transitively, and not only over the claims the reading cited.</b> A rule's
     * premise may itself be the conclusion of another rule, and that second rule may rest on a
     * premise that has been withdrawn. A traversal that stopped at the claims the reading
     * happened to cite would never reach the broken account, and the withdrawn premise would
     * fall out of the requirement set <b>silently</b> — the scope would then be admitted on the
     * survivors, and the evidence the answer rests on would have been taken back without the
     * route ever noticing. The independent adversarial review of 2026-11-29 found exactly that
     * shape, on this milestone's own corpus, and it is why the traversal is transitive.</p>
     *
     * @param rules    the recorded rules
     * @param answered the claims the answer carries
     * @return the rules that bear on the answer
     */
    private static Structure structure(List<Derivation> rules, Set<String> answered) {
        List<Derivation> bearing = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Set<String> reached = new LinkedHashSet<>(answered);
        List<String> worklist = new ArrayList<>(answered);
        while (!worklist.isEmpty()) {
            String current = worklist.remove(worklist.size() - 1);
            for (Derivation rule : rules) {
                if (!rule.conclusionClaimId().equals(current)) {
                    continue;
                }
                String key = rule.id() == null
                        ? rule.conclusionClaimId() + "#" + String.join(",", rule.premiseClaimIds())
                        : rule.id();
                if (!seen.add(key)) {
                    continue;
                }
                bearing.add(rule);
                for (String premise : rule.premiseClaimIds()) {
                    if (reached.add(premise)) {
                        worklist.add(premise);
                    }
                }
            }
        }
        return new Structure(List.copyOf(bearing), Set.copyOf(reached));
    }

    /**
     * The dependency structure of an answer: the rules that bear on it and the claims its
     * dependency reaches.
     *
     * @param rules   the rules that bear on the answer
     * @param reached the claims the answer's dependency reaches
     */
    private record Structure(List<Derivation> rules, Set<String> reached) {
    }

    /**
     * What the accounts of the answer's evidence came to.
     *
     * <p><b>The classification, and the reference it is made against.</b> The accounts are
     * classified <b>per conclusion</b>: a conclusion the answer's evidence rests on may have one
     * account, two or more, and what matters is whether an account of <b>that</b> conclusion
     * still holds. The classification is made against the <b>workspace as it is</b> — the
     * document family's reference — and not against a scope, because the derivation runs once per
     * assessment and the scope is judged against the requirement set it produces.</p>
     *
     * <p><b>What the reason names.</b> A premise that has been <b>withdrawn</b> — superseded or
     * refuted — says the evidence the answer rests on has been <b>taken back</b>. That is a
     * <b>known</b> fact about the workspace, and it is what separates
     * {@link PrerequisiteOutcome#INVALIDATED} from everything else.</p>
     *
     * <p><b>The three cases, and why they are three.</b></p>
     * <ul>
     *   <li><b>No account of the conclusion holds, and one of them rests on a premise that was
     *       taken back</b> → {@link PrerequisiteOutcome#INVALIDATED}. The answer's evidence was
     *       retracted and nothing is left to carry it. A scope must not be admitted on the
     *       survivors.</li>
     *   <li><b>An account of the conclusion holds and another does not</b> →
     *       {@link PrerequisiteOutcome#CONFLICTING}. The accounts of the conclusion disagree,
     *       and the workspace is told so — but a scope that carries the account which still holds
     *       may serve the task on it. Refusing it because a <b>rival</b> account could not be
     *       checked is the over-strictness the independent adversarial review of 2026-11-29
     *       measured, and this is its remedy.</li>
     *   <li><b>No account of the conclusion holds and none of them rests on a premise that was
     *       taken back</b> → {@link PrerequisiteOutcome#UNAVAILABLE}. The workspace has not
     *       established the premises, and <b>the absence of evidence is not evidence of
     *       invalidity</b>: the rule cannot decide, and the incumbent's verdict stands.</li>
     * </ul>
     *
     * <p><b>What is NOT a finding.</b> An account whose premise is merely <b>not established</b>
     * — a proposal, a hypothesis, a draft — is an account that <b>cannot be verified</b>, not an
     * account that has been <b>refuted</b>. The two are different facts, and the difference
     * matters: an unverifiable account does not carry the answer, but it does not refute it
     * either, and another account of the same conclusion may hold in its place.</p>
     *
     * @param bearing        the rules that bear on the answer
     * @param valid          the rules that hold over the workspace as it is
     * @param claimsById     the claims by identifier
     * @param closure        the claims the answer's dependency reaches
     * @param contradictions the conflicts the workspace itself records
     * @return the finding, or null when nothing is found
     */
    private static Account accounts(List<Derivation> bearing, List<Derivation> valid,
            Map<String, Claim> claimsById, Set<String> closure, List<Contradiction> contradictions) {
        Set<Derivation> holding = new LinkedHashSet<>(valid);
        Map<String, List<Derivation>> byConclusion = new LinkedHashMap<>();
        for (Derivation rule : bearing) {
            byConclusion.computeIfAbsent(rule.conclusionClaimId(), key -> new ArrayList<>())
                    .add(rule);
        }
        String invalidated = null;
        String disputed = null;
        String undecided = null;
        for (Map.Entry<String, List<Derivation>> entry : byConclusion.entrySet()) {
            String conclusion = entry.getKey();
            List<Derivation> holds = new ArrayList<>();
            List<Derivation> breaks = new ArrayList<>();
            for (Derivation rule : entry.getValue()) {
                if (holding.contains(rule)) {
                    holds.add(rule);
                } else {
                    breaks.add(rule);
                }
            }
            if (breaks.isEmpty()) {
                // EVERY ACCOUNT OF THIS CONCLUSION HOLDS — there is nothing to report about it.
                continue;
            }
            // THE PREMISE THAT WAS TAKEN BACK — withdrawn means SUPERSEDED or REFUTED, which is
            // what EpistemicPolicy.isWithdrawn answers. It is not 'refuted' alone.
            String withdrawn = null;
            for (Derivation rule : breaks) {
                for (String premise : rule.premiseClaimIds()) {
                    Claim claim = claimsById.get(premise);
                    if (claim != null && EpistemicPolicy.isWithdrawn(claim.status())) {
                        withdrawn = claim.proposition();
                        break;
                    }
                }
                if (withdrawn != null) {
                    break;
                }
            }
            if (withdrawn != null) {
                if (holds.isEmpty()) {
                    // NO ACCOUNT OF THE CONCLUSION HOLDS, and one of them rests on a premise the
                    // workspace took back. The answer's evidence was retracted and nothing is
                    // left to carry it.
                    invalidated = "the recorded inference that would carry this answer's evidence "
                            + "rests on a premise that has been withdrawn (\"" + withdrawn + "\"), and "
                            + "no other account of the claim " + conclusion + " holds, so the "
                            + "answer's dependency no longer holds";
                    break;
                }
                if (disputed == null) {
                    // THE ACCOUNTS OF THE CONCLUSION DISAGREE — one holds and the other rests on
                    // a premise that was taken back. The dispute is reported; the account that
                    // still holds may serve the scope.
                    disputed = "another account of the claim " + conclusion + " rests on a premise "
                            + "that has been withdrawn (\"" + withdrawn + "\"), while the account that "
                            + "holds says the same claim follows in another way, so the accounts "
                            + "of the answer's evidence are disputed";
                }
            } else if (holds.isEmpty() && undecided == null) {
                // NO ACCOUNT HOLDS AND NONE OF THEM WAS REFUTED — the workspace has not
                // established the premises. The absence of evidence is not evidence of
                // invalidity, so the rule cannot decide.
                undecided = "every account of the claim " + conclusion + " rests on a premise the "
                        + "workspace has not established, so the answer's dependency cannot be "
                        + "derived";
            }
        }
        if (invalidated != null) {
            return new Account(PrerequisiteOutcome.INVALIDATED, invalidated);
        }
        String conflict = conflictBetween(closure, contradictions, claimsById);
        if (conflict != null) {
            return new Account(PrerequisiteOutcome.CONFLICTING, conflict);
        }
        // THE CONTESTED CLAIM — the workspace itself records that credible sources disagree
        // about a claim the answer's evidence rests on. That is a fact about the workspace, not
        // an inference about it.
        for (String claimId : closure) {
            Claim claim = claimsById.get(claimId);
            if (claim != null && claim.status() == ClaimStatus.CONTESTED) {
                return new Account(PrerequisiteOutcome.CONFLICTING,
                        "the claim \"" + claim.proposition() + "\" is contested — credible "
                                + "sources disagree about it — so the answer's evidence is "
                                + "disputed");
            }
        }
        if (disputed != null) {
            return new Account(PrerequisiteOutcome.CONFLICTING, disputed);
        }
        if (undecided != null) {
            return new Account(PrerequisiteOutcome.UNAVAILABLE, undecided);
        }
        return null;
    }

    /**
     * The conflict the workspace itself records among the claims the answer's evidence rests on.
     *
     * <p><b>Why this is a separate trigger.</b> The account comparison says that two recorded
     * inferences about the same conclusion do not both hold. A {@link Contradiction} says
     * something the account comparison cannot: the workspace has <b>recorded</b> that two of the
     * claims the answer's evidence rests on contradict each other. That is a fact about the
     * workspace's own sources, and it is the grounding that does not depend on the reading
     * having happened to cite the claim in dispute.</p>
     *
     * @param closure        the claims the answer's dependency reaches
     * @param contradictions the conflicts the workspace itself records
     * @param claimsById     the claims by identifier
     * @return the reason, or null when the workspace records no conflict over the evidence
     */
    private static String conflictBetween(Set<String> closure, List<Contradiction> contradictions,
            Map<String, Claim> claimsById) {
        if (contradictions == null || contradictions.isEmpty()) {
            return null;
        }
        for (Contradiction contradiction : contradictions) {
            String left = contradiction.claimAId();
            String right = contradiction.claimBId();
            boolean leftIn = closure.contains(left);
            boolean rightIn = closure.contains(right);
            if (!leftIn && !rightIn) {
                continue;
            }
            String claimId = leftIn ? left : right;
            Claim claim = claimsById.get(claimId);
            String proposition = claim == null ? claimId : claim.proposition();
            return "the workspace itself records a conflict (" + contradiction.kind() + ") between "
                    + "two of the claims this answer's evidence rests on (\"" + proposition + "\"), "
                    + "so the sources disagree about it and the answer's evidence is disputed";
        }
        return null;
    }

    /**
     * What the accounts of the answer's evidence came to.
     *
     * @param outcome the outcome
     * @param reason  why, in words a reader can act on
     */
    private record Account(PrerequisiteOutcome outcome, String reason) {
    }

    /**
     * The premise sets a conclusion can rest on.
     *
     * @param conclusion the conclusion
     * @param valid      the valid rules
     * @param derived    the conclusions that are derived
     * @param routes     the routes already computed
     * @param guard      the conclusions being computed, against a cycle
     * @return the routes
     */
    private List<Set<String>> routesOf(String conclusion, List<Derivation> valid,
            Set<String> derived, Map<String, List<Set<String>>> routes, Set<String> guard) {
        List<Set<String>> known = routes.get(conclusion);
        if (known != null) {
            return known;
        }
        if (!guard.add(conclusion)) {
            return List.of();
        }
        List<Set<String>> found = new ArrayList<>();
        for (Derivation rule : valid) {
            if (!rule.conclusionClaimId().equals(conclusion)) {
                continue;
            }
            Set<String> route = new LinkedHashSet<>();
            for (String premise : rule.premiseClaimIds()) {
                route.add(premise);
            }
            if (route.isEmpty()) {
                continue;
            }
            found.add(route);
        }
        guard.remove(conclusion);
        routes.put(conclusion, List.copyOf(found));
        return List.copyOf(found);
    }

    /**
     * The requirement of a claim, when the claim is one the workspace can carry.
     *
     * @param claimsById the claims by identifier
     * @param claimId    the claim
     * @return the requirement, or null
     */
    private static EvidenceRequirement requirementOf(Map<String, Claim> claimsById, String claimId) {
        Claim claim = claimsById.get(claimId);
        if (claim == null || !EpistemicPolicy.isCitable(claim.status())) {
            return null;
        }
        String sourceId = claim.introducedBySourceId();
        if (sourceId == null) {
            return null;
        }
        return new EvidenceRequirement(claim.id(), claim.proposition(), sourceId, claim.status(),
                "the answer's conclusion rests on this claim, and the claim is not derived from "
                        + "any other claim the workspace holds");
    }

    /**
     * Whether two sets of requirements carry the same claims.
     *
     * @param left  the first set
     * @param right the second set
     * @return whether they carry the same claims
     */
    private static boolean sameSet(List<EvidenceRequirement> left, List<EvidenceRequirement> right) {
        if (left.size() != right.size()) {
            return false;
        }
        Set<String> leftIds = new LinkedHashSet<>();
        for (EvidenceRequirement requirement : left) {
            leftIds.add(requirement.claimId());
        }
        for (EvidenceRequirement requirement : right) {
            if (!leftIds.contains(requirement.claimId())) {
                return false;
            }
        }
        return true;
    }

    /**
     * The base claims of a route member: the claim itself when nothing derives it, and the base
     * claims of its own route when something does.
     *
     * @param claim    the claim
     * @param derived  the conclusions that are derived
     * @param routes   the routes
     * @param guard    the claims being computed, against a cycle
     * @return the base claims
     */
    private Set<String> baseOf(String claim, Set<String> derived,
            Map<String, List<Set<String>>> routes, Set<String> guard) {
        if (!derived.contains(claim)) {
            return Set.of(claim);
        }
        if (!guard.add(claim)) {
            return Set.of();
        }
        Set<String> base = new LinkedHashSet<>();
        List<Set<String>> claimRoutes = routes.get(claim);
        if (claimRoutes != null && !claimRoutes.isEmpty()) {
            for (String member : claimRoutes.get(0)) {
                base.addAll(baseOf(member, derived, routes, guard));
            }
        }
        guard.remove(claim);
        return base;
    }

    /**
     * The prerequisites of a task the answer's dependency cannot be derived for.
     *
     * <p><b>Why the name is carried.</b> A record that says "no prerequisites" without saying
     * which derivation failed to produce them cannot be read: the reader would assume the task
     * needs nothing, and the rule would admit every scope. The name says that the
     * answer-dependency derivation is the one that could not decide.</p>
     *
     * @param taskKey the task
     * @param reason  why the task has no requirements
     * @return the empty set, with the reason and the derivation's name
     */
    private TaskPrerequisites none(String taskKey, String reason) {
        return TaskPrerequisites.none(taskKey, reason, TaskPrerequisites.ANSWER_DEPENDENCY);
    }

    /**
     * The requirements of a set of claims: the source each claim was introduced by.
     *
     * @param view        the workspace
     * @param claimsById  the claims by identifier
     * @param claimIds    the claims
     * @return the requirements
     */
    private List<EvidenceRequirement> requirements(KnowledgeSnapshot view, Map<String, Claim> claimsById,
            List<String> claimIds) {
        List<EvidenceRequirement> requirements = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String claimId : claimIds) {
            if (!seen.add(claimId)) {
                continue;
            }
            Claim claim = claimsById.get(claimId);
            if (claim == null) {
                continue;
            }
            if (!EpistemicPolicy.isCitable(claim.status())) {
                continue;
            }
            String sourceId = claim.introducedBySourceId();
            if (sourceId == null) {
                continue;
            }
            requirements.add(new EvidenceRequirement(claim.id(), claim.proposition(), sourceId,
                    claim.status(), "the answer's conclusion rests on this claim, and the claim "
                            + "is not derived from any other claim the workspace holds"));
        }
        return List.copyOf(requirements);
    }

    /**
     * The rules that hold over the workspace's established claims.
     *
     * <p><b>Why the verdict is re-checked.</b> A recorded verdict says what the check said
     * <b>when it ran</b>. A premise that has been taken back since then is no longer
     * established, and a rule that rests on it no longer holds — so the rule is re-checked
     * against the workspace as it is <b>now</b>, and a rule whose premises are no longer
     * established is not a rule the answer may rest on.</p>
     *
     * @param view  the workspace
     * @param rules the recorded rules
     * @return the valid rules
     */
    private List<Derivation> validRules(KnowledgeSnapshot view, List<Derivation> rules) {
        Set<String> established = new LinkedHashSet<>();
        for (Claim claim : view.claims()) {
            if (EpistemicPolicy.isEstablished(claim.status())) {
                established.add(claim.id());
            }
        }
        List<Derivation> valid = new ArrayList<>();
        for (Derivation rule : rules) {
            Claim conclusion = null;
            for (Claim claim : view.claims()) {
                if (claim.id().equals(rule.conclusionClaimId())) {
                    conclusion = claim;
                    break;
                }
            }
            if (conclusion == null || !EpistemicPolicy.isCitable(conclusion.status())) {
                continue;
            }
            Set<String> frame = new LinkedHashSet<>();
            for (String premise : rule.premiseClaimIds()) {
                if (established.contains(premise)) {
                    frame.add(premise);
                }
            }
            DerivationStatus status = checker.check(rule, frame, rules);
            if (status == DerivationStatus.DERIVED_VALID) {
                valid.add(rule);
            }
        }
        return List.copyOf(valid);
    }

    /**
     * The propositions of a set of claims.
     *
     * @param claimsById the claims by identifier
     * @param claimIds   the claims
     * @return the propositions
     */
    private static List<String> propositions(Map<String, Claim> claimsById, List<String> claimIds) {
        List<String> propositions = new ArrayList<>();
        for (String claimId : claimIds) {
            Claim claim = claimsById.get(claimId);
            if (claim != null) {
                propositions.add(claim.proposition());
            }
        }
        return List.copyOf(propositions);
    }

    /**
     * The claims of a view, by identifier.
     *
     * @param view the view
     * @return the claims
     */
    private static Map<String, Claim> claimsById(KnowledgeSnapshot view) {
        Map<String, Claim> byId = new LinkedHashMap<>();
        for (Claim claim : view.claims()) {
            byId.put(claim.id(), claim);
        }
        return byId;
    }

    /**
     * The key of a task: the question, the level and the identity of the view the derivation
     * was made against, so a derivation is never reused for another task or another view.
     *
     * @param view     the view
     * @param question the question
     * @param level    the level
     * @return the key
     */
    private static String taskKey(KnowledgeSnapshot view, String question, AbstractionLevel level) {
        StringBuilder claims = new StringBuilder();
        List<String> ids = new ArrayList<>();
        for (Claim claim : view.claims()) {
            ids.add(claim.id());
        }
        ids.sort(String::compareTo);
        for (String id : ids) {
            claims.append(id).append(';');
        }
        return view.workspaceId() + "|" + (level == null ? "" : level.name()) + "|" + question + "|"
                + Integer.toHexString(claims.toString().hashCode());
    }
}
