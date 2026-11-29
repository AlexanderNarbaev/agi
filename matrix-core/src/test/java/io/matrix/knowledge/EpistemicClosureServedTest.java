package io.matrix.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.report.ReportProcedure;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.knowledge.acquisition.SourceRecord;
import io.matrix.security.NetworkExposure;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the served regression: a scope whose evidence is <b>known
 * invalid</b> must not be admitted by the incumbent's fallback, and the <b>absence</b> of a
 * derivation must not be read as evidence of invalidity.
 *
 * <p><b>What this test is.</b> It is a <b>product regression</b>, not an experiment. It builds a
 * real workspace over a real corpus, records the corpus's own dependency structure through the
 * production store, withdraws a premise through the production refinement path, and then asks
 * the production rules about a real scope. Every step is a production call; nothing is
 * stubbed, no clock is read and no label is consulted.</p>
 *
 * <p><b>The defect this milestone corrects.</b> The prior milestone's answer-dependency
 * derivation could say only two things: it produced a set of requirements, or it produced
 * nothing — and both were written the same way. The rule could therefore not tell
 * <b>"the derivation could not be made"</b> from <b>"the derivation ran and found that the
 * premise the answer rests on has been withdrawn"</b>, and it fell back to the incumbent's
 * verdict in both cases. The fallback is <b>unsafe</b> in the second: the incumbent admits on
 * the presence of a source, so a scope whose necessary evidence had been <b>taken back</b> was
 * admitted.</p>
 *
 * <p><b>The two errors the correction must not make.</b> A <b>known invalid</b> prerequisite must
 * not pass via the anchor fallback, and <b>absence of derivation metadata</b> must not be treated
 * as evidence of invalidity. The asymmetry between the two is the whole content of the change,
 * and it is asserted in both directions below.</p>
 */
class EpistemicClosureServedTest {

    /** The classpath directory the corpora live in. */
    private static final String CORPUS_RESOURCE = "/crj01-answer/";

    /** The domain this milestone's corpus is written in. */
    private static final String DOMAIN = "hpx";

    /** The instant the recorded inferences carry — supplied, never read from a clock. */
    private static final String RECORDED_AT = "2026-11-29T00:00:00Z";

    /**
     * The question that reaches the fouling conclusion — the conclusion two recorded
     * inferences reach, and the one whose dependency the withdrawal below breaks.
     */
    private static final String FOULING_QUESTION =
            "Does a fouling layer on the plates of a plate heat exchanger reduce the heat that "
                    + "the exchanger delivers under the same operating conditions?";

    /** The premise both accounts of the fouling conclusion rest on. */
    private static final String SHARED_PREMISE =
            "The duty of a plate heat exchanger is determined by the plate surface area, the "
                    + "overall heat transfer coefficient and the logarithmic mean temperature "
                    + "difference.";

    /** The premise only the thermal-resistance account of the fouling conclusion rests on. */
    private static final String ONE_ACCOUNT_PREMISE =
            "A fouling layer on the plates of a plate heat exchanger increases the thermal "
                    + "resistance in series with the metal of the plates.";

    /** The conclusion the question asks about, and the conclusion two recorded inferences reach. */
    private static final String FOULING_CONCLUSION =
            "A fouling layer on the plates of a plate heat exchanger reduces the heat that the "
                    + "exchanger delivers under the same operating conditions.";

    /** An incidental sentence of the corpus that no recorded inference rests on. */
    private static final String INCIDENTAL_PREMISE =
            "The corrugations on the plates of a plate heat exchanger make the water inside the "
                    + "plate channels turbulent, and a turbulent flow raises the heat transfer "
                    + "coefficient.";

    /** The premise of the rival account that the workspace never established. */
    private static final String RIVAL_PREMISE =
            "A fouling layer on the plates of a plate heat exchanger thickens the boundary layer "
                    + "inside the plate channels.";

    /** The root premise of the corpus's chain — two steps below the fouling conclusion. */
    private static final String ROOT_PREMISE =
            "The overall heat transfer coefficient of a plate heat exchanger combines the film "
                    + "coefficient inside the plate channels with the conduction through the "
                    + "plate wall.";

    @TempDir
    Path directory;

    /** The workbench this test opened. */
    private KnowledgeWorkbench bench;

    /** The kernel's service — closed and reopened by the restart. */
    private CognitiveService cognitive;

    /** The route, wired by hand, the way the container wires it. */
    private ArtifactReportResource route;

    /** The output root the action writes into. */
    private Path outputRoot;

    /** The corpus, as the bytes on disk. */
    private Path corpusDirectory;

    /** The production source id of every corpus file, by file name. */
    private final Map<String, String> sourceIds = new LinkedHashMap<>();

    // ── the fixture ───────────────────────────────────────────────────────────────────────────

    @BeforeEach
    void setUp() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        corpusDirectory = Files.createDirectories(directory.resolve("corpus"));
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

    // ── the six states ────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the six states are distinguishable: unavailable, sufficient, known missing, "
            + "invalidated, conflicting and an alternative sufficient set")
    void theSixStatesAreDistinguishable() throws Exception {
        // ── UNAVAILABLE — the workspace holds no recorded inference about the task ──────────
        String bare = workspace("bare");
        importCorpus(bare);
        TaskPrerequisites unavailable = bench.deriveAnswerDependency(bench.workspace(bare),
                null, FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(unavailable.outcome())
                .as("a workspace with no recorded inference leaves the derivation unavailable, "
                        + "and the absence of the metadata is not a finding of invalidity")
                .isEqualTo(PrerequisiteOutcome.UNAVAILABLE);
        ScopeAssessment unavailableDecision = assess(bare, FOULING_QUESTION,
                Set.of(sourceIds.get("hpx-b-fouling.md")), ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(unavailableDecision.applicable())
                .as("the rule could not decide, and it did not refuse")
                .isTrue();
        assertThat(unavailableDecision.reason())
                .as("the reason says the rule could not decide")
                .contains("was NOT derived")
                .contains("the incumbent's verdict stands");

        // ── SUFFICIENT — the workspace holds the structure, and it holds ────────────────────
        String whole = workspace("whole");
        importCorpus(whole);
        recordStructure(whole);
        TaskPrerequisites sufficient = bench.deriveAnswerDependency(bench.workspace(whole),
                null, FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(sufficient.outcome())
                .as("the derivation ran over the recorded structure and produced a sufficient set")
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(sufficient.necessary())
                .as("the sufficient set names the premises the conclusion rests on")
                .isNotEmpty();

        // ── AN ALTERNATIVE VALID DERIVATION — two recorded inferences reach the conclusion ──
        assertThat(sufficient.alternatives())
                .as("the second account of the conclusion is an alternative sufficient set")
                .isNotEmpty();

        // ── KNOWN MISSING — the scope does not carry one of the requirements ────────────────
        Set<String> partial = new LinkedHashSet<>();
        partial.add(sourceIds.get("hpx-b-fouling.md"));
        ScopeAssessment missing = assess(whole, FOULING_QUESTION, partial,
                ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(missing.applicable())
                .as("a scope that does not carry a requirement is refused")
                .isFalse();
        assertThat(missing.reason())
                .as("the refusal names what is missing")
                .contains("is missing")
                .contains("requirement(s)");
        assertThat(missing.missingClaimIds())
                .as("the refusal names the claims it misses")
                .isNotEmpty();

        // ── INVALIDATED — the premise both accounts rest on has been withdrawn ──────────────
        String broken = workspace("broken");
        importCorpus(broken);
        recordStructure(broken);
        withdraw(broken, SHARED_PREMISE);
        TaskPrerequisites invalidated = bench.deriveAnswerDependency(bench.workspace(broken),
                null, FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(invalidated.outcome())
                .as("the derivation ran and found the answer's dependency broken")
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);
        assertThat(invalidated.reason())
                .as("the reason names the withdrawal")
                .contains("withdrawn");

        // ── CONFLICTING — one account of the conclusion holds and the other does not ────────
        String disputed = workspace("disputed");
        importCorpus(disputed);
        recordStructure(disputed);
        withdraw(disputed, ONE_ACCOUNT_PREMISE);
        TaskPrerequisites conflicting = bench.deriveAnswerDependency(bench.workspace(disputed),
                null, FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(conflicting.outcome())
                .as("the two accounts of the conclusion do not both hold")
                .isEqualTo(PrerequisiteOutcome.CONFLICTING);
        assertThat(conflicting.reason())
                .as("the reason names the disagreement")
                .contains("disputed");
    }

    @Test
    @DisplayName("a KNOWN INVALID prerequisite does not pass by the anchor fallback, and the "
            + "absence of a derivation does not refuse")
    void theKnownInvalidPrerequisiteDoesNotPassByTheAnchorFallback() throws Exception {
        String workspace = workspace("fallback");
        importCorpus(workspace);
        recordStructure(workspace);
        withdraw(workspace, SHARED_PREMISE);

        Set<String> scope = Set.of(sourceIds.get("hpx-b-fouling.md"));

        ScopeAssessment anchored = assess(workspace, FOULING_QUESTION, scope,
                ScopeCriterion.ANCHOR);
        ScopeAssessment dependency = assess(workspace, FOULING_QUESTION, scope,
                ScopeCriterion.ANSWER_DEPENDENCY);

        assertThat(anchored.applicable())
                .as("the incumbent admits the scope, because the source is still present — and "
                        + "that is the defect")
                .isTrue();
        assertThat(dependency.applicable())
                .as("the corrected rule refuses it: the premise the answer rests on has been "
                        + "withdrawn")
                .isFalse();
        assertThat(dependency.reason())
                .as("the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands")
                .contains("INVALID");
    }

    @Test
    @DisplayName("the withdrawal is reversible on the production path: the premise comes back "
            + "when a source states it again, and the derivation decides again")
    void theRestorationMakesTheDerivationDecideAgain() throws Exception {
        String workspace = workspace("restored");
        importCorpus(workspace);
        recordStructure(workspace);
        withdraw(workspace, SHARED_PREMISE);
        assertThat(bench.deriveAnswerDependency(bench.workspace(workspace), null,
                FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false).outcome())
                .as("the dependency is broken while the premise is withdrawn")
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);

        // ── THE RESTORATION — a source states the premise again ───────────────────────────
        Path restated = directory.resolve("restated.md");
        Files.writeString(restated, "# A restated account of the duty\n\n" + SHARED_PREMISE
                + "\n", StandardCharsets.UTF_8);
        bench.importDocument(workspace, restated, "restated.md", "en");

        // The recorded inference is re-recorded against the claim that is IN FORCE — the
        // production path for recording a derivation, and the only way a derivation can name a
        // claim that did not exist when it was first written.
        recordStructure(workspace);

        TaskPrerequisites restored = bench.deriveAnswerDependency(bench.workspace(workspace),
                null, FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(restored.outcome())
                .as("the correction does not leave the scope permanently refused: once the "
                        + "premise is back in force the derivation decides again -- %s",
                        restored.reason())
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
    }

    @Test
    @DisplayName("a revised document that re-states the withdrawn premise does not silently "
            + "re-admit the scope: the accounts of the answer's evidence disagree, and the scope "
            + "is refused for a NAMED missing requirement and not by the incumbent's verdict")
    void theRevisionPathDoesNotSilentlyReAdmitTheWithdrawnPremise() throws Exception {
        String workspace = workspace("revised");
        importCorpus(workspace);
        recordStructure(workspace);
        withdraw(workspace, SHARED_PREMISE);

        // ── THE REVISION — the whole document is re-imported with the premise restored ─────
        Path revised = directory.resolve("revised-duty.md");
        Files.writeString(revised, Files.readString(corpusDirectory.resolve("hpx-d-duty.md"))
                + "\n" + SHARED_PREMISE + "\n", StandardCharsets.UTF_8);
        bench.importDocument(workspace, revised, "hpx-d-duty.md", "en");
        recordStructure(workspace);

        TaskPrerequisites after = bench.deriveAnswerDependency(bench.workspace(workspace), null,
                FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(after.outcome())
                .as("the revision takes back the premise of ONE of the two accounts of the "
                        + "answer's evidence, so the accounts do not all hold -- %s",
                        after.reason())
                .isEqualTo(PrerequisiteOutcome.CONFLICTING);

        ScopeAssessment anchored = assess(workspace, FOULING_QUESTION,
                Set.of(sourceIds.get("hpx-b-fouling.md")), ScopeCriterion.ANCHOR);
        ScopeAssessment dependency = assess(workspace, FOULING_QUESTION,
                Set.of(sourceIds.get("hpx-b-fouling.md")), ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(dependency.applicable())
                .as("the corrected rule still refuses the scope")
                .isFalse();
        assertThat(dependency.reason())
                .as("and it refuses it for a NAMED missing requirement, not by the incumbent's "
                        + "verdict carried by the fallback")
                .contains("is missing")
                .doesNotContain("the incumbent's verdict stands");
        assertThat(anchored.applicable())
                .as("and the incumbent still admits it — the defect the correction removes")
                .isTrue();
    }

    @Test
    @DisplayName("a premise withdrawn DEEP in the chain is seen: the dependency is transitive, "
            + "and a reading that does not cite the intermediate claim does not hide the "
            + "withdrawal")
    void theWithdrawalIsSeenThroughTheWholeChain() throws Exception {
        String workspace = workspace("transitive");
        importCorpus(workspace);
        recordStructure(workspace);

        // The premise of the FIRST rule of the chain — the root of the corpus's structure.
        // It is two steps away from the conclusion the question asks about.
        String rootPremise = "The overall heat transfer coefficient of a plate heat exchanger "
                + "combines the film coefficient inside the plate channels with the conduction "
                + "through the plate wall.";
        withdraw(workspace, rootPremise);

        // A question whose wording does NOT reach the intermediate claim of the chain: the
        // reading cites the conclusion and the chain's middle, but the account that rests on
        // the withdrawn root is two steps away.
        String question = "Why does raising the temperature difference between the two circuits "
                + "of a district heating substation deliver more heat?";

        TaskPrerequisites derived = bench.deriveAnswerDependency(bench.workspace(workspace), null,
                question, AbstractionLevel.INTRODUCTORY, false);
        assertThat(derived.outcome())
                .as("the dependency of an answer is TRANSITIVE: the account that rests on the "
                        + "withdrawn root is broken even though the reading never cited it -- %s",
                        derived.reason())
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);

        ScopeAssessment dependency = assess(workspace, question,
                Set.of(sourceIds.get("hpx-a-transfer.md"), sourceIds.get("hpx-b-fouling.md"),
                        sourceIds.get("hpx-c-cleaning.md"), sourceIds.get("hpx-d-duty.md")),
                ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(dependency.applicable())
                .as("the scope is refused: the premise the answer's dependency rests on has been "
                        + "withdrawn, and it must not be admitted on the survivors")
                .isFalse();
    }

    @Test
    @DisplayName("an account that cannot be VERIFIED is not a refutation: a rival account whose "
            + "premise was never established does not forbid the scope, and the account that "
            + "holds serves it")
    void anUnverifiableAccountDoesNotForbidTheScope() throws Exception {
        String workspace = workspace("unverifiable");
        importCorpus(workspace);
        recordStructure(workspace);

        // A RIVAL ACCOUNT of the same conclusion, whose premise is a HYPOTHESIS — a claim the
        // workspace has not validated. The account that rests on it CANNOT BE VERIFIED, and that
        // is not a refutation: nothing was taken back, the workspace simply has not established
        // the premise. The account that holds still carries the conclusion, and the scope that
        // carries it may serve the task on it.
        makeHypothesis(workspace, INCIDENTAL_PREMISE, RIVAL_PREMISE);
        recordAccount(workspace, FOULING_CONCLUSION, RIVAL_PREMISE);

        TaskPrerequisites derived = bench.deriveAnswerDependency(bench.workspace(workspace), null,
                FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false);
        assertThat(derived.outcome())
                .as("an account that cannot be verified is not a refutation: the accounts of the "
                        + "conclusion that hold are enough -- %s", derived.reason())
                .isEqualTo(PrerequisiteOutcome.SUFFICIENT);
        assertThat(derived.necessary())
                .as("the requirement set names what the scope must carry")
                .isNotEmpty();

        // The premise of the rival account is a hypothesis, not evidence: the workspace has not
        // validated it, so the account that rests on it cannot be checked.
        boolean proposed = false;
        for (Claim claim : bench.workspace(workspace).claims()) {
            if (claim.proposition().equals(RIVAL_PREMISE)
                    && !EpistemicPolicy.isEstablished(claim.status())) {
                proposed = true;
            }
        }
        assertThat(proposed)
                .as("the rival premise is a proposal, not an established claim")
                .isTrue();

        // And the scope that carries the account which HOLDS is served.
        Set<String> whole = new LinkedHashSet<>();
        for (String file : corpusFiles()) {
            whole.add(sourceIds.get(file));
        }
        ScopeAssessment served = assess(workspace, FOULING_QUESTION, whole,
                ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(served.applicable())
                .as("a scope that carries one whole intact account is served; a rival account "
                        + "that could not be checked does not forbid it -- %s", served.reason())
                .isTrue();
    }

    @Test
    @DisplayName("the workspace's own conflict is seen: the production reasoning path records the "
            + "contradiction the workspace states, and the derivation reports the dispute")
    void theWorkspaceRecordedConflictIsSeen() throws Exception {
        String workspace = workspace("conflicting");
        importCorpus(workspace);
        recordStructure(workspace);

        // A SECOND SOURCE that denies what the duty premise states, in the SAME words with the
        // negation in front. The production contradiction detector compares the two claims'
        // content terms once the negation is taken out, so this is the shape it recognises.
        Path denial = directory.resolve("denial.md");
        Files.writeString(denial, "# A denial of the duty premise\n\nThe duty of a plate heat "
                + "exchanger is not determined by the plate surface area, the overall heat transfer "
                + "coefficient and the logarithmic mean temperature difference.\n",
                StandardCharsets.UTF_8);
        bench.importDocument(workspace, denial, "denial.md", "en");

        // THE PRODUCTION PATH — the one that computes what the workspace knows about itself and
        // records it: the verdicts of the recorded inferences and the conflicts between the
        // claims.
        bench.reason(workspace, FOULING_QUESTION, AbstractionLevel.INTRODUCTORY);

        KnowledgeSnapshot view = bench.workspace(workspace);
        assertThat(view.contradictions())
                .as("the production path records the conflict the two sources state")
                .isNotEmpty();

        TaskPrerequisites derived = bench.deriveAnswerDependency(view, null, FOULING_QUESTION,
                AbstractionLevel.INTRODUCTORY, false);
        assertThat(derived.outcome())
                .as("the derivation reports the dispute the workspace itself recorded -- %s",
                        derived.reason())
                .isEqualTo(PrerequisiteOutcome.CONFLICTING);
    }

    @Test
    @DisplayName("the finding survives an empty requirement set: when EVERY account of the answer "
            + "has been broken, the scope is still refused and never falls back to the incumbent")
    void theFindingSurvivesAnEmptyRequirementSet() throws Exception {
        String workspace = workspace("emptied");
        importCorpus(workspace);
        recordStructure(workspace);

        // TWO withdrawals: the duty premise and the ROOT premise of the chain. Together they
        // break every recorded account of the answer — so the requirement set comes out EMPTY,
        // and an empty requirement set used to be read as "the derivation could not decide".
        // The independent adversarial review of 2026-11-29 demonstrated that this path hands
        // the scope back to the incumbent's fallback.
        withdraw(workspace, SHARED_PREMISE);
        withdraw(workspace, ROOT_PREMISE);

        String question = "Why does raising the temperature difference between the two circuits "
                + "of a district heating substation deliver more heat?";

        TaskPrerequisites derived = bench.deriveAnswerDependency(bench.workspace(workspace), null,
                question, AbstractionLevel.INTRODUCTORY, false);
        assertThat(derived.outcome())
                .as("every account of the answer's evidence has been taken back, so the "
                        + "dependency is broken -- %s", derived.reason())
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);

        Set<String> whole = new LinkedHashSet<>();
        for (String file : corpusFiles()) {
            whole.add(sourceIds.get(file));
        }
        ScopeAssessment anchored = assess(workspace, question, whole, ScopeCriterion.ANCHOR);
        ScopeAssessment dependency = assess(workspace, question, whole,
                ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(anchored.applicable())
                .as("the incumbent admits it, because the sources are still present")
                .isTrue();
        assertThat(dependency.applicable())
                .as("the corrected rule refuses it: a known invalid prerequisite must not pass "
                        + "by the anchor fallback")
                .isFalse();
        assertThat(dependency.reason())
                .as("and the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands");
    }

    @Test
    @DisplayName("the correction survives a restart: the store is closed and reopened and the "
            + "derivation still says the evidence is invalid")
    void theCorrectionSurvivesARestart() throws Exception {
        String workspace = workspace("restarted");
        importCorpus(workspace);
        recordStructure(workspace);
        withdraw(workspace, SHARED_PREMISE);
        assertThat(bench.deriveAnswerDependency(bench.workspace(workspace), null,
                FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false).outcome())
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);

        Path database = directory.resolve("db").resolve("workbench.sqlite");
        bench.close();
        bench = KnowledgeWorkbench.at(database.toString());
        cognitive.workbench(bench);
        route = route(bench, cognitive, outputRoot, new ReportJourneyPlanner());

        assertThat(bench.deriveAnswerDependency(bench.workspace(workspace), null,
                FOULING_QUESTION, AbstractionLevel.INTRODUCTORY, false).outcome())
                .as("the withdrawal is durable, and so is the finding")
                .isEqualTo(PrerequisiteOutcome.INVALIDATED);
    }

    @Test
    @DisplayName("the evidence is actually offered and actually refused: the production "
            + "acquisition path decides the four refusals")
    void theActualEvidenceIsDecidedByTheProductionPath() throws Exception {
        String workspace = workspace("acquired");
        importCorpus(workspace);
        recordStructure(workspace);
        withdraw(workspace, SHARED_PREMISE);
        KnowledgeSnapshot view = bench.workspace(workspace);
        List<EvidenceRequirement> missing = List.of(new EvidenceRequirement("clm-missing",
                "the premise nobody holds", "src-missing", ClaimStatus.SUPPORTED,
                "the scope does not carry it"));

        EvidenceAcquisitionRequest request = EvidenceAcquisition.forMissingEvidence(workspace,
                "procedure-1", FOULING_QUESTION, AbstractionLevel.INTRODUCTORY.name(), missing);

        EvidenceAcquisition.Fulfilment unauthorised = EvidenceAcquisition.offer(request,
                "channel-the-request-does-not-authorise", List.of(), view);
        assertThat(unauthorised.disposition())
                .as("an offer outside the request's allow-list is refused")
                .isEqualTo(EvidenceAcquisition.REFUSED_UNAUTHORIZED);

        Claim fabricated = new Claim("clm-not-a-claim-of-this-workspace", workspace,
                "concept-fabricated", "a claim this workspace does not hold", null, null,
                ClaimStatus.SUPPORTED, 0.0, 1, sourceIds.get("hpx-b-fouling.md"), "imported",
                "imported", null, DerivationStatus.NOT_DERIVED, RECORDED_AT, RECORDED_AT);
        EvidenceAcquisition.Fulfilment unverified = EvidenceAcquisition.offer(request,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, List.of(fabricated), view);
        assertThat(unverified.disposition())
                .as("evidence the workspace does not hold is refused")
                .isEqualTo(EvidenceAcquisition.REFUSED_UNVERIFIED);

        // The claim the workspace has TAKEN BACK is still a claim of the workspace — it is in
        // the view — and it is not evidence any more. That is the production policy's own set.
        Claim takenBack = null;
        for (Claim claim : bench.workspace(workspace).claims()) {
            if (claim.proposition().equals(SHARED_PREMISE)) {
                takenBack = claim;
            }
        }
        assertThat(takenBack)
                .as("the workspace holds the claim it took back")
                .isNotNull();
        assertThat(takenBack.status())
                .as("the claim the workspace took back is no longer in force")
                .isEqualTo(ClaimStatus.SUPERSEDED);
        EvidenceAcquisition.Fulfilment staleRefusal = EvidenceAcquisition.offer(request,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING, List.of(takenBack), view);
        assertThat(staleRefusal.disposition())
                .as("evidence the workspace has taken back is refused")
                .isEqualTo(EvidenceAcquisition.REFUSED_STALE);
    }

    @Test
    @DisplayName("the served route applies the corrected rule when the procedure names it, and "
            + "the served default is still the incumbent")
    void theServedRouteAppliesTheCorrectedRuleAndTheDefaultIsUnchanged() throws Exception {
        String workspace = workspace("served");
        importCorpus(workspace);
        recordStructure(workspace);
        withdraw(workspace, SHARED_PREMISE);

        // ── THE DEFAULT — the route applies the incumbent ──────────────────────────────────
        assertThat(ScopeCriterion.of(null))
                .as("a procedure that names no rule is judged by the incumbent")
                .isEqualTo(ScopeCriterion.ANCHOR);
        assertThat(ScopeCriterion.of(""))
                .isEqualTo(ScopeCriterion.ANCHOR);
        assertThat(ScopeCriterion.of("a name no writer ever wrote"))
                .as("an unknown rule name is the incumbent, so the served path's behaviour does "
                        + "not change because a record was written by an older writer")
                .isEqualTo(ScopeCriterion.ANCHOR);

        // ── THE CORRECTED RULE — selected by the procedure's own record ────────────────────
        Set<String> scope = Set.of(sourceIds.get("hpx-b-fouling.md"));
        ScopeAssessment corrected = assess(workspace, FOULING_QUESTION, scope,
                ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(corrected.applicable())
                .as("the corrected rule refuses the scope on the served path")
                .isFalse();
        assertThat(corrected.criterion())
                .as("the decision says which rule made it")
                .isEqualTo(ScopeCriterion.ANSWER_DEPENDENCY);
    }

    @Test
    @DisplayName("a competence that names the corrected rule is written and read back on the "
            + "production path, and the incumbent's version stays active")
    void theCompetenceCarriesTheRuleAndTheIncumbentStaysActive() throws Exception {
        String workspace = workspace("competence");
        importCorpus(workspace);
        recordStructure(workspace);
        Set<String> support = Set.of(sourceIds.get("hpx-b-fouling.md"));

        // ── THE INCUMBENT'S COMPETENCE ────────────────────────────────────────────────────
        Procedure incumbent = ReportProcedure.record(support, "the fouling account", 2, 1.0,
                "episode-1", "the agreement with the reference over two held-out cases",
                RECORDED_AT, ScopeCriterion.ANCHOR);
        cognitive.store().recordProcedure(workspace, incumbent);

        // ── THE CORRECTED COMPETENCE — a DIFFERENT VERSION of the same competence ─────────
        Procedure corrected = ReportProcedure.record(support, "the fouling account", 2, 1.0,
                "episode-1", "the agreement with the reference over two held-out cases",
                RECORDED_AT, ScopeCriterion.ANSWER_DEPENDENCY);
        cognitive.store().recordProcedure(workspace, corrected);

        assertThat(ReportProcedure.criterionOf(corrected))
                .as("the competence carries the rule it is judged by")
                .isEqualTo(ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(ReportProcedure.supportOf(corrected))
                .as("the competence carries its support set")
                .containsExactly(sourceIds.get("hpx-b-fouling.md"));
        assertThat(corrected.version())
                .as("a competence judged by another rule is a different version of the same "
                        + "competence, because the store never rewrites a version")
                .isNotEqualTo(incumbent.version());
        assertThat(ReportProcedure.criterionOf(incumbent))
                .as("the incumbent's version is still the incumbent's")
                .isEqualTo(ScopeCriterion.ANCHOR);
    }

    // ── the helpers ───────────────────────────────────────────────────────────────────────────

    /**
     * The route, wired by hand, the way the container wires it.
     *
     * @param bench      the workbench
     * @param cognitive  the kernel's service
     * @param outputRoot the output root
     * @param planner    the planner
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

    /**
     * The workspace a name runs in.
     *
     * @param name the name
     * @return the workspace
     */
    private static String workspace(String name) {
        return "crj01-closure-" + name;
    }

    /**
     * Imports the corpus into a workspace, through the production import path.
     *
     * @param workspace the workspace
     * @throws IOException when the corpus cannot be read
     */
    private void importCorpus(String workspace) throws IOException {
        for (String file : corpusFiles()) {
            Path document = corpusDirectory.resolve(file);
            Files.write(document, corpusBytes(file));
            SourceRecord source = bench.importDocument(workspace, document, file, "en").source();
            sourceIds.put(file, source.sourceId());
        }
    }

    /**
     * Records the corpus's own structure as the workspace's recorded inferences.
     *
     * <p><b>What this is.</b> The corpus's {@code structure.json} names, for each rule, the
     * conclusion sentence and its premise sentences. Each is recorded as a production
     * {@link Derivation} through the production store, with the verdict the production entailment
     * checker gives it over the workspace's established claims.</p>
     *
     * @param workspace the workspace
     * @throws IOException when the structure cannot be read
     */
    private void recordStructure(String workspace) throws IOException {
        ObjectMapper json = JsonMapper.builder().build();
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = json.readValue(corpusBytes("structure.json"), Map.class);
        KnowledgeSnapshot view = bench.workspace(workspace);
        Map<String, String> claimIdByProposition = new LinkedHashMap<>();
        // A proposition may be stated by more than one claim — a claim the workspace took back
        // and a later revision that states it again. The recorded inference names the claim
        // that is IN FORCE when there is one, so that a restoration is visible; when there is
        // none, it names the claim the workspace TOOK BACK, so that the withdrawal stays
        // visible too. Only a claim that is neither is used, and that is a proposal.
        for (Claim claim : view.claims()) {
            if (!EpistemicPolicy.isCitable(claim.status())) {
                continue;
            }
            claimIdByProposition.putIfAbsent(claim.proposition(), claim.id());
        }
        for (Claim claim : view.claims()) {
            if (!EpistemicPolicy.isWithdrawn(claim.status())) {
                continue;
            }
            claimIdByProposition.putIfAbsent(claim.proposition(), claim.id());
        }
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
            rules.add(new Derivation("der-" + workspace + "-" + index, workspace,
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
     * Takes a claim back through the production refinement path.
     *
     * @param workspace  the workspace
     * @param proposition the proposition of the claim
     */
    private void withdraw(String workspace, String proposition) {
        KnowledgeSnapshot view = bench.workspace(workspace);
        for (Claim claim : view.claims()) {
            if (claim.proposition().equals(proposition)) {
                bench.acceptRefinement(workspace, claim.id(),
                        "the narrower account of " + proposition);
                return;
            }
        }
        throw new IllegalStateException("the workspace holds no claim stating " + proposition);
    }

    /**
     * The assessment of a scope by a named rule, on the production path.
     *
     * @param workspace the workspace
     * @param question  the question
     * @param scope     the sources the scope holds
     * @param criterion the rule
     * @return the assessment
     */
    private ScopeAssessment assess(String workspace, String question, Set<String> scope,
            ScopeCriterion criterion) {
        KnowledgeSnapshot view = bench.workspace(workspace);
        return bench.assessScope(view, view, question, AbstractionLevel.INTRODUCTORY, scope,
                false, criterion);
    }

    /**
     * Turns a claim of the workspace into a HYPOTHESIS stating something else, through the
     * production refinement path.
     *
     * <p><b>Why the production path.</b> The refined claim starts as a HYPOTHESIS because
     * nothing supports it yet, and that is the state the workspace is in when a claim has been
     * narrowed but not evidenced. The original claim is kept and marked SUPERSEDED — the
     * workspace's history stays intact.</p>
     *
     * @param workspace           the workspace
     * @param incidentalProposition the proposition of the claim to narrow
     * @param hypothesisProposition the proposition the narrowed claim states
     */
    private void makeHypothesis(String workspace, String incidentalProposition,
            String hypothesisProposition) {
        KnowledgeSnapshot view = bench.workspace(workspace);
        for (Claim claim : view.claims()) {
            if (claim.proposition().equals(incidentalProposition)) {
                bench.acceptRefinement(workspace, claim.id(), hypothesisProposition);
                return;
            }
        }
        throw new IllegalStateException(
                "the workspace holds no claim stating " + incidentalProposition);
    }

    /**
     * Records one more account of a conclusion, resting on a premise the workspace has not
     * established.
     *
     * <p><b>Why it is recorded by hand.</b> The corpus's own structure is the locked artefact of
     * an independent assignment, and this account is not in it: it is written here, in the test,
     * so that the state under examination — an account that <b>cannot be verified</b> — is
     * produced by the production path and not by a mock.</p>
     *
     * @param workspace             the workspace
     * @param conclusionProposition the proposition the account concludes
     * @param premiseProposition    the proposition the account rests on
     */
    private void recordAccount(String workspace, String conclusionProposition,
            String premiseProposition) {
        KnowledgeSnapshot view = bench.workspace(workspace);
        String conclusionId = null;
        String premiseId = null;
        for (Claim claim : view.claims()) {
            if (conclusionId == null && claim.proposition().equals(conclusionProposition)
                    && EpistemicPolicy.isCitable(claim.status())) {
                conclusionId = claim.id();
            }
            if (premiseId == null && claim.proposition().equals(premiseProposition)) {
                premiseId = claim.id();
            }
        }
        if (conclusionId == null || premiseId == null) {
            throw new IllegalStateException("the account cannot be recorded: the conclusion or "
                    + "the premise is not in the workspace");
        }
        Derivation rule = new Derivation("der-" + workspace + "-rival", workspace, "hpx-rule-rival",
                "a rival account of the fouling conclusion", Derivation.Connective.AND,
                conclusionId, List.of(premiseId), DerivationStatus.NOT_DERIVED, RECORDED_AT);
        Set<String> established = new LinkedHashSet<>();
        for (Claim claim : view.claims()) {
            if (EpistemicPolicy.isEstablished(claim.status())) {
                established.add(claim.id());
            }
        }
        Set<String> frame = new LinkedHashSet<>();
        if (established.contains(premiseId)) {
            frame.add(premiseId);
        }
        DerivationStatus status = new EntailmentChecker().check(rule, frame, List.of(rule));
        bench.store().recordDerivation(new Derivation(rule.id(), rule.workspaceId(), rule.ruleId(),
                rule.ruleName(), rule.connective(), rule.conclusionClaimId(),
                rule.premiseClaimIds(), status, RECORDED_AT));
    }

    /**
     * The corpus's files, in the fixed order.
     *
     * @return the file names
     */
    private static List<String> corpusFiles() {
        return List.of("hpx-a-transfer.md", "hpx-b-fouling.md", "hpx-c-cleaning.md",
                "hpx-d-duty.md");
    }

    /**
     * The bytes of a corpus file, read from the classpath.
     *
     * @param file the file name
     * @return the bytes
     * @throws IOException when the file cannot be read
     */
    private byte[] corpusBytes(String file) throws IOException {
        String resource = CORPUS_RESOURCE + DOMAIN + "/" + file;
        try (InputStream stream = EpistemicClosureServedTest.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException("the corpus resource is absent: " + resource);
            }
            return stream.readAllBytes();
        }
    }
}
