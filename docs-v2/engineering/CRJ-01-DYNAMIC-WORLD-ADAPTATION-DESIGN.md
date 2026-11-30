# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the design of the next experiment

**Status:** **DESIGNED — not executed.** This document specifies the experiment that follows
the WORLD-MODEL-REVISION wave. It is written **against the wave's own negative result**, and
it is deliberately small: one mechanism, one controlled change, one falsifier.

**Predecessor:** `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md` (the report) and
`docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md` (the contract).
**Baseline for the experiment:** the tree as it stands after the WORLD-MODEL-REVISION wave.
**Date:** 2026-11-30. **Status:** PROPOSED — it becomes a contract when the owner accepts it
and an independent reviewer freezes its worlds.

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
detect **misspecification**. The reason is structural: on this world the two are the same
fact, because the one assignment that could have separated them is the one the learner was
not allowed to ask about.

**So the next world must satisfy two conditions, and both are design requirements, not
accidents:**

- **(C-1) the domain must be LARGER than the family's discrimination**, so that a wrong prior
  exhausts while a right one does not;
- **(C-2) the world must be able to CHANGE ITS RULE**, for real, so that a model built
  against the old rule has to be **revised** rather than merely narrowed.

The existing micro-world satisfies **neither**: its domain is exactly the size of its
discrimination, and its rule is fixed (`LampEnvironment`'s private rule).

---

## 2. The world — independently specified, and specified BEFORE it is built

### 2.1 The requirement on the world

The world must be:

1. **LARGER than the discrimination** — at least **three** variables or at least **eight**
   assignments, so that a restricted family can be exhausted while the true rule is still
   admissible;
2. **DYNAMIC** — its rule must be able to change, at a moment the system is told about (a
   rule change is a **fact about the world**, not a contradiction and not a fault);
3. **OBSERVABLE** — the learner must be able to distinguish "the world changed" from "the
   instrument lied" and from "my model was wrong".

### 2.2 The independence requirement

The world — its rule, its change point and its transition — must be specified by an author
who does **not** see the candidate families and does **not** see the oracle. The families are
authored by a second author who does **not** see the world. **The two authors never read
each other's artefact**, and the crossover is checked by the same protocol the
WORLD-MODEL-REVISION wave used: the forbidden list is written into each artefact and the
author states what it read.

**Why the two must be separate.** In the WORLD-MODEL-REVISION wave the author of the
families never saw the rule, and the families were therefore genuinely blind. But the world
was **already there**, and its domain was too small to carry the question. A new world is
therefore a **commissioned artefact**, and the blindness is the only way its properties are
not tuned to the families.

### 2.3 What the world is allowed to be

It must stay inside the micro-world's own shape: a small deterministic environment with
named inputs, an outcome, and a probe. **No physical domain extension**, no simulator, no
network authority, no new endpoint. It is a **new implementation of an existing interface**
(`MicroWorldEnvironment`), in the test tree, with its own fixture.

---

## 3. The controlled rule change — what "real" means here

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

**The controlled part.** The change happens at a **declared instant**, on a **declared
assignment**, and it is **announced** to the learner through the world's own state — not
through a special channel, not through a flag the test sets. The learner must be able to
tell a change from a contradiction **by the observation alone**, because that is the
epistemic situation the whole wave is about.

**The falsifiable form.** The system's answer before the change and after the change must
**differ**, and the difference must be attributable to the change. If the system produces the
same answer after the change, the mechanism has **not** revised and the experiment is red.

---

## 4. The arms — and what each one isolates

There are **three** arms, and each isolates one thing. The comparison is **within** the
served route, on matched instances, with the declared seed.

| arm | what it has | what it isolates |
|---|---|---|
| **A** | the mechanism **in force**: the durable versioned model, the revision on a rule change | the **capability** |
| **B** | the mechanism **in force** but the world **not** announced — the learner sees only the observations | the **necessity of the announcement**: can the learner notice a change by itself? |
| **C** | the mechanism **off** (`CRJ01_WMR_RED=true`), the same world, the same change | the **necessity of the mechanism**: is the durable revision doing any work? |

**Arm C is the control that makes the wave meaningful.** It is the same shape as the
ACTIVE-DISCOVERY wave's arm E, and it is the arm that can go red.

**The preregistered hypotheses.** They are declared here, before the world is commissioned, so
that the experiment's contract exists before its instrument:

| id | the hypothesis | the falsifier — the check that can go red | the mechanism by which it goes red |
|---|---|---|---|
| `H-DWA-1` | on arm A the model's answer **changes** at the rule change and the durable chain records a revision whose reason **names the change**; on arm C the model does **not** move | arm A's answer does **not** change, **or** arm C's answer **does** change — either one makes the mechanism's contribution empty | arm A's chain has no revision at the change, or the revision's reason does not name the change; arm C's chain grows where A's does not |
| `H-DWA-2` | the learner distinguishes a **rule change** from a **contradiction**: on a change the model **revises**, on a contradiction it **holds** | the learner revises on a contradiction, **or** holds on a change | the durable record shows a revision where the disposition was `UNRESOLVED`, or no revision where the disposition was admissible |

---

## 5. What the experiment does NOT claim

- **No superiority.** The arms are a **necessity** comparison, not a performance ranking.
- **No generality.** The world is one, specified for this experiment.
- **No sealed evaluation.** If a reserved assignment is used, it is reserved **before** the
  experiments and is DEV evidence, exactly as in the previous wave.
- **No claim about the learning-episode route.** The bypass stays out of scope.

---

## 6. The acceptance criteria

1. The world, its oracle and its change point are **specified and frozen by SHA-256 before
   the mechanism is extended**, and the two authors' blindness is documented in both
   artefacts.
2. The families are **independently commissioned** against the new world, and at least one is
   **misspecified** — which the new world's size makes possible, and which the previous
   world's size did not.
3. A **named gate** exists — `io.matrix.cognitive.DynamicWorldAdaptationServedTest` — and it
   exercises the **served route**.
4. The gate has a **RED reproduction**: with the mechanism off, arm A's assertions go red.
5. **H-DWA-1** and **H-DWA-2** each have a recorded verdict, and a falsified one is
   **retained**.
6. The **misspecification** question of the previous wave (§9.2) is **answered** — with a
   **number** — or is **falsified again** and the second falsification is recorded.

---

## 7. The open questions this design does NOT settle

These are stated so that the owner can settle them before the contract is frozen, and so that
the experiment is not silently weakened by a later decision.

| # | the question | why it matters | the default this document assumes |
|---|---|---|---|
| **Q-DWA-1** | is the change **announced** through the world's state, or must the learner **infer** it from the observations alone? | it is the difference between arm A and arm B, and between a rule change and a contradiction | the world announces it **in its own state**, and arm B measures what happens when the learner does **not** use that announcement |
| **Q-DWA-2** | may the learner's family be **re-expanded** after a change? | a rule change may need a rule that the family does not contain | **NO** — the family never expands, exactly as in the previous wave. A change that the family cannot represent is an **insufficiency**, not a licence to add candidates |
| **Q-DWA-3** | is the rule change a **second rule** (the world follows rule A, then rule B) or a **re-parameterised** one (the same shape, a different value)? | it decides whether the wave is about *revision* or about *re-learning* | the owner's call; the design supports both, and the experiment must declare which it uses **before** the run |
| **Q-DWA-4** | does the reserved evaluation survive a rule change? | the reserved assignment was reserved against the **old** rule | the default: **a second reserved assignment is reserved against the new rule**, and the first one is retired rather than reused |
