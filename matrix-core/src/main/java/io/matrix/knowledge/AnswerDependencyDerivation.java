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
     * @param workbench the workbench the derivation reads through
     */
    public AnswerDependencyDerivation(KnowledgeWorkbench workbench) {
        if (workbench == null) {
            throw new IllegalArgumentException("workbench must not be null");
        }
        this.workbench = workbench;
        this.checker = new EntailmentChecker();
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
        List<Derivation> valid = validRules(view, rules);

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

        if (derived.isEmpty()) {
            return none(taskKey, "the workspace holds no recorded inference "
                    + "that reaches a claim this answer carries, so the answer's dependency is "
                    + "not recorded and cannot be derived");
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
        if (necessary.isEmpty()) {
            return none(taskKey, "the answer's recorded dependency names no "
                    + "claim the workspace can carry, so the task's evidence cannot be derived");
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
        return new TaskPrerequisites(taskKey, necessary, alternatives,
                propositions(claimsById, cited), TaskPrerequisites.ANSWER_DEPENDENCY, reason);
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
