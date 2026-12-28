# MATRIX local verification and architecture review

This is the 27 December checkpoint. The [subsequent full runs](CDP-NATIVE-STATUS.md#full-core-and-native-verification)
cover PostgreSQL, both native executables and the integrated changes in PR #112.
The observations below describe the earlier snapshot.

**CDP-VERIFY · 2026-12-27 · coordinator · local, uncommitted · scoped regression passed.**
[Develop](https://github.com/AlexanderNarbaev/agi/tree/befe5d51e36aa7c8af92db777ddd9c10239e63d5)
at `befe5d51e36aa7c8af92db777ddd9c10239e63d5` is the parent. The
[run record](evidence/cdp-verify/run.json) identifies the actual changes, test filters,
input and result hashes. The [implementation wave](CDP-LOCAL-STATUS.md) describes the modes.
This is local engineering evidence. The [roadmap](../governance/ROADMAP.md),
[cognitive program](../governance/COGNITIVE-DEVELOPMENT-PROGRAM.md) and
[acceptance criteria](CRJ-01-ACCEPTANCE.md) retain their separate authority.

**Decision.** Keep the local H1 milestone. Withhold any claim of a learning advantage,
a general solution to sensor faults, production federation or a hardware gain.
The most immediate deployment blockers are the unavailable PostgreSQL readiness
dependency and two reproduced families of boundary defects described below.
No release, CI, public research update, ownership transfer or capability promotion.

## Lineage and reproducibility

* Direct Git transport timed out. The original GitHub objects for the missing
  integrations were recovered by object ID through the GitHub API. Local HEAD
  and GitHub agree on root tree `76a1941cbbe360468b93d4effef918b216068146`.
  All 6,416 paths were reconciled, including three LFS expansions by digest.
  The source reconstruction had one executable-bit difference. Develop's mode for
  `scripts/crj01-hf-stage2-packaged-bridge.sh` was retained. Run it with Bash.
  The main 71-file input applied cleanly on this base. Subsequent fixes are in
  the local delta. The earlier reconstructed checkout supplied no final test counts.
* GitHub develop was checked again after the trials. Open #108 studies witness
  timing. Its five paths are disjoint from this delta. #109 and #110 concern the
  web UI. None is part of this run. The private branch inventory preserves the
  original 67 local branch histories, 14 worktrees, five stash entries and 60
  GitHub heads. The release branch was only fast-forwarded locally. Only inactive
  branches with a recovery path were archived, including the old develop.
* JDK 25, Gradle 9.6.0 in offline mode, one worker, one test fork with an 8 GiB
  heap ceiling, four logical processors visible to the JVM. A second read-only
  dependency cache supplied missing artifacts. No dependency or build file changed.
  Heavy invocations were serialized. Host load, available RAM, swap, disk and Java
  RSS were sampled in the external `load.log`. These are host observations.
  Per-task energy, total cost by arm, token cost and CI cost are NOT_INSTRUMENTED.
* The test catalogue's EA.1 review ref `546b2f3c` was recovered from GitHub.
  The distinct unpublished worker identifiers `7453d12`, `faf4773` and `a7c0aa4`
  remain in [the original checkpoint](CRJ-01-EA1-CHECKPOINT.md) section 1.
  The catalogue note now points to that source. No historical totals, scope filters,
  baseline revisions, validator rules or thresholds changed.
* Reproduce in a fresh worktree at the parent with the verified patch, never on a
  live store. The external evidence directory contains `limits.gradle`, `commands`,
  `timeline`, scoped `xml/`, `dev/`, health and packaged results. Use each run's
  argv and environment in the run record. Keep the RED switches off for normal
  regression. Archive each fresh XML directory before the next Gradle test command.
  The H2 legacy writer recreates a working JSON under engineering with its original
  date and baseline labels. We required an absent target, archived the generated
  copy separately and left the historical retained evidence untouched.

## Executed evidence

The project-wide Gradle `assemble` and gateway `installDist` succeeded. Tests were
separate. The 14 main invocations produced **120 distinct JUnit XML suites,
679 test records, 676 passed, three skipped, zero failures, zero errors**. All changed
JUnit test classes have a corresponding XML. Filtered-out tests are outside this
denominator. No full core suite, native image, new benchmark, externally exposed
security journey, CI or publication. The local security and Article I scopes ran.

| Evidence | Result | Interpretation |
|---|---|---|
| Five core scopes for protection, review, lamp, served cycle and knowledge | 219 records, one skipped | Includes standing, time injection, changed payload and instrument negative controls |
| Continuity, H2, security, history and claim CLI | 208 records, no skips | Direct JVM and disposable storage tests, including restart and revision handling |
| Hypothesis formation, EA.1, discovery, revision and dynamic worlds | 180 records, one skipped | An assertion about a negative experiment can pass |
| Brain and gateway | 72 records, one skipped | Isolated research and peer contracts |
| Packaged report journey | 20/20 | Loopback HTTP, digest readback, refusal on different question, replay, CLI promotion, restart, later method selection |
| Chain isolation and broken copies | 32/32 and 19/19 | The isolated boundaries held and the gate detected the injected violations |
| Packaged cognitive process deaths | 37/37 | After observation commit the retry returned 409 INDETERMINATE, after claim it ran once, after completion it replayed without a new occurrence |
| Packaged standing control J | 36/36 | Recovery after external test injections and real process kills |
| HF lifecycle, packaged bridge and confirmation laboratory | 19/19, 29/29 and 58/58 | Bounded local fixtures, distinct from authenticated two-node production use |
| Formal gate | 15/15 | The checked models only |

Two skips require the owner's store or runtime observations, absent by design.
The third is the intentionally inverted family-certification assertion. With
`CRJ01_HF_RED=true` it failed at the expected empty verdict. Its XML is separate.
Earlier failures, optional experiments and repeated runs do not enter the totals.

The packaged applications used the project's loopback Redis double, which stores
nothing. The first W45 run failed to start without Redis. Its new explicit
`W45_REDIS_STUB=1` mode binds a private ephemeral port and cleans up its child.
The original default is unchanged. This verifies SQLite recovery only. A separate
health probe returned 200 for liveness and 503 for readiness and aggregate health.
The reactive PostgreSQL check failed to connect at loopback port 5433. Preserve
that signal and the open readiness decision in ROADMAP section 5.

## Corrections after reproduction

* A direct timestamp on the report acquisition route failed Article I and ignored
  the fixed workbench clock. It now uses that injected clock. UTC defaults and the
  authorization decision are unchanged. The import gate and the fixed-time case pass.
* A mixed-measurement fixture can contain opposing values in a single claim. Assert
  both values and the absence of a spurious conflict for a duplicate. A helper with
  parameters in the complexity recorder no longer bears an invalid test annotation.
* The DEV instrument now rejects incomplete historical coverage, inconsistent replay
  applicability and key reuse after normalization. Missing import bindings and
  unsuccessful priming retain the scheduled rows with unavailable timings. Lamp
  preflight checks the actual scoring lookup. A refused claim cannot silently
  replace the selected learning mode. No frozen gold or threshold changed.
* The no-revision acquisition arm accepts genuine offer outcomes without inventing
  a revision. The learning audit separates role exclusion from refusal and withholds
  class metrics without support. The label remains a proxy outside the checked domain.

## Architecture supervision

Use [the registry](../architecture/CAPABILITY-REGISTRY.yml) for official statuses.
Its 60 rows include historical statements and removed paths. Implementation has
54 IMPLEMENTED, five UNKNOWN and one BLOCKED. Operation has 32 SERVED, five ACTIVE,
seven EXPERIMENTAL, seven DORMANT, seven UNKNOWN and two REMOVED. Ten rows are
integration ISLANDs including the connectome, biochemistry, shared runtime, plugin
system, native boundary and learning adapter. These axes cannot be added together
or interpreted as a fraction of the mission. The inventory is a dated reading.
This wave did not execute every registered capability.

The [historical caller map](CRJ-01-REACHABILITY.md) identified five breaks. The
later local journey narrows BREAK-4 by selecting a learned procedure for a
different question. BREAK-1 still lacks evidence of reuse through the production
inference stage. BREAK-2 still lacks default kernel delegation. BREAK-3 is
configuration dependent. BREAK-5 is an intentional store boundary and requires
governed exchange. Chain A and B must not share a store.

| Program contract and task | What exists and was observed | What prevents a stronger conclusion |
|---|---|---|
| Perception and concepts · COG-00/02 · C2A.1–3 | Workbench import produces attributed candidates. Premise, conflict and definition probes now assert outcomes. | Workspace names do not disambiguate every referent. Test identical text across different sources before inferring unique provenance from the old H2 or definition lookup. |
| Epistemic memory · COG-02 · G1/G2 | Source views, revision selection, changed-payload conflict, retained dispositions and isolated stores have executable controls. | Standing crossed model and intermediate context boundaries in the extra test below. Recheck historical projections, later withdrawal of previously learned support and fingerprint coverage of changed learning state. |
| World models · AD, WMR, DWA, EA.1 and HF | Authorized probe, held contradictions, versioned activation, epoch transitions and a synthetic independent channel are exercised. | AD-04/05 lack independent advantage and reserved evidence. AD-06 has a scratch alternative only. WMR-06 and DWA-09 still require independent discrimination of prior error from channel error. |
| Method selection · COG-03 · G0/G5 | ReportJourneyPlanner and KernelSelector select a procedure or a reference. Forced method controls have explicit prerequisites and budgets. | Selection depends on cost history. Hold the ledger fixed for replay. A RESOURCE_LIMITED decision needs separate enforcement review in CognitiveSolver. Budget declarations and timing alone do not prove efficiency. |
| Learning and consolidation · COG-01/04 · G3 | Versioned procedures survive restart. The observed-only procedure control succeeded. The combined claim path was refused because dev-validation-0 lacked the required citation. All dependent C rows remain unexecuted. | An independent two-domain freeze, untouched third corpus, isolated oracle, full provenance and a precommitted budget are outstanding. The inspected cases remain DEV. No automatic organic promotion or statistically supported gain. |
| Authorized action · COG-03 · G4 | The packaged report path requires consent, writes a bounded artifact, observes its bytes, records a trace and replays after restart. | In ArtifactReportResource, a readable verification mismatch can still reach retention and a successful response. Exercise that failure and late trace append failure separately before admitting effects as learning evidence. |
| Federation and hardware · COG-05/06 · H3 | Signed candidate and task contracts, inbox, direct coordinator and isolated CPU comparisons exist. | Replay, cancellation, report subject binding, revocation, task lineage and authenticated transport need independent end-to-end checks. E3 still lacks a durable payload decision. E4 and device activation require an actual bottleneck and quality-preserving whole-task gains. |

### H2 and control interpretation

* H2 DEV had five validation, five novel and two out-of-support cases. The reference
  met 12/12, novel-key exact replay 0/12, primed repeat 12/12, forced learned
  procedure 10/12 and ordinary selection 12/12. Ordinary selection used the
  procedure ten times and the reference twice. On the five novel cases both
  reference and procedure met 5/5. No advantage over the reference. The counts
  include correct dispositions where applicable. The public legacy oracle resolves
  some IDs by text, so keep its result separate from source-bound evaluation.
* The unassisted matched histories remain ambiguous. The later matched re-acceptance
  uses the specified synthetic witness. The packaged controls test that boundary.
  A physical independent measurement producer with occurrence, environment, epoch,
  revision, failure model and revocation is missing.
* The retained Stage 2 rows reproduce **FAIL** on control 2, persistent change.
  The transient observation and keyless resubmission rows are NOT_EXECUTED.
  Additional temporal contrast experiments are separate conditions. The test of
  activation can pass while evaluation abstains. Neither the alternate timed
  instrument nor [PR #108](https://github.com/AlexanderNarbaev/agi/pull/108)
  corrects the historical outcome by relabelling it.

### Boundaries requiring a named decision

The main delta retains existing serving policy. Two **separate** local Level 2
patches were exercised together in a disposable source copy. With only their new
test hunks on the main code, four gateway assertions and one lineage assertion
failed. With the proposals, all 51 gateway and 29 standing/cycle records passed.
A final rerun of the two affected classes passed. These 80 records are excluded
from the 679 main records. Do not expose a network service based on these tests.

* `OPTIONAL-lineage-level2.patch` delegates applicability to the bounded traversal.
  Current applicability included another model and descendants through a different
  epoch or environment. The legacy parent walk can also loop on an unrelated
  cycle. Never feed a malformed store to the old walk. The bounded mode handles
  the cycle in a separate test. Changing serving eligibility and order needs review.
* `OPTIONAL-bridge-level2.patch` requires a matching signed request before releasing
  stored envelopes, conditions the execution claim on ACCEPTED and maintains the
  cancelled status across replay. The shared receiver can still disclose decision
  metadata before new validation. Single-writer behavior and accurate effect
  reporting remain prerequisites. No new authority, schema, credential, network
  exposure or authentication policy is supplied.

## Remaining work in dependency order

1. Preserve the independent controls and resolve the two serving decisions above.
   Reproduce retention failure, stale claims and acquisition interruption on
   disposable data. Resolve readiness separately under TASK-W46-10.
2. Keep R-EPIS-11 open until every probe has a discriminating control.
   EPISTEMIC.13 still needs positive retrieval and citation repairs without new
   confident errors. EPISTEMIC.15 has only local formatting repairs. C2A.4/5 and
   EPISTEMIC.11 require representative authorized labels and a held-out outcome
   check. Q-AD-II-01 through 03 remain open. No live fold, extraction or gate change.
3. Satisfy COG-01 under OD-081 through OD-083 before claiming COG-04. Keep the
   two-case minimum against each baseline, independent roles, matching tasks and
   separately recorded refusals. An immutable receipt cannot establish real isolation.
4. Keep COG-05 conditional on approved network and evidence authority and COG-06
   conditional on an observed bottleneck. C2A.7, major upgrades, frozen policy,
   release, long full-suite runs and publishing remain outside this local stage.

**VALUE_CHECKPOINT · ENGINEERING_MAINTENANCE.** O1 gains a current caller and
dependency map. O2 retains one registry per subject. O3 has reproducible local
filters and scoped evidence. Historical document debt and unmeasured economics
remain. No new DESIGN-58 level or public research claim. The next decision is
controlled integration review.
