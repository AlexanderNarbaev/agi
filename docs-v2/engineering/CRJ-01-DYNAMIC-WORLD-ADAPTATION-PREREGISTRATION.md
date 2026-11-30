# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the preregistration

**Status**: preregistered · DEV wave · written 2026-12-01 · owner: the CRJ-01 requester

---

## 1. WHAT THIS WAVE IS ABOUT

The predecessor wave, CRJ-01 / WORLD-MODEL-REVISION (WMR), traced a NARROWING on an unchanged
rule and could not distinguish two things that look the same in the record: a model that is
wrong about the world and a model that has no more questions left to ask. Its held-out
assignment required an abstention, and the wave recorded that abstention as the honest answer
rather than a number it could defend.

This wave asks a different question, and the question is not "does the model narrow":

> **When the world itself changes, can the system notice, say so, and rebuild its model
> WITHOUT confusing a changed world with a wrong instrument and WITHOUT confusing a changed
> world with a wrong prior?**

Three things must be separated, or the question has no answer:

| the confusable pair | what would look the same in a naive record |
|---|---|
| the ENVIRONMENT changed | the prediction stopped matching the observation |
| the OBSERVATION was wrong (a fault, an unreliable instrument) | the prediction stopped matching the observation |
| the PRIOR was wrong (the family does not contain the truth) | the prediction stopped matching the observation |

A mechanism that treats all three the same — by simply widening the model, or by simply
refusing to answer — has not established adaptation. It has established that the record
contains a mismatch.

## 2. THE PREREGISTERED CLAIM AND ITS FALSIFIERS

**The claim.** In two frozen worlds, each with a frozen family and a frozen evaluation
instrument, a mechanism that

1. keeps the six states SEPARATE in the durable record — prediction discrepancy, instrument
   standing, insufficient evidence, family misspecification, candidate change, established
   change;
2. investigates a discrepancy with an AUTHORISED, BUDGETED discrimination that seeks a
   measurement which separates a changed world from an unreliable instrument;
3. establishes a new epoch only on evidence that warrants it — or on a trusted announcement
   of the regime's identity, which carries no rule and no outcome; and
4. otherwise keeps the ambiguity, abstains, and does not move the model,

establishes a new epoch in the worlds that change, does NOT establish one in the worlds that
do not change, and does NOT confuse a transient fault with a change.

**The falsifiers.** The claim is falsified if ANY of the following is observed.

- **F1 — the mechanism moves on a fault.** A transient fault or an unreliable instrument
  produces an established change. The faulted arms must show no established change.
- **F2 — the mechanism does not move on a change.** A world that changes its rule produces no
  established change in the unannounced arm. The change must be detected without a label.
- **F3 — the model is constrained by held evidence.** A held or unresolved observation
  narrows or replaces an established model without an adjudication.
- **F4 — the family expands.** Any candidate that was not in the frozen family appears in a
  model. There is no automatic family expansion.
- **F5 — the old constraints are inherited unconditionally.** A new epoch's model is
  narrower than the frozen family, or is the old model with a label on it.
- **F6 — the history is rewritten.** A version of an earlier epoch is modified or removed.
- **F7 — the reserved path probes the world or mutates the model.** A reserved assignment
  causes a probe, a version or a ledger write.
- **F8 — the oracle leaks.** The oracle, the reserved identities or the family catalogue is
  reachable from production code, or a reserved instance is consulted before the forecast is
  committed.
- **F9 — the change label leaks.** The unannounced arm receives any label, regime identity or
  change hint.
- **F10 — the disabled arm behaves like the enabled arm.** The matched disabled variant
  produces the same epoch, the same ledger or the same reserved forecast.

## 3. THE WORLDS, THE FAMILIES, THE INSTRUMENT — ALL FROZEN, ALL WITH HASHES

Three separate AI agents authored the three frozen artefacts. **No author is human and no
artefact is sealed**: every artefact declares `author_kind: "ai-agent"`, and the evaluation
instrument is DEV evidence, not a gold set.

| artefact | author | what it fixes |
|---|---|---|
| `matrix-core/src/test/resources/crj01-dwa/w1-world.json` | `dwa-author-w1` | the W1 world: a target/parameter shift inside ONE rule shape |
| `matrix-core/src/test/resources/crj01-dwa/w2-world.json` | `dwa-author-w2` | the W2 world: a STRUCTURAL shift — the two rules differ in shape, not only in the target |
| `matrix-core/src/test/resources/crj01-dwa/dwa-families-v1.json` | `dwa-author-families` | 14 hypothesis families (7 per world), 176 candidate slots, 48 distinct tables per world |
| `matrix-core/src/test/resources/crj01-dwa/dwa-evaluation-instrument-v1.json` | `dwa-author-evaluator` | the reserved instances, the scoring, the oracle access order and the no-superiority rule |

Each artefact declares `sources_read` and `forbidden_sources`. The gate checks those
declarations by **path containment** — a declared directory forbids everything under it —
and the gate checks that the two world authors did not read each other, the families or the
oracle.

**The families never expand.** The catalogue's `x2` family (exactly-two) is misspecified for
every world BY CONSTRUCTION, so the family-misspecification state has somewhere real to be
observed.

**The reserved instances are reserved by a blind structural rule** — the first and the last
canonical assignment key — and not by the truth. The evaluator wrote the rule before
consulting any truth table.

## 4. THE IDENTIFIABILITY CHECK — DONE BEFORE ANY TUNING

`scripts/dwa-identifiability.py` computes, from the frozen artefacts alone, what the
permitted observations can decide. Its output is RETAINED as
`docs-v2/engineering/evidence/crj01-dwa/CRJ-01-DWA-IDENTIFIABILITY.txt`.

Two structural blockers came out of it, and they are recorded here because they were found
BEFORE the mechanism was tuned and they bound what the wave can claim:

- **no family of dwa-w1 is refuted by the permitted observations**
- **no family of dwa-w2 is refuted by the permitted observations**

The first means the **wrong-prior cell is EMPTY** in both worlds: under the canonical journey
no family's candidate set is eliminated by the permitted observations, so the "the prior was
wrong" arm cannot be exercised end-to-end by this journey. The second is the WMR negative
reproduced: the `pm` families leave the reserved instances **undecidable** (the survivors
disagree, so the answer is an abstention).

Both are blockers on the CLAIM, not on the mechanism. They are reported as such.

## 5. THE ARMS

Per world, six arms. The journey is **matched**: the same requests in the same order, with
the same access and the same caps, in every arm of a world. The number of probes each arm
actually spends is a measured cost, not a budget given to it.

| arm | the mechanism | the world | what the cell is for |
|---|---|---|---|
| **A** | in force | announces its regime, changes its rule at the trigger | the ANNOUNCED adaptation: a trusted announcement of the regime's IDENTITY establishes an epoch, with no rule and no outcome |
| **B** | in force | changes its rule at the trigger, announces NOTHING | the UNANNOUNCED adaptation: the change must be detected by the system itself, from a discrepancy and an authorised investigation |
| **C** | **off** | changes its rule at the trigger, announces NOTHING | the MATCHED DISABLED variant: the same world and the same journey with the mechanism switched off |
| **A-UNCHANGED** | in force | never changes | the unchanged control: no epoch may be established |
| **B-TRANSIENT** | in force | never changes; answers wrongly ONCE at a corner the model is settled about | the transient fault: a false detection is not a change |
| **B-UNRELIABLE** | in force | never changes; answers wrongly at that corner REPEATEDLY | the unreliable instrument: it must not be told apart from a changed world by guesswork, and the ambiguity must be KEPT when the budget runs out |

Arm **C** is the one that carries the necessity claim: it is the same world and the same
journey as **B**, and the only difference is the mechanism.

## 6. WHAT IS MEASURED, AND WHAT IS NOT

Measured per row (one row per world per arm — **12 rows**):

- the detection delay **in observations** (not in episodes);
- the false detections;
- the investigation count and its cost in probes;
- the six states counted SEPARATELY;
- the reserved evaluation's before/after counts of correct / incorrect / abstained;
- the historical model provenance (the versions of the old epoch that are still there) and the
  recovery (the chain survives a restart and the epoch is recovered from the ledger alone).

**The unit of analysis is the WORLD.** The headline counts are counts of worlds; the
assignment detail is descriptive. **No p-value, no effect size, no superiority claim and no
generalisation claim is made or computable** — the instrument forbids it and
`scripts/dwa-retain.py` re-derives the figures the report publishes without ever computing a
comparison.

**The instrument's own warning is part of the measurement**: W1's reserved instances do NOT
discriminate the two regimes. W1's before/after reserved counts are therefore **not
adaptation evidence**, and the report says so instead of papering over it.

## 7. THE FALSIFIERS THAT ARE ALSO THE GATE

The gate `io.matrix.cognitive.DynamicWorldAdaptationServedTest` exercises the real served
route (`POST /v1/cognitive/observe` → `CognitiveResource` → `CognitiveService` →
`CognitiveKernel`) against a real SQLite `CognitiveStore`. Its cases are the falsifiers
above, plus the controls the request named: missing / stale / mismatched authority, a
transient contradiction without a replacement, a persistent discrepancy with an
investigation, the unannounced arm, the revision-off arm, the wrong family, the stale model
version, the cross-workspace isolation, the interrupted adaptation's restart, and the
prediction-only path's having no effect.

The gate has a RED switch, `CRJ01_DWA_RED=true`, which lives in the TEST class and not in the
production code. With it on, the durable mechanism is not in force and the class reproduces
the code as it was BEFORE the wave. **A gate that cannot fail is not a gate**, so both runs
are retained.

## 8. THE STOP CONDITIONS

The wave stops when — and only when — one of these holds:

1. a bounded experiment is verified: the gate is green, the RED run is red, the rows are
   measured, the manifest verifies, and every published figure re-derives;
2. the claim is falsified with the evidence retained;
3. the quota is exhausted (tracked separately from the token telemetry);
4. there is no substantive progress left to make; or
5. a specific material decision is the owner's to make.

## 9. THE SMALLEST HYPOTHESIS-FORMATION EXPERIMENT THIS WAVE PREPARES

The measured negatives say exactly where the next question is. They are written down in the
report, section "WHAT THE EVIDENCE DOES NOT PROVE", and the experiment is stated in the
report's last section, with its falsifier, before the wave closes — not after the numbers
were seen.
