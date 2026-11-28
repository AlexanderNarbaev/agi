package io.matrix.knowledge;

import io.matrix.crj.answer.Crj01AnswerCases;
import io.matrix.knowledge.acquisition.SourceRecord;
import io.matrix.security.NetworkExposure;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / ANSWER-NECESSITY — the RED reproduction: without the answer's dependency, the scope
 * is admitted; with it, the scope is refused and the missing premise is named.
 *
 * <p><b>What makes the reproduction meaningful.</b> The reproduction does not fail for any
 * reason: it <b>finds</b> the question and the scope on which the two rules disagree — and it
 * finds them by <b>asking both rules</b>, with no oracle label, no case id and no gold read to do
 * it. It then assesses the <b>same</b> question and the <b>same</b> scope with the derivation
 * <b>on</b> and <b>off</b>, so the derivation is the <b>only</b> difference between the two
 * assessments, and it asserts the "on" verdict first.</p>
 *
 * <p><b>How the derivation is switched off.</b> By a <b>package-private factory</b> that builds a
 * workbench which does not derive ({@code KnowledgeWorkbench.atWithoutDerivation}), so no
 * mutable state in production code can be moved to change the served behaviour. The switch is
 * enabled only by the environment variable {@code CRJ01_ANSWER_RED=true}, and the retained XML
 * of this class is the run with it enabled — a reproduction that passes proves the opposite of
 * what it claims.</p>
 */
class AnswerNecessityRedReproduction {

    /** The corpus resource directory. */
    private static final String CORPUS_RESOURCE = "/crj01-answer/";

    /** The instant the recorded inferences carry. */
    private static final String RECORDED_AT = "2026-11-29T00:00:00Z";

    @TempDir
    Path directory;

    /** The workbench under test. */
    private KnowledgeWorkbench bench;

    @BeforeEach
    void setUp() {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        boolean red = Boolean.parseBoolean(System.getenv("CRJ01_ANSWER_RED"));
        Path database = directory.resolve("workbench.sqlite");
        bench = red
                ? KnowledgeWorkbench.atWithoutDerivation(database.toString(), Clock.systemUTC())
                : KnowledgeWorkbench.at(database.toString());
    }

    @AfterEach
    void tearDown() {
        NetworkExposure.reset();
        if (bench != null) {
            bench.close();
        }
    }

    @Test
    @DisplayName("the scope is REFUSED and the missing premise is NAMED — and the reproduction "
            + "fails when the derivation is switched off, which is the defect")
    void theScopeIsRefusedAndTheMissingPrerequisiteIsNamed() throws Exception {
        Crj01AnswerCases.CaseSet caseSet = Crj01AnswerCases.read();
        String domain = caseSet.domains().get(0).id();
        String workspace = "crj01-answer-red";

        Map<String, String> sourceIds = new LinkedHashMap<>();
        for (String file : caseSet.domain(domain).files()) {
            Path document = directory.resolve(file);
            Files.write(document, corpusBytes(domain, file));
            SourceRecord source = bench.importDocument(workspace, document, file, "en").source();
            sourceIds.put(file, source.sourceId());
        }
        recordStructure(domain, workspace);

        // ── THE DISAGREEMENT — FOUND BY ASKING BOTH RULES ─────────────────────────────────
        String question = null;
        Set<String> scope = null;
        AbstractionLevel level = AbstractionLevel.INTRODUCTORY;
        for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
            if (!testCase.domain().equals(domain)) {
                continue;
            }
            AbstractionLevel candidate = AbstractionLevel.valueOf(testCase.level());
            for (Set<String> candidateScope : candidateScopes(sourceIds)) {
                KnowledgeSnapshot view = bench.workspace(workspace);
                ScopeAssessment anchored = bench.assessScope(view, view, testCase.question(),
                        candidate, candidateScope, false, ScopeCriterion.ANCHOR);
                ScopeAssessment dependency = bench.assessScope(view, view, testCase.question(),
                        candidate, candidateScope, false, ScopeCriterion.ANSWER_DEPENDENCY);
                if (anchored.applicable() && !dependency.applicable()) {
                    question = testCase.question();
                    scope = candidateScope;
                    level = candidate;
                    break;
                }
            }
            if (question != null) {
                break;
            }
        }
        assertThat(question)
                .as("the two rules disagree on some question and scope — found by asking both "
                        + "rules, with no oracle label read")
                .isNotNull();

        // ── THE "ON" VERDICT — ASSERTED FIRST ───────────────────────────────────────────
        KnowledgeSnapshot view = bench.workspace(workspace);
        ScopeAssessment on = bench.assessScope(view, view, question, level, scope, false,
                ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(on.applicable())
                .as("the answer-dependency rule refuses the scope, because the answer's "
                        + "conclusion rests on a premise the scope does not carry")
                .isFalse();
        assertThat(on.missingClaimIds())
                .as("the refusal names the premise that is missing")
                .isNotEmpty();
        assertThat(on.taskPrerequisites())
                .as("the rule derived the answer's dependency from the workspace")
                .isNotNull();
        assertThat(on.taskPrerequisites().necessary())
                .as("the derivation named what the answer rests on")
                .isNotEmpty();
    }

    /**
     * The candidate scopes the reproduction tries.
     *
     * @param sourceIds the production source id of every corpus file
     * @return the candidate scopes
     */
    private List<Set<String>> candidateScopes(Map<String, String> sourceIds) {
        List<Set<String>> scopes = new ArrayList<>();
        Set<String> every = new LinkedHashSet<>(sourceIds.values());
        scopes.add(every);
        List<String> ids = new ArrayList<>(sourceIds.values());
        for (int index = 0; index < ids.size(); index++) {
            Set<String> without = new LinkedHashSet<>(every);
            without.remove(ids.get(index));
            if (!without.isEmpty()) {
                scopes.add(without);
            }
        }
        Set<String> single = new LinkedHashSet<>();
        single.add(ids.get(0));
        scopes.add(single);
        return scopes;
    }

    /**
     * Records the corpus's own structure as the workspace's recorded inferences.
     *
     * @param domain    the domain
     * @param workspace the workspace
     * @throws Exception when the structure cannot be read
     */
    private void recordStructure(String domain, String workspace) throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper json =
                com.fasterxml.jackson.databind.json.JsonMapper.builder().build();
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = json.readValue(corpusBytes(domain, "structure.json"),
                Map.class);
        KnowledgeSnapshot view = bench.workspace(workspace);
        Map<String, String> claimIdByProposition = new LinkedHashMap<>();
        for (Claim claim : view.claims()) {
            claimIdByProposition.putIfAbsent(claim.proposition(), claim.id());
        }
        List<Derivation> rules = new ArrayList<>();
        int index = 0;
        for (Object entry : (List<?>) parsed.get("rules")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> rule = (Map<String, Object>) entry;
            String conclusion = claimIdByProposition.get(String.valueOf(rule.get("conclusion")));
            if (conclusion == null) {
                continue;
            }
            List<String> premises = new ArrayList<>();
            for (Object premise : (List<?>) rule.get("premises")) {
                String claimId = claimIdByProposition.get(String.valueOf(premise));
                if (claimId != null) {
                    premises.add(claimId);
                }
            }
            if (premises.isEmpty()) {
                continue;
            }
            index++;
            rules.add(new Derivation("der-red-" + domain + "-" + index, workspace,
                    String.valueOf(rule.get("id")), String.valueOf(rule.get("name")),
                    Derivation.Connective.AND, conclusion, premises,
                    DerivationStatus.NOT_DERIVED, RECORDED_AT));
        }
        EntailmentChecker checker = new EntailmentChecker();
        Set<String> established = new LinkedHashSet<>();
        for (Claim claim : view.claims()) {
            if (EpistemicPolicy.isEstablished(claim.status())) {
                established.add(claim.id());
            }
        }
        for (Derivation rule : rules) {
            Set<String> frame = new LinkedHashSet<>();
            for (String premise : rule.premiseClaimIds()) {
                if (established.contains(premise)) {
                    frame.add(premise);
                }
            }
            DerivationStatus status = checker.check(rule, frame, rules);
            bench.store().recordDerivation(new Derivation(rule.id(), rule.workspaceId(),
                    rule.ruleId(), rule.ruleName(), rule.connective(), rule.conclusionClaimId(),
                    rule.premiseClaimIds(), status, RECORDED_AT));
        }
    }

    /**
     * The bytes of a corpus document, as they are on the classpath.
     *
     * @param domain the domain
     * @param file   the file
     * @return the bytes
     * @throws Exception when the corpus cannot be read
     */
    private byte[] corpusBytes(String domain, String file) throws Exception {
        String resource = CORPUS_RESOURCE + domain + "/" + file;
        try (java.io.InputStream in = AnswerNecessityRedReproduction.class
                .getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("the corpus document " + resource + " is absent");
            }
            return in.readAllBytes();
        }
    }
}
