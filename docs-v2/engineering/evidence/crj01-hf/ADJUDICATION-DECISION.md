# CRJ-01 / HYPOTHESIS-FORMATION — the Stage 1 adjudication decision

**Status:** RESEARCH

The experiment stopped at the Stage 1 evidentiary boundary. The gate for Stage 2 stayed closed.
**Date:** 2026-11-30 (Europe/Moscow) · **Baseline:** `d6dab720771b82977aaf7539ce2ab22c6c5c5ef9`

## 1. WHAT THE SERVED GATE MEASURED

`io.matrix.cognitive.HypothesisFormationServedTest` — **6 tests, 0 failures** (GREEN),
**6 tests, 1 failure** (RED, `CRJ01_HF_RED=true`). The gate runs the real serving route
(`POST /v1/cognitive/observe` → `CognitiveService` → `CognitiveKernel`) over three arms that
share **one authorised observation history**: the wrong prior (`hf-fam-exc-v1`) and the
initial-family member (`hf-fam-inc-v1`) see **identical values**, and the assignment-correlated
sensor fault differs from them **only** at the assignment it corrupts.

| measured | wrong prior | initial-family member | correlated sensor fault |
|---|---|---|---|
| the observation at the corrupted corner | the world's truth | the world's truth | the opposite of the truth |
| the model's standing there | **HELD** — a contrary reply to a unanimous prediction | applied | applied |
| the model after the journey | unchanged (1 survivor) | narrowed to the truth | narrowed **away** from the truth |
| a discrepancy in the baseline's ledger | **yes** | no | **no — the fault is invisible** |
| the family's joint admissibility | **empty** | non-empty | **non-empty, although the model is wrong** |
| the durable evidence after a repetition | **did not grow** | did not grow | did not grow |
| the held case's disposition | **UNRESOLVED** | — | — |
| a review that RESOLVED it (`ACCEPTED`/`REJECTED`) | **none** | none | none |

## 2. THE FOUR THINGS THE MEASUREMENT ESTABLISHES

1. **A repetition from the same correlated channel cannot certify evidence.** The world was
   asked again and the durable evidence did **not grow**: a repeat of the same question with the
   same answer is the **same canonical case**. The repeat is an echo, not a second observation,
   and no amount of asking the same channel again can make it one.
2. **A held row does not become admissible by being durable.** The wrong prior's contradiction
   is durable, visible and permanently `UNRESOLVED`, and it does **not** constrain the model.
   The served route *writes* the case's initial disposition and it *does* adjudicate the
   contradiction in the adaptation ledger — but it never **RESOLVES** it: every adjudication
   in the workspace has the disposition `ELIGIBLE` or `UNRESOLVED`, and **no review ever
   accepts or rejects**. (The workbench wrapper CAN call the store's adjudication writer,
   but **no served caller** calls the wrapper, so nothing on the served route can decide a
   held case.)
3. **The joint admissibility of the family is not a certificate either** — and it is a
   **harness-side** computation over the durable cases (the same rule the independent P0 gate
   implements), not a capability the served route has. It is empty for the
   wrong prior — the fact the wave needs — but it is **non-empty for the faulted arm, whose
   model is wrong**. The computation uses the learner's own **prior** as its reference, and the
   prior is exactly the thing under question. It therefore certifies nothing on its own.
4. **The baseline's reachability differs, and neither arm reaches a verdict.** The wrong prior
   raises a `PREDICTION_DISCREPANCY`; the correlated fault raises **nothing at all**, because the
   prediction at the corrupted corner was SPLIT and the wrong answer was applied. The baseline
   does not establish a change in any arm.

**The RED run is the executable counterexample.** It asserts what the milestone needs — a
review that decides the held contradiction, and a family declared refuted — and it fails on
exactly that assertion.

## 3. THE MINIMAL SPECIFIC ADJUDICATION DECISION THAT IS NEEDED

**The question, in one line:** *what may turn a HELD contradiction into admissible evidence?*

The measurement says the answer cannot be "the same channel again" and cannot be "the family's
own prior". Two candidates remain, and **both need an authorisation that does not exist
today**, so the choice is an owner's and not the milestone's:

**Option A — an out-of-channel REVIEW of the held case.** The repository already has the
decision type (`io.matrix.knowledge.ObservationAdjudication`), the transition table
(`ObservationDisposition.canTransitionTo`), the durable history and the fields that exist for
exactly this purpose (`contradictedPredictionId`, `modelRevisionId`, `resolvedBy`). What it
does **not** have is a **served** caller that decides a held case: the workbench wrapper can
call the store's writer, but nothing on the served route calls the wrapper.
*Minimal change:* the served route records an explicit adjudication **request** for a held
case, and a reviewer **outside the observing channel** accepts or rejects it. Only an
`ACCEPTED` decision may make the held row admissible.

**Option B — WITHDRAWN.** A second state revision from the **same** channel does not
establish independence: it is the same instrument, and the matched pair shows exactly why —
the identical history refutes one truth correctly and the other falsely, so a second answer
from the same channel would refute the second truth just as wrongly. The Stage 1 acceptance
review reached the same conclusion independently. **Option B is withdrawn.**

**Option A — an out-of-channel REVIEW of the held case, and only that.** The contract is
already there: `ObservationAdjudication` carries `caseId`, `previousDisposition`,
`disposition`, `contradictedPredictionId`, `resolvedBy`, `resolvedAt`, `modelRevisionId` and
`requestId` — the fields an occurrence-bound, epoch-bound decision needs — and
`ObservationDisposition.canTransitionTo` refuses every transition that is not a review.

**The inspection result — and the decision this leaves to the owner.** The writer that can
produce `ACCEPTED` or `REJECTED` is `KnowledgeStore.adjudicateObservation`. It **does** have a
production caller — the `KnowledgeWorkbench.adjudicateObservation` wrapper calls it — but
**that wrapper has no SERVED caller**: the served route writes only the case's **initial**
disposition (`ELIGIBLE`/`UNRESOLVED`). The precise claim is therefore **"no served
caller"**, not "no production caller". **There is therefore NO already-trusted authority that can bind
such a decision to the examined specific occurrence and the current epoch/model today.**

So the decision is narrowed to one question with one acceptable answer: *which already-trusted
authority, if any, may bind an `ACCEPTED`/`REJECTED` decision to the examined occurrence and
the current epoch/model?* If none can be named, the mechanism is **not allowed to certify**,
the verdict stays **UNRESOLVED**, and the milestone's negative result stands.

**The interim rule, already justified by the measurement and already in force:** a held
observation may not become admissible evidence by being durable; a repetition may not certify;
the joint admissibility of the family may not be used as a certificate on its own; and **no
simulator flag, private world label or fixture knowledge may adjudicate** — the fixture's
fault is visible to the learner only as the value the world returns.

## 4. WHY THE MILESTONE STOPS HERE

Stage 1's verdict is **UNRESOLVED**, not "the family is refuted". The wrong prior's held
contradiction has no adjudicator, and the only computation that would separate it from a
correlated fault uses the very prior that is under question. Declaring the family refuted
would be **asserting an adjudication the served route cannot make** — exactly the failure the
predecessor wave recorded, where a family that could not be refuted was silently carried.

**Stage 2 is therefore ungated**, and no generator, grammar search or candidate standing has
been implemented: the commissioned scope was cancelled before it wrote a line, and nothing
from it is reused.

**The next falsifiable decision:** the owner chooses **Option A or Option B** above (or a
third), after which Stage 1 can be implemented as a served adjudication and re-measured on the
same three arms — with the prediction that the wrong prior reaches a **refutation** and the
correlated fault reaches **UNRESOLVED**, and with the falsifier that the correlated fault is
declared refuted.
