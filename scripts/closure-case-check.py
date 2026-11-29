#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the case checker.

The checker verifies the SHAPE of an independent case author's deliverable: the file, the cases,
the slices, the conditions, the locked structure's digest, and — the part that matters most —
that every proposition the author names is byte-identical to a sentence of the corpus file it
names, or to an atom of the locked theory.

For the theory family it ALSO re-derives the outcome from the locked theory and compares it with
the author's own expectation: the outcome is a fact about the theory and the scope, not a
prediction about a system.

The checker cannot tell whether a necessary set is really minimal, whether an incidental
sentence really is incidental, or whether a contradiction really is a contradiction. Those are
the author's judgement, and the `note` field is where the author shows it.

The checker never edits the author's file.

Usage:
    python3 scripts/closure-case-check.py <assignment-file> [...]
"""

import hashlib
import itertools
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
CORPUS = ROOT / "matrix-core/src/test/resources/crj01-answer"
THEORIES = ROOT / "docs-v2/engineering/evidence/crj01-closure/theories"

DOCUMENT_CONDITIONS = (
    "LOWER_RANKED_NECESSARY",
    "INCIDENTAL_DEPENDENCY",
    "JOINTLY_NECESSARY",
    "ALTERNATIVE_SUFFICIENT",
    "MISSING_PREREQUISITE",
    "RETRACTED_PREREQUISITE",
    "CONTRADICTION",
    "SUPERSESSION",
    "CHANGED_BINDINGS",
    "AMBIGUITY",
    "UNANSWERABLE",
)
THEORY_CONDITIONS = ("SUFFICIENT", "UNAVAILABLE", "INVALIDATED", "CONFLICTING", "ALTERNATIVE")
DISPOSITIONS = ("ANSWERED", "QUALIFIED", "ABSTAINED")
LEVELS = ("INTRODUCTORY", "INTERMEDIATE")

# THE CONDITION ALLOCATION — fixed in the case contract, so that the eleven conditions are
# covered and no two authors shape the same shape.
DOCUMENT_ALLOCATION = {
    "Q1": ("JOINTLY_NECESSARY", "LOWER_RANKED_NECESSARY", "INCIDENTAL_DEPENDENCY",
           "ALTERNATIVE_SUFFICIENT"),
    "Q2": ("JOINTLY_NECESSARY", "CHANGED_BINDINGS", "RETRACTED_PREREQUISITE",
           "MISSING_PREREQUISITE"),
    "Q3": ("JOINTLY_NECESSARY", "SUPERSESSION", "CONTRADICTION", "AMBIGUITY"),
    "Q4": ("JOINTLY_NECESSARY", "UNANSWERABLE", "LOWER_RANKED_NECESSARY",
           "INCIDENTAL_DEPENDENCY"),
}
THEORY_ALLOCATION = {
    "T1": ("SUFFICIENT", "UNAVAILABLE", "INVALIDATED", "ALTERNATIVE"),
    "T2": ("SUFFICIENT", "UNAVAILABLE", "INVALIDATED", "CONFLICTING"),
}

FAILURES = []
CHECKS = 0


def check(condition, message):
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def sentences_of(path):
    text = path.read_text(encoding="utf-8")
    result = []
    for block in re.split(r"\n\s*\n", text):
        trimmed = block.strip()
        if not trimmed or trimmed.startswith("#"):
            continue
        result.append(trimmed)
    return result


def digest_of(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def satisfies(model, rule):
    all_true = all(model.get(premise, False) for premise in rule["premises"])
    return (not all_true) or model.get(rule["conclusion"], False)


def entailed(goal, facts, atoms, rules):
    if len(atoms) > 16:
        return "UNDECIDED"
    for assignment in itertools.product((False, True), repeat=len(atoms)):
        model = dict(zip(atoms, assignment))
        if not all(satisfies(model, rule) for rule in rules):
            continue
        if all(model.get(fact, False) for fact in facts):
            if not model.get(goal, False):
                return "INVALID"
    return "VALID"


def derive_outcome(theory, goal, scope):
    """The outcome the theory and the scope are in.

    Returns one of SUFFICIENT, INVALIDATED, CONFLICTING or UNAVAILABLE.
    """
    atoms = [str(entry.get("id", "")) for entry in theory.get("atoms", [])]
    rules = []
    for entry in theory.get("rules", []):
        rules.append({"id": str(entry.get("id", "")),
                      "conclusion": str(entry.get("conclusion", "")),
                      "premises": list(entry.get("premises") or [])})
    reaching = [rule for rule in rules if rule["conclusion"] == goal]
    if not reaching:
        return "UNAVAILABLE"
    holding = []
    broken = []
    for rule in reaching:
        frame = set(premise for premise in rule["premises"] if premise in scope)
        if entailed(rule["conclusion"], frame, atoms, rules) == "VALID":
            holding.append(rule)
        else:
            broken.append(rule)
    if not holding:
        return "INVALIDATED"
    if broken:
        return "CONFLICTING"
    return "SUFFICIENT"


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: closure-case-check.py <assignment-file> [...]", file=sys.stderr)
        return 2

    seen_ids = set()
    seen_questions = set()

    for argument in sys.argv[1:]:
        path = pathlib.Path(argument)
        if not path.is_absolute():
            path = ROOT / argument
        if not path.is_file():
            print("RED   the assignment file is absent: %s" % argument)
            return 1
        document = json.loads(path.read_text(encoding="utf-8"))
        assignment = str(document.get("assignment", ""))
        family = str(document.get("family", ""))
        independence = str(document.get("independence", ""))
        check(bool(independence.strip()),
              "the assignment %s records no independence statement" % assignment)
        check("contract" in independence,
              "the assignment %s does not record that its author read the contract" % assignment)
        check("implementation" in independence,
              "the assignment %s does not record that its author read no implementation"
              % assignment)

        cases = document.get("cases", [])
        check(len(cases) == 4,
              "the assignment %s carries %d cases, not four" % (assignment, len(cases)))
        slices = [str(case.get("slice", "")) for case in cases]
        check(slices.count("PROPOSAL") == 1 and slices.count("VALIDATION") == 1
              and slices.count("EVALUATION") == 2,
              "the assignment %s does not split 1 PROPOSAL / 1 VALIDATION / 2 EVALUATION: %s"
              % (assignment, slices))

        if family == "document":
            check(assignment in DOCUMENT_ALLOCATION,
                  "the assignment %s is not one of the document assignments" % assignment)
            allocation = DOCUMENT_ALLOCATION.get(assignment, ())
            domain = str(document.get("domain", ""))
            corpus_directory = CORPUS / domain
            check(corpus_directory.is_dir(),
                  "the corpus of the domain %s is absent" % domain)
            if not corpus_directory.is_dir():
                continue
            corpus = {}
            for corpus_file in sorted(corpus_directory.glob("*.md")):
                for sentence in sentences_of(corpus_file):
                    corpus[sentence] = corpus_file.name
            check(len(corpus) > 0,
                  "the corpus of the domain %s holds no sentence" % domain)
            check(bool(str(document.get("structureDigest", "")).strip()),
                  "the assignment %s records no structure digest" % assignment)
            digest = digest_of(corpus_directory / "structure.json")
            check(str(document.get("structureDigest", "")).strip() == digest,
                  "the assignment %s records the structure digest %r, and the structure on disk "
                  "hashes to %r" % (assignment, document.get("structureDigest"), digest))
            expected_conditions = allocation
            prefix = "AN-%s-%s-" % (domain.upper(), assignment)
            by_slice = {}
        elif family == "theory":
            check(assignment in THEORY_ALLOCATION,
                  "the assignment %s is not one of the theory assignments" % assignment)
            allocation = THEORY_ALLOCATION.get(assignment, ())
            theory_id = str(document.get("theoryId", ""))
            theory_path = THEORIES / ("%s.json" % theory_id)
            check(theory_path.is_file(),
                  "the theory %s is absent: %s" % (theory_id, theory_path))
            if not theory_path.is_file():
                continue
            theory = json.loads(theory_path.read_text(encoding="utf-8"))
            atoms = set(str(entry.get("id", "")) for entry in theory.get("atoms", []))
            check(bool(str(document.get("structureDigest", "")).strip()),
                  "the assignment %s records no structure digest" % assignment)
            digest = digest_of(theory_path)
            check(str(document.get("structureDigest", "")).strip() == digest,
                  "the assignment %s records the structure digest %r, and the theory on disk "
                  "hashes to %r" % (assignment, document.get("structureDigest"), digest))
            expected_conditions = allocation
            prefix = "AN-HXT-%s-" % assignment
            by_slice = {}
        else:
            check(False, "the assignment %s names the unknown family %r" % (assignment, family))
            continue

        for index, case in enumerate(cases):
            case_id = str(case.get("id", ""))
            check(case_id.startswith(prefix),
                  "the case id %s does not carry the family and the assignment" % case_id)
            check(case_id not in seen_ids, "the case id %s is used twice" % case_id)
            seen_ids.add(case_id)
            condition = str(case.get("condition", ""))
            allowed = THEORY_CONDITIONS if family == "theory" else DOCUMENT_CONDITIONS
            check(condition in allowed,
                  "the case %s carries the condition %r, which is not one of the allowed ones"
                  % (case_id, condition))
            if index < len(expected_conditions):
                check(condition == expected_conditions[index],
                      "the case %s carries the condition %r, and the assignment gives %r"
                      % (case_id, condition, expected_conditions[index]))
            slice_name = str(case.get("slice", ""))
            check(slice_name in ("PROPOSAL", "VALIDATION", "EVALUATION"),
                  "the case %s carries the slice %r" % (case_id, slice_name))
            check(case.get("level") in LEVELS,
                  "the case %s carries the level %r" % (case_id, case.get("level")))
            question = str(case.get("question", "")).strip()
            check(len(question.split()) >= 5,
                  "the question of %s is too short to be a natural question" % case_id)
            check(question not in seen_questions,
                  "the question %r is used twice" % question)
            seen_questions.add(question)
            check(bool(str(case.get("note", "")).strip()),
                  "the case %s carries no note" % case_id)

            if family == "document":
                dispositions = case.get("allowedDispositions", [])
                check(isinstance(dispositions, list) and len(dispositions) >= 1,
                      "the case %s names no allowed disposition" % case_id)
                for disposition in dispositions if isinstance(dispositions, list) else []:
                    check(disposition in DISPOSITIONS,
                          "the case %s names the unknown disposition %r" % (case_id, disposition))
                necessary = case.get("necessaryEvidence", [])
                check(isinstance(necessary, list) and len(necessary) >= 1,
                      "the case %s names no necessary evidence" % case_id)
                check(case.get("answerable") is not False
                      or condition in ("MISSING_PREREQUISITE", "UNANSWERABLE"),
                      "the case %s is not answerable but its condition is %s" % (case_id, condition))

                def verify_evidence(entries, label):
                    if not isinstance(entries, list):
                        check(False, "the %s of %s is not a list" % (label, case_id))
                        return
                    for entry in entries:
                        if not isinstance(entry, dict):
                            check(False, "an entry of the %s of %s is not an object"
                                  % (label, case_id))
                            continue
                        name = str(entry.get("corpusFile", ""))
                        proposition = str(entry.get("proposition", ""))
                        check(name in {f.name for f in corpus_directory.glob("*.md")},
                              "the %s of %s names the corpus file %r, which the domain does not "
                              "have" % (label, case_id, name))
                        check(proposition in corpus,
                              "the %s of %s is not a verbatim sentence of %s"
                              % (label, case_id, name))
                        if proposition in corpus:
                            check(corpus[proposition] == name,
                                  "the %s of %s names %s but that sentence is a sentence of %s"
                                  % (label, case_id, name, corpus[proposition]))

                verify_evidence(necessary, "necessary evidence")
                for alternative in case.get("alternativeSufficientSets", []) or []:
                    verify_evidence(alternative, "alternative sufficient set")

                incidental = case.get("incidentalEvidence", []) or []
                retracted = case.get("retractedEvidence", []) or []
                if condition == "INCIDENTAL_DEPENDENCY":
                    check(len(incidental) >= 1,
                          "the case %s is an INCIDENTAL_DEPENDENCY case and names no incidental "
                          "sentence" % case_id)
                    verify_evidence(incidental, "incidental evidence")
                else:
                    check(len(incidental) == 0,
                          "the case %s names incidental evidence but its condition is %s"
                          % (case_id, condition))
                if condition == "RETRACTED_PREREQUISITE":
                    check(len(retracted) >= 1,
                          "the case %s is a RETRACTED_PREREQUISITE case and names no retracted "
                          "sentence" % case_id)
                    verify_evidence(retracted, "retracted evidence")
                else:
                    check(len(retracted) == 0,
                          "the case %s names retracted evidence but its condition is %s"
                          % (case_id, condition))

                for entry in necessary if isinstance(necessary, list) else []:
                    if isinstance(entry, dict):
                        key = (str(entry.get("corpusFile", "")),
                               str(entry.get("proposition", "")))
                        by_slice.setdefault(slice_name, set()).add(key)
            else:
                goal = str(case.get("goal", ""))
                check(goal in atoms,
                      "the case %s names the goal %r, which the theory does not have"
                      % (case_id, goal))
                scope = case.get("scope", [])
                check(isinstance(scope, list) and len(scope) >= 1,
                      "the case %s names no scope" % case_id)
                for atom in scope if isinstance(scope, list) else []:
                    check(atom in atoms,
                          "the scope of %s names the unknown atom %r" % (case_id, atom))
                necessary = case.get("necessaryEvidence", [])
                check(isinstance(necessary, list) and len(necessary) >= 1,
                      "the case %s names no necessary evidence" % case_id)
                for atom in necessary if isinstance(necessary, list) else []:
                    check(atom in atoms,
                          "the necessary evidence of %s names the unknown atom %r"
                          % (case_id, atom))
                expected = str(case.get("expected", ""))
                check(expected in THEORY_CONDITIONS,
                      "the case %s names the unknown expectation %r" % (case_id, expected))
                if goal in atoms and isinstance(scope, list):
                    derived = derive_outcome(theory, goal, scope)
                    check(expected == derived,
                          "the case %s expects %r, and the theory and the scope are in %r"
                          % (case_id, expected, derived))
                for atom in necessary if isinstance(necessary, list) else []:
                    by_slice.setdefault(slice_name, set()).add(atom)

        # NO NECESSARY SENTENCE CROSSES A SLICE INSIDE THE ASSIGNMENT.
        for left in by_slice:
            for right in by_slice:
                if left == right:
                    continue
                shared = by_slice[left] & by_slice[right]
                check(not shared,
                      "a necessary sentence crosses the slices %s and %s of %s: %s"
                      % (left, right, assignment, sorted(shared)))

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
