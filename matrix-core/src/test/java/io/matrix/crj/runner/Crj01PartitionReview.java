package io.matrix.crj.runner;

import io.matrix.knowledge.EvidenceRelation;
import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.acquisition.DocumentImporter;

import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Evaluator-side structural checks for the OD-081 internal pilot (§5.4).
 * There is no case generator here. Never submit the inputs to a solver.
 * The caller owns corpus licensing, exclusion inventory completeness,
 * semantics, difficulty, independent scoring and actual storage isolation.
 */
final class Crj01PartitionReview {
    enum Previous { DEVELOPMENT, CONCEPT_TO_ACTION, EPISTEMIC, JOURNEY_DEV, TRAINING }
    enum Kind { POSITIVE, UNSUPPORTED_PREMISE, FALSE_CLAIM, AMBIGUOUS_NAME, CONTRADICTION }
    enum Issue { MISSING_HISTORY, INVALID_SIZE, REUSED_ID, REUSED_KEY, REPEATED_QUESTION,
                 SHARED_PHRASE, SHARED_GOLD, MISSING_CLASS, INVALID_SPAN, UNBOUND_CLAIM,
                 REUSED_DOCUMENT, UNBOUND_DOCUMENT }

    /** Include assertions, disputed premises and teach-back transfer text in texts. */
    record History(List<String> texts, Set<String> propositions, Set<String> actionKeys,
                   Set<String> documentDigests) {
        History {
            texts = List.copyOf(texts);
            propositions = Set.copyOf(propositions);
            actionKeys = Set.copyOf(actionKeys);
            documentDigests = Set.copyOf(documentDigests);
        }
    }

    record Span(String digest, String sourceId, String claimId, int startByte, String proposition) {}
    record Item(String id, Kind kind, String question, String actionKey, List<Span> spans) {
        Item { spans = List.copyOf(spans); }
    }
    record Report(int cases, List<Issue> issues) {
        Report { issues = List.copyOf(issues); }
    }

    private Crj01PartitionReview() {}

    static Report inspect(List<Item> pilot, Map<Previous, History> exclusions,
                          KnowledgeSnapshot imported, Map<String, byte[]> documents)
            throws NoSuchAlgorithmException {
        Set<Issue> issues = EnumSet.noneOf(Issue.class);
        Set<String> questions = new HashSet<>();
        Set<String> phrases = new HashSet<>();
        Set<String> keys = new HashSet<>();
        Set<String> oldGold = new HashSet<>();
        Set<String> oldDocuments = new HashSet<>();
        Set<String> ids = new HashSet<>();
        Set<Kind> classes = EnumSet.noneOf(Kind.class);
        for (var group : Previous.values()) {
            var source = exclusions.get(group);
            if (source == null) {
                issues.add(Issue.MISSING_HISTORY);
                continue;
            }
            if (source.texts().isEmpty() || source.texts().stream().anyMatch(s -> normalize(s).isEmpty())
                    || source.propositions().isEmpty() || source.propositions().stream().anyMatch(String::isBlank)
                    || source.documentDigests().isEmpty() || source.documentDigests().stream().anyMatch(d -> !d.matches("[0-9a-f]{64}"))
                    || source.actionKeys().stream().anyMatch(String::isBlank)
                    || group == Previous.JOURNEY_DEV && source.actionKeys().isEmpty()) {
                // Even a partial inventory can still establish overlap.
                issues.add(Issue.MISSING_HISTORY);
            }
            for (String text : source.texts()) {
                questions.add(normalize(text));
                phrases.addAll(phrases(text));
            }
            source.actionKeys().stream().map(String::strip).forEach(keys::add);
            oldGold.addAll(source.propositions());
            oldDocuments.addAll(source.documentDigests());
        }
        if (oldGold.isEmpty() || oldDocuments.isEmpty()) issues.add(Issue.MISSING_HISTORY);
        if (pilot.size() != Crj01EvaluationReview.pilotSeeds().size()) issues.add(Issue.INVALID_SIZE);
        String workspace = imported.workspaceId();
        if (workspace == null || workspace.isBlank()) throw new IllegalArgumentException("workspace required");
        // Compare both directions. An undeclared source can change what the
        // solver reads even if every submitted gold span is bound correctly.
        for (var source : imported.sources()) {
            String digest = source.contentHash();
            if (oldDocuments.contains(digest)) issues.add(Issue.REUSED_DOCUMENT);
            if (digest == null || !documents.containsKey(digest) || !workspace.equals(source.workspaceId())
                    || !DocumentImporter.sourceId(workspace, digest).equals(source.id())) {
                issues.add(Issue.UNBOUND_DOCUMENT);
            }
        }
        for (var entry : documents.entrySet()) {
            String digest = entry.getKey();
            if (oldDocuments.contains(digest)) issues.add(Issue.REUSED_DOCUMENT);
            if (!Crj01FreezeRecord.sha256(entry.getValue()).equals(digest)
                    || imported.sources().stream().filter(s -> workspace.equals(s.workspaceId())
                    && digest.equals(s.contentHash())
                    && DocumentImporter.sourceId(workspace, digest).equals(s.id())).count() != 1) {
                issues.add(Issue.UNBOUND_DOCUMENT);
            }
        }
        for (Item item : pilot) {
            if (item.kind() != null) classes.add(item.kind());
            if (item.id() == null || item.id().isBlank() || !ids.add(item.id().strip())) issues.add(Issue.REUSED_ID);
            if (item.actionKey() == null || item.actionKey().isBlank() || !keys.add(item.actionKey().strip())) {
                issues.add(Issue.REUSED_KEY);
            }
            String question = normalize(item.question());
            if (question.isEmpty() || !questions.add(question)) issues.add(Issue.REPEATED_QUESTION);
            var sequence = phrases(item.question());
            if (!java.util.Collections.disjoint(phrases, sequence)) issues.add(Issue.SHARED_PHRASE);
            phrases.addAll(sequence);
            if (item.spans().isEmpty()) issues.add(Issue.INVALID_SPAN);
            for (Span span : item.spans()) {
                if (span.digest() == null || span.proposition() == null || span.proposition().isBlank()) {
                    issues.add(Issue.INVALID_SPAN);
                    continue;
                }
                if (oldGold.contains(span.proposition())) issues.add(Issue.SHARED_GOLD);
                byte[] bytes = documents.get(span.digest());
                byte[] quote = span.proposition().getBytes(StandardCharsets.UTF_8);
                int start = span.startByte();
                if (bytes == null || start < 0 || start > bytes.length - quote.length
                        || !Arrays.equals(bytes, start, start + quote.length, quote, 0, quote.length)) {
                    issues.add(Issue.INVALID_SPAN);
                }
                if (!DocumentImporter.sourceId(workspace, span.digest()).equals(span.sourceId())
                        || !DocumentImporter.claimId(workspace, span.digest(), span.proposition()).equals(span.claimId())
                        || imported.claims().stream().filter(c -> workspace.equals(c.workspaceId())
                        && c.id().equals(span.claimId()) && span.sourceId().equals(c.introducedBySourceId())
                        && span.proposition().equals(c.proposition())).count() != 1
                        || imported.evidence().stream().noneMatch(link ->
                        workspace.equals(link.workspaceId()) && span.claimId().equals(link.claimId())
                                && span.sourceId().equals(link.sourceId())
                                && link.relation() == EvidenceRelation.SUPPORTS
                                && span.proposition().equals(link.excerpt()))) {
                    issues.add(Issue.UNBOUND_CLAIM);
                }
            }
        }
        if (!classes.equals(EnumSet.allOf(Kind.class)) || pilot.stream().anyMatch(i -> i.kind() == null)) {
            issues.add(Issue.MISSING_CLASS);
        }
        return new Report(pilot.size(), List.copyOf(issues));
    }

    private static String normalize(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static Set<String> phrases(String text) {
        Set<String> sequences = new HashSet<>();
        String normalized = normalize(text);
        // Preserve the original builder's ASCII tokenization as a second veto.
        for (String line : List.of(normalized, normalized.replaceAll("[^a-z0-9]+", " ").strip())) {
            var words = Arrays.asList(line.split(" "));
            for (int i = 4; i <= words.size(); i++) sequences.add(String.join(" ", words.subList(i - 4, i)));
        }
        return sequences;
    }
}
