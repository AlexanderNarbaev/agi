# CRJ-01 / EPISTEMIC-CLOSURE — the next ACTIVE-DISCOVERY journey

**Status:** **PROPOSED — NOT EXECUTED.** The owner has not approved the next wave, and this
milestone does not run it. Nothing in this document is evidence; it is a specification and a
preregistration.
**Baseline:** `f444e47d5b26132abf28f5759735a70f8c506467` · **Date:** 2026-11-29
**Milestone:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE.md` ·
**Pre-registration:** `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md`

> **What this document does.** It traces the five concerns the journey needs — the microworld,
> causality, prediction, acquisition and action — to the code that actually serves them, selects
> the **smallest viable existing environment**, names the **exact integration gap** by file and
> line, and **preregisters** the falsifiers, the negative controls and the comparison of the next
> wave. **No new simulator is proposed, and no part of the next wave is executed here.**

---

## 1. The journey, in the shape the owner fixed

The owner's directive fixes the shape:

> an **initially unknown rule** → an **explicit prediction** → a **purposeful authorized
> observation chosen by the system** → a **separately recorded independent observation** → a
> **model revision** → a **distinct subsequent task with an improved measured outcome**.

Each step is checked against the code below, and each is marked **PRESENT** (the code does it),
**PARTIAL** (the code does part of it), or **ABSENT** (nothing does it). **The two ABSENT steps
are the integration gap**, and they are the whole reason the next wave is a wave and not a
demonstration.

## 2. The trace — five concerns, and who actually serves them

**The registry of record is `docs-v2/architecture/CAPABILITY-REGISTRY.yml`**, and its own rule is
that a capability is never called served without a citation to a serving path. Every row below
was checked against a **non-test** grep over `matrix-core`, `matrix-brain-runtime` and
`matrix-api-gateway`.

| concern | the code | served? | the serving path |
|---|---|---|---|
| **microworld** | `io.matrix.cognitive.microworld.LampEnvironment:44`, `MicroWorldSession:47` | **YES** | `POST /v1/cognitive/observe` (`CognitiveResource.java:72-74`) → `CognitiveService.java:356` → `CognitiveKernel.java:385` → `MicroWorldSession`; the environment and the session factory are built in `CognitiveService.java:292-293` |
| **prediction** | `MicroWorldSession.java:363`; the durable record `io.matrix.cognitive.Prediction:23` | **YES** | the prediction is written **before** the probe (`CognitiveKernel.java:464-473`, and again for the probe at `:643-656`); it is served at `GET /v1/cognitive/predictions` (`CognitiveResource.java:156`) |
| **acquisition** | `io.matrix.knowledge.EvidenceAcquisition:37` (the request, the offer and the four refusals); `io.matrix.knowledge.acquisition.AcquisitionCycle:33` | **PARTLY** | the **typed request** reaches the HTTP response (`ArtifactReportResource.java:686-690`); the **document cycle** is served (`POST /v1/learning/workspaces/{id}/learn`); but `EvidenceAcquisition.offer(...)` (`:92`) has **no production caller** — the decision is made in tests only |
| **action** | `io.matrix.knowledge.ArtifactReportResource:67`; `io.matrix.actions.ArtifactWriter:96` | **YES** | `POST /v1/workbench/workspaces/{id}/reports` (`ArtifactReportResource.java:259-262`) → consent (`:335-341`) → gate (`ArtifactActionService.java:126`) → write (`:430`) → **independent read-back** (`ArtifactObserver.java:82`) → trace (`:467-510`) |
| **causality** | `io.matrix.consciousness.CausalEmergence:21` | **NO** | **no production caller found**; it is a pure function over an externally supplied distribution (`effectiveInformation(double[])`), and the array it works on is produced nowhere in the product. The causality that **is** served is the microworld's: the contradiction is **held** rather than absorbed (`MicroWorldSession.java:212-220`) and surfaces as an `ErrorSignal` (`CognitiveKernel.java:762`) |

**Two things that are NOT served, and are therefore not candidates for the journey's
environment:**

- `io.matrix.learning.env.*` (`MicroWorldEpisodeRunner:57`) — its only callers are the
  demonstration and the benchmark package, and those are called from tests. The registry says
  *operational EXPERIMENTAL, serving path "none"*.
- `io.matrix.consciousness.CausalEmergence:21` — see above.

**The retained evidence** of the microworld family is thin: the JUnit XML of
`io.matrix.crj.microworld.LampTruthOracleTest` is retained
(`docs-v2/engineering/evidence/TEST-io.matrix.crj.microworld.LampTruthOracleTest.xml`), and the
XML of the other microworld suites is **not** retained in the repository. That is stated here
rather than glossed: the next wave's first act is to retain what it runs.

## 3. The smallest viable existing environment

> **The microworld** — `io.matrix.cognitive.microworld.LampEnvironment` and
> `io.matrix.cognitive.microworld.MicroWorldSession`, reached through
> `io.matrix.cognitive.CognitiveKernel` and served at `POST /v1/cognitive/observe`.

**Why it and not the others.**

| candidate | why it was not chosen |
|---|---|
| the **report journey** (`KnowledgeWorkbench` + `ArtifactReportResource`) | it is the milestone's own subject and it has **no unknown rule** — the workspace's reading is the reference, and nothing is discovered by observation. It is the right environment for the *epistemic closure* and the wrong one for *active discovery* |
| the **acquisition cycle** (`AcquisitionCycle`) | it imports **documents**; the "observation" is a document, not an experiment, and the selection is by uncovered terms rather than by an expected-information-gain experiment |
| **causal emergence** | not served, and it takes its input from nowhere |
| the **learning adapter** (`MicroWorldEpisodeRunner`) | not served — it is the microworld's wrapper, so it adds a dependency and no capability |

**Why the microworld qualifies.** Its construction is the smallest in the repository:

```java
new LampEnvironment()                          // no dependencies but the JDK
new MicroWorldSession("episode-1", new LampEnvironment())
```

and it is reached by a real HTTP route.

## 4. The journey against the code, step by step

| step | the code that does it | state |
|---|---|---|
| **1 — an initially unknown rule** | `LampEnvironment.java:126` — `applyHiddenRule` is **private**, and the world answers only through `probe` (`:83`). The session begins with **sixteen** hypotheses (`HypothesisSpace.unbiased():80`) | **PRESENT** |
| **2 — an explicit prediction** | `MicroWorldSession.java:363` `predict(WorldInput)` → `HypothesisPrediction`; the kernel writes the durable `Prediction` **before** the outcome exists (`CognitiveKernel.java:464-473`; for the chosen probe, `:643-656` against the probe at `:660`) | **PRESENT** |
| **3 — a purposeful observation chosen by the system** | `MicroWorldSession.java:436` `proposeExperiment()` chooses the assignment by expected information gain; the kernel executes it (`:660`) | **PRESENT** — but **the authorization is not**: `MicroWorldEnvironment.probe` has **no permission check**, while the report path has one (`ArtifactReportResource.java:335-341`, `ArtifactActionService.java:126`) |
| **4 — a separately recorded independent observation** | — | **ABSENT.** The kernel's own javadoc states the reason (`CognitiveKernel.java:1079-1086`): the hypothesis space is all functions of the environment's inputs, each observation of a distinct assignment eliminates half of them, so **the model settles only after the whole domain has been observed** and **there is nothing left to observe independently**. The consequence is written into the promotion: a procedure whose validation set is in-sample is recorded as `ValidationKind.IN_SAMPLE` (`CognitiveKernel.java:1121-1137`) and its note says it is *a consistency check, which licenses the shortcut and says nothing about whether the model generalises* |
| **5 — a model revision** | `MicroWorldSession.java` reclassifies the hypotheses on the observation, and the kernel writes the settled model as a procedure (`CognitiveKernel.java:1094`) | **PRESENT** |
| **6 — a distinct subsequent task with an improved measured outcome** | — | **ABSENT.** The error signal is recorded (`CognitiveKernel.java:762`) but **nothing compares the outcome on a distinct task before and after the revision**. The promotion measures the agreement with the reference over the validation set — which, by (4), is in-sample |

**So the journey is four-sixths present, and the two missing sixths are exactly the two that
matter scientifically.**

## 5. The exact integration gap

> **The gap is not "the microworld is too small". It is that the microworld's own domain is
> exhausted by the time the model settles, so there is no out-of-sample observation to record,
> and nothing measures the outcome on a distinct task before and after the revision.**

Three named, file-and-line gaps, in the order they block the journey:

| # | the gap | where | what it blocks |
|---|---|---|---|
| **G1** | **the out-of-sample observation is unreachable.** The environment's input domain is exhausted once the model settles, so a "separately recorded independent observation" cannot exist for the lamp world | `io.matrix.cognitive.CognitiveKernel.java:1079-1086` (the exhaustion argument, in the code's own words) and `:1121-1137` (the `IN_SAMPLE` consequence) | step 4, and with it step 6 |
| **G2** | **nothing measures the outcome on a distinct task before and after the revision.** The error signal is recorded and not compared | `io.matrix.cognitive.CognitiveKernel.java:762-779` | step 6 |
| **G3** | **the purposeful observation is not authorized.** `MicroWorldEnvironment.probe` performs the experiment with no permission check, while the product's own action path has one | `io.matrix.cognitive.microworld.MicroWorldEnvironment` (the interface, `probe` at `:24`) against `io.matrix.actions.ArtifactActionService.java:126-153` and `ArtifactReportResource.java:335-341` | step 3 |

**Two further gaps are named because the next wave will meet them, and the brief forbids
pretending they are absent:**

| # | the gap | where |
|---|---|---|
| **G4** | **the acquisition decision has no production caller.** `EvidenceAcquisition.offer(...)` decides the four refusals, and nothing in the product calls it | `io.matrix.knowledge.EvidenceAcquisition.java:92` |
| **G5** | **a retired competence is not retired in the product.** `CognitiveStore.recordProcedure` **refuses** a superseded definition — it throws `CognitiveConflictException(IMMUTABLE_RECORD)` and writes nothing — and the product never calls `retireProcedure`, which exists | `io.matrix.cognitive.CognitiveStore.java:1227-1239` against `:1332` |

**G1 is the hard one, and it is not a defect to be patched.** The exhaustion is a **fact about
the domain**, and the code says so. The next wave therefore does **not** build a bigger
simulator to escape it: it changes the **question**, so that the environment the journey runs in
has an input domain that is **not** exhausted by the model — and the two ways to do that are
(a) an environment whose variables are **continuously** assigned, so that an assignment outside
the observed set always exists, or (b) an environment whose **rule** is unknown while its
**inputs** are enumerable, so that the model can settle on the rule without exhausting the
inputs. **(b) is the smaller change** and it is the one the next wave should take: the rule is
already hidden and private (`LampEnvironment.java:126`), and what is exhausted is the **inputs**,
not the rule.

## 6. The preregistration of the next wave

**Fixed in advance, before the next wave runs.** The next wave's own pre-registration must
repeat these and may not change them after seeing a result.

### 6.1 The falsifiers

| id | the hypothesis | the falsifier (it must be able to go red) | the measure |
|---|---|---|---|
| **F1** | the journey reaches an **out-of-sample** observation | the promotion records `ValidationKind.IN_SAMPLE` for the settled model, or the independent set is empty | the `ValidationKind` recorded, the size of the independent set, and the number of observations the model was not built from — **the number must be greater than zero** |
| **F2** | the revision improves the outcome on a **distinct** task | the outcome on the distinct task, measured **after** the revision, is **not** better than the outcome on the same task **before** the revision, under the same measure | the two outcomes, the same task, the same measure, the difference, and its sign |
| **F3** | the prediction was **explicit and prior** | any prediction record for the episode was written **after** the outcome it predicts | the order of the `Prediction` record and the `Observation` record in the episode, read from the durable records and not from the code path |
| **F4** | the observation was **purposeful** | **the assignment probed is NOT the assignment the experiment proposed**, or the proposal carried **no rationale of the declared kind** | the proposed assignment, the probed assignment, the rationale, and **which kind of rationale it was** |
| **F5** | the observation was **authorized** | the probe was executed without an authorization decision attached to it | the authorization decision recorded on the episode |

> **F4 IS CORRECTED — 2026-11-29. The first statement of F4 read "the assignment probed **was**
> the one the experiment proposed", which made a **successful** purposeful choice falsify
> purposiveness. The falsifier now fires on **disagreement**: the probe must be the assignment
> the proposal named. A purpose is demonstrated by the probe **matching** the proposal, and the
> falsifier is the opposite of the demonstration.**
>
> **The rationale must be of a DECLARED kind**, because the two candidate kinds do not behave the
> same way on this environment. `MicroWorldSession.proposeExperiment()` already computes the
> expected information gain and writes a rationale naming the hypotheses on both sides
> (`MicroWorldSession.java:436-463`, `Experiment.java:41`), and the served kernel records the
> proposal in its trace (`CognitiveKernel.java:603-640`). Two kinds are therefore declared:
>
> - **F4a — the information-gain rationale.** The proposal names the unobserved assignment with
>   the highest expected information gain. **On the lamp world this kind is DEGENERATE**: the
>   unbiased hypothesis space of sixteen Boolean functions over two variables is uniform over the
>   four assignments, so the gain is **0.5 for every unobserved assignment at every step**
>   (measured — §6.5). The proposal is therefore decided by the session's **documented
>   tie-break** (the canonical assignment key), and the rationale is non-empty but does not
>   discriminate.
> - **F4b — the discrimination rationale.** The proposal names the assignment that separates the
>   surviving hypotheses most. **On the lamp world this kind is DEGENERATE TOO**: every candidate
>   splits the survivors exactly evenly, because the space is symmetric (measured — §6.5).
>
> **A wave that declares F4a on the lamp world has declared a measure that cannot discriminate,
> and it says so.** The falsifier still fires on the same two conditions in both kinds, and the
> wave records **which kind** it used and what the measure's value was.

### 6.2 The negative controls

| control | what it is | what it must show |
|---|---|---|
| **N1 — the unauthorized probe** | the same journey with the authorization withheld | the probe must **not** be executed, and the episode must end in a refusal that names the missing authorization |
| **N2 — the in-sample control** | the same journey run on the **exhausted** domain — the lamp world as it is | the promotion must record `IN_SAMPLE` and the journey must **refuse** to call it independent. **This is the control that keeps G1 honest** |
| **N3 — the shuffled control** | the same journey with the revision **not** applied | the outcome on the distinct task must be **the same** as without the revision — a difference here means the measurement is picking up something other than the revision |
| **N4 — the replay control** | the same distinct task asked **again** after the revision | the improvement must not be a cache hit: the replay must be scored separately, exactly as CRJ-01's acceptance contract requires |
| **N5 — the conflicting-observation control** | an observation that contradicts the settled model | the model must **hold** the contradiction rather than absorb it (`MicroWorldSession.java:212-220`), and the revision must be recorded as a revision and not as a rewrite |

### 6.3 The comparison

| | arm A | arm B | arm C |
|---|---|---|---|
| the environment | the same | the same | the same |
| the episodes | the same | the same | the same |
| the **prior** knowledge | none | the settled model, **in-sample** | the settled model, **validated out-of-sample** |
| the measured outcome | the outcome on the distinct task | the outcome on the distinct task | the outcome on the distinct task |

**The unit of analysis is the independently authored task instance**, and the repeated
conditions are correlated — the same rule that `CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md`
§9.1 fixes for this milestone. **The paired test is the exact McNemar binomial on the
case-level discordant pairs**, in integer arithmetic, with the number of discordant pairs as
its denominator, and it is written `UNDEFINED (0 discordant pairs)` when that denominator is
zero.

**The minimum meaningful improvement is fixed in advance**: arm C's outcome on the distinct task
must be **better than arm A's on every task instance of the set**, and the exact McNemar on the
case-level discordant pairs must reach **p ≤ 0.05**. **If the interval is compatible with no
benefit, the result is INCONCLUSIVE; if arm C is worse, the result is REJECTED.** A trade is
reported as a trade and is not called a win.

**The cost boundary**: arm C's median per-task total cost — preparation, validation, selection
and fallback — must stay within **3×** arm A's, the same boundary this milestone fixed.

### 6.4 The stopping rules

1. The journey stops when every task instance of the set has been run under every arm, and every
   outcome is retained.
2. If the independent set is **empty**, the wave stops and reports **NOT EXERCISED** — the same
   rule the coverage gate applies here.
3. If the arms agree on **every** task instance, the comparison is **NOT ESTABLISHED**, and the
   wave says so. It is not evidence that the arms are equivalent.
4. **No sealed evaluation** is executed without the owner's isolation decision, and the prior
   milestone's retained verdict on isolation is reused as it stands and **not re-probed**.

### 6.5 The executable existing-lamp fixture, and the wave it forces

**The fixture is recorded here so that the wave's preregistration is fixed against a measured
fact.** It is executed by `matrix-core/src/test/java/io/matrix/crj/microworld/LampHeldOutSplitTest.java`
over the **existing** production classes — `LampEnvironment` and `MicroWorldSession` — with **no
new simulator, no new environment and no new endpoint**. **It is not the next wave**: nothing in
it is authorized, no journey endpoint is added, no procedure is promoted, and no distinct task is
measured before and after a revision.

**The assignments and the world's expected outputs.** The world's rule is the conjunction of
`power` and `switch`, and it is private to `LampEnvironment` (`LampEnvironment.java:126`):

| assignment | expected `lamp` | the role it plays in the fixture |
|---|---|---|
| `power=0, switch=0` | `false` | **the learning set** — the model's basis |
| `power=0, switch=1` | `false` | **the learning set** — the model's basis |
| `power=1, switch=0` | `false` | **the purposeful probe** — the assignment the SYSTEM proposed |
| `power=1, switch=1` | `true` | **the held-out observation** — never used to build the model |

**The held-out split is real, and it is measured.** After the two learning observations the
session holds **four** candidate rules, and the explicit prediction at the held-out assignment
`power=1,switch=1` is a **recorded disagreement** — the four candidates split two against two,
so the model is genuinely uncertain and the prediction says so. The system's third proposal is
`power=1,switch=0`, with its rationale attached; observing it narrows the candidates to **two**,
which still disagree at the held-out assignment. The **independent observation** at
`power=1,switch=1` then **revises** the model: the candidates go from two to **one**, and the
rule that survives is the conjunction. That is the journey's steps 1 to 5, exercised.

**Two measures of purposiveness are DEGENERATE on this world, and the wave must say so.**

| the kind | the measure | the measured value on the lamp world |
|---|---|---|
| **F4a** — the information-gain rationale | `HypothesisSpace.informationGain(assignment, survivors)` | **0.5 for every unobserved assignment at every step.** The unbiased space of sixteen Boolean functions over two variables is uniform over the four assignments, so the metric cannot rank them. |
| **F4b** — the discrimination rationale | how evenly the candidates split on the assignment | **every candidate splits the survivors exactly evenly** — two against two after two observations, one against one after three. The space is symmetric, so this measure cannot rank them either. |

The proposal is therefore decided by the session's **documented tie-break** — the canonical
assignment key (`MicroWorldSession.java:432-440`) — and the rationale it carries names the
hypotheses on both sides. **On this world, "purposeful" is a deterministic tie-break and not a
discriminating choice.** A wave that claims otherwise has claimed a discrimination the
environment does not contain.

**The wave is therefore scoped: a MECHANISM-ONLY PILOT over this fixture, with N = 1.**

**Why N = 1, exactly.** The journey consumes **all four** assignments of this world: two to build
the model, one for the purposeful probe, one for the independent observation. There is no fifth
assignment, so there is **exactly one independent out-of-sample observation** in this world. The
comparative claim of §6.3 — the exact McNemar binomial on the case-level discordant pairs of
arms A, B and C over independently authored task instances — therefore **cannot be established
here**: with one instance the discordant-pair denominator is **at most one**, the exact binomial
returns **p = 1.0** however the arms behave, and the comparison is **NOT ESTABLISHED**. It is not
evidence that the arms are equivalent, and the wave must not present it as one.

**And the wave needs at least SIX instances, not one — the arithmetic is fixed.** The smallest
p the exact two-sided McNemar binomial can return on *n* discordant pairs is **2^(1−n)**, so
**p ≤ 0.05 needs n ≥ 6** (n = 5 gives 0.0625, n = 6 gives 0.03125). Six discordant pairs need
**six** independently authored task instances whose arms disagree. **The lamp world can supply
one**, and it supplies it only by consuming its entire domain. **The comparative test is
therefore not merely under-powered on this world — it is arithmetically out of reach**, and no
amount of care in the execution can change that.

**What the pilot can and cannot claim.**

| | |
|---|---|
| **CAN** claim | the mechanism exists and is executable on the existing environment: an initially unknown rule, an explicit and prior prediction, a purposeful assignment proposed by the system with a recorded rationale, a separately recorded independent observation that the model was not built from, and a model revision that settles the rule |
| **CANNOT** claim | any comparison between arms, any p-value, any rate, any advantage of the closure over the incumbent, and any out-of-sample observation beyond the one |
| **NEEDS, for the comparative test** | an environment whose **input domain is larger than the journey's consumption** — the owner-approved change of §5's option (b), or a different existing environment. **The change is named, not made.** |

**The missing integration, in the order the fixture meets it.**

| # | what is missing | where | why the fixture cannot go further |
|---|---|---|---|
| **M1** | the probe is **not authorized** | `MicroWorldEnvironment.probe` (`MicroWorldEnvironment.java:24`) against the product's own action path (`ArtifactActionService.java:126-153`, `ArtifactReportResource.java:335-341`) | the fixture's purposeful probe is performed **without a permission check**, so F5 cannot be exercised at all |
| **M2** | the **proposal is not part of the durable episode record** | `MicroWorldSession.proposeExperiment()` returns an `Experiment` held in the session; the served `Prediction` record (`CognitiveKernel.java:464-473`) records the *forecast*, not the *proposal* and its rationale | F4's measure — "the proposal named this assignment, with this rationale" — has **nowhere durable to be read from** |
| **M3** | the **distinct-task outcome is not measured** | `CognitiveKernel.java:762-779` — the error signal is recorded and not compared | the journey's last step has no measure, so the pilot cannot close it |
| **M4** | the **domain is exhausted** | `CognitiveKernel.java:1079-1086` and `:1121-1137` — the exhaustion argument in the code's own words | the fixture consumes the whole domain; the comparative test needs more than one instance |

**These four are the wave's integration gap, and they are named — not closed.** The owner has not
approved the next wave, and this milestone does not execute it.

**And no new simulator is built** to make the journey work. If the existing environment cannot
carry it, the wave says so and proposes the smallest change — and the owner's approval is
required for that change.

## 7. What this milestone does NOT do

- **It does not execute the next wave.** No episode is run, no observation is probed, no
  procedure is promoted. The owner has not approved it.
- **It does not build a simulator.** Not one class, not one environment, not one variable.
- **It does not change the production code** for any of the **five** gaps (G1 to G5). They are
  **named**, and naming them is this document's whole contribution.
- **It does not claim that the journey works.** Four of its six steps are present in the code;
  the other two are **absent**, and the wave that closes them has not been authorised.
