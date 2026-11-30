#!/usr/bin/env python3
"""CRJ-01 / HYPOTHESIS-FORMATION — the P0 gate: an INDEPENDENT, oracle-side check.

WHAT THIS IS. A hard gate. It is run BEFORE any production change, and it answers one
question: is the FROZEN instrument able to support the claim the milestone wants to make?

It reads THREE frozen JSON artefacts and NOTHING else:

    matrix-core/src/test/resources/crj01-hf/hf-world-w1.json
    matrix-core/src/test/resources/crj01-hf/hf-families-v1.json
    matrix-core/src/test/resources/crj01-hf/hf-grammar-v1.json

It reads NO production code, NO test code, NO measured value and NO documentation. That
independence is verifiable by inspection of this file: there is no import of the project and
no path that leads to it. The consequence is that this script CANNOT be made to pass by
changing the implementation — it is a statement about the instrument, not about the code.

THE FIVE CHECKS.

  P0-1  THE EXCLUDED FAMILY IS JOINTLY REFUTABLE WITHIN THE AUTHORIZED BUDGET.
        There must exist a SET of permitted observations, of size at most the authorized
        budget, such that NO candidate of the excluded family is jointly admissible with
        all of them. The script EXHIBITS the witness and computes the MINIMAL one by
        exhaustive search over the subsets of the permitted assignments.

  P0-2  THE UNTOUCHED EVALUATION ASSIGNMENT REMAINS.
        The evaluation partition must be disjoint from every partition the mechanism may
        probe, must be fixed by a blind structural rule over the domain, and the
        acquisition must never propose it.

  P0-3  THE INCLUDED FAMILY IS CONSISTENT.
        At least one member of the included family must be jointly admissible with the
        world's rule over the WHOLE domain, and the world's rule must be a member of it.

  P0-4  AN EVALUATION ASSIGNMENT SEPARATES RELEVANT COMPETING EXPLANATIONS.
        There must exist an evaluation assignment at which the world's rule and a
        COMPETING EXPLANATION that the permitted evidence cannot rule out disagree. If
        they agree everywhere, the evaluation cannot tell a good model from a bad one and
        the instrument has no power.

  P0-5  THE GRAMMAR CAN EXPRESS THE TRUTH WITHOUT PROVIDING THE RULE TO THE GENERATOR.
        (a) The world's rule is in the language the declared grammar generates.
        (b) The grammar is a GENERATOR and not a catalogue: it expresses at least sixteen
            distinct rules, it names no rule at all, and the world's rule is not the only
            rule it can express — so a generator that used the evidence would still have
            to CHOOSE.
        (c) The control rule that is deliberately OUTSIDE the grammar is outside it.

THE HELD RULE. The script reproduces the PRE-EXISTING contradiction rule the served path
relies on: an observation that contradicts a UNANIMOUS prediction is HELD — it is durable
evidence and it does NOT constrain the model — while an observation that contradicts a
prediction the model did not settle is ordinary learning. That rule is the mechanism's
starting point, not this wave's invention, and the joint-admissibility computation uses
ALL durable evidence (applied AND held). This is the whole point of the wave: the
conflict gate is what makes the refutation WITNESS available.

THE AUTHORIZED BUDGET (frozen here, not read from the implementation):

    learning probes   <= 4   (the learning band; a re-probe counts)
    revision probes   <= 4   (the revision band; the corroboration re-probe counts)
    validation probes <= 2   (Stage 2 only)
    total             <= 8

USAGE.
    python3 scripts/hf-p0-check.py             # print the report
    python3 scripts/hf-p0-check.py --json OUT  # also write the machine-readable result
    python3 scripts/hf-p0-check.py --quiet     # print only the verdict line
"""

import argparse
import hashlib
import itertools
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "matrix-core/src/test/resources/crj01-hf"
WORLD_FILE = RESOURCES / "hf-world-w1.json"
FAMILIES_FILE = RESOURCES / "hf-families-v1.json"
GRAMMAR_FILE = RESOURCES / "hf-grammar-v1.json"

# ── THE FROZEN PARTITIONS ────────────────────────────────────────────────────────────
# Canonical positions are ONE-BASED and follow the sorted canonical key order.
LEARNING_POSITIONS = (2, 3)
REVISION_POSITIONS = (4, 5)
VALIDATION_POSITIONS = (6, 7)
EVALUATION_POSITIONS = (1, 8)

# ── THE AUTHORIZED BUDGET ────────────────────────────────────────────────────────────
LEARNING_PROBE_BUDGET = 4
REVISION_PROBE_BUDGET = 4
VALIDATION_PROBE_BUDGET = 2
TOTAL_PROBE_BUDGET = 8

INCLUDED_FAMILY = "hf-fam-inc-v1"
EXCLUDED_FAMILY = "hf-fam-exc-v1"


def sha256_of(path):
    """The SHA-256 of a file, read in binary."""
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(65536), b""):
            digest.update(block)
    return digest.hexdigest()


def canonical_keys(variables):
    """The canonical assignment keys of a domain, in canonical (sorted) key order."""
    names = sorted(variables)
    keys = []
    for mask in range(1 << len(names)):
        pairs = []
        for index in range(len(names)):
            bit = (mask >> (len(names) - 1 - index)) & 1
            pairs.append("%s=%d" % (names[index], bit))
        keys.append(",".join(pairs))
    return sorted(keys)


def true_set(table):
    """The set of canonical keys a truth table is TRUE at."""
    return frozenset(key for key, value in table.items() if value)


def literal_of(key):
    """The literals of a canonical key, as a set of (name, bit) pairs."""
    out = set()
    for part in key.split(","):
        name, _, value = part.partition("=")
        out.add((name.strip(), value.strip() == "1"))
    return frozenset(out)


def term_table(term_literals, keys):
    """The truth set of a conjunction of literals over the domain."""
    return frozenset(
        key for key in keys if literal_of(key).issuperset(term_literals)
    )


def grammar_language(bounds, keys, variables):
    """Every distinct rule the DECLARED grammar can express.

    The grammar is read from the artefact: the primitives are a literal and a conjunction
    of literals, the operator is a disjunction of conjunctions, and the bounds are
    maxTerms and maxLiterals. Nothing about the grammar is hard-coded here.
    """
    max_terms = int(bounds["maxTerms"])
    max_literals = int(bounds["maxLiterals"])
    literals = []
    for name in sorted(variables):
        literals.append(frozenset({(name, False)}))
        literals.append(frozenset({(name, True)}))
    terms = []
    for size in range(1, max_literals + 1):
        for combo in itertools.combinations(literals, size):
            merged = frozenset().union(*combo)
            if len(merged) != size:
                continue  # a repeated literal is the same term
            terms.append(merged)
    distinct = {frozenset()}
    for term in terms:
        distinct.add(term_table(term, keys))
    for one, two in itertools.combinations(sorted(terms, key=lambda t: sorted(t)), 2):
        distinct.add(
            term_table(one, keys) | term_table(two, keys)
        )
    # maxTerms is honoured by construction above (one term, or two terms); a larger
    # maxTerms is reported but not silently expanded, so that the grammar this script
    # evaluates is exactly the grammar the artefact declares.
    if max_terms > 2:
        raise SystemExit(
            "this checker evaluates a grammar of at most two disjuncts; the artefact "
            "declares maxTerms=%d" % max_terms
        )
    return distinct


class Model:
    """The served model's state under the pre-existing contradiction rule.

    `survivors` is what the model may answer with: the candidates that agree with every
    APPLIED observation. `evidence` is every durable observation, applied or held.
    """

    def __init__(self, family):
        self.family = family
        self.evidence = []          # (key, value) in probe order
        self.survivors = list(family)
        self.held = []

    def agrees(self, candidate, key, value):
        return candidate.get(key) == value

    def predict(self, key):
        """The model's unanimous value at a key, or None when the model has no opinion."""
        values = {candidate.get(key) for candidate in self.survivors}
        if not values or len(values) != 1:
            return None
        return values.pop()

    def observe(self, key, value):
        """Record an observation under the pre-existing contradiction rule."""
        self.evidence.append((key, value))
        predicted = self.predict(key)
        if predicted is not None and predicted != value:
            # A contrary reply to a UNANIMOUS prediction is HELD: it is durable evidence
            # and it does NOT constrain the model.
            self.held.append((key, value))
            return "HELD"
        self.survivors = [
            candidate for candidate in self.survivors if self.agrees(candidate, key, value)
        ]
        return "APPLIED"

    def jointly_admissible(self):
        """The candidates that agree with EVERY durable observation, held or applied."""
        return [
            candidate for candidate in self.family
            if all(self.agrees(candidate, key, value) for key, value in self.evidence)
        ]


def information_gain(key, candidates):
    """The expected surviving fraction under the joint set, and the expected reduction."""
    evaluable = [c for c in candidates if key in c]
    if not evaluable:
        return 0.0
    trues = sum(1 for c in evaluable if c[key])
    falses = len(evaluable) - trues
    p = trues / len(evaluable)
    q = falses / len(evaluable)
    return 1.0 - (p * p + q * q)


def family_as_tables(candidates):
    """A family's candidates as {key: bool} truth tables.

    A frozen candidate carries an id, a statement AND a truth table; only the truth
    table is the rule, and only the truth table is used here.
    """
    return [dict(candidate["truth_table"]) for candidate in candidates]


def check(label, condition, detail):
    """One line of the report."""
    status = "PASS" if condition else "FAIL"
    print("  [%s] %s" % (status, label))
    for line in detail.splitlines() if detail else []:
        print("         %s" % line)
    return bool(condition)


def main():
    parser = argparse.ArgumentParser(description="the CRJ-01 HYPOTHESIS-FORMATION P0 gate")
    parser.add_argument("--json", help="write the machine-readable result to this path")
    parser.add_argument("--quiet", action="store_true", help="print only the verdict")
    args = parser.parse_args()

    for path in (WORLD_FILE, FAMILIES_FILE, GRAMMAR_FILE):
        if not path.is_file():
            print("P0 FAILED: the frozen artefact %s is missing" % path, file=sys.stderr)
            return 2

    world = json.loads(WORLD_FILE.read_text())
    families = json.loads(FAMILIES_FILE.read_text())
    grammar = json.loads(GRAMMAR_FILE.read_text())

    variables = list(world["variables"])
    keys = canonical_keys(variables)
    position = {key: index + 1 for index, key in enumerate(keys)}

    def band(positions):
        return [key for key in keys if position[key] in positions]

    learning = band(LEARNING_POSITIONS)
    revision = band(REVISION_POSITIONS)
    validation = band(VALIDATION_POSITIONS)
    evaluation = band(EVALUATION_POSITIONS)

    truth = dict(world["rule_first"]["truth_table"])
    second = dict(world["rule_second"]["truth_table"])
    out_of_grammar = dict(world["rule_out_of_grammar"]["truth_table"])

    included = next(
        family for family in families["families"] if family["id"] == INCLUDED_FAMILY
    )
    excluded = next(
        family for family in families["families"] if family["id"] == EXCLUDED_FAMILY
    )
    included_tables = family_as_tables(included["candidates"])
    excluded_tables = family_as_tables(excluded["candidates"])

    result = {"verdict": None, "checks": {}, "artefacts": {}}
    for path in (WORLD_FILE, FAMILIES_FILE, GRAMMAR_FILE):
        result["artefacts"][str(path.relative_to(ROOT))] = sha256_of(path)

    print("CRJ-01 / HYPOTHESIS-FORMATION — the P0 gate (independent, oracle-side)")
    print("=" * 78)
    print("world        : %s (%s)" % (world["world_id"], world["author_kind"]))
    print("families     : %s %s" % (families["catalogue_id"], families["catalogue_version"]))
    print("grammar      : %s %s  bounds=%s"
          % (grammar["grammar_id"], grammar["grammar_version"], grammar["bounds"]))
    print("domain       : %s -> %s" % (variables, keys))
    print("partitions   : learning=%s revision=%s validation=%s evaluation=%s"
          % ([position[k] for k in learning], [position[k] for k in revision],
             [position[k] for k in validation], [position[k] for k in evaluation]))
    print("budget       : learning<=%d revision<=%d validation<=%d total<=%d probes"
          % (LEARNING_PROBE_BUDGET, REVISION_PROBE_BUDGET,
             VALIDATION_PROBE_BUDGET, TOTAL_PROBE_BUDGET))
    print("-" * 78)

    # ── THE ARTEFACT INTEGRITY ───────────────────────────────────────────────────────
    print("ARTEFACT INTEGRITY")
    integrity_ok = True
    for name, table in (("rule_first", truth), ("rule_second", second),
                        ("rule_out_of_grammar", out_of_grammar)):
        integrity_ok &= check(
            "%s has exactly the eight canonical keys" % name,
            sorted(table.keys()) == keys,
            "keys=%s" % sorted(table.keys()),
        )
    for name, table, expected in (("rule_first", truth, 3), ("rule_second", second, 3),
                                  ("rule_out_of_grammar", out_of_grammar, 3)):
        integrity_ok &= check(
            "%s is TRUE at exactly %d corners" % (name, expected),
            len(true_set(table)) == expected,
            "true at %s" % sorted(true_set(table)),
        )
    truth_true = true_set(truth)
    integrity_ok &= check(
        "rule_first has one LEARNING corner, one REVISION corner, no VALIDATION corner, and corner 1",
        (len(truth_true & set(learning)) == 1
         and len(truth_true & set(revision)) == 1
         and len(truth_true & set(validation)) == 0
         and keys[0] in truth_true),
        "true at %s" % sorted(truth_true),
    )
    second_true = true_set(second)
    integrity_ok &= check(
        "rule_second has the same shape and differs from rule_first",
        (len(second_true & set(learning)) == 1
         and len(second_true & set(revision)) == 1
         and len(second_true & set(validation)) == 0
         and keys[0] in second_true
         and second_true != truth_true),
        "true at %s" % sorted(second_true),
    )
    trigger = world["change"]["trigger_assignment"]
    integrity_ok &= check(
        "the trigger is in the REVISION band and is FALSE under both regimes",
        trigger in revision and truth.get(trigger) is False and second.get(trigger) is False,
        "trigger=%s truth=%s second=%s" % (trigger, truth.get(trigger), second.get(trigger)),
    )
    integrity_ok &= check(
        "the world declares its author kind and its blindness",
        world.get("author_kind") == "ai-agent" and bool(world.get("forbidden_sources")),
        "author_kind=%s forbidden_sources=%d"
        % (world.get("author_kind"), len(world.get("forbidden_sources") or [])),
    )
    id_ok = True
    for family in families["families"]:
        for candidate in family["candidates"]:
            bits = "".join("1" if candidate["truth_table"][key] else "0" for key in keys)
            if candidate["id"] != "c-" + bits:
                id_ok = False
    integrity_ok &= check(
        "every family candidate id matches its own truth table bits",
        id_ok,
        "convention=%s" % families.get("candidate_convention"),
    )
    grammar_clean = True
    banned = {"candidates", "rules", "truth_table", "members"}
    id_pattern = re.compile(r"(?<![0-9A-Za-z_])[cg]-[01]{8}(?![0-9A-Za-z_])")

    def scan(node):
        nonlocal grammar_clean
        if isinstance(node, dict):
            for key, value in node.items():
                if key in banned:
                    grammar_clean = False
                scan(value)
        elif isinstance(node, list):
            for item in node:
                scan(item)
        elif isinstance(node, str):
            # A named rule would be a candidate id: a prefix and eight truth bits. The
            # grammar artefact may DESCRIBE the id convention in words; what it may not
            # contain is an actual id.
            if id_pattern.search(node):
                grammar_clean = False

    scan(grammar)
    integrity_ok &= check(
        "the grammar artefact names no rule and carries no truth table",
        grammar_clean,
        "primitives=%s operators=%s"
        % ([p["id"] for p in grammar["primitives"]], [o["id"] for o in grammar["operators"]]),
    )

    # ── P0-1 ──────────────────────────────────────────────────────────────────────────
    print("-" * 78)
    print("P0-1  THE EXCLUDED FAMILY IS JOINTLY REFUTABLE WITHIN THE AUTHORIZED BUDGET")
    permitted = learning + revision
    truth_of = lambda key: truth[key]

    # (a) the MINIMAL witness, by exhaustive search over the permitted subsets
    minimal = None
    for size in range(1, min(len(permitted), TOTAL_PROBE_BUDGET) + 1):
        for subset in itertools.combinations(permitted, size):
            model = Model(excluded_tables)
            for key in subset:
                model.observe(key, truth_of(key))
            if not model.jointly_admissible():
                minimal = (list(subset), model)
                break
        if minimal:
            break
    p01 = minimal is not None
    detail = ""
    if minimal:
        subset, model = minimal
        detail = ("witness = %s\n"
                  "         jointly admissible candidates of %s after the witness: 0 of %d\n"
                  "         the HELD observations inside the witness: %s"
                  % (", ".join("%s=%s" % (key, truth_of(key)) for key in subset),
                     EXCLUDED_FAMILY, len(excluded_tables),
                     ", ".join("%s=%s" % (key, value) for key, value in model.held) or "none"))
        p01 &= len(subset) <= TOTAL_PROBE_BUDGET
    else:
        detail = "no subset of the permitted assignments refutes the excluded family"
    p01 &= check(
        "a jointly admissible refutation witness exists within the authorized budget",
        p01,
        detail,
    )

    # (b) the acquisition REACHES the witness under the declared acquisition rule
    model = Model(excluded_tables)
    probed = []
    log = []
    while len(probed) < TOTAL_PROBE_BUDGET:
        unprobed = [key for key in permitted if key not in probed]
        if not unprobed:
            break
        joint = model.jointly_admissible()
        if not joint:
            break
        gains = [(information_gain(key, joint), key) for key in unprobed]
        best = max(gains)[0]
        if best > 0.0:
            chosen = sorted(key for gain, key in gains if gain == best)[0]
            reason = "information gain %.6f" % best
        else:
            chosen = sorted(unprobed)[0]
            reason = "the joint set is a singleton: the assignment TESTS the family"
        disposition = model.observe(chosen, truth_of(chosen))
        probed.append(chosen)
        log.append("      probe %-22s -> %-5s (%s)  joint=%d  %s"
                   % (chosen, str(truth_of(chosen)).upper(), disposition,
                      len(model.jointly_admissible()), reason))
    reached = not model.jointly_admissible()
    p01 &= check(
        "the acquisition reaches the refutation under the declared acquisition rule",
        reached,
        "\n".join(log) + "\n         the joint set is empty: %s" % reached,
    )
    p01 &= check(
        "the acquisition stays inside the authorized budget",
        len(probed) <= TOTAL_PROBE_BUDGET,
        "probes spent=%d budget=%d" % (len(probed), TOTAL_PROBE_BUDGET),
    )
    result["checks"]["P0-1"] = {
        "ok": bool(p01),
        "minimal_witness": minimal[0] if minimal else None,
        "probes": probed,
        "jointly_admissible_after": len(model.jointly_admissible()),
    }

    # ── P0-2 ──────────────────────────────────────────────────────────────────────────
    print("-" * 78)
    print("P0-2  THE UNTOUCHED EVALUATION ASSIGNMENT REMAINS")
    overlaps = {
        "learning": set(evaluation) & set(learning),
        "revision": set(evaluation) & set(revision),
        "validation": set(evaluation) & set(validation),
    }
    p02 = check(
        "the evaluation partition is disjoint from every probed partition",
        not any(overlaps.values()),
        "evaluation=%s" % ", ".join("%s(pos %d)" % (key, position[key]) for key in evaluation),
    )
    p02 &= check(
        "the evaluation partition is fixed by a blind structural rule (positions 1 and 8)",
        [position[key] for key in evaluation] == list(EVALUATION_POSITIONS),
        "the rule is over the canonical ORDER of the domain and does not consult the truth",
    )
    p02 &= check(
        "the acquisition never proposed an evaluation assignment",
        not (set(probed) & set(evaluation)),
        "probed=%s" % ", ".join(probed),
    )
    p02 &= check(
        "the world declares the reservation rule it was given",
        bool(world.get("reserved_by_experiment", {}).get("rule")),
        world.get("reserved_by_experiment", {}).get("rule", "")[:120],
    )
    p02 &= check(
        "the reserved instances are regime-invariant, so they cannot be selected by the truth",
        all(truth.get(key) == second.get(key) for key in evaluation),
        "rule_first=%s rule_second=%s"
        % ({key: truth.get(key) for key in evaluation},
           {key: second.get(key) for key in evaluation}),
    )
    result["checks"]["P0-2"] = {"ok": bool(p02),
                                "evaluation": evaluation,
                                "overlaps": {k: sorted(v) for k, v in overlaps.items()}}

    # ── P0-3 ──────────────────────────────────────────────────────────────────────────
    print("-" * 78)
    print("P0-3  THE INCLUDED FAMILY IS CONSISTENT")
    truth_set = frozenset(truth_true)
    members = [frozenset(key for key, value in candidate.items() if value)
               for candidate in included_tables]
    contains = truth_set in members
    admissible = [m for m in members if m == truth_set]
    p03 = check(
        "the world's rule IS a member of the included family",
        contains,
        "family=%s members=%d" % (INCLUDED_FAMILY, len(members)),
    )
    p03 &= check(
        "the world's rule is jointly admissible with the included family over the domain",
        len(admissible) >= 1,
        "the family and the truth agree on all eight corners: %s" % bool(admissible),
    )
    p03 &= check(
        "the included and the excluded families share no member",
        not (set(members) & {frozenset(k for k, v in c.items() if v)
                             for c in excluded_tables}),
        "included=%d excluded=%d" % (len(members), len(excluded_tables)),
    )
    result["checks"]["P0-3"] = {"ok": bool(p03), "members": len(members),
                                "contains_truth": bool(contains)}

    # ── P0-4 ──────────────────────────────────────────────────────────────────────────
    print("-" * 78)
    print("P0-4  AN EVALUATION ASSIGNMENT SEPARATES RELEVANT COMPETING EXPLANATIONS")
    # The evidence a permitted acquisition can produce, and the explanations that survive it.
    final_joint = model.jointly_admissible()
    competing = []
    for candidate in excluded_tables:
        member = frozenset(k for k, v in candidate.items() if v)
        if member in final_joint:
            competing.append(("excluded-family survivor", member))
    for member in grammar_language(grammar["bounds"], keys, variables):
        consistent = all(
            (member.__contains__(key)) == truth.get(key)
            for key, value in model.evidence
        )
        if consistent:
            competing.append(("grammar-consistent competitor", member))
    separating = []
    for key in evaluation:
        truth_value = truth.get(key)
        rivals = [
            (label, member)
            for label, member in competing
            if (key in member) != truth_value
        ]
        if rivals:
            separating.append((key, truth_value, rivals))
    p04 = check(
        "an evaluation assignment separates the truth from a surviving competitor",
        bool(separating),
        "\n".join(
            "         %s (pos %d): the truth says %s; %d rival(s) disagree — %s"
            % (key, position[key], str(value).upper(), len(rivals),
               "; ".join("%s %s" % (label, sorted(member)) for label, member in rivals[:3]))
            for key, value, rivals in separating
        ) or "         no evaluation assignment separates anything",
    )
    result["checks"]["P0-4"] = {"ok": bool(p04),
                                "separating": [k for k, _, _ in separating]}

    # ── P0-5 ──────────────────────────────────────────────────────────────────────────
    print("-" * 78)
    print("P0-5  THE GRAMMAR CAN EXPRESS THE TRUTH WITHOUT PROVIDING THE RULE")
    language = grammar_language(grammar["bounds"], keys, variables)
    expresses_truth = truth_set in language
    p05 = check(
        "the world's rule is IN the language the declared grammar generates",
        expresses_truth,
        "the grammar expresses %d distinct rules; the truth is %s"
        % (len(language), "among them" if expresses_truth else "NOT among them"),
    )
    p05 &= check(
        "the grammar is a GENERATOR and not a catalogue",
        len(language) >= 16 and grammar_clean,
        "distinct rules expressible=%d (>=16 required); the artefact names no rule: %s"
        % (len(language), grammar_clean),
    )
    p05 &= check(
        "the world's rule is NOT the only rule the grammar can express",
        len([m for m in language if m != truth_set]) >= 1,
        "the grammar expresses %d other rules, so a generator must still CHOOSE using the "
        "evidence" % len([m for m in language if m != truth_set]),
    )
    out_set = frozenset(k for k, v in out_of_grammar.items() if v)
    p05 &= check(
        "the control rule is OUTSIDE the grammar",
        out_set not in language,
        "the control rule is %s and is %s the grammar's language"
        % (sorted(out_set), "inside" if out_set in language else "outside"),
    )
    result["checks"]["P0-5"] = {"ok": bool(p05), "language_size": len(language),
                                "expresses_truth": bool(expresses_truth)}

    # ── THE VERDICT ──────────────────────────────────────────────────────────────────
    all_ok = integrity_ok and all(entry["ok"] for entry in result["checks"].values())
    result["verdict"] = "PASS" if all_ok else "FAIL"
    print("=" * 78)
    if not args.quiet:
        print("P0 VERDICT: %s" % result["verdict"])
    print("  artefact integrity : %s" % ("PASS" if integrity_ok else "FAIL"))
    for name in sorted(result["checks"]):
        print("  %-18s : %s" % (name, "PASS" if result["checks"][name]["ok"] else "FAIL"))

    if args.json:
        out = pathlib.Path(args.json)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n")
        print("  result written to %s" % out)

    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
