# MATRIX — OPEN QUESTIONS

**Status:** `CANONICAL` · **Date:** 2026-11-07
**The machine-readable snapshot of this register** is
`docs-v2/engineering/W46-OPEN-QUESTIONS.csv` — the W46.0 audit's evidence. **This document is
the register of record.** When the two disagree, this document is authoritative.

**The rule:** *do not convert an unanswered question into a fact.* Every record keeps the
competing explanations alive until an experiment or an owner decision settles it — and it says
which.

---

## The register at a glance

| the id | the type | the question | the owner decision | the status |
|---|---|---|---|---|
| Q-W46-01 | architecture-decision | Should the workspace replacement flag stay the query parameter ?replace=true, or become the body field replaceExisting: true named by the W46 target contract? | no | CLOSED |
| Q-W46-02 | product-decision | Should the workspace reload get a dry-run or preview mode that names what would be replaced? | no | CLOSED |
| Q-W46-03 | architecture-decision | What exactly may a workspace replacement erase? Today it erases the evidence of an observation while keeping the case, the disposition and the adjudication history. | no | CLOSED |
| Q-W46-04 | engineering-uncertainty | Does the writer guard admit two writers when the database is reached through two different paths, one of them a symlink? | no | OPEN |
| Q-W46-05 | missing-implementation | How is the canonical knowledge database backed up and restored as a whole? | no | OPEN |
| Q-W46-06 | engineering-uncertainty | What is the actual total test population, given that the full matrix-core suite is never run here? | **yes** | OPEN |
| Q-W46-07 | missing-measurement | Does the GPU actually accelerate anything in MATRIX, and which workload? | no | CLOSED |
| Q-W46-08 | engineering-uncertainty | What is the real concurrency envelope of the build on this machine? | no | OPEN |
| Q-W46-09 | architecture-decision | Which document is the single source of truth for the current state, and what is the fate of SESSION.md and state.yaml? | no | OPEN |
| Q-W46-10 | architecture-decision | Is the capability registry one machine-readable file with a multi-axis status model, and what happens to the two existing registries? | no | OPEN |
| Q-W46-11 | missing-implementation | Is there a link checker, and what does it find in the whole document graph? | no | OPEN |
| Q-W46-12 | engineering-uncertainty | Is the six-cycle truth (two serving paths inside chain A) reflected everywhere it needs to be? | no | OPEN |
| Q-W46-13 | product-decision | What is the retention policy for the append-only observation, adjudication and request-event histories? | no | CLOSED |
| Q-W46-14 | engineering-uncertainty | Does the project still need the gateway's JAX-RS facade and the stub cycle it mounts? | no | OPEN |
| Q-W46-15 | process | How does a session resume after a context loss, without repeating the archaeology? | no | OPEN |
| Q-W46-16 | architecture-decision | The fifteenth TLA+ specification (docs-v2/tla/FederationConsensus.tla) is neither gated by the formal gate nor registered in the specification map: should it move into formal/ and be gated, or be withdrawn? | no | CLOSED |
| Q-W46-17 | engineering-uncertainty | docs-v2/quality/OPEN-DECISIONS.md contradicts itself: the top section declares D1-D8 closed while the bodies of those same entries still read as open. Which is the truth? | no | OPEN |
| Q-W46-18 | product-decision | Two proposals have hung for months with no decision: PR-002 (the weekly CI smoke) and PR-006 (the WAL split). Should they be given a deadline, or rejected? | no | CLOSED |
| Q-W46-19 | engineering-uncertainty | The hypothesis register references eleven identifiers that it never declares. Should they be declared, or should the references be removed? | no | OPEN |
| Q-W46-20 | engineering-uncertainty | The DESIGN and SPEC series were renumbered, and eleven normative references still carry the pre-renumbering names (for example SPEC-008-autonomy-impulses, SPEC-009-decentralized-digests, DESIGN-07-consolidation-cycle, DESIGN-08-hierarchical-memory). Should the references be rewritten to the current names, or should the missing subjects be written? | no | CLOSED |
| Q-W46-21 | engineering-uncertainty | The migration from the v1 tree to docs-v2 removed the tree, and 41 references to it survive in the historical and the current documents (docs/spec/, docs/research/, docs/GLOSSARY.md, data/smoke-old, the archive tarball). Should they be pointed at the v2 equivalents, or marked as the removed tree? | no | OPEN |
| Q-W46-22 | operational-blocker | The harness reads its skills from `.agents/skills/`, `.dsh/skills/` and the user directories — NOT from `.opencode/skills/`. The repository's 27 packages there are invisible to a session (25 arrive through byte-identical mirrors, `coprocessor` through a mirror with 13 extra lines, `matt-pocock` not at all). Should the four recommended MATRIX skills be registered in the harness's trigger table (`src/lib/53-auto-skills.sh` and its mirror), or is the directory enough? | no | CLOSED |
| Q-W46-23 | operational-blocker | Four skill packages declare a name that does not match their directory (`seatch-first`→`search-first`, `scientific-thinking-scholar-evaluation`→`scholar-evaluation`, `plan.retired-backup`→`plan`, and `matt-pocock` without a root SKILL.md). Should they be corrected? | no | CLOSED |
| Q-W49-01 | architecture-decision | The public site is built from `main`, which now carries W49 (the squash `79045c57`) and is behind `develop` by the W50 work. Should `main` be moved again at every wave, or should the site publish from `develop` through a reviewed path? | **yes** | OPEN |
| Q-W49-02 | product-decision | Should the recommended repository description and topic tags be applied, and should GitHub's private vulnerability reporting be enabled (there is no private channel today)? | **yes** | OPEN |
| Q-W49-03 | architecture-decision | Who are the authors, in what order, and is a formal release wanted? Without them a `CITATION.cff` could only carry invented values, so the citeable unit is a versioned commit for now. | **yes** | OPEN |
| Q-W49-04 | product-decision | Which of the two ready publication candidates goes first: B (evidence-preserving state and recovery) or C (workload-dependent CPU/CUDA acceleration)? | **yes** | OPEN |
| Q-W49-05 | operational-blocker | The native build needs more than 8 GB of heap and more than GitHub's 16 GB runner, and PDFBox's optional BouncyCastle module is missing. Is a larger runner acceptable, and should MATRIX carry BouncyCastle? | **yes** | OPEN |
| Q-W49-06 | architecture-decision | The static-analysis gate produces no evidence because the pinned engine cannot read Java 25 bytecode; the engine that can reports 1 414 findings, 981 of them `EI_EXPOSE_REP*`. What is the policy for those categories — fix, exclude, or accept? | **yes** | OPEN |
| Q-W50-01 | architecture-decision | The corpus embeds CC BY-SA 4.0 Wikipedia extracts inside an AGPL-3.0 repository. The texts are verbatim and unmodified and the per-file manifest records the attribution, but does the repository's own licence interact with the share-alike of the quoted texts? | **yes** | OPEN |
| Q-W50-02 | missing-implementation | The import stores the source text as the source excerpt, and the audit trace of an imported claim does not carry the byte offset of the quoted span. Must the trace carry it? | no | OPEN |
| Q-W50-03 | missing-implementation | The Workbench status route reports the database path and its size but leaves the workspace list and the counts empty. Must it report the workspace the demonstrator itself created? | no | OPEN |
| Q-CDP-01 | architecture-decision | Can a cycle of checked inferences with no independent premise support the first answer, lesson or grade? | **yes** | OPEN |

---

## The records

### Q-W46-01 — Should the workspace replacement flag stay the query parameter ?replace=true, or become the body field replaceExisting: true named by the W46 target contract?

- **type**: architecture-decision
- **why it matters**: The flag is the consent boundary of a destructive operation. Its shape decides whether the existing callers keep working.
- **what is known**: The intent is implemented: a non-empty workspace is refused without the explicit consent, and a snapshot is taken in the same transaction. The implemented shape is a query parameter named replace; the W46 directive names a body field named replaceExisting. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-026 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: LearningWorkbenchResource.java:160 (@QueryParam(\replace\") @DefaultValue(\"false\") boolean replace); the refusal body names the parameter at :174"
- **competing explanations**: (a) the directive's wording is descriptive and the shape does not matter; (b) the directive prescribes an exact contract and the shape does matter; (c) the shape was chosen in W45.2 without asking, and asking is still owed
- **available experiments**: A contract note in the ADR and either a compatibility shim (accept both) or a deprecation path for the query parameter
- **cost of resolving**: One small wave: a resource change, a test, a note
- **risk of not resolving**: A destructive operation whose consent parameter may not be the one the owner has in mind
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-026
- **status**: CLOSED

### Q-W46-02 — Should the workspace reload get a dry-run or preview mode that names what would be replaced?

- **type**: product-decision
- **why it matters**: The W46 target contract asks for it. Without it a caller can only learn what a replacement would erase by reading the tables.
- **what is known**: The refusal message names the flag, and the snapshot of a previous replacement is inspectable programmatically through store.workspaceSnapshots(workspaceId). There is no preview endpoint and no dry-run parameter. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-027 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: LearningWorkbenchResource.java:160-190 (the refusal and the response); W45.2-STATUS.md section 2, decision 3
- **competing explanations**: (a) a preview is worth a new HTTP surface; (b) the refusal plus the programmatic inspection is enough; (c) a preview that is not atomic with the replacement can lie
- **available experiments**: A preview parameter that runs the same emptiness check and the same table census without writing
- **cost of resolving**: One small wave: a resource change plus a test
- **risk of not resolving**: A caller must guess what a destructive operation will destroy
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-027
- **status**: CLOSED

### Q-W46-03 — What exactly may a workspace replacement erase? Today it erases the evidence of an observation while keeping the case, the disposition and the adjudication history.

- **type**: architecture-decision
- **why it matters**: The erasure set predates the observation tables, so a replacement leaves a decision whose evidence is gone. Either the observations belong to the workspace, or they do not.
- **what is known**: The erasure set is the ten tables of KnowledgeStore.java:1535-1536. observation_occurrence, observation_disposition, observation_adjudication and epistemic_case are not in it. The W45.2 decision preserved the contradiction history and the adjudication history deliberately. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-025 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: KnowledgeStore.java:1534-1540; W45.2-CAPABILITY-DELTA.md section 1, the row on the contradiction history
- **competing explanations**: (a) the observations are the workspace's content and must be erased with it; (b) the observations are the system's own record and must be preserved with their evidence; (c) the observation's evidence must move out of the erased tables
- **available experiments**: A decision, then either an erasure-set change or an observation-evidence relocation, with a migration test
- **cost of resolving**: One small wave plus a migration
- **risk of not resolving**: An epistemic record that survives its own evidence, and a destructive operation whose scope is undefined
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-025
- **status**: CLOSED

### Q-W46-04 — Does the writer guard admit two writers when the database is reached through two different paths, one of them a symlink?

- **type**: engineering-uncertainty
- **why it matters**: The W46 target contract names path aliases and symlinks explicitly. The guard normalises the path but does not resolve it.
- **what is known**: WriterLock.java:145 and :159 use databaseFile.toAbsolutePath().normalize(). normalize() collapses . and .. but does not resolve symbolic links. Two aliases therefore yield two lock files. **One guard of the same class was fixed on 2026-11-13**: the dispatch store's own guard (`io.matrix.cognitive.distributed.DistributedTaskResource`) compared the spelled paths of the knowledge file and of the dispatch file, so a symlinked alias of the knowledge database was not caught; it now resolves the path (the directory part through `toRealPath()`, the last element through `readSymbolicLink`, bounded at 16 hops) before it compares, and `TwoWritersOnOneDatabaseTest` holds it. **That guard is not this question's guard** — `WriterLock` still resolves nothing, and the question stays open
- **evidence**: WriterLock.java:145; WriterLock.java:159; the D4 target contract in the W46 directive; the dispatch guard's own fix of 2026-11-13 and its test (`matrix-core/src/test/java/io/matrix/cognitive/distributed/TwoWritersOnOneDatabaseTest.java`)
- **competing explanations**: (a) the deployment always uses one canonical path and the risk is theoretical; (b) a symlinked data directory is a normal deployment and the risk is real
- **available experiments**: A test that opens the same database through a symlink and through its target and asserts that the second writer is refused
- **cost of resolving**: One small defect fix plus a test
- **risk of not resolving**: Two writers on one database, which is exactly the condition the guard exists to prevent
- **owner decision required**: no — the contract is already approved; this is a defect inside it
- **dependencies**: none
- **status**: OPEN

### Q-W46-05 — How is the canonical knowledge database backed up and restored as a whole?

- **type**: missing-implementation
- **why it matters**: The W46 acceptance criteria require the backup and recovery procedures to be discoverable. The runbook has no backup procedure at all.
- **what is known**: There is no file-level backup: the SQLite backup API (BackupManager, VACUUM INTO) appears nowhere in the production sources. The only recovery mechanisms are the per-workspace logical snapshot and the per-request idempotency recovery.
- **evidence**: grep for backup/ / BackupManager / VACUUM INTO over matrix-*/src/main returns nothing in the knowledge or cognitive store; docs-v2/operations/RUNBOOK.md contains no occurrence of backup, restore or snapshot
- **competing explanations**: (a) the snapshot is sufficient for the realistic failure modes; (b) a file-level backup is needed for corruption and for a bad migration; (c) both are needed
- **available experiments**: A backup command that uses SQLite's own mechanism, a restore drill into a temporary copy, and a runbook section
- **cost of resolving**: One wave: a script, a drill, a runbook section
- **risk of not resolving**: A corruption or a bad migration that cannot be undone
- **owner decision required**: no — a runbook procedure is inside the agent's remit
- **dependencies**: none
- **status**: OPEN

### Q-W46-06 — What is the actual total test population, given that the full matrix-core suite is never run here?

- **type**: engineering-uncertainty
- **why it matters**: Every test claim in the documentation is a claim about a scope, and a reader needs to know what was not run.
- **what is known**: W44 recorded 9816 executions with 24 failures across nine GraalVM-dependent classes. W45.2 ran four targeted scopes totalling 3100 executions. The native-image classes cannot run at all: the GraalVM tooling is absent and matrix-core/build/native has never existed on this host.
- **evidence**: W44-CLAIM-EVIDENCE.csv; W45.2-TEST-REPORT.md section 1; the absence of the GraalVM tooling
- **competing explanations**: (a) the full suite is feasible on this machine and only the convention forbids it; (b) it is feasible but slow and OOM-prone, which is why the convention exists; (c) it is not feasible and the per-scope baselines are the right model
- **available experiments**: A resource estimate, then the owner's approval, then one run on a quiet machine with the native-image classes excluded
- **cost of resolving**: A resource estimate and one run
- **risk of not resolving**: Test claims that cannot be checked against a total
- **owner decision required**: YES — a full-suite run needs the owner's approval per the directive
- **dependencies**: the resource budget of W46.3
- **status**: OPEN

### Q-W46-07 — Does the GPU actually accelerate anything in MATRIX, and which workload?

- **type**: missing-measurement
- **why it matters**: The directive requires the historical GPU claims to be resolved rather than generalised. A configured provider is not proof of execution.
- **what is known**: The historical EXP-009 results are retained. The hardware probe and the ONNX provider discovery are being re-established in W46.0 (investigation T4). The models must be present on disk for an inference to run at all. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-028 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: the W46.0 hardware report, once T4 reports
- **competing explanations**: (a) the GPU is used by ONNX Runtime and is measurably faster for the model MATRIX ships; (b) it is available but the models are absent, so nothing runs; (c) it is used only by an external experiment
- **available experiments**: Load the shipped model with ONNX Runtime, print the actual providers, and compare an equivalent workload on the CPU and the GPU
- **cost of resolving**: One session of measurement, plus the models on disk
- **risk of not resolving**: A GPU claim that no one can reproduce
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: the presence of the models; the implementation: OD-028
- **status**: CLOSED

### Q-W46-08 — What is the real concurrency envelope of the build on this machine?

- **type**: engineering-uncertainty
- **why it matters**: The resource budget must say how many heavy builds may run at once. A previous wave was destabilised by two concurrent Gradle builds in one module.
- **what is known**: The machine has 32 logical CPUs and a large RAM, but the RAM is shared with the co-resident services and the harness. One build's resident cost has not been measured.
- **evidence**: the W46.0 hardware report, once T4 reports
- **competing explanations**: (a) two builds are safe; (b) one build is safe and two race on the build directory; (c) the limit is the disk, not the memory
- **available experiments**: Measure the resident memory and the wall time of one clean compile with the daemon sampled, then try two concurrently
- **cost of resolving**: One measurement session
- **risk of not resolving**: A wave that produces sixteen spurious failures and looks like a regression
- **owner decision required**: no
- **dependencies**: none
- **status**: OPEN

### Q-W46-09 — Which document is the single source of truth for the current state, and what is the fate of SESSION.md and state.yaml?

- **type**: architecture-decision
- **why it matters**: A new agent must find the current state in one place. Today there are at least four candidates of different ages.
- **what is known**: SESSION.md is 7885 lines and last describes the W43 era; state.yaml is dated 2026-08-10 and says status init; docs-v2/engineering/PLAN.md predates W45.2; the W45.2 status document describes one wave, not the project.
- **evidence**: SESSION.md (7885 lines); state.yaml (2026-08-10); docs-v2/engineering/PLAN.md
- **competing explanations**: (a) one canonical current-state document, generated from the repository and the registry; (b) a hand-written document kept in step; (c) both, with the generated one checked by the validator
- **available experiments**: Build the document, then the validator that checks its commit reference against HEAD
- **cost of resolving**: One wave
- **risk of not resolving**: Every new session re-derives the state, which is the cost this whole wave exists to remove
- **owner decision required**: no — the structure is proposed in W46.1 for the owner to approve
- **dependencies**: the document registry
- **status**: OPEN

### Q-W46-10 — Is the capability registry one machine-readable file with a multi-axis status model, and what happens to the two existing registries?

- **type**: architecture-decision
- **why it matters**: The directive forbids a single green tick and requires the implementation, integration, verification and operational statuses to be separable.
- **what is known**: Two registries exist: docs-v2/architecture/CAPABILITY-REGISTRY.md and docs-v2/engineering/W44-CAPABILITY-REGISTRY.md. Both predate W45.0, W45.1 and W45.2 and therefore describe a system that no longer exists.
- **evidence**: the two files; W46-CAPABILITY-RECONCILIATION.csv for the per-capability findings
- **competing explanations**: (a) one YAML registry with a validator, the other two marked superseded with pointers; (b) evolve the existing Markdown registry in place; (c) keep both and reconcile them by hand
- **available experiments**: Build the registry from the reconciliation table, then the validator
- **cost of resolving**: One wave plus the validator
- **risk of not resolving**: A capability picture that the code contradicts — the defect this wave exists to remove
- **owner decision required**: no — but the W46.1 structure is presented for approval
- **dependencies**: the capability reconciliation
- **status**: OPEN

### Q-W46-11 — Is there a link checker, and what does it find in the whole document graph?

- **type**: missing-implementation
- **why it matters**: Three current documents already point at a WAL.md that does not exist. The number of broken references is unknown.
- **what is known**: The W46.0 audit (investigation T3) counts the broken local links, the broken anchors and the duplicate identifiers across the tree.
- **evidence**: the W46.0 document audit
- **competing explanations**: (a) a small number of defects, quickly repaired; (b) a large number, which changes the size of the consolidation
- **available experiments**: Run the checker, then decide the repair wave's scope
- **cost of resolving**: One investigation, already in flight
- **risk of not resolving**: Broken references that mislead every reader, and no tool to catch the next one
- **owner decision required**: no
- **dependencies**: none
- **status**: OPEN

### Q-W46-12 — Is the six-cycle truth (two serving paths inside chain A) reflected everywhere it needs to be?

- **type**: engineering-uncertainty
- **why it matters**: The W44 cycle map names five. The code has six. Any document that lists the cycles and is read by a new agent is now wrong in the same way the ADR was.
- **what is known**: ADR-W45.2-01 and the io.matrix.api.CanonicalEntryPoint declaration name both chain A serving paths. The historical W44 documents still say five, which is correct for the moment they were written and must not be rewritten.
- **evidence**: ADR-W45.2-01-canonical-entry-point.md section 2.1; W44-COGNITIVE-CYCLE-MAP.md
- **competing explanations**: (a) the correction lives only in the superseding document, which is enough; (b) the current navigation must point at the superseding document so the old one is not read as current
- **available experiments**: The document registry marks the W44 map HISTORICAL and names its successor; the index points at the successor
- **cost of resolving**: Small
- **risk of not resolving**: The same error the W44 ADR made, reappearing in a reader who starts from the old map
- **owner decision required**: no
- **dependencies**: the document registry
- **status**: OPEN

### Q-W46-13 — What is the retention policy for the append-only observation, adjudication and request-event histories?

- **type**: product-decision
- **why it matters**: They grow without bound by design. A long-running deployment needs a policy, and the policy must not be a silent deletion of evidence.
- **what is known**: Nothing prunes them today. The design intent was append-only durability, and the W45.0/W45.1 waves made that explicit. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-029 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: the table definitions in CognitiveStore and KnowledgeStore; R-W46-18
- **competing explanations**: (a) unbounded is right for an audit trail and the volume is negligible; (b) a policy is needed before a long deployment
- **available experiments**: A measurement of the growth per request, then a decision
- **cost of resolving**: A measurement
- **risk of not resolving**: An audit trail that eventually exhausts the disk, or a silent deletion of evidence
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-029
- **status**: CLOSED

### Q-W46-14 — Does the project still need the gateway's JAX-RS facade and the stub cycle it mounts?

- **type**: engineering-uncertainty
- **why it matters**: They are unmounted, but they exist and someone could mount them. The isolation gate censuses them so that a mount would be visible.
- **what is known**: The facade constructs StubBrainCycle; ADR-2026-10-26-002 records it as unmounted; the W45.2 gate prints the nine annotated chain B routes.
- **evidence**: ADR-2026-10-26-002; the gate's route census
- **competing explanations**: (a) keep it, censored, as a placeholder for a future gateway; (b) remove it; (c) leave it and stop thinking about it
- **available experiments**: A decision, then either a removal or a permanent census rule
- **cost of resolving**: Small
- **risk of not resolving**: Nothing — the gate already makes the risk visible
- **owner decision required**: no — but a removal would be a Level 2 change
- **dependencies**: none
- **status**: OPEN

### Q-W46-15 — How does a session resume after a context loss, without repeating the archaeology?

- **type**: process
- **why it matters**: This is the objective of the wave: MATRIX must stop depending on the memory of the previous agent.
- **what is known**: The W46.3 deliverables are the agent operating protocol, the session-handoff template, the document registry and the validators. The W45.2 wave already produced one example of a complete handoff.
- **evidence**: the W46.3 plan; the W45.2-STATUS.md as the worked example
- **competing explanations**: (a) a protocol plus a bootstrap block; (b) a protocol plus the validators that check it; (c) both
- **available experiments**: Build the protocol, then the bootstrap block in the final report, then the validators
- **cost of resolving**: One wave
- **risk of not resolving**: Every session repeats the work of the last one — the cost the wave exists to remove
- **owner decision required**: no
- **dependencies**: the document registry and the capability registry
- **status**: OPEN

### Q-W46-16 — The fifteenth TLA+ specification (docs-v2/tla/FederationConsensus.tla) is neither gated by the formal gate nor registered in the specification map: should it move into formal/ and be gated, or be withdrawn?

- **type**: architecture-decision
- **why it matters**: The capability registry's C-01c claim is '9 TLA+ specs, model-checked in CI'. The truth is 14 model-checked of 15 on disk, and the fifteenth is an orphan. A specification that is not gated is not verified, and a claim that counts it is wrong.
- **what is known**: The formal gate checks 14 specifications; docs-v2/tla/FederationConsensus.tla is outside formal/ and outside formal/spec-implementation-map.yml, which explicitly says it is not formal/Consensus.tla. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-030 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: docs-v2/architecture/CAPABILITY-REGISTRY.yml (the C-01c row); ls formal/*.tla = 14; ls docs-v2/tla/ = 1
- **competing explanations**: (a) the file is a draft that was never adopted and should be withdrawn; (b) it is a real specification that was filed in the wrong directory; (c) it duplicates formal/Consensus.tla and should be deleted
- **available experiments**: Move the file into formal/ and add it to the spec map and to the gate, or withdraw it with a note. A move changes the gate's scope; a withdrawal changes the claim.
- **cost of resolving**: one wave: a move plus a map entry, or a withdrawal note
- **risk of not resolving**: the published formal-verification count stays wrong, and an ungated specification reads as verified
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-030
- **status**: CLOSED

### Q-W46-17 — docs-v2/quality/OPEN-DECISIONS.md contradicts itself: the top section declares D1-D8 closed while the bodies of those same entries still read as open. Which is the truth?

- **type**: engineering-uncertainty
- **why it matters**: The decision register followed the top section, so eight rows in the canonical register inherit an assumption that the source document does not support.
- **what is known**: The top section was written later and the entries below were not updated. The register's rows cite the top section as the evidence.
- **evidence**: docs-v2/quality/OPEN-DECISIONS.md (the 'CLOSED decisions' section against the entries below it); docs-v2/governance/DECISION-REGISTER.md (the rows that depend on it)
- **competing explanations**: (a) the top section is right and the bodies are stale prose; (b) the bodies are right and the top section was written optimistically; (c) some of the eight were closed and some were not
- **available experiments**: Compare each entry against the wave that claims to have closed it and against the code. The repair is an annotation of the source document, not a rewrite.
- **cost of resolving**: one small wave: a per-entry check and an annotation
- **risk of not resolving**: eight register rows rest on an unverified assumption
- **owner decision required**: no - the repair is an annotation, and the file is not protected
- **dependencies**: none
- **status**: OPEN

### Q-W46-18 — Two proposals have hung for months with no decision: PR-002 (the weekly CI smoke) and PR-006 (the WAL split). Should they be given a deadline, or rejected?

- **type**: product-decision
- **why it matters**: A proposal that is neither accepted nor rejected is a permanent open question, and the decision register grows a row every wave that re-lists it.
- **what is known**: PR-006's first two phases are done (SPEC-014 exists, scripts/extract-waves.py exists) and the third is not (there is exactly one wave-*.md in docs-v2/waves/). PR-002's weekly smoke is referenced by a CI job that the audit could not confirm green. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-032 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: docs-v2/governance/DECISION-REGISTER.md (the PR-002 and PR-006 rows); docs-v2/proposals/RFC-weekly-ci-smoke.md; docs-v2/proposals/PROPOSAL-wal-split-wave-based-architecture.md
- **competing explanations**: (a) they should be adopted; (b) they should be rejected and the documents archived; (c) they should be given a deadline and re-examined at the next wave
- **available experiments**: A decision; or a deadline recorded in the register with the wave at which it is re-examined.
- **cost of resolving**: one owner decision
- **risk of not resolving**: the register accumulates rows that no one will ever resolve, and a reader cannot tell an open question from an abandoned one
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-032
- **status**: CLOSED

### Q-W46-19 — The hypothesis register references eleven identifiers that it never declares. Should they be declared, or should the references be removed?

- **type**: engineering-uncertainty <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **why it matters**: Eleven hypotheses are cited by designs, specifications and experiment reports as if they existed, and no register declares them. A reader cannot tell whether the hypothesis was lost, renamed, or never written. The eleven are: H-012, H-014, H-016, H-017, H-018, H-021, H-023, H-024, H-036, H-097, H-098. <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **what is known**: The W46.2 link checker found the references: they are undefined identifiers, and each one is now marked with an explicit no-id exemption rather than silently repaired. The two registers are docs-v2/research/HYPOTHESES.md and docs-v2/research/HYPOTHESES-NEW.md. <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **evidence**: docs-v2/governance/OPEN-QUESTIONS.md (this record); the markers <!-- no-id: ... --> in the eleven citing documents <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **competing explanations**: (a) the hypotheses exist in a register that was never committed; (b) they were renamed when the register was renumbered; (c) they were planned and never written <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **available experiments**: Search the git history for the identifiers; if they are absent everywhere, decide whether to declare them or to strike the references. Declaring a hypothesis that was never tested would be fabricating evidence, so the default is to strike the reference. <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **cost of resolving**: one wave: a history search and then a decision per identifier <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **risk of not resolving**: eleven dangling references stay in the normative documents, and a reader who trusts a citation cites a hypothesis that does not exist <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **owner decision required**: no - unless the owner wants the hypotheses reconstructed <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **dependencies**: none <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->
- **status**: OPEN <!-- no-id: the record names the identifiers it is about; Q-W46-19 -->

### Q-W46-20 — The DESIGN and SPEC series were renumbered, and eleven normative references still carry the pre-renumbering names (for example SPEC-008-autonomy-impulses, SPEC-009-decentralized-digests, DESIGN-07-consolidation-cycle, DESIGN-08-hierarchical-memory). Should the references be rewritten to the current names, or should the missing subjects be written?

- **type**: engineering-uncertainty
- **why it matters**: The series was renumbered without rewriting the cross-references. Some references were repaired in W46.2 by matching the subject; where no document carries the subject today, the reference is marked as unresolved rather than pointed at a document about something else.
- **what is known**: W46.2 repaired 20 references by subject (the pipeline, the lifecycle, the memory hierarchy, the HADES reservoir, the BIR migration). The references that remain have no counterpart: no specification of 'autonomy impulses' and none of 'decentralized digests' exists under any number. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-031 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: docs-v2/engineering/W46.2-STATUS.md (the repair table); the no-link and no-id markers in the citing documents; docs-v2/architecture/DATA-AND-MEMORY-ARCHITECTURE.md
- **competing explanations**: (a) the subjects were never written as specifications and belong in the design series; (b) they were merged into other specifications; (c) they were dropped on purpose
- **available experiments**: Decide per subject whether it is a specification, a design, or nothing. The series is NOT renumbered - the directive forbids it, and a renumbering would break every historical reference.
- **cost of resolving**: one wave: a decision per subject
- **risk of not resolving**: the normative layer keeps pointing at documents that do not exist, and a reader cannot tell whether the subject was dropped or merely moved
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-031
- **status**: CLOSED

### Q-W46-21 — The migration from the v1 tree to docs-v2 removed the tree, and 41 references to it survive in the historical and the current documents (docs/spec/, docs/research/, docs/GLOSSARY.md, data/smoke-old, the archive tarball). Should they be pointed at the v2 equivalents, or marked as the removed tree?

- **type**: engineering-uncertainty
- **why it matters**: The v1 tree was a real tree with real content; the references are not typos but pointers to a tree that no longer exists. A reader following them lands nowhere.
- **what is known**: W46.2 marked each of them with an explicit no-link marker naming the reason, rather than guessing a v2 equivalent that may not exist. The 41 references are spread over INSTALL.md, SESSION.md, MIGRATION.md, CONTRIBUTING.md, scripts/README.md and the paradigm documents.
- **evidence**: the no-link markers in the documents; docs-v2/engineering/W46-DOCUMENT-AUDIT.csv (the document registry)
- **competing explanations**: (a) the documents are historical and their references are history; (b) the documents are current and their references must point at the v2 tree
- **available experiments**: Decide per document whether it is current. The documents that are current get their references rewritten; the historical ones keep the markers.
- **cost of resolving**: one wave: a classification per document
- **risk of not resolving**: a reader of a current document follows a link into a tree that was deleted two years ago
- **owner decision required**: no - the classification is mechanical once the owner says which documents are current
- **dependencies**: none
- **status**: OPEN

### Q-W46-22 — The harness reads its skills from `.agents/skills/`, `.dsh/skills/` and the user directories — NOT from `.opencode/skills/`. The repository's 27 packages there are invisible to a session (25 arrive through byte-identical mirrors, `coprocessor` through a mirror with 13 extra lines, `matt-pocock` not at all). Should the four recommended MATRIX skills be registered in the harness's trigger table (`src/lib/53-auto-skills.sh` and its mirror), or is the directory enough?

- **type**: operational-blocker
- **why it matters**: The harness's skill roots are read at session start: `<project>/.dsh/skills`, `<project>/.agents/skills`, the custom roots, `~/.dsh/skills`, `~/.agents/skills` and the bundled skills. `.opencode/skills/` is not among them. A MATRIX skill written there would load never.
- **what is known**: The census is in docs-v2/governance/SKILL-INVENTORY.md §4 and the recommendation is in docs-v2/governance/SKILLS.md §2. The four recommended skills are to live in `.agents/skills/` — the default project root, and a location that touches no owner-owned file. The trigger table is the harness's own source, outside this repository, and its mirror is written into the user's home directory. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-033 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: docs-v2/governance/SKILL-INVENTORY.md §4; docs-v2/governance/SKILLS.md §2 and §8
- **competing explanations**: (a) the trigger table is an optimisation and the directory is enough; (b) the trigger table is what makes a skill discoverable and it must be extended; (c) the repository's `.opencode/skills/` should be migrated to a directory the harness reads
- **available experiments**: Install the four packages under `.agents/skills/` and measure whether a session finds them. If not, the trigger table needs four slugs — a change to the harness, and therefore the owner's call.
- **cost of resolving**: one wave: four directories, plus possibly a harness edit
- **risk of not resolving**: the recommended skills exist and are never loaded, which is worse than not having written them
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-033
- **status**: CLOSED

### Q-W46-23 — Four skill packages declare a name that does not match their directory (`seatch-first`→`search-first`, `scientific-thinking-scholar-evaluation`→`scholar-evaluation`, `plan.retired-backup`→`plan`, and `matt-pocock` without a root SKILL.md). Should they be corrected?

- **type**: operational-blocker
- **why it matters**: A skill whose declared name differs from its directory is loaded under a name that does not correspond to its path, and `plan.retired-backup` declares the name `plan` — the name of a live skill. The packages are the owner's library and the plugin bundle, and the directive protects them.
- **what is known**: The census is in docs-v2/governance/SKILL-INVENTORY.md §1 (the vocabulary) and §3 (the groups); the conflicts are in §9. **CLOSED on 2026-11-05:** the owner answered the W46 questionnaire — the decision is OD-034 in docs-v2/governance/DECISION-REGISTER.md. The question is not deleted: it stays, with the answer, because a closed question is the proof that the project once did not know.
- **evidence**: docs-v2/governance/SKILL-INVENTORY.md; the four packages under `.veai/skills/` and `.opencode/skills/`
- **competing explanations**: (a) the names are deliberate and the directories are the mistake; (b) the directories are deliberate and the names are the mistake; (c) the packages are obsolete and should be retired
- **available experiments**: A rename touches the owner's library. The minimum: the validator of the skill package reports the mismatch, and the owner decides the direction.
- **cost of resolving**: one small wave, but only with the owner's authorisation
- **risk of not resolving**: a skill loads under a name that points at another skill, and an agent that trusts the name acts on the wrong instructions
- **owner decision required**: no — the owner decided it on 2026-11-05
- **dependencies**: none; the implementation: OD-034
- **status**: CLOSED

---

## The ten that were closed on 2026-11-05

**The owner's questionnaire of 2026-11-05 settled ten questions.** They stay in the register
with their answer, because a closed question is the proof that the project once did not know:

| the id | the decision | the question |
|---|---|---|
| Q-W46-01 | **OD-026** | Should the workspace replacement flag stay the query parameter ?replace=true, or become the body field replaceExisting: true named by the W46 target contract? |
| Q-W46-02 | **OD-027** | Should the workspace reload get a dry-run or preview mode that names what would be replaced? |
| Q-W46-03 | **OD-025** | What exactly may a workspace replacement erase? Today it erases the evidence of an observation while keeping the case, the disposition and the adjudication history. |
| Q-W46-07 | **OD-028** | Does the GPU actually accelerate anything in MATRIX, and which workload? |
| Q-W46-13 | **OD-029** | What is the retention policy for the append-only observation, adjudication and request-event histories? |
| Q-W46-16 | **OD-030** | The fifteenth TLA+ specification (docs-v2/tla/FederationConsensus.tla) is neither gated by the formal gate nor registered in the specification map: should it move into formal/ and be gated, or be withdrawn? |
| Q-W46-18 | **OD-032** | Two proposals have hung for months with no decision: PR-002 (the weekly CI smoke) and PR-006 (the WAL split). Should they be given a deadline, or rejected? |
| Q-W46-20 | **OD-031** | The DESIGN and SPEC series were renumbered, and eleven normative references still carry the pre-renumbering names (for example SPEC-008-autonomy-impulses, SPEC-009-decentralized-digests, DESIGN-07-consolidation-cycle, DESIGN-08-hierarchical-memory). Should the references be rewritten to the current names, or should the missing subjects be written? |
| Q-W46-22 | **OD-033** | The harness reads its skills from `.agents/skills/`, `.dsh/skills/` and the user directories — NOT from `.opencode/skills/`. The repository's 27 packages there are invisible to a session (25 arrive through byte-identical mirrors, `coprocessor` through a mirror with 13 extra lines, `matt-pocock` not at all). Should the four recommended MATRIX skills be registered in the harness's trigger table (`src/lib/53-auto-skills.sh` and its mirror), or is the directory enough? |
| Q-W46-23 | **OD-034** | Four skill packages declare a name that does not match their directory (`seatch-first`→`search-first`, `scientific-thinking-scholar-evaluation`→`scholar-evaluation`, `plan.retired-backup`→`plan`, and `matt-pocock` without a root SKILL.md). Should they be corrected? |

**And what that means for the work:** the decisions are recorded, and the behaviour they
describe is **not** implemented — the owner's instruction for this wave was to fix the
decisions and to leave the code to W47. Every closed question names the task that implements it.

> **The end-of-wave questionnaire of 2026-11-05 was ASKED AND ANSWERED** — six questions
> through the harness's `ask_user_question` tool, the questions in
> `docs-v2/engineering/W47-QUESTIONNAIRE.md`, the answers in OD-039…OD-044, the tasks in
> `docs-v2/governance/ROADMAP.md` §4.6. One of the six answers went AGAINST the wave's
> recommendation — the owner chose to give the `matt-pocock` container a root manifest, where
> the wave had recommended leaving it alone — and that choice is the owner's to make.
>
> **W47 (2026-11-05) — the decisions of this wave are now IMPLEMENTED.** The owner's
> instruction was carried out: TASK-W46-16, TASK-W46-17, TASK-W46-18, TASK-W46-20,
> TASK-W46-21 and TASK-W46-22 are done, and the three tasks the questionnaire created
> (TASK-W46-23, TASK-W46-24, TASK-W46-25) are done as well. The reports are in
> `docs-v2/engineering/W47-STATUS.md`.
>
> **Q-W46-23 (OD-034) is closed on TWO of its four positions, and the other two are a
> boundary, not an oversight.** The two `.veai` directories were renamed (`git mv`, the
> history follows): `seatch-first` → `search-first` and
> `scientific-thinking-scholar-evaluation` → `scholar-evaluation` — in both cases the
> DECLARED name was right and the directory was wrong. The other two were refused on
> purpose: `matt-pocock` is an owner-owned container in `.opencode/**` with seventeen
> sub-skills and no root `SKILL.md`, and giving it one would change what the container
> means; `plan.retired-backup` is a retired, untracked asset of the opencode-swarm plugin
> that the plugin reinstalls by itself, and its declared name `plan` collides with a live
> `plan` — fixing it would mean reviving a retired bundle or renaming another bundle, and
> its name carries a dot, which the harness's own name rule forbids
> (`^[a-z0-9]+(?:-[a-z0-9]+)*$`). Both refusals are recorded in
> `docs-v2/governance/DECISION-REGISTER.md` OD-034 with the reason.

### Q-W49-01 — The public site is built from `main`, which now carries W49 and is behind `develop` by the W50 work

- **type**: architecture-decision
- **why it matters**: A visitor to the repository sees the W37.5 state of the project, and the deployed site carries the withdrawn positioning — because both are published from `main`, which was `7a0ed0cc` of 2026-10-12 when the wave made its audit. The wave rewrote the site and the README on `develop`; nothing a visitor sees changes until the publication path is decided.
- **what is known**: the branch has been moved **once** — pull request #44 (`develop` → `main`) was merged on 2026-11-06 as the squash `79045c57`, whose tree is identical to the W49 close `8f617ce6` — so `main` now carries W49 and the gap is the W50 work: **374** commits of history and **27** files of content (`git rev-list --count origin/main..develop`; `git diff --name-only origin/main develop`). The deployed URL and its build branch were read from `gh api repos/AlexanderNarbaev/agi/pages`; the W49 wave added a pull-request build that validates the site **without publishing**, and the publication stays on the reviewed `main` path.
- **evidence**: `docs-v2/engineering/W49-BASELINE.md` §1 and §3.1; `.github/workflows/pages.yml`; `scripts/validate-pages-config.sh`
- **competing explanations**: (a) `main` is moved to the current work at every wave through a verified pull request — **this is what happened for W49**, and it is the path W50's closeout prepares again; (b) the site publishes from `develop` and the default branch stays a release branch; (c) the gap is accepted and the README carries the pointer to `develop` that it carries now
- **available experiments**: none needed — the three options are configurations, and the second and the third are already implemented
- **cost of resolving**: one pull request and one deployment, or one workflow change
- **risk of not resolving**: the project's public face describes a project that no longer exists in the repository
- **owner decision required**: **yes** — the directive forbids changing the default branch without a separate decision
- **dependencies**: none
- **status**: OPEN

### Q-W49-02 — Should the recommended repository metadata be applied, and should a private security channel exist?

- **type**: product-decision
- **why it matters**: the repository has no description, no topics and no homepage; and it has **no private security-reporting channel** — `private_vulnerability_reporting` is not enabled, so the security template had nothing real to point at.
- **what is known**: a description and twelve topic tags are **recommended** in `docs-v2/engineering/W49-BASELINE.md` §7; the security template now states plainly that no private channel exists and asks the reader to request one rather than pointing at a file that does not exist; Discussions stays disabled, because no moderation or reporting arrangement exists.
- **evidence**: `gh api repos/AlexanderNarbaev/agi` → `description: null`, `topics: []`, `has_discussions: false`, `private_vulnerability_reporting: null`; `.github/ISSUE_TEMPLATE/security.md`
- **competing explanations**: (a) apply the description and the topics, and enable GitHub's private vulnerability reporting; (b) apply the description only, and leave the security channel as it is — a public issue tracker with no private route; (c) apply nothing and leave the repository as it is
- **available experiments**: none — these are settings
- **cost of resolving**: minutes
- **risk of not resolving**: a repository that is hard to find and a security contact that does not exist
- **owner decision required**: **yes**
- **dependencies**: none
- **status**: OPEN

### Q-W49-03 — Who are the authors, in what order, and is a formal release wanted?

- **type**: architecture-decision
- **why it matters**: `CITATION.cff` is the machine-readable citation, and the file would have to carry the author order, a DOI, a publisher, a release version and a release date. **None of those exists**: `gh release list` is empty, the tags stop at `v18.0.0-mind` (`7a0ed0cc`, 2026-10-12, an ancestor of `develop`), and there is no author list.
- **what is known**: the licence is AGPL-3.0 and the publication pipeline records that **until a release exists, the citeable unit is a versioned commit**.
- **evidence**: `gh release list` → empty; `docs-v2/research/PUBLICATION-PIPELINE.md` §5; `docs-v2/engineering/W49-BASELINE.md` §3.3
- **competing explanations**: (a) a formal release is cut and `CITATION.cff` is added with it; (b) no release is cut and the citation is the commit hash, as the pipeline says; (c) the author order is supplied and the rest waits for a release
- **available experiments**: none
- **cost of resolving**: a release procedure, or one sentence in the README
- **risk of not resolving**: the work cannot be cited in the way the field expects
- **owner decision required**: **yes** — the author order and the DOI are the owner's, and they must not be invented
- **dependencies**: none
- **status**: OPEN

### Q-W49-04 — Which publication candidate goes first: B or C?

- **type**: product-decision
- **why it matters**: two candidates are ready to be written up, and they need different things: **B** (evidence-preserving state and recovery) needs almost nothing external, while **C** (workload-dependent CPU/CUDA acceleration) needs a second GPU to be reproduced on.
- **what is known**: the verdicts and the missing evidence for each are in `docs-v2/research/PUBLICATION-CANDIDATES.md`: **B → PROCEED**, **C → PROCEED**, **A → REVISE**. The broad-AGI paper is not proposed, on the repository's own evidence.
- **evidence**: `docs-v2/research/PUBLICATION-CANDIDATES.md`; the reproducible opportunities in `docs-v2/research/REPRODUCIBLE-OPPORTUNITIES.md`
- **competing explanations**: (a) B first, because it needs no external resource; (b) C first, because the negative half — the single-point call is four times SLOWER on the GPU — is the more transferable result; (c) neither yet, and the collaboration brief's six requests come first
- **available experiments**: both are already measured; what is missing is the writing and the review
- **cost of resolving**: the order of two writing tasks
- **risk of not resolving**: both sit half-written
- **owner decision required**: **yes**
- **dependencies**: Q-W49-03 for the citation metadata
- **status**: OPEN

### Q-W49-05 — Is a larger runner acceptable for the native build, and should MATRIX carry BouncyCastle?

- **type**: operational-blocker
- **why it matters**: the native-image build cannot succeed on the runner the workflow selects. The measurement says the heap must exceed 8 GB and the runner must have more than the standard 16 GB; and with the memory resolved the build stops on PDFBox's **optional** BouncyCastle dependency, which the application does not declare.
- **what is known**: the heap and the runner figures are measured (`docs-v2/engineering/W49-NATIVE-BUDGET.md`); the build is feasible on a 59 GiB host with GraalVM installed outside the repository; the fix is one line — `bcpkix-jdk18on` at the version PDFBox 3.0.3's parent declares.
- **evidence**: `docs-v2/engineering/W49-NATIVE-BUDGET.md` §2 and §4; the CI run `41219224376` log
- **competing explanations**: (a) a larger runner and the dependency — the native path becomes real; (b) a larger runner only — the build then fails on the dependency; (c) neither — the capability stays BLOCKED and the measurement is the deliverable
- **available experiments**: both are one configuration change and one dependency line
- **cost of resolving**: a larger runner is a **cost decision**; the dependency is a runtime dependency the project either carries or does not
- **risk of not resolving**: the native capability stays BLOCKED, and the 25 native-binary test failures stay "neither passing nor failing"
- **owner decision required**: **yes** — the runner is a cost, and the dependency changes the application's footprint
- **dependencies**: none
- **status**: OPEN

### Q-W49-06 — What is the policy for the 1 414 findings the Java 25-capable SpotBugs engine reports?

- **type**: architecture-decision
- **why it matters**: the static-analysis gate produces **no evidence** today, because the pinned engine (4.9.3, ASM 9.7.1) cannot read Java 25 bytecode. The engine that can — 4.10.5, ASM 9.11 — was measured locally and reports **1 414 findings**, 981 of them `EI_EXPOSE_REP`/`EI_EXPOSE_REP2` ("may expose an internal representation by returning a mutable object").
- **what is known**: the W48 wave replaced the step's `errexit` bug, so the known limitation is now reported as a loud warning and the two real checks after it (the secret scan and the vulnerable-dependency check) actually run; the pin was **not** changed, because turning the engine on is a decision about 1 414 findings, not a version bump.
- **evidence**: `docs-v2/engineering/W48-CI-RECONCILIATION.md` §4.9.2; the local run with the 4.10.5 engine
- **competing explanations**: (a) upgrade the engine and triage the findings by category; (b) upgrade the engine and exclude the low-signal categories with a recorded exclusion list; (c) keep the pin and accept that no static-analysis evidence is produced
- **available experiments**: the engine has already been run once; the triage is the work
- **cost of resolving**: one wave of triage, and possibly a large refactor under option (a)
- **risk of not resolving**: the repository has no static-analysis evidence at all, and a gate that silently produces nothing is the failure mode the W48 wave fixed elsewhere
- **owner decision required**: **yes**
- **dependencies**: none
- **status**: OPEN

### Q-W50-01 — Does the repository's own AGPL-3.0 licence interact with the share-alike of the CC BY-SA 4.0 Wikipedia extracts the corpus embeds?

- **type**: architecture-decision
- **why it matters**: The corpus is not a quotation in prose — it is a **copy** of the source texts, shipped inside the repository, under the repository's own licence. CC BY-SA 4.0 requires attribution and share-alike; AGPL-3.0 is the repository's licence. Whether the two interact is a licence question, and an agent must not answer it.
- **what is known**: the texts are **verbatim and unmodified** — the corpus files are the imported bytes, and the manifest carries the sha256 of exactly those bytes, so the importer verifies that what ships is what was recorded. The seed corpus is the USGS *This Dynamic Earth* (US public domain) and Wikipedia *Plate tectonics* (CC BY-SA 4.0, oldid 1381934246); the research pool is **seven** Wikipedia snapshots, all CC BY-SA 4.0. Every entry carries its licence, its licence URL, its canonical URL, its access date, its revision and its attribution, so **the attribution requirement is met**. What the manifest cannot settle is whether the *share-alike* of the quoted texts reaches the repository's own licence.
- **evidence**: `matrix-core/src/main/resources/corpus/plate-tectonics/corpus-manifest.json`; `matrix-core/src/main/resources/research-pool/plate-tectonics/corpus-manifest.json`; the repository's own licence (AGPL-3.0); the decision that fixes the boundary the corpus lives in — OD-050
- **competing explanations**: (a) the texts are unmodified quotations and the manifest's attribution discharges the licence, so the repository's licence is unaffected; (b) the corpus is a copy distributed with the software, so the share-alike clause reaches the distribution and the two licences must be reconciled; (c) the pool must be licensed or fetched separately, so that no copy of the texts lives inside the AGPL-3.0 tree at all
- **available experiments**: none that a code change can answer — this is a reading of two licences, and the owner may want a written legal opinion before the corpus is published
- **cost of resolving**: one owner decision, and possibly a licence note in the corpus manifest
- **risk of not resolving**: the repository ships a corpus whose licence position has never been signed off, and the evidence standard of OD-048 requires every public claim to be traceable — this one is traceable only to a decision that has not been taken
- **owner decision required**: **yes** — the interaction between two licences is the owner's, and it must not be inferred by an agent
- **dependencies**: none; the boundary it concerns is OD-050
- **status**: OPEN

### Q-W50-02 — The import stores the source text as the source excerpt, and the audit trace of an imported claim does not carry the byte offset of the quoted span

**Follow-up, 28 December 2026.** The [H2 reimport](../engineering/CDP-EVALUATION-STATUS.md#can-the-reader-locate-a-cited-sentence)
found segment coordinates in `claim.context`. These refer to code points
in extracted text. The original question about byte positions remains open.
The four public documents each contain unique matches for their imported claims.
A repeated sentence can have more than one match.

- **type**: missing-implementation
- **why it matters**: an imported claim's evidence is a **quote**. The quote is verifiable by reading the document, but it cannot be *located* in it by the record that carries it — and the excerpt the import stores is not the excerpt that was quoted.
- **what is known**: the import writes the **source text** into `source.excerpt`: the demonstration's database holds the first **8 000 characters** of each imported document under the locator "the whole document", while the **evidence** row carries the quoted span itself as its own excerpt. Nothing carries a byte offset — the `evidence` table has no position column, and neither has `claim`. The manifest pins the *document* (its sha256); the *span* is not pinned.
- **evidence**: the demonstration's database `data/knowledge/workbench.sqlite` — `source.excerpt` is 8 000 characters per document and `evidence.excerpt` holds the quoted sentence; `matrix-core/src/main/java/io/matrix/knowledge/acquisition/DocumentImporter.java`; the columns of the `evidence` table
- **competing explanations**: (a) the evidence excerpt plus the document's sha256 is enough to re-derive the span deterministically, so an offset is a convenience; (b) the audit rule requires the trace itself to carry the location, so the offset is part of the contract; (c) the two excerpts are a defect of the import path — the source excerpt should be the quoted span, and the whole document belongs to the corpus, not to the store
- **available experiments**: extend the evidence row with the offset of the quoted span in the imported bytes, and let a test assert that the stored source excerpt and the evidence excerpt are the same span
- **cost of resolving**: one small change inside the import path, plus a test
- **risk of not resolving**: an imported claim is quotable but not locatable, and a reader who must find the quote inside a 58 972-byte document does it by hand
- **owner decision required**: no — this is a defect inside an existing contract (the evidence rule), and the repair is inside the agent's remit
- **dependencies**: none
- **status**: OPEN

### Q-W50-03 — The Workbench status route reports the database path and its size but leaves the workspace list and the counts empty

- **type**: missing-implementation
- **why it matters**: the status route is the one HTTP surface that describes the store to a reader. A demonstrator whose own workspace is invisible on that surface cannot be checked from it.
- **what is known**: `GET /v1/workbench/status` returns the database path, its size in bytes, the schema version and the integrity result — and the **workspace list and the per-workspace counts are empty**. The cause is one row that is never written: the acquisition cycle creates the claims, the sources and the evidence under the workspace id `plate-tectonics`, but it does not insert a row into the `workspace` table, so the store's workspace list is empty and the counts loop has nothing to count. The demonstration's workspace holds **687 claims**, and the route reports none of them.
- **evidence**: the demonstration's database `data/knowledge/workbench.sqlite` — the `workspace` table holds **0** rows while `claim` holds 687 rows with `workspace_id = 'plate-tectonics'`; `matrix-core/src/main/java/io/matrix/knowledge/KnowledgeWorkbench.java` (the route's body) and `matrix-core/src/main/java/io/matrix/knowledge/KnowledgeStore.java` (the query that reads the `workspace` table)
- **competing explanations**: (a) the defect is the missing registration — the route is right, and the writer must register the workspace it creates; (b) the defect is the route — it should enumerate the workspace ids the way the rest of the API does; (c) the counts are the wrong signal for a demonstrator, and the route should report the workspace's documents and claims directly
- **available experiments**: register the workspace when the seed is loaded, then re-run the demonstration and read the route's `workspaces` and `counts` fields
- **cost of resolving**: one row in the writer and one read in the route, plus a test that asserts the route's counts for a workspace that holds claims
- **risk of not resolving**: the demonstrator's own state is invisible on the surface that reports the state
- **owner decision required**: no — the route must report what the workspace holds, and the repair is inside the agent's remit
- **dependencies**: none
- **status**: OPEN

---

## The types, and what each one needs

| the type | what it needs to close | who closes it |
|---|---|---|
| `scientific hypothesis` | an experiment with a stated falsification condition and a sample-size rationale | the research wave that owns it |
| `engineering uncertainty` | a measurement, or a test that fails | the coordinator |
| `architecture decision` | an owner's decision, recorded in the decision register | **the owner** |
| `product decision` | an owner's decision | **the owner** |
| `operational blocker` | a change to the environment or the configuration | the coordinator, or the owner for the deployment |
| `missing measurement` | the measurement itself | the coordinator |
| `missing implementation` | the implementation and its verification | the coordinator |

## The rule of closure

A question is closed when **the evidence that settles it exists and is named**. The record
stays, with the closing evidence — a closed question is the proof that the project once did
not know.

### Q-W50-04 — the answering path answers where it should abstain, and a refinement rewrote a source record

**Question.** The measured evaluation (`docs-v2/engineering/W50-EVALUATION.md`)
answers three of the six unanswerable questions instead of abstaining, and in
one revision case the source record of a claim was rewritten to point at a
different document than the one the claim came from. Is the abstention rule a
calibration defect to be fixed inside the retriever, and is a refinement
allowed to change a source record at all?

**Why it is an owner question.** Both behaviours touch contracts that the
wave was told not to change silently: the abstention rule decides what the
answer mechanism guarantees, and the source record is part of the provenance
model. The owner decides whether the fix belongs in the retriever, in the
answering contract, or in the refiner.

**Evidence.** `docs-v2/engineering/W50-EVALUATION.md` (cases U-01, U-03, U-04,
U-06 and the R-01 source record). **Status:** OPEN — not answered by the wave.

### Q-AD-II-01 — the criterion separates but does not orient, and the forecast is over-confident

**Local work, 2026-12-27.** [CDP-LOCAL](../engineering/CDP-LOCAL-STATUS.md)
adds an offline comparison of coverage, support and challenge against information gain.
The forecast control compares a committed prior with a rate fitted on separate requests.
[Local checks](../engineering/CDP-VERIFY-STATUS.md) include the no-revision arm.
The live criterion and its calibration status remain unchanged.

**Question.** The expected information gain of a candidate is the entropy of its outcome
distribution under the prior over the accounts. When the two competing accounts carry the
**same** prior — which is exactly the corpus's case — a candidate that **supports** one
account and a candidate that **refutes** it carry the **same** gain, and the criterion falls
through to its declared tie-break. On the measured instances the information-guided arm chose
the **false** side in five cases out of five and the offer refused every one of them as
`REFUSED_CONFLICTING`. Separately, the forecast committed before the outcome was fulfilled
**4 times out of 13** when it said 1.0, and **never** when it said 0.5.

Is the missing term a **direction** — something that tells the criterion which side of the
contest the evidence is on, so that the gain can prefer the confirming evidence over the
overturning one — or is the prior itself the wrong input and the criterion needs a different
notion of "separating" altogether? And is the forecast's threshold (a forecast of at least one
half predicts a fulfilment) a defect to be corrected inside the criterion, or a consequence of
the criterion reading only the prior?

**Why it is an owner question.** The answer decides what the criterion **is**: a coverage rule
with a separation preference, or a directional rule with a cost preference. That is the
difference between a policy the product may adopt and one it may not, and the wave's evidence
says only that **this** specification does not work on **this** corpus — not which
specification should replace it.

**Evidence.** `docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION.md` §4.2, §4.5 and
§5.1; `docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ANALYSIS.json` (the `calibration` and
`comparisons` blocks); `docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ROWS.json` (the 35
measured rows). **Status:** OPEN — not answered by the wave; the wave reports the result and
changes nothing.

### Q-AD-II-02 — the learning-episode route probes the world with no authorization decision

**Local work, 2026-12-27.** [CDP-LOCAL](../engineering/CDP-LOCAL-STATUS.md)
adds a scratch lamp alternative with plan-only and issued-authority modes. The default
runner and this owner decision remain unchanged.

**Question.** The micro-world episode runner asks the world a question and records nothing:
it holds no store, so it records no authorization decision for any of its probes, and it
consults no gate. The wave measured the bypass and disclosed it, and the disclosure is a
statement about **that route's scope**. Is the bypass a defect to be closed — by giving the
runner a store and an authority — or is the route's freedom from the gate a deliberate
property of a *learning* episode, in which the system is asking what it does not yet know
whether it may ask?

**Why it is an owner question.** Closing it means changing a route that exists to learn, and
leaving it means the corpus journey and the micro-world route enforce different rules. That
is an architectural boundary and it is the owner's to draw, not the wave's.

**Evidence.** `docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION.md` §6.4;
`matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionServedTest.java`
— the test named "the LEARNING-EPISODE route probes the world with NO authorization decision".
**Status:** OPEN — measured and disclosed, not closed.

### Q-AD-II-03 — the global correction of the claim's SUBJECT moves two published baselines, and the owner decides whether to take it

**Local work, 2026-12-27.** The [offline modal-pair diagnostic](../engineering/CDP-LOCAL-STATUS.md)
is limited to the English can/cannot pair. Global subject extraction, concept identities
and published baselines stay unchanged.

**Question.** The CRJ-01 / INFORMATION-GUIDED ACQUISITION wave measured a **global** correction of
the claim's **subject** in `io.matrix.knowledge.acquisition.ClaimExtractor.subjectOf` — a modal
auxiliary no longer ends up inside the claim's scope — and a matching correction of
`ContradictionDetector`. Together they make the corpus's own contradiction visible to the
**production** conflict detector, and they are the right corrections as corrections: the subject
of a statement is the thing it is about, and a modal belongs to the predicate. The wave
**measured** their consequence over the seven shipped corpus roots and 1783 sentences: **145**
claim subjects change and the proposable set grows by a net **+65 claims**, and because the
subject **is** the scope and the concept identifier, **145 shipped claims change their scope and
their concept**. Two **published** measurements of the EPISTEMIC-INTEGRITY release move with
them — the concept-identity baseline over the seed corpus (**348 → 351** claims, **326 → 324**
concepts, **319 → 315** singletons, **323 → 321** lemmas, **190 → 204** well-formed noun
phrases, **23 → 21** rejected concepts) and the official evaluation's ask-case failures
(**8 → 9** cases; `A-03` now fails too). The wave **withdrew** the global change, did **not**
re-baseline the published artefacts, did **not** edit the legacy tests, and solved the problem
**narrowly** instead. Should the **global** correction be taken and the released artefacts
re-published with it, or should the narrow solution stand?

**Why it is an owner question.** The two measurements are **owner-level artefacts of a released
wave**, and the wave's authorization covers scoped served work, not the re-baselining of a
release's published numbers. The narrow solution is sufficient **for this corpus** and is not
sufficient **in general**: the wave rephrased its own DEV corpus so that the incumbent
contracts see the conflicting pair, but on a corpus that still says "cannot be charged", the
acquisition path's canonical scope sees the contest and the **production offer does not** — so
the offer's refusal of that contradiction would still not fire. Taking the global correction
makes the refusal general; it costs a re-baseline of a release.

**Evidence.** `docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION.md` §5.2 — the
withdrawn change, its measured blast radius, the two narrow changes that replaced it, and the
disclosed limit of the narrow solution; the corpus's own
`matrix-core/src/test/resources/crj01-iga/ess/AUTHOR-ATTESTATION.json` (repair round 2); the
partition freeze `docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json` and
`scripts/iga-partitions.py --check`. **Status:** OPEN — the wave withdrew the global change,
solved the problem narrowly and disclosed both the measurement and the limit; it did not decide
the release question.

---

### Q-WMR-01 — the durable world model detects EXHAUSTION, not MISSPECIFICATION, and only a larger world can tell them apart

**Question.** The CRJ-01 / WORLD-MODEL-REVISION wave built a durable, versioned world model and
measured it on the served route. It also measured a negative it did not expect. **Two
independent reviews** examined it — the first found the wave's own control non-discriminating,
and the **acceptance** review found the published figures not deriving from the gate; both
sets of findings are resolved and recorded in `docs-v2/engineering/evidence/crj01-wmr/`. The wave
preregistered that a **misspecified** family would be **detected** — the model would discover
that its prior could not explain the world. The wave's **own mechanism** does not do it. The
three **misspecified** families (`wmr-fam-f`, `wmr-fam-g`, `wmr-fam-h`) end in **exactly the
same observable state** as the six **well-specified** ones: **2 surviving candidates**, the state
**`INSUFFICIENT`**, and an **abstention** on the reserved assignment with confidence **0.0**. The
world-model chain detects that it **cannot learn any more**; it does not detect that its **prior
was wrong**.

**What the system does, and what is not the wave's.** The **system** does separate them: every
**misspecified** family's journey records a **HELD** revision — the model was unanimous at a
corner and the world contradicted it — and **no well-specified family records any**: **3 of 3
against 0 of 6**, under both journey orders. The wave's own **typed states** narrow the gap
but do not close it: the chain's final state names an open contradiction for **2 of 3**
misspecified families under one journey order and for **none** under the other, and for **no**
well-specified one — a partial, order-dependent signal is **not** a discriminator. That rule is the **pre-existing W45 disposition
rule** and it does not depend on the world-model mechanism at all. So the honest statement is
split: **the system detects that a prior is wrong; the mechanism this wave built contributes
nothing to that detection.** The independent review found that the wave's own control "would
have passed unchanged for a family that contains the truth", and the wave withdrew the claim
from the gate and replaced it with the **falsification**, which is now asserted.

**Why.** The cause is structural and was measured, not guessed. The micro-world's domain has
**four** assignments. Reserving one leaves **three** to learn from, and after the three the
surviving candidates **disagree** about the reserved one. The one assignment that could have
separated a wrong prior from a right one is **exactly the one the learner was not allowed to
ask about**. On this world the two states are the same fact, and the wave's instrumentation can
tell them apart only by consulting the oracle — which is the **oracle's** privilege, not the
learner's. The next experiment's design requirement follows directly: the next world's domain
must be **larger than the family's discrimination**, so that a wrong prior exhausts while a
right one does not.

**Why it is an owner question.** It is **not** a defect and there is nothing to fix: the
mechanism does what it says, the wave disclosed it, and `H8` is recorded as **NOT
ESTABLISHED** with the strong form **falsified**. What the owner decides is whether the
programme accepts a wave whose **central hypothesis did not hold** and whose **usable result is
the abstention**, or whether the durable model is **held back** from `develop` until a world
exists on which the misspecification question can be answered. The first option keeps the
mechanism available and the question open; the second keeps the release clean and delays the
capability.

**Evidence.** `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md` §5, §6 (`H8`) and §9.2;
`docs-v2/engineering/evidence/crj01-wmr/CRJ-01-WMR-ROWS.json` — the per-family rows, in which
the misspecified and the well-specified families are visibly identical; the gate
`io.matrix.cognitive.WorldModelRevisionServedTest` (24 tests, 0 failures; the retained RED is
24 tests, 18 failures). **Status:** OPEN — the wave executed, measured and disclosed; it did not
decide whether the mechanism lands in `develop` on this basis.

### Q-WMR-02 — the reserved evaluation produced ZERO answered cases, and the next wave's world must be commissioned to carry it

**Question.** The same wave reserved one assignment (`power=1,switch=1`) **before** the
experiments, never proposed it, never probed it, never made it a case, and answered it
**prediction-only** after a restart. Every part of that held. And the answer was an
**abstention in 9 of 9** families, so the evaluation yielded **zero answered cases** and
therefore **no accuracy, no p-value and no comparison**. The surviving candidates' majority
holds `false` about the reserved assignment and the **independent oracle** says `true` — so a
system that had answered with the majority's value would have been **wrong in 9 of 9**. The
abstention is the correct epistemic act; the **score** is an empty denominator, not a bad score.

**Why it is an owner question.** The wave's own next-experiment design states the requirement
this exposes: the next world must have a domain **larger than the family's discrimination**, or
the reserved evaluation will again be **arithmetically out of reach** — the same shape as
`TASK-CRJ01-AD-04` and `TASK-CRJ01-AD-05`, which the ACTIVE-DISCOVERY wave already found
out of reach on the four-assignment world. Commissioning such a world is a **scope** decision:
it is a **new** micro-world fixture in the test tree, specified by an author who does not see
the candidate families. The design for it is
`docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md`, and it carries **four open
sub-questions** (`Q-DWA-1 … Q-DWA-4`), the first of which — whether the rule change is
**announced** through the world's state or must be **inferred** — decides whether the next
experiment measures revision at all.

**Evidence.** `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md` §5 and §9.1;
`docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md` §1 and §7;
`docs-v2/engineering/evidence/crj01-wmr/CRJ-01-WMR-ROWS.json`. **Status:** OPEN — the wave
designed the next experiment and did not commission the world.

### Q-DWA-01 — the wrong-prior cell is EMPTY in both worlds, so the third separation is unmeasured

**Question.** The DYNAMIC-WORLD-ADAPTATION wave established the separation of a **changed
world** from an **erroneous observation** — a transient fault and a repeatedly unreliable
instrument produced **7 false ALERTS** — discrepancies that were never confirmed — across
the two worlds, and **0 false ESTABLISHED changes**: the mechanism flagged seven times and
was wrong to be sure zero times. It did **not** establish the separation of a **changed world** from a **wrong
prior**, and the reason is structural rather than mechanical: the identifiability check,
computed from the frozen artefacts alone, **without reading the implementation**, found that
**no family of `dwa-w1` and no family of `dwa-w2` is refuted by the permitted
observations**. The
wrong-prior arm therefore cannot be exercised end-to-end by the canonical journey: the
`FAMILY_MISSPECIFICATION` state exists, is kept separate and is gated, but it was **never
reached** in the measured rows, and a state that was never reached has **unverified**
behaviour.

**Why it is an owner question.** Closing it needs **a new blind authoring round**: a world
whose rule is **outside** the learner's family, paired with a family that contains it. That
is the same scope decision the predecessor wave raised in `Q-WMR-02`, and the answer decides
whether the third separation is ever measured or stays a claim the wave does not make. The
**smaller** alternative is not a new world at all: it is to re-run the `pm` families' journey
with the reserved instances **un-reserved**, to measure whether the predecessor's abstention
is a property of the **domain** or of the **reservation rule**. That is a change to the
instrument, not to the mechanism, and it is the cheaper of the two.

**Evidence.** `docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md` §5, §10 and §12;
`docs-v2/engineering/evidence/crj01-dwa/CRJ-01-DWA-IDENTIFIABILITY.txt` (the two blockers);
`docs-v2/engineering/evidence/crj01-dwa/CRJ-01-DWA-ROWS.json` (`family_misspecification` is
0 in 14 of the 16 rows, and 2 in `dwa-w2`'s control arm — where an instrument that lies
consistently produces the signal that the model was wrong, which the wave does **not** claim
to separate from a lying instrument). **Status:** OPEN — the wave preregistered the next
experiment and did not commission the world.

### Q-DWA-02 — `dwa-w1`'s reserved instances cannot tell the regimes apart, so W1's reserved counts are not adaptation evidence

**Question.** The evaluation instrument fixed the reserved instances by a **blind structural
rule** — the first and the last canonical assignment key — and warned **in advance** that in
`dwa-w1` those two assignments are the same under **both** regimes. The measurement confirmed
it: the **disabled** arm of `dwa-w1` asserted **no wrong** reserved value, because there was
nothing wrong to assert. The wrong assertion in the disabled arm appears only in `dwa-w2`,
whose reserved instances do discriminate. So `dwa-w1`'s before/after reserved counts measure
**the instrument**, not the adaptation, and only `dwa-w2`'s do.

**Why it is an owner question.** The wave's headline unit is the **world**, and two worlds
whose reserved instances behave differently cannot be counted the same way. The honest
reading — "the reserved evaluation is informative in one of the two worlds" — is a weaker
result than "in two of two", and whether the wave is accepted on that reading is the owner's
call. The alternative is to commission a **third** world whose reserved instances
discriminate, which raises `Q-DWA-5` in the design from its default of two worlds to three.

**Evidence.** `docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md` §1, §4 and §6;
`docs-v2/engineering/evidence/crj01-dwa/CRJ-01-DWA-ROWS.json` (`dwa-w1` arm C:
`reserved_after` 2 correct / 0 incorrect; `dwa-w2` arm C: 1 correct / 1 incorrect);
`docs-v2/engineering/evidence/crj01-dwa/CRJ-01-DWA-REPRODUCTION-green.xml` (the oracle
crosscheck). **Status:** OPEN — the wave reported the asymmetry and did not commission a
third world.

### Q-CDP-01

**First read of circular support · 28 December 2026 · OPEN.** An imported
claim can have a rule without any finite path back to testimony or
observation. The [comparison](../engineering/CDP-NATIVE-STATUS.md#first-read-and-withdrawal)
found that the first read permits answers and teaching even though the
same proof fails after loss of its last supporting premise.

**Owner decision required.** Determine whether a stored verdict is sufficient
in this case or whether the reader must require a finite proof before
answering, teaching and grading. OD-087 already covers absent rules. This
case has recorded rules. Verify any change with independent alternatives,
historical reads, the two evaluators and restart. Preserve the archive.
