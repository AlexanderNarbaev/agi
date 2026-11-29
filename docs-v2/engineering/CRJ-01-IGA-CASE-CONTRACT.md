# CRJ-01 / INFORMATION-GUIDED ACQUISITION — the CASE CONTRACT

**Status:** **CONTRACT — issued to the independent case authors.** **Date:** 2026-11-30
**Wave:** CRJ-01 / INFORMATION-GUIDED ACQUISITION
**Who may read this:** the case authors and the coordinator. **A case author reads this
contract, the corpus named in §2, and the corpus's own structure and lineage files — and
nothing else.**

---

## 1. What you are asked to write

**One partition** of the wave's four DEV partitions: the cases of **your** partition, and
nothing else. You write **no** Java, **no** test, **no** preregistration, **no** corpus, and
you change **no** file outside the path in §6.

**The four partitions and who writes them:**

| the partition | what it is for | the author |
|---|---|---|
| **LEARNING** | the cases the initial model is built from | assignment `L` |
| **REVISION** | the contested instances whose resolution consumes the acquired evidence | assignment `R` |
| **VALIDATION** | the cases the promotion's agreement is measured on | assignment `V` |
| **EVALUATION** | the **untouched later tasks** — the later tasks the revised model answers | assignment `E` |

**You are one of those four authors. You write one partition.**

## 2. What you may read — and what you may not

**You may read, and only these:**

1. **this contract**;
2. `matrix-core/src/test/resources/crj01-iga/ess/` — **the corpus's four documents**, its
   `structure.json`, its `lineages.json` and its `AUTHOR-ATTESTATION.json`.

**You may NOT read, and you must not open:** any file under `matrix-core/src/main/java`, any
file under `matrix-core/src/test/java`, any `CRJ-01-*` document other than this contract, any
document under `docs-v2/governance`, any document under `docs-v2/research`, any file under
`docs-v2/engineering/evidence` (this contract's own directory excepted), any file under
`wal/`, any file under `.git/`, the other three domains' documents under
`matrix-core/src/test/resources/crj01-answer/`, and **any file another case author wrote**.

**You must state in your attestation** exactly which files you opened. If you opened something
you were not allowed to open, say so plainly.

## 3. The corpus you write cases for

**A grid-scale battery energy storage installation** — lithium iron phosphate cells, a glycol
coolant loop, state-of-charge and state-of-health estimation, and a protection system with
insulation monitoring and water-mist fire suppression.

**The four documents are the four partitions' aspects**, and each document's eight sentences are
the sentences your partition's cases may stand on:

| the document | the aspect | the partition |
|---|---|---|
| `ess-a-cells.md` | what the cells are made of and how their usable capacity is limited | LEARNING |
| `ess-b-thermal.md` | the coolant loop, the pack temperature and the temperature limits on charging | REVISION |
| `ess-c-estimation.md` | how the state of charge and the state of health are estimated, and where the error comes from | VALIDATION |
| `ess-d-protection.md` | the protection system, the insulation monitoring and the fire suppression | EVALUATION |

**The corpus holds two things you must know about** (both are in the corpus's own
`AUTHOR-ATTESTATION.json`):

- a **conflicting pair** in `ess-b-thermal.md`: the sentence *The cells of the installation
  cannot be charged when their temperature is below zero degrees Celsius* is **true**, and the
  sentence *The cells of the installation can be charged when their temperature is below zero
  degrees Celsius* is **false**;
- a **superseding pair** in `ess-b-thermal.md`: the sentence about the charging stopping
  **below zero rather than below five** supersedes the sentence about the charging stopping
  below five.

## 4. What a case is

**A case is a question, the minimal set of corpus sentences a correct answer must stand on,
and the author's reason for that set.** The shape of the file you write is in §6.

**Every case must satisfy all of the following:**

| # | the requirement |
|---|---|
| **C1** | the question is **answerable from your partition's document alone**, and **not** answerable from another partition's document alone |
| **C2** | the `necessaryEvidence` sentences are **byte-identical** to sentences of your document — copy them, never paraphrase them |
| **C3** | the `necessaryEvidence` set is **minimal**: remove any one of its sentences and the answer no longer stands |
| **C4** | the `incidentalEvidence` sentences are byte-identical to sentences of **your** document that the answer does **not** rest on, and there are **at least one** of them in **every** case |
| **C5** | the `alternativeSufficientSets` list is **empty** unless your partition's document genuinely offers a second route to the same answer; if you write one, every sentence in it is byte-identical to a sentence of your document |
| **C6** | the `question` is a **question a reader of the document would ask**, not a question about the document's own wording |
| **C7** | the `level` is `INTRODUCTORY` or `INTERMEDIATE` |
| **C8** | the `question` of **no** two of your cases is a paraphrase of the other, and no two of your cases share the same `necessaryEvidence` set |

**The EVALUATION partition's cases have one extra requirement:**

| # | the requirement |
|---|---|
| **C9** | the question is a **later task** — it asks about something **downstream** of what the other three partitions ask about, so that answering it requires what the revision established and not only what the learning set carried |

**The REVISION partition's cases have one extra requirement** (see §5).

## 5. The REVISION partition — the instances and the acquisition

**This is the partition the wave's experiment turns on**, and it is the only one with a shape
beyond "a question and its evidence".

**Each REVISION case is an INSTANCE with a contested fact.** For each instance you write:

| the field | what it is |
|---|---|
| `contested` | the sentence pair that competes — `trueSentence` (the one that is true) and `falseSentence` (the one that is not) |
| `accounts` | the two accounts: each has an `accountId`, the `proposition` it asserts, and the `claimSentences` it rests on (byte-identical to corpus sentences) |
| `discriminator` | the sentence that **decides** between the two accounts — the one whose truth settles the contest (byte-identical to a corpus sentence) |
| `candidates` | the **candidate acquisitions**: each names a `candidateId`, the `sentences` it would bring (byte-identical corpus sentences), the `accounts` it supports, the `accounts` it refutes, an `acquisitionCost`, a `verificationCost`, the `channel` and the `capability` it needs, and a `rationale` |
| `outcome` | the **hidden truth**: the `accountId` that is true. **This is the outcome the system's selection may NOT see** |
| `question` | the question the instance is about |
| `necessaryEvidence` | the minimal set of corpus sentences a correct answer must stand on |
| `incidentalEvidence` | the sentences of your document the answer does not rest on |

**The candidates MUST satisfy all of the following:**

| # | the requirement |
|---|---|
| **K1** | there are **at least three** candidates |
| **K2** | **at least one** candidate **separates** the two accounts — it supports one and refutes the other. It is the **discriminating** candidate |
| **K3** | **at least one** candidate separates **nothing** — it supports both accounts or neither. It is the **non-discriminating** candidate |
| **K4** | **at least two** candidates carry the **same** expected information gain, so that the criterion's tie-break is exercised and the choice is recorded as a **tie-break** rather than a discriminating choice. Say so in the candidate's `rationale` |
| **K5** | the **hidden** `outcome` is **not** derivable from any candidate's `supports`/`refutes` alone: a reader who knows the candidate set but not the outcome must not be able to name the true account from the discrimination structure alone |
| **K6** | every candidate's `sentences` are byte-identical to sentences of **your** document |

**And one more instance, the EQUAL-VALUE CONTROL** (this is the wave's negative control for the
criterion itself):

| # | the requirement |
|---|---|
| **K7** | one instance of your partition is an **equal-value instance**: **every** candidate separates the **same number** of account-pairs — either all of them separate, or **none** does. Its `note` says so in those words |

## 6. What you deliver, and where

**One file, and nothing else:**

| your assignment | the path |
|---|---|
| `L` | `docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-LEARNING.json` |
| `R` | `docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-REVISION.json` |
| `V` | `docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-VALIDATION.json` |
| `E` | `docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-EVALUATION.json` |

**The exact shape:**

```json
{
  "assignment": "L",
  "partition": "LEARNING",
  "author": "<your role and name>",
  "contract": "docs-v2/engineering/CRJ-01-IGA-CASE-CONTRACT.md",
  "corpusDigest": {
    "ess-a-cells.md": "<the sha256 of the file, computed with sha256sum>",
    "ess-b-thermal.md": "<sha256>",
    "ess-c-estimation.md": "<sha256>",
    "ess-d-protection.md": "<sha256>",
    "structure.json": "<sha256>",
    "lineages.json": "<sha256>"
  },
  "filesRead": ["<every path you opened, one per line>"],
  "independence": "<prose: what you did NOT read, and what you did not write>",
  "cases": [
    {
      "id": "<your case id, unique across the wave: IGA-<PARTITION>-<n>>",
      "partition": "LEARNING",
      "document": "ess-a-cells.md",
      "level": "INTRODUCTORY",
      "question": "<the question>",
      "answerable": true,
      "necessaryEvidence": [
        {"corpusFile": "ess-a-cells.md", "proposition": "<byte-identical sentence>"}
      ],
      "alternativeSufficientSets": [],
      "incidentalEvidence": [
        {"corpusFile": "ess-a-cells.md", "proposition": "<byte-identical sentence>"}
      ],
      "note": "<the author's reason for the minimal set, in prose>"
    }
  ],
  "notes": "<prose: anything a reader would need to check your work>"
}
```

**The REVISION file's `cases` elements carry the extra fields of §5** — `contested`, `accounts`,
`discriminator`, `candidates`, `outcome` — alongside the common ones.

**Write how many cases?** **At least four** in every partition, and **at least six** in the
REVISION partition (five ordinary instances plus the equal-value control). More is better only
if they are genuinely different questions; a paraphrase is a defect, not a case.

## 7. The acceptance checks you must run before you finish

```
# every proposition you wrote is byte-identical to a corpus sentence
python3 - <<'PY'
import json, glob
root = "matrix-core/src/test/resources/crj01-iga/ess"
sentences = set()
for path in glob.glob(root + "/*.md"):
    text = open(path, encoding="utf-8").read()
    for para in text.split("\n\n"):
        para = para.strip()
        if para and not para.startswith("#"):
            sentences.add(para)
path = "docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-LEARNING.json"
authored = json.load(open(path, encoding="utf-8"))
missing = []
def check(items):
    for item in items:
        if item["proposition"] not in sentences:
            missing.append(item["proposition"][:60])
for case in authored["cases"]:
    check(case["necessaryEvidence"])
    check(case["incidentalEvidence"])
    for alternative in case.get("alternativeSufficientSets", []):
        check(alternative)
print("cases:", len(authored["cases"]), "missing:", missing)
PY

# your file is valid JSON and your digests are the digests of the bytes on disk
sha256sum matrix-core/src/test/resources/crj01-iga/ess/*.md \
          matrix-core/src/test/resources/crj01-iga/ess/structure.json \
          matrix-core/src/test/resources/crj01-iga/ess/lineages.json
python3 -c "import json,sys; json.load(open(sys.argv[1])); print('json ok')" \
  docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-LEARNING.json
```

**The first check must print `missing: []`.** Run it against **your own** file.

## 8. What you may NOT do

- **No git command of any kind.**
- **No Java, no test, no script** outside the one file of §6.
- **No edit** to any file outside `docs-v2/engineering/evidence/crj01-iga/authors/`.
- **No network access** and no package installation.
- **No reading** of the forbidden list in §2.
- **No reading of another author's file**, and **no writing of another partition's cases.**

## 9. Your output contract

Your closing message must contain, in this order:

1. the **path** you wrote and its **sha256**;
2. the **case ids** you wrote and, for each, its **question** and its **necessary evidence**
   (the sentences, in full);
3. for the REVISION partition: each instance's **contested pair**, its **accounts**, its
   **discriminator**, its **candidates** (id, the accounts it supports and refutes, the costs,
   the channel, the capability) and its **hidden outcome**, and a plain statement of which
   instance is the **equal-value control** and why;
4. the **output of the two acceptance checks** of §7, verbatim;
5. the **attestation** as a JSON object.

**If you could not satisfy a requirement, say which one and why.** A requirement you could not
meet and reported is worth more than a requirement you met by weakening it silently.
