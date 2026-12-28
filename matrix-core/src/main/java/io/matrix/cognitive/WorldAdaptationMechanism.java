package io.matrix.cognitive;

import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the mechanism that lets a world model survive a world
 * that changed its rule.
 *
 * <h2>The problem this mechanism exists for</h2>
 *
 * <p>A world model that was built against one rule and is now facing another has three
 * possible explanations for the disagreement, and they call for three different acts:</p>
 *
 * <ol>
 *   <li>the <b>world changed</b> — the model was right about the old regime and is wrong about
 *       the new one, so the model must be <b>revised</b>;</li>
 *   <li>the <b>instrument is unreliable</b> — the world said something wrong once, the world did
 *       not change, and the model's standing is <b>unaffected</b>;</li>
 *   <li>the <b>prior is wrong</b> — the family does not contain the rule the world obeys, so the
 *       family is <b>refuted</b> and the model must say so instead of inventing a candidate.</li>
 * </ol>
 *
 * <p>The pre-existing mechanism cannot tell them apart. Its contradiction rule holds an
 * observation that disagrees with a <b>settled</b> prediction and leaves the model exactly
 * where it was, which is the right act for the second case and the wrong act for the first and
 * the third. A held observation is a fact; it is not a verdict.</p>
 *
 * <h2>How this mechanism tells them apart</h2>
 *
 * <p>It spends <b>observations</b>, and it spends them through the <b>existing</b>
 * authorization gate: an investigation is an ordinary probe that happens to repeat a
 * question, it is issued under the same authority, it is recorded the same way, and a refusal
 * of that authority refuses the investigation exactly as it refuses a learning probe. The
 * mechanism cannot make a probe happen without the gate's decision.</p>
 *
 * <p>The investigation has two questions, and they are asked in this order:</p>
 *
 * <ol>
 *   <li><b>Does the world still say it?</b> A repeat of the discrepant question. If the world
 *       reverts, the disagreement was a <b>transient fault</b>: the model's standing is
 *       unaffected ({@link WorldAdaptationEvent#KIND_INSTRUMENT_STANDING}) and the model does
 *       not move. If the world repeats, the disagreement is not a one-off.</li>
 *   <li><b>Does the world still say it ELSEWHERE?</b> A probe of a <b>control</b> corner —
 *       one the model was settled about. If the world contradicts the model there as well, the
 *       change is not confined to the discrepant corner, and the world changed
 *       ({@link WorldAdaptationEvent#KIND_CANDIDATE_CHANGE} followed by
 *       {@link WorldAdaptationEvent#KIND_ESTABLISHED_CHANGE}). If the world agrees there, the
 *       evidence does not separate "the world changed in one place" from "the instrument
 *       misreports one place", and the mechanism <b>keeps the ambiguity</b>
 *       ({@link WorldAdaptationEvent#KIND_INSUFFICIENT_EVIDENCE}).</li>
 * </ol>
 *
 * <p><b>Nothing here is a licence to rewrite the model.</b> The held evidence never
 * constrains the model and never replaces it: the revision happens only when the adjudication
 * names its grounds, and the grounds are written into the ledger with the epoch they
 * establish.</p>
 *
 * <h2>The epoch</h2>
 *
 * <p>An <b>epoch</b> is the regime the world is in. A model is bound to an environment, an
 * epoch and a set of assumptions, and a prediction names the model version that produced it —
 * so a reader can always ask which regime an answer was about. When a new epoch is
 * established, the model of the new epoch starts from the <b>whole frozen family</b>: the new
 * regime may need a rule the old regime's observations had excluded, and inheriting those
 * exclusions unconditionally would forbid the very rule that is now true.</p>
 *
 * <p>The epoch boundary is where the evidence says the world changed, not where the mechanism
 * noticed. When the change was established by an adjudication, the boundary is the
 * <b>discrepant observation itself</b>: the world had already changed when it answered that,
 * and the observation is evidence about the new regime. When the change was <b>announced</b>,
 * the boundary is the announcement, because the world announces its regime as soon as it has
 * entered it.</p>
 *
 * <h2>What is never done here</h2>
 *
 * <ul>
 *   <li>the family is <b>never expanded</b> — a rule the family does not contain is an
 *       insufficiency, and the ledger says so;</li>
 *   <li>a change is <b>never labelled</b> without an announcement or an authorised
 *       discriminating measurement behind it;</li>
 *   <li>the <b>history is never rewritten</b> — the ledger is append-only, the cases are the
 *       cases, and a held observation stays held in the epoch that held it.</li>
 * </ul>
 */
public final class WorldAdaptationMechanism {

    /** The disposition an observation carries when it may constrain the model of its epoch. */
    public static final String DISPOSITION_ELIGIBLE = "ELIGIBLE";

    /** The disposition an observation carries when it is held out of the model of its epoch. */
    public static final String DISPOSITION_UNRESOLVED = "UNRESOLVED";

    private final CognitiveStore store;
    private final String workspaceId;
    private final WorldAdaptationPolicy policy;
    private final MicroWorldEnvironment environment;
    private final String environmentId;

    /**
     * @param store         the durable store the ledger lives in
     * @param workspaceId   the workspace the model belongs to
     * @param policy        the opt-in configuration of the mechanism
     * @param environment   the world the mechanism reads the announcement from
     * @param environmentId the identity of the environment the model is bound to
     */
    public WorldAdaptationMechanism(CognitiveStore store, String workspaceId,
                                    WorldAdaptationPolicy policy,
                                    MicroWorldEnvironment environment, String environmentId) {
        this.store = store;
        this.workspaceId = workspaceId;
        this.policy = policy;
        this.environment = environment;
        this.environmentId = environmentId == null ? "" : environmentId;
    }

    // ── THE DERIVED STATE ────────────────────────────────────────────────────

    /**
     * Every ledger event of this model, in durable order.
     *
     * @return the events
     */
    public List<WorldAdaptationEvent> events() {
        return store.worldAdaptationEvents(workspaceId, policy.modelId());
    }

    /**
     * The epoch the model is in.
     *
     * <p>The initial epoch until an {@link WorldAdaptationEvent#KIND_ESTABLISHED_CHANGE} event
     * establishes another one.</p>
     *
     * @return the epoch identity
     */
    public String currentEpoch() {
        String epoch = WorldAdaptationEvent.EPOCH_INITIAL;
        for (WorldAdaptationEvent event : events()) {
            if (event.establishesEpoch()) {
                epoch = event.epoch();
            }
        }
        return epoch;
    }

    /**
     * The regime the current epoch is in.
     *
     * @return the regime identity, empty when the world never announced one
     */
    public String currentRegime() {
        String regime = "";
        String epoch = currentEpoch();
        for (WorldAdaptationEvent event : events()) {
            if ((event.establishesEpoch()
                    || WorldAdaptationEvent.KIND_ANNOUNCEMENT.equals(event.kind()))
                    && epoch.equals(event.epoch())) {
                regime = event.regimeId();
            }
        }
        return regime;
    }

    /**
     * The durable position at which the current epoch starts.
     *
     * <p>The initial epoch starts before everything. An epoch established by an adjudication
     * starts at the discrepant observation; an epoch established by an announcement starts at
     * the announcement.</p>
     *
     * @return the boundary sequence
     */
    public long currentEpochBoundary() {
        long boundary = Long.MIN_VALUE;
        for (WorldAdaptationEvent event : events()) {
            if (event.establishesEpoch()) {
                boundary = parseBoundary(event.epochBoundarySequence());
            }
        }
        return boundary;
    }

    /**
     * The durable position at which the current epoch was ESTABLISHED.
     *
     * @return the establishing event's sequence, or {@link Long#MIN_VALUE}
     */
    public long currentEpochEstablishedAt() {
        long at = Long.MIN_VALUE;
        for (WorldAdaptationEvent event : events()) {
            if (event.establishesEpoch()) {
                at = event.sequence();
            }
        }
        return at;
    }

    /**
     * Whether the current epoch was established by an ADJUDICATION rather than by an
     * announcement.
     *
     * <p>It matters for one thing only: an observation that was held because it contradicted
     * the <b>old</b> epoch's model is admissible in the new epoch when the adjudication says
     * the world had already changed when it answered.</p>
     *
     * @return true when the epoch was established by an adjudication
     */
    public boolean currentEpochWasAdjudicated() {
        String epoch = currentEpoch();
        for (WorldAdaptationEvent event : events()) {
            if (WorldAdaptationEvent.KIND_ANNOUNCEMENT.equals(event.kind())
                    && epoch.equals(event.epoch())) {
                return false;
            }
        }
        return !WorldAdaptationEvent.EPOCH_INITIAL.equals(epoch);
    }

    /**
     * The regime the world announces, if it announces one.
     *
     * @return the announced regime, empty when the world announces nothing
     */
    public Optional<String> announcedRegime() {
        if (environment == null || !policy.trustsAnnouncements()) {
            return Optional.empty();
        }
        String announced = environment.announcedRegime();
        if (announced == null || announced.isBlank()) {
            return Optional.empty();
        }
        if (!announcementComesFromTheBoundEnvironment()) {
            // The announcement came from an environment the model is NOT bound to. It is
            // not evidence about this model, and it is refused rather than believed.
            return Optional.empty();
        }
        return Optional.of(announced);
    }

    /**
     * Whether an announcement would come from the environment the model is bound to.
     *
     * <p>An announcement is a claim BY an environment ABOUT itself. A claim from the wrong
     * speaker is not evidence about this model, so it is refused. When the policy names no
     * environment, or the environment declares none, the check cannot be made — and that is
     * reported rather than assumed: the announcement is then <b>unbound</b>, and the ledger
     * says so.</p>
     *
     * @return true when the announcement may be believed
     */
    public boolean announcementComesFromTheBoundEnvironment() {
        if (environment == null) {
            return false;
        }
        if (!policy.environmentBound()) {
            return true;
        }
        String declared = environment.environmentId();
        if (declared == null || declared.isBlank()) {
            // The environment declares no identity, so the check cannot be made. The
            // announcement is unbound, and the reason says so.
            return true;
        }
        return policy.environmentId().equals(declared);
    }

    /**
     * Whether the announcement is <b>unbound</b> — trusted, but with no environment to check
     * it against.
     *
     * @return true when the announcement's origin could not be checked
     */
    public boolean announcementUnbound() {
        if (environment == null || !policy.trustsAnnouncements()) {
            return false;
        }
        String announced = environment.announcedRegime();
        if (announced == null || announced.isBlank()) {
            return false;
        }
        return !policy.environmentBound()
                || environment.environmentId() == null
                || environment.environmentId().isBlank();
    }

    /**
     * The regime the mechanism KNOWS the world to be in.
     *
     * <p>The last regime that was recorded — by an announcement or by the establishment of an
     * epoch. It is empty when the mechanism has never been told, and an empty regime is
     * honest: the mechanism does not know which regime the world was in before it was in
     * force, and it does not invent one.</p>
     *
     * @return the known regime
     */
    public String knownRegime() {
        String regime = "";
        for (WorldAdaptationEvent event : events()) {
            if (event.regimeId() != null && !event.regimeId().isBlank()) {
                regime = event.regimeId();
            }
        }
        return regime;
    }

    /**
     * Whether a regime change is announced and not yet in force.
     *
     * <p>An announcement that arrives when the mechanism knows no regime at all is a
     * <b>binding</b>, not a change: the world is telling the mechanism which regime it is in,
     * and there is nothing to compare it against. Only an announcement that DIFFERS from a
     * regime the mechanism already knows is a change.</p>
     *
     * @return true when the world announces a regime the model is not in
     */
    public boolean announcementPending() {
        Optional<String> announced = announcedRegime();
        if (announced.isEmpty()) {
            return false;
        }
        String known = knownRegime();
        return !known.isBlank() && !announced.get().equals(known);
    }
    /**
     * Records the regime the world announced, WITHOUT changing the epoch.
     *
     * <p>This is the binding of the epoch the model is already in to the regime the world says
     * it is in. It is not a change and it establishes nothing: the epoch stays the epoch, and
     * the model stays the model.</p>
     *
     * @param regime      the announced regime
     * @param sequence    the durable position of the write
     * @param modelVersion the model version
     * @param now         the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordRegimeBinding(String regime, long sequence,
                                                    String modelVersion, String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-b-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, regime,
                WorldAdaptationEvent.KIND_ANNOUNCEMENT, "", "", "", "", "", modelVersion, "",
                "the world announced that it is in the regime " + regime + ": the announcement "
                        + "binds the epoch " + currentEpoch() + " to that regime and it is NOT "
                        + "a change — the epoch stays the epoch and the model stays the model",
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * The observations that constrain the model of the CURRENT epoch.
     *
     * <p>The list is built from the ledger, and the ledger is the authority for the epoch a
     * case belongs to. The cases remain what they are — the immutable history — and a case
     * that belongs to an earlier epoch is not in this list, because the rule it expressed was
     * the rule of that epoch.</p>
     *
     * <p>An observation that the ledger holds is held in this epoch too, unless the epoch was
     * established by an adjudication that covered it: then it was made under the new regime and
     * is admissible there.</p>
     *
     * @param cases every observation the workspace holds
     * @return the observations of the current epoch
     */
    public List<Observation> epochObservations(List<Observation> cases) {
        String epoch = currentEpoch();
        long boundary = currentEpochBoundary();
        long establishedAt = currentEpochEstablishedAt();
        boolean adjudicated = currentEpochWasAdjudicated();
        Map<String, WorldAdaptationEvent> rows = new LinkedHashMap<>();
        for (WorldAdaptationEvent event : events()) {
            if (WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())
                    && event.sequence() >= boundary) {
                rows.put(event.caseId(), event);
            }
        }
        List<Observation> out = new ArrayList<>();
        Set<String> claimed = new LinkedHashSet<>();
        for (Observation observation : cases) {
            String caseId = MicroWorldCodec.caseIdFor(observation.input(), observation.lamp());
            WorldAdaptationEvent row = rows.get(caseId);
            if (row != null) {
                ObservationDisposition disposition = dispositionIn(row, adjudicated, boundary,
                        establishedAt);
                out.add(observation.withDisposition(disposition));
                claimed.add(caseId);
            } else if (WorldAdaptationEvent.EPOCH_INITIAL.equals(epoch)) {
                // An observation that was committed BEFORE the mechanism was in force. It
                // belongs to the initial epoch and keeps the disposition the world-model
                // mechanism gave it.
                out.add(observation);
            }
        }
        return List.copyOf(out);
    }

    /**
     * The disposition an observation carries in the current epoch.
     *
     * @param row         the ledger row of the observation
     * @param adjudicated whether the epoch was established by an adjudication
     * @param boundary    the epoch's boundary sequence
     * @param establishedAt the sequence at which the epoch was established
     * @return the disposition
     */
    private ObservationDisposition dispositionIn(WorldAdaptationEvent row, boolean adjudicated,
                                                 long boundary, long establishedAt) {
        if (DISPOSITION_ELIGIBLE.equals(row.state())) {
            return ObservationDisposition.ELIGIBLE;
        }
        if (adjudicated && row.sequence() >= boundary && row.sequence() <= establishedAt) {
            // The adjudication says the world had already changed when this observation was
            // made, so the hold was a mis-attribution to the old epoch's model.
            return ObservationDisposition.ELIGIBLE;
        }
        return ObservationDisposition.UNRESOLVED;
    }

    // ── THE INVESTIGATION ───────────────────────────────────────────────────

    /**
     * The discrepancy that is open, if one is.
     *
     * @return the open discrepancy event
     */
    public Optional<WorldAdaptationEvent> openDiscrepancy() {
        WorldAdaptationEvent open = null;
        for (WorldAdaptationEvent event : events()) {
            switch (event.kind()) {
                case WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY ->
                        open = event;
                case WorldAdaptationEvent.KIND_INSTRUMENT_STANDING,
                        WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE,
                        WorldAdaptationEvent.KIND_BUDGET_EXHAUSTED ->
                        open = null;
                case WorldAdaptationEvent.KIND_CANDIDATE_CHANGE -> {
                    // A CANDIDATE CHANGE does NOT close the question: it is a contrast that
                    // has not been confirmed yet, and the confirmation is the next probe.
                }
                case WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE -> {
                    // The INSUFFICIENT EVIDENCE record does NOT close the question. It says
                    // that one discriminating measure did not decide, and the investigation
                    // continues: the ambiguity is KEPT and the model does not move, but the
                    // mechanism keeps looking for the measure that would decide it, until
                    // its budget is spent.
                }
                default -> {
                    // an observation or a discrimination changes nothing
                }
            }
        }
        return Optional.ofNullable(open);
    }

    /**
     * Whether the world REPEATED the discrepant answer.
     *
     * @return true when a discriminating measurement has already repeated the discrepancy
     */
    public boolean discrepancyRepeated() {
        Optional<WorldAdaptationEvent> open = openDiscrepancy();
        if (open.isEmpty()) {
            return false;
        }
        for (WorldAdaptationEvent event : events()) {
            if (event.sequence() <= open.get().sequence()) {
                continue;
            }
            if (WorldAdaptationEvent.KIND_DISCRIMINATION.equals(event.kind())) {
                return open.get().assignmentKey().equals(event.assignmentKey());
            }
        }
        return false;
    }

    /**
     * The assignment the mechanism wants probed next.
     *
     * <p>It is the discrepant assignment while the persistence of the disagreement is unknown,
     * and the next CONTROL corner once the world has repeated it. It is empty when no
     * investigation is open and when the investigation's budget is spent.</p>
     *
     * @return the assignment to probe
     */
    public Optional<String> investigationAssignment(List<Observation> remembered) {
        Optional<WorldAdaptationEvent> open = openDiscrepancy();
        if (open.isEmpty() || investigationBudgetSpent()) return Optional.empty();
        Optional<WorldAdaptationEvent> candidate = openCandidateChange();
        if (candidate.isPresent() && candidate.get().sequence() > open.get().sequence()) {
            return Optional.of(candidate.get().assignmentKey());
        }
        // The DISCREPANT corner itself, when the learner saw it BEFORE the discrepancy: then
        // the two observations at the same assignment are a temporal contrast, and the
        // contrast is the evidence. When the learner never saw it before, there is no
        // contrast here and the question is asked at a witness corner instead.
        if (priorObservationBefore(open.get(), open.get().assignmentKey()) != null) {
            return Optional.of(open.get().assignmentKey());
        }
        return nextWitnessAssignment(remembered, open.get());
    }

    /**
     * Bind a repeat to its own pre-discrepancy reading and first changed reading.
     * The open discrepancy may only have prompted an investigation elsewhere.
     * In that case the candidate at the witness marks the first change there.
     */
    List<WorldAdaptationEvent> repeatedContrast(WorldAdaptationEvent discrepancy,
                                                 WorldAdaptationEvent change) {
        long boundary = parseBoundary(discrepancy.epochBoundarySequence());
        boolean witness = !discrepancy.assignmentKey().equals(change.assignmentKey());
        if (boundary <= 0 || boundary >= discrepancy.sequence()
                || !currentEpoch().equals(discrepancy.epoch())
                || !environmentId().equals(discrepancy.environmentId())
                || !discrepancy.epoch().equals(change.epoch())
                || !discrepancy.environmentId().equals(change.environmentId())
                || (witness && (!WorldAdaptationEvent.KIND_CANDIDATE_CHANGE.equals(change.kind())
                        || change.sequence() <= discrepancy.sequence()))
                || (!witness && !discrepancy.equals(change))) {
            return List.of();
        }
        List<WorldAdaptationEvent> rows = events().stream()
                .filter(e -> WorldAdaptationEvent.KIND_OBSERVATION.equals(e.kind())
                        && change.epoch().equals(e.epoch())
                        && change.environmentId().equals(e.environmentId())
                        && change.assignmentKey().equals(e.assignmentKey()))
                .toList();
        if (rows.size() < 3) return List.of();
        List<WorldAdaptationEvent> triple = rows.subList(rows.size() - 3, rows.size());
        var before = triple.getFirst();
        var first = triple.get(1);
        var repeat = triple.getLast();
        long firstBoundary = parseBoundary(first.epochBoundarySequence());
        if (before.sequence() >= boundary || first.sequence() >= change.sequence()
                || repeat.sequence() <= change.sequence() || firstBoundary >= first.sequence()
                || (witness ? firstBoundary <= discrepancy.sequence() : firstBoundary != boundary)
                || !change.predictedValue().equals(before.observedValue())
                || before.observedValue().equals(first.observedValue())
                || !change.observedValue().equals(first.observedValue())
                || !first.observedValue().equals(repeat.observedValue())
                || triple.stream().anyMatch(e -> e.observationId() == null || e.observationId().isBlank())
                || triple.stream().map(WorldAdaptationEvent::observationId).distinct().count() != 3) {
            return List.of();
        }
        return List.copyOf(triple);
    }

    /**
     * The most recent PRIOR observation of an assignment.
     *
     * <p>This is the evidence a temporal contrast is built from: the same assignment, seen
     * before and seen now. A prior observation is what separates a world that <b>changed</b>
     * from a model whose <b>prior was wrong</b> — a wrong prior changes the model's belief,
     * never the world's answers, so the world's answers at an assignment the learner has
     * already seen do not move.</p>
     *
     * @param remembered the observations the learner already holds
     * @param key        the canonical assignment key
     * @return the value the world gave before, or null when the learner never saw it
     */
    public Boolean priorObservationBefore(WorldAdaptationEvent discrepancy, String key) {
        Boolean value = null;
        long limit = parseBoundary(discrepancy.epochBoundarySequence());
        for (WorldAdaptationEvent event : events()) {
            if (!WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())
                    || !key.equals(event.assignmentKey())) {
                continue;
            }
            long observed = parseBoundary(event.epochBoundarySequence());
            if (observed < limit) {
                value = Boolean.valueOf(event.observedValue());
            }
        }
        return value;
    }

    public Boolean priorObservation(List<Observation> remembered, String key) {
        if (remembered == null || key == null) {
            return null;
        }
        Boolean value = null;
        for (Observation observation : remembered) {
            if (observation != null && observation.input() != null
                    && key.equals(observation.input().key())) {
                value = observation.lamp();
            }
        }
        return value;
    }

    /**
     * The WITNESS corners: assignments the learner has OBSERVED and the model is SETTLED
     * about, and that are not the discrepant one.
     *
     * <p>A witness corner is where a temporal contrast can be built: the learner saw it
     * before, so the world has to answer now with a value it did not give before. A corner
     * the learner never saw cannot be a witness, however settled the model is about it —
     * and a RESERVED assignment is never a witness, because a reserved assignment may never
     * be probed.</p>
     *
     * @param remembered  the observations the learner already holds
     * @param discrepancy the open discrepancy
     * @return the witness corners, in canonical order
     */
    public List<String> witnessAssignments(List<Observation> remembered,
                                            WorldAdaptationEvent discrepancy) {
        Map<String, Boolean> settled = settledPredictions();
        List<String> out = new ArrayList<>();
        for (WorldInput assignment : policy.effectiveSpace().allAssignments()) {
            String key = assignment.key();
            if (key.equals(discrepancy.assignmentKey()) || policy.isReserved(key)) {
                continue;
            }
            Boolean modelValue = settled.get(key);
            if (modelValue == null || !modelValue) {
                // Only a corner the model is SETTLED TRUE about is a witness: a rule that
                // moved is most visible where the model's own belief is a definite value that
                // a probe can contradict.
                continue;
            }
            if (priorObservation(remembered, key) == null) {
                continue;
            }
            out.add(key);
        }
        return List.copyOf(out);
    }

    /**
     * The next witness corner that has not been probed yet.
     *
     * @param remembered  the observations the learner already holds
     * @param discrepancy the open discrepancy
     * @return the witness corner to probe
     */
    public Optional<String> nextWitnessAssignment(List<Observation> remembered,
                                                  WorldAdaptationEvent discrepancy) {
        Set<String> done = probedAssignmentsAfter(discrepancy);
        for (String candidate : witnessAssignments(remembered, discrepancy)) {
            if (!done.contains(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * The CANDIDATE CHANGE that has not been confirmed yet.
     *
     * @return the open candidate change
     */
    public Optional<WorldAdaptationEvent> openCandidateChange() {
        WorldAdaptationEvent open = null;
        for (WorldAdaptationEvent event : events()) {
            if (WorldAdaptationEvent.KIND_CANDIDATE_CHANGE.equals(event.kind())) {
                open = event;
            } else if (WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(event.kind())
                    || WorldAdaptationEvent.KIND_BUDGET_EXHAUSTED.equals(event.kind())) {
                open = null;
            }
        }
        return Optional.ofNullable(open);
    }

    /**
     * Records a CANDIDATE CHANGE — a temporal contrast that has not been confirmed.
     *
     * <p>The contrast is the evidence: the same assignment, observed before with one value
     * and now with another. It is a CANDIDATE and not an establishment until the world
     * repeats the new value, because one answer can be a fault and two answers are
     * harder to explain away.</p>
     *
     * @param assignmentKey the assignment
     * @param priorValue    the value the world gave before
     * @param postValue     the value the world gives now
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version
     * @param now           the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordCandidateChange(String assignmentKey, Boolean priorValue,
                                                       boolean postValue, long sequence,
                                                       String modelVersion, String now) {
        String reason = "the world answered " + postValue + " at " + assignmentKey
                + " and it had answered " + priorValue + " there before: the SAME assignment "
                + "gave a different answer before and after, which is a TEMPORAL CONTRAST and "
                + "is not what a wrong prior produces — a wrong prior changes the model's "
                + "belief and never the world's answers. The contrast is a CANDIDATE until "
                + "the world repeats the new value, and the model did not move.";
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-k-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, currentRegime(),
                WorldAdaptationEvent.KIND_CANDIDATE_CHANGE, assignmentKey,
                Boolean.toString(priorValue), Boolean.toString(postValue), "", "",
                modelVersion, "", reason, policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * The CONTROL corners: the assignments the model was settled <b>TRUE</b> about.
     *
     * <p>The rule is blind: it uses the model and the domain and nothing else. A corner the
     * model was settled TRUE about is the corner where a rule that moved is most likely to
     * show itself, because the model's own belief there is a single value that a probe can
     * contradict. The rule never chooses the discrepant assignment itself and never chooses
     * a RESERVED assignment — a reserved assignment may never be probed, and a control corner
     * is a probe.</p>
     *
     * @return the control corners, in canonical order
     */
    public List<String> controlAssignments() {
        Optional<WorldAdaptationEvent> open = openDiscrepancy();
        if (open.isEmpty()) {
            return List.of();
        }
        Map<String, Boolean> settled = settledPredictions();
        List<String> out = new ArrayList<>();
        for (WorldInput assignment : policy.effectiveSpace().allAssignments()) {
            String key = assignment.key();
            if (key.equals(open.get().assignmentKey())) {
                continue;
            }
            if (policy.isReserved(key)) {
                continue;
            }
            Boolean value = settled.get(key);
            if (value != null && value) {
                out.add(key);
            }
        }
        return List.copyOf(out);
    }

    /**
     * The next control corner that has not been probed yet.
     *
     * @return the control corner to probe
     */
    public Optional<String> nextControlAssignment() {
        Optional<WorldAdaptationEvent> open = openDiscrepancy();
        if (open.isEmpty()) {
            return Optional.empty();
        }
        Set<String> done = probedAssignmentsAfter(open.get());
        for (String candidate : controlAssignments()) {
            if (!done.contains(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * The assignments that were probed as part of the open investigation.
     *
     * @param discrepancy the open discrepancy
     * @return the assignments already probed
     */
    private Set<String> probedAssignmentsAfter(WorldAdaptationEvent discrepancy) {
        Set<String> out = new LinkedHashSet<>();
        for (WorldAdaptationEvent event : events()) {
            if (event.sequence() <= discrepancy.sequence()) {
                continue;
            }
            if (WorldAdaptationEvent.KIND_DISCRIMINATION.equals(event.kind())) {
                out.add(event.assignmentKey());
            }
        }
        return out;
    }

    /**
     * Records that the investigation's budget ran out without a verdict.
     *
     * <p>A budget that runs out without a contradiction is not a verdict: it is the end of the
     * measurement, and the honest thing to record is that the evidence was INSUFFICIENT. The
     * model does not move and the ambiguity is kept.</p>
     *
     * @param assignmentKey the assignment the investigation was about
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version
     * @param now           the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordBudgetExhausted(String assignmentKey, long sequence,
                                                       String modelVersion, String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-b-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, currentRegime(),
                WorldAdaptationEvent.KIND_BUDGET_EXHAUSTED, assignmentKey, "", "", "", "",
                modelVersion, "",
                "the investigation spent its budget of " + policy.maxProbesPerInvestigation()
                        + " probe(s) and the evidence still does not separate a changed world "
                        + "from an unreliable instrument: the evidence is INSUFFICIENT, the "
                        + "ambiguity is KEPT, the model did not move, and the investigation is "
                        + "OVER — it is not looking for another probe",
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * The number of probes the open investigation has spent.
     *
     * @return the number of probes
     */
    public int investigationProbes() {
        Optional<WorldAdaptationEvent> open = openDiscrepancy();
        if (open.isEmpty()) {
            return 0;
        }
        // The budget is per act. Selection uses distinct keys, accounting must
        // also charge a second measurement of the very same assignment.
        int count = 0;
        for (WorldAdaptationEvent event : events()) {
            if (event.sequence() > open.get().sequence()
                    && WorldAdaptationEvent.KIND_DISCRIMINATION.equals(event.kind())) count++;
        }
        return count;
    }

    /**
     * Whether the open investigation has spent its budget.
     *
     * <p>A budget that runs out without a contradiction is not a verdict: it is the end of the
     * measurement, and the honest thing to record is that the evidence was insufficient.</p>
     *
     * @return true when no further probe is allowed
     */
    public boolean investigationBudgetSpent() {
        return investigationProbes() >= policy.maxProbesPerInvestigation();
    }

    /**
     * What the current model is settled about, by assignment key.
     *
     * @return the unanimous value per assignment, empty where the model is not settled
     */
    public Map<String, Boolean> settledPredictions() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, policy.modelId());
        if (active == null) {
            return out;
        }
        Set<String> survivors = new LinkedHashSet<>(active.survivingHypothesisIds());
        List<RuleHypothesis> living = new ArrayList<>();
        for (RuleHypothesis candidate : policy.effectiveSpace().candidates()) {
            if (survivors.contains(candidate.id())) {
                living.add(candidate);
            }
        }
        for (WorldInput assignment : policy.effectiveSpace().allAssignments()) {
            Optional<Boolean> value = HypothesisSpace.unanimousValueAt(assignment, living);
            value.ifPresent(agreed -> out.put(assignment.key(), agreed));
        }
        return out;
    }

    // ── THE WRITES ──────────────────────────────────────────────────────────

    /**
     * Records an observation in the ledger, attributed to the epoch that was in force.
     *
     * @param observation the observation
     * @param applied     whether the observation constrained the model
     * @param sequence    the durable position of the write
     * @param modelVersion the model version the observation was computed against
     * @param now         the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordObservation(Observation observation, boolean applied,
                                                  long sequence, String modelVersion, String now) {
        return recordObservation(observation, applied, sequence, sequence, modelVersion, now);
    }

    /**
     * Records an observation, with the durable position of the OBSERVATION itself.
     *
     * <p>The observation's own position is what makes a TEMPORAL CONTRAST computable: the
     * learner has to be able to say that it saw an assignment BEFORE the discrepancy, and
     * the positions are what say which is which.</p>
     *
     * @param observation        the observation
     * @param applied            whether it constrains the model
     * @param sequence           the durable position of the ledger write
     * @param observationSequence the durable position of the observation
     * @param modelVersion       the model version
     * @param now                the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordObservation(Observation observation, boolean applied,
                                                  long sequence, long observationSequence,
                                                  String modelVersion, String now) {
        return recordObservation(observation, applied, sequence, observationSequence, modelVersion,
                now, null);
    }

    /**
     * Records an observation in the ledger together with the EXACT OCCURRENCE it is the act of.
     *
     * <p>CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the P3 durable evidence review. A reader that has
     * to establish that an act of observing postdates a commitment cannot group ledger rows by
     * CANONICAL CASE: two acts of observing the same fact share the case, so a later act would make
     * an earlier one look fresh. The occurrence identifier is minted per act and is the identity
     * the durable record already trusts, so it is persisted here, in the same row, through the same
     * single writer. The instrument's own observation identifier is kept in the row's words.</p>
     *
     * @param observation         the observation
     * @param applied             whether it constrains the model
     * @param sequence            the durable position of the ledger write
     * @param observationSequence the durable position of the observation itself
     * @param modelVersion        the model version the observation was computed against
     * @param now                 the instant of the write
     * @param occurrenceId        the identifier of the occurrence this row is the act of, or null
     * @return the event that was written
     */
    public WorldAdaptationEvent recordObservation(Observation observation, boolean applied,
                                                  long sequence, long observationSequence,
                                                  String modelVersion, String now,
                                                  String occurrenceId) {
        String act = occurrenceId == null || occurrenceId.isBlank() ? observation.id() : occurrenceId;
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-" + sequence, workspaceId, policy.modelId(), sequence,
                environmentId(), currentEpoch(), null, Long.toString(observationSequence),
                currentRegime(),
                WorldAdaptationEvent.KIND_OBSERVATION, observation.assignmentKey(),
                "", Boolean.toString(observation.lamp()), act,
                MicroWorldCodec.caseIdFor(observation.input(), observation.lamp()), modelVersion,
                applied ? DISPOSITION_ELIGIBLE : DISPOSITION_UNRESOLVED,
                (applied
                        ? "the observation was made under the epoch " + currentEpoch()
                                + " and constrains the model of that epoch"
                        : "the observation was made under the epoch " + currentEpoch()
                                + " and is HELD: it contradicts a settled prediction and does "
                                + "NOT constrain the model of that epoch")
                        + "; this row is the act of observing " + act
                        + (act.equals(observation.id()) ? ""
                                : " (the instrument's own observation id is " + observation.id()
                                        + ")"),
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * Records a discrepancy: the world disagreed with a settled prediction.
     *
     * @param assignmentKey the assignment
     * @param predicted     the value the model was settled about
     * @param observed      the value the world gave
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version the prediction was made against
     * @param observationSequence the durable position of the OBSERVATION that was discrepant
     * @param now           the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordDiscrepancy(String assignmentKey, Boolean predicted,
                                                  boolean observed, long sequence,
                                                  String modelVersion, long observationSequence,
                                                  String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-d-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null,
                Long.toString(observationSequence), currentRegime(),
                WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY, assignmentKey,
                predicted == null ? "" : Boolean.toString(predicted), Boolean.toString(observed),
                "", "", modelVersion, "",
                "the world answered " + observed + " at " + assignmentKey + " and the model was "
                        + "SETTLED about " + predicted + " there: the model did not move, the "
                        + "disagreement is recorded, and an authorised discrimination may now "
                        + "find out whether the world changed, the instrument misreported, or "
                        + "the prior is wrong",
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * Records the outcome of an authorised discriminating probe.
     *
     * @param assignmentKey the assignment that was probed
     * @param observed      the value the world gave
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version the probe was computed against
     * @param now           the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordDiscrimination(String assignmentKey, boolean observed,
                                                     long sequence, String modelVersion,
                                                     String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-i-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, currentRegime(),
                WorldAdaptationEvent.KIND_DISCRIMINATION, assignmentKey, "",
                Boolean.toString(observed), "", "", modelVersion, "",
                "an authorised discriminating probe asked " + assignmentKey + " again and the "
                        + "world answered " + observed + "; the answer is a measurement about the "
                        + "WORLD and it does not constrain the model by itself",
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * Records that the world reverted: the disagreement was a transient fault.
     *
     * @param assignmentKey the assignment
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version
     * @param now           the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordInstrumentStanding(String assignmentKey, long sequence,
                                                         String modelVersion, String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-s-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, currentRegime(),
                WorldAdaptationEvent.KIND_INSTRUMENT_STANDING, assignmentKey, "", "", "", "",
                modelVersion, "",
                "the world was asked about " + assignmentKey + " again and it REVERTED to the "
                        + "value the model was settled about: the disagreement was a transient "
                        + "fault of the instrument, the model's standing is unaffected, and the "
                        + "model does not move",
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * Records that the evidence does not decide.
     *
     * @param assignmentKey the assignment
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version
     * @param reason        why the evidence does not decide
     * @param now           the instant of the write
     * @return the event that was written
     */
    public WorldAdaptationEvent recordInsufficientEvidence(String assignmentKey, long sequence,
                                                           String modelVersion, String reason,
                                                           String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-n-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, currentRegime(),
                WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE, assignmentKey, "", "", "", "",
                modelVersion, "",
                reason == null || reason.isBlank()
                        ? "the evidence does not separate a changed world from an unreliable "
                                + "instrument, and the mechanism keeps the ambiguity instead of "
                                + "deciding it: the model does not move"
                        : reason,
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * Records that the family has been refuted by the verified evidence.
     *
     * @param assignmentKey the assignment the evidence was about
     * @param sequence      the durable position of the write
     * @param modelVersion  the model version
     * @param now           the instant of the write
     * @return the event that was written
     */
    // CRJ-01-EA.1: there is deliberately NO door that records a family verdict without the
    // reason it rests on. The legacy overload took the verdict's words from the mechanism
    // itself - "the verified evidence of the epoch excludes EVERY candidate of the family" -
    // and that claim is only true when the evidence behind it STANDS. A verdict produced by
    // the system's own observations alone is a hypothesis about the world, and a hypothesis
    // must not be recorded under the words of a verification. The door that remains takes the
    // reason from the caller, and the caller is the layer that knows what the evidence was.

    /**
     * CRJ-01-EA.1 — a family verdict without a reason is refused.
     *
     * <p>The ledger's words are the reader's only proof of what the verdict rests on, and a
     * verdict whose reason is missing says nothing about its evidence. The refusal is loud
     * because the alternative is a silent claim.</p>
     */
    private static String throwMissingReason(String assignmentKey) {
        throw new IllegalArgumentException("a family verdict at '" + assignmentKey
                + "' must carry the reason it rests on: the ledger's words are the reader's "
                + "only proof of what the evidence was");
    }

    /**
     * CRJ-01-EA.1 — records the family verdict with the reason the certificate rests on.
     *
     * <p>The legacy text says that "the verified evidence of the epoch excludes EVERY
     * candidate". That claim is only true when the evidence behind it STANDS: a verdict
     * produced by the system's own observations alone is a hypothesis about the world, not a
     * verification of it, and the reason a reader sees must say which of the two it is.</p>
     *
     * @param assignmentKey the assignment the verdict was reached at
     * @param sequence      the durable sequence of the verdict
     * @param modelVersion  the model version the verdict belongs to
     * @param now           when the verdict was recorded
     * @param reason        the reason, or null for the legacy text
     * @return the event
     */
    public WorldAdaptationEvent recordFamilyMisspecification(String assignmentKey, long sequence,
                                                             String modelVersion, String now,
                                                             String reason) {
        return recordFamilyMisspecification(assignmentKey, sequence, modelVersion, now, reason, "",
                "", "");
    }

    /**
     * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — records the family verdict WITH the exact acts of
     * observing it rests on.
     *
     * <p>A verdict is a claim that the family is excluded BY ITS OWN EVIDENCE, so the row records
     * which acts exclude it: the occurrence identity, the case and the assignment of each. The
     * reader revalidates exactly those acts, and a different admitted act in the same context does
     * not substitute for them.</p>
     *
     * @param assignmentKey the assignment the verdict was reached at
     * @param sequence      the durable sequence of the verdict
     * @param modelVersion  the model version the verdict belongs to
     * @param now           when the verdict was recorded
     * @param reason        the reason, which may not be missing
     * @param observationId the primary act of observing the exclusion rests on
     * @param caseId        the canonical case that act observed
     * @param state         the payload that records the exact support
     * @return the event
     */
    public WorldAdaptationEvent recordFamilyMisspecification(String assignmentKey, long sequence,
                                                             String modelVersion, String now,
                                                             String reason, String observationId,
                                                             String caseId, String state) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-m-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), currentEpoch(), null, null, currentRegime(),
                WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION, assignmentKey, "", "",
                observationId == null ? "" : observationId, caseId == null ? "" : caseId,
                modelVersion, state == null ? "" : state,
                reason == null || reason.isBlank()
                        ? throwMissingReason(assignmentKey)
                        : reason,
                policy.reasonPrefix(), policy.scopeText(), now);
        store.recordWorldAdaptationEvent(event);
        return event;
    }

    /**
     * The events that establish a new epoch, given the reason.
     *
     * <p>Two events: the CANDIDATE_CHANGE that says a rule of the frozen family explains the
     * new regime, and the ESTABLISHED_CHANGE that puts the new epoch in force. The
     * ESTABLISHED_CHANGE carries the boundary — the durable position at which the new epoch
     * starts — and the regime identity.</p>
     *
     * @param newEpoch       the epoch identity
     * @param boundary       the durable position at which the epoch starts
     * @param regimeId       the regime identity
     * @param assignmentKey  the assignment the change was noticed at
     * @param candidateSequence  the durable position of the candidate change
     * @param establishedSequence the durable position of the establishment
     * @param modelVersion   the model version the change was computed against
     * @param reason         the grounds, in words
     * @param now            the instant of the write
     * @return the events, in order
     */
    public List<WorldAdaptationEvent> epochEstablishingEvents(String newEpoch, long boundary,
                                                               String regimeId,
                                                               String assignmentKey,
                                                               long candidateSequence,
                                                               long establishedSequence,
                                                               String modelVersion, String reason,
                                                               String now) {
        String parent = currentEpoch();
        WorldAdaptationEvent candidate = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-c-" + candidateSequence, workspaceId,
                policy.modelId(),
                candidateSequence, environmentId(), newEpoch, parent, Long.toString(boundary),
                regimeId,
                WorldAdaptationEvent.KIND_CANDIDATE_CHANGE, assignmentKey, "", "", "", "",
                modelVersion, "",
                reason + ": a rule of the frozen family " + policy.familyId() + " "
                        + policy.familyVersion() + " explains the new regime, so the change is a "
                        + "CANDIDATE change; it is not in force until the epoch is established",
                policy.reasonPrefix(), policy.scopeText(), now);
        WorldAdaptationEvent established = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-x-" + establishedSequence, workspaceId,
                policy.modelId(),
                establishedSequence, environmentId(), newEpoch, parent, Long.toString(boundary),
                regimeId,
                WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE, assignmentKey, "", "", "", "",
                modelVersion, "",
                reason + ": the epoch " + newEpoch + " is IN FORCE from the durable position "
                        + boundary + ", and the model of that epoch starts from the whole frozen "
                        + "family " + policy.familyId() + " " + policy.familyVersion()
                        + " — it does not inherit the constraints of the epoch " + parent,
                policy.reasonPrefix(), policy.scopeText(), now);
        return List.of(candidate, established);
    }

    /**
     * The event that records a trusted announcement.
     *
     * @param newEpoch   the epoch identity
     * @param boundary   the durable position at which the epoch starts
     * @param regimeId   the announced regime
     * @param sequence   the durable position of the write
     * @param modelVersion the model version
     * @param now        the instant of the write
     * @return the event
     */
    public WorldAdaptationEvent announcementEvent(String newEpoch, long boundary, String regimeId,
                                                  long sequence, String modelVersion, String now) {
        WorldAdaptationEvent event = new WorldAdaptationEvent(
                "wa-" + policy.modelId() + "-a-" + sequence, workspaceId, policy.modelId(),
                sequence, environmentId(), newEpoch, currentEpoch(), Long.toString(boundary),
                regimeId, WorldAdaptationEvent.KIND_ANNOUNCEMENT, "", "", "", "", "", modelVersion,
                "",
                "the world announced that it entered the regime " + regimeId + ": the "
                        + "announcement carries the regime identity ONLY — never the rule, "
                        + "never a corner and never an outcome — and it is trusted, so the "
                        + "epoch " + newEpoch + " starts at the durable position " + boundary
                        + " and the rule of the new regime is still to be LEARNED from the "
                        + "observations made after it",
                policy.reasonPrefix(), policy.scopeText(), now);
        return event;
    }

    /**
     * The identity of the epoch that follows the current one.
     *
     * @return the next epoch identity
     */
    public String nextEpoch() {
        return "e" + (epochCount() + 1);
    }

    private int epochCount() {
        int count = 1;
        for (WorldAdaptationEvent event : events()) {
            if (event.establishesEpoch()) {
                count++;
            }
        }
        return count;
    }

    /**
     * The environment the mechanism is bound to.
     *
     * @return the environment identity
     */
    public String environmentId() {
        return environmentId;
    }

    private static long parseBoundary(String text) {
        if (text == null || text.isBlank()) {
            return Long.MIN_VALUE;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException notANumber) {
            return Long.MIN_VALUE;
        }
    }
}
