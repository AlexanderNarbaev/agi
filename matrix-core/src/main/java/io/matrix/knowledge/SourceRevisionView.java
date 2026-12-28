package io.matrix.knowledge;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** The applicable evidence for current reasoning or a named historical source event. */
public final class SourceRevisionView {

    // This label can only withhold evidence. It never confers authority.
    private static final String PENDING = "The source document changed. A repeated statement "
            + "requires separate revalidation against the selected revision before it can be used.";

    /** Whether the projected claim must wait for a separate review. */
    public static boolean awaitingRevalidation(Claim claim) {
        return PENDING.equals(claim.validationMethod());
    }

    private SourceRevisionView() {
    }

    public static KnowledgeSnapshot project(KnowledgeSnapshot archive, String historicalEventId) {
        List<SourceRevisionSelection> events = archive.sourceRevisionSelections();
        if (events.isEmpty() && historicalEventId == null) {
            return archive;
        }
        SourceRevisionSelection.validateChainAndSources(archive.workspaceId(), events, archive.sources());
        Set<String> predecessors = events.stream().map(SourceRevisionSelection::previousEventId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, SourceRevisionSelection> selected = new LinkedHashMap<>();
        for (SourceRevisionSelection event : events) {
            if (!predecessors.contains(event.eventId())) {
                selected.put(event.documentKey(), event);
            }
        }
        if (historicalEventId != null) {
            SourceRevisionSelection requested = events.stream()
                    .filter(event -> historicalEventId.equals(event.eventId())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unknown workspace-local source revision event"));
            selected.put(requested.documentKey(), requested);
        }
        Set<String> active = archive.sources().stream().map(Source::id).collect(Collectors.toSet());
        events.forEach(event -> active.remove(event.sourceId()));
        selected.values().forEach(event -> active.add(event.sourceId()));
        List<SourceRevisionSelection> heads = List.copyOf(selected.values());
        return restrict(archive, active, heads, carriedClaims(archive, heads));
    }

    static KnowledgeSnapshot restrict(KnowledgeSnapshot archive, Set<String> allowed,
            List<SourceRevisionSelection> selected) {
        return restrict(archive, allowed, selected, Set.of());
    }

    // Follow only predecessors of the selected event for each document. A
    // later import must never retroactively block the historical first view.
    // The importer can attach a successor's evidence to a predecessor's
    // canonical claim, so inspect both the introduction and support links.
    private static Set<String> carriedClaims(KnowledgeSnapshot archive,
            List<SourceRevisionSelection> selected) {
        Map<String, SourceRevisionSelection> events = new HashMap<>();
        archive.sourceRevisionSelections().forEach(event -> events.put(event.eventId(), event));
        Map<String, String> successorBySource = new HashMap<>();
        for (var head : selected) {
            var event = head;
            while (event.previousEventId() != null) {
                event = events.get(event.previousEventId());
                successorBySource.put(event.sourceId(), head.sourceId());
            }
        }
        if (successorBySource.isEmpty()) {
            return Set.of();
        }
        Map<String, Set<String>> prior = new HashMap<>();
        Map<String, String> original = new HashMap<>();
        Set<String> pending = new HashSet<>();
        for (Claim claim : archive.claims()) {
            String source = claim.introducedBySourceId();
            original.put(claim.id(), source);
            String successor = successorBySource.get(source);
            if (successor != null) {
                prior.computeIfAbsent(successor, ignored -> new HashSet<>()).add(claim.proposition());
            }
        }
        for (Claim claim : archive.claims()) {
            if (prior.getOrDefault(claim.introducedBySourceId(), Set.of()).contains(claim.proposition())) {
                pending.add(claim.id());
            }
        }
        for (Evidence link : archive.evidence()) {
            if (link.relation() == EvidenceRelation.SUPPORTS
                    && link.sourceId().equals(successorBySource.get(original.get(link.claimId())))) {
                pending.add(link.claimId());
            }
        }
        return pending;
    }

    // A repeated passage and automatic import validation do not establish
    // a fresh review. Keep the archive intact, including withdrawn statuses.
    private static Claim pending(Claim claim) {
        return new Claim(claim.id(), claim.workspaceId(), claim.conceptId(), claim.proposition(),
                claim.scope(), claim.context(),
                EpistemicPolicy.isCitable(claim.status()) ? ClaimStatus.CANDIDATE : claim.status(),
                claim.confidence(), claim.version(), claim.introducedBySourceId(), claim.extractionMethod(),
                PENDING, claim.warrant(), claim.derivationStatus(), claim.createdAt(), claim.updatedAt());
    }

    private static KnowledgeSnapshot restrict(KnowledgeSnapshot archive, Set<String> allowed,
            List<SourceRevisionSelection> selected, Set<String> pending) {
        List<Source> sources = archive.sources().stream()
                .filter(source -> allowed.contains(source.id())).toList();
        List<Evidence> availableEvidence = archive.evidence().stream()
                .filter(row -> allowed.contains(row.sourceId())).toList();
        Set<String> independentlySupported = availableEvidence.stream()
                .filter(row -> row.relation() == EvidenceRelation.SUPPORTS)
                .map(Evidence::claimId).collect(Collectors.toSet());
        List<Claim> claims = archive.claims().stream()
                .filter(claim -> {
                    String introducedBy = claim.introducedBySourceId();
                    return introducedBy == null || allowed.contains(introducedBy)
                            || independentlySupported.contains(claim.id());
                })
                .map(claim -> pending.contains(claim.id()) ? pending(claim) : claim).toList();
        Set<String> claimIds = claims.stream().map(Claim::id).collect(Collectors.toSet());
        Set<String> conceptIds = claims.stream().map(Claim::conceptId).collect(Collectors.toSet());
        Set<String> affectedConcepts = archive.claims().stream()
                .filter(claim -> !claimIds.contains(claim.id()))
                .map(Claim::conceptId).collect(Collectors.toSet());
        Set<String> knownSources = archive.sources().stream().map(Source::id).collect(Collectors.toSet());
        return new KnowledgeSnapshot(archive.workspaceId(), archive.workspaceName(),
                archive.concepts().stream().filter(concept -> conceptIds.contains(concept.id())).toList(),
                sources, claims,
                availableEvidence.stream().filter(row -> claimIds.contains(row.claimId())).toList(),
                archive.representations().stream().filter(row -> conceptIds.contains(row.conceptId())
                        && (row.scope() != null && knownSources.contains(row.scope())
                                ? allowed.contains(row.scope()) : !affectedConcepts.contains(row.conceptId())))
                        .toList(),
                archive.prerequisites(), archive.revisions(), archive.derivations().stream()
                        .filter(row -> claimIds.contains(row.conclusionClaimId())
                                && claimIds.containsAll(row.premiseClaimIds())).toList(),
                archive.contradictions().stream()
                        .filter(row -> claimIds.contains(row.claimAId()) && claimIds.contains(row.claimBId())).toList(),
                archive.goals(), selected, archive.exportedAt());
    }
}
