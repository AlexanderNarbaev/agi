package io.matrix.knowledge;

import java.util.ArrayDeque;
import java.util.ArrayList;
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

    private static final String LOST_PREMISE = "A required premise lost its support in the selected "
            + "source revision. This conclusion needs a complete current proof or separate revalidation.";

    private static final String MISSING_RULE = "The recorded inference has no validated rule with premises. "
            + "This conclusion requires separate revalidation before it can be used.";

    /** Whether the projected claim must wait for a separate review. */
    public static boolean awaitingRevalidation(Claim claim) {
        return isReviewReason(claim.validationMethod());
    }

    static boolean isReviewReason(String reason) {
        return PENDING.equals(reason) || LOST_PREMISE.equals(reason) || MISSING_RULE.equals(reason);
    }

    private SourceRevisionView() {
    }

    // A stored verdict and an accompanying quotation do not identify the
    // premises. Only a rule for this conclusion can supply that dependency.
    private static Set<String> missingRules(KnowledgeSnapshot archive) {
        Set<String> missing = new HashSet<>();
        for (Claim claim : archive.claims()) {
            if (claim.warrant() == ClaimWarrant.INFERRED
                    || claim.derivationStatus() == DerivationStatus.DERIVED_VALID) {
                missing.add(claim.id());
            }
        }
        if (!missing.isEmpty()) {
            for (Derivation rule : archive.derivations()) {
                if (rule.valid() && !rule.premiseClaimIds().isEmpty()) missing.remove(rule.conclusionClaimId());
            }
        }
        return missing;
    }

    public static KnowledgeSnapshot project(KnowledgeSnapshot archive, String historicalEventId) {
        List<SourceRevisionSelection> events = archive.sourceRevisionSelections();
        if (events.isEmpty() && historicalEventId == null) {
            // A correction can retire a premise without replacing its document.
            // Preserve the ordinary workspace (including unclaimed concepts)
            // unless a proof actually depends on a withdrawn statement.
            Set<String> missing = missingRules(archive);
            if (!missing.isEmpty()) return withCurrentProofs(archive, archive, missing);
            if (archive.derivations().isEmpty()) return archive;
            Set<String> withdrawn = archive.claims().stream()
                    .filter(claim -> EpistemicPolicy.isWithdrawn(claim.status()))
                    .map(Claim::id).collect(Collectors.toSet());
            if (withdrawn.isEmpty() || archive.derivations().stream()
                    .noneMatch(rule -> rule.premiseClaimIds().stream().anyMatch(withdrawn::contains))) {
                return archive;
            }
            return withCurrentProofs(archive, archive, missing);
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
        Map<String, String> successors = successorSources(events, heads);
        return restrict(archive, active, heads, carriedClaims(archive, successors), successors.keySet());
    }

    static KnowledgeSnapshot restrict(KnowledgeSnapshot archive, Set<String> allowed,
            List<SourceRevisionSelection> selected) {
        // The first projection has already removed future claims. A derived
        // claim may still name a retired origin absent from this view.
        Set<String> retired = archive.claims().stream().map(Claim::introducedBySourceId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        archive.sources().forEach(source -> retired.remove(source.id()));
        return restrict(archive, allowed, selected, Set.of(), retired);
    }

    // Follow only predecessors of the selected event for each document. A
    // later import must never retroactively block the historical first view.
    // The importer can attach a successor's evidence to a predecessor's
    // canonical claim, so inspect both the introduction and support links.
    private static Map<String, String> successorSources(List<SourceRevisionSelection> history,
            List<SourceRevisionSelection> selected) {
        Map<String, SourceRevisionSelection> events = new HashMap<>();
        history.forEach(event -> events.put(event.eventId(), event));
        Map<String, String> successorBySource = new HashMap<>();
        for (var head : selected) {
            var event = head;
            while (event.previousEventId() != null) {
                event = events.get(event.previousEventId());
                successorBySource.put(event.sourceId(), head.sourceId());
            }
        }
        return successorBySource;
    }

    private static Set<String> carriedClaims(KnowledgeSnapshot archive, Map<String, String> successorBySource) {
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
    private static Claim pending(Claim claim, String reason) {
        return new Claim(claim.id(), claim.workspaceId(), claim.conceptId(), claim.proposition(),
                claim.scope(), claim.context(),
                EpistemicPolicy.isCitable(claim.status()) ? ClaimStatus.CANDIDATE : claim.status(),
                claim.confidence(), claim.version(), claim.introducedBySourceId(), claim.extractionMethod(),
                reason, claim.warrant(),
                claim.derivationStatus() == DerivationStatus.DERIVED_VALID
                        ? DerivationStatus.UNDECIDED : claim.derivationStatus(),
                claim.createdAt(), claim.updatedAt());
    }

    /**
     * Trace a loss forwards, then prove the affected conclusions again from
     * current roots. A cycle cannot bootstrap itself. A second derivation can
     * survive even if the first failed. Neither pass changes the archive.
     */
    private static Set<String> lostSupport(KnowledgeSnapshot archive, List<Claim> visible,
            Set<String> direct, Set<String> pending, Set<String> activeSources) {
        Set<String> derived = archive.derivations().stream()
                .map(Derivation::conclusionClaimId).collect(Collectors.toSet());
        Set<String> eligible = new HashSet<>();
        Set<String> proven = new HashSet<>();
        for (Claim claim : visible) {
            if (!claim.isEstablished() || pending.contains(claim.id())
                    || awaitingRevalidation(claim)) continue;
            eligible.add(claim.id());
            // A source link carried by an inference is not a second proof.
            boolean independent = switch (claim.warrant()) {
                case TESTIMONY, OBSERVED -> true;
                case INFERRED, COMPARED -> false;
                case NONE -> !derived.contains(claim.id()) && claim.derivationStatus() == DerivationStatus.NOT_DERIVED;
            };
            if (direct.contains(claim.id()) && independent) {
                proven.add(claim.id());
            }
        }
        Set<String> affected = new HashSet<>(pending);
        Set<String> withdrawnLinks = new HashSet<>();
        for (Evidence link : archive.evidence()) {
            if (link.relation() == EvidenceRelation.SUPPORTS && !direct.contains(link.claimId())) {
                withdrawnLinks.add(link.claimId());
            }
        }
        for (Claim claim : archive.claims()) {
            String origin = claim.introducedBySourceId();
            // A later corroboration must not change an earlier view of a
            // statement introduced in that view, even in a legacy archive.
            boolean lostSource = origin == null ? withdrawnLinks.contains(claim.id())
                    : !activeSources.contains(origin) && !direct.contains(claim.id());
            if (EpistemicPolicy.isWithdrawn(claim.status()) || awaitingRevalidation(claim)
                    || (lostSource && EpistemicPolicy.isCitable(claim.status()))) {
                affected.add(claim.id());
            }
        }
        if (affected.isEmpty()) return Set.of();

        Map<String, List<Derivation>> dependents = new HashMap<>();
        Map<String, Integer> needed = new HashMap<>();
        for (Derivation rule : archive.derivations()) {
            // A previous reasoning pass can change a rule's verdict. The
            // dependency still matters for withdrawal. Only valid rules can
            // prove a surviving path in the second traversal.
            if (rule.premiseClaimIds().isEmpty()) continue;
            for (String id : rule.premiseClaimIds()) {
                dependents.computeIfAbsent(id, ignored -> new ArrayList<>()).add(rule);
            }
            needed.put(rule.id(), rule.connective() == Derivation.Connective.OR ? 1 : rule.premiseClaimIds().size());
        }
        var queue = new ArrayDeque<>(affected);
        while (!queue.isEmpty()) {
            for (Derivation rule : dependents.getOrDefault(queue.remove(), List.of())) {
                if (affected.add(rule.conclusionClaimId())) queue.add(rule.conclusionClaimId());
            }
        }
        queue.addAll(proven);
        while (!queue.isEmpty()) {
            for (Derivation rule : dependents.getOrDefault(queue.remove(), List.of())) {
                String id = rule.conclusionClaimId();
                // Evidence that P holds cannot prove a conclusion requiring NOT P.
                if (rule.valid() && rule.connective() != Derivation.Connective.NOT && eligible.contains(id)
                        && needed.merge(rule.id(), -1, Integer::sum) == 0 && proven.add(id)) {
                    queue.add(id);
                }
            }
        }
        affected.removeAll(proven);
        return affected;
    }

    /** Only OR admits a projection onto fewer premises. Keep the original order and rule identity. */
    private static List<Derivation> activeRules(List<Derivation> rules, Set<String> visible, Set<String> lost) {
        List<Derivation> active = new ArrayList<>();
        for (Derivation rule : rules) {
            if (!visible.contains(rule.conclusionClaimId()) || lost.contains(rule.conclusionClaimId())) continue;
            var remaining = rule.premiseClaimIds().stream()
                    .filter(id -> visible.contains(id) && !lost.contains(id)).toList();
            if (remaining.size() == rule.premiseClaimIds().size()) {
                active.add(rule);
            } else if (rule.connective() == Derivation.Connective.OR && !remaining.isEmpty()) {
                active.add(new Derivation(rule.id(), rule.workspaceId(), rule.ruleId(), rule.ruleName(),
                        rule.connective(), rule.conclusionClaimId(), remaining, rule.status(), rule.recordedAt()));
            }
        }
        return List.copyOf(active);
    }

    private static List<Claim> holdUnsupported(List<Claim> visible, Set<String> lost, Set<String> pending,
            Set<String> missingRules) {
        if (lost.isEmpty()) return visible;
        return visible.stream().map(claim -> {
            if (!lost.contains(claim.id()) || EpistemicPolicy.isWithdrawn(claim.status())
                    || awaitingRevalidation(claim)) return claim;
            if (missingRules.contains(claim.id())) return pending(claim, MISSING_RULE);
            return pending(claim, pending.contains(claim.id()) ? PENDING : LOST_PREMISE);
        }).toList();
    }

    /**
     * Without a document log the reader has already selected the claims it
     * may read. Never use another source link to expand that set. Consult
     * the original graph to catch paths through an excluded intermediate.
     */
    static KnowledgeSnapshot withCurrentProofs(KnowledgeSnapshot archive, KnowledgeSnapshot view) {
        return withCurrentProofs(archive, view, missingRules(archive));
    }

    private static KnowledgeSnapshot withCurrentProofs(KnowledgeSnapshot archive, KnowledgeSnapshot view,
            Set<String> missingRules) {
        if (archive.derivations().isEmpty() && missingRules.isEmpty()) return view;
        Set<String> ids = view.claims().stream().map(Claim::id).collect(Collectors.toSet());
        Set<String> missing = archive.claims().stream().map(Claim::id)
                .filter(id -> !ids.contains(id)).collect(Collectors.toSet());
        missing.addAll(missingRules);
        Set<String> direct = view.evidence().stream()
                .filter(row -> row.relation() == EvidenceRelation.SUPPORTS)
                .map(Evidence::claimId).collect(Collectors.toSet());
        Set<String> active = view.sources().stream().map(Source::id).collect(Collectors.toSet());
        Set<String> lost = lostSupport(archive, view.claims(), direct, missing, active);
        return new KnowledgeSnapshot(view.workspaceId(), view.workspaceName(), view.concepts(), view.sources(),
                holdUnsupported(view.claims(), lost, Set.of(), missingRules), view.evidence(), view.representations(),
                view.prerequisites(), view.revisions(), activeRules(archive.derivations(), ids, lost),
                view.contradictions(), view.goals(), view.sourceRevisionSelections(), view.exportedAt());
    }

    private static KnowledgeSnapshot restrict(KnowledgeSnapshot archive, Set<String> allowed,
            List<SourceRevisionSelection> selected, Set<String> pending, Set<String> retired) {
        List<Source> sources = archive.sources().stream()
                .filter(source -> allowed.contains(source.id())).toList();
        Set<String> activeSources = sources.stream().map(Source::id).collect(Collectors.toSet());
        List<Evidence> availableEvidence = archive.evidence().stream()
                .filter(row -> activeSources.contains(row.sourceId())).toList();
        Set<String> supported = availableEvidence.stream()
                .filter(row -> row.relation() == EvidenceRelation.SUPPORTS)
                .map(Evidence::claimId).collect(Collectors.toSet());
        List<Claim> visible = archive.claims().stream()
                .filter(claim -> {
                    String introducedBy = claim.introducedBySourceId();
                    // An inference may have been recorded alongside a retired
                    // document. Admit it for proof checking only. An assertion
                    // from a future document never enters a historical view.
                    return introducedBy == null || activeSources.contains(introducedBy)
                            || supported.contains(claim.id())
                            || (claim.warrant() == ClaimWarrant.INFERRED && retired.contains(introducedBy));
                }).toList();
        Set<String> missingRules = missingRules(archive);
        Set<String> held = new HashSet<>(pending);
        held.addAll(missingRules);
        Set<String> lost = lostSupport(archive, visible, supported, held, activeSources);
        List<Claim> claims = holdUnsupported(visible, lost, pending, missingRules);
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
                archive.prerequisites(), archive.revisions(), activeRules(archive.derivations(), claimIds, lost),
                archive.contradictions().stream()
                        .filter(row -> claimIds.contains(row.claimAId()) && claimIds.contains(row.claimBId())).toList(),
                archive.goals(), selected, archive.exportedAt());
    }
}
