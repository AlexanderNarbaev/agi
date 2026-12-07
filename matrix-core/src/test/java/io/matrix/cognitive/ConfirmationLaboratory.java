package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.hypothesis.HypothesisConfirmation;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedScope;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.OccurrenceStanding;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SEGREGATED LABORATORY of packaged confirmation
 * acquisition.
 *
 * <p><b>What this is, and what it is not.</b> It is a laboratory process. It is compiled from the
 * TEST source set against the ordinary packaged application's own jars and it lives outside them:
 * the packaged artifact is unchanged and the harness proves it. It changes no main source, no
 * policy, no route and no production trust path — it only supplies, through the seams the main
 * sources already expose, the two things the ordinary packaged artifact deliberately does not
 * have: a <b>synthetic domain</b> (a laboratory world instrument and the declarations of this
 * laboratory) and the <b>approved research witness</b>
 * {@link io.matrix.crj.hf.HfIndependentWitness}, which CD-EA1-04 declares research-only.</p>
 *
 * <p><b>What it exercises.</b> The confirmation acquisition of the PACKAGED lifecycle itself:
 * {@link HypothesisFormationServedLifecycle#boot} — the same main-source method the container
 * calls on start — including its own bounded acquisition through the ordinary served route
 * ({@code service.observe(assignment)}). No new authority, no new route, no new policy.</p>
 *
 * <p><b>The laboratory's own limits, stated before they are measured.</b> The world is a synthetic
 * instrument whose truth table this process holds, so nothing here is live data. The witness's
 * table is supplied by this process too, so its independence is a property of the LABORATORY and
 * not of the class. The approved witness copies its table at construction, so the laboratory
 * re-wires it once — same class, same identity, same failure domain, same principals — before the
 * acquisition boot, when it learns what the world must answer. A deployment wires a channel once.</p>
 *
 * <p>Arguments: {@code <database> <mode> <out.json>}. Modes: {@code positive},
 * {@code witness-fail}, {@code witness-ambiguous}, {@code shared-domain},
 * {@code unauthorized-principal}, {@code no-witness}, {@code contradiction}.</p>
 */
public final class ConfirmationLaboratory {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String MODEL = "hf-model.lab";
    private static final String PRIMARY_DOMAIN = "primary-channel";
    private static final String LOCAL_PRINCIPAL = io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL;

    private static final String P1 = "alpha=0,beta=0,gamma=0";
    private static final String P2 = "alpha=0,beta=0,gamma=1";
    private static final String P3 = "alpha=0,beta=1,gamma=0";
    private static final String P4 = "alpha=0,beta=1,gamma=1";
    private static final String P5 = "alpha=1,beta=0,gamma=0";
    private static final String P6 = "alpha=1,beta=0,gamma=1";
    private static final String P7 = "alpha=1,beta=1,gamma=0";
    private static final String P8 = "alpha=1,beta=1,gamma=1";

    private static final List<String> CORNERS =
            List.of(P1, P2, P3, P4, P5, P6, P7, P8);
    private static final List<String> LEARNING = List.of(P2, P3, P4);
    private static final List<String> VALIDATION = List.of(P6, P7);

    private ConfirmationLaboratory() {
    }

    /** A synthetic world instrument whose truth table this laboratory holds. */
    private static final class SyntheticWorld implements MicroWorldEnvironment {

        private final Map<String, Boolean> truth;
        private int probes;

        SyntheticWorld(Map<String, Boolean> truth) {
            this.truth = truth;
        }

        @Override
        public Observation probe(WorldInput input) {
            probes++;
            Boolean value = truth.get(input.key());
            if (value == null) {
                throw new IllegalStateException("the synthetic world does not know " + input.key());
            }
            return new Observation("obs-lab-world-" + probes, input, value, false,
                    "1970-01-01T00:00:00Z");
        }

        @Override
        public Set<String> variables() {
            return new LinkedHashSet<>(List.of("alpha", "beta", "gamma"));
        }

        @Override
        public String outcomeVariable() {
            return "beacon";
        }

        @Override
        public String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }

        int probes() {
            return probes;
        }
    }

    /**
     * The laboratory's entry point.
     *
     * @param args the database, the mode and the output file
     * @throws Exception when the laboratory cannot run
     */
    public static void main(String[] args) throws Exception {
        Path database = Path.of(args[0]);
        String mode = args[1];
        Path out = Path.of(args[2]);

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("mode", mode);

        // ── the synthetic domain: the world's truth table, every corner FALSE ────────────
        Map<String, Boolean> worldTruth = new LinkedHashMap<>();
        for (String key : CORNERS) {
            worldTruth.put(key, Boolean.FALSE);
        }

        KnowledgeWorkbench workbench = KnowledgeWorkbench.at(database.toString());
        AtomicInteger tokens = new AtomicInteger();
        String runTag = java.util.UUID.randomUUID().toString();
        CognitiveService service = new CognitiveService(
                () -> "token-lab-" + runTag + "-" + tokens.incrementAndGet(),
                () -> "2026-12-07T00:00:00Z");
        service.workbench(workbench);
        service.monotonicClock(() -> 0L);
        SyntheticWorld world = new SyntheticWorld(worldTruth);
        service.environment(world);

        CognitiveStore store = service.store();
        KnowledgeStore knowledge = workbench.storeForValidation();

        // ── the approved research witness, wired as the mode demands ─────────────────────
        Map<String, Boolean> witnessTruth = new LinkedHashMap<>(worldTruth);
        String witnessDomain = HfIndependentWitness.FAILURE_DOMAIN_ID;
        Set<String> principals = Set.of(LOCAL_PRINCIPAL);
        HfIndependentWitness.Behaviour behaviour = HfIndependentWitness.Behaviour.MEASURE;
        boolean wire = !"no-witness".equals(mode);
        if ("shared-domain".equals(mode)) {
            witnessDomain = PRIMARY_DOMAIN;
        }
        if ("unauthorized-principal".equals(mode)) {
            principals = Set.of("not-the-local-principal");
        }
        if ("witness-fail".equals(mode)) {
            behaviour = HfIndependentWitness.Behaviour.FAIL;
        }
        if ("witness-ambiguous".equals(mode)) {
            behaviour = HfIndependentWitness.Behaviour.AMBIGUOUS;
        }
        if (wire) {
            service.occurrenceWitness(
                    new HfIndependentWitness(witnessTruth, HfIndependentWitness.SOURCE_ID,
                            witnessDomain).behaviour(behaviour),
                    PRIMARY_DOMAIN, principals);
        }
        document.put("witness_wired", wire);
        document.put("witness_class", HfIndependentWitness.class.getName());
        document.put("witness_source_id", HfIndependentWitness.SOURCE_ID);
        document.put("witness_failure_domain", witnessDomain);
        document.put("witness_behaviour", behaviour.name());
        document.put("primary_failure_domain", PRIMARY_DOMAIN);
        document.put("witness_principals", new ArrayList<>(principals));

        CognitiveResource resource = new CognitiveResource();
        resource.service = service;

        // ── boot 0: the lifecycle declares this laboratory's own domain ──────────────────
        HypothesisFormationServedLifecycle.Report boot0 =
                HypothesisFormationServedLifecycle.boot(service, workbench);
        document.put("boot0", report(boot0));

        // ── the learning evidence, through the ordinary served route ─────────────────────
        List<String> statuses = new ArrayList<>();
        for (String assignment : LEARNING) {
            statuses.add(assignment + ':' + observe(resource, assignment));
        }
        document.put("learning_requests", statuses);

        HypothesisFormationServedCycle.Outcome prepared = cycle(store, knowledge, 1);
        document.put("prepared", outcome(prepared));

        // ── the validation evidence, through the ordinary served route ───────────────────
        for (int round = 0; round < 12; round++) {
            Set<String> observed = observedCorners(knowledge);
            List<String> missing = new ArrayList<>();
            for (String assignment : VALIDATION) {
                if (!observed.contains(assignment)) {
                    missing.add(assignment);
                }
            }
            if (missing.isEmpty()) {
                break;
            }
            for (String assignment : missing) {
                observe(resource, assignment);
            }
        }
        document.put("observed_before_confirmation", new ArrayList<>(observedCorners(knowledge)));

        HypothesisFormationServedCycle.Outcome required = cycle(store, knowledge, 2);
        document.put("required", outcome(required));

        WorldAdaptationEvent commitment = HypothesisConfirmation.durable(store, WORKSPACE, MODEL);
        String confirmationAssignment = required.confirmationAssignment();
        Boolean committed = null;
        if (commitment != null) {
            document.put("commitment_id", commitment.id());
            document.put("commitment_state", commitment.state());
            String state = commitment.state();
            int split = state.indexOf(";predictions=");
            if (split >= 0) {
                String first = state.substring(split + ";predictions=".length()).split("\\|")[0];
                committed = first.endsWith("=1");
            }
        }
        document.put("confirmation_assignment", confirmationAssignment);
        document.put("committed_first_survivor_value", committed);

        // ── the world answers what the commitment says; the witness agrees or does not ───
        boolean worldAnswer = committed != null && committed;
        if (confirmationAssignment != null) {
            worldTruth.put(confirmationAssignment, worldAnswer);
            // The witness table is a laboratory instrument of its own. In the CONTRADICTION
            // mode it is built to DISAGREE with the world at the confirmation corner; in every
            // other mode it agrees.
            witnessTruth.put(confirmationAssignment,
                    "contradiction".equals(mode) ? !worldAnswer : worldAnswer);
        }
        document.put("world_answer_at_confirmation", worldAnswer);
        document.put("witness_answer_at_confirmation",
                confirmationAssignment == null ? null : witnessTruth.get(confirmationAssignment));

        // The approved witness copies its table at construction, so the laboratory re-wires the
        // SAME class, identity, failure domain and principals with the table it now holds.
        if (wire) {
            service.occurrenceWitness(
                    new HfIndependentWitness(witnessTruth, HfIndependentWitness.SOURCE_ID,
                            witnessDomain).behaviour(behaviour),
                    PRIMARY_DOMAIN, principals);
        }

        // ── boot 1: the PACKAGED LIFECYCLE acquires the confirmation through the served
        //    route and answers ────────────────────────────────────────────────────────────
        HypothesisFormationServedLifecycle.Report boot1 =
                HypothesisFormationServedLifecycle.boot(service, workbench);
        document.put("boot1", report(boot1));

        // ── the ACTUAL EXECUTION COUNTS, and what became of every measurement ────────────
        // The owner's own measure, the durable execution rows and the world's own counter are
        // reported side by side, so a reader can see whether a scenario spent what its budget
        // authorised. A count is reported here; it is never inferred from the lifecycle's log.
        HypothesisFormationServedScope.Reading scope =
                HypothesisFormationServedScope.recover(store, WORKSPACE, MODEL);
        int probeBudget = scope.present() ? scope.probeBudget() : -1;
        document.put("probe_budget", probeBudget);
        document.put("scope_code", scope.code());
        List<ActiveDiscovery.Execution> executions = store.probeExecutions(WORKSPACE);
        document.put("probe_executions", executions.size());
        Map<String, Integer> executionStatuses = new LinkedHashMap<>();
        for (ActiveDiscovery.Execution execution : executions) {
            executionStatuses.merge(execution.status(), 1, Integer::sum);
        }
        document.put("probe_execution_statuses", executionStatuses);
        document.put("attempts_after_commitment", commitment == null ? 0
                : HypothesisConfirmation.attemptsSpent(store, WORKSPACE, commitment.sequence()));
        document.put("budget_remaining", probeBudget < 0 ? null
                : HypothesisConfirmation.budgetRemaining(store, knowledge, WORKSPACE, probeBudget));

        // What every occurrence stands as, and what every independent measurement said. This is
        // what distinguishes a REFUSED WITNESS (nothing was written at all) from an ADMITTED
        // CONTRADICTION (the measurement was written and it refutes the occurrence) and from the
        // ABSENCE of evidence (a measurement was written and it settles nothing).
        List<ObservationOccurrence> occurrences = knowledge.occurrences(WORKSPACE);
        Map<String, Integer> standings = new LinkedHashMap<>();
        for (ObservationOccurrence occurrence : occurrences) {
            // A submission that was REFUSED writes no standing row at all, so the reader answers
            // null. That is reported as NONE and is not folded into UNRESOLVED: an occurrence the
            // record says nothing about is not the same as one the record leaves open.
            OccurrenceStanding standing = knowledge.standingOf(WORKSPACE, occurrence.id());
            standings.merge(standing == null ? "NONE" : standing.name(), 1, Integer::sum);
        }
        document.put("standings", standings);
        List<EvidenceAttestation> attestations = knowledge.attestations(WORKSPACE);
        document.put("attestations", attestations.size());
        Map<String, Integer> outcomes = new LinkedHashMap<>();
        for (EvidenceAttestation attestation : attestations) {
            outcomes.merge(attestation.outcome().name(), 1, Integer::sum);
        }
        document.put("attestation_outcomes", outcomes);
        boolean contradicted = outcomes.getOrDefault("CONTRADICTED", 0) > 0;
        boolean rejected = standings.getOrDefault("REJECTED", 0) > 0;
        document.put("witness_submission_refused",
                wire && attestations.isEmpty() && !occurrences.isEmpty());
        document.put("contradiction_admitted", contradicted && rejected);
        document.put("evidence_absent",
                !contradicted && standings.getOrDefault("ADMITTED", 0) == 0);

        // ── the measured durable state ───────────────────────────────────────────────────
        document.put("observed_after", new ArrayList<>(observedCorners(knowledge)));
        document.put("occurrences", knowledge.occurrences(WORKSPACE).size());
        document.put("cases", knowledge.cases(WORKSPACE).size());
        document.put("world_probes", world.probes());
        document.put("revisions", store.worldModelRevisions(WORKSPACE, MODEL).size());
        WorldModelRevision active = store.activeWorldModelRevision(WORKSPACE, MODEL);
        document.put("active_version", active == null ? null : active.version());
        document.put("active_disposition", active == null ? null : active.disposition());
        List<String> kinds = new ArrayList<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(WORKSPACE, MODEL)) {
            kinds.add(event.kind());
        }
        document.put("ledger_kinds", kinds);

        Files.writeString(out, new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));

        service.shutdown();
        workbench.close();
    }

    private static HypothesisFormationServedCycle.Outcome cycle(CognitiveStore store,
            KnowledgeStore knowledge, int step) {
        return HypothesisFormationServedCycle.run(store, knowledge, WORKSPACE, MODEL,
                "ep-lab-" + step + "-" + store.nextSequence(ActiveDiscovery.SEQUENCE),
                "2026-12-07T00:00:00Z");
    }

    private static int observe(CognitiveResource resource, String assignment) {
        return resource.observe(new CognitiveResource.ObserveRequest(assignment)).getStatus();
    }

    private static Set<String> observedCorners(KnowledgeStore knowledge) {
        Set<String> out = new LinkedHashSet<>();
        Set<String> variables = Set.of("alpha", "beta", "gamma");
        for (io.matrix.knowledge.Case recorded : knowledge.cases(WORKSPACE)) {
            try {
                out.add(MicroWorldCodec.parseAssignment(recorded.conditions(), variables).key());
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }
        return out;
    }

    private static Map<String, Object> report(HypothesisFormationServedLifecycle.Report report) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("code", report.code());
        out.put("reason", report.reason());
        out.put("grammar_code", report.grammarCode());
        out.put("scope_code", report.scopeCode());
        out.put("prior_code", report.priorCode());
        out.put("cycle_code", report.cycleCode());
        out.put("cycle_reason", report.cycleReason());
        out.put("commitment_id", report.commitmentId());
        out.put("successor_version", report.successorVersion());
        out.put("confirmation_assignment", report.confirmationAssignment());
        out.put("confirmation_commitment_id", report.confirmationCommitmentId());
        out.put("acquisition_requests", report.acquisitionRequests());
        out.put("acquisition_log", report.acquisitionLog());
        return out;
    }

    private static Map<String, Object> outcome(HypothesisFormationServedCycle.Outcome outcome) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("code", outcome.code());
        out.put("reason", outcome.reason());
        out.put("commitment_id", outcome.commitmentId());
        out.put("confirmation_assignment", outcome.confirmationAssignment());
        out.put("confirmation_commitment_id", outcome.confirmationCommitmentId());
        out.put("revision", outcome.revision() == null ? null : outcome.revision().version());
        return out;
    }
}
