package io.matrix.crj.closure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import io.matrix.knowledge.Derivation;
import io.matrix.knowledge.EntailmentChecker;
import io.matrix.knowledge.EntailmentPrerequisiteDerivation;
import io.matrix.knowledge.EvidenceRequirement;
import io.matrix.knowledge.KnowledgeRetriever;
import io.matrix.knowledge.PrerequisiteAssessment;
import io.matrix.knowledge.PrerequisiteOutcome;
import io.matrix.knowledge.ScopeCriterion;
import io.matrix.knowledge.TaskPrerequisites;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the <b>theory</b> family's grid: the independently authored cases
 * executed against the locked theory through the <b>production</b> derivation and the
 * <b>common</b> {@link ScopeCriterion} paths.
 *
 * <p><b>What this driver is.</b> The document family's grid measures the closure rule over
 * documents. This one measures the <b>same</b> rule over the other family: the exact-entailment
 * family, whose unit is an atom and whose verdicts are decided by an exhaustive enumeration
 * rather than by a judgement.</p>
 *
 * <p><b>What is production and what is adapted.</b> Everything that touches the <b>semantics</b>
 * is production: the derivation is {@link EntailmentPrerequisiteDerivation}, the checker is
 * {@link EntailmentChecker}, the record is {@link TaskPrerequisites}, the assessment is
 * {@link PrerequisiteAssessment} and the decision is
 * {@link ScopeCriterion#ANSWER_DEPENDENCY}. <b>One</b> thing has no production input on this
 * family — the retrieval reading that {@link ScopeCriterion#ANCHOR} reads. The theory has no
 * workspace, no corpus and no retriever, so there is no coverage, no ranking and no
 * "first cited claim". <b>Two</b> adaptations of the anchor are therefore computed, both
 * labelled, and <b>neither is claimed to be the production path</b>:</p>
 *
 * <ul>
 *   <li><b>A1 — the goal-anchored reading.</b> The reading the theory would give for a question
 *       cites the <b>goal atom</b> first — the atom the question asks about. The anchor then
 *       admits the scope when the scope carries the goal.</li>
 *   <li><b>A2 — the first-premise-anchored reading.</b> The reading cites the <b>first premise of
 *       the first route</b> to the goal — the atom the answer rests on. The anchor then admits the
 *       scope when the scope carries that one atom.</li>
 * </ul>
 *
 * <p><b>Why both are reported.</b> The difference between them <b>is</b> the measurement's
 * sensitivity to the adaptation: if the anchor's verdict on this family depends on which reading
 * is chosen, then the anchor comparison on this family is <b>instrument-dependent</b>, and the
 * milestone says so rather than picking the flattering one. The rows carry both, and the report
 * quotes both.</p>
 *
 * <p><b>What is measured, per case.</b> The <b>preparation</b> (reading the theory's rules into
 * the production records), the <b>validation</b> (the derivation), the <b>read</b> (the assessment
 * over the scope) and the <b>selection</b> (the criterion's decision). The <b>fallback</b> is
 * zero by construction on this family and the rows say so — the theory family has no fallback
 * path to fall back to, because there is no workspace to fall back to.</p>
 */
class Crj01TheoryClosureGridDriver {

    /** The retained evidence directory — the canonical home of this milestone's artefacts. */
    private static final String EVIDENCE_DIRECTORY =
            "docs-v2/engineering/evidence/crj01-closure";

    /** The retained rows of this driver. */
    private static final String ROWS_FILE = "CRJ-01-CLOSURE-THEORY-ROWS.json";

    /** The coverage the readings are given. The theory family has no retrieval, so the number is
     * a constant and NOT a measurement — it is stated as such wherever it is used. */
    private static final double COVERAGE = 0.9;

    /** The coverage floor the readings are given — also a constant, also not a measurement. */
    private static final double FLOOR = 0.25;

    /** The order the rows are sorted in before they are written. */
    private static final Comparator<Map<String, Object>> ROW_ORDER = Comparator
            .comparing((Map<String, Object> row) -> String.valueOf(row.get("assignment")))
            .thenComparing(row -> String.valueOf(row.get("caseId")));

    @Test
    @DisplayName("the theory family's grid: the independently authored cases executed against the "
            + "locked theory through the production derivation and the common criterion")
    void theTheoryGridRuns() throws Exception {
        List<Crj01TheoryCases.TheoryCase> cases = Crj01TheoryCases.read();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Crj01TheoryCases.TheoryCase testCase : cases) {
            rows.add(row(testCase));
        }
        rows.sort(ROW_ORDER);
        write(rows);

        assertThatTheGridRan(rows);
    }

    /**
     * One measured row.
     *
     * @param testCase the case the row belongs to
     * @return the row
     * @throws IOException when the theory cannot be read
     */
    private Map<String, Object> row(Crj01TheoryCases.TheoryCase testCase) throws IOException {
        // ── PREPARATION — the theory's rules become the production records ──────────────────
        long preparationStart = System.nanoTime();
        List<Derivation> rules = Crj01TheoryCases.rules();
        long preparationNanos = System.nanoTime() - preparationStart;

        // ── VALIDATION — the production derivation over the theory ──────────────────────────
        long validationStart = System.nanoTime();
        TaskPrerequisites prerequisites = new EntailmentPrerequisiteDerivation(
                new EntailmentChecker()).derive("theory-task-" + testCase.id(), testCase.goal(),
                        testCase.scope(), rules);
        long validationNanos = System.nanoTime() - validationStart;
        PrerequisiteOutcome outcome = prerequisites.outcome() == null
                ? PrerequisiteOutcome.UNAVAILABLE : prerequisites.outcome();

        // ── READ — the assessment of the scope against the requirement set ───────────────────
        long readStart = System.nanoTime();
        PrerequisiteAssessment assessment = PrerequisiteAssessment.of(prerequisites,
                new LinkedHashSet<>(testCase.scope()));
        long readNanos = System.nanoTime() - readStart;

        // ── SELECTION — the three arms, through the common criterion ─────────────────────────
        long selectionStart = System.nanoTime();
        Map<String, Object> anchor = anchorDecision(testCase, prerequisites, rules);
        ScopeCriterion.Decision necessary = ScopeCriterion.NECESSARY_PREREQUISITE.judge(
                workspaceReading(testCase, premisesOf(testCase, rules)), scopeReading(testCase),
                COVERAGE, FLOOR, prerequisites, new LinkedHashSet<>(testCase.scope()));
        ScopeCriterion.Decision dependency = ScopeCriterion.ANSWER_DEPENDENCY.judge(
                workspaceReading(testCase, premisesOf(testCase, rules)), scopeReading(testCase),
                COVERAGE, FLOOR, prerequisites, new LinkedHashSet<>(testCase.scope()));
        long selectionNanos = System.nanoTime() - selectionStart;

        // ── THE ORACLE — the author's own requirement set ───────────────────────────────────
        boolean scopeAdequate = carries(testCase.scope(), testCase.necessaryEvidence())
                || carriesAny(testCase.scope(), testCase.alternativeSufficientSets());

        Map<String, Object> retained = new TreeMap<>();
        retained.put("assignment", testCase.assignment());
        retained.put("caseId", testCase.id());
        retained.put("slice", testCase.slice());
        retained.put("caseCondition", testCase.condition());
        retained.put("level", testCase.level());
        retained.put("goal", testCase.goal());
        retained.put("scope", testCase.scope());
        retained.put("expectedOutcome", testCase.expected());
        retained.put("outcome", outcome.name());
        retained.put("outcomeMatches", testCase.expected().equals(outcome.name()));
        retained.put("authorNecessary", testCase.necessaryEvidence());
        retained.put("derivedNecessary", sources(prerequisites.necessary()));
        retained.put("necessaryMatches",
                new LinkedHashSet<>(testCase.necessaryEvidence())
                        .equals(new LinkedHashSet<>(sources(prerequisites.necessary()))));
        retained.put("authorAlternatives", testCase.alternativeSufficientSets());
        retained.put("derivedAlternatives", alternativeSources(prerequisites.alternatives()));
        retained.put("alternativesMatch", sameSets(testCase.alternativeSufficientSets(),
                alternativeSources(prerequisites.alternatives())));
        retained.put("scopeAdequate", scopeAdequate);
        retained.put("assessmentSatisfied", assessment.satisfied());
        retained.put("assessmentMissing", sources(assessment.missing()));
        retained.put("anchorA1Admitted", anchor.get("admitted"));
        retained.put("anchorA1Reason", anchor.get("reason"));
        retained.put("anchorA2Admitted", anchor.get("admittedA2"));
        retained.put("anchorA2Reason", anchor.get("reasonA2"));
        retained.put("necessaryAdmitted", necessary.applicable());
        retained.put("necessaryReason", necessary.reason());
        retained.put("dependencyAdmitted", dependency.applicable());
        retained.put("dependencyReason", dependency.reason());
        retained.put("derivedReason", prerequisites.reason());
        retained.put("preparationNanos", preparationNanos);
        retained.put("validationNanos", validationNanos);
        retained.put("readNanos", readNanos);
        retained.put("selectionNanos", selectionNanos);
        retained.put("fallbackNanos", 0);
        return retained;
    }

    /**
     * The anchor's decision under <b>both</b> adaptations of the reading.
     *
     * @param testCase     the case
     * @param prerequisites the derived prerequisites
     * @return the two decisions
     */
    private Map<String, Object> anchorDecision(Crj01TheoryCases.TheoryCase testCase,
            TaskPrerequisites prerequisites, List<Derivation> rules) {
        Map<String, Object> decisions = new LinkedHashMap<>();
        ScopeCriterion.Decision goal = ScopeCriterion.ANCHOR.judge(
                goalReading(testCase), scopeReading(testCase), COVERAGE, FLOOR, prerequisites,
                new LinkedHashSet<>(testCase.scope()));
        decisions.put("admitted", goal.applicable());
        decisions.put("reason", goal.reason());

        List<String> premises = premisesOf(testCase, rules);
        ScopeCriterion.Decision first = ScopeCriterion.ANCHOR.judge(
                firstPremiseReading(testCase, premises), scopeReading(testCase), COVERAGE, FLOOR,
                prerequisites, new LinkedHashSet<>(testCase.scope()));
        decisions.put("admittedA2", first.applicable());
        decisions.put("reasonA2", first.reason());
        return decisions;
    }

    /**
     * The reading the theory would give for the question: the goal atom first.
     *
     * @param testCase the case
     * @return the reading
     */
    private static KnowledgeRetriever.Relevance goalReading(Crj01TheoryCases.TheoryCase testCase) {
        return new KnowledgeRetriever.Relevance(Map.of(testCase.goal(), COVERAGE),
                List.of(testCase.goal()), testCase.goal(), COVERAGE);
    }

    /**
     * The reading the theory would give for the question: the premises of the routes to the goal.
     *
     * @param testCase the case
     * @param premises the premises of the routes to the goal
     * @return the reading
     */
    private static KnowledgeRetriever.Relevance workspaceReading(
            Crj01TheoryCases.TheoryCase testCase, List<String> premises) {
        if (premises.isEmpty()) {
            return new KnowledgeRetriever.Relevance(Map.of(), List.of(), null, 0.0);
        }
        Map<String, Double> coverage = new LinkedHashMap<>();
        for (String premise : premises) {
            coverage.put(premise, COVERAGE);
        }
        return new KnowledgeRetriever.Relevance(coverage, premises, premises.get(0), COVERAGE);
    }

    /**
     * The reading the theory would give for the question: the FIRST premise of the first route.
     *
     * @param testCase the case
     * @param premises the premises of the routes to the goal
     * @return the reading
     */
    private static KnowledgeRetriever.Relevance firstPremiseReading(
            Crj01TheoryCases.TheoryCase testCase, List<String> premises) {
        if (premises.isEmpty()) {
            return new KnowledgeRetriever.Relevance(Map.of(), List.of(), null, 0.0);
        }
        String first = premises.get(0);
        return new KnowledgeRetriever.Relevance(Map.of(first, COVERAGE), List.of(first), first,
                COVERAGE);
    }

    /**
     * The scope's own reading: the atoms it carries.
     *
     * @param testCase the case
     * @return the reading
     */
    private static KnowledgeRetriever.Relevance scopeReading(Crj01TheoryCases.TheoryCase testCase) {
        Map<String, Double> coverage = new LinkedHashMap<>();
        for (String atom : testCase.scope()) {
            coverage.put(atom, COVERAGE);
        }
        return new KnowledgeRetriever.Relevance(coverage, testCase.scope(),
                testCase.scope().isEmpty() ? null : testCase.scope().get(0), COVERAGE);
    }

    /**
     * The premises of the routes to the case's goal.
     *
     * @param testCase the case
     * @param rules    the theory's rules
     * @return the premises, in the order the theory names them
     */
    private static List<String> premisesOf(Crj01TheoryCases.TheoryCase testCase,
            List<Derivation> rules) {
        List<String> premises = new ArrayList<>();
        for (Derivation rule : rules) {
            if (!testCase.goal().equals(rule.conclusionClaimId())) {
                continue;
            }
            for (String premise : rule.premiseClaimIds()) {
                if (!premises.contains(premise)) {
                    premises.add(premise);
                }
            }
        }
        return premises;
    }

    /**
     * Whether the scope carries a set of atoms.
     *
     * @param scope the atoms the scope carries
     * @param set   the atoms the set names
     * @return whether the scope carries them all
     */
    private static boolean carries(List<String> scope, List<String> set) {
        return scope.containsAll(set);
    }

    /**
     * Whether the scope carries one whole of a list of sets.
     *
     * @param scope the atoms the scope carries
     * @param sets  the sets
     * @return whether it carries one of them whole
     */
    private static boolean carriesAny(List<String> scope, List<List<String>> sets) {
        for (List<String> set : sets) {
            if (carries(scope, set)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The source identifiers of a list of requirements.
     *
     * @param requirements the requirements
     * @return the source identifiers
     */
    private static List<String> sources(List<EvidenceRequirement> requirements) {
        List<String> sources = new ArrayList<>();
        for (EvidenceRequirement requirement : requirements) {
            sources.add(requirement.sourceId());
        }
        return sources;
    }

    /**
     * The source identifiers of a list of alternative sets.
     *
     * @param alternatives the sets
     * @return the source identifiers
     */
    private static List<List<String>> alternativeSources(
            List<List<EvidenceRequirement>> alternatives) {
        List<List<String>> sources = new ArrayList<>();
        for (List<EvidenceRequirement> set : alternatives) {
            sources.add(sources(set));
        }
        return sources;
    }

    /**
     * Whether two lists of sets hold the same sets.
     *
     * @param left  the first
     * @param right the second
     * @return whether they hold the same sets
     */
    private static boolean sameSets(List<List<String>> left, List<List<String>> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (List<String> set : left) {
            boolean found = false;
            for (List<String> other : right) {
                if (new LinkedHashSet<>(set).equals(new LinkedHashSet<>(other))) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * The gate the grid itself must pass: it ran, and every case produced a row.
     *
     * @param rows the rows
     */
    private static void assertThatTheGridRan(List<Map<String, Object>> rows) {
        Set<String> ids = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            ids.add(String.valueOf(row.get("caseId")));
            for (String key : List.of("outcome", "expectedOutcome", "dependencyAdmitted",
                    "necessaryAdmitted", "anchorA1Admitted", "anchorA2Admitted")) {
                if (row.get(key) == null) {
                    throw new IllegalStateException("the row of " + row.get("caseId")
                            + " carries no " + key);
                }
            }
        }
        if (ids.size() != rows.size()) {
            throw new IllegalStateException("the grid wrote " + rows.size() + " rows for "
                    + ids.size() + " cases");
        }
    }

    /**
     * Writes the retained rows.
     *
     * @param rows the rows
     * @throws IOException when the artefact cannot be written
     */
    private void write(List<Map<String, Object>> rows) throws IOException {
        Path evidence = RepositoryPaths.root().resolve(EVIDENCE_DIRECTORY);
        Files.createDirectories(evidence);
        ObjectMapper json = JsonMapper.builder().build();
        DefaultPrettyPrinter printer = new DefaultPrettyPrinter();
        printer.indentObjectsWith(new DefaultIndenter("  ", "\n"));
        printer.indentArraysWith(new DefaultIndenter("  ", "\n"));
        Map<String, Object> document = new TreeMap<>();
        document.put("family", "theory");
        document.put("theory", Crj01TheoryCases.THEORY);
        document.put("provenance", Crj01TheoryCases.provenance());
        document.put("rows", rows);
        Files.writeString(evidence.resolve(ROWS_FILE),
                json.writer(printer).writeValueAsString(document) + "\n",
                java.nio.charset.StandardCharsets.UTF_8);
    }
}
