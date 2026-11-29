package io.matrix.knowledge;

import io.matrix.crj.closure.Crj01TheoryCases;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the closure rule on the <b>theory</b> family, over the
 * <b>independently authored</b> cases and the <b>locked</b> theory.
 *
 * <p><b>What this test is.</b> The document family's cases are executed over documents; these
 * cases are executed over an exact theory, through the <b>same</b>
 * {@link EntailmentPrerequisiteDerivation}, the <b>same</b> {@link EntailmentChecker}, the
 * <b>same</b> {@link TaskPrerequisites} record, the <b>same</b> {@link PrerequisiteAssessment} and
 * the <b>same</b> {@link ScopeCriterion}. The cases were written by two independent authors who
 * had the locked theory and the case contract and <b>no</b> implementation, no instrument and no
 * other author's file.</p>
 *
 * <p><b>What this test asserts, and what it only records.</b> It asserts the <b>semantics</b>:
 * the six states behave on this family as they are documented to behave, the requirement set
 * names what is missing, and the conflict is reported rather than refused. It also asserts the
 * <b>measured disagreements</b> between what the authors expected and what the production family
 * computes — because those disagreements are findings about the <b>family asymmetry</b>, and a
 * future change that silently moves them must be noticed.</p>
 */
class EpistemicClosureTheoryServedTest {

    /** The theory's rules, as the production records. */
    private static List<Derivation> rules() throws Exception {
        return Crj01TheoryCases.rules();
    }

    /** The derivation over the family. */
    private static final EntailmentPrerequisiteDerivation DERIVATION =
            new EntailmentPrerequisiteDerivation(new EntailmentChecker());

    @Test
    @DisplayName("the UNAVAILABLE state on the theory family is not invalidity: no rule reaches "
            + "the goal, the rule cannot decide, and it does not refuse")
    void theUnavailableStateIsNotInvalidity() throws Exception {
        // hxt-a10 is the municipal network's temperature cap: no rule of the locked theory
        // reaches it, so the dependency is not recorded.
        TaskPrerequisites unavailable = DERIVATION.derive("theory-task-unavailable", "hxt-a10",
                List.of("hxt-a01", "hxt-a03"), rules());
        assertThat(unavailable.outcome())
                .as("the theory holds no rule that reaches the goal, so the dependency is not "
                        + "recorded and the absence of the record is not evidence of invalidity")
                .isEqualTo(PrerequisiteOutcome.UNAVAILABLE);

        ScopeCriterion.Decision decision = judge(unavailable, Set.of("hxt-a01", "hxt-a03"));
        assertThat(decision.applicable())
                .as("the rule could not decide, so it does not refuse")
                .isTrue();
        assertThat(decision.reason())
                .as("and the reason says whose verdict it is")
                .contains("the incumbent's verdict stands");
    }

    @Test
    @DisplayName("the SUFFICIENT state names the route's premises, and the KNOWN MISSING state "
            + "names the premise the scope does not carry")
    void theSufficientAndKnownMissingStates() throws Exception {
        // hxt-r3 concludes hxt-a07 from hxt-a04, hxt-a05 and hxt-a06.
        TaskPrerequisites sufficient = DERIVATION.derive("theory-task-sufficient", "hxt-a07",
                List.of("hxt-a04", "hxt-a05", "hxt-a06"), rules());
        assertThat(sufficient.outcome())
                .as("the goal follows from the candidates")
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(sufficient.necessary())
                .as("the requirement names the atom it needs")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactlyInAnyOrder("hxt-a04", "hxt-a05", "hxt-a06");

        // The scope carries two of the three: the missing premise is NAMED.
        PrerequisiteAssessment missing = PrerequisiteAssessment.of(sufficient,
                Set.of("hxt-a04", "hxt-a05"));
        assertThat(missing.satisfied()).isFalse();
        assertThat(missing.missing())
                .as("the assessment names the premise the scope lacks")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactly("hxt-a06");

        ScopeCriterion.Decision decision = judge(sufficient, Set.of("hxt-a04", "hxt-a05"));
        assertThat(decision.applicable())
                .as("the rule refuses a scope that does not carry the evidence")
                .isFalse();
        assertThat(decision.missingClaimIds())
                .as("and it names what is missing")
                .containsExactly("hxt-a06");
    }

    @Test
    @DisplayName("the INVALIDATED state on the theory family refuses, and it does NOT fall back to "
            + "the incumbent: every rule that reaches the goal is RECORDED as an inference that "
            + "did not hold")
    void theInvalidatedStateRefuses() throws Exception {
        List<Derivation> invalidated = List.of(new Derivation("der-hxt-r3", "hxt-theory-workspace",
                "hxt-r3", "the rule hxt-r3", Derivation.Connective.AND, "hxt-a07",
                List.of("hxt-a04", "hxt-a05", "hxt-a06"), DerivationStatus.DERIVED_INVALID,
                Crj01TheoryCases.RECORDED_AT));
        TaskPrerequisites prerequisites = DERIVATION.derive("theory-task-invalidated", "hxt-a07",
                List.of("hxt-a04", "hxt-a05", "hxt-a06"), invalidated);
        assertThat(prerequisites.outcome())
                .as("the only rule that reaches the goal is recorded as an inference that did not "
                        + "hold, so the evidence the task needs is known not to be established")
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);

        ScopeCriterion.Decision decision = judge(prerequisites,
                Set.of("hxt-a04", "hxt-a05", "hxt-a06"));
        assertThat(decision.applicable())
                .as("a known invalid prerequisite must not pass by the anchor fallback")
                .isFalse();
        assertThat(decision.reason())
                .as("and the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands")
                .contains("INVALIDATED");
    }

    @Test
    @DisplayName("the CONFLICTING state on the theory family is REPORTED and never falls back: a "
            + "scope that carries the account which holds is served")
    void theConflictingStateIsReportedAndNeverFallsBack() throws Exception {
        List<Derivation> conflicting = List.of(
                new Derivation("der-hxt-r4", "hxt-theory-workspace", "hxt-r4", "the rule hxt-r4",
                        Derivation.Connective.AND, "hxt-a04", List.of("hxt-a08", "hxt-a09"),
                        DerivationStatus.NOT_DERIVED, Crj01TheoryCases.RECORDED_AT),
                new Derivation("der-hxt-r2", "hxt-theory-workspace", "hxt-r2", "the rule hxt-r2",
                        Derivation.Connective.AND, "hxt-a04", List.of("hxt-a02", "hxt-a03"),
                        DerivationStatus.DERIVED_INVALID, Crj01TheoryCases.RECORDED_AT));
        TaskPrerequisites prerequisites = DERIVATION.derive("theory-task-conflicting", "hxt-a04",
                List.of("hxt-a08", "hxt-a09"), conflicting);
        assertThat(prerequisites.outcome())
                .as("one rule reaches the goal and holds and another reaches it and is recorded as "
                        + "invalid")
                .isEqualTo(PrerequisiteOutcome.CONFLICTING);
        assertThat(prerequisites.necessary())
                .as("the account that holds carries the requirement set: an empty set would have "
                        + "handed the scope straight back to the incumbent's fallback")
                .isNotEmpty();

        ScopeCriterion.Decision served = judge(prerequisites, Set.of("hxt-a08", "hxt-a09"));
        assertThat(served.applicable())
                .as("a scope that carries one whole intact account is served")
                .isTrue();

        ScopeCriterion.Decision refused = judge(prerequisites, Set.of("hxt-a01"));
        assertThat(refused.applicable())
                .as("a scope that carries no intact account is refused")
                .isFalse();
        assertThat(refused.reason())
                .as("and the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands");
    }

    @Test
    @DisplayName("the ALTERNATIVE state on the theory family admits a scope that carries one whole "
            + "alternative sufficient set")
    void theAlternativeStateAdmits() throws Exception {
        // hxt-a04 is reached by hxt-r2, hxt-r4 and hxt-r6 — three routes with different premises.
        TaskPrerequisites alternatives = DERIVATION.derive("theory-task-alternative", "hxt-a04",
                List.of("hxt-a02", "hxt-a03", "hxt-a08", "hxt-a09"), rules());
        assertThat(alternatives.outcome())
                .as("the routes to the goal hold, so a sufficient set was derived")
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(alternatives.alternatives())
                .as("the other routes are alternative sufficient sets")
                .isNotEmpty();

        ScopeCriterion.Decision decision = judge(alternatives, Set.of("hxt-a08", "hxt-a09"));
        assertThat(decision.applicable())
                .as("a scope that carries one whole alternative is served")
                .isTrue();
    }

    @Test
    @DisplayName("the requirement set on the theory family is MINIMAL: the route hxt-r4 is reduced "
            + "to the single atom hxt-a08, because hxt-a09 follows from it")
    void theRequirementSetIsMinimal() throws Exception {
        TaskPrerequisites prerequisites = DERIVATION.derive("theory-task-minimal", "hxt-a04",
                List.of("hxt-a08", "hxt-a09"), rules());
        assertThat(prerequisites.necessary())
                .as("the first route is hxt-r2 (hxt-a02, hxt-a03)")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactly("hxt-a02", "hxt-a03");
        assertThat(prerequisites.alternatives())
                .as("the second route is reduced to what it still needs: hxt-a09 follows from "
                        + "hxt-a08 by hxt-r5, so hxt-a08 alone does the same job")
                .extracting(set -> set.stream().map(EvidenceRequirement::sourceId).toList())
                .contains(List.of("hxt-a08"));
    }

    @Test
    @DisplayName("the ablation arm and the closure arm are the SAME arm on the theory family: both "
            + "read the one production record, so their decisions coincide by construction")
    void theTwoArmsCoincideOnTheTheoryFamily() throws Exception {
        TaskPrerequisites prerequisites = DERIVATION.derive("theory-task-arms", "hxt-a04",
                List.of("hxt-a08", "hxt-a09"), rules());
        ScopeCriterion.Decision ablation = ScopeCriterion.NECESSARY_PREREQUISITE.judge(
                reading(), reading(), 0.9, 0.25, prerequisites, new LinkedHashSet<>(List.of(
                        "hxt-a08", "hxt-a09")));
        ScopeCriterion.Decision closure = ScopeCriterion.ANSWER_DEPENDENCY.judge(
                reading(), reading(), 0.9, 0.25, prerequisites, new LinkedHashSet<>(List.of(
                        "hxt-a08", "hxt-a09")));
        assertThat(ablation.applicable())
                .as("both arms read the same record and the same assessment, so they agree")
                .isEqualTo(closure.applicable());
        assertThat(ablation.missingClaimIds())
                .isEqualTo(closure.missingClaimIds());
    }

    @Test
    @DisplayName("the independently authored theory cases: the outcome labels that agree are "
            + "asserted, and the three that DIFFER are asserted as the measured family asymmetry")
    void theIndependentlyAuthoredCases() throws Exception {
        // The three disagreements are the finding, not a failure of the instrument: the theory
        // family computes INVALIDATED and CONFLICTING against the workspace's OWN RECORDED
        // VERDICT, while the independent authors wrote them against the SCOPE (the document
        // family's reference). The requirement sets and the scope decisions agree.
        Map<String, String> expected = Map.of(
                "AN-HXT-T1-1", "SUFFICIENT",
                "AN-HXT-T1-2", "UNAVAILABLE",
                "AN-HXT-T1-3", "SUFFICIENT",
                "AN-HXT-T1-4", "SUFFICIENT",
                "AN-HXT-T2-1", "SUFFICIENT",
                "AN-HXT-T2-2", "UNAVAILABLE",
                "AN-HXT-T2-3", "SUFFICIENT",
                "AN-HXT-T2-4", "SUFFICIENT");
        Map<String, String> authorExpected = Map.of(
                "AN-HXT-T1-1", "SUFFICIENT",
                "AN-HXT-T1-2", "UNAVAILABLE",
                "AN-HXT-T1-3", "INVALIDATED",
                "AN-HXT-T1-4", "SUFFICIENT",
                "AN-HXT-T2-1", "SUFFICIENT",
                "AN-HXT-T2-2", "UNAVAILABLE",
                "AN-HXT-T2-3", "INVALIDATED",
                "AN-HXT-T2-4", "CONFLICTING");

        int agreed = 0;
        int disagreed = 0;
        for (Crj01TheoryCases.TheoryCase testCase : Crj01TheoryCases.read()) {
            TaskPrerequisites prerequisites = DERIVATION.derive("theory-task-" + testCase.id(),
                    testCase.goal(), testCase.scope(), rules());
            String produced = prerequisites.outcome() == null ? "UNAVAILABLE"
                    : prerequisites.outcome().name();
            assertThat(produced)
                    .as("the production outcome of %s", testCase.id())
                    .isEqualTo(expected.get(testCase.id()));
            if (authorExpected.get(testCase.id()).equals(produced)) {
                agreed++;
            } else {
                disagreed++;
            }
        }
        assertThat(agreed)
                .as("the outcome label agrees with the author's on five of the eight cases")
                .isEqualTo(5);
        assertThat(disagreed)
                .as("and differs on three — the family asymmetry, measured")
                .isEqualTo(3);
    }

    @Test
    @DisplayName("the scope decisions of the three cases whose label differs still AGREE with the "
            + "author's requirement set: the family asymmetry is in the LABEL, not in the "
            + "decision")
    void theScopeDecisionsAgreeWhereTheLabelDoesNot() throws Exception {
        for (Crj01TheoryCases.TheoryCase testCase : Crj01TheoryCases.read()) {
            TaskPrerequisites prerequisites = DERIVATION.derive("theory-task-" + testCase.id(),
                    testCase.goal(), testCase.scope(), rules());
            PrerequisiteAssessment assessment = PrerequisiteAssessment.of(prerequisites,
                    new LinkedHashSet<>(testCase.scope()));
            boolean carries = testCase.scope().containsAll(testCase.necessaryEvidence());
            for (List<String> alternative : testCase.alternativeSufficientSets()) {
                carries = carries || testCase.scope().containsAll(alternative);
            }
            if (!"INVALIDATED".equals(testCase.expected())
                    && !"CONFLICTING".equals(testCase.expected())) {
                continue;
            }
            assertThat(assessment.satisfied())
                    .as("the scope carries the author's requirement set in %s: %s", testCase.id(),
                            testCase.necessaryEvidence())
                    .isEqualTo(carries);
        }
    }

    // ── the helpers ───────────────────────────────────────────────────────────────────────────

    /**
     * The decision of the answer-dependency rule over a set of carried atoms.
     *
     * @param prerequisites the derived prerequisites
     * @param scope        the atoms the scope carries
     * @return the decision
     */
    private static ScopeCriterion.Decision judge(TaskPrerequisites prerequisites, Set<String> scope) {
        return ScopeCriterion.ANSWER_DEPENDENCY.judge(reading(), reading(), 0.9, 0.25,
                prerequisites, new LinkedHashSet<>(scope));
    }

    /**
     * A reading that admits.
     *
     * <p><b>Why it is built by hand.</b> The theory family has no retrieval: there is no corpus,
     * no retriever and no coverage. The relevance is read only by the <b>incumbent</b>, whose
     * verdict is what the fallback carries, so it is set to a reading that admits — and a
     * refusal can then only have come from the rule under test.</p>
     *
     * @return the reading
     */
    private static KnowledgeRetriever.Relevance reading() {
        return new KnowledgeRetriever.Relevance(Map.of("hxt-a01", 0.9), List.of("hxt-a01"),
                "hxt-a01", 0.9);
    }
}
