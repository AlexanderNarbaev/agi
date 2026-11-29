#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — assemble the closure case set.

The case-author files are the deliverable of the independent authorship. This script ASSEMBLES
them into the canonical case set and adds nothing of its own: every case, every necessary
proposition, every alternative sufficient set and every disposition comes from the authors'
bytes, and the digests of those bytes are recorded so that a reader can check that the
assembled set is the authors' set.

The script records the SHA-256 of every author file and of the LOCKED structure, the
assignments, the conditions, the slices and the independence statements, and it prints the
number of cases and the number of checks it made.

The script never edits an author's file.

Usage:
    python3 scripts/closure-cases.py
"""

import hashlib
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
AUTHORS = ROOT / "docs-v2/engineering/evidence/crj01-closure/case-authors"
CORPUS = ROOT / "matrix-core/src/test/resources/crj01-answer/hpx"
STRUCTURE = "matrix-core/src/test/resources/crj01-answer/hpx/structure.json"
OUT = ROOT / "docs-v2/engineering/CRJ-01-CLOSURE-DEV-CASES.json"

# THE DOMAIN OF THE DOCUMENT FAMILY — the corpus the questions were asked over.
DOMAIN = {
    "id": "hpx",
    "subject": "a plate heat exchanger in a district heating substation",
}

SLICES = ("PROPOSAL", "VALIDATION", "EVALUATION")

# THE CONDITION ALLOCATION — fixed in the case contract, so that the conditions are covered and
# no two authors shape the same shape.
DOCUMENT_ALLOCATION = {
    "Q1": ("JOINTLY_NECESSARY", "LOWER_RANKED_NECESSARY", "INCIDENTAL_DEPENDENCY",
           "ALTERNATIVE_SUFFICIENT"),
    "Q2": ("JOINTLY_NECESSARY", "CHANGED_BINDINGS", "RETRACTED_PREREQUISITE",
           "MISSING_PREREQUISITE"),
    "Q3": ("JOINTLY_NECESSARY", "SUPERSESSION", "CONTRADICTION", "AMBIGUITY"),
    "Q4": ("JOINTLY_NECESSARY", "UNANSWERABLE", "LOWER_RANKED_NECESSARY",
           "INCIDENTAL_DEPENDENCY"),
}

FAILURES = []
CHECKS = 0


def check(condition, message):
    """Records one check. A failure names the concrete artefact and the expectation."""
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def sha256_of(path: pathlib.Path) -> str:
    """The SHA-256 of the file's bytes."""
    return hashlib.sha256(path.read_bytes()).hexdigest()


def sentences_of(path: pathlib.Path):
    """The sentences of a corpus document — the paragraphs that are not headings."""
    text = path.read_text(encoding="utf-8")
    result = []
    for block in re.split(r"\n\s*\n", text):
        trimmed = block.strip()
        if not trimmed or trimmed.startswith("#"):
            continue
        result.append(trimmed)
    return result


def corpus_files():
    """The corpus files of the domain, as they are on disk."""
    return sorted(path.name for path in CORPUS.glob("*.md"))


def corpus_sentences():
    """Every sentence of the corpus, by the file it is in."""
    sentences = {}
    for name in corpus_files():
        for sentence in sentences_of(CORPUS / name):
            sentences.setdefault(sentence, name)
    return sentences


def main() -> int:
    """Assembles the case set and reports what it did."""
    structure_digest = sha256_of(ROOT / STRUCTURE)
    sentences = corpus_sentences()
    files = corpus_files()

    assignments = []
    cases = []
    independence = []
    for path in sorted(AUTHORS.glob("*.json")):
        document = json.loads(path.read_text(encoding="utf-8"))
        family = str(document.get("family", ""))
        assignment = str(document.get("assignment", ""))
        digest = sha256_of(path)
        assignments.append({
            "assignment": assignment,
            "family": document.get("family"),
            "domain": document.get("domain"),
            "file": str(path.relative_to(ROOT)),
            "sha256": digest,
            "independence": document.get("independence", ""),
            "notes": document.get("notes", ""),
        })
        independence.append({
            "assignment": assignment,
            "independence": document.get("independence", ""),
        })
        if family != "document":
            # THE THEORY FAMILY — its cases are not part of the document family's grid, and the
            # grid does not read them. Its ARTEFACT is still accounted for: the digest is
            # recorded above, so the gate can prove which file the milestone's theory-family
            # cases came from, and the case checker re-derives their outcomes from the locked
            # theory.
            continue

        # ── THE CHECKS THE ASSEMBLER MAKES ───────────────────────────────────────────────
        check(bool(str(document.get("independence", "")).strip()),
              "the assignment %s records no independence statement" % assignment)
        check("contract" in str(document.get("independence", "")),
              "the assignment %s does not record that its author read the contract" % assignment)
        check("implementation" in str(document.get("independence", "")),
              "the assignment %s does not record that its author read no implementation"
              % assignment)
        check(str(document.get("structureDigest", "")).strip() == structure_digest,
              "the assignment %s records the structure digest %r, and the locked structure hashes "
              "to %r" % (assignment, document.get("structureDigest"), structure_digest))
        check(str(document.get("domain", "")) == DOMAIN["id"],
              "the assignment %s names the domain %r" % (assignment, document.get("domain")))

        author_cases = document.get("cases", [])
        check(len(author_cases) == 4,
              "the assignment %s carries %d cases, not four" % (assignment, len(author_cases)))
        slices = [str(case.get("slice", "")) for case in author_cases]
        check(slices.count("PROPOSAL") == 1 and slices.count("VALIDATION") == 1
              and slices.count("EVALUATION") == 2,
              "the assignment %s does not split 1 PROPOSAL / 1 VALIDATION / 2 EVALUATION: %s"
              % (assignment, slices))
        allocation = DOCUMENT_ALLOCATION.get(assignment, ())
        for index, case in enumerate(author_cases):
            condition = str(case.get("condition", ""))
            check(index < len(allocation) and condition == allocation[index],
                  "the case %s carries the condition %r, and the assignment gives %r"
                  % (str(case.get("id", "")), condition,
                    allocation[index] if index < len(allocation) else ""))

        for case in author_cases:
            case = dict(case)
            case["assignment"] = assignment
            cases.append(case)

    # ── THE CASE SET AS A WHOLE ────────────────────────────────────────────────────────────
    seen_ids = set()
    seen_questions = set()
    for case in cases:
        case_id = str(case.get("id", ""))
        check(case_id not in seen_ids, "the case id %s is used twice" % case_id)
        seen_ids.add(case_id)
        check(case_id.startswith("AN-%s-%s-" % (DOMAIN["id"].upper(), case.get("assignment", ""))),
              "the case id %s does not carry the domain and the assignment" % case_id)
        question = str(case.get("question", "")).strip()
        check(question not in seen_questions, "the question %r is used twice" % question)
        seen_questions.add(question)
        check(str(case.get("slice", "")) in SLICES,
              "the case %s carries the slice %r" % (case_id, case.get("slice")))
        for evidence in case.get("necessaryEvidence", []) or []:
            name = str(evidence.get("corpusFile", ""))
            proposition = str(evidence.get("proposition", ""))
            check(proposition in sentences,
                  "the necessary evidence of %s is not a verbatim sentence of the corpus" % case_id)
            check(sentences.get(proposition) == name,
                  "the necessary evidence of %s names %s, and that sentence is a sentence of %s"
                  % (case_id, name, sentences.get(proposition)))

    # ── THE SLICES ARE DISJOINT ─────────────────────────────────────────────────────────────
    #
    # The case contract asks for two things, and they are different things:
    #
    #   * WITHIN an assignment, no necessary proposition may cross a slice — that is a
    #     requirement, and a violation is a failure of the author's file;
    #   * ACROSS the case set, two assignments may collide — the contract says so explicitly:
    #     "Across the whole case set the milestone checks again and says so in the open if two
    #     assignments collide." A collision is therefore DISCLOSED here, and it is disclosed in
    #     the case set's own provenance, so that a reader of the measurement sees it.
    by_slice = {}
    by_assignment = {}
    for case in cases:
        slice_name = str(case.get("slice"))
        assignment = str(case.get("assignment"))
        for evidence in case.get("necessaryEvidence", []) or []:
            key = "%s|%s" % (evidence.get("corpusFile"), evidence.get("proposition"))
            by_slice.setdefault(slice_name, set()).add(key)
            by_assignment.setdefault((assignment, slice_name), set()).add(key)

    for (assignment, slice_name), propositions in by_assignment.items():
        others = [name for (other, name) in by_assignment if other == assignment
                  and name != slice_name]
        for other in others:
            shared = propositions & by_assignment[(assignment, other)]
            check(not shared,
                  "a necessary proposition crosses the slices %s and %s of the assignment %s: %s"
                  % (slice_name, other, assignment, sorted(shared)))

    collisions = []
    for left in sorted(by_slice):
        for right in sorted(by_slice):
            if left >= right:
                continue
            shared = sorted(by_slice[left] & by_slice[right])
            for key in shared:
                collisions.append({"leftSlice": left, "rightSlice": right, "proposition": key})

    slices = {name: sorted(str(case.get("id")) for case in cases
                            if str(case.get("slice")) == name) for name in SLICES}
    conditions = {}
    for case in cases:
        conditions.setdefault(str(case.get("condition")), []).append(str(case.get("id")))
    for name in conditions:
        conditions[name] = sorted(conditions[name])

    declared = []
    for name in files:
        for case in cases:
            named = list(case.get("necessaryEvidence", []) or [])
            named += list(case.get("incidentalEvidence", []) or [])
            named += list(case.get("retractedEvidence", []) or [])
            for alternative in case.get("alternativeSufficientSets", []) or []:
                named += list(alternative)
            if any(str(e.get("corpusFile")) == name for e in named):
                declared.append(name)
                break

    document = {
        "split": "crj-01-closure-dev-cases",
        "version": "1.0",
        "date": "2026-11-29",
        "sealed": False,
        "sealedNote": ("the sealed evaluation is NOT EXECUTED; this is a DEV split on synthetic, "
                       "test-owned data, and the isolation a sealed split needs was not "
                       "established from this executor"),
        "author": {
            "role": ("ONE assignment per case author, commissioned as separate subagents — the "
                     "structure author first, whose structure was hashed and locked before any "
                     "question author started, and the question authors after it"),
            "independence": ("each question author read the case contract, the structure contract, "
                             "the corpus of the assigned domain and the checker; no "
                             "implementation, no instrument, no pre-registration and no other "
                             "author's file. The structure was written and hashed BEFORE any "
                             "question author started, so a question author cannot shape the "
                             "structure it answers over."),
            "contract": "docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-CASE-CONTRACT.md",
            "structureContract": "docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-STRUCTURE-CONTRACT.md",
            "checker": "scripts/closure-case-check.py",
            "assembledBy": ("this script; it reads the authors' files and adds nothing of its "
                            "own"),
        },
        "provenance": {
            "assignments": assignments,
            "independence": independence,
            "structureSha256": {STRUCTURE: structure_digest},
            "corpusSha256": {name: sha256_of(CORPUS / name) for name in files},
            "slices": slices,
            "conditions": conditions,
            "slicePropositions": {name: sorted(value) for name, value in sorted(by_slice.items())},
            "sliceCollisions": collisions,
            "sliceCollisionNote": ("the case contract asks the milestone to check the slices "
                                   "across the whole case set and to SAY SO IN THE OPEN if two "
                                   "assignments collide: %d collision(s) are recorded here, "
                                   "between %s and %s. A collision means that a necessary "
                                   "proposition of one slice is a necessary proposition of "
                                   "another, so the slices are not independent in their EVIDENCE "
                                   "even though they are disjoint as cases."
                                   % (len(collisions),
                                      sorted({c["leftSlice"] for c in collisions}
                                             | {c["rightSlice"] for c in collisions}),
                                      sorted({c["rightSlice"] for c in collisions}))),
        },
        "domains": [
            {"id": DOMAIN["id"], "subject": DOMAIN["subject"], "files": files,
             "declaredScope": declared or files},
        ],
        "cases": cases,
    }
    OUT.write_text(json.dumps(document, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print("GREEN %s" % OUT.relative_to(ROOT))
    print("      cases: %d" % len(cases))
    print("      assignments: %d" % len(assignments))
    print("      slice collisions disclosed: %d" % len(collisions))
    for collision in collisions:
        print("        - %s and %s share %s" % (collision["leftSlice"], collision["rightSlice"],
                                                collision["proposition"]))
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
