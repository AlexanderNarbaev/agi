package io.matrix.cognitive.hypothesis;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the bounded construction, measured on its own terms.
 *
 * <p>These tests hold the four properties the milestone rests on: the construction is TRIGGERED and
 * not callable at will; it uses only ADMISSIBLE evidence; it records everything it refused and
 * deduplicates by meaning rather than by spelling; and it RETAINS competing explanations instead of
 * picking a winner the evidence does not support.</p>
 */
class BoundedHypothesisConstructorTest {

    private static final String INSTANT = "2026-12-05T00:00:00Z";

    private static final DeclaredGrammar GRAMMAR =
            new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");

    private static final InsufficiencyVerdict VERDICT = new InsufficiencyVerdict(
            InsufficiencyVerdict.KIND_FAMILY_MISSPECIFICATION, "alpha=1,beta=0,gamma=0",
            "every candidate of the family is contradicted by an occurrence that an independent "
                    + "channel confirmed", "hf-fam-exc-v1", "v4");

    private final BoundedHypothesisConstructor constructor =
            BoundedHypothesisConstructor.create();

    @Test
    @DisplayName("without an established, reasoned insufficiency the construction refuses and "
            + "examines nothing")
    void withoutAnEstablishedInsufficiencyItRefuses() {
        Construction none = constructor.construct(GRAMMAR, learningEvidence(), List.of(), null);
        assertThat(none.triggered()).isFalse();
        assertThat(none.code()).isEqualTo(Construction.CODE_NOT_TRIGGERED);
        assertThat(none.candidates()).isEmpty();
        assertThat(none.derivations()).isEmpty();
        assertThat(none.termsConsidered()).isZero();

        Construction wrongKind = constructor.construct(GRAMMAR, learningEvidence(), List.of(),
                new InsufficiencyVerdict("PREDICTION_DISCREPANCY", "alpha=1,beta=0,gamma=0",
                        "a reason", "hf-fam-exc-v1", "v4"));
        assertThat(wrongKind.code()).isEqualTo(Construction.CODE_NOT_TRIGGERED);

        Construction noReason = constructor.construct(GRAMMAR, learningEvidence(), List.of(),
                new InsufficiencyVerdict(InsufficiencyVerdict.KIND_FAMILY_MISSPECIFICATION,
                        "alpha=1,beta=0,gamma=0", "   ", "hf-fam-exc-v1", "v4"));
        assertThat(noReason.code()).isEqualTo(Construction.CODE_NOT_TRIGGERED);
    }

    @Test
    @DisplayName("evidence that does not stand is refused and counted, never used")
    void evidenceThatDoesNotStandIsRefused() {
        List<Observation> evidence = new ArrayList<>(learningEvidence());
        evidence.add(observation("alpha=1,beta=1,gamma=1", true,
                ObservationDisposition.UNRESOLVED));
        evidence.add(observation("alpha=1,beta=1,gamma=0", true, ObservationDisposition.REJECTED));

        Construction construction = constructor.construct(GRAMMAR, evidence, List.of(), VERDICT);

        assertThat(construction.evidenceUsed()).isEqualTo(4);
        assertThat(construction.evidenceRefused()).isEqualTo(2);
        // The refused observations assert TRUE at corners the admissible evidence leaves open; if
        // they had been used, the candidate set would be smaller.
        assertThat(construction.candidateIds()).hasSize(11);
    }

    @Test
    @DisplayName("with no admissible evidence at all the construction is triggered and refuses")
    void withNoAdmissibleEvidenceItRefuses() {
        Construction construction = constructor.construct(GRAMMAR,
                List.of(observation("alpha=0,beta=0,gamma=1", false,
                        ObservationDisposition.UNRESOLVED)), List.of(), VERDICT);

        // The verdict WAS established, so the construction was triggered; what it lacks is
        // evidence, and a triggered construction that refuses is not an untriggered one.
        assertThat(construction.triggered()).isTrue();
        assertThat(construction.code()).isEqualTo(Construction.CODE_NO_ADMISSIBLE_EVIDENCE);
        assertThat(construction.evidenceRefused()).isEqualTo(1);
    }

    @Test
    @DisplayName("the construction over the four-corner evidence retains 11 competing candidates "
            + "and records the work it did")
    void theFourCornerEvidenceRetainsElevenCandidates() {
        Construction construction = constructor.construct(GRAMMAR, learningEvidence(), List.of(),
                VERDICT);

        assertThat(construction.code()).isEqualTo(Construction.CODE_CONSTRUCTED);
        assertThat(construction.candidates()).hasSize(11);
        assertThat(construction.literalsConsidered()).isEqualTo(6);
        assertThat(construction.termsConsidered()).isEqualTo(41);
        assertThat(construction.termsAdmissible()).isEqualTo(15);
        assertThat(construction.formsComposed()).isEqualTo(120);
        assertThat(construction.formsRejected()).isPositive();
        assertThat(construction.formsDeduplicated()).isPositive();
        assertThat(construction.evidenceUsed()).isEqualTo(4);
        // Every term and every composed form is in the record, accepted or refused.
        assertThat(construction.derivationCount())
                .isEqualTo(construction.termsConsidered() + construction.formsComposed());
    }

    @Test
    @DisplayName("every retained candidate agrees with every admissible observation, and the "
            + "candidates are deduplicated by truth table")
    void everyCandidateFitsTheEvidenceAndIsUnique() {
        Construction construction = constructor.construct(GRAMMAR, learningEvidence(), List.of(),
                VERDICT);

        List<String> ids = construction.candidateIds();
        assertThat(ids).doesNotHaveDuplicates();
        for (RuleHypothesis candidate : construction.candidates()) {
            for (Observation observation : learningEvidence()) {
                assertThat(candidate.agreesWith(observation))
                        .as("candidate %s must agree with %s", candidate.id(),
                                observation.assignmentKey())
                        .isTrue();
            }
            assertThat(candidate.id()).startsWith("g-").hasSize(10);
            assertThat(candidate.contradictingCases()).isZero();
            assertThat(candidate.supportingCases()).isEqualTo(4);
        }
        // The semantic deduplication rule: one candidate per truth table, however many
        // derivations produced it.
        List<Map<String, Boolean>> tables = construction.candidates().stream()
                .map(RuleHypothesis::truthTable).toList();
        assertThat(tables).doesNotHaveDuplicates();
        assertThat(construction.derivations())
                .filteredOn(derivation -> Derivation.OUTCOME_FORM_DEDUPLICATED
                        .equals(derivation.outcome()))
                .isNotEmpty();
    }

    @Test
    @DisplayName("novelty is measured against the original family by truth table, not by spelling")
    void noveltyIsMeasuredByTruthTable() {
        Construction againstNothing = constructor.construct(GRAMMAR, learningEvidence(), List.of(),
                VERDICT);
        assertThat(againstNothing.novelCandidates()).isEqualTo(11);

        RuleHypothesis member = againstNothing.candidates().get(0);
        RuleHypothesis renamed = new RuleHypothesis("c-something-else", member.statement(),
                member.truthTable(), 0, 0);
        Construction againstOne = constructor.construct(GRAMMAR, learningEvidence(),
                List.of(renamed), VERDICT);

        assertThat(againstOne.novelCandidates()).isEqualTo(10);
    }

    @Test
    @DisplayName("the retained candidates are ordered by complexity and the refused derivations "
            + "carry the reason they were refused")
    void candidatesAreOrderedAndRefusalsAreExplained() {
        Construction construction = constructor.construct(GRAMMAR, learningEvidence(), List.of(),
                VERDICT);

        List<Integer> complexities = construction.candidates().stream()
                .map(candidate -> complexityOf(construction, candidate.id()))
                .toList();
        assertThat(complexities).isSorted();
        // The simplest surviving candidate is the single literal gamma=0, which is TRUE at every
        // corner the admissible evidence reports TRUE and FALSE at every corner it reports FALSE.
        assertThat(complexities.get(0)).isEqualTo(1);

        assertThat(construction.derivations())
                .filteredOn(Derivation::refused)
                .allSatisfy(derivation -> assertThat(derivation.reason()).isNotBlank());
        assertThat(construction.derivations())
                .filteredOn(derivation -> Derivation.OUTCOME_TERM_UNSATISFIABLE
                        .equals(derivation.outcome()))
                .isNotEmpty();
    }

    @Test
    @DisplayName("the construction is deterministic: the same evidence produces the same record")
    void theConstructionIsDeterministic() {
        Construction first = constructor.construct(GRAMMAR, learningEvidence(), List.of(), VERDICT);
        Construction second = constructor.construct(GRAMMAR, learningEvidence(), List.of(), VERDICT);

        assertThat(second.candidateIds()).isEqualTo(first.candidateIds());
        assertThat(second.derivations()).isEqualTo(first.derivations());
        assertThat(second.formsComposed()).isEqualTo(first.formsComposed());
    }

    @Test
    @DisplayName("the validation corners narrow the retained candidates to the two that survive")
    void validationNarrowsTheCandidates() {
        List<Observation> evidence = new ArrayList<>(learningEvidence());
        evidence.add(observation("alpha=1,beta=0,gamma=1", false, ObservationDisposition.ACCEPTED));
        evidence.add(observation("alpha=1,beta=1,gamma=0", false, ObservationDisposition.ACCEPTED));

        Construction construction = constructor.construct(GRAMMAR, evidence, List.of(), VERDICT);

        assertThat(construction.candidateIds()).containsExactly("g-10101000", "g-00101000");
        assertThat(construction.termsAdmissible()).isEqualTo(6);
        assertThat(construction.formsComposed()).isEqualTo(21);
    }

    @Test
    @DisplayName("a rule outside the declared bounds is never produced, and the refusal says the "
            + "bounds are the limit")
    void anInexpressibleTruthIsNeverProduced() {
        // The three pairwise non-adjacent corners are TRUE and the first canonical corner is FALSE;
        // no disjunction of at most two conjunctions of at most three literals denotes that table.
        List<Observation> evidence = List.of(
                observation("alpha=0,beta=0,gamma=1", true, ObservationDisposition.ACCEPTED),
                observation("alpha=0,beta=1,gamma=0", true, ObservationDisposition.ACCEPTED),
                observation("alpha=1,beta=0,gamma=0", true, ObservationDisposition.ACCEPTED),
                observation("alpha=0,beta=0,gamma=0", false, ObservationDisposition.ACCEPTED),
                observation("alpha=0,beta=1,gamma=1", false, ObservationDisposition.ACCEPTED),
                observation("alpha=1,beta=0,gamma=1", false, ObservationDisposition.ACCEPTED),
                observation("alpha=1,beta=1,gamma=0", false, ObservationDisposition.ACCEPTED),
                observation("alpha=1,beta=1,gamma=1", false, ObservationDisposition.ACCEPTED));

        Construction construction = constructor.construct(GRAMMAR, evidence, List.of(), VERDICT);

        assertThat(construction.code()).isEqualTo(Construction.CODE_NO_CANDIDATE);
        assertThat(construction.candidates()).isEmpty();
        assertThat(construction.reason()).contains("bounds");
        assertThat(construction.derivations()).isNotEmpty();
    }

    @Test
    @DisplayName("the construction cannot read a world, an oracle or a fixture: its only inputs are "
            + "a declared grammar, observations, a family and a verdict")
    void theConstructionCannotReadAWorld() throws java.io.IOException {
        // The argument is over the PARAMETER LIST, not over the source text: nothing this method
        // can be handed carries a world, an oracle, a label or an expected answer. A source-text
        // grep cannot establish this — a constructor could reach a world through any other name —
        // so the types are checked and the greps below are only a second, weaker signal.
        java.lang.reflect.Method construct = java.util.Arrays.stream(
                BoundedHypothesisConstructor.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("construct"))
                .findFirst()
                .orElseThrow();
        assertThat(construct.getParameterTypes()).containsExactly(
                DeclaredGrammar.class, java.util.List.class, java.util.List.class,
                InsufficiencyVerdict.class);

        String text = java.nio.file.Files.readString(locateConstructorSource());
        assertThat(text)
                .as("the construction does not consult a world, an environment or a probe")
                .doesNotContain("MicroWorldEnvironment")
                .doesNotContain(".probe(")
                .as("it does not read the frozen world or the family catalogue")
                .doesNotContain("hf-world")
                .doesNotContain("hf-families")
                .doesNotContain("HfFixture")
                .as("it does not know an expected answer")
                .doesNotContain("truthCandidateId")
                .doesNotContain("ruleFirst");
    }

    @Test
    @DisplayName("the promotion reads the durable record and no world: its parameters name no "
            + "environment")
    void thePromotionReadsNoWorld() throws java.io.IOException {
        java.lang.reflect.Method activate = java.util.Arrays.stream(
                HypothesisSuccessorActivation.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("activate"))
                .findFirst()
                .orElseThrow();
        assertThat(java.util.Arrays.stream(activate.getParameterTypes())
                .map(Class::getSimpleName).toList())
                .doesNotContain("MicroWorldEnvironment", "HfFixture", "Observation");

        String text = java.nio.file.Files.readString(locateActivationSource());
        assertThat(text)
                .as("the promotion does not consult a world, an environment or a probe")
                .doesNotContain("MicroWorldEnvironment")
                .doesNotContain(".probe(")
                .doesNotContain("hf-world")
                .doesNotContain("HfFixture")
                .doesNotContain("truthCandidateId")
                .doesNotContain("ruleFirst");
    }

    @Test
    @DisplayName("a domain too large for the bit-mask reasoning is REFUSED, not silently wrong")
    void aDomainTooLargeIsRefused() {
        List<String> variables = new java.util.ArrayList<>();
        for (int index = 0; index <= DeclaredGrammar.MAX_VARIABLES; index++) {
            variables.add("v" + index);
        }
        org.assertj.core.api.Assertions
                .assertThatThrownBy(() -> new DeclaredGrammar(variables, "beacon", 2, 3, "g-"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most");
    }

    /** The source of the construction, located from the module or the repository root. */
    private static java.nio.file.Path locateConstructorSource() {
        return locate("BoundedHypothesisConstructor.java");
    }

    /** The source of the promotion, located the same way. */
    private static java.nio.file.Path locateActivationSource() {
        return locate("HypothesisSuccessorActivation.java");
    }

    /** The source of one class of the hypothesis package. */
    private static java.nio.file.Path locate(String fileName) {
        String relative = "matrix-core/src/main/java/io/matrix/cognitive/hypothesis/" + fileName;
        String nested = "src/main/java/io/matrix/cognitive/hypothesis/" + fileName;
        java.nio.file.Path start = java.nio.file.Path.of("").toAbsolutePath();
        for (java.nio.file.Path directory = start; directory != null;
                directory = directory.getParent()) {
            for (String candidate : List.of(relative, nested)) {
                java.nio.file.Path path = directory.resolve(candidate);
                if (java.nio.file.Files.isRegularFile(path)) {
                    return path;
                }
            }
        }
        throw new IllegalStateException("the source " + fileName + " was not found");
    }

    /** The complexity the record itself states for a candidate. */
    private static int complexityOf(Construction construction, String candidateId) {
        return construction.derivations().stream()
                .filter(derivation -> candidateId.equals(derivation.candidateId())
                        && Derivation.OUTCOME_FORM_ACCEPTED.equals(derivation.outcome()))
                .mapToInt(Derivation::complexity)
                .min()
                .orElseThrow();
    }

    /** The four-corner learning and revision evidence of the frozen historical partition. */
    private static List<Observation> learningEvidence() {
        return List.of(
                observation("alpha=0,beta=0,gamma=1", false, ObservationDisposition.ACCEPTED),
                observation("alpha=0,beta=1,gamma=0", true, ObservationDisposition.ACCEPTED),
                observation("alpha=0,beta=1,gamma=1", false, ObservationDisposition.ACCEPTED),
                observation("alpha=1,beta=0,gamma=0", true, ObservationDisposition.ACCEPTED));
    }

    /** An accepted observation of one canonical assignment. */
    private static Observation observation(String key, boolean lamp,
                                           ObservationDisposition disposition) {
        Map<String, Boolean> assignment = new LinkedHashMap<>();
        for (String part : key.split(",")) {
            int separator = part.indexOf('=');
            assignment.put(part.substring(0, separator).trim(),
                    "1".equals(part.substring(separator + 1).trim()));
        }
        return new Observation("obs-" + key, new WorldInput(assignment), lamp, false, INSTANT,
                disposition);
    }
}
