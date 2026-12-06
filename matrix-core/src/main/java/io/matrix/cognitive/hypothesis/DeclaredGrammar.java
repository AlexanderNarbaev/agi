package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the DECLARED operators and bounds a bounded
 * construction may use.
 *
 * <p><b>What this is not.</b> It is not a rule, not a family and not a hint about what the world
 * does. It states only HOW a rule may be built — a literal is one variable paired with one of its
 * two values, a conjunction is an unordered set of {@code 1..maxLiterals} literals, and a rule is
 * a disjunction of {@code 1..maxTerms} conjunctions — and the set of rules it denotes follows from
 * the domain and the bounds alone. Nothing here can name a concrete rule, and no caller may extend
 * it with one: a grammar that carried an answer would make the construction a lookup.</p>
 *
 * <p><b>Why the bounds are part of the record.</b> A construction that is unbounded is a general
 * synthesis framework, and a general synthesis framework is out of scope for this milestone. The
 * bounds are the contract that keeps the search finite and the cost countable, so a reader can
 * recompute every number this milestone reports.</p>
 *
 * <p><b>Why the identifier convention is the semantic deduplication rule.</b> The identifier of a
 * constructed candidate is the prefix followed by the truth bits in canonical key order. Two
 * derivations that produce the same truth table therefore produce the same identifier, and that is
 * the whole of the deduplication: nothing is collapsed by spelling, only by meaning.</p>
 *
 * @param variables       the input variables of the domain, in any order; they are sorted here
 * @param outcomeVariable the name of the outcome the rules speak about
 * @param maxTerms        the largest number of conjunctions a rule may hold, at least 1
 * @param maxLiterals     the largest number of literals a conjunction may hold, at least 1
 * @param idPrefix        the prefix of a constructed candidate identifier, for example {@code "g-"}
 */
public record DeclaredGrammar(List<String> variables, String outcomeVariable, int maxTerms,
                              int maxLiterals, String idPrefix) {

    /**
     * The largest number of input variables this grammar may declare.
     *
     * <p>The construction reasons over the truth sets of the conjunctions as bit masks over the
     * canonical keys, so the domain has to fit in an {@code int} with room for the sentinel. A
     * larger domain would make two different truth sets alias, and a construction that silently
     * produced wrong candidates would be worse than one that refused, so the bound is enforced
     * here rather than discovered later.</p>
     */
    public static final int MAX_VARIABLES = 30;

    public DeclaredGrammar {
        if (variables == null || variables.isEmpty()) {
            throw new IllegalArgumentException("a declared grammar needs at least one variable");
        }
        if (variables.size() > MAX_VARIABLES) {
            throw new IllegalArgumentException("a declared grammar may name at most "
                    + MAX_VARIABLES + " input variables, because the construction reasons over "
                    + "truth sets as bit masks over the canonical keys; it names " + variables.size());
        }
        if (outcomeVariable == null || outcomeVariable.isBlank()) {
            throw new IllegalArgumentException("a declared grammar must name the outcome variable");
        }
        if (maxTerms < 1) {
            throw new IllegalArgumentException("a rule must be allowed at least one conjunction");
        }
        if (maxLiterals < 1) {
            throw new IllegalArgumentException("a conjunction must be allowed at least one literal");
        }
        if (idPrefix == null || idPrefix.isBlank()) {
            throw new IllegalArgumentException("a declared grammar must name the id prefix");
        }
        List<String> ordered = new ArrayList<>(new TreeSet<>(variables));
        for (String name : ordered) {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a variable name must not be blank");
            }
        }
        variables = List.copyOf(ordered);
    }

    /** The canonical assignment keys of this domain, in canonical (sorted) order. */
    public List<String> canonicalKeys() {
        List<String> names = variables();
        int count = 1 << names.size();
        List<String> keys = new ArrayList<>(count);
        for (int mask = 0; mask < count; mask++) {
            Map<String, Boolean> assignment = new LinkedHashMap<>();
            for (int index = 0; index < names.size(); index++) {
                assignment.put(names.get(index), ((mask >> (names.size() - 1 - index)) & 1) == 1);
            }
            keys.add(new WorldInput(assignment).key());
        }
        Collections.sort(keys);
        return List.copyOf(keys);
    }

    /** The literals of this domain, in a deterministic order: variable order, then value. */
    public List<String> literals() {
        List<String> literals = new ArrayList<>();
        for (String name : variables()) {
            literals.add(name + "=0");
            literals.add(name + "=1");
        }
        return List.copyOf(literals);
    }

    /** The identifier a truth signature receives under this grammar. */
    public String candidateId(String signature) {
        return idPrefix + signature;
    }

    /**
     * The truth signature an identifier denotes under this grammar, or {@code null} when the
     * identifier is not one this grammar can denote.
     *
     * <p>This is the inverse of {@link #candidateId(String)} and it is what makes a cold start
     * possible: a durable successor names its candidates by identifier, and the identifier
     * convention is the declared semantic rule, so the meaning is recoverable from the durable
     * record and this grammar alone — with no candidate list handed in by a caller and no
     * in-memory construction.</p>
     *
     * @param id the identifier to read
     * @return the truth signature, or {@code null} when the identifier is not denotable
     */
    public String signatureOfId(String id) {
        if (id == null || !id.startsWith(idPrefix)) {
            return null;
        }
        String signature = id.substring(idPrefix.length());
        List<String> keys = canonicalKeys();
        if (signature.length() != keys.size()) {
            return null;
        }
        for (int index = 0; index < signature.length(); index++) {
            char bit = signature.charAt(index);
            if (bit != '0' && bit != '1') {
                return null;
            }
        }
        return signature;
    }

    /**
     * The candidate an identifier denotes under this grammar.
     *
     * <p>The truth table is DERIVED from the identifier, never accepted from a caller: a cold
     * reader that took a table from its caller could be handed a table the durable record does
     * not denote, and the whole point of the reconstruction is that the durable record is the only
     * source of meaning.</p>
     *
     * @param id the identifier of the candidate
     * @return the candidate, with the truth table the identifier denotes
     * @throws IllegalArgumentException when the identifier is not one this grammar can denote
     */
    public RuleHypothesis candidateFromId(String id) {
        String signature = signatureOfId(id);
        if (signature == null) {
            throw new IllegalArgumentException("the identifier '" + id + "' is not a candidate "
                    + "this declared grammar can denote: it must be the prefix '" + idPrefix
                    + "' followed by one truth bit per canonical assignment key");
        }
        List<String> keys = canonicalKeys();
        Map<String, Boolean> table = new LinkedHashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            table.put(keys.get(index), signature.charAt(index) == '1');
        }
        return new RuleHypothesis(id, outcomeVariable + " is true at the assignments "
                + signature + " of the declared domain", table, 0, 0);
    }

    /**
     * The space the given identifiers denote under this grammar.
     *
     * @param ids the identifiers, which must all be denotable and distinct
     * @return the space over this grammar's variables
     * @throws IllegalArgumentException when an identifier is not denotable, or is repeated
     */
    public HypothesisSpace spaceFromIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("a successor space needs at least one candidate");
        }
        List<RuleHypothesis> candidates = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String id : ids) {
            if (!seen.add(id)) {
                throw new IllegalArgumentException("the identifier '" + id + "' is repeated; a "
                        + "successor space holds distinct candidates");
            }
            candidates.add(candidateFromId(id));
        }
        return new HypothesisSpace(variables(), candidates);
    }
}
