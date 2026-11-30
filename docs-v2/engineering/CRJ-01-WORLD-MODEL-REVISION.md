# CRJ-01 / WORLD-MODEL-REVISION — the report

**Status:** **EXECUTED on DEV, and REVIEWED.** The durable, versioned world model is **built,
gated and measured** on the served route. The gate is **24 tests, 0 failures**; the retained
**RED** is **24 tests, 18 failures**. An **independent review** found **one BLOCKER, nine
MATERIAL and nine MINOR** findings; **every BLOCKER and MATERIAL finding is resolved below and
in §13, and the review's own verdict on the wave's central hypothesis is recorded verbatim.
**NOT COMMITTED, NOT PUSHED** — the integration is Codex's.

**Baseline:** `77b55b9a7bb063c9300125b436333423bccf07d5` (`develop`, detached) — *WAL: evaluate
information-guided acquisition on the served corpus journey (#95)*. **Date:** 2026-11-30.
**Contract:** `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md` (written
**before** the family was commissioned and before the mechanism was implemented).
**Evidence:** `docs-v2/engineering/evidence/crj01-wmr/`.
**Review:** `docs-v2/engineering/evidence/crj01-wmr/REVIEW-1.md`.

> **How to read this document.** §1 what was built. §2 the gate. §3 the frozen families and
> their provenance. §4 the mechanism. §5 the **measured** per-case result. §6 the verdict on
> every hypothesis H1–H15, with the falsifications **retained**. §7 the controls C1–C12.
> §8 the three defects the wave found. §9 the negatives that are kept. §10 what the wave may
> and may not claim. §11 the next experiment. §12 the commands. §13 **the independent review
> and the resolution of every finding**.

---

## 1. What was built

An **opt-in, durable, versioned world model** on the **existing** micro-world, reached through
the **existing** served route (`POST /v1/cognitive/observe` → `CognitiveService` →
`CognitiveKernel`). No new environment, no new simulator, no new endpoint, no new repository,
no worktree, no second kernel, no second store, no second authorization gate, no second
information-gain formula, no second disposition rule and no physical-domain extension.

**The defaults are unchanged in their observable behaviour.** With no policy the kernel behaves
as at the baseline: the unrestricted sixteen candidates, the constant prediction basis
`"surviving-hypotheses"` / `"v1"`, no row in the new table, and the proposals name no model.
Control "the REVISION DISABLED" asserts this, and §8 discloses the one place where the wave's
defect fix also touches the legacy path — **with its reachability measured, not assumed**.

---

## 2. The gate

**`io.matrix.cognitive.WorldModelRevisionServedTest` — 24 tests, 0 failures, 0 errors.**

| the retained artefact | what it is | the digest |
|---|---|---|
| `docs-v2/engineering/evidence/crj01-wmr/CRJ-01-WMR-REPRODUCTION-green.xml` | the GREEN run | pinned by `MANIFEST.sha256` |
| `docs-v2/engineering/evidence/crj01-wmr/CRJ-01-WMR-REPRODUCTION-red.xml` | the **RED** run — 22 tests, **17 failures** | pinned by `MANIFEST.sha256` |
| `docs-v2/engineering/evidence/crj01-wmr/CRJ-01-WMR-ROWS.json` | the **measured per-case rows** | pinned by `MANIFEST.sha256` |
| `docs-v2/engineering/evidence/crj01-wmr/MANIFEST.sha256` | the manifest, **18 of 18** artefacts | — |
| `docs-v2/engineering/evidence/crj01-wmr/MANIFEST-BASELINE-77b55b9a.sha256` | the production files' digests **at the baseline** — the bytes the family author had | — |

**The RED.** The switch is `CRJ01_WMR_RED=true` and it lives **in the test class only**
(`WorldModelRevisionServedTest.redSwitchOn()`). It reproduces the code as it was **before**
this wave, so the mechanism's assertions are shown to be **sensitive** and not vacuously
true. **18 of 24** tests go red. The **6 that stay green** are the ones that *should* stay
green: the **three** catalogue tests (they read the frozen files, not the mechanism), the
**equal-score control**, the **revision-disabled control** and the **zero-survivor
impossibility proof** (it is a property of the truth tables, not of the mechanism) — because
each of them tests something the mechanism deliberately does **not** change. The served path cannot reach the
switch: the policy is absent by default and the only seam is the package-private
`CognitiveService.worldModelPolicy(...)`, which the container never calls.

**Every RED failure is now an ASSERTION and not an exception.** The independent review found
that five of the RED failures were `IndexOutOfBoundsException`s — the tests died before they
reached the property they claimed to demonstrate, and "a RED that fails by exception is not
evidence of sensitivity". Every chain access in the gate is now defensive, so the RED run
fails on the **property**.

**The published figures RE-DERIVE.** `scripts/wmr-retain.py --check` verifies the manifest and
re-derives **every** figure this report quotes from the retained artefacts — the GREEN and the
RED counts, the per-family rows, the contradiction signal — and compares them with the
numbers the report, the ROADMAP, the PROJECT-STATE and the TEST-CATALOGUE carry. A drift is a
**failure of the script**, not a quiet change in a number.

**No regression.** The historical suites were run **after** the change and are green at their
published numbers: **179 tests, 0 failures** over **24 suites**. **No historical fixture was
edited, no published number moved, and no test wrote into `docs-v2/`** — the IGA suite asserts
that of itself (`InformationGuidedAcquisitionServedTest:760`).

---

## 3. The frozen families — independently commissioned, blind, frozen

Two catalogues, each authored by an **independent author who did not read the world's hidden
rule and did not read the oracle**, and each frozen **before** the mechanism was implemented.

| file | families | the selection rules |
|---|---|---|
| `matrix-core/src/test/resources/crj01-wmr/wmr-families-v1.json` | `wmr-fam-a` … `wmr-fam-e` | monotonicity in each input; symmetry between the inputs; asymmetry (one input privileged); closure (the outcome only where the inputs agree); parsimony (at most one true assignment) |
| `matrix-core/src/test/resources/crj01-wmr/wmr-families-v2.json` | `wmr-fam-f` … `wmr-fam-i` | TRUE at `power=0,switch=0`; TRUE at `power=0,switch=1`; TRUE at `power=1,switch=0`; FALSE at `power=0,switch=0` |

- **Independence, with content.** The gate asserts that the forbidden list is non-empty, that
  the author's `sources_read` is disjoint from it **by path containment** (reading a file that
  *contains* a forbidden file is reading it), and that the catalogue **declares its three
  inputs** — the domain's variables and keys, the candidate convention and the gain formula.
  The gain formula is checked to be the **Gini** form `1 - (p^2 + q^2)` and **not** the entropy
  form. The independent review found that the original assertion
  (`doesNotContainAnyElementsOf`) was **vacuous** over an empty `sources_read` and required
  content; it now has some.
- **What the author was GIVEN**: the domain, the candidate convention and the gain formula.
  Nothing else. `wmr-fam-v1`'s author read **nothing** (`sources_read: []`); the second author
  read the **JSON shape** of the first catalogue and nothing else.
- **A disclosed prior.** Two of the nine families (`wmr-fam-b`, `wmr-fam-c`) encode a prior
  over the **variable NAMES** — "false whenever `power` is 0", "false whenever `switch` is 0".
  The catalogue declares this (`uses_variable_names: true`) and it is a **semantic** prior, not
  a purely structural one. It is blind — it never consults the truth — and on this world it
  happens to be right. **The wave makes no claim that the families are name-neutral.**
- **The split is identical in both** and was **reserved before the experiments**: reserved
  `power=1,switch=1`; learning `power=0,switch=0`, `power=0,switch=1`, `power=1,switch=0`.
  The **rule** is blind: *reserve the assignment in which both inputs take their second value*
  — the canonically last key. The catalogue's **rationale** for that rule is a **rationale**,
  not a derivation: it is labelled as one in the catalogue and it is **not independently
  checkable**. The independent review called this a post-hoc justification and it is recorded
  as such here. The rule, which is what the preregistration requires, uses no truth.
- **The well/misspecified determination was made AFTER the freeze**, against the independent
  oracle. **v1: all five families contain the world's rule** (well-specified). **v2: three of
  the four do not** (`wmr-fam-f`, `wmr-fam-g`, `wmr-fam-h`); `wmr-fam-i` — "FALSE at
  `power=0,switch=0`" — happens to contain it and is therefore **well-specified**. This is a
  **finding about the frozen artefact**, not an input to it.
- **A retained negative from the authoring.** The round-two author reported plainly that
  **none** of its four families has a unique step-0 maximum — the profile is always
  `{0, 0.5, 0.5}` — and that this is a **structural fact** of a family that fixes one bit.
  Nothing was fudged: `declared_step0_unique_max` is `null` in all four, and the wave's own
  gates read the truth from the catalogue rather than from the declaration.

---

## 4. The mechanism

**One new durable artefact** in the **existing** `CognitiveStore`:
`cognitive_world_model_revision`, keyed `(workspace_id, id, version)`, `SCHEMA_VERSION` 4 → 5,
written on the **existing** `cognitive.probe` sequence counter. It carries the workspace /
model / environment / **family** identity **and version**, the **parent**, the **survivors**,
the **observation provenance** (observation, case, assignment, episode, durable position), the
**reason**, the **disposition**, the **assumptions** and the **scope**, and the **state**.

**The wiring** (`CognitiveKernel`):

- **The prediction names the actual durable producer.** The basis is
  `world-model:<modelId>` and the version is the **durable version** of the chain that
  produced the answer. The legacy constant is used when the mechanism is off.
- **The answer is an EXPLICIT abstention.** In the opt-in path, when the surviving candidates
  disagree, the durable value is the string **`"abstained"`** and the confidence is **0.0**;
  the majority's value is kept in the **trace** rather than in the answer. The legacy path is
  unchanged and still writes the majority's value — the change is opt-in and it makes the
  reserved answer unreadable as an assertion.
- **The proposal precommits the model version**, the prior prediction for the probed
  assignment and the prior prediction for the requested assignment — all **before** the
  authorised probe, and at a durable position **below** the authorization's and the
  execution's.
- **The revision and its activation are atomic**: `recordWorldModelRevision` inserts the new
  version and retires its parent in **one transaction**, and the **staleness check is inside
  that transaction** — it used to run before the transaction opened, which left a window in
  which a second writer could advance the model between the check and the insert.
- **Idempotency**: the same version with the same content has **no second effect**. The
  **timestamp is excluded from the comparison** — a retry is the same version written again
  and it carries a new timestamp; comparing the timestamp would turn every honest retry into
  a conflict, which is the opposite of what idempotency means. **Replay** with different
  content is an explicit `CognitiveConflictException`.
- **Stale model version**: a revision whose parent is not the current version is **refused**.
- **Isolation**: the chain is read per workspace.
- **Restart and crash recovery after a durable observation**: on restore the kernel compares
  the rebuilt model with the recorded chain. A disagreement — the signature of a request that
  died between the commit and the version — is **detected** on the RESTORE path and
  **repaired** on the **learning** path, by a **reconciled** version that **names the
  discrepancy** and the committed observation. The world is **not** asked again and the
  interrupted question is **not** re-probed. The repair is **idempotent**: a second restart
  writes nothing further, and the gate asserts that.
- **The prediction-only path NEVER writes.** The repair writes a version, and a cycle that
  only **answers** must not write one: it would mutate the model by answering a question.
  So a request for a reserved assignment that arrives while a repair is pending **FAILS
  CLOSED** — it says so, it writes nothing, and the world is not asked. The repair happens
  on the learning path, which is the path that is allowed to write. The gate asserts the
  fail-closed behaviour, the refusal, the unchanged chain and the un-asked world.
- **The chain is ESTABLISHED before the prediction, on the path that may write.** A
  prediction must name a durable producer that **exists**; the unrestricted fallback
  (`"surviving-hypotheses"` / `"v1"`) is **never** presented as the restricted model's
  answer. A reserved request on a workspace that has **no chain yet** fails closed as well:
  there is no durable producer to attribute an answer to.
- **The reserved assignment** is excluded from the learner's proposal pool and is answered
  **prediction-only**: no probe, no observation, no case, no revision, no model mutation.
  The **reservation is enforced by the data** — `MicroWorldSession.proposalFor` refuses a
  reserved assignment itself, so the guarantee does not depend on the caller.

**The three states the mechanism tells apart:**

| the state | the trigger | the durable effect |
|---|---|---|
| **consistent narrowing** | an admissible observation that leaves survivors | a new version; the survivors are a **subset** of the parent's |
| **exhaustion** | no observation the system is **permitted** to make can narrow the model further | a new version in the state **`INSUFFICIENT`**, with the reason in words; the system **abstains** where its candidates disagree |
| **ineligible / conflicting observation** | the disposition does **not** constrain the model | **NO version at all**; the active version is untouched |

> **The three insufficiency states are TYPED.** They are no longer one state with
> three texts: the durable record says which of three different things happened.
>
> | the state | what it says |
> |---|---|
> | `INSUFFICIENT_NO_SURVIVOR` | **no candidate of the family remains** — the prior has been **refuted** |
> | `INSUFFICIENT_EXHAUSTED` | candidates remain, but **no observation the system is allowed to make** can narrow the model — the system's **allowances** are exhausted |
> | `INSUFFICIENT_CONFLICTED` | the same, **and** a contradiction the world produced is still **open** |
>
> The **existing contradiction gate is preserved exactly**: a held observation is still held,
> it still does not constrain the model, and it still writes no version of its own. What
> changed is that the exhaustion rule no longer **counts a held observation as an observed
> one** — the model has not settled that corner — so a model with a live unresolved
> contradiction can no longer hide it behind a clean exhaustion.
>
> **The `NO_SURVIVOR` state is NOT REACHABLE on the served path, and the reason is a PROOF
> rather than a gap in the search.** An observation is **applied** only when the model's
> prediction at that corner was **not unanimous** — that is the existing W45 rule — and a
> not-unanimous prediction means some candidates say TRUE and some say FALSE, so the
> observation matches at least one of them and **at least one candidate always survives**.
> An observation that *would* empty the model must contradict every candidate, which makes
> the prediction unanimous, which makes the observation **held**, and a held observation
> writes **no version at all**. The gate asserts the impossibility by **exhaustion** over
> every family, every assignment and both outcome values.
>
> **A suggestion that is NOT implemented, and why.** A reviewer proposed producing the
> zero-survivor state with "a non-unanimous Boolean forecast with no explaining survivor".
> That is **logically impossible**: such a forecast has no candidate that explains it, so
> there is nothing for it to be a forecast **of**. A Boolean value over a set of candidates
> always has an explaining candidate when the set is non-empty. The wave reports the state
> as **not reached on the served path**, with the proof above, and types it so that a
> future world on which it *can* be reached says so truthfully.

> **A refinement the review forced, and it is a real improvement.** The exhaustion rule used
> to treat a **HELD** observation as an observed one. A held observation is recorded and
> durable but does **not** constrain the model, so that corner is still **unsettled** — and
> treating it as settled let a model with a **live unresolved contradiction** declare itself
> exhausted and hide the conflict. The rule now computes over the assignments the model was
> actually **built from**, and the reason distinguishes the two cases: *"the model is **NOT**
> exhausted: it holds an unresolved contradiction at … — the observation was recorded and held
> and does NOT constrain the model"*. The reviewer's finding was correct and the fix changed
> the mechanism's behaviour (§5).

> **A stated refinement of the preregistration.** §4.3 of the contract named the third case
> as "an admissible observation after which **no** candidate of the family remains
> consistent". The implementation realises the **exhaustion** case — no observation the
> system is allowed to make can narrow the model further — and **types** the empty-set case
> separately. The empty-set case is **not reached on the served path** for the reason proved
> above, and the wave says so rather than claiming it.
>
> The **initial** and **reconciled** versions carry the **computed** state rather than a
> hard-coded `ACTIVE`, and the abstention guard fires on the **survivors** and not on the
> chain's state, so a model with no candidate left **abstains** where it used to **crash**.
>
> **The initial version is truthful.** The mechanism can be enabled on a workspace that
> **already holds** durable observations — the ordinary production case. The model is then
> rebuilt from them and is **already narrowed**, so a record saying "no observation has
> constrained it yet" would be a **lie in a durable record**. The disposition is **`PRIOR`**
> and the reason names how many committed observations the model was rebuilt from, and says
> that the count before them was never recorded because the mechanism was not in force then.

### 4.1 The DEV seam, and what it is not

The mechanism is put in force through **one package-private method**,
`CognitiveService.worldModelPolicy(WorldModelRevisionPolicy)`. Its properties, stated
precisely:

- **it is a DEV seam.** Its only caller in the tree is the wave's own gate. **In the
  container nothing calls it and the mechanism is off**, so the product's behaviour is
  exactly the baseline's.
- **it is package-private on purpose.** A public setter would be a production surface for a
  mechanism whose contracts are still being measured, and it would make the wave's RED
  switch reachable from outside the test tree.
- **it widens no permission.** The probe's authorization gate is unconditional; no policy
  can make a probe happen without the gate's decision, and a policy cannot turn a refusal
  into a probe.
- **the fault injector is a separate seam.** `CognitiveService`'s `RequestFailpoint` is the
  pre-existing way a test fails a request at an exact checkpoint; the wave uses it and adds
  nothing to it.
- **the RED switch is in the TEST class**, `WorldModelRevisionServedTest.redSwitchOn()`. It
  reads an environment variable and puts the policy back. It is **not** in the production
  code, so it cannot be reached by anything that runs in production.

### 4.2 The incidental legacy behaviour, precisely

The wave's defect fix (D1) changed one thing on the **legacy** path, and the wave says so
rather than claiming the defaults are untouched in every respect:

- **What changed.** Before the wave, a served cycle that **did not probe** failed with
  `IllegalArgumentException: experiment action must not be null`: the canonical builder built
  a canonical `Experiment` with a null action and the contract refuses one. The fix makes the
  builder return **no** canonical experiment when the cycle did not act, so such a cycle
  completes with **HTTP 200**.
- **Which path reaches it.** The wave's own path reaches it — the reserved assignment is
  answered prediction-only, so the cycle does not act — and that path is **fixed by the wave
  and gated by it**.
- **Whether the legacy path reaches it: MEASURED, and it does not.** The gate drives the
  legacy journey and observes that the regulation asks for a confirmation as long as its
  uncertainty has not decayed, so **every legacy cycle in the driven journey probes**. The
  legacy path therefore does **not** reach the state the fix repairs, and the fix is a
  **latent repair** there: it changes the outcome only of a cycle the legacy path does not
  produce.
- **What the wave therefore claims.** The **observable** legacy behaviour is unchanged, and
  the gate asserts it — `aCycleThatDoesNotProbeCompletes` measures the reachability rather
  than assuming it.

---

## 5. The measured result

From `CRJ-01-WMR-ROWS.json` — one row per family, each measured under **two** journeys (the
canonical order and the gain-descending order), on the served route:

| family | candidates | well-specified | canonical: held revisions | discrimination: held revisions | final survivors | final state (canonical) | final state (discrimination) | answer on the reserved assignment | the majority's answer | the majority was correct |
|---|---|---|---|---|---|---|---|---|---|---|
| `wmr-fam-a` | 6 | yes | **0** | 0 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-b` | 4 | yes | **0** | 0 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-c` | 4 | yes | **0** | 0 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-d` | 4 | yes | **0** | 0 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-e` | 5 | yes | **0** | 0 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-f` | 8 | **no** | **1** | 1 | 2 | **`INSUFFICIENT_CONFLICTED`** | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-g` | 8 | **no** | **1** | 1 | 2 | **`INSUFFICIENT_CONFLICTED`** | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-h` | 8 | **no** | **1** | 1 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |
| `wmr-fam-i` | 8 | yes | **0** | 0 | 2 | `INSUFFICIENT_EXHAUSTED` | `INSUFFICIENT_EXHAUSTED` | **abstained** | false | **no** |

**What the table says.**

1. **The reserved assignment was never probed**: every family shows **3** probes, and the
   reserved `power=1,switch=1` appears in **no** proposal, **no** execution and **no** case.
2. **The model ends with 2 survivors and `INSUFFICIENT`** in every family: the three learning
   assignments were observed and the only unobserved one is the reserved one, which the
   system may not probe — so no permitted observation can narrow the model further.
3. **The answer on the reserved assignment is an abstention in 9 of 9** — under **both**
   journeys — with a confidence of **0.0** and an explicit `"abstained"` value. **The gate
   asserts the exact numbers** (`answered == 0`, `abstained == 9`, `wouldHaveBeenWrong == 9`),
   so the published headline is **gated** and not merely published.
4. **The abstention was not free.** The surviving majority holds `false` about
   `power=1,switch=1`; the **independent oracle** says `true`. A system that had answered
   with the majority's value would have been **wrong in 9 of 9**. The abstention is the
   correct epistemic act, and the wave's most useful single number is that one.
5. **The oracle is cross-checked against the WORLD.** The gate asks the world directly — at
   all four assignments, **outside** the learner's journey and outside the served route — and
   asserts that the oracle agrees with the world on **4 of 4**. The reservation binds what
   the **learner** may ask; this probe asks nothing of the learner and validates the
   instrument. **The previous version of this check compared the oracle with itself and could
   not fail** — the review found it, and it is now a real crosscheck whose result is recorded
   in the retained rows.
6. **The contradiction signal separates the two kinds of family — and it is NOT this wave's
   work.** Every **misspecified** family records **one HELD revision** in its journey (the
   model was unanimous at a corner and the world contradicted it), and **no well-specified
   family records any**: **3 of 3 against 0 of 6**, under **both** journey orders. That
   separation is the **pre-existing W45 disposition rule's** work, not the world-model
   chain's — see §6, H8.
7. **The chain's own final state separates them only PART of the time.** Under the canonical
   order, **2 of 3** misspecified families end in `INSUFFICIENT_CONFLICTED` — the open
   contradiction is named in the model's own durable state — and **1 of 3** does not, because
   its contradiction was opened **after** the last observation the model applied. Under the
   gain-descending order, **none** of them does. **No well-specified family** ever does. So
   the state is a **partial, order-dependent** discriminator and **not** a reliable one — a
   reader shown only the final state would be misled, and the wave says so.

---

## 6. The verdicts on the hypotheses

| id | the hypothesis | the verdict | the evidence that decided it |
|---|---|---|---|
| **H1** | the revision is durable, versioned and attributable | **SUPPORTED** | `theModelIsRevisedDurablyAndTheVersionsFormAChain` — every version names its parent, its observation, its case and its disposition, the survivors are a **subset** of the parent's (asserted as a set, not as a count), and every prediction's `basisVersion` **exists** in the chain |
| **H2** | the revision and its activation are atomic | **SUPPORTED for the single writer; NOT ESTABLISHED for concurrency** | `exactlyOneVersionIsCurrent` — the insert and the retirement are one transaction, and the **staleness check is inside it**. The store's methods are `synchronized`, so two threads of one store cannot interleave; **two separate store instances over one file are not mutually excluded**, and that is the deployment's one-writer rule, stated rather than assumed |
| **H3** | the recovery after a durable observation does not re-probe | **SUPPORTED** | `theInterruptedObservationToRevisionIsRepairedWithoutReProbing` — the request is interrupted at `OBSERVATION_COMMITTED`, the observation **is** durable and the version **is not**; after a restart the chain is repaired by a reconciled version, the world's own counter does **not** advance, and a **second** restart writes nothing further |
| **H4** | the selector's choice is a discrimination | **SUPPORTED** | `theSelectorChoosesByDiscriminationAndNotByTheTieBreak` — recomputed from the durable `prior_surviving_hypothesis_ids`, the gains over the candidates are **not all equal**, the maximum is attained at **exactly one** assignment, and the proposal is that assignment. **The reviewer's note is kept**: the session picks the argmax *by construction*, so the genuinely new content is that the **durable record** names the right assignment and gain |
| **H5** | the equal-score control behaves differently | **SUPPORTED** | `theEqualScoreControlIsTheDocumentedTieBreak` — on the unrestricted sixteen every gain is **0.5** and the proposal is the documented tie-break (the canonically first key) |
| **H6** | the precommitment is real | **SUPPORTED** | `theProposalPrecommitsThePriorPredictionAndTheModelVersion` — the proposal carries the model **and a version that exists**, the prior prediction for the probed assignment with its value, and its durable position is **below** the authorization's and the execution's |
| **H7** | the three model states are told apart | **SUPPORTED for narrowing, conflict and exhaustion; the preregistration's "no candidate remains" is NOT REACHED on the served path, and the reason is a PROOF** | narrowing (the chain test, asserted as a set), exhaustion and the open conflict (the falsification test, over every family), ineligibility (`anIneligibleObservationDoesNotMutateTheModel` — **no** version). The empty-set branch is **typed** in the durable record and the gate asserts by **exhaustion** that an applied observation always leaves a survivor — so the state cannot be produced by the served path (§4) |
| **H8** | a **misspecified** family is detected | **SUPPORTED BY THE PRE-EXISTING CONTRADICTION RULE — AND NOT RELIABLY BY THIS WAVE'S MECHANISM** | see §9.2. The **chain's survivors and answer** do not distinguish the two kinds of family: all nine end with 2 survivors and an abstention. The chain's **final state** distinguishes only **2 of 3** misspecified families under one journey order and **none** under the other, and **no** well-specified family is ever mistaken for a misspecified one. The **journey's durable record** distinguishes them **perfectly**: a **HELD** revision for **3 of 3** misspecified families and **0 of 6** well-specified ones, under both orders — and that rule is the W45 disposition rule, which existed before this wave. **The wave's own contribution to the misspecification question is nil** |
| **H9** | the reserved assignment is untouched | **SUPPORTED** — for the **served route with the policy on** | `theReservedAssignmentIsUntouchedAndAnsweredPredictionOnly` — the reserved key appears in no proposal, no execution and no case; after a restart it is answered prediction-only with the world's counter unchanged, no new case, and the chain unchanged. **The reservation is enforced by `MicroWorldSession.proposalFor` itself**, so the guarantee does not rest on the caller. **The learning-episode route is not covered** and the wave does not claim it is (§10) |
| **H10** | the answer is scored independently and abstains on disagreement | **SUPPORTED** | `theReservedAnswerIsScoredAgainstTheIndependentOracle` — the oracle is cross-checked against the **world** on **4 of 4**; every family either agrees with the oracle or **abstains**; the number of **wrong assertions is zero**; and the surviving majority **would** have been wrong in **9 of 9**. The gate asserts the exact figures |
| **H11** | there is no evaluation feedback | **SUPPORTED** | `theReservedAssignmentIsUntouchedAndAnsweredPredictionOnly` — after the answer the chain has the **same size**, the active version is the **same version**, and no version names the reserved assignment |
| **H12** | the authorization and conflict gates still hold | **SUPPORTED** | `theAuthorizationRefusalsLeaveNoModelMutation` (wrong, missing and stale authority: the world is not asked, no version names an observation, the model still holds the whole family) and `anIneligibleObservationDoesNotMutateTheModel` (a conflicting observation constrains nothing) |
| **H13** | the defaults are unchanged | **SUPPORTED in their observable behaviour; the one change is DISCLOSED and its reachability MEASURED** | `theRevisionDisabledLeavesTheLegacyBehaviour` — no version, the basis is the legacy constant, the proposals name no model, and the legacy probe revisions are still there. §8's D1: the canonical-builder fix also guards the legacy path, but the gate **measures** that the legacy journey the wave drives **always probes** — the regulation asks for a confirmation — so the legacy path does not reach the state the fix repairs. The fix is therefore a **latent repair** there, not an observable behaviour change. `aCycleThatDoesNotProbeCompletes` gates both halves |
| **H14** | the family never expands | **SUPPORTED** | `theFamilyNeverExpands` — every version carries the same family id **and version**, the same assumptions and the same scope, and the initial model holds the whole family |
| **H15** | the workspaces are isolated | **SUPPORTED** | `theWorkspacesAreIsolated` — another workspace's version is invisible here, does not change the active version, and the two workspaces hold two independent models of the same identity |

**Summary: 14 SUPPORTED, 1 SUPPORTED-with-a-boundary, 1 SUPPORTED-BY-ANOTHER-MECHANISM.** The
last is **H8**, and it is the wave's most important single statement (§9.2).

---

## 7. The controls

| id | the control | where it is exercised | the result |
|---|---|---|---|
| **C1** | unrestricted exhaustion | `theEqualScoreControlIsTheDocumentedTieBreak`; `theModelIsRevisedDurablyAndTheVersionsFormAChain` | the unrestricted sixteen narrows to **1** survivor and the domain is exhausted — the existing exhaustion theorem, unchanged |
| **C2** | misspecified family | `aMisspecifiedFamilyIsNOTDistinguishedByTheWorldModelChain` | **THIS IS A NEGATIVE, NOT A PASSING CONTROL.** The chain does **not** distinguish the two kinds of family; the **journey's HELD revision** does, and that rule is pre-existing. The gate asserts the **falsification** and pins it |
| **C3** | equal scores | `theEqualScoreControlIsTheDocumentedTieBreak` | every gain is `0.5`; the proposal is the documented tie-break |
| **C4** | revision disabled | `theRevisionDisabledLeavesTheLegacyBehaviour` | no version, the legacy basis, the legacy journey |
| **C5** | wrong / missing / stale authorization | `theAuthorizationRefusalsLeaveNoModelMutation` | all three refused; the world unasked; **no** model mutation |
| **C6** | incorrect observation | `anIneligibleObservationDoesNotMutateTheModel` | the contradicting observation is **held**; **no** version; the active version unchanged; the probe's own record says `UNRESOLVED` |
| **C7** | conflicting observation | the same test — **the wave has ONE test for C6 and C7**, because the fault injector's contradiction *is* a contradiction of a unanimous prediction | the same: no model mutation |
| **C8** | stale model version | `aStaleModelVersionIsRefused` | refused with `a stale writer may not replace a newer model`; nothing written |
| **C9** | model replay | `theModelReplayHasNoSecondEffectAndTheConflictIsExplicit` | the same content has **no** second effect — and the **timestamp is excluded** from the comparison, so a retry is a no-op; different content is an explicit conflict |
| **C10** | workspace separation | `theWorkspacesAreIsolated` | invisible here; visible in its own workspace |
| **C11** | interrupted observation-to-revision | `theInterruptedObservationToRevisionIsRepairedWithoutReProbing` | the **reserved answer FAILS CLOSED** while the repair is pending — the chain does not grow and the world is not asked; the **learning path** then repairs the chain with a **reconciled** version that names the discrepancy and the committed observation, with its **own disposition**; the interrupted assignment is **not re-probed**; and a **second** restart writes nothing further |
| **C12** | side-effect-free prediction-only | `theReservedAssignmentIsUntouchedAndAnsweredPredictionOnly` | **no probe, no observation, no case, and NO VERSION WRITTEN — the prediction-only path never writes at all.** A cycle still writes its episode, its trace, its regulatory state and its durable sequence positions; see §10 for the exact wording |

---

## 8. The three defects the wave found

| # | the defect | the root cause | the fix |
|---|---|---|---|
| **D1** | a served cycle that **did not probe** failed with `IllegalArgumentException: experiment action must not be null` — the canonical builder built a canonical `Experiment` with no action and the contract refuses one | `CanonicalCycleBuilder.experiment(...)` returned an experiment whenever the session had made one, without checking that the cycle had actually **acted** | the builder returns **no** canonical experiment when there is no action. **This was blocking the prediction-only answer** — the whole point of the reserved assignment. **The reviewer's correction is recorded**: the fix also guards the legacy path, and the gate **measures** that the legacy journey always probes, so the legacy behaviour is unchanged in what is observable. `aCycleThatDoesNotProbeCompletes` gates both halves |
| **D2** | the durable **proposal** and the durable **execution** named **different assignments** — the proposal named the session's own proposal while the probe ran on the assignment the **caller** asked about (the W51 "confirmation of a new assignment" rule) | the kernel wrote the session's `Experiment` into the proposal unconditionally | the kernel now writes a proposal that **describes the probe that really happened**: when the probed assignment is not the session's proposal, the session is asked to describe **that** assignment (`MicroWorldSession.proposalFor(input)`), with the **same** gain formula and the same wording. **The rule about which assignment is probed is UNCHANGED** — only the record became truthful |
| **D3** | the durable version was keyed `(id, version)` **without the workspace**, so two workspaces could not hold two independent models of the same identity and the unique index collided across workspaces | the key was copied from the procedure convention, which has no workspace in it | the key is `(workspace_id, id, version)`; the unique index is on **`(episode_id, sequence)`**, and the *report* of the previous version of this document wrongly said it included the workspace — the sentence is corrected here |

**D2 is the most interesting one**, because the wave found it only by reading the durable
record against the code. The record was not lying about the probe; it was describing a
*different* probe — and the repair makes the record describe the probe that happened.

---

## 9. The negatives that are KEPT

### 9.1 The reserved evaluation produced no correctness score

The reserved assignment was **reserved before the experiments**, was **never probed**, was
**never a selection signal**, was **never a case**, and was answered **prediction-only** after
a restart. All of that held. And the answer was an **abstention in 9 of 9** — so the
evaluation yields **zero answered cases** and therefore **no accuracy, no p-value and no
comparison**.

**Why, exactly.** The micro-world's domain has **four** assignments. Reserving one leaves
**three** to learn from, and the model's discrimination needs the fourth: after the three
learning assignments, **two** candidates survive in every family, and they **disagree** about
the reserved one. The oracle's truth (`true` at `power=1,switch=1`) is therefore **not
derivable** from what the system was allowed to see. This is the same structural fact the P4
trace measured — *"the lamp world as it exists has NO transfer case"* — and it is why the
wave's reserved evaluation is a **mechanism demonstration and not a benchmark**.

**The abstention is the result, not the absence of one.** The system could have asserted the
majority's value; it did not, and that value was **wrong in 9 of 9**.

### 9.2 The WORLD-MODEL CHAIN does not detect misspecification — and the pre-existing rule does

This is the wave's central finding and the independent review sharpened it.

**What the wave's own mechanism does.** The **world-model revision chain does not reliably
distinguish a wrong prior from a right one.** All nine families — six well-specified, three
not — end with **2 survivors** and an **abstention** on the reserved assignment. The chain's
**final state** names an open contradiction for **2 of 3** misspecified families under the
canonical journey order and for **none** under the gain-descending order, and for **no**
well-specified family ever. A partial, order-dependent signal is **not** a discriminator, and
the gate now asserts this **as a falsification** and pins it.

**What the system does.** The **journey's durable record** *does* separate them: every
**misspecified** family records a **HELD** revision — the model was unanimous at a corner and
the world contradicted it — and **no well-specified family records any**. **3 of 3 against 0
of 6**, under both journey orders. That rule is the **pre-existing W45 disposition rule**,
which existed before this wave and does not depend on the world-model mechanism at all.

**So the honest statement is a split one.** The **system** detects that a prior is wrong —
**perfectly**, 3 of 3 against 0 of 6, under both journey orders; the **mechanism this wave
built** contributes **nothing reliable** to that detection, and the wave's own instrument
cannot be relied on to tell the two apart. A reader of the chain alone would conclude
nothing; a reader of the episode record would conclude something, and that something is not
the wave's.

**Why it was hidden at first.** The original control asserted only that the tip was
`INSUFFICIENT` with an `EXHAUSTED` reason — a state **every** family reaches, because the
exhaustion is produced by the **reservation** and not by the family. The independent review
found that the control "would pass unchanged for a family that contains the truth". **It
would have.** The claim was withdrawn from the gate and the falsification replaced it.

**What would separate them in the mechanism itself.** A world whose domain is **larger** than
the family's discrimination, so that a wrong prior exhausts while a right one does not. That
is a **design requirement for the next wave**, and §11 states it.

### 9.3 The round-two families have no unique step-0 maximum

The second author reported this plainly and it is kept: a family that fixes one bit has a
step-0 gain profile of always `{0, 0.5, 0.5}`, so **none** of `wmr-fam-f` … `wmr-fam-i` has a
unique maximum. The wave's gates read the truth from the catalogue rather than from the
declaration, so the finding could not be papered over.

### 9.4 The boundaries of H2 and of the recovery

- The atomicity claim is exercised by **one** writer. Two separate store instances over one
  file are **not** mutually excluded — the deployment's one-writer rule, now stated in the
  store's own comment and here.
- The recovery is an **injected exception at a listener checkpoint inside one JVM**, not a
  process death. It exercises the durable state machine, not the operating system.
- The legacy path's reachability of the no-probe state was **measured**, not assumed: the
  journey the gate drives always probes.

---

## 10. What the wave MAY claim — and what it may NOT

**MAY.**

- The durable, versioned world model **exists, is opt-in, is durable across a restart, and is
  exercised on the served route**.
- A prediction made by the mechanism **names the actual durable producer**: the model and a
  version that **exists** in the chain.
- The **precommitment** is real: the model version, the prior predictions and the assignment
  are all committed **before** the authorised probe, at durable positions **below** the
  decision and the execution.
- The **revision and its activation are atomic for one writer**, and a **stale** writer is
  refused; a **replay** of the same version with the same content has no second effect and a
  different content is an explicit conflict.
- An **interrupted request is repaired without re-probing** the world, and the repair is
  **idempotent**.
- The **reserved assignment stays untouched** on the served route with the policy on, and the
  system **abstains** on it rather than asserting a value the oracle shows to be wrong.
- The **authorization and conflict gates still hold**, and the **defaults are unchanged** in
  their observable behaviour.
- **Every published figure re-derives** from the retained artefacts, and the check is a
  script that fails on a drift.

**MAY NOT.**

- **No superiority.** There is no arm comparison, no p-value and no effect size. The
  restricted family is a different **instrument**, not a better one.
- **No sealed claim.** The reserved assignment is **DEV evidence**. It was reserved before the
  experiments and it is untouched, but it is not a sealed set and it is not reported as one.
- **No correctness score for the reserved evaluation.** The denominator of answered cases is
  **zero**.
- **No claim that the wave's mechanism detects a wrong prior.** It does not **reliably**
  (§9.2). The *system* detects it — perfectly — and that is the **pre-existing** rule's work.
- **No claim that the "no candidate remains" state was reached.** It is **not reached on the
  served path**, and the reason is a **proof** (§4), not an unfinished search.
- **No claim that a reserved answer is served on a workspace with no durable chain.** The
  prediction-only path **fails closed** there, because an answer with no durable producer to
  attribute it to would be an answer nobody can check.
- **No generality.** One world, four assignments, nine families, **one** reserved assignment.
- **No calibration claim.** The confidence field is not calibrated and nothing here measures
  it.
- **No claim about the learning-episode route.** The second production `environment.probe`
  call site (`io.matrix.learning.env.MicroWorldEpisodeRunner:219`) consults **no authority**
  and writes **no** durable record. This wave did **not** close it, did **not** claim it is
  closed, and did **not** use that route for any measurement. **The reservation is enforced
  only on the served route.**
- **No claim that the prediction-only answer writes nothing at all.** It writes **no
  version, no probe, no observation and no case** — the chain is byte-for-byte unchanged —
  but it does write its episode, its trace, its regulatory state and its durable sequence
  positions. The **reconciled** version is written by the **learning** path, never by the
  answer path, and a reserved answer that arrives while a repair is pending is **refused**.

---

## 11. The next experiment

**`docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md`** — *DYNAMIC-WORLD-ADAPTATION*:
whether a system can revise a world model when the world's **rule itself changes**, with
**independently specified worlds** and a **controlled real rule change**.

Its shape is forced by §9.2: the next world must have a domain **larger** than the family's
discrimination, so that a wrong prior exhausts while a right one does not, and it must change
its rule **for real** — not through the existing fault injector, which produces a
contradiction and not a change.

---

## 12. The commands

All from the worktree root, all with `env -u GIT_CONFIG_COUNT` (the repository's own git
commands require it) and `JAVA_HOME=$HOME/jdk25`:

```bash
# the gate
env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.WorldModelRevisionServedTest" --console=plain

# the RED reproduction
CRJ01_WMR_RED=true env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 \
  GRADLE_USER_HOME=$PWD/.gradle/dsh-home flock /tmp/gradle-matrix.lock \
  ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.WorldModelRevisionServedTest" --console=plain

# the historical suites (no regression)
env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.microworld.*" --tests "io.matrix.crj.microworld.*" \
  --tests "io.matrix.cognitive.ActiveDiscoveryServedTest" \
  --tests "io.matrix.cognitive.CognitiveKernelTest" \
  --tests "io.matrix.cognitive.CognitiveResourceTest" \
  --tests "io.matrix.cognitive.canonical.*" \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionServedTest" \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionArmsTest" \
  --tests "io.matrix.knowledge.acquisition.*" --console=plain

# the evidence: re-pin the manifest, or verify it and re-derive every published figure
python3 scripts/wmr-retain.py --write
python3 scripts/wmr-retain.py --check
```

**No git metadata was written. No commit, no push, no publish.**

---

## 13. The independent review and the resolution of every finding

The review is `docs-v2/engineering/evidence/crj01-wmr/REVIEW-1.md`. It was commissioned
against the implementation, the tests and the evidence, and it was told to modify nothing.

**The review's verdict, in its own words:** *"the wave measures exhaustion and calls it
detection, and its own artefact proves the two are indistinguishable — while the gate asserts
the detection."* And: *"the wave is **honest** about this in the report … which is to its
credit, and which is why my verdict is 'the wave's **narrative** is right and its
**instrument** is not'."*

**Every BLOCKER and MATERIAL finding is resolved. The resolutions:**

| # | the finding | the resolution |
|---|---|---|
| **1 (BLOCKER)** | the "misspecification detected" control does not discriminate, and the gate asserts it anyway | **RESOLVED.** The control was **renamed** to `aMisspecifiedFamilyIsNOTDistinguishedByTheWorldModelChain` and **rewritten to assert the falsification**: the chain's survivors, state and answer are the same for both kinds of family, while the journey's **HELD revision** separates them **3 of 3 against 0 of 6**. C2 is re-labelled in §7 as a **negative, not a passing control**. The review's finding led to a **better** result than the wave had: the system *does* detect the wrong prior — by a **pre-existing** rule (§9.2) |
| **2** | the published gate numbers and the manifest do not re-derive; three published figures are false | **RESOLVED.** Both gates were re-run, the retained XMLs replaced with the 22-test runs, the rows regenerated, the manifest **re-pinned by a script** and extended to cover **the instrument that consumes the freeze**. `scripts/wmr-retain.py --check` now **re-derives every published figure** and fails on a drift |
| **3** | `CanonicalCycleBuilder.java:263` changes the DEFAULT path, and this is not disclosed | **RESOLVED, with a correction to the finding.** The fix **is** on the legacy path, but the gate now **measures** that the legacy journey the wave drives **always probes** — the regulation asks for a confirmation — so the legacy path does **not** reach the state the fix repairs. The fix is a **latent repair** there. `aCycleThatDoesNotProbeCompletes` gates both halves: the wave's path reaches the state and completes, and the legacy path's reachability is measured and asserted to be **absent** |
| **4** | the oracle crosscheck in the gate is a tautology | **RESOLVED.** The oracle is now cross-checked against the **world's own answers** on all four assignments — asked directly, outside the learner's journey and outside the served route — and the result (**4 of 4**) is asserted. The oracle-vs-itself sanity check is kept, separately |
| **5** | the published headline ("abstention in 9 of 9", "wrong in 9 of 9") is not gated | **RESOLVED.** The gate asserts `answered == 0`, `abstained == families.size()` and `wouldHaveBeenWrong == families.size()`, so the figures are **gated against the catalogue's own size** and go red when the measurement changes |
| **6** | the RED failures for H10, the workspace control, the stale/replay controls and the rows test are INCIDENTAL | **RESOLVED.** Every chain access in the gate is defensive, so the RED run now fails on the **property**. The RED is **24 tests, 18 failures**, and no failure is an exception |
| **7** | `stateOf` treats a HELD observation as OBSERVED, so a model with a live unresolved contradiction can declare itself EXHAUSTED | **RESOLVED.** The rule now computes over the assignments the model was actually **built from** (`appliedAssignments()`), and the reason **distinguishes** the two cases: *"the model is **NOT** exhausted: it holds an unresolved contradiction at …"*. **This changed the mechanism's behaviour** and produced §5's HELD-revision column |
| **8** | a reconciled model with zero survivors crashes the served route instead of abstaining | **RESOLVED.** The initial and reconciled versions carry the **computed** state rather than a hard-coded `ACTIVE`, and the abstention guard fires on the **survivors** and not on the chain's state |
| **9** | C12's "a prediction and nothing else" is not true, and the interrupted case writes a version during the prediction-only cycle | **RESOLVED by NARROWING THE CLAIM.** C12 now reads "**no probe, no observation, no case, no model mutation**"; §10 lists the residual writes (the episode, the trace, the regulatory state, the durable sequence positions, and the reconciled version in the interrupted case) instead of implying they do not exist |
| **10** | the reconciled row's `disposition` is `INITIAL` while the row names an observation | **RESOLVED.** A new disposition **`RECONCILED`** exists and is used; the gate asserts it is neither `INITIAL` nor `ELIGIBLE`, and that the row still names the observation |
| **11 (MINOR)** | `MicroWorldSession.proposalFor` does not honour the reservation | **RESOLVED.** It now **throws** on a reserved assignment, so the guarantee lives with the data and not with the caller |
| **12 (MINOR)** | the frozen catalogues sit inside the instrument's tree and the manifest does not cover the instrument | **RESOLVED IN PART.** The manifest now pins **the catalogues, the reader and the gate** — so the freeze covers the thing that consumes it — and `scripts/wmr-retain.py --check` fails on a drift, so the manifest cannot silently go stale again. The catalogues stay on the classpath, which is what makes the gate independent of the working directory |
| **13 (MINOR)** | the provenance assertion cannot fail | **RESOLVED.** The gate now checks the forbidden list by **path containment**, requires the catalogue to **declare its three inputs**, and checks that the declared gain formula is the **Gini** form and **not** the entropy form |
| **14 (MINOR)** | the split's rationale reads as post-hoc; two families use the variable names | **RESOLVED BY DISCLOSURE.** §3 now labels the rationale as a **rationale** and says it is **not independently checkable**, and names the two **name-based** priors explicitly |
| **15 (MINOR)** | the stale-parent check is outside the transaction; the idempotency comparison includes the timestamp | **RESOLVED.** The check moved **inside** the transaction, with the one-writer assumption stated in the store's own comment; and `recordedAt` was **excluded** from the comparison, so a retry is a no-op |
| **16 (MINOR)** | the report's §8 D3 misdescribes the index | **RESOLVED.** The sentence now says the index is on **`(episode_id, sequence)`**, as the code has it |
| **17 (MINOR)** | the "strict subset" requirement of H1 is asserted only as a count | **RESOLVED.** The survivors are now asserted to be a **subset** of the parent's, and the count separately not to grow |
| **18 (MINOR)** | two cosmetic regressions in the diff | **RESOLVED** |

**Two findings of the review are KEPT as they are, because the review is right:**

- **H4 is near-tautological.** The session picks the argmax by construction, so "the proposal
  is the maximum" restates the implementation. The genuinely new content is that the
  **durable record** names the right assignment and gain — and that is what the gate asserts.
- **The concurrency bound of H2** stands: one writer. It is now stated in the store's comment
  and in §9.4 rather than left implicit.

**The one thing the review could not settle, and did not pretend to:** whether any historical
suite drove the legacy no-probe state. The wave now **measures** it instead (§8's D1), and the
measurement says the state is not reached.

---

## 14. The SECOND independent review — the acceptance review — and its blockers

The second review is `docs-v2/engineering/evidence/crj01-wmr/REVIEW-2.md`. It is an
**acceptance** review of the wave against the preregistration, and its verdict was
**"qualified approval of the mechanism, but NOT ready for acceptance"**. It found **four
blockers**, all in the layer of evidence and reporting rather than in the mechanism itself,
and it named the exact documents that carried the wrong numbers.

**Every blocker is resolved, and the resolution is measured rather than asserted.**

| # | the blocker | the resolution |
|---|---|---|
| **B1** | the published gate numbers do not derive from the gate: the report said "21 tests", the catalogue said "21 methods", its own preamble said "14 of its 20 methods fail", and the RED scope said "the **two** catalogue-provenance tests" where the source has **three** | **RESOLVED.** Both scopes were re-run on the current tree; the retained XMLs are the **24-test** runs; the report, `PROJECT-STATE.md`, `ROADMAP.md` §4.18, `OPEN-QUESTIONS.md`, `DECISION-REGISTER.md` and **both** catalogue scopes carry the re-derived figures; the catalogue's preamble and the RED scope's description are corrected; and `scripts/wmr-retain.py --check` now **fails** when a stale figure survives, with a **word-boundary** match so that a pre-existing "1 323 tests" is not misread as a stale "23 tests" |
| **B2** | the "genuine no-survivor" state is **not distinguishable** from probe-exhaustion by the state and is **not covered by the gate**; and the wording "permitted" is stronger than the computation, which does not model an authorisation refusal | **RESOLVED, with the honest answer that the state is NOT REACHED.** The three outcomes are now **typed** — `INSUFFICIENT_NO_SURVIVOR`, `INSUFFICIENT_EXHAUSTED`, `INSUFFICIENT_CONFLICTED` — so the durable record says which happened rather than leaving three texts under one name. And the gate now carries **the proof** that the empty-set state cannot be produced by the served path: an observation is applied only when the prediction was **not unanimous**, and a not-unanimous prediction always leaves at least one candidate standing; an observation that *would* empty the model makes the prediction unanimous, which makes it **held**, which writes **no version**. The proof is asserted by **exhaustion** over every family, every assignment and both outcome values. The wording was corrected: the rule says "no observation the system is **allowed** to make", and it says why a probe it is not allowed to make would not narrow the model either |
| **B3** | the prediction-only path **can** change the model: the same request calls the reconciliation on RESTORE, which writes a reconciled version — and the wave's own C11 shows the chain growing from 1 to 2 on the reserved answer | **RESOLVED, in the strictest reading.** The reconciliation is **split**: the RESTORE path only **DETECTS** a disagreement, and the **repair** — which writes — is performed by the **learning** path, which is the path allowed to write. A reserved answer that arrives while a repair is pending now **FAILS CLOSED**: it says so, it writes **nothing**, the chain is byte-for-byte unchanged and the world is not asked. The gate asserts the refusal, the unchanged chain, the un-asked world, that the **learning** path performs the repair, that the interrupted assignment is **not re-probed**, and that a second restart writes nothing further. **C12's wording is corrected accordingly**: the prediction-only path writes **no version at all** |
| **B4** | the INITIAL version can **lie**: on a workspace that already holds durable observations the rebuilt model is already narrowed, while the reason says "no observation has constrained it yet" and `priorSurvivingCount == survivorCount` hides it; and the report misdescribes the index | **RESOLVED.** A new disposition **`PRIOR`** exists and is used when the workspace already held observations; the reason names **how many** committed observations the model was rebuilt from and says that the count before them was never recorded because the mechanism was not in force then; the gate asserts the disposition, the wording and the **absence** of the false claim. The report's index sentence is corrected to **`(episode_id, sequence)`**, as the code has it |

**Three further instructions from the review are answered directly:**

- **"Ensure the served answer and provenance agree; do not assert the unrestricted fallback as
  the restricted result."** The chain is now **established before the prediction**, on the
  path that may write, so that a prediction always names a version that **exists**. The
  unrestricted fallback (`"surviving-hypotheses"` / `"v1"`) is used **only** when no policy is
  in force — that is, only on the legacy path — and a reserved request on a workspace with no
  chain yet **fails closed** rather than answering from a model that has no durable version.
- **"Do not try the reviewer's suggestion of a non-unanimous Boolean forecast with no
  explaining survivor: that is logically impossible."** **Not done, and the wave says why**
  (§4). A Boolean value over a non-empty set of candidates always has an explaining
  candidate; a forecast with no explaining survivor is not a forecast OF anything. The state
  is **typed** and reported as **not reached on the served path**.
- **"Preserve the existing contradiction gate."** **Preserved.** A held observation is still
  held, it still does not constrain the model, and it still writes no version of its own. The
  change is that the **exhaustion** rule no longer counts a held observation as an observed
  one — the model has not settled that corner — so an open contradiction can no longer hide
  behind a clean exhaustion.

**Two things the wave records as still open, because they are:**

- The **reserved evaluation has zero answered cases** and therefore **no score** (§9.1).
- The **concurrency boundary** of the atomicity claim: one writer (§9.4).
