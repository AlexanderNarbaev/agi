# CRJ-01 / WORLD-MODEL-REVISION — REVIEW-2 (the acceptance review)

**Status:** **CANONICAL — a completed independent acceptance review, and its resolutions.**
**Date:** 2026-11-30. **Baseline under review:** `77b55b9a7bb063c9300125b436333423bccf07d5`.

---

## 1. What was commissioned and what it read

An independent acceptance review of the wave **against its preregistration**. It read the
wave's report and preregistration, the changed cognitive sources, the gate and its
instrument, the two frozen family catalogues, and the changed engineering and governance
documents. It did **not** run the tests, and it did **not** read the evidence directory
(untracked owner evidence). It touched no evaluator, no secret and no database.

## 2. The verdict, in the reviewer's own words

> **«Квалифицированное одобрение механизма, но НЕ готов к приёмке в текущем виде.»**
> *Qualified approval of the mechanism, but NOT ready for acceptance in its current form.*

> *"the code of the mechanism and its central measurement I re-checked independently and they
> agree; the blockers are in the layer of evidence and reporting: the published gate numbers do
> not correspond to the gate's own source, the report cites a test that does not exist, two
> canonical registers publish different numbers for one manifest, and 'no model mutation' and
> 'defaults unchanged' are refuted by the code and by the wave's own test."*

The reviewer's summary of where the blockers were: **"the layer of evidence and reporting"** —
the mechanism itself was verified independently and found to agree.

## 3. The four blockers

| # | the blocker, in the reviewer's terms | what it demanded |
|---|---|---|
| **B1** | **the published gate numbers do not derive from the gate.** The report said "21 tests" and "RED 21/16"; the catalogue said "21 methods"; the catalogue's own preamble said "14 of its 20 methods fail"; the RED scope said "the **two** catalogue-provenance tests" where the source has **three**. The retained XMLs therefore could not be a run of the current source, and the gate of defect D1 had **no retained proof** | re-run both scopes on the current tree, re-pin the numbers in the report, `PROJECT-STATE.md`, `ROADMAP.md` §4.18, `OPEN-QUESTIONS.md`, `DECISION-REGISTER.md` and **both** catalogue scopes (including the preamble), and re-hash the manifest |
| **B2** | **a "genuine no-survivor" is not distinguishable from probe-exhaustion by the state, and it is not covered by the gate.** The held/conflicting case is distinguishable (no row), but the empty-set case and the exhaustion case **share one `state=INSUFFICIENT`** and differ only in free text. The report disclosed it and then still left **H7 = SUPPORTED** — while admitting the empty-set branch "is not reached on this world". And the wording of the exhaustion rule ("permitted") is **stronger than the computation**, which excludes only the reserved and the already-applied assignments and does not model an authorisation refusal | a gate test with a family that errs at a corner where the survivors are **not unanimous** (so the observation is applied, not held) → empty survivors → exactly one new version, `state=INSUFFICIENT`, a reason containing "NO candidate", and a served answer that abstains **without crashing**; and H7 rewritten as "SUPPORTED for narrowing/conflict/exhaustion; empty-set **NOT ESTABLISHED** without a gate" |
| **B3** | **the prediction-only path CAN change the model**, and the claim "no revision, no model mutation" is refuted by the wave's **own** C11: after an interrupted request the reserved answer grows the chain from 1 to 2 and changes the active version. The invariant that actually holds is "the answer does not narrow the model, does not ask the world, does not create a case, and no version names reserved" — and this contradicts the preregistration §4.4/C12, the report §4/§7/§10 and the canonical registers | either move the reconciliation out of the answer path (to service start / recovery), **or** reword the invariant in the preregistration-derived documents and add to C12 the case "the chain disagrees" (the answer may write a `RECONCILED` version, but it must not name reserved) |
| **B4** | **the restart's provenance can lie.** `reconcileWorldModel` creates the INITIAL version from the **rebuilt** model when there is no active version. If the workspace already holds durable observations — the ordinary production case of enabling the mechanism on an existing workspace — the rebuilt model is already narrowed, while the reason claims "no observation has constrained it yet" and `priorSurvivingCount == survivorCount` hides it. And the report **misdescribes the index** | the chain's start must be truthful about the prior applied observations, and the index sentence corrected |

## 4. The resolutions

**Every blocker is resolved.** The full table, with the exact change each one received, is in
§14 of `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md`. In summary:

- **B1** — both scopes re-run on the current tree (**24 tests, 0 failures**; the RED is **24
  tests, 18 failures**); every document that carried a number now carries the re-derived one;
  the catalogue's preamble and its RED scope's description are corrected; and
  `scripts/wmr-retain.py --check` now **fails** when a published figure stops deriving from
  the retained artefacts. The D1 gate has a retained proof: the GREEN XML covers the current
  source.
- **B2** — the three outcomes are **typed** (`INSUFFICIENT_NO_SURVIVOR`,
  `INSUFFICIENT_EXHAUSTED`, `INSUFFICIENT_CONFLICTED`), and the gate carries **the proof**
  that the empty-set state **cannot be produced by the served path**: an observation is
  applied only when the prediction was **not unanimous**, and a not-unanimous prediction
  always leaves at least one candidate standing; an observation that would empty the model
  makes the prediction unanimous, which makes it **held**, which writes **no version**. The
  review's own suggested instrument — "a non-unanimous Boolean forecast with no explaining
  survivor" — is **logically impossible** (a Boolean value over a non-empty candidate set
  always has an explaining candidate), and it is **not** implemented; the wave reports the
  state as **not reached on the served path** with the proof. The "permitted" wording is
  corrected to "allowed", with the reason a disallowed probe would not narrow the model
  either.
- **B3** — the reconciliation is **split**: the RESTORE path only **detects**, and the
  **repair** — which writes — happens on the **learning** path. A reserved answer that
  arrives while a repair is pending **FAILS CLOSED**: it writes nothing, the chain is
  unchanged and the world is not asked. The gate asserts all of that, that the learning path
  performs the repair, that the interrupted assignment is **not re-probed**, and that a
  second restart writes nothing. C12's wording is corrected to the invariant that actually
  holds: **no version, no probe, no observation, no case**.
- **B4** — a new disposition **`PRIOR`** says that the model was built from observations
  that were already committed, the reason names how many, and the false "no observation has
  constrained it yet" is gone; the gate asserts all three. The index sentence is corrected to
  **`(episode_id, sequence)`**, as the code has it.

## 5. What this review does NOT establish

- It did **not** run the tests, so it is not a verification of the numbers it checked — it
  checked that the numbers **were derived** from the gate's source, and the wave then re-ran
  both scopes and made the derivation checkable by script.
- It does **not** certify the wave's **reserved evaluation** as scoreable. The denominator of
  answered cases is **zero**, and that is a fact about the micro-world's four-assignment
  domain, not a defect a review can close.
- It does **not** make the wave's **concurrency** claim broader than one writer.
