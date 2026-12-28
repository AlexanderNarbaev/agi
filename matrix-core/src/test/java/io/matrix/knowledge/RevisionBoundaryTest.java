package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Exercise the resource handlers against a real workspace, including its persisted history. */
class RevisionBoundaryTest {
    private static final String AT = "2026-12-28T00:00:00Z";
    private static final String ROOT = "The coastal radar detects a storm.";
    private static final String STABLE = "The harbour receives a distress call.";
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

    private static Evidence evidence(String id, String source, String text) {
        return new Evidence(id + "-" + source, "w", id, source, EvidenceRelation.SUPPORTS, text, 95, AT);
    }

    private static Path seed(Path directory, boolean repeated, boolean alternative) {
        Path db = directory.resolve("signals.sqlite");
        var claims = List.of(claim("root", ROOT, "first"), claim("stable", STABLE, "radio"),
                claim("target", TARGET, null));
        var concepts = claims.stream().map(c -> new Concept(c.id(), "w", c.id(), c.proposition(), "dev", AT)).toList();
        var evidence = new ArrayList<>(List.of(evidence("root", "first", ROOT),
                evidence("stable", "radio", STABLE), evidence("target", "first", TARGET)));
        if (repeated) evidence.add(evidence("root", "second", ROOT));
        var rule = new Derivation("rule", "w", "warning", "warning",
                alternative ? Derivation.Connective.OR : Derivation.Connective.IMPLIES, "target",
                alternative ? List.of("root", "stable") : List.of("root"), DerivationStatus.DERIVED_VALID, AT);
        var archive = new KnowledgeSnapshot("w", "signals", concepts,
                List.of(source("first", ROOT + " " + TARGET), source("second", repeated ? ROOT : "Updated."),
                        source("radio", STABLE)), claims, evidence, List.of(), List.of(), List.of(),
                List.of(rule), List.of(), List.of(), List.of(
                        new SourceRevisionSelection("old", "w", "survey", "first", "hash-first", null),
                        new SourceRevisionSelection("new", "w", "survey", "second", "hash-second", "old")), AT);
        try (var store = new KnowledgeStore(db)) {
            store.importWorkspace(archive);
        }
        return db;
    }

    @Test
    void reasonMustNotOverwriteTheOriginalDisjunctionWithItsCurrentBranch(@TempDir Path directory) {
        Path db = seed(directory, false, true);
        List<Derivation> original;
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            original = bench.workspace("w").derivations();
            var resource = new LearningWorkbenchResource();
            resource.workbench = bench;
            try (var response = resource.reason("w", new LearningWorkbenchResource.AskRequest(STABLE, null))) {
                assertThat(response.getStatus()).isEqualTo(200);
                var result = (ReasoningEngine.Result) response.getEntity();
                assertThat(result.answered()).isTrue();
                assertThat(result.derivations()).singleElement().satisfies(rule -> {
                    assertThat(rule.premiseClaimIds()).containsExactly("stable");
                    assertThat(rule.valid()).isTrue();
                });
            }
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var archive = bench.workspace("w");
            assertThat(archive.derivations()).isEqualTo(original);
            assertThat(SourceRevisionView.project(archive, "old").derivations()).singleElement()
                    .satisfies(rule -> assertThat(rule.premiseClaimIds()).containsExactly("root", "stable"));
            assertThat(bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), "old")
                    .claims()).extracting(Claim::id).contains("target");
        }
    }

    private static PremiseAssessment.Finding assess(KnowledgeWorkbench bench, String assertion) {
        var resource = new LearningCycleResource();
        resource.workbench = bench;
        try (var response = resource.assess("w", new LearningCycleResource.AssertionRequest(assertion))) {
            assertThat(response.getStatus()).isEqualTo(200);
            var result = (PremiseAssessment.Assessment) response.getEntity();
            assertThat(result.promoted()).isFalse();
            assertThat(result.findings()).hasSize(1);
            return result.findings().getFirst();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void assessExplainsAWithdrawnPremiseAndCannotCiteTheArchive(boolean repeated, @TempDir Path directory) {
        Path db = seed(directory, repeated, false);
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var answer = bench.ask("w", QUESTION, AbstractionLevel.INTRODUCTORY);
            assertThat(answer.answered()).isFalse();
            assertThat(answer.abstentionReason()).contains("premise", "revalidation");
            var finding = assess(bench, TARGET);
            assertThat(finding.verdict()).isIn(PremiseAssessment.Verdict.UNSUPPORTED,
                    PremiseAssessment.Verdict.UNRESOLVED);
            assertThat(finding.reason()).isEqualTo(answer.abstentionReason());
            assertThat(finding.evidence()).isEmpty();
            assertThat(PremiseAssessment.assessPremise(bench, "w", finding.premise())).isEqualTo(finding);
            assertThat(assess(bench, STABLE).verdict()).isEqualTo(PremiseAssessment.Verdict.SUPPORTED);
            if (repeated) assertThat(assess(bench, ROOT).reason()).contains("revalidation");
        }
    }

    @Test
    void assessStillAcceptsAnIndependentCompleteProof(@TempDir Path directory) {
        Path db = seed(directory, true, true);
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var finding = assess(bench, TARGET);
            assertThat(finding.verdict()).isEqualTo(PremiseAssessment.Verdict.SUPPORTED);
            assertThat(finding.evidence()).extracting(PremiseAssessment.EvidenceRef::claimId).contains("target");
            assertThat(finding.evidence()).extracting(PremiseAssessment.EvidenceRef::sourceId).doesNotContain("first");
        }
    }

    private static void transfer(Path db) {
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var resource = new LearningWorkbenchResource();
            resource.workbench = bench;
            try (var response = resource.transfer("w", "receiver")) {
                assertThat(response.getStatus()).isEqualTo(200);
                var result = (KnowledgeTransfer.TransferResult) response.getEntity();
                assertThat(result.toWorkspace()).isEqualTo("receiver");
                assertThat(result.claims()).isEqualTo(3);
            }
        }
    }

    private static String claimId(KnowledgeSnapshot snapshot, String proposition) {
        return snapshot.claims().stream().filter(c -> proposition.equals(c.proposition()))
                .findFirst().orElseThrow().id();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void transferPreservesCurrentHoldAndHistoricalAnswer(boolean repeated, @TempDir Path directory) {
        Path db = seed(directory, repeated, false);
        transfer(db);
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var moved = bench.workspace("receiver");
            var events = moved.sourceRevisionSelections();
            assertThat(events).hasSize(2).allMatch(e -> "receiver".equals(e.workspaceId())
                    && "survey".equals(e.documentKey()));
            assertThat(events).extracting(SourceRevisionSelection::eventId).doesNotContain("old", "new");
            var old = events.stream().filter(e -> e.previousEventId() == null).findFirst().orElseThrow();
            var next = events.stream().filter(e -> old.eventId().equals(e.previousEventId())).findFirst().orElseThrow();
            assertThat(old.contentHash()).isEqualTo("hash-first");
            assertThat(next.contentHash()).isEqualTo("hash-second");
            assertThat(events).extracting(SourceRevisionSelection::sourceId).doesNotContain("first", "second");
            for (var event : events) {
                assertThat(moved.sources()).anyMatch(s -> s.id().equals(event.sourceId())
                        && s.contentHash().equals(event.contentHash()));
            }
            var root = claimId(moved, ROOT);
            var target = claimId(moved, TARGET);
            assertThat(moved.derivations()).singleElement().satisfies(rule -> {
                assertThat(rule.id()).isNotEqualTo("rule");
                assertThat(rule.conclusionClaimId()).isEqualTo(target);
                assertThat(rule.premiseClaimIds()).containsExactly(root);
            });
            assertThat(bench.ask("receiver", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), old.eventId())
                    .claims()).extracting(Claim::id).contains(target);
            var answer = bench.ask("receiver", QUESTION, AbstractionLevel.INTRODUCTORY);
            assertThat(answer.answered()).isFalse();
            assertThat(answer.abstentionReason()).contains("premise", "revalidation");
            assertThat(bench.ask("receiver", QUESTION, AbstractionLevel.INTRODUCTORY, Set.of(), next.eventId())
                    .abstentionReason()).isEqualTo(answer.abstentionReason());
            assertThat(bench.workspace("w").sourceRevisionSelections())
                    .extracting(SourceRevisionSelection::eventId).containsExactlyInAnyOrder("old", "new");
        }
    }

    @Test
    void transferRetainsBothBranchesAndStillAllowsTheCurrentProof(@TempDir Path directory) {
        Path db = seed(directory, true, true);
        transfer(db);
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var moved = bench.workspace("receiver");
            var stable = claimId(moved, STABLE);
            assertThat(moved.derivations()).singleElement().satisfies(rule -> {
                assertThat(rule.connective()).isEqualTo(Derivation.Connective.OR);
                assertThat(rule.premiseClaimIds()).containsExactly(claimId(moved, ROOT), stable);
            });
            assertThat(SourceRevisionView.project(moved, null).derivations()).singleElement()
                    .satisfies(rule -> assertThat(rule.premiseClaimIds()).containsExactly(stable));
            assertThat(bench.ask("receiver", QUESTION, AbstractionLevel.INTRODUCTORY)
                    .claims()).extracting(Claim::id).contains(claimId(moved, TARGET));
        }
    }

    @Test
    void unresolvedRevisionEvidenceRejectsTransferWithoutCreatingAWorkspace(@TempDir Path directory) {
        Path db = seed(directory, true, false);
        try (var store = new KnowledgeStore(db)) {
            var revision = new KnowledgeRevision("broken", "w", "claim", "root", RevisionKind.CORRECTION,
                    "Check the original", List.of(), List.of(), List.of(), List.of(), List.of("missing"), AT);
            store.applyChanges("w", new KnowledgeChanges(List.of(), List.of(), List.of(), List.of(), List.of(revision)));
        }
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var resource = new LearningWorkbenchResource();
            resource.workbench = bench;
            try (var response = resource.transfer("w", "receiver")) {
                assertThat(response.getStatus()).isBetween(400, 499);
            }
        }
        try (var store = new KnowledgeStore(db)) {
            assertThat(store.workspaces()).doesNotContain("receiver");
            assertThat(store.isWorkspaceEmpty("receiver")).isTrue();
            assertThat(store.workspaceSnapshots("receiver")).isEmpty();
            assertThat(store.revisions("w")).extracting(KnowledgeRevision::id).containsExactly("broken");
            assertThat(store.sourceRevisionSelections("w")).hasSize(2);
        }
    }
}
