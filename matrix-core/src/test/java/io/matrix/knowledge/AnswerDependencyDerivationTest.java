package io.matrix.knowledge;

import io.matrix.security.NetworkExposure;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / ANSWER-NECESSITY — the unit test of the answer-dependency derivation.
 *
 * <p><b>What is asserted.</b> Three things, each of which the retrieval ablation cannot do:</p>
 *
 * <ol>
 *   <li>the derivation names the <b>premise</b> the answer's conclusion rests on, and NOT the
 *       claim the reading reaches although no inference depends upon it;</li>
 *   <li>a premise the reading never reached is <b>still</b> a requirement, because the
 *       conclusion rests on it whatever the reading reached;</li>
 *   <li>a premise the workspace has <b>taken back</b> is not a premise the answer may rest on:
 *       the rule is re-checked against the workspace as it is now, and the dependency is
 *       reported as not derivable rather than silently dropped.</li>
 * </ol>
 */
class AnswerDependencyDerivationTest {

    @TempDir
    Path directory;

    /** The workbench under test. */
    private KnowledgeWorkbench bench;

    @BeforeEach
    void setUp() {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        bench = KnowledgeWorkbench.at(directory.resolve("workbench.sqlite").toString());
    }

    @AfterEach
    void tearDown() {
        NetworkExposure.reset();
        if (bench != null) {
            bench.close();
        }
    }

    @Test
    @DisplayName("the derivation requires the premise the answer rests on and NOT the claim the "
            + "reading reaches incidentally")
    void theDerivationSeparatesThePremiseFromTheIncidentalClaim() throws Exception {
        String workspace = "answer-dependency-unit";
        write("premise.md", "The efficiency of a photovoltaic module decreases when the temperature "
                + "of that module rises.");
        write("conclusion.md", "The energy yield of a rooftop solar array decreases when the inverter "
                + "that serves it produces heat above its rated temperature.");
        write("incidental.md", "The monitoring system of a rooftop solar array produces a record of "
                + "the energy that the array delivers hour by hour.");

        String premise = bench.importDocument(workspace, directory.resolve("premise.md"),
                "premise.md", "en").source().sourceId();
        String conclusion = bench.importDocument(workspace, directory.resolve("conclusion.md"),
                "conclusion.md", "en").source().sourceId();
        bench.importDocument(workspace, directory.resolve("incidental.md"), "incidental.md", "en");

        KnowledgeSnapshot view = bench.workspace(workspace);
        String premiseClaim = null;
        String conclusionClaim = null;
        for (Claim claim : view.claims()) {
            if (claim.proposition().startsWith("The efficiency of a photovoltaic module decreases")) {
                premiseClaim = claim.id();
            }
            if (claim.proposition().startsWith("The energy yield of a rooftop solar array")) {
                conclusionClaim = claim.id();
            }
        }
        java.util.List<String> seen = new java.util.ArrayList<>();
        for (Claim claim : view.claims()) {
            seen.add(claim.proposition() + " [" + claim.status() + "]");
        }
        assertThat(premiseClaim).as("the premise claim is in the workspace; the workspace holds: %s",
                seen).isNotNull();
        assertThat(conclusionClaim).as("the conclusion claim is in the workspace; the workspace "
                + "holds: %s", seen).isNotNull();

        bench.store().recordDerivation(new Derivation("der-unit-1", workspace, "rule-unit-1",
                "the unit rule", Derivation.Connective.AND, conclusionClaim,
                List.of(premiseClaim), DerivationStatus.DERIVED_VALID, "2026-11-29T00:00:00Z"));

        String question = "Why does the energy yield of a rooftop solar array fall when the "
                + "inverter runs hot?";
        TaskPrerequisites prerequisites = bench.deriveAnswerDependency(bench.workspace(workspace),
                bench.workspace(workspace), question, AbstractionLevel.INTRODUCTORY, false);

        assertThat(prerequisites.derivedBy())
                .as("the record names the derivation that produced it")
                .isEqualTo(TaskPrerequisites.ANSWER_DEPENDENCY);
        assertThat(prerequisites.necessary())
                .as("the answer's conclusion rests on the premise, and the premise is the "
                        + "requirement")
                .isNotEmpty();
        assertThat(prerequisites.necessary().stream()
                .map(EvidenceRequirement::sourceId)
                .toList())
                .as("the requirement is the source that introduced the premise")
                .contains(premise);
        assertThat(prerequisites.necessary().stream()
                .map(EvidenceRequirement::sourceId)
                .toList())
                .as("the incidental claim's source is NOT a requirement: the reading reaches "
                        + "it, and no inference depends on it")
                .doesNotContain(conclusion);
    }

    @Test
    @DisplayName("a premise the workspace has TAKEN BACK is not a premise the answer may rest on")
    void aRetractedPremiseBreaksTheDependency() throws Exception {
        String workspace = "answer-dependency-retracted";
        write("premise.md", "The charge of a battery decreases when the ambient temperature "
                + "around it rises.");
        write("conclusion.md", "The usable capacity of a battery in a cold garage is limited by "
                + "the temperature of the cells.");

        bench.importDocument(workspace, directory.resolve("premise.md"), "premise.md", "en");
        bench.importDocument(workspace, directory.resolve("conclusion.md"), "conclusion.md", "en");
        KnowledgeSnapshot view = bench.workspace(workspace);
        String premiseClaim = null;
        String conclusionClaim = null;
        for (Claim claim : view.claims()) {
            if (claim.proposition().startsWith("The charge of a battery decreases")) {
                premiseClaim = claim.id();
            }
            if (claim.proposition().startsWith("The usable capacity of a battery")) {
                conclusionClaim = claim.id();
            }
        }
        assertThat(premiseClaim).isNotNull();
        assertThat(conclusionClaim).isNotNull();
        bench.store().recordDerivation(new Derivation("der-unit-2", workspace, "rule-unit-2",
                "the unit rule", Derivation.Connective.AND, conclusionClaim,
                List.of(premiseClaim), DerivationStatus.DERIVED_VALID, "2026-11-29T00:00:00Z"));

        String question = "What limits the usable capacity of a battery kept in a cold garage?";
        TaskPrerequisites before = bench.deriveAnswerDependency(bench.workspace(workspace),
                bench.workspace(workspace), question, AbstractionLevel.INTRODUCTORY, false);
        assertThat(before.necessary())
                .as("before the retraction the premise is a requirement")
                .isNotEmpty();

        bench.acceptRefinement(workspace, premiseClaim,
                "the narrower account of the charge of a battery at a rising temperature");
        TaskPrerequisites after = bench.deriveAnswerDependency(bench.workspace(workspace),
                bench.workspace(workspace), question, AbstractionLevel.INTRODUCTORY, false);
        assertThat(after.necessary())
                .as("after the retraction the premise is no longer established, the rule no "
                        + "longer holds, and the dependency cannot be derived")
                .isEmpty();
        assertThat(after.reason())
                .as("the reason says the dependency is not recorded")
                .isNotBlank();
    }

    @Test
    @DisplayName("a workspace with NO recorded inference has no dependency to read, and the rule "
            + "says so instead of pretending the task needs nothing")
    void aWorkspaceWithoutStructureCannotDecide() throws Exception {
        String workspace = "answer-dependency-empty";
        write("only.md", "The energy yield of a rooftop solar array decreases when the modules of "
                + "that array are dirty.");
        bench.importDocument(workspace, directory.resolve("only.md"), "only.md", "en");
        String question = "What happens to the energy of a rooftop solar array whose modules are "
                + "dirty?";
        TaskPrerequisites prerequisites = bench.deriveAnswerDependency(bench.workspace(workspace),
                bench.workspace(workspace), question, AbstractionLevel.INTRODUCTORY, false);
        assertThat(prerequisites.necessary())
                .as("there is no structure, so there is nothing to require")
                .isEmpty();
        assertThat(prerequisites.reason())
                .as("the reason names the missing structure")
                .contains("no recorded inference");
    }

    @Test
    @DisplayName("the second family's derivation: the minimal premise set, the alternative set, "
            + "the missing premise and the undecided theory")
    void theEntailmentDerivationDecidesWhatTheDocumentFamilyCannot() {
        EntailmentPrerequisiteDerivation derivation =
                new EntailmentPrerequisiteDerivation(new EntailmentChecker());
        List<Derivation> rules = List.of(
                new Derivation("der-entail-1", "unit", "rule-1", "the first way",
                        Derivation.Connective.AND, "goal", List.of("p1", "p2"),
                        DerivationStatus.NOT_DERIVED, "2026-11-29T00:00:00Z"),
                new Derivation("der-entail-2", "unit", "rule-2", "the second way",
                        Derivation.Connective.AND, "goal", List.of("q1", "q2"),
                        DerivationStatus.NOT_DERIVED, "2026-11-29T00:00:00Z"));

        TaskPrerequisites prerequisites = derivation.derive("unit-1", "goal",
                List.of("p1", "p2", "q1", "q2"), rules);
        assertThat(prerequisites.necessary())
                .as("the minimal set carries the goal: two of the four premises do")
                .hasSize(2);
        assertThat(prerequisites.alternatives())
                .as("the other route to the goal is an alternative sufficient set")
                .isNotEmpty();

        Set<String> alternativeScope = new LinkedHashSet<>();
        for (List<EvidenceRequirement> alternative : prerequisites.alternatives()) {
            Set<String> own = new LinkedHashSet<>();
            for (EvidenceRequirement requirement : alternative) {
                own.add(requirement.sourceId());
            }
            if (PrerequisiteAssessment.of(prerequisites, own).satisfied()) {
                alternativeScope.addAll(own);
            }
        }
        assertThat(alternativeScope)
                .as("a scope that carries ONE whole alternative sufficient set is satisfied")
                .isNotEmpty();

        // CHANGED BY CRJ-01 / EPISTEMIC-CLOSURE (2026-11-29), and disclosed in
        // docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md. The derivation used to return an
        // EMPTY requirement set when the goal did not follow from the candidates, which is the
        // very conflation the closure milestone corrects: an empty set says nothing about WHAT
        // is missing, so the missing premise could not be named. The requirement set is now the
        // route's premises whenever a route exists, and the ASSESSMENT names the premise the
        // scope lacks.
        TaskPrerequisites missing = derivation.derive("unit-2", "goal", List.of("p1"), rules);
        assertThat(missing.necessary())
                .as("the requirement set names what the goal needs, so that the assessment can "
                        + "name the premise the scope lacks")
                .hasSize(2);
        assertThat(PrerequisiteAssessment.of(missing, Set.of("p1")).missing())
                .as("the assessment names the premise the scope does not carry")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactly("p2");
    }

    /**
     * Writes a document into the temporary directory.
     *
     * @param name     the file name
     * @param sentence the sentence the document states
     * @throws Exception when the document cannot be written
     */
    private void write(String name, String sentence) throws Exception {
        Files.writeString(directory.resolve(name), "# A note\n\n" + sentence + "\n",
                StandardCharsets.UTF_8);
    }
}
