package io.matrix.cognitive;

import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisConfirmation;
import io.matrix.cognitive.hypothesis.HypothesisFormationColdStart;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisFormationGrammarDeclaration;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedPrior;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedScope;
import io.matrix.cognitive.hypothesis.HypothesisSuccessorActivation;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import io.quarkus.runtime.StartupEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED INTEGRATION: the ordinary, explicitly
 * research-enabled application lifecycle.
 *
 * <h2>What this puts on the ordinary lifecycle</h2>
 *
 * <p>Three things, and nothing else: the DECLARATIONS the cycle needs (the grammar, the scope and
 * the prior family) are written into the durable record the first time the process declares them
 * and are RECOVERED from it on every later boot; the ACTIVE GENERATED MODEL is rebuilt from the
 * record and put in force as the serving policy, so a cold start answers from the successor the
 * record holds; and ONE bounded cycle is run against the record.</p>
 *
 * <p>Everything it reads is either server-side configuration fixed before the process started or
 * durable state: no request, header, stored flag or per-workspace setting can select the grammar,
 * the prior, the scope, the budget or the model. It opens no route, grants no probe authority and
 * adds no witness authority — the probe issuer, the authorization gate and the measurement channel
 * are the ones the application already has.</p>
 *
 * <h2>What it does NOT do, and why that matters</h2>
 *
 * <p>It does not assemble a policy from anything a test handed in. The serving policy is built
 * from the durable record alone: the surviving identifiers of the version in force, read through
 * the declared grammar. With the enablement off — the ordinary deployment — it does nothing at
 * all, so the normal route and every earlier measurement are exactly what they were.</p>
 *
 * <p>It does not make a promotion reachable that the record does not support. A packaged
 * deployment with no independent measurement channel admits no occurrence, so the verdict that
 * triggers a construction cannot stand, and the cycle says so instead of proceeding.</p>
 */
@ApplicationScoped
public class HypothesisFormationServedLifecycle {

    /** The system property that names the model this deployment serves the cycle for. */
    public static final String MODEL_PROPERTY = "matrix.hypothesisFormation.research.model";

    /** The environment variable that names the model this deployment serves the cycle for. */
    public static final String MODEL_ENVIRONMENT = "MATRIX_HYPOTHESIS_FORMATION_RESEARCH_MODEL";

    /** Nothing was done: the research/dev path is not enabled in this process. */
    public static final String CODE_DISABLED = "SERVED_BOOT_DISABLED";

    /** Nothing was done: the deployment names no model for the cycle. */
    public static final String CODE_NO_MODEL = "SERVED_BOOT_NO_MODEL";

    /** Nothing was done: the declarations this process needs are absent or refused. */
    public static final String CODE_NO_DECLARATION = "SERVED_BOOT_NO_DECLARATION";

    /** The boot recovered the declarations and the active generated model, and ran one cycle. */
    public static final String CODE_BOOTED = "SERVED_BOOT_COMPLETED";

    @Inject
    CognitiveService service;

    @Inject
    KnowledgeWorkbench workbench;

    /**
     * What one boot of the served lifecycle did.
     *
     * @param code            the machine-readable outcome
     * @param reason          the words that say what happened
     * @param modelId         the model the deployment named, or null
     * @param grammarCode     the outcome of reading the grammar
     * @param scopeCode       the outcome of reading the scope
     * @param priorCode       the outcome of reading the prior
     * @param policySource    what the serving policy was rebuilt from, or {@code "none"}
     * @param rebuiltIds      the candidate identifiers the serving policy carries, or empty
     * @param cycleCode       the outcome of the cycle, or {@code "none"}
     * @param cycleReason     the words of the cycle, or {@code ""}
     * @param commitmentId    the durable commitment the cycle prepared or resumed, or null
     * @param successorVersion the successor the cycle activated, or null
     */
    public record Report(String code, String reason, String modelId, String grammarCode,
                         String scopeCode, String priorCode, String policySource,
                         List<String> rebuiltIds, String cycleCode, String cycleReason,
                         String commitmentId, String successorVersion,
                         String confirmationAssignment, String confirmationCommitmentId,
                         int acquisitionRequests, String acquisitionLog) {

        public Report {
            rebuiltIds = rebuiltIds == null ? List.of() : List.copyOf(rebuiltIds);
        }

        public Report(String code, String reason, String modelId, String grammarCode,
                      String scopeCode, String priorCode, String policySource,
                      List<String> rebuiltIds, String cycleCode, String cycleReason,
                      String commitmentId, String successorVersion) {
            this(code, reason, modelId, grammarCode, scopeCode, priorCode, policySource,
                    rebuiltIds, cycleCode, cycleReason, commitmentId, successorVersion, null, null,
                    0, "");
        }
    }

    /** How many confirmation rounds one boot may run: each round is one committed prediction. */
    private static final int MAX_CONFIRMATION_ROUNDS = 4;

    /** How many served requests one confirmation round may spend on its assignment. */
    private static final int MAX_ACQUISITION_ATTEMPTS = 6;

    /** The container's hook: the ordinary application start. */
    void onStart(@Observes StartupEvent event) {
        Report report = boot(service, workbench);
        if (!CODE_DISABLED.equals(report.code())) {
            // The report is written to the process's own log and to nothing else: the served
            // lifecycle opens no route, and a reader of the log can see what the boot did.
            System.out.println("hypothesis-formation served lifecycle: code=" + report.code()
                    + " model=" + report.modelId() + " grammar=" + report.grammarCode()
                    + " scope=" + report.scopeCode() + " prior=" + report.priorCode()
                    + " policy=" + report.policySource() + " cycle=" + report.cycleCode()
                    + " commitment=" + report.commitmentId()
                    + " successor=" + report.successorVersion()
                    + " reason=" + report.reason() + " / " + report.cycleReason());
        }
    }

    /**
     * Runs one boot of the served lifecycle against the durable record.
     *
     * <p>This is the whole integration: the container calls it on start, and a plain process that
     * has no container calls the same method with the same collaborators. No policy is assembled
     * here from anything but the record.</p>
     *
     * @param service   the serving service of this process
     * @param workbench the knowledge workbench of this process
     * @return what the boot did
     */
    public static Report boot(CognitiveService service, KnowledgeWorkbench workbench) {
        if (!HypothesisFormationEnablement.enabled()) {
            return new Report(CODE_DISABLED, "the research/dev path is not enabled in this "
                    + "process; the ordinary route is exactly what it was", null, "none", "none",
                    "none", "none", List.of(), "none", "", null, null);
        }
        String modelId = serverDeclaredModel();
        if (modelId == null) {
            return new Report(CODE_NO_MODEL, "this deployment names no model for the served cycle; "
                    + "set -D" + MODEL_PROPERTY + " or the environment variable "
                    + MODEL_ENVIRONMENT, null, "none", "none", "none", "none", List.of(), "none",
                    "", null, null);
        }
        CognitiveStore store = service.store();
        KnowledgeStore knowledge = workbench.storeForValidation();
        String workspaceId = CognitiveKernel.WORKSPACE_ID;
        String episodeId = "hfserved-" + store.nextSequence(ActiveDiscovery.SEQUENCE);
        // The instant is a RECORD timestamp and never a decision input: every decision below
        // reads the durable record and the declared configuration.
        String now = java.time.Instant.now().toString();

        HypothesisFormationGrammarDeclaration.Reading grammar =
                HypothesisFormationGrammarDeclaration.recover(store, workspaceId, modelId);
        if (!grammar.present()) {
            grammar = HypothesisFormationGrammarDeclaration.declare(store, workspaceId, modelId,
                    episodeId, now);
        }
        if (!grammar.present()) {
            return new Report(CODE_NO_DECLARATION, grammar.reason(), modelId, grammar.code(),
                    "none", "none", "none", List.of(), "none", "", null, null);
        }
        HypothesisFormationServedScope.Reading scope = HypothesisFormationServedScope.recover(store,
                workspaceId, modelId);
        if (!scope.present()) {
            scope = HypothesisFormationServedScope.declare(store, workspaceId, modelId, episodeId,
                    now);
        }
        if (!scope.present()) {
            return new Report(CODE_NO_DECLARATION, scope.reason(), modelId, grammar.code(),
                    scope.code(), "none", "none", List.of(), "none", "", null, null);
        }
        HypothesisFormationServedPrior.Reading prior = HypothesisFormationServedPrior.recover(store,
                workspaceId, modelId, grammar.grammar());
        if (!prior.present()) {
            prior = HypothesisFormationServedPrior.declare(store, workspaceId, modelId,
                    grammar.grammar(), episodeId, now);
        }
        if (!prior.present()) {
            return new Report(CODE_NO_DECLARATION, prior.reason(), modelId, grammar.code(),
                    scope.code(), prior.code(), "none", List.of(), "none", "", null, null);
        }

        Policy policy = recoverPolicy(store, workspaceId, modelId, grammar.grammar(), scope, prior);
        if (policy != null) {
            install(service, modelId, policy, scope);
        }

        HypothesisFormationServedCycle.Outcome outcome = HypothesisFormationServedCycle.run(store,
                knowledge, workspaceId, modelId, episodeId, now);
        // CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the remaining confirmation budget. The cycle
        // commits the survivors' predictions for the assignment that still separates them; the
        // evidence is then acquired through the EXISTING served route, under the existing
        // authorization and the measurement channel the deployment already has. No authority is
        // invented here: this is an ordinary request.
        int requests = 0;
        StringBuilder acquisition = new StringBuilder();
        String confirmationAssignment = null;
        String confirmationCommitmentId = null;
        boolean budgetRefused = false;
        for (int round = 0; round < MAX_CONFIRMATION_ROUNDS; round++) {
            if (!HypothesisFormationServedCycle.CODE_CONFIRMATION_REQUIRED.equals(outcome.code())) {
                break;
            }
            String assignment = outcome.confirmationAssignment();
            confirmationAssignment = assignment;
            confirmationCommitmentId = outcome.confirmationCommitmentId();
            WorldAdaptationEvent commitmentRow = HypothesisConfirmation.durable(store, workspaceId,
                    modelId);
            long commitmentSequence = commitmentRow == null ? 0L : commitmentRow.sequence();
            for (int attempt = 0; attempt < MAX_ACQUISITION_ATTEMPTS; attempt++) {
                // The budget is checked BEFORE EVERY ATTEMPT and from the DURABLE record alone, so
                // a restarted process answers exactly as the process that wrote the commitment, and
                // an attempt that produced no evidence at the committed assignment still costs
                // budget. A resumed confirmation may not spend what the owner has not authorised.
                if (!HypothesisConfirmation.mayAttempt(store, knowledge, workspaceId,
                        scope.probeBudget(), commitmentSequence)) {
                    acquisition.append(assignment).append(":BUDGET_REFUSED ");
                    budgetRefused = true;
                    break;
                }
                CognitiveOutcome acquired = service.observe(assignment);
                requests++;
                acquisition.append(assignment).append('#').append(attempt).append(':')
                        .append(acquired.status()).append(' ');
                if (observedAt(knowledge, workspaceId, grammar.grammar(), assignment)) {
                    break;
                }
            }
            if (budgetRefused) {
                break;
            }
            outcome = HypothesisFormationServedCycle.run(store, knowledge, workspaceId, modelId,
                    episodeId, now);
        }
        if (budgetRefused) {
            // The record is consulted once more, so the reported outcome is what the durable record
            // now says — including the budget exhaustion the planning rule itself reports — rather
            // than the outcome the refused attempt interrupted.
            outcome = HypothesisFormationServedCycle.run(store, knowledge, workspaceId, modelId,
                    episodeId, now);
        }
        // The record may have moved under the cycle: a commitment RELEASES the validation hold and
        // a promotion puts a successor in force. The serving policy is therefore rebuilt from the
        // record AFTER the cycle, exactly as a cold start rebuilds it, so this process answers from
        // what the record now holds and no longer treats a released assignment as held.
        Policy after = recoverPolicy(store, workspaceId, modelId, grammar.grammar(), scope, prior);
        if (after != null) {
            install(service, modelId, after, scope);
        }
        return new Report(CODE_BOOTED, "the declarations were recovered from the durable record "
                + "and one bounded cycle was run", modelId, grammar.code(), scope.code(),
                prior.code(), after == null ? "none" : after.source,
                after == null ? List.of() : after.space.candidates().stream()
                        .map(RuleHypothesis::id).toList(),
                outcome.code(), outcome.reason(), outcome.commitmentId(),
                outcome.revision() == null ? null : outcome.revision().version(),
                confirmationAssignment, confirmationCommitmentId, requests,
                acquisition.toString().trim());
    }

    /** Whether the durable record carries an observation at one assignment. */
    private static boolean observedAt(KnowledgeStore knowledge, String workspaceId,
                                      DeclaredGrammar grammar, String key) {
        java.util.Set<String> variables = new java.util.LinkedHashSet<>(grammar.variables());
        for (io.matrix.knowledge.Case recorded : knowledge.cases(workspaceId)) {
            try {
                if (MicroWorldCodec.parseAssignment(recorded.conditions(), variables).key()
                        .equals(key)) {
                    return true;
                }
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }
        return false;
    }

    /** Puts a policy rebuilt from the record in force as this process's serving policy. */
    private static void install(CognitiveService service, String modelId, Policy policy,
                                HypothesisFormationServedScope.Reading scope) {
        service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, policy.familyId(),
                policy.familyVersion(), policy.space(), policy.assumptions(), policy.scope(),
                scope.reserved()));
        service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, policy.familyId(),
                policy.familyVersion(), policy.space(), policy.assumptions(), policy.scope(),
                scope.reserved(), false,
                WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
    }

    /** The model this deployment names, or null. */
    private static String serverDeclaredModel() {
        String value = System.getProperty(MODEL_PROPERTY);
        if (value == null || value.isBlank()) {
            value = System.getenv(MODEL_ENVIRONMENT);
        }
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** What the serving policy was rebuilt from. */
    private record Policy(String familyId, String familyVersion, HypothesisSpace space,
                          String assumptions, String scope, String source) {
    }

    /**
     * The serving policy this process may put in force, rebuilt from the durable record.
     *
     * <p>A GENERATED successor is rebuilt through the existing cold-start reader, which reads the
     * surviving identifiers of the version in force and nothing else. Any other version in force
     * is rebuilt from its own surviving identifiers under the declared grammar; a record whose
     * identifiers do not denote rules of the grammar is NOT silently replaced by the declared
     * prior — the boot then puts no policy in force and says so.</p>
     */
    private static Policy recoverPolicy(CognitiveStore store, String workspaceId, String modelId,
                                        DeclaredGrammar grammar,
                                        HypothesisFormationServedScope.Reading scope,
                                        HypothesisFormationServedPrior.Reading prior) {
        WorldModelRevision active = store.activeWorldModelRevision(workspaceId, modelId);
        if (active == null) {
            return new Policy(prior.familyId(), prior.familyVersion(), prior.space(),
                    "the family " + prior.familyId() + " is the declared prior of the served model "
                            + modelId + ", recovered from the durable record",
                    "the declared domain of " + grammar.variables(),
                    "the durable prior declaration " + prior.row().id());
        }
        if (HypothesisSuccessorActivation.DISPOSITION.equals(active.disposition())) {
            HypothesisFormationColdStart.Reading reading = HypothesisFormationColdStart.read(store,
                    workspaceId, modelId, grammar);
            if (!reading.found()) {
                return null;
            }
            return new Policy(reading.revision().familyId(), reading.revision().familyVersion(),
                    reading.space(), "the successor was rebuilt from the durable revision "
                            + reading.revision().version() + " and the declared grammar alone; no "
                            + "candidate list was handed to this process",
                    "the declared domain of " + grammar.variables(),
                    "the durable revision " + reading.revision().version());
        }
        List<RuleHypothesis> candidates = new ArrayList<>();
        for (String id : active.survivingHypothesisIds()) {
            try {
                candidates.add(HypothesisFormationServedPrior.candidateFromId(grammar, id));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        return new Policy(active.familyId(), active.familyVersion(),
                new HypothesisSpace(grammar.variables(), candidates),
                "the version in force was rebuilt from its own durable surviving identifiers",
                "the declared domain of " + grammar.variables(),
                "the durable revision " + active.version());
    }
}
