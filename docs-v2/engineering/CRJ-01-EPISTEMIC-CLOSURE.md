# CRJ-01 / EPISTEMIC-CLOSURE — the milestone report

**Status:** implemented, measured, adversarially reviewed. **The correction ships; the superiority
claim does not.** The defect this milestone exists to fix is closed and measured closed; the
preregistered hypothesis that the corrected rule **decides better** than the incumbent is
**REFUTED by its own falsifier**, and the milestone says so.

**Baseline:** `f444e47d` ("WAL: measure structured answer prerequisites across two task families
(#91)"). **No commit and no push** — Codex integrates after acceptance. **No FROZEN file was
touched.**

---

## 1. The gate, in one table

| gate | preregistered at | result | verdict |
|---|---|---|---|
| **the correction refuses a known invalid prerequisite (H1)** | §8 H1 | in the `RETRACTED` condition arm C refuses **36 of its 48** cells (arm C's **192** rows, both oracles; **18 of 24** under the primary oracle alone); **0** of the refusals carry the incumbent-fallback sentence | **SUPPORTED** |
| **the absence of metadata is not evidence of invalidity (H2)** | §8 H2 | arm C's **48** `UNAVAILABLE` cells (**24** under the primary oracle alone) are **never refused**; **0** of its **72** `INVALIDATED` cells lie outside the retracted and superseded conditions | **SUPPORTED** |
| **the six states are distinguishable (H3)** | §8 H3 | six of six distinguishable in the records; `CONFLICTING` reachable in **both** families; **the two families' `INVALIDATED` are different facts, and H3's claim is narrowed accordingly** | **SUPPORTED, with the disclosed narrowing of §4.2 and §15 A4** |
| **the structured rule decides better (H4)** | §8 H4 | the case-level false-admission rate is **lower** (3/8 against 5/8) but the false-rejection rate is **higher** (3/8 against 0/8), and the exact McNemar on the case-level discordant pairs gives **p = 1.0** | **REFUTED** |
| **the ablation is over-strict (H5)** | §8 H5 | arm B **does** keep incidental dependencies as requirements (24 of 48 rows), but its case-level false-rejection rate is **0/8 — the same as arm A's** | **REFUTED by its own falsifier** |
| **the cost stays inside the boundary (H6)** | §8 H6 | arm C's median total **24.5 ms** against arm A's **16.8 ms** — a ratio of **1.45×** against the 3× boundary | **SUPPORTED** |
| **the coverage gate** | §9.4 | arm C decided **75.0 %** of the cells (72 of 96) against the 50 % floor | **EXERCISED** — the comparison is measured, not skipped |
| **the non-document family executes the same records and the same rule (H3)** | §8 H3, §15 A6 | the **8** independently authored theory cases are **executed** against the locked `hxt` theory through the production derivation and the common `ScopeCriterion`; the outcome label agrees with the author's on **5 of 8** and differs on **3** — the family asymmetry of §4.2, measured; the requirement sets and the scope decisions still agree | **EXECUTED — the label asymmetry is measured and disclosed, and no arm comparison on this family is claimed** |
| **the sealed evaluation** | — | **NOT EXECUTED** | as preregistered |

**The one-line answer.** The correction works as a correction: a scope whose necessary evidence
was taken back is no longer admitted by the incumbent's fallback, and the absence of derivation
metadata is no longer treated as invalidity. **It does not work as an improvement**: it trades
false admissions for false rejections, and the trade is a tie at the case level.

---

## 2. The defect, as it was measured

The prior milestone recorded it (§8.7 row 3, `AN-RSG-B5-2`): when a premise an answer rests on is
withdrawn, the rule that rested on it is no longer valid, the candidate **cannot decide**, and it
returns the incumbent's verdict — which **admits** the scope. The finding stands and is **not**
rewritten.

**The independent adversarial review of 2026-11-29 corrected the localisation.** The written
localisation said the admission goes through the fallback because the requirement list comes out
empty. The review measured the baseline on this milestone's own corpus and found the admission
goes through a **different and worse path**:

> the withdrawn premise is **silently dropped from the requirement set**, and **what remains is
> assessed on the merits** — the closure is **not** empty, the scope **is** admitted on the
> survivors, and the reason **does not** say "the incumbent's verdict stands".

The reviewer's probe: `cited claims = 10 (of 28)`, the chain-middle claim `cited = false`,
`outcome = SUFFICIENT`, `necessary = 4`, `ANSWER_DEPENDENCY applicable = true` — *"ADMITTED
although the evidence was taken back"*.

**Two defects, one correction.** (1) The requirement set was computed over the **valid** rules
only, so the withdrawn premise fell out of it and a **smaller** set was assessed on the merits.
(2) The rule could not tell "the derivation could not be made" from "the derivation ran and found
the premise withdrawn", because both were written as an empty requirement list — and the empty
list sent the scope to the anchor.

The correction closes both, and §1 of the pre-registration now carries the measured mechanism and
the amendment that changed it (§15 A2).

---

## 3. What the correction is

### 3.1 The four outcomes and the decision contract

`PrerequisiteOutcome` (new, **four** values, no new rule in `ScopeCriterion`):

| outcome | what it says | what the rule does |
|---|---|---|
| `UNAVAILABLE` | the dependency **could not be derived** — no recorded inference reaches the answer's claims, or no account of them could be **verified** | the rule **cannot decide**: the incumbent's verdict stands. **The absence of metadata is not evidence of invalidity.** |
| `SUFFICIENT` | a whole account of the answer's evidence holds | the scope is measured against the requirement set: carried → served; not carried → **refused, naming what is missing** |
| `INVALIDATED` | the account the answer rests on was **taken back** — a premise of it is withdrawn (superseded or refuted) and **no other account of that conclusion holds** | **refuse. It must NOT fall back to the anchor.** |
| `CONFLICTING` | the accounts of the answer's evidence **do not all hold** — one holds and another rests on a premise that was taken back; or the workspace **records a conflict** between two of the claims the evidence rests on; or a premise is `CONTESTED` | the dispute is **reported** (outcome and reason); the requirement set of the account that **holds** decides, exactly as for `SUFFICIENT`. **The fallback is never used.** |

### 3.2 The classification is made **per conclusion**, against the workspace as it is

A conclusion the answer's evidence rests on may have one account, two or more. What matters is
whether an account of **that** conclusion still holds.

- **no account holds, and one of them rests on a premise the workspace took back** → `INVALIDATED`;
- **an account holds and another does not** → `CONFLICTING`;
- **no account holds and none of them was refuted** → `UNAVAILABLE` — the premises were **never
  established**, and an account that **cannot be verified** is not an account that has been
  **refuted**.

The third bullet is the amendment of §15 A1. The independent review measured that the original
rule (a conflict refuses) **refused scopes that carry one whole intact route**, because a rival
account could not be checked. The amended rule reports the dispute and lets the account that
holds serve the scope. **The amendment removes refusals from the corrected rule's count and
changes no number in the final measurement** — the final grid contains **0** `CONFLICTING` rows.

### 3.3 The traversal is transitive, and it is over every recorded rule

The review's **MATERIAL M1** finding: the traversal stopped at the claims the reading happened to
cite, so a premise withdrawn **one level deeper in the chain** was invisible — the outcome stayed
`SUFFICIENT`, the withdrawn premise silently fell out of the requirement set, and the scope was
admitted on the survivors. The traversal is now transitive over **every** recorded rule, and
`EpistemicClosureServedTest.theWithdrawalIsSeenThroughTheWholeChain` pins it.

The review's **MATERIAL M3** finding: `INVALIDATED` was carried in two record forms, and
`ReportProcedureMethod.rememberAcquisition` decides "is there anything to acquire" from
`necessary().isEmpty()` — so it could raise an acquisition request for the premises of a
dependency that had just been declared unusable. **A forbidden outcome now carries an empty
requirement set**, and a conflict carries the requirement set of the account that holds.

### 3.4 The two errors the correction must not make

1. **A known invalid prerequisite must not pass via the anchor fallback.** `INVALIDATED` refuses,
   and the refusal does not carry the fallback sentence — **measured: 0 of 36 refusals carry it**.
2. **Absence of derivation metadata must not be treated as evidence of invalidity**, **and an
   evidence that was never established is not evidence that was refuted.** The `UNAVAILABLE` cells
   are never refused — **measured: 0 of 48**.

---

## 4. The limits, stated plainly

### 4.1 The corrected rule's requirement set is **not minimal**, and that is why H4 failed

This is the substantive finding of the measurement. For the case `AN-HPX-Q1-4`:

| | propositions |
|---|---|
| the **case's** necessary evidence (independently authored) | **2** — *chemical cleaning uses an acid solution* and *a fouling layer increases the thermal resistance in series with the metal* |
| the **closure's** requirement set | **6** — the HTC composition, the temperature difference, the approach temperature, the fouling resistance, the mass-flow relation, and the cleaning |

The closure demands the **base of the whole recorded account** — the leaves of the inference chain
the workspace's reading reached — while the case, and the oracle built on it, demand only what the
answer's **conclusion** rests on. **The closure is therefore strictly stronger than the oracle's
notion of adequacy**, and it refuses scopes that carry everything the answer needs.

**The 6 counterexample units** (§9.6) are exactly this: arm C refused a scope the oracle calls
adequate in the `RETRACTED` and `SUPERSEDED` conditions, and in every one of them the refusal
says the premise was withdrawn. They are **retained, not removed**: a counterexample is evidence.

**The non-document family already does the right thing here.** `EntailmentPrerequisiteDerivation`
**reduces** each route to a minimal set of premises with a leave-one-out check against the
production entailment checker (`reduce(...)`). The document family does **not** — it takes the
base. **This asymmetry is the pivot of §7.**

### 4.2 The family asymmetry the milestone must not hide (the review's MINOR-3)

| | the document family | the entailment family |
|---|---|---|
| the reference the outcome is computed against | the **workspace as it is** — every recorded rule is re-checked over the live claims | the **workspace's own recorded verdict** — a rule recorded `DERIVED_INVALID` is invalid |
| what `INVALIDATED` therefore means | "a premise was taken back **and** no other account of that conclusion holds" | "every rule that reaches the goal is **recorded** as an inference that did not hold" |
| production caller | **yes** — the served route | **none** — the derivation is test-only, so its change cannot affect any served path |

The milestone therefore claims the two families share the **outcome names, the records and the
decision rule**, and it does **not** claim they compute `INVALIDATED` from the same fact.

### 4.3 The `CONFLICTING` state is exercised by the served test, not by the grid

The corpus states the effect of a fouling layer on the heat **twice, with opposite polarity** —
and the production contradiction detector **does not fire on that pair**: the two sentences are
not lexical variants ("does not reduce" against "reduces"), so their content terms do not agree
once the negation is taken out, and they do not share a concept id. **The conflict the corpus
intends is invisible to the workspace's own conflict machinery.** That is a finding about the
production detector, and it is the reason the grid contains **0** `CONFLICTING` rows.

The state is nonetheless **reachable and exercised**: `EpistemicClosureServedTest.theWorkspaceRecordedConflictIsSeen`
adds a second source that denies the duty premise in the same words with the negation in front,
calls the **production** reasoning path (`KnowledgeWorkbench.reason`, which records the verdicts
**and** the conflicts), and shows that the derivation reports `CONFLICTING`. The grounding is the
production `Contradiction` record, not a mock.

### 4.4 The grid's scopes are the whole corpus

Every scope in the 576-row grid is the whole four-document corpus, under all three scope
strategies. **No scope in the measurement lacks a source**, so the "known missing" state is
exercised by the served test and not by the grid — and the arms' identical matrices (arms A and B
agree on **every** cell) follow from that, not from the rules being equivalent.

### 4.5 The measurement is 8 cases

Eight independently authored task instances across four conditions and three strategies. The
case-level unit is the preregistered one; the report states the denominators on every number, and
the row-level figures are labelled **correlated** and are not the primary inference.

---

## 5. The measurement, in full

All numbers are read off the retained rows by `scripts/closure-analysis.py`; the raw rows are
`docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-GRID-ROWS.json` (**576 rows** =
4 conditions × 3 strategies × 3 arms × 2 oracles × 8 cases).

### 5.1 The outcome mix (the primary oracle, 288 rows)

> **THE DENOMINATORS, once, so that no number in this report is read over the wrong set.** The
> grid holds **576 rows** in all: **288** under the primary oracle `ORACLE_ACTIVE_VALID` and
> **288** under the secondary `ORACLE_PRESENCE`. **Arm C therefore holds 192 rows** — 96 under
> each oracle — and its own condition counts are **twice** the per-oracle figures. **H1's and
> H2's "of 48" are over arm C's 192 rows (both oracles); the matrices of §5.3 and §5.6 are over
> the primary oracle's 96 arm-C rows (288 rows in all).** Every table below states its own set.

| outcome | rows |
|---|---|
| `SUFFICIENT` | 108 |
| `INVALIDATED` | 108 |
| `UNAVAILABLE` | 72 |
| `CONFLICTING` | **0** — see §4.3 |

By condition (arm C, the primary oracle, 96 cells): `BASELINE` 36 `SUFFICIENT` + 12 `UNAVAILABLE`;
`CHANGED_BINDINGS` 36 + 12; `RETRACTED` 36 `INVALIDATED` + 12 `UNAVAILABLE`; `SUPERSEDED` 36
`INVALIDATED` + 12 `UNAVAILABLE`.

### 5.2 The coverage numbers (§9.3), arm C, 96 cells

| number | value |
|---|---|
| **coverage** — the cells it **decided** in | **72 of 96 (75.0 %)** → the gate of §9.4 is **EXERCISED** |
| **derived set** — the cells it produced a **non-empty requirement set** in | 36 of 96 (37.5 %) — the invalidated cells carry an empty set **by design** (§3.3) |
| **fallback** — the cells it returned the incumbent's verdict in | **24 of 96 (25.0 %)** |
| **candidate-only** — the cells its own judgement differs from arm A's in | **36 of 96 (37.5 %)** |

### 5.3 The confusion matrices, at the case level (§9.1–§9.2), 8 cases

| arm | cases admitting an **inadequate** scope | cases refusing an **adequate** scope | cases neither |
|---|---|---|---|
| **A** — the incumbent | **5 of 8** | 0 of 8 | 3 |
| **B** — the ablation | **5 of 8** | 0 of 8 | 3 |
| **C** — the closure | **3 of 8** | **3 of 8** | 2 |

**What the outcome mix does and does not show.** The mix is **identical for all three arms** —
the instrument derives the outcome from the production derivation regardless of the arm — so it
measures **the derivation, not the arms**. The arms are told apart by their **decisions**, and the
mix is reported because §9.3 asks for it and because it is the fourth number the correction adds.
**It is not evidence that the correction improved anything on its own**; the decisions are.

**The paired test** — the exact McNemar binomial on the case-level discordant pairs, integer
arithmetic, the number of discordant pairs as the denominator:

| comparison | discordant pairs | for A only | for C only | p |
|---|---|---|---|---|
| A vs C | **5** | 2 | 3 | **1.0000000000** |
| B vs C | **5** | 2 | 3 | **1.0000000000** |

**The secondary unit** — the (case, condition) pair, 32 units, reported because the primary unit
pools the four conditions:

| arm | units admitting an inadequate scope | units refusing an adequate one |
|---|---|---|
| A | 16 of 32 | 0 of 32 |
| B | 16 of 32 | 0 of 32 |
| C | 10 of 32 | **6 of 32** |

A vs C: **12 discordant units** (6 for A only, 6 for C only) → **p = 1.0000000000**.

**So: at the case level the closure is not better than the incumbent.** It fixes two of the five
false-admission cases and creates three false-rejection cases. **H4 is refuted by its own
falsifier**, and the coverage gate is met — this is a measured refutation, not an unexercised
comparison.

### 5.4 The costs (§9.5), medians over each arm's 96 rows

| arm | preparation | read | validation | selection | fallback | **total** |
|---|---|---|---|---|---|---|
| **A** — the incumbent | 0.0 ms | 10.3 ms | 5.1 ms | 1.9 ms | 0.0 ms | **16.8 ms** |
| **B** — the ablation | 2.7 ms | 10.3 ms | 5.2 ms | 3.8 ms | 0.0 ms | **21.2 ms** |
| **C** — the closure | 4.5 ms | 8.2 ms | 5.2 ms | 6.1 ms | 0.0 ms | **24.5 ms** |

**The total is the MEDIAN of the per-row totals** — the same convention the boundary ratio uses,
and the same one in both families' tables. It is **not** the sum of the phase medians, and the
report says which is which so that the two can never be confused.

**The boundary (§9.5): 24.5 / 16.8 = 1.45× against the 3.00× boundary → WITHIN.** H6 is
supported.

### 5.5 The oracle's second view (`ORACLE_PRESENCE`)

The secondary oracle tells the same story with a different denominator: arm A and arm B admit an
inadequate scope in 5 of 8 cases, arm C in 3 of 8 and refuses an adequate scope in 5 of 8. The
primary matrix is `ORACLE_ACTIVE_VALID`; the second is reported, never folded in.

**Its row-level matrix**, for completeness (the same 288 rows of the secondary oracle, and the
same descriptive-and-correlated label as §5.6):

| arm | TP | FP | FN | TN | FPR | FNR |
|---|---|---|---|---|---|---|
| **A** — the incumbent | 54 | 42 | 0 | 0 | 1.000000 | 0.000000 |
| **B** — the ablation | 54 | 42 | 0 | 0 | 1.000000 | 0.000000 |
| **C** — the closure | 30 | 30 | **24** | **12** | 0.714286 | 0.444444 |

Under both oracles, closure has a lower false-admission rate and a higher false-rejection rate
than the incumbent. The secondary oracle counts superseded premises differently, so closure's
false-admission and false-rejection rates are both higher under the secondary labels than
under the primary labels. The case-level comparison provides no evidence of overall superiority.

### 5.6 The row-level TP/FP/FN/TN matrices, and the conventional rates

**These are DESCRIPTIVE and CORRELATED, and they are labelled as such.** The rows within a case
are the same question, the same corpus and the same answer under several workspace conditions
and several scope strategies, so a rate computed over rows counts correlated observations more
than once. **The inferential claim of this milestone is the case-unit analysis of §5.3, not these
numbers.** They are reported because they are the complete record of what happened, and because
the prior milestone reported only the case level.

**The document family** — 288 rows of the primary oracle, 8 cases, **36 rows per case**, so every
case is weighted 36 times:

| arm | TP | FP | FN | TN | FPR | FNR | FDR | FOR | accuracy |
|---|---|---|---|---|---|---|---|---|---|
| **A** — the incumbent | 48 | 48 | 0 | 0 | 1.000000 | 0.000000 | 0.500000 | UNDEFINED (0 denominator) | 0.500000 |
| **B** — the ablation | 48 | 48 | 0 | 0 | 1.000000 | 0.000000 | 0.500000 | UNDEFINED (0 denominator) | 0.500000 |
| **C** — the closure | 30 | 30 | **18** | **18** | 0.625000 | **0.375000** | 0.500000 | 0.500000 | 0.500000 |

**The denominators, exactly.** FPR = FP/(FP+TN); FNR = FN/(FN+TP); FDR = FP/(TP+FP); FOR =
FN/(TN+FN). **No rate with an empty denominator is reported as `0.0` or `1.0`** — it is written
`UNDEFINED (0 denominator)`, exactly as the prior milestone wrote it. Arm A and arm B refuse
**nothing** on this corpus, which is why their false-omission rate has no denominator at all.

**What the row-level numbers say that the case-level ones do not.** Arm C's row-level FPR is
**0.625** against the incumbent's **1.000** — the closure admits fewer inadequate scopes — and
its FNR is **0.375** against the incumbent's **0.000** — it refuses more adequate ones. **The
trade is the same trade the case level shows**, and it is **not** a win: the accuracy is
**identical** (0.500) and the case-unit p is **1.0**.

### 5.7 The theory family: the independently authored cases, executed against the locked theory

**This is the non-document half of the milestone, and it is executed.** The two independent theory
authors wrote **eight** cases over the **locked** `hxt` theory — 15 atoms, 6 rules — and the
cases are executed through the **production** `EntailmentPrerequisiteDerivation`, the **production**
`EntailmentChecker`, the **production** `TaskPrerequisites` record, the **production**
`PrerequisiteAssessment` and the **common** `ScopeCriterion`. The rows are retained in
`docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-THEORY-ROWS.json`.

**The outcome labels: 5 of 8 agree, and the 3 that differ are the family asymmetry, measured.**

| case | the author's expectation | the production outcome | the requirement set | the decision |
|---|---|---|---|---|
| `AN-HXT-T1-1` | `SUFFICIENT` | `SUFFICIENT` | **matches** | admit |
| `AN-HXT-T1-2` | `UNAVAILABLE` | `UNAVAILABLE` | **differs** (the author named the goal atom; no route exists) | refuse |
| `AN-HXT-T1-3` | `INVALIDATED` | **`SUFFICIENT`** | **matches** | refuse |
| `AN-HXT-T1-4` | `SUFFICIENT` | `SUFFICIENT` | matches; the **alternatives differ** | admit |
| `AN-HXT-T2-1` | `SUFFICIENT` | `SUFFICIENT` | **matches** | admit |
| `AN-HXT-T2-2` | `UNAVAILABLE` | `UNAVAILABLE` | **differs** (the author named the goal atom; no route exists) | refuse |
| `AN-HXT-T2-3` | `INVALIDATED` | **`SUFFICIENT`** | **matches**; the **alternatives differ** | refuse |
| `AN-HXT-T2-4` | `CONFLICTING` | **`SUFFICIENT`** | **differs** | admit |

**Why the three labels differ — and this is §4.2's asymmetry, measured.** The authors wrote
`INVALIDATED` and `CONFLICTING` against the **SCOPE** (the document family's reference: the
scope lacks a premise of the only route). The **exact-entailment** family computes them against
the workspace's **own recorded verdict** — a rule recorded `DERIVED_INVALID` (`EntailmentPrerequisiteDerivation.java:88-89`,
`:106-114`) — and the locked theory records **no verdict**, so every rule of it is a route. The
labels therefore differ on exactly the three cases whose condition is `INVALIDATED` or
`CONFLICTING`. **The requirement sets and the scope decisions still agree** on the two
`INVALIDATED` cases: the derivation returns the route's premises and the scope is refused **for
the named missing premise** — `hxt-a06` for `AN-HXT-T1-3`, `hxt-a03` for `AN-HXT-T2-3` — which is
the same decision the scope-relative reading gives, reached by the other route.

**Two more differences, and both are the milestone's own pivot, confirmed.**

- **`AN-HXT-T1-4` and `AN-HXT-T2-3`: the alternatives differ.** The author named the **raw**
  premise set `{hxt-a08, hxt-a09}`; the production **reduced** it to `{hxt-a08}`, because
  `hxt-a09` follows from `hxt-a08` by the rule `hxt-r5`. **The entailment family's requirement set
  is minimal, and it is minimal against the production checker.**
- **`AN-HXT-T2-4`: the requirement set differs.** The author expected the premise set of the
  account that **holds over the scope** (`{hxt-a08, hxt-a09}`); the production takes the **first**
  route of the theory (`{hxt-a02, hxt-a03}`). **The scope decision is nevertheless the same** —
  the production's derived alternatives are `[{hxt-a08}, {hxt-a09, hxt-a03}]`, and the scope
  carries the **first** of them (`hxt-a08`) whole — so it is admitted.

**The row-level matrices of the theory family** — 8 rows, one per case, so here the row matrix
**is** the case matrix; and the eight cases share **one** theory and are **clustered by author**,
so the numbers are descriptive too:

| arm | TP | FP | FN | TN | FPR | FNR | FDR | FOR | accuracy |
|---|---|---|---|---|---|---|---|---|---|
| **A1** — the anchor, **goal-anchored reading** (ADAPTED) | 1 | 0 | **4** | 3 | 0.000000 | **0.800000** | 0.000000 | 0.571429 | 0.500000 |
| **A2** — the anchor, **first-premise-anchored reading** (ADAPTED) | 3 | **2** | 2 | 1 | 0.666667 | 0.400000 | 0.400000 | 0.666667 | 0.500000 |
| **B** — the ablation | 4 | 0 | 1 | 3 | 0.000000 | 0.200000 | 0.000000 | 0.250000 | **0.875000** |
| **C** — the closure | 4 | 0 | 1 | 3 | 0.000000 | 0.200000 | 0.000000 | 0.250000 | **0.875000** |

**The exact incompatibility, stated.** Three things have no production input on this family, and
the milestone says so rather than papering over them:

1. **The anchor has no production input.** The theory has no workspace, no corpus, no retriever
   and therefore **no coverage, no ranking and no "first cited claim"**. The anchor's verdict on
   this family is **instrument-dependent**, and the milestone shows the dependence rather than
   picking the flattering adaptation: under the **goal-anchored** reading the anchor refuses
   **four** adequate cases (FNR 0.800); under the **first-premise-anchored** reading it refuses
   **two** and admits **two** inadequate ones (FPR 0.667). **Neither adaptation is the production
   path, and no anchor comparison on this family is claimed.**
2. **The ablation and the closure are the SAME arm here.** The exact-entailment family has **one**
   production derivation, and both arms read its one record through the same
   `PrerequisiteAssessment`. Their decisions coincide on **all eight** cases **by construction** —
   the paired test below reports **0 discordant pairs, p UNDEFINED**, and that is a property of
   the family's shape, **not** a measurement.
3. **The fallback has no path.** The theory family has no workspace to fall back to, so the
   fallback cost is **0** and no fallback sentence can appear.

**The paired test** — the exact McNemar binomial on the case-level discordant pairs:

| comparison | discordant pairs | for the left only | for the closure only | p |
|---|---|---|---|---|
| A1 vs C | 5 | 1 | 4 | 0.3750000000 |
| A2 vs C | 3 | 2 | 1 | 1.0000000000 |
| B vs C | **0** | 0 | 0 | **UNDEFINED (0 discordant pairs)** |

**What the theory family shows, and what it does not.** On this family the closure **admits 4 of
the 5 adequate cases and admits none of the 3 inadequate ones** — a false-admission rate of
**0** and a false-rejection rate of **0.2**. **That number is NOT a comparison with the
incumbent.** The anchor's numbers on this family are an artefact of an **adapted** reading, they
differ between the two adaptations, and no arm pair reaches significance; the comparison is
therefore **not made**. What the theory family shows is narrower and still worth having: **the
closure's requirement set names the premise a scope lacks on the exact-entailment family too**,
and the minimality of that set is what the independently authored cases measured from the
outside. The sample is **eight** cases that share one theory and are **clustered by author**, so
it is **not** a general result about the family either.

**The single false rejection, named.** The closure's one refusal of an adequate scope is
`AN-HXT-T2-2` — and it is refused **for a structural reason, not a semantic one**: **no rule of
the locked theory reaches the goal** `hxt-a10` (the municipal network's temperature cap), so the
dependency is **not recorded**, the outcome is `UNAVAILABLE`, and the fallback applies. The
fallback is the incumbent's verdict, and the incumbent's verdict is computed over the reading —
which, for a goal **no rule reaches**, cites **no claim at all**, so the anchor **refuses** with
*"the workspace's own reading of this question reaches no claim that may be cited"*. **The
closure did not decide that case at all**; it carried the incumbent's refusal, and the
incumbent's refusal on this family is a refusal about the **absence of a route**, not about the
evidence the scope carries. It is reported because the case is in the oracle's set as **adequate**
— the author's necessary evidence is the bare goal atom, which the scope does carry.

**The costs of the theory family** (the medians over the eight rows; the cost is measured **once
per case**, over the shared derivation, so it is the cost of the case and not of an arm):

| phase | median |
|---|---|
| preparation (the theory's rules become the production records) | 0.164 ms |
| read (the assessment over the scope) | 0.006 ms |
| validation (the production derivation) | 0.154 ms |
| selection (the four decisions) | 0.059 ms |
| fallback | 0.000 ms |
| **total** | **0.395 ms** |

**The total is the MEDIAN of the per-row totals**, the same convention as §5.4.

---

## 6. What is preserved, and what is new

**Preserved, untouched:**

- the prior milestone's §8.7 row 3 — the finding stands; this milestone is its remedy and does
  not rewrite it;
- the prior milestone's **refuted** H2 (FPR 0.1094 against 0.0938; FNR 0.1875 against 0.5625;
  **74/256 = 0.2890625** for the incumbent-versus-ablation and the ablation-versus-candidate
  pairs; **0 discordant pairs, p UNDEFINED** for the incumbent-versus-candidate pair — **two
  different comparisons, and the first sentence of this milestone's report conflated them**; see
  §6.1). **It is not re-run and not rewritten** — and this milestone's own H4 and H5 are
  **refuted**, in the same way;
- the three locally dirty files `docs-v2/engineering/CRJ-01-EVIDENCE-DOMAIN-B.json`,
  `CRJ-01-EVIDENCE.json`, `CRJ-01-FREEZE-RECORD.json` — **not touched**;
- `CONSTITUTION.md`, `AGENTS.md`, `matrix-core/src/main/java/io/matrix/ethics/frozen/`, the avro
  schemas and `.github/workflows/**` — **not touched**.

**New:** `PrerequisiteOutcome`; the outcome-carrying `TaskPrerequisites`; the per-conclusion
classification and the transitive traversal in `AnswerDependencyDerivation`; the conflict trigger
over the production `Contradiction` record; the requirement set carried by a conflict in the
entailment family; `KnowledgeWorkbench`'s `atWithoutInvalidationReporting` switch; the
independently authored corpus, the locked structures and the case set; the two instruments; the
served test suite.

**No new kernel. No new memory. No new rule in `ScopeCriterion`.** The correction is inside the
existing contracts.

### 6.1 The correction of this report's own conflated sentence — two comparisons, two numbers

The first statement of §6 read:

> the prior milestone's **refuted** H2 (FPR 0.1094 against 0.0938; FNR 0.1875 against 0.5625;
> McNemar 74/256 = 0.2890625; **0 discordant pairs, p UNDEFINED**; …)

**That sentence put two different comparisons in one parenthesis, as if one comparison had
produced both numbers.** It had not, and the prior milestone's own table says so
(`docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` §4.2):

| the pair | the oracle | left only | right only | concordant | the p |
|---|---|---|---|---|---|
| `ANCHOR` vs `NECESSARY_PREREQUISITE` | `ORACLE_PRESENCE` | 8 | 0 | 136 | **2/256 = 0.0078125** |
| `ANCHOR` vs `NECESSARY_PREREQUISITE` | `ORACLE_ACTIVE_VALID` | 6 | 2 | 136 | **74/256 = 0.2890625** |
| `NECESSARY_PREREQUISITE` vs `ANSWER_DEPENDENCY` | `ORACLE_PRESENCE` | 0 | 8 | 136 | **2/256 = 0.0078125** |
| `NECESSARY_PREREQUISITE` vs `ANSWER_DEPENDENCY` | `ORACLE_ACTIVE_VALID` | 2 | 6 | 136 | **74/256 = 0.2890625** |
| `ANCHOR` vs `ANSWER_DEPENDENCY` | `ORACLE_PRESENCE` | **0** | **0** | 144 | **UNDEFINED (0 discordant pairs)** |
| `ANCHOR` vs `ANSWER_DEPENDENCY` | `ORACLE_ACTIVE_VALID` | **0** | **0** | 144 | **UNDEFINED (0 discordant pairs)** |

**All six rows are reproduced, and the two significant ones are in the table.** Under the
**secondary** oracle the prior milestone's incumbent-versus-ablation and ablation-versus-candidate
comparisons were **significant** — **2/256 = 0.0078125** — and under the **primary** oracle they
were **not** — **74/256 = 0.2890625**. **The prior milestone's trade was therefore significant
under one oracle and not under the other, and this milestone does not present it as uniformly
non-significant.** The prior milestone's own report states the trade itself, and the falsifier's
OR — "the candidate's FPR is worse and its FNR is better" — was met under both.

**So there are two facts, and they are about different arms.** The `74/256 = 0.2890625` is the
exact McNemar of the **incumbent against the ablation** and of the **ablation against the
candidate** — the two pairs in which the arms actually disagree. The **zero-discordance** result
belongs to the **incumbent against the candidate** alone: those two arms made the **same decision
on every row**, so there was no discordant pair to test and the p is **UNDEFINED** rather than
"not significant". **The prior milestone's H2 was refuted by the OR of its own falsifier** — a
trade between the false-admission rate and the false-rejection rate — and the trade is exactly
the two comparisons that carry `74/256`.

**Nothing in the prior milestone's evidence is changed.** The sentence above is a correction of
**this milestone's own prose**, not of the prior milestone's result, and the prior milestone's
table is the authority for both numbers.

---

## 7. The candidate pivot

**The pivot is named, and it is the asymmetry of §4.1.**

> **Make the document family's requirement set MINIMAL, the way the entailment family already is.**

The entailment family reduces each route to a minimal set of premises with a leave-one-out check
against the production entailment checker. The document family takes the **base** of the account —
**6 propositions where the answer needs 2**. The consequence is measured: the closure refuses
scopes that carry everything the answer needs, and it loses the comparison **3 to 5** at the case
level while winning it **3 to 5** on the false admissions.

**Why this is the pivot and not another.** It is the **only** difference the measurement exposes
between the closure's notion of "necessary" and the oracle's — the two disagree on exactly one
thing, the size of the requirement set — and the entailment family already contains the
implementation of the narrower notion, in the same repository, against the same checker. **No new
architecture, no second kernel, no new record.**

**What the next milestone must measure before it may claim anything.** The reduction must be
applied to the document family's base with the production checker, and the case-level false-
rejection rate must fall **without** the false-admission rate rising above arm A's. The
pre-registered falsifier of the next milestone should be the one this milestone could not pass:
**the corrected rule must not refuse a scope that carries the whole minimal set.** A null result
there is a legitimate outcome and must be reported as one.

**A second candidate, smaller and weaker: a narrower oracle.** The oracle asks whether the scope
carries the case's **named** necessary evidence; the closure asks whether the workspace's
**recorded account** still holds. Those are different questions and the milestone measures both.
Whether the *oracle* should follow the closure — i.e. whether the necessary evidence of a task is
the base of the recorded account or the leaves the answer's conclusion rests on — is a **question
for the owner**, not a measurement. It is recorded as an **open question**, not decided here.

---

## 8. The independent review

The milestone was reviewed **twice**, by two independent subagents that did not take part in the
implementation.

**The first review** (before the semantics were settled) found **three MATERIAL** findings —
M1 the non-transitive traversal, M2 the wrong localisation of the defect, M3 the two record forms
of `INVALIDATED` — and six MINOR and two NIT findings. **M1, M2 and M3 are resolved** (§2, §3.3,
§15 A2); the MINOR findings are resolved or disclosed below; NIT-1 (the over-long refusal reason)
is **not** fixed and is disclosed.

**The second review** ran against the tree as it stands after the semantics were settled, with the
brief to re-check every conclusion of the first review because the tree had moved. Its findings
are in §8.1.

### 8.1 The second and third reviews

#### The third review

The third review ran against the tree **after** the four acceptance gaps were closed, with the
brief to verify each of them and to recompute the numbers from the retained artefacts. It wrote
nothing into the repository.

**It found one MATERIAL issue — and it was the milestone's own process, not its semantics.**

> **M-1.** The instrument **rewrites the retained rows on every run**, the manifest was
> regenerated by hand afterwards, and the report's cost tables were **hand-transcribed**. Nothing
> in the tree detected that the report had gone stale, and the reviewer watched the manifest go
> out of sync **twice** while it was reading. The **semantic** numbers (the matrices, the
> McNemar, the outcome labels, H1 and H2) are stable across runs; only the **cost** numbers move,
> and they are the numbers the report publishes.
>
> **Fixed twice over.** (1) A **new gate** — `scripts/closure-report-check.py` — re-derives every
> published figure from the retained rows and compares it with the report (52 checks, 0 failures;
> **verified to fail** when a cost figure is changed). It is called by the evidence gate itself.
> (2) The gate has a **`--write` mode**: the report's cost tables and the boundary line are now
> **derived from the retained rows, never typed**. The hand-transcription is gone, not merely
> checked.

The review also raised **five MINOR** and **ten NIT** findings. **Every one is fixed** — the
disposition table of §8.2 lists them one by one. The two that changed the milestone's own
documents: **m-4** (the excerpt of the prior milestone's paired table dropped the two rows that
carry a **significant** p — all **six** rows are now reproduced, and the report says that the
prior trade was significant under the secondary oracle) and **m-2** ("total cost" had **two**
definitions in the report and a **third** in the matrices script — every table now uses the
**median of the per-row totals**, and says so).

**Its verdict, gap by gap:** gap 1 **satisfied** (the derivation is the production one, the
adaptations are labelled, no anchor comparison is claimed); gap 2 **satisfied on substance with
one narrow sub-item unmet** — the scripts were not pinned, which is now fixed — and the gate
being red, which is now fixed; gap 3 **satisfied** (F4 fires on the right condition, the fixture
runs green against the unchanged production classes, "exactly one independent out-of-sample
observation" is **true**, the wave is unimplemented); gap 4 **satisfied**.

**What it could not verify, and why:** it did **not** re-run the two grid drivers, because they
write into the retained evidence and that would have desynchronised the manifest it was
checking; it verified the document family **from the retained 576 rows** instead. It did not
re-run the RED reproduction, relying on the retained XML and on the code. And it did not run the
prior milestones' publisher suites, because they overwrite prior evidence — it verified those
artefacts **by hash against HEAD** instead, and confirmed they are byte-identical to the
committed state.

#### The second review

The second review ran against the tree **after** the semantics were settled, with the brief to
re-check every conclusion of the first review because the tree had moved. It wrote nothing into
the repository; its probes were compiled and run against the production APIs from outside the
tree.

**It found one MATERIAL defect that the milestone had not closed** — and it found it by
constructing the workspace the milestone's own claim is about:

> **M-A.** When **every** account of the answer is broken, the requirement set comes out **empty**
> — and the empty set was read as "the derivation could not decide", so the scope went back to
> the incumbent's fallback. On the milestone's own corpus, with **two** premises withdrawn, the
> review measured `outcome = UNAVAILABLE`, `ANSWER_DEPENDENCY applies = true`, and the reason
> *"the incumbent's verdict stands"* — **the exact sentence the milestone forbids**. The defect
> this milestone exists to close was re-entering through a path the milestone had not closed.
>
> **Fixed** (§15 A5): the classification now survives an empty requirement set, and
> `EpistemicClosureServedTest.theFindingSurvivesAnEmptyRequirementSet` pins it — two withdrawn
> premises, the outcome `INVALIDATED`, the scope refused, and the reason carrying no fallback
> sentence. **No measured number changes** — the grid never exercises the path — but the claim
> is now true on it.

The review also raised eight MINOR and three NIT findings. **Every one is resolved or
disclosed** in §8.2, and two of them changed the milestone's own documents:

- **m-2** — the pre-registration's §12 journey table still said the conflict state refuses. It
  now carries the amended rule and points at §15 A1.
- **m-4** — the exact-entailment family's requirement-set change was declared nowhere. It is now
  **§15 A4**, together with the declaration that the two families' `INVALIDATED` are different
  facts (m-5).
- **m-7** — **the milestone's own test runs overwrote the prior milestones' retained evidence.**
  The prior milestone's suites publish into `docs-v2/engineering/evidence/crj01-answer/` and
  `…/crj01-necessity/`, and running them rewrites those files and their `CHECKSUMS.sha256`; the
  review verified field-by-field that the change is confined to the `inputFingerprint` column,
  whose source identifiers are regenerated per run. **The owner's material was restored from the
  committed state** (`git show HEAD:<path>` — the parent repository's index is read-only, so
  `git checkout` cannot be used from this worktree) and **the overwrite is reported here**, as
  the brief requires. **The consequence is a limitation of the prior evidence, not of this
  milestone:** the prior milestones' retained rows are **not byte-reproducible** from the tree,
  because a re-run regenerates the source identifiers they hash. The overwrite was observed
  **twice** — once after the first verification run and once after the final one — and restored
  both times; **the owner's material is in its committed state.**
- **m-6** — amendment A3's pre-amendment number (**36**) is **not retained** as an artefact; the
  post-amendment rows are. The comparison is therefore **an observation, not a retained
  measurement**, and it is labelled as such wherever it appears.

The review's own summary: *"the milestone's architecture is right … the first review's MATERIAL
items M1/M2/M3 are genuinely fixed, the RED control is genuinely RED for the right reason at line
143, and the measurement numbers recomputed match the claims that are retained."*

### 8.2 The disposition of every finding

| finding | from | disposition |
|---|---|---|
| **M-A** — an `INVALIDATED`/`CONFLICTING` finding was downgraded to `UNAVAILABLE` when the requirement set came out empty, and the scope went back to the incumbent's fallback | review 2 | **fixed** — §15 A5; `theFindingSurvivesAnEmptyRequirementSet` pins it |
| M1 — the traversal stopped at the cited claims | review 1 | **fixed** — the traversal is transitive; `theWithdrawalIsSeenThroughTheWholeChain` pins it |
| M2 — the localisation named the wrong mechanism | review 1 | **fixed** — §1 of the pre-registration now carries the measured mechanism; §15 A2 declares the amendment |
| M3 — `INVALIDATED` carried two record forms | review 1 | **fixed** — a forbidden outcome carries an empty requirement set |
| MINOR-1 — `CONFLICTING` refused scopes carrying an intact route | review 1 | **fixed by amendment** — §15 A1; the conflict is reported, not refused |
| MINOR-2 — the `CONTESTED` trigger is unreachable in production | review 1 | **disclosed and re-grounded** — `CONTESTED` is still unreachable (`ClaimAssessor`'s result is never persisted); the conflict is now also grounded in the production `Contradiction` record, which **is** written by the production reasoning path |
| MINOR-3 — `INVALIDATED` is not the same fact in the two families | review 1 | **disclosed** — §4.2, and now declared in the enum's javadoc and in §15 A4 |
| MINOR-4 — in the entailment family "known missing" can name a derivable premise | review 1 | **disclosed** — the entailment derivation is test-only; no served path is affected |
| MINOR-5 — the RED control is a reconstruction, not a run on the base commit | review 1 | **disclosed and narrowed by review 2** — the reconstruction is faithful to the old **empty-set** path (the reviewer read `git show f444e47d:…` and confirmed it), and it is RED on that path; the **dropped-premise** mechanism (step 3′) is pinned by `theWithdrawalIsSeenThroughTheWholeChain` instead. **It is not a run on the base commit, and the milestone does not claim it is.** |
| MINOR-6 — `decided()` and `forbids()` were dead code | review 1 | **fixed** — `decided()` is used by `ScopeCriterion.undecided(...)`, `forbids()` by the derivation and the criterion |
| NIT-1 — the refusal reason exceeds 700 characters | review 1 | **not fixed, disclosed** — the measured maximum is **787** characters, and it occurs on **30** of the **72** refusals; the reason carries the finding, and shortening it would hide the evidence that was taken back |
| NIT-2 — an `isIn(...)` assertion passes with either outcome | review 1 | **fixed** — the revision test now names the outcome it expects (`CONFLICTING`) and the refusal's reason |
| m-1 — the grid driver's javadoc still described the pre-A3 order | review 2 | **fixed** — the javadoc now states the faithful production order and names the amendment |
| m-2 — the pre-registration's §12 journey table still said the conflict state refuses | review 2 | **fixed** — §12 carries the amended rule and points at §15 A1 |
| m-3 — the disclosed test changes pointed at a document that did not exist | review 2 | **fixed** — `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md` is this document |
| m-4 — the entailment family's semantic change was under-declared | review 2 | **fixed** — §15 A4 declares it and its effect on the family's decision |
| m-5 — the two families' `INVALIDATED` presented as one fact | review 2 | **fixed** — declared in §4.2, in the enum's javadoc and in §15 A4; H3's claim is narrowed to what is true |
| m-6 — A3's pre-amendment number is not retained | review 2 | **disclosed** — the "36 → 72" comparison is an **observation, not a retained measurement**, and is labelled as such |
| m-7 — the milestone's test runs overwrote the prior milestones' retained evidence | review 2 | **restored and disclosed** — the owner's material was restored from the committed state, and the non-reproducibility of the prior rows (the per-run source identifiers) is stated as a limitation of the prior evidence |
| m-8 — a variable named `refuted` carried the `isWithdrawn` predicate | review 2 | **fixed** — renamed `withdrawn`, and the comment now names the predicate |
| n-3 — the row's outcome was derived on a fresh snapshot, not the grid's own | review 2 | **disclosed** — the workspace is not mutated between the two reads, so the two are the same workspace; the column is the outcome the row's decision was made from |
| **M-1** — the milestone's own manifest gate went RED: the instrument rewrites the retained rows on every run, the manifest was regenerated by hand afterwards, and nothing detected that the report's **hand-transcribed cost tables** had gone stale | review 3 | **fixed** — a **new gate** `scripts/closure-report-check.py` re-derives every published figure from the retained rows and compares it with the report (48 checks, 0 failures; **verified to fail** when a cost figure is changed). The manifest is now regenerated from the **same** run the report's tables come from, and the report's cost tables are the final run's |
| m-1 — the manifest did not pin the analysis scripts | review 3 | **fixed** — `scripts/closure-*.py` are pinned with the artefacts they read; the manifest now covers **37** artefacts |
| m-2 — "total cost" had two definitions in the report and a third in the matrices script | review 3 | **fixed** — **every** table now uses the **median of the per-row totals**, and the report says so in both families' tables |
| m-3 — the theory driver's selection window included a second read of the theory file | review 3 | **fixed** — the rules are read **once**, in the preparation phase, and passed into the selection |
| m-4 — the excerpt of the prior milestone's paired table dropped the two rows that carry a **significant** p | review 3 | **fixed** — **all six** rows are reproduced, and the report states that the prior trade was significant under the secondary oracle |
| m-5 — the NIT-1 disposition mis-stated its own denominator | review 3 | **fixed** — the maximum is **787** characters and it occurs on **30** of the **72** refusals (all 72 are over 700) |
| n-1 — the wording "the production's second alternative" was ambiguous against the artefact | review 3 | **fixed** — the scope carries the **first** derived alternative (`hxt-a08`) whole, and the report now says so |
| n-2 — the summary sentence stated the comparison the next sentence declines to make | review 3 | **fixed** — the sentence now gives the closure's own rates and says the comparison is **not made** |
| n-3 — the registry's enumeration of the green tests summed to 51, not 52 | review 3 | **fixed** — the enumeration now accounts for the RED reproduction's own GREEN XML |
| n-4 — a garbled heading in the journey document | review 3 | **fixed** |
| n-5 — an unmatched bold marker and a stray list item in the journey document | review 3 | **fixed** |
| n-6 — the journey document said "three gaps" where it names five | review 3 | **fixed** |
| n-7 — the journey document described `CognitiveStore.recordProcedure` as dropping a superseded definition, and it does not | review 3 | **fixed** — it **throws `CognitiveConflictException(IMMUTABLE_RECORD)`** and writes nothing; the consequence named (the product never calls `retireProcedure`) is right and is kept |
| n-8 — the fixture's test asserted the gain only at the **proposed** assignment, while the documents claim it for **every** unobserved assignment | review 3 | **fixed** — the test now measures the gain of **every** unobserved assignment at **every** step and pins the stronger claim |
| n-9 — the matrices script's docstring said "12 rows per case" | review 3 | **fixed** — it says **36**, which is what the script prints |
| n-10 — the secondary oracle's row-level matrix was not published | review 3 | **fixed** — it is published in §5.5 |

---

## 9. The evidence retained

| artefact | what it is |
|---|---|
| `docs-v2/engineering/evidence/crj01-closure/MANIFEST.sha256` | **the immutable manifest** — the SHA-256 digest of **39** retained artefacts, one line each: the two grids' raw rows, every JUnit XML, the six author files, the locked theory, the locked corpus and its `structure.json`, the derived case set, **and the analysis scripts** — because the scripts are the only link between the artefacts and the published numbers, and a silent edit of one would change every number the report prints while the manifest still passed. `MANIFEST.sha256.sha256` holds the manifest's own digest, and that digest is quoted in the capability registry, so the chain is artefacts → manifest → registry. The report and the registry are **outside** the manifest **by construction** — the registry quotes the manifest's digest, so pinning the registry in the manifest would be circular |
| `docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-GRID-ROWS.json` | **576 raw paired rows** — every cell, with the case id, the condition, the strategy, the arm, the oracle's label, the decision, the reason, the outcome, the requirement sets, the alternatives and the five cost phases |
| `docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-SCOPES.json` | the scope rows — the support set and the validation outcome of every scope |
| `docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-THEORY-ROWS.json` | the **theory family's** rows — 8 cases × 4 arms, with each case's outcome, the author's expectation, the requirement sets, the alternative sets, the four arms' decisions and reasons, and the five cost phases |
| `docs-v2/engineering/evidence/crj01-closure/case-authors/Q1.json … Q4.json` | the **independently authored** document-family cases |
| `docs-v2/engineering/evidence/crj01-closure/case-authors/T1.json`, `T2.json` | the **independently authored** theory-family cases |
| `docs-v2/engineering/evidence/crj01-closure/theories/hxt.json` | the **locked** non-document structure (S2) |
| `matrix-core/src/test/resources/crj01-answer/hpx/` | the **locked** document corpus and its `structure.json` (S1) |
| `docs-v2/engineering/CRJ-01-CLOSURE-DEV-CASES.json` | the derived case set with the digests of every author artefact — the document family's 16 cases and the digests of **all six** author assignments |
| the JUnit XML of `EpistemicClosureServedTest` (12), `EpistemicClosureTheoryServedTest` (9), `LampHeldOutSplitTest` (4), `EpistemicClosureRedReproduction` (**RED and GREEN**), `EntailmentPrerequisiteOutcomeTest` (6), `AnswerDependencyDerivationTest` (4), `AnswerNecessityServedTest` (8), `AnswerNecessityRedReproduction` (1) and `EpistemicNecessityServedTest` (7) — **52 green tests and 1 red** | the proof that the reproduction fails without the correction, that the prior milestone's suites still pass, that the non-document family executes the same records, and that the lamp fixture is executable |
| `scripts/closure-*.py` | the corpus check, the case check, the case derivation, the gate, the analysis, the **manifest** and its **check**, the **matrices**, and the **report check** — every number in this report is re-derived by them, and `closure-report-check.py` compares the report's own figures against the retained rows (52 checks) and can **rewrite** them (`--write`) so that no published number is typed by hand |

---

## 10. The independence, attested and disclosed

The roles are distinct, and every deviation is disclosed rather than smoothed over.

| role | who | what it produced |
|---|---|---|
| **structure author S1** | an independent subagent | the corpus `hpx` and its `structure.json` |
| **structure author S2** | an independent subagent | the theory `hxt.json` |
| **question authors Q1–Q4** | four independent subagents | the document-family cases |
| **question authors T1, T2** | two independent subagents | the theory-family cases |
| **implementer** | the root agent (`lead`) | the production change, the tests, the instruments, the analysis |
| **adversarial reviewer** | two independent subagents, **after** the changes were stable | the findings of §8 |

**Disclosed deviations:**

- **S1** disclosed that a repository status listing printed the names of out-of-bounds paths
  without opening any of them.
- **Q3** disclosed that it did not open the sibling authors' files.
- **Q4** and **S2** disclosed that they read only the contract and the checker, and that **S2**
  disclosed that `git` fails in this environment (the `GIT_CONFIG_COUNT` environment defect).
- **S2** was **retried once** with a smaller assignment and an explicit file contract after its
  first delivery failed; the retry delivered.
- **Q4** was **retried once** on the same terms.
- **T2** delivered on the first attempt; **T1**'s delivery is recorded in §8.

**No sealed gold was read or transmitted. The sealed evaluation remains NOT EXECUTED. No
isolation probe was re-run; the prior verdict is reused as it stands.**

---

## 11. The exact commands

```bash
# the served suite, the non-document suite and the lamp fixture
export JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home
flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.EpistemicClosureServedTest" \
  --tests "io.matrix.knowledge.EpistemicClosureTheoryServedTest" \
  --tests "io.matrix.knowledge.EntailmentPrerequisiteOutcomeTest" \
  --tests "io.matrix.crj.microworld.LampHeldOutSplitTest"

# the RED reproduction — MUST FAIL
CRJ01_CLOSURE_RED=true flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.EpistemicClosureRedReproduction"

# the two measurements
flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.crj.closure.Crj01ClosureGridDriver" \
  --tests "io.matrix.crj.closure.Crj01TheoryClosureGridDriver"

# the gates, the analysis, the matrices and the manifest
python3 scripts/closure-corpus-check.py hpx
python3 scripts/closure-case-check.py docs-v2/engineering/evidence/crj01-closure/case-authors/*.json
python3 scripts/closure-cases.py
python3 scripts/closure-gate.py
python3 scripts/closure-analysis.py
python3 scripts/closure-matrices.py
python3 scripts/closure-report-check.py        # the report's figures against the retained rows
python3 scripts/closure-manifest.py            # write the manifest
python3 scripts/closure-manifest-check.py      # verify it
```

**After a re-run of either instrument, the report's cost tables MUST be re-derived** — by hand it
was the one thing that drifted, and the drift is now impossible to hide:

```bash
python3 scripts/closure-report-check.py --write   # rewrite the cost tables from the rows
python3 scripts/closure-report-check.py           # verify them
python3 scripts/closure-manifest.py               # then re-pin the manifest
```

**The manifest's own digest** is recorded in `docs-v2/engineering/evidence/crj01-closure/MANIFEST.sha256.sha256`
and quoted in the capability registry, so the chain **artefacts → manifest → registry** is
checkable with `sha256sum`. The manifest pins the **retained bytes**; it does not make a re-run
reproducible, because the rows carry measured nanosecond counts (§12, item 11).

---

## 12. What the milestone may NOT claim

The two independent reviews' findings are narrowed here into the claims the evidence supports.
Every item is a **limit of the claim**, not a defect of the implementation.

1. **It may NOT claim that the corrected rule is better than the incumbent.** H4 is **refuted by
   its own falsifier**: the case-level false-admission rate is lower (3/8 against 5/8) and the
   false-rejection rate is **higher** (3/8 against 0/8), and the exact McNemar on the case-level
   discordant pairs gives **p = 1.0**. **The coverage gate was met** (75 %), so this is a
   measured refutation, not an unexercised comparison.
2. **It may NOT claim that the ablation is over-strict.** H5's falsifier requires arm B's
   false-rejection rate to be materially above arm A's, and it is **0/8 against 0/8**. Arm B
   **does** keep incidental dependencies as requirements (24 of 48 rows carry one), but it does
   not refuse anything on this corpus. H5 is **refuted**.
3. **It may NOT claim that `UNAVAILABLE` means "nothing was taken back"** without qualification:
   the classification is made per conclusion against the workspace as it is, and a conclusion
   whose accounts were all **unverifiable** is `UNAVAILABLE` — which is the honest answer, but it
   is a statement about **verification**, not about the workspace's history.
4. **It may NOT claim that the six states are the same fact on the two families.** The two
   families' `INVALIDATED` are computed against different references (§4.2, §15 A4). What they
   share is the vocabulary, the record and the decision rule.
5. **It may NOT claim the conflict state refuses.** A conflict is **reported**; the requirement
   set of the account that holds decides (§15 A1). And it may not claim the conflict state was
   exercised by the **measurement** — the grid holds **0** `CONFLICTING` rows, because the
   production contradiction detector does not see the corpus's own conflicting pair (§4.3). It is
   exercised by the **served test**.
6. **It may NOT claim the "36 → 72" comparison as a retained measurement.** The pre-amendment
   number is **not retained** as an artefact (§8.2, m-6); it is an observation.
7. **It may NOT claim the RED reproduction is a run on the base commit `f444e47d`.** It is a
   reconstruction, faithful to the old **empty-set** path, and it is RED on that path (line 143).
8. **It may NOT claim the prior milestones' retained evidence is byte-reproducible.** A re-run of
   their suites regenerates the source identifiers their fingerprint hashes (§8.2, m-7). The
   owner's material was **restored** and the overwrite is reported.
9. **It may NOT claim the outcome mix demonstrates the correction's effect on its own.** The mix
   is identical for all three arms — it measures the derivation, not the arms (§5.3).
10. **It may NOT claim an arm comparison on the theory family.** The anchor has **no production
    input** there and both of its adaptations are **labelled as adaptations**; the ablation and
    the closure are **the same arm** on that family by construction (§5.7). The eight cases share
    one theory and are **clustered by author**. No p-value from that family is an inferential
    claim, and the accuracy of 0.875 is **not** an advantage over the anchor — the anchor's
    number under the other adaptation is 0.500, and under this one it is 0.500 as well.
11. **It may NOT claim the manifest makes a re-run reproducible.** It pins the **retained bytes**;
    the rows carry measured nanosecond counts, so a re-run produces different bytes and the
    manifest must be regenerated. Its job is to make an **edit** visible. **What makes the
    report's own figures trustworthy is a different mechanism**: `closure-report-check.py`
    re-derives them from the retained rows on every gate run, and `--write` puts them in.
12. **It may NOT claim that the cost figures are stable across runs.** They are **measured**, and
    they move; the boundary ratio was **1.45×** in the final run against a **3×** boundary, and
    it was 1.46× and 1.52× in the runs before it. **The ratio is reported from the final run and
    the gate checks the report against that run's rows** — the figure is a measurement of one
    run, not a constant of the system.
13. **It may NOT claim the lamp fixture is the next wave, or that the next wave was run.** The
    fixture establishes that the split **exists** and is **executable**; it authorizes nothing,
    adds no endpoint, promotes no procedure and measures no distinct task before and after a
    revision (§6.5 of the journey document).
14. **It may NOT claim the next wave's comparative test is reachable on the lamp world.** That
    world holds **exactly one** independent out-of-sample observation, so the discordant-pair
    denominator is at most one and the exact binomial returns **p = 1.0** however the arms behave.
    The wave is scoped to a **mechanism-only pilot** and the comparative test needs a larger
    input domain.
15. **The sealed evaluation remains NOT EXECUTED**, and no hidden gold was read or transmitted.

---

## 13. What remains

1. **The minimal requirement set** — the pivot of §7. Not implemented, not claimed. **The theory
   family confirms it from the outside**: the independently authored cases named the **raw**
   premise sets and the production **reduced** them (`{hxt-a08, hxt-a09}` → `{hxt-a08}`), which
   is the entailment family's behaviour that the document family does not yet have.
2. **The open question of §7** — whether the oracle's notion of "necessary evidence" should follow
   the closure's. **For the owner.**
3. **The conflict detector's blindness** (§4.3) — the production detector does not see the
   corpus's own conflicting pair. Not fixed here: the detector is a production facility outside
   this milestone's scope, and changing it would be a new change without preregistered support.
4. **The theory family's three label disagreements** (§5.7) — the authors wrote `INVALIDATED` and
   `CONFLICTING` against the **scope**, and the production family computes them against the
   **recorded verdict**. The families' own semantics are **not** changed here; the disagreement
   is measured and disclosed.
5. **The next ACTIVE-DISCOVERY journey** — specified, preregistered, its falsifier **F4 corrected**,
   its **fixture executed** over the existing lamp classes, and **not executed**;
   `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md` §6.5. **Four** integration gaps
   are named there (M1 the missing authorization, M2 the proposal's absence from the durable
   episode record, M3 the unmeasured distinct-task outcome, M4 the exhausted domain), and the
   comparative test needs an environment with a larger input domain.
6. **The sealed evaluation** — NOT EXECUTED, as preregistered.

### H2 transfer CI diagnosis

One GitHub run failed the historical H2 test's learned-method selection assertion after a successful
served request. Seven local candidate runs and the baseline probe passed. Both H2 paths bypass the
structured criterion. The selector's fixed promotion-time cost and variable reference cost explain
how a different method can win. The GitHub log omitted the selected plan, so the exact selection on
that failing run remains unverified. The probe and commands are retained in
[CI-DIAGNOSIS.json](evidence/crj01-h2-ci-diagnosis/CI-DIAGNOSIS.json).
