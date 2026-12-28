package io.matrix.cognitive.report;

import io.matrix.knowledge.Answer;
import io.matrix.knowledge.Claim;
import io.matrix.knowledge.Concept;
import io.matrix.knowledge.EpistemicPolicy;
import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.Source;
import io.matrix.knowledge.SourceRevisionView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The serving side of a learned claim: the evidence it adds to an answer.
 *
 * <p><b>What this does.</b> The retrieval decides which claims a question's <b>words</b> point
 * at. A learned claim is a claim the system has already <b>validated</b> — its proposition was
 * checked to be a verbatim span of its source's text, and the reference was checked to carry
 * it on held-out questions it was never proposed from. So it belongs in the evidence of a
 * question about <b>its concept</b>, even when the words did not point at it.</p>
 *
 * <p><b>Why the concept and not the words.</b> A rule that matched on the question's tokens
 * would be the retriever's own rule, and the CRJ-01 protocol names that confound exactly:
 * "the gain is retrieval by overlap" (A3, REJECTED for transfer). The concept is the
 * workspace's own semantic anchor — the thing the question was resolved to be about — so a
 * learned claim applies to a <b>different</b> question about the same thing, which is what
 * makes it learned competence rather than a cache.</p>
 *
 * <p><b>What it may not do.</b> It may not add a claim whose source is no longer in the
 * workspace: a learned claim is a fact about <b>this</b> workspace, and a claim whose
 * document is gone is a claim about nothing. And it may not add a claim the answer already
 * carries.</p>
 *
 * <p><b>And the applicability is not the concept ALONE (R-EPIS-16).</b> A concept match
 * alone is too coarse: it gave a question about a concept <b>every</b> learned claim of that
 * concept, from <b>any</b> document — including a claim validated against a document the
 * question's evidence never touches, and therefore about a different part of the concept
 * altogether. The rule now requires the concept match <b>and</b> a common document: the
 * answer's evidence must draw on one of the sources the claim was <b>validated against</b>
 * (its own source, and the sources observed with it).</p>
 *
 * <p><b>Why that is the right scope and not a weaker one.</b> The learner's agreement gate
 * established that the reference carried the claim on <b>every</b> held-out question, and
 * those questions' evidence came from exactly those sources. So the claim's validated scope
 * IS "what the workspace says about this concept, drawn from these documents", and the
 * narrowed rule applies the claim exactly where that validation speaks. It can only
 * <b>extend</b> the coverage of a body of evidence the answer already rests on; it can never
 * import a document's subject into a question that never touched it.</p>
 *
 * <p><b>And it fails CLOSED.</b> An answer with no sources, or a claim with no support, has
 * no common document — so nothing is added. The rule may not be defeated by missing
 * data.</p>
 */
public final class LearnedClaims {

    private LearnedClaims() {
    }

    /**
     * The learned claims that apply to an answer.
     *
     * @param answer   the answer the question resolved to
     * @param learned  the workspace's learned claims
     * @return the applicable ones, in the order they were given
     */
    public static List<LearnedClaim> applicableTo(Answer answer, List<LearnedClaim> learned) {
        if (answer == null || !answer.answered() || learned == null || learned.isEmpty()) {
            return List.of();
        }
        List<String> conceptIds = new ArrayList<>();
        for (Concept concept : answer.concepts()) {
            conceptIds.add(concept.id());
        }
        if (conceptIds.isEmpty()) {
            return List.of();
        }
        List<String> sourceIds = new ArrayList<>();
        for (io.matrix.knowledge.Source source : answer.sources()) {
            sourceIds.add(source.id());
        }
        return learned.stream()
                .filter(claim -> conceptIds.contains(claim.conceptId()))
                .filter(claim -> sharesADocument(claim, sourceIds))
                .toList();
    }

    /**
     * Whether the answer's evidence and the claim's validated support draw on a COMMON
     * document.
     *
     * @param claim         the learned claim
     * @param answerSources the sources the answer's evidence comes from
     * @return true when they share at least one document
     */
    private static boolean sharesADocument(LearnedClaim claim, List<String> answerSources) {
        if (claim.support().isEmpty() || answerSources.isEmpty()) {
            // nothing to compare, so nothing is shown to be in scope: the rule fails closed
            return false;
        }
        for (String sourceId : claim.support()) {
            if (answerSources.contains(sourceId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The claims the learned claims add to an answer's evidence.
     *
     * @param workbench    the workspace the claims are read from
     * @param workspaceId  the workspace
     * @param answer       the answer
     * @param learned      the workspace's learned claims
     * @return the claims to add; empty when none applies
     */
    public static List<Claim> additions(KnowledgeWorkbench workbench, String workspaceId,
                                        Answer answer, List<LearnedClaim> learned) {
        return workbench == null ? List.of() : additions(
                SourceRevisionView.project(workbench.workspace(workspaceId), null),
                answer, learned);
    }

    static List<Claim> additions(KnowledgeSnapshot snapshot, Answer answer, List<LearnedClaim> learned) {
        return currentMatches(snapshot, answer, learned).stream().map(Match::claim).toList();
    }

    private record Match(LearnedClaim promotion, Claim claim, Source source) {}

    /** A historical promotion cannot override a later correction, even under the original ID. */
    private static List<Match> currentMatches(KnowledgeSnapshot snapshot, Answer answer, List<LearnedClaim> learned) {
        var applicable = applicableTo(answer, learned);
        if (applicable.isEmpty()) return List.of();
        var sources = new HashMap<String, Source>();
        for (Source source : snapshot.sources()) sources.put(source.id(), source);
        var claims = new HashMap<String, Claim>();
        for (Claim claim : snapshot.claims()) claims.put(claim.id(), claim);
        var matches = new ArrayList<Match>();
        for (LearnedClaim record : applicable) {
            Claim claim = claims.get(record.claimId());
            Source source = sources.get(record.sourceId());
            if (claim != null && source != null && snapshot.workspaceId().equals(record.workspaceId())
                    && claim.conceptId().equals(record.conceptId())
                    && claim.proposition().equals(record.proposition())
                    && source.id().equals(claim.introducedBySourceId())
                    && EpistemicPolicy.isCitable(claim.status())
                    && !SourceRevisionView.awaitingRevalidation(claim)) {
                matches.add(new Match(record, claim, source));
            }
        }
        return matches;
    }

    /** The reference reader has the full selected workspace as its scope. */
    static Answer applyToReference(KnowledgeSnapshot snapshot, Answer answer, List<LearnedClaim> learned) {
        if (learned == null || learned.isEmpty() || !answer.answered()) return answer;
        var scope = snapshot.sources().stream().map(Source::id).collect(Collectors.toSet());
        return applyInScope(snapshot, answer, learned, scope);
    }

    /**
     * Apply each promotion to the evidence originally retrieved by this
     * procedure. A source added here cannot enable a second promotion.
     * Outside its normal reading, require joint validation with an actual
     * in-scope citation and disclose the extension before the file is hashed.
     */
    static Answer applyInScope(KnowledgeSnapshot snapshot, Answer answer, List<LearnedClaim> learned,
            Set<String> support) {
        var matches = currentMatches(snapshot, answer, learned);
        if (matches.isEmpty()) return answer;
        var sources = new LinkedHashMap<String, Source>();
        for (Source source : answer.sources()) sources.put(source.id(), source);
        var anchors = sources.keySet().stream().filter(support::contains).sorted().toList();
        var notes = new ArrayList<>(answer.limitations());
        var included = new HashSet<String>();
        for (Claim claim : answer.claims()) included.add(claim.id());
        var claims = new ArrayList<>(answer.claims());
        for (Match match : matches) {
            LearnedClaim record = match.promotion();
            if (included.contains(record.claimId())) continue;
            var shared = anchors.stream().filter(record.support()::contains).toList();
            if (shared.isEmpty()) continue;
            Claim claim = match.claim();
            String origin = record.sourceId();
            if (!support.contains(origin)) {
                if (!record.support().contains(origin)) continue;
                notes.add("Learned claim " + claim.id() + " uses source " + origin
                        + " outside the procedure's source set. Joint validation also covered "
                        + String.join(", ", shared) + ".");
            }
            sources.putIfAbsent(origin, match.source());
            claims.add(claim);
            included.add(claim.id());
        }
        if (claims.size() == answer.claims().size()) return answer;
        return new Answer(answer.question(), answer.level(), answer.answered(), answer.abstentionReason(),
                answer.statement(), answer.supportScore(), answer.support(), answer.concepts(),
                claims, List.copyOf(sources.values()), notes, answer.gaps(), answer.unmatchedTerms(), answer.premise());
    }

    /**
     * The answer with the learned claims' evidence in it.
     *
     * @param workbench   the workspace the claims are read from
     * @param workspaceId the workspace
     * @param answer      the answer
     * @param learned     the workspace's learned claims
     * @return the answer, with the applicable learned claims' claims in its evidence
     */
    public static Answer apply(KnowledgeWorkbench workbench, String workspaceId, Answer answer,
                                List<LearnedClaim> learned) {
        return workbench == null ? answer : applyToReference(
                SourceRevisionView.project(workbench.workspace(workspaceId), null), answer, learned);
    }

    /**
     * Whether the answer carries a learned claim.
     *
     * @param answer  the answer
     * @param learned the workspace's learned claims
     * @return whether a learned claim contributed
     */
    public static boolean contributed(Answer answer, List<LearnedClaim> learned) {
        if (answer == null || learned == null || answer.claims().isEmpty()) {
            return false;
        }
        List<String> claimIds = learned.stream().map(LearnedClaim::claimId).toList();
        return answer.claims().stream().anyMatch(claim -> claimIds.contains(claim.id()));
    }
}
