#!/usr/bin/env python3
"""CRJ-01 / ANSWER-NECESSITY — the case checker.

The checker verifies the SHAPE of an independent case author's deliverable: the file, the cases,
the slices, the conditions, and — the part that matters most — that every proposition the author
names is **byte-identical** to a sentence of the corpus file it names.

The checker cannot tell whether a necessary set is really minimal, whether an incidental sentence
is really incidental, or whether a contradiction really is a contradiction. Those are the
author's judgement, and the `note` field is where the author shows it.

The checker never edits the author's file.

Usage:
    python3 scripts/answer-case-check.py <assignment-file> [...]
"""

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
CORPUS = ROOT / "matrix-core/src/test/resources/crj01-answer"

CONDITIONS = (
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
DISPOSITIONS = ("ANSWERED", "QUALIFIED", "ABSTAINED")
LEVELS = ("INTRODUCTORY", "INTERMEDIATE")

FAILURES = []
CHECKS = 0


def check(condition: bool, message: str) -> None:
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def sentences_of(path: pathlib.Path):
    text = path.read_text(encoding="utf-8")
    result = []
    for block in re.split(r"\n\s*\n", text):
        trimmed = block.strip()
        if not trimmed or trimmed.startswith("#"):
            continue
        result.append(trimmed)
    return result


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: answer-case-check.py <assignment-file> [...]", file=sys.stderr)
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
        domain = str(document.get("domain", ""))
        independence = str(document.get("independence", ""))
        check(bool(independence.strip()),
              "the assignment %s records no independence statement" % assignment)
        check("contract" in independence or "this contract" in independence,
              "the assignment %s does not record that its author read the case contract"
              % assignment)
        check("implementation" in independence,
              "the assignment %s does not record that its author read no implementation"
              % assignment)
        check("corpus" in independence,
              "the assignment %s does not record that its author read the corpus" % assignment)

        corpus_directory = CORPUS / domain
        check(corpus_directory.is_dir(),
              "the corpus of the domain %s is absent" % domain)
        if not corpus_directory.is_dir():
            continue
        corpus = {}
        for document_file in sorted(corpus_directory.glob("*.md")):
            for sentence in sentences_of(document_file):
                corpus[sentence] = document_file.name
        check(len(corpus) > 0, "the corpus of the domain %s holds no sentence" % domain)

        cases = document.get("cases", [])
        expected_cases = 2 if assignment in ("B7", "B9") else (
            6 if assignment in ("B3", "B4", "B8") else 4)
        check(len(cases) == expected_cases,
              "the assignment %s carries %d cases, not %d"
              % (assignment, len(cases), expected_cases))

        slices = [str(case.get("slice", "")) for case in cases]
        if assignment in ("B3", "B4", "B7", "B8", "B9"):
            check(slices.count("VALIDATION") == len(cases),
                  "the follow-up assignment %s is not all VALIDATION cases" % assignment)
        elif assignment in ("B5", "B6"):
            check(slices.count("EVALUATION") == 4,
                  "the third-round assignment %s is not four EVALUATION cases" % assignment)
        else:
            check(slices.count("PROPOSAL") == 1 and slices.count("VALIDATION") == 1
                  and slices.count("EVALUATION") == 2,
                  "the assignment %s does not split 1 PROPOSAL / 1 VALIDATION / 2 EVALUATION: %s"
                  % (assignment, slices))

        by_slice = {}
        for case in cases:
            case_id = str(case.get("id", ""))
            check(case_id.startswith("AN-%s-%s-" % (domain.upper(), assignment)),
                  "the case id %s does not carry the domain and the assignment" % case_id)
            check(case_id not in seen_ids, "the case id %s is used twice" % case_id)
            seen_ids.add(case_id)
            check(case.get("domain") == domain,
                  "the case %s names the domain %r, not %r" % (case_id, case.get("domain"),
                                                               domain))
            condition = str(case.get("condition", ""))
            check(condition in CONDITIONS,
                  "the case %s carries the condition %r, which is not one of the eleven"
                  % (case_id, condition))
            check(case.get("slice") in ("PROPOSAL", "VALIDATION", "EVALUATION"),
                  "the case %s carries the slice %r" % (case_id, case.get("slice")))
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
                        check(False, "an entry of the %s of %s is not an object" % (label, case_id))
                        continue
                    name = str(entry.get("corpusFile", ""))
                    proposition = str(entry.get("proposition", ""))
                    check(name in {f.name for f in corpus_directory.glob("*.md")},
                          "the %s of %s names the corpus file %r, which the domain does not have"
                          % (label, case_id, name))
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
                    key = (str(entry.get("corpusFile", "")), str(entry.get("proposition", "")))
                    by_slice.setdefault(str(case.get("slice")), set()).add(key)

        # NO NECESSARY SENTENCE CROSSES A SLICE INSIDE THE ASSIGNMENT.
        slices_seen = list(by_slice)
        for left in slices_seen:
            for right in slices_seen:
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
