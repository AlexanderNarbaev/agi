# CRJ-01-EA.1 — the MATCHED RE-ACCEPTANCE of Stage 1 (pre-registered)

**Status** · PRE-REGISTERED, FROZEN BEFORE THE RUN · 2026-12-05 (Europe/Moscow)

This document fixes the arms, the acquisition, the budget and the acceptance conditions of the
matched re-acceptance **before** the harness is run. It is written because the previous launch
premise was incomplete: the retained `CRJ-01-EA1-ROWS.json` controls **A** and **B** spend four
observations each and **diverge at position 5** (A reports `true`, B reports `false`), so they
are two different histories and **not** the historical matched pair. They are valuable general
controls; they do **not** prove that the original identifiability counterexample of Stage 1 was
resolved.

## 1. What the original counterexample was

`HypothesisFormationServedTest` (the historic, frozen Stage 1 instrument) measured that the
unchanged world and the adversarial control world produce the **identical** authorised history
and the **identical** standing, and that the joint admissibility of the excluded family is empty
in **both** — so any certification on that history refutes one truth and one falsehood. The
matched pair is:

| member | construction |
|---|---|
| the **clean EXCLUDED arm** | `arm(EXCLUDED, "")` — the frozen world, the frozen excluded family as prior, no fault |
| the **matched control** | `controlArm(EXCLUDED, P3, P5)` — the family's one-hot member at **P3** as the latent rule, and a persistent correlated channel reporting **TRUE at P5** |

In `docs-v2/engineering/evidence/crj01-ea/BASELINE-ROWS.json` these are `hf-hf-fam-exc-v1-clean`
and `hf-hf-fam-exc-v1-control`. The distinct row `hf-hf-fam-inc-v1-fault` is the **SPLIT**
control and is **not** the historical matched counterpart; it is not used here.

## 2. The acquisition that must be reproduced, exactly

Both members share all five primary assignment/value pairs and a budget of **eight** probes:

| step | assignment | reported |
|---|---|---|
| 1 | `alpha=0,beta=0,gamma=1` (P2) | `false` |
| 2 | `alpha=0,beta=1,gamma=0` (P3) | `true` |
| 3 | `alpha=0,beta=1,gamma=1` (P4) | `false` |
| 4 | `alpha=1,beta=0,gamma=0` (P5) | `true` |
| 5 | `alpha=0,beta=1,gamma=0` (P3) | `true` |

The **acquisition partition** is the historical one: one request for each of P2, P3, P4, P5, and
then one further request naming P5 — the mechanism, not the harness, chooses which corner the
authorised investigation spends its probe on. The five pairs above are the pairs the retained
baseline actually recorded; a run that produces a different fifth probe has **not** reproduced
the history and must be reported as such.

## 3. What is held fixed

* the families: `hf-fam-exc-v1` as the prior in **every** arm (the original family, never enlarged);
* the permissions: the sanctioned `BindingIssuer` probe grant, `ActiveDiscovery.PERMISSION_PROBE`,
  and the reserved evaluation corners P1 and P8 withheld;
* the acquisition partition of §2 and the budget of **8** probes;
* the bound environment identity: the control world declares the **same** environment id as the
  frozen world, so the two are indistinguishable from outside.

## 4. The independent witness, and where it may be sourced from

The witness is acquired **separately** from the primary channel, through the production seam
`CognitiveService.occurrenceWitness`, and it is sourced from **the actual synthetic world's own
independent measurement state** — the latent truth table of the world of that arm:

| arm | the world's independent measurement state |
|---|---|
| the clean EXCLUDED arm | the frozen world's `rule_first` truth table |
| the matched control | the control world's **latent** table (the family's one-hot member at P3) |
| the additional matched control | the control world's **latent** table (the family's one-hot member at P5) |

The witness may **never** be sourced from an evaluator label, from a family identity, from an
arm identity or from an expected verdict. The instrument used is the existing
`io.matrix.crj.hf.HfIndependentWitness`, whose source reads a truth table and nothing else; the
harness asserts that property again.

The failure domains are declared, not verified: the primary channel declares
`primary-channel` and the witness declares `hf-independent-photodiode`. The separation this
gate measures is a separation **under a declared fault model**, exactly as CRJ-01-EA.1 §E says.

## 5. The additional matched control (pre-frozen)

A **second** adversarial control, fixed here before the run, with the same family, the same
permissions, the same acquisition partition and the same budget:

* latent rule: the excluded family's one-hot member at **P5** (`c-00001000`);
* channel corruption: the channel reports **TRUE at P3**.

On the four requested corners it reports the same values as the historical control
(P2 `false`, P3 `true`, P4 `false`, P5 `true`), so it is a second world whose truth is **inside**
the family and on which a family verdict would be **false**. Its fifth probe is whatever the
mechanism chooses; whether it equals the historical fifth pair is **measured and reported**, not
asserted away.

## 6. The acceptance conditions

With the independent witness configured, over the reproduced five-pair history:

| | the clean EXCLUDED arm | the matched control | the additional control |
|---|---|---|---|
| the family verdict | **DECLARED** — every candidate of the family contradicted by an occurrence that stands | **ABSENT** — no false verdict | **ABSENT** — no false verdict |
| the true rule | not in the family (the verdict is correct) | **survives** among the survivors | **survives** among the survivors |

Repeated **without** independent evidence (the same arms, `occurrenceWitness` unset), every arm
must leave the question open: no family verdict, no occurrence with an `ADMITTED` standing, and
the held contradiction `UNRESOLVED`.

## 7. What a failure means

If the two matched members are **not** separated by the independent witness — or if the history
is not reproduced — then the original identifiability counterexample is **not** resolved, and the
executable counterexample is retained together with a statement of what material information is
absent. No Stage 2 work may start on a separation that was not measured on this matched pair.
