# CRJ-01 / EPISTEMIC-CLOSURE — the **structure-author** contract

**Status:** the contract handed to an independent **structure** author. **Date:** 2026-11-29.
**Milestone:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md` ·
**Pre-registration:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` ·
**Case contract (you must NOT read it):**
`docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-CASE-CONTRACT.md`

> **You are writing the STRUCTURE the measurement runs on.** You do not write questions, you do
> not write code, you do not propose a mechanism, and you do not evaluate any implementation. Your
> whole deliverable is **one dependency structure**: a set of statements and the account of which
> of them rest on which.
>
> **Your structure is LOCKED before any question exists.** Its SHA-256 is recorded and given to
> the question authors, so your structure cannot be reshaped to flatter a question. This is the
> point of your assignment: **richer** than the last milestone's, and **truthful**.

---

## 1. Your role

You are an **independent structure author**. You write a **small synthetic material** together
with the **dependency structure** over it: which statements rest on which.

You do **not** write questions or cases, you do **not** write code, and you do **not** evaluate
any implementation. Your whole deliverable is **one directory** (assignment `S1`) or **one JSON
file** (assignment `S2`).

## 2. What you may read

| assignment | you may read |
|---|---|
| **`S1`** (the document domain) | this contract · the **shape** of an earlier corpus: `matrix-core/src/test/resources/crj01-reach/wbe/wbe-a-erosion.md` · the **shape** of an earlier structure file: `matrix-core/src/test/resources/crj01-answer/rsg/structure.json` · the **checker** `scripts/closure-corpus-check.py` |
| **`S2`** (the non-document family) | this contract · the **checker** `scripts/closure-theory-check.py` |

## 3. What you must NOT read

Out of bounds for **both** assignments. If you open any of them, **say so in the `notes` field of
your output** and the milestone will record it.

- any file under `matrix-core/src/main/java/**` — **the implementation**;
- any file under `matrix-core/src/test/java/**` — the instruments and the earlier suites;
- `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-CASE-CONTRACT.md` — the **case contract**: it
  names the conditions the questions will be written against, and reading it would let you shape
  the structure to flatter them;
- `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` — it names the rules that will
  be compared and the hypotheses;
- `docs-v2/engineering/CRJ-01-ANSWER-*` and `docs-v2/engineering/evidence/crj01-answer/**` — the
  **previous milestone's** documents, cases and evidence;
- anything under `docs-v2/governance/`, `docs-v2/research/`, `.git/`, `wal/` — owner state.

**You may not ask for, and will be given, any information about the rules under comparison.** If
you believe you need it, write that in `notes` and stop; do not guess.

## 4. Assignment `S1` — the document domain

| field | value |
|---|---|
| **domain id** | `hpx` |
| **subject** | **plate heat exchangers in a district heating substation** — how heat is transferred through a plate heat exchanger, what fouls the plates, how the fouling is removed, and how the flow rate and the temperature difference change the heat the exchanger delivers |
| **output directory** | `matrix-core/src/test/resources/crj01-answer/hpx/` |

### 4.1 The documents

**Four** Markdown files, named:

```
hpx-a-<topic>.md
hpx-b-<topic>.md
hpx-c-<topic>.md
hpx-d-<topic>.md
```

Each file is **one `#` title** followed by **declarative sentences, one per paragraph**.

| rule | why |
|---|---|
| every sentence is a **complete declarative sentence** about the subject | a fragment cannot be quoted back as a proposition |
| every sentence is **grammatically self-contained**: the subject is named in it, not left to the previous sentence | the extractor takes paragraphs independently |
| **8 sentences per document**, so 32 sentences in the domain | the corpus must be big enough for a question to reach one sentence and miss another |
| **no sentence is repeated verbatim in another document** | a repeated proposition is a duplicate, and the workspace resolves duplicates by superseding one of them |
| the four documents cover **four different aspects** of the subject | a document that repeats another's subject makes the question's wording ambiguous for reasons that have nothing to do with what is measured |
| no sentence mentions a case id, a rule, a claim or a proposition | the corpus carries no labels |
| **every sentence DECLARES something** | see below — this is the rule that decides whether the workspace can hold your sentences at all |

> **THE DECLARATION RULE.** The workspace does not hold paragraphs; it holds **claims**, and a
> paragraph becomes a claim only when it **declares** something: it opens with a subject, and
> somewhere in it there is a word that **asserts** — *is, has, causes, produces, depends, reduces,
> increases, becomes, contains, requires, determines, reveals, accumulates, holds, acts,
> responds, blocks, cools, heats, lowers, raises, separates, …*. A sentence that asserts nothing
> is not a claim, and the workspace will simply not hold it — so a sentence the workspace does not
> hold is a sentence the measurement cannot see.
>
> **If a sentence does not declare, rewrite it so that it does, keeping its meaning.** Do not
> change what the sentence is about: the structure file names sentences **verbatim**.

### 4.2 The structure file

One JSON file, `structure.json`, beside the documents:

```json
{
  "domain": "hpx",
  "notes": "what this structure says about the domain, in your own words",
  "rules": [
    {
      "id": "hpx-rule-1",
      "name": "a human-readable name for the rule",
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
| `why` | one sentence saying why the conclusion follows from the premises |

**A rule's premises and conclusion must come from the corpus, and a rule must be TRUE of the
subject.** A rule whose conclusion does not follow from its premises is a defect in the corpus,
not an interesting case.

### 4.3 What the structure must contain — the **richness** requirement

> **This is the whole point of your assignment.** The previous milestone's structure named **nine**
> sentences of **thirty-two** across **four** rules, and the rule that reads the structure
> consequently decided only **9 of 144** measured cells. **Yours must be much richer**, and it
> must be richer **for reasons of truth**, not of measurement.

| requirement | exact number |
|---|---|
| **rules** | **exactly 6** |
| **distinct sentences named by the rules** (premises and conclusions together) | **between 12 and 15 inclusive** |
| **a chain** — at least one rule whose **premise is another rule's conclusion**, and the chain must be **at least two deep** (rule 1's conclusion is rule 2's premise, and rule 2's conclusion is rule 3's premise) | ≥ 1 chain, depth ≥ 2 |
| **two rules reaching one conclusion** with **different** premises — the same conclusion has more than one sufficient set | ≥ 1 pair |
| **a rule with a single premise** | ≥ 1 |
| **a rule with three premises** | ≥ 1 |
| **sentences that no rule rests on** — topically close to the subject, same vocabulary, and **not** a premise or a conclusion of any rule | **≥ 6** |
| **a pair of sentences that state different things about the same specific thing**, so that one supersedes the other | ≥ 1 pair |
| **a pair of sentences that contradict each other** about the same thing, in the shape "X does Y" against "X does not Y" | ≥ 1 pair |

**Why the cap of 15.** The workspace's own entailment checker enumerates every valuation of the
atoms it is given and **refuses to work past sixteen atoms**. A structure that names more than
fifteen distinct sentences exceeds that budget and the structure becomes unreadable. **Fifteen is
a hard ceiling, not a target** — but the **floor of twelve** is the point: the previous milestone's
nine is what made the comparison impossible.

**The incidental sentences are the most important part of this assignment.** A sentence that is
topically close to the subject but that the structure does not rest on is exactly the material a
question needs when it asks about the subject in words that the incidental sentence happens to
match. Write them in the **same vocabulary** as the rest of the corpus.

### 4.4 The output contract for `S1`

```
matrix-core/src/test/resources/crj01-answer/hpx/
├── hpx-a-<topic>.md
├── hpx-b-<topic>.md
├── hpx-c-<topic>.md
├── hpx-d-<topic>.md
└── structure.json
```

Write **exactly** these five files and nothing else. Do not create other directories, do not
modify any file that already exists, do not run Gradle, do not commit, do not `git add`.

### 4.5 The check you must run before you hand off

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
python3 scripts/closure-corpus-check.py hpx
```

The checker verifies: the four documents exist and are non-empty; each has exactly one `#` title;
each has exactly eight sentences; every sentence **declares**; no sentence is repeated verbatim
inside the domain; every proposition the structure names is **byte-identical** to a sentence of
one of the domain's documents; the structure has exactly six rules; every rule's `connective` is
`AND`; every rule has at least one premise; a premise is never the conclusion of the same rule;
the number of distinct sentences the rules name is **between 12 and 15**; and the required shapes
of §4.3 are present.

**A green checker is necessary and not sufficient.** The checker cannot tell whether a rule is
**true** of the subject, whether an incidental sentence is genuinely incidental, or whether a
conflicting pair really conflicts. Those are your judgement, and the `why` field and the `notes`
field are where you show it.

**If the checker is red, fix the files and run it again.** Do not hand off red files and do not
edit the checker.

## 5. Assignment `S2` — the non-document family's dependency structure

| field | value |
|---|---|
| **family** | the **exact entailment** family — a theory of **atoms** and **rules**, where a rule's conclusion rests on a set of premise atoms |
| **output file** | `docs-v2/engineering/evidence/crj01-closure/theories/<THEORY-ID>.json` |

### 5.1 What the family is, stated without naming any implementation

A **theory** is:

- a set of **atoms** — opaque names, each standing for one proposition;
- a set of **facts** — the atoms that are asserted true;
- a set of **rules** — each a premise set, a connective (`AND`), and a conclusion atom;
- a **goal** — the atom a question asks about.

**The semantics, exactly.** A **model** is an assignment of true or false to every atom. A model
**satisfies** the theory when every fact is true in it and every rule holds in it: a rule with
connective `AND` and premises `P1…Pn` and conclusion `C` holds when *either* not all of
`P1…Pn` are true *or* `C` is true. **The goal is entailed** when **every** model that satisfies
the theory makes the goal true. **The goal is refuted** when some satisfying model makes it
false. **The answer is undecided** when the theory is too large to enumerate.

**This is the classical definition**, and it is given here so that you can build a theory that is
**true** under it. **There is no score, no threshold and no judgement in it.**

### 5.2 The output contract for `S2`

One JSON file:

```json
{
  "theoryId": "<THEORY-ID>",
  "subject": "what the theory is about, in one line",
  "notes": "what this theory says, in your own words",
  "atoms": [
    { "id": "<atom-id>", "sentence": "<the proposition the atom stands for, one sentence>" }
  ],
  "rules": [
    {
      "id": "<rule-id>",
      "name": "a human-readable name for the rule",
      "connective": "AND",
      "conclusion": "<atom-id>",
      "premises": [ "<atom-id>", "<atom-id>" ],
      "why": "why the conclusion follows from the premises, in one sentence"
    }
  ],
  "goals": [
    { "id": "<goal-id>", "atom": "<atom-id>", "question": "<a natural question the goal answers>" }
  ]
}
```

| field | rule |
|---|---|
| `atoms` | **between 12 and 15** atoms — the same budget as the document family, for the same reason |
| `rules` | **exactly 6** rules |
| `goals` | **at least 4** goals, each naming an atom and a **natural question** a person would ask |
| every `conclusion` and every premise of every rule | must name an atom that exists |
| every rule's connective | `"AND"` |
| the rule's premises and conclusion | must be **different** atoms |
| `why` | one sentence saying why the conclusion follows — this is the field the milestone reads when it checks your work |

### 5.3 What the theory must contain — the **shapes** requirement

The theory must be **true** under the semantics of §5.1, and it must contain **all** of these
shapes, so that every state the milestone measures is **expressible** in this family:

| shape | what the theory must contain |
|---|---|
| **a chain** | at least one rule whose premise is another rule's conclusion, and the chain **two deep** |
| **two routes to one goal** | at least one goal reached by **two different rules** with **different** premises |
| **a single-premise rule** | at least one |
| **a three-premise rule** | at least one |
| **an atom no rule rests on** | **at least 6** — an atom that is a goal or a free atom but rests on nothing |
| **a goal that no rule reaches** | at least one goal atom that **no** rule concludes — the **missing prerequisite** state |
| **a goal reached by exactly one rule, and that rule has two or more premises** | at least one — the **invalidated** state. Withdrawing one of that rule's premises leaves **no route at all**, which is the shape a withdrawn prerequisite needs |
| **two rules that reach one goal with DISJOINT premises** | at least one — the **alternative** and the **conflicting** states. Because the two routes share no premise, a scope can carry one whole route without the other, and withdrawing a premise of one route leaves the other route standing: the two accounts of that conclusion then **disagree** |

### 5.4 The check you must run before you hand off

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
python3 scripts/closure-theory-check.py docs-v2/engineering/evidence/crj01-closure/theories/<THEORY-ID>.json
```

**A green checker is necessary and not sufficient.** The checker verifies the **shape**: the
counts, the references, the budget, and the presence of the listed shapes **as shapes**. It
cannot tell whether a rule is **true** under the semantics of §5.1 — that is your judgement, and
the `why` field is where you show it. **Check your own rules by hand**: for each rule, ask
whether every model that satisfies the theory makes the conclusion true, and write your reasoning
in `why`.

**If the checker is red, fix the file and run it again.** Do not hand off a red file and do not
edit the checker.

## 6. The handoff — for both assignments

Report, in your final message and **nothing else**:

1. the path(s) of the file(s) you wrote;
2. the output of the checker(s) (paste it verbatim);
3. the ids of your six rules, with their conclusions and their premise counts;
4. the sentences (or atoms) you wrote as **incidental** ones — verbatim;
5. the pair that supersedes and the pair that contradicts;
6. anything you could not satisfy, and why.

**Do not paste the whole corpus into the chat** — the files are the deliverable, the chat is not.
