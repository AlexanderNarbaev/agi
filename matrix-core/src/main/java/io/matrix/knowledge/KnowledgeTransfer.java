package io.matrix.knowledge;

import io.matrix.knowledge.acquisition.DocumentImporter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Hands the knowledge of one workspace to another (owner directive §17:
 * "transferring validated knowledge to another learner"; W40.7, the
 * distributed learning path).
 *
 * <p>The store's export and import are a BACKUP and a RESTORE: they put the
 * same workspace back, with the same identifiers. That is not a transfer. A
 * transfer gives the knowledge to a DIFFERENT learner, and the identifiers
 * have to change, because the identifiers are scoped to the workspace that
 * holds them: a claim's id is derived from the workspace, its concept and its
 * proposition, so two workspaces holding the same claim would otherwise hold
 * the same row.
 *
 * <p>What is transferred:
 *
 * <ul>
 *   <li>the concepts, with their new identifiers;</li>
 *   <li>the sources, with their new identifiers;</li>
 *   <li>source-bound definitions in their own table, separate from searchable concept text;</li>
 *   <li>the claims, with their new identifiers and re-pointed at the new
 *       concept and the new source;</li>
 *   <li>the evidence links, with their new identifiers and both ends
 *       re-pointed;</li>
 *   <li>the representations, re-pointed at the new concept and at the new
 *       representation they refine;</li>
 *   <li>the prerequisites, revisions and their exact evidence links;</li>
 *   <li>the source history, ordered premises, conclusions and conflicts.</li>
 * </ul>
 *
 * <p>What is NOT transferred: the learner's own history. The assessment
 * outcomes and the record of the questions that were asked belong to the
 * learner who produced them, not to the knowledge. A learner who receives
 * this knowledge has not yet demonstrated that they know it, and their
 * learning state must not say that they have.
 *
 * <p>The transfer is therefore a statement about the KNOWLEDGE only, and the
 * receiving workspace's learning state starts empty. That is the honest
 * reading of "validated knowledge": the knowledge was validated; the new
 * learner has not yet been assessed on it.
 */
public final class KnowledgeTransfer {

    /** What a transfer produced. */
    @io.quarkus.runtime.annotations.RegisterForReflection
    public record TransferResult(
            String fromWorkspace,
            String toWorkspace,
            int concepts,
            int claims,
            int sources,
            int evidenceLinks,
            int representations,
            int revisions,
            int prerequisites,
            List<String> notes) {

        public TransferResult {
            notes = List.copyOf(notes == null ? List.of() : notes);
        }
    }

    private KnowledgeTransfer() {
    }

    /**
     * Transfer a workspace's knowledge to another workspace.
     *
     * @param store the store to read from and write to
     * @param fromWorkspace the workspace whose knowledge is transferred
     * @param toWorkspace the workspace that receives it
     */
    public static TransferResult transfer(KnowledgeStore store, String fromWorkspace,
                                          String toWorkspace) {
        if (fromWorkspace.equals(toWorkspace)) {
            throw new IllegalArgumentException(
                    "a transfer needs two workspaces; use the export for a backup of one");
        }
        if (toWorkspace == null || toWorkspace.isBlank()) {
            throw new IllegalArgumentException("a receiving workspace id is required");
        }
        KnowledgeSnapshot moved = store.transferWorkspace(fromWorkspace, toWorkspace);

        List<String> notes = new ArrayList<>();
        notes.add("The identifiers were regenerated for the receiving workspace: a claim's id is "
                + "derived from the workspace that holds it, so the same claim in two workspaces "
                + "must not share a row.");
        notes.add("The learner's own history was NOT transferred: the assessment outcomes and the "
                + "record of the questions that were asked belong to the learner who produced them. "
                + "The receiving workspace's learning state starts empty, because knowledge that was "
                + "transferred has not been demonstrated by the new learner.");
        notes.add("The source records were transferred with their locators, their excerpts and their "
                + "authority and freshness, so the receiving workspace can show where each claim "
                + "came from.");

        return new TransferResult(fromWorkspace, toWorkspace, moved.concepts().size(),
                moved.claims().size(), moved.sources().size(), moved.evidence().size(),
                moved.representations().size(), moved.revisions().size(),
                moved.prerequisites().size(), notes);
    }

    /**
     * Allocate a whole namespace before copying any references. Ordinary keys
     * are unchanged. Two document versions may have the same locator, or
     * contain the same sentence. Distinguish those rows by original identity
     * without choosing a winner based on iteration order.
     */
    private record Keys(Map<String, String> moved) {
        static <T> Keys allocate(List<T> rows, Function<T, String> original, Function<T, String> natural) {
            return allocate(rows, original, natural, ignored -> null);
        }

        // A document key is also used by the importer and the observation resolver.
        // A suffix would preserve a row but sever both lookups.
        static <T> Keys allocate(List<T> rows, Function<T, String> original,
                                Function<T, String> natural, Function<T, String> documentKey) {
            Map<String, String> ids = new HashMap<>();
            Set<String> fixed = new HashSet<>();
            Set<String> seen = new HashSet<>();
            Set<String> shared = new HashSet<>();
            for (T row : rows) {
                String id = original.apply(row);
                String key = documentKey.apply(row);
                if (key == null) {
                    key = natural.apply(row);
                } else {
                    fixed.add(key);
                }
                if (id == null || id.isBlank() || ids.putIfAbsent(id, key) != null) {
                    throw new IllegalArgumentException("transfer needs unique source identifiers");
                }
                if (!seen.add(key)) shared.add(key);
            }
            if (!shared.isEmpty()) {
                if (shared.stream().anyMatch(fixed::contains)) {
                    throw new IllegalArgumentException("transfer cannot preserve a document identifier");
                }
                ids.replaceAll((id, key) -> shared.contains(key) ? key + "-" + Ids.digest(id) : key);
                if (new HashSet<>(ids.values()).size() != ids.size()) {
                    throw new IllegalArgumentException("transfer cannot distinguish all destination identifiers");
                }
            }
            // Event keys are local to the workspace. SQLite would allow a
            // sender's historical selector to silently address a different event.
            if (ids.values().stream().anyMatch(ids::containsKey)) {
                throw new IllegalArgumentException("transfer would reuse a source identifier");
            }
            return new Keys(ids);
        }

        String require(String id) {
            String mapped = moved.get(id);
            if (mapped == null) {
                throw new IllegalArgumentException("transfer encountered an unresolved knowledge reference");
            }
            return mapped;
        }

        String optional(String id) {
            return id == null ? null : require(id);
        }

        // Imported packs store claim IDs in evidenceIds. Refinements store
        // actual evidence IDs. Guessing the first link of a claim loses history.
        String reference(String id, Keys claims) {
            boolean link = moved.containsKey(id);
            if (link == claims.moved.containsKey(id)) {
                throw new IllegalArgumentException("transfer needs an unambiguous revision evidence reference");
            }
            return link ? require(id) : claims.require(id);
        }
    }

    /** Re-key the complete knowledge graph. Learner goals and assessment history stay local. */
    static KnowledgeSnapshot rekey(KnowledgeSnapshot source, String toWorkspace) {
        return plan(source, toWorkspace, List.of()).snapshot();
    }

    // Source-bound definitions live outside the portable snapshot. Both parts
    // must use exactly the same maps, including any disambiguated keys.
    record TransferPlan(KnowledgeSnapshot snapshot, List<ConceptDefinition> definitions) {}

    static TransferPlan plan(KnowledgeSnapshot source, String toWorkspace, List<ConceptDefinition> definitions) {
        KnowledgeStore.validate(source);
        // Verify the sender's actual keys. A matching quotation or a source with
        // a digest alone must never turn a manual claim into a document observation.
        String from = source.workspaceId();
        Map<String, String> documents = new HashMap<>();
        for (Source row : source.sources()) {
            String hash = row.contentHash();
            if (hash != null && DocumentImporter.sourceId(from, hash).equals(row.id())) {
                documents.put(row.id(), hash);
            }
        }
        Keys concepts = Keys.allocate(source.concepts(), Concept::id, c -> Ids.concept(toWorkspace, c.name()),
                c -> DocumentImporter.conceptId(from, c.name()).equals(c.id())
                        ? DocumentImporter.conceptId(toWorkspace, c.name()) : null);
        Keys sources = Keys.allocate(source.sources(), Source::id,
                s -> Ids.source(toWorkspace, s.kind(), s.locator()),
                s -> documents.containsKey(s.id()) ? DocumentImporter.sourceId(toWorkspace, s.contentHash()) : null);
        Keys claims = Keys.allocate(source.claims(), Claim::id,
                c -> Ids.claim(toWorkspace, concepts.require(c.conceptId()), c.proposition()), c -> {
                    String hash = documents.get(c.introducedBySourceId());
                    return hash != null && DocumentImporter.claimId(from, hash, c.proposition()).equals(c.id())
                            ? DocumentImporter.claimId(toWorkspace, hash, c.proposition()) : null;
                });
        Keys links = Keys.allocate(source.evidence(), Evidence::id,
                e -> Ids.evidence(toWorkspace, claims.require(e.claimId()), sources.require(e.sourceId())),
                e -> documents.containsKey(e.sourceId()) && Ids.documentEvidence(e.claimId(), e.sourceId()).equals(e.id())
                        ? Ids.documentEvidence(claims.require(e.claimId()), sources.require(e.sourceId())) : null);
        Keys representations = Keys.allocate(source.representations(), Representation::id,
                r -> Ids.representation(toWorkspace, concepts.require(r.conceptId()), r.level(), r.statement()),
                r -> documents.containsKey(r.scope())
                        && Ids.documentRepresentation(from, r.conceptId(), r.level(), r.scope()).equals(r.id())
                        ? Ids.documentRepresentation(toWorkspace, concepts.require(r.conceptId()), r.level(),
                                sources.require(r.scope())) : null);
        Keys events = Keys.allocate(source.sourceRevisionSelections(), SourceRevisionSelection::eventId,
                e -> "event-" + Ids.digest(toWorkspace + "|" + e.eventId()));
        Keys derivations = Keys.allocate(source.derivations(), Derivation::id,
                d -> "der-" + Ids.digest(toWorkspace + "|" + d.id()));
        Keys conflicts = Keys.allocate(source.contradictions(), Contradiction::id,
                c -> "conflict-" + Ids.digest(toWorkspace + "|" + c.id()));
        Function<KnowledgeRevision, String> target = r -> switch (r.targetType()) {
            case "concept" -> concepts.require(r.targetId());
            case "claim" -> claims.require(r.targetId());
            case "representation" -> representations.require(r.targetId());
            default -> throw new IllegalArgumentException("transfer encountered an unsupported revision target");
        };
        Keys revisions = Keys.allocate(source.revisions(), KnowledgeRevision::id,
                r -> Ids.revision(toWorkspace, target.apply(r), r.kind(), r.summary()));

        List<Derivation> proofs = new ArrayList<>();
        for (Derivation d : source.derivations()) {
            if (d.premiseClaimIds().isEmpty()
                    || (d.connective().usesFirstPremiseOnly() && d.premiseClaimIds().size() != 1)) {
                throw new IllegalArgumentException("transfer cannot preserve a malformed derivation");
            }
            // ruleId names the logical rule. The derivation is its workspace-local application.
            proofs.add(new Derivation(derivations.require(d.id()), toWorkspace, d.ruleId(), d.ruleName(),
                    d.connective(), claims.require(d.conclusionClaimId()),
                    d.premiseClaimIds().stream().map(claims::require).toList(), d.status(), d.recordedAt()));
        }
        var moved = new KnowledgeSnapshot(toWorkspace, source.workspaceName(),
                source.concepts().stream().map(c -> new Concept(concepts.require(c.id()), toWorkspace,
                        c.name(), c.definition(), c.domain(), c.createdAt())).toList(),
                source.sources().stream().map(s -> new Source(sources.require(s.id()), toWorkspace, s.kind(),
                        s.title(), s.locator(), s.authority(), s.freshness(), s.excerpt(), s.addedAt(),
                        s.contentHash(), s.publishedAt(), s.language(), s.format())).toList(),
                source.claims().stream().map(c -> new Claim(claims.require(c.id()), toWorkspace,
                        concepts.require(c.conceptId()), c.proposition(), c.scope(), c.context(), c.status(),
                        c.confidence(), c.version(), sources.optional(c.introducedBySourceId()),
                        c.extractionMethod(), c.validationMethod(), c.warrant(), c.derivationStatus(),
                        c.createdAt(), c.updatedAt())).toList(),
                source.evidence().stream().map(e -> new Evidence(links.require(e.id()), toWorkspace,
                        claims.require(e.claimId()), sources.require(e.sourceId()), e.relation(), e.excerpt(),
                        e.quality(), e.recordedAt())).toList(),
                source.representations().stream().map(r -> new Representation(representations.require(r.id()),
                        toWorkspace, concepts.require(r.conceptId()), r.level(), r.audience(), r.statement(),
                        sources.moved().getOrDefault(r.scope(), r.scope()), r.assumptions(), r.includedFacts(),
                        r.deliberatelyOmitted(), r.validityConditions(),
                        r.prerequisiteConceptIds().stream().map(concepts::require).toList(),
                        representations.optional(r.refinesRepresentationId()), r.confidence(), r.createdAt())).toList(),
                source.prerequisites().stream().map(p -> new Prerequisite(toWorkspace,
                        concepts.require(p.conceptId()), concepts.require(p.requiresConceptId()),
                        p.required(), p.note())).toList(),
                source.revisions().stream().map(r -> new KnowledgeRevision(revisions.require(r.id()),
                        toWorkspace, r.targetType(), target.apply(r), r.kind(), r.summary(), r.addedFacts(),
                        r.stillValidAssumptions(), r.noLongerValidAssumptions(), r.newlyExplainedCases(),
                        r.evidenceIds().stream().map(id -> links.reference(id, claims)).toList(),
                        r.recordedAt())).toList(),
                proofs,
                source.contradictions().stream().map(c -> new Contradiction(conflicts.require(c.id()), toWorkspace,
                        claims.require(c.claimAId()), claims.require(c.claimBId()), c.kind(), c.detectedBy(),
                        c.recordedAt())).toList(),
                List.of(),
                source.sourceRevisionSelections().stream().map(e -> new SourceRevisionSelection(
                        events.require(e.eventId()), toWorkspace, e.documentKey(), sources.require(e.sourceId()),
                        e.contentHash(), events.optional(e.previousEventId()))).toList(),
                source.exportedAt());
        return new TransferPlan(moved, rekeyDefinitions(source, toWorkspace, definitions, concepts, sources, claims));
    }

    private static List<ConceptDefinition> rekeyDefinitions(KnowledgeSnapshot source, String to,
            List<ConceptDefinition> definitions, Keys concepts, Keys sources, Keys claims) {
        if (definitions.isEmpty()) return List.of();
        record Binding(String concept, String sourceId, String text) {}
        record Support(String claimId, String sourceId, String text) {}
        Set<Support> supports = new HashSet<>();
        for (Evidence link : source.evidence()) {
            if (link.relation() == EvidenceRelation.SUPPORTS) {
                supports.add(new Support(link.claimId(), link.sourceId(), link.excerpt()));
            }
        }
        Map<Binding, List<String>> carriers = new HashMap<>();
        for (Claim row : source.claims()) {
            if (supports.contains(new Support(row.id(), row.introducedBySourceId(), row.proposition()))) {
                var key = new Binding(row.conceptId(), row.introducedBySourceId(), row.proposition());
                carriers.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row.id());
            }
        }
        return definitions.stream().map(d -> {
            var key = new Binding(d.conceptId(), d.sourceId(), d.definition());
            var matches = carriers.getOrDefault(key, List.of());
            // The legacy column is nullable. Never substitute another claim
            // for a recorded key, even when the quotation is identical.
            if (!source.workspaceId().equals(d.workspaceId())
                    || (d.claimId() == null ? matches.size() != 1 : !matches.contains(d.claimId()))) {
                throw new IllegalArgumentException("transfer cannot bind a source definition to its claim");
            }
            String carrier = d.claimId() == null ? matches.getFirst() : d.claimId();
            return new ConceptDefinition(to, concepts.require(d.conceptId()), d.definition(),
                    sources.require(d.sourceId()), d.startOffset(), d.endOffset(), claims.require(carrier),
                    d.extractionMethod(), d.recordedAt());
        }).toList();
    }
}
