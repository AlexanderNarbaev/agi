# CRJ-01 / HYPOTHESIS-FORMATION — the Stage 1 adjudication decision

**Status:** RESEARCH

**Date:** 2026-11-30 (Europe/Moscow) · **Baseline:** `d6dab720771b82977aaf7539ce2ab22c6c5c5ef9`

The experiment stopped at the Stage 1 evidentiary boundary. The gate for Stage 2 stayed closed.

## 1. WHAT THE SERVED GATE MEASURED

`io.matrix.cognitive.HypothesisFormationServedTest` ran seven passing tests with the opt-in
RED assertion skipped. With `CRJ01_HF_RED=true`, seven tests passed and the unsafe-certification
assertion failed as intended. The gate calls the JAX-RS observe resource in process and
exercises `CognitiveService` and `CognitiveKernel`.

The matched pair uses the same excluded family. The true rule is outside it in `hf-w1` and
is its one-hot member at position 3 in the control, where a persistent channel fault reports
true at position 5. Each world produced the same five authorized probe answers, four
canonical cases, one held contradiction and no verified family verdict. Both histories
leave zero candidates consistent with the raw answers. The held case remains `UNRESOLVED`
in both. The retained rows preserve the separate occurrence and episode identifiers.

With the included family, the clean control retained the true rule. The separate
included-family fault control applied a wrong answer where the model was split and
eliminated the true rule without a discrepancy. The additional request in that control
probed a different assignment than in the matched pair.

## 2. THE FOUR THINGS THE MEASUREMENT ESTABLISHES

1. **A repetition from the same correlated channel cannot certify evidence.** The world was
   asked again in both matched arms. Each repeat added an occurrence of an existing canonical
   case. The sources and answers of the repeat do not establish independent evidence.
2. **A held row does not become admissible by being durable.** The wrong prior's contradiction
   is durable and still `UNRESOLVED` at the end of the run, and it does **not** constrain the model.
   The served route *writes* the case's initial disposition and it *does* adjudicate the
   contradiction in the adaptation ledger — but it never **RESOLVES** it: every adjudication
   in the workspace has the disposition `ELIGIBLE` or `UNRESOLVED`, and **no review ever
   accepts or rejects**. (The workbench wrapper CAN call the store's adjudication writer,
   but **no served caller** calls the wrapper, so nothing on the served route can decide a
   held case.)
3. **The joint admissibility of the family is not a certificate either** — and it is a
   **harness-side** computation over the durable cases (the same rule the independent P0 gate
   implements), not a capability the served route has. It is empty for the
   wrong prior — the fact the wave needs — but it is **non-empty for the faulted arm, whose
   model is wrong**. The computation uses the learner's own **prior** as its reference, and the
   prior is exactly the thing under question. It therefore certifies nothing on its own.
4. **The baseline's reachability differs, and neither arm reaches a verdict.** The wrong prior
   raises a `PREDICTION_DISCREPANCY`; the correlated fault raises **nothing at all**, because the
   prediction at the corrupted corner was SPLIT and the wrong answer was applied. The baseline
   does not establish a change in any arm.

The opt-in RED test expects a family verdict while the held case is unresolved. It fails
because the served route did not certify the family on that history.

## 3. THE MINIMAL SPECIFIC ADJUDICATION DECISION THAT IS NEEDED

Which already-trusted authority, if any, may issue an `ACCEPTED` or `REJECTED` decision
based on evidence independent of the observing channel, bound to the specific occurrence,
environment, epoch, and model revision?

`KnowledgeWorkbench.adjudicateObservation` wraps the store's decision writer. The observed
served route records the initial case standing and has no caller for that review operation.
The existing decision contract carries the case, reviewer, request and model revision
references. A future served policy must verify the authorized reviewer and bind the decision
to the occurrence and context before the witness can be admitted. Another probe from the same
channel leaves the ambiguity in the matched pair intact.

## 4. WHY THE MILESTONE STOPS HERE

Stage 1 remains **UNRESOLVED**. Identical authorized histories support both an unchanged world
with a wrong prior and a world inside the original family with a persistent channel fault.
The current route supplied no trusted decision that separates them.

Stage 2 stayed gated. No hypothesis generation, successor promotion or post-restart scoring
was executed. If an independent authority is established, re-run the matched pair under the
same observation budgets. Verified family incompatibility should be reachable for the wrong
prior once the witness is accepted. Certifying the correct family as incompatible in the
faulted arm falsifies the adjudication policy.
