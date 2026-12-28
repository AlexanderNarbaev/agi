package io.matrix.knowledge;

import io.matrix.knowledge.InformationGuidedAcquisition.Account;
import io.matrix.knowledge.InformationGuidedAcquisition.Candidate;
import io.matrix.knowledge.InformationGuidedAcquisition.Policy;
import io.matrix.knowledge.OfflineEvidenceComparison.CurrentView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Q-AD-II-01 and Q-AD-II-03. Compare selection on one common eligible pool.
 * Direction is relative to the requested account and says nothing about its truth.
 * This class only prepares review proposals. The issued authority check and the
 * production offer remain mandatory before any actual acquisition.
 */
public final class OfflineAcquisitionReview {
    private OfflineAcquisitionReview() {}

    public enum Mode { INFORMATION_GAIN, COVERAGE_THEN_GAIN, SUPPORT_REQUEST, CHALLENGE_REQUEST }
    public enum Scope { AS_IMPORTED, CHECK_MODAL_PAIR }
    public enum Status {
        PROPOSED, UNSUPPORTED_REQUEST, INAPPLICABLE_REQUIREMENT, NO_ELIGIBLE_CANDIDATE,
        NO_UNIQUE_DIRECTION, NO_DIRECTIONAL_CANDIDATE, HOLD_MODAL_CONFLICT
    }

    /** A missing prior or a prior support mass of zero conveys no calibrated forecast. */
    public record Proposal(Mode mode, Scope scope, Status status, String candidateId,
            List<String> claimIds, List<String> sourceIds, String targetAccountId,
            int requirementsCovered, int totalCost, double informationGain,
            Double priorSupportMass, String fulfilmentForecast, List<String> conflictsWith) {}

    static List<Proposal> compare(CurrentView view, EvidenceAcquisitionRequest request, int budget) {
        if (request.kind() != EvidenceAcquisitionRequest.Kind.EVIDENCE || request.missing().isEmpty()
                || !EvidenceAcquisitionRequest.CHANNEL_LEARNING.equals(request.channel())
                || !request.allowedActions().contains(request.channel())) {
            return refused(Status.UNSUPPORTED_REQUEST);
        }
        Set<String> required = new HashSet<>();
        for (EvidenceRequirement item : request.missing()) {
            Claim claim = view.claims.get(item.claimId());
            if (!view.established(item.claimId()) || !required.add(item.claimId())
                    || !claim.proposition().equals(item.proposition())
                    || claim.status() != item.status()
                    || (item.sourceId() != null && (!item.sourceId().equals(claim.introducedBySourceId())
                        || !view.sources(claim.id()).contains(item.sourceId())))) {
                return refused(Status.INAPPLICABLE_REQUIREMENT);
            }
        }

        var conflict = InformationGuidedAcquisition.relevantConflict(view.snapshot, request);
        List<Account> accounts = conflict == null ? List.of() : conflict.accounts();
        Map<String, Candidate> candidates = new TreeMap<>();
        for (Candidate item : InformationGuidedAcquisition.candidatesOf(view.snapshot, conflict,
                request.channel())) {
            candidates.put(item.candidateId(), item);
        }
        for (Candidate item : AcquisitionEpisode.requirementCandidates(view.snapshot, request)) {
            candidates.putIfAbsent(item.candidateId(), item);
        }
        List<Candidate> pool = candidates.values().stream()
                .filter(item -> item.totalCost() <= budget)
                .filter(item -> item.claimIds().stream().allMatch(view::established))
                .filter(item -> item.claimIds().size() == 1 && item.sourceIds().size() == 1
                        && view.sources(item.claimIds().getFirst()).contains(item.sourceIds().getFirst()))
                .toList();
        if (pool.isEmpty()) {
            return refused(Status.NO_ELIGIBLE_CANDIDATE);
        }

        // A request for an unrelated prerequisite, or one naming both sides, does not
        // single out an account. No orientation is guessed from the lexical order.
        List<Account> targets = accounts.stream()
                .filter(account -> account.claimIds().stream().anyMatch(required::contains)).toList();
        String target = targets.size() == 1 ? targets.getFirst().accountId() : null;
        List<Proposal> proposals = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            boolean directional = mode == Mode.SUPPORT_REQUEST || mode == Mode.CHALLENGE_REQUEST;
            if (directional && target == null) {
                appendRefusal(proposals, mode, Status.NO_UNIQUE_DIRECTION);
                continue;
            }
            Candidate chosen = choose(mode, accounts, pool, required, target);
            if (chosen == null) {
                appendRefusal(proposals, mode, Status.NO_DIRECTIONAL_CANDIDATE);
                continue;
            }
            Claim claim = view.claims.get(chosen.claimIds().getFirst());
            List<String> conflicts = view.snapshot.claims().stream()
                    .filter(other -> view.established(other.id()) && oppositeModal(claim, other))
                    .map(Claim::id).sorted().toList();
            for (Scope scope : Scope.values()) {
                List<String> holds = scope == Scope.CHECK_MODAL_PAIR ? conflicts : List.of();
                proposals.add(new Proposal(mode, scope,
                        holds.isEmpty() ? Status.PROPOSED : Status.HOLD_MODAL_CONFLICT,
                        chosen.candidateId(), chosen.claimIds(), chosen.sourceIds(), target,
                        coverage(chosen, required), chosen.totalCost(),
                        InformationGuidedAcquisition.informationGain(accounts, chosen),
                        accounts.isEmpty() ? null
                                : InformationGuidedAcquisition.predictedFulfilmentProbability(accounts, chosen),
                        "UNKNOWN", holds));
            }
        }
        return List.copyOf(proposals);
    }

    private static Candidate choose(Mode mode, List<Account> accounts, List<Candidate> pool,
            Set<String> required, String target) {
        if (mode == Mode.INFORMATION_GAIN) {
            var selected = InformationGuidedAcquisition.select(Policy.SYSTEM_SELECTED, accounts, pool);
            return pool.stream().filter(c -> c.candidateId().equals(selected.candidateId()))
                    .findFirst().orElseThrow();
        }
        Comparator<Candidate> cost = Comparator.comparingInt(Candidate::totalCost)
                .thenComparing(Candidate::canonicalKey).thenComparing(Candidate::candidateId);
        if (mode == Mode.COVERAGE_THEN_GAIN) {
            return pool.stream().min(Comparator.<Candidate>comparingInt(c -> coverage(c, required))
                    .reversed().thenComparingDouble(c -> -InformationGuidedAcquisition.informationGain(accounts, c))
                    .thenComparing(cost)).orElseThrow();
        }
        return pool.stream()
                .filter(c -> InformationGuidedAcquisition.informationGain(accounts, c) > 0)
                .filter(c -> mode == Mode.SUPPORT_REQUEST
                        ? c.supportsAccountIds().contains(target) : c.refutesAccountIds().contains(target))
                .min(cost).orElse(null);
    }

    private static int coverage(Candidate candidate, Set<String> required) {
        return (int) candidate.claimIds().stream().filter(required::contains).count();
    }

    private static List<Proposal> refused(Status status) {
        List<Proposal> result = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            appendRefusal(result, mode, status);
        }
        return List.copyOf(result);
    }

    private static void appendRefusal(List<Proposal> proposals, Mode mode, Status status) {
        Arrays.stream(Scope.values()).forEach(scope -> proposals.add(new Proposal(mode, scope,
                status, null, List.of(), List.of(), null, 0, 0, 0, null, "UNKNOWN", List.of())));
    }

    // An additional review hold for the specific English can/cannot alternation. Preserve
    // the order, numbers and conditions of the predicate. Other modals and mixed negation
    // are outside this diagnostic. Neither account's concept or imported scope is changed.
    static boolean oppositeModal(Claim left, Claim right) {
        String subject = subject(left);
        if (subject.isEmpty() || !subject.equals(subject(right))) {
            return false;
        }
        String a = clause(left, subject);
        String b = clause(right, subject);
        return opposite(a, b) || opposite(b, a);
    }

    private static boolean opposite(String positive, String negative) {
        if (!positive.startsWith("can ") || InformationGuidedAcquisition.negated(positive)) {
            return false;
        }
        String predicate = positive.substring("can ".length());
        return negative.equals("cannot " + predicate) || negative.equals("can not " + predicate);
    }

    private static String clause(Claim claim, String subject) {
        String text = claim.proposition().strip().toLowerCase(Locale.ROOT);
        return text.startsWith(subject + " ") ? text.substring(subject.length() + 1) : "";
    }

    private static String subject(Claim claim) {
        String scope = InformationGuidedAcquisition.canonicalScope(claim).toLowerCase(Locale.ROOT);
        return scope.endsWith(" can not") ? scope.substring(0, scope.length() - " can not".length()) : scope;
    }
}
