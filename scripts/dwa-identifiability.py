#!/usr/bin/env python3
"""CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the identifiability check over the FROZEN artefacts.

WHAT THIS IS. A structural check, computed from the FROZEN world specifications and the
FROZEN family catalogue alone, of three things the experiment depends on and that nobody may
tune into existence afterwards:

  1. IS THE FAMILY ABLE TO HOLD THE WORLD'S RULE? A family that contains neither of a world's
     two rules can never learn that world, and the cell is a misspecification cell.
  2. IS THE RESERVED INSTANCE DECIDABLE? The reserved assignments are never probed, so the
     answer on them is the model's EXTRAPOLATION. If the surviving candidates disagree there,
     the answer is an abstention and the evaluation yields NO score — which is exactly what
     the previous wave measured, and the reason this check exists.
  3. CAN THE PRIOR BE REFUTED? If no candidate of the family survives the permitted
     observations, the family is refuted and the model must say so instead of inventing a
     candidate.

WHAT IT DOES NOT DO. It does not run the system, it does not run the tests and it does not
read any implementation. It is a set computation over the frozen artefacts, which is why it
can be run BEFORE the mechanism is tuned — and it is run before, and its output is retained.

THE HELD RULE. The simulation reproduces the pre-existing contradiction rule the mechanism
relies on: an observation that contradicts a UNANIMOUS prediction is HELD and does not
constrain the model. An observation that contradicts a prediction the model did not settle is
ordinary learning. That rule is the mechanism's starting point and not this wave's invention.

THE JOURNEY. The learning assignments are asked in CANONICAL ORDER, which is a blind rule
over the domain. The served route may probe a different assignment while the model is
unsettled, so the survivors computed here are an APPROXIMATION of the served ones; the gate
measures the served ones and the two are compared.

USAGE.
    python3 scripts/dwa-identifiability.py            # print the table
    python3 scripts/dwa-identifiability.py --json OUT # write the retained rows
"""

import argparse
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
WORLDS = {
    "dwa-w1": "matrix-core/src/test/resources/crj01-dwa/w1-world.json",
    "dwa-w2": "matrix-core/src/test/resources/crj01-dwa/w2-world.json",
}
FAMILIES = "matrix-core/src/test/resources/crj01-dwa/dwa-families-v1.json"
EVALUATION = "matrix-core/src/test/resources/crj01-dwa/dwa-evaluation-instrument-v1.json"


def canonical_keys(variables):
    """Every assignment key of the domain, in sorted order."""
    names = sorted(variables)
    keys = []
    for mask in range(1 << len(names)):
        parts = []
        for index, name in enumerate(names):
            bit = (mask >> (len(names) - 1 - index)) & 1
            parts.append(f"{name}={bit}")
        keys.append(",".join(parts))
    return sorted(keys)


def reserved_keys(keys):
    """The BLIND reservation: the first and the last canonical key."""
    return [keys[0], keys[-1]]


def unanimous(survivors, key):
    """The value every survivor holds at the corner, or None when they disagree."""
    values = {table.get(key) for table in survivors}
    if len(values) == 1 and None not in values:
        return next(iter(values))
    return None


def simulate(world, family, learning_keys):
    """The survivors after the learning journey, with the pre-existing held rule."""
    rule_first = world["rule_first"]["truth_table"]
    rule_second = world["rule_second"]["truth_table"]
    trigger = world["change"]["trigger_assignment"]
    candidates = family["candidates"]
    survivors = list(candidates)
    switched = False
    held = []
    applied = []
    for key in learning_keys:
        value = rule_second[key] if switched else rule_first[key]
        prediction = unanimous([c["truth_table"] for c in survivors], key)
        if prediction is not None and prediction != value:
            # The pre-existing contradiction rule: HELD, and it does not constrain the model.
            held.append({"assignment": key, "predicted": prediction, "observed": value})
            continue
        applied.append({"assignment": key, "value": value})
        survivors = [c for c in survivors if c["truth_table"].get(key) == value]
        if key == trigger:
            switched = True
    return survivors, held, applied


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json", dest="json_out", default=None,
                        help="write the measured rows to this file")
    arguments = parser.parse_args()

    worlds = {}
    for world_id, path in WORLDS.items():
        worlds[world_id] = json.loads((ROOT / path).read_text())
    catalogue = json.loads((ROOT / FAMILIES).read_text())
    families = {}
    for family in catalogue["families"]:
        families.setdefault(family["world_id"], []).append(family)

    rows = []
    for world_id, world in worlds.items():
        keys = canonical_keys(world["variables"])
        reserved = reserved_keys(keys)
        learning = [key for key in keys if key not in reserved]
        rule_first = world["rule_first"]["truth_table"]
        rule_second = world["rule_second"]["truth_table"]
        for family in families.get(world_id, []):
            survivors, held, applied = simulate(world, family, learning)
            contains_first = any(c["truth_table"] == rule_first for c in family["candidates"])
            contains_second = any(c["truth_table"] == rule_second for c in family["candidates"])
            decisions = {}
            for key in reserved:
                tables = [c["truth_table"] for c in survivors]
                decisions[key] = unanimous(tables, key)
            row = {
                "world_id": world_id,
                "family_id": family["id"],
                "shapes": family.get("shapes", []),
                "candidates": len(family["candidates"]),
                "contains_first_rule": contains_first,
                "contains_second_rule": contains_second,
                "reserved_instances": reserved,
                "reserved_sensitivity": {
                    key: rule_first[key] != rule_second[key] for key in reserved},
                "survivors_after_learning": len(survivors),
                "held_observations": len(held),
                "applied_observations": len(applied),
                "family_refuted": len(survivors) == 0,
                "reserved_decidable": {
                    key: decisions[key] is not None for key in reserved},
                "reserved_decision": {key: decisions[key] for key in reserved},
            }
            rows.append(row)

    header = ("world", "family", "cand", "has1st", "has2nd", "surviv", "held", "refuted",
               "decidable@reserved")
    print(f"{header[0]:<10} {header[1]:<20} {header[2]:>4} {header[3]:>6} {header[4]:>6} "
          f"{header[5]:>7} {header[6]:>5} {header[7]:>8}  {header[8]}")
    for row in rows:
        decidable = ",".join(
            f"{key.split('=')[0][:3]}{key.split('=')[1]}:"
            f"{'yes' if row['reserved_decidable'][key] else 'NO '}"
            for key in row["reserved_instances"])
        print(f"{row['world_id']:<10} {row['family_id']:<20} {row['candidates']:>4} "
              f"{'yes' if row['contains_first_rule'] else 'no':>6} "
              f"{'yes' if row['contains_second_rule'] else 'no':>6} "
              f"{row['survivors_after_learning']:>7} {row['held_observations']:>5} "
              f"{'YES' if row['family_refuted'] else 'no':>8}  {decidable}")

    problems = []
    for world_id in worlds:
        cells = [row for row in rows if row["world_id"] == world_id]
        if not any(row["contains_first_rule"] and row["contains_second_rule"] for row in cells):
            problems.append(f"no family of {world_id} contains BOTH of the world's rules")
        if not any(row["family_refuted"] for row in cells):
            problems.append(f"no family of {world_id} is refuted by the permitted observations")
        if not any(all(row["reserved_decidable"].values()) for row in cells):
            problems.append(f"no family of {world_id} makes the reserved instances decidable")
    if problems:
        print("\nSTRUCTURAL BLOCKERS:")
        for problem in problems:
            print(f"  - {problem}")

    if arguments.json_out:
        payload = {
            "check": "CRJ-01/DYNAMIC-WORLD-ADAPTATION identifiability",
            "note": "a structural computation over the FROZEN artefacts, computed BEFORE any "
                    "tuning; it does not run the system",
            "reserved_rule": "the first and the last canonical key of each domain",
            "journey": "the learning assignments in canonical order",
            "problems": problems,
            "rows": rows,
        }
        target = pathlib.Path(arguments.json_out)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n")
        print(f"\nthe rows were written to {target}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
