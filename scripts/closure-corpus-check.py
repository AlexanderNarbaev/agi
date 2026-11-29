#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the corpus checker for the RICH document structure.

The checker verifies the SHAPE of an independent structure author's deliverable: the documents,
the sentences, the structure file, and the RICHNESS requirements of
`docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-STRUCTURE-CONTRACT.md` §4.3.

It cannot tell whether a rule is true of the subject or whether an incidental sentence is
genuinely incidental — those are the author's judgement, and the `why`/`notes` fields are where
the author shows it.

The checker never edits the author's files.

Usage:
    python3 scripts/closure-corpus-check.py <domain>
"""

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
CORPUS = ROOT / "matrix-core/src/test/resources/crj01-answer"

SENTENCES_PER_DOCUMENT = 8
DOCUMENTS_PER_DOMAIN = 4
RULES_PER_DOMAIN = 6
MIN_DISTINCT_SENTENCES = 12
MAX_DISTINCT_SENTENCES = 15
MIN_INCIDENTAL = 6

# THE VERBS THE ACQUISITION PATH RECOGNISES AS ASSERTING — the same list, and the same reason,
# as the prior milestone's checker: a sentence that carries none of them does not declare
# anything, the workspace's importer does not turn it into a claim, and the measurement would be
# blind to it. The list is repeated here so that the corpus can be checked without reading the
# implementation.
DECLARATIVE_VERBS = set(
    "is are was were be being been has have had means refer consist include require need produce "
    "generate release absorb convert transform use build happen occur form create make contain "
    "provide depend result lead cause enable allow determine control represent describe define "
    "equal become remain stay work function act react respond grow move split join bind store "
    "carry transport supply support drive feed take give show boil freeze melt dissolve "
    "evaporate condense burn reacts diffuse flow expand contract rotate recycle photosynthesise "
    "photosynthesize respire ferment crystallise crystallize oxidise oxidize reduce bond "
    "separate mix transfer emit reflect compete survive divide multiply envision believe think "
    "suggest propose argue expect account contribute manifest reveal note state publish cite "
    "discover observe measure predict estimate assume postulate infer conclude increase decrease "
    "change vary arise block cool heat lower raise separate foul scale deposit restrict "
    "circulate pressure drop rise fall improve restore remove".split())

FAILURES = []
CHECKS = 0


def declares(sentence):
    """Whether the acquisition path would turn this sentence into a claim."""
    trimmed = sentence.strip()
    if len(trimmed) < 20:
        return False
    if trimmed.endswith("?") or trimmed.endswith("!"):
        return False
    cursor = 0
    subject_at = -1
    while cursor < len(trimmed):
        space = trimmed.find(" ", cursor)
        if space < 0:
            space = len(trimmed)
        if declarative(trimmed[cursor:space].strip()):
            subject_at = cursor
            break
        cursor = space + 1
    if subject_at <= 0:
        return False
    subject = trimmed[:subject_at].strip()
    if not subject or len(subject) > 120:
        return False
    if "," in subject and subject.index(",") < subject.index(" "):
        return False
    return True


def declarative(word):
    """Whether the word is one of the asserting verbs, in the shape the extractor folds."""
    low = word.lower()
    if len(low) > 2 and low.endswith("s") and not low.endswith("ss"):
        return low[:-1] in DECLARATIVE_VERBS
    if len(low) > 3 and low.endswith("ed"):
        stem = low[:-2]
        return stem in DECLARATIVE_VERBS or (stem + "e") in DECLARATIVE_VERBS
    if len(low) > 3 and low.endswith("es"):
        stem = low[:-2]
        return stem in DECLARATIVE_VERBS or (stem + "e") in DECLARATIVE_VERBS
    return low in DECLARATIVE_VERBS


def check(condition: bool, message: str) -> None:
    global CHECKS
    CHECKS += 1
    if not condition:
        FAILURES.append(message)


def sentences_of(text: str):
    """The sentences of a corpus document: the paragraphs that are not the title.

    The paragraphs are separated by a BLANK LINE, and the separator is a PATTERN.
    """
    result = []
    for block in re.split(r"\n\s*\n", text):
        trimmed = block.strip()
        if not trimmed or trimmed.startswith("#"):
            continue
        result.append(trimmed)
    return result


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: closure-corpus-check.py <domain>", file=sys.stderr)
        return 2
    domain = sys.argv[1].strip()
    directory = CORPUS / domain
    if not directory.is_dir():
        print("RED   the domain directory is absent: %s" % directory)
        return 1

    documents = sorted(directory.glob("*.md"))
    check(len(documents) == DOCUMENTS_PER_DOMAIN,
          "the domain carries %d documents, not %d" % (len(documents), DOCUMENTS_PER_DOMAIN))

    sentences = {}
    undeclared = []
    for document in documents:
        text = document.read_text(encoding="utf-8")
        titles = re.findall(r"(?m)^#\s+\S.*$", text)
        check(len(titles) == 1,
              "the document %s carries %d titles, not one" % (document.name, len(titles)))
        own = sentences_of(text)
        check(len(own) == SENTENCES_PER_DOCUMENT,
              "the document %s carries %d sentences, not %d"
              % (document.name, len(own), SENTENCES_PER_DOCUMENT))
        for sentence in own:
            check(sentence.endswith((".", "!", "?")),
                  "the sentence %r of %s does not end like a sentence" % (sentence, document.name))
            check(len(sentence.split()) >= 5,
                  "the sentence %r of %s is too short to be self-contained" % (sentence, document.name))
            if not declares(sentence):
                undeclared.append((document.name, sentence))
        sentences[document.name] = own

    # EVERY SENTENCE MUST DECLARE SOMETHING.
    for name, sentence in undeclared:
        check(False,
              "the sentence of %s does not declare anything, so the acquisition path would not "
              "turn it into a claim: %r" % (name, sentence))

    # NO SENTENCE IS REPEATED VERBATIM INSIDE THE DOMAIN.
    seen = {}
    for name, own in sentences.items():
        for sentence in own:
            seen.setdefault(sentence, []).append(name)
    for sentence, owners in seen.items():
        check(len(owners) == 1,
              "the sentence %r is repeated in %s" % (sentence, owners))

    # THE STRUCTURE FILE.
    structure_path = directory / "structure.json"
    check(structure_path.is_file(), "the structure file is absent: %s" % structure_path)
    if not structure_path.is_file():
        print("checks: %d" % CHECKS)
        print("FAILURES: %d" % len(FAILURES))
        for failure in FAILURES:
            print("        - %s" % failure)
        return 1
    document = json.loads(structure_path.read_text(encoding="utf-8"))
    check(document.get("domain") == domain,
          "the structure file names the domain %r, not %r" % (document.get("domain"), domain))
    check(bool(str(document.get("notes", "")).strip()),
          "the structure file carries no notes")

    rules = document.get("rules", [])
    check(len(rules) == RULES_PER_DOMAIN,
          "the structure carries %d rules, not %d" % (len(rules), RULES_PER_DOMAIN))

    every_sentence = {}
    for name, own in sentences.items():
        for sentence in own:
            every_sentence.setdefault(sentence, name)

    named = set()
    conclusions = {}
    rule_ids = set()
    for rule in rules:
        rid = str(rule.get("id", ""))
        check(rid.startswith(domain), "the rule id %r does not carry the domain id" % rid)
        check(rid not in rule_ids, "the rule id %r is used twice" % rid)
        rule_ids.add(rid)
        check(rule.get("connective") == "AND",
              "the rule %s has the connective %r, not AND" % (rid, rule.get("connective")))
        check(bool(str(rule.get("why", "")).strip()),
              "the rule %s carries no 'why'" % rid)
        conclusion = rule.get("conclusion")
        check(isinstance(conclusion, str) and conclusion in every_sentence,
              "the conclusion of %s is not a verbatim sentence of the corpus" % rid)
        premises = rule.get("premises")
        check(isinstance(premises, list) and len(premises) >= 1,
              "the rule %s has no premise" % rid)
        check(isinstance(premises, list) and len(premises) <= 3,
              "the rule %s has more than three premises" % rid)
        if isinstance(premises, list):
            for premise in premises:
                check(isinstance(premise, str) and premise in every_sentence,
                      "a premise of %s is not a verbatim sentence of the corpus" % rid)
                check(premise != conclusion,
                      "the rule %s uses its conclusion as its own premise" % rid)
                if isinstance(premise, str):
                    named.add(premise)
            if isinstance(conclusion, str):
                named.add(conclusion)
                conclusions.setdefault(conclusion, []).append(rid)

    check(MIN_DISTINCT_SENTENCES <= len(named) <= MAX_DISTINCT_SENTENCES,
          "the rules name %d distinct sentences, outside the required band %d..%d"
          % (len(named), MIN_DISTINCT_SENTENCES, MAX_DISTINCT_SENTENCES))

    # THE SHAPES OF CONTRACT SECTION 4.3.
    one_premise = [r for r in rules if isinstance(r.get("premises"), list)
                   and len(r["premises"]) == 1]
    check(len(one_premise) >= 1, "no rule has a single premise")
    three_premise = [r for r in rules if isinstance(r.get("premises"), list)
                     and len(r["premises"]) == 3]
    check(len(three_premise) >= 1, "no rule has three premises")
    shared = [c for c, owners in conclusions.items() if len(owners) >= 2]
    check(len(shared) >= 1,
          "no conclusion is reached by two different rules, so there is no alternative route")

    # A CHAIN THAT IS AT LEAST TWO DEEP: a conclusion that is another rule's premise, and that
    # rule's conclusion is in turn another rule's premise.
    depth = {}
    for rule in rules:
        conclusion = rule.get("conclusion")
        premises = rule.get("premises")
        if not isinstance(conclusion, str) or not isinstance(premises, list):
            continue
        for premise in premises:
            if premise in conclusions:
                depth[conclusion] = max(depth.get(conclusion, 0), depth.get(premise, 0) + 1)
    check(max(depth.values()) >= 2 if depth else False,
          "no chain of rules that is two deep, so the structure is flat")

    # THE INCIDENTAL SENTENCES — the sentences no rule rests on.
    incidental = [s for s in every_sentence if s not in named]
    check(len(incidental) >= MIN_INCIDENTAL,
          "the corpus carries %d sentences that no rule rests on, fewer than the required %d"
          % (len(incidental), MIN_INCIDENTAL))

    print("checks: %d" % CHECKS)
    if FAILURES:
        print("FAILURES: %d" % len(FAILURES))
        for failure in FAILURES:
            print("        - %s" % failure)
        return 1
    print("failures: 0")
    print("documents: %d, rules: %d, distinct sentences named by the rules: %d, incidental: %d"
          % (len(documents), len(rules), len(named), len(incidental)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
