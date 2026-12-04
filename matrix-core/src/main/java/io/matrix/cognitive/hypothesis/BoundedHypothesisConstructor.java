package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the bounded construction of candidate explanations.
 *
 * <h2>What this is</h2>
 *
 * <p>A deterministic, evidence-driven construction over a DECLARED grammar. It is triggered by an
 * established insufficiency, it reads only admissible observations and the declared operators, and
 * it returns every candidate the declared bounds can express that the admissible evidence does not
 * contradict — together with the record of everything it refused.</p>
 *
 * <h2>What this is not</h2>
 *
 * <p>It is not a general synthesis framework, and it is not a lookup. It holds no rule, no family,
 * no truth table of any world and no expected answer; it never consults a world, an oracle, an
 * evaluator label or a hidden fixture; and it never reads evaluation feedback. The only things that
 * can change its output are the declared grammar, the admissible observations and the original
 * family it is asked to be novel with respect to.</p>
 *
 * <h2>How the search is bounded</h2>
 *
 * <ol>
 *   <li>the literals of the declared domain are enumerated;</li>
 *   <li>every conjunction of {@code 1..maxLiterals} literals is enumerated, and each one is kept
 *       only when no admissible observation reports FALSE at an assignment the conjunction claims
 *       to be TRUE — so the evidence prunes the search at the TERM level, before any rule is
 *       composed;</li>
 *   <li>every disjunction of {@code 1..maxTerms} admissible conjunctions is composed, and each one
 *       is kept only when it is TRUE at every assignment the admissible evidence reports TRUE;</li>
 *   <li>the surviving forms are deduplicated by TRUTH TABLE — the semantic deduplication rule the
 *       declared identifier convention states — and every derivation is retained either way.</li>
 * </ol>
 *
 * <p>Because the pruning happens at the term level, the number of composed forms depends on the
 * evidence rather than on the size of the declared space. That is what distinguishes this
 * construction from blind enumeration of the whole grammar: both can reach the same candidates, and
 * the counters say how much work each of them did.</p>
 *
 * <h2>Determinism</h2>
 *
 * <p>There is no clock, no randomness and no iteration over an unordered collection: the literals,
 * the conjunctions, the composed forms and the retained candidates all have one canonical order, so
 * two runs on the same evidence produce the same record byte for byte.</p>
 */
public final class BoundedHypothesisConstructor {

    private BoundedHypothesisConstructor() {
    }

    /** A construction service; it holds no state, so one instance serves every caller. */
    public static BoundedHypothesisConstructor create() {
        return new BoundedHypothesisConstructor();
    }

    /**
     * Constructs the candidates the declared grammar can express that the admissible evidence does
     * not contradict.
     *
     * @param grammar        the declared operators and bounds; it names no rule
     * @param evidence       the observations to construct from; only those whose disposition is
     *                       {@link ObservationDisposition#ACCEPTED} are used, and every other one is
     *                       counted as refused
     * @param originalFamily the family the verdict refuted, used only to measure novelty by truth
     *                       table; it is never consulted for an answer
     * @param trigger        the established insufficiency; without it the construction refuses
     * @return the construction, including every derivation and every counter
     */
    public Construction construct(DeclaredGrammar grammar, List<Observation> evidence,
                                  List<RuleHypothesis> originalFamily,
                                  InsufficiencyVerdict trigger) {
        if (trigger == null || !trigger.establishesInsufficiency()) {
            return Construction.refused(false, Construction.CODE_NOT_TRIGGERED,
                    "a construction is triggered by an established family misspecification that "
                            + "states the reason it rests on; no such verdict was supplied, so "
                            + "nothing was constructed", 0);
        }
        if (grammar == null) {
            throw new IllegalArgumentException("a construction needs the declared grammar");
        }
        List<Observation> observed = evidence == null ? List.of() : evidence;
        List<Observation> admissible = new ArrayList<>();
        int refused = 0;
        for (Observation observation : observed) {
            if (observation != null && observation.disposition() == ObservationDisposition.ACCEPTED) {
                admissible.add(observation);
            } else {
                refused++;
            }
        }
        if (admissible.isEmpty()) {
            return Construction.refused(true, Construction.CODE_NO_ADMISSIBLE_EVIDENCE,
                    "the construction was triggered by the verdict at "
                            + trigger.assignmentKey() + ", but no observation carries the "
                            + "ACCEPTED disposition, so there is no admissible evidence to "
                            + "construct from", refused);
        }

        List<String> keys = grammar.canonicalKeys();
        Map<String, Integer> indexOfKey = new LinkedHashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            indexOfKey.put(keys.get(index), index);
        }
        int trueMask = 0;
        int falseMask = 0;
        for (Observation observation : admissible) {
            Integer index = indexOfKey.get(observation.assignmentKey());
            if (index == null) {
                // An observation about an assignment outside the declared domain cannot constrain
                // anything this grammar can express, and it is not silently reinterpreted.
                continue;
            }
            if (observation.lamp()) {
                trueMask |= 1 << index;
            } else {
                falseMask |= 1 << index;
            }
        }

        List<String> literals = grammar.literals();
        int[] literalMasks = new int[literals.size()];
        for (int index = 0; index < literals.size(); index++) {
            literalMasks[index] = maskOfLiteral(literals.get(index), keys);
        }

        List<Derivation> derivations = new ArrayList<>();
        List<Integer> admissibleTermMasks = new ArrayList<>();
        List<List<String>> admissibleTerms = new ArrayList<>();
        List<Integer> admissibleTermComplexity = new ArrayList<>();
        int termsConsidered = 0;
        for (int size = 1; size <= grammar.maxLiterals(); size++) {
            for (List<Integer> combination : combinations(literals.size(), size)) {
                termsConsidered++;
                int mask = 0xFFFFFFFF;
                List<String> parts = new ArrayList<>(combination.size());
                int complexity = 0;
                for (int literalIndex : combination) {
                    mask &= literalMasks[literalIndex];
                    parts.add(literals.get(literalIndex));
                    complexity++;
                }
                String form = String.join(" AND ", parts);
                if (mask == 0) {
                    derivations.add(new Derivation(Derivation.KIND_TERM, form, List.of(form), "",
                            complexity, Derivation.OUTCOME_TERM_UNSATISFIABLE, "",
                            "the literals of this conjunction cannot all hold at once, so it is "
                                    + "true at no assignment of the domain"));
                    continue;
                }
                int contradicted = mask & falseMask;
                if (contradicted != 0) {
                    derivations.add(new Derivation(Derivation.KIND_TERM, form, List.of(form), "",
                            complexity, Derivation.OUTCOME_TERM_CONTRADICTS_EVIDENCE, "",
                            "the conjunction is TRUE at " + keys.get(lowestBit(contradicted))
                                    + ", which an admissible observation reports as FALSE"));
                    continue;
                }
                derivations.add(new Derivation(Derivation.KIND_TERM, form, List.of(form), "",
                        complexity, Derivation.OUTCOME_TERM_ADMISSIBLE, "", ""));
                admissibleTermMasks.add(mask);
                admissibleTerms.add(List.of(form));
                admissibleTermComplexity.add(complexity);
            }
        }

        Map<String, List<Derivation>> bySignature = new TreeMap<>();
        Map<String, Integer> complexityOfSignature = new LinkedHashMap<>();
        int formsComposed = 0;
        int formsRejected = 0;
        for (int size = 1; size <= grammar.maxTerms(); size++) {
            for (List<Integer> combination : combinations(admissibleTermMasks.size(), size)) {
                formsComposed++;
                int mask = 0;
                List<String> terms = new ArrayList<>(combination.size());
                int complexity = 0;
                for (int termIndex : combination) {
                    mask |= admissibleTermMasks.get(termIndex);
                    terms.add(String.join(" AND ", admissibleTerms.get(termIndex)));
                    complexity += admissibleTermComplexity.get(termIndex);
                }
                String form = String.join(") OR (", terms);
                form = terms.size() == 1 ? form : "(" + form + ")";
                int missed = trueMask & ~mask;
                if (missed != 0) {
                    formsRejected++;
                    derivations.add(new Derivation(Derivation.KIND_FORM, form, terms, "",
                            complexity, Derivation.OUTCOME_FORM_MISSES_EVIDENCE, "",
                            "the form is FALSE at " + keys.get(lowestBit(missed))
                                    + ", which an admissible observation reports as TRUE"));
                    continue;
                }
                String signature = signatureOf(mask, keys.size());
                String candidateId = grammar.candidateId(signature);
                Derivation derivation = new Derivation(Derivation.KIND_FORM, form, terms, signature,
                        complexity, Derivation.OUTCOME_FORM_ACCEPTED, candidateId, "");
                bySignature.computeIfAbsent(signature, key -> new ArrayList<>()).add(derivation);
                complexityOfSignature.merge(signature, complexity, Math::min);
            }
        }

        List<RuleHypothesis> candidates = new ArrayList<>();
        int formsAccepted = 0;
        int formsDeduplicated = 0;
        for (Map.Entry<String, List<Derivation>> entry : bySignature.entrySet()) {
            String signature = entry.getKey();
            List<Derivation> group = entry.getValue();
            List<Derivation> ordered = new ArrayList<>(group);
            ordered.sort(Comparator.comparingInt(Derivation::complexity)
                    .thenComparing(Derivation::form));
            Derivation canonical = ordered.get(0);
            formsAccepted++;
            for (int index = 0; index < ordered.size(); index++) {
                Derivation derivation = ordered.get(index);
                if (index == 0) {
                    derivations.add(derivation);
                } else {
                    formsDeduplicated++;
                    derivations.add(new Derivation(derivation.kind(), derivation.form(),
                            derivation.terms(), derivation.signature(), derivation.complexity(),
                            Derivation.OUTCOME_FORM_DEDUPLICATED, derivation.candidateId(),
                            "this derivation denotes the truth table of " + canonical.candidateId()
                                    + ", which the derivation " + canonical.form()
                                    + " already produced; the two are ONE candidate"));
                }
            }
            Map<String, Boolean> table = new LinkedHashMap<>();
            for (int index = 0; index < keys.size(); index++) {
                table.put(keys.get(index), signature.charAt(index) == '1');
            }
            int supporting = 0;
            for (Observation observation : admissible) {
                Boolean value = table.get(observation.assignmentKey());
                if (value != null && value == observation.lamp()) {
                    supporting++;
                }
            }
            candidates.add(new RuleHypothesis(canonical.candidateId(),
                    grammar.outcomeVariable() + " is true when " + canonical.form(), table,
                    supporting, 0));
        }
        candidates.sort(Comparator.comparingInt(
                        (RuleHypothesis candidate) -> complexityOfSignature.getOrDefault(
                                signatureOfCandidate(candidate, keys), Integer.MAX_VALUE))
                .thenComparing(RuleHypothesis::id));

        int novel = 0;
        List<RuleHypothesis> family = originalFamily == null ? List.of() : originalFamily;
        for (RuleHypothesis candidate : candidates) {
            boolean present = false;
            for (RuleHypothesis member : family) {
                if (member != null && member.truthTable().equals(candidate.truthTable())) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                novel++;
            }
        }

        if (candidates.isEmpty()) {
            return new Construction(List.of(), derivations, true, Construction.CODE_NO_CANDIDATE,
                    "no rule the declared bounds can express is consistent with the admissible "
                            + "evidence: the bounds are the limit, and the limit was reached",
                    literals.size(), termsConsidered, admissibleTermMasks.size(), formsComposed,
                    0, 0, formsRejected, admissible.size(), refused, 0);
        }
        return new Construction(candidates, derivations, true, Construction.CODE_CONSTRUCTED, "",
                literals.size(), termsConsidered, admissibleTermMasks.size(), formsComposed,
                formsAccepted, formsDeduplicated, formsRejected, admissible.size(), refused, novel);
    }

    /** The truth signature of a candidate, in canonical key order. */
    private static String signatureOfCandidate(RuleHypothesis candidate, List<String> keys) {
        StringBuilder builder = new StringBuilder(keys.size());
        for (String key : keys) {
            builder.append(Boolean.TRUE.equals(candidate.truthTable().get(key)) ? '1' : '0');
        }
        return builder.toString();
    }

    /** The truth bits of a mask, in canonical key order. */
    private static String signatureOf(int mask, int keyCount) {
        StringBuilder builder = new StringBuilder(keyCount);
        for (int index = 0; index < keyCount; index++) {
            builder.append(((mask >> index) & 1) == 1 ? '1' : '0');
        }
        return builder.toString();
    }

    /** The assignments at which a literal holds, as a bit mask over the canonical key order. */
    private static int maskOfLiteral(String literal, List<String> keys) {
        int separator = literal.indexOf('=');
        String name = literal.substring(0, separator);
        boolean value = "1".equals(literal.substring(separator + 1));
        int mask = 0;
        for (int index = 0; index < keys.size(); index++) {
            for (String part : keys.get(index).split(",")) {
                int equals = part.indexOf('=');
                if (equals > 0 && part.substring(0, equals).trim().equals(name)
                        && ("1".equals(part.substring(equals + 1).trim()) == value)) {
                    mask |= 1 << index;
                }
            }
        }
        return mask;
    }

    /** The index of the lowest set bit of a mask. */
    private static int lowestBit(int mask) {
        return Integer.numberOfTrailingZeros(mask);
    }

    /** Every unordered combination of {@code size} indices out of {@code count}, in order. */
    private static List<List<Integer>> combinations(int count, int size) {
        List<List<Integer>> out = new ArrayList<>();
        if (size <= 0 || size > count) {
            return out;
        }
        int[] indices = new int[size];
        for (int index = 0; index < size; index++) {
            indices[index] = index;
        }
        while (true) {
            List<Integer> combination = new ArrayList<>(size);
            for (int index : indices) {
                combination.add(index);
            }
            out.add(combination);
            int position = size - 1;
            while (position >= 0 && indices[position] == count - size + position) {
                position--;
            }
            if (position < 0) {
                return out;
            }
            indices[position]++;
            for (int next = position + 1; next < size; next++) {
                indices[next] = indices[next - 1] + 1;
            }
        }
    }
}
