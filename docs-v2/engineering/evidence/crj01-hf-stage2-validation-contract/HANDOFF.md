# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: the VALIDATION CONTRACT, RESUMED and RE-MEASURED

Worktree `/commission/hf-stage2` · branch `codex/crj01-hf-stage2` · baseline **`576afe91`** (dirty
tree resumed as it stood). 2026-12-07 · offline · one Gradle worker under
`flock /commission/gradle.lock` · no parallel agents · **no commit, no push, no merge, no deploy,
no GPU, no live data, no full suite, no trust change.**

This record is NEW and separate from `/commission/evidence/TERMINAL-stage2-validation-contract.md`
and from every archived artifact; nothing archived was rewritten, moved or deleted.

---

## 0. What the resume found

The tree did not compile. The contract test file carried an **eleventh** test
(`RETAINED RECORDS: …`) that was written after the last green run — it is **not** in the retained
`green-contract.xml` (10 tests) — and it called `arm.occurrenceAt(…)`, a method that existed only
on the lifecycle arm. The retained `contract-console.txt` of the previous session is **0 bytes**,
which is consistent with the host reboot interrupting that run.

Two corrections were made, both inside the existing intent of that test:

| file | correction |
|---|---|
| `HypothesisFormationValidationContractTest.java` | `occurrenceAt` was added to `Arm` (the same durable read the lifecycle arm already had). |
| `HypothesisFormationValidationContractTest.java` | the retained-row test promoted **every** family candidate; the reader answered *"the promoted candidate c-00000010 is refuted by the committed validation evidence …"*. It now promotes the **survivors** of the durable validation evidence, computed from the record through the chain's own `HypothesisSpace.consistentWith` — no truth is taken from the instrument. |

No main source was changed in this session; the six modified main files are exactly the ones the
previous session left, byte for byte.

---

## 1. Measured results

### 1.1 The contract regressions — **11 tests, 0 failures, 0 errors, 0 skipped** (exit 0)

```
flock /commission/gradle.lock ./gradlew --offline --max-workers=1 :matrix-core:test \
  --tests "io.matrix.cognitive.HypothesisFormationValidationContractTest" --console=plain --rerun-tasks
```

The ten retained regressions still hold — the budget owner and the resumed confirmation (one
remaining, unsuccessful, restart, resumed-on-spent-budget, lifecycle-before-each-attempt), the
hold release (malformed / other corners / other epoch / applicable-over-held) and the reader's
strictness (trailing separator, mixed encoding, legacy comma recovery in full, malformed rows) —
and the eleventh retained-row regression now runs and passes.

### 1.2 The focused regression — **24 suites, 207 tests, 0 failures, 0 errors, 0 skipped** (exit 0)

The same 24 suites as the retained run, including the frozen `HypothesisFormationStage2Test` and
`HypothesisFormationStage2ControlsTest`, `HypothesisFormationChainATest`, the durable-review,
confirmation, validation-scope, activation-validation, atomic-writer, served-cycle,
verdict-applicability, readback, hypothesis-package, knowledge and standing suites.
207 = the retained 206 **plus** the eleventh contract regression. No positive activation, replay,
pre-commit or cold-start expectation was converted into a refusal.

### 1.3 The packaged bridge — **29 checks, 0 failures** (exit 0)

`HF_SKIP_BUILD=1 bash scripts/crj01-hf-stage2-packaged-bridge.sh`. The governed positive path is
not weakened by the strict hold release or by the budget check:

```
cycle=SERVED_CYCLE_PROMOTED   successor=v2   disposition=HYPOTHESIS_FORMATION
the held validation corner was NOT probed before the commitment
the reserved corner over the existing route → HTTP 200, prediction-only, no probe spent
measured durable state: revisions=2 ledger_rows=15 occurrences=3 admitted=3
                       probe_executions=3 predictions=7
```

### 1.4 The segregated laboratory, re-run — **58 checks, 0 failures** (exit 0)

`HF_SKIP_BUILD=1 HF_KEEP=1 bash scripts/crj01-hf-stage2-confirmation-laboratory.sh`.
The packaged run jar is byte-identical before and after
(`9f200b17ebce8dddf19b71df7fd3c1b920f67d1a57803cd48cc973334f9231f9`) and still contains no
laboratory, no witness and no injector class.

---

## 2. The laboratory contradiction, re-measured — NINE probes for a budget of EIGHT no longer occurs

The retained evidence of the earlier laboratory run measured, in the `contradiction` scenario,
**`world_probes=9` / `occurrences=9` against the declared budget of 8**, with four acquisition
requests. That is the contradiction this mandate asked to re-run.

The laboratory now reports the counts themselves — the owner's declared budget read from the
**durable served scope**, the durable **probe-execution rows** and the world instrument's own
counter — and the harness asserts them per scenario instead of inferring them from the lifecycle's
log. Measured, every scenario:

| scenario | declared budget | durable probe executions | world asked | attempts after the commitment | budget remaining | acquisition requests | cycle |
|---|---|---|---|---|---|---|---|
| `positive` | 8 | 6 (6 `EXECUTED`) | 6 | 1 | 2 | 1 | `SERVED_CYCLE_PROMOTED` |
| `witness-fail` | 8 | 3 | 3 | 0 | 5 | 0 | `SERVED_CYCLE_WAITING` |
| `witness-ambiguous` | 8 | 3 | 3 | 0 | 5 | 0 | `SERVED_CYCLE_WAITING` |
| `shared-domain` | 8 | 3 | 3 | 0 | 5 | 0 | `SERVED_CYCLE_WAITING` |
| `unauthorized-principal` | 8 | 3 | 3 | 0 | 5 | 0 | `SERVED_CYCLE_WAITING` |
| `no-witness` | 8 | 3 | 3 | 0 | 5 | 0 | `SERVED_CYCLE_WAITING` |
| **`contradiction`** | **8** | **7** | **7** | **2** | **1** | **2** | `SERVED_CYCLE_CONFIRMATION_REQUIRED` |

In the contradiction scenario the lifecycle spent **two** attempts after the commitment, the third
was refused (`…:BUDGET_REFUSED` in the acquisition log), the world was asked **7** times and the
record holds **7** occurrences against a budget of **8**. The retained nine-for-eight measurement
does not reproduce: it was the pre-fix behaviour, in which the acquisition loop spent attempts
without consulting the remaining scoped budget before each one.

---

## 3. A REFUSED WITNESS is not an ADMITTED CONTRADICTION — measured separately

The laboratory now reports, per scenario, the standing of every occurrence and the outcome of every
attestation, and the harness asserts the three distinct states:

| scenario | attestations | attestation outcomes | standings | what it is |
|---|---|---|---|---|
| `unauthorized-principal` | **0** | — | 3 `NONE` (no standing row exists at all) | the witness **submission was REFUSED**: nothing became durable, nothing stands `REJECTED` |
| `no-witness` | 0 | — | 3 `NONE` | no channel exists, so nothing was even **submitted** |
| `witness-fail` | 3 | 3 `FAILED` | 3 `UNRESOLVED` | the **absence of evidence** — a measurement that settles nothing |
| `witness-ambiguous` | 3 | 3 `AMBIGUOUS` | 3 `UNRESOLVED` | the **absence of evidence** |
| `shared-domain` | 3 | 3 `CONFIRMED` | 3 `UNRESOLVED` | the measurement **agreed** and the policy still admitted nothing — a shared failure domain is not independence |
| **`contradiction`** | **7** | 6 `CONFIRMED`, **1 `CONTRADICTED`** | 6 `ADMITTED`, **1 `REJECTED`** | an **ADMITTED CONTRADICTION**: the measurement was written and it refutes the occurrence |
| `positive` | 6 | 6 `CONFIRMED` | 6 `ADMITTED` | the confirmation was followed by the promotion |

The distinction is asserted, not narrated: `unauthorized-principal` requires
`attestations=0 ∧ refused=true ∧ contradiction_admitted=false ∧ rejected=0`, while `contradiction`
requires `CONTRADICTED ≥ 1 ∧ REJECTED ≥ 1 ∧ contradiction_admitted=true ∧ refused=false`. A refused
witness writes nothing and refutes nothing; a contradicting witness writes a measurement and the
occurrence stands `REJECTED`. In the contradiction scenario the lifecycle stayed bounded and settled
nothing.

---

## 4. What changed in this session

| file | change | scope |
|---|---|---|
| `matrix-core/src/test/java/io/matrix/cognitive/HypothesisFormationValidationContractTest.java` | `Arm.occurrenceAt`; the retained-row test promotes the survivors of the durable validation evidence | test source |
| `matrix-core/src/test/java/io/matrix/cognitive/ConfirmationLaboratory.java` | reports the declared probe budget, the durable probe-execution rows and their statuses, the attempts after the commitment, the remaining budget, every occurrence's standing and every attestation's outcome, plus `witness_submission_refused` / `contradiction_admitted` / `evidence_absent` | test source (the segregated laboratory, outside the packaged artifact) |
| `scripts/crj01-hf-stage2-confirmation-laboratory.sh` | a per-scenario execution-count section asserting the budget bound, and a section asserting the refused-witness / admitted-contradiction / absent-evidence distinction; `jget` prints JSON booleans in their own spelling | harness |

No main source, no policy, no route, no witness authority, no frozen zone and no trust path was
touched. `git status` shows the six pre-existing modified main files, the two files above, the
harness, and the untracked contract test — nothing else.

---

## 5. Limits, stated plainly

1. The budget owner's measure is unchanged — durable occurrences — because the chain's coverage rule
   and the planning rule use it. Attempts are charged in addition through the durable
   probe-execution rows, so an attempt that produced no evidence still costs budget.
2. In the contradiction scenario one probe of the declared budget remains while no further attempt
   is authorised: the confirmation has already spent two attempts after its commitment, and
   `mayAttempt` requires the attempts spent to be fewer than the budget that remains. That is the
   intended conservative direction, and it is measured, not assumed.
3. The laboratory's world and witness tables are laboratory-supplied, so the measured independence
   is the laboratory's and not the class's; the policy checks the declared failure domain strings
   only.
4. The bridge harness measured **29** checks in this run; the retained record of the previous
   session states 30. The measured number of this run is the one reported here.
5. No commit, no push, no PR; no full `matrix-core` suite (OD-041 not assumed); no other module;
   ShellCheck / trufflehog not run (no network, no tool).

---

## 6. Evidence — new, and separate from everything archived

`/commission/evidence/stage2-validation-contract-rerun/` (56 files, `MANIFEST.sha256`):

| what | where |
|---|---|
| the contract regressions — **11/0/0/0**, exit 0 | `contract-console.txt` |
| the focused regression — **24 suites, 207/0/0/0**, exit 0 | `focused-console.txt`, `junit-xml/` |
| the packaged bridge — **29 checks, 0 failures**, exit 0 | `bridge/` |
| the segregated laboratory — **58 checks, 0 failures**, exit 0 | `laboratory/laboratory-console.txt`, `laboratory/lab-*.json`, `laboratory/COMMANDS.txt`, `laboratory/ordinary-reserved-refusal.body`, `laboratory/app-app.log` |

**All archived artifacts are preserved and untouched**, including
`/commission/evidence/TERMINAL-stage2-validation-contract.md`,
`/commission/evidence/TERMINAL-confirmation-laboratory.md`,
`stage2-validation-contract/`, `stage2-confirmation-laboratory/`, `stage2-probe-readback/`,
`stage2-confirmation-budget/`, `stage2-exact-verdict-support/`, `stage2-packaged-bridge/`,
`stage2-served-integration/`, `stage2-served-review/`, `stage2-p3-durable-review/`,
`stage2-validation-controls/`, `crj01-*`, `ea1-*` and every record under
`docs-v2/engineering/evidence/`. The retained `stage2-validation-contract/contract-console.txt` is
still the 0-byte file the reboot left; it was not rewritten.
