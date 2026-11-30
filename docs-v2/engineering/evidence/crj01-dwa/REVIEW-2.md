# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the ACCEPTANCE review

**Kind:** the second, independent, adversarial review — an **acceptance** review, asked
whether the wave may be accepted, and told to say plainly what blocks it if it may not.
**Reviewer:** an independent AI agent, given the contract, the report, the retained
evidence, the drift instruments, the canonical registers and the gate, and forbidden to
modify any file or to run the test suite.
**When:** 2026-12-01.
**Verdict returned:** **REJECT** — with four blockers.

> "**a preregistered falsifier (F7) was triggered in the wave's own headline arm and the
> report states the opposite as verified fact**, a **published figure does not derive from
> the retained artefacts**, and the **independent adversarial review artefacts the report and
> README claim to hold are empty files that the manifest pins as valid**."

The review also **confirmed** what it could not fault: the six states are separate in an
append-only ledger; the epoch is a regime and the announcement carries no rule and no
outcome; the successor is re-derived from the whole frozen family; the history is never
rewritten; the activation is atomic; **no unannounced-label leak**; **no gold leak into
product logic**; and the report's own §4 table was **flawless — 120 of 120 cells**.

---

## BLOCKER 1 — the reserved path PROBED THE WORLD in the unannounced arm

> "The **investigation override**… is applied afterwards and never consults `reserved`…
> A reserved request therefore (a) causes a **world probe**, (b) causes **ledger writes**…
> F7 **fired** in the unannounced arm — the arm that carries the headline result — and the
> wave reports F7 as **not fired**."

**RESOLVED — and the finding was TRUE.** The investigation override set `probed` without
consulting the reserved flag, so a reserved request during an open investigation DID probe
the world and DID write to the ledger. That is the wave's own preregistered falsifier **F7**
firing, and the report had stated the opposite.

**The fix.** The override is now guarded: a reserved request is **INERT** — the world is not
asked, the ledger is not written and the model is not moved, and the investigation waits
for the next ordinary request. The property is now **measured**: the rows carry
`reserved_request_probes` and `reserved_request_ledger_writes`, both **0** in all sixteen
rows, and the retention script **fails** on a non-zero value. The gate has a case for it.

## BLOCKER 2 — a published figure did not derive from the retained artefacts

> "`dwa-w1`'s at **1**" — "The retained artefacts say **2**, not 1… the world's author says so
> explicitly… **A figure that a human typed into the report and that no instrument
> re-derives** is precisely the class of defect the predecessor wave's review found."

**RESOLVED.** The figure is **2** and the report says 2. The corner counts are now
**re-derived by the retention script** from the frozen world specifications, and a mismatch
is a FAILURE.

## BLOCKER 3 — the retained independent reviews were empty files

**RESOLVED.** `REVIEW-1.md` and `REVIEW-2.md` hold the two reviews and their resolutions,
and the retention script **refuses a pinned artefact that is empty**.

## BLOCKER 4 — the "blind" reservation was not blind, and the gate checked the claim

> "the author's own `notes` **use** that knowledge… the world author was given the eight
> canonical keys **and** the structural rule, and therefore could derive the reserved set."

**RESOLVED BY DISCLOSURE AND BY A DERIVED CHECK.** The reservation is still a **blind
structural rule** — the truth was never consulted to pick the instances — but the world
author was given the domain and the rule and **could derive the identities**. The gate now
**derives** the reserved set from the structural rule and asserts that it equals the
instrument's, and the report discloses the authorship consequence: `dwa-w1`'s degeneracy is
a consequence of the authoring, not only of the rule's blindness.

## THE RESERVATIONS

- **R1 — four RED failures fail on a precondition, not on the property their control names.**
  **RESOLVED**: the unchanged control, the transient-fault control, the interrupted control
  and the workspace-isolation control now assert their property in a way that does not turn
  them into proxies for "the mechanism ran".
- **R2 — `investigation_cost_probes` was a ledger-event count wearing a probe-count name.**
  **RESOLVED**: renamed to `investigation_discrimination_probes`, and the report says the
  probes are not additive over the learning baseline.
- **R3 — the drift instruments are pinned by no manifest.** **RESOLVED**: the three scripts
  are in this wave's manifest.
- **R4 — §1's headline sentence overstated.** **RESOLVED**: it now says "in the **switching**
  arms".
- **R5 — the enforced headline was an arm-level count while the unit of analysis is the
  world.** **RESOLVED**: the retention script requires the **world-level** figure and treats
  the arm-level count as descriptive.
- **R6 — the necessity comparison had an implicit denominator.** **RESOLVED**: the report
  states "the enabled **switching** arms (n = 4 arms in 2 worlds)".
- **R7 — the design's acceptance criterion 9 was not met and the registers did not say so.**
  **RESOLVED**: `TASK-CRJ01-DWA-09` records the second, retained falsification explicitly.

## THE REVIEWER'S OWN PROPOSAL

> "make 'the reserved path is inert' a property of EVERY arm, not of one arm, and let the
> retained rows carry it as a measured column… **Its falsifier:** if any reserved request
> causes a probe, a ledger write, or a version write, then the claim is **FALSIFIED**."

**DONE**, and the falsifier was **honestly run**: it fired, the claim was falsified, the
fix was made, and the number is now a retained, re-derivable **0**.

## THE HISTORICAL BOUNDARY — the reviewer's verdict: **NO FINDING**

> "the WMR history is intact, and the wave did not weaken it… the manifest was **not**
> re-pinned; `git diff 5b868f70 -- docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md` is
> **empty**… the `wmr-retain.py` modification this wave made is a **strengthening**."
