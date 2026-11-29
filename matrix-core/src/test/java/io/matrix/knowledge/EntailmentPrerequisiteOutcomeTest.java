package io.matrix.knowledge;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the same six semantics on the <b>non-document</b> family.
 *
 * <p><b>What this test is.</b> The document family reaches its answer's evidence through
 * <b>claims in a corpus</b>; the non-document family reaches it through <b>atoms and rules</b>
 * in an exact theory. The milestone claims that the six states — an unavailable derivation, a
 * valid sufficient set, a known missing prerequisite, a retracted or invalidated prerequisite, a
 * conflict, and an alternative valid derivation — are expressed on <b>both</b> families with the
 * <b>same records</b> and the <b>same rule</b>, and with <b>no second kernel</b>. This test is
 * that claim, executed.</p>
 *
 * <p><b>Why the entailment family.</b> Its outcomes are <b>independently checkable</b>: the
 * checker enumerates every valuation of the atoms it is given and answers
 * {@link DerivationStatus#DERIVED_VALID}, {@link DerivationStatus#DERIVED_INVALID} or
 * {@link DerivationStatus#UNDECIDED} and nothing else. There is no score, no threshold and no
 * judgement in it, so a disagreement about what a task needs is a disagreement about the
 * semantics and not about a number.</p>
 *
 * <p><b>What is asserted.</b> That the <b>same</b> {@link TaskPrerequisites} record carries the
 * <b>same</b> {@link PrerequisiteOutcome} values, that the <b>same</b>
 * {@link PrerequisiteAssessment} names what is missing, and that the <b>same</b>
 * {@link ScopeCriterion#ANSWER_DEPENDENCY} rule refuses the forbidden states and stands the
 * incumbent's verdict on the absent one.</p>
 */
class EntailmentPrerequisiteOutcomeTest {

    /** The atoms of the theory. */
    private static final List<String> ATOMS = List.of("a", "b", "c", "d", "e", "f", "g", "h", "z");

    /** The theory: five rules over the atoms, with two routes to the conclusion {@code c}. */
    private static final List<Derivation> THEORY = List.of(
            rule("r1", List.of("a", "b"), "c"),
            rule("r2", List.of("c", "d"), "e"),
            rule("r3", List.of("f"), "g"),
            rule("r4", List.of("a", "b", "d"), "h"),
            rule("r5", List.of("f", "g"), "c"));

    /** The derivation over the family. */
    private final EntailmentPrerequisiteDerivation derivation =
            new EntailmentPrerequisiteDerivation(new EntailmentChecker());

    @Test
    @DisplayName("the UNAVAILABLE state is not invalidity: no rule reaches the goal, the rule "
            + "cannot decide, and it does not refuse")
    void theUnavailableStateIsNotInvalidity() {
        TaskPrerequisites unavailable = derivation.derive("task-unavailable", "z", List.of("a", "b"),
                THEORY);
        assertThat(unavailable.outcome())
                .as("the theory holds no rule that reaches the goal, so the dependency is not "
                        + "recorded")
                .isEqualTo(PrerequisiteOutcome.UNAVAILABLE);

        ScopeCriterion.Decision decision = judge(unavailable, Set.of("a", "b"));
        assertThat(decision.applicable())
                .as("the rule could not decide, and the absence of the metadata is not a "
                        + "finding of invalidity, so it does not refuse")
                .isTrue();
        assertThat(decision.reason())
                .as("the reason says whose verdict it is")
                .contains("was NOT derived")
                .contains("the incumbent's verdict stands");
    }

    @Test
    @DisplayName("the SUFFICIENT state names the requirements, and the KNOWN MISSING state names "
            + "what the scope does not carry")
    void theSufficientAndKnownMissingStates() {
        TaskPrerequisites sufficient = derivation.derive("task-sufficient", "e", List.of("c", "d"),
                THEORY);
        assertThat(sufficient.outcome())
                .as("the goal follows from the candidates, so a sufficient set was derived")
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(sufficient.necessary())
                .as("the requirement names the atom it needs")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactlyInAnyOrder("c", "d");

        PrerequisiteAssessment carried = PrerequisiteAssessment.of(sufficient, Set.of("c", "d"));
        assertThat(carried.satisfied())
                .as("a scope that carries the requirement is satisfied")
                .isTrue();

        PrerequisiteAssessment missing = PrerequisiteAssessment.of(sufficient, Set.of("c"));
        assertThat(missing.satisfied())
                .as("a scope that does not carry a requirement is not satisfied")
                .isFalse();
        assertThat(missing.missing())
                .as("the assessment names what is missing")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactly("d");

        ScopeCriterion.Decision decision = judge(sufficient, Set.of("c"));
        assertThat(decision.applicable())
                .as("the rule refuses a scope that does not carry the evidence")
                .isFalse();
        assertThat(decision.missingClaimIds())
                .as("and it names what is missing")
                .isNotEmpty();
    }

    @Test
    @DisplayName("the INVALIDATED state refuses: the workspace's own record says the inference "
            + "did not hold, and the incumbent's verdict does NOT stand")
    void theInvalidatedStateRefuses() {
        List<Derivation> invalidatedTheory = List.of(
                new Derivation("der-bad", "theory-workspace", "rule-bad", "the rule that did not "
                        + "hold", Derivation.Connective.AND, "e", List.of("c", "d"),
                        DerivationStatus.DERIVED_INVALID, "2026-11-29T00:00:00Z"));
        TaskPrerequisites invalidated = derivation.derive("task-invalidated", "e",
                List.of("c", "d"), invalidatedTheory);
        assertThat(invalidated.outcome())
                .as("the only rule that reaches the goal is recorded as an inference that did "
                        + "not hold, so the evidence the task needs is known not to be "
                        + "established")
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);

        ScopeCriterion.Decision decision = judge(invalidated, Set.of("c", "d"));
        assertThat(decision.applicable())
                .as("a known invalid prerequisite must not pass by the anchor fallback")
                .isFalse();
        assertThat(decision.reason())
                .as("the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands")
                .contains("INVALID");
    }

    @Test
    @DisplayName("the CONFLICTING state reports the dispute and never falls back to the incumbent: "
            + "a scope that carries the account which holds is served, and one that does not is "
            + "refused")
    void theConflictingStateIsReportedAndNeverFallsBack() {
        List<Derivation> conflictingTheory = List.of(
                rule("r-good", List.of("a", "b"), "c"),
                new Derivation("der-bad", "theory-workspace", "rule-bad", "the rule that did not "
                        + "hold", Derivation.Connective.AND, "c", List.of("x", "y"),
                        DerivationStatus.DERIVED_INVALID, "2026-11-29T00:00:00Z"));
        TaskPrerequisites conflicting = derivation.derive("task-conflicting", "c",
                List.of("a", "b"), conflictingTheory);
        assertThat(conflicting.outcome())
                .as("one rule reaches the goal and holds and another reaches it and is recorded "
                        + "as invalid")
                .isEqualTo(PrerequisiteOutcome.CONFLICTING);
        assertThat(conflicting.necessary())
                .as("the account that holds carries the requirement set: an empty set would have "
                        + "handed the scope straight back to the incumbent's fallback")
                .isNotEmpty();

        // A scope that carries the account which holds may do the task on it.
        ScopeCriterion.Decision served = judge(conflicting, Set.of("a", "b"));
        assertThat(served.applicable())
                .as("a scope that carries one whole intact account is served")
                .isTrue();

        // A scope that carries neither account is refused, and it is not the incumbent's verdict.
        ScopeCriterion.Decision refused = judge(conflicting, Set.of("x"));
        assertThat(refused.applicable())
                .as("a scope that carries no intact account is refused")
                .isFalse();
        assertThat(refused.reason())
                .as("and the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands");
    }

    @Test
    @DisplayName("the ALTERNATIVE state admits a scope that carries one whole alternative "
            + "sufficient set")
    void theAlternativeStateAdmits() {
        TaskPrerequisites alternatives = derivation.derive("task-alternative", "c",
                List.of("a", "b", "f", "g"), THEORY);
        assertThat(alternatives.outcome())
                .as("both routes to the goal hold, so a sufficient set was derived")
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(alternatives.alternatives())
                .as("the second route is an alternative sufficient set")
                .isNotEmpty();

        ScopeCriterion.Decision decision = judge(alternatives, Set.of("f", "g"));
        assertThat(decision.applicable())
                .as("a scope that carries one whole alternative is served")
                .isTrue();
    }

    @Test
    @DisplayName("the KNOWN MISSING state names the premise the scope lacks, and it is not "
            + "silent about it")
    void theKnownMissingStateNamesTheMissingPremise() {
        TaskPrerequisites derived = derivation.derive("task-missing", "e", List.of("d"), THEORY);
        assertThat(derived.outcome())
                .as("the route to the goal is recorded, so the dependency is derived")
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(derived.reason())
                .as("the reason says the goal does not follow from the candidates alone")
                .contains("does not follow");

        PrerequisiteAssessment assessment = PrerequisiteAssessment.of(derived, Set.of("d"));
        assertThat(assessment.satisfied())
                .as("the scope lacks a premise of the route")
                .isFalse();
        assertThat(assessment.missing())
                .as("and the assessment NAMES the premise it lacks")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactly("c");
    }

    // ── the helpers ───────────────────────────────────────────────────────────────────────────

    /**
     * A recorded inference over the atoms.
     *
     * @param id         the rule's identifier
     * @param premises   the premise atoms
     * @param conclusion the conclusion atom
     * @return the rule
     */
    private static Derivation rule(String id, List<String> premises, String conclusion) {
        return new Derivation("der-" + id, "theory-workspace", id, "the rule " + id,
                Derivation.Connective.AND, conclusion, premises, DerivationStatus.NOT_DERIVED,
                "2026-11-29T00:00:00Z");
    }

    /**
     * The decision of the answer-dependency rule over a set of carried atoms.
     *
     * <p><b>Why the relevance is built by hand.</b> The rule's answer does not depend on it: the
     * answer-dependency rule reads the prerequisites and the scope, and the relevance is read
     * only by the <b>incumbent</b>, whose verdict is what the fallback carries. It is therefore
     * set to a reading that <b>admits</b>, so that a refusal can only have come from the rule
     * under test and never from the fallback's own verdict.</p>
     *
     * @param prerequisites the derived prerequisites
     * @param scope        the atoms the scope carries
     * @return the decision
     */
    private static ScopeCriterion.Decision judge(TaskPrerequisites prerequisites, Set<String> scope) {
        KnowledgeRetriever.Relevance reading = new KnowledgeRetriever.Relevance(
                Map.of("claim-1", 0.9), List.of("claim-1"), "claim-1", 0.9);
        return ScopeCriterion.ANSWER_DEPENDENCY.judge(reading, reading, 0.9, 0.25,
                prerequisites, new LinkedHashSet<>(scope));
    }
}
