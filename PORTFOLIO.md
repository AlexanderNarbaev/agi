# MATRIX

MATRIX asks whether a program can learn a procedure, apply it to a new task
and explain when the old procedure has stopped working. The project gives
engineers a local Java workbench for inspecting that question.

Consider a team that updates a manual. Yesterday's report cited a sentence
that still appears in today's edition. An engineer needs to see which version
supported the report, whether the answer still applies and who can authorize
a new action. In the tested case MATRIX keeps the old answer available,
explains the current abstention and blocks the old procedure pending separate
revalidation.

## Architecture decision

MATRIX keeps the claim, its source, the supporting passage and the derivation
separate. After an authorized write, a second reader checks what reached
storage. A mismatch returns HTTP 503. If recording the history fails, the
caller gets a warning and the result stays out of learning. A later request
may reuse a verified procedure only within its scope.

The [architecture review](docs-v2/engineering/CDP-ARCHITECTURE-REVIEW.md)
traces these choices back to the Boolean prototype. It identifies where the
code runs, where a test connects otherwise separate parts and which decisions
remain with the owner.

## Evidence

| Scope | Status and evidence |
| --- | --- |
| Source, claim, evidence and derivation model | Implemented. See the [canonical project state](docs-v2/governance/PROJECT-STATE.md) and [capability registry](docs-v2/architecture/CAPABILITY-REGISTRY.yml). |
| Bounded report journey | Tested against the packaged local application. See the [journey demonstration](docs-v2/engineering/CRJ-01-JOURNEY-DEMONSTRATION.json). |
| Transfer comparison on the served path | Recorded result on the reported corpus: 10 of 12 grounded in the procedure arm, 12 of 12 in the reference arm. Runtime differences were within noise. See the [report](docs-v2/engineering/CRJ-01-H2-SERVED-TRANSFER.md). |
| Five new DEV questions, separate experiment | Reference and learned procedure each gave 5/5 grounded answers. Fresh exact replay gave 0/5. See [comparison arms](docs-v2/engineering/evidence/cdp-native/dev-scoring.json). |
| Learning from an offline teacher | A lookup table reproduced known inputs. On new inputs it tied a constant answer at 1,528/3,000. See [EXP-009B](docs-v2/research/reports/EXP-009-report.md). |
| Sealed transfer evaluation | Planned. See the [hypothesis register](docs-v2/research/HYPOTHESES.md) and [roadmap](docs-v2/governance/ROADMAP.md). |
| Production operation | Production adoption and generalization require separate evidence. |

## Inspect the evidence locally

Run `python3 -B scripts/check_cdp_evidence.py` from the repository root.
The reader checks the committed measurements, selected source digests and
failure cases. It makes no network calls and reruns no experiments.

## Check the earlier transfer experiment

Use a checkout of the documented experiment revision. From the repository root, run `(cd docs-v2/engineering/evidence/crj01-h2-served-transfer && sha256sum -c CHECKSUMS.sha256)`. This checks retained artifacts. Follow the experiment report for the run procedure. For Java tests, use the Gradle wrapper and JDK 25 as documented in the project state.

Alexander Narbaev owns this repository. The project records AI-assisted engineering and the limits of the single-owner review process in its [canonical state](docs-v2/governance/PROJECT-STATE.md). The retained experiments establish project results. Individual implementation credit should be traced to the relevant changes and review records. See [LICENSE](LICENSE) for AGPL-3.0 terms.
