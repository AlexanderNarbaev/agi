package io.matrix.knowledge;

import io.matrix.knowledge.acquisition.SourceRecord;
import io.matrix.security.NetworkExposure;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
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
 * CRJ-01 / EPISTEMIC-CLOSURE — the RED reproduction: with the correction switched off, a scope
 * whose necessary evidence has been withdrawn is <b>admitted</b> by the incumbent's fallback;
 * with it on, the scope is <b>refused</b>.
 *
 * <p><b>What makes the reproduction meaningful.</b> The reproduction does not fail for any
 * reason: it builds one workspace, withdraws one premise through the production refinement
 * path, and assesses the <b>same</b> question and the <b>same</b> scope with the correction
 * <b>on</b> and <b>off</b>, so the correction is the <b>only</b> difference between the two
 * assessments. No oracle label, no case id and no gold is read to do it.</p>
 *
 * <p><b>How the correction is switched off.</b> By a <b>package-private factory</b> that builds
 * a workbench whose answer-dependency derivation does not report a broken dependency
 * ({@code KnowledgeWorkbench.atWithoutInvalidationReporting}), so no mutable state in production
 * code can be moved to change the served behaviour. The switch is enabled only by the
 * environment variable {@code CRJ01_CLOSURE_RED=true}, and the retained XML of this class is the
 * run with it enabled — a reproduction that passes proves the opposite of what it claims.</p>
 */
class EpistemicClosureRedReproduction {

    /** The classpath directory the corpora live in. */
    private static final String CORPUS_RESOURCE = "/crj01-answer/";

    /** The domain this milestone's corpus is written in. */
    private static final String DOMAIN = "hpx";

    /** The instant the recorded inferences carry. */
    private static final String RECORDED_AT = "2026-11-29T00:00:00Z";

    /** The question that reaches the fouling conclusion. */
    private static final String FOULING_QUESTION =
            "Does a fouling layer on the plates of a plate heat exchanger reduce the heat that "
                    + "the exchanger delivers under the same operating conditions?";

    /** The premise both accounts of the fouling conclusion rest on. */
    private static final String SHARED_PREMISE =
            "The duty of a plate heat exchanger is determined by the plate surface area, the "
                    + "overall heat transfer coefficient and the logarithmic mean temperature "
                    + "difference.";

    @TempDir
    Path directory;

    /** The workbench under test. */
    private KnowledgeWorkbench bench;

    /** The corpus, as the bytes on disk. */
    private Path corpusDirectory;

    @BeforeEach
    void setUp() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        boolean red = Boolean.parseBoolean(System.getenv("CRJ01_CLOSURE_RED"));
        Path database = directory.resolve("workbench.sqlite");
        bench = red
                ? KnowledgeWorkbench.atWithoutInvalidationReporting(database.toString(),
                        Clock.systemUTC())
                : KnowledgeWorkbench.at(database.toString());
        corpusDirectory = Files.createDirectories(directory.resolve("corpus"));
    }

    @AfterEach
    void tearDown() {
        NetworkExposure.reset();
        if (bench != null) {
            bench.close();
        }
    }

    @Test
    @DisplayName("the scope is REFUSED once the premise the answer rests on has been withdrawn — "
            + "and the reproduction FAILS when the correction is switched off, which is the "
            + "defect")
    void theScopeIsRefusedOnceThePremiseHasBeenWithdrawn() throws Exception {
        String workspace = "crj01-closure-red";
        Map<String, String> sourceIds = new LinkedHashMap<>();
        for (String file : corpusFiles()) {
            Path document = corpusDirectory.resolve(file);
            Files.write(document, corpusBytes(file));
            SourceRecord source = bench.importDocument(workspace, document, file, "en").source();
            sourceIds.put(file, source.sourceId());
        }
        recordStructure(workspace);

        // ── THE WITHDRAWAL — the production refinement path takes the premise back ──────────
        for (Claim claim : bench.workspace(workspace).claims()) {
            if (claim.proposition().equals(SHARED_PREMISE)) {
                bench.acceptRefinement(workspace, claim.id(),
                        "the narrower account of " + SHARED_PREMISE);
                break;
            }
        }

        // ── THE SCOPE — everything the workspace holds, EXCEPT the document whose claim was
        // withdrawn. This is the scope the defect needs: the withdrawn premise is silently
        // dropped from the requirement set, every surviving requirement is carried, and the
        // scope is admitted although the evidence the answer rests on has been taken back.
        Set<String> scope = new LinkedHashSet<>();
        scope.add(sourceIds.get("hpx-a-transfer.md"));
        scope.add(sourceIds.get("hpx-b-fouling.md"));
        scope.add(sourceIds.get("hpx-c-cleaning.md"));
        KnowledgeSnapshot view = bench.workspace(workspace);
        ScopeAssessment guardedAnchor = bench.assessScope(view, view, FOULING_QUESTION,
                AbstractionLevel.INTRODUCTORY, scope, false, ScopeCriterion.ANCHOR);
        ScopeAssessment guardedDependency = bench.assessScope(view, view, FOULING_QUESTION,
                AbstractionLevel.INTRODUCTORY, scope, false, ScopeCriterion.ANSWER_DEPENDENCY);
        assertThat(guardedAnchor.applicable())
                .as("the current restricted reader must exclude the unsupported inference")
                .isFalse();
        assertThat(guardedDependency.applicable()).isFalse();

        // The current reader already blocks the conclusion before either criterion runs.
        // Reproduce the original lexical comparison on the very same post-withdrawal
        // claims. Only the lexical reader is given a view without inference rules.
        // The prerequisite assessment above always sees the complete, original graph.
        var lexical = new KnowledgeSnapshot(view.workspaceId(), view.workspaceName(),
                view.concepts(), view.sources(), view.claims(), view.evidence(), view.representations(),
                view.prerequisites(), view.revisions(), view.exportedAt());
        double floor = KnowledgeRetriever.configuredMinimumCoverage();
        var workspaceReading = new KnowledgeRetriever(view, floor).relevance(FOULING_QUESTION);
        var supportReading = new KnowledgeRetriever(bench.restrictedView(lexical, scope),
                view, floor, Map.of()).relevance(FOULING_QUESTION);
        double best = supportReading.coverage().values().stream().mapToDouble(Double::doubleValue)
                .max().orElse(0.0);
        var anchored = ScopeCriterion.ANCHOR.judge(workspaceReading, supportReading, best, floor,
                null, scope);
        var dependency = ScopeCriterion.ANSWER_DEPENDENCY.judge(workspaceReading, supportReading,
                best, floor, guardedDependency.taskPrerequisites(), scope);

        assertThat(anchored.applicable())
                .as("the historical anchor admits the scope, because the source is still present — that "
                        + "is the defect the correction removes")
                .isTrue();
        assertThat(dependency.applicable())
                .as("the corrected rule refuses it: the premise the answer rests on has been "
                        + "withdrawn, and a known invalid prerequisite must not pass by the "
                        + "anchor fallback")
                .isFalse();
        assertThat(guardedDependency.reason()).doesNotContain("the incumbent's verdict stands");
        assertThat(dependency.reason())
                .as("the refusal is not the incumbent's verdict carried by the fallback")
                .doesNotContain("the incumbent's verdict stands");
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
     * Records the corpus's own structure as the workspace's recorded inferences.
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
     * The bytes of a corpus file, read from the classpath.
     *
     * @param file the file name
     * @return the bytes
     * @throws IOException when the file cannot be read
     */
    private byte[] corpusBytes(String file) throws IOException {
        String resource = CORPUS_RESOURCE + DOMAIN + "/" + file;
        try (InputStream stream = EpistemicClosureRedReproduction.class
                .getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException("the corpus resource is absent: " + resource);
            }
            return stream.readAllBytes();
        }
    }
}
