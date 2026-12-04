# CRJ-01-EA — Evidence adjudication

**Status** · RESEARCH · Phase A reproduced · Phase B blocked on an owner decision · 2026-12-03 (Europe/Moscow)

## A. Baseline

GitHub reported protected `develop` at `e315e149ecc5d7b7b4a90468dd54944eb4714185`, merged PRs #99 and #100, and successful run `46412242396` at that SHA. Commands were `git ls-remote origin refs/heads/develop`, `gh api repos/AlexanderNarbaev/agi/branches/develop`, `gh pr view` for both PRs, and `gh run view 46412242396`. PR #99 retained the experiment and #100 reconciled the adjudication report and manifest. The checkout used for this session was a fresh detached worktree at the verified SHA. The primary checkout was on `feature/crj-01-consolidation-closed` at `e5290575` with a pre-existing modification to `.dsh-project-memory/admission-shadow.jsonl`.

The project snapshot describes EPISTEMIC-INTEGRITY and predates this baseline. The immediate research scope comes from the CRJ-01 dynamic-world preregistration §9, the latest merged HF evidence, and the owner mandate. The coordinator owns this bounded audit. The operating protocol reserves authorization-boundary changes for the owner and requires separate publication permission.

## B. Reproduction

P0 independently re-derived the fixture properties and returned PASS. The matched arms used the original family, frozen partitions, sealed-off evaluation positions and acquisition limits. They returned the same five reports at positions 2, 3, 4, 5, 3, respectively FALSE, TRUE, FALSE, TRUE, TRUE. Each produced five occurrences and four cases. Position 5 stayed UNRESOLVED, one candidate survived the admissible evidence used by the session and the family verdict was ABSENT. The faulted control's simulator places the true rule at position 3 and reports a persistent false positive at position 5.

The normal test ran seven passing tests and skipped the opt-in RED assertion. The RED invocation ran seven passing tests and failed exactly the expected assertion that a family verdict should exist while the held observation lacks review. The SPLIT fault is a separate negative result pinned by **passing** baseline assertions. It excluded the true rule in the included family without a discrepancy. The clean included-family control retained the true rule.

The committed, green and RED rows compare equal after dropping only the generated occurrence ID values. The raw files retain those IDs. The semantic comparison preserves every other field, including case and episode links, disposition, candidate counts and ledger events. See `evidence/crj01-ea/RESULTS.json` and the SHA-256 manifest there. The P0 checker reads the fixtures directly. The in-process HF test uses a scenario environment and fixture-derived family. The fixture truth is accessible to the test evaluator. The learner-facing environment returns observations and the family contains candidate rules. Production sources contain no HF fixture references. This is a public synthetic reproduction. Sealed independence and new witness isolation remain unverified.

## C. Reachability

| Production caller and contract | Implementation and authority | Durable state and consumer | Classification |
|---|---|---|---|
| Chain A workbench UI and `POST /v1/cognitive/observe` / `ObserveRequest` | `CognitiveResource.java:73` → `CognitiveService.java:518` → kernel. `AuthorizationFilter.java:61` applies the deployment write rule. | Key and payload fingerprint reach `IdempotencyRegistry.java:217`. Completed requests replay the original outcome. The registry recovers interrupted requests at line 284. | Served. The HF fixture calls the resource in-process. |
| Kernel probe acquisition → experiment → environment | `CognitiveKernel.java:1269,2939` checks probe authority when the policy is on and records the authorization. This grants acquisition within the task and probe limits. | Kernel records raw probe execution and world state, derives the canonical case and calls the workbench at lines 1395–1425. `KnowledgeWorkbench.java:1689` constructs source and evidence rows. `KnowledgeStore.java:4088` commits the occurrence and case standing. | Served observation machinery. HF world-model and adaptation policies are test-enabled and default off under CD-061/062. |
| Live hypothesis update → session application → candidate set | `MicroWorldSession.java:236–282` holds a settled contradiction. A SPLIT answer follows the ordinary apply path. `reclassify` at line 727 removes inconsistent candidates. | Kernel records probe revision and optionally a world-model version at lines 1433–1492. | Existing. Semantically insufficient as an independent-evidence gate. |
| Rebuild and inference → remembered observation constraints | `CognitiveKernel.java:672` → `MicroWorldCodec.java:246` reads the current **case** disposition. The session rebuilds from eligible cases. The solver/reference and fast path consume eligible evidence. Optional durable model repair reconstructs from that evidence at kernel line 1989. | Held and rejected observations are excluded by disposition. An accepted case applies as a canonical row across occurrences. Epoch and model revision constrain the optional model context, without authenticating evidence. | Served replay machinery. Occurrence-level review standing is absent from this projection. |
| DEV-enabled adaptation → observation, discrepancy, investigation and family event | `CognitiveKernel.java:1497–1529` records the held/unanimous discrepancy or family exhaustion. `adjudicateInvestigation` at line 2333 uses repeat, temporal contrast and settled predictions. The branch at line 2455 can emit a family-misspecification event on historical agreement against the prior. | The adaptation ledger records events and can establish an epoch/version. This logic trusts observations under its experiment model. It supplies no independent source adjudication. | Existing but insufficient for the EA certificate. The fixture's jointly admissible candidate calculation is research-only. |
| Review of a held occurrence | `KnowledgeWorkbench.java:1726` → `KnowledgeStore.java:4256`. Searches across tracked production sources found wrapper and store declarations and their internal delegation only. The decision's `resolvedBy` is supplied by the caller. | Append-only `observation_adjudication` plus transactional `observation_disposition` projection, keyed at canonical-case scope. There is no served review consumer of an occurrence-specific verdict. | Case writer exists but the review entry point is unreachable. Occurrence-specific authenticated adjudication is absent. |

The alternate model-narrowing surfaces are live apply, restored case projection, and optional version/epoch reconstruction and adaptation. Admitting a held row alone would leave SPLIT application and the adaptation assumptions intact. A family event or empty candidate set needs independently admissible supporting observations before it can serve as an EA certificate.

## D. Authority and independence

1. **Authority.** Chain A identifies a local requester as `local` and the configured network credential as `bearer`. This establishes the existing transport write boundary. Neither identity carries a registered adjudicator role or independently verifiable measurement scope. Probe authority authorizes a particular acquisition. Bridge rights authorize typed transfers and provide peer attribution. No production path connects either grant to this writer for independent occurrence review.
2. **Admissibility.** A decision needs a verifiable evidence reference that supports the specific reported value or a reason to invalidate that occurrence. Agreement with the prior, disagreement with it and a repeated report leave both explanations possible.
3. **Provenance.** The workbench writes a source and evidence link for an observation. Existing content provenance and revision applicability can support attribution and scope. The occurrence adjudication path has no structured failure-domain binding. Common instrumentation, calibration, supervision or upstream data can make otherwise distinct identities fail together. Unknown dependence must leave the witness unresolved.
4. **Compatibility.** Under a bounded family and a declared fault model, a family certificate needs an independently admitted set of observations with at least one contradiction for every candidate. The judgement applies to the tested family and scope. If the independent evidence only rebuts the primary channel, the occurrence can be excluded while the family remains unresolved.
5. **Applicability.** Bind the decision and evidence to an occurrence ID and its case, assignment, value, environment, epoch, model/family revision, principal and request identity. The existing record names the case, request, reviewer string and model revision. It carries no occurrence ID, independent evidence reference, environment or epoch and does not verify authenticated identity or revision applicability. An occurrence row retains event identity and the session's original disposition. A case-level review changes the case-wide projection and therefore cannot express opposite decisions for occurrences sharing one case.

The minimum future route should reuse the Chain A writer and cognitive consumer architecture, gated by an owner-approved authority and an explicitly occurrence-scoped contract. An existing writer's equality-based idempotence and transition rules are useful precedents. Their applicability to a new scope is an owner-approved design decision. Case identity should remain the canonical assignment/outcome identity. A future projection must count a canonical assignment/outcome only when an applicable, admitted occurrence supports it, and preserve support from other independent accepted occurrences when one is rejected. No production authority design is approved here.

## E. Implementation

No runtime changes. Phase C stopped because the inspected contracts supply neither independent authority nor occurrence-scoped review. This record and its evidence files are the only additions. No Stage 2 or CAULDRON execution.

## F. Experimental arms

| Arm | Result | Evidence |
|---|---|---|
| A · Wrong prior, valid channel | Baseline reproduced. Held occurrence unresolved. Served acceptance blocked. | BASELINE-ROWS.json |
| B · Correct family, persistent fault | Baseline reproduced. Same history and no family verdict. Independent rejection or acceptance policy untested. | BASELINE-ROWS.json |
| C · No independent evidence | Baseline repeated a probe, added an occurrence to the same case and left Stage 1 unresolved. | green.xml and BASELINE-ROWS.json |
| D · Clean included family | Existing test retained the true rule. The committed fixture emits no standalone D rows. | green.xml and RESULTS.json |
| E · Corrupted SPLIT | RED condition reproduced. Wrong answer applied, true rule excluded and no discrepancy. | green.xml and BASELINE-ROWS.json |
| F · Shared failure domain | Distinct-identity control not executed. Same-channel repetition is covered in C. | RESULTS.json |
| G · Authorization/context | Existing authorization-filter and case-decision tests ran. Occurrence binding, stale revision, environment and epoch checks require the missing review route. | regression XML and durability.xml |
| H · Durability | Case decisions and generic HTTP process recovery verified separately. Served occurrence adjudication and family verdict replay remain unverified. | durability.xml, recovery.log |

The frozen instrument supplies raw per-occurrence identifiers and original disposition. It does not emit independent source/failure-domain assertions or full per-row context bindings. That is a measurement limit and a prerequisite for the future acceptance records.

## G. Verification

| Command | Result | Evidence |
|---|---|---|
| `python3 scripts/hf-p0-check.py --json /tmp/crj01-ea-e315e149/p0.json` | P0 PASS | p0.json, p0.txt |
| `CRJ01_HF_ROWS_PATH=/tmp/crj01-ea-e315e149/rows.json ./gradlew :matrix-core:test --tests io.matrix.cognitive.HypothesisFormationServedTest --tests io.matrix.knowledge.ObservationDispositionDurabilityTest` | HF 7 passed, 1 skipped. Store 18 passed. Exit 0. | green.xml, durability.xml, green.log |
| `CRJ01_HF_RED=true CRJ01_HF_ROWS_PATH=/tmp/crj01-ea-e315e149/red-rows.json ./gradlew :matrix-core:test --tests io.matrix.cognitive.HypothesisFormationServedTest` | 7 passed, 1 expected failure, exit 1. | red.xml, red.log |
| `./gradlew :matrix-core:test --tests io.matrix.cognitive.CognitiveContradictionDurabilityTest --tests io.matrix.api.AuthorizationFilterTest :matrix-core:quarkusBuild` | 13 cognitive and 8 authorization tests passed. Package build succeeded. | regression XML and regression.log |
| `W45_SKIP_BUILD=1 W45_KEEP=1 bash scripts/w45-cognitive-recovery-journey.sh` | 37 checks, 0 failed. Packaged loopback HTTP, real SIGKILL, and restart against disposable SQLite. Before-write retry, indeterminate partial replay and completed replay are covered. | recovery.log |
| `bash scripts/formal-gate.sh` | 15 specifications passed. These specifications provide baseline coverage. | formal.log |
| `bash scripts/w45-chain-isolation-check.sh` | 32 checks, 0 failed. Initial skip-build attempt lacked compiled Chain B classes. The normal build was used for the rerun. | isolation.log, isolation-skip-build.log |

The HF fixture calls the JAX-RS resource directly, outside the transport filter. The general authorization assertions are filter-level. The full network-exposed security demonstration, the full module regression suite and a deployment-based adjudication acceptance run were outside the verified scope. No changes were made to the security boundary. The original RED XML is kept independently of subsequent Gradle runs.

## H. Gates

**Stage 1 `UNRESOLVED`.** The matched histories are observationally equivalent under the supplied channel model. An independent witness bound to the occurrence and applicable context is missing.

**Stage 2 `UNRESOLVED` and closed.** No acceptance experiment establishes a working route. The SPLIT control independently demonstrates an unsafe exclusion. No new hypothesis-formation capability has been established.

## I. Git, evidence and telemetry

Handoff identity · CRJ-01-EA · 2026-12-03 · starting and ending commit `e315e149ecc5d7b7b4a90468dd54944eb4714185` · detached worktree. The status report and `evidence/crj01-ea/` are uncommitted. No push or merge. The evidence directory contains the per-arm result index, data, JUnit XML, execution logs and hashes. To resume, first run `git status --short --branch` in this worktree and verify `sha256sum -c MANIFEST.sha256` from the evidence directory.

Resource discovery commands `nproc`, `free -h`, `df -h .`, `ps`, `java -version` and `dsh --version` observed 32 logical CPUs, 46 GiB available memory, 166 GiB free disk, no competing Gradle test executor and Temurin 25.0.5.1. Timed build/test and gate logs provide elapsed costs. The Gradle wrapper's maximum RSS does not represent daemon or JVM aggregate memory. No comparative performance benchmark was run.

## J. Owner decision and scientific limit

**Production option:** name an admissible measurement authority, its allowed environments, the evidence it can attest, the independently assessable failure model and revocation/supersession conditions. Approve the occurrence-specific binding and projection requirements for the existing Chain A writer and consumer. This extends the trust boundary and requires explicit owner authorization.

**Research option:** authorize a separately isolated witness producer for this fixture only, with declared independent failure domains and an evaluator isolated from learner input. This can test the bounded identifiability claim and preserve the budgets. Its success would be evidence for that laboratory assumption only. The fixture already reproduces what happens when a second piece of evidence is unavailable.

Under either option, an attestation signature establishes attribution. Independence additionally requires justified separation against the faults under test. A stable world and matching assignment/epoch/revision are applicability assumptions. A trustworthy witness set rules out all family members only within the declared family and fault model. The unsafe SPLIT path and any adaptation-based family certificate require the same admissibility standard. Before CAUSAL-REASONING and CAULDRON, obtain independent admissible occurrence evidence, show the matched policy prevents false certification, close or isolate the SPLIT failure within the acceptance gate, and independently verify context checks and recovery. This session introduced no authority or runtime capability.

### Telemetry and document verification addendum

One bounded DeepSeek Harness 0.2.2-rc.5 headless specialist invocation used read-only mode to check authority independently of the baseline test run. The stream ended with `flush on a closed handle` and no final review. Its ten completed step records sum to 57,444 reported input, 6,137 output and 364,160 cache-read tokens. The categories are reported separately. Root token counters, provider model and actual MiniMax Token Plan consumption were unverified. No retry or duplicate remote specialist assignment was made. See `evidence/crj01-ea/DSH-TELEMETRY.json`. The local evidence window from starting Gradle to retaining the handoff was approximately five minutes. It measures this stopped, narrower audit and is not directly comparable with the previous 70.5-minute end-to-end run.

Measured wall time was 32.52 s normal targeted build/test, 6.68 s RED rerun, 11.44 s regression and package build, 17.16 s process recovery, 19.53 s formal gate, and 16.76 s isolation with the missing Chain B build. The logs retain the executed timings. No full build repetition was needed. The isolation gate performed the module builds needed for its scope.

The registry, project-state and test-catalogue validators exited zero. The link checker exited zero with no strict failures and reported repository-wide advisory defects and external references. The evidence keeps its summary. The normative registers remain outside this research-only handoff.
