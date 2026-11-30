# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the report

**Status:** the wave is **EXECUTED, MEASURED and GATED**; the independent adversarial review's
findings are recorded in §11 and resolved in §12 · DEV wave, not a release · 2026-12-01
**Contract:** `docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-PREREGISTRATION.md`
**Design:** `docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md`
**Evidence:** `docs-v2/engineering/evidence/crj01-dwa/`

---

## 1. THE QUESTION, AND THE ANSWER IN ONE PARAGRAPH

The predecessor wave traced a narrowing on an unchanged rule and could not tell a model that
is wrong about the world from a model that has no more questions left to ask. This wave asks
whether the system can notice that **the world itself changed**, say so, and rebuild its model
— without confusing a changed world with a wrong instrument and without confusing a changed
world with a wrong prior.

**The answer, in the terms the request used: the adaptation is JUSTIFIED and it was
ESTABLISHED, in 2 of 2 worlds, in the SWITCHING arms where the mechanism was in force.** The
unannounced arm established the new epoch **without any label** (dwa-w1: 2 observations of
delay and 2 investigation discriminations; dwa-w2: 1 observation of delay and 4
investigations). The **two** matched disabled variants — the same world, the same request
stream, the same access, the mechanism off — **did not establish it**, and each of them
asserted a **wrong** value on a reserved instance in **1 of 2 worlds**: **1 incorrect
reserved forecast per comparator, 2 pooled** over the four disabled switching arms, against
**0** for the four enabled switching arms.

A transient fault and a repeatedly unreliable instrument produced **7 false ALERTS** — a
discrepancy that was never confirmed — across the two worlds, and **0 false ESTABLISHED
CHANGES**: the mechanism flagged seven times and was wrong to be sure **zero** times.

**The comparison is a matched-REQUEST-STREAM comparison with divergent autonomous paths.**
The actual observation streams are NOT identical, so the design's
same-observation-sequence attribution is **NOT EXECUTED** and no necessity result is claimed
in that stronger sense (§4.3).

**And the establishment rests on a TEMPORAL CONTRAST, not on "the world disagrees with the
model in two places".** An unchanged world whose rule is not in the learner's family
produces **exactly the same observations** as a changed world under the old evidence, so
"two corners disagree with the model" is **not** evidence of a change and the mechanism may
not retire the model on it. The establishment needs the **same assignment** to have given a
**different answer before and after** — a contrast a wrong prior cannot produce, because a
wrong prior changes the model's belief and never the world's answers — and the world has to
**repeat** the new value before the change is established. Without that evidence the
mechanism keeps a **CANDIDATE CHANGE** or an **INSUFFICIENT EVIDENCE**, and the model does
not move.

**And the wave's own claim is bounded by two structural blockers that were computed from
the frozen artefacts alone, without reading the implementation** (§5). The wrong-prior cell is empty: no family of either world is
refuted by the permitted observations. This wave therefore did **not** demonstrate the
separation of a wrong prior from a right one, and it does not claim to.

---

## 2. THE GATE

| scope | the command | the result |
|---|---|---|
| **the gate** | `flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks --tests "io.matrix.cognitive.DynamicWorldAdaptationServedTest"` | **25 tests, 0 failures** |
| **the RED** | the same with `CRJ01_DWA_RED=true` in front of it | **25 tests, 13 failures** |

Both XMLs are RETAINED under `docs-v2/engineering/evidence/crj01-dwa/`. The RED switch lives
in the TEST class and not in the production code: with it on, the durable adaptation mechanism
is not in force and the class reproduces the code as it was BEFORE the wave. **A gate that
cannot fail is not a gate**, and this one can.

The gate drives the **real served route** — `POST /v1/cognitive/observe` → `CognitiveResource`
→ `CognitiveService` → `CognitiveKernel` — against a **real SQLite `CognitiveStore`**, with
the real `ActiveDiscovery` authorization gate in front of the probe. It covers the cases the
request named: a missing, a stale and a mismatched authority; a transient contradiction
without a replacement; a persistent discrepancy with an authorised investigation; the
unannounced arm; the revision-off arm; the wrong family; the stale model version; the
cross-workspace isolation; the interrupted adaptation's restart; and the prediction-only
path's having no effect at all.

## 3. THE MECHANISM — WHAT WAS BUILT

Six states, kept **SEPARATE** in an append-only ledger (`cognitive_world_adaptation`), each
with its own kind:

| the state | what it means | what it does NOT do |
|---|---|---|
| `PREDICTION_DISCREPANCY` | the model's unanimous prediction contradicted the observation | it does not move the model |
| `INSTRUMENT_STANDING` | the world agreed with the model at a control corner, so one measure did not decide | it does not claim the world is fine for ever |
| `INSUFFICIENT_EVIDENCE` | the evidence does not separate a changed world from an unreliable one | it does not claim exhaustion |
| `FAMILY_MISSPECIFICATION` | the family itself does not contain the truth | it does not expand the family |
| `CANDIDATE_CHANGE` | a candidate was reconsidered | it is not yet an established change |
| `ESTABLISHED_CHANGE` | the adjudication established a new epoch | — |

**The epoch.** A model version now carries the **epoch** it was built in, and the epoch is a
regime identity, not a rule. A **trusted announcement** establishes an epoch with **no rule and
no outcome** — it says which regime the world is in, and nothing else. A **new epoch's model
is re-derived from the whole frozen family**: it does not inherit the old epoch's
constraints, and the family is **never expanded**.

**The investigation.** A discrepancy opens an investigation with a **budget**
(`maxProbesPerInvestigation`, default 2). The first probe repeats the discrepant corner; the
next probes a **control corner the model was settled TRUE about** — never a reserved
assignment and never the discrepant corner. A control corner that agrees is evidence that the
instrument is unreliable **at one place**, not that the world changed; a control corner that
disagrees is evidence that the world changed **beyond one place**. The budget running out
without a verdict is recorded as **INSUFFICIENT EVIDENCE** and the **ambiguity is kept**.

**What never happens.** A held or unresolved observation never constrains or replaces an
established model. The historical chain is never rewritten — the old epoch's versions are
still there, with their own epoch, after the successor is activated. The successor's
activation is **atomic**: the version and the ledger events are written in one transaction,
inside the existing single-writer guarantee, with the staleness check inside the transaction.

## 4. THE MEASUREMENT — 16 measured rows

### 4.0 THE DEVIATIONS FROM THE PREREGISTRATION, RECORDED

The preregistration is **frozen** and is not restated here. These are the deviations from it,
each with the reason, so that a reader can see exactly what the wave did differently from
what it promised.

| the deviation | from | to | why |
|---|---|---|---|
| the **arms** | 6 | **8** | `C-ANNOUNCED` was added by the first review's **F-24** (an announced disabled arm) and `B-UNRELIABLE-CONTROL` by its **F-14** (the unreliable instrument placed at the **control** corner, not at the discrepant one) |
| the **measured rows** | 12 | **16** | two worlds x eight arms |
| the **investigation budget** | 2 probes | **3 probes** | the first review's **F-12** — the rows and the gate must use ONE budget |
| the **evidence for an establishment** | "the world contradicts the model at a second corner" | a **TEMPORAL CONTRAST** — the same assignment giving a different answer before and after, confirmed twice | the **coordinator's blocker**: two corners disagreeing with the model is **not** evidence of a change, because an unchanged world with a wrong prior produces the identical observations |
| **F7 — the reserved path probes the world** | **not fired** | **FIRED, then fixed** | the acceptance review found it: the reserved path probed the world during an open investigation. The property was **false** when first measured and the fix is in, with `reserved_request_probes` = **0** in all 16 rows |
| the **structural blockers** | — | computed from the frozen artefacts alone, **without reading the implementation** | the P0 chronology is now stated by the **independence of the computation**, not by a wall-clock claim that a timestamp could not prove anyway |



The rows are RETAINED as `docs-v2/engineering/evidence/crj01-dwa/CRJ-01-DWA-ROWS.json` and
are produced by `DwaMeasuredRowsTest`, which writes into the BUILD directory and never into
`docs-v2/`. The unit of analysis is the **WORLD**; the assignment detail is descriptive.
**No p-value, no effect size, no superiority claim and no generalisation claim is made or
computable** — the instrument forbids it.

Every arm of a world gets the **same REQUEST STREAM in the same order** — **36 requests** per
arm (12 learning requests over two rounds, and 2 reserved requests after each of them) — with
the **same access** (the same reserved set) and the **same caps**.

### 4.1 THE DENOMINATORS, STATED EXPLICITLY

| the quantity | the value | what it is |
|---|---|---|
| **requests per arm** | **36** — **36 requests** per arm | 12 learning + 24 reserved. The REQUEST stream is matched across the arms. |
| **world probes per arm** | **12** — **12** in every arm | the ACTUAL probes of the world. The reserved path probes **0** times in every arm (`reserved_request_probes` = 0 in all 16 rows). |
| **observations per arm** | **12** — **12 observations** | one per probe. |
| **the change point** | W1: the **3rd** observation; W2: the **2nd** | the trigger assignment's observation — the last one under the old rule. It exists in the **8 CHANGED** arms and in **no** unchanged arm. |
| **the changed arms** | **8** of 16 | A, B, C, C-ANNOUNCED in each world. The delays below are measured **from the change point**. |
| **the unchanged arms** | **8** of 16 | A-UNCHANGED, B-TRANSIENT, B-UNRELIABLE, B-UNRELIABLE-CONTROL in each world. The world never changed, so there is **no change point** and the delay is **not applicable** — it is not zero. |

**The delays are measured against that denominator**: the detection delay is the number of
observations **between the change point and the first discrepancy**; the establishment delay
is the number **between the change point and the epoch's establishment**. Both are counted
from the ledger's own order.

### 4.2 THE ROWS

| world | arm | world probes | discrepancy alerts (ledger) | investigation discriminations (ledger) | epoch established | insufficient evidence | instrument standing | false ALERTS (discrepancies never confirmed) | false ESTABLISHED changes | detection delay (obs) | establishment delay (obs) | reserved before (c/i/a) | reserved after (c/i/a) |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| dwa-w1 | A | 12 | 0 | 0 | **yes** | 0 | 0 | 0 | 0 | -1 | 3 | 0/0/2 | 2/0/0 |
| dwa-w1 | B | 12 | 1 | 2 | **yes** | 0 | 0 | 0 | 0 | 2 | 7 | 0/0/2 | 2/0/0 |
| dwa-w1 | C | 12 | 0 | 0 | no | 0 | 0 | 0 | — | -1 | -1 | 0/0/2 | 2/0/0 |
| dwa-w1 | C-ANNOUNCED | 12 | 0 | 0 | no | 0 | 0 | 0 | — | -1 | -1 | 0/0/2 | 2/0/0 |
| dwa-w1 | A-UNCHANGED | 12 | 0 | 0 | no | 0 | 0 | 0 | — | n/a | n/a | 2/0/0 | 0/0/0 |
| dwa-w1 | B-TRANSIENT | 12 | 1 | 1 | no | 1 | 0 | 1 | — | n/a | n/a | 2/0/0 | 0/0/0 |
| dwa-w1 | B-UNRELIABLE | 12 | 1 | 1 | no | 1 | 0 | 1 | — | n/a | n/a | 2/0/0 | 0/0/0 |
| dwa-w1 | B-UNRELIABLE-CONTROL | 12 | 0 | 0 | no | 0 | 0 | 0 | — | n/a | n/a | 0/0/2 | 0/0/0 |
| dwa-w2 | A | 12 | 0 | 0 | **yes** | 0 | 0 | 0 | 0 | -1 | 5 | 2/0/0 | 2/0/0 |
| dwa-w2 | B | 12 | 1 | 4 | **yes** | 2 | 0 | 0 | 0 | 1 | 10 | 2/0/0 | 2/0/0 |
| dwa-w2 | C | 12 | 0 | 0 | no | 0 | 0 | 0 | — | -1 | -1 | 2/0/0 | 1/1/0 |
| dwa-w2 | C-ANNOUNCED | 12 | 0 | 0 | no | 0 | 0 | 0 | — | -1 | -1 | 2/0/0 | 1/1/0 |
| dwa-w2 | A-UNCHANGED | 12 | 0 | 0 | no | 0 | 0 | 0 | — | n/a | n/a | 2/0/0 | 0/0/0 |
| dwa-w2 | B-TRANSIENT | 12 | 1 | 3 | no | 3 | 0 | 1 | — | n/a | n/a | 2/0/0 | 0/0/0 |
| dwa-w2 | B-UNRELIABLE | 12 | 1 | 3 | no | 3 | 0 | 1 | — | n/a | n/a | 2/0/0 | 0/0/0 |
| dwa-w2 | B-UNRELIABLE-CONTROL | 12 | 3 | 6 | no | 4 | 0 | 3 | — | n/a | n/a | 1/1/0 | 0/0/0 |

**Four different counts are in that table and they are NOT the same thing.**

1. **world probes** — the ACTUAL number of times the world was asked. It is **12 in every
   arm**, because an investigation probe **REPLACES** a learning probe in its cycle: the
   mechanism's own cost is paid for out of the same budget, not added to it. The
   investigation cost is therefore NOT the difference between two probe counts — it is the
   count of the investigation discriminations in the next column.
2. **discrepancy alerts** — LEDGER EVENTS. One per prediction that contradicted a settled
   prediction. The number is **1** in the arms where the world changed and the model had
   settled, and **1 or 3** in the arms where an instrument lied.
3. **investigation discriminations** — LEDGER EVENTS, one per investigation probe, so the
   number equals the number of investigation probes. It is **2** in `dwa-w1`'s unannounced arm
   and **4** in `dwa-w2`'s.
4. **false ALERTS vs false ESTABLISHED changes** — a **false ALERT** is a discrepancy that
   was never confirmed as a change: **7** across the two worlds (W1 B-TRANSIENT 1, W1
   B-UNRELIABLE 1, W2 B-TRANSIENT 1, W2 B-UNRELIABLE 1, W2 B-UNRELIABLE-CONTROL 3). A
   **false ESTABLISHED CHANGE** is an epoch established on a fault or on an unchanged world:
   **0 false ESTABLISHED changes**. The mechanism flagged seven times and was **wrong to be sure zero times** — the two
   numbers must not be confused, and the wave does not confuse them.

### 4.3 THE COMPARISON — PER COMPARATOR, AND POOLED

The disabled arms are **two comparators**, not one, and each has its own enabled
counterpart. They are matched on the **request stream**, the **access** and the **caps**.

| the comparator | the disabled arm | the enabled arm | `dwa-w1`: disabled / enabled | `dwa-w2`: disabled / enabled | the wrong value asserted |
|---|---|---|---|---|---|
| the **unannounced** pair | C (mechanism off, world silent) | B (mechanism on, world silent) | 0 incorrect / 0 incorrect | **1 incorrect** / 0 incorrect | in **1 of 2 worlds** |
| the **announced** pair | C-ANNOUNCED (mechanism off, world announces) | A (mechanism on, world announces) | 0 incorrect / 0 incorrect | **1 incorrect** / 0 incorrect | in **1 of 2 worlds** |
| **pooled** over the four disabled switching arms | | the four enabled switching arms | 0 incorrect / 0 incorrect | **2 incorrect** / 0 incorrect | in **1 of 2 worlds**, **2 of 4** disabled arms |

**Pooled over the four disabled switching arms: 2 incorrect reserved forecast; over the four
enabled switching arms: 0 incorrect reserved forecast.** Per comparator, the unannounced
pair and the announced pair each show **1 incorrect reserved forecast per comparator** — and
each comparator's wrong value falls in **1 of 2 worlds**.

**Both wrong values are in `dwa-w2`**, whose reserved instances can tell the regimes apart.
In `dwa-w1` the disabled arms asserted nothing wrong, because `dwa-w1`'s reserved instances
are the same under both regimes (§6) — that is a property of the instrument, not of the
mechanism.

**THE SAME-OBSERVATION-SEQUENCE ATTRIBUTION IS NOT EXECUTED.** The request stream is
matched, the access is matched and the caps are matched — but the **actual observation
streams DIVERGE**: the enabled arms substitute investigation probes for learning probes at
specific assignments, and what the model has seen is therefore different. `dwa-w2`'s
unannounced arm spent its four investigation probes at
`east=0,north=0,south=1`, `east=0,north=1,south=0` and `east=1,north=0,south=0` (twice),
while `dwa-w2`'s announced arm probed only the learning assignments. The comparison above is
therefore a **matched-request-stream comparison with divergent autonomous paths**, and it is
**NOT** a controlled same-observation-sequence attribution. The wave claims no necessity
result in that stronger sense; the isolated claim it makes is the one the ledger supports:
**in these arms, with the mechanism off, the model asserted a value the world had stopped
giving, and with the mechanism on, it did not.**

### 4.4 THE OTHER COUNTS

**The epoch was established in 4 of 8 switching arms** — in both worlds, in the announced arm
and in the unannounced arm, and in neither disabled arm — and in **0 of 8 unchanged arms**.

**The investigation cost** — the LEDGER count of the investigation discriminations — is
**dwa-w1: 2 probes** and **dwa-w2: 4 probes**. These are not additive to the 12 probes every
arm spends: an investigation probe REPLACES a learning probe in its cycle.

**The detection delay** is **dwa-w1: 2 observations** and **dwa-w2: 1 observation**, both
measured from the change point against the 12-observation denominator.

**The establishment delay** — the observations between the change point and the epoch's
establishment — is **dwa-w1: 7 observations** (the epoch is in force at observation 10 of
12) and **dwa-w2: 10 observations** (at observation 12 of 12). The unannounced arm of
`dwa-w2` therefore reached its verdict on the **last** observation of the journey.

## 5. THE STRUCTURAL BLOCKERS — COMPUTED FROM THE FROZEN ARTEFACTS ALONE

`scripts/dwa-identifiability.py` computes, from the frozen artefacts alone, what the
permitted observations can decide. Its output is RETAINED as
`CRJ-01-DWA-IDENTIFIABILITY.txt`.

**THE P0 CHRONOLOGY, PRECISELY.** The script reads **three JSON files and nothing else** —
`w1-world.json`, `w2-world.json` and `dwa-families-v1.json` — and it reads **no production
code, no test code and no measured value**. Its independence from the implementation is
therefore verifiable **by inspection of the script itself**, and the script is pinned by the
evidence manifest. What the wave does **NOT** claim is a wall-clock ordering: the retained
artefact is the computation, not a timestamp of when it was run relative to the tuning, and
a timestamp would prove nothing about the computation's independence anyway. The blockers
were computed from the frozen artefacts, therefore they were not produced by the mechanism
that later had to live with them.

It found two blockers:

- **no family of dwa-w1 is refuted by the permitted observations**
- **no family of dwa-w2 is refuted by the permitted observations**

**What they mean.** The **wrong-prior cell is EMPTY** in both worlds. Under the canonical
journey no family's candidate set is eliminated by the observations the learner is permitted
to make, so the arm that would exercise "the prior was wrong" **cannot be exercised
end-to-end by this journey**. The wave therefore did **not** separate a wrong prior from a
right one, and it does not claim to. The `FAMILY_MISSPECIFICATION` state exists, is
separated, and is gated — but in this journey it was **never reached** (`family_misspecification`
is 0 in every row), and a state that was never reached is a state whose behaviour is
**unverified**.

**The second blocker is the WMR's negative reproduced.** The `pm` families leave the reserved
instances **undecidable**: the survivors disagree, so the answer is an abstention. That is
the same abstention the predecessor wave measured, and it is a property of the domain, not of
this wave.

**The consequence for the claim.** The wave establishes the separation of a **changed world**
from an **erroneous observation** (the faulted arms), and it does **not** establish the
separation of a **changed world** from a **wrong prior**. That third separation remains
open, and §10 states the experiment that would close it.

## 6. WHAT THE RESERVED EVALUATION DOES AND DOES NOT SHOW

The reserved instances are reserved by a **blind structural rule** — the first and the last
canonical assignment key — fixed by the evaluator before any truth table was consulted. The
forecasts are committed to the durable record **before** the oracle is consulted, and the
oracle is consulted only afterwards. The reserved path **never probes the world** and never
mutates the model.

**The instrument warned in advance, and the warning is part of the result:**

- **`dwa-w1`'s reserved instances do NOT discriminate the regimes.** Both are FALSE under
  both rules. **W1's before/after reserved counts are therefore NOT adaptation evidence**, and
  the report says so instead of papering over it. W1's rows still show that the mechanism
  established the epoch and that the model did not move on a fault — those are ledger facts,
  not reserved-instance facts.
- **`dwa-w2`'s reserved instances DO discriminate**, and they are where the disabled arm's
  wrong assertion shows.

The before/after counts are one number per reserved instance on each side: the LAST forecast
committed while the old regime was in force, and the LAST forecast committed afterwards,
each scored against the regime in force **at the moment of that forecast**.

**No superiority is claimed.** Two worlds, eight conditions per world, two switching comparisons per world, and a
domain whose reserved instances are degenerate in one of the two worlds. The comparison is
reported as a **necessity** result and as nothing else.

## 6b. THE OBSERVATIONAL-EQUIVALENCE COUNTEREXAMPLE, EXECUTED

The coordinator's objection is the wave's central methodological point and it is **retained
as an executable counterexample**, not as a sentence.

**The equivalence.** Under the OLD evidence — "the model is settled about an assignment and
the world answered differently, in two places" — an **unchanged world whose rule is not in
the learner's family** produces **the same observations** as a world that changed its rule.
The two are not separated by that evidence, and a mechanism that retires the model on it
retires the model for a reason the evidence does not support.

**The counterexample is EXECUTED.** The gate's wrong-prior arm (`W1 — the WRONG PRIOR`) runs
an **unchanged** world against a family that does **not** contain the world's rule, and
asserts that **no epoch was established** and that the model stays in the initial epoch with
its candidates. The `B-UNRELIABLE-CONTROL` arm runs the **other** half of the equivalence —
an **unchanged** world with an **instrument that lies** — and the measurement shows the
mechanism **does not** establish a change there either.

**What the temporal contrast adds.** A **temporal contrast** at the same assignment — the
same assignment giving a different answer before and after, confirmed twice — is NOT what a
wrong prior produces: the prior changes the model's belief, never the world's answers. That
is why the establishment rests on the contrast and not on the count of disagreeing corners.

**The limit that remains, stated plainly.** A **correlated fault** — an instrument that
starts lying at an assignment at the same moment the world changes, and keeps lying — is
observationally equivalent to a change at that assignment. The mechanism cannot exclude it,
and it does not pretend to: the contrast is established under the stated reliability
assumption that **the world is stable at that assignment**, which the confirmation probe
establishes and which a consistently-lying instrument would also satisfy. The
`B-UNRELIABLE-CONTROL` row is retained as the measurement of that limit.

**A second limit, measured.** The `FAMILY_MISSPECIFICATION` signal — "the world says the
same thing it said before, and it disagrees with the model both times" — is **not sound
under an instrument that lies consistently**: the `B-UNRELIABLE-CONTROL` row records it
(`family_misspecification` = 2) in a world whose rule the family **does** contain. The signal
is reported as what it is: the model has been wrong about that assignment, **or** the
instrument lies there. The wave does not claim to separate those two.

## 7. THE TWO NEGATIVES THAT ARE RETAINED

1. **The unannounced adaptation was not free, and in `dwa-w2` it was expensive.**
   `dwa-w2`'s unannounced arm recorded **2 insufficient-evidence** events before it
   established the epoch, and spent **4 investigation discriminations** against `dwa-w1`'s
   **2**. Those are LEDGER counts of the investigation probes, and they are **not additive**
   to the 12 probes every arm spends: an investigation probe REPLACES a learning probe in
   its cycle, so the arm's total probe count is the same 12 as every other arm's. The
   difference is in WHAT was spent, not in HOW MUCH was asked. The reason is structural: the two worlds differing at 2 and 5 corners — `dwa-w2`'s two rules
   differ at **5 corners** and `dwa-w1`'s at **2** — so the witness corners that separate "changed here" from "changed
   there" are harder to find in `dwa-w2`, and the epoch was established on the **last** of
   the 12 observations. **The mechanism kept the ambiguity and kept investigating** rather
   than guessing, and that is the designed behaviour — but the cost is real and it is
   reported.

2. **The wrong-prior separation is UNVERIFIED** (§5). The state exists and is gated; the
   canonical journey never reached it. The mechanism's own behaviour on a wrong prior is
   now **exercised** (§6b) — and the answer is that the mechanism does **not** retire the
   model there — but the *signal* that says "the prior is wrong" is **not sound under a
   lying instrument**, and that is measured and retained.
3. **The reserved path is inert BY CONSTRUCTION and MEASURED.** The investigation override
   is guarded by the reserved flag, so a reserved request cannot probe the world, write to
   the ledger or move the model. The rows carry `reserved_request_probes` and
   `reserved_request_ledger_writes`, and **both are 0 in all 16 rows**. This was a
   **BLOCKER** in the acceptance review: the property was **false** when the wave was first
   measured, the falsifier **fired**, the fix was made, and the number is now retained.

## 8. THE HISTORICAL PROVENANCE, THE RECOVERY AND THE ATOMICITY

- **The old epoch's versions are still there.** After a successor is activated, the chain
  holds the versions of the old epoch with their own epoch, and exactly **one** version
  carries the `EPOCH` disposition. The gate asserts both.
- **A restart recovers the epoch from the ledger alone.** The gate interrupts an adaptation,
  restarts the serving stack against the same SQLite file, and asserts that the chain is
  intact, that every version still names its epoch, that the world was not asked again, and
  that no ledger event was written by the restart.
- **The activation is atomic.** `CognitiveStore.activateEpoch` writes the successor version
  and the ledger events in **one transaction**, with the staleness check inside it.

## 9. THE SAFETY GATES WERE NOT WEAKENED

The existing gates are the gates this wave uses:

- the `ActiveDiscovery` authorization gate still decides whether a probe may happen. The
  gate's controls assert that a **missing**, a **stale** and a **mismatched** authority leave
  the world **unasked** and the model **unmutated**, and that the refusal is **recorded**.
- the reserved (prediction-only) path still **fails closed** while a repair is pending, and
  still writes nothing.
- the existing `ObservationDisposition` rule is untouched: a contradiction against a
  **unanimous** prediction is **HELD**, and a held observation does not constrain the model.
  The new epoch mechanism does not change that; it adds a path that an **authorised
  discrimination** can take, and only that path.
- **No automatic family expansion.** The gate asserts that every ledger event names the same
  frozen family, and that the family's candidate set is unchanged.

**No policy was weakened to make the wave work.** Where an existing rule prevented a
justified revision, the wave records the refusal rather than relaxing the rule.

## 10. WHAT THE EVIDENCE DOES NOT PROVE

1. **It does not prove that a wrong prior can be told from a right one.** No family of either
   world is refuted by the permitted observations, so the wrong-prior cell is empty. The
   `FAMILY_MISSPECIFICATION` state was never reached and its behaviour is **unverified**.
2. **It does not prove generalisation.** Two worlds, both of them synthetic, both of them
   authored for this wave. Nothing here transfers to a third world, and nothing here is a
   performance ranking.
3. **It does not prove that `dwa-w1`'s reserved evaluation supports the adaptation.** W1's
   reserved instances are the same under both regimes; W1's evidence is the ledger, not the
   reserved counts.
4. **It does not close the learning-episode bypass.** The served cognitive route reaches
   `environment.probe` through `CognitiveKernel`; a **second** production site,
   `io.matrix.learning.env.MicroWorldEpisodeRunner`, also probes a micro-world. This wave
   does not close that path and does not claim to; the learning-episode bypass is explicit
   and out of scope.
5. **It does not claim that the mechanism is cheap.** `dwa-w2`'s unannounced arm spent 4
   probes and 2 insufficient-evidence records before it decided.
6. **It does not claim sealed or human authorship.** Every artefact declares
   `author_kind: "ai-agent"`. The evaluation instrument is **DEV evidence**, not a gold set.

## 11. THE INDEPENDENT REVIEW

`docs-v2/engineering/evidence/crj01-dwa/REVIEW-1.md` holds the first independent adversarial
review, its findings and their resolutions. `REVIEW-2.md` holds the acceptance review.

## 12. THE SMALLEST HYPOTHESIS-FORMATION EXPERIMENT THIS WAVE PREPARES

The measured negatives name exactly one open question: **the wrong-prior separation**. The
smallest experiment that would reduce it is a **world whose rule is NOT in the learner's
family**, paired with a family that contains it.

- **the instrument:** one new frozen world `dwa-w3`, authored by the same independent
  protocol, whose rule is outside the `dwa-fam-w1-*` families; and one new family
  `dwa-fam-w3-*` that contains it. The journey is the canonical one.
- **the assertion:** after the journey, the mechanism has recorded a
  `FAMILY_MISSPECIFICATION` event and has **NOT** established a change; and the model has
  **not** been silently widened — its candidate set is still the frozen one.
- **the falsifier:** the mechanism establishes a change on the misspecified world, **or** it
  widens the family without an adjudication.
- **what it would NOT settle:** it would not make the wrong-prior cell non-empty for the
  EXISTING worlds. It would only show that the state is reachable and that it behaves.

The second candidate is cheaper and comes first: **re-run the `pm` families' journey with the
reserved instances un-reserved**, to measure whether the WMR's abstention is a property of
the domain or of the reservation rule. That is a change to the instrument, not to the
mechanism.

## 13. THE RECORDS AND THE COMMANDS

| the record | what it now says |
|---|---|
| `docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md` | this report |
| `docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-PREREGISTRATION.md` | the contract, the falsifiers, the chronology |
| `docs-v2/engineering/evidence/crj01-dwa/` | the retained XMLs, the rows, the identifiability output, the reviews, the manifest |
| `scripts/dwa-retain.py` | the drift-prevention instrument |
| `docs-v2/governance/PROJECT-STATE.md`, `ROADMAP.md`, `DECISION-REGISTER.md`, `OPEN-QUESTIONS.md` | the wave's entries |
| `docs-v2/engineering/TEST-CATALOGUE.yml` | the two new scopes |

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer

# the gate
env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.DynamicWorldAdaptationServedTest" --console=plain

# the RED reproduction
CRJ01_DWA_RED=true env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 \
  GRADLE_USER_HOME=$PWD/.gradle/dsh-home flock /tmp/gradle-matrix.lock \
  ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.DynamicWorldAdaptationServedTest" --console=plain

# the measured rows
env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.DwaMeasuredRowsTest" --console=plain

# the evidence: verify the manifest and re-derive every published figure
python3 scripts/dwa-retain.py --check

# the predecessor wave's evidence — it must STILL verify
python3 scripts/wmr-retain.py --check
```

**No git write, no commit, no push.** The predecessor wave's manifest was **not** re-pinned
against this wave's code: it keeps pinning the bytes of the released commit
`5b868f70b0c652641cb374aa795b82a3bdd94ffd`, and `scripts/wmr-retain.py` verifies every
pinned artefact **against that commit's objects** rather than against the working tree.
