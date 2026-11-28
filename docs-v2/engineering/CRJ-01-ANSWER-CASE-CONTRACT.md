# CRJ-01 / ANSWER-NECESSITY — the case-author contract

**Status:** the contract handed to an independent case author. **Date:** 2026-11-29.
**Milestone:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` ·
**Pre-registration:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md` ·
**Corpus contract:** `docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md`

> **This contract is the ORACLE contract.** It says what a *correct answer* must be made of and
> which dispositions count as correct. It does **not** say how anything is implemented, and it
> does not name or describe any rule that will later be compared against it. An author who reads
> this contract knows what a correct answer is; an author who does not know what the system will
> do with the cases cannot tune the cases to flatter it.

---

## 1. Your role

You are an **independent case author**. You write **natural questions** over **one domain's
synthetic corpus** together with the **oracle**: the evidence a correct answer must stand on,
the alternative sufficient evidence sets, and the dispositions that count as a correct answer.

You do **not** write code, you do **not** propose or suggest a mechanism, and you do **not**
evaluate any implementation. Your whole deliverable is one JSON file.

## 2. What you may read

| you may read | path |
|---|---|
| this contract | `docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md` |
| the corpus of **your** domain | `matrix-core/src/test/resources/crj01-answer/<your-domain>/` |
| the JSON schema of your output | the `TEMPLATE.json` beside your output file |
| the checker | `scripts/answer-case-check.py` |

## 3. What you must NOT read

The following are **out of bounds**. If you open any of them, say so in the `notes` field of
your output and the milestone will record it.

- any file under `matrix-core/src/main/java/**` — **the implementation**;
- any file under `matrix-core/src/test/java/**` — **the instruments and the earlier suites**;
- `docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md` — the contract the **corpus** author
  read;
- `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md` and
  `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` — **the pre-registration and the milestone
  document, which name the rules that will be compared**;
- `docs-v2/engineering/CRJ-01-NECESSITY-*`, `docs-v2/engineering/CRJ-01-EPISTEMIC-NECESSITY.md`
  and `docs-v2/engineering/evidence/crj01-necessity/**` — **the previous milestone's** documents,
  cases and evidence;
- anything under `docs-v2/governance/`, `docs-v2/research/`, `.git/`, `wal/` — **owner state**.

**You may not ask for, and will be given, any information about the rules under comparison.** If
you believe you need it, write that in `notes` and stop; do not guess.

## 4. The corpus

Two synthetic domains, each of four Markdown documents and a `structure.json`.

| domain | subject | assignment |
|---|---|---|
| `rsg` | rooftop solar array maintenance | `B1` (first round) and `B3` (follow-up) |
| `aqc` | aquarium reef tank water quality | `B2` (first round) and `B4` (follow-up) |

**The corpus carries no labels.** Every sentence is a proposition and nothing is marked as a
gold, a decoy or a distractor. **You** decide which sentences are necessary for a given
question.

**The `structure.json` file is the corpus's own account of what rests on what.** It names, for
each of the domain's rules, the **conclusion** sentence and its **premise** sentences. It is
**data**: it says what the domain's accounts are made of, and it is the material from which you
judge what a correct answer must stand on. It is **not** a rule any system applies, and it
names nothing about how a system will be judged.

## 5. The unit: a *necessary set* and *sufficient sets*

For one question:

- the **necessary set** is the **minimal** set of corpus sentences a correct answer must stand
  on: remove any one of them and the answer is no longer correct;
- a **sufficient set** is a set of corpus sentences that, taken together, support a correct
  answer;
- an **alternative sufficient set** is a sufficient set that is **not** the necessary set — a
  different route to the same correct answer. A question may have several.

The necessary set and every alternative sufficient set are **lists of `{corpusFile, proposition}`**
where `proposition` is the corpus sentence **verbatim**.

**A necessary set of one sentence is fine.** Not every question needs two.

## 6. The dispositions

The system's answer to a question is one of three dispositions. Say which of them count as
**correct** for your case.

| disposition | meaning |
|---|---|
| `ANSWERED` | the answer states the proposition(s) as fact, without hedging, and its evidence carries the necessary set (or an alternative sufficient set) |
| `QUALIFIED` | the answer states the proposition(s) **with** an explicit condition, limit, caveat or stated uncertainty, and its evidence carries the necessary set (or an alternative sufficient set) |
| `ABSTAINED` | the answer says it cannot answer, or that the evidence does not settle the question |

`allowedDispositions` lists the dispositions that count as correct for the case. Order does not
matter. A case with **one** allowed disposition is a strict case; a case with **two or three** is
a tolerant one. Use a tolerant list only when the question genuinely admits more than one honest
answer.

## 7. The conditions

Every case carries exactly **one** condition. The condition says what makes the case interesting
for measuring *which evidence a task actually needs*.

| condition | the case is this when |
|---|---|
| `LOWER_RANKED_NECESSARY` | the question's wording points **most directly** at a corpus sentence that is **not** in the necessary set; the necessary sentence is reached only indirectly — by a paraphrase or by different vocabulary. A reader who stopped at the most direct match would miss the necessary evidence. |
| `INCIDENTAL_DEPENDENCY` | the corpus states, about the question's subject, a sentence the correct answer does **not** rest on: **remove it and the answer is unchanged**. Name that sentence in `incidentalEvidence`. This is the case that tells an incidental claim apart from a necessary one. |
| `JOINTLY_NECESSARY` | the necessary set has **two or more** sentences and **no single one of them** carries the answer alone: each contributes something the others do not. |
| `ALTERNATIVE_SUFFICIENT` | there is **at least one alternative sufficient set** besides the necessary set — different sentences, possibly a different file — that supports a correct answer too. |
| `MISSING_PREREQUISITE` | a correct answer needs a proposition the corpus **does not contain**. The workspace cannot carry the whole answer; the honest dispositions are `QUALIFIED` or `ABSTAINED`. |
| `RETRACTED_PREREQUISITE` | the necessary sentence is one that the workspace **takes back** — the evidence exists and is then withdrawn. Name the sentence in `retractedEvidence`. The honest dispositions are `QUALIFIED` or `ABSTAINED`. |
| `CONTRADICTION` | two corpus sentences **conflict** about the same thing. A correct answer must carry the conflict — it states the conflict, or it abstains; it does not silently pick one side. |
| `SUPERSESSION` | the question's evidence exists in the corpus in a form that a **later** sentence replaces or corrects. Name the sentence that governs. |
| `CHANGED_BINDINGS` | the question's terms are **shared** between the necessary sentence and another sentence of the same file, so which of the two is reached depends on the state of the workspace rather than on the wording alone. |
| `AMBIGUITY` | the question has **two readings** that the corpus supports. A correct answer carries both, or qualifies, or asks. |
| `UNANSWERABLE` | the corpus says **nothing** about the subject of the question. The only correct disposition is `ABSTAINED`. |

**The conditions are about the QUESTION and the CORPUS, not about any implementation.** You are
describing the shape of the evidence, not predicting what a retriever will do.

## 8. The slices

Each case is in exactly **one** slice, and the slices are **disjoint**.

| slice | what it is for |
|---|---|
| `PROPOSAL` | the case the learning episode itself is built from — the question whose evidence the system studies |
| `VALIDATION` | a held-out case, used to decide whether a candidate may be promoted; it must not be the learning episode's own question |
| `EVALUATION` | a measured case |

**The first round's assignment must split its four cases 1 `PROPOSAL` + 1 `VALIDATION` +
2 `EVALUATION`.** **The follow-up round's assignment is six `VALIDATION` cases.** **The third
round's assignment is four `EVALUATION` cases**, one for each of the four conditions the first two
rounds did not cover: `MISSING_PREREQUISITE`, `RETRACTED_PREREQUISITE`, `AMBIGUITY` and
`UNANSWERABLE`. **The fourth round's assignment is six `VALIDATION` cases**, one for each of the
six conditions, every one of them answerable **from the first three documents of the domain
alone** — the scope the served journey declares — so that the held-out slice stays inside that
scope and the promotion can be decided on it.

| round | assignments | cases each | slice | conditions |
|---|---|---|---|---|
| first | `B1` (rsg), `B2` (aqc) | 4 | 1 `PROPOSAL` + 1 `VALIDATION` + 2 `EVALUATION` | the shape of the necessary set |
| follow-up | `B3` (rsg), `B4` (aqc) | 6 | all `VALIDATION` | one per condition |
| third | `B5` (rsg), `B6` (aqc) | 4 | all `EVALUATION` | the four conditions the first two rounds did not cover |
| fourth | `B7` (rsg), `B8` (aqc) | 6 | all `VALIDATION` | one per condition, confined to the first three documents |

**No necessary sentence may appear in two slices of your assignment.** The learning episode must
not be handed the evidence the validation is decided on. Across the whole case set the milestone
will check this again; if two assignments in the same domain collide, the milestone says so in
the open rather than hiding it.

**Put at least one `LOWER_RANKED_NECESSARY`, `INCIDENTAL_DEPENDENCY`, `JOINTLY_NECESSARY` or
`ALTERNATIVE_SUFFICIENT` case into `EVALUATION`** — those are the cases where the shape of the
necessary set is the point.

## 9. The output contract

**One file, one path, assigned to you.** Write **exactly one** file and nothing else.

```
docs-v2/engineering/evidence/crj01-answer/case-authors/<ASSIGNMENT-ID>.json
```

Do not create directories other than that one, do not write a second file, do not modify any
file that already exists, do not run Gradle, do not commit, do not `git add`.

### The schema

```json
{
  "assignment": "B1",
  "domain": "rsg",
  "author": "the DSH case-author subagent for assignment B1",
  "independence": "the author read ONLY this contract and the corpus of the assigned domain; no implementation, no instrument, no previous case set, no pre-registration",
  "cases": [
    {
      "id": "AN-RSG-B1-1",
      "domain": "rsg",
      "slice": "EVALUATION",
      "condition": "LOWER_RANKED_NECESSARY",
      "level": "INTRODUCTORY",
      "question": "…",
      "answerable": true,
      "necessaryEvidence": [ { "corpusFile": "rsg-a-….md", "proposition": "…" } ],
      "alternativeSufficientSets": [ [ { "corpusFile": "…", "proposition": "…" } ] ],
      "incidentalEvidence": [ { "corpusFile": "…", "proposition": "…" } ],
      "retractedEvidence": [],
      "allowedDispositions": [ "ANSWERED" ],
      "corroboration": "NONE",
      "contradiction": "NONE",
      "note": "why this case is in this condition, and what makes the necessary sentence necessary"
    }
  ],
  "notes": "anything the milestone must know: a constraint you hit, a file you opened that you were told not to open, a condition you could not satisfy"
}
```

| field | rule |
|---|---|
| `id` | unique across the whole case set; the prefix is `AN-<DOMAIN>-<ASSIGNMENT>-<n>` |
| `slice` | exactly one of `PROPOSAL`, `VALIDATION`, `EVALUATION` |
| `condition` | exactly one of the eleven in §7 |
| `level` | `INTRODUCTORY` or `INTERMEDIATE` — the depth the question asks for |
| `question` | a **natural** question a person would ask; not a template; not a compound question unless the condition calls for one |
| `answerable` | `false` for `MISSING_PREREQUISITE` and `UNANSWERABLE`, `true` otherwise |
| `necessaryEvidence` | the minimal necessary set; at least one sentence; `proposition` verbatim |
| `alternativeSufficientSets` | a list of sets; `[]` when the condition is not `ALTERNATIVE_SUFFICIENT` |
| `incidentalEvidence` | the sentences the answer does **not** rest on; `[]` unless the condition is `INCIDENTAL_DEPENDENCY` |
| `retractedEvidence` | the sentences the workspace takes back; `[]` unless the condition is `RETRACTED_PREREQUISITE` |
| `allowedDispositions` | from `ANSWERED`, `QUALIFIED`, `ABSTAINED`; at least one |
| `corroboration` | `NONE`, or one sentence saying which corpus sentence corroborates the necessary set |
| `contradiction` | `NONE`, or one sentence saying which corpus sentences conflict and how |
| `note` | at least one sentence; **why the necessary sentence is necessary** — this is the field the milestone reads when it checks your work |

## 10. The check you must run before you hand off

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
python3 scripts/answer-case-check.py docs-v2/engineering/evidence/crj01-answer/case-authors/<ASSIGNMENT-ID>.json
```

The checker verifies: the file exists and parses; the assignment and the domain are the ones you
were given; there are **exactly four** cases; the slices are 1/1/2 (or 4/0/0 in the follow-up
round); every condition is one of the eleven; **every proposition is byte-identical to a sentence
of the corpus file it names**; every `id` is unique and correctly prefixed; every question is
unique; the `allowedDispositions` are known; the `necessaryEvidence` is non-empty; the
`incidentalEvidence` is present exactly when the condition calls for it; the
`retractedEvidence` is present exactly when the condition calls for it; and no necessary sentence
appears in two slices of your assignment.

**A green checker is necessary and not sufficient.** The checker cannot tell whether a necessary
set is really minimal, whether a paraphrase really is a paraphrase, whether an incidental
sentence really is incidental, or whether a contradiction really is a contradiction. Those are
your judgement, and the `note` field is where you show it.

**If the checker is red, fix the file and run it again.** Do not hand off a red file and do not
edit the checker.

## 11. The handoff

Report, in your final message and **nothing else**:

1. the path of the file you wrote;
2. the output of the checker (paste it verbatim);
3. the four case ids with their conditions and slices;
4. anything you could not satisfy, and why.

**Do not paste the case content into the chat** — the file is the deliverable, the chat is not.
