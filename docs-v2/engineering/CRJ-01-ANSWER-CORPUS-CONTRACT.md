# CRJ-01 / ANSWER-NECESSITY — the corpus-author contract

**Status:** the contract handed to an independent **corpus** author. **Date:** 2026-11-29.
**Milestone:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` ·
**Pre-registration:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md` ·
**Case contract (you must NOT read it):** `docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md`

> **You are writing the MATERIAL the measurement runs on.** You do not write cases, you do not
> write code, you do not propose a mechanism, and you do not evaluate any implementation. Your
> whole deliverable is **one corpus directory**: the domain's documents and the domain's
> **structure file**.
>
> **The structure file is DATA, not a rule.** It says which of the corpus's sentences are the
> **premises** of which other sentence. It does not say how any system will use it, and no
> system reads it except as the workspace's own recorded inferences.

---

## 1. Your role

You are an **independent corpus author**. You write a **small synthetic corpus** over **one
subject** together with the **structure** of that corpus: which sentences rest on which.

You do **not** write code, you do **not** write cases, and you do **not** evaluate any
implementation. Your whole deliverable is one directory.

## 2. What you may read

| you may read | path |
|---|---|
| this contract | `docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md` |
| the corpus of the **other** domain (for style only) | `matrix-core/src/test/resources/crj01-answer/<other-domain>/` — **if it already exists** |
| the format of an earlier corpus | `matrix-core/src/test/resources/crj01-reach/wbe/wbe-a-erosion.md` |

## 3. What you must NOT read

The following are **out of bounds**. If you open any of them, say so in the `notes` field of
your output and the milestone will record it.

- any file under `matrix-core/src/main/java/**` — **the implementation**;
- any file under `matrix-core/src/test/java/**` — **the instruments and the earlier suites**;
- `docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md` — **the case contract**: it names the
  conditions the cases will be written against, and reading it would let you shape the corpus to
  flatter them;
- `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md` and
  `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` — **the pre-registration and the milestone
  document**, which name the rules that will be compared;
- `docs-v2/engineering/CRJ-01-NECESSITY-*` and `docs-v2/engineering/CRJ-01-EPISTEMIC-NECESSITY.md`
  and `docs-v2/engineering/evidence/crj01-necessity/**` — **the previous milestone's** documents,
  cases and evidence;
- anything under `docs-v2/governance/`, `docs-v2/research/`, `.git/`, `wal/` — **owner state**.

**You may not ask for, and will be given, any information about the rules under comparison.** If
you believe you need it, write that in `notes` and stop; do not guess.

## 4. Your assignment

You are given **one domain** and **one subject**. Write **four documents** and **one structure
file**.

| assignment | domain id | subject |
|---|---|---|
| `C1` | `rsg` | **rooftop solar array maintenance** — how much energy a rooftop solar array delivers, what degrades it, how it is inspected |
| `C2` | `aqc` | **aquarium reef tank water quality** — how the water of a reef aquarium is kept, what changes it, how it is measured |

## 5. The documents

Four Markdown files, named:

```
<domain>-a-<topic>.md
<domain>-b-<topic>.md
<domain>-c-<topic>.md
<domain>-d-<topic>.md
```

Each file is **one `#` title** followed by **declarative sentences, one per paragraph** — exactly
the shape of `matrix-core/src/test/resources/crj01-reach/wbe/wbe-a-erosion.md`. Read that file
for the shape; copy its conventions.

| rule | why |
|---|---|
| every sentence is a **complete declarative sentence** about the subject | a fragment cannot be quoted back as a proposition |
| every sentence is **grammatically self-contained**: the subject is named in it, not left to the previous sentence | the extractor takes paragraphs independently |
| **8 sentences per document**, so 32 sentences per domain | the corpus must be big enough for a question to reach one sentence and miss another |
| **no sentence is repeated verbatim in another document** | a repeated proposition is a *duplicate*, and the workspace's own validator resolves duplicates by superseding one of them — which would take one of your sentences out of circulation |
| the sentences are **about one subject each**, and the four documents cover **four different aspects** of it | a document that repeats another's subject makes the question's wording ambiguous for reasons that have nothing to do with what is being measured |
| no sentence mentions a case id, a rule, a claim or a proposition | the corpus carries no labels |
| **every sentence DECLARES something** | see the note below — this is the rule that decides whether the workspace can hold your sentences at all |

> **THE DECLARATION RULE — why it is in this contract, and what it costs you.**
>
> The workspace does not hold paragraphs; it holds **claims**, and a paragraph becomes a claim
> only when it **declares** something: it opens with a subject, and somewhere in it there is a
> word that **asserts** — *is, has, causes, produces, depends, reduces, increases, becomes,
> contains, requires, determines, reveals, becomes, accumulates, holds, acts, responds, …*. A
> sentence that asserts nothing is not a claim, and the workspace will simply not hold it.
>
> **This matters to you because the measurement runs over the claims your sentences become.** A
> sentence the workspace does not hold is a sentence the measurement cannot see, and the case
> authors cannot build a case on it — so a corpus with undeclared sentences is a corpus with
> holes in it, and the holes would be silently invisible.
>
> **What to do when a sentence does not declare:** rewrite it so that it does, **keeping its
> meaning**. Replace the asserting word with one that asserts — *delivers* becomes *produces* or
> *causes*, *falls* becomes *decreases*, *removes* becomes *takes away* … — or restructure the
> sentence so that it opens with a subject and asserts with a word from the family above. **Do
> not change what the sentence is about.** The four rules' premises and conclusions must keep
> exactly the meaning they had, because the structure file names them verbatim.
>
> The checker now **fails** on a sentence that does not declare, and it names every such sentence
> for you.

## 6. The structure file

One JSON file, `structure.json`, beside the documents:

```json
{
  "domain": "rsg",
  "notes": "what this structure says about the domain, in your own words",
  "rules": [
    {
      "id": "rsg-rule-1",
      "name": "the account of how the delivery of the array is reduced",
      "connective": "AND",
      "conclusion": "<the conclusion sentence, VERBATIM from a document>",
      "premises": [
        "<a premise sentence, VERBATIM from a document>",
        "<another premise sentence, VERBATIM from a document>"
      ],
      "why": "why the conclusion follows from the premises, in one sentence"
    }
  ]
}
```

| field | rule |
|---|---|
| `id` | unique in the file; prefix it with the domain id |
| `name` | a human-readable name for the rule |
| `connective` | `"AND"` — every rule in this corpus is a conjunction |
| `conclusion` | **one** sentence, **verbatim** from one of your documents |
| `premises` | **one to three** sentences, each **verbatim** from one of your documents; a premise sentence must be a **different** sentence from the conclusion |
| `why` | one sentence saying why the conclusion follows from the premises — this is the field the milestone reads when it checks your work |

**A rule's premises and conclusion must come from the corpus, and a rule must be TRUE of the
subject.** A rule whose conclusion does not follow from its premises is a defect in the corpus,
not an interesting case.

## 7. What the structure must contain

**Exactly four rules per domain**, and they must be arranged so that a reader can find the
following shapes in them. These are the shapes the corpus is *required* to contain; they are
**not** the conditions the cases will be written against, and you must not write cases.

| shape | what the structure must contain |
|---|---|
| **a two-premise conclusion** | at least two rules whose conclusion rests on **two** premises |
| **two routes to one conclusion** | at least **one** conclusion that **two different rules** reach, with **different** premises — so that the same conclusion has more than one sufficient set of premises |
| **a conclusion that rests on one premise** | at least one rule with a **single** premise |
| **a chain** | at least one rule whose **premise** is another rule's **conclusion**, so that the structure is not flat |

**Budget:** four rules, each with one to three premises. The rules must stay small: the
workspace's own entailment checker enumerates every valuation of the atoms it is given and
**refuses to work past sixteen atoms**, so a structure that names more than about **twelve
distinct sentences** across all of its rules will exceed that budget and the structure will
become unreadable. **Keep the distinct sentences named by the rules to at most twelve.**

## 8. What the documents must contain besides the rules

The corpus must also carry the material for the questions that will be written against it. Write
sentences for these, and keep them **out of the rules** unless §7 says otherwise:

| what | how many | what it is for |
|---|---|---|
| **incidental sentences** | **at least four per domain** | sentences about the subject that the rules do **not** rest on — a sentence that a reader would reach and that the answer would be no more wrong without. They must be **topically close** to the subject (same nouns, same domain) and **not** a premise or a conclusion of any rule |
| **a sentence the corpus does not have** | — | nothing to write: a question about something the corpus says nothing about is a case, not a document. Do **not** write a sentence about a topic outside the four documents |
| **an account that another account replaces** | **at least one pair per domain** | two sentences that state **different** things about the **same** specific thing, so that one supersedes the other |
| **a conflicting pair** | **at least one pair per domain** | two sentences that **contradict** each other about the same thing, in the shape "X does Y" against "X does not Y" |

**The incidental sentences are the most important part of this assignment.** A sentence that is
topically close to the subject but that the structure does not rest on is exactly the material a
question needs when it asks about the subject in words that the incidental sentence happens to
match. Write them in the **same vocabulary** as the rest of the corpus.

## 9. The output contract

**One directory, assigned to you.** Write **exactly** the four documents and the one structure
file and nothing else.

```
matrix-core/src/test/resources/crj01-answer/<domain>/
```

Do not create directories other than that one, do not write a second file elsewhere, do not
modify any file that already exists, do not run Gradle, do not commit, do not `git add`.

## 10. The check you must run before you hand off

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
python3 scripts/answer-corpus-check.py <domain>
```

The checker verifies: the four documents exist and are non-empty; each has exactly one `#`
title; each has exactly eight sentences; no sentence is repeated verbatim inside the domain;
every proposition the structure names is **byte-identical** to a sentence of one of the domain's
documents; the structure has exactly four rules; every rule's `connective` is `AND`; every rule
has at least one premise; a premise is never the conclusion of the same rule; the number of
distinct sentences the rules name is at most twelve; and the required shapes of §7 are present.

**A green checker is necessary and not sufficient.** The checker cannot tell whether a rule is
**true** of the subject, whether an incidental sentence is genuinely incidental, or whether a
conflicting pair really conflicts. Those are your judgement, and the `why` field and the
`notes` field are where you show it.

**If the checker is red, fix the files and run it again.** Do not hand off red files and do not
edit the checker.

## 11. The handoff

Report, in your final message and **nothing else**:

1. the paths of the files you wrote;
2. the output of the checker (paste it verbatim);
3. the ids of your four rules, with their conclusions and their premise counts;
4. the sentences you wrote as **incidental** ones (verbatim);
5. anything you could not satisfy, and why.

**Do not paste the whole corpus into the chat** — the files are the deliverable, the chat is not.
