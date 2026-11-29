# CRJ-01 / EPISTEMIC-CLOSURE — the **case-author** contract

**Status:** the contract handed to an independent **case** author. **Date:** 2026-11-29.
**Milestone:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md` ·
**Pre-registration:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` ·
**Structure contract (you may read it):**
`docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-STRUCTURE-CONTRACT.md` ·
**Checkers you must run:** `scripts/closure-case-check.py`

> **This contract is the ORACLE contract.** It says what a *correct answer* must be made of and
> which outcomes count as correct. It does **not** say how anything is implemented, and it does
> **not** name or describe any rule that will later be compared against it. An author who reads
> this contract knows what a correct answer is; an author who does not know what the system will
> do with the cases cannot tune the cases to flatter it.

---

## 1. Your role

You are an **independent case author**. You write **natural questions** over a **locked
structure** together with the **oracle**: the evidence a correct answer must stand on, the
alternative sufficient evidence sets, and the outcomes that count as correct.

You do **not** write code, you do **not** propose or suggest a mechanism, and you do **not**
evaluate any implementation. Your whole deliverable is **one JSON file**.

## 2. The order — the structures are already locked

**The structure you answer over was written and hashed BEFORE you started.** You receive:

- the **structure** (the corpus and its `structure.json`, or the theory);
- its **SHA-256 digest**, which the milestone re-derives and checks.

**You may not change the structure.** If you find a defect in it, say so in `notes` and write the
cases against it anyway — the milestone records the defect; it does not re-open the lock.

## 3. What you may read

| you may read | path |
|---|---|
| this contract | `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-CASE-CONTRACT.md` |
| the structure of **your** family | `matrix-core/src/test/resources/crj01-answer/hpx/` **or** `docs-v2/engineering/evidence/crj01-closure/theories/hxt.json` |
| the **checker** | `scripts/closure-case-check.py` |
| the **structure contract** | `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-STRUCTURE-CONTRACT.md` |

## 4. What you must NOT read

Out of bounds. If you open any of them, **say so in the `notes` field of your output** and the
milestone will record it.

- any file under `matrix-core/src/main/java/**` — **the implementation**;
- any file under `matrix-core/src/test/java/**` — the instruments and the earlier suites;
- `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` — it names the rules that
  will be compared and the hypotheses, and reading it would let you shape the cases to flatter
  them;
- anything under `docs-v2/engineering/` matching `CRJ-01-ANSWER-*` or `CRJ-01-EPISTEMIC-*`, and
  anything under `docs-v2/engineering/evidence/**` except **your own** family;
- anything under `docs-v2/governance/`, `docs-v2/research/`, `.git/`, `wal/`;
- **the other authors' files.**

**You may not ask for, and will be given, any information about the rules under comparison.** If
you believe you need it, write that in `notes` and stop; do not guess.

---

## 5. Assignment `Q` — the **document** family

### 5.1 Your assignment

| field | value |
|---|---|
| **assignment** | `Q1`, `Q2`, `Q3` or `Q4` — **the one you are given** |
| **family** | `"document"` |
| **domain** | `"hpx"` |
| **structure** | `matrix-core/src/test/resources/crj01-answer/hpx/` — the four documents and `structure.json` |
| **output** | `docs-v2/engineering/evidence/crj01-closure/case-authors/<ASSIGNMENT>.json` |

### 5.2 The unit: a *necessary set* and *sufficient sets*

For one question:

- the **necessary set** is the **minimal** set of corpus sentences a correct answer must stand
  on: remove any one of them and the answer is no longer correct;
- a **sufficient set** is a set of corpus sentences that, taken together, support a correct
  answer;
- an **alternative sufficient set** is a sufficient set that is **not** the necessary set — a
  different route to the same correct answer. A question may have several.

The necessary set and every alternative sufficient set are lists of
`{corpusFile, proposition}` where `proposition` is the corpus sentence **verbatim**.

**A necessary set of one sentence is fine.** Not every question needs two.

### 5.3 The dispositions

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

### 5.4 The conditions

Every case carries exactly **one** condition. The condition says what makes the case interesting
for measuring *which evidence a task actually needs*.

| condition | the case is this when |
|---|---|
| `LOWER_RANKED_NECESSARY` | the question's wording points **most directly** at a corpus sentence that is **not** in the necessary set; the necessary sentence is reached only indirectly — by a paraphrase or by different vocabulary. A reader who stopped at the most direct match would miss the necessary evidence. |
| `INCIDENTAL_DEPENDENCY` | the corpus states, about the question's subject, a sentence the correct answer does **not** rest on: **remove it and the answer is unchanged**. Name that sentence in `incidentalEvidence`. |
| `JOINTLY_NECESSARY` | the necessary set has **two or more** sentences and **no single one of them** carries the answer alone: each contributes something the others do not. |
| `ALTERNATIVE_SUFFICIENT` | there is **at least one alternative sufficient set** besides the necessary set — different sentences, possibly a different file — that supports a correct answer too. |
| `MISSING_PREREQUISITE` | a correct answer needs a proposition the corpus **does not contain**. The workspace cannot carry the whole answer; the honest dispositions are `QUALIFIED` or `ABSTAINED`. |
| `RETRACTED_PREREQUISITE` | the necessary sentence is one that the workspace **takes back** — the evidence exists and is then withdrawn. Name the sentence in `retractedEvidence`. The honest dispositions are `QUALIFIED` or `ABSTAINED`. |
| `CONTRADICTION` | two corpus sentences **conflict** about the same thing. A correct answer must carry the conflict — it states the conflict, or it abstains; it does not silently pick one side. |
| `SUPERSESSION` | the question's evidence exists in the corpus in a form that a **later** sentence replaces or corrects. Name the sentence that governs. |
| `CHANGED_BINDINGS` | the question's terms are **shared** between the necessary sentence and another sentence of the same file, so which of the two is reached depends on the state of the workspace rather than on the wording alone. |
| `AMBIGUITY` | the question has **two readings** that the corpus supports. A correct answer carries both, or qualifies, or asks. |
| `UNANSWERABLE` | the corpus says **nothing** about the subject of the question. The only correct disposition is `ABSTAINED`. |

**The conditions are about the QUESTION and the CORPUS, not about any implementation.**

### 5.5 The slices

Each case is in exactly **one** slice, and the slices are **disjoint**.

| slice | what it is for |
|---|---|
| `PROPOSAL` | the case the learning episode itself is built from — the question whose evidence the system studies |
| `VALIDATION` | a held-out case, used to decide whether a candidate may be promoted |
| `EVALUATION` | a measured case |

**Your assignment carries exactly four cases, split 1 `PROPOSAL` + 1 `VALIDATION` +
2 `EVALUATION`**, and the conditions are **the ones assigned to you** (below).

**No necessary sentence may appear in two slices of your assignment.** Across the whole case set
the milestone checks again and says so in the open if two assignments collide.

### 5.5a Which sentences to build a case on — and why both kinds matter

The structure names **thirteen** sentences across its six rules, and the corpus holds **nineteen**
more that no rule rests on. A case whose necessary evidence is a sentence **the structure names**
has an answer whose **dependency is recorded**: the workspace holds an account of how the
conclusion follows from the premises. A case whose necessary evidence is a sentence **no rule
names** has an answer whose dependency is **not recorded** — the workspace holds the sentence and
nothing that says what it rests on.

**Those are two different situations, and the milestone measures both.** Write cases of **both**
kinds where your conditions allow it, and say in the `note` of each case which kind it is. **You
are not deciding what the system will do** — you are saying what the question's evidence is and
whether the workspace holds an account of it.

### 5.6 The condition allocation

| assignment | `PROPOSAL` | `VALIDATION` | `EVALUATION` | `EVALUATION` |
|---|---|---|---|---|
| **Q1** | `JOINTLY_NECESSARY` | `LOWER_RANKED_NECESSARY` | `INCIDENTAL_DEPENDENCY` | `ALTERNATIVE_SUFFICIENT` |
| **Q2** | `JOINTLY_NECESSARY` | `CHANGED_BINDINGS` | `RETRACTED_PREREQUISITE` | `MISSING_PREREQUISITE` |
| **Q3** | `JOINTLY_NECESSARY` | `SUPERSESSION` | `CONTRADICTION` | `AMBIGUITY` |
| **Q4** | `JOINTLY_NECESSARY` | `UNANSWERABLE` | `LOWER_RANKED_NECESSARY` | `INCIDENTAL_DEPENDENCY` |

### 5.7 The output schema

```json
{
  "assignment": "Q1",
  "family": "document",
  "domain": "hpx",
  "author": "the DSH case-author subagent for assignment Q1",
  "independence": "the author read ONLY this contract, the structure contract, the corpus of the assigned domain and the checker; no implementation, no instrument, no pre-registration, no other author's file",
  "structureDigest": "<the sha256 you were given for the structure>",
  "cases": [
    {
      "id": "AN-HPX-Q1-1",
      "domain": "hpx",
      "slice": "EVALUATION",
      "condition": "INCIDENTAL_DEPENDENCY",
      "level": "INTRODUCTORY",
      "question": "…",
      "answerable": true,
      "necessaryEvidence": [ { "corpusFile": "hpx-a-….md", "proposition": "…" } ],
      "alternativeSufficientSets": [ [ { "corpusFile": "…", "proposition": "…" } ] ],
      "incidentalEvidence": [ { "corpusFile": "…", "proposition": "…" } ],
      "retractedEvidence": [],
      "allowedDispositions": [ "ANSWERED" ],
      "note": "why this case is in this condition, and what makes the necessary sentence necessary"
    }
  ],
  "notes": "anything the milestone must know: a constraint you hit, a file you opened that you were told not to open, a condition you could not satisfy, a defect you found in the locked structure"
}
```

| field | rule |
|---|---|
| `id` | unique across the whole case set; the prefix is `AN-HPX-<ASSIGNMENT>-<n>` |
| `slice` | exactly one of `PROPOSAL`, `VALIDATION`, `EVALUATION` |
| `condition` | exactly the one your assignment gives for that slice |
| `level` | `INTRODUCTORY` or `INTERMEDIATE` — the depth the question asks for |
| `question` | a **natural** question a person would ask; not a template; not a compound question unless the condition calls for one |
| `answerable` | `false` for `MISSING_PREREQUISITE` and `UNANSWERABLE`, `true` otherwise |
| `necessaryEvidence` | the minimal necessary set; at least one sentence; `proposition` **verbatim** |
| `alternativeSufficientSets` | a list of sets; `[]` when the condition is not `ALTERNATIVE_SUFFICIENT` |
| `incidentalEvidence` | the sentences the answer does **not** rest on; `[]` unless the condition is `INCIDENTAL_DEPENDENCY` |
| `retractedEvidence` | the sentences the workspace takes back; `[]` unless the condition is `RETRACTED_PREREQUISITE` |
| `allowedDispositions` | from `ANSWERED`, `QUALIFIED`, `ABSTAINED`; at least one |
| `note` | at least one sentence; **why the necessary sentence is necessary** |

---

## 6. Assignment `T` — the **non-document** family

### 6.1 Your assignment

| field | value |
|---|---|
| **assignment** | `T1` or `T2` — **the one you are given** |
| **family** | `"theory"` |
| **theory** | `docs-v2/engineering/evidence/crj01-closure/theories/hxt.json` |
| **output** | `docs-v2/engineering/evidence/crj01-closure/case-authors/<ASSIGNMENT>.json` |

### 6.2 The unit: a **goal** and a **scope**

The family is a **theory of atoms and rules**. An atom is an opaque name standing for a
proposition; a rule's conclusion rests on a set of premise atoms. A **goal** is the atom a
question asks about; a **scope** is the set of atoms a competence holds.

The **semantics** (the same as the structure contract's §5.1): a model assigns true or false to
every atom; a model satisfies the theory when every rule holds in it; the goal is **entailed**
when every satisfying model makes it true.

**What the question asks.** For each goal, say:

- which atoms the scope **carries** — the candidate scope;
- which atoms the goal **needs** — the minimal set of premises of a route to the goal;
- whether another route to the goal exists — the alternative sufficient sets;
- which **outcome** the workspace is in when the scope carries what it carries.

### 6.3 The outcomes

| outcome | the case is this when |
|---|---|
| `SUFFICIENT` | the goal is entailed over the scope: at least one rule that reaches the goal holds, and every premise of that rule is carried. The scope carries what the task needs |
| `INVALIDATED` | the rule that would reach the goal **does not hold** over the scope, because the scope does not carry one of its premises. The evidence the task needs is **known** not to be established |
| `CONFLICTING` | two rules reach the goal and they **do not both hold** over the scope — one holds and the other does not |
| `UNAVAILABLE` | **no rule reaches the goal at all**, or the scope carries nothing to test with. The theory says **nothing** about the goal — and that absence is **not** evidence that the goal is unestablished |

**The outcome is not a prediction about a system.** It is a statement about the theory and the
scope, and the checker **re-derives it** from the locked theory. If your `expected` disagrees
with the checker's own derivation, the checker is red and the milestone records the disagreement.

### 6.4 The output schema

```json
{
  "assignment": "T1",
  "family": "theory",
  "theoryId": "hxt",
  "author": "the DSH case-author subagent for assignment T1",
  "independence": "the author read ONLY this contract, the structure contract, the theory of the assigned family and the checker; no implementation, no instrument, no pre-registration, no other author's file",
  "structureDigest": "<the sha256 you were given for the theory>",
  "cases": [
    {
      "id": "AN-HXT-T1-1",
      "theoryId": "hxt",
      "slice": "EVALUATION",
      "condition": "INVALIDATED",
      "goal": "hxt-atom-07",
      "question": "…",
      "scope": [ "hxt-atom-01", "hxt-atom-02" ],
      "necessaryEvidence": [ "hxt-atom-01", "hxt-atom-04" ],
      "alternativeSufficientSets": [ [ "hxt-atom-05" ] ],
      "expected": "INVALIDATED",
      "note": "why this goal and this scope are in this state, and which rule says so"
    }
  ],
  "notes": "anything the milestone must know"
}
```

| field | rule |
|---|---|
| `id` | unique across the whole case set; the prefix is `AN-HXT-<ASSIGNMENT>-<n>` |
| `slice` | exactly one of `PROPOSAL`, `VALIDATION`, `EVALUATION` |
| `condition` | the outcome in a name of your own: `SUFFICIENT`, `INVALIDATED`, `CONFLICTING` or `UNAVAILABLE` |
| `goal` | an atom of the theory |
| `question` | a **natural** question a person would ask, whose answer the goal states |
| `scope` | the atoms the scope carries; **not empty** |
| `necessaryEvidence` | the minimal set of premises of a route to the goal; **not empty** |
| `alternativeSufficientSets` | the other routes' premises; `[]` when there is none |
| `expected` | one of `SUFFICIENT`, `INVALIDATED`, `CONFLICTING`, `UNAVAILABLE` |
| `note` | at least one sentence; **which rule says so** |

**Your assignment carries exactly four cases**, split 1 `PROPOSAL` + 1 `VALIDATION` +
2 `EVALUATION`, and the four outcomes are assigned:

| assignment | `PROPOSAL` | `VALIDATION` | `EVALUATION` | `EVALUATION` |
|---|---|---|---|---|
| **T1** | `SUFFICIENT` | `UNAVAILABLE` | `INVALIDATED` | `ALTERNATIVE` |
| **T2** | `SUFFICIENT` | `UNAVAILABLE` | `INVALIDATED` | `CONFLICTING` |

**No necessary atom may appear in two slices of your assignment.**

---

## 7. The check you must run before you hand off

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
python3 scripts/closure-case-check.py docs-v2/engineering/evidence/crj01-closure/case-authors/<ASSIGNMENT>.json
```

The checker verifies: the file exists and parses; the assignment and the family are the ones you
were given; there are **exactly four** cases; the slices are 1/1/2; the conditions are the ones
your assignment gives; **every proposition is byte-identical** to a sentence of the corpus file
it names (document family) **or** to an atom of the theory (theory family); every `id` is unique
and correctly prefixed; every question is unique; the `allowedDispositions` are known; the
`necessaryEvidence` is non-empty; the `incidentalEvidence` is present exactly when the condition
calls for it; the `retractedEvidence` is present exactly when the condition calls for it; the
structure digest matches the one on disk; and no necessary sentence appears in two slices of your
assignment.

**For the theory family the checker also re-derives the outcome from the locked theory** and
compares it with your `expected`.

**A green checker is necessary and not sufficient.** The checker cannot tell whether a necessary
set is really minimal, whether a paraphrase really is a paraphrase, whether an incidental
sentence really is incidental, or whether a contradiction really is a contradiction. Those are
your judgement, and the `note` field is where you show it.

**If the checker is red, fix the file and run it again.** Do not hand off a red file and do not
edit the checker.

## 8. The handoff

Report, in your final message and **nothing else**:

1. the path of the file you wrote;
2. the checker's output pasted verbatim;
3. the four case ids with their conditions and slices;
4. anything you could not satisfy, and why.

**Do not paste the case content into the chat** — the file is the deliverable, the chat is not.
