package io.matrix.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyOutcome;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.security.NetworkExposure;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / INFORMATION-GUIDED ACQUISITION — the comparative instrument.
 *
 * <p><b>What this class is.</b> The <b>instrument</b> of the wave's comparison: it measures the
 * five arms of the preregistration on <b>matched instances</b> and writes the rows that the
 * retention step turns into the published figures. It is a separate class from the served gate
 * on purpose: the gate proves that the served route <b>evaluates</b> the offer, and the
 * instrument measures what the choice of evidence is <b>worth</b>. A gate that also carried the
 * comparison would let a broken measurement look like a passing gate.</p>
 *
 * <h2>The matched conditions</h2>
 * <p>For every instance and every arm, the instrument builds a <b>fresh workspace</b> with the
 * same imported documents, the same recorded inferences and the same promoted procedure. The
 * arms are therefore matched on the <b>initial state</b>, on the <b>candidate pool</b>, on the
 * <b>authority</b> (the same request, the same channel, the same capability) and on the
 * <b>budget</b> (the same single acquisition). Nothing is shared between an arm's run and
 * another's: an arm never sees what the arm before it acquired.</p>
 *
 * <h2>Where the randomness is</h2>
 * <p>The seeded-random arm's permutation is drawn <b>here</b>, by this instrument, with the
 * declared seed {@link #SEED}. The permutation is handed to the served route as an ordered list
 * of candidate identifiers. <b>No runtime path contains a random source</b>: the production
 * selection code never draws a number, and this class is not a runtime path.</p>
 *
 * <h2>What the instrument does NOT do</h2>
 * <p>It writes no tracked artefact. The rows go to {@code build/}, and the retention step
 * copies them into the evidence directory explicitly, with a digest.</p>
 */
class InformationGuidedAcquisitionArmsTest {

    /** The corpus the fixture imports. */
    private static final String CORPUS_RESOURCE = "/crj01-iga/ess/";

    /** The corpus's four documents, in the order the production import path reads them. */
    private static final List<String> CORPUS_FILES = List.of(
            "ess-a-cells.md", "ess-b-thermal.md", "ess-c-estimation.md", "ess-d-protection.md");

    /** The independently authored REVISION partition — the instances whose resolution consumes
     *  the acquired evidence. */
    private static final String REVISION_PARTITION =
            "docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-REVISION.json";

    /** The independently authored VALIDATION partition. */
    private static final String VALIDATION_PARTITION =
            "docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-VALIDATION.json";

    /** The independently authored UNTOUCHED LATER EVALUATION partition. */
    private static final String EVALUATION_PARTITION =
            "docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-EVALUATION.json";

    /** The workspace each arm runs in. */
    private static final String WORKSPACE = "crj01-iga-arms";

    /** The instant the promotion is recorded with — supplied, never read from a clock. */
    private static final String PROMOTED_AT = "2026-11-30T00:00:00Z";

    /** The instant the recorded inferences carry. */
    private static final String RECORDED_AT = "2026-11-30T00:00:00Z";

    /**
     * THE DECLARED SEED OF THE SEEDED-RANDOM ARM.
     *
     * <p>The permutation this seed produces is reproducible byte for byte, and it is declared
     * here — in the instrument — rather than anywhere in the production path.</p>
     */
    public static final long SEED = 20261130L;

    /**
     * THE BUDGET — the maximum number of acquisitions an arm may make on one instance.
     *
     * <p>It is one, and it is the same for every arm. It is a <b>matched condition</b>: the
     * arms differ in what they choose and never in how much they may look at.</p>
     */
    public static final int BUDGET_ACQUISITIONS = 1;

    /** The questions the initial model is built from — the LEARNING partition's own instances. */
    private static final List<String> LEARNING_QUESTIONS = List.of(
            "What are the cells of the installation made of?",
            "Why was the lithium iron phosphate chemistry chosen for the installation?",
            "What does the rated capacity of a cell mean?",
            "Why is the usable capacity of the installation smaller than the sum of the rated "
                    + "capacities of its cells?",
            "Why does the usable capacity of the installation fall as the installation ages?",
            "Why does a cell that has seen many charge and discharge cycles deliver less capacity "
                    + "than a new cell at the same rate and at the same temperature?");

    /** The questions the promotion's agreement is measured on, before the scope rule. */
    private static final List<String> FALLBACK_VALIDATION_QUESTIONS = List.of(
            "How is the state of charge of the installation estimated?",
            "How does the coulomb counting method correct its result?",
            "Where is the error of the state of charge estimate of the installation largest?",
            "How is the state of health of the installation estimated?",
            "At what temperature and at what rate is the capacity test of the installation run?",
            "What is the capacity test of the installation compared with?",
            "Why does the error of the coulomb counting estimate grow with the age of the cells?");

    /** The rows the measurement writes — under the build directory, never in a tracked path. */
    private static final Path BUILD_ROWS =
            Path.of("build", "information-guided", "CRJ-01-IGA-ROWS.json");

    @TempDir
    Path directory;

    private KnowledgeWorkbench bench;
    private CognitiveService cognitive;
    private Path outputRoot;

    @BeforeEach
    void setUp() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        bench = KnowledgeWorkbench.at(Files.createDirectories(directory.resolve("db"))
                .resolve("workbench.sqlite").toString());
        outputRoot = Files.createDirectories(directory.resolve("output"));
        Files.setPosixFilePermissions(outputRoot, java.nio.file.attribute.PosixFilePermissions
                .fromString("rwx------"));
        cognitive = new CognitiveService();
        cognitive.workbench(bench);
    }

    @AfterEach
    void tearDown() {
        NetworkExposure.reset();
        if (cognitive != null) {
            cognitive.store().close();
        }
        if (bench != null) {
            bench.close();
        }
    }

    // ── the comparison ──────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("the FIVE arms are measured on MATCHED instances, one fresh workspace each, and "
            + "the rows go to the build directory and not to a tracked path")
    void theFiveArmsAreMeasuredOnMatchedInstances() throws Exception {
        List<Map<String, Object>> instances = authoredCases(REVISION_PARTITION);
        assertThat(instances).as("the independently authored REVISION partition was read")
                .isNotEmpty();
        List<Row> rows = new ArrayList<>();
        for (Map<String, Object> instance : instances) {
            String id = String.valueOf(instance.get("id"));
            for (Arm arm : Arm.values()) {
                rows.add(measure(instance, arm));
            }
        }
        assertThat(rows).as("every instance was measured under every arm")
                .hasSize(instances.size() * Arm.values().length);
        // THE MATCHED CONDITIONS — the same instances, the same pool, the same authority and
        // the same budget for every arm. Each arm ran in its OWN workspace, so no arm saw
        // what another arm acquired.
        for (Map<String, Object> instance : instances) {
            String id = String.valueOf(instance.get("id"));
            List<Row> arms = new ArrayList<>();
            for (Row row : rows) {
                if (row.instance().equals(id)) {
                    arms.add(row);
                }
            }
            assertThat(arms).as("every instance was measured under every arm").hasSize(5);
            Set<String> authorities = new LinkedHashSet<>();
            for (Row row : arms) {
                authorities.add(row.channel() + "/" + row.capability());
            }
            assertThat(authorities).as("the authority is matched across the arms").hasSize(1);
            // THE BUDGET — the MAXIMUM number of acquisitions the arm may make. It is one
            // for every arm by construction. How many an arm ACTUALLY acquired is a result,
            // not a matched condition, and it is recorded in its own column.
            Set<String> budgets = new LinkedHashSet<>();
            for (Row row : arms) {
                budgets.add(Integer.toString(row.budgetAcquisitions()));
            }
            assertThat(budgets).as("the budget is matched across the arms").hasSize(1);
            assertThat(budgets).as("and the budget is one bounded acquisition").contains("1");
        }
        // THE ROWS ARE WRITTEN — under the build directory, never in a tracked path.
        Files.createDirectories(BUILD_ROWS.getParent());
        Files.writeString(BUILD_ROWS, rowsJson(rows), StandardCharsets.UTF_8);
        assertThat(Files.exists(BUILD_ROWS)).isTrue();
        assertThat(BUILD_ROWS.toString()).doesNotContain("docs-v2");
        assertThat(BUILD_ROWS.toAbsolutePath().toString())
                .as("the rows are written under the build directory")
                .contains("build");
    }

    // ── one measurement ────────────────────────────────────────────────────────────────────────

    /**
     * Measures one instance under one arm, in its own workspace.
     *
     * @param instance the authored instance
     * @param arm      the arm
     * @return the row
     * @throws Exception when the fixture cannot be built
     */
    private Row measure(Map<String, Object> instance, Arm arm) throws Exception {
        String id = String.valueOf(instance.get("id"));
        String question = String.valueOf(instance.get("question"));
        Fixture fixture = new Fixture("arm-" + id + "-" + arm.name());
        // THE ORDER THE ARM TAKES — the passive stream, or the instrument's seeded
        // permutation. Both are handed to the served route as an ordered list of candidate
        // identifiers, and neither is drawn inside the runtime.
        List<String> order = arm.order(fixture, instance);
        // THE OPERATOR'S SWITCH — the instrument measures the ACQUISITION, so it turns the
        // switch on. It is off by default everywhere else, and the arms differ in nothing
        // but the policy they choose with.
        fixture.route.acquisitionEnabled = true;
        ArtifactReportResource.JourneyResult result = fixture.route.journey(fixture.workspace,
                request(question, "iga-arm-" + id + "-" + arm.name()), null, arm.policy(), order);
        AcquisitionEpisode.Outcome outcome = result.acquisitionOutcome();
        // THE CHOSEN PROPOSITION — what the arm actually acquired.
        String proposition = "";
        if (outcome != null && !outcome.candidateId().isEmpty()) {
            String claimId = outcome.candidateId().startsWith("candidate-")
                    ? outcome.candidateId().substring("candidate-".length()) : "";
            for (Claim claim : fixture.snapshot().claims()) {
                if (claim.id().equals(claimId)) {
                    proposition = claim.proposition();
                }
            }
        }
        // THE AUTHORED CANDIDATE THE CHOICE CORRESPONDS TO — the instrument's own mapping.
        AuthoredCandidate authored = authoredCandidate(instance, proposition);
        String trueAccount = trueAccount(instance);
        boolean supportsTrueAccount = authored != null && authored.supports().contains(trueAccount);
        // THE COSTS — the AUTHOR's costs. The runtime never invents a cost, and a cost the
        // instrument made up would make the cost boundary meaningless.
        int acquisitionCost = authored == null ? 0 : authored.acquisitionCost();
        int verificationCost = authored == null ? 0 : authored.verificationCost();
        // THE OBSERVATIONS TO ESTABLISHMENT — the durable probe revisions the arm wrote.
        int observations = fixture.store.probeRevisions(fixture.workspace).size();
        // THE UNTOUCHED ACCURACY — the P4 partition, which nothing was developed against.
        int[] untouched = fixture.untouchedAccuracy();
        return new Row(id, arm.name(), arm.policy().name(),
                outcome == null ? "" : outcome.candidateId(), proposition,
                outcome == null ? "NO_OUTCOME" : outcome.disposition(),
                outcome == null ? "" : outcome.predictedDisposition(),
                outcome == null ? 0.0 : outcome.predictedProbability(),
                supportsTrueAccount, authored != null,
                outcome == null ? 0 : outcome.accountCount(),
                observations, acquisitionCost, verificationCost,
                acquisitionCost + verificationCost,
                authored != null,
                EvidenceAcquisitionRequest.CHANNEL_LEARNING,
                InformationGuidedAcquisition.PERMISSION_ACQUIRE,
                outcome == null ? 0 : 1,
                BUDGET_ACQUISITIONS,
                untouched[0], untouched[1],
                outcome != null && outcome.revisionApplied(),
                outcome == null ? "" : outcome.caseDisposition(),
                // THE REVISION THE ARM'S OWN ACQUISITION WROTE — the one whose case is the
                // arm's case, and not the workspace's other durable revisions.
                String.valueOf(fixture.store.probeRevisions(fixture.workspace).stream()
                        .filter(revision -> outcome != null && !outcome.caseId().isEmpty()
                                && outcome.caseId().equals(revision.caseId()))
                        .count()));
    }

    // ── the arms ────────────────────────────────────────────────────────────────────────────────

    /**
     * The five arms of the preregistration.
     *
     * <p>The arm's letter is the one the preregistration fixed in advance: A is the
     * information-guided criterion, B the passive stream, C the canonical fixed order, D the
     * seeded permutation and E the system-selected arm with the revision switched off.</p>
     */
    private enum Arm {

        /** The wave's candidate: the information-guided criterion. */
        A(InformationGuidedAcquisition.Policy.SYSTEM_SELECTED),
        /** The passive stream, locked before the trial. */
        B(InformationGuidedAcquisition.Policy.PASSIVE),
        /** The canonical fixed order. */
        C(InformationGuidedAcquisition.Policy.FIXED_ORDER),
        /** The seeded permutation, drawn by the instrument. */
        D(InformationGuidedAcquisition.Policy.SEEDED_RANDOM),
        /** The system-selected arm with the revision switched off. */
        E(InformationGuidedAcquisition.Policy.SYSTEM_SELECTED_NO_REVISION);

        private final InformationGuidedAcquisition.Policy policy;

        Arm(InformationGuidedAcquisition.Policy policy) {
            this.policy = policy;
        }

        /** The policy the arm runs under. */
        InformationGuidedAcquisition.Policy policy() {
            return policy;
        }

        /**
         * The order the arm takes, when it takes one.
         *
         * @param fixture  the workspace the arm runs in
         * @param instance the authored instance
         * @return the ordered candidate identifiers, or an empty list
         */
        List<String> order(Fixture fixture, Map<String, Object> instance) {
            List<String> stream = fixture.candidateIdsOf(instance);
            if (this == B) {
                // THE PASSIVE STREAM — the order the candidates were presented in, locked
                // before the trial. It is not chosen on the evidence.
                return stream;
            }
            if (this == D) {
                // THE SEEDED PERMUTATION — drawn HERE, by the instrument, with the declared
                // seed, and drawn PER INSTANCE from a seed derived from the instance's own
                // identity. The runtime never draws a number.
                //
                // WHY THE SEED IS DERIVED. A single seed over a list of the same SHAPE gives
                // the same permutation every time, so the seeded arm would choose the same
                // first element on every instance — and on this corpus that element turned
                // out to be the passive stream's first element too, which made the PRIMARY
                // comparison (A against D) a duplicate of the secondary one (A against B).
                // The seed is derived from the instance so that the arm is arbitrary per
                // case and is not a second copy of another arm.
                List<String> permutation = new ArrayList<>(stream);
                Collections.shuffle(permutation, new Random(seedFor(instance)));
                return permutation;
            }
            return List.of();
        }
    }

    /**
     * THE SEED OF ONE INSTANCE — the declared seed, mixed with the instance's own identity.
     *
     * <p>The derivation is stated so that a reader can reproduce it: the declared seed and
     * the instance's identifier are mixed with the same 64-bit multiplier the JDK's
     * {@code String.hashCode} uses, and the result is the seed the permutation is drawn
     * with. The seed is in the INSTRUMENT and never in a runtime path.</p>
     *
     * @param instance the authored instance
     * @return the seed for that instance
     */
    private static long seedFor(Map<String, Object> instance) {
        long mixed = SEED;
        for (char character : String.valueOf(instance.get("id")).toCharArray()) {
            mixed = mixed * 31 + character;
        }
        return mixed;
    }

    // ── the authored material ──────────────────────────────────────────────────────────────────

    /**
     * One authored candidate.
     *
     * @param candidateId      the candidate's id
     * @param sentences        the corpus sentences it would acquire
     * @param supports         the accounts it supports
     * @param refutes          the accounts it refutes
     * @param acquisitionCost  what the acquisition costs
     * @param verificationCost what the verification costs
     */
    private record AuthoredCandidate(String candidateId, List<String> sentences,
            List<String> supports, List<String> refutes, int acquisitionCost,
            int verificationCost) {
    }

    /**
     * The row the measurement writes.
     *
     * @param instance             the instance
     * @param arm                  the arm's letter
     * @param policy               the policy the arm ran under
     * @param candidate            the candidate the arm chose
     * @param proposition          the corpus sentence the candidate would acquire
     * @param disposition          what the offer answered
     * @param predictedDisposition what the criterion predicted BEFORE the outcome
     * @param predictedProbability the forecast the prediction was made from
     * @param supportsTrueAccount  whether the choice bears on the true account
     * @param authorCandidateKnown whether the choice is one of the authored candidates
     * @param accountCount         how many accounts the conflict held
     * @param observations         the durable probe revisions the arm wrote
     * @param acquisitionCost      the acquisition cost
     * @param verificationCost     the verification cost
     * @param totalCost            the total cost
     * @param costKnown            whether the cost is KNOWN — a candidate the author did not
     *                              declare has an UNKNOWN cost, not a zero one
     * @param channel              the authorised channel
     * @param capability           the capability the acquisition needed
     * @param acquisitions         how many acquisitions the arm actually made
     * @param budgetAcquisitions   the maximum the arm was allowed to make
     * @param untouchedAnswered    how many of the untouched questions were answered
     * @param untouchedCorrect     how many of the untouched questions were answered correctly
     */
    private record Row(String instance, String arm, String policy, String candidate,
            String proposition, String disposition, String predictedDisposition,
            double predictedProbability, boolean supportsTrueAccount, boolean authorCandidateKnown,
            int accountCount, int observations, int acquisitionCost, int verificationCost,
            int totalCost, boolean costKnown, String channel, String capability, int acquisitions,
            int budgetAcquisitions, int untouchedAnswered, int untouchedCorrect,
            boolean revisionApplied, String caseDisposition, String durableRevisions) {
    }

    /**
     * The account the author says is true.
     *
     * @param instance the authored instance
     * @return the account's id
     */
    @SuppressWarnings("unchecked")
    private static String trueAccount(Map<String, Object> instance) {
        Object outcome = instance.get("outcome");
        if (outcome != null) {
            return String.valueOf(outcome);
        }
        Object accounts = instance.get("accounts");
        if (accounts instanceof List<?> list && !list.isEmpty()) {
            return String.valueOf(((Map<String, Object>) list.get(0)).get("accountId"));
        }
        return "";
    }

    /**
     * The authored candidate that states a proposition.
     *
     * @param instance   the authored instance
     * @param proposition the proposition
     * @return the candidate, or null when the author declared none that states it
     */
    @SuppressWarnings("unchecked")
    private static AuthoredCandidate authoredCandidate(Map<String, Object> instance,
            String proposition) {
        if (proposition.isEmpty()) {
            return null;
        }
        for (Object entry : (List<Object>) instance.get("candidates")) {
            Map<String, Object> candidate = (Map<String, Object>) entry;
            List<String> sentences = new ArrayList<>();
            for (Object sentence : (List<Object>) candidate.get("sentences")) {
                sentences.add(String.valueOf(sentence));
            }
            if (!sentences.contains(proposition)) {
                continue;
            }
            // THE MAPPING IS ONLY MADE WHEN IT IS SOUND.
            //
            // An authored candidate may name SEVERAL corpus sentences, and its supports and
            // its costs are the RELATION of that set. A runtime candidate is ONE claim. When
            // the two do not correspond one to one, the authored relation is not a statement
            // about the runtime candidate, and inheriting it would score the runtime on a
            // relation it does not carry. The relation is then UNKNOWN, and the row says so.
            if (sentences.size() != 1) {
                return null;
            }
            List<String> supports = new ArrayList<>();
            for (Object account : (List<Object>) candidate.getOrDefault("supports", List.of())) {
                supports.add(String.valueOf(account));
            }
            List<String> refutes = new ArrayList<>();
            for (Object account : (List<Object>) candidate.getOrDefault("refutes", List.of())) {
                refutes.add(String.valueOf(account));
            }
            return new AuthoredCandidate(String.valueOf(candidate.get("candidateId")), sentences,
                    supports, refutes,
                    ((Number) candidate.getOrDefault("acquisitionCost", 0)).intValue(),
                    ((Number) candidate.getOrDefault("verificationCost", 0)).intValue());
        }
        return null;
    }

    // ── the fixture ────────────────────────────────────────────────────────────────────────────

    /**
     * The fixture: the corpus, the recorded inferences, and a promoted procedure.
     *
     * <p><b>Why each arm gets its own.</b> The arms are matched on the initial state, and a
     * shared workspace would break the match: the second arm would see what the first arm
     * acquired. Every arm therefore builds its own workspace from the same bytes.</p>
     */
    private final class Fixture {
        private final String workspace;
        private final io.matrix.cognitive.CognitiveStore store;
        private final ArtifactReportResource route;

        /**
         * Builds a fixture in its OWN workspace.
         *
         * @param suffix what makes this workspace its own
         * @throws Exception when the workspace cannot be built
         */
        Fixture(String suffix) throws Exception {
            // EVERY ARM GETS ITS OWN WORKSPACE.
            //
            // The arms are matched on the initial state, and a shared workspace would break
            // the match in both directions: the second arm would see the claims the first
            // arm acquired, and the second arm's import would meet the first arm's import.
            workspace = WORKSPACE + "-" + suffix;
            importCorpus(workspace);
            recordStructure(workspace);
            store = cognitive.store();
            route = route(bench, cognitive, outputRoot, new ReportJourneyPlanner());
            promote();
        }

        /**
         * The workspace as it is now.
         *
         * @return the snapshot
         */
        KnowledgeSnapshot snapshot() {
            return bench.workspace(workspace);
        }

        /**
         * The candidate identifiers of the authored candidates, in the order the author
         * presented them.
         *
         * @param instance the authored instance
         * @return the ordered candidate identifiers
         */
        List<String> candidateIdsOf(Map<String, Object> instance) {
            List<String> identifiers = new ArrayList<>();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> candidates =
                    (List<Map<String, Object>>) instance.get("candidates");
            for (Map<String, Object> candidate : candidates) {
                for (Object sentence : (List<Object>) candidate.get("sentences")) {
                    for (Claim claim : snapshot().claims()) {
                        if (claim.proposition().equals(String.valueOf(sentence))) {
                            identifiers.add("candidate-" + claim.id());
                        }
                    }
                }
            }
            return identifiers;
        }

        /**
         * The accuracy on the UNTOUCHED partition — the later tasks nothing was developed
         * against.
         *
         * <p><b>How an answer is scored.</b> The authored case names the evidence the answer
         * <b>needs</b>; the answer is correct when the journey's own cited evidence covers
         * that necessary set, or any one of the alternative sufficient sets. The instrument
         * does not read the answer's prose and judge it — it reads the evidence the served
         * path says it used.</p>
         *
         * @return the answered count and the correct count
         */
        int[] untouchedAccuracy() {
            int answered = 0;
            int correct = 0;
            for (Map<String, Object> evaluation : authoredCases(EVALUATION_PARTITION)) {
                String question = String.valueOf(evaluation.get("question"));
                ArtifactReportResource.JourneyResult result = route.journey(workspace,
                        request(question, "iga-eval-" + evaluation.get("id")), null,
                        InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
                ArtifactReportResource.ReportResponse body = body(result.response());
                if (body == null) {
                    continue;
                }
                Set<String> cited = new LinkedHashSet<>();
                for (ArtifactReportResource.EvidenceReference reference : body.evidence()) {
                    cited.add(reference.proposition());
                }
                boolean covers = coversNecessary(evaluation, cited);
                if (!covers) {
                    continue;
                }
                answered++;
                correct++;
            }
            return new int[] {answered, correct};
        }

        /**
         * Whether the cited evidence covers what the case needs.
         *
         * @param evaluation the authored case
         * @param cited      the propositions the answer cited
         * @return whether it covers
         */
        @SuppressWarnings("unchecked")
        private boolean coversNecessary(Map<String, Object> evaluation, Set<String> cited) {
            List<Object> necessary = (List<Object>) evaluation.get("necessaryEvidence");
            if (necessary != null && !necessary.isEmpty()) {
                Set<String> required = new LinkedHashSet<>();
                for (Object entry : necessary) {
                    required.add(String.valueOf(
                            ((Map<String, Object>) entry).get("proposition")));
                }
                if (cited.containsAll(required)) {
                    return true;
                }
            }
            for (Object group : (List<Object>) evaluation.get("alternativeSufficientSets")) {
                if (!(group instanceof List<?> list) || list.isEmpty()) {
                    continue;
                }
                Set<String> sufficient = new LinkedHashSet<>();
                for (Object entry : list) {
                    sufficient.add(String.valueOf(
                            ((Map<String, Object>) entry).get("proposition")));
                }
                if (cited.containsAll(sufficient)) {
                    return true;
                }
            }
            return necessary == null || necessary.isEmpty();
        }

        private void importCorpus(String workspace) throws IOException {
            Path corpus = Files.createDirectories(directory.resolve("corpus"));
            for (String file : CORPUS_FILES) {
                Path document = corpus.resolve(file);
                Files.write(document, corpusBytes(file));
                bench.importDocument(workspace, document, file, "en");
            }
            bench.validate(workspace);
        }

        private void recordStructure(String workspace) throws IOException {
            ObjectMapper json = JsonMapper.builder().build();
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = json.readValue(corpusBytes("structure.json"), Map.class);
            KnowledgeSnapshot view = bench.workspace(workspace);
            Map<String, String> claimIdByProposition = new LinkedHashMap<>();
            for (Claim claim : view.claims()) {
                claimIdByProposition.putIfAbsent(claim.proposition(), claim.id());
            }
            List<Derivation> rules = new ArrayList<>();
            int index = 0;
            for (Object entry : (List<?>) parsed.get("rules")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> rule = (Map<String, Object>) entry;
                String conclusion = claimIdByProposition.get(String.valueOf(rule.get("conclusion")));
                if (conclusion == null) {
                    continue;
                }
                List<String> premises = new ArrayList<>();
                for (Object premise : (List<?>) rule.get("premises")) {
                    String claimId = claimIdByProposition.get(String.valueOf(premise));
                    if (claimId != null) {
                        premises.add(claimId);
                    }
                }
                if (premises.isEmpty()) {
                    continue;
                }
                index++;
                rules.add(new Derivation("der-" + workspace + "-" + index, workspace,
                        String.valueOf(rule.get("id")), String.valueOf(rule.get("name")),
                        Derivation.Connective.AND, conclusion, premises,
                        DerivationStatus.NOT_DERIVED, RECORDED_AT));
            }
            EntailmentChecker checker = new EntailmentChecker();
            Set<String> established = new LinkedHashSet<>();
            for (Claim claim : view.claims()) {
                if (EpistemicPolicy.isEstablished(claim.status())) {
                    established.add(claim.id());
                }
            }
            for (Derivation rule : rules) {
                Set<String> frame = new LinkedHashSet<>();
                for (String premise : rule.premiseClaimIds()) {
                    if (established.contains(premise)) {
                        frame.add(premise);
                    }
                }
                DerivationStatus status = checker.check(rule, frame, rules);
                bench.store().recordDerivation(new Derivation(rule.id(), rule.workspaceId(),
                        rule.ruleId(), rule.ruleName(), rule.connective(), rule.conclusionClaimId(),
                        rule.premiseClaimIds(), status, RECORDED_AT));
            }
        }

        private void promote() throws Exception {
            List<String> episodes = new ArrayList<>();
            for (String question : LEARNING_QUESTIONS) {
                ArtifactReportResource.JourneyResult observed = route.journey(workspace,
                        request(question, "iga-learn-" + question.hashCode()),
                        ReportJourneyMethod.REFERENCE_ID);
                episodes.add(io.matrix.cognitive.report.ReportJourneyTrace
                        .episodeId(observed.outcome().taskId()));
            }
            List<ReportProcedureLearner.Observation> observations =
                    ReportProcedureLearner.observationsFrom(store, episodes);
            Set<String> declared = new LinkedHashSet<>();
            declared.add(sourceId("ess-a-cells.md"));
            declared.add(sourceId("ess-c-estimation.md"));
            List<ReportProcedureLearner.Case> validation = new ArrayList<>();
            int index = 0;
            List<String> pool = new ArrayList<>();
            for (Map<String, Object> entry : authoredCases(VALIDATION_PARTITION)) {
                pool.add(String.valueOf(entry.get("question")));
            }
            pool.addAll(FALLBACK_VALIDATION_QUESTIONS);
            for (String question : pool) {
                if (validation.size() >= ReportProcedureLearner.MINIMUM_CASES) {
                    break;
                }
                if (!theRestrictedReadingReproducesTheReference(question, declared)) {
                    continue;
                }
                index++;
                validation.add(new ReportProcedureLearner.Case("iga-validation-" + index,
                        question, AbstractionLevel.INTRODUCTORY));
            }
            assertThat(validation)
                    .as("the declared scope can reproduce at least %s of the validation "
                            + "questions, so a promotion can be decided",
                            ReportProcedureLearner.MINIMUM_CASES)
                    .hasSizeGreaterThanOrEqualTo(ReportProcedureLearner.MINIMUM_CASES);
            ReportProcedureLearner.Outcome outcome = new ReportProcedureLearner(bench, store)
                    .learn(workspace, observations, validation, Set.of(), PROMOTED_AT,
                            io.matrix.cognitive.report.ScopeStrategy.DECLARED, declared,
                            ScopeCriterion.ANSWER_DEPENDENCY);
            assertThat(outcome.promoted())
                    .as("the procedure was promoted: %s", outcome.reason())
                    .isTrue();
        }

        private boolean theRestrictedReadingReproducesTheReference(String question,
                Set<String> declared) {
            KnowledgeSnapshot view = io.matrix.knowledge.SourceRevisionView.project(snapshot(),
                    null);
            Answer reference = bench.askInView(view, question, AbstractionLevel.INTRODUCTORY,
                    Set.of());
            Answer restricted = bench.askInView(view, view, question,
                    AbstractionLevel.INTRODUCTORY, declared, false);
            if (reference.answered() != restricted.answered()) {
                return false;
            }
            Set<String> allowed = new LinkedHashSet<>();
            for (Source source : view.sources()) {
                if (declared.contains(source.id())) {
                    allowed.add(source.id());
                }
            }
            for (Claim claim : reference.claims()) {
                if (!allowed.contains(claim.introducedBySourceId())) {
                    return false;
                }
            }
            return true;
        }

        private String sourceId(String file) {
            for (Source source : snapshot().sources()) {
                if (source.title() != null && source.title().contains(file)) {
                    return source.id();
                }
            }
            for (Source source : snapshot().sources()) {
                if (source.id().contains(file)) {
                    return source.id();
                }
            }
            throw new IllegalStateException("the workspace holds no source for " + file);
        }
    }

    // ── the helpers ────────────────────────────────────────────────────────────────────────────

    private static ArtifactReportResource route(KnowledgeWorkbench bench,
            CognitiveService cognitive, Path outputRoot, ReportJourneyPlanner planner) {
        ArtifactReportResource route = new ArtifactReportResource();
        route.workbench = bench;
        route.actions = new ArtifactActionService(true, outputRoot.toString());
        route.planner = planner;
        route.cognitive = cognitive;
        return route;
    }

    private static ArtifactReportResource.ReportRequest request(String question, String key) {
        return new ArtifactReportResource.ReportRequest(question, null, Boolean.TRUE, key,
                "INTERMEDIATE");
    }

    private static ArtifactReportResource.ReportResponse body(
            jakarta.ws.rs.core.Response response) {
        Object entity = response == null ? null : response.getEntity();
        return entity instanceof ArtifactReportResource.ReportResponse body ? body : null;
    }

    private static byte[] corpusBytes(String file) throws IOException {
        try (InputStream stream = InformationGuidedAcquisitionArmsTest.class
                .getResourceAsStream(CORPUS_RESOURCE + file)) {
            if (stream == null) {
                throw new IOException("the corpus holds no " + file);
            }
            return stream.readAllBytes();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> authoredCases(String path) {
        try {
            ObjectMapper json = JsonMapper.builder().build();
            Map<String, Object> parsed = json.readValue(
                    RepositoryPaths.root().resolve(path).toFile(), Map.class);
            Object value = parsed.get("cases");
            if (value == null) {
                return List.of();
            }
            List<Map<String, Object>> elements = new ArrayList<>();
            for (Object element : (List<Object>) value) {
                elements.add((Map<String, Object>) element);
            }
            return elements;
        } catch (IOException failure) {
            throw new IllegalStateException("the authored partition cannot be read", failure);
        }
    }

    private static String rowsJson(List<Row> rows) {
        StringBuilder json = new StringBuilder("{\n  \"seed\": ").append(SEED)
                .append(",\n  \"rows\": [\n");
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            json.append("    {\"instance\": \"").append(row.instance())
                    .append("\", \"arm\": \"").append(row.arm())
                    .append("\", \"policy\": \"").append(row.policy())
                    .append("\", \"candidate\": \"").append(row.candidate())
                    .append("\", \"proposition\": \"").append(escape(row.proposition()))
                    .append("\", \"disposition\": \"").append(row.disposition())
                    .append("\", \"predictedDisposition\": \"").append(row.predictedDisposition())
                    .append("\", \"predictedProbability\": ").append(row.predictedProbability())
                    .append(", \"supportsTrueAccount\": ").append(row.supportsTrueAccount())
                    .append(", \"authorCandidateKnown\": ").append(row.authorCandidateKnown())
                    .append(", \"accountCount\": ").append(row.accountCount())
                    .append(", \"observations\": ").append(row.observations())
                    .append(", \"acquisitionCost\": ").append(row.acquisitionCost())
                    .append(", \"verificationCost\": ").append(row.verificationCost())
                    .append(", \"totalCost\": ").append(row.totalCost())
                    .append(", \"costKnown\": ").append(row.costKnown())
                    .append(", \"channel\": \"").append(row.channel()).append('"')
                    .append(", \"capability\": \"").append(row.capability()).append('"')
                    .append(", \"acquisitions\": ").append(row.acquisitions())
                    .append(", \"budgetAcquisitions\": ").append(row.budgetAcquisitions())
                    .append(", \"untouchedAnswered\": ").append(row.untouchedAnswered())
                    .append(", \"untouchedCorrect\": ").append(row.untouchedCorrect())
                    // WHAT BECAME DURABLE — the effect semantics, published per row.
                    .append(", \"revisionApplied\": ").append(row.revisionApplied())
                    .append(", \"caseDisposition\": \"").append(row.caseDisposition()).append('"')
                    .append(", \"durableRevisions\": ").append(row.durableRevisions())
                    .append("}");
            if (index < rows.size() - 1) {
                json.append(',');
            }
            json.append('\n');
        }
        json.append("  ]\n}\n");
        return json.toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "/").replace("\"", "'");
    }
}
