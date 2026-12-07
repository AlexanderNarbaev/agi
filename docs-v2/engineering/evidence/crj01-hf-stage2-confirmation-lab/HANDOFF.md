# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: PACKAGED CONFIRMATION ACQUISITION in a SEGREGATED LABORATORY

Mandate: `/commission/control/TASK.md`. Baseline: clean **`d733116d`**; worktree
`/commission/hf-stage2`, branch `codex/crj01-hf-stage2`.
2026-12-07 · offline · one Gradle worker under `flock /commission/gradle.lock` · no parallel agents ·
**no commit, no push, no merge, no deploy, no GPU, no live data, no full suite.**

> **On the file name.** The record of the previous mandate (the `probeProposals` readback
> correction) is `/commission/evidence/TERMINAL-stage2-probe-readback-final.md`, and the mandate
> says *preserve prior evidence*, so nothing of it was touched. This session's record is the file
> you are reading, under the same `TERMINAL-<topic>` convention. The previous session's evidence
> directory `/commission/evidence/stage2-probe-readback/` still verifies against its own
> `MANIFEST.sha256` (42 entries, all OK).

---

## 1. Governance: is it supported?

**Supported — as a research laboratory, and only as that.** The two instruments were read, not
interpreted:

| instrument | what it says | what it permits here |
|---|---|---|
| **CD-EA1-04** (`docs-v2/governance/DECISION-REGISTER.md:373-377`) | *"the channel is research-only. The production chain has no independent channel, and the mandate forbids a permanent production truth authority … whether a production measurement authority is ever named is the owner's decision and is not taken here."* | A laboratory that **names no production authority**: no main source, no route, no policy, no production wiring, and an ordinary packaged artifact that stays byte-identical. |
| **The Stage 2 confirmation mandate** (`/commission/control/HF-STAGE2-CONFIRMATION-NEXT.md`) | *"acquire fresh evidence through the existing authorization and witness path … avoiding fixture assignments, reserved evaluation points, or invented witness authority … Packaged acquisition without an approved independent witness remains a distinct evidence requirement."* | Exercising the **packaged lifecycle's own acquisition** with the **approved** research witness, through the **existing** served route and the **existing** authorization. The production evidence requirement stays open — see §7. |

**What was deliberately NOT done:** no main-source change, no production wiring of a channel, no
route, no policy change, no new witness class, no change to the ordinary packaged JAR. Measured:
`git status` shows **only two untracked files** (a test-source laboratory class and a harness
script) and **no modified file**.

---

## 2. What was built

| file | what it is |
|---|---|
| `matrix-core/src/test/java/io/matrix/cognitive/ConfirmationLaboratory.java` *(new, test source set)* | the **segregated laboratory artifact**: a separate process, compiled from the TEST source set against the ordinary packaged application's own jars and living **outside** them. It drives the **packaged lifecycle** `HypothesisFormationServedLifecycle.boot(service, workbench)` — the main-source method the container calls on start — including its own bounded acquisition through `service.observe(assignment)`. It supplies a **synthetic domain** (a laboratory world instrument over `alpha,beta,gamma` plus this laboratory's own declarations, read from server-side system properties) and the **approved research witness** `io.matrix.crj.hf.HfIndependentWitness`. |
| `scripts/crj01-hf-stage2-confirmation-laboratory.sh` *(new)* | the harness: the existing isolated loopback process harness's own mechanics — one private temporary directory, disposable SQLite databases, the Redis test double, loopback ports, real SIGKILLs, the `sql()` reader — plus segregation assertions and the seven laboratory modes. The existing `scripts/crj01-hf-stage2-packaged-bridge.sh` was **not modified**. |

The laboratory uses the **production probe issuer** (no issuer seam is overridden) and the
**production authorization gate**; the only seams it touches are the package-private
`service.environment(...)` and `service.occurrenceWitness(...)` — the seams the main sources already
expose and that no main source calls.

**One laboratory condition, stated because it is not a deployment property:** the approved witness
copies its truth table at construction, so the laboratory re-wires the **same** class, identity,
failure domain and principals once, before the acquisition boot, when it learns what the world must
answer. A deployment wires a channel once.

---

## 3. The measured results — harness: **31 checks, 0 failures** (exit 0)

Command: `HF_SKIP_BUILD=1 bash scripts/crj01-hf-stage2-confirmation-laboratory.sh`
(the packaged application was built first, under the lock:
`flock /commission/gradle.lock ./gradlew --offline --max-workers=1 :matrix-core:quarkusBuild -x test`).

### 3.1 The ordinary packaged process — unchanged, and failing closed

| measured | value |
|---|---|
| the packaged run jar sha256, before and after the whole laboratory | `9f200b17ebce8dddf19b71df7fd3c1b920f67d1a57803cd48cc973334f9231f9` — **byte-identical** |
| the ordinary artifact contains `ConfirmationLaboratory` / `HfIndependentWitness` / `io/matrix/crj/hf` / `PackagedServedBridgeInjector` | **none** |
| the ordinary process over loopback | started, declared its own grammar, ended with a real **SIGKILL (137)** |
| occurrences it admitted / attestations it wrote | **0 / 0** — it carries no channel |
| the reserved corner over the existing loopback route | **HTTP 409, `status=REFUSED`**: *"the model hf-model.labapp has NO durable version yet, so an answer cannot be attributed to a durable producer; the prediction-only path FAILS CLOSED and writes nothing"* |
| probes spent / prediction audit rows written by that refusal | **0 / 0** |

*(The harness's first draft expected HTTP 200 there; the ordinary process's refusal is the correct
behaviour for a deployment with no evidence, and the assertion was corrected to assert the refusal.
This is recorded rather than hidden.)*

### 3.2 The POSITIVE acquisition — the approved research witness, the packaged lifecycle

| step | measured |
|---|---|
| the cycle before acquisition | `SERVED_CYCLE_CONFIRMATION_REQUIRED` |
| the durable commitment, written **before** the world was asked | `assignment=alpha=1,beta=0,gamma=0;predictions=g-10001000=1` |
| the **packaged lifecycle's** acquisition | `requests=1`, log `alpha=1,beta=0,gamma=0#0:COMPLETED` — through the ordinary served route, under the existing authorization |
| the answer | `SERVED_CYCLE_PROMOTED`, successor `v2` |
| the version in force | disposition `HYPOTHESIS_FORMATION` |
| the durable record | 6 occurrences, **6 ADMITTED**, 6 attestations, 2 revisions |
| who wrote the attestations | `source_id=hf-witness-photodiode`, `failure_domain_id=hf-independent-photodiode`, `principal=local` — the **approved** witness, its own domain, the **existing** server-side principal |

### 3.3 The FAIL-CLOSED controls, and the contradiction

| mode | admitted | rejected | unresolved | attestations | promoted | what the record says |
|---|---|---|---|---|---|---|
| `positive` | **6** | 0 | 0 | 6 (6 `CONFIRMED`) | **1** | the confirmation was followed by the promotion |
| `witness-fail` | **0** | 0 | 3 | 3 (3 `FAILED`) | **0** | `WITNESS_FAILED` — no evidence either way |
| `witness-ambiguous` | **0** | 0 | 3 | 3 (3 `AMBIGUOUS`) | **0** | `WITNESS_AMBIGUOUS` — no evidence either way |
| `shared-domain` | **0** | 0 | 3 | 3 (3 `CONFIRMED`) | **0** | the measurement AGREED, and the policy still refused: `SHARED_FAILURE_DOMAIN` |
| `unauthorized-principal` | **0** | 0 | 0 | **0** | **0** | the submission is refused outright; **nothing is written at all** |
| `no-witness` | **0** | 0 | 0 | 0 | **0** | the ordinary packaged configuration — no channel, nothing admitted |
| `contradiction` | 8 | **1** | 0 | 9 (8 `CONFIRMED`, **1 `CONTRADICTED`**) | **0** | the occurrence at the confirmation corner stands **REJECTED**: *"the independent channel 'hf-witness-photodiode' measured a different value than the occurrence reports"* |

In the contradiction mode the lifecycle stayed **bounded** — `MAX_CONFIRMATION_ROUNDS = 4` served
requests — and settled nothing. (Measured detail: within a round the lifecycle stops attempting as
soon as the record carries *any* observation at the assignment, including a rejected one, so each
of the four rounds spent exactly one request.)

### 3.4 The focused regression — **196 tests, 0 failures, 0 errors, 0 skipped** (exit 0)

The 23 retained suites were re-executed unchanged (including the frozen `Stage2Test` /
`Stage2ControlsTest`, `ChainATest`, `ConfirmationTest`, the validation/provenance suites and the
four readback suites of the previous mandate). No main source was touched, and the new
test-source laboratory class compiles inside the Gradle build.

---

## 4. The witness's FAILURE MODEL — established independently

Each of these is a **measurement**, not a reading of the documentation.

1. **The witness's verdict follows its OWN table, not the world's.** In `positive` the world
   answered `true` and the witness answered `true` → 6 `ADMITTED`. In `contradiction` the world
   answered `true` and the witness answered `false` → that occurrence stands `REJECTED`. The
   approved research witness therefore **CAN contradict** — unlike the packaged bridge's
   `WorldChannel`, which shares the world's implementation and can only confirm.
2. **A wrong table is undetectable by the code.** The laboratory supplies the witness's table. In
   `contradiction` the laboratory *chose* to make it disagree, and the record accepted the
   contradiction as evidence. Nothing in the class, the kernel or the policy can tell a correct
   table from an incorrect one: **independence is a property of the deployment's instrument, not of
   the class.**
3. **Independence is checked on DECLARED strings only.** `shared-domain` measured the strongest
   form of this: the channel measured the **same** value as the occurrence — the attestation is
   `CONFIRMED` — and the standing is still `UNRESOLVED` with `SHARED_FAILURE_DOMAIN`, because the
   declared failure domain equals the primary channel's. The policy cannot verify that two
   differently-named domains are really independent.
4. **Absence of evidence is never agreement.** `witness-fail` (3 `FAILED`) and
   `witness-ambiguous` (3 `AMBIGUOUS`) both leave every occurrence `UNRESOLVED` and promote
   nothing. A channel that cannot measure an assignment absent from its table answers `FAILED` and
   never guesses.
5. **Authority is a registry, and an unauthorised measurement is not written at all.**
   `unauthorized-principal` produced **zero** attestations and **zero** standing rows — the
   submission is refused before anything becomes durable. The kernel measures under the fixed
   principal `AuthorizationFilter.LOCAL_PRINCIPAL` (`"local"`); the registry in `witnessPrincipals`
   governs.
6. **The channel reports a measurement and never a verdict** (CD-EA1-03), measured: the
   attestations carry `MEASURED`-derived outcomes and the *policy* writes `CONFIRMED` /
   `CONTRADICTED`; the standing row's `reason` is the policy's sentence, not the channel's.
7. **The class cannot be tuned to the experiment, structurally.** `HfIndependentWitness` holds a
   truth table, an identity, a failure domain and a behaviour switch — no field that could carry a
   label, an expectation or an arm identity — and it is handed the assignment and nothing else.
8. **The failure domain is a constructor argument**, so a deployment can declare a domain other
   than its own — which is exactly how the false-independence control is exercised on the served
   route.

---

## 5. What the laboratory does NOT establish

* It does **not** establish a production measurement authority. No main source wires a channel; the
  ordinary packaged process still admits nothing (§3.1).
* It does **not** make the packaged artifact self-sufficient: the laboratory is a separate process
  living outside the JAR, and the JAR is byte-identical before and after.
* Its world is a **synthetic instrument** whose truth table the laboratory holds; nothing here is
  live data.
* The witness's table is laboratory-supplied, so the measured independence is the laboratory's and
  not the class's (§4.2, §4.3).

---

## 6. The research packaging hook — available in the laboratory, ABSENT in production

The hook the laboratory uses exists in main sources and is reached only from the test source set:

| seam | main-source location | main-source callers |
|---|---|---|
| `CognitiveService.occurrenceWitness(witness, primaryFailureDomainId, principals)` | `CognitiveService.java:156` (package-private), passed to the kernel at `:523` | **none** — measured grep over `matrix-core/src/main/java`, `matrix-api-gateway`, `matrix-brain-runtime` |
| `CognitiveKernel.occurrenceWitness(...)` | `CognitiveKernel.java:3370` | only `CognitiveService:523` |
| `CognitiveService.environment(...)` | `CognitiveService.java:194` (package-private; *"In the container nothing calls this and the service builds the production environment"*) | **none** |

**Unresolved dependency.** A production deployment that needs confirmation acquisition still has
**no approved independent witness and no production wiring**, and naming one is the owner's
decision under CD-EA1-04 — it was not taken here and nothing in this session widens witness
authority. The prerequisites remain exactly those recorded in the previous mandate's §5.5: an owner
decision amending CD-EA1-04, a main-source channel artifact, a server-side wiring, an instrument
whose failure domain is genuinely distinct from the primary channel's, and a principal registry
containing `local`.

---

## 7. What remains open

1. **Packaged confirmation acquisition in production** — still open, and now precisely bounded:
   the lifecycle's acquisition is exercised and works; what is missing is a production channel and
   its wiring (§6).
2. A channel that shares the world's implementation can only CONFIRM; the approved research witness
   can contradict, but only because its table is supplied (§4.1, §4.2).
3. `scripts/crj01-hf-stage2-confirmation-laboratory.sh` is a harness, and the laboratory class is a
   test-source `main`; like the existing `PackagedServedBridgeInjector`, neither has a JUnit test —
   the harness's 31 assertions are its test.
4. No commit, no push, no PR; no full `matrix-core` suite (OD-041 not assumed); no other module;
   ShellCheck / trufflehog not run (no network, no tool).

---

## 8. Evidence — new, and separate from everything archived

`/commission/evidence/stage2-confirmation-laboratory/`:

| what | where |
|---|---|
| the build of the packaged application (one worker, under the lock) | `quarkusBuild.log` |
| the harness console — **31 checks, 0 failures**, exit 0 | `laboratory-console.txt` |
| the seven laboratory reports and the exact commands | `laboratory/lab-*.json`, `laboratory/COMMANDS.txt` |
| the ordinary packaged process's log and its reserved-corner refusal | `laboratory/ordinary-packaged-app.log`, `laboratory/ordinary-reserved-refusal.body` |
| the focused regression console and 23 JUnit XML files — **196/0/0/0** | `focused-tests-console.txt`, `junit-xml/` |

**Archived evidence was not written by this session and is unchanged:**
`/commission/evidence/TERMINAL-stage2-probe-readback-final.md`, `stage2-probe-readback/`,
`stage2-confirmation-budget/`, `stage2-exact-verdict-support/`, `stage2-packaged-bridge/`,
`stage2-served-integration/`, `stage2-served-review/`, `stage2-p3-durable-review/`,
`stage2-validation-controls/`, `crj01-*`, `ea1-*`, `TERMINAL-stage2-*.md`, and the repo records
under `docs-v2/engineering/evidence/`. The existing harness
`scripts/crj01-hf-stage2-packaged-bridge.sh` was **not modified**.
