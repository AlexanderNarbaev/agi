#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the checker for the non-document family's dependency structure.

The checker verifies the SHAPE of an independent theory author's deliverable, and it **computes
the semantics** of the theory itself: a model is an assignment of true or false to every atom, a
model satisfies the theory when every rule holds in it, and the goal is entailed when every
satisfying model makes it true.

It therefore reports, for every rule and every goal, the verdict the classical semantics gives —
and it checks that the SHAPES the structure contract requires are present.

It cannot tell whether a rule is *meaningful* for the subject; that is the author's judgement, and
the `why` field is where the author shows it.

The checker never edits the author's file.

Usage:
    python3 scripts/closure-theory-check.py <theory-file> [...]
"""

import itertools
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]

MIN_ATOMS = 12
MAX_ATOMS = 15
RULES_PER_THEORY = 6
MIN_GOALS = 4
MIN_UNUSED_ATOMS = 6

FAILURES = []
CHECKS = 0


def check(condition, message):
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def satisfies(model, rule):
    """Whether the rule holds in the model: an AND rule holds when its premises are not all true
    or its conclusion is true."""
    all_true = all(model.get(premise, False) for premise in rule["premises"])
    return (not all_true) or model.get(rule["conclusion"], False)


def satisfying_models(atoms, rules):
    """Every model that satisfies every rule."""
    for assignment in itertools.product((False, True), repeat=len(atoms)):
        model = dict(zip(atoms, assignment))
        if all(satisfies(model, rule) for rule in rules):
            yield model


def entailed(goal, facts, atoms, rules):
    """Whether the goal follows from the facts over the theory.

    Returns one of 'VALID', 'INVALID' or 'UNDECIDED' (the theory is too large to enumerate).
    """
    if len(atoms) > 16:
        return "UNDECIDED"
    for model in satisfying_models(atoms, rules):
        if all(model.get(fact, False) for fact in facts):
            if not model.get(goal, False):
                return "INVALID"
    return "VALID"


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: closure-theory-check.py <theory-file> [...]", file=sys.stderr)
        return 2

    for argument in sys.argv[1:]:
        path = pathlib.Path(argument)
        if not path.is_absolute():
            path = ROOT / argument
        if not path.is_file():
            print("RED   the theory file is absent: %s" % argument)
            return 1
        document = json.loads(path.read_text(encoding="utf-8"))
        theory_id = str(document.get("theoryId", "")) or path.stem
        print("theory: %s" % theory_id)

        check(bool(str(document.get("subject", "")).strip()),
              "the theory %s carries no subject" % theory_id)
        check(bool(str(document.get("notes", "")).strip()),
              "the theory %s carries no notes" % theory_id)

        atoms = []
        for entry in document.get("atoms", []):
            atom_id = str(entry.get("id", ""))
            check(bool(atom_id), "the theory %s carries an atom with no id" % theory_id)
            check(atom_id not in atoms, "the theory %s uses the atom id %r twice"
                  % (theory_id, atom_id))
            atoms.append(atom_id)
            check(bool(str(entry.get("sentence", "")).strip()),
                  "the atom %s of %s carries no sentence" % (atom_id, theory_id))

        check(MIN_ATOMS <= len(atoms) <= MAX_ATOMS,
              "the theory %s has %d atoms, outside the required band %d..%d"
              % (theory_id, len(atoms), MIN_ATOMS, MAX_ATOMS))

        rules = []
        rule_ids = set()
        for entry in document.get("rules", []):
            rid = str(entry.get("id", ""))
            check(bool(rid), "the theory %s carries a rule with no id" % theory_id)
            check(rid not in rule_ids, "the theory %s uses the rule id %r twice" % (theory_id, rid))
            rule_ids.add(rid)
            check(entry.get("connective") == "AND",
                  "the rule %s of %s has the connective %r, not AND"
                  % (rid, theory_id, entry.get("connective")))
            check(bool(str(entry.get("why", "")).strip()),
                  "the rule %s of %s carries no 'why'" % (rid, theory_id))
            conclusion = str(entry.get("conclusion", ""))
            premises = entry.get("premises")
            check(isinstance(premises, list) and len(premises) >= 1,
                  "the rule %s of %s has no premise" % (rid, theory_id))
            check(isinstance(premises, list) and len(premises) <= 3,
                  "the rule %s of %s has more than three premises" % (rid, theory_id))
            if isinstance(premises, list):
                for premise in premises:
                    check(premise in atoms,
                          "a premise of %s of %s names the unknown atom %r"
                          % (rid, theory_id, premise))
                    check(premise != conclusion,
                          "the rule %s of %s uses its conclusion as its own premise"
                          % (rid, theory_id))
                check(conclusion in atoms,
                      "the conclusion of %s of %s names the unknown atom %r"
                      % (rid, theory_id, conclusion))
            rules.append({"id": rid, "conclusion": conclusion,
                          "premises": list(premises or [])})

        check(len(rules) == RULES_PER_THEORY,
              "the theory %s has %d rules, not %d" % (theory_id, len(rules), RULES_PER_THEORY))

        goals = document.get("goals", [])
        check(len(goals) >= MIN_GOALS,
              "the theory %s has %d goals, fewer than the required %d"
              % (theory_id, len(goals), MIN_GOALS))
        goal_atoms = []
        for entry in goals:
            atom = str(entry.get("atom", ""))
            check(atom in atoms,
                  "the goal %s of %s names the unknown atom %r"
                  % (entry.get("id", "?"), theory_id, atom))
            check(bool(str(entry.get("question", "")).strip()),
                  "the goal %s of %s carries no question" % (entry.get("id", "?"), theory_id))
            goal_atoms.append(atom)

        conclusions = {}
        for rule in rules:
            conclusions.setdefault(rule["conclusion"], []).append(rule)

        # ── THE SHAPES ──────────────────────────────────────────────────────────────────
        # A CHAIN TWO DEEP.
        depth = {}
        for rule in rules:
            for premise in rule["premises"]:
                if premise in conclusions:
                    depth[rule["conclusion"]] = max(depth.get(rule["conclusion"], 0),
                                                     depth.get(premise, 0) + 1)
        check(max(depth.values()) >= 2 if depth else False,
              "the theory %s has no chain of rules that is two deep" % theory_id)

        # TWO RULES REACHING ONE GOAL, WITH DIFFERENT PREMISES.
        shared = [c for c, owners in conclusions.items() if len(owners) >= 2]
        check(bool(shared), "the theory %s has no conclusion two rules reach" % theory_id)
        different = False
        disjoint = False
        for conclusion in shared:
            owners = conclusions[conclusion]
            premise_sets = [frozenset(rule["premises"]) for rule in owners]
            if len(set(premise_sets)) == len(premise_sets):
                different = True
            if len(premise_sets) >= 2 and not (set(premise_sets[0]) & set(premise_sets[1])):
                disjoint = True
        check(different,
              "the theory %s has no conclusion two rules reach with DIFFERENT premises" % theory_id)
        check(disjoint,
              "the theory %s has no conclusion two rules reach with DISJOINT premises, so no "
              "scope can carry one whole route without the other" % theory_id)

        # A SINGLE-PREMISE RULE AND A THREE-PREMISE RULE.
        check(any(len(rule["premises"]) == 1 for rule in rules),
              "the theory %s has no rule with a single premise" % theory_id)
        check(any(len(rule["premises"]) == 3 for rule in rules),
              "the theory %s has no rule with three premises" % theory_id)

        # ATOMS NO RULE RESTS ON.
        used = set()
        for rule in rules:
            used.add(rule["conclusion"])
            used.update(rule["premises"])
        unused = [atom for atom in atoms if atom not in used]
        check(len(unused) >= MIN_UNUSED_ATOMS,
              "the theory %s has %d atoms no rule rests on, fewer than the required %d"
              % (theory_id, len(unused), MIN_UNUSED_ATOMS))

        # A GOAL NO RULE REACHES — the missing-prerequisite shape.
        unreached = [atom for atom in goal_atoms if atom not in conclusions]
        check(bool(unreached),
              "the theory %s has no goal that no rule reaches" % theory_id)

        # A GOAL REACHED BY EXACTLY ONE RULE WITH AT LEAST TWO PREMISES — the invalidated shape:
        # withdrawing one of its premises leaves no route at all.
        single_route = [atom for atom in goal_atoms
                        if len(conclusions.get(atom, [])) == 1
                        and len(conclusions[atom][0]["premises"]) >= 2]
        check(bool(single_route),
              "the theory %s has no goal reached by exactly one rule of two or more premises, so "
              "the invalidated shape cannot be expressed" % theory_id)

        # ── THE SEMANTICS ───────────────────────────────────────────────────────────────
        models = list(satisfying_models(atoms, rules))
        check(bool(models), "the theory %s has no satisfying model at all" % theory_id)
        print("  atoms: %d, rules: %d, goals: %d, atoms no rule rests on: %d, satisfying models: %d"
              % (len(atoms), len(rules), len(goals), len(unused), len(models)))
        for entry in goals:
            atom = str(entry.get("atom", ""))
            print("  goal %s (%s) -> %s"
                  % (entry.get("id", "?"), atom, entailed(atom, set(), atoms, rules)))
        for rule in rules:
            print("  rule %s: %s <- %s"
                  % (rule["id"], rule["conclusion"], ", ".join(rule["premises"])))

    print("checks: %d" % CHECKS)
    if FAILURES:
        print("FAILURES: %d" % len(FAILURES))
        for failure in FAILURES:
            print("        - %s" % failure)
        return 1
    print("failures: 0")
    return 0


if __name__ == "__main__":
    sys.exit(main())
