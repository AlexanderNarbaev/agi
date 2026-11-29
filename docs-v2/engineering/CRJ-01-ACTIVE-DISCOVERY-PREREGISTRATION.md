# CRJ-01 / ACTIVE-DISCOVERY — the preregistration of the served lamp-mechanism pilot

**Status:** **PREREGISTERED — the pilot is NOT yet executed.** This document is written **before**
the implementation is finished, **before** the served regression is run, and **before** any number
of this wave exists. Everything below is a commitment made in advance.
**Status after the run (2026-11-30):** the pilot **HAS BEEN EXECUTED**; the measured results are
in `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY.md`. **Sections 1–8 are NOT edited to fit the
results** — they are what was committed to in advance — and **section 9 holds every amendment**
with its date, its reason and its effect on what the wave claims.
**Baseline:** `621a74f4c03b5f0eb6a8499d51e80954313bb353` (`develop`) · **Date:** 2026-11-30
**Predecessor:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md` (the specification
of this wave) · `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` (the prior
milestone's contract)
**Owner authorization:** the synthetic lamp pilot and the normal PR integration are authorized in
scope. **No commit, no push, no grant, no deployment, no network action, no physical effect and no
new permission is performed by this wave.**

> **What this document fixes.** The narrowings (what the pilot may look at), the falsifiers (each
> of which must be able to go red), the measures and their denominators, the controls, the
> stopping rules, and — most importantly — **the list of claims the pilot may NOT make**. A
> mechanism that exists is not a capability that generalises, and this wave is scoped so that it
> cannot be reported as one.

---

## 1. The question this wave answers

The prior milestone named four integration gaps for the next ACTIVE-DISCOVERY wave
(`CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md` §6.5, "The missing integration, in the order the
fixture meets it"):

| # | the gap | where it was named |
|---|---|---|
| **M1** | the probe is **not authorized** | `MicroWorldEnvironment.probe` (`MicroWorldEnvironment.java:29`) against the product's own action path |
| **M2** | the **proposal is not part of the durable episode record** | `MicroWorldSession.proposeExperiment()` (`MicroWorldSession.java:436-464`) returns an `Experiment` held only in the session |
| **M3** | the **distinct-task outcome is not measured** | `CognitiveKernel.java:1069-1076` — the error signal is recorded and not compared |
| **M4** | the **domain is exhausted** | `CognitiveKernel.java:1386-1393` and `:1428-1444` |

**This wave closes M1 and M2 on the finite domain of the lamp world, closes M3 only to the extent
the finite domain allows, and does NOT close M4 at all.**

**M4 is an immutable limit of the domain, not a defect of the implementation.** The hypothesis
space is the set of all functions of the environment's inputs; each observation of a distinct
assignment eliminates exactly half of the candidates; a model that has settled has therefore seen
the whole domain, and there is nothing left to observe independently. This wave does not build a
bigger world to escape that fact. It states the fact and measures what is left.

## 2. The narrowings, fixed before the run

### 2.1 The four assignments and their roles

The world's rule is the conjunction of `power` and `switch`, and it is private to
`LampEnvironment` (`LampEnvironment.java:126`). The four assignments are **not** interchangeable
and each has **one** role in the pilot:

| assignment | expected `lamp` | the role it plays | what may be built from it |
|---|---|---|---|
| `power=0,switch=0` | `false` | **the training set** — the model's basis | the model MAY be built from it |
| `power=0,switch=1` | `false` | **the training set** — the model's basis | the model MAY be built from it |
| `power=1,switch=0` | `false` | **the system's proposal** — the assignment the SYSTEM chose | the model MAY be built from it, and it is |
| `power=1,switch=1` | `true` | **the independently obtained observation**, held out **relative to the PRE-REVISION model** | the model MAY be built from it — this is the REVISION, not an evaluation |

### 2.2 The six slots, kept apart

The pilot keeps six things apart, and the durable record names each of them separately. A reader
must never have to guess which is which.

| the slot | what it is | in the pilot |
|---|---|---|
| **the training set** | the two observations the model is built from | `(0,0)` and `(0,1)` |
| **the proposal** | the assignment the SYSTEM chose, with its rationale | `(1,0)`, proposed by `MicroWorldSession.proposeExperiment()` |
| **the prior prediction and its disagreement** | what the model said **before** the outcome, and which hypotheses disagreed | the prediction at `(1,1)` and at `(1,0)` |
| **the independently obtained observation** | the outcome of the probe, obtained by the system and recorded as an observation | the outcome at `(1,0)` and at `(1,1)` |
| **the revision consumption** | the observation the model **consumed** to change | the observation at `(1,1)` narrows the survivors from two to one |
| **the untouched evaluation** | an evaluation on data the model was neither built from nor revised on | **NOT EXERCISED — the domain is exhausted** |

### 2.3 The held-out assignment is held out **relative to the pre-revision model**, and only that

`(1,1)` is the **held-out observation**: the model that existed **before** the revision was not
built from it, and observing it **revises** the model. It is therefore **not** an untouched
evaluation, and the pilot never calls it one.

**After the revision the domain is exhausted.** All four assignments have then been observed, so
**there is no assignment left that the revised model was neither built from nor revised on.** The
pilot's independent post-revision evaluation is therefore **NOT EXERCISED**, and the rule that
applies is the prior milestone's own (`CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` §11.2): an
empty denominator is **UNDEFINED**, and **the measurement is not extended to manufacture a
denominator**.

### 2.4 N = 1, and why no comparative claim is possible

The journey consumes **all four** assignments of this world. There is therefore **exactly one**
independent out-of-sample observation in it, and the discordant-pair denominator of the exact
McNemar binomial is **at most one**: the exact binomial returns **p = 1.0** however the arms
behave. The smallest p the exact two-sided binomial can return on *n* discordant pairs is
`2^(1-n)`, so **p ≤ 0.05 needs n ≥ 6** — six independently authored task instances whose arms
disagree. **The lamp world supplies one.**

**Therefore: no arm comparison, no p-value, no rate, no effect size and no superiority claim is
part of this wave.** The comparison is **NOT ESTABLISHED**, and — this is the rule the prior
milestone fixed — **NOT ESTABLISHED is not evidence that the arms are equivalent**.

## 3. The measures, and the two that are DEGENERATE

The prior milestone measured the two candidate measures of purposiveness on this world and found
both of them degenerate. **This wave preserves that measurement and does not replace it with a
measure that discriminates.** A wave that quietly swapped in a discriminating measure would be
claiming a discrimination the environment does not contain.

| the measure | what it is | the measured value on the lamp world | is it discriminating? |
|---|---|---|---|
| **F4a — the information-gain rationale** | `HypothesisSpace.informationGain(assignment, survivors)` | **0.5 for every unobserved assignment at every step** — the unbiased space of sixteen Boolean functions over two variables is uniform over the four assignments | **NO — DEGENERATE** |
| **F4b — the discrimination rationale** | how evenly the survivors split on the assignment | **every candidate splits the survivors exactly evenly** (two against two after two observations, one against one after three) | **NO — DEGENERATE** |

**The proposal is therefore decided by the session's documented tie-break** — the canonical
assignment key (`MicroWorldSession.java:432-440`) — and the rationale it carries names the
hypotheses on both sides. **On this world "purposeful" is a deterministic tie-break and not a
discriminating choice**, and the pilot says so in its own output.

## 4. The falsifiers

**Every falsifier below must be able to go red.** A falsifier that cannot fail is not a
falsifier, and a measure with no denominator is **UNDEFINED**, never a guess.

### 4.1 The prior milestone's falsifiers, carried forward

| id | the hypothesis | the falsifier (it must be able to go red) | the measure and its denominator |
|---|---|---|---|
| **F1** | the journey reaches an **out-of-sample** observation | the promotion records `ValidationKind.IN_SAMPLE` for the settled model, **or** the independent set is empty | the `ValidationKind` recorded; the size of the independent set; the number of observations the model was not built from — **the number must be greater than zero** |
| **F2** | the revision improves the outcome on a **distinct** task | the outcome on the distinct task, measured **after** the revision, is **not better** than before it, under the same measure | **NOT EXERCISED in this wave** (§2.3) — the denominator is empty and the result is **UNDEFINED** |
| **F3** | the prediction was **explicit and prior** | any prediction record for the episode was written **after** the outcome it predicts | the order of the `Prediction` record and the `Observation` record, read **from the durable records and not from the code path** |
| **F4** | the observation was **purposeful** | **the assignment probed is NOT the assignment the experiment proposed**, or the proposal carried **no rationale of the declared kind** | the proposed assignment, the probed assignment, the rationale, and **which kind** it was — **F4a and F4b are both DEGENERATE here, and the tie-break is recorded** |
| **F5** | the observation was **authorized** | the probe was executed without an authorization decision attached to it | the authorization decision recorded on the episode |

### 4.2 This wave's own falsifiers

| id | the hypothesis | the falsifier (it must be able to go red) | the measure and its denominator |
|---|---|---|---|
| **F6** | a **refused** authorization produces **no effect** | the environment's probe count advances across a refused authorization, **or** an observation is recorded for the refused assignment | the environment's own probe counter, before and after; the count of recorded observations — denominator: **one refused authorization** |
| **F7** | the durable record **orders** the journey | the recorded sequence numbers do not satisfy `proposal < authorization < execution < revision`, read from the store **after a real restart** | the four sequence numbers; denominator: **four per-request episodes in one journey** — each `POST /v1/cognitive/observe` is its own episode (amended 2026-11-30; the original text said "one episode" and named three records) |
| **F8** | the prior prediction at the held-out assignment is a **recorded disagreement** | the record shows the prediction was unanimous, **or** the disagreeing hypotheses are not named | the number of disagreeing hypotheses; denominator: **the surviving hypotheses at that assignment (four)** |
| **F9** | the model **narrows** exactly as the domain allows | the survivor count does not fall `4 → 2 → 1` across the training set, the proposal probe and the independent observation | the survivor count after each step; denominator: **the sixteen candidates of the unbiased space** |
| **F10** | the revision **settles** on the conjunction | the model does not settle on exactly one survivor, **or** the surviving rule is not the conjunction | the settled statement; denominator: **one** |
| **F11** | a **failed** execution fabricates nothing | an observation is recorded for an execution that failed, **or** a failed execution is recorded as a success | the execution status and the observation id; denominator: **one failed execution** |
| **F12** | a **replayed** request does no work | a repeated delivery of the same idempotency key and the same assignment produces a **second** probe, or a second episode | the environment's probe counter and the episode count; denominator: **one replayed delivery** |
| **F13** | a **conflicting** observation is held, not absorbed | the survivor count changes across a conflicting observation, **or** no prediction error is recorded | the survivor count before and after; the count of prediction errors; denominator: **one conflicting observation** |
| **F14** | the promotion is **not** an independently validated one | the promoted procedure's `ValidationKind` is `INDEPENDENT` | the recorded `ValidationKind`; denominator: **one promotion** |
| **F15** | the in-sample control is **honest** | the recorded note does not say that the agreement was measured over the cases the model was built from | the promotion's `validationNote` and `validationCases`; denominator: **one promotion** |

### 4.3 The stopping rules

1. The pilot stops when every falsifier above has been exercised once against the **served**
   route, and every outcome — including the failures — is retained.
2. **If a denominator is empty, the result is UNDEFINED.** The measurement is not extended to
   manufacture a denominator.
3. **If the arms agree on every instance, the comparison is NOT ESTABLISHED** — and that is not
   evidence of equivalence.
4. **No sealed evaluation** is executed, and **no new isolation probe** is run: the prior
   milestone's retained verdict on isolation is reused as it stands.
5. **A falsified falsifier is reported as falsified.** Two substantive failed attempts without new
   information trigger an independent critique and a different hypothesis; the wave does not
   optimise a falsifier into passing.

## 5. The controls

Each control is a **negative** case: it must show that the mechanism does the right thing when
the world is wrong in one specific way. **A control that no arm treats as a control is a
finding.**

| id | the control | what it must show | the falsifier it exercises |
|---|---|---|---|
| **N1** | **the unauthorized probe** | the probe is **not** executed, the episode ends in a **refusal that names the missing authorization**, and the environment's probe counter does not advance | F5, F6 |
| **N2** | **the mismatched authority** | an authority that binds a different environment, experiment or assignment is refused, and the probe does not happen | F6 |
| **N3** | **the stale authority** | an authority issued against a state revision the world has left behind is refused, and the probe does not happen | F6 |
| **N4** | **the replayed request** | the repeated delivery of an idempotency key returns the first outcome and does **no** work: no episode, no probe | F12 |
| **N5** | **the in-sample control** | the promotion records `IN_SAMPLE` and the note says the agreement was measured over the cases the model was built from | F1, F15 |
| **N6** | **the no-revision control** | with the revision not applied, the model does not settle and no procedure is promoted | F9, F10 |
| **N7** | **the conflicting-observation control** | the contradiction is **held** rather than absorbed: the survivors stand, the observation is quarantined, and a prediction error is recorded | F13 |
| **N8** | **the failure-ordering control** | an execution that fails leaves an execution record that is **not** a success and carries **no observation** | F11 |
| **N9** | **the rephrasing control** | the same assignment asked in a different wording is still the **same assignment key** and is not treated as a new observation | F12 |

## 6. What the pilot MAY claim, and what it may NOT

### 6.1 MAY

- The **mechanism** exists and is executable **on the served route**: an initially unknown rule, an
  explicit and **prior** prediction, a purposeful assignment proposed by the system with a
  recorded rationale, a separately recorded independent observation that the pre-revision model
  was not built from, a **model revision** that settles the rule, and an **authorization decision**
  attached to the probe that refuses without an effect.
- The **durable record** orders the journey, and that order survives a **real restart** against a
  **temporary store**.
- The two purposiveness measures are **degenerate on this world**, with their measured values
  retained.
- The **refusals** — absent, mismatched and stale authority — happen **without a probe and
  without an observation**.

### 6.2 MAY NOT

1. **MAY NOT** claim any comparison between arms, any p-value, any rate, any effect size, any
   advantage of the closure over the incumbent, or any out-of-sample observation beyond the one.
2. **MAY NOT** call the held-out observation an **untouched evaluation**: it is held out
   **relative to the pre-revision model** and it is **consumed** by the revision.
3. **MAY NOT** report an independent post-revision evaluation: it is **NOT EXERCISED**, because
   the domain is exhausted.
4. **MAY NOT** claim that the promotion is independently validated: the recorded `ValidationKind`
   is `IN_SAMPLE`, and that is the truth.
5. **MAY NOT** claim that "purposeful" is a **discriminating** choice on this world: it is a
   documented tie-break.
6. **MAY NOT** claim that the closed gaps generalise beyond this finite domain. **M4 is not
   closed**; the comparative test is **arithmetically out of reach** on this world.
7. **MAY NOT** claim that the sealed evaluation was executed. It was **NOT EXECUTED**.
8. **MAY NOT** treat a **replay** or a **rephrasing** as a new observation.
9. **MAY NOT** present a prediction as an observed fact, and **MAY NOT** silently drop a
   conflict.

## 7. The evidence this wave retains

| the artefact | where | what it is |
|---|---|---|
| the served regression | `matrix-core/src/test/java/io/matrix/cognitive/ActiveDiscoveryServedTest.java` | the deterministic, served-route regression with the discriminating assertions |
| the RED reproduction | the same class, run with the authorization correction switched off | the proof that the mechanism can go red: the probe happens without an authorization decision |
| the retained XMLs | `docs-v2/engineering/evidence/crj01-active-discovery/` | the JUnit XML of the GREEN run and of the RED run |
| the measured rows | `docs-v2/engineering/evidence/crj01-active-discovery/CRJ-01-ACTIVE-DISCOVERY-ROWS.json` | the journey's rows, one per probe. **They carry no timestamp, no wall clock and no random value**, so an ordinary re-run produces **byte-identical** rows: the numbers do not move because the machine was busy |
| the manifest | `docs-v2/engineering/evidence/crj01-active-discovery/MANIFEST.sha256` (+ `.sha256.sha256`) | the SHA-256 of every retained artefact, and the manifest's own digest |
| the retention script | `scripts/active-discovery-retain.py` (`--write` / `--check`) | the retention step and the verifier: `--check` re-derives **every published figure** from the retained rows and compares it with the XMLs' own counts |
| the pilot report | `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY.md` | the measured results, the limits and the claim list |

**The evidence is IMMUTABLE on an ordinary re-run.** A re-run that changes a retained artefact's
bytes is a **finding** and is reported as one; it is not silently overwritten.

## 8. The commands

One heavy Gradle invocation at a time, under `flock /tmp/gradle-matrix.lock`, and `--rerun` is
mandatory:

```
flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.ActiveDiscoveryServedTest"
```

The RED reproduction is the same command with the correction switched off:

```
CRJ01_DISCOVERY_RED=true flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.ActiveDiscoveryServedTest"
```

`GIT_CONFIG_COUNT` is unset in every git invocation of this environment
(`env -u GIT_CONFIG_COUNT git …`). **No git write, no commit, no push and no grant is performed
by this wave**; the integration is Codex's.

## 9. The amendment rule

**Every amendment made after this point is recorded here with its date, its reason and its effect
on what the wave claims.** An amendment that changes a number that was measured is a defect and
is reported as one.

| the date | the amendment | the reason | the effect on the claims |
|---|---|---|---|
| **2026-11-30** | **the RED switch moved OUT of the production code.** The plan was that `CognitiveKernel` and `CognitiveService` read `CRJ01_DISCOVERY_RED` from the environment. The switch now lives **in the test class alone**, and the served path's gate is **unconditional** — no environment variable, no system property, no configuration. | the independent adversarial review found that the served gate was **switchable from the environment**, which would have made the authorization a **setting** rather than a **property**. A deployment that could be switched back into probing without an authority is a deployment whose authorization nobody can rely on. | **none on what the wave claims — the claims are stronger.** The RED reproduction still exists and still fails the same seven tests. The gate is now **unconditional on the served route**, which is what §6.1 claimed from the start. |
| **2026-11-30** | **the F13 control was moved ONTO the served route.** The plan for N7 built a `MicroWorldSession` by hand and inspected its internal state. It now runs **through `POST /v1/cognitive/observe`** against a world that contradicts itself once, and it reads the **durable records** — the survivor counts, the discrepancy, the recorded prediction error and the case's disposition. | §4.3.1 requires every falsifier to be exercised **once against the served route**. A control that exercises the session's internals says nothing about the mechanism the wave closes. | **none on what the wave claims — the claim is now earned.** F13 was previously asserted against a path the served route does not use; it is now measured on the served route. |
| **2026-11-30** | **the `Proposal` record gained fields and renamed two of them.** `priorPredictionValue` / `priorPredictionUnanimous` / `priorDisagreeingHypothesisIds` were **split** into `probedPrediction*` and `requestedPrediction*`, each with its own `…AssignmentKey`; `rationaleKind` and the measured split `probedSplitTrue` / `probedSplitFalse` were **added**. | **F3** requires the prior prediction to be readable **from the durable record and not from the code path**, and **F4** requires the record to say **which kind** of rationale the proposal carried. On the fourth step of the journey the prediction about the **probed** assignment and the prediction about the **requested** assignment are two different assignments, and one value under one name would have made a reader guess which is which. | **none on the measured numbers** — the narrowing, the gain, the prediction and the discrepancy are the same values. The record is **more explicit**, and §2.2's rule ("a reader must never have to guess which is which") is now **enforced by the schema** and not only by the prose. |
| **2026-11-30** | **the execution is recorded BEFORE the observation is committed**, and not after it. (**Superseded later the same day** by the split of the execution into the raw observation and the durable applied revision — see the row below.) | the independent review found a window in which the world **had been asked** and the durable record said nothing had happened: a failure between the probe and the commit would have left an authorization with no execution, and the absence of an execution reads as "the probe did not happen". | **none on the measured numbers.** The order the report quotes — `proposal < authorization < execution` — is unchanged, and the window is closed. |
| **2026-11-30** | **the retained GREEN and RED XMLs were regenerated** on the delivered tree. | the review found that the retained stack traces named **line numbers that did not exist** in the delivered test source (the source had been re-laid-out after the first run), so the retained proof did not correspond to the delivered code. | **none on the claims — the evidence is now bound to the delivered code.** Both runs were repeated on the delivered tree; the GREEN run is 12/12 and the RED run is 12 tests with 7 failures. |
| **2026-11-30** | **the fourth refusal code (`REFUSED_REPLAYED`) was removed.** The first implementation refused an assignment that had already been probed. The implementation's own regression showed this **broke the served path**: the second delivery of the same assignment was refused, so the model was never built from its own training set. | the refusal was **not** required by any falsifier, and it **rejected a legitimate observation**. The replay protection that F12 asks for is the **idempotency key** (the same key returns the first outcome and does no work) and the **content-derived case identity**, and both are still there. | **none on the claims.** The gate has the three refusals §6.1 names — absent, mismatched and stale — and the replay control N4 still passes. The event is recorded because a refusal that was **found to be wrong by its own regression** is evidence about the design, not a detail. |
| **2026-11-30** | **F7's denominator and its order were CORRECTED.** §4.1's F7 said the denominator was **one episode** and that the order was `proposal < authorization < execution`. The denominator is **four per-request episodes in one journey** — each `POST /v1/cognitive/observe` is its own episode — and the order is now `proposal < authorization < execution < revision`, because the durable applied revision is a **fourth** record of the journey. | the acceptance review found the denominator and the order stated in the report and the preregistration to disagree with each other and with the artefacts. A denominator that is wrong is a falsifier that measures nothing, and an order that names three records while the journey has four is an incomplete claim. | **none on the measured numbers** — the order holds inside **each** of the four episodes, and the report and the preregistration now say so. The falsifier itself is unchanged: it is still read **from the store after a real restart**, and the test now asserts the **four-element** order in both the journey and the restart. |
| **2026-11-30** | **the gate was hardened: it reads the PERSISTED ISSUED AUTHORITY, it requires the EXACT probe capability, and it requires the RIGHT WORKSPACE.** The issuer now writes down, beside the `CognitiveTask` grant, what the permission was **bound to** (the workspace, the environment, the experiment, the assignment, the state revision, the action, the capability) — `ActiveDiscovery.Authority` in `cognitive_probe_authority` — and the gate reads **that** back. The candidate `Action` the issuer returns is checked **against** it and is never trusted on its own. | the acceptance review found that the gate accepted **any capability the grant named** and that it compared the probe against the **candidate's own description of itself** — a record that describes itself is not evidence of what it was permitted to do. A permission that does not bind the experiment, the assignment and the state revision is a permission to do anything its kind allows. | **none on the measured numbers.** The refusals are **eight** now (absent, mismatched, stale, wrong capability, wrong workspace, unbound, self-describing, wrong action) instead of three, and every one of them is exercised against the **served** route with the **environment's own counter** as the witness. §6.1's claim that "an authorization decision attached to the probe" is now **narrower and stronger**: the decision is attached to the probe AND the probe is bound to a persisted authority. |
| **2026-11-30** | **the `EXECUTED` record was split in two: the RAW ACTUAL OBSERVATION and the DURABLE APPLIED REVISION.** The execution row no longer carries the case id, the post-observation survivor count or the settled rule; it carries only what is true the moment the world answers. The applied revision is a **separate record** (`cognitive_probe_revision`) written **only after** the observation was committed. | the acceptance review found that the row claimed a case and a narrowed model **before** `workbench.recordObservation` — so a failure of the commit left a row that claimed a durable revision that never happened. | **none on the measured numbers** — the narrowing, the case, the prediction and the discrepancy are the same values, and the report reads the narrowing from the revision record. **What is new is the truthfulness**: a failure between the probe and the commit leaves the raw observation and **not** the revision, and **no rollback of an observed effect is claimed**. The durable order is now `proposal < authorization < execution < revision`. |
| **2026-11-30** | **the concurrency and the resume were assessed under the existing idempotency contract**, and the assessment is in the report §7.1. No new mechanism was introduced: the same key replays, a concurrent delivery waits, an interrupted request is refused as indeterminate, and two different keys are two logical requests whose observations stay a **set**. | the acceptance review asked for the duplicate-effect question to be answered rather than left open. | **none on the claims.** The micro-world's probe is a pure computation and the checkpoint contract says so; **a future stateful environment must raise its own barrier**, and that limit is stated rather than glossed. |
| **2026-11-30** | **the earlier RED evidence was KEPT, not replaced**, and the new RED run is a different file with a different name. | the acceptance review required that a changed-source rerun be **distinguishable** from the earlier one: a RED that is silently replaced is a RED that proves nothing. | **none on the claims.** `…RED.pre-acceptance.xml` is the run against the source as it stood before the corrections (12 tests, 7 failures) and `…RED.xml` is the run against the source as it stands now (21 tests, 12 failures). Both are pinned by the manifest. |
| **2026-11-30** | **the authority's task is now CLOSED at the end of the episode** (on the normal path, on the refusal path and on the failure path), and the `Authorization` record lost its duplicated `code` column in the Java record (the table's column is unchanged and carries the same value). | the review found that every probe left an **OPEN** task behind in the workspace, so a reader could not tell a permission that was still in force from one that was spent; and that two fields always held the same value. | **none on the measured numbers.** The gate's decisions, the refusals and the executed probes are unchanged. |
