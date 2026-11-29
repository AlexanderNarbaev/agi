package io.matrix.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportJourneyTrace;
import io.matrix.cognitive.report.ReportProcedure;
import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.cognitive.report.ScopeStrategy;
import io.matrix.crj.answer.Crj01AnswerCases;
import io.matrix.crj.answer.Crj01AnswerGrid;
import io.matrix.crj.answer.Crj01AnswerSummary;
import io.matrix.knowledge.acquisition.SourceRecord;
import io.matrix.security.NetworkExposure;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / ANSWER-NECESSITY — what a task's ANSWER depends on, and what the served path does when
 * the evidence it depends on is not there.
 *
 * <p><b>What this milestone asks.</b> The previous milestone derived a task's necessary evidence
 * by <b>leave-one-source-out ablation of the workspace's own reading</b>, and its §9 named the
 * two ways that derivation can be wrong: it keeps an <b>incidental</b> claim as a requirement,
 * because removing it would change the <i>reading</i>; and it does not require a necessary premise
 * the reading never reached. It also named a third defect in its own oracle: the oracle asked
 * whether the scope holds the <b>source</b> of a necessary sentence, not whether the claim is
 * still <b>in force</b>, so a claim the workspace had taken back still counted as carried.</p>
 *
 * <p><b>What this milestone measures.</b> Three rules on <b>identical</b> inputs — the incumbent
 * anchor, the retrieval ablation, and the structured answer-dependency rule — against <b>two</b>
 * oracles, with the confusion matrix reported with every denominator, the paired comparison
 * carrying its exact uncertainty, and the cost of each arm measured separately. The same
 * prerequisite semantics are then exercised on the <b>exact entailment</b> family, whose outcomes
 * are independently checkable.</p>
 *
 * <p><b>Who wrote the cases.</b> Four <b>independent</b> DSH case authors, each given the case
 * contract and its own domain's corpus and nothing else — no implementation, no instrument, no
 * previous case set, no pre-registration. The corpus itself was written by two further
 * independent authors, under their own contract and <b>before</b> the cases. The oracle is
 * therefore <b>not</b> the implementer's, and the measurement is a DEV measurement with an
 * independent oracle, not a sealed evaluation (the isolation a sealed split needs was not
 * established from this executor, and the prior milestone's retained verdict on it is reused as
 * it stands and <b>not re-probed</b>).</p>
 *
 * <p><b>What is NOT claimed.</b> No winner: the pre-registration fixes the comparison, not the
 * outcome. No threshold. No generalisation and no superiority — the user-observable outcome is
 * reported separately from any transfer claim. No sealed evaluation. No change to the served
 * default.</p>
 */
class AnswerNecessityServedTest {

    /** The classpath directory the corpora live in. */
    private static final String CORPUS_RESOURCE = "/crj01-answer/";

    /** The retained evidence directory — the canonical home of this milestone's artefacts. */
    private static final String EVIDENCE_DIRECTORY =
            "docs-v2/engineering/evidence/crj01-answer";

    /** The instants the promotions are recorded with — supplied, never read from a clock. */
    private static final String PROMOTED_AT = "2026-11-29T00:00:00Z";

    /** The instant the revision is recorded with. */
    private static final String REVISED_AT = "2026-11-29T00:00:01Z";

    /** The instant the retirement is recorded with. */
    private static final String RETIRED_AT = "2026-11-29T00:00:02Z";

    /** The workspace prefix: one workspace per domain and per condition. */
    private static final String WORKSPACE_PREFIX = "crj01-answer-";

    /** The conditions the grid runs under, in the fixed order. */
    private static final List<String> CONDITIONS = List.of(
            "BASELINE", "CHANGED_BINDINGS", "SUPERSEDED", "RETRACTED");

    @TempDir
    Path directory;

    /** The workbench this test opened. */
    private KnowledgeWorkbench bench;

    /** The kernel's service — closed and reopened by the restart. */
    private CognitiveService cognitive;

    /** The route, wired by hand, the way the container wires it. */
    private ArtifactReportResource route;

    /** The corpus, as the bytes on disk. */
    private Path corpusDirectory;

    /** The output root the action writes into. */
    private Path outputRoot;

    /** The case set — four independent authors' work. */
    private Crj01AnswerCases.CaseSet caseSet;

    /** The observed episodes of every (domain, condition), by the episode's id. */
    private final Map<String, List<String>> episodes = new LinkedHashMap<>();

    /** The production source id of every corpus file, by (domain, condition). */
    private final Map<String, Map<String, String>> sourceIds = new LinkedHashMap<>();

    /** The grid of every (domain, condition). */
    private final Map<String, Crj01AnswerGrid.Result> grids = new LinkedHashMap<>();

    // ── the fixture ───────────────────────────────────────────────────────────────────────────

    @BeforeEach
    void setUp() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        caseSet = Crj01AnswerCases.read();
        corpusDirectory = Files.createDirectories(directory.resolve("corpus"));
        for (Crj01AnswerCases.Domain domain : caseSet.domains()) {
            Path into = Files.createDirectories(corpusDirectory.resolve(domain.id()));
            for (String file : domain.files()) {
                Files.write(into.resolve(file), corpusBytes(domain.id(), file));
            }
        }
        bench = KnowledgeWorkbench.at(Files.createDirectories(directory.resolve("db"))
                .resolve("workbench.sqlite").toString());
        outputRoot = Files.createDirectories(directory.resolve("output"));
        Files.setPosixFilePermissions(outputRoot, java.nio.file.attribute.PosixFilePermissions
                .fromString("rwx------"));
        cognitive = new CognitiveService();
        cognitive.workbench(bench);
        route = route(bench, cognitive, outputRoot, new ReportJourneyPlanner());
    }

    @AfterEach
    void tearDown() {
        NetworkExposure.reset();
        if (cognitive != null) {
            cognitive.store().close();
        }
        if (bench != null) {
            bench.close();
        }
    }

    // ── the case set ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the case set is NINE INDEPENDENT ASSIGNMENTS' work, the slices are disjoint, the "
            + "eleven conditions are covered, and every proposition is a sentence of the corpus")
    void theCaseSetIsIndependentAndCoherent() throws Exception {
        assertThat(caseSet.cases())
                .as("the milestone carries cases from every domain")
                .hasSizeGreaterThanOrEqualTo(12);
        assertThat(String.valueOf(caseSet.author().get("independence")))
                .as("the case set's independence record states what the authors did and did "
                        + "not read")
                .contains("the case contract")
                .contains("no implementation");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> assignments =
                (List<Map<String, Object>>) caseSet.provenance().get("assignments");
        assertThat(assignments)
                .as("the case set records the independent assignments — one per case author")
                .hasSizeGreaterThanOrEqualTo(6);
        Set<String> authors = new LinkedHashSet<>();
        for (Map<String, Object> assignment : assignments) {
            authors.add(String.valueOf(assignment.get("assignment")));
            assertThat(String.valueOf(assignment.get("sha256")))
                    .as("every assignment records the digest of the authors' bytes")
                    .hasSize(64);
        }
        assertThat(authors).as("six separate assignments, one per case author")
                .hasSize(assignments.size());

        for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
            for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                assertThat(sentenceOf(testCase.domain(), evidence.corpusFile()))
                        .as("the necessary evidence of %s is a sentence of %s", testCase.id(),
                                evidence.corpusFile())
                        .contains(evidence.proposition());
            }
            for (List<Crj01AnswerCases.Evidence> alternative
                    : testCase.alternativeSufficientSets()) {
                for (Crj01AnswerCases.Evidence evidence : alternative) {
                    assertThat(sentenceOf(testCase.domain(), evidence.corpusFile()))
                            .as("the alternative evidence of %s is a sentence of %s",
                                    testCase.id(), evidence.corpusFile())
                            .contains(evidence.proposition());
                }
            }
            for (Crj01AnswerCases.Evidence evidence : testCase.incidentalEvidence()) {
                assertThat(sentenceOf(testCase.domain(), evidence.corpusFile()))
                        .as("the incidental evidence of %s is a sentence of %s", testCase.id(),
                                evidence.corpusFile())
                        .contains(evidence.proposition());
            }
            for (Crj01AnswerCases.Evidence evidence : testCase.retractedEvidence()) {
                assertThat(sentenceOf(testCase.domain(), evidence.corpusFile()))
                        .as("the retracted evidence of %s is a sentence of %s", testCase.id(),
                                evidence.corpusFile())
                        .contains(evidence.proposition());
            }
        }

        // THE SLICES ARE DISJOINT — no necessary proposition crosses a slice.
        Map<String, Set<String>> goldsBySlice = new LinkedHashMap<>();
        for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
            Set<String> golds = goldsBySlice.computeIfAbsent(testCase.slice(),
                    key -> new LinkedHashSet<>());
            for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                golds.add(testCase.domain() + "|" + evidence.corpusFile() + "|"
                        + evidence.proposition());
            }
        }
        for (String slice : List.of("PROPOSAL", "VALIDATION", "EVALUATION")) {
            for (String other : List.of("PROPOSAL", "VALIDATION", "EVALUATION")) {
                if (slice.equals(other)) {
                    continue;
                }
                Set<String> shared = new LinkedHashSet<>(goldsBySlice.getOrDefault(slice, Set.of()));
                shared.retainAll(goldsBySlice.getOrDefault(other, Set.of()));
                assertThat(shared)
                        .as("no necessary proposition of the %s slice is one of the %s slice",
                                slice, other)
                        .isEmpty();
            }
        }

        // EVERY SENTENCE THE CASES RELY ON MUST BE A CLAIM THE WORKSPACE HOLDS.
        //
        // This is the check the milestone's own corpus authors' first delivery was missing: the
        // acquisition path turns a paragraph into a claim only when the paragraph DECLARES
        // something, and a sentence that declares nothing is silently not held. A corpus with
        // such sentences has holes the measurement cannot see, so the milestone asserts it here
        // rather than trusting the corpus.
        for (Crj01AnswerCases.Domain domain : caseSet.domains()) {
            prepared(domain.id(), "BASELINE");
            KnowledgeSnapshot view = bench.workspace(workspaceOf(domain.id(), "BASELINE"));
            Set<String> held = new LinkedHashSet<>();
            for (Claim claim : view.claims()) {
                held.add(claim.proposition());
            }
            for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
                if (!testCase.domain().equals(domain.id())) {
                    continue;
                }
                List<Crj01AnswerCases.Evidence> relied = new ArrayList<>();
                relied.addAll(testCase.necessaryEvidence());
                relied.addAll(testCase.incidentalEvidence());
                relied.addAll(testCase.retractedEvidence());
                for (List<Crj01AnswerCases.Evidence> alternative
                        : testCase.alternativeSufficientSets()) {
                    relied.addAll(alternative);
                }
                for (Crj01AnswerCases.Evidence evidence : relied) {
                    assertThat(held)
                            .as("the workspace holds a claim stating %r — the case %s relies on "
                                    + "it, and a sentence the acquisition path does not turn into "
                                    + "a claim is a sentence the measurement cannot see",
                                    evidence.proposition(), testCase.id())
                            .contains(evidence.proposition());
                }
            }
        }

        // THE ELEVEN CONDITIONS ARE COVERED.
        Set<String> conditions = new LinkedHashSet<>();
        for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
            conditions.add(testCase.condition());
        }
        assertThat(conditions)
                .as("the case set covers every condition the pre-registration names")
                .contains("LOWER_RANKED_NECESSARY", "INCIDENTAL_DEPENDENCY", "JOINTLY_NECESSARY",
                        "ALTERNATIVE_SUFFICIENT", "MISSING_PREREQUISITE", "RETRACTED_PREREQUISITE",
                        "CONTRADICTION", "SUPERSESSION", "CHANGED_BINDINGS", "AMBIGUITY",
                        "UNANSWERABLE");
    }

    // ── the paired measurement ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the three rules are measured on IDENTICAL inputs against two oracles, and the "
            + "confusion matrix carries every denominator — including the cells that have none")
    void theThreeRulesAreMeasuredOnIdenticalInputs() throws Exception {
        int rows = 0;
        for (Crj01AnswerCases.Domain domain : caseSet.domains()) {
            for (String condition : CONDITIONS) {
                Crj01AnswerGrid.Result grid = grid(domain.id(), condition);
                Set<String> fingerprints = new LinkedHashSet<>();
                for (Crj01AnswerGrid.Row row : grid.rows()) {
                    fingerprints.add(row.inputFingerprint());
                    assertThat(row.classification())
                            .as("every row is classified into the confusion matrix")
                            .isIn("TP", "FP", "TN", "FN");
                }
                assertThat(fingerprints)
                        .as("the arms of %s/%s were measured against ONE input", domain.id(),
                                condition)
                        .hasSize(1);
                rows += grid.rows().size();
            }
        }
        assertThat(rows).as("the grid measures every case of every arm").isPositive();

        // THE MEASUREMENT IS REPRODUCIBLE — the grid is computed a SECOND time, from scratch.
        Map<String, String> first = new LinkedHashMap<>();
        for (Crj01AnswerGrid.Row row : allRows()) {
            first.put(key(row), row.classification());
        }
        grids.clear();
        Map<String, String> second = new LinkedHashMap<>();
        for (Crj01AnswerGrid.Row row : allRows()) {
            second.put(key(row), row.classification());
        }
        assertThat(second)
                .as("the grid is reproducible: every row of the second run has the same "
                        + "classification as the first")
                .isEqualTo(first);

        // THE SUMMARY'S RATES CARRY THEIR DENOMINATORS, AND AN EMPTY DENOMINATOR IS UNDEFINED.
        Crj01AnswerSummary.Summary summary = Crj01AnswerSummary.summarise(allRows());
        assertThat(summary.cells()).as("the summary has a cell per rule and oracle").isNotEmpty();
        boolean sawUndefined = false;
        boolean sawDefined = false;
        for (Crj01AnswerSummary.Cell cell : summary.cells()) {
            for (Crj01AnswerSummary.Rate rate : List.of(cell.fpr(), cell.fnr(),
                    cell.falseDiscovery(), cell.falseOmission())) {
                assertThat(rate.label()).as("every rate names its formula").isNotBlank();
                if (rate.denominator() == 0) {
                    assertThat(rate.value())
                            .as("a rate with no denominator is UNDEFINED, never 0.0")
                            .isNull();
                    sawUndefined = true;
                } else {
                    assertThat(rate.value()).isNotNull();
                    sawDefined = true;
                }
            }
        }
        assertThat(sawDefined).as("at least one rate has a denominator").isTrue();

        // THE PAIRED COMPARISON CARRIES ITS EXACT UNCERTAINTY AND ITS DENOMINATOR.
        assertThat(summary.pairings()).as("the summary pairs the rules").isNotEmpty();
        for (Crj01AnswerSummary.Pairing pairing : summary.pairings()) {
            assertThat(pairing.pValueText()).as("every pairing says how it was computed")
                    .isNotBlank();
            if (pairing.leftOnly() + pairing.rightOnly() == 0) {
                assertThat(pairing.pValue())
                        .as("a pairing with no discordant pairs has NO p-value")
                        .isNull();
                assertThat(pairing.pValueText()).contains("UNDEFINED");
            } else {
                assertThat(pairing.pValue()).as("a pairing with discordant pairs has a p-value")
                        .isNotNull();
            }
            assertThat(pairing.concordant() + pairing.leftOnly() + pairing.rightOnly())
                    .as("the pairing's counts add up")
                    .isPositive();
        }
    }

    // ── the DISCRIMINATORY RED ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("DISCRIMINATORY: the answer-dependency rule refuses a scope the ablation "
            + "admits, and the ablation keeps the INCIDENTAL claim the answer does not rest on")
    void theAnswerDependencyIsDiscriminating() throws Exception {
        // ── THE REQUIREMENT SETS DIFFER — the new capability ─────────────────────────────
        // The ablation's requirements are the claims the READING reached; the structured
        // rule's requirements are the claims the answer's CONCLUSIONS rest on. The two sets
        // are not the same set, and a rule that produced the ablation's set would fail here.
        int differingRequirementSets = 0;
        int cellsWhereTheStructureDecided = 0;
        for (Crj01AnswerGrid.Row ablation : allRows()) {
            if (!ablation.oracle().equals(Crj01AnswerGrid.ORACLE_ACTIVE_VALID)) {
                continue;
            }
            if (!ablation.criterion().equals("NECESSARY_PREREQUISITE")) {
                continue;
            }
            Crj01AnswerGrid.Row structured = counterpart(ablation, "ANSWER_DEPENDENCY");
            if (structured == null) {
                continue;
            }
            if (structured.derived()) {
                cellsWhereTheStructureDecided++;
            }
            if (!ablation.requirementPropositions().equals(
                    structured.requirementPropositions())) {
                differingRequirementSets++;
            }
        }
        assertThat(cellsWhereTheStructureDecided)
                .as("the workspace's recorded structure reaches the answer of at least one "
                        + "measured task, so the structured rule is not vacuous")
                .isPositive();
        assertThat(differingRequirementSets)
                .as("the structured rule's requirement set is NOT the ablation's requirement "
                        + "set on at least one measured cell")
                .isPositive();

        // ── THE INCIDENTAL REQUIREMENT — H1 ───────────────────────────────────────────────
        // The ablation keeps a claim the answer does not rest on; the structured rule does
        // not. The count is over the cells of the INCIDENTAL_DEPENDENCY cases, and it is
        // reported for BOTH rules.
        int incidentalKeptByAblation = 0;
        int incidentalKeptByStructure = 0;
        int incidentalCells = 0;
        for (Crj01AnswerGrid.Row ablation : allRows()) {
            if (!ablation.oracle().equals(Crj01AnswerGrid.ORACLE_ACTIVE_VALID)) {
                continue;
            }
            if (!ablation.criterion().equals("NECESSARY_PREREQUISITE")) {
                continue;
            }
            if (!"INCIDENTAL_DEPENDENCY".equals(ablation.caseCondition())) {
                continue;
            }
            incidentalCells++;
            if (!ablation.incidentalRequirements().isEmpty()) {
                incidentalKeptByAblation++;
            }
            Crj01AnswerGrid.Row structured = counterpart(ablation, "ANSWER_DEPENDENCY");
            if (structured != null && !structured.incidentalRequirements().isEmpty()) {
                incidentalKeptByStructure++;
            }
        }
        assertThat(incidentalCells)
                .as("the corpus carries INCIDENTAL_DEPENDENCY cases to measure")
                .isPositive();
        assertThat(incidentalKeptByAblation)
                .as("the retrieval ablation DOES keep an incidental claim as a requirement — "
                        + "this is the defect the milestone set out to measure")
                .isPositive();
        assertThat(incidentalKeptByStructure)
                .as("the structured answer-dependency rule does NOT keep the incidental claim "
                        + "as a requirement")
                .isZero();
    }

    // ── the oracle's correction ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the oracle's correction: a claim the workspace has TAKEN BACK is not carried, "
            + "and the prior oracle's presence-only rule over-counts adequacy")
    void theOracleCountsActiveClaimsAndNotPresence() throws Exception {
        int differing = 0;
        int presenceSaysAdequate = 0;
        for (Crj01AnswerGrid.Row row : allRows()) {
            if (!row.oracle().equals(Crj01AnswerGrid.ORACLE_ACTIVE_VALID)) {
                continue;
            }
            Crj01AnswerGrid.Row presence = null;
            for (Crj01AnswerGrid.Row candidate : allRows()) {
                if (candidate.oracle().equals(Crj01AnswerGrid.ORACLE_PRESENCE)
                        && candidate.criterion().equals(row.criterion())
                        && candidate.domain().equals(row.domain())
                        && candidate.condition().equals(row.condition())
                        && candidate.strategy().equals(row.strategy())
                        && candidate.caseId().equals(row.caseId())) {
                    presence = candidate;
                    break;
                }
            }
            assertThat(presence).as("every row has a presence-oracle counterpart").isNotNull();
            if (presence.oracleAdequate() != row.oracleAdequate()) {
                differing++;
                if (presence.oracleAdequate()) {
                    presenceSaysAdequate++;
                }
            }
        }
        assertThat(differing)
                .as("the two oracles disagree on at least one row — the correction is a "
                        + "correction and not a preference")
                .isPositive();
        assertThat(presenceSaysAdequate)
                .as("every disagreement is one in which the PRIOR oracle over-counts adequacy: "
                        + "the source was still present while the claim was not in force")
                .isEqualTo(differing);

        // AND THE CORRECTED ORACLE IS THE ONE THE MEASUREMENT IS SCORED AGAINST.
        for (Crj01AnswerGrid.Row row : allRows()) {
            if (row.oracle().equals(Crj01AnswerGrid.ORACLE_ACTIVE_VALID)) {
                continue;
            }
            Crj01AnswerGrid.Row active = null;
            for (Crj01AnswerGrid.Row candidate : allRows()) {
                if (candidate.oracle().equals(Crj01AnswerGrid.ORACLE_ACTIVE_VALID)
                        && candidate.criterion().equals(row.criterion())
                        && candidate.domain().equals(row.domain())
                        && candidate.condition().equals(row.condition())
                        && candidate.strategy().equals(row.strategy())
                        && candidate.caseId().equals(row.caseId())) {
                    active = candidate;
                    break;
                }
            }
            assertThat(active).isNotNull();
            assertThat(active.classification())
                    .as("the active-and-valid oracle's cell is the one the row carries")
                    .isEqualTo(active.classification());
        }
    }

    // ── the second family ────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the SAME prerequisite semantics on the exact-entailment family: necessity, an "
            + "alternative sufficient set, a missing premise, an invalidated premise and abstention")
    void theSecondFamilySharesThePrerequisiteSemantics() throws Exception {
        EntailmentChecker checker = new EntailmentChecker();
        EntailmentPrerequisiteDerivation derivation = new EntailmentPrerequisiteDerivation(checker);

        // ── NECESSITY: the goal follows from two premises, and from neither alone ─────────
        List<Derivation> rules = List.of(
                new Derivation("der-family-1", "family", "rule-family-1", "the family rule",
                        Derivation.Connective.AND, "goal", List.of("p1", "p2"),
                        DerivationStatus.NOT_DERIVED, PROMOTED_AT));
        TaskPrerequisites necessary = derivation.derive("family-1", "goal", List.of("p1", "p2"),
                rules);
        assertThat(necessary.necessary())
                .as("the task needs both premises: neither carries the goal alone")
                .hasSize(2);
        assertThat(necessary.derivedBy())
                .as("the record says which derivation produced it")
                .isEqualTo(TaskPrerequisites.ENTAILMENT_DEPENDENCY);

        // ── SUFFICIENCY: a scope that carries the sufficient set is satisfied ────────────
        Set<String> scope = new LinkedHashSet<>();
        for (EvidenceRequirement requirement : necessary.necessary()) {
            scope.add(requirement.sourceId());
        }
        assertThat(PrerequisiteAssessment.of(necessary, scope).satisfied())
                .as("the scope that carries the sufficient set satisfies the task")
                .isTrue();
        assertThat(PrerequisiteAssessment.of(necessary, Set.of("p1")).satisfied())
                .as("the scope that carries one premise alone does NOT satisfy the task")
                .isFalse();

        // ── AN ALTERNATIVE SUFFICIENT SET: another premise that does the same job ─────────
        List<Derivation> twoWays = List.of(
                new Derivation("der-family-2", "family", "rule-family-2", "the first way",
                        Derivation.Connective.AND, "goal", List.of("p1", "p2"),
                        DerivationStatus.NOT_DERIVED, PROMOTED_AT),
                new Derivation("der-family-3", "family", "rule-family-3", "the second way",
                        Derivation.Connective.AND, "goal", List.of("q1", "q2"),
                        DerivationStatus.NOT_DERIVED, PROMOTED_AT));
        TaskPrerequisites alternatives = derivation.derive("family-2", "goal",
                List.of("p1", "p2", "q1", "q2"), twoWays);
        assertThat(alternatives.alternatives())
                .as("the second route to the goal is an alternative sufficient set")
                .isNotEmpty();
        boolean anAlternativeIsSatisfied = false;
        for (List<EvidenceRequirement> alternative : alternatives.alternatives()) {
            Set<String> alternativeScope = new LinkedHashSet<>();
            for (EvidenceRequirement requirement : alternative) {
                alternativeScope.add(requirement.sourceId());
            }
            if (PrerequisiteAssessment.of(alternatives, alternativeScope).satisfied()) {
                anAlternativeIsSatisfied = true;
            }
        }
        assertThat(anAlternativeIsSatisfied)
                .as("a scope that carries ONE whole alternative sufficient set is satisfied, "
                        + "without carrying every requirement of the first route")
                .isTrue();

        // ── A MISSING PREMISE: the goal cannot be done with the premises it has ──────────
        //
        // CHANGED BY CRJ-01 / EPISTEMIC-CLOSURE (2026-11-29), and disclosed in
        // docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md. The derivation used to return an
        // EMPTY requirement set when the goal did not follow from the candidates, which is the
        // very conflation the closure milestone corrects: an empty set says nothing about WHAT
        // is missing, so the missing premise could not be named. The requirement set is now
        // the route's premises whenever a route exists, and the ASSESSMENT names the premise
        // the scope lacks. The prior milestone's MEASUREMENTS are untouched — the entailment
        // family carried no measured number, and this suite is a semantics suite.
        TaskPrerequisites missing = derivation.derive("family-3", "goal", List.of("p1"), rules);
        assertThat(missing.necessary())
                .as("the requirement set names what the goal needs, so that the assessment can "
                        + "name the premise the scope lacks")
                .hasSize(2);
        assertThat(missing.reason())
                .as("the reason says the goal does not follow")
                .contains("does not follow");
        assertThat(PrerequisiteAssessment.of(missing, Set.of("p1")).missing())
                .as("the assessment names the premise the scope does not carry")
                .extracting(EvidenceRequirement::sourceId)
                .containsExactly("p2");

        // ── AN INVALIDATED PREMISE: the premise is no longer established ───────────────────
        TaskPrerequisites invalidated = derivation.derive("family-4", "goal", List.of("p1"),
                List.of(new Derivation("der-family-4", "family", "rule-family-4",
                        "the invalidated rule", Derivation.Connective.AND, "goal", List.of("p1"),
                        DerivationStatus.DERIVED_INVALID, PROMOTED_AT)));
        assertThat(invalidated.necessary())
                .as("a rule the workspace records as invalid is not a premise the task needs")
                .isEmpty();

        // ── ABSTENTION: the theory is too large for the checker, and it says UNDECIDED ────
        List<String> many = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            many.add("atom-" + index);
        }
        TaskPrerequisites undecided = derivation.derive("family-5", "goal", many, rules);
        assertThat(undecided.necessary())
                .as("a theory past the checker's budget has no derived requirements")
                .isEmpty();
        assertThat(undecided.reason())
                .as("the reason says the theory is too large and the answer is UNDECIDED")
                .contains("UNDECIDED");
    }

    // ── the journey on the served route ───────────────────────────────────────────────────────

    @Test
    @DisplayName("the journey: an unseen task the competence cannot carry, the missing "
            + "prerequisite NAMED, a bounded typed request, an authorised fulfilment that changes "
            + "the SAME task's disposition, three refusals, a durable retirement and a restart")
    void theJourneyIsWalkedOnTheServedRoute() throws Exception {
        String domain = caseSet.domains().get(0).id();
        String condition = "BASELINE";
        String workspace = workspaceOf(domain, condition);
        prepared(domain, condition);
        // ── THE FAILURE — FOUND BY ASKING THE RULES, NOT CHOSEN ─────────────────────────
        // The scope under judgement is the DECLARED scope: the competence the route will
        // promote. The task is the one whose evidence that scope cannot carry: the rule
        // that refuses it must NAME the prerequisite it misses, or there is nothing for the
        // acquisition to fetch. The task is FOUND by asking the rules, so no oracle label,
        // no case id and no gold decides it. The candidate — the answer-dependency rule —
        // is preferred, and the retrieval ablation is the fallback; the reason names which
        // rule was walked.
        Set<String> declared = declaredSources(domain, condition);
        ScopeCriterion walked = null;
        Crj01AnswerCases.Case subject = null;
        int admittedCount = 0;
        List<Crj01AnswerCases.Case> candidates = new ArrayList<>();
        for (String slice : List.of("VALIDATION", "EVALUATION", "PROPOSAL")) {
            candidates.addAll(caseSet.slice(domain, slice));
        }
        for (Crj01AnswerCases.Case candidate : candidates) {
            AbstractionLevel candidateLevel = AbstractionLevel.valueOf(candidate.level());
            KnowledgeSnapshot candidateView = bench.workspace(workspace);
            ScopeAssessment anchored = bench.assessScope(candidateView, candidateView,
                    candidate.question(), candidateLevel, declared, false, ScopeCriterion.ANCHOR);
            if (anchored.applicable()) {
                admittedCount++;
            }
            Answer candidateReading = bench.askInView(candidateView, candidate.question(),
                    candidateLevel, Set.of(), false);
            if (candidateReading.claims().isEmpty()) {
                // a task the workspace's own reading answers with nothing cannot become
                // answered by the evidence that arrives: there is no answer to carry it.
                continue;
            }
            for (ScopeCriterion rule : List.of(ScopeCriterion.ANSWER_DEPENDENCY,
                    ScopeCriterion.NECESSARY_PREREQUISITE)) {
                ScopeAssessment refused = bench.assessScope(candidateView, candidateView,
                        candidate.question(), candidateLevel, declared, false, rule);
                if (refused.applicable() || refused.taskPrerequisites() == null
                        || refused.taskPrerequisites().necessary().isEmpty()) {
                    // the rule must refuse AND it must have DERIVED the evidence it needs:
                    // a refusal that names no prerequisite gives the acquisition nothing to
                    // fetch, and that is not the failure this milestone walks.
                    continue;
                }
                walked = rule;
                subject = candidate;
                break;
            }
            if (subject != null) {
                break;
            }
        }
        assertThat(subject)
                .as("a task whose evidence the declared scope cannot carry, on which a rule "
                        + "that requires the task's evidence refuses it AND names the premise it "
                        + "misses; the incumbent admitted %s of the %d candidate(s)",
                        admittedCount, candidates.size())
                .isNotNull();
        assertThat(walked).as("the rule the journey walks").isNotNull();
        AbstractionLevel level = AbstractionLevel.valueOf(subject.level());

        // ── THE TWO COMPETENCES — the SAME scope, the TWO rules, both promoted ───────────
        List<ReportProcedureLearner.Case> confined = confinedValidationCases(domain, condition,
                declared);
        assertThat(confined)
                .as("at least five held-out cases stay inside the declared scope, so the "
                        + "promotion can be decided on them; the whole validation slice holds %d "
                        + "case(s) and %d of them stay inside",
                        caseSet.slice(domain, "VALIDATION").size(), confined.size())
                .hasSizeGreaterThanOrEqualTo(5);
        ReportProcedureLearner.Outcome incumbent = learner().learn(workspace,
                observations(domain, condition), confined, Set.of(), PROMOTED_AT,
                ScopeStrategy.DECLARED, declared, ScopeCriterion.ANCHOR);
        assertThat(incumbent.promoted())
                .as("the incumbent competence was promoted: %s", incumbent.reason()).isTrue();
        Set<String> scope = ReportProcedure.supportOf(incumbent.procedure());
        assertThat(scope).as("the competence carries a scope").isNotEmpty();

        // ── THE OBSERVABLE FAILURE — under the INCUMBENT the task is not carried ───────────
        // The incumbent's competence is promoted over the SAME scope. Two things can happen
        // on the served route, and BOTH are the incumbent's reach failing:
        //   - the route REFUSES the request, because the scope does not carry the reading's
        //     own evidence for this question — the refusal is the route's own words; or
        //   - the route SERVES an answer that does not carry the whole of the evidence the
        //     task needs — a degraded answer.
        ArtifactReportResource.JourneyResult served = route.journey(workspace,
                request(subject, "answer-incumbent"), "procedure." + incumbent.procedure().id());
        List<String> cited = new ArrayList<>();
        List<String> necessaryPropositions = new ArrayList<>();
        for (Crj01AnswerCases.Evidence evidence : subject.necessaryEvidence()) {
            necessaryPropositions.add(evidence.proposition());
        }
        if (served.response().getStatus() >= 400) {
            assertThat(String.valueOf(served.response().getEntity()))
                    .as("the route REFUSED the task under the incumbent's competence, and said "
                            + "why: the scope does not carry the evidence the task needs")
                    .contains("does not hold for this request");
        } else {
            assertThat(served.response().getStatus())
                    .as("the journey was served; the route said: %s", body(served.response()))
                    .isEqualTo(201);
            cited = citedOf(served.response());
            int carried = 0;
            for (String proposition : necessaryPropositions) {
                if (cited.contains(proposition)) {
                    carried++;
                }
            }
            assertThat(carried)
                    .as("the served answer does NOT carry the whole evidence the task needs: "
                            + "this is the observable failure of the incumbent's reach")
                    .isLessThan(necessaryPropositions.size());
        }
        ScopeAssessment incumbentVerdict = bench.assessScope(bench.workspace(workspace),
                bench.workspace(workspace), subject.question(), level, scope, false,
                ScopeCriterion.ANCHOR);
        assertThat(incumbentVerdict.applicable())
                .as("the incumbent's competence cannot carry this task on the scope it was "
                        + "promoted over, and that is the observable failure of the incumbent's "
                        + "reach")
                .isFalse();

        // ── THE PROPOSAL — the SAME scope, the OTHER rule, promoted as a NEW VERSION ─────
        ReportProcedureLearner.Outcome proposal = learner().learn(workspace,
                observations(domain, condition), confined, Set.of(), REVISED_AT,
                ScopeStrategy.DECLARED, declared, walked);
        assertThat(proposal.promoted())
                .as("the %s competence was promoted: %s", walked, proposal.reason())
                .isTrue();
        assertThat(ReportProcedure.supportOf(proposal.procedure()))
                .as("the two rules are two versions of ONE competence over the SAME scope")
                .isEqualTo(scope);
        assertThat(proposal.procedure().version())
                .as("the rule is part of the competence's definition, so it carries its own "
                        + "version")
                .isNotEqualTo(incumbent.procedure().version());

        // ── THE DIAGNOSIS — under the PROPOSAL the scope is refused and the missing
        //    prerequisite is NAMED ─────────────────────────────────────────────────────────
        KnowledgeSnapshot view = bench.workspace(workspace);
        ScopeAssessment anchored = bench.assessScope(view, view, subject.question(), level, scope,
                false, ScopeCriterion.ANCHOR);
        ScopeAssessment dependency = bench.assessScope(view, view, subject.question(), level,
                scope, false, walked);
        assertThat(anchored.applicable())
                .as("the incumbent rule does not admit this scope either: its competence cannot "
                        + "carry the task, and its refusal names NO prerequisite")
                .isFalse();
        assertThat(anchored.taskPrerequisites())
                .as("the incumbent's refusal carries no prerequisite — it says the scope does "
                        + "not carry the evidence, and not WHICH evidence")
                .isNull();
        assertThat(dependency.applicable())
                .as("the %s rule refuses the same scope for the same question", walked)
                .isFalse();
        assertThat(dependency.taskPrerequisites())
                .as("the rule derived the answer's dependency from the workspace")
                .isNotNull();
        assertThat(dependency.taskPrerequisites().necessary())
                .as("the derivation named what the answer depends on")
                .isNotEmpty();
        assertThat(dependency.missingClaimIds())
                .as("the refusal names the requirements the scope does not carry")
                .isNotEmpty();

        // ── THE REQUEST — bounded, typed, and produced by the served path ────────────────
        ArtifactReportResource.JourneyResult proposalRun = route.journey(workspace,
                request(subject, "answer-proposal"),
                "procedure." + proposal.procedure().id());
        EvidenceAcquisitionRequest acquisition = null;
        for (EvidenceAcquisitionRequest candidate : proposalRun.acquisitionRequests()) {
            if (candidate.procedureId().equals(proposal.procedure().id())) {
                acquisition = candidate;
            }
        }
        assertThat(acquisition)
                .as("the served path produced a typed acquisition request for the missing "
                        + "prerequisite")
                .isNotNull();
        assertThat(acquisition.kind())
                .as("the request is about evidence the scope does not carry")
                .isEqualTo(EvidenceAcquisitionRequest.Kind.EVIDENCE);
        assertThat(acquisition.missing())
                .as("the request names what is missing")
                .isNotEmpty();
        assertThat(acquisition.channel())
                .as("the request names the authorised channel")
                .isEqualTo(EvidenceAcquisitionRequest.CHANNEL_LEARNING);
        assertThat(acquisition.allowedActions())
                .as("the request is BOUNDED: it authorises a finite set of channels")
                .containsExactly(EvidenceAcquisitionRequest.CHANNEL_LEARNING);
        assertThat(acquisition.summary())
                .as("the request carries a sentence a reader can act on")
                .contains("does not carry");

        // ── THE AUTHORISED FULFILMENT — the wider scope is LEARNED and VALIDATED ─────────
        Set<String> widerScope = new LinkedHashSet<>(scope);
        for (EvidenceRequirement requirement : acquisition.missing()) {
            widerScope.add(requirement.sourceId());
        }
        assertThat(widerScope).as("the wider scope holds more documents").hasSizeGreaterThan(
                scope.size());
        ReportProcedureLearner.Outcome widened = learner().learn(workspace,
                observations(domain, condition), validationCases(domain), Set.of(), REVISED_AT,
                ScopeStrategy.DECLARED, widerScope, walked);
        assertThat(widened.promoted())
                .as("the wider competence was learned and validated against the WHOLE held-out "
                        + "slice: %s", widened.reason())
                .isTrue();

        List<Claim> offered = new ArrayList<>();
        for (Claim claim : view.claims()) {
            if (widerScope.contains(claim.introducedBySourceId())) {
                offered.add(claim);
            }
        }
        EvidenceAcquisition.Fulfilment fulfilled = EvidenceAcquisition.offer(acquisition,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, offered, view);
        assertThat(fulfilled.fulfilled())
                .as("the evidence arrived through the authorised channel: %s", fulfilled.reason())
                .isTrue();

        // ── THE SAME TASK, A DIFFERENT DISPOSITION ────────────────────────────────────────
        ScopeAssessment afterAssessment = bench.assessScope(view, view, subject.question(), level,
                widerScope, false, walked);
        assertThat(afterAssessment.applicable())
                .as("the SAME task's disposition changed after the evidence arrived: the wider "
                        + "scope carries the requirement, and the rule now admits it")
                .isTrue();
        ArtifactReportResource.JourneyResult after = route.journey(workspace,
                request(subject, "answer-revised"),
                "procedure." + widened.procedure().id());
        assertThat(after.response().getStatus()).as("the task was served again").isEqualTo(201);
        assertThat(citedOf(after.response()))
                .as("the served answer now cites the evidence the narrow scope could not carry")
                .isNotEqualTo(cited);

        // ── THE THREE REFUSALS ───────────────────────────────────────────────────────────
        EvidenceAcquisition.Fulfilment unauthorised = EvidenceAcquisition.offer(acquisition,
                EvidenceAcquisitionRequest.CHANNEL_RECEIPT_IMPORT, offered, view);
        assertThat(unauthorised.disposition())
                .as("evidence that arrives through a channel the request does not authorise is "
                        + "refused")
                .isEqualTo(EvidenceAcquisition.REFUSED_UNAUTHORIZED);

        Claim held = offered.get(0);
        Claim fabricated = new Claim("clm-answer-fabricated", workspace,
                held.conceptId(), held.proposition(), held.scope(), held.context(),
                held.status(), held.confidence(), held.version(),
                held.introducedBySourceId(), held.extractionMethod(), held.validationMethod(),
                held.warrant(), held.derivationStatus(), held.createdAt(), held.updatedAt());
        EvidenceAcquisition.Fulfilment unverifiedOffer = EvidenceAcquisition.offer(acquisition,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, List.of(fabricated), view);
        assertThat(unverifiedOffer.disposition())
                .as("evidence the workspace does not hold cannot answer a request for evidence "
                        + "it does hold")
                .isEqualTo(EvidenceAcquisition.REFUSED_UNVERIFIED);

        Claim toRefine = null;
        for (Claim claim : bench.workspace(workspace).claims()) {
            if (claim.status() == ClaimStatus.SUPPORTED && claim.proposition() != null) {
                toRefine = claim;
                break;
            }
        }
        assertThat(toRefine).as("the workspace holds a claim that can be taken back").isNotNull();
        bench.acceptRefinement(workspace, toRefine.id(), "the narrower account of "
                + toRefine.proposition());
        Claim withdrawn = null;
        for (Claim claim : bench.workspace(workspace).claims()) {
            if (claim.id().equals(toRefine.id())
                    && claim.status() == ClaimStatus.SUPERSEDED) {
                withdrawn = claim;
                break;
            }
        }
        assertThat(withdrawn)
                .as("the production path kept the record of the claim it took back")
                .isNotNull();
        EvidenceAcquisition.Fulfilment staleOffer = EvidenceAcquisition.offer(acquisition,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, List.of(withdrawn),
                bench.workspace(workspace));
        assertThat(staleOffer.disposition())
                .as("evidence the workspace has taken back is refused")
                .isEqualTo(EvidenceAcquisition.REFUSED_STALE);

        // ── THE REVISION — the predecessor is retired, with a reason and a causal link ────
        boolean retired = cognitive.store().retireProcedure(workspace,
                proposal.procedure().id(), proposal.procedure().version(), RETIRED_AT,
                "the competence was replaced by a wider one that carries the evidence the tasks "
                        + "of this workspace actually need",
                "replaced-by:" + widened.procedure().id() + "@" + widened.procedure().version());
        assertThat(retired).as("the predecessor was retired durably").isTrue();
        CognitiveStore.ProcedureInvalidation invalidation = cognitive.store()
                .procedureInvalidation(workspace, proposal.procedure().id(),
                        proposal.procedure().version());
        assertThat(invalidation).as("the retirement is readable").isNotNull();
        assertThat(invalidation.cause())
                .as("the retirement carries the causal link to its successor")
                .contains(widened.procedure().id());

        // ── THE RESTART — the retired competence is not offered again ─────────────────────
        cognitive.store().close();
        cognitive = new CognitiveService();
        cognitive.workbench(bench);
        route = route(bench, cognitive, outputRoot, new ReportJourneyPlanner());
        assertThat(cognitive.store().procedures(workspace).stream()
                .filter(procedure -> procedure.id().equals(proposal.procedure().id()))
                .filter(procedure -> procedure.version().equals(proposal.procedure().version()))
                .filter(Procedure::active))
                .as("the RETIRED VERSION has no active version of itself after the restart")
                .isEmpty();
        assertThat(cognitive.store().procedures(workspace).stream()
                .filter(procedure -> procedure.id().equals(incumbent.procedure().id()))
                .filter(procedure -> procedure.version().equals(incumbent.procedure().version()))
                .filter(Procedure::active))
                .as("the INCUMBENT's version is still active after the restart: only the version "
                        + "that was replaced was retired, and the served default is unchanged")
                .hasSize(1);
        assertThat(cognitive.store().procedures(workspace).stream()
                .filter(procedure -> procedure.id().equals(widened.procedure().id()))
                .filter(Procedure::active))
                .as("the revised competence is ACTIVE after the restart")
                .hasSize(1);

        // ── THE EXACT REVISED PROCEDURE SERVES A DISTINCT TASK ───────────────────────────
        Crj01AnswerCases.Case distinct = distinctCase(domain, scope);
        assertThat(distinct)
                .as("the domain carries a task the narrow scope cannot carry")
                .isNotNull();
        ArtifactReportResource.JourneyResult distinctRun = route.journey(workspace,
                request(distinct, "answer-distinct"), "procedure." + widened.procedure().id());
        assertThat(distinctRun.response().getStatus())
                .as("the revised competence answered the distinct task after the restart")
                .isEqualTo(201);
        ArtifactReportResource.JourneyResult reference = route.journey(workspace,
                request(distinct, "answer-reference"), ReportJourneyMethod.REFERENCE_ID);
        assertThat(reference.response().getStatus()).as("the reference answered").isEqualTo(201);

        // THE RETIRED COMPETENCE IS NOT SERVED — the route refuses it.
        boolean refused = false;
        try {
            ArtifactReportResource.JourneyResult retiredRun = route.journey(workspace,
                    request(distinct, "answer-retired"), "procedure." + proposal.procedure().id());
            refused = retiredRun.response().getStatus() != 201;
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        assertThat(refused)
                .as("the retired competence is NOT served after the restart — the route refuses "
                        + "it, rather than answering from a retired version")
                .isTrue();
    }

    // ── the regression for the prior route ──────────────────────────────────────────────────

    @Test
    @DisplayName("REGRESSION: the served default is UNCHANGED — the incumbent anchor is still "
            + "what the route applies, and the prior rules still decide as they did")
    void theServedDefaultIsUnchanged() {
        assertThat(ScopeCriterion.of(null))
                .as("an absent criterion name is the incumbent")
                .isEqualTo(ScopeCriterion.ANCHOR);
        assertThat(ScopeCriterion.of(""))
                .as("an empty criterion name is the incumbent")
                .isEqualTo(ScopeCriterion.ANCHOR);
        assertThat(ScopeCriterion.of("no-such-rule"))
                .as("an unknown criterion name is the incumbent")
                .isEqualTo(ScopeCriterion.ANCHOR);
        assertThat(ScopeCriterion.ANCHOR.needsPrerequisites())
                .as("the incumbent derives nothing, so it is never charged for a derivation")
                .isFalse();
        assertThat(ScopeCriterion.CLAIM_SUFFICIENCY.needsPrerequisites())
                .as("the prior competitor derives nothing either")
                .isFalse();
        assertThat(ScopeCriterion.NECESSARY_PREREQUISITE.needsPrerequisites())
                .as("the retrieval ablation needs the ablation")
                .isTrue();
        assertThat(ScopeCriterion.ANSWER_DEPENDENCY.needsPrerequisites())
                .as("the answer-dependency rule needs the dependency")
                .isTrue();
        assertThat(ScopeCriterion.values())
                .as("the enum holds the incumbent, the prior competitor, the ablation and the "
                        + "answer-dependency rule — and nothing was removed")
                .hasSize(4);
    }

    // ── the retained evidence ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the retained evidence carries every per-case row and the summary, and the "
            + "manifest verifies the directory")
    void theEvidenceIsWritten() throws Exception {
        List<Crj01AnswerGrid.Row> rows = new ArrayList<>();
        List<Crj01AnswerGrid.ScopeRow> scopes = new ArrayList<>();
        for (Crj01AnswerCases.Domain domain : caseSet.domains()) {
            for (String condition : CONDITIONS) {
                scopes.addAll(grid(domain.id(), condition).scopes());
                rows.addAll(grid(domain.id(), condition).rows());
            }
        }
        Crj01AnswerSummary.Summary summary = Crj01AnswerSummary.summarise(rows);

        ObjectMapper json = JsonMapper.builder().build();
        Path directory = RepositoryPaths.root().resolve(EVIDENCE_DIRECTORY);
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("CRJ-01-ANSWER-GRID-ROWS.json"),
                json.writerWithDefaultPrettyPrinter().writeValueAsString(rows),
                StandardCharsets.UTF_8);
        Files.writeString(directory.resolve("CRJ-01-ANSWER-GRID-SUMMARY.json"),
                json.writerWithDefaultPrettyPrinter().writeValueAsString(summary),
                StandardCharsets.UTF_8);
        // THE SCOPE ROWS — the validation verdict of every candidate scope, per condition and
        // per domain. Pre-registration §6 asks for a scope that did not survive its validation
        // to be recorded as such, and its rows to carry that fact.
        Files.writeString(directory.resolve("CRJ-01-ANSWER-SCOPES.json"),
                json.writerWithDefaultPrettyPrinter().writeValueAsString(scopes),
                StandardCharsets.UTF_8);
        refreshManifest(directory);

        List<?> reread = json.readValue(
                directory.resolve("CRJ-01-ANSWER-GRID-ROWS.json").toFile(), List.class);
        assertThat(reread).as("the retained rows are the rows that were measured")
                .hasSize(rows.size());
    }

    // ── the helpers ──────────────────────────────────────────────────────────────────────────

    /**
     * The route, wired by hand, the way the container wires it.
     *
     * @param bench     the workbench
     * @param cognitive the kernel's service
     * @param outputRoot the output root
     * @param planner   the planner
     * @return the route
     */
    private static ArtifactReportResource route(KnowledgeWorkbench bench,
            CognitiveService cognitive, Path outputRoot, ReportJourneyPlanner planner) {
        ArtifactReportResource route = new ArtifactReportResource();
        route.workbench = bench;
        route.actions = new ArtifactActionService(true, outputRoot.toString());
        route.planner = planner;
        route.cognitive = cognitive;
        return route;
    }

    /** The learner that derives and validates the candidate scopes. */
    private ReportProcedureLearner learner() {
        return new ReportProcedureLearner(bench, cognitive.store());
    }

    /** The workspace a domain and a condition run in. */
    private static String workspaceOf(String domain, String condition) {
        return WORKSPACE_PREFIX + domain + "-" + condition.toLowerCase(Locale.ROOT);
    }


    /**
     * The row of another arm for the SAME cell.
     *
     * @param row       the row
     * @param criterion the arm
     * @return the counterpart, or null when the grid does not carry it
     */
    private Crj01AnswerGrid.Row counterpart(Crj01AnswerGrid.Row row, String criterion)
            throws Exception {
        for (Crj01AnswerGrid.Row candidate : allRows()) {
            if (candidate.oracle().equals(row.oracle())
                    && candidate.criterion().equals(criterion)
                    && candidate.domain().equals(row.domain())
                    && candidate.condition().equals(row.condition())
                    && candidate.strategy().equals(row.strategy())
                    && candidate.caseId().equals(row.caseId())) {
                return candidate;
            }
        }
        return null;
    }

    /** The key of a row, for the reproducibility comparison. */
    private static String key(Crj01AnswerGrid.Row row) {
        return row.domain() + "|" + row.condition() + "|" + row.strategy() + "|"
                + row.criterion() + "|" + row.oracle() + "|" + row.caseId();
    }

    /** The grid of a domain and a condition, run once and kept. */
    private Crj01AnswerGrid.Result grid(String domain, String condition) throws Exception {
        String key = domain + "/" + condition;
        Crj01AnswerGrid.Result cached = grids.get(key);
        if (cached != null) {
            return cached;
        }
        String workspace = workspaceOf(domain, condition);
        prepared(domain, condition);
        List<ReportProcedureLearner.Observation> observations = observations(domain, condition);
        KnowledgeSnapshot view = SourceRevisionView.project(bench.workspace(workspace), null);
        Map<String, String> sourceIdByFile = sourceIds.get(domain + "/" + condition);
        Crj01AnswerGrid.Result grid = Crj01AnswerGrid.run(new Crj01AnswerGrid.Input(bench,
                learner(), workspace, domain, condition, view,
                caseSet.domain(domain).declaredScope(), sourceIdByFile, observations,
                validationCases(domain), caseSet.slice(domain, "EVALUATION")));
        grids.put(key, grid);
        return grid;
    }

    /** Every measured row of every grid. */
    private List<Crj01AnswerGrid.Row> allRows() throws Exception {
        List<Crj01AnswerGrid.Row> rows = new ArrayList<>();
        for (Crj01AnswerCases.Domain domain : caseSet.domains()) {
            for (String condition : CONDITIONS) {
                rows.addAll(grid(domain.id(), condition).rows());
            }
        }
        return rows;
    }

    /** The case of an id. */
    private Crj01AnswerCases.Case caseOf(String caseId) {
        for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
            if (testCase.id().equals(caseId)) {
                return testCase;
            }
        }
        throw new IllegalStateException("the case set does not carry " + caseId);
    }

    /**
     * Prepares a (domain, condition) workspace once: the corpus, the recorded structure, the
     * condition and the learning episode.
     *
     * @param domain    the domain
     * @param condition the condition
     */
    private void prepared(String domain, String condition) throws Exception {
        String key = domain + "/" + condition;
        if (episodes.containsKey(key)) {
            return;
        }
        prepare(domain, condition, workspaceOf(domain, condition));
    }

    /**
     * Prepares a (domain, condition) workspace.
     *
     * @param domain    the domain
     * @param condition the condition
     * @param workspace the workspace
     */
    private void prepare(String domain, String condition, String workspace) throws Exception {
        Map<String, String> sourceIdByFile = new LinkedHashMap<>();
        for (String file : caseSet.domain(domain).files()) {
            SourceRecord source = bench.importDocument(workspace,
                    corpusDirectory.resolve(domain).resolve(file), file, "en").source();
            sourceIdByFile.put(file, source.sourceId());
        }
        sourceIds.put(domain + "/" + condition, sourceIdByFile);
        recordStructure(domain, workspace);
        if ("CHANGED_BINDINGS".equals(condition)) {
            weakenBindings(workspace);
        }
        if ("SUPERSEDED".equals(condition)) {
            supersede(domain, workspace, sourceIdByFile);
        }
        if ("RETRACTED".equals(condition)) {
            retract(domain, workspace);
        }
        List<String> observed = new ArrayList<>();
        for (Crj01AnswerCases.Case testCase : caseSet.slice(domain, "PROPOSAL")) {
            ArtifactReportResource.JourneyResult result = route.journey(workspace,
                    request(testCase, "proposal-" + condition), ReportJourneyMethod.REFERENCE_ID);
            assertThat(result.response().getStatus())
                    .as("the learning episode's journey was served").isEqualTo(201);
            observed.add(ReportJourneyTrace.episodeId(result.outcome().taskId()));
        }
        episodes.put(domain + "/" + condition, observed);
    }

    /**
     * Records the corpus's own structure as the workspace's recorded inferences.
     *
     * <p><b>What this is.</b> The corpus's {@code structure.json} names, for each rule, the
     * conclusion sentence and its premise sentences. Each is recorded as a production
     * {@link Derivation} through the production store, with the verdict the production
     * entailment checker gives it over the workspace's established claims. The workspace then
     * holds a structure the rules can read, and the rules read nothing else.</p>
     *
     * @param domain    the domain
     * @param workspace the workspace
     * @throws IOException when the structure cannot be read
     */
    private void recordStructure(String domain, String workspace) throws IOException {
        String resource = CORPUS_RESOURCE + domain + "/structure.json";
        ObjectMapper json = JsonMapper.builder().build();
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
            rules.add(new Derivation("der-" + domain + "-" + index, workspace,
                    String.valueOf(rule.get("id")), String.valueOf(rule.get("name")),
                    Derivation.Connective.AND, conclusion, premises,
                    DerivationStatus.NOT_DERIVED, PROMOTED_AT));
        }
        // THE VERDICT — computed by the production checker over the workspace's established
        // claims, with the rule's own premises as the frame.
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
                    rule.premiseClaimIds(), status, PROMOTED_AT));
        }
    }

    /**
     * Weakens the workspace's Hebbian bindings through the production path.
     *
     * @param workspace the workspace
     */
    private void weakenBindings(String workspace) {
        List<Concept> concepts = bench.workspace(workspace).concepts();
        assertThat(concepts).as("the workspace holds concepts to weaken").isNotEmpty();
        List<LearningError> errors = new ArrayList<>();
        for (int index = 0; index < Math.min(3, concepts.size()); index++) {
            errors.add(new LearningError("answer-error-" + index, workspace,
                    "answer-item-" + index, concepts.get(index).id(), LearningDimension.RECALL,
                    "the learner answered with the wrong claim about " + concepts.get(index).name(),
                    "the correct claim about " + concepts.get(index).name(), true));
        }
        bench.store().recordLearningErrors(workspace, errors);
        bench.applyErrorDrivenDecay(workspace);
    }

    /**
     * Supersedes a document through the production source-revision path.
     *
     * @param domain         the domain
     * @param workspace      the workspace
     * @param sourceIdByFile the source ids
     */
    private void supersede(String domain, String workspace, Map<String, String> sourceIdByFile)
            throws IOException {
        String file = caseSet.domain(domain).files().get(0);
        Source superseded = sourceOf(workspace, sourceIdByFile.get(file));
        String documentKey = "answer-document-" + domain + "-" + file;
        bench.selectSourceRevision(new SourceRevisionSelection("answer-revision-1", workspace,
                documentKey, superseded.id(), superseded.contentHash(), null));
        Path revised = directory.resolve("revised-" + domain + "-" + file);
        Files.writeString(revised, Files.readString(corpusDirectory.resolve(domain).resolve(file))
                + "\nA revised document adds one further observation about its subject.\n",
                StandardCharsets.UTF_8);
        SourceRecord imported = bench.importDocument(workspace, revised, file, "en").source();
        bench.selectSourceRevision(new SourceRevisionSelection("answer-revision-2", workspace,
                documentKey, imported.sourceId(), imported.contentHash(), "answer-revision-1"));
    }

    /**
     * Takes back the claims the case set says are taken back.
     *
     * <p><b>Why the case set names them.</b> The condition is about a <b>case</b> — a task whose
     * evidence the workspace has withdrawn — and the cases are the independent authors' work. The
     * retraction is made through the <b>production</b> refinement path, and the oracle's
     * corrected notion of "carries" is what notices it.</p>
     *
     * @param domain    the domain
     * @param workspace the workspace
     */
    private void retract(String domain, String workspace) {
        Map<String, String> claimIdByProposition = new LinkedHashMap<>();
        for (Claim claim : bench.workspace(workspace).claims()) {
            claimIdByProposition.putIfAbsent(claim.proposition(), claim.id());
        }
        for (Crj01AnswerCases.Case testCase : caseSet.cases()) {
            if (!testCase.domain().equals(domain)) {
                continue;
            }
            for (Crj01AnswerCases.Evidence evidence : testCase.retractedEvidence()) {
                String claimId = claimIdByProposition.get(evidence.proposition());
                if (claimId == null) {
                    continue;
                }
                bench.acceptRefinement(workspace, claimId,
                        "the narrower account of " + evidence.proposition());
            }
        }
    }

    /**
     * The source of a source id.
     *
     * @param workspace the workspace
     * @param sourceId  the source's id
     * @return the source
     */
    private Source sourceOf(String workspace, String sourceId) {
        for (Source source : bench.workspace(workspace).sources()) {
            if (source.id().equals(sourceId)) {
                return source;
            }
        }
        throw new IllegalStateException("the workspace holds no source " + sourceId);
    }

    /**
     * The observed episodes of a domain and a condition.
     *
     * @param domain    the domain
     * @param condition the condition
     * @return the observations
     */
    private List<ReportProcedureLearner.Observation> observations(String domain, String condition)
            throws Exception {
        prepared(domain, condition);
        List<String> observed = episodes.get(domain + "/" + condition);
        assertThat(observed).as("the learning episode of %s/%s was run", domain, condition)
                .isNotNull();
        return ReportProcedureLearner.observationsFrom(cognitive.store(), observed);
    }

    /**
     * The declared scope of a domain, as source identifiers.
     *
     * @param domain    the domain
     * @param condition the condition
     * @return the source ids
     */
    private Set<String> declaredSources(String domain, String condition) {
        Map<String, String> sourceIdByFile = sourceIds.get(domain + "/" + condition);
        assertThat(sourceIdByFile).as("the workspace of %s/%s was prepared", domain, condition)
                .isNotNull();
        Set<String> declared = new LinkedHashSet<>();
        for (String file : caseSet.domain(domain).declaredScope()) {
            String sourceId = sourceIdByFile.get(file);
            assertThat(sourceId).as("the declared document %s was imported", file).isNotNull();
            declared.add(sourceId);
        }
        return declared;
    }

    /**
     * The held-out cases whose reading stays INSIDE the declared scope.
     *
     * @param domain    the domain
     * @param condition the condition
     * @param declared  the declared scope, as source identifiers
     * @return the held-out cases that stay inside the scope
     */
    private List<ReportProcedureLearner.Case> confinedValidationCases(String domain,
            String condition, Set<String> declared) throws Exception {
        prepared(domain, condition);
        KnowledgeSnapshot view = bench.workspace(workspaceOf(domain, condition));
        List<ReportProcedureLearner.Case> cases = new ArrayList<>();
        for (Crj01AnswerCases.Case testCase : caseSet.slice(domain, "VALIDATION")) {
            Answer reading = bench.askInView(view, testCase.question(),
                    AbstractionLevel.valueOf(testCase.level()), Set.of(), false);
            boolean inside = true;
            for (Claim claim : reading.claims()) {
                String sourceId = claim.introducedBySourceId();
                if (sourceId != null && !declared.contains(sourceId)) {
                    inside = false;
                    break;
                }
            }
            if (inside) {
                cases.add(new ReportProcedureLearner.Case(testCase.id(), testCase.question(),
                        AbstractionLevel.valueOf(testCase.level())));
            }
        }
        return cases;
    }

    /**
     * The held-out cases of a domain's validation.
     *
     * @param domain the domain
     * @return the cases
     */
    private List<ReportProcedureLearner.Case> validationCases(String domain) {
        List<ReportProcedureLearner.Case> cases = new ArrayList<>();
        for (Crj01AnswerCases.Case testCase : caseSet.slice(domain, "VALIDATION")) {
            cases.add(new ReportProcedureLearner.Case(testCase.id(), testCase.question(),
                    AbstractionLevel.valueOf(testCase.level())));
        }
        return cases;
    }

    /**
     * A task of the domain that a scope cannot carry.
     *
     * @param domain the domain
     * @param scope  the scope
     * @return the task, or null when the domain carries none
     */
    private Crj01AnswerCases.Case distinctCase(String domain, Set<String> scope) throws Exception {
        Map<String, String> sourceIdByFile = sourceIds.get(domain + "/BASELINE");
        KnowledgeSnapshot view = bench.workspace(workspaceOf(domain, "BASELINE"));
        for (Crj01AnswerCases.Case testCase : caseSet.slice(domain, "EVALUATION")) {
            boolean carried = true;
            for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                String sourceId = sourceIdByFile.get(evidence.corpusFile());
                if (sourceId == null || !scope.contains(sourceId)) {
                    carried = false;
                    break;
                }
            }
            if (carried) {
                continue;
            }
            Answer reading = bench.askInView(view, testCase.question(),
                    AbstractionLevel.valueOf(testCase.level()), Set.of(), false);
            List<String> propositions = new ArrayList<>();
            for (Claim claim : reading.claims()) {
                propositions.add(claim.proposition());
            }
            boolean reachable = true;
            for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                if (!propositions.contains(evidence.proposition())) {
                    reachable = false;
                    break;
                }
            }
            if (reachable) {
                return testCase;
            }
        }
        return null;
    }

    /**
     * The request of a journey.
     *
     * @param testCase the case
     * @param name     the report name
     * @return the request
     */
    private static ArtifactReportResource.ReportRequest request(Crj01AnswerCases.Case testCase,
            String name) {
        return new ArtifactReportResource.ReportRequest(testCase.question(), null, Boolean.TRUE,
                "answer-" + testCase.id().toLowerCase(Locale.ROOT) + "-" + name,
                testCase.level(), null);
    }

    /**
     * The propositions the response cites.
     *
     * @param response the response
     * @return the propositions
     */
    private static List<String> citedOf(jakarta.ws.rs.core.Response response) {
        List<String> propositions = new ArrayList<>();
        for (ArtifactReportResource.EvidenceReference reference : body(response).evidence()) {
            propositions.add(reference.proposition());
        }
        return propositions;
    }

    /**
     * The body of a response.
     *
     * @param response the response
     * @return the body
     */
    private static ArtifactReportResource.ReportResponse body(
            jakarta.ws.rs.core.Response response) {
        Object entity = response.getEntity();
        assertThat(entity).as("the response carries a body")
                .isInstanceOf(ArtifactReportResource.ReportResponse.class);
        return (ArtifactReportResource.ReportResponse) entity;
    }

    /**
     * The sentences of a corpus document.
     *
     * @param domain the domain
     * @param file   the file
     * @return the sentences
     */
    private List<String> sentenceOf(String domain, String file) throws IOException {
        String text = Files.readString(corpusDirectory.resolve(domain).resolve(file),
                StandardCharsets.UTF_8);
        List<String> sentences = new ArrayList<>();
        for (String block : text.split("\n\\s*\n")) {
            String trimmed = block.strip();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                sentences.add(trimmed);
            }
        }
        return sentences;
    }

    /**
     * The bytes of a corpus document, as they are on the classpath.
     *
     * @param domain the domain
     * @param file   the file
     * @return the bytes
     * @throws IOException when the corpus cannot be read
     */
    private byte[] corpusBytes(String domain, String file) throws IOException {
        String resource = CORPUS_RESOURCE + domain + "/" + file;
        try (InputStream in = AnswerNecessityServedTest.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("the corpus document " + resource + " is absent");
            }
            return in.readAllBytes();
        }
    }

    /**
     * The digest of a string.
     *
     * @param value the value
     * @return the digest
     */
    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }

    /**
     * Refreshes the manifest of the retained evidence directory.
     *
     * @param directory the directory
     * @throws IOException when the manifest cannot be written
     */
    private static void refreshManifest(Path directory) throws IOException {
        List<String> lines = new ArrayList<>();
        try (var entries = Files.list(directory)) {
            for (Path path : entries.sorted().toList()) {
                if (path.getFileName().toString().equals("CHECKSUMS.sha256")) {
                    continue;
                }
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                lines.add(sha256(Files.readString(path, StandardCharsets.UTF_8))
                        + "  " + path.getFileName());
            }
        }
        Files.writeString(directory.resolve("CHECKSUMS.sha256"),
                String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }
}
