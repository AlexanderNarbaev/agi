# MATRIX

**Language:** [English](README.md) · [Русский](README.ru.md)

[Engineering portfolio](PORTFOLIO.md)

**Can a system learn a method from one task, use it on another and show what changed?**

MATRIX is an open research project in Java. It studies how a system can
interpret a signal, choose a method and act within a person's permission.
The result becomes a new observation. Before reusing that experience the
system needs evidence of what happened and where the method still applies.

**A working example.** Give the application a document, ask a question and
authorize a report. It cites its sources, writes a file and checks the
result. After a restart, repeat the request or ask a different question.
The first test checks whether a retry created a second file. The second
asks whether a previously learned procedure helped with the new question.

On five new questions in an open development experiment, the reference
and learned methods each produced five grounded answers. Exact replay
with fresh keys produced none. A comparative gain remains unproved.

[Withholding one observation](docs-v2/engineering/CDP-ARCHITECTURE-REVIEW.md#what-did-each-episode-contribute)
showed why counting episodes can mislead. The first report already cited
both relevant documents. The second alone was insufficient to learn the
procedure. In that case the reference still answered all five questions.

[Check the results](#1-what-matrix-is) · [Design and implementation](docs-v2/engineering/CDP-ARCHITECTURE-REVIEW.md)
· [Project state](docs-v2/governance/PROJECT-STATE.md) · [Roadmap](docs-v2/governance/ROADMAP.md)

## 1. What MATRIX is

Check the retained evidence from the repository root with Python 3.9 or
later. This reads local files without a build, service or user workspace.

```sh
python3 -B scripts/check_cdp_evidence.py
```

The command checks consistency across the report journey, source revisions,
method comparison, epoch changes and skipped tests. See [section 8](#8-building-and-running-a-supported-path)
to run the application.

- **Knowledge.** A source, claim, piece of evidence and derivation have
  separate identities. A reader can check which revision supports a citation.
- **Computation.** The [Boolean runtime](docs-v2/specifications/SPEC-002-boolean-compute-layer.md)
  evaluates truth tables, clause sets and decision diagrams. Retrieval,
  planning and artifact verification have their own mechanisms.
- **Learning.** A history of successful work can suggest a procedure.
  Validation is separate from inference. The deterministic decision path
  excludes language model calls, wall-clock decisions and unseeded randomness.

The [development program](docs-v2/governance/COGNITIVE-DEVELOPMENT-PROGRAM.md)
sets out the research questions. The [capability registry](docs-v2/architecture/CAPABILITY-REGISTRY.yml)
tracks implementation, integration, verification and operation separately.

## 2. The problem, and the research questions

### The problem

A document changes, but the sentence cited yesterday survives. Is yesterday's
answer still justified?

In the tested case MATRIX retains the earlier revision and its supporting
evidence. On the new revision it abstains with a reason pending revalidation.
Forcing the old procedure on the new revision is refused. Authority to lift
that restriction remains open. See the [revision records](docs-v2/engineering/evidence/cdp-native/revision.json).

For [recorded chains of inference](docs-v2/engineering/CDP-ARCHITECTURE-REVIEW.md#when-a-premise-disappears),
losing the only premise also withholds downstream answers with an explanation.
A conclusion remains available when another complete proof still holds.

### The research questions

Read each [hypothesis](docs-v2/research/HYPOTHESES.md) alongside its
[protocol](docs-v2/research/protocols/) to see what could refute it.

| the question | the verdict on record |
|---|---|
| `H-002` — does CLAUSESET (Tsetlin) beat MPDT-GA on quality×bytes at ≥10× the speed? | **refuted** (toy scope): GA was faster ×5.5, more accurate by up to 8.75 pp, and 7 500× more compact |
| `H-003` — is no "living" learner (GA, three-factor) justified against Tsetlin? | **refuted** (toy scope) |
| `H-010` — WiSARD WNN vs. TsetlinTrainer within 2 pp of accuracy at ≥10× the speed | **accepted** on the synthetic scope: median 242×, 9/9 on accuracy |
| `H-007` — does the knowledge stack reach Recall@5 ≥ 0.85? | running |
| `H-009` — parity with a language model at lower energy cost | [EXP-009B](docs-v2/research/reports/EXP-009-report.md) matched 1,528 of 3,000 unseen inputs, tied with always predicting false. The earlier 99.90% measured repetition. Parity and energy savings remain open |
| `H-006` — does the BIR-composition guardrail hold FPR ≤ 5 % at TPR ≥ 95 %, within 50 ms p99 on the JVM? | running: FPR 0 %, TPR 100 %, p99 0 ms verified on the implementation and its unit tests; the full production traffic is pending |
| `H-011` — does the SDM M1 read beat a flat top-K Hamming read on precision@5? | running (the SDM reader is implemented) |

**Not every card has a protocol document of its own, and eleven hypothesis identifiers are
cited across the designs, the specifications and the experiment reports as if they were
declared while no register declares them** — the project records that as an open question
rather than resolving it silently
([OPEN-QUESTIONS.md, Q-W46-19](docs-v2/governance/OPEN-QUESTIONS.md)). The table above uses
only cards that have a protocol document of their own.

Two rules govern the register, and they are the reason the table above contains "toy scope"
and "pending": **a research proposal never silently becomes a specification**, and **a
research finding does not authorise a production integration**
([RESEARCH-INDEX.md](docs-v2/research/RESEARCH-INDEX.md)).

The negative evidence is indexed rather than buried:
[NEGATIVE-RESULTS-INDEX.md](docs-v2/research/NEGATIVE-RESULTS-INDEX.md).

---

## 3. Long-term vision vs. current implementation

The original design links adaptable input and output channels, deliberation,
working memory and long-term memory. A concrete test starts with a task
completed with help. The system then tries the method on another task.
Finally conditions change. Can it recognize when relying on what it learned
would produce an unjustified answer?

The [architecture review](docs-v2/engineering/CDP-ARCHITECTURE-REVIEW.md)
maps the working parts of this sequence. [DESIGN-58](docs-v2/designs/DESIGN-58-capability-levels-roadmap.md)
sets behavioral criteria for capability levels. The table below locates
the main paths in the current implementation.

| | the state |
|---|---|
| the serving surface | two HTTP applications, one of them gated behind an explicit mode flag (§4) |
| the epistemic model | implemented, served and exercised: claims, evidence, sources, derivations, revisions, with a non-destructive revision history |
| the cognitive kernel | implemented and served (`POST /v1/cognitive/observe`, `POST /v1/cognitive/solve`) |
| research | Hyperdimensional memory, planning, learning and exchange between nodes have different entry points. See the [registry](docs-v2/architecture/CAPABILITY-REGISTRY.yml) for each path. |
| initiative | The scheduler checks a budget and frozen restrictions. An accepted proposal remains an internal record (§7). |

[One experiment](docs-v2/engineering/CDP-ARCHITECTURE-REVIEW.md#can-practice-look-like-progress)
shows how to distinguish practice from independent problem solving. A table
reproduced ten examples. Hints decreased. On six new inputs it gave three
correct answers, tied with always answering false. The test kept the
previous maturity level and restored some support. It connects the parts
in a test. Their joint behavior on an ordinary request remains open.

---

## 4. Current architecture: two applications, one governed crossing

The applications have separate stores. Through the governed bridge,
chain A can assign a bounded task to chain B. Chain A evaluates the returned
report locally. The peer that proposes an answer cannot approve it.

| | **Chain A — the epistemic application** | **Chain B — the brain runtime** |
|---|---|---|
| process | Quarkus, `io.matrix.MatrixApplication` | JDK `HttpServer`, `io.matrix.api.MinimalHttpServer` |
| address | `127.0.0.1:9091` | `127.0.0.1:8765` |
| Example routes | `/v1/workbench/**`, `/v1/cognitive/**`, `/v1/chat/completions` | `/v1/analyze`, `/v1/explain`, `/v1/learn` |
| Storage | SQLite for knowledge and history, PostgreSQL for audit, events and guardrails, Redis for caching | Separate SQLite database and NDJSON knowledge base |
| registry rows | `W44-EPISTEMIC`, `W44-COG-KERNEL`, `W44-BRAIN-LOOP`, `W46-CYCLE-CONSCIOUSNESS`, `W44-GOALMGR`, `W45-ATOMIC`, `W45-BUDGET`, `W45-FAILCLOSED`, `W45-SNAPSHOT`, `W46-GPU`, `W44-ALGO-PORTFOLIO` | `W46-CYCLE-TRUEMIND`, `W46-CYCLE-BIR`, `W44-STUB`, `W49-AUTONOMY-PROPOSALS` |

**The isolation is proved over the compiled classes.** The reachability analyser resolves
the call edges from the constant pool of every class on chain B's classpath and finds that
no class reachable from a chain-B entry point reaches the cognitive store, the epistemic
store, or chain A's HTTP surface. The shared **179 classes** are a library
(`io.matrix.bir`, `io.matrix.neuron`, `io.matrix.tsetlin`, `io.matrix.compression`), not a
path to the data. The gate is
[`scripts/w45-chain-isolation-check.sh`](scripts/w45-chain-isolation-check.sh); its negative
control is [`scripts/w45-chain-isolation-selftest.sh`](scripts/w45-chain-isolation-selftest.sh),
which breaks the isolation on purpose and requires the gate to notice.
([W46-ARCHITECTURE-TRUTH-MAP.md](docs-v2/engineering/W46-ARCHITECTURE-TRUTH-MAP.md),
[W45.2-CHAIN-BOUNDARY.md](docs-v2/engineering/W45.2-CHAIN-BOUNDARY.md))

**The one crossing is the bridge.** A typed request carries an id, a correlation, a
capability, a bounded input, a budget, a deadline, a payload limit and a hop limit; the
response carries eight statuses, the result, the confidence **with its basis**, the
limitations and a trace reference. The direction is carried by a granted right, the
contract is versioned (version 2 is current, version 1 is still readable, an unknown
version is rejected), the peer keeps a durable inbox, and a re-delivered request creates no
second row and runs no second time. Chain A evaluates the report before it affects
anything: **a successful exchange is not a supported belief**, and a peer's `MEASURED`
confidence is not independent evidence. ([W53-STATUS.md](docs-v2/engineering/W53-STATUS.md),
[ADR-W53-01](docs-v2/engineering/ADR-W53-01-cognitive-task-bridge.md))


**The module graph has no cycles** — at the module level. The measurement covers module
edges only: two class-level cycles exist inside `matrix-core`, and a 42-package strongly
connected component is documented rather than hidden
([`W46-MODULE-GRAPH`](docs-v2/architecture/CAPABILITY-REGISTRY.yml)).

**One mode flag decides what chain B serves.** The gateway's default mode is `stub`: the
`POST /v1/analyze` route answers from a small keyword stub, and `/health/live` reports
`"brain_available": false` while it is serving. The real cycle
(`TrueMindCycle` → `BirBrainCycle`) runs only in production mode, which
[`scripts/start-mind.sh`](scripts/start-mind.sh) selects. The registry row is
[`W44-STUB`](docs-v2/architecture/CAPABILITY-REGISTRY.yml).

---

## 5. What works today, and what is experimental

On 28 December 2026 the [registry](docs-v2/architecture/CAPABILITY-REGISTRY.yml)
contained 60 entries, 32 marked `SERVED`. They include user operations and
safeguards. Their ratio cannot measure project completion.

A user can trace a document through to a verified report. Epoch changes
have been tested in synthetic worlds. The benefit of sharing experience
between independent nodes requires a separate experiment.

**Implemented, measured, and not served** — the capability registry keeps these on a
separate axis. Two examples from the registry's own `DORMANT` rows: the biochemical
modulator island (`W44-BIOCHEM`) and the connectome model (`W44-CONNECTOME`), both with
`serving_path: none`.

**The registry's four axes**, and why they are four:

| axis | the question |
|---|---|
| implementation | does the source exist? |
| integration | is it wired into a production path? |
| verification | what has been executed, and what does that execution prove? |
| operational | what is it doing right now? |

A subsystem can be `IMPLEMENTED` and `DORMANT` at the same time. A gate can be `MEASURED`
and `DORMANT` at the same time. Collapsing them is the error the registry exists to
prevent.

---

## 6. Evidence

### 6.1 Tests

The full `matrix-core` integration run recorded 10,276 passes out of 10,449
tests. Of the 173 skips, 163 passed in separate runs and two negative
controls failed as expected. Eight archived methods expanded to 23 cases
with seven failures. See the [per-test reconciliation](docs-v2/engineering/evidence/cdp-native/reconciliation.csv).
Full runs require approval because of their memory cost.

The following [historical results](docs-v2/engineering/TEST-CATALOGUE.yml)
have separate commits and scopes.

| the scope | the classes | the methods | the failures | the skips | measured at |
|---|---|---|---|---|---|
| `io.matrix.cognitive.*` + `io.matrix.knowledge.*` | 134 | 969 | **0** | 0 | `f48427b7`, 2026-11-06 |
| `io.matrix.memory.*` + `io.matrix.brain.*` + `io.matrix.api.*` + `io.matrix.rag.*` | 98 | 1 036 | **0** | 0 | `a6ded233`, 2026-11-04 |
| `io.matrix.brain.runtime.*` | 120 | 919 | **0** | **2** | `af9ba688`, 2026-11-06 |
| the API gateway module | 43 | 240 | **0** | 0 | `a6ded233`, 2026-11-04 |
| the native build configuration | 1 | 2 | **0** | 0 | `31d8f832`, 2026-11-06 |
| **the native binary** | 8 discovered | **0 executed** | — | — | 25 methods pending at W48, rerun in §7 |

The [5 November report](docs-v2/engineering/W48-TEST-RECONCILIATION.md)
records 9,051 executions, 23 skips and 25 failures. Its XML was lost.
The December core run has a different scope and its own [evidence](docs-v2/engineering/CDP-LEVEL2-STATUS.md).
The totals cannot be added.

The focused teacher checks covered 57 core and 67 brain runtime tests.
In the wider `brain.runtime` package, 997 of 1,018 tests passed and 21
required local data or opt-in collection. See the [verification report](docs-v2/engineering/CDP-NATIVE-STATUS.md).
For a local run inspect the JUnit XML in `<module>/build/test-results/test/`
and include skips and failures in the count.

### 6.2 Gates

Each of these is a script that **exits non-zero when it fails**, and each has a negative
control proving it can still go red.

| the gate | the command | the recorded result |
|---|---|---|
| the quality gate | `bash scripts/quality-gate.sh` | 271 literal candidates at a baseline of 271, exit 0 |
| the security boundary | `bash scripts/security-boundary-check.sh` | 0 violations, exit 0 |
| the chain isolation | `bash scripts/w45-chain-isolation-check.sh` | 16 checks, 0 failed, exit 0 |
| its negative control | `bash scripts/w45-chain-isolation-selftest.sh` | 6 checks, 0 failed, exit 0 |
| the crash-recovery journey | `bash scripts/w45-cognitive-recovery-journey.sh` | 37 checks, 0 failed, exit 0 — real `SIGKILL`s against a live writer |

### 6.3 Continuous integration

Check the exact revision in [PR #112](https://github.com/AlexanderNarbaev/agi/pull/112/checks).
In the [earlier W48 verification](docs-v2/engineering/W48-CI-RECONCILIATION.md)
five required jobs passed at `f6e2be9f`. Container publication stopped at
registry login. Deployment requires a separate decision.

### 6.4 Formal verification

Fifteen TLA+ specifications live under [`formal/`](formal/), and
[`scripts/formal-gate.sh`](scripts/formal-gate.sh) model-checks every one of them with the
pinned tool. The gate is part of the "Quality gates" CI job.

**What the gate does not prove.** The fifteenth specification's deadlock check is off, its
`WeightMonotonic` property is vacuous by construction, and it says nothing about a
federation with more than three voters. **Two mutants of the mutation harness survived** —
`Consensus-evaluate-without-quorum` and
`KnowledgeAxes-conflict-forgets-what-it-recorded` — recorded holes in the gate's own
coverage, not new failures. ([C-01c](docs-v2/architecture/CAPABILITY-REGISTRY.yml),
[W48-CI-RECONCILIATION.md §4.5](docs-v2/engineering/W48-CI-RECONCILIATION.md))

### 6.5 The GPU measurement

The measurements below belong to W48. In the December distillation check
the CUDA runtime could not provide `cudaLibraryGetKernel`. Only the CPU
path was confirmed in that run.

The GPU is an **optional accelerator**, not part of the default serving path — the owner's
decision [OD-047](docs-v2/governance/DECISION-REGISTER.md). With the launcher's
`LD_LIBRARY_PATH` set, the CUDA provider registers and the execution profile names it;
without it, the adapter records the fallback and its cause.

The measurement is reproducible by a committed script
([`scripts/gpu-benchmark.sh`](scripts/gpu-benchmark.sh)) and separates three quantities that
are often merged into one:

| the quantity | the CPU median | the CUDA median | the ratio |
|---|---|---|---|
| the transformer forward pass — MATRIX's own call | 160.995 ms | 13.345 ms | **12.06×** |
| the same, over two further independent runs | — | — | **11.68×**, **11.47×** |
| a fourth independent run, measured in W49 on the same machine | 189.406 ms | 13.908 ms | **13.62×** — the ratio moves with the machine's state; the CPU median differs by 17 % from the run above |
| the raw `session.run`, without the logits readback | 173.846 ms | 7.325 ms | **23.73×** |
| the end-to-end path (tokenise, generate, detokenise) | 2 220.734 ms | 174.952 ms | **12.69×** (11.17× in the W49 run) |
| **a single ONNX point call** | 0.008 ms | 0.034 ms | **0.24× — the GPU is four times slower** (0.25× in the W49 run) |
| the BIR point call | 0.075 µs | 0.080 µs | 0.94× — there is no GPU path for it |

**The historical 12.6× stays historical.** It was one ad-hoc probe with no preserved
artefact; all three re-measurements land 4.3–9.0 % below it. The figure is *bounded* by the
current measurement, not replaced by it. The graph is also **not** fully offloaded: 1 170 of
2 600 nodes still ran on the CPU in the measured session.
([W48-GPU-BENCHMARK.md §1, §5, §6](docs-v2/engineering/W48-GPU-BENCHMARK.md),
[`W46-GPU`](docs-v2/architecture/CAPABILITY-REGISTRY.yml))

---

## 7. Known limitations and open research problems

1. **Native builds.** On Linux with GraalVM CE 25 the Quarkus executable
   passed ten smoke cases. The standalone diagnostic CLI passed 25 binary
   checks. The Quarkus process needed Redis even for help. See the
   [build report](docs-v2/engineering/CDP-NATIVE-STATUS.md) and
   [follow-up](docs-v2/engineering/evidence/cdp-level2/control-followups.json).
   Portability and end-to-end speedup remain open.

2. **The autonomy layer records intentions and executes nothing.**
   `ImpulseScheduler.fire(...)` returns `FIRED`, which means the impulse passed the FROZEN
   ethical gate and the budget was allocated — **not** that any work was dispatched or
   completed. The consumer added in this wave (`io.matrix.autonomy.ImpulseProposalConsumer`)
   turns an accepted impulse into a **bounded internal proposal** with a stable id, its
   provenance, its accounted budget, an expiry and an observable terminal outcome
   ([registry row `W49-AUTONOMY-PROPOSALS`](docs-v2/architecture/CAPABILITY-REGISTRY.yml);
   the scope is [ADR-W48-AUTONOMY-IMPULSE-CONSUMER.md §5](docs-v2/engineering/ADR-W48-AUTONOMY-IMPULSE-CONSUMER.md),
   approved as [OD-045](docs-v2/governance/DECISION-REGISTER.md)). **It is not an executor:**
   no message is sent, no command is run, no external service is touched and Chain A is
   never written; the terminal outcome `ACCEPTED_FOR_REVIEW` means *recorded and waiting*,
   not *done*. Two limits are on the record: the store is **in memory**, so an open
   proposal does not survive a restart, and the durable store is a later change with its
   own mandate. Its twelve acceptance and contract tests were executed with 0 failures,
   0 errors and 0 skipped.
   ([SPEC-015](docs-v2/specifications/SPEC-015-autonomy-impulses.md),
   [ADR-W48-AUTONOMY-IMPULSE-CONSUMER.md](docs-v2/engineering/ADR-W48-AUTONOMY-IMPULSE-CONSUMER.md))
3. **The static-analysis capability is NOT VERIFIED.** The pinned SpotBugs engine cannot
   read Java 25 bytecode. An engine that can exists and reports 1 414 findings locally —
   981 of them `EI_EXPOSE_REP*`. The decision about those findings is the owner's.
   ([W48-STATUS.md §8](docs-v2/engineering/W48-STATUS.md))
4. **Two formal-spec mutants survived**, so the formal gate has known holes
   (§6.4).
5. **The release path is red** for want of the owner's credentials (§6.3).
6. **Two container smoke tests have never reached their verdict.** The api-gateway step
   failed first and the job stopped there; the matrix-core and minikube steps have had
   their configuration corrected but remain **NOT VERIFIED**.
7. **The Helm chart's port does not match the application.** The chart declares
   `containerPort: 8080` and probes `/q/health/live`, while the application serves on
   `QUARKUS_HTTP_PORT` (default 9091) and binds `QUARKUS_HTTP_HOST` (default
   `127.0.0.1`). Which port the platform serves is an owner-level decision.
8. **Chain B serves a stub by default** (§4), and the GPU falls back to the CPU silently
   unless `LD_LIBRARY_PATH` is set (§6.5).
9. **Two class-level cycles exist inside `matrix-core`**, one of them in the FROZEN
   `ethics/frozen/` zone, plus a 42-package strongly connected component (§4).
10. **Results depend on scope.** Core, native and research runs have
    separate [evidence and denominators](docs-v2/engineering/CDP-NATIVE-STATUS.md).

11. **The open owner decisions are named and tracked** — the GPU's place in the serving
    path, the shape of the destructive reload's consent parameter, a preview mode for it,
    what a replacement may erase, and the retention policy for the append-only histories
    ([OPEN-QUESTIONS.md](docs-v2/governance/OPEN-QUESTIONS.md)).

---

## 8. Building and running a supported path

Build with JDK 25. Check both `java -version` and `javac -version`.
For an isolated readiness test use Python 3, Docker and cached images
`postgres:17-alpine` and `redis:7-alpine`. The test starts disposable
services, checks the effect of losing PostgreSQL and removes its containers.
It saves results in a new directory.

```sh
./gradlew :matrix-core:quarkusBuild --max-workers=1 --no-daemon --console=plain
python3 scripts/verify-postgres.py "$(mktemp -d)/readiness"
```

### The epistemic application (chain A)

For interactive use, provision a separate `matrix` database and Redis.
Supply `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASS` and `REDIS_URI` in the
environment. Packaged PostgreSQL access defaults to port 5433. Use a fresh
workspace for the following examples because they write data.

```sh
MATRIX_SECURITY_MODE=LOCAL_ONLY QUARKUS_HTTP_HOST=127.0.0.1 \
  java -jar matrix-core/build/quarkus-app/quarkus-run.jar
```

It binds `127.0.0.1:9091` by default (`quarkus.http.host` / `quarkus.http.port` in
`matrix-core/src/main/resources/application.properties`). The two calls that show what it
does:

```bash
# load the bundled knowledge package into a workspace
curl -s -X POST http://127.0.0.1:9091/v1/workbench/workspaces/photosynthesis/load

# ask it something, at a chosen abstraction level
curl -s -X POST http://127.0.0.1:9091/v1/workbench/workspaces/photosynthesis/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"What do plants release during the day?","level":"INTRODUCTORY"}'
```

The answer carries the claims it used and the sources behind them. The knowledge store is a
single SQLite file (`data/knowledge/workbench.sqlite` by default), created on first use.

### The local learning demonstrator (W50)

One command, one browser, four prompts — a MATRIX instance that learns a subject from
real licensed sources, answers from its own knowledge base, refuses a false premise and
revises its model when new evidence arrives:

```bash
./scripts/run-local.sh
```

Then open <http://127.0.0.1:9091/workbench/>, press **Load the seed corpus** in the
**Learn** panel and follow `docs-v2/demos/local-learning-loop/OWNER-SEQUENCE.md`. The
prompts, the expected answers and what the wave does not prove are in the same folder;
the measured report is `docs-v2/engineering/W50-STATUS.md`. No Docker, no native image,
no model weights, no network access.

> The destructive load route **fails closed**: replacing a workspace that holds something
> requires `?replace=true` (or the body field `replaceExisting`), and it leaves a
> recoverable snapshot of what it replaced. The exact shape of that consent parameter is an
> open owner decision — see §7.

### The brain runtime (chain B)

```bash
./gradlew :matrix-api-gateway:installDist --no-daemon --console=plain
bash scripts/start-mind.sh          # production mode
```

It binds `127.0.0.1:8765` by default and **requires a credential in network-exposed
mode** — the security boundary is one decision, applied to every listener
([`scripts/security-boundary-check.sh`](scripts/security-boundary-check.sh)). Check which
mode you are in:

```bash
curl -s http://127.0.0.1:8765/health/live
```

The response carries `"mode"` and `"brain_available"`. In the default `stub` mode
`brain_available` is `false` and the real cycle does not run.

### From a fresh clone

```bash
bash scripts/fresh-clone-smoke.sh    # build, launch, query, then clean up
```

### Verifying it

```bash
# the targeted scopes — each with its own commit in the catalogue
./gradlew :matrix-core:test --tests "io.matrix.cognitive.*" --tests "io.matrix.knowledge.*" --rerun-tasks
./gradlew :matrix-brain-runtime:test --rerun-tasks
./gradlew :matrix-api-gateway:test --rerun-tasks

# the gates
bash scripts/quality-gate.sh
bash scripts/security-boundary-check.sh
bash scripts/w45-chain-isolation-check.sh
bash scripts/w45-cognitive-recovery-journey.sh
```

**Do not run `./gradlew test` for the whole repository without the owner's agreement** —
the `matrix-core` test JVM asks for 16 GiB, and two concurrent runs do not fit in the
machine's available memory (`AGENTS.md`, §Тестирование; the limits are tabulated in
[docs-v2/operations/RESOURCE-BUDGETS.md](docs-v2/operations/RESOURCE-BUDGETS.md)).

---

## 9. How engineers and researchers participate

The project is developed by one owner together with AI agents under a spec-driven
protocol; the rules are the same for people and for agents.

**Read first, in this order:**

1. [CONSTITUTION.md](CONSTITUTION.md) — the invariants and prohibitions. They are
   normative.
2. [AGENTS.md](AGENTS.md) — the working protocol.
3. [docs-v2/governance/AGENT-OPERATING-PROTOCOL.md](docs-v2/governance/AGENT-OPERATING-PROTOCOL.md)
   — the session initialisation, the task classification, the autonomy levels, the
   subagent protocol and the handoff format.
4. [docs-v2/governance/PROJECT-STATE.md](docs-v2/governance/PROJECT-STATE.md) — the current
   state, and what is blocked.

**The workflow.**

- A **feature** is a full specification cycle: specification → plan → tasks →
  implementation → acceptance against the specification's own criteria.
- A **bug fix** or a small change (≈30 lines) is a change with a test.
- An **experiment** is a hypothesis card in
  [docs-v2/research/HYPOTHESES.md](docs-v2/research/HYPOTHESES.md) *before* it runs
  (preregistration), and a report after — **whatever the outcome**. A refuted hypothesis
  is a result, not a failure, and it is indexed in
  [NEGATIVE-RESULTS-INDEX.md](docs-v2/research/NEGATIVE-RESULTS-INDEX.md).
- Every claim a document makes about the system must name the artefact that proves it.
  The vocabulary for that is the four-axis capability registry (§5).

**The rules that are not negotiable.** No randomness without a seed and no wall-clock or
LLM call on a decision path; every new class carries tests; a number without a reproducible
benchmark behind it is not published; and the forbidden vocabulary of
[`AGENTS.md`](AGENTS.md) and `CONSTITUTION.md` Article VI — including "AGI" and
"production-grade" — is not used to describe the system.

**Where to look for the history.** The wave records are in
[docs-v2/waves/](docs-v2/waves/) and in `docs-v2/engineering/W4*.md`; they are the record of
what was done and are not rewritten. The decisions are in
[docs-v2/governance/DECISION-REGISTER.md](docs-v2/governance/DECISION-REGISTER.md); the open
questions in
[docs-v2/governance/OPEN-QUESTIONS.md](docs-v2/governance/OPEN-QUESTIONS.md); the risks in
[docs-v2/governance/RISK-REGISTER.md](docs-v2/governance/RISK-REGISTER.md).

**Contributing.** [CONTRIBUTING.md](CONTRIBUTING.md) states the acceptance conditions.
[CODE_OF_CONDUCT](CODE_OF_CONDUCT) and [SECURITY](SECURITY) are in the repository root.

See [OD-048](docs-v2/governance/DECISION-REGISTER.md) for the available channels. There is no guaranteed response time.

---

## 10. Research documentation, license, citation

### The research body

[docs-v2/research/](docs-v2/research/) holds the hypothesis registers, the preregistration
protocols, the experiment reports and the syntheses;
[RESEARCH-INDEX.md](docs-v2/research/RESEARCH-INDEX.md) is its map and
[NEGATIVE-RESULTS-INDEX.md](docs-v2/research/NEGATIVE-RESULTS-INDEX.md) is the index of what
was refuted.

### The specifications

[`docs-v2/specifications/`](docs-v2/specifications/) holds the normative contracts, each
with its own status; the index is
[`docs-v2/specifications/INDEX.md`](docs-v2/specifications/INDEX.md).

### License

**GNU Affero General Public License v3.0** — the full text is in
[LICENSE](LICENSE). The project also states a policy of ethical use, and contribution is
accepted only with agreement to the Constitution's prohibitions.

### Citation

There is no `CITATION.cff` in this repository, and this README does not invent one. Cite the
repository itself, at the commit you used, and cite the artefact behind each claim:

```text
MATRIX — a deterministic neuro-symbolic core.
Repository: https://github.com/AlexanderNarbaev/agi
Commit:    <the commit you read>
Capability claims: docs-v2/architecture/CAPABILITY-REGISTRY.yml
Test evidence:     docs-v2/engineering/TEST-CATALOGUE.yml
```

If a result matters to your work, cite the **artefact** that carries it — the wave report,
the experiment report, the formal specification with its model-check output, or the
committed benchmark with its raw samples — not this README. Every such artefact names the
command that produced it.

---

**A last word on the evidence standard.** A skipped test is not a pass. A proposed feature
is not implemented. An isolated class is not a production capability. A blocked build is
not supported. A GPU is optional. An approved proposal is not a shipped one. Where this
README cannot point at an artefact, it says nothing — and where the artefact records a
negative result, that result is here too.
