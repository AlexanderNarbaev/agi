package io.matrix.cognitive.hypothesis;

import java.util.List;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — ONE step of a bounded construction, kept whether it was
 * accepted or refused.
 *
 * <p><b>Why refusals are recorded and not dropped.</b> A construction that reports only what it
 * kept cannot be audited: a reader cannot tell a search that considered the whole declared space
 * from a search that stopped early, and cannot tell a candidate that was rejected for a reason
 * from one that was never considered. Every term and every composed form is therefore recorded
 * with the outcome and, when it was refused, the reason.</p>
 *
 * @param kind       {@code TERM} for a conjunction, {@code FORM} for a disjunction of conjunctions
 * @param form       the human-readable spelling of the derivation
 * @param terms      the conjunctions the derivation is made of, in order
 * @param signature  the truth bits in canonical key order, or {@code ""} for a term that is not a
 *                   candidate on its own
 * @param complexity the number of literal occurrences across the conjunctions
 * @param outcome    what happened to the derivation
 * @param candidateId the identifier of the candidate it produced, or {@code ""}
 * @param reason     why it was refused, or {@code ""} when it was not
 */
public record Derivation(String kind, String form, List<String> terms, String signature,
                         int complexity, String outcome, String candidateId, String reason) {

    /** A conjunction of literals. */
    public static final String KIND_TERM = "TERM";

    /** A disjunction of conjunctions — a rule. */
    public static final String KIND_FORM = "FORM";

    /** A term that no evidence contradicts and that can be true somewhere. */
    public static final String OUTCOME_TERM_ADMISSIBLE = "TERM_ADMISSIBLE";

    /** A term whose literals cannot all hold at once; it is true nowhere. */
    public static final String OUTCOME_TERM_UNSATISFIABLE = "TERM_UNSATISFIABLE";

    /** A term that is true at an assignment the admissible evidence reports as false. */
    public static final String OUTCOME_TERM_CONTRADICTS_EVIDENCE = "TERM_CONTRADICTS_EVIDENCE";

    /** A form that is consistent with the admissible evidence and became a candidate. */
    public static final String OUTCOME_FORM_ACCEPTED = "FORM_ACCEPTED";

    /** A form that is consistent with the evidence but denotes a candidate already produced. */
    public static final String OUTCOME_FORM_DEDUPLICATED = "FORM_DEDUPLICATED";

    /** A form that fails to be true at an assignment the admissible evidence reports as true. */
    public static final String OUTCOME_FORM_MISSES_EVIDENCE = "FORM_MISSES_EVIDENCE";

    public Derivation {
        if (kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("a derivation must say what kind of step it is");
        }
        if (form == null || form.isBlank()) {
            throw new IllegalArgumentException("a derivation must be spelled out");
        }
        if (outcome == null || outcome.isBlank()) {
            throw new IllegalArgumentException("a derivation must record its outcome");
        }
        terms = terms == null ? List.of() : List.copyOf(terms);
        signature = signature == null ? "" : signature;
        candidateId = candidateId == null ? "" : candidateId;
        reason = reason == null ? "" : reason;
        if (complexity < 0) {
            throw new IllegalArgumentException("a derivation cannot have a negative complexity");
        }
    }

    /** Whether this derivation was refused. */
    public boolean refused() {
        return !OUTCOME_TERM_ADMISSIBLE.equals(outcome) && !OUTCOME_FORM_ACCEPTED.equals(outcome)
                && !OUTCOME_FORM_DEDUPLICATED.equals(outcome);
    }
}
