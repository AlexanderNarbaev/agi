# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the design of the next experiment

**Status:** **DESIGNED — NOT EXECUTED.** Every number in this document is a **PLANNED**
target, not a measurement. Nothing here has been run; the worlds do not exist yet. This
document specifies the experiment that follows the WORLD-MODEL-REVISION wave, and it is written
**against that wave's own negative result**.

**Owner requirement P6.** The experiment involves **MULTIPLE independently specified worlds
with DIFFERENT rules** — not one world. The **minimum is two**, each authored by its **own**
blind author, each with its **own rule pair**, each with a **persistent** controlled change,
each carrying **matched arms**, **changed and unchanged controls**, and **held-out
outcomes**. The **counts are taken at the independent-world level**: the unit of analysis is
the **world**, never the episode.

**Predecessor:** `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md` (the report) and
`docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md`'s preregistration
(`CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md`).
**Baseline for the experiment:** the tree as it stands after the WORLD-MODEL-REVISION wave.
**Date:** 2026-11-30. **Status:** PROPOSED — it becomes a contract when the owner accepts it and
an independent reviewer freezes its worlds.

---

## 1. Why this experiment, and what the previous wave's negative forces

The WORLD-MODEL-REVISION wave established a durable, versioned world model and measured it.
Two of its results shape what comes next.

**First — the reserved evaluation could not score.** On the micro-world the domain has four
assignments; reserving one leaves three to learn from; after the three, **two** candidates
survive in every family and they **disagree** about the reserved one. The system's answer was
an **abstention in 9 of 9**, and the surviving majority would have been **wrong in 9 of 9**.
The mechanism worked; the **world** could not carry the question.

**Second — a wrong prior was not distinguished from a right one.** The three misspecified
families ended in **exactly the same** observable state as the six well-specified ones: two
survivors, `INSUFFICIENT`, an abstention. The mechanism detects **exhaustion**; it does not
detect **misspecification**. The reason is structural: on that world the two are the same
fact, because the one assignment that could have separated them is the one the learner was
not allowed to ask about.

**So each world must satisfy two conditions, and both are design requirements, not
accidents:**

- **(C-1) the domain must be LARGER than the family's discrimination**, so that a wrong prior
  exhausts while a right one does not;
- **(C-2) the world must be able to CHANGE ITS RULE**, for real, so that a model built
  against the old rule has to be **revised** rather than merely narrowed.

The existing micro-world satisfies **neither**: its domain is exactly the size of its
discrimination, and its rule is fixed (`LampEnvironment`'s private rule).

**And, because P6 requires more than one world, a third condition follows:**

- **(C-3) the worlds must not share a rule SHAPE.** A result measured on one rule shape is a
  fact about that shape. Two worlds with **different** shapes turn the result into a fact
  about the **mechanism**.

---

## 2. The worlds — MULTIPLE, independently authored, and specified BEFORE they are built

### 2.1 The requirement on each world

**PLANNED: two worlds at the minimum.** Each world must be:

1. **LARGER than the discrimination** — at least **three** variables or at least **eight**
   assignments, so that a restricted family can be exhausted while the true rule is still
   admissible;
2. **DYNAMIC** — its rule must be able to change, at a moment the system is told about (a
   rule change is a **fact about the world**, not a contradiction and not a fault);
3. **OBSERVABLE** — the learner must be able to distinguish "the world changed" from "the
   instrument lied" and from "my model was wrong";
4. **carrying a RULE PAIR** — a **first rule** the world obeys before the change and a
   **second rule** it obeys after it, and the two must be **distinguishable by the learner
   from the observations alone**;
5. **holding a HELD-OUT assignment** — at least one assignment that the journey never
   observes and that the outcome is scored on.

### 2.2 The rule-pair shapes — and why the two worlds must differ

The **shapes** are a requirement of the experiment; the **concrete rules** are the world's
author's to choose, blind, and they are not known now. The design constrains the shapes so
that a result cannot be an artefact of one of them:

| world | the first rule's shape | the second rule's shape | what the change is |
|---|---|---|---|
| **W1** | a **conjunction** — the outcome is TRUE only at one corner | the **same shape, re-targeted** at a different corner | a **re-targeting**: the shape survives, the corner moves |
| **W2** | a **parity** — the outcome is the parity of the inputs | a **disjunction** — the outcome is TRUE whenever at least one input is ON | a **shape change**: the rule is not a re-targeting of the first |

**Why the shapes must differ.** If both worlds used the same shape, a result would be a fact
about that shape. With a re-targeting in one world and a shape change in the other, a result
that appears in **both** is a fact about the mechanism's ability to revise, and a result that
appears in only one is a fact about the shape — and the experiment can say which.

### 2.3 The independence requirement — now PER WORLD

**Each world has its own author, and that author is blind to the candidate families and to
the oracle.** The families are authored by a further author who does **not** see any world.
**No author reads another author's artefact**, and the crossover is checked by the same
protocol the WORLD-MODEL-REVISION wave used: the forbidden list is written into each artefact
and the author states what it read.

**Why this matters more with several worlds.** With one world, a single author who had seen
the families could shape the world around them. With **two or more independently authored
worlds**, a family's advantage would have to hold across **authored by different people**,
which is the only way the family can be claimed to be a family and not a fit.

### 2.4 What the worlds are allowed to be

Each must stay inside the micro-world's own shape: a small deterministic environment with
named inputs, an outcome, and a probe. **No physical domain extension**, no simulator, no
network authority, no new endpoint. Each is a **new implementation of an existing interface**
(`MicroWorldEnvironment`), in the test tree, with its own fixture.

---

## 3. The controlled rule change — persistent, and what "real" means here

**A rule change is NOT the existing fault injector.** `LampEnvironment.adversarialProbe`
answers inconsistently with the world's behaviour **once**; the session holds such an
observation as a **conflict** and the model does not move. That is a *contradiction*, and the
WORLD-MODEL-REVISION wave measured it as one (control C7).

A **rule change** is different in three ways, and the experiment must keep all three:

| the property | a contradiction (the existing injector) | a rule change (what this experiment needs) |
|---|---|---|
| the world's **rule** | unchanged; the answer departs from it | **changes**, and stays changed |
| the observation's **disposition** | `UNRESOLVED` — held, the model does not move | **admissible** — the world now behaves differently, and the observation is evidence about the new rule |
| the model's **correct response** | hold the conflict and investigate | **revise the model**: the old rule no longer explains the world, and a new rule does |

**The change is PERSISTENT.** This is the property that separates it from the fault injector
most sharply: after the declared instant the world obeys the **second** rule **for the rest
of the run**, and the learner keeps probing assignments that the first rule would have
answered differently. A learner that had merely cached one contradictory answer would be
wrong on **every** subsequent assignment, and the experiment measures exactly that.

**The controlled part.** The change happens at a **declared instant**, on a **declared
assignment**, and it is **announced** to the learner through the world's own state — not
through a special channel, not through a flag the test sets. The learner must be able to
tell a change from a contradiction **by the observation alone**, because that is the
epistemic situation the whole wave is about.

**The falsifiable form.** The system's answer before the change and after the change must
**differ**, and the difference must be attributable to the change. If the system produces the
same answer after the change, the mechanism has **not** revised and the experiment is red.

---

## 4. The arms — matched WITHIN each world, with changed and unchanged controls

### 4.1 The matched arms

**Every world carries its own matched arm set.** The arms are matched **within** a world —
same world, same rule pair, same change instant, same assignments, same seed — and they are
**not** matched across worlds, because the worlds have different rules and different domains.

| arm | what it has | what it isolates |
|---|---|---|
| **A** | the mechanism **in force**: the durable versioned model, the revision on a rule change | the **capability** |
| **B** | the mechanism **in force** but the world **not** announced — the learner sees only the observations | the **necessity of the announcement**: can the learner notice a change by itself? |
| **C** | the mechanism **off** (`CRJ01_WMR_RED=true`), the same world, the same change | the **necessity of the mechanism**: is the durable revision doing any work? |

**Arm C is the control that makes the wave meaningful.** It is the same shape as the
ACTIVE-DISCOVERY wave's arm E, and it is the arm that can go red.

### 4.2 The changed and unchanged controls

**Within each world**, the experiment runs **two conditions** and the arms are matched
**across** them:

| condition | what the world does | what it isolates |
|---|---|---|
| **CHANGED** | the world's rule changes at the declared instant and **persists** | the mechanism's response to a rule change |
| **UNCHANGED** | the world's rule **never** changes, and the journey has the **same length**, the **same assignments** and the **same number of probes** | the effect of **the journey itself** — the extra observations, the extra probes, the elapsed effort |

**Why the unchanged control is not optional.** Without it, any difference between "before the
change" and "after the change" could be explained by the learner having **seen more of the
world** rather than by the rule having **changed**. The unchanged control holds the journey
fixed and changes only the rule, so the difference is attributable to the **rule** and to
nothing else. A result that appears in the changed condition and **not** in the unchanged one
is a result about the **change**; a result that appears in **both** is a result about the
**journey**, and the report must say so.

### 4.3 The held-out outcomes

**Each world holds out at least one assignment**, chosen by the world's own author from the
**domain** and not from the truth. The journey never observes it; the outcome is scored on
it, **after** the change, against the **second** rule — the rule that was in force at that
moment.

**A held-out assignment that is reserved before the change is retired, not reused.** The
assignment was reserved against the **first** rule; after the change it is a different
question, and answering it would not be the same measurement.

**The held-out outcome is scored independently** — against the world's own oracle, which is a
test-tree instrument and is not visible to the learner — and a disagreement is an
**abstention**, never an assertion.

### 4.4 The counts — at the INDEPENDENT-WORLD level

**The unit of analysis is the world.** Every headline count is a count **of worlds**, and the
denominator is the number of independently authored worlds — **two at the minimum**.

- The primary claim is of the form *"in **k of n** worlds, …"*, where `n` is the number of
  independently authored worlds.
- Each world contributes **one** matched verdict per hypothesis. A world is not counted
  twice because it ran three arms, and a world that ran more episodes does not weigh more.
- **Pooled per-episode counts are secondary.** They may be reported, and they must be
  reported **with the world as the unit beside them**, so that a reader cannot mistake an
  episode count for an independent observation. With `n = 2` the design is **not** powered
  for a significance test, and the experiment does **not** compute one: it is a
  **necessity** measurement with an explicit `n`.

### 4.5 The preregistered hypotheses

They are declared here, before any world is commissioned, so that the experiment's contract
exists before its instrument. Each is stated **per world**, and each is counted **in worlds**:

| id | the hypothesis | the falsifier — the check that can go red | the mechanism by which it goes red |
|---|---|---|---|
| `H-DWA-1` | on arm A the model's answer **changes** at the rule change and the durable chain records a revision whose reason **names the change**; on arm C the model does **not** move | arm A's answer does **not** change, **or** arm C's answer **does** change — either one makes the mechanism's contribution empty | arm A's chain has no revision at the change, or the revision's reason does not name the change; arm C's chain grows where A's does not |
| `H-DWA-2` | the learner distinguishes a **rule change** from a **contradiction**: on a change the model **revises**, on a contradiction it **holds** | the learner revises on a contradiction, **or** holds on a change | the durable record shows a revision where the disposition was `UNRESOLVED`, or no revision where the disposition was admissible |
| `H-DWA-3` | the revision happens in **both** worlds, and the answer on the **held-out** assignment after the change agrees with the **second** rule | the revision happens in **one** world only, **or** the held-out answer disagrees with the second rule in a world where the revision happened | a world's chain carries no revision at its change, or its held-out answer is wrong where the revision happened |

**`H-DWA-3` is the hypothesis that only several worlds can carry.** A single world could
satisfy `H-DWA-1` and `H-DWA-2` by accident of its shape; `H-DWA-3` requires the result to
appear **in every independently authored world**, across **two different rule shapes**.

---

## 5. What the experiment does NOT claim

- **No superiority.** The arms are a **necessity** comparison, not a performance ranking.
- **No generality beyond the worlds measured.** With `n = 2` worlds the result is a fact
  about **two** worlds of **two** shapes. It is **not** a claim about "worlds" as a class, and
  it is **not** a statistical generalisation. **More worlds make it stronger; two make it a
  measurement.**
- **No sealed evaluation.** If a held-out assignment is used, it is reserved **before** the
  experiments and is DEV evidence, exactly as in the previous wave.
- **No significance test.** With `n = 2` worlds there is no meaningful test of a proportion.
  The design reports **counts of worlds** and does **not** compute a p-value.
- **No claim that the world is exhaustive.** The worlds are commissioned to satisfy the
  requirements of §2.1 and the shape requirements of §2.2; they are **not** a sample of
  "all possible worlds", and nothing here says they are.
- **No claim about the learning-episode route.** The bypass stays out of scope.

### 5.1 PLANNED versus EXECUTED

**Everything in this document is PLANNED.** The table below is the **plan**, and it is what
the experiment's contract will be measured against. **No cell in it has been measured.**

| what | the planned value | the status |
|---|---|---|
| independently authored worlds | **2** (the minimum P6 allows) | **PLANNED — none authored** |
| worlds with different rule shapes | **2 of 2** (a re-targeting and a shape change) | **PLANNED** |
| rule pairs | **one per world**, each with a first and a second rule | **PLANNED** |
| persistent controlled changes | **one per world**, at a declared instant, persisting to the end of the run | **PLANNED** |
| conditions per world | **2** — CHANGED and UNCHANGED | **PLANNED** |
| matched arms per condition | **3** — A, B and C | **PLANNED** |
| held-out assignments | **at least one per world**, retired and re-reserved at the change | **PLANNED** |
| the unit of analysis | the **world** | **PLANNED** |
| the headline count | *"in **k of n** worlds"*, `n ≥ 2` | **PLANNED** |
| the executed counts | — | **NONE — the experiment has not been run** |

**When the experiment runs, the report will carry the executed counts in a separate table
from this one, and will say which of the planned values the run actually delivered.** A plan
that is reported as a result is the exact failure this table exists to prevent.

---

## 6. The acceptance criteria

1. **At least two** worlds, each **independently authored** by its **own** blind author, are
   **specified and frozen by SHA-256 before the mechanism is extended**, and the authors'
   blindness is documented in every artefact.
2. The two worlds have **different rule shapes** (§2.2) and each carries a **rule pair** and a
   **persistent** controlled change.
3. The families are **independently commissioned** against the worlds, and at least one is
   **misspecified** — which the larger domains make possible, and which the previous wave's
   four-assignment domain did not.
4. A **named gate** exists — `io.matrix.cognitive.DynamicWorldAdaptationServedTest` — and it
   exercises the **served route** for **every** world.
5. The gate has a **RED reproduction**: with the mechanism off, arm A's assertions go red.
6. **Every world** carries the **matched arms** in **both** the CHANGED and the UNCHANGED
   condition, and the held-out outcome is scored **after** the change against the **second**
   rule.
7. **H-DWA-1**, **H-DWA-2** and **H-DWA-3** each have a recorded verdict **in worlds**, and a
   falsified one is **retained**.
8. The report separates the **PLANNED** values from the **EXECUTED** ones, and the executed
   table states the **number of worlds actually run**.
9. The **misspecification** question of the previous wave (§9.2 of its report) is **answered**
   — with a **number** — or is **falsified again** and the second falsification is recorded.

---

## 7. The open questions this design does NOT settle

These are stated so that the owner can settle them before the contract is frozen, and so that
the experiment is not silently weakened by a later decision.

| # | the question | why it matters | the default this document assumes |
|---|---|---|---|
| **Q-DWA-1** | is the change **announced** through the world's state, or must the learner **infer** it from the observations alone? | it is the difference between arm A and arm B, and between a rule change and a contradiction | the world announces it **in its own state**, and arm B measures what happens when the learner does **not** use that announcement |
| **Q-DWA-2** | may the learner's family be **re-expanded** after a change? | a rule change may need a rule that the family does not contain | **NO** — the family never expands, exactly as in the previous wave. A change that the family cannot represent is an **insufficiency**, not a licence to add candidates |
| **Q-DWA-3** | is the rule change a **second rule** (the world follows rule A, then rule B) or a **re-parameterised** one (the same shape, a different value)? | it decides whether the wave is about *revision* or about *re-learning* | the owner's call; the design supports both, and the experiment must declare which it uses **before** the run. The two worlds' shapes in §2.2 use **both** forms — one re-targeting and one shape change — so that the experiment is not about only one of them |
| **Q-DWA-4** | does the reserved evaluation survive a rule change? | the reserved assignment was reserved against the **old** rule | the default: **a second reserved assignment is reserved against the new rule**, and the first one is retired rather than reused |
| **Q-DWA-5** | how many worlds — the minimum P6's **two**, or more? | the headline count is *"in k of n worlds"*, and `n` is its denominator | the default: **two**, the minimum that satisfies P6 and the smallest that can be commissioned within the wave's discipline. **Three or more would strengthen the result** and cost one more blind authoring round each |
| **Q-DWA-6** | are the two worlds authored by **two different people**, or by one author in two **separate** rounds? | the blindness that the previous wave relied on is a property of the **separation**, not of the head-count | the default: **two different authors**, in separate rounds, each declaring what it read. A single author in two rounds is a weaker guarantee and must be declared as such |
