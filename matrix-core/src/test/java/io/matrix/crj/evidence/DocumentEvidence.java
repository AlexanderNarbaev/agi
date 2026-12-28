package io.matrix.crj.evidence;

import io.matrix.crj.evidence.SourceSpanOracle.CitedClaim;
import io.matrix.crj.evidence.SourceSpanOracle.GoldCase;
import io.matrix.crj.evidence.SourceSpanOracle.ServedAnswer;
import io.matrix.crj.evidence.SourceSpanOracle.Verdict;
import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.Source;
import io.matrix.knowledge.acquisition.DocumentImporter;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Binds the DEV oracle and citation counts to the same import in one isolated workspace. */
public final class DocumentEvidence {
    private final Path corpus;
    private final KnowledgeSnapshot snapshot;

    public DocumentEvidence(Path corpus, KnowledgeSnapshot snapshot) {
        this.corpus = corpus;
        this.snapshot = snapshot;
    }

    /** All raw citations remain visible. Each verified gold proposition earns credit at most once. */
    public record Assessment(Verdict verdict, int citations, int matched) {}

    /** Resolve by import identity, never by a text fragment shared between documents. */
    public Source source(String file, String digest) {
        String workspace = snapshot.workspaceId();
        String id = DocumentImporter.sourceId(workspace, digest);
        return snapshot.sources().stream()
                .filter(s -> workspace.equals(s.workspaceId()) && id.equals(s.id()))
                .filter(s -> file.equals(s.title()) && digest.equals(s.contentHash()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unbound import for " + file));
    }

    public Assessment score(GoldCase gold, ServedAnswer served) {
        String workspace = snapshot.workspaceId();
        String digest = gold.corpusSha256();
        String sourceId = source(gold.corpusFile(), digest).id();
        Map<String, String> ids = new HashMap<>();
        for (var claim : snapshot.claims()) {
            if (workspace.equals(claim.workspaceId()) && sourceId.equals(claim.introducedBySourceId())
                    && DocumentImporter.claimId(workspace, digest, claim.proposition()).equals(claim.id())) {
                ids.put(claim.proposition(), claim.id());
            }
        }

        // v1 provenance IDs were frozen in another workspace. The file and digest bind the
        // refuting source here. Never rewrite the source actually stated by the respondent.
        String expected = gold.expectedProvenance();
        var local = new GoldCase(gold.caseId(), gold.corpusFile(), digest, gold.goldPropositions(),
                gold.goldClaimIds(), gold.positive(), gold.expectedField(), gold.expectedDisposition(),
                expected == null || expected.isBlank() ? null : sourceId);
        var verified = served.cited().stream()
                .filter(c -> sourceId.equals(c.sourceId()) && c.claimId() != null
                        && c.claimId().equals(ids.get(c.proposition())))
                .toList();
        var answer = new ServedAnswer(served.actionDisposition(), served.epistemicDisposition(),
                served.premiseStatus(), verified, served.refutingSourceIds());
        var verdict = new SourceSpanOracle(corpus, ids).score(local, answer);
        int matched = switch (verdict.outcome()) {
            case CORPUS_CHANGED, GOLD_NOT_IN_CORPUS -> 0;
            default -> (int) verified.stream().map(CitedClaim::proposition)
                    .filter(gold.goldPropositions()::contains).distinct().count();
        };
        return new Assessment(verdict, served.cited().size(), matched);
    }
}
