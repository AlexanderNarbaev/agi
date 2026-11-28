# CRJ-01 / ANSWER-NECESSITY — the pre-registration

**Baseline:** `56324f1982eaebfe9c143fb4d7790e217059550a` · **Date:** 2026-11-29
**Status:** **written before the first measurement and before any tuning to the cases.**
**Milestone:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` ·
**Case contract:** `docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md` ·
**Corpus contract:** `docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md` ·
**Case set:** `docs-v2/engineering/CRJ-01-ANSWER-DEV-CASES.json` ·
**Evidence:** `docs-v2/engineering/evidence/crj01-answer/`

> **What this document fixes, before any number exists.** The three rules that are compared, the
> inputs they are compared on, the slices, **the oracle and its correction**, the confusion
> matrix, every denominator, the convention for an undefined denominator, the five hypotheses
> with their falsifiers and their measures, the second family, and the decisions the measurement
> may and may not make. Everything below is a commitment made in advance, and the milestone
> reports against it whether it likes the outcome or not.

---

## 1. The question, and where it comes from

CRJ-01 / EPISTEMIC-NECESSITY §9 left **two** open questions, and this milestone answers both
plus the one they imply:

> **Q1 (the oracle).** *Is the oracle's notion of "adequate" the right one?* The concrete
> falsifier §9 named: **build a corpus in which a scope holds the source of a necessary sentence
> AND the workspace has taken the claim back, and check whether the oracle still calls the scope
> adequate.**
>
> **Q2 (the derivation).** *The proposal's false rejections come from the ablation keeping the
> **reading's** dependencies as requirements.* A task may need a claim the reading reaches only
> **incidentally**. The ablation cannot tell an incidental dependency from a necessary one — it
> sees only what the reading would lose. The concrete falsifier §9 named: **build a corpus in
> which a task's answer is unchanged when a second claim is removed, and check whether the
> ablation still keeps that claim as a requirement.**
>
> **Q3 (the third defect, implied).** The reference reading may **omit a necessary premise**, so
> a derivation that reads the reading's reach cannot require a premise the reading never reached.

The observed defect, in one line: **retrieval ablation can treat incidental dependencies as
required; the reference can omit a necessary premise; and source presence can hide retraction.**

## 2. The classification of the prior milestone's material ideas

| idea | class | why |
|---|---|---|
| the **oracle** as a property of the `(case, scope, workspace)` triple, never of an arm's outcome | **PRESERVE** | it is the property that made the prior numbers readable |
| the **slices** (`PROPOSAL` / `VALIDATION` / `EVALUATION`) and the rule that a necessary proposition may not cross a slice | **PRESERVE** | it is what keeps the validation slice honest |
| **separate denominators** for FPR and FNR, and `UNDEFINED (0 denominator)` | **PRESERVE** | the prior milestone's §4.1 shows what folding them together hides |
| the **identical-input** gate, with each arm taking its own snapshot and being fingerprinted from what it read | **PRESERVE** | the prior version was tautological and the independent review found it |
| the **`leave-one-source-out ablation`** derivation | **RECOVER** — as an **arm**, not as the rule | it is a real measurement of the reading's reach, and §9 showed it over-approximates. It stays as arm B so the over-approximation is measured, not asserted |
| the oracle's "carries" = *the scope holds the source AND the view holds a claim stating the sentence* | **RECOVER** — corrected | it does **not** ask whether the claim is **active** and whether its **derivation is valid**. The source's presence is enough to make a retracted claim count as carried. See §3.2 |
| the **typed acquisition request**, the **bounded channel**, the **durable retirement** and the **revalidation** | **PRESERVE** | they are the mechanism the journey walks and the brief requires them again |
| the **`ScopeCriterion`** enum, its `Decision` record, its "no derivation → say so, the incumbent's verdict stands" convention, and `PrerequisiteAssessment` | **PRESERVE** | one more rule in the same enum, one more derivation behind the same interface |
| the **`TaskPrerequisites` / `EvidenceRequirement`** records | **PRESERVE** | they keep relevance, necessity, sufficiency, confidence, validity, provenance, applicability and authorization apart, which the brief requires |
| **any new kernel, any second derivation *engine*** | **REJECT** | the brief forbids it. The third rule is a third *rule* over the same records, and the second family is the same records over an existing family |
| **changing the served default** | **REJECT** | §7 forbids it and nothing here justifies it |
| a **sealed evaluation** and a **new isolation probe** | **REJECT** | the prior milestone's retained verdict on isolation is reused as it stands and **not re-probed** |

## 3. The three rules

All three decide the **same** question: *may this scope serve this task?* All three are computed
from the workspace as it is, over the same retriever, the same statistics view, the same
bindings, the same question and the same view. None of them sees a word, a concept name, a
domain, a case id, an oracle label or a gold.

### 3.1 Arm A — `ANCHOR` (the incumbent)

> The scope holds **the claim the workspace's own reading would cite first**.

Unchanged. Its reason strings are unchanged. It is what the served path applies today.

### 3.2 Arm B — `NECESSARY_PREREQUISITE` (the retrieval ablation)

> The scope holds **a sufficient set of the task's necessary evidence**, where the necessary
> evidence is derived by **leave-one-source-out ablation of the workspace's own reading**.

Unchanged from CRJ-01 / EPISTEMIC-NECESSITY §2.2. It is the arm §9 said over-approximates, and
it is retained **as an arm** so that the over-approximation is measured against the same cases,
the same scopes and the same oracle.

### 3.3 Arm C — `ANSWER_DEPENDENCY` (the structured task/answer dependency candidate)

> The scope holds **a sufficient set of the claims the answer depends on**, where the dependency
> is read from the workspace's **own recorded structure** — not from the reading's reach.

Precisely:

1. the **reference answer** is the workspace's own reading of the task over the whole view, and
   `A` is the set of claims that answer carries;
2. the workspace's **rules** are its recorded derivations: a premise set, a connective, a
   conclusion and a verdict;
3. a rule is **valid** iff the production entailment checker (`io.matrix.knowledge.
   EntailmentChecker`) says it holds over the workspace's **established** claims. The candidate
   **re-checks** every rule and does not trust a recorded verdict: a rule whose premise has been
   taken back is no longer valid, because its premise is no longer established;
4. the **dependency** `D` is the closure of `A` under the valid rules: if a valid rule concludes
   a claim of `D`, its premises join `D`;
5. the **requirements** are the claims of `D` that are **not derivable from the rest of `D`** —
   the claims the workspace must actually hold;
6. a claim of the answer that **no valid rule depends upon** is **evidence, not a requirement**:
   it is carried with the answer and it is **not demanded of the scope**;
7. a requirement whose proposition is **also** stated by an **active** claim of **another**
   source, or whose conclusion is stated directly by another source, yields an **alternative
   sufficient set**.

**What arm C is not.** It is not a threshold: no coverage number decides it. It is not a
relevance rule. It is not a confidence rule. It is not a provenance rule: the source a
requirement came from is carried **with** it and decides *carrying*, never *necessity*. It is
not an applicability rule. It is not a string rule: **nothing in it reads the text of a claim**,
and it is therefore not a lexical matcher wearing a rule's clothes.

**What arm C depends on, and what it does not.** It depends on the workspace holding a
**recorded structure**. A workspace with no recorded rule has no dependency to read, and arm C
then says so in its reason and the **incumbent's verdict stands** — exactly the convention arm B
already uses. That convention is measured, not assumed: the number of cells where arm C could
not decide is retained per row.

## 4. The oracle — and its correction

The oracle is a property of the **(case, scope, workspace)** triple. It is computed **before the
arms of its cell run**, from the case set and the workspace only, **never from an arm's
outcome**. The oracle's labels, ids and propositions **never reach production code**.

### 4.1 The oracle as the prior milestone left it — `ORACLE_PRESENCE`

```
carries_presence(scope, view, sentence) :=
      the scope holds the source that introduced a claim stating `sentence`
  AND the view holds a claim stating `sentence` introduced by one of the scope's sources
```

This is `Crj01NecessityGrid.carries(...)` verbatim (`matrix-core/src/test/java/io/matrix/crj/
necessity/Crj01NecessityGrid.java:398-413`): it asks **whether the claim is there**, not whether
it is **still in force**.

### 4.2 The corrected oracle — `ORACLE_ACTIVE_VALID`

```
carries_active_valid(scope, view, sentence) :=
      the scope holds the source that introduced a claim stating `sentence`
  AND the view holds a claim stating `sentence` introduced by one of the scope's sources
  AND that claim is ACTIVE: EpistemicPolicy.isCitable(claim.status())
  AND the view records no INVALID derivation concluding that claim
```

and

```
oracle_adequate(case, scope, view) :=
      case.answerable
  AND ( the scope carries every sentence of case.necessaryEvidence
     OR the scope carries every sentence of ONE whole alternative sufficient set )
```

A case the workspace cannot answer at all is carried by **no** scope.

**Why the correction is a correction and not a preference.** A claim the workspace has **taken
back** is `ClaimStatus.SUPERSEDED`; `EpistemicPolicy.WITHDRAWN_STATUSES` records that a
withdrawn claim "is never evidence". `ORACLE_PRESENCE` counts it as carried whenever the
**source** is still in the scope, so a source's continued **presence** hides the **retraction**
of the claim it introduced. `ORACLE_ACTIVE_VALID` asks the workspace, not the scope's shape.

**Both oracles are computed on every row.** The H3 measurement is the **difference between them**
on the same rows, with the same denominators. The milestone reports:
- the confusion matrix under `ORACLE_ACTIVE_VALID` (**the primary matrix**), and
- the confusion matrix under `ORACLE_PRESENCE` (**the prior oracle**), and
- the **paired per-row delta** between them.

**Why the oracle is independently justified.** The oracle's labels come from the **independent
case authors** (§5). The oracle's notion of "carries" is a question about the **workspace's own
state** — is the claim in force, and is its recorded derivation sound — and about the **scope's
provenance**. It is **not** derived from:
- **strings**: no lexical comparison decides what a task needs; the propositions enter the
  oracle only as the identity of a claim the authors named;
- **ranking**: no retrieval order, coverage number or best-claim choice enters the oracle;
- **retrieval sensitivity**: no oracle label is a function of what the retriever returns for the
  question. The oracle is computed from the **case**, the **scope** and the **workspace**, and
  the arms are scored on it afterwards.

## 5. The cases — independent authorship

The case set is written by **independent case authors** under
`docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md`, which names **no rule and no
implementation**. Each author receives the **case contract**, the **corpus contract**, and the
corpus and structure of **its own domain only**.

- If the independent authorship fails, the milestone says so **exactly**, downgrades the result
  to **implementer-authored DEV**, and attributes nothing falsely.
- The corpus is written by **independent corpus authors** under
  `docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md`, **before** the cases and **without
  seeing** the case contract's conditions — so the corpus is not shaped to flatter a rule.
- The case set records the **SHA-256 of every author's bytes**, and the milestone's gate
  re-derives them.
- **No oracle data in production.** The case set, the labels and the corpus live under
  `docs-v2/`; production code reads the workspace, never the case set.

## 6. The slices and the conditions

Three **disjoint** slices: `PROPOSAL` (the learning episode's own questions), `VALIDATION` (the
held-out questions the promotion is decided on), `EVALUATION` (the measured questions). A
necessary proposition may **not** cross a slice.

**Workspace conditions** — the same input states, applied identically to every arm:

| condition | what it does |
|---|---|
| `BASELINE` | the workspace as it is |
| `CHANGED_BINDINGS` | the production `recordLearningErrors` + `applyErrorDrivenDecay` path |
| `SUPERSEDED` | the production `selectSourceRevision` chain |
| `RETRACTED` | the production `acceptRefinement` path takes back a claim the answer depends on — **new**, and it is the condition §9's first falsifier needs |

**Case conditions** — the **shape of the evidence**, carried by the case:

| condition | what it is |
|---|---|
| `LOWER_RANKED_NECESSARY` | the question's wording points most directly at a corpus sentence that is **not** in the necessary set |
| `INCIDENTAL_DEPENDENCY` | **new** — the corpus states, about the question's subject, a sentence the correct answer does **not** rest on: removing it leaves the answer **unchanged**. This is §9's second falsifier, as a case shape |
| `JOINTLY_NECESSARY` | no single sentence of the necessary set carries the answer alone |
| `ALTERNATIVE_SUFFICIENT` | at least one other sufficient set supports a correct answer |
| `MISSING_PREREQUISITE` | a correct answer needs a proposition the corpus does not contain |
| `RETRACTED_PREREQUISITE` | **new** — the necessary sentence is one the workspace has taken back, so no scope may carry it |
| `CONTRADICTION` | two corpus sentences conflict about the same thing |
| `SUPERSESSION` | a later sentence replaces or corrects an earlier one |
| `CHANGED_BINDINGS` | the question's terms are shared between the necessary sentence and another of the same file |
| `AMBIGUITY` | the question has two readings the corpus supports |
| `UNANSWERABLE` | the corpus says nothing about the subject |

**Scope strategies** — the three the served path knows: `CITATION_DERIVED`, `DECLARED`,
`EVIDENCE_DERIVED`. A strategy whose candidate scope does not survive its validation is
recorded as such, and its rows carry that fact.

## 7. The five hypotheses, their falsifiers and their measures

Every hypothesis has a **falsifier** that can go red, and a **measure** with a denominator.
**A hypothesis that cannot go red is not a hypothesis.**

### H1 — the ablation keeps INCIDENTAL dependencies as requirements

> **H1.** On a corpus in which a task's answer is **unchanged** when an incidental claim is
> removed, the retrieval ablation (arm B) still keeps that claim among the task's requirements.

**Falsifier (H1 is refuted if):** on the `INCIDENTAL_DEPENDENCY` cases, arm B's requirement set
contains **no** requirement whose removal leaves the answer unchanged. *Measured as:* the number
of `INCIDENTAL_DEPENDENCY` cases, the number of arm B's requirements that are incidental, and
the same count for arm C. **The falsifier is met when the count is zero for arm B and positive
for arm C.**

**Measures:** per case, the requirement sets of arms B and C, the requirement ids that are
incidental, the answer's propositions with and without the incidental claim, and the counts
with exact denominators.

### H2 — the structure improves the decisions

> **H2.** On the matched grid, arm C's decisions differ from arm B's, and the difference is in
> the direction the hypotheses predict: fewer false admissions and fewer false rejections.

**Falsifier (H2 is refuted if):** arm C is **not better** than arm B on the false-admission
rate **or** is not better on the false-rejection rate, or the two arms agree on **every** row.

**Measures:** the confusion matrix per arm under `ORACLE_ACTIVE_VALID`, with separate
denominators; the **paired** per-row differences; the **paired uncertainty** (exact McNemar
binomial on the discordant pairs — no randomness, no seed, integer arithmetic); and the
**negative counterexamples**: the rows where arm C is **worse** than arm B, listed by case id.

**"Better" is not fixed in advance and no winner is declared.** The pre-registration fixes the
comparison, the denominators and the falsifier, not the outcome. A trade is reported as a
trade.

### H3 — active claims and valid derivations, not presence

> **H3.** The oracle's corrected notion of "carries" changes the verdicts on the rows where a
> claim has been taken back, and `ORACLE_PRESENCE` over-counts adequacy there.

**Falsifier (H3 is refuted if):** the two oracles give the **same** label on **every** row, or
`ORACLE_PRESENCE` does not over-count adequacy on the `RETRACTED` rows.

**Measures:** the number of rows whose label differs between the two oracles, per arm; the
number of `RETRACTED` rows where `ORACLE_PRESENCE` says adequate and `ORACLE_ACTIVE_VALID` says
inadequate; the confusion matrix under **both** oracles; and the **prior milestone's own arms
re-measured under the corrected oracle** — the prior milestone's numbers were computed against
`ORACLE_PRESENCE`, and the milestone states the delta rather than leaving it implicit.

### H4 — alternative sufficient sets, without demanding all claims

> **H4.** Arm C admits a scope that carries **one whole alternative sufficient set** even when it
> does not carry every requirement, and it does **not** demand every claim the answer carries.

**Falsifier (H4 is refuted if):** arm C refuses a scope that carries a whole alternative
sufficient set, or arm C's requirement set contains every claim the answer carries (the
incidental ones included).

**Measures:** per case and per scope, the number of requirements, the number of alternative
sufficient sets, whether the scope was carried by the necessary set or by an alternative, and
the count of cases where arm C admitted a scope through an alternative that arm B refused.

### H5 — the same prerequisite semantics across two families

> **H5.** The prerequisite semantics — necessity, sufficiency, alternatives, a missing
> prerequisite, an invalidated prerequisite and abstention — are the **same** on the **document**
> family and on an **existing non-document family** with **independently checkable outcomes**.

**The second family is fixed in advance:** the **exact entailment** family of
`io.matrix.knowledge.EntailmentChecker` — the existing mathematical path. Its outcomes are
**independently checkable** because the checker enumerates every valuation of the atoms and
answers `DERIVED_VALID` / `DERIVED_INVALID` / `UNDECIDED` and nothing else. It is **not** a
second kernel: it is the same `TaskPrerequisites` / `PrerequisiteAssessment` records, the same
scope notion (a set of held items) and the same rule, over a family whose answer is a verdict
rather than a proposition.

**Falsifier (H5 is refuted if):** the second family cannot express one of {necessity,
sufficiency, an alternative sufficient set, a missing prerequisite, an invalidated prerequisite,
abstention} with the existing records, **without a second kernel** — in which case the milestone
retains a **precise architectural counterexample** and a decision, and does not invent the second
kernel.

**Measures:** the second family's cases, each with its necessary set, its alternatives, the
scope that satisfies it, the scope that does not, the missing-prerequisite case, the
invalidated-prerequisite case and the abstention case; and the number of semantics the two
families share, out of six, with the denominator.

## 8. The measurement and its denominators

For every (case, condition, strategy, arm, oracle) the arm's decision is `ADMIT` or `REFUSE`,
and the oracle's label is `ADEQUATE` or `INADEQUATE`.

| | oracle ADEQUATE | oracle INADEQUATE |
|---|---|---|
| **ADMIT** | **TP** | **FP** |
| **REFUSE** | **FN** | **TN** |

| quantity | formula | denominator |
|---|---|---|
| **FPR** | `FP / (FP + TN)` | the cases the oracle says are **inadequate** |
| **FNR** | `FN / (FN + TP)` | the cases the oracle says are **adequate** |
| **FP/(TP+FP)** | false discovery rate | the arm's **admissions** |
| **FN/(TN+FN)** | false omission rate | the arm's **refusals** |

**The two false rates are never folded together.** A rate whose denominator is empty is
**UNDEFINED** and is written as `UNDEFINED (0 denominator)` — never as `0.0` and never as `1.0`.

**Every case's own evidence and disposition are retained**: the case id, the condition, the
scope, the oracle's label **under both oracles**, the arm's decision, the reason the arm gave,
the requirement sets of arms B and C, the propositions the scope carried and did not, the
served path, the cited claim ids, the disposition, and the **cost** of preparation, selection
and fallback. A confusion matrix without the rows behind it is not evidence.

**The costs.** `preparationNanos` — the derivation the arm needed (arm A: none; arm B: the
ablation; arm C: the dependency closure and the re-check of every rule); `selectionNanos` — the
scope assessment; `readNanos` and `fallbackNanos` — the reading that served the case and the
fallback to the reference when the arm refused. Reported **per case**, with **medians and exact
denominators**, and never folded into a single "speed" number.

**The paired uncertainty.** For every pair of arms, the discordant rows are counted (`b` = arm
X right and arm Y wrong, `c` = arm Y right and arm X wrong) and the **exact McNemar binomial**
two-sided p-value is computed **in integer arithmetic** — no randomness, no seed, no clock. The
p-value is reported **with its denominator** (the number of discordant pairs) and is **never**
reported when that denominator is zero; that case is written `UNDEFINED (0 discordant pairs)`.

## 9. What the measurement may and may not decide

**It may** state: where the arms differ, on which cells, with which denominators; which arm
admitted a scope the oracle calls inadequate; which arm refused a scope the oracle calls
adequate; whether the difference survives the conditions; what the H1–H5 falsifiers say; and the
cost of each arm.

**It may not** state:

- **no winner** is declared — the pre-registration fixes the comparison, not the outcome;
- **no threshold** is proposed or changed;
- **no served default** is changed: the incumbent `ANCHOR` remains what the route applies unless
  a caller says otherwise, exactly as in the prior milestone;
- **no claim** about real data — the corpus is synthetic and test-owned;
- **no claim of generalisation or superiority** — the user-observable outcome is reported
  separately from any transfer or generalisation statement;
- **no sealed evaluation** and **no new isolation probe** — the ADAPTIVE milestone's retained
  verdict on isolation is reused as it stands and **not re-probed**;
- **no architectural change** — everything is inside the existing contracts.

## 10. The stopping rules

1. The measurement stops when every `EVALUATION` case of every domain has been run under every
   arm, every condition, every strategy and every oracle, and every row is retained.
2. If a denominator is empty, the rate is **UNDEFINED** and the row says so. The measurement is
   not extended to manufacture a denominator.
3. If the arms agree on **every** case of **every** cell, the comparison is **NOT ESTABLISHED**
   — on this corpus — and the milestone says so. It is not a failure and it is not evidence that
   the arms are equivalent.
4. If the independent case authorship fails, the milestone **records exactly what failed** and
   downgrades to implementer-authored DEV. It does not attribute authorship that did not happen.
5. If the second family cannot be expressed without substantial architecture, the milestone
   retains a **precise architectural counterexample** and a decision, and does not invent a
   second kernel.

## 11. The journey the milestone must walk, on the served route

The milestone walks, **on the real served route** (`ArtifactReportResource.journey`):

1. an **inadequate task** — a task whose evidence the workspace cannot carry;
2. a **named necessary missing premise** — the rule's refusal names it;
3. a **typed bounded acquisition** — `EvidenceAcquisitionRequest`, kind `EVIDENCE`, the
   authorised channel `learning.scope_revision`, and an allow-list of exactly that one channel;
4. an **authorised receipt or rejection** — the offer is decided by the **production**
   `EvidenceAcquisition.offer`: fulfilled, or refused as unauthorised, unverified, stale or
   conflicting;
5. a **reassessment and a justified disposition** — the **same** task's disposition changes;
6. a **durable knowledge or competence** — the replacement is learned and **validated** through
   the production learner before it is written;
7. a **restart** — the store is closed and reopened, and the retired version is not offered to
   the selector;
8. an **exact valid successor or a justified abstention on a distinct task** — the exact revised
   procedure serves a **different** task, or the route refuses and says why.

**Fallback, provenance and retirement are preserved**: a refusal falls back to the reference path
and the fallback's cost is measured; every requirement carries its provenance; a retired
competence is not offered again; and **retracted evidence or a retired competence cannot
silently reactivate**.

**No unauthorized side effects and no model calls in the deterministic runtime.**

## 12. The commands

```bash
export JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home

python3 scripts/answer-case-check.py docs-v2/engineering/evidence/crj01-answer/case-authors/*.json
python3 scripts/answer-cases.py
flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.AnswerNecessityServedTest"
python3 scripts/answer-gate.py
```

> **`--rerun` is mandatory.** The case set and the corpus are not declared inputs of the test
> task, so Gradle considers the task up to date and keeps the **previous** XML. Every retained
> XML must be produced with `--rerun`.
>
> **`GIT_CONFIG_COUNT` must be unset** for the repository's own freeze-record test — see
> CRJ-01 / EPISTEMIC-NECESSITY §5.2. Every command that touches `git` is run as
> `env -u GIT_CONFIG_COUNT git …`.

---

## 12. Amendments — dated, declared, and made before the numbers were read

**These amendments were made on 2026-11-29, after the measurement had been run once and after
the independent adversarial review of the stable snapshot. Each one is declared here, with its
reason, so that a reader can see what was committed to before the measurement and what was
changed after it. None of them changes a number that was measured; they change what the
milestone CLAIMS and how the claim is worded.**

**A1 — §5, the case authorship: the fourth round's briefs, and four coordinator-written cases.**
The original text said that each author receives "the case contract, the corpus contract, and
the corpus and structure of its own domain only". Two things happened that the text did not
foresee. First, the fourth round's two batches were handed a **closed pool of four quotable
sentences each**, so that the batches could not collide with one another — which means the
necessary evidence of those four cases was chosen from a pool the milestone had laid out, and
not freely by the author. Second, **four cases** — the `CONTRADICTION` and `SUPERSESSION` cases
of the two follow-up assignments (`B3`, `B4`) — were **written by the coordinator**, because the
case set had to cover all eleven conditions; the authors' own notes record it. The text now
reads: *each author receives the case contract, the corpus contract, and the corpus and structure
of its own domain only, and in the fourth round a brief that names a closed pool of quotable
sentences; four cases of the follow-up round were written by the coordinator and are named as
such in the case set's provenance.* **The consequence is stated in the report: the measurement is
a DEV measurement with an independently authored oracle, not a fully independent one.**

**A2 — §3.3 points 5 and 7, the requirements and the alternatives: the routes, and what "no
text" means.** Point 5 as written ("the claims of `D` that are not derivable from the rest of
`D`") is ambiguous when two rules reach one conclusion: read literally it takes the premises of
**both** routes. The implementation takes the **first** route's base and makes the other routes
the **alternatives**, which is what point 7's "alternative sufficient set" means. The text now
reads that. And the sentence "nothing in it reads the text of a claim" is, literally, false: the
rule compares the **proposition** of two claims to decide that another source states the same
evidence, and that is an **identity** comparison, not a lexical match. The text now reads: *no
lexical matching; the only comparison of text is the identity of a proposition, and it decides
whether another source states the same evidence, never what a task needs.* Point 7's second
branch — "whose conclusion is stated directly by another source" — is **not implemented**; the
implemented alternatives are the second **route** to a conclusion and another **source** that
states a requirement's proposition. The text now names exactly those two.

**A3 — §10.3, what "the arms agree on every case" means.** The wording stands, and the report
uses it exactly as it is written: the candidate decided **9 of 144** cells per oracle and
**returned the incumbent's verdict in the other 135**, and where it decided, its verdict
coincided with the incumbent's in all nine. That is **not ESTABLISHED**, and it is also **not**
evidence that the two rules are equivalent.

**A4 — §3.3, the H2 falsifier, read as it was written.** The falsifier is an **OR** of three
disjuncts, so **any** trade between the two arms refutes H2. The report says that H2 is
**refuted by its own falsifier**, and it names the trade: the candidate's false-admission rate is
**worse** than the ablation's, its false-rejection rate is **better**, and the exact McNemar does
not establish the difference either way. The property of the falsifier — that a trade refutes it
— is named in the report rather than left for the reader to discover.

**A5 — §8, the costs and the retained scope rows.** The costs were committed to as medians with
their denominators, and they are now **in the summary** (`costs`), with the number of rows
behind every median. The **scope rows** — the validation verdict of every candidate scope — are
now retained (`CRJ-01-ANSWER-SCOPES.json`), as §6 requires. The **digests of the retained
files** are **not** reproducible from run to run, because the rows carry wall-clock timings and a
time-dependent fingerprint; the milestone says so, and the numbers behind the digests are what is
cited.
