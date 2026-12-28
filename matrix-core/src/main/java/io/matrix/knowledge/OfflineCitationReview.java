package io.matrix.knowledge;

import io.matrix.contract.Provenance;
import io.matrix.knowledge.OfflineEvidenceComparison.CurrentView;
import io.matrix.knowledge.OfflineEvidenceComparison.Input;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * EPISTEMIC.13. A reader can join each row to independently retained gold after selection.
 * Rank follows the diagnostic floor-zero answer, including its concept bridge. Direct coverage
 * comes from the retriever's relevance API. These two signals can differ. All proposals are for
 * review only. They leave the citation floor, answer, conflicts and support score untouched.
 */
public final class OfflineCitationReview {
    private OfflineCitationReview() {}

    public enum Mode { REFERENCE, ADD_RANKED, ADD_VALID_PREMISES_FIRST, ADD_SAME_SEGMENT_FIRST }

    public record Row(String claimId, ClaimStatus status, List<String> supportingSources,
            Integer rank, Double directCoverage, boolean citedByRetriever, List<String> derivationIds,
            String sameSegmentAnchor) {}

    public record Selection(Mode mode, List<String> additionalReviewIds) {}

    public record Report(QuestionDemand.Kind demand, PremiseSemantics.Status premise,
            boolean reviewEligible, List<Row> rows, List<Selection> selections) {}

    static Report compare(CurrentView view, Input input) {
        KnowledgeSnapshot current = view.snapshot;
        KnowledgeStatistics stats = KnowledgeStatistics.of(current);
        KnowledgeRetriever reader = new KnowledgeRetriever(current, current, stats, stats,
                input.minimumCoverage(), Map.of());
        Answer reference = reader.answer(input.question(), input.level());
        Answer ranking = new KnowledgeRetriever(current, current, stats, stats, 0.0, Map.of())
                .answer(input.question(), input.level());
        var relevance = reader.relevance(input.question());
        Map<String, Integer> ranks = new HashMap<>();
        for (int i = 0; i < ranking.claims().size(); i++) {
            ranks.putIfAbsent(ranking.claims().get(i).id(), i + 1);
        }
        Set<String> cited = new HashSet<>();
        reference.claims().forEach(claim -> cited.add(claim.id()));
        var unmatched = new HashSet<>(reference.unmatchedTerms());
        var terms = QuestionDemand.contentTerms(input.question());
        var demand = QuestionDemand.analyse(input.question(), unmatched, terms,
                QuestionDemand.coverage(unmatched, terms) > 0);
        var premise = PremiseSemantics.resolve(current, input.question(), reference.claims());
        boolean eligible = reference.answered() && demand.answerable()
                && demand.demandCoverage() >= QuestionDemand.MINIMUM_DEMAND_COVERAGE
                && !premise.refuses() && premise.conflicts().isEmpty()
                && (premise.status() == PremiseSemantics.Status.NO_PREMISE
                    || premise.status() == PremiseSemantics.Status.SUPPORTED);

        // One hop through a recorded, valid derivation. No transitive search, inferred
        // entailment or propagation of the conclusion's standing to its premises.
        Map<String, Set<String>> dependencies = new HashMap<>();
        for (Derivation rule : current.derivations()) {
            if (rule.valid() && rule.connective() != null && cited.contains(rule.conclusionClaimId())
                    && view.established(rule.conclusionClaimId())
                    && !rule.premiseClaimIds().contains(rule.conclusionClaimId())
                    && (!rule.connective().usesFirstPremiseOnly() || rule.premiseClaimIds().size() == 1)
                    && rule.premiseClaimIds().stream().allMatch(view::established)) {
                for (String id : rule.premiseClaimIds()) {
                    dependencies.computeIfAbsent(id, ignored -> new TreeSet<>()).add(rule.id());
                }
            }
        }
        // A document without derivations can still carry an exact source-segment link.
        // This supplies a retrieval candidate only. Its location cannot establish its truth.
        Map<Segment, String> anchors = new HashMap<>();
        for (Claim claim : reference.claims()) {
            Segment segment = segment(view, claim);
            if (segment != null) {
                anchors.putIfAbsent(segment, claim.id());
            }
        }
        Map<String, String> neighbors = new HashMap<>();
        List<Row> rows = new ArrayList<>();
        for (String id : new TreeSet<>(view.claims.keySet())) {
            Segment segment = segment(view, view.claims.get(id));
            if (!cited.contains(id) && segment != null && anchors.containsKey(segment)) {
                neighbors.put(id, anchors.get(segment));
            }
            rows.add(new Row(id, view.claims.get(id).status(), view.sources(id), ranks.get(id),
                    relevance.coverage().get(id), cited.contains(id),
                    List.copyOf(dependencies.getOrDefault(id, Set.of())), neighbors.get(id)));
        }

        List<Selection> selections = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            Set<String> additional = new LinkedHashSet<>();
            if (eligible && input.citationBudget() > 0 && mode != Mode.REFERENCE) {
                Set<String> priority = switch (mode) {
                    case ADD_VALID_PREMISES_FIRST -> dependencies.keySet();
                    case ADD_SAME_SEGMENT_FIRST -> neighbors.keySet();
                    default -> Set.of();
                };
                priority.stream().filter(id -> !cited.contains(id))
                        .sorted(Comparator.<String>comparingInt(id -> ranks.getOrDefault(id, Integer.MAX_VALUE))
                                .thenComparing(Comparator.naturalOrder()))
                        .limit(input.citationBudget()).forEach(additional::add);
                for (Claim claim : ranking.claims()) {
                    if (additional.size() >= input.citationBudget()) {
                        break;
                    }
                    if (!cited.contains(claim.id()) && view.established(claim.id())) {
                        additional.add(claim.id());
                    }
                }
            }
            selections.add(new Selection(mode, List.copyOf(additional)));
        }
        return new Report(demand.kind(), premise.status(), eligible, List.copyOf(rows),
                List.copyOf(selections));
    }

    private record Segment(String sourceId, Provenance.Span span) {}

    private static Segment segment(CurrentView view, Claim claim) {
        String id = claim.introducedBySourceId();
        if (id == null || !view.established(claim.id()) || !view.sources(claim.id()).contains(id)) {
            return null;
        }
        String text = view.sources.get(id).excerpt();
        Provenance.Span span;
        try {
            span = ClaimSpan.parse(claim.context());
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        if (text == null || span == null || !span.bounded() || span.end() > text.codePointCount(0, text.length())) {
            return null;
        }
        // The archive counts code points. Java strings index UTF-16 code units.
        int start = text.offsetByCodePoints(0, (int) span.start());
        int end = text.offsetByCodePoints(start, (int) (span.end() - span.start()));
        return text.substring(start, end).contains(claim.proposition()) ? new Segment(id, span) : null;
    }
}
