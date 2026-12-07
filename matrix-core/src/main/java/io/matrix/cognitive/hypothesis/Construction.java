package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.microworld.RuleHypothesis;
import java.util.List;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the whole result of one bounded construction, including
 * everything it refused.
 *
 * <p><b>Why the counters are part of the result.</b> "It produced two candidates" is not a
 * measurement; a reader cannot tell a search that examined the declared space from one that
 * examined a corner of it, and cannot compare two mechanisms under a matched budget without the
 * work each of them did. The counts below are the work: what was enumerated, what survived the
 * evidence, what was collapsed as semantically identical, and how much of the evidence was
 * actually admissible.</p>
 *
 * <p><b>Why the candidates are a LIST and not a winner.</b> Evidence that does not distinguish two
 * explanations must not be read as if it did. Every candidate consistent with the admissible
 * evidence is retained, in a deterministic order, so that the promotion step can keep competing
 * explanations alive and the model can abstain where they disagree.</p>
 *
 * @param candidates         the distinct candidates, ordered by complexity and then identifier
 * @param derivations        every term and every composed form, accepted or refused
 * @param triggered          whether an established insufficiency triggered this construction
 * @param code               the machine-readable outcome code
 * @param reason             the words that say why the construction was refused, or {@code ""}
 * @param literalsConsidered the literals of the declared domain
 * @param termsConsidered    the conjunctions enumerated within the declared bounds
 * @param termsAdmissible    the conjunctions no admissible evidence contradicts
 * @param formsComposed      the disjunctions composed from the admissible conjunctions
 * @param formsAccepted      the composed forms that became a candidate
 * @param formsDeduplicated  the composed forms that denote an already produced candidate
 * @param formsRejected      the composed forms the evidence refuses
 * @param evidenceUsed       the observations that were admissible and used
 * @param evidenceRefused    the observations that were not admissible and were not used
 * @param novelCandidates    the candidates whose truth table is in no member of the original family
 */
public record Construction(List<RuleHypothesis> candidates, List<Derivation> derivations,
                           boolean triggered, String code, String reason, int literalsConsidered,
                           int termsConsidered, int termsAdmissible, int formsComposed,
                           int formsAccepted, int formsDeduplicated, int formsRejected,
                           int evidenceUsed, int evidenceRefused, int novelCandidates) {

    /** The construction ran and produced at least one candidate. */
    public static final String CODE_CONSTRUCTED = "CONSTRUCTED";

    /** No established insufficiency: the construction refused to run. */
    public static final String CODE_NOT_TRIGGERED = "NOT_TRIGGERED";

    /** No admissible evidence: there is nothing to construct from. */
    public static final String CODE_NO_ADMISSIBLE_EVIDENCE = "NO_ADMISSIBLE_EVIDENCE";

    /** The declared bounds denote nothing that fits the evidence. */
    public static final String CODE_NO_CANDIDATE = "NO_CANDIDATE";

    public Construction {
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        derivations = derivations == null ? List.of() : List.copyOf(derivations);
        code = code == null ? "" : code;
        reason = reason == null ? "" : reason;
    }

    /** A refusal that produced nothing and examined nothing. */
    public static Construction refused(boolean triggered, String code, String reason,
                                      int evidenceRefused) {
        return new Construction(List.of(), List.of(), triggered, code, reason, 0, 0, 0, 0, 0, 0, 0,
                0, evidenceRefused, 0);
    }

    /** The identifiers of the candidates, in the order they are retained. */
    public List<String> candidateIds() {
        return candidates.stream().map(RuleHypothesis::id).toList();
    }

    /** The total number of derivations recorded, accepted and refused. */
    public int derivationCount() {
        return derivations.size();
    }
}
