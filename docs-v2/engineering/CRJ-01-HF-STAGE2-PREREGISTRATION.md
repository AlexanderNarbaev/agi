# CRJ-01 / HYPOTHESIS-FORMATION — Stage 2: bounded hypothesis formation (PRE-REGISTERED)

**Status** · PRE-REGISTERED, FROZEN BEFORE ANY STAGE 2 EXECUTION · 2026-12-05 (Europe/Moscow)

This document fixes the mechanism under test, the arms, the evidence, the budgets, the validation
and evaluation partitions, the controls, the metrics and the acceptance conditions of Stage 2
**before** any Stage 2 run. It is written on merged `develop` `1585e85d` plus the local commit
`2aece1f8` that carries the matched re-acceptance of Stage 1.

## 1. The gate this milestone starts from

Stage 1 was re-accepted on the exact historical matched pair
(`docs-v2/engineering/CRJ-01-EA1-MATCHED-REACCEPTANCE-POLICY.md`,
`/commission/evidence/TERMINAL-matched-reacceptance.md`): over the identical five-pair history, the
independent witness separates the clean EXCLUDED arm (family verdict **DECLARED**) from the matched
control (verdict **ABSENT**), and without the witness both stay unresolved. That is the mechanism
this milestone is triggered by, and it is the mechanism this milestone must not weaken.

## 2. What is held fixed

* the frozen instrument: `hf-world-w1.json`, `hf-families-v1.json`, `hf-grammar-v1.json` — SHA-256
  unchanged, asserted by the harness again;
* the families: `hf-fam-inc-v1` (21 members) and `hf-fam-exc-v1` (8 members); **neither is enlarged
  by the mechanism** — the successor family is a NEW identifier and the original catalogue files are
  never written;
* the permissions: the sanctioned `BindingIssuer` probe grant, `ActiveDiscovery.PERMISSION_PROBE`,
  and the reserved evaluation corners **P1** and **P8** withheld;
* the budget of **8** probes per arm and the acquisition partition of §4;
* the witness provenance rule: the independent channel reads the world's own measurement state and
  never a family, an arm, an evaluator label or an expected verdict.

## 3. The mechanism under test

`io.matrix.cognitive.hypothesis.BoundedHypothesisConstructor` — a deterministic, evidence-driven
construction over the **declared** grammar (`LITERAL`, `CONJUNCTION` of `1..3` literals,
`DISJUNCTION` of `1..2` conjunctions, identifier `g-` + eight truth bits):

1. it refuses to run without an established `FAMILY_MISSPECIFICATION` verdict that states its reason;
2. it uses only observations whose disposition is `ACCEPTED` — every other observation is counted as
   refused and is not used;
3. it enumerates the literals and the conjunctions within the bounds, keeps a conjunction only when
   no admissible observation reports FALSE where the conjunction claims TRUE, composes the
   disjunctions of `1..2` admissible conjunctions, and keeps a form only when it is TRUE at every
   assignment the admissible evidence reports TRUE;
4. it deduplicates by **truth table** — the semantic rule the declared identifier convention states —
   and records **every** derivation, accepted, deduplicated and refused, with its reason;
5. it retains **all** consistent candidates, ordered by complexity then identifier, and measures
   novelty against the original family **by truth table**, not by identifier;
6. it reads no world, no oracle, no hidden rule, no fixture and no evaluation feedback.

**Declared restriction, stated before the run.** A conjunction whose literals cannot all hold at once
is recorded and refused as `TERM_UNSATISFIABLE`, so the constant-FALSE rule is not constructible. The
grammar's own text admits the empty disjunction as the constant-FALSE rule; this construction does
not produce it. The restriction is declared here so that a reader can recompute the candidate counts.

`io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation` — the promotion:

* it refuses when no candidate is supported (**abstains**, writes nothing);
* it refuses a stale predecessor and an exact replay (`ALREADY_PROMOTED`, writes nothing);
* it **replays** the durable admissible record over the successor space and refuses
  (`REPLAY_MISMATCH`) when the replay does not reproduce the promoted set — a promotion may not widen
  a model beyond what the record supports;
* it writes ONE successor version of the **same model id**, in the **same epoch** and environment,
  with `parentVersion` = the predecessor, plus the ledger events that say why it exists, in ONE
  transaction through the existing single writer `CognitiveStore.activateEpoch`;
* the state is **computed**, never assumed: one candidate is `ACTIVE`; several candidates that a
  permitted probe can still narrow are `ACTIVE`; several that none can narrow are `INSUFFICIENT`
  (`EXHAUSTED`, or `CONFLICTED` when a contradiction is open).

Keeping the model id, the epoch and the parent link is what keeps the earlier admitted occurrences
applicable: `ModelRevisionLineage` is a chain of replacements **within one model id**, so a successor
that renamed the model would orphan the very evidence the promotion rests on.

## 4. The evidence, identical in every arm

| step | assignment | band | who chooses |
|---|---|---|---|
| 1 | P2 `alpha=0,beta=0,gamma=1` | learning | the harness (the historical partition) |
| 2 | P3 `alpha=0,beta=1,gamma=0` | learning | the harness |
| 3 | P4 `alpha=0,beta=1,gamma=1` | revision | the harness |
| 4 | P5 `alpha=1,beta=0,gamma=0` | revision | the harness |
| 5 | the mechanism's own authorised investigation probe | — | **the mechanism** |
| 6 | P6 `alpha=1,beta=0,gamma=1` | validation | the harness |
| 7 | P7 `alpha=1,beta=1,gamma=0` | validation | the harness |

Seven probes of the budget of eight; one probe is left unspent. The fifth probe is whatever the
mechanism spends its authorised investigation on and is **measured and reported**, never asserted.
Steps 6 and 7 are the **separate validation set**: they are acquired after the construction, with
the candidates' predictions committed before each outcome is observed.

**P1 and P8 are never probed.** The harness asserts that no arm's probe log contains them.

## 5. The arms, under matched evidence and matched budgets

| arm | prior | expansion | what it measures |
|---|---|---|---|
| **A** | `hf-fam-inc-v1` (well specified) | disabled | the well-specified baseline: no verdict, no construction |
| **B** | `hf-fam-exc-v1` (misspecified) | disabled | the verdict without a successor: abstention |
| **C** | `hf-fam-exc-v1` | **bounded construction** | the mechanism under test |
| **D** | `hf-fam-exc-v1` | blind enumeration of the whole declared grammar, then filter | the simple enumerative baseline |

Arm D is a **test-side baseline**, not production code: it enumerates every form of the declared
grammar, filters by the same admissible evidence and deduplicates by truth table. C and D may reach
the same candidates; what is compared is the **work** each did (terms considered, forms composed,
derivations recorded) and the provenance each retained.

## 6. Validation, promotion and evaluation

* candidates are constructed from the learning and revision evidence only;
* the validation probes are acquired with predictions committed first; the candidates are then
  filtered by the validation evidence using the existing `HypothesisSpace.consistentWith`;
* **promotion** happens only if the validation survivors are non-empty; otherwise the mechanism
  abstains and no version is written;
* the successor is activated atomically, then the process is **restarted** against the same durable
  database with the successor policy, and the untouched public DEV assignments **P1** and **P8** are
  scored through the served prediction-only path: no probe, no mutation, no feedback;
* the scoring records `correct`, `incorrect` and `abstained` separately. An abstention is not an
  error and is not a success.

## 7. The controls

| control | what it must show |
|---|---|
| unchanged world, wrong prior | the verdict is declared and the successor is promoted from admissible evidence only |
| persistent environmental change | a world that changes regime after its trigger does not produce a silent widening; the verdict and the epoch are reported |
| transient erroneous observation | one wrong answer does not promote a candidate that the corrected evidence refutes |
| persistent correlated sensor error | the witness rejects the corrupted act; no false verdict, no false promotion |
| insufficient evidence to distinguish explanations | competing candidates are retained and the model abstains where they disagree |
| a correct rule outside the generator's expressivity | the construction cannot reach the truth; the mechanism abstains rather than promoting a wrong successor as settled |
| unauthorized acquisition | a probe without a valid authority is refused and the world's probe counter does not advance |
| restart during generation / activation | the activated version survives a restart and the rebuilt model equals it |
| evaluation leakage | P1 and P8 appear in no probe log and in no construction input |
| exact replay | re-running an activation writes nothing |

## 8. The metrics

Correct insufficiency detections and false detections; generated and rejected candidates; derivations
recorded; observations needed to resolve uncertainty; candidate complexity; correct, incorrect and
abstained predictions; total computation (terms considered, forms composed) and acquisition cost
(probes spent); post-restart reuse.

## 9. Pre-registered analytic expectations (predictions, not assertions)

Derived from the declared grammar and the frozen world, and checkable by anyone:

* over the four-corner learning/revision evidence, the construction retains **11** candidates and
  composes **120** forms from **15** admissible conjunctions, while blind enumeration examines
  **861** forms;
* after the two validation corners, **2** candidates remain;
* those two **disagree at P1** and **agree at P8**, so the post-restart scoring must record one
  abstention and one prediction;
* arm A holds exactly **1** survivor and predicts both corners.

If a run does not reproduce these numbers, the run is reported as it measured and the deviation is
explained; the expectations are not rewritten to fit the result.

## 10. Acceptance conditions

1. the construction refuses to run without an established, reasoned insufficiency verdict;
2. every derivation is recorded and the deduplication is by truth table;
3. at least one retained candidate is absent from the original family, measured by truth table;
4. competing candidates are retained when the evidence does not distinguish them;
5. no candidate is promoted without separate validation evidence, and no promotion widens the model
   beyond what the durable record replays;
6. the successor is activated atomically through the single writer, survives a restart, and the
   rebuilt model equals the activated version;
7. the untouched evaluation is scored prediction-only after the restart, with abstentions counted as
   abstentions;
8. every control of §7 is executed and reported, including the ones that fail;
9. no production witness authority, no general synthesis framework, no frozen-path change.

## 11. What is NOT claimed

* no superiority and no statistical generalisation: one synthetic world;
* no blind validation: the evaluation corners are untouched, but the instrument is DEV evidence and
  the world was authored for this programme;
* no claim that the mechanism can find a rule outside its declared bounds — the out-of-grammar
  control exists to measure the opposite;
* no push, no merge and no production deploy from the sandbox.

## 12. Known limits carried into the run

* the successor candidate set is not itself persisted as a catalogue: it is re-derivable from the
  retained construction record and is named by the successor family id and version. This is a limit of
  this milestone, not a solved problem;
* the sandbox cannot reach the worktree's git directory, so the files of this milestone are left in
  the working tree and committing them is the host's step;
* the standalone global ShellCheck diagnostics are inherited and out of scope.
