package io.matrix.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Offline, single-turn comparison over an exported DEV archive. The input contains no gold,
 * authority or outcomes. All arms receive the same current source projection. No store,
 * action, offer, conversation or learning session is opened here.
 *
 * <p>On the matrix-core classpath, pass one JSON {@link Input} on stdin. The snapshot is
 * a KnowledgeSnapshot, the level is an AbstractionLevel name and the request is optional.
 * Both budgets are explicit. The citation budget counts additional review candidates.
 * The acquisition budget uses the candidate's declared acquisition and verification units.
 * The envelope is bounded by the default workspace snapshot size. Output on stdout
 * is diagnostic and cannot authorize an acquisition.</p>
 */
public final class OfflineEvidenceComparison {

    private OfflineEvidenceComparison() {}

    public record Input(KnowledgeSnapshot snapshot, String question, AbstractionLevel level,
            Double minimumCoverage, Integer citationBudget, EvidenceAcquisitionRequest request,
            Integer acquisitionBudget) {

        public Input {
            Objects.requireNonNull(snapshot);
            Objects.requireNonNull(level);
            if (question == null || question.isBlank() || minimumCoverage == null
                    || !Double.isFinite(minimumCoverage) || minimumCoverage < 0 || minimumCoverage > 1
                    || citationBudget == null || citationBudget < 0
                    || acquisitionBudget == null || acquisitionBudget < 0) {
                throw new IllegalArgumentException("Expected a question, coverage in [0,1] and both budgets");
            }
            if (request != null && (!question.equals(request.question())
                    || !level.name().equals(request.level())
                    || !Objects.equals(snapshot.workspaceId(), request.workspaceId()))) {
                throw new IllegalArgumentException("Acquisition request is for another task");
            }
        }
    }

    public record Report(String workspaceId, String question, AbstractionLevel level,
            double minimumCoverage, int citationBudget, int acquisitionBudget,
            List<SourceRevisionSelection> currentRevisions, OfflineCitationReview.Report citations,
            List<OfflineAcquisitionReview.Proposal> acquisitionProposals) {}

    public static Report compare(Input input) {
        CurrentView view = new CurrentView(input.snapshot());
        var proposals = input.request() == null ? List.<OfflineAcquisitionReview.Proposal>of()
                : OfflineAcquisitionReview.compare(view, input.request(), input.acquisitionBudget());
        return new Report(view.snapshot.workspaceId(), input.question(), input.level(),
                input.minimumCoverage(), input.citationBudget(), input.acquisitionBudget(),
                view.snapshot.sourceRevisionSelections(), OfflineCitationReview.compare(view, input),
                proposals);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 0) {
            throw new IllegalArgumentException("Supply a single offline comparison JSON object on stdin");
        }
        System.out.println(json(System.in));
    }

    @JsonIgnoreProperties("established")
    private interface ArchivedClaim {}

    static String json(InputStream stream) throws IOException {
        int limit = Math.toIntExact(KnowledgeStore.DEFAULT_MAX_SNAPSHOT_PAYLOAD_BYTES);
        byte[] input = stream.readNBytes(limit + 1);
        if (input.length > limit) {
            throw new IllegalArgumentException("Offline comparison exceeds the snapshot size limit");
        }
        ObjectMapper mapper = new ObjectMapper()
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(com.fasterxml.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS)
                // The archive writer also serializes Claim.isEstablished(). The status is authoritative.
                .addMixIn(Claim.class, ArchivedClaim.class);
        return mapper.writeValueAsString(compare(mapper.readValue(input, Input.class)));
    }

    /** Index only current workspace-local references. A status alone cannot supply provenance. */
    static final class CurrentView {
        final KnowledgeSnapshot snapshot;
        final Map<String, Claim> claims = new HashMap<>();
        final Map<String, Source> sources = new HashMap<>();
        private final Map<String, Set<String>> support = new HashMap<>();

        CurrentView(KnowledgeSnapshot archive) {
            String workspace = archive.workspaceId();
            if (workspace == null || workspace.isBlank()) {
                throw new IllegalArgumentException("Missing workspace identity");
            }
            local(workspace, archive.sources(), Source::workspaceId, Source::id);
            local(workspace, archive.claims(), Claim::workspaceId, Claim::id);
            local(workspace, archive.concepts(), Concept::workspaceId, Concept::id);
            local(workspace, archive.representations(), Representation::workspaceId, Representation::id);
            local(workspace, archive.evidence(), Evidence::workspaceId, Evidence::id);
            local(workspace, archive.derivations(), Derivation::workspaceId, Derivation::id);
            snapshot = SourceRevisionView.project(archive, null);
            snapshot.claims().forEach(c -> claims.put(c.id(), c));
            snapshot.sources().forEach(s -> sources.put(s.id(), s));
            for (Evidence row : snapshot.evidence()) {
                if (row.relation() == EvidenceRelation.SUPPORTS && sources.containsKey(row.sourceId())
                        && claims.containsKey(row.claimId())) {
                    support.computeIfAbsent(row.claimId(), ignored -> new TreeSet<>()).add(row.sourceId());
                }
            }
        }

        List<String> sources(String claimId) {
            return List.copyOf(support.getOrDefault(claimId, Set.of()));
        }

        boolean established(String claimId) {
            Claim claim = claims.get(claimId);
            return claim != null && EpistemicPolicy.isEstablished(claim.status())
                    && support.containsKey(claimId);
        }

        private static <T> void local(String workspace, List<T> rows, Function<T, String> owner,
                Function<T, String> identity) {
            Set<String> ids = new HashSet<>();
            for (T row : rows) {
                String id = identity.apply(row);
                if (!workspace.equals(owner.apply(row)) || id == null || id.isBlank() || !ids.add(id)) {
                    throw new IllegalArgumentException("Foreign, missing or duplicate workspace record");
                }
            }
        }
    }
}
