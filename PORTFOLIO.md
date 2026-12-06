# MATRIX

MATRIX is an open Java research project for engineering teams that need to inspect the claims, sources, and limits behind an inference. It models source, claim, evidence, and derivation explicitly and evaluates compiled forms on the serving path. Research that acquires or revises knowledge has a separate lifecycle.

## Architecture decision

A generated answer with a reconstructed explanation is difficult to audit. MATRIX uses explicit claims and compiled Boolean forms, with evidence and applicability tracked beside the result. The alternative of using a learned procedure on a new task is compared against reference inference and exact replay. The registry identifies which implementations have a named serving path.

## Evidence

| Scope | Status and evidence |
| --- | --- |
| Source, claim, evidence and derivation model | Implemented. See the [canonical project state](docs-v2/governance/PROJECT-STATE.md) and [capability registry](docs-v2/architecture/CAPABILITY-REGISTRY.yml). |
| Bounded report journey | Tested against the packaged local application. See the [journey demonstration](docs-v2/engineering/CRJ-01-JOURNEY-DEMONSTRATION.json). |
| Transfer comparison on the served path | Recorded result on the reported corpus: 10 of 12 grounded in the procedure arm, 12 of 12 in the reference arm. Runtime differences were within noise. See the [report](docs-v2/engineering/CRJ-01-H2-SERVED-TRANSFER.md). |
| Sealed transfer evaluation | Planned. See the [hypothesis register](docs-v2/research/HYPOTHESES.md) and [roadmap](docs-v2/governance/ROADMAP.md). |
| Production operation | Production adoption and generalization require separate evidence. |

## Reproduce the retained evidence

Use a checkout of the documented experiment revision. From the repository root, run `(cd docs-v2/engineering/evidence/crj01-h2-served-transfer && sha256sum -c CHECKSUMS.sha256)`. This checks retained artifacts. Follow the experiment report for the run procedure. For Java tests, use the Gradle wrapper and JDK 25 as documented in the project state.

Alexander Narbaev owns this repository. The project records AI-assisted engineering and the limits of the single-owner review process in its [canonical state](docs-v2/governance/PROJECT-STATE.md). The retained experiments establish project results. Individual implementation credit should be traced to the relevant changes and review records. See [LICENSE](LICENSE) for AGPL-3.0 terms.
