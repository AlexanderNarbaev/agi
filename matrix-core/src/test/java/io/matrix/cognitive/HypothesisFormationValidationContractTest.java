package io.matrix.cognitive;

import io.matrix.contract.Action;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisConfirmation;
import io.matrix.cognitive.hypothesis.HypothesisFormationChain;
import io.matrix.cognitive.hypothesis.HypothesisFormationEnablement;
import io.matrix.cognitive.hypothesis.HypothesisFormationGrammarDeclaration;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedCycle;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedPrior;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedScope;
import io.matrix.cognitive.hypothesis.HypothesisValidationRequirement;
import io.matrix.cognitive.hypothesis.HypothesisValidationScope;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.crj.hf.HfFixture;
import io.matrix.crj.hf.HfIndependentWitness;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the VALIDATION CONTRACT gaps of the independent review.
 *
 * <p>Three defects, each with its own regression:</p>
 *
 * <ol>
 *   <li><b>The budget owner and the resumed confirmation.</b> The owner of the budget is the durable
 *       server-declared served scope, measured against the acts of observing the workspace holds —
 *       the same measure the chain's coverage rule and the confirmation's planning rule use. A
 *       RESUMED confirmation did not consult it at all, and the acquisition loop spent attempts
 *       without checking before each one, so an attempt that produced no evidence at the committed
 *       assignment cost nothing and a spent budget still bought measurements.</li>
 *   <li><b>The hold release.</b> The validation hold was released by the mere EXISTENCE of a later
 *       commitment row. A row that cannot be read back, that belongs to another version, epoch or
 *       environment, or that commits nothing about the held partition now releases nothing.</li>
 *   <li><b>The reader's strictness.</b> A trailing candidate separator was silently dropped, and a
 *       row that mixed the retained comma encoding with the current one was accepted. Both are
 *       refused now, and the retained legacy grammar is still recovered in full.</li>
 * </ol>
 */
class HypothesisFormationValidationContractTest {

    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;
    private static final String PROBE = ActiveDiscovery.PERMISSION_PROBE;
    private static final String EXCLUDED = "hf-fam-exc-v1";
    private static final String P1 = "alpha=0,beta=0,gamma=0";
    private static final String P2 = "alpha=0,beta=0,gamma=1";
    private static final String P3 = "alpha=0,beta=1,gamma=0";
    private static final String P4 = "alpha=0,beta=1,gamma=1";
    private static final String P5 = "alpha=1,beta=0,gamma=0";
    private static final String P6 = "alpha=1,beta=0,gamma=1";
    private static final String P7 = "alpha=1,beta=1,gamma=0";
    private static final String P8 = "alpha=1,beta=1,gamma=1";
    private static final Set<String> RESERVED = Set.of(P1, P8);
    private static final String NOW = "2026-12-07T00:00:00Z";

    @TempDir
    Path directory;

    private final AtomicInteger tokens = new AtomicInteger();
    private final List<AutoCloseable> arms = new ArrayList<>();
    private HfFixture.World world;

    @BeforeEach
    void setUp() {
        world = HfFixture.world();
        System.setProperty(HypothesisFormationEnablement.PROPERTY, "true");
    }

    @AfterEach
    void tearDown() {
        for (AutoCloseable arm : arms) {
            try {
                arm.close();
            } catch (Exception e) {
                throw new IllegalStateException("an arm could not be closed", e);
            }
        }
        arms.clear();
        System.clearProperty(HypothesisFormationEnablement.PROPERTY);
    }

    // ══ 1. THE READER'S STRICTNESS ═══════════════════════════════════════════

    /** The retained legacy payload, in the EXACT old grammar: entries joined with ','. */
    private static final String RETAINED_OLD_PAYLOAD =
            "candidates=g-10101010|g-10101111|g-00101111;commit="
                    + "alpha=1,beta=0,gamma=1:g-10101010=0,"
                    + "alpha=1,beta=0,gamma=1:g-10101111=1,"
                    + "alpha=1,beta=0,gamma=1:g-00101111=1,"
                    + "alpha=1,beta=1,gamma=0:g-10101010=1,"
                    + "alpha=1,beta=1,gamma=0:g-10101111=1,"
                    + "alpha=1,beta=1,gamma=0:g-00101111=1";

    @Test
    @DisplayName("READER: the retained legacy comma grammar is STILL recovered in full — both "
            + "assignments, every candidate and all six bits")
    void theRetainedLegacyGrammarIsStillRecoveredInFull() {
        HypothesisValidationRequirement.Committed legacy =
                HypothesisValidationRequirement.parse(RETAINED_OLD_PAYLOAD);
        assertThat(legacy).as("the retained encoding is still recoverable").isNotNull();
        assertThat(legacy.candidateIds())
                .containsExactly("g-10101010", "g-10101111", "g-00101111");
        assertThat(legacy.assignments())
                .containsExactly("alpha=1,beta=0,gamma=1", "alpha=1,beta=1,gamma=0");
        assertThat(legacy.prediction("alpha=1,beta=0,gamma=1", "g-10101010")).isFalse();
        assertThat(legacy.prediction("alpha=1,beta=0,gamma=1", "g-10101111")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=0,gamma=1", "g-00101111")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=1,gamma=0", "g-10101010")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=1,gamma=0", "g-10101111")).isTrue();
        assertThat(legacy.prediction("alpha=1,beta=1,gamma=0", "g-00101111")).isTrue();
    }

    @Test
    @DisplayName("READER: a TRAILING candidate separator is refused — the row names a candidate "
            + "that is not there, and a reader must not silently drop the empty tail")
    void aTrailingCandidateSeparatorIsRefused() {
        String trailing = "candidates=g-10101010|g-10101111|;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0;alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1;alpha=1,beta=1,gamma=0:g-10101111=1";
        assertThat(HypothesisValidationRequirement.parse(trailing))
                .as("a trailing '|' in the candidates section is refused")
                .isNull();
        assertThat(HypothesisValidationRequirement.read(trailing).code())
                .isEqualTo(HypothesisValidationRequirement.CODE_AMBIGUOUS);

        // The same row WITHOUT the trailing separator is read, so the refusal is the separator's.
        String clean = trailing.replace("g-10101111|;", "g-10101111;");
        assertThat(HypothesisValidationRequirement.parse(clean)).isNotNull();
    }

    @Test
    @DisplayName("READER: a row that MIXES the retained comma encoding with the current one is "
            + "refused — no writer writes a row in two encodings")
    void aMixedEncodingIsRefused() {
        String mixed = "candidates=g-10101010|g-10101111;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0,"
                + "alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1;alpha=1,beta=1,gamma=0:g-10101111=1";
        assertThat(HypothesisValidationRequirement.parse(mixed))
                .as("a row that joins some entries with ',' and others with ';' is refused")
                .isNull();
        assertThat(HypothesisValidationRequirement.read(mixed).code())
                .isEqualTo(HypothesisValidationRequirement.CODE_AMBIGUOUS);
    }

    @Test
    @DisplayName("READER: malformed and incomplete rows are still refused, and the current "
            + "encoding is still read")
    void malformedAndIncompleteRowsAreStillRefused() {
        String strict = "candidates=g-10101010|g-10101111;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0;alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1;alpha=1,beta=1,gamma=0:g-10101111=1";
        assertThat(HypothesisValidationRequirement.parse(strict))
                .as("the current encoding is unaffected")
                .isNotNull();

        String incomplete = "candidates=g-10101010|g-10101111;commit="
                + "alpha=1,beta=0,gamma=1:g-10101010=0;alpha=1,beta=0,gamma=1:g-10101111=1;"
                + "alpha=1,beta=1,gamma=0:g-10101010=1";
        assertThat(HypothesisValidationRequirement.parse(incomplete)).isNull();

        String malformed = strict + ";trailing";
        assertThat(HypothesisValidationRequirement.parse(malformed)).isNull();
        assertThat(HypothesisValidationRequirement.parse("candidates=g-10101010")).isNull();
    }

    @Test
    void malformedAssignmentTokensCannotBeReadAsCommitments() {
        assertThat(HypothesisValidationRequirement.parse("candidates=g-0;commit=garbage:g-0=1"))
                .isNull();
        assertThat(HypothesisValidationRequirement.parse("candidates=g-0;commit=alpha=1,,beta=0:g-0=1"))
                .isNull();
        assertThat(HypothesisValidationRequirement.parse("candidates=g-0;commit=alpha=1,alpha=0:g-0=1"))
                .isNull();
    }

    // ══ 2. THE HOLD RELEASE ═══════════════════════════════════════════════════

    @Test
    @DisplayName("HOLD: only a STRICTLY PARSED, APPLICABLE commitment over the HELD PARTITION "
            + "releases the hold — a malformed row, a row of another regime and a row about other "
            + "corners all release nothing")
    void onlyAStrictlyParsedApplicableCommitmentOverTheHeldPartitionReleasesTheHold() {
        Arm arm = arm("hf-contract-hold");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        List<String> held = List.of(P6, P7);
        HypothesisValidationScope.declare(arm.store(), WORKSPACE, arm.modelId, held, "ep-hold", NOW);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("the declaration holds the partition")
                .containsExactlyInAnyOrderElementsOf(held);

        // (a) a commitment that CANNOT be read back strictly releases nothing.
        arm.commitment("ep-hold-malformed", P6 + ";commit-nonsense", null, null, null);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("a malformed commitment releases nothing")
                .containsExactlyInAnyOrderElementsOf(held);

        // (b) a readable commitment about OTHER corners releases nothing.
        arm.commitment("ep-hold-other", payloadFor(arm, List.of(P3, P4)), null, null, null);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("a commitment that says nothing about the held partition releases nothing")
                .containsExactlyInAnyOrderElementsOf(held);

        // (c) a readable commitment about the held partition but of ANOTHER epoch releases nothing.
        arm.commitment("ep-hold-epoch", payloadFor(arm, held), null, "e-other", null);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("a commitment of another epoch is history and releases nothing")
                .containsExactlyInAnyOrderElementsOf(held);

        // (d) a readable, applicable commitment over the held partition RELEASES the hold.
        arm.commitment("ep-hold-good", payloadFor(arm, held), null, null, null);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("an applicable commitment over the held partition releases the hold")
                .isEmpty();

        arm.commitment("ep-hold-stale-later", payloadFor(arm, held), null, "e-other", null);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("a later commitment for a different epoch does not replace the active one")
                .isEmpty();

        arm.commitment("ep-hold-invalid-later", P6 + ";commit-nonsense", null, null, null);
        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .as("a malformed replacement in the active context keeps the hold closed")
                .containsExactlyInAnyOrderElementsOf(held);
    }

    @Test
    void commitmentWithSurplusAssignmentsCannotReleaseHold() {
        Arm arm = arm("hf-contract-hold-surplus");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        List<String> held = List.of(P6, P7);
        HypothesisValidationScope.declare(arm.store(), WORKSPACE, arm.modelId, held, "ep-hold", NOW);
        arm.commitment("ep-hold-surplus", payloadFor(arm, List.of(P3, P6, P7)), null, null, null);

        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .containsExactlyInAnyOrderElementsOf(held);
    }

    @Test
    void candidateOutsideTheDurableGrammarCannotReleaseHold() {
        Arm arm = arm("hf-contract-hold-unknown");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        String property = HypothesisFormationGrammarDeclaration.PROPERTY;
        String old = System.getProperty(property);
        try {
            System.setProperty(property, HypothesisFormationGrammarDeclaration.payload(grammar()));
            assertThat(HypothesisFormationGrammarDeclaration.declare(
                    arm.store(), WORKSPACE, arm.modelId, "ep-grammar", NOW).present()).isTrue();
        } finally {
            if (old == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, old);
            }
        }
        List<String> held = List.of(P6, P7);
        HypothesisValidationScope.declare(arm.store(), WORKSPACE, arm.modelId, held, "ep-hold", NOW);
        arm.commitment("ep-hold-unknown",
                "candidates=g-0;commit=" + P6 + ":g-0=0;" + P7 + ":g-0=0", null, null, null);

        assertThat(HypothesisValidationScope.heldAssignments(arm.store(), WORKSPACE, arm.modelId))
                .containsExactlyInAnyOrderElementsOf(held);
    }

    // ══ 3. THE BUDGET OWNER AND THE RESUMED CONFIRMATION ══════════════════════

    @Test
    @DisplayName("BUDGET: with exactly ONE probe left a resumed confirmation may spend exactly one "
            + "attempt, and an attempt that produced no evidence at the committed assignment still "
            + "costs it")
    void oneRemainingAllowsExactlyOneAttemptAndAnUnrelatedAttemptCostsIt() {
        Arm arm = arm("hf-contract-one-remaining");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        int occurrences = arm.knowledge().occurrences(WORKSPACE).size();
        int budget = occurrences + 1;
        long commitmentSequence = arm.confirmationCommitment("ep-one", P6);

        assertThat(HypothesisConfirmation.budgetRemaining(arm.store(), arm.knowledge(), WORKSPACE, budget))
                .as("exactly one authorised probe remains")
                .isEqualTo(1);
        assertThat(HypothesisConfirmation.attemptsSpent(arm.store(), WORKSPACE, commitmentSequence))
                .isZero();
        assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence))
                .as("the first attempt is permitted")
                .isTrue();

        // An UNRELATED request: the world is asked about a corner the commitment is not about, so
        // the attempt produces no evidence for the commitment — and it still costs budget.
        arm.drive(P3);

        assertThat(HypothesisConfirmation.attemptsSpent(arm.store(), WORKSPACE, commitmentSequence))
                .as("the unrelated attempt is durably spent")
                .isEqualTo(1);
        assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence))
                .as("the one remaining probe is spent: no further attempt is authorised")
                .isFalse();
        assertThat(HypothesisConfirmation.attemptRefused(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence))
                .as("the refusal says what was spent")
                .contains("already spent");
    }

    @Test
    void anAttemptWithoutAnOccurrenceBeforeCommitmentStillCostsBudget() {
        Arm arm = arm("hf-contract-early-unsuccessful");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        int budget = arm.knowledge().occurrences(WORKSPACE).size() + 1;
        arm.store().recordProbeExecution(new ActiveDiscovery.Execution(
                "exe-early-not-executed", arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                "ep-early-not-executed", WORKSPACE,
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                "exp-early", P6, ActiveDiscovery.Execution.NOT_EXECUTED, null, null, null, null,
                List.of(), "NONE", 0, "aut-early", "sig-early", NOW));
        long commitmentSequence = arm.confirmationCommitment("ep-early", P6);

        assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence)).isFalse();
    }

    @Test
    @DisplayName("BUDGET: an UNSUCCESSFUL attempt — a probe that was not executed — costs budget "
            + "exactly as a successful one does")
    void anUnsuccessfulAttemptCostsBudget() {
        Arm arm = arm("hf-contract-unsuccessful");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        int budget = arm.knowledge().occurrences(WORKSPACE).size() + 2;
        long commitmentSequence = arm.confirmationCommitment("ep-unsuccessful", P6);

        assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence)).isTrue();

        // A probe that was NOT executed: the durable record carries the attempt and no observation.
        arm.store().recordProbeExecution(new ActiveDiscovery.Execution(
                "exe-lab-not-executed", arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                "ep-lab-not-executed", WORKSPACE,
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                "exp-lab", P6, ActiveDiscovery.Execution.NOT_EXECUTED, null, null, null, null,
                List.of(), "NONE", 0, "aut-lab", "sig-lab", NOW));

        assertThat(HypothesisConfirmation.attemptsSpent(arm.store(), WORKSPACE, commitmentSequence))
                .as("a probe that was not executed is still an attempt")
                .isEqualTo(1);
        assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence))
                .as("budget remains, so one more attempt is still permitted")
                .isTrue();
    }

    @Test
    @DisplayName("BUDGET: the remaining budget SURVIVES A RESTART — a new process over the same "
            + "database answers exactly as the process that wrote the commitment")
    void theRemainingBudgetSurvivesARestart() {
        Arm arm = arm("hf-contract-restart");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        int budget = arm.knowledge().occurrences(WORKSPACE).size() + 1;
        long commitmentSequence = arm.confirmationCommitment("ep-restart", P6);
        arm.drive(P3);

        assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE,
                budget, commitmentSequence)).isFalse();

        Path database = arm.database;
        arm.close();
        arms.remove(arm);

        // A NEW process over the same file: nothing is carried in memory.
        KnowledgeWorkbench reopenedWorkbench = KnowledgeWorkbench.at(database.toString());
        CognitiveStore reopenedStore = new CognitiveStore(database);
        try {
            KnowledgeStore reopenedKnowledge = reopenedWorkbench.storeForValidation();
            assertThat(HypothesisConfirmation.attemptsSpent(reopenedStore, WORKSPACE,
                    commitmentSequence))
                    .as("the spent attempt is read from the durable record")
                    .isEqualTo(1);
            assertThat(HypothesisConfirmation.mayAttempt(reopenedStore, reopenedKnowledge,
                    WORKSPACE, budget, commitmentSequence))
                    .as("the restarted process refuses exactly as the first one did")
                    .isFalse();
        } finally {
            reopenedStore.close();
            reopenedWorkbench.close();
        }
    }

    @Test
    void oneReservationSurvivesReopenWithoutAnExecution() throws Exception {
        Arm arm = arm("hf-contract-reservation");
        arm.drive(P2);
        WorldModelRevision model = arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        int budget = arm.store().probeExecutions(WORKSPACE).size() + 1;
        String property = HypothesisFormationServedScope.PROPERTY;
        System.setProperty(property, "held=" + P6 + ";reserved=" + P1 + ";budget=" + budget);
        try {
            assertThat(HypothesisFormationServedScope.declare(
                    arm.store(), WORKSPACE, arm.modelId, "ep-scope", NOW).present()).isTrue();
            CognitiveStore store = arm.store();
            KnowledgeStore knowledge = arm.knowledge();
            try (CognitiveStore secondStore = new CognitiveStore(arm.database);
                 var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                assertThat(secondStore.probeBudgetMonitor()).isSameAs(store.probeBudgetMonitor());
                var first = pool.submit(() -> HypothesisConfirmation.reserveServedProbe(
                        store, knowledge, WORKSPACE, model, P3, "ep-first", NOW));
                var second = pool.submit(() -> HypothesisConfirmation.reserveServedProbe(
                        secondStore, knowledge, WORKSPACE, model, P4, "ep-second", NOW));
                assertThat(List.of(first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                        second.get(10, java.util.concurrent.TimeUnit.SECONDS)))
                        .containsExactlyInAnyOrder(true, false);
            }

            Path database = arm.database;
            arm.close();
            arms.remove(arm);
            try (CognitiveStore reopenedStore = new CognitiveStore(database);
                 KnowledgeWorkbench reopened = KnowledgeWorkbench.at(database.toString())) {
                assertThat(reopenedStore.reservedStage2Executions(WORKSPACE)).hasSize(1);
                assertThat(reopenedStore.probeExecutions(WORKSPACE)).hasSize(budget - 1);
                assertThat(HypothesisConfirmation.reserveServedProbe(reopenedStore,
                        reopened.storeForValidation(), WORKSPACE, model, P3, "ep-reopened", NOW))
                        .isFalse();
            }
        } finally {
            System.clearProperty(property);
        }
    }

    @Test
    @DisplayName("BUDGET: a RESUMED confirmation on a spent budget plans nothing — the check the "
            + "resumed path was missing")
    void aResumedConfirmationOnASpentBudgetPlansNothing() {        Arm arm = arm("hf-contract-resumed");
        for (String corner : List.of(P2, P3, P4, P5)) {
            arm.drive(corner);
        }
        // An OUTSTANDING commitment: its assignment has never been observed.
        arm.confirmationCommitment("ep-resumed", P6);
        int budget = arm.knowledge().occurrences(WORKSPACE).size();

        HypothesisConfirmation.Plan plan = HypothesisConfirmation.plan(arm.store(),
                arm.knowledge(), WORKSPACE, arm.modelId, grammar(),
                HfFixture.family(EXCLUDED).candidates(), RESERVED, budget, "ep-resumed-plan", NOW);

        assertThat(plan.required()).as("nothing may be acquired on a spent budget").isFalse();
        assertThat(plan.code()).isEqualTo(HypothesisConfirmation.CODE_BUDGET_EXHAUSTED);
        assertThat(plan.reason()).contains("already spent");

        // With budget left, the SAME outstanding commitment is resumed rather than re-planned.
        HypothesisConfirmation.Plan resumed = HypothesisConfirmation.plan(arm.store(),
                arm.knowledge(), WORKSPACE, arm.modelId, grammar(),
                HfFixture.family(EXCLUDED).candidates(), RESERVED, budget + 1, "ep-resumed-plan-2",
                NOW);
        assertThat(resumed.required()).isTrue();
        assertThat(resumed.code()).isEqualTo(HypothesisConfirmation.CODE_COMMITTED);
        assertThat(resumed.assignmentKey()).isEqualTo(P6);
    }

    @Test
    @DisplayName("BUDGET: the PACKAGED LIFECYCLE checks the remaining budget BEFORE it acquires a "
            + "RESUMED confirmation — on a spent budget it spends no served request at all")
    void theLifecycleChecksTheBudgetBeforeAcquiringAResumedConfirmation() {
        String model = "hf-model.contract";
        System.setProperty(HypothesisFormationServedLifecycle.MODEL_PROPERTY, model);
        System.setProperty(HypothesisFormationGrammarDeclaration.PROPERTY,
                "variables=alpha,beta,gamma;outcome=beacon;maxTerms=1;maxLiterals=2;prefix=g-");
        System.setProperty(HypothesisFormationServedPrior.PROPERTY,
                "family=hf-fam-contract-v1;version=v1;candidates=c-01000000");
        System.setProperty(HypothesisFormationServedScope.PROPERTY,
                "held=" + P6 + "|" + P7 + ";reserved=" + P1 + "|" + P8 + ";budget=6");
        try {
            LifecycleArm arm = new LifecycleArm(directory.resolve("hf-contract-lifecycle.sqlite"));
            arms.add(arm);
            arm.boot();

            for (String corner : List.of(P2, P3, P4)) {
                arm.drive(corner);
            }
            assertThat(arm.cycle(1).code())
                    .isEqualTo(HypothesisFormationServedCycle.CODE_PREPARED);
            for (int round = 0; round < 12 && !arm.observed().containsAll(List.of(P6, P7)); round++) {
                for (String corner : List.of(P6, P7)) {
                    if (!arm.observed().contains(corner)) {
                        arm.drive(corner);
                    }
                }
            }
            HypothesisFormationServedCycle.Outcome required = arm.cycle(2);
            assertThat(required.code())
                    .as("a confirmation is required: %s", required.reason())
                    .isEqualTo(HypothesisFormationServedCycle.CODE_CONFIRMATION_REQUIRED);

            // The budget the owner still has is spent by attempts that produced NO evidence at the
            // committed corner: the durable record carries them, the corner is still unobserved, and
            // the commitment is still outstanding. This is the case a reader that counted only the
            // observations at the committed assignment would let spend without limit.
            WorldAdaptationEvent commitment = HypothesisConfirmation.durable(arm.store(), WORKSPACE,
                    model);
            assertThat(commitment).as("the confirmation commitment is durable").isNotNull();
            String committed = required.confirmationAssignment();
            int remaining = HypothesisConfirmation.budgetRemaining(arm.store(), arm.knowledge(), WORKSPACE, 6);
            assertThat(remaining).as("the budget the owner still has").isPositive();
            for (int index = 0; index < remaining; index++) {
                arm.store().recordProbeExecution(new ActiveDiscovery.Execution(
                        "exe-contract-spent-" + index,
                        arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                        "ep-contract-spent-" + index, WORKSPACE,
                        io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID,
                        "exp-contract", P2, ActiveDiscovery.Execution.NOT_EXECUTED, null, null,
                        null, null, List.of(), "NONE", 0, "aut-contract", "sig-contract", NOW));
            }
            assertThat(HypothesisConfirmation.mayAttempt(arm.store(), arm.knowledge(), WORKSPACE, 6,
                    commitment.sequence()))
                    .as("the attempts this confirmation spent have consumed what the budget allows")
                    .isFalse();
            assertThat(arm.observed())
                    .as("the committed corner is still unobserved")
                    .doesNotContain(committed);

            HypothesisFormationServedLifecycle.Report report = arm.boot();
            assertThat(report.acquisitionRequests())
                    .as("the lifecycle spent NO served request once the budget was spent: %s",
                            report.acquisitionLog())
                    .isZero();
            assertThat(report.cycleCode())
                    .as("startup reports exhausted budget for the outstanding confirmation")
                    .isEqualTo(HypothesisFormationServedCycle.CODE_CONFIRMATION_BUDGET_EXHAUSTED);
            assertThat(arm.observed())
                    .as("the committed corner was never probed")
                    .doesNotContain(committed);

            int executions = arm.store().probeExecutions(WORKSPACE).size();
            assertThat(arm.service.observe(committed).status())
                    .as("an ordinary served request cannot bypass the exhausted budget")
                    .isEqualTo(CognitiveOutcome.Status.REFUSED);
            assertThat(arm.store().probeExecutions(WORKSPACE)).hasSize(executions);
            assertThat(arm.observed()).doesNotContain(committed);
        } finally {
            System.clearProperty(HypothesisFormationServedLifecycle.MODEL_PROPERTY);
            System.clearProperty(HypothesisFormationGrammarDeclaration.PROPERTY);
            System.clearProperty(HypothesisFormationServedPrior.PROPERTY);
            System.clearProperty(HypothesisFormationServedScope.PROPERTY);
        }
    }

    @Test
    @DisplayName("RETAINED RECORDS: a ledger row written BEFORE the occurrence identity was "
            + "persisted carries the instrument's own act identifier — the reader derives it from "
            + "the occurrence's own episode and case and binds THAT act, instead of failing closed "
            + "on a record that really is resolvable")
    void aRetainedRowIsBoundThroughItsProbeExecution() {
        Arm arm = arm("hf-contract-retained");
        for (String corner : List.of(P2, P3, P4)) {
            arm.drive(corner);
        }
        WorldModelRevision predecessor =
                arm.store().activeWorldModelRevision(WORKSPACE, arm.modelId);
        assertThat(predecessor).as("a version is in force").isNotNull();

        // The commitment is written FIRST, so the acts that follow it postdate it.
        String retainedModel = "hf-model.retained";
        List<RuleHypothesis> candidates = HfFixture.family(EXCLUDED).candidates();
        List<String> committed = List.of(P6, P7);
        arm.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                "wa-" + retainedModel + "-hfcm-retained", WORKSPACE, retainedModel,
                arm.store().nextSequence(ActiveDiscovery.SEQUENCE), predecessor.environmentId(),
                predecessor.epoch(), "", "", "", HypothesisFormationChain.KIND_COMMITMENT, "", "",
                "", "", "", predecessor.version(),
                HypothesisValidationRequirement.payload(
                        candidates.stream().map(RuleHypothesis::id).toList(), candidates, committed),
                "a retained commitment", "a test", "a test", NOW));

        for (String corner : committed) {
            arm.drive(corner);
        }

        // The historical adaptation writer stored the instrument ID from the execution.
        // No adaptation row for this model directly names the occurrence.
        for (String corner : committed) {
            io.matrix.knowledge.ObservationOccurrence occurrence = arm.occurrenceAt(corner);
            assertThat(occurrence).as("an occurrence exists at " + corner).isNotNull();
            ActiveDiscovery.Execution execution = arm.store().probeExecutions(WORKSPACE).stream()
                    .filter(row -> occurrence.episodeId().equals(row.episodeId()))
                    .findFirst().orElseThrow();
            assertThat(execution.observationId()).isNotBlank();
            arm.store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                    "wa-" + retainedModel + "-obs-retained-" + corner,
                    WORKSPACE, retainedModel,
                    arm.store().nextSequence(ActiveDiscovery.SEQUENCE),
                    predecessor.environmentId(), predecessor.epoch(), "", "", "",
                    WorldAdaptationEvent.KIND_OBSERVATION, corner, "",
                    execution.observedLamp().toString(), execution.observationId(),
                    occurrence.caseId(), predecessor.version(), "ELIGIBLE",
                    "a retained act row", "a test", "a test", NOW));
        }

        HypothesisValidationRequirement.Reading reading = HypothesisValidationRequirement.verify(
                arm.store(), arm.knowledge(), WORKSPACE, retainedModel, predecessor,
                survivorsOf(arm, candidates, committed), Set.of("alpha", "beta", "gamma"));
        assertThat(reading.satisfied())
                .as("the retained rows are bound to their own acts: %s", reading.reason())
                .isTrue();
        assertThat(reading.code()).isEqualTo(HypothesisValidationRequirement.CODE_SATISFIED);
    }

    // ══ the arm ═══════════════════════════════════════════════════════════════


    private static DeclaredGrammar grammar() {
        return new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3, "g-");
    }

    /**
     * The candidates the DURABLE validation evidence at the committed assignments leaves.
     *
     * <p>The promoted set is what the separate validation data supports, exactly as the chain's
     * own validation computes it: the observations are read back from the record and no truth is
     * taken from the instrument.</p>
     */
    private static List<RuleHypothesis> survivorsOf(Arm arm, List<RuleHypothesis> candidates,
                                                    List<String> assignments) {
        List<io.matrix.cognitive.microworld.Observation> validation = new ArrayList<>();
        for (io.matrix.cognitive.microworld.Observation observation
                : MicroWorldCodec.readCases(arm.knowledge(), WORKSPACE,
                        Set.of("alpha", "beta", "gamma"))) {
            if (assignments.contains(observation.input().key())) {
                validation.add(observation);
            }
        }
        return new HypothesisSpace(List.of("alpha", "beta", "gamma"), candidates)
                .consistentWith(validation);
    }

    private String payloadFor(Arm arm, List<String> assignments) {
        List<RuleHypothesis> candidates = HfFixture.family(EXCLUDED).candidates();
        return HypothesisValidationRequirement.payload(
                candidates.stream().map(RuleHypothesis::id).toList(), candidates, assignments);
    }

    private Arm arm(String name) {
        Arm arm = new Arm(directory.resolve(name + ".sqlite"));
        arms.add(arm);
        return arm;
    }

    /** One arm over a durable database, with the frozen EXCLUDED family as its prior. */
    private final class Arm implements AutoCloseable {

        private final Path database;
        private final String modelId = "hf-model." + EXCLUDED;
        private final HfFixture.World2 runtime;
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        Arm(Path database) {
            this.database = database;
            this.runtime = new HfFixture.World2(world);
            build();
        }

        private void build() {
            HypothesisSpace space = HfFixture.family(EXCLUDED);
            String assumptions = "the family " + EXCLUDED + " is the learner's PRIOR";
            String scope = "the domain of the world " + world.worldId();
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(), () -> NOW);
            service.workbench(workbench);
            service.environment(runtime);
            service.monotonicClock(() -> 0L);
            service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED));
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, EXCLUDED, "v1", space,
                    assumptions, scope, RESERVED, false,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(world.ruleFirst()),
                    HfIndependentWitness.PRIMARY_CHANNEL_DOMAIN_ID,
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        void drive(String assignment) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            if (response.getStatus() != 200) {
                throw new IllegalStateException("the served route refused " + assignment + ": "
                        + response.getEntity());
            }
        }

        /** A durable construction-and-commitment row, as the chain writes it. */
        void commitment(String episode, String state, String environmentId, String epoch,
                        String version) {
            WorldModelRevision active = store().activeWorldModelRevision(WORKSPACE, modelId);
            store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                    "wa-" + modelId + "-hfcm-" + episode, WORKSPACE, modelId,
                    store().nextSequence(ActiveDiscovery.SEQUENCE),
                    environmentId != null ? environmentId
                            : (active == null ? "" : active.environmentId()),
                    epoch != null ? epoch : (active == null ? "" : active.epoch()),
                    "", "", "", HypothesisFormationChain.KIND_COMMITMENT, "", "", "", "", "",
                    version != null ? version : (active == null ? "" : active.version()),
                    state, "a commitment written by this test", "a test", "a test", NOW));
        }

        /** A durable CONFIRMATION commitment, and the durable position it was written at. */
        long confirmationCommitment(String episode, String assignment) {
            long sequence = store().nextSequence(ActiveDiscovery.SEQUENCE);
            WorldModelRevision active = store().activeWorldModelRevision(WORKSPACE, modelId);
            store().recordWorldAdaptationEvent(new WorldAdaptationEvent(
                    "wa-" + modelId + "-hfcf-" + episode, WORKSPACE, modelId, sequence,
                    active == null ? "" : active.environmentId(),
                    active == null ? "" : active.epoch(),
                    "", "", "", HypothesisConfirmation.KIND, assignment, "", "", "", "",
                    active == null ? "" : active.version(),
                    HypothesisConfirmation.payload(assignment, HfFixture.family(EXCLUDED)
                            .candidates()),
                    "a confirmation commitment written by this test", "a test", "a test", NOW));
            return sequence;
        }

        CognitiveStore store() {
            return service.store();
        }

        KnowledgeStore knowledge() {
            return workbench.storeForValidation();
        }

        /** The occurrence the durable record holds at one assignment, or null. */
        io.matrix.knowledge.ObservationOccurrence occurrenceAt(String assignmentKey) {
            for (io.matrix.knowledge.ObservationOccurrence occurrence
                    : knowledge().occurrences(WORKSPACE)) {
                for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                    if (recorded.id().equals(occurrence.caseId())
                            && MicroWorldCodec.parseAssignment(recorded.conditions(),
                                    Set.of("alpha", "beta", "gamma")).key()
                                    .equals(assignmentKey)) {
                        return occurrence;
                    }
                }
            }
            return null;
        }

        @Override
        public void close() {
            if (service != null) {
                service.shutdown();
                service = null;
            }
            if (workbench != null) {
                workbench.close();
                workbench = null;
            }
        }
    }

    /** An arm driven entirely by the PACKAGED LIFECYCLE, over a synthetic world. */
    private final class LifecycleArm implements AutoCloseable {

        private final Path database;
        private final String modelId = "hf-model.contract";
        private final java.util.Map<String, Boolean> truth = new java.util.LinkedHashMap<>();
        private KnowledgeWorkbench workbench;
        private CognitiveService service;
        private CognitiveResource resource;

        LifecycleArm(Path database) {
            this.database = database;
            for (String key : List.of(P1, P2, P3, P4, P5, P6, P7, P8)) {
                truth.put(key, Boolean.FALSE);
            }
            workbench = KnowledgeWorkbench.at(database.toString());
            service = new CognitiveService(() -> "token-" + tokens.incrementAndGet(), () -> NOW);
            service.workbench(workbench);
            service.environment(new TruthWorld(truth));
            service.monotonicClock(() -> 0L);
            service.probeIssuer(new BindingIssuer(
                    io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID));
            service.occurrenceWitness(new HfIndependentWitness(truth), "primary-channel",
                    Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));
            resource = new CognitiveResource();
            resource.service = service;
        }

        HypothesisFormationServedLifecycle.Report boot() {
            return HypothesisFormationServedLifecycle.boot(service, workbench);
        }

        HypothesisFormationServedCycle.Outcome cycle(int step) {
            return HypothesisFormationServedCycle.run(store(), knowledge(), WORKSPACE, modelId,
                    "ep-contract-" + step + "-" + store().nextSequence(ActiveDiscovery.SEQUENCE),
                    NOW);
        }

        void drive(String assignment) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            if (response.getStatus() != 200) {
                throw new IllegalStateException("the served route refused " + assignment + ": "
                        + response.getEntity());
            }
        }

        java.util.Set<String> observed() {
            java.util.Set<String> out = new java.util.LinkedHashSet<>();
            for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                out.add(MicroWorldCodec.parseAssignment(recorded.conditions(),
                        Set.of("alpha", "beta", "gamma")).key());
            }
            return out;
        }

        CognitiveStore store() {
            return service.store();
        }

        /** The occurrence the durable record holds at one assignment, or null. */
        io.matrix.knowledge.ObservationOccurrence occurrenceAt(String assignmentKey) {
            for (io.matrix.knowledge.ObservationOccurrence occurrence
                    : knowledge().occurrences(WORKSPACE)) {
                for (io.matrix.knowledge.Case recorded : knowledge().cases(WORKSPACE)) {
                    if (recorded.id().equals(occurrence.caseId())
                            && MicroWorldCodec.parseAssignment(recorded.conditions(),
                                    Set.of("alpha", "beta", "gamma")).key().equals(assignmentKey)) {
                        return occurrence;
                    }
                }
            }
            return null;
        }

        KnowledgeStore knowledge() {
            return workbench.storeForValidation();
        }

        @Override
        public void close() {
            if (service != null) {
                service.shutdown();
                service = null;
            }
            if (workbench != null) {
                workbench.close();
                workbench = null;
            }
        }
    }

    /** A world whose truth table this test holds; it is an instrument and nothing else. */
    private static final class TruthWorld
            implements io.matrix.cognitive.microworld.MicroWorldEnvironment {

        private final java.util.Map<String, Boolean> truth;
        private int probes;

        TruthWorld(java.util.Map<String, Boolean> truth) {
            this.truth = truth;
        }

        @Override
        public io.matrix.cognitive.microworld.Observation probe(WorldInput input) {
            probes++;
            Boolean value = truth.get(input.key());
            if (value == null) {
                throw new IllegalStateException("the test world does not know " + input.key());
            }
            return new io.matrix.cognitive.microworld.Observation("obs-world-" + probes, input,
                    value, false, "1970-01-01T00:00:00Z");
        }

        @Override
        public java.util.Set<String> variables() {
            return new java.util.LinkedHashSet<>(List.of("alpha", "beta", "gamma"));
        }

        @Override
        public String outcomeVariable() {
            return "beacon";
        }

        @Override
        public String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    /** An issuer that binds the chosen environment, so that every probe is authorised. */
    private static final class BindingIssuer implements ActiveDiscovery.Issuer {

        private final String environmentId;

        BindingIssuer(String environmentId) {
            this.environmentId = environmentId;
        }

        @Override
        public Action issue(CognitiveStore store, String episodeId, String now,
                io.matrix.cognitive.microworld.Experiment experiment, WorldInput assignment,
                long stateRevision) {
            String taskId = "tsk-probe-" + episodeId;
            String actionId = "act-probe-" + episodeId;
            store.recordTask(new CognitiveTask(taskId, WORKSPACE, "hypothesis-formation",
                    "the grant covers one probe of the micro-world", "a goal", "a benefit",
                    "a cost", "a completion", "a stop", List.of(PROBE), 250L,
                    CognitiveTask.STATUS_OPEN, now, null));
            store.recordProbeAuthority(new ActiveDiscovery.Authority(taskId, WORKSPACE,
                    environmentId, experiment.id(), assignment.key(), stateRevision, actionId,
                    PROBE, now));
            java.util.Map<String, Object> parameters = new java.util.LinkedHashMap<>();
            parameters.put(ActiveDiscovery.PARAMETER_EXPERIMENT, experiment.id());
            parameters.put(ActiveDiscovery.PARAMETER_ASSIGNMENT, assignment.key());
            parameters.put(ActiveDiscovery.PARAMETER_STATE_REVISION, Long.toString(stateRevision));
            return new Action(actionId, Action.KIND_PROBE, environmentId, parameters, null, null,
                    250L, null).authorisedBy(taskId, PROBE);
        }
    }
}
