package io.matrix.cognitive.hypothesis;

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
}
