# CRJ-01 / INFORMATION-GUIDED ACQUISITION — the CORPUS CONTRACT

**Status:** **CONTRACT — issued to an independent corpus author.** **Date:** 2026-11-30
**Wave:** CRJ-01 / INFORMATION-GUIDED ACQUISITION (`docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md`)
**Who may read this:** the corpus author, the coordinator, and the later case authors. **The
corpus author reads this contract and NOTHING else in the repository except the two sample
corpora named in §2.**

---

## 1. What you are asked to write

**One new synthetic corpus domain** for the corpus family: **four documents** and **one
structure file**, in the shape the existing `crj01-answer` domains have.

You are authoring **material**, not code. You write **no** Java, **no** test, **no**
preregistration, **no** case, and you change **no** file outside the paths in §6.

## 2. What you may read — and what you may not

**You may read, and only these:**

1. **this contract**;
2. `matrix-core/src/test/resources/crj01-answer/hpx/hpx-b-fouling.md` — **one** sample document,
   read for the **shape** of a document (heading + eight one-sentence paragraphs);
3. `matrix-core/src/test/resources/crj01-answer/hpx/structure.json` — **one** sample structure,
   read for the **shape** of a structure (the `rules` array and its five fields);
4. `matrix-core/src/test/resources/crj01-answer/aqc/structure.json` — **one** further sample,
   read for the **shape** of a second domain's structure (its `notes` field and its rule set).

**You may NOT read, and you must not open:** any file under `matrix-core/src/main/java`, any
file under `matrix-core/src/test/java`, any document under `docs-v2/governance`, any document
under `docs-v2/research`, any `CRJ-01-*` document other than this contract, any file under
`docs-v2/engineering/evidence`, any file under `wal/`, any file under `.git/`, the other two
domains' documents (`aqc`, `rsg`), and any file another author wrote.

**You must state in your attestation** (`§7`) exactly which files you opened. If you opened
something you were not allowed to open, say so plainly — an attestation that hides it is worth
less than no attestation.

## 3. The subject you write about

**A grid-scale battery energy storage installation** — the cells, the thermal management, the
state-of-charge estimation and the protection system of a stationary lithium iron phosphate
installation that is connected to a distribution network.

**Everything you write must be TRUE of that subject** and must be **checkable by an engineer**:
the accounts you declare competing must be accounts an expert would recognise as two readings of
the same fact, and the one you declare true must really be the one an expert would endorse.
**Do not write a fiction.** A fictional corpus would measure the extraction, not the reasoning.

**The subject must not overlap** with the three existing domains (`hpx` — a plate heat
exchanger in a district heating substation; `aqc` — a reef aquarium; `rsg` — a residential
photovoltaic array). If a sentence you have written could be read as a sentence of one of those
domains, rewrite it.

## 4. The exact shape of the four documents

**For each of the four documents:**

- the file name is `<domain>-<letter>-<subject>.md`, where `<domain>` is **`ess`**, `<letter>` is
  `a`, `b`, `c` or `d`, and `<subject>` is a short lower-case hyphenated name of the aspect;
- the first line is a single `# ` heading naming the aspect in one line;
- then **exactly eight paragraphs**, separated by one blank line;
- **each paragraph is exactly one sentence**, and each sentence is a **complete, declarative
  sentence** that stands on its own without the other paragraphs;
- the file ends with a newline; there is no trailing blank line, no bullet list, no code fence,
  no table and no second heading.

**The four aspects**, one per document, in this order:

| the file | the aspect |
|---|---|
| `ess-a-cells.md` | what the cells are and how their usable capacity changes with time and use |
| `ess-b-thermal.md` | the coolant loop, the pack temperature and the limits the temperature puts on the installation |
| `ess-c-estimation.md` | how the state of charge and the state of health are estimated, and where the estimate's error comes from |
| `ess-d-protection.md` | the protection system, the insulation monitoring and the fire suppression |

## 5. The structure file — `ess/structure.json`

**The exact JSON shape** (the keys are these names, in this order; the array elements have
these five fields, in this order):

```json
{
  "domain": "ess",
  "notes": "<one prose paragraph saying what the structure covers, which pairs are superseding, which are conflicting, which sentence of a conflicting pair is the true one, and that no file listed as out of bounds was opened>",
  "rules": [
    {
      "id": "ess-rule-1",
      "name": "<a short noun phrase naming the rule>",
      "connective": "AND",
      "conclusion": "<a sentence, copied VERBATIM from one of the four documents>",
      "premises": ["<a sentence, copied VERBATIM from one of the four documents>"],
      "why": "<the explanation, in prose, of why the conclusion follows from the premises>"
    }
  ]
}
```

**The rules must satisfy all of the following:**

| # | the requirement | how it is checked |
|---|---|---|
| **R1** | at least **six** rules | the rule array's length |
| **R2** | every `conclusion` and every premise is **byte-identical** to a sentence of one of the four documents | exact string comparison |
| **R3** | at least one rule's premise is **another rule's conclusion** (a chain of depth two) | the premise set of one rule intersects the conclusion set of another |
| **R4** | at least one **pair of competing accounts**: two rules with the **same** conclusion and **different** premise sets, and **both** of them true | two rules, identical `conclusion`, disjoint premises, and the `notes` says both are true |
| **R5** | at least one **conflicting pair**: two sentences in the **same** document, about the **same** specific subject, one of which **denies** what the other **asserts**, and **exactly one** of which is true | the two sentences, and the `notes` names the true one |
| **R6** | at least one **superseding pair**: two sentences about the **same** specific thing, one of which **supersedes** the other, in the **same** document | the two sentences, and the `notes` names the superseding one |
| **R7** | at least **twelve** of the thirty-two sentences are named by a rule; the rest are **incidental** | the sentences the rules name |
| **R8** | the sentences of each document are **not** interchangeable: a document's sentences must be about its own aspect and not about another's | read |

## 6. The four LINEAGE GROUPS — where you write them

**This is the part the case authors will build on, and it is the part that makes the four DEV
partitions disjoint.**

**Divide the thirty-two sentences into exactly four groups of exactly eight sentences, one
group per partition.** The groups are written into a **separate** file,
`ess/lineages.json`, in this shape:

```json
{
  "domain": "ess",
  "groups": [
    {
      "partition": "LEARNING",
      "aspect": "<the one subject aspect this group is about, in a short noun phrase>",
      "sentences": ["<the eight sentences, copied VERBATIM from the four documents>"]
    },
    { "partition": "REVISION", "aspect": "…", "sentences": ["…"] },
    { "partition": "VALIDATION", "aspect": "…", "sentences": ["…"] },
    { "partition": "EVALUATION", "aspect": "…", "sentences": ["…"] }
  ]
}
```

**The rules the grouping must satisfy:**

| # | the rule |
|---|---|
| **G1** | every one of the thirty-two sentences occurs in **exactly one** group |
| **G2** | each group is about **one** subject aspect, and the four aspects are **four different** subject aspects of the installation |
| **G3** | a question whose answer stands on a group's sentences alone is **answerable** from that group, and the same question is **not** answerable from another group's sentences alone |
| **G4** | no group's sentences **name a shared conclusion** with another group's — that is, the derivations the groups support do not overlap |
| **G5** | the **conflicting pair** and the **superseding pair** live in the **same** group, because a group that holds both sides of a conflict is what makes the group's accounts competing |
| **G6** | each group contains at least **one** sentence that a rule names, and at least **one** sentence that **no** rule names (an incidental one) |
| **G7** | the sentences of the **REVISION** group include the **discriminating** sentence — the one that decides between the two competing accounts of the group's contested fact |

**G3 and G4 are the disjointness the wave's falsifier F13 checks.** They are stated here so that
the case authors are not asked for something the corpus cannot support.

## 7. What you deliver, and where

**Four files, and nothing else:**

| the path | what it is |
|---|---|
| `matrix-core/src/test/resources/crj01-iga/ess/ess-a-cells.md` | the first document |
| `matrix-core/src/test/resources/crj01-iga/ess/ess-b-thermal.md` | the second document |
| `matrix-core/src/test/resources/crj01-iga/ess/ess-c-estimation.md` | the third document |
| `matrix-core/src/test/resources/crj01-iga/ess/ess-d-protection.md` | the fourth document |
| `matrix-core/src/test/resources/crj01-iga/ess/structure.json` | the structure |
| `matrix-core/src/test/resources/crj01-iga/ess/lineages.json` | the four lineage groups |

**And one attestation file:**

| the path | what it is |
|---|---|
| `matrix-core/src/test/resources/crj01-iga/ess/AUTHOR-ATTESTATION.json` | your attestation |

**The attestation's exact shape:**

```json
{
  "author": "<your role and name>",
  "assignment": "CRJ-01-IGA-CORPUS",
  "contract": "docs-v2/engineering/CRJ-01-IGA-CORPUS-CONTRACT.md",
  "filesRead": ["<every path you opened, one per line>"],
  "filesWritten": ["<every path you wrote>"],
  "independence": "<prose: what you did NOT read, and what you did not write>",
  "structureDigest": "<the sha256 of your own structure.json, computed with sha256sum>",
  "corpusDigests": {
    "ess-a-cells.md": "<sha256>",
    "ess-b-thermal.md": "<sha256>",
    "ess-c-estimation.md": "<sha256>",
    "ess-d-protection.md": "<sha256>"
  },
  "conflictingPair": {
    "trueSentence": "<the sentence of the conflicting pair that is true>",
    "falseSentence": "<the other one>",
    "document": "ess-?.md"
  },
  "supersedingPair": {
    "superseding": "<the superseding sentence>",
    "superseded": "<the superseded one>",
    "document": "ess-?.md"
  },
  "competingAccounts": {
    "conclusion": "<the conclusion both accounts reach>",
    "accountOne": "<the premises of the first account>",
    "accountTwo": "<the premises of the second account>"
  },
  "notes": "<prose: anything a reader would need to check your work>"
}
```

**The digests must be the digests of the bytes you actually wrote** — recompute them after your
last edit, not before.

## 8. The acceptance checks you must run before you finish

Run these and paste their output into your closing message:

```
# the four documents have the required shape
for f in matrix-core/src/test/resources/crj01-iga/ess/*.md; do
  echo "$f: $(grep -c '^[^#]' "$f") sentences, $(grep -c '^#' "$f") heading(s)"
done

# every rule sentence is byte-identical to a corpus sentence
python3 - <<'PY'
import json, glob, re
root = "matrix-core/src/test/resources/crj01-iga/ess"
sentences = set()
for path in glob.glob(root + "/*.md"):
    text = open(path, encoding="utf-8").read()
    for para in text.split("\n\n"):
        para = para.strip()
        if para and not para.startswith("#"):
            sentences.add(para)
structure = json.load(open(root + "/structure.json", encoding="utf-8"))
missing = []
for rule in structure["rules"]:
    if rule["conclusion"] not in sentences:
        missing.append(rule["id"] + ":conclusion")
    for premise in rule["premises"]:
        if premise not in sentences:
            missing.append(rule["id"] + ":premise")
print("rules:", len(structure["rules"]), "corpus sentences:", len(sentences),
      "missing:", missing)
PY

# the lineage groups partition the thirty-two sentences exactly
python3 - <<'PY'
import json, glob
root = "matrix-core/src/test/resources/crj01-iga/ess"
sentences = []
for path in sorted(glob.glob(root + "/*.md")):
    text = open(path, encoding="utf-8").read()
    for para in text.split("\n\n"):
        para = para.strip()
        if para and not para.startswith("#"):
            sentences.append(para)
groups = json.load(open(root + "/lineages.json", encoding="utf-8"))["groups"]
seen = [s for g in groups for s in g["sentences"]]
print("corpus:", len(sentences), "grouped:", len(seen),
      "unique:", len(set(seen)), "covers all:", set(seen) == set(sentences),
      "group sizes:", [len(g["sentences"]) for g in groups])
PY
```

**The third check must print `grouped: 32 unique: 32 covers all: True group sizes: [8, 8, 8, 8]`.**

## 9. What you may NOT do

- **No git command of any kind.** No commit, no branch, no add, no status that writes anything.
- **No Java, no test, no script** outside the six files of §7.
- **No edit** to any file outside `matrix-core/src/test/resources/crj01-iga/ess/`.
- **No network access** and no package installation.
- **No reading** of the forbidden list in §2.
- **No question, no case, no gold answer** — the cases are another author's work.

## 10. Your output contract

Your closing message must contain, in this order:

1. the **six paths** you wrote and their **sha256** digests;
2. the **thirty-two sentences** of the corpus, grouped by document, so a reader can see them
   without opening the files;
3. the **rules** of the structure, each with its id, its conclusion and its premises;
4. the **four lineage groups**, each with its partition, its aspect and the eight sentences'
   first eight words;
5. the **conflicting pair**, the **superseding pair** and the **competing accounts**, each named
   explicitly;
6. the **output of the three acceptance checks** of §8, verbatim;
7. the **attestation** as a JSON object.

**If you could not satisfy a requirement, say which one and why.** A requirement you could not
meet and reported is worth more than a requirement you met by weakening it silently.
