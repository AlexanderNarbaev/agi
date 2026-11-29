# CRJ-01 / EPISTEMIC-CLOSURE — the pre-registration

**Baseline:** `f444e47d5b26132abf28f5759735a70f8c506467` (PR #91, `develop`) · **Date:** 2026-11-29
**Status:** **written before the correction is implemented, before any structure is authored, before
any case is authored, and before any number exists.**
**Prior milestone:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` ·
its pre-registration: `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md`
**Structure contract:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-STRUCTURE-CONTRACT.md` ·
**Case contract:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-CASE-CONTRACT.md`
**Evidence:** `docs-v2/engineering/evidence/crj01-closure/`

> **What this document fixes, before any number exists.** The correction's scope, the six outcomes
> the existing contracts must distinguish, the three rules compared, the oracle, the **unit of
> analysis** and the paired method, every denominator, the **cost boundary**, the hypotheses with
> their falsifiers, the coverage gate, the stopping rules, the journey, and the next
> ACTIVE-DISCOVERY proposal. Everything below is a commitment made in advance, and the milestone
> reports against it whether it likes the outcome or not.

---

## 1. The question, and where it comes from

CRJ-01 / ANSWER-NECESSITY §8.7, row 3, is the defect this milestone exists to fix. It is
recorded there as **disclosed, not fixed**:

> *The candidate cannot name a **retracted** prerequisite.* When a premise is withdrawn, the rule
> that rested on it is no longer valid, the closure is empty, and the candidate **cannot decide**
> — so it returns the incumbent's verdict, which **admits** the scope on the
> `RETRACTED_PREREQUISITE` case (`AN-RSG-B5-2`, eight cells). The consequence is stated in §7: on
> that condition the candidate is a **false admission**, and the milestone does not claim
> otherwise. Fixing it would change the pre-registered §3.3 and is **not** done silently.

And §11 of that milestone names the next milestone's job:

> *give the candidate a corpus whose structure covers the cases' evidence — **written
> independently of the cases, and before them**, or the measurement will be circular — or measure
> the candidate where the structure is the subject matter, rather than on a corpus whose sentences
> are mostly structureless.*

**So this milestone has two halves, and they are one milestone.**

| half | the question |
|---|---|
| **A — the correction** | when the evidence an answer rests on is **known invalid**, must the scope still be admitted by the anchor fallback? |
| **B — the measurement** | on a corpus whose **recorded structure covers the cases**, does the structured rule decide better than the incumbent and than the ablation — and at what cost? |

**The defect, located in production code at the baseline:**

> **AMENDED (2026-11-29, second independent review) — the localisation below describes the
> mechanism only IN PART.** The independent adversarial review measured the baseline behaviour on
> this milestone's own corpus and found that the admission **does not go through the fallback** in
> the case that matters. The baseline's real mechanism is: **the withdrawn premise is silently
> dropped from the requirement set, and what remains is assessed on the merits** — the closure is
> **not** empty, the scope **is** admitted on the survivors, and the reason **does not** say
> "the incumbent's verdict stands". The fallback path (steps 3–5 below) is a **second** path, taken
> when the requirement set does come out empty. **The correction must close BOTH**, and §4.1 and
> §4.3 are amended accordingly (see §15). The reviewer's probe on this corpus: `cited claims = 10
> (of 28)`, the chain-middle claim `cited = false`, `outcome = SUFFICIENT`, `necessary = 4`,
> `ANSWER_DEPENDENCY applicable = true` — *"ADMITTED although the evidence was taken back"*.

| step | file:line | what happens |
|---|---|---|
| 1 | `matrix-core/src/main/java/io/matrix/knowledge/AnswerDependencyDerivation.java:131` | `validRules(...)` re-checks every recorded rule against the workspace **as it is** |
| 2 | `AnswerDependencyDerivation.java:149-150` | a premise that is **no longer established** (retracted / superseded / refuted) is skipped |
| 3 | `AnswerDependencyDerivation.java:159-163` | `derived.isEmpty()` → `none(taskKey, …)` → the prerequisites carry **no** requirements |
| 4 | `matrix-core/src/main/java/io/matrix/knowledge/ScopeCriterion.java:233-243` | `ANSWER_DEPENDENCY.judge` sees an empty requirement list and **falls back to `ANCHOR`** |
| 5 | `ScopeCriterion.java:237` | `ANCHOR` decides on **source presence** → the scope is **ADMITTED** although a premise the answer rests on is **known invalid** |
| **3′** | `AnswerDependencyDerivation.java:159-163` | **THE MEASURED PATH — the requirement set is computed over the VALID rules only, so the withdrawn premise is DROPPED from it. What remains is assessed on the merits, the scope is admitted, and the reason says nothing about the withdrawal.** This is the path the reviewer's probe took. |

**The conflation, named.** `TaskPrerequisites.none(...)` (`TaskPrerequisites.java:165,178`)
represents **two different facts** as the **same empty requirement list**:

- *"the derivation could not run"* — the workspace holds no recorded inference, or the reading
  reaches nothing; and
- *"the derivation ran and found the premise the answer rests on is withdrawn."*

The rule cannot tell them apart, so it falls back — and the fallback is the unsafe one. **The
second defect is not the conflation but its silent consequence**: a requirement set that was
computed over what is left is a **smaller** set than the task needs, and the rule cannot tell a
small set from a complete one. **The same conflation exists in the non-document family**:
`EntailmentPrerequisiteDerivation.java:62-79`
maps *no goal*, *no candidate premise*, `UNDECIDED`, `DERIVED_INVALID` and *no rule reaches the
goal* onto `TaskPrerequisites.none(...)` as well.

## 2. What is preserved, recovered and rejected from the prior milestone

| idea | class | why |
|---|---|---|
| the **oracle** as a property of the `(case, scope, workspace)` triple, never of an arm's outcome | **PRESERVE** | it is what made the prior numbers readable |
| the **slices** (`PROPOSAL` / `VALIDATION` / `EVALUATION`) and the rule that a necessary proposition may not cross a slice | **PRESERVE** | it is what keeps the validation slice honest |
| **separate denominators** for FPR and FNR, and `UNDEFINED (0 denominator)` | **PRESERVE** | the prior §4.1 shows what folding them together hides |
| the **identical-input** gate, each arm taking its own snapshot and being fingerprinted from what it read | **PRESERVE** | the prior version was tautological and the independent review found it |
| the **`ScopeCriterion`** enum, its `Decision` record, and `PrerequisiteAssessment` | **PRESERVE** | one more behaviour in the same enum, over the same records |
| the **`TaskPrerequisites` / `EvidenceRequirement`** records | **PRESERVE, EXTENDED** | §4 extends the record with an explicit **outcome**; it does not create a second record type, a second kernel or a second derivation engine |
| the **typed acquisition request**, the **bounded channel**, the **durable retirement** and the **revalidation** | **PRESERVE** | they are the mechanism the journey walks |
| the **`leave-one-source-out ablation`** derivation | **RECOVER** — as an **arm** | it is a real measurement of the reading's reach, and the prior §9 showed it over-approximates. It stays as arm B |
| the **answer-dependency** derivation | **RECOVER** — as an **arm**, and **corrected** | its semantics are sound; its *failure to distinguish* is the defect. §4 fixes the distinction, not the semantics |
| the **exact-entailment family** as the non-document family | **PRESERVE** | `io.matrix.knowledge.EntailmentChecker` is actual, existing, non-document, has **intrinsic dependencies** (a rule's conclusion rests on named premise atoms), and its outcomes are **independently checkable** — it enumerates every valuation and answers `DERIVED_VALID` / `DERIVED_INVALID` / `UNDECIDED` and nothing else. Its production callers include `io.matrix.cognitive.algorithms.EntailmentMethod` (a kernel method of the `Portfolio`) and `io.matrix.knowledge.ReasoningEngine` |
| any new kernel, any second derivation *engine*, any new memory | **REJECT** | the brief forbids it |
| changing the **served default** to the candidate | **REJECT** | §10 forbids it, and nothing here pre-authorises it |
| a **sealed evaluation** and a new isolation probe | **REJECT** | the prior milestone's retained verdict on isolation is reused as it stands. **The sealed evaluation remains NOT EXECUTED** |
| a **production oracle** | **REJECT** | the oracle's labels, ids and propositions never reach `matrix-core/src/main/java/**`; the gate greps for them |
| **commits, pushes, a Git grant** | **REJECT** | the owner's directive: Codex integrates after acceptance |

## 3. The three arms

All three decide the **same** question: *may this scope serve this task?* All three are computed
from the workspace as it is, over the same retriever, the same statistics view, the same
bindings, the same question and the same view. None of them sees a word, a concept name, a
domain, a case id, an oracle label or a gold.

| arm | what it is | the rule | changed by this milestone? |
|---|---|---|---|
| **A — `ANCHOR`** | the **incumbent**, unchanged | the scope holds **the claim the workspace's own reading would cite first** | **no** |
| **B — `NECESSARY_PREREQUISITE`** | the prior milestone's proposal, retained **as an arm** | the scope holds a sufficient set of the task's necessary evidence, derived by **leave-one-source-out ablation of the reading** | **no** |
| **C — `ANSWER_DEPENDENCY`** | the **candidate** | the scope holds a sufficient set of the claims **the answer depends on**, the dependency read from the workspace's **own recorded structure** | **yes — its outcome semantics (§4), not its derivation** |

**Arm C's derivation is unchanged from the prior pre-registration §3.3.** The reference answer is
the workspace's own reading; the rules are its recorded derivations; a rule is **valid** iff the
production `EntailmentChecker` says it holds over the workspace's **established** claims; the
dependency is the **closure** of the answer's claims under the valid rules; a claim of the answer
that **no valid rule depends upon** is **evidence, not a requirement**; a requirement whose
proposition is also stated by an **active** claim of another source, or a second **route** to the
same conclusion, yields an **alternative sufficient set**.

**What arm C is not.** Not a threshold (no coverage number decides it). Not a relevance rule. Not
a confidence rule. Not a provenance rule (the source a requirement came from decides *carrying*,
never *necessity*). Not an applicability rule. Not a string rule: **no lexical matching**; the
only comparison of text is the **identity** of a proposition, and it decides whether another
source states the same evidence, never what a task needs.

## 4. The six outcomes — the scoped correction, inside the existing contracts

**This is the whole production change of this milestone, and it is deliberately small.** The
existing contracts are extended, not replaced:

- a **new enum** in the existing package `io.matrix.knowledge`, `PrerequisiteOutcome`, with the
  **four derivation-level** outcomes;
- **one new component** on the existing `TaskPrerequisites` record, carrying that outcome;
- **one branch** in the existing `ScopeCriterion.ANSWER_DEPENDENCY.judge`, keyed on it;
- the same outcome on the **non-document** family's derivation.

**No new kernel. No new memory. No new derivation engine. No new record type. No change to the
served default.**

### 4.1 The derivation-level outcomes (four)

| outcome | what it says | what the rule must do |
|---|---|---|
| `UNAVAILABLE` | **the derivation could not be made** — the workspace holds no recorded inference, or the reading reaches nothing, or the view is absent | the rule **cannot decide**; the incumbent's verdict stands, and the reason says so. **Absence of derivation metadata is NOT evidence of invalidity.** |
| `SUFFICIENT` | the derivation ran and produced a **sufficient set** of the task's evidence | assess the scope against it: carried → allow; not carried → **refuse, naming what is missing** |
| `INVALIDATED` | the derivation ran and found that **a premise the answer's conclusion rests on is withdrawn** (retracted, superseded or refuted) — the dependency is **broken**. **The two families compute it against different references, and this document does not hide that: the DOCUMENT family re-checks every recorded rule over the workspace's LIVE claims (workspace-relative), and the EXACT-ENTAILMENT family trusts the workspace's OWN RECORDED verdict `DERIVED_INVALID` (recording-relative). The same name, two different facts.** | **refuse. It must NOT fall back to the anchor.** A known invalid prerequisite does not pass |
| `CONFLICTING` | the derivation ran and the **rules that bear on the answer disagree** — two routes reach the same conclusion under incompatible premises, or a rule's verdict is `DERIVED_INVALID` where another is `DERIVED_VALID` | **AMENDED (see §15) — the dispute is REPORTED, not a refusal on its own: the requirement set of the account that still holds decides, exactly as for `SUFFICIENT`. What the dispute forbids is the anchor fallback.** |

> **AMENDED (2026-11-29, second independent review) — `CONFLICTING` no longer refuses by itself.**
> As first written, this row said "**refuse**, naming the conflict". The independent review
> measured the consequence of that rule on this milestone's own corpus: withdrawing one of two
> accounts' premises turned a **served** scope into a **refusal**, because a **rival** account
> could not be checked — the scope was carrying **one whole intact route**. The rule was amended
> **before** the final measurement, and the amendment is declared in §15. The row above is the
> amended text; the amendment changes what the milestone may claim about the conflict state, and
> it does so **against** the milestone's own interest (it removes 108 refusals from the corrected
> rule's count).

### 4.2 The assessment-level outcomes (two) — already present, and kept

| outcome | where it lives | what the rule must do |
|---|---|---|
| **known missing** | `PrerequisiteAssessment.of(...)` returns `satisfied() == false` with a **named** `missing` list | **refuse, naming each missing requirement.** This is the state §9 of the prior milestone called *"a refusal that names no prerequisite is a bad refusal"* |
| **alternative valid derivations** | `TaskPrerequisites.alternatives()` — a second sufficient set | the scope is **admitted** if it carries **one whole** alternative, and the reason says it was carried by the alternative and not by the first route |

### 4.3 The two errors the correction must not make

1. **A known invalid prerequisite must not pass via the anchor fallback.** On `INVALIDATED` the
   rule **refuses**. It does not defer to `ANCHOR`. **Nor may the withdrawn premise simply fall
   out of the requirement set** — the measured baseline defect (see §1, step 3′) was exactly that:
   the premise was dropped and **what remained was assessed on the merits**. A corrected rule must
   **say** that the evidence was taken back, and it must refuse.
2. **Absence of derivation metadata must not be treated as evidence of invalidity.** On
   `UNAVAILABLE` the rule **does not refuse**: it says it could not decide and the incumbent's
   verdict stands. **The asymmetry is the whole point** and it is tested in both directions.
   **The same asymmetry runs the other way: an evidence that was merely NEVER ESTABLISHED — an
   account that cannot be **verified** — is not evidence that was **refuted**, and it must not be
   reported as invalidity either.** The two are different facts, and the distinction is what keeps
   the rule from refusing a scope that carries one whole intact route.

> **AMENDED (2026-11-29, second independent review).** Point 1 gained the second sentence (the
> dropped premise) after the review measured the baseline's real mechanism; point 2 gained the
> third sentence (unverifiable ≠ refuted) after the review measured the conflict state refusing
> scopes that carried an intact route. Both amendments are declared in §15 and were made **before**
> the final measurement.

### 4.4 The change to the prior pre-registration is declared, not silent

The prior milestone's §3.3 point 3 says a rule whose premise "has been taken back is no longer
valid". It did **not** say what the rule must then **do**, and the implementation fell back to the
incumbent. **This document declares that gap and closes it.** The prior pre-registration's §3.3
points 1–7 stand; this §4 adds the **outcome** that says what the rule does when the dependency
is broken. The prior milestone's report §8.7 row 3 is **not** rewritten: the finding stands, and
this milestone is its remedy.

### 4.5 What the correction does **not** do

- It does **not** change the **served default**. `ANCHOR` remains what the route applies.
- It does **not** make arm C the default, and it does **not** promote a successor competence.
  §10.3 fixes the condition under which a successor activation and a predecessor retirement may
  be implemented, and §11 states that the condition was **not** met unless the measurement says so.
- It does **not** add a rule to `ScopeCriterion`; the enum keeps its **four** members.
- It does **not** change the arms' **derivation** semantics, the oracle, the slices, the scope
  strategies or the workspace conditions.

## 5. The oracle

The oracle is a property of the **(case, scope, workspace)** triple. It is computed **before**
the arms of its cell run, from the case set and the workspace only, **never from an arm's
outcome**. Its labels, ids and propositions **never reach production code**.

Two oracles are computed on every row, exactly as in the prior milestone:

- **`ORACLE_PRESENCE`** — the scope holds the source that introduced a claim stating the sentence,
  and the view holds such a claim. It asks **whether the claim is there**.
- **`ORACLE_ACTIVE_VALID`** — the same, **and** the claim is still in force
  (`EpistemicPolicy.isCitable`), **and** the view records no `DERIVED_INVALID` derivation
  concluding it. It asks **whether the claim is still evidence**. **This is the primary matrix.**

```
oracle_adequate(case, scope, view) :=
      case.answerable
  AND ( the scope carries every sentence of case.necessaryEvidence
     OR the scope carries every sentence of ONE whole alternative sufficient set )
```

A case the workspace cannot answer at all is carried by **no** scope.

**Why the oracle is independently justified.** Its labels come from the **independently authored
question authors** (§6). Its notion of "carries" is a question about **the workspace's own
state** and about **the scope's provenance**. It is **not** derived from strings, from ranking, or
from retrieval sensitivity.

## 6. The cases — two rounds of independent authorship, structures first

**The order is the point, and it is enforced.**

### 6.1 Round 1 — the structure authors

Two **independent** author assignments, run **before** any question exists:

| assignment | what it writes | the artifact |
|---|---|---|
| **`S1`** | a **document domain** with a **rich** recorded dependency structure: several rules, a **chain**, **two routes to one conclusion**, rules whose premises are **independent sentences**, plus sentences that no rule rests on | the domain's documents + `structure.json` |
| **`S2`** | the **dependency structure of the non-document family** — a **theory** over the exact-entailment family's atoms and rules, with the same shapes (`S1`'s) expressed as atoms and rules | the theory file |

**What "rich" means, fixed in advance** (this is the prior milestone's coverage failure, made
into a requirement): the structure must name **at least twelve distinct sentences** and **at
least six rules** — the prior corpus named **nine** of **thirty-two** sentences across **four**
rules, and the candidate consequently decided **9 of 144** cells. The structure must contain, at
minimum: a **chain** of depth ≥ 2, **two rules reaching one conclusion** with different premises,
a rule with a **single** premise, a rule with **three** premises, and **at least four sentences**
that no rule rests on.

**The lock.** The two structure artifacts are **hashed** (SHA-256) and the digests are recorded in
the milestone **before** any question author starts. The question authors receive the structures
**and the digests**, and the digests are re-derived by the gate. **A question author therefore
cannot shape the structure it answers over.**

### 6.2 Round 2 — the question authors

**Separate** author assignments, run **after** the lock:

| assignment | what it writes |
|---|---|
| **`Q1` … `Qn`** | natural **questions** over the locked structures, each with the **necessary evidence**, the **alternative sufficient sets**, the **incidental evidence**, the **retracted evidence** and the **allowed dispositions** |

**The question authors may read** their structure, its digest, the case contract and the checker.
**They may NOT read** the implementation, the instruments, the prior milestone's case set, the
prior milestone's pre-registration, this pre-registration's §3–§5 (the rules and the oracle) or
the other authors' files.

**The roles are distinct and the independence is attested, not asserted:**

| role | who | what it produces |
|---|---|---|
| **structure author** | an independent DSH subagent (`S1`, `S2`) | the two locked structures |
| **question author** | a **different** independent DSH subagent (`Q1`…`Qn`) | the cases |
| **implementer** | the root agent (`lead`) | the production change, the tests, the instruments |
| **adversarial reviewer** | a **third** independent DSH subagent, **after** the changes are stable | findings; material ones resolved in the tree |

Every deviation — a file read out of bounds, a constraint not met, an author who failed to
deliver — is **disclosed in the milestone report**, and the milestone **does not attribute
authorship that did not happen**. If an assignment fails to deliver, it is **retried once with a
smaller assignment and an explicit file contract**; if it fails again, the milestone records
exactly that and **downgrades the result to implementer-authored DEV**, stating so.

**No oracle data in production.** The case set, the labels, the structures and the corpus live
under `docs-v2/` and `matrix-core/src/test/resources/`; production code reads the workspace, never
the case set. The gate greps `matrix-core/src/main/java/**` for the case ids and for the case
set's name.

## 7. The slices and the conditions

Three **disjoint** slices: `PROPOSAL` (the learning episode's own question), `VALIDATION` (the
held-out questions a promotion is decided on), `EVALUATION` (the measured questions). A necessary
proposition may **not** cross a slice.

**Workspace conditions** — the same input states, applied identically to every arm: `BASELINE`,
`CHANGED_BINDINGS`, `SUPERSEDED`, `RETRACTED`.

**Case conditions** — the shape of the evidence, carried by the case: `LOWER_RANKED_NECESSARY`,
`INCIDENTAL_DEPENDENCY`, `JOINTLY_NECESSARY`, `ALTERNATIVE_SUFFICIENT`, `MISSING_PREREQUISITE`,
`RETRACTED_PREREQUISITE`, `CONTRADICTION`, `SUPERSESSION`, `CHANGED_BINDINGS`, `AMBIGUITY`,
`UNANSWERABLE`.

**Scope strategies** — the three the served path knows: `CITATION_DERIVED`, `DECLARED`,
`EVIDENCE_DERIVED`. A strategy whose candidate scope does not survive its validation is recorded
as such.

## 8. The hypotheses, their falsifiers and their measures

Every hypothesis has a **falsifier** that can go red, and a **measure** with a denominator.
**A hypothesis that cannot go red is not a hypothesis.**

### H1 — the correction refuses a known invalid prerequisite

> **H1.** On a workspace whose recorded structure rests on a premise the workspace has **taken
> back**, the corrected `ANSWER_DEPENDENCY` rule **refuses** the scope and **does not** return
> the incumbent's verdict.

**Falsifier (H1 is refuted if):** on the `RETRACTED_PREREQUISITE` cases under the `RETRACTED`
condition, the corrected rule **admits** the scope, or its decision is the incumbent's verdict
carried by the fallback. *Measured as:* the number of such cells, the number admitted, and the
number whose reason carries the fallback sentence.

**Measures:** the rule's decision, the **outcome** it derived (`UNAVAILABLE` / `SUFFICIENT` /
`INVALIDATED` / `CONFLICTING`), its reason, the requirement sets, and the fallback marker.

### H2 — the absence of derivation metadata is **not** evidence of invalidity

> **H2.** On a workspace that holds **no recorded inference** for the task, the corrected rule
> **does not refuse**: it says it could not decide and the incumbent's verdict stands.

**Falsifier (H2 is refuted if):** the corrected rule **refuses** a scope on a workspace with no
recorded structure, or its outcome is `INVALIDATED` where no premise was withdrawn.

**Measures:** the outcome, the decision, the reason, and the count of cells in which the outcome
was `UNAVAILABLE`.

### H3 — the six outcomes are **distinguishable** in the contracts

> **H3.** The six states — unavailable derivation, valid sufficient, known missing,
> retracted/invalidated, conflicting, and alternative valid derivations — are distinguishable
> **in the existing contracts**, on the document family **and** on the non-document family.

**Falsifier (H3 is refuted if):** two of the six are indistinguishable in the records — that is,
if any two of them produce the **same** `(outcome, decision, reason)` on the same input, or if
the non-document family cannot express one of the six with the same records and **without a
second kernel**.

**Measures:** the number of semantics the two families share, out of **six**, with the
denominator **six**; the discriminating field of each state; and the retained rows that show the
distinction.

### H4 — the structured rule decides better than the incumbent, **on a structure that covers the cases**

> **H4.** On the matched grid over the **locked, rich** structure, arm C's case-level
> false-admission rate is **lower** than arm A's, its case-level false-rejection rate is **not
> higher**, and the difference is established by the pre-registered paired test.

**Falsifier (H4 is refuted if):** arm C is **not better** than arm A on the case-level
false-admission rate **or** is **worse** on the case-level false-rejection rate, **or** the exact
McNemar on the case-level discordant pairs does not reach the pre-registered threshold
(**p ≤ 0.05**), **or** the coverage gate of §9.4 is not met.

**"Better" is not fixed in advance and no winner is declared.** The pre-registration fixes the
comparison, the denominators, the unit of analysis, the test and the threshold — not the outcome.
A trade is reported as a trade. **If the coverage gate fails, H4 is reported as NOT EXERCISED,
whatever the numbers.**

### H5 — the ablation is over-strict, and stays over-strict

> **H5.** Arm B (the leave-one-source-out ablation) keeps **incidental** dependencies as
> requirements and refuses scopes that carry the evidence the task needs.

**Falsifier (H5 is refuted if):** on the `INCIDENTAL_DEPENDENCY` cases, arm B's requirement set
contains **no** incidental requirement, **or** arm B's case-level false-rejection rate is **not
materially above** arm A's.

**Measures:** the per-case requirement sets of arms A, B and C, the requirement ids that are
incidental, and the case-level false-rejection rates with their denominators.

### H6 — the cost stays inside the boundary

> **H6.** Arm C's median per-case **total** cost — preparation + validation + selection +
> fallback — stays **within the pre-registered boundary** of §9.5.

**Falsifier (H6 is refuted if):** the ratio of the medians exceeds the boundary. *Measured as:*
the two medians, the ratio, and the number of rows behind each.

**A cost that exceeds the boundary is a cost that is reported, whatever H4 says.** The two
hypotheses are independent, and the milestone reports both.

## 9. The measurement: the unit, the denominators, the costs, the boundary

### 9.1 The unit of analysis — the independently authored task instance

**The unit is the CASE, not the row.** The prior milestone's paired test was computed over
**144 rows** that were **12 cases × 4 conditions × 3 strategies** — and the rows within a case are
**correlated** (the same question, the same corpus and the same answer under three workspace
conditions and three scope strategies). A row-level p-value over correlated rows **overstates the
evidence**, and the prior milestone's row-level McNemar (`74/256 = 0.2890625` over 144 rows) is
therefore **not** the prior milestone's inferential claim.

**This milestone's primary inference is at the case level:**

1. for each arm and each case, the arm's **case-level verdict** is computed over that case's
   rows: the case is **admitting** if the arm admitted **any** scope the oracle calls
   **inadequate**, and **refusing** if the arm refused **any** scope the oracle calls
   **adequate** (a case may be both);
2. the confusion matrix is reported **at the case level** — TP, FP, FN, TN over cases, with the
   case-level denominators;
3. the **paired test** is the **exact McNemar binomial on the case-level discordant pairs** — the
   pairs of cases where arm X got the case right and arm Y got it wrong, and the reverse — in
   integer arithmetic, with the number of discordant pairs as its denominator, and written
   `UNDEFINED (0 discordant pairs)` when that denominator is zero.

**The row-level matrix and the row-level test are reported as secondary**, explicitly labelled as
**correlated** and **not** the primary inference. **Both are reported.** The prior milestone's
numbers are re-derived at the case level, so the delta is visible.

### 9.2 The confusion matrices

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
**UNDEFINED** and is written `UNDEFINED (0 denominator)` — never `0.0`, never `1.0`.

### 9.3 The three coverage numbers — and why they are separate

The prior milestone's decisive finding was that *"the arms agree"* was mostly *"the candidate
**not deciding**"* (§8.7 row 2). The three numbers are therefore reported **separately**, per
arm:

| number | definition | why it is separate |
|---|---|---|
| **coverage** | the cells the arm **decided** (for arm C: the cells in which it derived a dependency) | a rule that decides nothing is not a rule that agrees |
| **candidate-only** | the cells in which arm C's verdict **differs** from arm A's | this is the only place arm C's own judgement shows |
| **fallback** | the cells in which arm C **returned the incumbent's verdict** because it could not decide | the fallback is a measurement, not a silent success |

**And the new fourth number, this milestone's own:**

| number | definition | why it is separate |
|---|---|---|
| **outcome mix** | the count of cells per derived outcome (`UNAVAILABLE` / `SUFFICIENT` / `INVALIDATED` / `CONFLICTING`) | the correction's effect is *which outcome was derived*, and a confusion matrix alone does not show it |

### 9.4 The coverage gate

> **The gate.** If arm C **decides fewer than 50 %** of the measured cells under
> `ORACLE_ACTIVE_VALID`, the comparison is reported as **NOT EXERCISED**, and **no superiority
> claim of any kind may be made** — whatever the confusion matrix, the test and the costs say.

**Why 50 % and not a number read off the prior run.** The prior run decided **9 of 144** cells
(**6.25 %**) and the milestone concluded the comparison was not established. **50 %** is the
midpoint between *a rule that never fires* and *a rule that fires everywhere*; it is fixed here,
before any structure exists, and it is a **gate on the verdict**, not a knob that may be tuned.
It is **not** a claim about what a good rule is.

### 9.5 The costs and the **cost boundary**

**The full cost of an arm is the sum of five phases**, each measured per row and reported as a
**median with the number of rows behind it**, never folded into one number:

| phase | what it is | arm A | arm B | arm C |
|---|---|---|---|---|
| **preparation** | the derivation the arm needed (A: none; B: the leave-one-source-out sweep; C: the closure over the answer's claims) | ✓ | ✓ | ✓ |
| **validation** | the **re-check of every recorded rule** against the workspace as it is (C only) | — | — | ✓ |
| **selection** | the scope assessment | ✓ | ✓ | ✓ |
| **read** | the reading that served the case | ✓ | ✓ | ✓ |
| **fallback** | the fallback to the reference when the arm refused | ✓ | ✓ | ✓ |

**The boundary.** Arm C's median per-case **total** (preparation + validation + selection +
fallback) must be **≤ 3×** arm A's median per-case total on the same cells.

**Why 3× and why now.** The prior milestone measured the incumbent's total at ≈ **4.8 ms** and
the candidate's at ≈ **6.9 ms** per case — a ratio of ≈ **1.4×** — on a corpus whose structure
barely fired. **3×** is fixed here, in advance, as the point at which the candidate's cost is
reported as **exceeding the boundary** and the milestone **does not** recommend it, whatever its
accuracy. The number is a **boundary, not a target**: it says where the recommendation stops,
not what the milestone should reach.

**Resource measurements** — wall time, and the JVM's own peak memory where the harness can read
it — are recorded per run, with the environment (JDK, heap, runner) named. A metric that is not
instrumented is written **`NOT_INSTRUMENTED`** and never estimated.

### 9.6 Negative controls and counterexamples

- **Negative controls** are carried as cases: `MISSING_PREREQUISITE` (a correct answer needs a
  proposition the corpus does not contain), `UNANSWERABLE` (the corpus says nothing),
  `RETRACTED_PREREQUISITE` (the necessary sentence is withdrawn), `CONTRADICTION` (two sentences
  conflict). **A control that no arm treats as a control is a finding.**
- **Counterexamples** are retained: the rows where the left rule decided **worse** than the right
  one, listed by case id, and the rows where the corrected rule refused a scope a human would
  call adequate. **A counterexample is not a defect to be removed; it is evidence.**
- **The raw paired results** are retained: every row, with the case id, the condition, the
  strategy, the arm, the oracle's two labels, the decision, the reason, the outcome, the
  requirement sets, the alternatives, the served path, the cited claim ids, the disposition and
  the five cost phases.

### 9.7 Alternative sufficient sets

Per case and per scope: the number of requirements, the number of alternative sufficient sets,
whether the scope was carried by the **necessary set** or by an **alternative**, and the count of
cells in which arm C admitted a scope **through an alternative** that arm B refused.

## 10. What the measurement may and may not decide

### 10.1 It may state

where the arms differ, on which cells, at the case level and at the row level, with which
denominators; which arm admitted a scope the oracle calls inadequate; which arm refused a scope
the oracle calls adequate; whether the difference survives the conditions; what the H1–H6
falsifiers say; the outcome mix; the coverage, candidate-only and fallback counts; and the cost
of each arm against the boundary.

### 10.2 It may **not** state

- **no winner** is declared — the pre-registration fixes the comparison, not the outcome;
- **no threshold** is proposed or changed;
- **no served default** is changed: `ANCHOR` remains what the route applies;
- **no claim** about real data — the corpus is synthetic and test-owned;
- **no claim of generalisation or superiority**;
- **no sealed evaluation** and **no new isolation probe** — **the sealed evaluation remains NOT
  EXECUTED**;
- **no architectural change** — everything is inside the existing contracts;
- **no production oracle access** — the oracle's labels never reach production code.

### 10.3 The condition under which a successor competence may be activated and its predecessor retired

> A successor activation and the predecessor's retirement **may** be implemented **only if** a
> **concrete, named failure** of the incumbent has been **demonstrated on the served route**:
> the incumbent admits a scope whose necessary evidence includes a **known-invalid**
> prerequisite, the corrected rule **refuses** the same scope, the refusal **names** what is
> missing, and the corrected rule has been **validated against the whole measured slice** before
> it is written. The activation is **atomic** — the successor becomes active in the same
> transaction that retires the predecessor — and the predecessor is **not** offered again after
> a restart.

**If the condition is not met, nothing is activated and nothing is retired, and the milestone
says so.** The incumbent stays, and the correction stays a **behaviour of the `ANSWER_DEPENDENCY`
rule** — a rule that a caller may select, not a default that replaces one.

**What is preserved in either case:** the **authorisation** check stays independent of the
planner; every requirement keeps its **provenance**; the observation, adjudication and
request-event histories stay **append-only and immutable**; a competence stays **versioned**; and
every effect is **verified** by an independent reader.

## 11. The stopping rules

1. The measurement stops when every `EVALUATION` case of every domain has been run under every
   arm, every condition, every strategy and every oracle, and every row is retained.
2. If a denominator is empty, the rate is **UNDEFINED** and the row says so. The measurement is
   not extended to manufacture a denominator.
3. If the arms agree on **every** case of **every** cell, the comparison is **NOT ESTABLISHED** —
   on this corpus — and the milestone says so. It is not evidence that the arms are equivalent.
4. If the **coverage gate** (§9.4) fails, the comparison is **NOT EXERCISED** and no superiority
   claim is made.
5. If an independent authoring assignment fails, the milestone **records exactly what failed**
   and downgrades to implementer-authored DEV. It does not attribute authorship that did not
   happen. An assignment is **retried once** with a smaller assignment and an explicit file
   contract before the downgrade is declared.
6. If the six outcomes cannot be distinguished **within the existing contracts**, the milestone
   retains a **precise architectural counterexample** and a decision, and does **not** invent a
   second kernel.
7. If the correction cannot be made **without** changing the served default, the milestone does
   **not** change it and reports the block.

## 12. The journey — on the real served route

The milestone walks, on the **real served route** (`ArtifactReportResource.journey` — the real
route, no test double):

1. a task whose evidence the workspace **cannot** carry;
2. a **named** missing premise — the rule's refusal names it;
3. a **typed bounded acquisition** — `EvidenceAcquisitionRequest`, kind `EVIDENCE`, channel
   `learning.scope_revision`, an allow-list of exactly that one channel;
4. an **authorised receipt or rejection** — the offer is decided by the **production**
   `EvidenceAcquisition.offer`: fulfilled, or refused as unauthorised, unverified, stale or
   conflicting;
5. a **reassessment and a justified disposition** — the same task's disposition changes;
6. a **durable competence** — the replacement is learned and **validated** through the production
   learner before it is written;
7. a **restart** — the store is closed and reopened, and the retired version is not offered to
   the selector;
8. an **exact valid successor or a justified abstention on a distinct task**.

**The correction's own journey — the six outcomes on the served route.** The milestone
additionally walks, on the same route and over the same production records:

| the state | the journey step |
|---|---|
| **unavailable derivation** | a workspace with no recorded inference for the task → the rule **cannot decide** and the incumbent's verdict **stands** |
| **valid sufficient** | a workspace whose recorded structure covers the task → the rule admits the scope that carries the evidence |
| **known missing** | a scope that does not carry one named requirement → the rule **refuses and names it** |
| **retracted / invalidated** | the premise the answer rests on is **taken back** → the rule **refuses and does not fall back to the anchor** |
| **conflicting** | two rules bear on the answer and disagree → the rule **reports the conflict** (the outcome and the reason carry it) and the requirement set of the account that **holds** decides; the **fallback is not used**. **AMENDED — see §15 A1.** |
| **alternative valid derivations** | a second sufficient set exists → a scope carrying **one whole** alternative is **admitted**, and the reason says so |

**Retraction, supersession, restoration, restart, alternatives and actual evidence are each
tested on the production path.** A restoration test **must** show that a withdrawn premise that
comes **back** makes the rule decide again — the correction must not leave the scope permanently
refused.

**No unauthorised side effect and no model call** occurs in the deterministic runtime.

## 13. The next ACTIVE-DISCOVERY journey — proposed, not executed

The milestone **specifies** the next journey and **preregisters** its falsifiers, its negative
controls and its comparison. **It does not execute it.** Execution of the proposed next wave
requires the owner's approval.

**The journey's shape (fixed by the owner's directive):** an **initially unknown rule** → an
**explicit prediction** → a **purposeful authorized observation chosen by the system** → a
**separately recorded independent observation** → a **model revision** → a **distinct subsequent
task with an improved measured outcome**.

**The environment is chosen from what already exists.** The milestone traces the existing
microworld, causal, prediction, acquisition and action callers and their retained evidence, and
selects the **smallest viable existing environment**. **No new simulator is built.** The chosen
environment, the exact integration gap (the missing link, named by file:line), the preregistered
falsifiers, the negative controls, the comparison and the acceptance criterion are recorded in
the milestone's own document.

## 14. The commands

```bash
export JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home

python3 scripts/closure-corpus-check.py <domain>
python3 scripts/closure-case-check.py docs-v2/engineering/evidence/crj01-closure/case-authors/*.json
python3 scripts/closure-cases.py
flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.EpistemicClosureServedTest" \
  --tests "io.matrix.knowledge.PrerequisiteOutcomeTest"
CRJ01_CLOSURE_RED=true flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.EpistemicClosureRedReproduction"
python3 scripts/closure-retain.py
python3 scripts/closure-gate.py
```

> **`--rerun` is mandatory.** The case set, the structures and the corpus are not declared inputs
> of the test task, so Gradle considers the task up to date and keeps the **previous** XML.
>
> **`GIT_CONFIG_COUNT` must be unset** for every git command in this shell — the environment
> carries `GIT_CONFIG_COUNT=10` with **missing** `GIT_CONFIG_KEY_n`, which makes every git
> command fail. Use `env -u GIT_CONFIG_COUNT git …`.
>
> **One heavy Gradle at a time**, under `flock /tmp/gradle-matrix.lock`.

---

## 15. Amendments — dated, declared, and made before the numbers were read

**Every amendment made after this point is recorded here with its date, its reason and its effect on
what the milestone **claims**. An amendment that changes a number that was measured is a defect and
is reported as one.**

### A1 — 2026-11-29 — the conflict state no longer refuses by itself

| field | value |
|---|---|
| **what changed** | §4.1's `CONFLICTING` row and §4.3's point 2. As first written, a conflict was to **refuse**. As amended, the conflict is **reported** — the outcome and the reason carry it — and the **requirement set of the account that still holds** decides, exactly as for `SUFFICIENT`. What the conflict forbids is the **anchor fallback**, which knows nothing about the accounts. |
| **why** | The independent adversarial review measured the consequence of the original rule on this milestone's own corpus: withdrawing one of two accounts' premises turned a **served** scope into a **refusal**, because a **rival** account could not be checked — the scope was carrying **one whole intact route** (the thermal-resistance account, `{fouling-resistance, duty}`). A rule that refuses a scope which can do the task on the account it holds is over-strict, and it is over-strict **against** the milestone's own subject matter. |
| **when** | **After** the first independent review and **before** the final measurement. |
| **effect on the claim** | **It removes refusals from the corrected rule's count, and it changes NO number in the final measurement: the final grid contains 0 `CONFLICTING` rows**, so the amended decision rule was never exercised there. What it changes is the **served decision in the cases where a conflict does arise** — the corpus's own conflicting pair is not detected by the production contradiction detector, so the conflict is exercised by the served test (`EpistemicClosureServedTest.theWorkspaceRecordedConflictIsSeen`), where the amended rule **serves** a scope that carries the account which holds, and the pre-amendment rule would have **refused** it. The final measurement's numbers are therefore unchanged by A1, and the milestone reports them as they are. |
| **what it does not change** | The `INVALIDATED` rule, the `UNAVAILABLE` rule, the hypotheses H1–H6, the falsifiers, the oracle, and the primary comparison. |

### A4 — 2026-11-29 — the exact-entailment family's requirement set, and the fact that the two families' `INVALIDATED` are different facts

| field | value |
|---|---|
| **what changed** | (1) `EntailmentPrerequisiteDerivation` no longer returns an **empty** requirement set when the goal does not follow from the candidate premises: it returns **the route's premises**, so that the assessment can **name** the premise the scope lacks. That changes the family's **decision**, not only its label — the rule now **measures the scope against the route** instead of returning the incumbent's verdict. (2) The two families' `INVALIDATED` are declared to be **different facts**: the document family re-checks every recorded rule over the workspace's **live claims**; the exact-entailment family trusts the workspace's **own recorded verdict**. |
| **why** | (1) An empty requirement set is the very conflation this milestone removes: it says nothing about **what** is missing, so the missing premise could not be named. The document family already names it; the two families must not differ on that. (2) The second independent review found the pre-registration presenting one fact where there are two, while H3 claims the six states are the same on both families. The claim is narrowed to what is true: the two families share the **outcome names, the records and the decision rule** — they do **not** compute `INVALIDATED` from the same reference. |
| **when** | After the second independent review. The entailment derivation has **no production caller** — it is test-only — so no served path is affected by (1), and the change was made before the final measurement. |
| **effect on the claim** | No measured number changes: the entailment family carried **no** measured number, and the document family's numbers are unaffected. **Two assertions of the prior milestone's suite changed** as a direct consequence — they now assert the **named** missing premise instead of the absence of a set, which is a **stronger** assertion, and both are disclosed in the milestone report. |

### A6 — 2026-11-29 — the theory family's cases are executed, and the anchor's adaptation on that family is named

| field | value |
|---|---|
| **what changed** | (1) The two independent theory authors' **eight** cases are **executed** against the **locked** `hxt` theory, through the production `EntailmentPrerequisiteDerivation`, the production `EntailmentChecker`, the production `TaskPrerequisites` record, the production `PrerequisiteAssessment` and the **common** `ScopeCriterion` — the rows are retained and the JUnit XMLs are retained with them. (2) The **anchor** has **no production input** on that family: the theory has no workspace, no corpus, no retriever, and therefore **no coverage, no ranking and no "first cited claim"**. **Two** adaptations of the reading are therefore computed, **both labelled**, and **neither is claimed to be the production path**. (3) The **ablation and the closure are the SAME arm** on that family — the exact-entailment family has **one** production derivation and both arms read its one record — and the milestone says so instead of reporting a difference that cannot exist. |
| **why** | (1) The milestone claims the six states are expressible on the non-document family with the same records and the same rule; **a claim that is never executed is not a claim**. (2) The anchor's input is a retrieval ranking, and there is none here; **inventing one silently** would have produced a number that looks like a measurement and is not. (3) The family asymmetry of §4.2 and A4 is only a disclosure until it is **measured**: three of the eight independently authored cases carry an outcome label that the production family computes differently, and the requirement sets and the scope decisions still agree. |
| **when** | After the second independent review, before the final measurement. |
| **effect on the claim** | **No measured number of the document family changes.** The theory family is a **separate** measurement with **eight** cases that share one theory and are **clustered by author**, so **no arm comparison on it is claimed** and no p-value from it is an inferential claim. What it establishes is narrower: the closure's requirement set **names the premise a scope lacks** on the exact-entailment family too, and that set is **minimal** against the production checker — which is the pivot of §7 **confirmed from outside**. |

### A5 — 2026-11-29 — the finding survives an empty requirement set

| field | value |
|---|---|
| **what changed** | `AnswerDependencyDerivation` no longer returns "the derivation could not decide" when the requirement set comes out **empty** while the accounts were classified as `INVALIDATED` or `CONFLICTING`. The classification **survives** the empty set: an invalidated dependency is refused and a conflict is reported, and neither reaches the incumbent's fallback. |
| **why** | The second independent review demonstrated the hole on the milestone's own corpus: **two** withdrawn premises broke **every** account of the answer, the requirement set came out empty, and the rule **ADMITTED** the scope with the reason "the incumbent's verdict stands" — the exact defect the milestone exists to close, re-entering through a path the milestone had not closed. |
| **when** | After the second independent review, before the final measurement. The pinned test is `EpistemicClosureServedTest.theFindingSurvivesAnEmptyRequirementSet`. |
| **effect on the claim** | **No measured number changes** — the grid never exercises the path, because in the grid's cells the requirement set is never empty while an account is broken. The claim the milestone makes is now **true** on that path and not only on the grid's. |

### A2 — 2026-11-29 — §1's defect localisation is corrected to the measured mechanism

| field | value |
|---|---|
| **what changed** | §1's table of the defect now carries step **3′** and an amendment banner. As first written, the localisation said the baseline fell back to the anchor because the requirement list came out empty. The review measured the baseline on this corpus and found the admission goes through a **different** path: the requirement list does **not** come out empty — the **withdrawn premise is dropped from it** and **what remains is assessed on the merits**. |
| **why** | A localisation that names the wrong mechanism sends the correction after the wrong defect. The measured mechanism is worse than the written one: the requirement set is **silently smaller** than the task needs, and the rule cannot tell a small set from a complete one. |
| **when** | After the first independent review, **before** the final measurement. |
| **effect on the claim** | The correction must close **both** paths — the dropped premise and the empty-set fallback. **Both are closed and both are tested** (`EpistemicClosureServedTest.theWithdrawalIsSeenThroughTheWholeChain` and `EpistemicClosureRedReproduction`). No number changes. |

### A3 — 2026-11-29 — the measurement instrument records the structure BEFORE the condition

| field | value |
|---|---|
| **what changed** | `Crj01ClosureGridDriver.prepare(...)` records the corpus's recorded inferences **before** the condition is applied (retraction, supersession, weakened bindings), where it used to record them after. |
| **why** | The production sequence is: the workspace **reads** the evidence, **records** what it concluded from it, and the evidence is **changed afterwards**. A recorded inference names the claim it was made from, so a later retraction or supersession takes that claim back and the account breaks. Recording the structure **after** the condition re-points every rule at the claim that happens to be in force afterwards, which **hides the very retraction the condition is about** and made the `SUPERSEDED` condition report `UNAVAILABLE` (nothing established) instead of `INVALIDATED` (a premise the workspace took back). |
| **when** | Before the final measurement; after the first independent review. |
| **effect on the claim** | The `SUPERSEDED` condition moves from `UNAVAILABLE` to `INVALIDATED`, and the corrected rule's refusals over the 192 assessment cells move from **36** to **72**. **Both numbers are measured on the same tree with the same semantics** — the only difference between the two runs is the order in which the instrument records the structure. The amendment makes the corrected rule refuse **more**, not less, and it is disclosed because it changes the headline number of the milestone. |
| **what it does not change** | The corpus, the case set, the oracle, the hypotheses, and the semantics of the four outcomes. |
