# CRJ-01 / ACTIVE-DISCOVERY — the research assignment for the next wave

**Status:** **PROPOSED — NOT AUTHORISED, NOT EXECUTED.** This document is an assignment and a
specification. It is written after this wave's pilot and it does not run anything.
**Baseline:** `621a74f4c03b5f0eb6a8499d51e80954313bb353` · **Date:** 2026-11-30
**Companion:** `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md` (this wave's
falsifiers and narrowings) · `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md` (the
specification of this wave)

---

## 1. What is being asked for

The next wave is to be assigned to **the smallest already existing task family** that has all
of:

1. **independent cases** — instances authored independently of the implementer;
2. **discriminating probes** — the system's own choice of what to observe separates competing
   hypotheses;
3. **disjoint learning / revision / validation / evaluation** — four different sets of data, no
   overlap;
4. **distinct later tasks** — the evaluation instances are not the learning instances;
5. **passive / fixed / no-learning controls** — arms that cannot learn, that learn nothing new,
   and that are fixed.

The assignment must come with an **executable acceptance specification** — concrete fixtures and
the exact missing integration — or, where the family does not exist, **a precise counterexample
and the owner's decision**. **No new simulator and no expansion of the scope are proposed.**

## 2. The families that exist, and what each one has

### 2.1 F1 — the micro-world (the lamp world)

**Where:** `io.matrix.cognitive.microworld.LampEnvironment`,
`io.matrix.cognitive.microworld.MicroWorldSession`; served at `POST /v1/cognitive/observe`
(`io.matrix.cognitive.CognitiveResource.java:72-74`).

| requirement | F1 | evidence |
|---|---|---|
| independent cases | **NO** | the domain is four assignments (`LampEnvironment.java:44`, `HypothesisSpace.allBooleanFunctionsOfTwoVariables()`), so there is exactly one independent out-of-sample observation |
| discriminating probes | **PARTIAL** | the probe is the system's own proposal (`MicroWorldSession.java:436-464`), but **both** purposiveness measures are **degenerate**: the expected information gain is 0.5 for every unobserved assignment at every step, and every candidate splits the survivors evenly (measured — `LampHeldOutSplitTest.java:97-127`) |
| disjoint learning/revision/validation/evaluation | **NO** | the model settles exactly when the whole domain has been observed (`CognitiveKernel.java:1386-1393`); the validation set is therefore empty and the promotion is `IN_SAMPLE` (`CognitiveKernel.java:1428-1444`) |
| distinct later tasks | **NO** | the journey consumes all four assignments |
| passive / fixed / no-learning controls | **NOT APPLICABLE** | with one instance there is nothing to compare against |

### 2.2 F2 — the report journey over the imported corpus (CRJ-01 domain A)

**Where:** `POST /v1/workbench/workspaces/{id}/reports` →
`io.matrix.knowledge.ArtifactReportResource.journey` → `io.matrix.cognitive.report.ReportJourneyPlanner`
→ `io.matrix.cognitive.report.ReportProcedureMethod`.

| requirement | F2 | evidence |
|---|---|---|
| independent cases | **YES** | the corpora and their structures are locked fixtures (`matrix-core/src/test/resources/crj01-answer/{hpx,aqc,rsg}/structure.json`) and the cases are independently authored (`docs-v2/engineering/evidence/crj01-closure/case-authors/Q1.json` … `Q4.json`, `T1.json`, `T2.json`) |
| discriminating probes | **NO** | the acquisition is a **document import** chosen by uncovered **terms** (`io.matrix.knowledge.EvidenceAcquisition.forUncoveredTerms`, `:293-306`), not an experiment that separates competing hypotheses. The corpus family has no hidden rule to discover: the rule is the answer, and the workspace holds it or it does not |
| disjoint learning/revision/validation/evaluation | **YES** | the dev split and the sealed split are separate artefacts (`docs-v2/engineering/CRJ-01-CLOSURE-DEV-CASES.json` and the sealed manifest); the split is a **HARD CONDITION** (CD-052) |
| distinct later tasks | **YES** | the dev instances and the sealed instances are different questions by construction |
| passive / fixed / no-learning controls | **YES** | arms A (stateless reference), B (exact replay / cache) and C (governed learned competence) (`docs-v2/engineering/CRJ-01-ACCEPTANCE.md:17-23`) are exactly a passive, a fixed and a learning arm |

**F2 is therefore the smallest existing family that has independent instances, disjoint splits,
distinct later tasks and the three controls — and it is the family the prior milestone already
measured** (CD-056: "**Domain A is the decisive domain** for the sealed measurement").

### 2.3 The families that are not candidates

`io.matrix.learning.env.*` (the learning adapter) and `io.matrix.consciousness.CausalEmergence`
are **not served** — the registry records the adapter's serving path as "none" and the causal
emergence has no production caller (`CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md` §2). They cannot
carry a wave.

## 3. The precise counterexample: **no single existing family satisfies the whole set**

> **Claim.** Within this repository, there is **no** task family that satisfies all five
> requirements of §1 at once.
>
> **Proof.** Split the requirements into two groups: *instances* (1, 3, 4, 5) and *probes* (2).
> F2 satisfies the instances group and fails the probes group (no hidden rule; the acquisition
> is an import chosen by uncovered terms). F1 satisfies the probes group and fails the instances
> group (one instance; the domain is exhausted by the revision). The families that are not
> served satisfy neither. ∎
>
> **The general form of the obstruction.** The exhaustion argument is not a property of the lamp
> world; it is a property of every **finite** input domain. The hypothesis space is the set of
> all functions of the environment's inputs, so each observation of a distinct assignment
> eliminates exactly half of the candidates, and a model that has **settled** has therefore seen
> **the whole domain**. A finite environment therefore **cannot** supply an observation that is
> both independent of the settled model and available. The way out is the one the prior
> milestone named and did not take: an environment whose input domain is **larger than the
> journey's consumption** (NEXT-JOURNEY §5, options (a) and (b)) — which is a **change to an
> existing environment**, and therefore the owner's decision, not this wave's.

## 4. The research assignment

**The assignment is to F2 — the corpus family — and it is to give that family the ONE property
it does not have: a probe that discriminates, and an authorization that is enforced on the
served path.** No new simulator is built, no environment is created, and the family, its
corpora, its cases, its splits and its arms are **the existing ones**.

**The assignment in one sentence:** *in the corpus family, make the system's choice of evidence
a discriminating choice, make the four acquisition refusals enforceable on the served route, and
record the whole journey durably in the order it happened — then measure it on the existing
independently authored cases, with the existing arms, under the existing split.*

### 4.1 The three parts of the assignment

| # | the part | the concrete change | where it goes |
|---|---|---|---|
| **A1** | the **discriminating acquisition** | the acquisition request must name **which surviving hypotheses the offered evidence would separate**, and the selection among candidate requests must prefer the one that separates the most — the same shape the micro-world already uses (`MicroWorldSession.rationaleFor`, `:611-632`) | `io.matrix.cognitive.report.ReportProcedureMethod.java:311` (where the request is built) and `io.matrix.knowledge.EvidenceAcquisition.forUncoveredTerms` (`:293-306`) |
| **A2** | the **enforced offer** | the served journey must evaluate `EvidenceAcquisition.offer(request, channel, offered, view)` and act on its disposition: `FULFILLED` proceeds, `REFUSED_UNAUTHORIZED` / `REFUSED_STALE` / `REFUSED_CONFLICTING` / `REFUSED_UNVERIFIED` stop the fulfilment and say why | `io.matrix.knowledge.EvidenceAcquisition.java:92` — **the offer has NO production caller**; the request is built and served (`ReportProcedureMethod.java:311`, `ArtifactReportResource.java:686-691`, `:710-721`) but **never evaluated** |
| **A3** | the **durable journey record** | the acquisition's request, its rationale, the prior prediction and its disagreement, the authorization decision, the execution, the observation, the discrepancy and the revision must be recorded in that order, and the order must survive a restart | the record types this wave added: `io.matrix.cognitive.ActiveDiscovery.Proposal`, `.Authorization`, `.Authority`, `.Execution`, `.Revision`, and the five tables in `CognitiveStore` (`cognitive_probe_proposal`, `cognitive_probe_authorization`, `cognitive_probe_authority`, `cognitive_probe_execution`, `cognitive_probe_revision`) |

### 4.2 What A2 changes in the product's behaviour, and why it is the *exact* missing integration

Today the journey **asks** for evidence and **reports** the request; nothing ever decides whether
the evidence that arrived may be counted against it. The four refusals
(`EvidenceAcquisition.REFUSED_UNAUTHORIZED`, `REFUSED_STALE`, `REFUSED_CONFLICTING`,
`REFUSED_UNVERIFIED`) are **dead code on the served path**: they are exercised by tests only.
A2 is therefore not a new mechanism — it is the **existing** decision function being called by
the **existing** route, and the four refusal reasons it already names become enforceable.

## 5. The executable acceptance specification

**This is what the next wave must satisfy. Every item is checkable by a command.**

### 5.1 The fixtures — concrete and existing

| the fixture | the path | what it is |
|---|---|---|
| the three corpora and their locked structures | `matrix-core/src/test/resources/crj01-answer/hpx/`, `.../aqc/`, `.../rsg/` — each with `structure.json` | the source documents and the structure each corpus asserts |
| the independently authored cases | `docs-v2/engineering/evidence/crj01-closure/case-authors/Q1.json` … `Q4.json`, `T1.json`, `T2.json` | the cases and their authorship attestations |
| the derived grid rows | `docs-v2/engineering/evidence/crj01-closure/CRJ-01-CLOSURE-GRID-ROWS.json` | the measured cells |
| the dev split | `docs-v2/engineering/CRJ-01-CLOSURE-DEV-CASES.json` | the instances the wave may develop against |
| the sealed split | the sealed manifest — **not** in the repository, and not to be created by the implementer | the instances the implementer may not read |

**The four disjoint sets** (requirement 3) are taken from the existing split, **not** invented:
the **learning** set is the dev split; the **revision** set is the arm-C promotion's own
validation cases; the **evaluation** set is the sealed split; and the **validation** set is the
promotion's hold-out — which, in this family, is the set the model was **not** built from
(`CognitiveKernel.independentValidationCandidates`, `:1536-1553`).

### 5.2 The acceptance criteria

| # | the criterion | the measure and its denominator | the falsifier |
|---|---|---|---|
| **AC1** | the served journey **evaluates** the offer | the fraction of served journeys whose fulfilment carries a recorded disposition — denominator: **every** journey in the run | a journey with a request and no disposition |
| **AC2** | the four refusals **stop** the fulfilment | the number of offered fulfilments refused, by reason — denominator: **every** offer made | a refusal that did not stop anything |
| **AC3** | the acquisition is **discriminating** | the number of surviving hypotheses the chosen evidence would separate, against the number a term-only choice would — denominator: **every** acquisition in the run | the two numbers being equal, i.e. the criterion changed nothing |
| **AC4** | the journey's **order** is provable | the durable positions of the request, the decision, the execution and the observation, read from the store **after a restart** — denominator: **one** episode | the positions not increasing |
| **AC5** | the **arms** are measured as they were | the exact McNemar on the case-level discordant pairs, in integer arithmetic, `UNDEFINED (0 discordant pairs)` when the denominator is zero; the coverage gate at **50 %** of the cells under `ORACLE_ACTIVE_VALID`; the cost boundary at **3×** arm A's median | any of the three gates failing ⇒ **NOT EXERCISED**, whatever the numbers |
| **AC6** | the **replay** is excluded | the exact-repeat arm's score on the distinct tasks — denominator: **every** distinct task | the arm C win being carried by exact repeats |
| **AC7** | the **evidence is immutable** | the SHA-256 of every retained artefact, before and after an ordinary re-run — denominator: **every** artefact | one artefact's bytes changing |

**AC5 is the prior milestone's own contract** and is not re-derived here: it is fixed at
`docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` §9.4 (coverage), §9.5 (the
paired test) and §9.5's cost boundary.

### 5.3 The tests the next wave must write

| the test | what it proves | the RED reproduction |
|---|---|---|
| `io.matrix.crj.acquisition.AcquisitionOfferServedTest` | AC1, AC2 — the four refusals stop the fulfilment **on the served route** | the same class with the offer evaluation switched off; the retained RED XML is that run |
| `io.matrix.crj.acquisition.AcquisitionDiscriminationTest` | AC3 — the criterion changes the choice, measured against the term-only baseline | the same class with the criterion switched off |
| `io.matrix.crj.acquisition.AcquisitionJourneyOrderTest` | AC4 — the durable order, read after a restart | the same class with the records written at the end of the cycle instead of at the moment they happen |
| `io.matrix.crj.acquisition.AcquisitionArmsMeasurementTest` | AC5, AC6 — the arms, the paired test, the coverage gate, the cost boundary and the replay exclusion | the prior milestone's RED reproduction, reused as it stands |

**No new corpus, no new case set and no new split** is created: the fixtures of §5.1 are the
ones the prior milestone locked, and the implementer does not author a case.

## 6. The owner's decision

**The assignment of §4 cannot be executed on its own.** Two decisions are the owner's, and
neither is taken here.

### 6.1 The decision the assignment depends on: the sealed evaluation

The corpus family's comparative test lives in the **sealed** split, and the prior milestone's
retained verdict on isolation is **reused as it stands**: the **sealed evaluation was NOT
EXECUTED** and **no new isolation probe is run** by this wave or by the next one
(`CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` §2, the "sealed evaluation" row). The prior
milestone's own superiority hypothesis was **REFUTED** by its own falsifier (the exact McNemar
gives **p = 1.0**), and **no advantage is claimed**.

> **The owner is asked:** whether the next wave in the corpus family is to be run **against the
> sealed split** — which needs the owner's isolation decision — or **against a fresh, separately
> frozen dev split**, which would be a *new* sealed set and therefore a protocol decision the
> prior milestone's COG-01 row still lists as open (five owner decisions D1–D5).

### 6.2 The decision the counterexample leaves open: the exhausted domain

F1 cannot supply an independent post-revision observation, and the exhaustion argument is
general to every finite domain (§3). The ways out are:

| option | what it is | what it costs | who decides |
|---|---|---|---|
| **A — the corpus family** | the assignment of §4: extend the existing family, which already has independent instances and the controls | the sealed-isolation decision of §6.1; and the comparative claim is a **fresh** one, not the prior milestone's refuted one | **the owner** |
| **B — a larger domain in the existing lamp world** | the smallest change that makes the domain exceed the journey's consumption, so that an independent post-revision evaluation **exists** | it changes an existing environment and therefore every retained artefact that depends on it (`LampHeldOutSplitTest`, `LampTruthOracle`, `DomainExhaustionTest`, the closure manifest) | **the owner** — and it is **named here, not made** |
| **C — a new environment** | a world with a hidden rule and an enumerable or continuous input domain | a new simulator, which this wave and the assignment both forbid | out of scope; it would need an RFC |

**The recommendation.** **Option A**, for one reason that is not a preference: it is the only
option that needs **no new simulator and no change to any existing environment**, and it is the
only one in which the independently authored cases already exist. Option B is a smaller change
to the code and a larger change to the evidence base, and it must not be taken as a side effect
of a research wave.

## 7. What this document does NOT do

- It does **not** author a case, a corpus, a split or an oracle.
- It does **not** build a simulator, an environment or a store.
- It does **not** re-probe the sealed set, and it does **not** re-decide the prior milestone's
  refuted hypothesis.
- It does **not** change any served default: the acquisition's refusal to be evaluated is a
  **gap**, and closing it is the assignment, not a fait accompli.
