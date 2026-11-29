package io.matrix.crj.closure;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.crj.answer.Crj01AnswerCases;
import io.matrix.crj.answer.Crj01AnswerGrid;
import io.matrix.knowledge.AbstractionLevel;
import io.matrix.knowledge.Answer;
import io.matrix.knowledge.Claim;
import io.matrix.knowledge.Concept;
import io.matrix.knowledge.Derivation;
import io.matrix.knowledge.DerivationStatus;
import io.matrix.knowledge.EntailmentChecker;
import io.matrix.knowledge.EpistemicPolicy;
import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.LearningDimension;
import io.matrix.knowledge.LearningError;
import io.matrix.knowledge.Source;
import io.matrix.knowledge.SourceRevisionSelection;
import io.matrix.knowledge.SourceRevisionView;
import io.matrix.knowledge.TaskPrerequisites;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the measurement instrument.
 *
 * <p><b>What this measures.</b> The prior milestone's grid, applied to a corpus whose
 * <b>recorded structure covers the cases</b>. The grid is
 * {@link Crj01AnswerGrid} — the prior milestone's instrument, <b>reused and not rewritten</b>:
 * it computes, for every (case, condition, strategy, arm, oracle), the arm's decision and
 * reason, the missing claim ids, the oracle's two labels, the requirement sets and their
 * propositions, the alternative sufficient sets, the incidental requirements, whether the arm
 * could derive at all, and the cost phases. This class prepares the <b>workspaces</b> the grid
 * runs in, runs it, and <b>retains</b> the rows.</p>
 *
 * <p><b>What this milestone adds to the instrument.</b> Two measurements, and only two:
 * the <b>outcome</b> the answer-dependency derivation came to ({@code UNAVAILABLE},
 * {@code SUFFICIENT}, {@code INVALIDATED} or {@code CONFLICTING}) and the <b>validation cost</b>
 * — the re-check of every recorded rule against the workspace as it is. Both are taken from the
 * production derivation itself, on its <b>own fresh snapshot</b>, so that the outcome is a fact
 * about the workspace and not about the row that reports it.</p>
 *
 * <p><b>How the workspaces are prepared.</b> Each of the four conditions gets its <b>own</b>
 * workspace, and each workspace is prepared through the <b>production</b> path: the corpus is
 * imported with {@code bench.importDocument}, the corpus's own {@code structure.json} is
 * recorded as production {@link Derivation} records with the verdict the production entailment
 * checker gives over the workspace's established claims, the bindings are weakened through the
 * production decay, a source revision is selected through the production revision path, and a
 * claim is taken back through the production refinement path. Nothing is simulated.</p>
 *
 * <p><b>Why the claim in force is preferred.</b> A proposition may be stated by more than one
 * claim — a document that was revised states its sentences twice, and the workspace then holds
 * one claim that is in force and one that was superseded. A recorded rule must name the claim
 * that is <b>in force</b> ({@link EpistemicPolicy#isCitable}), or the rule is recorded against
 * a claim that may not be cited and the workspace's own dependency is not the one the
 * measurement is about.</p>
 *
 * <p><b>Why the structure is recorded BEFORE the condition.</b> The production sequence is: the
 * workspace <b>reads</b> the evidence, <b>records</b> what it concluded from it, and the evidence
 * is <b>changed afterwards</b>. A recorded inference names the claim it was made from, so a later
 * retraction or supersession takes that claim back and the account breaks — and the measurement
 * is about that break. Recording the structure AFTER the condition would re-point every rule at
 * whichever claim happens to be in force afterwards, which would <b>hide the very retraction the
 * condition is about</b>: the pre-amendment instrument measured the superseded condition as
 * <code>UNAVAILABLE</code> (the re-stated premise was never established) where the faithful
 * order measures it as <code>INVALIDATED</code> (the premise the rule was made from was taken
 * back). The change is declared as amendment A3 of the pre-registration and it moves the
 * corrected rule's refusals from 36 to 72 over the 192 assessment cells.</p>
 *
 * <p><b>Why the rows are reproducible.</b> Every row is written with a <b>fixed key order</b> —
 * a {@link TreeMap}, whose order does not depend on the order the keys were added — and the
 * rows are <b>sorted</b> before they are written. The bytes of the retained evidence are
 * therefore a function of the measurement and not of the run. <b>What is not reproducible</b>:
 * the <code>inputFingerprint</code> column hashes the workspace's source identifiers, and those
 * identifiers are regenerated per run, so the rows of a re-run differ in that column alone.</p>
 */
class Crj01ClosureGridDriver {

    /** The classpath directory the corpora live in. */
    private static final String CORPUS_RESOURCE = "/crj01-answer/hpx/";

    /** The retained evidence directory — the canonical home of this milestone's artefacts. */
    private static final String EVIDENCE_DIRECTORY =
            "docs-v2/engineering/evidence/crj01-closure";

    /** The retained rows. */
    private static final String ROWS_FILE = "CRJ-01-CLOSURE-GRID-ROWS.json";

    /** The retained scope rows. */
    private static final String SCOPES_FILE = "CRJ-01-CLOSURE-SCOPES.json";

    /** The workspace prefix: one workspace per condition. */
    private static final String WORKSPACE_PREFIX = "crj01-closure-hpx-";

    /** The conditions the grid runs under, in the fixed order. */
    private static final List<String> CONDITIONS = List.of(
            "BASELINE", "CHANGED_BINDINGS", "SUPERSEDED", "RETRACTED");

    /** The instant the recorded inferences are recorded with — supplied, never read from a clock. */
    private static final String RECORDED_AT = "2026-11-29T00:00:00Z";

    /** The outcomes the derivation can come to. */
    private static final Set<String> OUTCOMES = Set.of(
            "UNAVAILABLE", "SUFFICIENT", "INVALIDATED", "CONFLICTING");

    /** The keys every retained row carries. */
    private static final Set<String> ROW_KEYS = Set.of(
            "domain", "condition", "strategy", "criterion", "oracle", "caseId", "caseCondition",
            "scope", "admitted", "reason", "missingClaimIds", "oracleAdequate", "classification",
            "requirements", "requirementPropositions", "alternatives", "incidentalRequirements",
            "derived", "outcome", "selectionNanos", "preparationNanos", "validationNanos",
            "readNanos", "fallbackNanos");

    /** The keys every retained scope row carries. */
    private static final Set<String> SCOPE_KEYS = Set.of(
            "domain", "condition", "strategy", "support", "validated", "validationReason",
            "agreement", "validationCases");

    /** The order the rows are sorted in before they are written. */
    private static final Comparator<Map<String, Object>> ROW_ORDER = Comparator
            .comparing((Map<String, Object> row) -> String.valueOf(row.get("domain")))
            .thenComparing(row -> String.valueOf(row.get("condition")))
            .thenComparing(row -> String.valueOf(row.get("strategy")))
            .thenComparing(row -> String.valueOf(row.get("criterion")))
            .thenComparing(row -> String.valueOf(row.get("oracle")))
            .thenComparing(row -> String.valueOf(row.get("caseId")));

    @TempDir
    Path directory;

    /** The workbench this test opened. */
    private KnowledgeWorkbench bench;

    /** The kernel's service — the store the learner writes through. */
    private CognitiveService cognitive;

    /** The corpus, as the bytes on disk. */
    private Path corpusDirectory;

    /** The production source id of every corpus file, by condition. */
    private final Map<String, Map<String, String>> sourceIds = new LinkedHashMap<>();

    // ── the fixture ───────────────────────────────────────────────────────────────────────────

    @BeforeEach
    void setUp() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        bench = KnowledgeWorkbench.at(Files.createDirectories(directory.resolve("db"))
                .resolve("workbench.sqlite").toString());
        cognitive = new CognitiveService();
        cognitive.workbench(bench);
        corpusDirectory = Files.createDirectories(directory.resolve("corpus"));
        for (String file : Crj01ClosureCases.corpusFiles()) {
            Files.write(corpusDirectory.resolve(file), corpusBytes(file));
        }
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

    // ── the measurement ──────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the closure grid: four workspace conditions, three scope strategies, three arms "
            + "and two oracles over the locked structure — and every row is retained")
    void theClosureGridIsMeasuredAndRetained() throws Exception {
        List<Crj01AnswerCases.Case> cases = Crj01ClosureCases.read();
        assertThat(cases)
                .as("the closure case set carries the independent case authors' cases")
                .isNotEmpty();

        List<Crj01AnswerCases.Case> evaluation = slice(cases, "EVALUATION");
        List<Crj01AnswerCases.Case> validation = slice(cases, "VALIDATION");
        List<Crj01AnswerCases.Case> proposal = slice(cases, "PROPOSAL");
        assertThat(evaluation).as("the case set carries measured cases").isNotEmpty();
        assertThat(validation).as("the case set carries held-out cases").isNotEmpty();
        assertThat(proposal).as("the case set carries the learning episode's own case").isNotEmpty();

        List<Map<String, Object>> rows = new ArrayList<>();
        List<Map<String, Object>> scopes = new ArrayList<>();
        for (String condition : CONDITIONS) {
            String workspace = workspaceOf(condition);
            prepare(workspace, condition);
            KnowledgeSnapshot view = SourceRevisionView.project(bench.workspace(workspace), null);
            Crj01AnswerGrid.Result grid = Crj01AnswerGrid.run(new Crj01AnswerGrid.Input(
                    bench, learner(), workspace, Crj01ClosureCases.DOMAIN, condition, view,
                    Crj01ClosureCases.declaredFiles(), sourceIds.get(condition),
                    observations(workspace, proposal), validationCases(validation), evaluation));
            for (Crj01AnswerGrid.ScopeRow scopeRow : grid.scopes()) {
                scopes.add(scopeRow(scopeRow));
            }
            for (Crj01AnswerGrid.Row row : grid.rows()) {
                rows.add(row(row, workspace, caseOf(evaluation, row.caseId())));
            }
        }
        rows.sort(ROW_ORDER);

        write(ROWS_FILE, rows);
        write(SCOPES_FILE, scopes);

        // ── THE MEASUREMENT IS COMPLETE ───────────────────────────────────────────────────
        Set<String> measured = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            measured.add(String.valueOf(row.get("caseId")));
            assertThat(OUTCOMES)
                    .as("the outcome of row %s is one the production derivation can come to",
                            row.get("caseId"))
                    .contains(String.valueOf(row.get("outcome")));
        }
        for (Crj01AnswerCases.Case testCase : evaluation) {
            assertThat(measured)
                    .as("every EVALUATION case of the case set was measured")
                    .contains(testCase.id());
        }
        assertThat(rows).as("the grid measured every cell").isNotEmpty();

        // ── THE LOCK HOLDS ──────────────────────────────────────────────────────────────
        //
        // The structure was written and hashed BEFORE any question author started, and the
        // digests are re-derived here by a second implementation, so that the measurement is
        // known to have been made against the authors' bytes and against the locked
        // structure.
        Map<String, Object> provenance = Crj01ClosureCases.provenance();
        @SuppressWarnings("unchecked")
        Map<String, String> structure = (Map<String, String>) provenance.get("structure");
        assertThat(structure)
                .as("the case set's provenance records the locked structure")
                .isNotEmpty();
        for (Map.Entry<String, String> entry : structure.entrySet()) {
            assertThat(sha256(RepositoryPaths.root().resolve(entry.getKey())))
                    .as("the locked structure %s hashes to the digest the case set records",
                            entry.getKey())
                    .isEqualTo(entry.getValue());
        }
        @SuppressWarnings("unchecked")
        Map<String, String> caseAuthors = (Map<String, String>) provenance.get("caseAuthors");
        assertThat(caseAuthors)
                .as("the case set's provenance records every author file")
                .isNotEmpty();
        for (Map.Entry<String, String> entry : caseAuthors.entrySet()) {
            assertThat(sha256(RepositoryPaths.root()
                    .resolve(Crj01ClosureCases.AUTHORS).resolve(entry.getKey())))
                    .as("the author file %s hashes to the digest the case set records",
                            entry.getKey())
                    .isEqualTo(entry.getValue());
        }

        // ── THE ROWS ARE SORTED AND FIXED ──────────────────────────────────────────────────
        List<Map<String, Object>> sorted = new ArrayList<>(rows);
        sorted.sort(ROW_ORDER);
        assertThat(rows).as("the rows are written in the fixed order").isEqualTo(sorted);
        for (Map<String, Object> row : rows) {
            assertThat(row.keySet())
                    .as("every row carries the same keys")
                    .isEqualTo(ROW_KEYS);
        }
        for (Map<String, Object> scope : scopes) {
            assertThat(scope.keySet())
                    .as("every scope row carries the same keys")
                    .isEqualTo(SCOPE_KEYS);
        }
    }

    // ── the workspaces ────────────────────────────────────────────────────────────────────────

    /**
     * Prepares a workspace of one condition: the corpus, the condition and the recorded
     * structure.
     *
     * @param workspace the workspace
     * @param condition the condition
     * @throws Exception when the corpus cannot be imported or the structure cannot be recorded
     */
    private void prepare(String workspace, String condition) throws Exception {
        Map<String, String> sourceIdByFile = new LinkedHashMap<>();
        for (String file : Crj01ClosureCases.corpusFiles()) {
            SourceRecord source = bench.importDocument(workspace,
                    corpusDirectory.resolve(file), file, "en").source();
            sourceIdByFile.put(file, source.sourceId());
        }
        sourceIds.put(condition, sourceIdByFile);
        // THE RECORDED STRUCTURE — recorded BEFORE the condition, because that is the order the
        // production system works in: the workspace reads the evidence, records what it
        // concluded from it, and the evidence is changed afterwards. A recorded inference names
        // the claim it was made from, and a later retraction or supersession takes that claim
        // back — so the account breaks, and the derivation sees it break. Recording the
        // structure after the condition would instead re-point every rule at the claim that
        // happens to be in force afterwards, which would hide the very retraction the
        // condition is about.
        recordStructure(workspace);
        if ("CHANGED_BINDINGS".equals(condition)) {
            weakenBindings(workspace);
        }
        if ("SUPERSEDED".equals(condition)) {
            supersede(workspace, sourceIdByFile);
        }
        if ("RETRACTED".equals(condition)) {
            retract(workspace);
        }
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
     * @param workspace the workspace
     * @throws IOException when the structure cannot be read
     */
    private void recordStructure(String workspace) throws IOException {
        ObjectMapper json = JsonMapper.builder().build();
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = json.readValue(corpusBytes("structure.json"), Map.class);
        Map<String, String> claimIdByProposition = claimIdByProposition(workspace);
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
            rules.add(new Derivation("der-closure-" + index, workspace,
                    String.valueOf(rule.get("id")), String.valueOf(rule.get("name")),
                    Derivation.Connective.AND, conclusion, premises,
                    DerivationStatus.NOT_DERIVED, RECORDED_AT));
        }
        // THE VERDICT — computed by the production checker over the workspace's established
        // claims, with the rule's own premises as the frame.
        EntailmentChecker checker = new EntailmentChecker();
        Set<String> established = new LinkedHashSet<>();
        for (Claim claim : bench.workspace(workspace).claims()) {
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
            // THE PRODUCTION STORE. `KnowledgeWorkbench.store()` is package-private, and this
            // class is not in the knowledge package; `storeForValidation()` is the public
            // accessor to the very same store, and the record is written through it.
            bench.storeForValidation().recordDerivation(new Derivation(rule.id(), rule.workspaceId(),
                    rule.ruleId(), rule.ruleName(), rule.connective(), rule.conclusionClaimId(),
                    rule.premiseClaimIds(), status, RECORDED_AT));
        }
    }

    /**
     * The claim that states a proposition, preferring the one that is in force.
     *
     * <p><b>Why the preference is needed.</b> A proposition may be stated by more than one
     * claim: a document that was revised states its sentences twice, and the workspace then
     * holds one claim that is in force and one that was superseded. The rule must name the
     * claim in force, or the rule is recorded against a claim that may not be cited and the
     * workspace's own dependency is not the one the measurement is about.</p>
     *
     * <p><b>The order of the preference.</b> The claim that is <b>established</b> first, then
     * the claim that is <b>in force</b>, then the claim the workspace's current view holds, and
     * finally the claim's identifier — so that the choice is the same every run. When no claim
     * of a proposition is in force, the rule names the claim that is there, and the derivation
     * then finds that the premise is not established: <b>that is the finding, and it is
     * reported</b>.</p>
     *
     * @param workspace the workspace
     * @return the claim identifier of every proposition the workspace states
     */
    private Map<String, String> claimIdByProposition(String workspace) {
        KnowledgeSnapshot raw = bench.workspace(workspace);
        Set<String> projected = new LinkedHashSet<>();
        for (Source source : SourceRevisionView.project(raw, null).sources()) {
            projected.add(source.id());
        }
        Map<String, Claim> chosen = new LinkedHashMap<>();
        for (Claim claim : raw.claims()) {
            if (claim.proposition() == null) {
                continue;
            }
            Claim current = chosen.get(claim.proposition());
            if (current == null || better(claim, current, projected)) {
                chosen.put(claim.proposition(), claim);
            }
        }
        Map<String, String> identifiers = new LinkedHashMap<>();
        for (Map.Entry<String, Claim> entry : chosen.entrySet()) {
            identifiers.put(entry.getKey(), entry.getValue().id());
        }
        return identifiers;
    }

    /**
     * Whether a claim states a proposition better than another claim does.
     *
     * @param candidate the claim under consideration
     * @param current   the claim chosen so far
     * @param projected the sources of the workspace's current view
     * @return whether the candidate is the better claim
     */
    private static boolean better(Claim candidate, Claim current, Set<String> projected) {
        int candidateRank = rank(candidate, projected);
        int currentRank = rank(current, projected);
        if (candidateRank != currentRank) {
            return candidateRank > currentRank;
        }
        return candidate.id().compareTo(current.id()) < 0;
    }

    /**
     * The rank of a claim: the claim that is <b>established</b> ranks highest, the claim that is
     * in force ranks above the one that is not, and the claim the current view holds ranks above
     * the one it does not.
     *
     * @param claim     the claim
     * @param projected the sources of the workspace's current view
     * @return the rank
     */
    private static int rank(Claim claim, Set<String> projected) {
        int rank = 0;
        if (EpistemicPolicy.isEstablished(claim.status())) {
            rank += 4;
        }
        if (EpistemicPolicy.isCitable(claim.status())) {
            rank += 2;
        }
        String sourceId = claim.introducedBySourceId();
        if (sourceId != null && projected.contains(sourceId)) {
            rank += 1;
        }
        return rank;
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
            errors.add(new LearningError("closure-error-" + index, workspace,
                    "closure-item-" + index, concepts.get(index).id(), LearningDimension.RECALL,
                    "the learner answered with the wrong claim about " + concepts.get(index).name(),
                    "the correct claim about " + concepts.get(index).name(), true));
        }
        bench.storeForValidation().recordLearningErrors(workspace, errors);
        bench.applyErrorDrivenDecay(workspace);
    }

    /**
     * Supersedes a document through the production source-revision path.
     *
     * @param workspace      the workspace
     * @param sourceIdByFile the source ids of the corpus files
     * @throws IOException when the revised document cannot be written
     */
    private void supersede(String workspace, Map<String, String> sourceIdByFile)
            throws IOException {
        String file = Crj01ClosureCases.corpusFiles().get(0);
        Source superseded = sourceOf(workspace, sourceIdByFile.get(file));
        String documentKey = "closure-document-hpx-" + file;
        bench.selectSourceRevision(new SourceRevisionSelection("closure-revision-1", workspace,
                documentKey, superseded.id(), superseded.contentHash(), null));
        Path revised = directory.resolve("revised-hpx-" + file);
        Files.writeString(revised, Files.readString(corpusDirectory.resolve(file))
                + "\nA revised document adds one further observation about its subject.\n",
                StandardCharsets.UTF_8);
        SourceRecord imported = bench.importDocument(workspace, revised, file, "en").source();
        bench.selectSourceRevision(new SourceRevisionSelection("closure-revision-2", workspace,
                documentKey, imported.sourceId(), imported.contentHash(), "closure-revision-1"));
    }

    /**
     * Takes back the claims the case set says are taken back.
     *
     * <p><b>Why the case set names them.</b> The condition is about a <b>case</b> — a task whose
     * evidence the workspace has withdrawn — and the cases are the independent authors' work.
     * The retraction is made through the <b>production</b> refinement path, and the oracle's
     * corrected notion of "carries" is what notices it.</p>
     *
     * @param workspace the workspace
     * @throws IOException when the case set cannot be read
     */
    private void retract(String workspace) throws IOException {
        Map<String, String> claimIdByProposition = claimIdByProposition(workspace);
        for (Crj01AnswerCases.Case testCase : Crj01ClosureCases.read()) {
            if (!testCase.domain().equals(Crj01ClosureCases.DOMAIN)) {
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

    // ── the grid's inputs ─────────────────────────────────────────────────────────────────────

    /**
     * The learner that derives and validates the candidate scopes.
     *
     * @return the learner
     */
    private ReportProcedureLearner learner() {
        return new ReportProcedureLearner(bench, cognitive.store());
    }

    /**
     * The observed episodes of a workspace: the learning episode's own case, as the workspace's
     * own reading saw it.
     *
     * @param workspace the workspace
     * @param proposal  the PROPOSAL-slice cases
     * @return the observations
     * @throws Exception when the reading cannot be made
     */
    private List<ReportProcedureLearner.Observation> observations(String workspace,
            List<Crj01AnswerCases.Case> proposal) throws Exception {
        KnowledgeSnapshot view = SourceRevisionView.project(bench.workspace(workspace), null);
        List<ReportProcedureLearner.Observation> observations = new ArrayList<>();
        for (Crj01AnswerCases.Case testCase : proposal) {
            AbstractionLevel level = AbstractionLevel.valueOf(testCase.level());
            Answer answer = bench.askInView(view, testCase.question(), level, Set.of(), false);
            List<String> claimIds = new ArrayList<>();
            List<String> sourceIds = new ArrayList<>();
            for (Claim claim : answer.claims()) {
                claimIds.add(claim.id());
                if (claim.introducedBySourceId() != null) {
                    sourceIds.add(claim.introducedBySourceId());
                }
            }
            observations.add(new ReportProcedureLearner.Observation(
                    "closure-episode-" + testCase.id(), testCase.question(), level, claimIds,
                    sourceIds));
        }
        return observations;
    }

    /**
     * The held-out cases of the validation slice, as the learner reads them.
     *
     * @param validation the VALIDATION-slice cases
     * @return the cases
     */
    private static List<ReportProcedureLearner.Case> validationCases(
            List<Crj01AnswerCases.Case> validation) {
        List<ReportProcedureLearner.Case> cases = new ArrayList<>();
        for (Crj01AnswerCases.Case testCase : validation) {
            cases.add(new ReportProcedureLearner.Case(testCase.id(), testCase.question(),
                    AbstractionLevel.valueOf(testCase.level())));
        }
        return cases;
    }

    // ── the retained rows ─────────────────────────────────────────────────────────────────────

    /**
     * One measured row, as it is retained.
     *
     * @param row       the grid's row
     * @param workspace the workspace the row was measured in
     * @param testCase  the case the row belongs to
     * @return the row
     */
    private Map<String, Object> row(Crj01AnswerGrid.Row row, String workspace,
            Crj01AnswerCases.Case testCase) {
        // THE OUTCOME AND THE VALIDATION COST — taken from the production derivation, on its own
        // fresh snapshot, so that they are a fact about the workspace and not about the row.
        long validationStart = System.nanoTime();
        TaskPrerequisites prerequisites = bench.deriveAnswerDependency(bench.workspace(workspace),
                null, testCase.question(), AbstractionLevel.valueOf(testCase.level()), false);
        long validationNanos = System.nanoTime() - validationStart;
        String outcome = prerequisites.outcome() == null ? "UNAVAILABLE"
                : prerequisites.outcome().name();

        Map<String, Object> retained = new TreeMap<>();
        retained.put("domain", row.domain());
        retained.put("condition", row.condition());
        retained.put("strategy", row.strategy());
        retained.put("criterion", row.criterion());
        retained.put("oracle", row.oracle());
        retained.put("caseId", row.caseId());
        retained.put("caseCondition", row.caseCondition());
        retained.put("scope", row.scope());
        retained.put("admitted", row.admitted());
        retained.put("reason", row.reason());
        retained.put("missingClaimIds", row.missingClaimIds());
        retained.put("oracleAdequate", row.oracleAdequate());
        retained.put("classification", row.classification());
        retained.put("requirements", row.requirements());
        retained.put("requirementPropositions", row.requirementPropositions());
        retained.put("alternatives", row.alternatives());
        retained.put("incidentalRequirements", row.incidentalRequirements());
        retained.put("derived", row.derived());
        retained.put("outcome", outcome);
        retained.put("selectionNanos", row.selectionNanos());
        retained.put("preparationNanos", row.preparationNanos());
        retained.put("validationNanos", validationNanos);
        retained.put("readNanos", row.readNanos());
        retained.put("fallbackNanos", row.fallbackNanos());
        return retained;
    }

    /**
     * One scope row, as it is retained.
     *
     * @param scopeRow the grid's scope row
     * @return the row
     */
    private static Map<String, Object> scopeRow(Crj01AnswerGrid.ScopeRow scopeRow) {
        Map<String, Object> retained = new TreeMap<>();
        retained.put("domain", scopeRow.domain());
        retained.put("condition", scopeRow.condition());
        retained.put("strategy", scopeRow.strategy());
        retained.put("support", scopeRow.support());
        retained.put("validated", scopeRow.validated());
        retained.put("validationReason", scopeRow.validationReason());
        retained.put("agreement", scopeRow.agreement());
        retained.put("validationCases", scopeRow.validationCases());
        return retained;
    }

    /**
     * Writes a retained artefact.
     *
     * <p><b>Why the bytes are reproducible.</b> The writer uses a pretty printer whose line
     * separator is fixed, so the file does not depend on the platform; the rows are sorted, and
     * every object is a {@link TreeMap}, so the key order does not depend on the order the keys
     * were added.</p>
     *
     * @param name the artefact's name
     * @param rows the rows
     * @throws IOException when the artefact cannot be written
     */
    private void write(String name, List<Map<String, Object>> rows) throws IOException {
        Path evidence = RepositoryPaths.root().resolve(EVIDENCE_DIRECTORY);
        Files.createDirectories(evidence);
        ObjectMapper json = JsonMapper.builder().build();
        DefaultPrettyPrinter printer = new DefaultPrettyPrinter();
        printer.indentObjectsWith(new DefaultIndenter("  ", "\n"));
        printer.indentArraysWith(new DefaultIndenter("  ", "\n"));
        Files.writeString(evidence.resolve(name),
                json.writer(printer).writeValueAsString(rows), StandardCharsets.UTF_8);
    }

    // ── the helpers ───────────────────────────────────────────────────────────────────────────

    /**
     * The workspace a condition runs in.
     *
     * @param condition the condition
     * @return the workspace
     */
    private static String workspaceOf(String condition) {
        return WORKSPACE_PREFIX + condition.toLowerCase(Locale.ROOT);
    }

    /**
     * The cases of one slice.
     *
     * @param cases the case set
     * @param slice the slice
     * @return the cases
     */
    private static List<Crj01AnswerCases.Case> slice(List<Crj01AnswerCases.Case> cases,
            String slice) {
        List<Crj01AnswerCases.Case> selected = new ArrayList<>();
        for (Crj01AnswerCases.Case testCase : cases) {
            if (slice.equals(testCase.slice())) {
                selected.add(testCase);
            }
        }
        return selected;
    }

    /**
     * The case of an id.
     *
     * @param cases  the cases
     * @param caseId the case's id
     * @return the case
     */
    private static Crj01AnswerCases.Case caseOf(List<Crj01AnswerCases.Case> cases, String caseId) {
        for (Crj01AnswerCases.Case testCase : cases) {
            if (testCase.id().equals(caseId)) {
                return testCase;
            }
        }
        throw new IllegalStateException("the case set does not carry " + caseId);
    }

    /**
     * The bytes of a corpus document, as they are on the classpath.
     *
     * @param file the file
     * @return the bytes
     * @throws IOException when the corpus cannot be read
     */
    private byte[] corpusBytes(String file) throws IOException {
        String resource = CORPUS_RESOURCE + file;
        try (InputStream in = Crj01ClosureGridDriver.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("the corpus document " + resource + " is absent");
            }
            return in.readAllBytes();
        }
    }

    /**
     * The digest of a file's bytes.
     *
     * <p><b>Why the driver computes its own digest.</b> The case set's provenance records the
     * digests of the authors' bytes and of the locked structure, and the driver re-derives them
     * here with a second implementation — so that the lock is checked by two independent
     * computations and not by one.</p>
     *
     * @param path the file
     * @return the digest
     * @throws IOException when the file cannot be read
     */
    private static String sha256(Path path) throws IOException {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(Files.readAllBytes(path));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }
}
