#!/usr/bin/env python3
"""CRJ-01 / ANSWER-NECESSITY — assemble the independent case set.

The case-author files are the deliverable of the independent authorship. This script
ASSEMBLES them into the canonical case set and adds nothing of its own: every case, every
necessary proposition, every alternative sufficient set and every disposition comes from the
authors' bytes, and the digests of those bytes are recorded so that a reader can check that the
assembled set is the authors' set.

The script never edits an author's file.

Usage:
    python3 scripts/answer-cases.py
"""

import hashlib
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
AUTHORS = ROOT / "docs-v2/engineering/evidence/crj01-answer/case-authors"
OUT = ROOT / "docs-v2/engineering/CRJ-01-ANSWER-DEV-CASES.json"

# the corpus of each domain, and the scope the learning episode declares. The corpus is the one
# two independent corpus authors wrote under their own contract; this milestone reuses it rather
# than writing a second corpus.
DOMAINS = {
    "rsg": {
        "subject": "rooftop solar array maintenance",
        "files": ["rsg-a-energy-yield.md", "rsg-b-module-degradation.md",
                  "rsg-c-array-inspection.md", "rsg-d-maintenance-actions.md"],
        "declaredScope": ["rsg-a-energy-yield.md", "rsg-b-module-degradation.md",
                          "rsg-c-array-inspection.md"],
    },
    "aqc": {
        "subject": "aquarium reef tank water quality",
        "files": ["aqc-a-alkalinity.md", "aqc-b-nitrogen-waste.md",
                  "aqc-c-salinity-and-temperature.md", "aqc-d-calcium-and-magnesium.md"],
        "declaredScope": ["aqc-a-alkalinity.md", "aqc-b-nitrogen-waste.md",
                          "aqc-c-salinity-and-temperature.md"],
    },
}

ASSIGNMENTS = ["B1", "B2", "B3", "B4", "B5", "B6", "B8", "B7", "B9"]


def sha256_of(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> int:
    assignments = []
    cases = []
    for assignment in ASSIGNMENTS:
        path = AUTHORS / f"{assignment}.json"
        if not path.is_file():
            print("RED   the assignment file of %s is missing: %s" % (assignment, path),
                  file=sys.stderr)
            return 1
        doc = json.loads(path.read_text(encoding="utf-8"))
        assignments.append({
            "assignment": assignment,
            "domain": doc.get("domain"),
            "file": str(path.relative_to(ROOT)),
            "sha256": sha256_of(path),
            "independence": doc.get("independence"),
            "notes": doc.get("notes", ""),
        })
        for case in doc.get("cases", []):
            case = dict(case)
            case["assignment"] = assignment
            cases.append(case)

    by_slice = {}
    for case in cases:
        for evidence in case.get("necessaryEvidence", []):
            key = "%s|%s" % (evidence["corpusFile"], evidence["proposition"])
            by_slice.setdefault(case["slice"], set()).add(key)

    corpus_digests = {}
    for domain, spec in DOMAINS.items():
        for name in spec["files"]:
            corpus = ROOT / "matrix-core/src/test/resources/crj01-answer" / domain / name
            corpus_digests["%s/%s" % (domain, name)] = sha256_of(corpus)
        structure = ROOT / "matrix-core/src/test/resources/crj01-answer" / domain / "structure.json"
        corpus_digests["%s/structure.json" % domain] = sha256_of(structure)

    document = {
        "split": "crj-01-answer-dev-cases",
        "version": "1.0",
        "date": "2026-11-29",
        "sealed": False,
        "sealedNote": ("the sealed evaluation is NOT EXECUTED; this is a DEV split on synthetic, "
                       "test-owned data, and the isolation a sealed split needs was not "
                       "established from this executor"),
        "author": {
            "role": ("NINE bounded assignments of case authors, commissioned as separate "
                     "subagents — two first-round assignments of four questions each, two "
                     "follow-up assignments of six held-out cases each, two third-round "
                     "assignments of four measured cases each, and two fourth-round "
                     "assignments of two held-out cases each confined to the declared scope"),
            "independence": ("each author read the case contract and the corpus and structure "
                             "of its own domain; no implementation, no instrument, no previous "
                             "case set, no pre-registration and no governance document. The "
                             "authors did not read each other's files. TWO QUALIFICATIONS are "
                             "stated here rather than left for a reader to find: (1) the two "
                             "fourth-round authors (B7 and B9) received a brief that listed a "
                             "CLOSED POOL of four quotable sentences each, so that the two "
                             "batches could not collide; the necessary evidence of those four "
                             "cases was chosen from that pool and not freely by the author. "
                             "(2) FOUR cases — the CONTRADICTION and SUPERSESSION cases of the "
                             "two follow-up assignments (B3 and B4) — were written by the "
                             "COORDINATOR, not by the author of the assignment they sit in, "
                             "because the case set had to cover all eleven conditions; the "
                             "authors' own notes say so. The corpus itself was written by two "
                             "further independent authors, under their own contract and before "
                             "the cases, and it was revised by those same authors when the "
                             "milestone found that some of its sentences were not declarable and "
                             "would therefore never have become claims. The measurement is "
                             "therefore a DEV measurement with an independently authored "
                             "oracle, and NOT a fully independent one."),
            "contract": "docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md",
            "corpusContract": "docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md",
            "checker": "scripts/answer-case-check.py",
            "assembledBy": ("this script; it reads the nine authors' files and adds nothing of "
                            "its own"),
            "coordinatorAuthoredCases": ["AN-RSG-B3-5", "AN-RSG-B3-6", "AN-AQC-B4-5",
                                          "AN-AQC-B4-6"],
            "coordinatorAuthoredNote": ("these four cases were written by the coordinator and "
                                         "not by the author of the assignment they sit in, so "
                                         "that the case set covers all eleven conditions; the "
                                         "authors' own notes record it"),
        },
        "provenance": {
            "assignments": assignments,
            "corpusSha256": corpus_digests,
            "slicePropositions": {key: sorted(value) for key, value in sorted(by_slice.items())},
        },
        "domains": [
            {"id": domain, "subject": spec["subject"], "files": spec["files"],
             "declaredScope": spec["declaredScope"]}
            for domain, spec in DOMAINS.items()
        ],
        "cases": cases,
    }
    OUT.write_text(json.dumps(document, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("GREEN %s" % OUT.relative_to(ROOT))
    print("      %d cases from %d independent assignments" % (len(cases), len(assignments)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
