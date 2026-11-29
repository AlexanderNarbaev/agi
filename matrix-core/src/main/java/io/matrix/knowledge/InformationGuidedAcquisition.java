package io.matrix.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / INFORMATION-GUIDED ACQUISITION — the criterion that chooses which evidence to
 * acquire.
 *
 * <p><b>What this decides.</b> A workspace faces an uncertainty and there is more than one
 * thing it could look at. This class decides <b>which</b> thing to look at, by what the
 * observation would <b>separate</b>, at what <b>cost</b>, and under what <b>authority</b>. The
 * alternative — choosing by what is merely <b>uncovered</b> — is a coverage criterion and not a
 * discriminating one, and the two are kept apart here on purpose: a candidate that covers a
 * great deal and separates nothing is not preferred, and a candidate that separates a great
 * deal and covers nothing is preferred on the separation.</p>
 *
 * <h2>Where the accounts and the candidates come from</h2>
 * <p>They come from the <b>workspace's own claims</b>, read by the <b>production detectors</b>:
 * the accounts are the two sides of a conflict that {@link ClaimConflictDetector} reports, the
 * candidates are the claims that bear on that conflict, and the relation between a candidate
 * and an account is a <b>contradiction</b> (the production {@link ContradictionDetector}) or a
 * <b>corroboration</b> (the production content-term overlap). Nothing is read from a fixture,
 * and nothing is read from an oracle.</p>
 *
 * <h2>What the outcome-blindness is</h2>
 * <p>The criterion is a <b>pure function</b> of two things: the <b>accounts</b> (the competing
 * readings of the uncertainty, each with a prior) and the <b>candidates</b> (the possible
 * observations, each with what it supports, what it refutes, its cost and its required
 * authority). <b>Which account is true is not an input, and there is no field of either record
 * in which it could be carried.</b> The workspace holds two accounts and does not know which of
 * them holds; a caller that knows the truth cannot leak it into this decision, because the
 * decision has nowhere to put it. That is the whole guarantee, and it is structural rather than
 * a promise.</p>
 *
 * <h2>The measure</h2>
 * <p>The expected information gain of a candidate is the <b>entropy of the observation's
 * outcome</b> under the prior over the accounts, in bits. The observation's outcome under an
 * account is <b>deterministic</b>: the candidate either supports that account, refutes it, or
 * leaves it inconclusive. A candidate that supports every account, or refutes every account,
 * or leaves every account inconclusive, has a <b>one-point</b> outcome distribution and carries
 * <b>no</b> information — which is the honest report for a candidate that separates nothing.</p>
 *
 * <h2>The tie-break, and why it is declared</h2>
 * <p>When two candidates carry the same gain the criterion cannot choose between them on the
 * evidence, and it says so: the choice is a <b>documented tie-break</b> and not a discriminating
 * one. The tie-break is fixed in advance and is <b>deterministic</b>: the lower total cost
 * first, and then the lexicographically smaller candidate identifier. The identifier is a
 * canonical key, not a hash of anything that could move between runs, so the same pool always
 * yields the same choice.</p>
 *
 * <h2>What this class does NOT do</h2>
 * <p>It does not decide whether the evidence may be counted: that is
 * {@link EvidenceAcquisition#offer(EvidenceAcquisitionRequest, String, List, KnowledgeSnapshot)}
 * and it is the only place that decides it. It does not import anything, it does not adjudicate
 * a conflict, it does not widen a scope and it does not own a store. It chooses; the offer
 * disposes; the serving path records.</p>
 */
public final class InformationGuidedAcquisition {

    /** The environment a corpus acquisition episode binds its authorities to. */
    public static final String ENVIRONMENT_CORPUS = "knowledge.corpus";

    /** The permission an acquisition of evidence needs. */
    public static final String PERMISSION_ACQUIRE = "ACQUIRE_EVIDENCE";

    /** The rationale rests on the EXPECTED INFORMATION GAIN of the candidate. */
    public static final String RATIONALE_INFORMATION_GAIN = "INFORMATION_GAIN";

    /** The rationale rests on the COVERAGE of the candidate, and not on a separation. */
    public static final String RATIONALE_COVERAGE = "COVERAGE";

    /** The observation's outcome: the candidate supports the account. */
    public static final String OUTCOME_SUPPORTS = "SUPPORTS";

    /** The observation's outcome: the candidate refutes the account. */
    public static final String OUTCOME_REFUTES = "REFUTES";

    /** The observation's outcome: the candidate leaves the account inconclusive. */
    public static final String OUTCOME_INCONCLUSIVE = "INCONCLUSIVE";

    /** The number of shared content terms two claims must have to bear on one another. */
    public static final int SHARED_CONTENT_TERMS = ClaimConflictDetector.MINIMUM_SHARED_CONTENT_TERMS;

    /**
     * THE MODAL AUXILIARIES — the words that open a verb phrase.
     *
     * <p><b>Why this class knows about them.</b> The extraction reads a claim's subject as
     * everything before the first declarative verb, and {@code be} is one — so a modal that
     * stands in front of it is swallowed into the subject and the claim's scope. Two sides of
     * one statement therefore get two scopes, and a detector that compares scopes reads them
     * as two statements about different things.</p>
     *
     * <p><b>Why the fix is HERE and not in the extraction.</b> The extraction is global: it
     * decides what every corpus in the system yields, and changing it moves the shipped
     * corpora's claim set, their scopes and their concept identifiers — a published baseline
     * with it. The acquisition path is <b>opt-in</b>: it runs only when a journey acquires
     * evidence. So the acquisition path derives its OWN <b>canonical scope</b> — the scope
     * with a trailing modal auxiliary removed — and compares THAT. The global semantics are
     * untouched, the shipped corpora are untouched, and the acquisition sees the contest the
     * corpus actually holds.</p>
     */
    private static final Set<String> MODAL_AUXILIARIES = Set.of(
            "can", "cannot", "could", "may", "might", "must", "shall", "should", "will",
            "would");

    /** The words that carry a statement's POLARITY. */
    private static final Set<String> NEGATIONS = Set.of(
            "not", "no", "never", "cannot", "nothing", "neither", "nor");

    private InformationGuidedAcquisition() {
    }

    /**
     * Which policy chooses among the candidate acquisitions.
     *
     * <p><b>Why the policies are in the production code.</b> The comparison of the arms is a
     * measurement, and a measurement that re-implements the criterion would be measuring a
     * different criterion. The three orderings therefore live <b>here</b>, once, and the
     * evaluation instrument asks this class which candidate each arm would have taken.
     * <b>There is no randomness in this class at all</b>: the seeded arm's order is drawn by the
     * instrument and handed over as an ordered candidate list, so no runtime path ever draws a
     * random number.</p>
     */
    public enum Policy {

        /** The information-guided criterion: the greatest expected information gain wins. */
        SYSTEM_SELECTED,

        /** The canonical fixed order: the lexicographically smallest candidate identifier. */
        FIXED_ORDER,

        /** The passive stream: the candidates in the order the caller locked before the trial. */
        PASSIVE,

        /**
         * The seeded-random arm: the order the <b>evaluation instrument</b> drew.
         *
         * <p><b>Why there is no random source here.</b> The permutation is drawn by the
         * instrument, with a declared seed, and handed over as an <b>ordered list of candidate
         * identifiers</b>. This class never draws a number and never reads a clock: the arm is
         * an arbitrary order, and it is arbitrary <b>deterministically</b>, so a reader can
         * reproduce it byte for byte. The instrument's seed and the permutation it produced are
         * recorded in the wave's freeze.</p>
         */
        SEEDED_RANDOM,

        /**
         * The system-selected arm with the <b>revision switched off</b>.
         *
         * <p>The selection is <b>identical</b> to {@link #SYSTEM_SELECTED} — that is the point
         * of the arm: it isolates the <b>revision</b> from the <b>selection</b>. The acquisition
         * is authorised and offered exactly as it is under the system-selected arm, but the
         * observation is <b>not applied</b> to the workspace's own model, so nothing becomes
         * durable and the later task cannot benefit from what was acquired.</p>
         */
        SYSTEM_SELECTED_NO_REVISION
    }

    /**
     * A competing account of the task's uncertainty.
     *
     * @param accountId  the account's identity
     * @param proposition what the account says
     * @param prior       how much the workspace's own evidence favours this account
     * @param claimIds    the claims the account rests on
     */
    public record Account(String accountId, String proposition, double prior,
            List<String> claimIds) {

        public Account {
            accountId = accountId == null ? "" : accountId;
            proposition = proposition == null ? "" : proposition;
            claimIds = List.copyOf(claimIds == null ? List.of() : claimIds);
            if (prior < 0.0 || Double.isNaN(prior)) {
                throw new IllegalArgumentException("an account's prior may not be negative");
            }
        }
    }

    /**
     * One possible observation, and everything the choice has to weigh.
     *
     * <p><b>The five facts a candidate carries</b>, and each of them is a reason the candidate
     * may be chosen or may not:</p>
     * <ul>
     *   <li>the <b>task uncertainty</b> — the question the observation would reduce. A choice
     *       without an uncertainty is a choice without a reason.</li>
     *   <li>the <b>separating accounts</b> — the accounts the observation supports and the
     *       accounts it refutes. These are what the gain is computed from.</li>
     *   <li>the <b>prediction</b> — what the candidate is expected to show, committed
     *       <b>before</b> any outcome is disclosed. The prediction is a forecast and is
     *       recorded as one.</li>
     *   <li>the <b>cost</b> — the acquisition cost and the verification cost, separately. An
     *       observation that is cheap to obtain and expensive to check is not cheap.</li>
     *   <li>the <b>required authority</b> — the channel the request authorises and the
     *       capability the acquisition needs. The request records what the caller is allowed
     *       to do; it is not an authority by itself.</li>
     * </ul>
     *
     * @param candidateId        the candidate's identity
     * @param canonicalKey       the candidate's CONTENT-ADDRESSED key — the proposition it
     *                            would acquire. It is the tie-break's key, and it must not
     *                            carry the workspace: the candidate's own identifier does,
     *                            because a claim's id is a digest of the workspace, the
     *                            concept and the proposition. A tie-break on that id would
     *                            decide differently in two workspaces that hold the same
     *                            evidence, and two arms measured in two workspaces would
     *                            then be measured on different selections
     * @param taskUncertainty    the question the observation would reduce
     * @param supportsAccountIds the accounts the observation supports
     * @param refutesAccountIds  the accounts the observation refutes
     * @param claimIds           the claims the observation would bring
     * @param sourceIds          the sources the observation would bring
     * @param acquisitionCost    what the acquisition costs
     * @param verificationCost   what the verification costs
     * @param channel            the authorised channel the evidence may arrive through
     * @param capability         the capability the acquisition needs
     * @param rationale          why the candidate is worth considering, in prose
     */
    public record Candidate(String candidateId, String canonicalKey, String taskUncertainty,
            List<String> supportsAccountIds, List<String> refutesAccountIds,
            List<String> claimIds, List<String> sourceIds, int acquisitionCost,
            int verificationCost, String channel, String capability, String rationale) {

        public Candidate {
            candidateId = candidateId == null ? "" : candidateId;
            canonicalKey = canonicalKey == null ? "" : canonicalKey;
            taskUncertainty = taskUncertainty == null ? "" : taskUncertainty;
            supportsAccountIds = List.copyOf(
                    supportsAccountIds == null ? List.of() : supportsAccountIds);
            refutesAccountIds = List.copyOf(refutesAccountIds == null ? List.of()
                    : refutesAccountIds);
            claimIds = List.copyOf(claimIds == null ? List.of() : claimIds);
            sourceIds = List.copyOf(sourceIds == null ? List.of() : sourceIds);
            channel = channel == null ? "" : channel;
            capability = capability == null ? "" : capability;
            rationale = rationale == null ? "" : rationale;
        }

        /** What the acquisition and the verification cost together. */
        public int totalCost() {
            return acquisitionCost + verificationCost;
        }
    }

    /**
     * The choice the criterion made.
     *
     * @param candidateId             the candidate that was chosen
     * @param expectedInformationGain the gain the choice was made on, in bits
     * @param totalCost               what the chosen candidate costs
     * @param discriminating          whether the gain was strictly better than every other
     *                                 candidate's — a false value means the choice was a
     *                                 documented tie-break and not a discriminating choice
     * @param rationaleKind           which measure the rationale rests on
     * @param rationale               the rationale, in words a reader can act on
     * @param tieBreak                which rule broke the tie, or empty when none did
     */
    public record Choice(String candidateId, double expectedInformationGain, int totalCost,
            boolean discriminating, String rationaleKind, String rationale, String tieBreak) {

        public Choice {
            candidateId = candidateId == null ? "" : candidateId;
            rationaleKind = rationaleKind == null ? "" : rationaleKind;
            rationale = rationale == null ? "" : rationale;
            tieBreak = tieBreak == null ? "" : tieBreak;
        }
    }

    /**
     * A conflict of the workspace's own claims: two accounts of the same thing.
     *
     * @param conflictId the conflict's identity
     * @param reason     why the detector called it a conflict
     * @param first      the first account
     * @param second     the second account
     */
    public record Conflict(String conflictId, String reason, Account first, Account second) {

        public Conflict {
            conflictId = conflictId == null ? "" : conflictId;
            reason = reason == null ? "" : reason;
        }

        /** The conflict's two accounts. */
        public List<Account> accounts() {
            return List.of(first, second);
        }

        /** The identifiers of the claims the two sides rest on. */
        public List<String> claimIds() {
            List<String> ids = new ArrayList<>();
            ids.addAll(first.claimIds());
            ids.addAll(second.claimIds());
            return ids;
        }
    }

    /**
     * The expected information gain of one candidate, in bits.
     *
     * <p>The observation's outcome under an account is <b>deterministic</b>: the candidate
     * supports that account, refutes it, or leaves it inconclusive. The gain is therefore the
     * entropy of the outcome distribution under the prior over the accounts. A candidate that
     * supports every account, or refutes every account, or leaves every account inconclusive,
     * has a <b>one-point</b> outcome distribution and carries <b>no</b> information — which is
     * the honest report for a candidate that separates nothing.</p>
     *
     * @param accounts  the competing accounts
     * @param candidate the candidate being weighed
     * @return the gain in bits
     */
    public static double informationGain(List<Account> accounts, Candidate candidate) {
        if (accounts == null || accounts.isEmpty() || candidate == null) {
            return 0.0;
        }
        Map<String, Double> mass = new LinkedHashMap<>();
        mass.put(OUTCOME_SUPPORTS, 0.0);
        mass.put(OUTCOME_REFUTES, 0.0);
        mass.put(OUTCOME_INCONCLUSIVE, 0.0);
        double total = 0.0;
        for (Account account : accounts) {
            total += account.prior();
        }
        if (total <= 0.0) {
            return 0.0;
        }
        for (Account account : accounts) {
            String outcome = outcomeUnder(account, candidate);
            mass.put(outcome, mass.get(outcome) + account.prior() / total);
        }
        double entropy = 0.0;
        for (double probability : mass.values()) {
            if (probability > 0.0) {
                entropy -= probability * (Math.log(probability) / Math.log(2.0));
            }
        }
        return entropy;
    }

    /**
     * The outcome the candidate's observation would have, under one account.
     *
     * @param account   the account
     * @param candidate the candidate
     * @return the outcome's name
     */
    private static String outcomeUnder(Account account, Candidate candidate) {
        if (candidate.refutesAccountIds().contains(account.accountId())) {
            return OUTCOME_REFUTES;
        }
        if (candidate.supportsAccountIds().contains(account.accountId())) {
            return OUTCOME_SUPPORTS;
        }
        return OUTCOME_INCONCLUSIVE;
    }

    /**
     * Chooses among the candidate acquisitions.
     *
     * <p><b>The selection rule, fixed in advance.</b> Under {@link Policy#SYSTEM_SELECTED} the
     * candidate with the <b>greatest expected information gain</b> wins; among the candidates
     * that share the greatest gain the <b>cheapest</b> wins; among those the
     * <b>lexicographically smallest identifier</b> wins. Under {@link Policy#FIXED_ORDER} the
     * lexicographically smallest identifier wins outright, and under {@link Policy#PASSIVE} the
     * first candidate of the list the caller locked before the trial wins.</p>
     *
     * <p><b>What the choice reports.</b> {@link Choice#discriminating()} is <b>false</b> when
     * more than one candidate shared the greatest gain: the criterion could not tell them
     * apart on the evidence, and the record says that instead of pretending it could.</p>
     *
     * @param policy     which policy chooses
     * @param accounts   the competing accounts
     * @param candidates the candidate acquisitions, in the order the policy may need them
     * @return the choice, or null when there is no candidate at all
     */
    public static Choice select(Policy policy, List<Account> accounts,
            List<Candidate> candidates) {
        return select(policy, accounts, candidates, List.of());
    }

    /**
     * Chooses among the candidate acquisitions, under an order the caller supplied.
     *
     * <p><b>What the order is for.</b> The {@link Policy#PASSIVE} arm takes the stream the
     * caller locked before the trial, and the {@link Policy#SEEDED_RANDOM} arm takes the
     * permutation the evaluation instrument drew. Both arrive here as an <b>ordered list of
     * candidate identifiers</b>, and this class never draws a number itself — so no runtime
     * path anywhere in the system contains a random source.</p>
     *
     * @param policy     which policy chooses
     * @param accounts   the competing accounts
     * @param candidates the candidate acquisitions, in the canonical order
     * @param order      the ordered candidate identifiers the caller supplied
     * @return the choice, or null when there is no candidate at all
     */
    public static Choice select(Policy policy, List<Account> accounts,
            List<Candidate> candidates, List<String> order) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        Policy rule = policy == null ? Policy.SYSTEM_SELECTED : policy;
        List<String> supplied = order == null ? List.of() : order;
        if (rule == Policy.PASSIVE || rule == Policy.SEEDED_RANDOM) {
            Candidate first = firstOf(supplied, candidates);
            if (first == null) {
                first = candidates.get(0);
            }
            String kind = rule == Policy.PASSIVE ? "the passive stream" : "the seeded order";
            return new Choice(first.candidateId(), informationGain(accounts, first),
                    first.totalCost(), false, RATIONALE_COVERAGE,
                    kind + " was locked before the trial and its first entry is taken as it "
                            + "stands; the order does not choose on the evidence, and the record "
                            + "says so",
                    rule == Policy.PASSIVE ? "PASSIVE_STREAM" : "SEEDED_RANDOM_ORDER");
        }
        List<Candidate> ordered = new ArrayList<>(candidates);
        ordered.sort((left, right) -> left.candidateId().compareTo(right.candidateId()));
        if (rule == Policy.FIXED_ORDER) {
            Candidate first = ordered.get(0);
            return new Choice(first.candidateId(), informationGain(accounts, first),
                    first.totalCost(), false, RATIONALE_COVERAGE,
                    "the canonical fixed order was applied and the first candidate in it is "
                            + "taken as it stands; the order does not choose on the evidence, "
                            + "and the record says so",
                    "FIXED_ORDER");
        }
        // ── THE INFORMATION-GUIDED CRITERION ────────────────────────────────────────
        // The SYSTEM_SELECTED_NO_REVISION arm selects EXACTLY as the SYSTEM_SELECTED arm
        // does — that is the whole point of the arm: it isolates the revision from the
        // selection, and it must not differ in what it chooses.
        double best = Double.NEGATIVE_INFINITY;
        int bestCount = 0;
        for (Candidate candidate : candidates) {
            double gain = informationGain(accounts, candidate);
            if (gain > best + 1e-12) {
                best = gain;
                bestCount = 1;
            } else if (gain > best - 1e-12) {
                bestCount++;
            }
        }
        List<Candidate> atBest = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (informationGain(accounts, candidate) > best - 1e-12) {
                atBest.add(candidate);
            }
        }
        atBest.sort((left, right) -> {
            int byCost = Integer.compare(left.totalCost(), right.totalCost());
            // THE CANONICAL KEY, NOT THE IDENTIFIER. The identifier embeds the workspace,
            // so a tie-break on it would decide differently in two workspaces holding the
            // same evidence — and the wave's arms each run in their OWN workspace.
            return byCost != 0 ? byCost
                    : left.canonicalKey().compareTo(right.canonicalKey());
        });
        Candidate chosen = atBest.get(0);
        String tieBreak = "";
        if (bestCount > 1) {
            tieBreak = atBest.size() > 1 && atBest.get(0).totalCost() == atBest.get(1).totalCost()
                    ? "CANONICAL_CANDIDATE_KEY"
                    : "LOWEST_TOTAL_COST";
        }
        boolean discriminating = bestCount == 1 && best > 0.0;
        String rationale = discriminating
                ? "the candidate separates the competing accounts better than every other "
                        + "candidate: its expected information gain is " + format(best)
                        + " bits, and no other candidate reaches it"
                : "the candidates carry the same expected information gain of " + format(best)
                        + " bits, so the criterion could not tell them apart on the evidence and "
                        + "the choice was a documented tie-break ("
                        + (tieBreak.isEmpty() ? "CANONICAL_CANDIDATE_KEY" : tieBreak) + ")";
        return new Choice(chosen.candidateId(), best, chosen.totalCost(), discriminating,
                RATIONALE_INFORMATION_GAIN, rationale, tieBreak);
    }

    /**
     * The first candidate of a supplied order that the pool actually holds.
     *
     * @param order      the ordered candidate identifiers
     * @param candidates the pool
     * @return the candidate, or null when the order names none of them
     */
    private static Candidate firstOf(List<String> order, List<Candidate> candidates) {
        for (String identifier : order) {
            for (Candidate candidate : candidates) {
                if (candidate.candidateId().equals(identifier)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /**
     * The probability that an acquisition of the chosen candidate will be fulfilled.
     *
     * <p>The probability is the <b>prior mass of the accounts the candidate supports</b>: if the
     * world is one of the accounts the candidate supports, then the evidence it brings is the
     * evidence the world holds, and the offer of that evidence is expected to be fulfilled. The
     * number is computed from the prior alone and reads <b>no</b> outcome, so it is a forecast
     * and not a restatement of what happened.</p>
     *
     * @param accounts  the competing accounts
     * @param candidate the candidate
     * @return the probability, between 0 and 1
     */
    public static double predictedFulfilmentProbability(List<Account> accounts,
            Candidate candidate) {
        if (accounts == null || accounts.isEmpty() || candidate == null) {
            return 0.0;
        }
        double total = 0.0;
        for (Account account : accounts) {
            total += account.prior();
        }
        if (total <= 0.0) {
            return 0.0;
        }
        double supporting = 0.0;
        for (Account account : accounts) {
            if (candidate.supportsAccountIds().contains(account.accountId())) {
                supporting += account.prior();
            }
        }
        return supporting / total;
    }

    /**
     * The predicted disposition of an offer, from the forecast alone.
     *
     * <p>The threshold is fixed in advance: a forecast of at least one half predicts a
     * fulfilment, and anything below predicts that the fulfilment will not happen. The
     * prediction is <b>committed before the outcome is disclosed</b> and it can be wrong; the
     * discrepancy is recorded when it is.</p>
     *
     * @param probability the forecast
     * @return the predicted disposition
     */
    public static String predictedDisposition(double probability) {
        return probability >= 0.5 ? EvidenceAcquisition.FULFILLED : "NOT_FULFILLED";
    }

    /**
     * The conflicts a workspace's own claims hold.
     *
     * <p>The accounts are <b>derived by the production detector</b> — the corpus-level
     * {@link ClaimConflictDetector}, which is the same detector the workspace's own
     * adjudication uses — and not read from a fixture. A workspace that holds two accounts of
     * the same thing has an uncertainty, and the uncertainty is what the workspace itself
     * reports.</p>
     *
     * <p>The <b>prior</b> of an account is the share of the <b>workspace's own claims</b> that
     * corroborate it and contradict neither side. A workspace that holds nothing in favour of
     * either side therefore holds them <b>equally</b>, and the forecast that follows says so —
     * a workspace with no reason to favour one account has no reason to expect one.</p>
     *
     * @param view the workspace as it is now
     * @return the conflicts, in the order the detector reported them
     */
    public static List<Conflict> conflictsOf(KnowledgeSnapshot view) {
        List<Conflict> conflicts = new ArrayList<>();
        if (view == null) {
            return conflicts;
        }
        Map<String, Source> sourcesById = new LinkedHashMap<>();
        for (Source source : view.sources()) {
            sourcesById.put(source.id(), source);
        }
        int index = 0;
        for (ClaimConflictDetector.Conflict detected : ClaimConflictDetector.detect(
                view.claims(), sourcesById, view)) {
            index++;
            List<ClaimConflictDetector.Side> sides = detected.sides();
            if (sides.size() < 2) {
                continue;
            }
            Account first = accountOf("account-" + index + "-" + sides.get(0).claimId(),
                    sides.get(0), view);
            Account second = accountOf("account-" + index + "-" + sides.get(1).claimId(),
                    sides.get(1), view);
            conflicts.add(new Conflict("conflict-" + index, detected.reason(), first, second));
        }
        // ── THE CANONICAL-SCOPE CONTESTS — the acquisition path's own reading ──────
        //
        // The production detector compares two claims by their SCOPE, and the extraction's
        // scope carries the modal that tells the two sides of a statement apart. A contest
        // the workspace actually holds is therefore invisible to it, and the acquisition path
        // would have no accounts to weigh its candidates against.
        //
        // This second pass reads the SAME claims on the acquisition path's CANONICAL SCOPE.
        // It adds no table, no detector and no global change: it is a reading of the claims
        // the workspace already holds, and it is the reason the acquisition path can see the
        // contest. The pairs are already ruled out if the production detector already
        // reported them, so a contest is never counted twice.
        Set<String> reported = new LinkedHashSet<>();
        for (Conflict conflict : conflicts) {
            for (String first : conflict.first().claimIds()) {
                for (String second : conflict.second().claimIds()) {
                    reported.add(first + "|" + second);
                    reported.add(second + "|" + first);
                }
            }
        }
        List<Claim> claims = view.claims();
        for (int left = 0; left < claims.size(); left++) {
            for (int right = left + 1; right < claims.size(); right++) {
                Claim firstClaim = claims.get(left);
                Claim secondClaim = claims.get(right);
                if (!contradicts(firstClaim, secondClaim)) {
                    continue;
                }
                if (reported.contains(firstClaim.id() + "|" + secondClaim.id())) {
                    continue;
                }
                index++;
                Account first = accountOf("account-" + index + "-" + firstClaim.id(),
                        firstClaim, view);
                Account second = accountOf("account-" + index + "-" + secondClaim.id(),
                        secondClaim, view);
                conflicts.add(new Conflict("conflict-" + index,
                        "the two claims have the same canonical scope and opposite polarity",
                        first, second));
            }
        }
        return conflicts;
    }

    /**
     * One side of a conflict, with its prior.
     *
     * @param accountId the account's identity
     * @param claim     the claim the account rests on
     * @param view      the workspace the claim belongs to
     * @return the account
     */
    private static Account accountOf(String accountId, Claim claim, KnowledgeSnapshot view) {
        double support = 0.0;
        for (Claim other : view.claims()) {
            if (other.id().equals(claim.id())) {
                support += 1.0;
                continue;
            }
            if (corroborates(other, claim.proposition())) {
                support += 1.0;
            }
        }
        return new Account(accountId, claim.proposition(), support, List.of(claim.id()));
    }

    /**
     * One side of a conflict, with its prior.
     *
     * @param accountId the account's identity
     * @param side      the side the detector reported
     * @param view      the workspace the side belongs to
     * @return the account
     */
    private static Account accountOf(String accountId, ClaimConflictDetector.Side side,
            KnowledgeSnapshot view) {
        double support = 0.0;
        Set<String> own = Set.of(side.claimId());
        for (Claim claim : view.claims()) {
            if (own.contains(claim.id())) {
                support += 1.0;
                continue;
            }
            if (corroborates(claim, side.proposition())) {
                support += 1.0;
            }
        }
        return new Account(accountId, side.proposition(), support, List.of(side.claimId()));
    }

    /**
     * The conflict a request is about.
     *
     * <p><b>Why the request's requirement need not be a SIDE of the conflict.</b> The request
     * asks for a <b>missing prerequisite</b>: the evidence that would settle a question. That
     * evidence is normally <b>not</b> one of the two accounts of the contest — it is the
     * evidence that <b>bears on</b> the contest, and bearing on it is exactly what makes it
     * worth acquiring. A criterion that only recognised a request whose requirement is
     * already one of the two sides would therefore never discriminate anything: it would
     * only ever be asked about a contest it had already resolved.</p>
     *
     * <p>So the conflict is the one whose <b>candidate pool</b> carries a claim the request
     * names. A request that names no requirement that bears on any conflict has <b>no</b>
     * conflict, and the criterion is then told so rather than being given one.</p>
     *
     * @param view    the workspace as it is now
     * @param request the request
     * @return the conflict, or null when the request bears on none
     */
    public static Conflict relevantConflict(KnowledgeSnapshot view,
            EvidenceAcquisitionRequest request) {
        if (view == null || request == null) {
            return null;
        }
        Set<String> required = new LinkedHashSet<>();
        for (EvidenceRequirement requirement : request.missing()) {
            required.add(requirement.claimId());
        }
        if (required.isEmpty()) {
            return null;
        }
        for (Conflict conflict : conflictsOf(view)) {
            // THE REQUEST'S REQUIREMENT IS A SIDE OF THE CONFLICT.
            for (String claimId : conflict.claimIds()) {
                if (required.contains(claimId)) {
                    return conflict;
                }
            }
            // THE REQUEST'S REQUIREMENT BEARS ON THE CONFLICT — it is one of the claims that
            // would settle the contest. This is the ordinary case on the served path, and it
            // is the case in which the criterion has something to discriminate.
            for (Candidate candidate : candidatesOf(view, conflict, request.channel())) {
                for (String claimId : candidate.claimIds()) {
                    if (required.contains(claimId)) {
                        return conflict;
                    }
                }
            }
        }
        return null;
    }

    /**
     * The candidate acquisitions of a conflict, as the workspace's own claims offer them.
     *
     * <p>Each candidate is <b>one claim</b> that bears on the conflict: it shares enough
     * content terms with one of the two accounts to be about the same thing. A claim that
     * bears on neither account is not a candidate, because observing it would tell the reader
     * nothing about the contest.</p>
     *
     * <p>What a candidate supports and refutes is derived from the workspace's own claims: a
     * candidate <b>refutes</b> an account when its claim <b>contradicts</b> the account's
     * claim, and <b>supports</b> it when its claim <b>corroborates</b> it and contradicts
     * neither side. The derivation reads the workspace and <b>not</b> any outcome.</p>
     *
     * @param view     the workspace as it is now
     * @param conflict the conflict the candidates are candidates for
     * @param channel  the authorised channel the evidence may arrive through
     * @return the candidates, in the canonical order
     */
    public static List<Candidate> candidatesOf(KnowledgeSnapshot view, Conflict conflict,
            String channel) {
        List<Candidate> candidates = new ArrayList<>();
        if (view == null || conflict == null) {
            return candidates;
        }
        for (Claim claim : view.claims()) {
            boolean bears = false;
            for (Account account : conflict.accounts()) {
                if (corroborates(claim, account.proposition())
                        || derivesTo(claim, account, view)) {
                    bears = true;
                    break;
                }
            }
            if (!bears) {
                continue;
            }
            List<String> supports = new ArrayList<>();
            List<String> refutes = new ArrayList<>();
            for (Account account : conflict.accounts()) {
                boolean contradicted = false;
                for (Claim accountClaim : view.claims()) {
                    if (!account.claimIds().contains(accountClaim.id())) {
                        continue;
                    }
                    if (contradicts(claim, accountClaim)) {
                        contradicted = true;
                        break;
                    }
                }
                if (contradicted) {
                    refutes.add(account.accountId());
                } else {
                    supports.add(account.accountId());
                }
            }
            String sourceId = claim.introducedBySourceId();
            candidates.add(new Candidate("candidate-" + claim.id(),
                    claim.proposition(), conflict.reason(), supports, refutes,
                    List.of(claim.id()),
                    sourceId == null ? List.of() : List.of(sourceId), 1,
                    conflict.accounts().size(), channel, PERMISSION_ACQUIRE,
                    "the claim " + claim.id() + " bears on the conflict and "
                            + (refutes.isEmpty() ? "corroborates" : "contradicts")
                            + " one of its two accounts"));
        }
        candidates.sort((left, right) -> left.candidateId().compareTo(right.candidateId()));
        return candidates;
    }

    /**
     * Whether the workspace's own recorded derivations carry a claim to an account.
     *
     * <p><b>Why this is here and not a term overlap.</b> The workspace's uncertainty is not
     * always a pair of sentences that <b>look</b> alike. In a technical corpus the evidence
     * that settles a contest is usually the <b>mechanism</b> — the reason why the contested
     * claim holds — and the mechanism shares no vocabulary with the claim it settles. The
     * workspace already records that relation: the corpus's structure is a set of
     * {@link Derivation} records, and a derivation whose conclusion is one of the account's
     * claims and whose premises include the candidate's claim <b>is</b> the relation. This
     * method reads the existing records; it derives nothing new and adds no store.</p>
     *
     * @param claim   the candidate's claim
     * @param account the account the claim may bear on
     * @param view    the workspace as it is now
     * @return whether a recorded derivation carries the claim to the account
     */
    private static boolean derivesTo(Claim claim, Account account, KnowledgeSnapshot view) {
        if (claim == null || account == null || view == null) {
            return false;
        }
        Set<String> conclusions = new LinkedHashSet<>(account.claimIds());
        for (Derivation derivation : view.derivations()) {
            if (!conclusions.contains(derivation.conclusionClaimId())) {
                continue;
            }
            if (derivation.premiseClaimIds().contains(claim.id())) {
                return true;
            }
        }
        return false;
    }

    /**
     * The CANONICAL SCOPE of a claim — its scope with a trailing modal auxiliary removed.
     *
     * @param claim the claim
     * @return the canonical scope
     */
    static String canonicalScope(Claim claim) {
        if (claim == null) {
            return "";
        }
        String scope = claim.scope() == null ? "" : claim.scope().strip();
        int space = scope.lastIndexOf(' ');
        if (space < 0) {
            return scope;
        }
        String last = scope.substring(space + 1).strip().toLowerCase(Locale.ROOT);
        if (MODAL_AUXILIARIES.contains(last)) {
            return scope.substring(0, space).strip();
        }
        return scope;
    }

    /**
     * The CANONICAL TERMS of a proposition — the production's own content terms with the
     * modals folded away on both sides.
     *
     * @param proposition the proposition
     * @return the canonical terms
     */
    static Set<String> canonicalTerms(String proposition) {
        Set<String> terms = new LinkedHashSet<>(
                ClaimConflictDetector.contentTermsOf(proposition));
        terms.removeAll(MODAL_AUXILIARIES);
        return terms;
    }

    /**
     * The POLARITY of a proposition — whether it is negated.
     *
     * @param proposition the proposition
     * @return whether it is negated
     */
    static boolean negated(String proposition) {
        if (proposition == null) {
            return false;
        }
        for (String word : proposition.toLowerCase(Locale.ROOT).split("[^a-z]+")) {
            if (NEGATIONS.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether two claims CONTRADICT each other, read on the acquisition path's canonical
     * scope.
     *
     * <p>Two claims contradict when they are about the <b>same</b> thing — the same canonical
     * scope and the same canonical terms — and they say it with <b>opposite</b> polarity. The
     * global detectors are not consulted and are not changed: this is the acquisition path's
     * own reading, and it is the reason the acquisition path can see a contest the global
     * scope comparison lets stand.</p>
     *
     * @param left  the first claim
     * @param right the second claim
     * @return whether they contradict
     */
    static boolean contradicts(Claim left, Claim right) {
        if (left == null || right == null) {
            return false;
        }
        String scope = canonicalScope(left);
        if (scope.isEmpty() || !scope.equalsIgnoreCase(canonicalScope(right))) {
            return false;
        }
        Set<String> terms = canonicalTerms(left.proposition());
        if (terms.isEmpty() || !terms.equals(canonicalTerms(right.proposition()))) {
            return false;
        }
        return negated(left.proposition()) != negated(right.proposition());
    }

    /**
     * Whether a claim bears on a proposition.
     *
     * <p>The measure is the production one: the number of content terms the two share, read
     * with the production's own threshold. A claim that shares fewer terms with a proposition
     * than that is about a different thing and is not evidence about it.</p>
     *
     * @param claim       the claim
     * @param proposition the proposition
     * @return whether they bear on one another
     */
    static boolean corroborates(Claim claim, String proposition) {
        if (claim == null || proposition == null || proposition.isBlank()) {
            return false;
        }
        Set<String> shared = new LinkedHashSet<>(
                ClaimConflictDetector.contentTermsOf(claim.proposition()));
        shared.retainAll(ClaimConflictDetector.contentTermsOf(proposition));
        return shared.size() >= SHARED_CONTENT_TERMS;
    }

    /**
     * The number the rationale reads.
     *
     * @param value the value
     * @return the value, to three decimals
     */
    private static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
