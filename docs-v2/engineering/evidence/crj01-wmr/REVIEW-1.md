# CRJ-01 / WORLD-MODEL-REVISION — REVIEW-1

**Status:** **CANONICAL — a completed independent review, and its resolutions.**
**Reviewer:** an independent MiniMax-backed reviewer who did not write any of the wave's code
and was told to modify **nothing**.
**Date:** 2026-11-30. **Baseline under review:** `77b55b9a7bb063c9300125b436333423bccf07d5`.

---

## 1. What was commissioned

The reviewer was given the wave's **contract** (the preregistration), the **implementation**
(the production diff and the new files), the **gate** and its instrument, the two **frozen
family catalogues**, the **retained evidence**, and **ten specific questions**:

- **Q1** — is each of H1–H15 exercised, and is the assertion strong enough to go red?
- **Q2** — does the reserved assignment really stay untouched?
- **Q3** — is the "prediction-only" answer really side-effect-free?
- **Q4** — is the exhaustion/insufficiency logic sound?
- **Q5** — is the atomicity claim real?
- **Q6** — is the reconciliation after an interrupted request sound?
- **Q7** — does the mechanism change any default?
- **Q8** — are the frozen families genuinely blind and genuinely frozen?
- **Q9** — are the preregistration's acceptance criteria met?
- **Q10** — what is the single most serious weakness of this wave?

The reviewer ran the named gate twice — GREEN and with `CRJ01_WMR_RED=true` — and read the
code. It did **not** run the historical suites.

## 2. The verdict, in the reviewer's own words

> *"the wave measures exhaustion and calls it detection, and its own artefact proves the two
> are indistinguishable — while the gate asserts the detection."*

> *"the wave is **honest** about this in the report, the ROADMAP and OPEN-QUESTIONS — which is
> to its credit, and which is why my verdict is 'the wave's **narrative** is right and its
> **instrument** is not'."*

The runner-up, in the reviewer's own words:

> *"the published gate is **not re-derivable** — the report's §2 numbers, the retained XMLs
> and the manifest have all drifted from the source while the report still presents them as
> verified, and the project's own earlier wave was explicitly criticised for exactly this."*

## 3. What the reviewer found

| severity | the count | the headline findings |
|---|---|---|
| **BLOCKER** | 1 | the "misspecification detected" control does **not discriminate**, and the gate asserts it anyway |
| **MATERIAL** | 9 | the published figures and the manifest do **not re-derive**; `CanonicalCycleBuilder` changes the **default** path; the oracle crosscheck is a **tautology**; the 9-of-9 headline is **not gated**; several **RED** failures are **incidental exceptions**; `stateOf` counts a **held** observation as observed; a zero-survivor reconciled model **crashes**; C12's wording is **false**; the reconciled row's disposition **contradicts itself** |
| **MINOR** | 9 | the reservation is not honoured inside `proposalFor`; the freeze does not cover the instrument; the provenance assertion **cannot fail**; the split's rationale reads as post-hoc; the staleness check is outside the transaction; the timestamp breaks idempotency; the report misdescribes the index; the "strict subset" is asserted as a count; two cosmetic regressions |

The full finding list, each with its file, its line and the change it requires, is in
§13 of `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md`.

## 4. The resolutions

**Every BLOCKER and MATERIAL finding is resolved**, and two of the MINORs are deliberately
**kept as the reviewer stated them**, because the reviewer was right:

- **H4 is near-tautological.** The session picks the argmax *by construction*, so "the
  proposal is the maximum" restates the implementation. The genuinely new content is that the
  **durable record** names the right assignment and gain — and that is what the gate asserts.
  The wave says so rather than claiming more.
- **The concurrency bound of H2** stands: one writer. It is now stated in the store's own
  comment and in the report's §9.4 rather than left implicit.

The review's finding that produced the **sharpest** change was the BLOCKER. It led to a
**better** result than the wave had: the **system** does detect a wrong prior — perfectly, 3
of 3 misspecified families against 0 of 6 well-specified ones, under both journey orders —
and that detection is the **pre-existing** W45 disposition rule's work, **not** the
world-model chain's. The wave's own mechanism contributes nothing **reliable** to it, and the
wave says so.

The BLOCKER also produced the drift-prevention instrument: `scripts/wmr-retain.py --check`
verifies the manifest and **re-derives every published figure** from the retained artefacts,
so the reviewer's runner-up cannot recur silently.

## 5. What this review does NOT establish

- It does **not** verify the historical suites' numbers — it was instructed not to run them.
  The wave runs them separately and publishes their result.
- It does **not** certify the wave's **acceptance**: it is one of **two** independent reviews,
  and the second — the acceptance review — is `REVIEW-2.md`.
- It does **not** make the wave's reserved evaluation scoreable: the denominator of answered
  cases is **zero**, and no review can change that. It is a fact about the world.
