package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.report.LearnedClaim;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportProcedure;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.security.NetworkExposure;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RevisionDependencyTest {
    private static final String AT = "2026-12-28T00:00:00Z";
    private static final String ROOT = "The glacier is retreating near the northern valley.";
    private static final String TARGET = "The lighthouse displays a violet signal.";
    private static final String QUESTION = "What signal does the lighthouse display?";

    private static Claim claim(String id, String text, String source) {
        return new Claim(id, "w", id, text, null, null, ClaimStatus.VERIFIED, 1.0, 1, source,
                "fixture", "fixture", source == null ? ClaimWarrant.INFERRED : ClaimWarrant.TESTIMONY,
                source == null ? DerivationStatus.DERIVED_VALID : DerivationStatus.NOT_DERIVED, AT, AT);
    }

    private static Source source(String id, String text) {
        return new Source(id, "w", SourceKind.PUBLICATION, id, id, 90, 90, text,
                AT, "hash-" + id, AT, "en", "text");
    }

    private static Derivation link(String from, String to) {
        return new Derivation(from + "-" + to, "w", "link", "link", Derivation.Connective.IMPLIES,
                to, List.of(from), DerivationStatus.DERIVED_VALID, AT);
    }

    private static KnowledgeSnapshot fixture(boolean repeated) {
        var claims = List.of(claim("root", ROOT, "original"),
                claim("middle", "The harbour activates the optical warning protocol.", null),
                claim("target", TARGET, null),
                claim("stable", "Potatoes grow in the western garden.", "other"));
        var concepts = claims.stream().map(c -> new Concept(c.id(), "w", c.id(), c.proposition(), "dev", AT)).toList();
        var old = new Evidence("original-evidence", "w", "root", "original", EvidenceRelation.SUPPORTS, ROOT, 95, AT);
        var next = new Evidence("next-evidence", "w", "root", "next", EvidenceRelation.SUPPORTS, ROOT, 95, AT);
        var evidence = new ArrayList<>(List.of(old));
        if (repeated) evidence.add(next);
        for (var c : claims.subList(1, claims.size())) {
            String origin = "stable".equals(c.id()) ? "other" : "original";
            evidence.add(new Evidence("ev-" + c.id(), "w", c.id(), origin, EvidenceRelation.SUPPORTS,
                    c.proposition(), 95, AT));
        }
        return new KnowledgeSnapshot("w", "signals", concepts,
                List.of(source("original", ROOT + " " + TARGET), source("next", repeated ? ROOT : "Updated."),
                        source("other", claims.getLast().proposition())), claims,
                evidence, List.of(), List.of(), List.of(),
                List.of(link("middle", "target"), link("root", "middle")), List.of(), List.of(), List.of(
                        new SourceRevisionSelection("first", "w", "survey", "original", "hash-original", null),
                        new SourceRevisionSelection("second", "w", "survey", "next", "hash-next", "first")), AT);
    }

    @Test
    void onlyPremiseIsPending(@TempDir Path directory) {
        check(directory, true);
    }

    @Test
    void onlyPremiseWasRemoved(@TempDir Path directory) {
        check(directory, false);
    }

    private void check(Path directory, boolean repeated) {
        Path db = directory.resolve("revision.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(fixture(repeated));
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var archive = bench.workspace("w");
            assertThat(archive.sourceRevisionSelections()).hasSize(2);
            var old = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), "first");
            assertThat(old.answered()).as("historical positive control %s", old).isTrue();
            assertThat(old.claims()).extracting(Claim::id).contains("target");
            var now = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), null);
            assertThat(now.answered()).as("current query %s", now).isFalse();
            assertThat(now.claims()).isEmpty();
            assertThat(now.abstentionReason()).contains("premise").contains("revalidation");
            var current = SourceRevisionView.project(archive, null);
            assertThat(current.claims()).filteredOn(c -> List.of("middle", "target").contains(c.id()))
                    .hasSize(2).allMatch(SourceRevisionView::awaitingRevalidation)
                    .noneMatch(c -> EpistemicPolicy.isCitable(c.status()));
            assertThat(current.derivations()).isEmpty();
            assertThat(bench.ask("w", "Where do potatoes grow?", AbstractionLevel.INTRODUCTORY,
                    Set.of(), null).answered()).isTrue();
            assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), "first")
                    .claims()).extracting(Claim::id).contains("target");
            assertThat(bench.workspace("w").claims()).containsExactlyInAnyOrderElementsOf(archive.claims());
            assertThat(bench.workspace("w").derivations()).containsExactlyInAnyOrderElementsOf(archive.derivations());
        }
    }

    private static KnowledgeSnapshot withRules(KnowledgeSnapshot base, List<Derivation> rules) {
        return new KnowledgeSnapshot(base.workspaceId(), base.workspaceName(), base.concepts(), base.sources(),
                base.claims(), base.evidence(), base.representations(), base.prerequisites(), base.revisions(),
                rules, base.contradictions(), base.goals(), base.sourceRevisionSelections(), AT);
    }

    private static boolean citable(KnowledgeSnapshot view, String id) {
        return view.claims().stream().anyMatch(c -> id.equals(c.id()) && EpistemicPolicy.isCitable(c.status()));
    }

    @Test
    void anotherCompleteProofSurvivesAndCanBeWithdrawnFromARestrictedView(@TempDir Path directory) {
        var base = fixture(true);
        var rules = new ArrayList<>(base.derivations());
        rules.add(link("stable", "middle"));
        var archive = withRules(base, rules);
        Path db = directory.resolve("other.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(archive);
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var current = SourceRevisionView.project(bench.workspace("w"), null);
            assertThat(citable(current, "root")).isFalse();
            assertThat(citable(current, "target")).isTrue();
            assertThat(current.derivations()).extracting(Derivation::id)
                    .containsExactlyInAnyOrder("stable-middle", "middle-target");
            assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), null)
                    .claims()).extracting(Claim::id).contains("target");
            assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of("next"), null)
                    .answered()).isFalse();
            assertThat(archive.derivations()).hasSize(3);
        }
    }

    @Test
    void disjunctionNeedsOneCompletePathConjunctionNeedsEveryPath() {
        for (boolean repeated : List.of(true, false)) {
            var base = fixture(repeated);
            for (var connective : List.of(Derivation.Connective.AND, Derivation.Connective.OR)) {
                var rule = new Derivation("choice", "w", "join", "join", connective, "middle",
                        List.of("root", "stable"), DerivationStatus.DERIVED_VALID, AT);
                var archive = withRules(base, List.of(link("middle", "target"), rule));
                var view = SourceRevisionView.project(archive, null);
                boolean any = connective == Derivation.Connective.OR;
                assertThat(citable(view, "target")).as("%s, repeated=%s", connective, repeated).isEqualTo(any);
                if (any) {
                    assertThat(view.derivations()).filteredOn(d -> "choice".equals(d.id())).singleElement()
                            .satisfies(d -> assertThat(d.premiseClaimIds()).containsExactly("stable"));
                }
                assertThat(rule.premiseClaimIds()).containsExactly("root", "stable");
            }
        }
    }

    @Test
    void cyclesAndUnvalidatedAlternativesCannotSupportThemselves() {
        var base = fixture(true);
        for (var status : List.of(DerivationStatus.DERIVED_INVALID, DerivationStatus.UNDECIDED)) {
            var rules = new ArrayList<>(base.derivations());
            rules.add(link("target", "middle"));
            rules.add(new Derivation("bad", "w", "other", "other", Derivation.Connective.IMPLIES,
                    "middle", List.of("stable"), status, AT));
            for (var order : List.of(rules, rules.reversed())) {
                var view = SourceRevisionView.project(withRules(base, order), null);
                assertThat(citable(view, "target")).isFalse();
                assertThat(citable(view, "middle")).isFalse();
                assertThat(citable(view, "stable")).isTrue();
            }
        }
    }

    @Test
    void aSurvivingSourceLinkDoesNotTurnAnInferenceIntoADirectObservation() {
        var base = fixture(true);
        var evidence = new ArrayList<>(base.evidence());
        for (var c : base.claims().subList(1, 3)) {
            evidence.add(new Evidence("context-" + c.id(), "w", c.id(), "other",
                    EvidenceRelation.SUPPORTS, c.proposition(), 95, AT));
        }
        var archive = new KnowledgeSnapshot("w", "signals", base.concepts(), base.sources(), base.claims(),
                evidence, List.of(), List.of(), List.of(), base.derivations(), List.of(), List.of(),
                base.sourceRevisionSelections(), AT);
        var view = SourceRevisionView.project(archive, null);
        assertThat(view.evidence()).extracting(Evidence::id).contains("context-middle", "context-target");
        assertThat(citable(view, "target")).isFalse();
        assertThat(citable(view, "middle")).isFalse();
    }

    @Test
    void aDisputedOrWithdrawnClaimIsNotAnIndependentProof() {
        var base = fixture(true);
        var rules = new ArrayList<>(base.derivations());
        rules.add(link("stable", "middle"));
        for (var status : List.of(ClaimStatus.REFUTED, ClaimStatus.CONTESTED, ClaimStatus.SUPERSEDED)) {
            var claims = new ArrayList<>(base.claims());
            var c = claims.removeLast();
            claims.add(new Claim(c.id(), "w", c.conceptId(), c.proposition(), null, null, status, 1, 1, "other",
                    "fixture", "fixture", c.warrant(), c.derivationStatus(), AT, AT));
            var archive = new KnowledgeSnapshot("w", "signals", base.concepts(), base.sources(), claims,
                    base.evidence(), List.of(), List.of(), List.of(), rules, List.of(), List.of(),
                    base.sourceRevisionSelections(), AT);
            assertThat(citable(SourceRevisionView.project(archive, null), "target")).as("%s", status).isFalse();
        }
    }

    @Test
    void reasoningExplainsTheLostPremise(@TempDir Path directory) {
        Path db = directory.resolve("reason.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(fixture(false));
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var result = bench.reason("w", QUESTION, AbstractionLevel.INTRODUCTORY);
            assertThat(result.answered()).isFalse();
            assertThat(result.abstentionReason()).contains("premise");
        }
    }

    @Test
    void writtenReportExplainsWhyTheChainIsUnavailableAndKeepsTheHistoricalAnswer(
            @TempDir Path directory) throws Exception {
        Path db = directory.resolve("report.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(fixture(true));
        }
        Path output = Files.createDirectory(directory.resolve("out"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var service = new CognitiveService();
            service.workbench(bench);
            try (var store = service.store()) {
                var route = new ArtifactReportResource();
                route.workbench = bench;
                route.actions = new ArtifactActionService(true, output.toString());
                route.planner = new ReportJourneyPlanner();
                route.cognitive = service;
                for (var key : List.of("now", "historical", "after-history")) {
                    boolean historical = key.equals("historical");
                    var request = new ArtifactReportResource.ReportRequest(QUESTION, null, true, key,
                            AbstractionLevel.INTRODUCTORY.name(), historical ? "first" : null);
                    var served = route.journey("w", request, null);
                    assertThat(served.response().getStatus()).as(key).isEqualTo(201);
                    assertThat(served.outcome().effectVerified()).isTrue();
                    assertThat(served.outcome().bytesSha256()).isNotEmpty().isEqualTo(served.outcome().sha256());
                    var body = (ArtifactReportResource.ReportResponse) served.response().getEntity();
                    var text = Files.readString(output.resolve(body.artifactName()));
                    if (historical) {
                        assertThat(body.epistemicDisposition()).isEqualTo("ANSWERED");
                        assertThat(body.evidence()).extracting(ArtifactReportResource.EvidenceReference::claimId)
                                .contains("target");
                        assertThat(text).contains(TARGET);
                    } else {
                        assertThat(body.epistemicDisposition()).isEqualTo("ABSTAINED");
                        assertThat(body.evidence()).isEmpty();
                        assertThat(body.limitations()).anyMatch(note -> note.contains("premise"));
                        assertThat(text).contains("premise").doesNotContain(TARGET);
                    }
                }
            }
        } finally {
            NetworkExposure.reset();
        }
    }

    @Test
    void aConclusionIntroducedByARetiredSourceCanStillFollowFromAnIndependentProof() {
        var base = fixture(false);
        var claims = new ArrayList<>(base.claims());
        var c = claims.get(1);
        claims.set(1, new Claim(c.id(), "w", c.conceptId(), c.proposition(), null, null, c.status(), 1, 1,
                "original", "fixture", "fixture", ClaimWarrant.INFERRED, c.derivationStatus(), AT, AT));
        claims.add(new Claim("future", "w", "middle", "New analysis.", null, null, c.status(), 1, 1,
                "next", "fixture", "fixture", ClaimWarrant.INFERRED, c.derivationStatus(), AT, AT));
        var rules = new ArrayList<>(base.derivations());
        rules.add(link("stable", "middle"));
        rules.add(link("stable", "future"));
        var archive = new KnowledgeSnapshot("w", "signals", base.concepts(), base.sources(), claims,
                base.evidence(), List.of(), List.of(), List.of(), rules, List.of(), List.of(),
                base.sourceRevisionSelections(), AT);
        var view = SourceRevisionView.project(archive, null);
        assertThat(citable(view, "target")).isTrue();
        assertThat(view.evidence()).extracting(Evidence::sourceId).containsOnly("other");
        var subset = SourceRevisionView.restrict(view, Set.of("other"), view.sourceRevisionSelections());
        assertThat(citable(subset, "target")).isTrue();
        var old = SourceRevisionView.project(archive, "first");
        assertThat(old.claims()).extracting(Claim::id).doesNotContain("future");
        assertThat(citable(old, "target")).isTrue();
    }

    @Test
    void aThirdReplacementDoesNotRewriteEitherOlderView() {
        var base = fixture(true);
        var events = new ArrayList<>(base.sourceRevisionSelections());
        events.add(new SourceRevisionSelection("third", "w", "survey", "v3", "hash-v3", "second"));
        var sources = new ArrayList<>(base.sources());
        sources.add(source("v3", "Updated again."));
        var archive = new KnowledgeSnapshot("w", "signals", base.concepts(), sources, base.claims(),
                base.evidence(), List.of(), List.of(), List.of(), base.derivations(), List.of(), List.of(),
                events, AT);
        assertThat(citable(SourceRevisionView.project(archive, null), "target")).isFalse();
        assertThat(citable(SourceRevisionView.project(archive, "second"), "target")).isFalse();
        assertThat(citable(SourceRevisionView.project(archive, "first"), "target")).isTrue();
    }

    @Test
    void longChainsPropagateLossAndRecoveryWithoutRecursiveTraversal() {
        var base = fixture(true);
        var claims = new ArrayList<>(base.claims());
        var rules = new ArrayList<>(base.derivations());
        String last = "target";
        for (int i = 0; i < 2048; i++) {
            String id = "link" + i;
            claims.add(claim(id, "Conclusion " + i, null));
            rules.add(link(last, id));
            last = id;
        }
        var concepts = claims.stream().map(c -> new Concept(c.id(), "w", c.id(), c.proposition(), "dev", AT)).toList();
        var archive = new KnowledgeSnapshot("w", "signals", concepts, base.sources(), claims,
                base.evidence(), List.of(), List.of(), List.of(), rules.reversed(), List.of(), List.of(),
                base.sourceRevisionSelections(), AT);
        assertThat(citable(SourceRevisionView.project(archive, null), last)).isFalse();
        rules.add(link("stable", "middle"));
        assertThat(citable(SourceRevisionView.project(withRules(archive, rules.reversed()), null), last)).isTrue();
    }

    private static KnowledgeSnapshot beforeReplacement(boolean selection, boolean otherProof) {
        var base = fixture(false);
        var rules = new ArrayList<>(base.derivations());
        if (otherProof) rules.add(link("stable", "middle"));
        return new KnowledgeSnapshot(base.workspaceId(), base.workspaceName(), base.concepts(), base.sources(),
                base.claims(), base.evidence(), base.representations(), base.prerequisites(), base.revisions(),
                rules, base.contradictions(), base.goals(),
                selection ? List.of(base.sourceRevisionSelections().getFirst()) : List.of(), AT);
    }

    private static void correctPremise(KnowledgeWorkbench bench) {
        bench.refine("w", new KnowledgeRefiner.Refinement("root", "root",
                "The glacier remains stationary.", null, null, ClaimStatus.SUPPORTED, 0.9,
                SourceKind.HUMAN_ASSERTION, "Independent reading", "urn:test:reading",
                "The glacier remains stationary.", 90, 90, RevisionKind.CORRECTION,
                "Correct the glacier observation.", List.of(), List.of(), List.of(ROOT), List.of(), null, null));
    }

    @Test
    void aCorrectionWithdrawsTheOnlyPremiseWithoutDocumentHistory(@TempDir Path directory) {
        checkCorrection(directory, false, false);
    }

    @Test
    void aCorrectionWithdrawsTheOnlyPremiseWithUnchangedDocument(@TempDir Path directory) {
        checkCorrection(directory, true, false);
    }

    @Test
    void aCorrectionKeepsAnotherCompleteProof(@TempDir Path directory) {
        checkCorrection(directory, false, true);
    }

    @Test
    void aPriorReasoningPassMustNotEraseTheDependencyOnAWithdrawnPremise(@TempDir Path directory) {
        Path db = directory.resolve("prior-check.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(beforeReplacement(false, false));
        }
        List<Derivation> checked;
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            bench.reason("w", QUESTION, AbstractionLevel.INTRODUCTORY);
            checked = bench.workspace("w").derivations();
            assertThat(checked).hasSize(2).noneMatch(Derivation::valid);
            correctPremise(bench);
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var answer = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY);
            assertThat(answer.answered()).isFalse();
            assertThat(answer.abstentionReason()).contains("premise");
            assertThat(bench.workspace("w").derivations()).containsExactlyElementsOf(checked);
        }
    }

    private void checkCorrection(Path directory, boolean selection, boolean otherProof) {
        Path db = directory.resolve("correction.sqlite");
        var initial = beforeReplacement(selection, otherProof);
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(initial);
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var old = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), null);
            assertThat(old.claims()).extracting(Claim::id).contains("target");
            correctPremise(bench);
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var archive = bench.workspace("w");
            assertThat(archive.claims()).filteredOn(c -> c.id().equals("root"))
                    .extracting(Claim::status).containsExactly(ClaimStatus.SUPERSEDED);
            var now = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), null);
            assertThat(now.answered()).as("current query %s", now).isEqualTo(otherProof);
            if (otherProof) {
                assertThat(now.claims()).extracting(Claim::id).contains("target");
            } else {
                assertThat(now.claims()).isEmpty();
                assertThat(now.abstentionReason()).contains("premise");
            }
            var reasoning = bench.reason("w", QUESTION, AbstractionLevel.INTRODUCTORY);
            assertThat(reasoning.answered()).as("reasoning %s", reasoning).isEqualTo(otherProof);
            if (!otherProof) assertThat(reasoning.abstentionReason()).contains("premise");
            assertThat(bench.workspace("w").derivations()).containsExactlyInAnyOrderElementsOf(initial.derivations());
        }
    }

    @Test
    void learnedEvidenceCannotReintroduceACorrectedClaimOnTheSameConcept(@TempDir Path directory)
            throws Exception {
        checkLearnedEvidence(directory, false);
    }

    @Test
    void aJointlyValidatedClaimNamesTheSourceOutsideTheProcedureAfterRestart(@TempDir Path directory)
            throws Exception {
        checkLearnedEvidence(directory, true);
    }

    private void checkLearnedEvidence(Path directory, boolean joint) throws Exception {
        String anchor = joint ? "other" : "original";
        Path db = directory.resolve("learned.sqlite");
        String sibling = "Granite covers the western ridge.";
        String question = "What covers the western ridge?";
        var related = new Claim("sibling", "w", "root", sibling, null, null, ClaimStatus.VERIFIED, 1.0, 1,
                anchor, "fixture", "fixture", ClaimWarrant.TESTIMONY, DerivationStatus.NOT_DERIVED, AT, AT);
        var root = claim("root", ROOT, "original");
        var documents = joint ? List.of(source("original", ROOT), source(anchor, sibling))
                : List.of(source("original", ROOT + " " + sibling));
        var snapshot = new KnowledgeSnapshot("w", "signals",
                List.of(new Concept("root", "w", "valley", "Northern valley", "dev", AT)),
                documents, List.of(root, related),
                List.of(new Evidence("ev1", "w", "root", "original", EvidenceRelation.SUPPORTS, ROOT, 95, AT),
                        new Evidence("ev2", "w", "sibling", anchor, EvidenceRelation.SUPPORTS, sibling, 95, AT)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), AT);
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(snapshot);
        }
        var learned = LearnedClaim.of("w", "root", ROOT, "root", "original",
                joint ? Set.of("original", anchor) : Set.of("original"), 5, 1.0, "fixture", "Synthetic prior learning", AT);
        Path output = Files.createDirectory(directory.resolve("reports"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        var procedure = ReportProcedure.record(Set.of(anchor), "fixture", 5, 1.0, "ep", "Synthetic procedure", AT);
        String notice = "Learned claim root uses source original outside the procedure's source set. "
                + "Joint validation also covered other.";
        for (var key : List.of("before", "scoped", "reopened", "corrected")) {
            try (var bench = KnowledgeWorkbench.at(db.toString())) {
                var service = new CognitiveService();
                service.workbench(bench);
                try (var store = service.store()) {
                    boolean before = key.equals("before");
                    if (before) {
                        store.recordLearnedClaim("w", learned);
                        if (joint) store.recordProcedure("w", procedure);
                    }
                    boolean scoped = joint && !before;
                    String method = scoped ? new ReportProcedureMethod(procedure).capability().id()
                            : ReportProcedure.REFERENCE_ID;
                    if (key.equals("corrected")) correctPremise(bench);
                    var plain = bench.ask("w", question, AbstractionLevel.INTRODUCTORY);
                    assertThat(plain.claims()).as(key).extracting(Claim::id).containsExactly("sibling");
                    var route = new ArtifactReportResource();
                    route.workbench = bench;
                    route.actions = new ArtifactActionService(true, output.toString());
                    route.planner = new ReportJourneyPlanner();
                    route.cognitive = service;
                    var request = new ArtifactReportResource.ReportRequest(question, null, true, key, null);
                    var served = route.journey("w", request, method);
                    assertThat(served.response().getStatus()).as(key).isEqualTo(201);
                    assertThat(served.outcome().effectVerified()).isTrue();
                    assertThat(served.outcome().methodId()).isEqualTo(method);
                    var body = (ArtifactReportResource.ReportResponse) served.response().getEntity();
                    var text = Files.readString(output.resolve(body.artifactName()));
                    assertThat(text).contains(sibling);
                    assertThat(body.evidence()).extracting(ArtifactReportResource.EvidenceReference::claimId)
                            .contains("sibling");
                    boolean current = !key.equals("corrected");
                    assertThat(text.contains(ROOT)).as("file at %s", key).isEqualTo(current);
                    if (joint && current) {
                        assertThat(text).contains("**Sources.** 2").containsOnlyOnce("original (original)");
                        assertThat(body.evidence()).anyMatch(e -> e.claimId().equals("root")
                                && "original".equals(e.sourceId()) && "original".equals(e.sourceTitle()));
                    }
                    if (scoped && current) {
                        assertThat(text).containsOnlyOnce(notice);
                        assertThat(body.limitations()).containsOnlyOnce(notice);
                    } else {
                        assertThat(text).doesNotContain("outside the procedure's source set");
                        assertThat(body.limitations()).noneMatch(line -> line.contains("outside the procedure's source set"));
                    }
                    assertThat(body.evidence().stream().anyMatch(e -> e.claimId().equals("root")))
                            .as("learned evidence at %s", key).isEqualTo(current);
                    assertThat(store.learnedClaims("w")).containsExactly(learned);
                }
            }
        }
    }

    @Test
    void aRestrictedReaderMustHaveThePremisesEvenWithoutARevisionLog(@TempDir Path directory) {
        var base = beforeReplacement(false, false);
        var claims = new ArrayList<>(base.claims());
        for (int i : List.of(1, 2)) {
            var c = claims.get(i);
            claims.set(i, new Claim(c.id(), "w", c.conceptId(), c.proposition(), null, null, c.status(), 1, 1,
                    "other", "fixture", "fixture", ClaimWarrant.INFERRED, c.derivationStatus(), AT, AT));
        }
        var evidence = new ArrayList<>(base.evidence());
        evidence.add(new Evidence("other-target", "w", "target", "other", EvidenceRelation.SUPPORTS,
                TARGET, 95, AT));
        var initial = new KnowledgeSnapshot("w", "signals", base.concepts(), base.sources(), claims,
                evidence, List.of(), List.of(), List.of(), base.derivations(), List.of(), List.of(), List.of(), AT);
        Path db = directory.resolve("restricted.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(initial);
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var whole = bench.workspace("w");
            assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY).answered()).isTrue();
            var narrow = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of("other"));
            assertThat(narrow.answered()).as("proof outside the allowed source: %s", narrow).isFalse();
            assertThat(narrow.abstentionReason()).contains("premise");
            assertThat(narrow.claims()).isEmpty();
            var view = bench.restrictedView(whole, Set.of("other"));
            assertThat(view.derivations()).isEmpty();
            assertThat(view.evidence()).extracting(Evidence::sourceId).containsOnly("other");
            assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY,
                    Set.of("original", "other")).answered()).isTrue();

            var alternative = new ArrayList<>(whole.derivations());
            alternative.add(link("stable", "middle"));
            var supported = bench.restrictedView(withRules(whole, alternative), Set.of("other"));
            assertThat(citable(supported, "target")).isTrue();
            assertThat(supported.derivations()).extracting(Derivation::id)
                    .containsExactlyInAnyOrder("stable-middle", "middle-target");
            assertThat(bench.workspace("w").derivations()).containsExactlyElementsOf(whole.derivations());
        }
    }

    @Test
    void retiredAssessmentItemsAreBlockedAtReadAndAtSubmission(@TempDir Path directory) {
        checkRetiredAssessment(directory.resolve("removed.sqlite"), false);
    }

    @Test
    void pendingAssessmentItemsAreBlockedAtReadAndAtSubmission(@TempDir Path directory) {
        checkRetiredAssessment(directory.resolve("repeated.sqlite"), true);
    }

    private static void checkRetiredAssessment(Path db, boolean repeated) {
        // A previous generator could persist both twins before the source changed.
        var earlier = AssessmentGenerator.generate(beforeReplacement(true, false), Set.of()).items();
        var affected = earlier.stream().filter(item -> item.conceptId().equals("target")).toList();
        assertThat(affected).hasSize(6).filteredOn(AssessmentItem::heldOut).hasSize(3);
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(fixture(repeated));
            store.recordAssessmentItems("w", earlier);
        }
        for (boolean restart : List.of(false, true)) {
            try (var bench = KnowledgeWorkbench.at(db.toString())) {
                var api = new LearningWorkbenchResource();
                api.workbench = bench;
                assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY,
                        Set.of(), "first").answered()).isTrue();
                assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY).answered()).isFalse();
                var stable = earlier.stream().filter(i -> i.conceptId().equals("stable")).toList();
                assertThat(bench.dataset("w").items()).containsAll(stable).doesNotContainAnyElementsOf(affected);
                int history = bench.outcomes("w").size();
                for (var item : affected) {
                    try (var reply = api.assess("w", new LearningWorkbenchResource.AssessRequest(
                            item.id(), TARGET, 0.8, "obsolete"))) {
                        assertThat(reply.getStatus()).isEqualTo(400);
                    }
                }
                assertThat(bench.outcomes("w")).hasSize(history);
                var valid = stable.stream().filter(i -> !i.heldOut()).findFirst().orElseThrow();
                assertThat(bench.assess("w", valid.id(), String.join(" ", valid.keyTerms()), 1, "valid")
                        .correct()).isTrue();
                if (!restart) {
                    var rebuilt = bench.generateAssessment("w");
                    assertThat(rebuilt.items()).containsAll(stable)
                            .noneMatch(item -> Set.of("middle", "target", "root").contains(item.conceptId()));
                }
                assertThat(api.assessment("w").get("items")).isEqualTo(bench.dataset("w").items());
                assertThat(bench.dataset("w").items()).containsAll(stable).doesNotContainAnyElementsOf(affected);
            }
        }
        try (var store = new KnowledgeStore(db)) {
            assertThat(store.assessmentItems("w")).containsAll(affected);
            assertThat(store.outcomes("w")).hasSize(2);
        }
    }

    @Test
    void aCorrectionCannotKeepGradingAnOldKeyOrEraseItsPriorOutcome(@TempDir Path dir) {
        Path db = dir.resolve("corrected-assessments.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(beforeReplacement(false, false));
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            bench.generateAssessment("w");
            var prior = bench.dataset("w").items();
            var old = prior.stream().filter(i -> i.conceptId().equals("root") && !i.heldOut())
                    .findFirst().orElseThrow();
            var recorded = bench.assess("w", old.id(), String.join(" ", old.keyTerms()), 1, "first");
            assertThat(recorded.correct()).isTrue();
            correctPremise(bench);
            assertThat(bench.dataset("w").items()).noneMatch(item -> item.conceptId().equals("target")
                    || item.conceptId().equals("middle") || item.id().equals(old.id()));
            var replaced = bench.generateAssessment("w").items();
            assertThat(replaced).anyMatch(item -> item.conceptId().equals("root"))
                    .noneMatch(item -> item.id().equals(old.id()));
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    bench.assess("w", old.id(), ROOT, 1, "old")).isInstanceOf(IllegalArgumentException.class);
            assertThat(bench.outcomes("w")).containsExactly(recorded);
            assertThat(bench.learningStates("w")).noneMatch(s -> s.evidenceItemIds().contains(old.id()));
        }
    }

    @Test
    void anIndependentProofKeepsBothTwinsEligible(@TempDir Path dir) {
        Path db = dir.resolve("independent.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(beforeReplacement(false, true));
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var target = bench.generateAssessment("w").items().stream()
                    .filter(i -> i.conceptId().equals("target")).toList();
            assertThat(target).hasSize(6);
            correctPremise(bench);
            assertThat(bench.dataset("w").items()).containsAll(target);
            assertThat(bench.generateAssessment("w").items()).containsAll(target);
        }
    }

    @Test
    void packagedItemsRespectTheCurrentViewEvenWithACachedPackage(@TempDir Path dir) throws Exception {
        var file = Files.writeString(dir.resolve("assessment.json"), """
                {"dataset":{"id":"local","version":1},"items":[
                  {"id":"train","dimension":"RECALL","concept":"target","prompt":"Signal?","keyTerms":["violet"]},
                  {"id":"test","dimension":"RECALL","concept":"target","prompt":"Name it.",
                   "keyTerms":["violet"],"heldOut":true},
                  {"id":"ok","dimension":"RECALL","concept":"stable","prompt":"Where?","keyTerms":["garden"]}
                ]}
                """);
        var initial = beforeReplacement(true, false);
        var cached = AssessmentDataset.load(file, initial);
        assertThat(cached.available(initial, List.of()).items()).hasSize(3);
        for (boolean repeated : List.of(false, true)) {
            var restricted = cached.available(fixture(repeated), List.of());
            assertThat(restricted.items()).extracting(AssessmentItem::id).containsExactly("ok");
            assertThat(restricted.skipped()).hasSize(2).allMatch(s -> s.contains("revalidation"));
        }
        assertThat(cached.items()).hasSize(3);
    }

    @Test
    void selectingAnotherRevisionCannotLeaveAStaleExerciseInThePlanner(@TempDir Path dir) {
        var db = dir.resolve("change.sqlite");
        var initial = beforeReplacement(true, false);
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(initial);
        }
        try (var workbench = KnowledgeWorkbench.at(db.toString())) {
            workbench.generateAssessment("w");
            var earlier = workbench.dataset("w");
            assertThat(earlier.items()).anyMatch(i -> i.conceptId().equals("target"));
            workbench.selectSourceRevision(fixture(false).sourceRevisionSelections().getLast());
            var remaining = workbench.dataset("w");
            assertThat(remaining.items()).isNotEmpty().allMatch(i -> i.conceptId().equals("stable"));
            assertThat(workbench.nextExercises("w", earlier.items().size())).isNotEmpty()
                    .allMatch(s -> s.item().conceptId().equals("stable"));
        }
    }

    @Test
    void teachBackCannotGradeAWithdrawnPackageEvenWithAZeroGainThreshold(@TempDir Path dir) {
        String workspace = "photosynthesis";
        try (var bench = KnowledgeWorkbench.at(dir.resolve("teach.sqlite").toString())) {
            var archive = bench.loadBundledPackage(workspace);
            String concept = archive.concepts().stream().filter(c -> workspace.equalsIgnoreCase(c.name()))
                    .findFirst().orElseThrow().id();
            assertThat(bench.teachBackExperiment(workspace, concept, 0).probes()).isPositive();
            var replaced = archive.claims().stream().filter(c -> concept.equals(c.conceptId()) && c.isEstablished())
                    .findFirst().orElseThrow();
            bench.refine(workspace, new KnowledgeRefiner.Refinement(concept, replaced.id(),
                    "The observation needs further review.", null, null, ClaimStatus.SUPPORTED, 0.9,
                    SourceKind.HUMAN_ASSERTION, "Review", "urn:test:review", "Review required.", 90, 90,
                    RevisionKind.CORRECTION, "Correction.", List.of(), List.of(), List.of(replaced.proposition()),
                    List.of(), null, null));
            var after = bench.teachBackExperiment(workspace, concept, 0);
            assertThat(after.probes()).isZero();
            assertThat(after.metExpectation()).isFalse();
            assertThat(after.conclusion()).contains("revalidation");
        }
    }

    @Test
    void aProvisionalCorrectionDoesNotSupplyANewAnswerKey(@TempDir Path dir) {
        Path db = dir.resolve("review.sqlite");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(beforeReplacement(false, false));
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            bench.generateAssessment("w");
            bench.refine("w", new KnowledgeRefiner.Refinement("root", "root",
                    "The glacier might be stationary.", null, null, ClaimStatus.HYPOTHESIS, 0.4,
                    SourceKind.HUMAN_ASSERTION, "Unconfirmed reading", "urn:test:unconfirmed",
                    "Pending independent review.", 40, 40, RevisionKind.CORRECTION,
                    "The observation requires review.", List.of(), List.of(), List.of(ROOT), List.of(), null, null));
            assertThat(bench.generateAssessment("w").items()).isNotEmpty()
                    .allMatch(item -> item.conceptId().equals("stable"));
            assertThat(bench.dataset("w").items()).isNotEmpty()
                    .allMatch(item -> item.conceptId().equals("stable"));
        }
    }

    @Test
    void missingRuleSuspendsInferenceDespiteStoredVerdictAndSource(@TempDir Path dir) {
        for (boolean selected : List.of(false, true)) {
            Path db = dir.resolve("missing-" + selected + ".sqlite");
            var original = beforeReplacement(selected, false);
            var earlier = AssessmentGenerator.generate(original, Set.of()).items();
            var key = earlier.stream().filter(i -> "target".equals(i.conceptId())).findFirst().orElseThrow();
            try (var store = new KnowledgeStore(db)) {
                store.importWorkspace(withRules(original, List.of()));
                store.recordAssessmentItems("w", earlier);
            }
            for (boolean reopened : List.of(false, true)) {
                try (var bench = KnowledgeWorkbench.at(db.toString())) {
                    var archive = bench.workspace("w");
                    assertThat(archive.claims()).anyMatch(c -> "target".equals(c.id())
                            && c.derivationStatus() == DerivationStatus.DERIVED_VALID && c.isEstablished());
                    assertThat(archive.evidence()).anyMatch(e -> "target".equals(e.claimId()));
                    var answer = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY);
                    assertThat(answer.answered()).isFalse();
                    assertThat(answer.abstentionReason()).contains("rule", "revalidation");
                    if (selected) {
                        assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY,
                                Set.of(), "first").answered()).isFalse();
                    }
                    var active = bench.dataset("w").items();
                    assertThat(active).noneMatch(i -> i.conceptId().equals("target"))
                            .anyMatch(i -> i.conceptId().equals("stable"));
                    org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                            () -> bench.assess("w", key.id(), TARGET, 1, "missing"));
                    assertThat(bench.outcomes("w")).isEmpty();
                    assertThat(bench.generateAssessment("w").items())
                            .noneMatch(i -> i.conceptId().equals("target"));
                    if (!reopened) correctPremise(bench);
                }
            }
        }
    }

    @Test
    void aRuleWithNoRecordedPremiseCannotReplaceAMissingRule() {
        var rule = link("middle", "target");
        var empty = new Derivation(rule.id(), rule.workspaceId(), rule.ruleId(), rule.ruleName(),
                rule.connective(), rule.conclusionClaimId(), List.of(), rule.status(), rule.recordedAt());
        var archive = withRules(beforeReplacement(false, false), List.of(empty));
        assertThat(citable(SourceRevisionView.project(archive, null), "target")).isFalse();
    }

    @Test
    void missingIntermediateRuleHoldsDependentsButAnIndependentCompleteProofSurvives() {
        for (boolean selected : List.of(false, true)) {
            var base = beforeReplacement(selected, false);
            var sole = link("middle", "target");
            var blocked = SourceRevisionView.project(withRules(base, List.of(sole)), null);
            assertThat(citable(blocked, "middle")).isFalse();
            assertThat(citable(blocked, "target")).isFalse();
            assertThat(citable(blocked, "stable")).isTrue();
            var alternate = withRules(base, List.of(sole, link("stable", "target")));
            var current = SourceRevisionView.project(alternate, null);
            assertThat(citable(current, "middle")).isFalse();
            assertThat(citable(current, "target")).isTrue();
            assertThat(AssessmentGenerator.generate(alternate, Set.of()).items())
                    .anyMatch(i -> i.conceptId().equals("target"))
                    .noneMatch(i -> i.conceptId().equals("middle"));
            assertThat(citable(SourceRevisionView.project(current, null), "target")).isTrue();
        }
    }

    @Test
    void theRuleNeedsAnAffirmativeCheckBeforePracticeCanResume(@TempDir Path dir) {
        Path db = dir.resolve("rule.sqlite");
        var original = beforeReplacement(false, false);
        var earlier = AssessmentGenerator.generate(original, Set.of()).items();
        var key = earlier.stream().filter(i -> "target".equals(i.conceptId())).findFirst().orElseThrow();
        var proof = link("stable", "target");
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(withRules(original, List.of()));
            store.recordAssessmentItems("w", earlier);
        }
        for (var verdict : List.of(DerivationStatus.UNDECIDED, DerivationStatus.DERIVED_INVALID,
                DerivationStatus.DERIVED_VALID)) {
            try (var store = new KnowledgeStore(db)) {
                store.recordDerivation(new Derivation(proof.id(), "w", proof.ruleId(), proof.ruleName(),
                        proof.connective(), proof.conclusionClaimId(), proof.premiseClaimIds(), verdict, AT));
            }
            try (var bench = KnowledgeWorkbench.at(db.toString())) {
                boolean checked = verdict == DerivationStatus.DERIVED_VALID;
                assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY).answered())
                        .as("rule %s", verdict).isEqualTo(checked);
                assertThat(bench.dataset("w").items().contains(key)).isEqualTo(checked);
                assertThat(bench.workspace("w").claims()).anyMatch(c -> "target".equals(c.id())
                        && c.derivationStatus() == DerivationStatus.DERIVED_VALID);
            }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "missing", "dependent", "replaced", "repeated", "corrected", "original", "alternate"})
    void lessonsRespectCurrentProofsAcrossRestarts(String mode, @TempDir Path dir) throws Exception {
        var initial = beforeReplacement(true, false);
        var snapshot = switch (mode) {
            case "missing" -> withRules(initial, List.of());
            case "dependent" -> withRules(initial, List.of(link("middle", "target")));
            case "alternate" -> withRules(initial, List.of(link("middle", "target"), link("stable", "target")));
            case "replaced", "repeated" -> fixture(mode.equals("repeated"));
            default -> initial;
        };
        var path = dir.resolve("lesson.sqlite");
        try (var store = new KnowledgeStore(path)) {
            store.importWorkspace(snapshot);
            store.recordAssessmentItems("w", AssessmentGenerator.generate(initial, Set.of()).items());
        }
        if (mode.equals("corrected")) {
            try (var bench = KnowledgeWorkbench.at(path.toString())) {
                correctPremise(bench);
            }
        }
        boolean confirmed = Set.of("original", "alternate").contains(mode);
        for (int i = 0; i < 2; i++) try (var bench = KnowledgeWorkbench.at(path.toString())) {
            var resource = new LearningWorkbenchResource();
            resource.workbench = bench;
            try (var response = resource.teachingPlan("w", "target", "INTRODUCTORY")) {
                assertThat(response.getStatus()).isEqualTo(200);
                var plan = (TeachingPlan) response.getEntity();
                assertThat(plan.steps()).extracting(TeachingStep::statement)
                        .isEqualTo(confirmed ? List.of(TARGET) : List.of());
                var json = new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(plan);
                if (confirmed) {
                    assertThat(json.path("warning").asText("")).isEmpty();
                } else {
                    assertThat(plan.sourceIds()).isEmpty();
                    assertThat(json.path("warning").asText()).contains("revalidation");
                    assertThat(json.toString()).doesNotContain("violet signal");
                }
            }
            try (var absent = resource.teachingPlan("w", "absent", "INTRODUCTORY")) {
                assertThat(absent.getStatus()).isEqualTo(404);
            }
            assertThat(bench.teachingPlan("w", "stable", AbstractionLevel.INTRODUCTORY).size()).isOne();
            if (!confirmed) {
                var dataset = AssessmentDataset.withAdditionalItems(bench.dataset("w"),
                        AssessmentGenerator.generate(initial, Set.of()).items());
                var stale = new TeachingComposer(initial, dataset).compose("target", AbstractionLevel.INTRODUCTORY);
                assertThat(new TeachBackEvaluator().run(stale, dataset, bench.workspace("w"), 0).itemsMeasured())
                        .as("an earlier plan cannot authorize its own answer key").isZero();
            }
            var grade = bench.teachBack("w", "target", AbstractionLevel.INTRODUCTORY, 0);
            assertThat(grade.itemsMeasured()).isEqualTo(confirmed ? 3 : 0);
            if (!confirmed) {
                assertThat(grade.metExpectation()).isFalse();
                assertThat(grade.conclusion()).contains("revalidation");
                assertThat(bench.teachBackExperiment("w", "target", 0).metExpectation()).isFalse();
            }
            assertThat(bench.workspace("w").claims()).anyMatch(c -> c.proposition().equals(TARGET));
            assertThat(bench.outcomes("w")).isEmpty();
        }
    }

    @Test
    void aMixedLessonRebuildsStepsAndCitationsFromTheSurvivingProof(@TempDir Path dir) {
        var base = beforeReplacement(true, false);
        var claims = new ArrayList<>(base.claims());
        String safe = "The lighthouse is located on a basalt cliff.";
        claims.add(new Claim("location", "w", "target", safe, null, null, ClaimStatus.VERIFIED, 1.0,
                1, "other", "fixture", "fixture", ClaimWarrant.TESTIMONY, DerivationStatus.NOT_DERIVED, AT, AT));
        var links = new ArrayList<>(base.evidence());
        links.add(new Evidence("location-link", "w", "location", "other", EvidenceRelation.SUPPORTS, safe, 99, AT));
        var shared = new Representation("stale", "w", "target", AbstractionLevel.INTRODUCTORY,
                "student", TARGET + " " + safe, null, List.of(), List.of(TARGET, safe), List.of(),
                List.of(), List.of(), null, 1.0, AT);
        var archive = new KnowledgeSnapshot("w", base.workspaceName(), base.concepts(), base.sources(), claims,
                links, List.of(shared), base.prerequisites(), base.revisions(), List.of(), base.contradictions(),
                base.goals(), base.sourceRevisionSelections(), AT);
        var path = dir.resolve("partial.sqlite");
        try (var store = new KnowledgeStore(path)) {
            store.importWorkspace(archive);
            store.recordAssessmentItems("w", AssessmentGenerator.generate(base, Set.of()).items());
        }
        try (var bench = KnowledgeWorkbench.at(path.toString())) {
            var plan = bench.teachingPlan("w", "target", AbstractionLevel.MECHANISTIC);
            assertThat(plan.steps()).singleElement().satisfies(step -> {
                assertThat(step.statement()).isEqualTo(safe);
                assertThat(step.exercise()).isNotBlank();
                assertThat(step.sourceIds()).containsExactly("other");
            });
            assertThat(plan.sourceIds()).containsExactly("other");
            assertThat(plan.toString()).contains("revalidation").doesNotContain("violet signal");
            assertThat(bench.teachBack("w", "target", AbstractionLevel.INTRODUCTORY, 0).outcomes()).isEmpty();
            assertThat(bench.teachBackExperiment("w", "target", 0).probes()).isZero();
            bench.generateAssessment("w");
        }
        try (var bench = KnowledgeWorkbench.at(path.toString())) {
            var result = bench.teachBack("w", "target", AbstractionLevel.INTRODUCTORY, 0);
            assertThat(result.itemsMeasured()).isPositive();
            assertThat(bench.dataset("w").items()).filteredOn(i -> i.conceptId().equals("target"))
                    .isNotEmpty().noneMatch(i -> i.keyTerms().contains("violet"));
            assertThat(bench.workspace("w").representations()).contains(shared);
        }
    }
}
