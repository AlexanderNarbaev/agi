package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.knowledge.KnowledgeStore;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — CHAIN A: the narrow orchestration that turns
 * a durable family verdict into a durable successor.
 *
 * <h2>What this adds to the Stage 2 component run</h2>
 *
 * <p>The component run proved the bounded construction, the separate validation, the atomic
 * promotion and the post-restart scoring as COMPONENTS, driven by a test harness that read the
 * ledger itself, chose the verdict, handed the constructor its evidence and handed the activation
 * its candidate list. This class is the missing orchestration, and it is deliberately narrow:</p>
 *
 * <ul>
 *   <li>it reads the verdict through {@link FamilyVerdictReader}, so an absent, superseded or
 *       unsupported verdict refuses instead of constructing;</li>
 *   <li>it reads its evidence from the DURABLE record — the cases and the occurrence standings —
 *       and never from a caller, so a cold start constructs from the same things a warm one
 *       does;</li>
 *   <li>it verifies the partitions before it does any work: learning and validation must be
 *       disjoint, the reserved assignments must be in neither and must carry no observation, and
 *       the validation assignments must NOT yet be observed, because a prediction committed after
 *       the outcome is not a commitment;</li>
 *   <li>it writes the construction and the committed validation predictions as ONE durable ledger
 *       row before any validation observation exists;</li>
 *   <li>it re-reads that row at promotion time and refuses when the candidates it holds are not
 *       the candidates the durable record names — a promotion may not promote a set the record
 *       does not contain;</li>
 *   <li>it binds candidate SEMANTICS: a candidate is promotable only when its identifier denotes,
 *       under the declared grammar, exactly the truth table the candidate carries;</li>
 *   <li>it writes the successor version, the construction row, the promotion row and the
 *       validation rows in ONE transaction through the existing single writer.</li>
 * </ul>
 *
 * <h2>What it does not do</h2>
 *
 * <p>It adds no witness authority, no trust policy a caller can select, no secret and no
 * deployment. It is gated by {@link HypothesisFormationEnablement} and it has no production
 * caller: the enablement is a research/dev switch fixed before the process starts. It never reads
 * a world, an oracle, an evaluator label or a hidden rule, and it never takes a successor
 * candidate list from its caller — the successor is whatever the durable construction and the
 * durable validation evidence support.</p>
 */
public final class HypothesisFormationChain {

    /** The ledger kind of the durable construction-and-commitment row written before validation. */
    public static final String KIND_COMMITMENT = "HYPOTHESIS_CONSTRUCTION_COMMITMENT";

    /** The ledger kind of the validation rows committed with the successor. */
    public static final String KIND_VALIDATION = "HYPOTHESIS_VALIDATION";

    /** The partitions are not disjoint, or a reserved assignment is in one of them. */
    public static final String CODE_PARTITION_INVALID = "PARTITION_INVALID";

    /** A reserved assignment carries a durable observation: the evaluation has leaked. */
    public static final String CODE_RESERVED_OBSERVED = "RESERVED_OBSERVED";

    /** A validation assignment already carries an observation: the commitment cannot precede it. */
    public static final String CODE_VALIDATION_ALREADY_OBSERVED = "VALIDATION_ALREADY_OBSERVED";

    /** An assignment is not one the declared grammar denotes. */
    public static final String CODE_UNKNOWN_ASSIGNMENT = "UNKNOWN_ASSIGNMENT";

    /** The construction produced nothing, or refused. */
    public static final String CODE_NOT_CONSTRUCTED = "NOT_CONSTRUCTED";

    /** The validation inputs are missing, wrong, or not admissible. */
    public static final String CODE_INVALID_VALIDATION_INPUT = "INVALID_VALIDATION_INPUT";

    /** The candidates are not the ones the durable construction record names, or their
     *  identifiers do not denote their truth tables. */
    public static final String CODE_INVALID_DURABLE_CANDIDATE = "INVALID_DURABLE_CANDIDATE";

    /** The promotion was attempted without a validated candidate set. */
    public static final String CODE_NOT_VALIDATED = "NOT_VALIDATED";

    /**
     * A permitted, unobserved assignment could still narrow the validated candidates and the
     * authorised budget has not been spent: the mechanism will not settle a model it could still
     * test.
     */
    public static final String CODE_NARROWING_EVIDENCE_AVAILABLE = "NARROWING_EVIDENCE_AVAILABLE";

    private HypothesisFormationChain() {
    }

    /**
     * Everything the chain needs, and nothing that could carry an answer.
     *
     * @param store                   the durable cognitive store (the single writer)
     * @param knowledge               the knowledge store over the same database
     * @param workspaceId             the workspace
     * @param modelId                 the model whose prior was refuted
     * @param grammar                 the DECLARED grammar; it names no rule
     * @param learningAssignments     the assignments the construction may read
     * @param validationAssignments   the assignments the validation must cover
     * @param reservedAssignments     the assignments no probe and no construction may touch
     * @param priorFamily             the family the verdict refuted, used ONLY to count novelty by
     *                                truth table; it is never consulted for an answer
     * @param successorFamilyId       the identifier of the successor family
     * @param successorFamilyVersion  the version of the successor family
     * @param probeBudget             the authorised number of probes this run may spend; it is a
     *                                declared limit of the experiment, not a policy
     * @param episodeId               the episode the chain belongs to
     * @param now                     the instant, supplied by the caller; no clock is read here
     */
    public record Request(CognitiveStore store, KnowledgeStore knowledge, String workspaceId,
                          String modelId, DeclaredGrammar grammar,
                          List<String> learningAssignments, List<String> validationAssignments,
                          Set<String> reservedAssignments, List<RuleHypothesis> priorFamily,
                          String successorFamilyId, String successorFamilyVersion,
                          int probeBudget, String episodeId, String now) {

        public Request {
            if (store == null || knowledge == null) {
                throw new IllegalArgumentException("the chain needs both stores");
            }
            if (workspaceId == null || workspaceId.isBlank() || modelId == null
                    || modelId.isBlank()) {
                throw new IllegalArgumentException("the chain must name the workspace and the model");
            }
            if (grammar == null) {
                throw new IllegalArgumentException("the chain needs the declared grammar");
            }
            learningAssignments = learningAssignments == null ? List.of()
                    : List.copyOf(learningAssignments);
            validationAssignments = validationAssignments == null ? List.of()
                    : List.copyOf(validationAssignments);
            reservedAssignments = reservedAssignments == null ? Set.of()
                    : Set.copyOf(reservedAssignments);
            priorFamily = priorFamily == null ? List.of() : List.copyOf(priorFamily);
            if (probeBudget < 1) {
                throw new IllegalArgumentException("the chain needs the authorised probe budget; "
                        + "a promotion that cannot tell whether it could still be tested would "
                        + "settle a model on an unspent budget");
            }
            if (learningAssignments.isEmpty() || validationAssignments.isEmpty()) {
                throw new IllegalArgumentException("the chain needs a learning partition and a "
                        + "separate validation partition");
            }
        }
    }

    /**
     * The construction, its durable commitment row and the verdict that triggered it.
     *
     * @param request      the request
     * @param verdict      the applicable durable verdict
     * @param construction the bounded construction
     * @param commitment   the durable row that names the candidates and their committed predictions
     * @param predecessor  the version in force the promotion would replace
     */
    public record Prepared(Request request, FamilyVerdictReader.Verdict verdict,
                           Construction construction, WorldAdaptationEvent commitment,
                           WorldModelRevision predecessor) {

        /** The candidate identifiers, in the order the construction retained them. */
        public List<String> candidateIds() {
            return construction.candidateIds();
        }
    }

    /**
     * The outcome of preparing a chain: either a prepared construction or a refusal.
     *
     * @param prepared whether a construction was prepared
     * @param code     the machine-readable outcome
     * @param reason   the words that say what happened
     * @param value    the prepared chain, or null
     */
    public record Preparation(boolean prepared, String code, String reason, Prepared value) {
    }

    /**
     * Reads the applicable verdict, constructs from the durable admissible evidence and commits the
     * validation predictions BEFORE any validation observation exists.
     *
     * @param request the request
     * @return the preparation; a refusal writes nothing
     */
    public static Preparation prepare(Request request) {
        HypothesisFormationEnablement.require("the Chain A hypothesis-formation orchestration");
        DeclaredGrammar grammar = request.grammar();
        Set<String> canonical = new LinkedHashSet<>(grammar.canonicalKeys());

        // ── 1. the partitions, checked before any work ──────────────────────────
        for (String key : request.learningAssignments()) {
            if (!canonical.contains(key)) {
                return refuse(CODE_UNKNOWN_ASSIGNMENT, "the learning assignment " + key
                        + " is not an assignment of the declared domain");
            }
        }
        for (String key : request.validationAssignments()) {
            if (!canonical.contains(key)) {
                return refuse(CODE_UNKNOWN_ASSIGNMENT, "the validation assignment " + key
                        + " is not an assignment of the declared domain");
            }
        }
        for (String key : request.reservedAssignments()) {
            if (!canonical.contains(key)) {
                return refuse(CODE_UNKNOWN_ASSIGNMENT, "the reserved assignment " + key
                        + " is not an assignment of the declared domain");
            }
            if (request.learningAssignments().contains(key)
                    || request.validationAssignments().contains(key)) {
                return refuse(CODE_PARTITION_INVALID, "the reserved assignment " + key
                        + " appears in the learning or the validation partition; the reserved "
                        + "assignments are the untouched evaluation and belong to neither");
            }
        }
        for (String key : request.learningAssignments()) {
            if (request.validationAssignments().contains(key)) {
                return refuse(CODE_PARTITION_INVALID, "the assignment " + key + " is in BOTH the "
                        + "learning and the validation partition; the validation evidence must be "
                        + "separate from the evidence the candidates were constructed from");
            }
        }

        // ── 2. the durable evidence, read as the kernel reads it ───────────────
        WorldModelRevision active = request.store().activeWorldModelRevision(request.workspaceId(),
                request.modelId());
        if (active == null) {
            return refuse(FamilyVerdictReader.CODE_ABSENT, "no version of the model "
                    + request.modelId() + " is in force; there is nothing to promote from");
        }
        // ── 2. the verdict: absent, superseded and unsupported all refuse ─────
        FamilyVerdictReader.Reading reading = FamilyVerdictReader.read(request.store(),
                request.knowledge(), request.workspaceId(), request.modelId(),
                active.environmentId(), active.epoch(),
                new LinkedHashSet<>(request.grammar().variables()));
        if (!reading.present()) {
            return refuse(reading.code(), reading.reason());
        }

        // Every assignment that carries a durable observation, whatever its standing: the leakage
        // checks below must see an act of observing that was REFUTED as well as one that stands.
        Set<String> observedKeys = new LinkedHashSet<>();
        for (io.matrix.knowledge.Case recorded : request.knowledge().cases(request.workspaceId())) {
            try {
                observedKeys.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        new LinkedHashSet<>(grammar.variables())).key());
            } catch (IllegalArgumentException e) {
                // A case that cannot be read in this vocabulary is not an observation of this
                // domain, and it is not silently reinterpreted as one.
            }
        }
        for (String key : request.reservedAssignments()) {
            if (observedKeys.contains(key)) {
                return refuse(CODE_RESERVED_OBSERVED, "the reserved assignment " + key
                        + " carries a durable observation; the untouched evaluation has leaked into "
                        + "the record and no construction may proceed on it");
            }
        }
        for (String key : request.validationAssignments()) {
            if (observedKeys.contains(key)) {
                return refuse(CODE_VALIDATION_ALREADY_OBSERVED, "the validation assignment " + key
                        + " already carries a durable observation; a prediction committed after the "
                        + "outcome is not a commitment, so the chain refuses");
            }
        }

        // ── 3. the construction, from the LEARNING partition only ─────────────
        Map<String, Observation> byKey = admissibleObservations(request, active);
        List<Observation> learning = new ArrayList<>();
        for (String key : request.learningAssignments()) {
            Observation observation = byKey.get(key);
            if (observation != null) {
                learning.add(observation);
            }
        }
        Construction construction = BoundedHypothesisConstructor.create()
                .construct(grammar, learning, request.priorFamily(), reading.verdict().trigger());
        if (!Construction.CODE_CONSTRUCTED.equals(construction.code())) {
            return new Preparation(false, CODE_NOT_CONSTRUCTED, "the bounded construction refused: "
                    + construction.code() + " — " + construction.reason(), null);
        }

        // ── 4. the durable commitment, written BEFORE any validation observation ─
        String payload = commitmentPayload(request, construction);
        WorldAdaptationEvent commitment = new WorldAdaptationEvent(
                "wa-" + request.modelId() + "-hfcm-" + request.episodeId(), request.workspaceId(),
                request.modelId(), request.store().nextSequence(ActiveDiscovery.SEQUENCE),
                active.environmentId(), active.epoch(), "", "", "", KIND_COMMITMENT, "", "", "",
                "", "", active.version(), payload,
                "the bounded construction of " + construction.candidateIds().size()
                        + " candidate(s) over the declared grammar, triggered by the verdict "
                        + reading.verdict().event().id() + " and resting on "
                        + reading.verdict().admittedOccurrenceIds().size()
                        + " admitted, applicable occurrence(s); the candidates' predictions for "
                        + "the validation assignments are committed here, before any validation "
                        + "observation exists",
                "the declared grammar " + grammar.variables() + " with at most " + grammar.maxTerms()
                        + " term(s) of at most " + grammar.maxLiterals() + " literal(s)",
                "the declared domain of " + grammar.variables() + " and the learning partition "
                        + request.learningAssignments(),
                request.now());
        request.store().recordWorldAdaptationEvent(commitment);
        return new Preparation(true, Construction.CODE_CONSTRUCTED, "constructed "
                + construction.candidateIds().size() + " candidate(s) and committed their "
                + "validation predictions", new Prepared(request, reading.verdict(), construction,
                commitment, active));
    }

    /**
     * The outcome of validating a prepared chain against the durable validation evidence.
     *
     * @param validated whether every declared validation assignment was covered by an admissible
     *                  observation
     * @param code      the machine-readable outcome
     * @param reason    the words that say what happened
     * @param survivors the candidates the validation evidence leaves, or an empty list
     */
    public record Validation(boolean validated, String code, String reason,
                             List<RuleHypothesis> survivors,
                             Map<String, String> occurrenceIds, Map<String, String> caseIds) {

        public Validation {
            survivors = survivors == null ? List.of() : List.copyOf(survivors);
            occurrenceIds = occurrenceIds == null ? Map.of() : Map.copyOf(occurrenceIds);
            caseIds = caseIds == null ? Map.of() : Map.copyOf(caseIds);
        }

        public Validation(boolean validated, String code, String reason,
                          List<RuleHypothesis> survivors) {
            this(validated, code, reason, survivors, Map.of(), Map.of());
        }
    }

    /**
     * Filters the constructed candidates by the DURABLE validation evidence.
     *
     * <p>Every declared validation assignment must carry an admissible observation: a missing one
     * is a missing validation input, a non-admissible one is a wrong validation input, and a
     * reserved or unknown assignment among them is refused outright. A validation set that leaves
     * no candidate is a legitimate outcome — the mechanism then abstains and writes nothing.</p>
     *
     * @param prepared the prepared chain
     * @return the validation
     */
    public static Validation validate(Prepared prepared) {
        HypothesisFormationEnablement.require("the Chain A hypothesis-formation orchestration");
        Request request = prepared.request();
        DeclaredGrammar grammar = request.grammar();
        WorldModelRevision active = request.store().activeWorldModelRevision(request.workspaceId(),
                request.modelId());
        if (active == null) {
            return new Validation(false, CODE_INVALID_VALIDATION_INPUT, "no version of the model "
                    + request.modelId() + " is in force; there is nothing to validate against",
                    List.of());
        }
        Map<String, Observation> byKey = admissibleObservations(request, active);
        List<Observation> validation = new ArrayList<>();
        Map<String, String> occurrenceIds = new LinkedHashMap<>();
        Map<String, String> caseIds = new LinkedHashMap<>();
        for (String key : request.validationAssignments()) {
            Observation observation = byKey.get(key);
            if (observation == null) {
                return new Validation(false, CODE_INVALID_VALIDATION_INPUT, "the validation "
                        + "assignment " + key + " carries no durable observation; a candidate set "
                        + "cannot be validated on evidence that was never taken", List.of());
            }
            if (observation.disposition() != ObservationDisposition.ACCEPTED) {
                return new Validation(false, CODE_INVALID_VALIDATION_INPUT, "the observation of the "
                        + "validation assignment " + key + " has the disposition "
                        + observation.disposition() + " and not ACCEPTED: a failed or provisional "
                        + "act of observing cannot validate a candidate", List.of());
            }
            validation.add(observation);
            occurrenceIds.put(key, observation.id().startsWith("obs-")
                    ? observation.id().substring("obs-".length()) : observation.id());
            caseIds.put(key, caseOf(request, key));
        }
        for (Observation observation : validation) {
            if (request.reservedAssignments().contains(observation.assignmentKey())) {
                return new Validation(false, CODE_INVALID_VALIDATION_INPUT, "the reserved "
                        + "assignment " + observation.assignmentKey() + " appeared among the "
                        + "validation inputs", List.of());
            }
        }
        HypothesisSpace constructed = new HypothesisSpace(grammar.variables(),
                prepared.construction().candidates());
        List<RuleHypothesis> survivors = constructed.consistentWith(validation);
        return new Validation(true, "VALIDATED", "the separate validation evidence of "
                + validation.size() + " observation(s) leaves " + survivors.size()
                + " of " + prepared.construction().candidateIds().size() + " candidate(s)",
                survivors, occurrenceIds, caseIds);
    }

    /**
     * Promotes the validated candidates, writing the successor, the construction row, the promotion
     * row and the validation rows in ONE transaction through the existing single writer.
     *
     * @param prepared   the prepared chain
     * @param validation the validation outcome
     * @return the activation decision; a refusal writes nothing
     */
    public static HypothesisSuccessorActivation.Decision promote(Prepared prepared,
                                                                  Validation validation) {
        HypothesisFormationEnablement.require("the Chain A hypothesis-formation orchestration");
        Request request = prepared.request();
        DeclaredGrammar grammar = request.grammar();
        if (validation == null || !validation.validated()) {
            return new HypothesisSuccessorActivation.Decision(false, CODE_NOT_VALIDATED,
                    "the chain was not validated: " + (validation == null ? "no validation was "
                            + "supplied" : validation.reason()), null, List.of());
        }

        Set<String> observedKeys = new LinkedHashSet<>();
        for (io.matrix.knowledge.Case recorded : request.knowledge().cases(request.workspaceId())) {
            try {
                observedKeys.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        new LinkedHashSet<>(grammar.variables())).key());
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }

        // ── the durable construction record must be the record this chain holds ──
        WorldAdaptationEvent durable = null;
        for (WorldAdaptationEvent event : request.store().worldAdaptationEvents(
                request.workspaceId(), request.modelId())) {
            if (KIND_COMMITMENT.equals(event.kind())
                    && event.id().equals(prepared.commitment().id())) {
                durable = event;
            }
        }
        if (durable == null) {
            return new HypothesisSuccessorActivation.Decision(false, CODE_INVALID_DURABLE_CANDIDATE,
                    "the durable construction record " + prepared.commitment().id() + " is not in "
                            + "the ledger; a promotion may not proceed on a record that is not "
                            + "there", null, List.of());
        }
        String expected = commitmentPayload(request, prepared.construction());
        if (!expected.equals(durable.state())) {
            return new HypothesisSuccessorActivation.Decision(false, CODE_INVALID_DURABLE_CANDIDATE,
                    "the durable construction record does not name the candidates and the "
                            + "committed predictions this chain holds; a promotion may not promote "
                            + "a set the record does not contain", null, List.of());
        }

        // ── the identifier must DENOTE the truth table ─────────────────────────
        for (RuleHypothesis survivor : validation.survivors()) {
            if (grammar.signatureOfId(survivor.id()) == null) {
                return new HypothesisSuccessorActivation.Decision(false,
                        CODE_INVALID_DURABLE_CANDIDATE, "the candidate " + survivor.id()
                                + " is not an identifier the declared grammar can denote", null,
                        List.of());
            }
            if (!grammar.candidateFromId(survivor.id()).truthTable()
                    .equals(survivor.truthTable())) {
                return new HypothesisSuccessorActivation.Decision(false,
                        CODE_INVALID_DURABLE_CANDIDATE, "the candidate " + survivor.id()
                                + " carries a truth table its identifier does not denote; a "
                                + "promotion binds meaning, not a name", null, List.of());
            }
        }

        // ── COVERAGE BEFORE PROMOTION, as a mechanism property ───────────────
        // The Stage 2 component run measured a false promotion: a unique bounded-grammar survivor
        // was promoted while a permitted corner was still unobserved and one authorised probe was
        // left. The rule below is general, deterministic and evidence-based: if any PERMITTED,
        // UNOBSERVED assignment would still separate the validated candidates, and the authorised
        // budget has not been spent, the mechanism refuses to settle the model and says so. It
        // names no corner, no fixture and no expected answer, and it never touches a reserved
        // assignment — the reserved assignments are excluded from the scan exactly as they are
        // excluded from the probe permission.
        List<String> narrowing = new ArrayList<>();
        for (String key : grammar.canonicalKeys()) {
            if (request.reservedAssignments().contains(key) || observedKeys.contains(key)) {
                continue;
            }
            if (HypothesisSpace.informationGain(
                    MicroWorldCodec.parseAssignment(key,
                            new LinkedHashSet<>(grammar.variables())),
                    validation.survivors()) > 0.0) {
                narrowing.add(key);
            }
        }
        int spent = HypothesisConfirmation.probesSpent(request.store(), request.knowledge(),
                request.workspaceId());
        if (!narrowing.isEmpty() && spent < request.probeBudget()) {
            return new HypothesisSuccessorActivation.Decision(false,
                    CODE_NARROWING_EVIDENCE_AVAILABLE, "the validated candidates can still be "
                            + "narrowed at " + narrowing.size() + " permitted, unobserved "
                            + "assignment(s) and " + (request.probeBudget() - spent)
                            + " authorised probe(s) remain; the mechanism will not settle a model "
                            + "it could still test, so no successor was written", null, List.of());
        }

        List<HypothesisSuccessorActivation.Provenance> rows = new ArrayList<>();
        for (String key : request.validationAssignments()) {
            rows.add(new HypothesisSuccessorActivation.Provenance(KIND_VALIDATION, key,
                    validation.occurrenceIds().getOrDefault(key, ""),
                    validation.caseIds().getOrDefault(key, ""),
                    "the validation assignment " + key + " was observed after the candidates' "
                            + "predictions were committed, on the exact occurrence "
                            + validation.occurrenceIds().getOrDefault(key, "none") + " of the case "
                            + validation.caseIds().getOrDefault(key, "none") + ", and it left "
                            + validation.survivors().size() + " candidate(s) of "
                            + prepared.construction().candidateIds().size()));
        }
        if (validation.survivors().isEmpty()) {
            return new HypothesisSuccessorActivation.Decision(false,
                    HypothesisSuccessorActivation.CODE_ABSTAINED, "the separate validation evidence "
                            + "leaves no candidate; the mechanism retains the uncertainty, "
                            + "abstains and writes no successor", null, List.of());
        }
        HypothesisSpace successorSpace = new HypothesisSpace(grammar.variables(),
                validation.survivors());
        return HypothesisSuccessorActivation.activate(request.store(), request.knowledge(),
                request.workspaceId(), request.modelId(), prepared.predecessor(),
                request.successorFamilyId(), request.successorFamilyVersion(), successorSpace,
                validation.survivors(), request.reservedAssignments(),
                "the successor is the validated result of the bounded construction over the "
                        + "declared grammar, triggered by the durable verdict "
                        + prepared.verdict().event().id(),
                "the declared domain of " + grammar.variables() + "; the reserved assignments "
                        + request.reservedAssignments() + " were never probed and never constructed "
                        + "from",
                "the bounded construction of " + prepared.construction().candidateIds().size()
                        + " candidate(s), committed before the validation evidence and filtered by "
                        + "it",
                request.episodeId(), request.now(), rows);
    }

    /**
     * The ADMISSIBLE observations of the durable record, keyed by assignment.
     *
     * <p>This is the kernel's own selection rule and not a re-invention of it: an occurrence must
     * stand ADMITTED and its durable circumstances must still apply to the claim made now (the
     * environment, the epoch and the revision lineage), and only then does it enter as an
     * ACCEPTED observation. An act of observing that was refuted, that is unresolved, or that
     * belongs to another regime is therefore not evidence here — it is not even visible.</p>
     *
     * @param request the request
     * @param active  the version in force
     * @return the admissible observations, keyed by canonical assignment key
     */
    private static Map<String, Observation> admissibleObservations(Request request,
                                                                  WorldModelRevision active) {
        DeclaredGrammar grammar = request.grammar();
        Set<String> variables = new LinkedHashSet<>(grammar.variables());
        Map<String, io.matrix.knowledge.Case> cases = new LinkedHashMap<>();
        for (io.matrix.knowledge.Case recorded : request.knowledge().cases(request.workspaceId())) {
            cases.put(recorded.id(), recorded);
        }
        Set<String> admitted = new LinkedHashSet<>(FamilyVerdictReader.admittedApplicableOccurrences(
                request.store(), request.knowledge(), request.workspaceId(), active.environmentId(),
                active.epoch(), active));
        Map<String, Observation> out = new LinkedHashMap<>();
        for (io.matrix.knowledge.ObservationOccurrence occurrence
                : request.knowledge().occurrences(request.workspaceId())) {
            if (!admitted.contains(occurrence.id())) {
                continue;
            }
            io.matrix.knowledge.Case recorded = cases.get(occurrence.caseId());
            if (recorded == null) {
                continue;
            }
            io.matrix.cognitive.microworld.WorldInput input;
            try {
                input = MicroWorldCodec.parseAssignment(recorded.conditions(), variables);
            } catch (IllegalArgumentException e) {
                continue;
            }
            boolean lamp = recorded.outcome() != null
                    && recorded.outcome().contains(MicroWorldCodec.LAMP_ON);
            out.put(input.key(), new Observation("obs-" + occurrence.id(), input, lamp, false,
                    occurrence.observedAt(), ObservationDisposition.ACCEPTED));
        }
        return out;
    }

    /** The canonical case the admissible record holds for one assignment, or "". */
    private static String caseOf(Request request, String assignmentKey) {
        for (io.matrix.knowledge.Case recorded : request.knowledge().cases(request.workspaceId())) {
            try {
                if (MicroWorldCodec.parseAssignment(recorded.conditions(),
                        new LinkedHashSet<>(request.grammar().variables())).key()
                        .equals(assignmentKey)) {
                    return recorded.id();
                }
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }
        return "";
    }

    /** The machine-readable payload of the durable commitment row. */
    private static String commitmentPayload(Request request, Construction construction) {
        return HypothesisValidationRequirement.payload(construction.candidateIds(),
                construction.candidates(), request.validationAssignments());
    }

    private static Preparation refuse(String code, String reason) {
        return new Preparation(false, code, reason, null);
    }
}
