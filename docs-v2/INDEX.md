# INDEX — MATRIX Docs v2

[Architecture review](engineering/CDP-ARCHITECTURE-REVIEW.md) maps the seven program contracts,
the three horizons and the next decisions. [Native and skipped-test verification](engineering/CDP-NATIVE-STATUS.md)
records the follow-up for [PR #112](https://github.com/AlexanderNarbaev/agi/pull/112).

[Checking saved citations](engineering/CDP-EVALUATION-STATUS.md) covers the public DEV
record and synthetic evaluator inputs. [Cost forecasts](engineering/CDP-ARCHITECTURE-REVIEW.md#when-no-estimate-fits)
explain how to distinguish an estimate from execution.

[Practice and transfer](engineering/CDP-ARCHITECTURE-REVIEW.md#can-practice-look-like-progress)
links the developmental loop to [teacher evaluation](research/DISTILLATION-LEDGER.md).
Use the [offline evidence reader](../scripts/check_cdp_evidence.py) to check the recorded results.

[Level 2 integration and regression](engineering/CDP-LEVEL2-STATUS.md) covers
the authorized Bridge and lineage changes, PostgreSQL and the separate control 2 recheck.
The earlier [local verification and architecture review](engineering/CDP-VERIFY-STATUS.md)
covers the [implementation handoff](engineering/CDP-LOCAL-STATUS.md), measured limits
and outstanding program dependencies. No capability status has changed.

**Статус:** `ACTIVE` · **Дата:** 2026-11-04 · **Волна:** W46.2 (задача T2)
**Что это:** оглавление **разделов** дерева `docs-v2`, а не второй реестр документов. Перечисление
всех 849 документов здесь было бы вторым реестром — и таким, который разойдётся с деревом.
Поэтому здесь разделы, а документы перечислены там, где они нужны поштучно.

> **Полный реестр — [docs-v2/engineering/W46-DOCUMENT-AUDIT.csv](engineering/W46-DOCUMENT-AUDIT.csv):**
> 893 строки, по одной на документ, с колонками `path`, `category`, `status`,
> `current_or_historical`, `wave`, `last_meaningful_update`, `known_stale_reference`,
> `successor`. Из них **862** — под `docs-v2/`. Реестр сделан в W46.0; волна W53 (распределённое
> когнитивное исполнение) внесла в него **свои 12 документов и новую строку
> `docs-v2/waves/INDEX.md`** (`CANONICAL`) — 13 строк, — и переклассифицировала `WAL-021` из `ACTIVE` в
> `HISTORICAL` — это отчёт о завершённой волне W32, как и все 319 его соседей.
> **Оставшийся долг — 69 markdown-документов** под `docs-v2/`, которых нет в реестре
> (реестр ведёт **markdown-документы**; машинно-читаемые артефакты волны — JSON — в него не
> входят по его же соглашению): governance-набор
> (11), отчёты инженерных волн W46.0–W52 (41), исследования (6), спецификации W47 (3),
> операции (2), демонстрация (4), архитектура (1), дизайн W47 (1). Это **унаследованный** долг:
> обязательство «реестр документов остаётся согласованным» стоит в ROADMAP §9, и ни одна из
> волн, создавших эти документы, его не закрыла. Волна W53 закрыла **свою** часть и назвала
> остальное.
> **Каноническая навигация — [governance/ROADMAP.md](governance/ROADMAP.md) плюс
> governance-набор ниже.**

---

## 1. Канонические документы — читать первыми

| тема | документ |
|---|---|
| current proposed scientific program | [governance/COGNITIVE-DEVELOPMENT-PROGRAM.md](governance/COGNITIVE-DEVELOPMENT-PROGRAM.md) |
| mission-to-code reconciliation | [engineering/COGNITIVE-MISSION-RECONCILIATION.md](engineering/COGNITIVE-MISSION-RECONCILIATION.md) |
| CRJ-01 reproducible acceptance | [engineering/CRJ-01-ACCEPTANCE.md](engineering/CRJ-01-ACCEPTANCE.md) |
| English agent execution commission | [engineering/AGENT-COMMISSION-COGNITIVE-PROGRAM.md](engineering/AGENT-COMMISSION-COGNITIVE-PROGRAM.md) |
| CRJ-01 execution plan, task DAG and budget | [engineering/CRJ-01-EXECUTION-PLAN.md](engineering/CRJ-01-EXECUTION-PLAN.md) |
| CRJ-01 value checkpoint (the wave's result) | [engineering/CRJ-01-VALUE-CHECKPOINT.md](engineering/CRJ-01-VALUE-CHECKPOINT.md) |
| CRJ-01 source-grounded reachability map (COG-00) | [engineering/CRJ-01-REACHABILITY.md](engineering/CRJ-01-REACHABILITY.md) |
| CRJ-01 risk verdict: idempotency and the false-green instruments (COG-02) | [engineering/CRJ-01-RISK-VERDICT.md](engineering/CRJ-01-RISK-VERDICT.md) |
| CRJ-01 preregistration draft, NOT frozen (COG-01) | [engineering/CRJ-01-PROTOCOL.md](engineering/CRJ-01-PROTOCOL.md) |
| CRJ-01 packaged journey demonstration (the local milestone) | [engineering/CRJ-01-JOURNEY-DEMONSTRATION.json](engineering/CRJ-01-JOURNEY-DEMONSTRATION.json) |
| CRJ-01 arm C: the governed learned competence, built and measured | [engineering/CRJ-01-ARM-C.md](engineering/CRJ-01-ARM-C.md) |
| CRJ-01 the instruments: the two oracles, built and proven | [engineering/CRJ-01-INSTRUMENTS.md](engineering/CRJ-01-INSTRUMENTS.md) |
| CRJ-01 **the development record: everything needed to continue on another machine** | [engineering/CRJ-01-DEVELOPMENT-RECORD.md](engineering/CRJ-01-DEVELOPMENT-RECORD.md) |
| CRJ-01 the source-revision applicability gain (PRODUCT_GAIN) | [engineering/CRJ-01-SOURCE-REVISION-APPLICABILITY.md](engineering/CRJ-01-SOURCE-REVISION-APPLICABILITY.md) |
| CRJ-01 the retained evidence of the source-revision gain | [engineering/evidence/crj01-source-revision/README.md](engineering/evidence/crj01-source-revision/README.md) |
| CRJ-01 the retained evidence of the premise-refutation negative result | [engineering/evidence/crj01-premise-negative/README.md](engineering/evidence/crj01-premise-negative/README.md) |
| CRJ-01 the checkout consolidation: two checkouts → one canonical repository | [engineering/CRJ-01-CHECKOUT-CONSOLIDATION-REPORT.md](engineering/CRJ-01-CHECKOUT-CONSOLIDATION-REPORT.md) |
| CRJ-01 the retained manifests, classified: what verifies where, and what is held back | [engineering/evidence/crj01-source-revision/MANIFESTS.md](engineering/evidence/crj01-source-revision/MANIFESTS.md) |
| CRJ-01 the durable, versioned world model on the served route — the wave's report, with its two retained negatives | [engineering/CRJ-01-WORLD-MODEL-REVISION.md](engineering/CRJ-01-WORLD-MODEL-REVISION.md) |
| CRJ-01 the world-model revision's contract: the hypotheses, the falsifiers and the controls, written before it ran | [engineering/CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md](engineering/CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md) |
| CRJ-01 the next experiment's design: independently specified worlds and a controlled real rule change | [engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md](engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md) |
| CRJ-01 the durable world model's retained evidence, its two independent reviews and its manifest | [engineering/evidence/crj01-wmr/README.md](engineering/evidence/crj01-wmr/README.md) |
| CRJ-01 the adaptation to a changing world — the wave's report, with the measured rows and the two retained structural blockers | [engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md](engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md) |
| CRJ-01 the dynamic-world adaptation's contract: the falsifiers, the arms and the chronology, written before it ran | [engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-PREREGISTRATION.md](engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-PREREGISTRATION.md) |
| CRJ-01 the dynamic-world adaptation's retained evidence, its two independent reviews and its manifest | [engineering/evidence/crj01-dwa/README.md](engineering/evidence/crj01-dwa/README.md) |
| текущее состояние проекта | [governance/PROJECT-STATE.md](governance/PROJECT-STATE.md) |
| дорожная карта и задачи | [governance/ROADMAP.md](governance/ROADMAP.md) |
| принятые решения | [governance/DECISION-REGISTER.md](governance/DECISION-REGISTER.md) |
| риски | [governance/RISK-REGISTER.md](governance/RISK-REGISTER.md) |
| открытые вопросы | [governance/OPEN-QUESTIONS.md](governance/OPEN-QUESTIONS.md) |
| протокол агента | [governance/AGENT-OPERATING-PROTOCOL.md](governance/AGENT-OPERATING-PROTOCOL.md) |
| статусы документов (словарь) | [governance/DOCUMENT-STATUS-POLICY.md](governance/DOCUMENT-STATUS-POLICY.md) |
| возможности (машиночитаемо) | [architecture/CAPABILITY-REGISTRY.yml](architecture/CAPABILITY-REGISTRY.yml) |
| области тестов и база | [engineering/TEST-CATALOGUE.yml](engineering/TEST-CATALOGUE.yml) |
| лимиты машины и ресурсов | [operations/RESOURCE-BUDGETS.md](operations/RESOURCE-BUDGETS.md) |

---

## 2. Как навигировать

1. **Состояние и что делать дальше** — `PROJECT-STATE.md`, затем `ROADMAP.md`.
2. **Что система умеет на самом деле** — `architecture/CAPABILITY-REGISTRY.yml`: четыре оси
   (реализовано / встроено / проверено / работает сейчас). `SERVED` допустимо только при
   названном `serving_path`.
3. **Что было сделано** — `docs-v2/waves/INDEX.md` (хронологический журнал волн).
4. **Что изучалось** — `docs-v2/research/RESEARCH-INDEX.md` и
   `docs-v2/research/NEGATIVE-RESULTS-INDEX.md`.
5. **Полный перечень** — реестр `W46-DOCUMENT-AUDIT.csv` (см. врезку выше).
6. **Формальные контракты и карта реализации** — `formal/spec-implementation-map.yml`
   и `architecture/FORMAL-CONTRACTS.md`.

---

## 3. Разделы `docs-v2`

| Раздел | Где | Что внутри | Документов | Статусы |
|---|---|---|---|---|
| Governance | `governance/` | канонические документы проекта | 11 | CANONICAL |
| Архитектура | `architecture/` | карта возможностей, топология, ADR, заявки на изменение | 21 | 19 ACTIVE, 2 CANONICAL |
| Инженерия | `engineering/` | карты W44–W53, отчёты волн, инварианты, план | 82 | 79 ACTIVE, 2 CANONICAL, 1 NORMATIVE |
| Операции | `operations/` | раннбук, развёртывание, лимиты, параметры настройки | 14 | ACTIVE |
| Спецификации | `specifications/` | SPEC-000… и её наследники | 17 | 10 NORMATIVE, 7 ACTIVE |
| Дизайны | `designs/` | проектные решения DESIGN-01…84 (+ `designs/drafts/`) | 89 | 19 NORMATIVE, 70 ACTIVE |
| Исследования | `research/` | гипотезы, отчёты, протоколы, сводки (+ `reports/`, `protocols/`, `summaries/`) | 182 | 169 RESEARCH, 6 ACTIVE, 5 NORMATIVE, 1 REFERENCE, 1 UNVERIFIED |
| Волны | `waves/` | хронологический журнал волн | 321 | 320 HISTORICAL, 1 CANONICAL |
| Уровни | `levels/` | нормативные документы по уровням | 24 | NORMATIVE |
| Парадигма | `paradigm/` | рамка проекта | 9 | 8 NORMATIVE, 1 ACTIVE |
| Наука | `science/`, `science-v2/` | субстратные модели, основания, открытые проблемы | 9 | 5 RESEARCH, 3 ACTIVE, 1 NORMATIVE |
| Экосистема | `ecosystem/`, `ru/ecosystem/` | внешний вид MATRIX: API, SDK, архитектура, xAI | 36 | ACTIVE |
| Алгоритмы | `algorithms/` | описания алгоритмов | 12 | ACTIVE |
| Прочее | `quality/`, `releases/`, `archive/`, `story/`, `guide/`, `templates/`, `vision/`, `proposals/`, `security/`, `specs/` | качество, релизы, архив, нарратив, гайды, предложения | 40 | 25 ACTIVE, 8 HISTORICAL, 4 ARCHIVED, 2 UNVERIFIED, 1 NORMATIVE |
| Корневые файлы `docs-v2/` | `SUMMARY.md`, `STYLE-GUIDE.md`, `TRANSFORMATION-PLAN.md`, `DEPLOYMENT-REPORT.md`, `index.md` | сводка, стиль, план трансформации, отчёт о развёртывании, страница сайта | 6 | ACTIVE |

Счётчики — из `W46-DOCUMENT-AUDIT.csv`; `governance/` (11 документов) в реестр ещё не попал
(см. врезку в шапке) — это унаследованный долг, а не ошибка этого реестра.

---

## 4. Крупные каталоги

| Каталог | Что это | Файлов | Статус | Свой индекс |
|---|---|---|---|---|
| `docs-v2/waves/` | журнал волн: по файлу на волну, от WAL-001 до W46 | 321 | 320 HISTORICAL, 1 CANONICAL | [waves/INDEX.md](waves/INDEX.md) |
| `docs-v2/research/` | тело исследований: регистры гипотез, отчёты экспериментов, протоколы, сводки | 200 | 169 RESEARCH (в реестре 182 документа) | [research/RESEARCH-INDEX.md](research/RESEARCH-INDEX.md), [research/NEGATIVE-RESULTS-INDEX.md](research/NEGATIVE-RESULTS-INDEX.md) |
| `docs-v2/designs/` | проектные решения DESIGN-01…84, включая черновики | 90 | 19 NORMATIVE, 70 ACTIVE (в реестре 89 документов) | по имени файла `DESIGN-NN-…` |
| `docs-v2/levels/` | нормативные документы по уровням | 24 | NORMATIVE | по имени файла |
| `docs-v2/_raw/` | архив pre-v2 дерева; **в реестр не входит** (аудит исключает pre-v2 архив) | 316 | ARCHIVED | только для исторической справки |

---

## 5. Исторические волны — ссылки, которые остаются

Семейства волн и документы, к которым они относятся. Каталоги `waves/` и `research/`
перечислены поштучно в своих индексах; здесь — только те, что нужны для чтения.

| семейство | документы |
|---|---|
| W31 — доктрина междисциплинарных исследований | [research/MATRIX-CROSS-DISCIPLINARY-RESEARCH.md](research/MATRIX-CROSS-DISCIPLINARY-RESEARCH.md), [designs/DESIGN-54-hdc-bitnet-hybrid-brain.md](designs/DESIGN-54-hdc-bitnet-hybrid-brain.md), [DESIGN-55-russian-asian-cybernetics-integration.md](designs/DESIGN-55-russian-asian-cybernetics-integration.md), [DESIGN-56-fuzzy-bit-continuous-relaxation.md](designs/DESIGN-56-fuzzy-bit-continuous-relaxation.md), [DESIGN-57-nyaya-4-logic.md](designs/DESIGN-57-nyaya-4-logic.md), [DESIGN-58-capability-levels-roadmap.md](designs/DESIGN-58-capability-levels-roadmap.md), [DESIGN-59-nca-brain.md](designs/DESIGN-59-nca-brain.md), [research/summaries/W31-CROSS-DISCIPLINARY-SYNTHESIS.md](research/summaries/W31-CROSS-DISCIPLINARY-SYNTHESIS.md) |
| W41 — проверка реальности и доказательное рассуждение | [engineering/W41-REALITY-AUDIT.md](engineering/W41-REALITY-AUDIT.md), [engineering/W41-LOCAL-ALPHA-V0.2.md](engineering/W41-LOCAL-ALPHA-V0.2.md), [designs/DESIGN-70-evidence-grounded-reasoning.md](designs/DESIGN-70-evidence-grounded-reasoning.md), [research/W41-RESEARCH-A-LEARNING-SCIENCE.md](research/W41-RESEARCH-A-LEARNING-SCIENCE.md), [W41-RESEARCH-B-COGNITIVE-SYSTEMS.md](research/W41-RESEARCH-B-COGNITIVE-SYSTEMS.md), [W41-RESEARCH-C-KNOWLEDGE-ENGINEERING.md](research/W41-RESEARCH-C-KNOWLEDGE-ENGINEERING.md) |
| W51 — когнитивный рантайм, мост между цепями, плагины, граница Java/C | [engineering/W51-AUDIT.md](engineering/W51-AUDIT.md), [engineering/W51-ARCHITECTURE-MAP.md](engineering/W51-ARCHITECTURE-MAP.md), [engineering/W51-STATUS.md](engineering/W51-STATUS.md), [engineering/W51-JAVA-C-BOUNDARY.md](engineering/W51-JAVA-C-BOUNDARY.md),
       [engineering/W51-PERFORMANCE.md](engineering/W51-PERFORMANCE.md),
       [engineering/W51-EPISTEMIC-EVALUATION.md](engineering/W51-EPISTEMIC-EVALUATION.md), [engineering/ADR-W51-01-cognitive-runtime-and-bridge.md](engineering/ADR-W51-01-cognitive-runtime-and-bridge.md) |
| W51–W80 — метрики интеграции и сводки | [research/W51-W74-COMPREHENSIVE-SUMMARY.md](research/W51-W74-COMPREHENSIVE-SUMMARY.md), [research/W60-W64-DEEP-RESEARCH-SYNTHESIS.md](research/W60-W64-DEEP-RESEARCH-SYNTHESIS.md), [research/W69-W72-INTEGRATION-METRICS-SYNTHESIS.md](research/W69-W72-INTEGRATION-METRICS-SYNTHESIS.md), [research/W80-FINAL-SYNTHESIS-REPORT.md](research/W80-FINAL-SYNTHESIS-REPORT.md) |
| W87–W103 — Φ-семейство, кибернетика, советская/азиатская школы | [research/W87-W91-FINAL-SYNTHESIS-REPORT.md](research/W87-W91-FINAL-SYNTHESIS-REPORT.md), [research/W87-W99-FINAL-SYNTHESIS-REPORT.md](research/W87-W99-FINAL-SYNTHESIS-REPORT.md), [research/W95-CYBERNETIC-RESEARCH-REPORT.md](research/W95-CYBERNETIC-RESEARCH-REPORT.md), [research/W103-SOVIET-ASIAN-RESEARCH-REPORT.md](research/W103-SOVIET-ASIAN-RESEARCH-REPORT.md) |
| W92–W94 — контролируемая стохастичность и когнитивные ошибки | [designs/DESIGN-64-controlled-stochasticity.md](designs/DESIGN-64-controlled-stochasticity.md), [designs/DESIGN-60-deep-research-wave.md](designs/DESIGN-60-deep-research-wave.md), [DESIGN-61-integration-metrics.md](designs/DESIGN-61-integration-metrics.md), [DESIGN-62-pattern-generator.md](designs/DESIGN-62-pattern-generator.md), [DESIGN-63-tickling-noise.md](designs/DESIGN-63-tickling-noise.md) |
| Архитектура и контракты | [architecture/OVERVIEW.md](architecture/OVERVIEW.md), [architecture/MODULES.md](architecture/MODULES.md), [architecture/RUNTIME-TOPOLOGY.md](architecture/RUNTIME-TOPOLOGY.md), [architecture/FORMAL-CONTRACTS.md](architecture/FORMAL-CONTRACTS.md), [architecture/REQUEST-autonomy-impulses.md](architecture/REQUEST-autonomy-impulses.md), [REQUEST-brain-overview.md](architecture/REQUEST-brain-overview.md), [REQUEST-decentralized-digests.md](architecture/REQUEST-decentralized-digests.md), [REQUEST-memory-hierarchy.md](architecture/REQUEST-memory-hierarchy.md) |
| Инженерные нормы | [engineering/INVARIANTS.md](engineering/INVARIANTS.md), [engineering/PLAN.md](engineering/PLAN.md), [engineering/STANDARDS-MATRIX.md](engineering/STANDARDS-MATRIX.md), [engineering/JMH-GATE-EVIDENCE.md](engineering/JMH-GATE-EVIDENCE.md), [engineering/SDD-COVERAGE.md](engineering/SDD-COVERAGE.md), [engineering/MUTATION-REPORT.md](engineering/MUTATION-REPORT.md), [engineering/TLA-STATUS.md](engineering/TLA-STATUS.md), [engineering/RELEASE-NOTES.md](engineering/RELEASE-NOTES.md), [engineering/RISK-REGISTER.md](engineering/RISK-REGISTER.md) |
| Операции | [operations/RUNBOOK.md](operations/RUNBOOK.md), [operations/DEPLOYMENT.md](operations/DEPLOYMENT.md) |
| Спецификации и наука | [specifications/INDEX.md](specifications/INDEX.md), [specifications/SPEC-004-perception.md](specifications/SPEC-004-perception.md), [science/SUBSTRATE-MODELS.md](science/SUBSTRATE-MODELS.md), [science/FOUNDATIONS.md](science/FOUNDATIONS.md), [science/GOALS-REQUIREMENTS.md](science/GOALS-REQUIREMENTS.md), [science/OPEN-PROBLEMS.md](science/OPEN-PROBLEMS.md), [science/ALGORITHM-ATLAS-INDEX.md](science/ALGORITHM-ATLAS-INDEX.md) |
| W53 — распределённое когнитивное исполнение | [engineering/W53-STATUS.md](engineering/W53-STATUS.md), [engineering/W53-AUDIT.md](engineering/W53-AUDIT.md), [engineering/W53-ARCHITECTURE-MAP.md](engineering/W53-ARCHITECTURE-MAP.md), [engineering/ADR-W53-01-cognitive-task-bridge.md](engineering/ADR-W53-01-cognitive-task-bridge.md), [engineering/W53-EPISTEMIC-COMPARISON.md](engineering/W53-EPISTEMIC-COMPARISON.md), [engineering/W53-PERFORMANCE.md](engineering/W53-PERFORMANCE.md), [designs/DESIGN-84-distributed-cognitive-bridge.md](designs/DESIGN-84-distributed-cognitive-bridge.md), [research/W53-RESEARCH-A-DURABLE-EXECUTION.md](research/W53-RESEARCH-A-DURABLE-EXECUTION.md), [research/W53-RESEARCH-B-CYBERNETICS.md](research/W53-RESEARCH-B-CYBERNETICS.md), [research/W53-RESEARCH-C-COOPERATIVE-REASONING.md](research/W53-RESEARCH-C-COOPERATIVE-REASONING.md), [research/W53-RESEARCH-D-RELIABILITY-CALIBRATION.md](research/W53-RESEARCH-D-RELIABILITY-CALIBRATION.md), [engineering/W53-PERFORMANCE-VERIFICATION.json](engineering/W53-PERFORMANCE-VERIFICATION.json) |
| W53 — волна процедурной памяти (первая волна с этим номером) | [engineering/W53-PROCEDURE-MEMORY-STATUS.md](engineering/W53-PROCEDURE-MEMORY-STATUS.md) |
| REP-SUBSTRATE — представление и вычислительная подложка (волна **завершена**: потеря стендов зафиксирована, свойства свёртки доказаны на production-ширине и на реальном логе, стенд сравнений построен, ADR написан; замена свёртки — OPEN, решение владельца) | [engineering/ADR-REP-SUBSTRATE-01-representation-substrate.md](engineering/ADR-REP-SUBSTRATE-01-representation-substrate.md), [research/REP-SUBSTRATE-00-baseline.md](research/REP-SUBSTRATE-00-baseline.md), [proposals/PROPOSAL-EVID-BASE-2026-11-14.md](proposals/PROPOSAL-EVID-BASE-2026-11-14.md), [research/REP-SUBSTRATE-02-workloads.md](research/REP-SUBSTRATE-02-workloads.md), [governance/ROADMAP.md](governance/ROADMAP.md) |
| EVID-BASE — доказательная база и действие из доказательств (волна **в работе**: E2 измерен и класс-ифицирован, E1 измерен (решение A/B/C — OPEN, данных недостаточно), Evidence-to-Action реализован и продемонстрирован: реальный артефакт, отказы, трасса) | [engineering/EVID-BASE-LEDGER.md](engineering/EVID-BASE-LEDGER.md), [engineering/E2-RETRIEVAL-EXPERIMENT.md](engineering/E2-RETRIEVAL-EXPERIMENT.md), [engineering/E1-LEARNING-EVIDENCE.md](engineering/E1-LEARNING-EVIDENCE.md), [engineering/B3-EVIDENCE-TO-ACTION.md](engineering/B3-EVIDENCE-TO-ACTION.md), [engineering/B3-EVIDENCE-TO-ACTION-DESIGN.md](engineering/B3-EVIDENCE-TO-ACTION-DESIGN.md), [engineering/EVID-BASE-BASELINE.json](engineering/EVID-BASE-BASELINE.json) |
| CONCEPT-TO-ACTION — от показанных компонентов к проверяемому когнитивному продукту (волна **завершена и выпущена**: маршрут `POST /v1/workbench/workspaces/{id}/reports` проверен на реальном HTTP против собранного сервера, риски писателя закрыты и убиты отрицательным контролем, три замороженных кандидата измерены на dev-кейсах и на независимом held-out наборе — **ничего не продвинуто**, отказы атрибутированы по каждому gold, окно обучения впервые несёт оба класса, а представление показано **не** узким местом; решение по свёртке остаётся OPEN) | [engineering/C2A-FINAL-REPORT.md](engineering/C2A-FINAL-REPORT.md), [engineering/C2A-HTTP-DEMONSTRATION.json](engineering/C2A-HTTP-DEMONSTRATION.json), [engineering/C2A-CONCEPT-ENRICHMENT-EXPERIMENT.md](engineering/C2A-CONCEPT-ENRICHMENT-EXPERIMENT.md), [engineering/C2A-HELDOUT-EVALUATION.md](engineering/C2A-HELDOUT-EVALUATION.md), [engineering/C2A-CANDIDATE-FREEZE.md](engineering/C2A-CANDIDATE-FREEZE.md), [engineering/C2A-LEARNING-EVIDENCE.md](engineering/C2A-LEARNING-EVIDENCE.md), [engineering/C1-LEARNING-WINDOW-DIAGNOSIS.md](engineering/C1-LEARNING-WINDOW-DIAGNOSIS.md), [engineering/C2A-EXECUTION-PLAN.md](engineering/C2A-EXECUTION-PLAN.md), [governance/ROADMAP.md](governance/ROADMAP.md) |
| EPISTEMIC-INTEGRITY — эпистемическая целостность (инициатива **в работе**: обязательства P0.1–P0.6 закрыты или явно ограничены, гейт CI и гигиена веток — по решению владельца) | [engineering/EPISTEMIC-FINAL-REPORT.md](engineering/EPISTEMIC-FINAL-REPORT.md), [engineering/EPISTEMIC-EXECUTION-PLAN.md](engineering/EPISTEMIC-EXECUTION-PLAN.md), [engineering/EPISTEMIC-CLOSED-LOOP-DESIGN.md](engineering/EPISTEMIC-CLOSED-LOOP-DESIGN.md), [engineering/EPISTEMIC-CONCEPT-IDENTITY.md](engineering/EPISTEMIC-CONCEPT-IDENTITY.md), [engineering/EPISTEMIC-HELDOUT-SET.md](engineering/EPISTEMIC-HELDOUT-SET.md), [engineering/EPISTEMIC-LEARNING-ISOLATION.md](engineering/EPISTEMIC-LEARNING-ISOLATION.md), [engineering/EPISTEMIC-SQLITE-PACKAGING.md](engineering/EPISTEMIC-SQLITE-PACKAGING.md), [engineering/CI-SIMPLIFICATION-RFC.md](engineering/CI-SIMPLIFICATION-RFC.md), [engineering/BRANCH-INVENTORY.md](engineering/BRANCH-INVENTORY.md) |
| W47 — четыре предмета, потерявшие документы (OD-031) | [specifications/SPEC-015-autonomy-impulses.md](specifications/SPEC-015-autonomy-impulses.md), [specifications/SPEC-016-decentralized-digests.md](specifications/SPEC-016-decentralized-digests.md), [specifications/SPEC-017-hierarchical-memory.md](specifications/SPEC-017-hierarchical-memory.md), [designs/DESIGN-73-consolidation-cycle.md](designs/DESIGN-73-consolidation-cycle.md), [engineering/W47-WORKSPACE-REPLACEMENT-CONTRACT.md](engineering/W47-WORKSPACE-REPLACEMENT-CONTRACT.md) |

---

## 6. Ключевые числа — только с источником

| число | источник |
|---|---|
| 58 734 913 ops/s на `evaluateAll32` (~17 нс/элемент) — JMH-гейт, 20 итераций, режим `thrpt` | [engineering/JMH-GATE-EVIDENCE.md](engineering/JMH-GATE-EVIDENCE.md) |
| H-010 (WiSARD против Tsetlin): **accepted (synthetic-scope)**, median 242×, 9/9 по точности | [research/HYPOTHESES.md](research/HYPOTHESES.md) |
| H-002 и H-003: **refuted-toy** | [research/HYPOTHESES.md](research/HYPOTHESES.md) |
| EXP-009C воспроизведён 2026-11-04 в пределах 1.4 % — но на **torch**; на ONNX-пути CUDA-провайдер не загружался, и эти числа не переносятся на текущий рантайм | [research/RESEARCH-INDEX.md](research/RESEARCH-INDEX.md) |
| «GPU ускоряет MATRIX» — **не подтверждено**: строка `W46-GPU` в реестре имеет статус `DORMANT` | [architecture/CAPABILITY-REGISTRY.yml](architecture/CAPABILITY-REGISTRY.yml) |
| тестовая база — по областям, не одним числом; полный прогон `matrix-core` требует разрешения владельца | [engineering/TEST-CATALOGUE.yml](engineering/TEST-CATALOGUE.yml) |

---

## 7. Документы вне `docs-v2`

| | |
|---|---|
| вход в проект | [README.md](../README.md) |
| нормы | [../CONSTITUTION.md](../CONSTITUTION.md), [../AGENTS.md](../AGENTS.md) |
| журналы работ | [../wal/GLOBAL_WAL.md](../wal/GLOBAL_WAL.md) (в git), [../wal/SESSION_WAL.md](../wal/SESSION_WAL.md) (локальный, вне git) |
| формальные спецификации | [../formal/](../formal/) |
| скрипты | [../scripts/](../scripts/) |

> **`WAL.md` в корне репозитория не существует** <!-- no-link: the file was renamed in W40 --> — файл был переименован (W40). Журналы это
> `wal/GLOBAL_WAL.md` и `wal/SESSION_WAL.md`.
