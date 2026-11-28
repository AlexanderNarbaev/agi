package io.matrix.crj.answer;

import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.cognitive.report.ScopeStrategy;
import io.matrix.knowledge.AbstractionLevel;
import io.matrix.knowledge.Answer;
import io.matrix.knowledge.Claim;
import io.matrix.knowledge.EpistemicPolicy;
import io.matrix.knowledge.KnowledgeSnapshot;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.PremiseSemantics;
import io.matrix.knowledge.ScopeAssessment;
import io.matrix.knowledge.ScopeCriterion;
import io.matrix.knowledge.Source;
import io.matrix.knowledge.TaskPrerequisites;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / ANSWER-NECESSITY — the paired grid: the incumbent rule, the retrieval ablation and the
 * structured answer-dependency rule, measured on identical inputs against two oracles.
 *
 * <p><b>What this measures.</b> For every case, every condition, every scope, every rule and
 * every oracle: whether the rule <b>admitted</b> the scope, what each oracle says about that
 * scope, and — separately — what the caller would have <b>received</b>. The two are kept apart on
 * purpose: the rule decides whether a competence may serve a task, and the user-observable
 * outcome is a different fact about the same run.</p>
 *
 * <p><b>Why there are two oracles.</b> The first milestone's oracle asked whether the scope
 * <b>holds the source</b> of a necessary sentence and whether the view <b>holds a claim</b>
 * stating it. It did not ask whether that claim is still <b>in force</b>, so a claim the
 * workspace had taken back still counted as carried while its source was still in the scope. The
 * second oracle asks the workspace, not the scope's shape: the claim must be <b>active</b> and
 * the workspace must not record an <b>invalid</b> inference concluding it. Both are computed on
 * every row, and the difference between them is the measurement.</p>
 *
 * <p><b>Why the oracle does not re-check the inferences.</b> The oracle reads the workspace's
 * <b>own record</b>: the claim's standing and the verdict the workspace recorded. The rule
 * re-checks every inference against the claims as they are now. The two are therefore not the
 * same question, and the oracle cannot be satisfied by the rule's own reasoning.</p>
 *
 * <p><b>Why the inputs are identical.</b> The snapshot is captured <b>once</b> and passed to every
 * arm; each arm takes a <b>fresh</b> snapshot of the workspace and is fingerprinted from what it
 * actually read; the history is the snapshot's own source-revision selections. Every row carries
 * the fingerprint of the view it was measured against, and the suite requires the arms of a cell
 * to carry <b>one</b>.</p>
 */
public final class Crj01AnswerGrid {

    /** The scope strategies, in the fixed order the arms run in. */
    public static final List<ScopeStrategy> STRATEGIES = List.of(
            ScopeStrategy.CITATION_DERIVED, ScopeStrategy.DECLARED, ScopeStrategy.EVIDENCE_DERIVED);

    /** The rules, in the fixed order the arms run in. */
    public static final List<ScopeCriterion> CRITERIA = List.of(
            ScopeCriterion.ANCHOR, ScopeCriterion.NECESSARY_PREREQUISITE,
            ScopeCriterion.ANSWER_DEPENDENCY);

    /** The oracle as the previous milestone left it: presence. */
    public static final String ORACLE_PRESENCE = "ORACLE_PRESENCE";

    /** The corrected oracle: active claims and valid derivations, not presence. */
    public static final String ORACLE_ACTIVE_VALID = "ORACLE_ACTIVE_VALID";

    /** The oracles, in the fixed order they are computed in. */
    public static final List<String> ORACLES = List.of(ORACLE_PRESENCE, ORACLE_ACTIVE_VALID);

    /**
     * The candidate scope of one strategy, and the outcome of its validation.
     *
     * @param domain           the domain
     * @param condition        the condition the scope was derived under
     * @param strategy         the strategy
     * @param support          the candidate scope, as source identifiers
     * @param validated        whether the scope survived the held-out validation
     * @param validationReason why it survived, or why it did not
     * @param agreement        the measured agreement with the reference
     * @param validationCases  the held-out cases the validation was decided over
     */
    public record ScopeRow(String domain, String condition, String strategy, List<String> support,
            boolean validated, String validationReason, double agreement, int validationCases) {

        public ScopeRow {
            support = List.copyOf(support == null ? List.of() : support);
        }
    }

    /**
     * One measured row: one case, one condition, one scope, one rule, one oracle.
     *
     * @param domain          the domain
     * @param condition       the condition of the workspace
     * @param strategy        the scope strategy
     * @param criterion       the rule
     * @param caseId          the case
     * @param caseCondition   the condition the case exists for
     * @param inputFingerprint the fingerprint of the view the row was measured against
     * @param scope           the scope, as source identifiers
     * @param admitted        whether the rule admitted the scope
     * @param reason          the reason the rule admitted or refused it
     * @param missingClaimIds the requirements the scope does not carry
     * @param oracleAdequate  whether the oracle says the scope carries the case's evidence
     * @param classification  the confusion-matrix cell: TP, FP, TN or FN
     * @param carriedFiles    the necessary sentences the scope carries
     * @param missingFiles    the necessary sentences the scope does not carry
     * @param served          the path that served the case: the procedure or the reference
     * @param citedClaimIds   the claims the served answer cited
     * @param disposition     the served answer's disposition
     * @param dispositionAllowed whether the disposition is among the allowed ones
     * @param evidenceComplete whether the served answer cited every necessary claim
     * @param goldReachable   whether the workspace's own reading reaches EVERY necessary claim
     * @param unreachablePropositions the necessary propositions the reading does not reach
     * @param inactiveCited   the cited claims the workspace has taken back
     * @param requirements    the rule's requirement ids
     * @param requirementPropositions the rule's requirement propositions
     * @param alternatives    the rule's alternative sufficient sets, by size
     * @param incidentalRequirements the requirements that are the case's incidental evidence
     * @param derived         whether the rule could derive its prerequisites at all
     * @param selectionNanos  the cost of the admission decision, the derivation included
     * @param preparationNanos the cost of the derivation alone
     * @param readNanos       the cost of the reading that served the case
     * @param fallbackNanos   the cost of the fallback, when there was one
     */
    public record Row(String domain, String condition, String strategy, String criterion,
            String oracle, String caseId, String caseCondition, String inputFingerprint,
            List<String> scope, boolean admitted, String reason, List<String> missingClaimIds,
            boolean oracleAdequate, String classification, List<String> carriedFiles,
            List<String> missingFiles, String served, List<String> citedClaimIds, String disposition,
            boolean dispositionAllowed, boolean evidenceComplete, boolean goldReachable,
            List<String> unreachablePropositions, List<String> inactiveCited,
            List<String> requirements, List<String> requirementPropositions, List<Integer> alternatives,
            List<String> incidentalRequirements, boolean derived,
            long selectionNanos, long preparationNanos, long readNanos, long fallbackNanos) {

        public Row {
            scope = List.copyOf(scope == null ? List.of() : scope);
            missingClaimIds = List.copyOf(missingClaimIds == null ? List.of() : missingClaimIds);
            carriedFiles = List.copyOf(carriedFiles == null ? List.of() : carriedFiles);
            missingFiles = List.copyOf(missingFiles == null ? List.of() : missingFiles);
            citedClaimIds = List.copyOf(citedClaimIds == null ? List.of() : citedClaimIds);
            unreachablePropositions = List.copyOf(
                    unreachablePropositions == null ? List.of() : unreachablePropositions);
            inactiveCited = List.copyOf(inactiveCited == null ? List.of() : inactiveCited);
            requirements = List.copyOf(requirements == null ? List.of() : requirements);
            requirementPropositions = List.copyOf(
                    requirementPropositions == null ? List.of() : requirementPropositions);
            alternatives = List.copyOf(alternatives == null ? List.of() : alternatives);
            incidentalRequirements = List.copyOf(
                    incidentalRequirements == null ? List.of() : incidentalRequirements);
        }
    }

    /**
     * The whole grid.
     *
     * @param scopes the candidate scopes and their validations
     * @param rows   the measured rows
     */
    public record Result(List<ScopeRow> scopes, List<Row> rows) {

        public Result {
            scopes = List.copyOf(scopes == null ? List.of() : scopes);
            rows = List.copyOf(rows == null ? List.of() : rows);
        }
    }

    /**
     * The inputs of one grid.
     *
     * @param bench               the workbench the workspace is read through
     * @param learner             the learner that derives and validates the candidate scopes
     * @param workspace           the workspace the grid runs in
     * @param domain              the domain
     * @param condition           the condition the grid runs under
     * @param view                the immutable snapshot every arm reads
     * @param declaredFiles       the files a competence about the domain declares it is about
     * @param sourceIdByFile      the production source id of every corpus file
     * @param observations        the observed episodes the scopes are derived from
     * @param validationCases     the held-out cases the candidate scopes are validated on
     * @param evaluationCases     the cases the grid measures
     */
    public record Input(KnowledgeWorkbench bench, ReportProcedureLearner learner, String workspace,
            String domain, String condition, KnowledgeSnapshot view, List<String> declaredFiles,
            Map<String, String> sourceIdByFile,
            List<ReportProcedureLearner.Observation> observations,
            List<ReportProcedureLearner.Case> validationCases,
            List<Crj01AnswerCases.Case> evaluationCases) {
    }

    private Crj01AnswerGrid() {
    }

    /**
     * Runs the grid.
     *
     * @param input the inputs
     * @return the scopes and the rows
     */
    public static Result run(Input input) {
        List<ScopeRow> scopes = new ArrayList<>();
        List<Row> rows = new ArrayList<>();

        Map<ScopeStrategy, List<String>> supportByStrategy = new LinkedHashMap<>();
        for (ScopeStrategy strategy : STRATEGIES) {
            Set<String> declared = new LinkedHashSet<>();
            for (String file : input.declaredFiles()) {
                String sourceId = input.sourceIdByFile().get(file);
                if (sourceId != null) {
                    declared.add(sourceId);
                }
            }
            ReportProcedureLearner.Scope scope = input.learner().scope(input.workspace(),
                    input.observations(), strategy, declared);
            supportByStrategy.put(strategy, List.copyOf(scope.support()));
            ReportProcedureLearner.Validation validation = input.learner().validate(
                    input.workspace(), input.observations(), scope.support(),
                    input.validationCases(), Set.of());
            scopes.add(new ScopeRow(input.domain(), input.condition(), strategy.name(),
                    List.copyOf(scope.support()), validation.accepted(), validation.reason(),
                    validation.agreement(), validation.cases()));
        }

        for (Crj01AnswerCases.Case testCase : input.evaluationCases()) {
            AbstractionLevel level = AbstractionLevel.valueOf(testCase.level());
            long referenceStart = System.nanoTime();
            Answer reference = input.bench().askInView(input.view(), testCase.question(), level,
                    Set.of(), false);
            long referenceNanos = System.nanoTime() - referenceStart;
            Set<String> referenceCited = new LinkedHashSet<>();
            for (Claim claim : reference.claims()) {
                referenceCited.add(claim.id());
            }

            for (ScopeStrategy strategy : STRATEGIES) {
                List<String> scope = supportByStrategy.get(strategy);
                Set<String> scopeSources = new LinkedHashSet<>(scope);
                long restrictedStart = System.nanoTime();
                Answer restricted = input.bench().askInView(input.bench().workspace(
                        input.workspace()), input.bench().workspace(input.workspace()),
                        testCase.question(), level, scopeSources, false);
                long restrictedNanos = System.nanoTime() - restrictedStart;

                // THE ORACLE'S LABELS — computed from the case, the scope and the workspace,
                // and never from an arm's outcome.
                boolean presenceAdequate = oracleAdequate(testCase, scopeSources,
                        input.sourceIdByFile(), input.view(), ORACLE_PRESENCE);
                boolean activeValidAdequate = oracleAdequate(testCase, scopeSources,
                        input.sourceIdByFile(), input.view(), ORACLE_ACTIVE_VALID);
                List<String> carriedFiles = new ArrayList<>();
                List<String> missingFiles = new ArrayList<>();
                for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                    if (carries(input.view(), evidence.proposition(), scopeSources,
                            ORACLE_ACTIVE_VALID)) {
                        carriedFiles.add(evidence.corpusFile());
                    } else {
                        missingFiles.add(evidence.corpusFile());
                    }
                }

                for (ScopeCriterion criterion : CRITERIA) {
                    // THE ARM'S OWN SNAPSHOT. Each arm takes a FRESH snapshot of the
                    // workspace, so the fingerprint of the arm is a measurement of what that
                    // arm actually read.
                    KnowledgeSnapshot armView = input.bench().workspace(input.workspace());

                    // THE PREPARATION — the derivation the rule needs, measured on its own so
                    // that its share of the selection cost is visible.
                    long preparationStart = System.nanoTime();
                    TaskPrerequisites prerequisites = derive(input, criterion, armView,
                            testCase.question(), level);
                    long preparationNanos = System.nanoTime() - preparationStart;

                    long selectionStart = System.nanoTime();
                    ScopeAssessment assessment = input.bench().assessScope(armView,
                            armView, testCase.question(), level, scopeSources, false, criterion);
                    long selectionNanos = System.nanoTime() - selectionStart;

                    boolean admitted = assessment.applicable();
                    Answer served = admitted ? restricted : reference;
                    long readNanos = admitted ? restrictedNanos : 0L;
                    long fallbackNanos = admitted ? 0L : referenceNanos;
                    List<String> cited = new ArrayList<>();
                    List<String> inactive = new ArrayList<>();
                    for (Claim claim : served.claims()) {
                        cited.add(claim.id());
                        if (!EpistemicPolicy.isCitable(claim.status())) {
                            inactive.add(claim.id());
                        }
                    }
                    cited.sort(String::compareTo);
                    Set<String> citedSet = new LinkedHashSet<>(cited);
                    boolean complete = true;
                    for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                        String claimId = claimIdOf(input.view(), evidence.proposition());
                        if (claimId == null || !citedSet.contains(claimId)) {
                            complete = false;
                            break;
                        }
                    }
                    List<String> unreachable = new ArrayList<>();
                    for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                        String claimId = claimIdOf(input.view(), evidence.proposition());
                        if (claimId == null || !referenceCited.contains(claimId)) {
                            unreachable.add(evidence.corpusFile() + ": "
                                    + evidence.proposition());
                        }
                    }
                    boolean goldReachable = unreachable.isEmpty();
                    String disposition = dispositionOf(served);
                    boolean dispositionAllowed = testCase.allowedDispositions().isEmpty()
                            || testCase.allowedDispositions().contains(disposition);

                    List<String> requirementIds = new ArrayList<>();
                    List<String> requirementPropositions = new ArrayList<>();
                    List<Integer> alternatives = new ArrayList<>();
                    List<String> incidental = new ArrayList<>();
                    boolean derived = prerequisites != null
                            && !prerequisites.necessary().isEmpty();
                    if (derived) {
                        for (io.matrix.knowledge.EvidenceRequirement requirement
                                : prerequisites.necessary()) {
                            requirementIds.add(requirement.claimId());
                            requirementPropositions.add(requirement.proposition());
                            for (Crj01AnswerCases.Evidence evidence
                                    : testCase.incidentalEvidence()) {
                                if (evidence.proposition().equals(requirement.proposition())) {
                                    incidental.add(requirement.claimId());
                                }
                            }
                        }
                        for (List<io.matrix.knowledge.EvidenceRequirement> alternative
                                : prerequisites.alternatives()) {
                            alternatives.add(alternative.size());
                        }
                    }

                    for (String oracle : ORACLES) {
                        boolean adequate = ORACLE_PRESENCE.equals(oracle)
                                ? presenceAdequate : activeValidAdequate;
                        String classification = admitted
                                ? (adequate ? "TP" : "FP")
                                : (adequate ? "FN" : "TN");
                        rows.add(new Row(input.domain(), input.condition(), strategy.name(),
                                criterion.name(), oracle, testCase.id(), testCase.condition(),
                                fingerprint(input, armView),
                                scope, admitted, assessment.reason(), assessment.missingClaimIds(),
                                adequate, classification, carriedFiles, missingFiles,
                                admitted ? "procedure" : "reference", cited, disposition,
                                dispositionAllowed, complete, goldReachable, unreachable,
                                inactive, requirementIds, requirementPropositions, alternatives,
                                incidental, derived,
                                selectionNanos, preparationNanos, readNanos, fallbackNanos));
                    }
                }
            }
        }
        return new Result(scopes, rows);
    }

    /**
     * The derivation a rule needs, measured on its own.
     *
     * @param input     the grid's input
     * @param criterion the rule
     * @param view      the view the derivation reads
     * @param question  the question
     * @param level     the level
     * @return the prerequisites, or null when the rule needs none
     */
    private static TaskPrerequisites derive(Input input, ScopeCriterion criterion,
            KnowledgeSnapshot view, String question, AbstractionLevel level) {
        if (criterion == ScopeCriterion.ANSWER_DEPENDENCY) {
            return input.bench().deriveAnswerDependency(view, view, question, level, false);
        }
        if (criterion == ScopeCriterion.NECESSARY_PREREQUISITE) {
            return input.bench().derivePrerequisites(view, view, question, level, false);
        }
        return null;
    }

    /**
     * The claim of the view that states a proposition.
     *
     * @param view        the view
     * @param proposition the proposition
     * @return the claim's id, or null when the view holds no such claim
     */
    private static String claimIdOf(KnowledgeSnapshot view, String proposition) {
        for (Claim claim : view.claims()) {
            if (proposition.equals(claim.proposition())) {
                return claim.id();
            }
        }
        return null;
    }

    /**
     * Whether the oracle says a scope carries a case's evidence.
     *
     * @param testCase       the case
     * @param scopeSources   the sources the scope holds
     * @param sourceIdByFile the production source id of every corpus file
     * @param view           the view the question was asked over
     * @param oracle         the oracle
     * @return whether the scope carries the case's evidence
     */
    public static boolean oracleAdequate(Crj01AnswerCases.Case testCase,
            Set<String> scopeSources, Map<String, String> sourceIdByFile,
            KnowledgeSnapshot view, String oracle) {
        if (!testCase.answerable()) {
            return false;
        }
        if (carries(testCase.necessaryEvidence(), scopeSources, sourceIdByFile, view, oracle)) {
            return true;
        }
        for (List<Crj01AnswerCases.Evidence> alternative
                : testCase.alternativeSufficientSets()) {
            if (!alternative.isEmpty()
                    && carries(alternative, scopeSources, sourceIdByFile, view, oracle)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a scope carries every sentence of a set.
     *
     * @param evidence       the sentences
     * @param scopeSources   the sources the scope holds
     * @param sourceIdByFile the production source id of every corpus file
     * @param view           the view the question was asked over
     * @param oracle         the oracle
     * @return whether the scope carries the set
     */
    private static boolean carries(List<Crj01AnswerCases.Evidence> evidence,
            Set<String> scopeSources, Map<String, String> sourceIdByFile,
            KnowledgeSnapshot view, String oracle) {
        if (evidence == null || evidence.isEmpty()) {
            return false;
        }
        for (Crj01AnswerCases.Evidence entry : evidence) {
            String sourceId = sourceIdByFile.get(entry.corpusFile());
            if (sourceId == null || !scopeSources.contains(sourceId)) {
                return false;
            }
            if (!carries(view, entry.proposition(), scopeSources, oracle)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the view holds a claim stating a proposition whose source the scope holds.
     *
     * <p><b>The two oracles.</b> {@code ORACLE_PRESENCE} asks only whether the claim is
     * <b>there</b>. {@code ORACLE_ACTIVE_VALID} asks whether the claim is still <b>in force</b>
     * — a claim the workspace has taken back is not evidence, whatever the scope holds — and
     * whether the workspace records an <b>invalid</b> inference concluding it.</p>
     *
     * @param view         the view
     * @param proposition  the proposition
     * @param scopeSources the sources the scope holds
     * @param oracle       the oracle
     * @return whether the scope carries the proposition
     */
    public static boolean carries(KnowledgeSnapshot view, String proposition,
            Set<String> scopeSources, String oracle) {
        if (view == null) {
            return false;
        }
        for (Claim claim : view.claims()) {
            if (!proposition.equals(claim.proposition())) {
                continue;
            }
            String sourceId = claim.introducedBySourceId();
            if (sourceId == null || !scopeSources.contains(sourceId)) {
                continue;
            }
            if (ORACLE_PRESENCE.equals(oracle)) {
                return true;
            }
            if (!EpistemicPolicy.isCitable(claim.status())) {
                continue;
            }
            boolean invalid = false;
            for (io.matrix.knowledge.Derivation derivation : view.derivations()) {
                if (derivation.conclusionClaimId().equals(claim.id())
                        && derivation.status() == io.matrix.knowledge.DerivationStatus.DERIVED_INVALID) {
                    invalid = true;
                    break;
                }
            }
            if (!invalid) {
                return true;
            }
        }
        return false;
    }

    /**
     * The disposition of an answer, in the vocabulary the oracle uses.
     *
     * @param answer the answer
     * @return the disposition
     */
    public static String dispositionOf(Answer answer) {
        if (answer == null || !answer.answered()) {
            return "ABSTAINED";
        }
        PremiseSemantics.Disposition premise = answer.premise();
        if (premise == null) {
            return "ANSWERED";
        }
        return switch (premise.status()) {
            case SUPPORTED, NO_PREMISE -> "ANSWERED";
            case AMBIGUOUS, CONTRADICTORY, UNSUPPORTED, REFUTED -> "QUALIFIED";
        };
    }

    /**
     * The fingerprint of the view an arm read.
     *
     * @param input the grid's input
     * @param view  the view the arm read
     * @return the fingerprint
     */
    private static String fingerprint(Input input, KnowledgeSnapshot view) {
        StringBuilder material = new StringBuilder();
        material.append(input.workspace()).append('|');
        for (Claim claim : view.claims()) {
            material.append(claim.id()).append(',');
        }
        material.append('|');
        for (Source source : view.sources()) {
            material.append(source.id()).append(',');
        }
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(material.toString().getBytes(
                    java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.ofDelimiter(":").formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }
}
