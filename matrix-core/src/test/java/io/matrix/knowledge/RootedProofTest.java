package io.matrix.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Exhaustive DEV control for finite positive proofs. No runtime policy. */
class RootedProofTest {
    // A pass covers recovery and preservation of complete proofs. Extra claims on
    // first read are reported separately and are not an accepted target count.
    private static final String AT = "2026-12-28T00:00:00Z";
    private static final List<String> IDS = List.of("a", "b", "c", "source", "prior");

    // Four bits per conclusion identify incoming edges from A, B, C and S respectively.
    // A finite proof has a simple path. Search backwards, separate from the production traversal.
    private static boolean reachable(int edges, int node, int visited) {
        if (node == 3) return true;
        if ((visited & (1 << node)) != 0) return false;
        for (int from = 0; from < 4; from++) {
            if ((edges & (1 << (4 * node + from))) != 0
                    && reachable(edges, from, visited | (1 << node))) return true;
        }
        return false;
    }

    private static Derivation edge(int from, int to) {
        return new Derivation(from + "-" + to, "w", "step", "step", Derivation.Connective.IMPLIES,
                IDS.get(to), List.of(IDS.get(from)), DerivationStatus.DERIVED_VALID, AT);
    }

    private static KnowledgeSnapshot graph(List<Derivation> rules, ClaimStatus prior) {
        List<Claim> claims = new ArrayList<>();
        List<Source> sources = new ArrayList<>();
        List<Evidence> evidence = new ArrayList<>();
        List<Concept> concepts = new ArrayList<>();
        rules = new ArrayList<>(rules);
        for (int node = 0; node < (prior == null ? 4 : 5); node++) {
            boolean inferred = node < 3;
            String id = IDS.get(node), text = "Statement " + id + ".", origin = "s-" + id;
            sources.add(new Source(origin, "w", SourceKind.PUBLICATION, id, id, 90, 90, text,
                    AT, "hash-" + id, AT, "en", "text"));
            claims.add(new Claim(id, "w", id, text, null, null, node == 4 ? prior : ClaimStatus.VERIFIED,
                    1, 1, inferred ? null : origin, "fixture", "fixture",
                    inferred ? ClaimWarrant.INFERRED : ClaimWarrant.TESTIMONY,
                    inferred ? DerivationStatus.DERIVED_VALID : DerivationStatus.NOT_DERIVED, AT, AT));
            concepts.add(new Concept(id, "w", id, text, "fixture", AT));
            evidence.add(new Evidence("ev-" + id, "w", id, origin, EvidenceRelation.SUPPORTS, text, 95, AT));
            if (inferred && prior != null) rules.add(edge(4, node));
        }
        return new KnowledgeSnapshot("w", "positive", concepts, sources, claims, evidence, List.of(),
                List.of(), List.of(), rules, List.of(), List.of(), AT);
    }

    private static int admitted(KnowledgeSnapshot view) {
        int mask = 0;
        for (var claim : view.claims()) {
            int idx = IDS.indexOf(claim.id());
            if (idx >= 0 && idx < 3 && claim.isEstablished() && !SourceRevisionView.awaitingRevalidation(claim)) {
                mask |= 1 << idx;
            }
        }
        return mask;
    }

    private static int checked(KnowledgeSnapshot archive) {
        var forward = SourceRevisionView.project(archive, null);
        var reverse = new KnowledgeSnapshot("w", "positive", archive.concepts(), archive.sources(),
                archive.claims(), archive.evidence(), List.of(), List.of(), List.of(),
                archive.derivations().reversed(), List.of(), List.of(), AT);
        int live = admitted(forward);
        var reversedView = SourceRevisionView.project(reverse, null);
        assertEquals(live, admitted(reversedView), "rule order");
        assertEquals(live, admitted(SourceRevisionView.project(reversedView, null)), "second reversed read");
        assertEquals(live, admitted(SourceRevisionView.project(forward, null)), "second read");
        return live;
    }

    @Test
    void lossOfTheCommonProofLeavesExactlyTheConclusionsReachableFromIndependentTestimony() {
        int supported = 0, firstReadOnly = 0, affected = 0, noSelfLoops = 0, noLoopOnly = 0;
        for (int edges = 0; edges < (1 << 12); edges++) {
            List<Derivation> rules = new ArrayList<>();
            int expected = 0;
            for (int bit = 0; bit < 12; bit++) {
                if ((edges & (1 << bit)) != 0) rules.add(edge(bit % 4, bit / 4));
            }
            for (int node = 0; node < 3; node++) {
                if (reachable(edges, node, 0)) expected |= 1 << node;
            }
            assertEquals(7, checked(graph(rules, ClaimStatus.VERIFIED)), "initial " + edges);
            assertEquals(expected, checked(graph(rules, ClaimStatus.SUPERSEDED)), "withdrawn " + edges);
            int first = checked(graph(rules, null));
            assertEquals(expected, first & expected, "independent proof lost " + edges);
            int extra = Integer.bitCount(first & ~expected);
            supported += Integer.bitCount(expected);
            firstReadOnly += extra;
            if (extra > 0) affected++;
            if ((edges & ((1 << 0) | (1 << 5) | (1 << 10))) == 0) {
                noSelfLoops++;
                noLoopOnly += extra;
            }
        }
        assertEquals(9216, supported, "reachable node/graph pairs in the fixed family");
        assertEquals(512, noSelfLoops);
        System.out.printf(Locale.ROOT, "PROOF graphs=4096 supported=%d additional=%d graphsWithAdditional=%d "
                + "noSelfLoops=%d additionalWithoutSelfLoops=%d%n", supported, firstReadOnly,
                affected, noSelfLoops, noLoopOnly);
    }

    private record Gate(int left, int right, boolean both) {
        Derivation rule(int to, boolean swap) {
            var pair = List.of(IDS.get(left), IDS.get(right));
            return new Derivation("gate-" + to, "w", "step", "step",
                    both ? Derivation.Connective.AND : Derivation.Connective.OR,
                    IDS.get(to), swap ? pair.reversed() : pair, DerivationStatus.DERIVED_VALID, AT);
        }
    }

    private static List<Gate> choices(int node) {
        List<Gate> choices = new ArrayList<>();
        for (int left = 0; left < 4; left++) {
            for (int right = left + 1; right < 4; right++) {
                if (left == node || right == node) continue;
                choices.add(new Gate(left, right, false));
                choices.add(new Gate(left, right, true));
            }
        }
        return choices;
    }

    // Siblings may use the same testimony. A branch cannot prove its own ancestor.
    private static boolean supported(List<Gate> gates, int node, int visited) {
        if (node == 3) return true;
        if ((visited & (1 << node)) != 0) return false;
        Gate gate = gates.get(node);
        int path = visited | (1 << node);
        boolean left = supported(gates, gate.left(), path);
        boolean right = supported(gates, gate.right(), path);
        return gate.both() ? left && right : left || right;
    }

    private static int checkGates(List<Gate> gates, boolean swap, int expected) {
        List<Derivation> rules = new ArrayList<>();
        for (int i = 0; i < 3; i++) rules.add(gates.get(i).rule(i, swap));
        assertEquals(7, checked(graph(rules, ClaimStatus.VERIFIED)), gates::toString);
        assertEquals(expected, checked(graph(rules, ClaimStatus.SUPERSEDED)), gates::toString);
        int first = checked(graph(rules, null));
        assertEquals(expected, first & expected, gates::toString);
        return first;
    }

    @Test
    void conjunctionAndDisjunctionRespectIndependentProofsWhenThePriorIsWithdrawn() {
        int graphs = 0, supported = 0, additional = 0, affected = 0;
        for (var a : choices(0)) {
            for (var b : choices(1)) {
                for (var c : choices(2)) {
                    List<Gate> gates = List.of(a, b, c);
                    int expected = 0;
                    for (int i = 0; i < 3; i++) {
                        if (supported(gates, i, 0)) expected |= 1 << i;
                    }
                    int first = checkGates(gates, false, expected);
                    assertEquals(first, checkGates(gates, true, expected), gates::toString);
                    graphs++;
                    supported += Integer.bitCount(expected);
                    additional += Integer.bitCount(first & ~expected);
                    if (first != expected) affected++;
                }
            }
        }
        assertEquals(216, graphs);
        assertEquals(408, supported, "provable node/graph pairs in the fixed family");
        System.out.printf(Locale.ROOT, "BINARY graphs=%d supported=%d additional=%d graphsWithAdditional=%d%n",
                graphs, supported, additional, affected);
    }
}
