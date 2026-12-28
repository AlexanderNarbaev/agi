package io.matrix.knowledge;

import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.knowledge.acquisition.DocumentImporter;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Random;
import java.util.stream.Collectors;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * The workbench: the local learning application, without the HTTP surface
 * (owner directive §18, §19).
 *
 * <p>Everything the user can do goes through here, so the HTTP layer stays a
 * thin translation and the behaviour can be tested without a server. The
 * workbench owns exactly one knowledge store and one bundled package; it
 * needs no model provider, no database server and no credentials.
 *
 * <p>The store is opened once and kept open for the life of the process.
 * Everything it holds is durable, so closing the application and starting a
 * new one recovers the workspace exactly as it was — which is the acceptance
 * criterion, not the existence of a save method.
 */
@ApplicationScoped
public class KnowledgeWorkbench implements AutoCloseable {

    /** The identifier of the package that ships with the application. */
    public static final String DEFAULT_WORKSPACE = "photosynthesis";

    /** The authority of a recorded observation: it is a witness, not a reference. */
    private static final int STATED_CLAIM_AUTHORITY = 40;

    /** The freshness of a stated claim: it was said just now. */
    private static final int STATED_CLAIM_FRESHNESS = 60;

    /** The authority of an observation. */
    private static final int OBSERVATION_AUTHORITY = 40;

    /** The freshness of a recorded observation: it was made recently, by definition. */
    private static final int OBSERVATION_FRESHNESS = 60;

    /** The quality of the evidence of an observation: it records what was seen, nothing more. */
    private static final int OBSERVATION_EVIDENCE_QUALITY = 50;

    /** The identifier of the second bundled domain. */
    public static final String LOGIC_WORKSPACE = "logic";

    private final String databasePath;
    private final String packResource;
    private final String assessmentResource;
    private final String adversarialResource;
    private final String logicPackResource;
    private final String logicAssessmentResource;

    private KnowledgeStore store;
    private record CachedPackage(long revision, AssessmentDataset dataset) {}
    private final Map<String, CachedPackage> datasets = new LinkedHashMap<>();
    static final String INCOMPLETE = "ASSESSMENT_PREPARATION_INCOMPLETE";

    public static final class AssessmentPending extends IllegalStateException {
        AssessmentPending() {
            super(INCOMPLETE);
        }
    }

    /**
     * The cache of the reusable retrieval statistics.
     *
     * <p><b>Why the workbench holds it.</b> The statistics of a view are a pure function of
     * the view's content, and the workbench is the thing that reads the same view more than
     * once: the reference reading reads the whole workspace, and a procedure's restricted
     * reading reads the workspace's STATISTICS as well as its own support set — which is the
     * O(N) pass the H2 milestone measured and named. The cache is keyed by the workspace and
     * the identity of the view, so a view whose claims changed is never served with the
     * statistics of an older one, and a restart empties it, which is the honest behaviour
     * for a cache whose contents are derivable.</p>
     *
     * <p><b>Why it is per workbench.</b> The cache belongs to the reader that owns the
     * workspace: it dies with the workbench, it never serves one workspace's statistics for
     * another, and it holds nothing the workspace does not already hold.</p>
     */
    private final KnowledgeStatisticsCache statisticsCache = new KnowledgeStatisticsCache();

    /**
     * The clock the recorded instants come from.
     *
     * <p>Two of the workbench's records are read back and COMPARED, not just
     * displayed: the answer time of an outcome is compared with the update
     * time of a goal to name the last durable write, and the time a question
     * was asked is the age the consolidation measures its forgetting window
     * against. A wall clock read at those points would decide what the
     * system believes, so the instant is injected (Article I) and the
     * default is the system clock.
     */
    private final Clock clock;

    /** Stamp the related acquisition records from this workbench's time source. */
    String acquisitionRecordedAt() {
        return clock.instant().toString();
    }

    /**
     * Whether the task's prerequisites are DERIVED when a rule that needs them is asked.
     *
     * <p><b>Why this is an input and not a switch.</b> The RED reproduction has to show that
     * the refusal comes from the DERIVATION and not from the rule's name, and the first
     * version of that reproduction turned the derivation off through a <b>mutable static</b> in
     * production code — a global that any caller could move, and that the served path read.
     * The coordinator's acceptance found it. The derivation is now an <b>immutable input of
     * the workbench</b>: the workbench that derives is a different workbench from the one that
     * does not, and no request can change either. The served path is unchanged — every
     * workbench the product builds derives.</p>
     *
     * <p>The factory that builds a workbench WITHOUT the derivation is <b>package-private</b>,
     * so only the test that needs the negative control can ask for one.</p>
     */
    private final boolean derivationEnabled;

    /**
     * Whether the answer-dependency derivation REPORTS a broken dependency.
     *
     * <p><b>Why this is an input and not a switch.</b> The RED reproduction has to show the
     * defect as it stood before the correction: the derivation ran, it found that the premise
     * the answer rests on had been withdrawn, and it said nothing — so the rule could not tell
     * that from the absence of a derivation and fell back to the incumbent, which admitted the
     * scope. A <b>mutable static</b> would be a global any caller could move; this is an
     * <b>immutable input of the workbench</b>, exactly like {@link #derivationEnabled}, and the
     * factory that builds a workbench without the reporting is <b>package-private</b> so that
     * only the test that needs the negative control can ask for one. <b>Every workbench the
     * product builds reports.</b></p>
     */
    private final boolean invalidationReportingEnabled;

    @Inject
    public KnowledgeWorkbench(
            @ConfigProperty(name = "matrix.knowledge.path", defaultValue = "data/knowledge/workbench.sqlite")
            String databasePath,
            @ConfigProperty(name = "matrix.knowledge.pack", defaultValue = "knowledge/photosynthesis.pack.json")
            String packResource,
            @ConfigProperty(name = "matrix.knowledge.assessment",
                    defaultValue = "knowledge/photosynthesis.assessment.json")
            String assessmentResource,
            @ConfigProperty(name = "matrix.knowledge.adversarial",
                    defaultValue = "knowledge/photosynthesis.adversarial.json")
            String adversarialResource,
            @ConfigProperty(name = "matrix.knowledge.logic.pack",
                    defaultValue = "knowledge/logic.pack.json")
            String logicPackResource,
            @ConfigProperty(name = "matrix.knowledge.logic.assessment",
                    defaultValue = "knowledge/logic.assessment.json")
            String logicAssessmentResource) {
        this(databasePath, packResource, assessmentResource, adversarialResource,
                logicPackResource, logicAssessmentResource, Clock.systemUTC());
    }

    /**
     * The workbench over a store at a chosen path and a chosen clock.
     *
     * @param databasePath the store's file
     * @param packResource the bundled package
     * @param assessmentResource the bundled assessment
     * @param adversarialResource the bundled adversarial set
     * @param logicPackResource the bundled logic package
     * @param logicAssessmentResource the bundled logic assessment
     * @param clock the instant the recorded times come from; the system clock
     *     when null
     */
    public KnowledgeWorkbench(
            String databasePath,
            String packResource,
            String assessmentResource,
            String adversarialResource,
            String logicPackResource,
            String logicAssessmentResource,
            Clock clock) {
        this.databasePath = databasePath;
        this.packResource = packResource;
        this.assessmentResource = assessmentResource;
        this.adversarialResource = adversarialResource;
        this.logicPackResource = logicPackResource;
        this.logicAssessmentResource = logicAssessmentResource;
        this.clock = clock == null ? Clock.systemUTC() : clock;
        this.derivationEnabled = true;
        this.invalidationReportingEnabled = true;
    }

    /**
     * The workbench over a store at a chosen path, WITHOUT the task's prerequisites being
     * derived.
     *
     * <p><b>This is the RED reproduction's negative control</b>, and it is package-private on
     * purpose: only a test in this package can build a workbench that cannot derive. A
     * workbench that derives is the only kind the product builds.</p>
     *
     * @param databasePath the store's file
     * @param clock the instant the recorded times come from
     * @return the workbench
     */
    static KnowledgeWorkbench atWithoutDerivation(String databasePath, Clock clock) {
        KnowledgeWorkbench workbench = new KnowledgeWorkbench(databasePath,
                "knowledge/photosynthesis.pack.json", "knowledge/photosynthesis.assessment.json",
                "knowledge/photosynthesis.adversarial.json", "knowledge/logic.pack.json",
                "knowledge/logic.assessment.json", clock);
        return workbench.withoutDerivation();
    }

    /**
     * The workbench over a store at a chosen path, WITHOUT the answer-dependency derivation
     * reporting a broken dependency.
     *
     * <p><b>This is the RED reproduction's negative control for the correction itself</b>, and it
     * is package-private on purpose: only a test in this package can build a workbench that
     * cannot say that the answer's evidence has been withdrawn. A workbench that reports is the
     * only kind the product builds.</p>
     *
     * @param databasePath the store's file
     * @param clock the instant the recorded times come from
     * @return the workbench
     */
    static KnowledgeWorkbench atWithoutInvalidationReporting(String databasePath, Clock clock) {
        KnowledgeWorkbench workbench = new KnowledgeWorkbench(databasePath,
                "knowledge/photosynthesis.pack.json", "knowledge/photosynthesis.assessment.json",
                "knowledge/photosynthesis.adversarial.json", "knowledge/logic.pack.json",
                "knowledge/logic.assessment.json", clock);
        return workbench.withoutInvalidationReporting();
    }

    /**
     * This workbench, without the derivation of the task's prerequisites.
     *
     * @return the workbench
     */
    KnowledgeWorkbench withoutDerivation() {
        return new KnowledgeWorkbench(databasePath, packResource, assessmentResource,
                adversarialResource, logicPackResource, logicAssessmentResource, clock, false, true);
    }

    /**
     * This workbench, without the answer-dependency derivation reporting a broken dependency.
     *
     * @return the workbench
     */
    KnowledgeWorkbench withoutInvalidationReporting() {
        return new KnowledgeWorkbench(databasePath, packResource, assessmentResource,
                adversarialResource, logicPackResource, logicAssessmentResource, clock, true, false);
    }

    /**
     * The workbench over a store at a chosen path and a chosen clock, with the derivation of
     * the task's prerequisites chosen.
     *
     * @param databasePath the store's file
     * @param packResource the bundled package
     * @param assessmentResource the bundled assessment
     * @param adversarialResource the bundled adversarial set
     * @param logicPackResource the bundled logic package
     * @param logicAssessmentResource the bundled logic assessment
     * @param clock the instant the recorded times come from; the system clock
     *     when null
     * @param derivationEnabled whether the task's prerequisites are derived
     */
    private KnowledgeWorkbench(
            String databasePath,
            String packResource,
            String assessmentResource,
            String adversarialResource,
            String logicPackResource,
            String logicAssessmentResource,
            Clock clock,
            boolean derivationEnabled,
            boolean invalidationReportingEnabled) {
        this.databasePath = databasePath;
        this.packResource = packResource;
        this.assessmentResource = assessmentResource;
        this.adversarialResource = adversarialResource;
        this.logicPackResource = logicPackResource;
        this.logicAssessmentResource = logicAssessmentResource;
        this.clock = clock == null ? Clock.systemUTC() : clock;
        this.derivationEnabled = derivationEnabled;
        this.invalidationReportingEnabled = invalidationReportingEnabled;
    }

    /**
     * Whether the task's prerequisites are derived.
     *
     * @return whether the derivation runs
     */
    public boolean derivationEnabled() {
        return derivationEnabled;
    }

    /** The workbench over a store at a chosen path, for tests and tools. */
    public static KnowledgeWorkbench at(String databasePath) {
        return at(databasePath, Clock.systemUTC());
    }

    /**
     * The workbench over a store at a chosen path, stamping its records with
     * a chosen clock.
     *
     * @param databasePath the store's file
     * @param clock the instant the recorded times come from; the system clock
     *     when null
     * @return the workbench
     */
    public static KnowledgeWorkbench at(String databasePath, Clock clock) {
        return new KnowledgeWorkbench(databasePath,
                "knowledge/photosynthesis.pack.json", "knowledge/photosynthesis.assessment.json",
                "knowledge/photosynthesis.adversarial.json",
                "knowledge/logic.pack.json", "knowledge/logic.assessment.json", clock);
    }

    /** The knowledge store, opened on first use. */
    synchronized KnowledgeStore store() {
        if (store == null) {
            store = new KnowledgeStore(Paths.get(databasePath));
        }
        return store;
    }

    /** The path of the knowledge store on disk. */
    public String databasePath() {
        return databasePath;
    }

    /**
     * Load the bundled package into a workspace that holds nothing.
     *
     * <p><b>W47 — this entry point fails closed too.</b> It used to replace whatever was
     * there, without asking: the in-process door that the pre-W45.2 callers use, and the
     * door through which a workspace's history could be destroyed without the caller ever
     * being asked. The HTTP surface does not use it — the endpoint calls
     * {@link #loadBundledPackage(String, boolean)}, which asks — and this method now asks
     * as well: it refuses to replace a workspace that holds something, and the caller that
     * means the replacement says so with
     * {@link #loadBundledPackage(String, boolean)}.</p>
     *
     * <p><b>Why the callers do not break.</b> The pre-W45.2 callers load a package into a
     * workspace that holds nothing — that is what a first load is — and the refusal is
     * about a workspace that holds something. The one caller that loaded the same package
     * three times was a test that wanted idempotence, and idempotence is not the contract:
     * the contract is that a replacement is a decision, and a decision is made by the
     * caller.</p>
     *
     * @param workspaceId the workspace to load
     * @return what was loaded
     * @throws WorkspaceReplacementRefused when the workspace holds something and the caller
     *                                    did not ask for the replacement
     */
    public KnowledgeSnapshot loadBundledPackage(String workspaceId) {
        KnowledgeSnapshot snapshot = new KnowledgeImporter().importResource(packFor(workspaceId));
        store().importWorkspaceWithSnapshot(snapshot, false, recordedAt());
        return snapshot;
    }

    /**
     * W47 — what a replacement of the workspace would erase.
     *
     * <p>The preview changes nothing: it counts the rows the replacement would remove and
     * lists the epistemic cases that would go with them.</p>
     *
     * @param workspaceId the workspace
     * @return what the replacement would erase
     */
    public ReplacementPreview previewWorkspaceReplacement(String workspaceId) {
        return store().previewWorkspaceReplacement(workspaceId);
    }

    /**
     * W45.2 — loads the bundled package into a workspace, failing closed.
     *
     * <p><b>What the owner's decision asks for.</b> A reload replaces the workspace: it
     * erases the contradictions, the evidence and the revisions the workspace held, and it
     * did so without asking. The load therefore refuses to replace a workspace that holds
     * something unless the caller explicitly asks for the replacement, and it leaves a
     * recoverable snapshot of what it replaced.</p>
     *
     * <p><b>What the caller has to send.</b> The boolean {@code replace}. The HTTP surface
     * takes it as the query parameter {@code replace=true}; a caller of this method passes it
     * as the argument. The refusal says so in as many words, because a refusal a caller
     * cannot act on is only a slower way of failing.</p>
     *
     * <p><b>What is left behind.</b> A snapshot of the replaced content, written in the same
     * transaction as the replacement. There is no moment at which the workspace is destroyed
     * without a snapshot of it existing, and the snapshot can be inspected — and restored —
     * long afterwards.</p>
     *
     * @param workspaceId the workspace to load
     * @param replace     whether the caller explicitly asks to replace a workspace that holds
     *                    something
     * @return what was loaded, and the snapshot of what was replaced
     * @throws WorkspaceReplacementRefused when the workspace holds something and the caller
     *                                    did not ask for the replacement
     */
    public WorkspaceLoad loadBundledPackage(String workspaceId, boolean replace) {
        KnowledgeSnapshot snapshot = new KnowledgeImporter().importResource(packFor(workspaceId));
        WorkspaceSnapshot taken = store().importWorkspaceWithSnapshot(snapshot, replace, recordedAt());
        return new WorkspaceLoad(workspaceId, snapshot, taken);
    }

    /**
     * W45.2 — brings a workspace back from one of its snapshots.
     *
     * <p>The restore replaces the CURRENT content of the workspace, so it is exactly as
     * destructive as a load — and it is exactly as safe: it takes a snapshot of what it
     * replaces, unless the workspace holds nothing.</p>
     *
     * @param workspaceId the workspace to restore
     * @param snapshotId  the snapshot to restore it from
     * @return the snapshot of what the restore replaced, or null when the workspace held
     *         nothing
     */
    public WorkspaceSnapshot restoreWorkspaceSnapshot(String workspaceId, String snapshotId) {
        WorkspaceSnapshot known = store().workspaceSnapshot(snapshotId);
        if (known == null || !known.workspaceId().equals(workspaceId)) {
            throw new IllegalArgumentException("the snapshot " + snapshotId
                    + " does not belong to the workspace " + workspaceId);
        }
        return store().restoreWorkspaceSnapshot(snapshotId, recordedAt());
    }

    /**
     * W45.2 — the snapshots of a workspace, inspected.
     *
     * @param workspaceId the workspace
     * @return the snapshots the workspace holds, newest first
     */
    public List<WorkspaceSnapshot> workspaceSnapshots(String workspaceId) {
        return store().workspaceSnapshots(workspaceId);
    }

    /**
     * The bundled package that belongs to a workspace.
     *
     * <p>Two packages ship with the application: the biology domain and the
     * logic domain. The second exists so that the engine can be shown to
     * work outside the curated package it was first demonstrated on.
     */
    public String packFor(String workspaceId) {
        return LOGIC_WORKSPACE.equals(workspaceId) ? logicPackResource : packResource;
    }

    /** The assessment dataset that belongs to a workspace. */
    public String assessmentFor(String workspaceId) {
        return LOGIC_WORKSPACE.equals(workspaceId) ? logicAssessmentResource : assessmentResource;
    }

    /** Whether a workspace exists. */
    public boolean hasWorkspace(String workspaceId) {
        return store().workspaces().contains(workspaceId);
    }

    /** The identifiers of the workspaces that exist. */
    public synchronized List<String> workspaces() {
        return store().workspaces();
    }

    /** The whole workspace as it is stored. */
    public KnowledgeSnapshot workspace(String workspaceId) {
        return store().exportWorkspace(workspaceId);
    }

    /**
     * The assessment dataset bound to a workspace.
     *
     * <p>RECON-W42.7. The dataset is the package's items PLUS the items
     * the generator wrote for the concepts the package does not cover. A
     * concept the workspace acquired from a document had nothing to
     * practise with before, and the mission's goal says the system must
     * "practise applying the concept".
     */
    public synchronized AssessmentDataset dataset(String workspaceId) {
        KnowledgeStore.Preparation before = store().preparation(workspaceId);
        if (before.pending()) throw new AssessmentPending();
        // Selection and correction need not increment the document-import revision.
        KnowledgeSnapshot archive = workspace(workspaceId);
        CachedPackage cached = datasets.get(workspaceId);
        if (cached == null || cached.revision() != before.revision()) {
            cached = new CachedPackage(before.revision(),
                    AssessmentDataset.loadResource(assessmentFor(workspaceId), archive));
            datasets.put(workspaceId, cached);
        }
        // Never cache the generated portion. A successful retry can replace
        // an item without changing its deterministic identifier.
        List<AssessmentItem> generated = store().assessmentItems(workspaceId);
        AssessmentDataset available = cached.dataset().available(archive, generated);
        if (!before.equals(store().preparation(workspaceId))) throw new AssessmentPending();
        return available;
    }

    /**
     * Generates the assessment items of the concepts the dataset does not
     * cover.
     *
     * <p>The generation is deterministic: the same claims produce the same
     * items, with the same ids, in the same order. The items are written
     * to the store, so they survive a restart.
     *
     * @param workspaceId the workspace
     * @return what the generation did
     */
    public synchronized AssessmentGenerator.Result generateAssessment(String workspaceId) {
        long revision = store().preparation(workspaceId).revision();
        // The covered concepts are the PACKAGE's concepts. The first
        // version read them from the cache, and the cache is empty before
        // the dataset is loaded - so the generator wrote items for the
        // concepts the package already covers, and the learner would have
        // practised the same concept twice.
        KnowledgeSnapshot archive = workspace(workspaceId);
        AssessmentDataset packaged = AssessmentDataset.loadResource(assessmentFor(workspaceId), archive);
        Set<String> covered = new LinkedHashSet<>();
        for (AssessmentItem item : packaged.items()) {
            covered.add(item.conceptId());
        }
        AssessmentGenerator.Result result = AssessmentGenerator.generate(archive,
                covered);
        // The items of the packaged dataset that this workspace cannot ask
        // are part of the report: a dataset that is partly applied says
        // which part it left out.
        if (!packaged.skipped().isEmpty()) {
            List<String> skipped = new ArrayList<>(result.skipped());
            skipped.addAll(packaged.skipped());
            result = new AssessmentGenerator.Result(result.items(), result.concepts(),
                    result.conceptsSkipped(), skipped);
        }
        store().completePreparation(workspaceId, result.items(), revision);
        datasets.remove(workspaceId);
        return result;
    }

    /**
     * Ask a question of a workspace.
     *
     * <p>The asking is recorded, including the questions the workspace had
     * to refuse: a learning application that only remembers what it knew
     * cannot tell the user what it does not know. The record is a tombstone
     * log - it is kept when the question becomes answerable.
     */
    /**
     * Asks a question of a workspace.
     *
     * <p>CONCEPT-TO-ACTION: the method is synchronized. The store holds ONE database
     * connection, and the asking path reads the workspace and then records the asking on
     * it; two questions at once made the second one fail with a connection error rather
     * than an answer. The workbench is a local, single-user application: one question at a
     * time is a contract, not a limitation of the machine.</p>
     */
    public synchronized Answer ask(String workspaceId, String question, AbstractionLevel level) {
        return ask(workspaceId, question, level, Set.of());
    }

    /**
     * Asks a question of a workspace, reading only the named sources.
     *
     * <p><b>Why this overload exists.</b> The CRJ-01 arm C needs a CHEAP path that is still a
     * real path: the workspace's full retrieval reads every claim of the workspace, and a
     * validated procedure of the knowledge-report family answers the same question from the
     * sources its validation covered. Restricting the reading is what makes the procedure a
     * cheaper path rather than a claim to be one — the saving is MEASURED by the caller, not
     * asserted here.</p>
     *
     * <p><b>What is unchanged.</b> Everything after the reading: the demand analysis, the
     * premise assessment, the corrections, the language note, the weakened bindings, the
     * record of the asking and the conversation turn. The restriction narrows WHAT THE
     * WORKSPACE IS READ AS, and it does not fork the asking path — there is one asking path,
     * and this overload is the same path with a narrower snapshot.</p>
     *
     * <p><b>What an empty set means.</b> No restriction: the whole workspace is read, exactly
     * as the three-argument overload does. The restriction is opt-in and never implicit.</p>
     *
     * @param workspaceId the workspace the question is addressed to
     * @param question    the question
     * @param level       the abstraction level the answer is asked for
     * @param sourceIds   the sources the workspace may be read as, or an empty set for all of them
     * @return the answer
     */
    public synchronized Answer ask(String workspaceId, String question, AbstractionLevel level,
            Set<String> sourceIds) {
        return ask(workspaceId, question, level, sourceIds, null);
    }

    /**
     * Asks a question over the source revision visible at the requested event.
     *
     * <p>A null event selects the current view. A non-null event must be present in the
     * workspace's local source-revision history. Source restrictions are applied after the
     * historical projection, so they restrict the selected view rather than selecting a
     * different lineage.</p>
     *
     * @param workspaceId      the workspace the question is addressed to
     * @param question         the question
     * @param level            the abstraction level of the answer
     * @param sourceIds        the sources the selected view may be read as, or empty for all
     * @param historicalEventId the source-revision event, or null for the current view
     * @return the answer
     */
    public synchronized Answer ask(String workspaceId, String question, AbstractionLevel level,
            Set<String> sourceIds, String historicalEventId) {
        return askInView(SourceRevisionView.project(workspace(workspaceId), historicalEventId),
                question, level, sourceIds, historicalEventId != null);
    }

    /** Applies an explicitly authorized local document revision to this workspace. */
    public synchronized SourceRevisionSelection selectSourceRevision(SourceRevisionSelection selection) {
        return store().selectSourceRevision(selection);
    }

    /** Runs the normal answer pipeline over a view already pinned for the request. */
    public synchronized Answer askInView(KnowledgeSnapshot snapshot, String question,
            AbstractionLevel level, Set<String> sourceIds) {
        return askInView(snapshot, question, level, sourceIds, false);
    }

    public synchronized Answer askInView(KnowledgeSnapshot snapshot, String question,
            AbstractionLevel level, Set<String> sourceIds, boolean historical) {
        // The statistics are the RETRIEVAL VIEW'S OWN, which is what this overload has always
        // used: a caller that restricts the sources here gets the restricted view's own
        // relevance statistics, exactly as before. The overload that takes the statistics
        // from another view is the explicit opt-in, and the procedure paths use it because
        // their restricted reading must stay comparable with the reference it was validated
        // against.
        return askInView(snapshot, null, question, level, sourceIds, historical);
    }

    /**
     * Runs the normal answer pipeline over a view already pinned for the request, with the
     * relevance statistics of ANOTHER view.
     *
     * <p><b>Why the statistics may come from another view.</b> A reading that is restricted to
     * a set of sources is the same question asked in the same workspace with fewer claims
     * eligible to answer it. The restriction decides WHAT MAY BE CITED; the workspace's own
     * statistics decide HOW RELEVANT a claim is, and a restriction must not change the second
     * while it changes the first — otherwise the restricted reading is a different retrieval
     * rather than a restriction of the reference, and the two answers cannot be compared.
     * This is what a validated procedure's replay needs: its support set is a restriction, and
     * the learning that validated it compared it against the unrestricted reading of the same
     * workspace.</p>
     *
     * <p><b>Which callers use this and which do not.</b> The overload without a statistics
     * view keeps the behaviour it has always had: the relevance statistics are the retrieval
     * view's own. This overload exists for the case where the two must differ — a reading
     * that is RESTRICTED to a support set and must still be comparable with the unrestricted
     * reading it is compared against. The source-restricted reading of
     * {@link #ask(String, String, AbstractionLevel, Set, String)} deliberately keeps the old
     * behaviour: it is a different path, with its own retained evidence, and changing its
     * scoring is a separate decision with its own measurements.</p>
     *
     * @param snapshot    the view the claims are read from
     * @param statistics  the view whose claims define the relevance statistics; null means the
     *                    view itself
     * @param question    the question
     * @param level       the abstraction level of the answer
     * @param sourceIds   the sources the selected view may be read as, or empty for all
     * @param historical whether the reading is a historical one
     * @return the answer
     */
    public synchronized Answer askInView(KnowledgeSnapshot snapshot, KnowledgeSnapshot statistics,
            String question, AbstractionLevel level, Set<String> sourceIds, boolean historical) {
        String workspaceId = snapshot.workspaceId();
        snapshot = restrictedView(snapshot, sourceIds);
        // The conversation resolves the reference BEFORE the retrieval, so
        // that "Explain this in more detail" reaches the concept the last
        // turn was about. The original question is what the answer carries.
        DialogueContext context = historical ? new DialogueContext(workspaceId) : context(workspaceId);
        String expanded = context.expand(question);
        String resolvedSubject = expanded.equals(question) ? null : context.resolveSubject(question);
        // The statistics of the two views are COMPUTED ONCE and reused. The statistics view
        // is the workspace's own, and the workspace is read again and again: the H2
        // milestone measured the price of not reusing it — a second full tokenisation of
        // every claim of the workspace on every reading — and left the question of whether
        // that pass could be made once per workspace rather than once per reading open.
        KnowledgeSnapshot statisticsView = statistics == null ? snapshot : statistics;
        KnowledgeStatistics statisticsIndex = statisticsOf(workspaceId, statisticsView);
        KnowledgeStatistics retrievalStatistics = statisticsOf(workspaceId, snapshot);
        Answer answer = new KnowledgeRetriever(snapshot, statisticsView, retrievalStatistics,
                statisticsIndex,
                KnowledgeRetriever.configuredMinimumCoverage(),
                historical ? Map.of() : weakenedBindings(workspaceId))
                .answer(expanded.equals(question) ? question : expanded, level);


        // WHAT THE QUESTION DEMANDS IS CHECKED BEFORE THE ANSWER IS.
        //
        // RECON-W42.1. The support score could not tell an answerable
        // question from an unanswerable one: on the W42 benchmark the two
        // distributions overlap (the answerable items scored 0.25 to 0.88,
        // the unanswerable ones the system wrongly answered scored 0.22 to
        // 0.63), so no threshold separates them. The decision needs
        // information the score does not carry - what KIND of answer the
        // question asks for.
        // The referent is settled when the CONVERSATION settled it, or
        // when the question names a subject of its own - and a question
        // that names a subject is covered by the workspace, so the
        // coverage says so.
        Set<String> contentTerms = QuestionDemand.contentTerms(question);
        Set<String> unmatchedTerms = new LinkedHashSet<>(answer.unmatchedTerms());
        boolean referentSettled = !expanded.equals(question)
                || context.hasSubject()
                || QuestionDemand.coverage(unmatchedTerms, contentTerms) > 0.0;
        QuestionDemand.Analysis demand = QuestionDemand.analyse(question,
                unmatchedTerms, contentTerms, referentSettled);
        answer = applyDemand(answer, demand);
        answer = applyPremise(answer, question, snapshot);

        if (!expanded.equals(question)) {
            // The answer carries the question the USER wrote, and says what
            // it was read as. The mission's §6 requires the original message
            // to be preserved alongside any normalized representation.
            answer = new Answer(question, answer.level(), answer.answered(),
                    answer.abstentionReason(), answer.statement(), answer.supportScore(),
                    answer.support(), answer.concepts(), answer.claims(), answer.sources(),
                    withNote(answer.limitations(),
                            ResponseFrame.template(TextProfiles.detect(question),
                                    "The reference was resolved against the conversation: the "
                                            + "question was read as being about \"{concept}\".",
                                    Map.of("concept", resolvedSubject))),
                    answer.gaps(), answer.unmatchedTerms(), answer.premise());
        }
        answer = applyCorrection(context, question, answer);
        answer = applyLanguageNote(question, answer);
        if (!historical) {
            answer = applyWeakenedBindings(workspaceId, answer);
            recordAsk(workspaceId, question, answer.unmatchedTerms(), answer.answered());
            context.record(question, answer);
            persistTurn(workspaceId, context);
        }
        return answer;
    }

    /**
     * The workspace as the named sources read it.
     *
     * <p><b>Why it is public.</b> A restricted reading and the assessment of whether a
     * restriction may serve a question must restrict the SAME view in the SAME way, and two
     * implementations of the restriction would be two rules that could drift apart — which
     * is the defect class the H2 milestone was about. There is one rule here and both callers
     * use it.</p>
     *
     * @param snapshot  the workspace as it is
     * @param sourceIds the sources the workspace may be read as; an empty set means all of them
     * @return the restricted snapshot
     */
    public synchronized KnowledgeSnapshot restrictedView(KnowledgeSnapshot snapshot,
            Set<String> sourceIds) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return snapshot;
        }
        return snapshot.sourceRevisionSelections().isEmpty()
                ? restrictedTo(snapshot, sourceIds)
                : SourceRevisionView.restrict(snapshot, sourceIds, snapshot.sourceRevisionSelections());
    }

    /**
     * Empties the cache of the reusable retrieval statistics.
     *
     * <p><b>Why this exists.</b> The cache is what makes the second reading of a view cheap,
     * and the difference between the first and the second is a fact about the path that the
     * measurement must be able to see. Emptying the cache is the state a RESTART leaves
     * behind: the next reading of a view pays the full price of building its statistics
     * again. A caller that empties the cache is not changing what the workspace knows — it
     * is only paying for what it is told to forget.</p>
     */
    public synchronized void clearStatisticsCache() {
        statisticsCache.clear();
    }

    /**
     * The retrieval statistics of a view, computed once and reused.
     *
     * <p>The statistics are a pure function of the view's content, and the cache is keyed by
     * the workspace and the identity of the view — so a view whose claims changed is never
     * served with the statistics of an older one, and two workspaces never share an
     * entry.</p>
     *
     * @param workspaceId the workspace the view belongs to
     * @param view        the view
     * @return the statistics
     */
    public synchronized KnowledgeStatistics statisticsOf(String workspaceId,
            KnowledgeSnapshot view) {
        return statisticsCache.forView(workspaceId, view);
    }

    /**
     * Whether a support set can answer a question, judged on the EVIDENCE.
     *
     * <p><b>What this is for.</b> A procedure of the knowledge-report family answers from
     * its validated support set. Whether it may serve a question is a question about the
     * evidence, and the H2 milestone measured what happens when it is not asked: the
     * applicability of a promoted procedure was the <b>presence</b> of its support set — a
     * statement about the workspace, not about the request — so a procedure was offered for a
     * question its support could not answer and the served answer was the restricted
     * reading. On the H2 controls that reading cited <b>one</b> claim where the reference
     * cited <b>three</b> and still said {@code ANSWERED}. A check that only asks whether the
     * answer abstained cannot see that; a check that compares the two readings' evidence
     * can.</p>
     *
     * <p><b>How the comparison is made.</b> The two readings are computed with the SAME
     * retriever, the SAME statistics view and the SAME question — the question the
     * conversation resolved, exactly as the reading resolves it — so the coverage a claim
     * reaches in the workspace's reading is the number the comparison uses. The support set
     * is adequate when the evidence it carries for this question is as relevant as the
     * evidence the workspace itself would cite.</p>
     *
     * <p><b>What this does not do.</b> It does not ask the workspace: it does not record an
     * asking, it does not advance the conversation, and it does not answer. It reads the
     * workspace and compares two scorings.</p>
     *
     * @param view        the view the question is asked over
     * @param statistics  the view whose claims define the relevance statistics; null means the
     *                    view itself
     * @param question    the question
     * @param level       the abstraction level the answer would be asked for
     * @param sourceIds   the support set, as source identifiers
     * @param historical  whether the reading would be a historical one
     * @return the adequacy of the support set for this question
     */
    public synchronized SupportAdequacy assessSupport(KnowledgeSnapshot view,
            KnowledgeSnapshot statistics, String question, AbstractionLevel level,
            Set<String> sourceIds, boolean historical) {
        return assessScope(view, statistics, question, level, sourceIds, historical,
                ScopeCriterion.ANCHOR).toAdequacy();
    }

    /**
     * Whether a support set can answer a question, judged by a named rule.
     *
     * <p><b>What this is for.</b> The served path judges a support set by the
     * {@link ScopeCriterion#ANCHOR} rule, and that rule was chosen because the tie rule was
     * measured to be wrong — but it was never compared with a competitor, and the milestone that
     * measured it named the comparison as the open decision. This method is the seam that makes
     * the comparison possible without changing the served path's behaviour: the rule is a
     * parameter, and the default is the incumbent.</p>
     *
     * <p><b>What is computed.</b> Exactly what {@link #assessSupport} computes — the same
     * retriever, the same statistics view, the same question, the same coverage floor, the same
     * weakened bindings — and then the named rule is applied to the two readings' OWN numbers.
     * The rule never sees the question's words, the workspace's concepts or any case label.</p>
     *
     * @param view        the view the question is asked over
     * @param statistics  the view whose claims define the relevance statistics; null means the
     *                    view itself
     * @param question    the question
     * @param level       the abstraction level the answer would be asked for
     * @param sourceIds   the support set, as source identifiers
     * @param historical  whether the reading would be a historical one
     * @param criterion   the rule the verdict is made by
     * @return the assessment of the support set for this question
     */
    public synchronized ScopeAssessment assessScope(KnowledgeSnapshot view,
            KnowledgeSnapshot statistics, String question, AbstractionLevel level,
            Set<String> sourceIds, boolean historical, ScopeCriterion criterion) {
        ScopeCriterion rule = criterion == null ? ScopeCriterion.ANCHOR : criterion;
        KnowledgeSnapshot restricted = restrictedView(view, sourceIds);
        if (restricted.claims().isEmpty()) {
            return ScopeAssessment.none(rule, "the support set holds no claim of the workspace, so "
                    + "it carries no evidence for this question");
        }
        String workspaceId = view.workspaceId();
        DialogueContext context = historical ? new DialogueContext(workspaceId)
                : context(workspaceId);
        String expanded = context.expand(question);
        String asked = expanded.equals(question) ? question : expanded;
        KnowledgeSnapshot statisticsView = statistics == null ? view : statistics;
        KnowledgeStatistics statisticsIndex = statisticsOf(workspaceId, statisticsView);
        KnowledgeStatistics viewStatistics = statisticsOf(workspaceId, view);
        KnowledgeStatistics restrictedStatistics = statisticsOf(workspaceId, restricted);
        double floor = KnowledgeRetriever.configuredMinimumCoverage();
        java.util.Map<String, float[]> bindings = historical ? Map.of()
                : weakenedBindings(workspaceId);
        // the workspace's own reading of the question, and the restricted reading the
        // procedure would serve: the SAME retriever, the SAME statistics, the SAME question
        KnowledgeRetriever workspaceReader = new KnowledgeRetriever(view, statisticsView,
                viewStatistics, statisticsIndex, floor, bindings);
        KnowledgeRetriever supportReader = new KnowledgeRetriever(restricted, statisticsView,
                restrictedStatistics, statisticsIndex, floor, bindings);
        KnowledgeRetriever.Relevance workspaceRelevance = workspaceReader.relevance(asked);
        KnowledgeRetriever.Relevance supportRelevance = supportReader.relevance(asked);

        String bestClaimId = workspaceRelevance.bestClaimId();
        double bestCoverage = workspaceRelevance.bestCoverage();
        // THE SUPPORT'S BEST EVIDENCE, OVER EVERY CLAIM IT HOLDS. The measurement is over
        // the claims the support set holds, not over the ones that cleared the floor: a
        // support set that holds only sub-floor evidence has a best coverage of its own,
        // and a reason that said "reaches 0.000" would describe a number the reader cannot
        // check against the support set's own claims.
        double supportBest = 0.0;
        for (Double coverage : supportRelevance.coverage().values()) {
            supportBest = Math.max(supportBest, coverage);
        }
        List<String> supportClaimIds = restricted.claims().stream().map(Claim::id).toList();
        // A workspace whose own reading reaches no claim at all is answered by the concept
        // bridge, and the bridge reaches a concept's claims regardless of their own coverage
        // — so a support set cannot be shown to carry that evidence, and the reference
        // answers.
        //
        // A TIE IN THE NUMBER IS NOT A TIE IN THE EVIDENCE. The restricted reading's best
        // claim may reach exactly the workspace's best coverage and still be a DIFFERENT
        // claim — and then the restricted answer is anchored on other evidence, which is the
        // degradation the H2 milestone measured (one claim cited where the reference cited
        // three, and the answer still said ANSWERED). The incumbent criterion is therefore
        // the ANCHOR: the support set must hold the claim the workspace's own reading would
        // cite first.
        //
        // The COMPETITOR holds the same two readings and asks a different question of them:
        // not whether the FIRST cited claim is carried, but whether EVERY cited claim is.
        //
        // THE THIRD RULE asks a question of the WORKSPACE rather than of the two readings:
        // what does this task actually need, and does the support set carry it? Its
        // prerequisites are DERIVED here — from the workspace's own reading, by ablation —
        // and the derivation is paid for only when the rule that needs it is the rule that
        // was asked for, so the incumbent's behaviour and its cost are unchanged.
        //
        // THE FOURTH RULE derives its prerequisites from a DIFFERENT place: from the
        // workspace's own RECORDED structure — the inferences it holds — rather than from the
        // reach of the workspace's own reading. The two derivations answer different questions,
        // so the RULE selects the one it needs; nothing is derived for the rules that do not
        // ask for it.
        TaskPrerequisites prerequisites = rule.needsPrerequisites() && derivationEnabled
                ? deriveFor(rule, view, statisticsView, question, level, historical)
                : null;
        Set<String> scopeSources = sourceIds == null || sourceIds.isEmpty()
                ? restricted.sources().stream().map(Source::id).collect(Collectors.toSet())
                : sourceIds;
        ScopeCriterion.Decision decision = rule.judge(workspaceRelevance, supportRelevance,
                supportBest, floor, prerequisites, scopeSources);
        return new ScopeAssessment(decision.applicable(), decision.reason(), rule, bestClaimId,
                bestCoverage, supportBest, supportClaimIds, supportRelevance.relevantClaimIds(),
                workspaceRelevance.relevantClaimIds(), decision.missingClaimIds(),
                prerequisites);
    }

    /**
     * Derives what a task cannot be done without, from the workspace's own reading of it.
     *
     * <p><b>What this is.</b> The evidence a task requires, derived <b>experimentally</b>: by
     * <b>leave-one-source-out ablation</b> of the workspace's own reading. A source is
     * necessary when the reading cannot reproduce the answer without it, and a claim of a
     * necessary source is a requirement when no other necessary source states the same
     * thing.</p>
     * <p><b>What it is not.</b> It is not a relevance ranking, not a confidence number, not a
     * provenance rule and not an applicability decision. It carries the provenance of every
     * requirement and never judges a requirement by it, and it says nothing about whether a
     * competence may serve the task at all.</p>
     *
     * @param view        the view the question is asked over
     * @param statistics  the view whose claims define the relevance statistics; null means the
     *                    view itself
     * @param question    the question
     * @param level       the abstraction level the answer would be asked for
     * @param historical  whether the reading would be a historical one
     * @return the task's prerequisites
     */
    public synchronized TaskPrerequisites derivePrerequisites(KnowledgeSnapshot view,
            KnowledgeSnapshot statistics, String question, AbstractionLevel level,
            boolean historical) {
        return new TaskPrerequisiteDerivation(this).derive(view, statistics, question, level,
                historical);
    }

    /**
     * Derives what a task's ANSWER depends on, from the workspace's own recorded structure.
     *
     * <p><b>What this is.</b> The task's necessary evidence read from the inferences the
     * workspace holds, and not from the reach of the workspace's own reading: a claim the answer
     * carries that no inference depends upon is evidence and not a requirement, and a premise the
     * reading never reached is still a requirement, because the conclusion rests on it.</p>
     *
     * @param view        the view the question is asked over
     * @param statistics  the view whose claims define the relevance statistics; null means the
     *                    view itself
     * @param question    the question
     * @param level       the abstraction level the answer would be asked for
     * @param historical  whether the reading would be a historical one
     * @return the task's answer dependency
     */
    public synchronized TaskPrerequisites deriveAnswerDependency(KnowledgeSnapshot view,
            KnowledgeSnapshot statistics, String question, AbstractionLevel level,
            boolean historical) {
        return new AnswerDependencyDerivation(this, invalidationReportingEnabled)
                .derive(view, statistics, question, level, historical);
    }

    /**
     * The derivation a rule asks for.
     *
     * <p><b>Why the rule selects it.</b> The rules that need the task's prerequisites ask two
     * different questions of the workspace, and the two derivations answer two different
     * questions: the ablation asks what the workspace's own <b>reading</b> would lose, and the
     * answer-dependency asks what the <b>answer</b> rests on according to the workspace's own
     * recorded inferences. A rule that needs one is never given the other, and a rule that needs
     * neither is never charged for either.</p>
     *
     * @param rule       the rule the derivation is made for
     * @param view       the view the question is asked over
     * @param statistics the view whose claims define the relevance statistics
     * @param question   the question
     * @param level      the abstraction level the answer would be asked for
     * @param historical whether the reading would be a historical one
     * @return the task's prerequisites
     */
    TaskPrerequisites deriveFor(ScopeCriterion rule, KnowledgeSnapshot view,
            KnowledgeSnapshot statistics, String question, AbstractionLevel level,
            boolean historical) {
        if (rule == ScopeCriterion.ANSWER_DEPENDENCY) {
            return new AnswerDependencyDerivation(this, invalidationReportingEnabled)
                    .derive(view, statistics, question, level, historical);
        }
        return new TaskPrerequisiteDerivation(this).derive(view, statistics, question, level,
                historical);
    }

    /**
     * The workspace as the named sources read it.
     *
     * <p>Only claims introduced by a selected source are in this view.
     * Evidence must also belong to a selected source. The original rules
     * identify dependencies outside the view. Only proofs that still have
     * their premises may support an answer. The archive is unchanged.</p>
     *
     * <p><b>A claim that no source introduced is in no support set.</b> A claim may name no
     * introducing source at all, and a support set never names it — so the restricted view
     * leaves it out. The check is written out rather than left to the set: an IMMUTABLE set
     * (the immutable copy of a support set, for instance) throws when it is asked about a null
     * key, and a workspace that holds such a claim would make the restriction throw instead of
     * reading. The outcome is the one the null-tolerant set gave: the claim is not in the
     * restricted view.</p>
     *
     * @param snapshot  the workspace as it is
     * @param sourceIds the sources the workspace may be read as
     * @return the restricted snapshot
     */
    private KnowledgeSnapshot restrictedTo(KnowledgeSnapshot snapshot, Set<String> sourceIds) {
        List<Source> sources = snapshot.sources().stream()
                .filter(source -> source.id() != null && sourceIds.contains(source.id()))
                .toList();
        List<Claim> claims = snapshot.claims().stream()
                .filter(claim -> claim.introducedBySourceId() != null
                        && sourceIds.contains(claim.introducedBySourceId()))
                .toList();
        Set<String> claimIds = claims.stream().map(Claim::id).collect(Collectors.toSet());
        Set<String> conceptIds = claims.stream()
                .map(Claim::conceptId)
                .filter(conceptId -> conceptId != null && !conceptId.isBlank())
                .collect(Collectors.toSet());
        List<Concept> concepts = snapshot.concepts().stream()
                .filter(concept -> conceptIds.contains(concept.id()))
                .toList();
        List<Evidence> evidence = snapshot.evidence().stream()
                .filter(row -> claimIds.contains(row.claimId()) && sourceIds.contains(row.sourceId()))
                .toList();
        List<Representation> representations = snapshot.representations().stream()
                .filter(row -> conceptIds.contains(row.conceptId()))
                .toList();
        var view = new KnowledgeSnapshot(snapshot.workspaceId(), snapshot.workspaceName(),
                concepts, sources, claims, evidence, representations,
                snapshot.prerequisites(), snapshot.revisions(), snapshot.derivations(),
                snapshot.contradictions(), snapshot.goals(), snapshot.exportedAt());
        return SourceRevisionView.withCurrentProofs(snapshot, view);
    }

    /**
     * Persists the last turn of the conversation.
     *
     * <p>The turns that fall out of the working memory are MARKED, not
     * deleted: the mission's §8 forbids destroying the historical
     * evidence, and the record of what was asked and how it was classified
     * is evidence.
     *
     * @param workspaceId the workspace
     * @param context the conversation
     */
    private void persistTurn(String workspaceId, DialogueContext context) {
        List<DialogueContext.Turn> turns = context.turns();
        if (turns.isEmpty()) {
            return;
        }
        DialogueContext.Turn last = turns.get(turns.size() - 1);
        store().recordDialogueTurn(workspaceId, last);
        store().forgetOldDialogueTurns(workspaceId, DialogueContext.MAXIMUM_TURNS);
    }

    /**
     * The answer says which language the knowledge is in.
     *
     * <p>The mission's §6 asks for a multilingual generation. The honest
     * version of that, with the knowledge in one language and the question
     * in another, is to SAY SO: the answer is written in the language the
     * workspace holds, and a question in another language is told that.
     *
     * <p>What the system does not do is substitute the terms of a lexicon
     * into the answer text. A word-by-word substitution of a few hundred
     * terms produces a text that reads as though it were translated and is
     * not — and the mission's §6 warns that a translation is not evidence
     * that two propositions are equivalent. A note is honest; a
     * substituted answer is not.
     */
    private Answer applyLanguageNote(String question, Answer answer) {
        String questionLanguage = TextProfiles.detect(question);
        if (!answer.answered() || "unknown".equals(questionLanguage)) {
            return answer;
        }
        String knowledgeLanguage = knowledgeLanguage();
        if (knowledgeLanguage.equals(questionLanguage)) {
            return answer;
        }
        return new Answer(answer.question(), answer.level(), answer.answered(),
                answer.abstentionReason(), answer.statement(), answer.supportScore(),
                answer.support(), answer.concepts(), answer.claims(), answer.sources(),
                withNote(answer.limitations(),
                        ResponseFrame.template(questionLanguage,
                                "The question is in {question} and the knowledge is in {knowledge}.",
                                Map.of("question", questionLanguage,
                                        "knowledge", knowledgeLanguage))
                                + " The terms are bridged by the bilingual lexicon, which says "
                                + "which WORDS name the same thing; it does not translate the "
                                + "answer."),
                answer.gaps(), answer.unmatchedTerms(), answer.premise());
    }

    /**
     * The language the workspace's knowledge is in.
     *
     * <p>Detected from the knowledge itself, and reported as unknown when
     * the detection is not decisive.
     */
    public String knowledgeLanguage() {
        StringBuilder text = new StringBuilder();
        KnowledgeSnapshot snapshot = workspace(DEFAULT_WORKSPACE);
        for (Claim claim : snapshot.claims()) {
            text.append(claim.proposition()).append(' ');
        }
        String detected = TextProfiles.detect(text.toString());
        return "unknown".equals(detected) ? "en" : detected;
    }

    /**
     * What happens when the user corrects the system.
     *
     * <p>The mission's §5: "if the user corrects an answer, the system
     * re-evaluates affected knowledge and updates internal models" — and
     * never overwrites it. The re-evaluation here is the refinement path,
     * which supersedes the claim and records a new one with its evidence;
     * it cannot happen without the user's correction and its evidence, so
     * the system's answer names the claims that are open to correction and
     * asks for the corrected statement.
     *
     * <p>Nothing is overwritten here: the claims are named, and the
     * knowledge changes only when the correction arrives with evidence.
     */
    private Answer applyCorrection(DialogueContext context, String question, Answer answer) {
        if (!DialogueAct.isCorrection(question)) {
            return answer;
        }
        List<String> claimIds = context.lastTurnClaimIds();
        if (claimIds.isEmpty()) {
            return answer;
        }
        List<String> gaps = new ArrayList<>(answer.gaps());
        gaps.add("The correction names " + claimIds.size() + " claim(s) of the previous answer: "
                + String.join(", ", claimIds) + ". A correction needs the corrected statement AND "
                + "the evidence for it; until both arrive, the claims stand unchanged and nothing "
                + "is overwritten.");
        // The answer is NOT a knowledge answer: the system did not answer a
        // question, it asked for the correction's evidence. Saying so is
        // honest; answering the question anyway would be answering a
        // question the user did not ask.
        return new Answer(answer.question(), answer.level(), false,
                "The user corrected the previous answer. The affected claims are named, and "
                        + "nothing is overwritten until the correction and its evidence arrive.",
                "", answer.supportScore(), answer.support(), answer.concepts(), answer.claims(),
                answer.sources(), answer.limitations(), gaps, answer.unmatchedTerms());
    }

    /** The limitations with one more note. */
    private List<String> withNote(List<String> limitations, String note) {
        List<String> extended = new ArrayList<>(limitations);
        extended.add(note);
        return extended;
    }

    /**
     * The conversation of a workspace.
     *
     * <p>The mission's §6 asks for a bounded PERSISTED conversation
     * history. The context is bounded in the number of turns and in the
     * number of concepts each turn keeps, and it is now PERSISTED: the
     * first time a workspace's context is asked for, the turns the store
     * holds are loaded into it, so a restart does not lose the referent
     * that "explain this in more detail" depends on.
     *
     * <p>The store's own {@code asked_question} table remains the durable
     * record of what was asked and whether the workspace could answer it.
     */
    public synchronized DialogueContext context(String workspaceId) {
        // CONCEPT-TO-ACTION: the method is synchronized for the same reason ask() is. The
        // mapping function below runs INSIDE the map's own lock, and it calls store(),
        // which takes the workbench's monitor. A second thread that reached the map
        // without the monitor would hold the map's lock and wait for the monitor while
        // the asking thread held the monitor and waited for the map's lock — the two
        // orders are a deadlock. One lock order: the workbench's monitor, then the map.
        return contexts.computeIfAbsent(workspaceId, key -> {
            DialogueContext context = new DialogueContext(key);
            context.load(store().dialogueTurns(workspaceId, DialogueContext.MAXIMUM_TURNS));
            return context;
        });
    }

    /**
     * Applies the demand analysis to a retrieved answer.
     *
     * <p>Three of the four demands are refusals, each with its reason; the
     * fourth — an ambiguous question — becomes a clarification, because the
     * mission's §6 says an ambiguous request should ask rather than guess.
     */
    /**
     * The premise of the question is checked against the workspace.
     *
     * <p><b>RECON-W42.5.</b> A question that asserts a premise - "Since X, ..." -
     * asks its question UNDER that premise. Answering it as if the premise
     * held would take the premise for granted, and the premise is the part
     * the user may have got wrong.
     *
     * <p><b>EPISTEMIC-INTEGRITY P0.1.</b> The check used to have ONE outcome: the workspace
     * contradicted the premise and the question was refused. It has five now, and only one of
     * them refuses. A premise the workspace supports lets the question be answered; a premise
     * the workspace denies is refused, and the refusal NAMES the claim and the source that
     * deny it; a premise the workspace knows nothing about is reported as unsupported and the
     * question still proceeds, because an absence of evidence is not a refutation; a corpus
     * that holds accounts on both sides is reported as a conflict with both sides, and the
     * system does not decide between them; and a question that admits several readings is
     * reported with its readings, not merged into one answer.
     *
     * <p>The disposition is a field of the answer of its own. It is not the answer's epistemic
     * status, not a limitation and not a refusal reason, and a caller that wants to know what
     * the workspace made of the premise reads it there.
     *
     * @param answer the answer the retrieval produced
     * @param question the question as the user wrote it
     * @param workspaceId the workspace the question is addressed to
     * @param snapshot the workspace
     * @return the answer, carrying the disposition
     */
    private Answer applyPremise(Answer answer, String question, KnowledgeSnapshot snapshot) {
        PremiseSemantics.Disposition disposition =
                PremiseSemantics.resolve(snapshot, question, answer.claims());
        boolean nothingToReport = disposition.status() == PremiseSemantics.Status.NO_PREMISE
                && disposition.conflicts().isEmpty()
                && disposition.readings().isEmpty();
        if (nothingToReport) {
            // There is no premise and nothing to say about one. The disposition is still
            // carried, so that a caller can read what the workspace made of the question
            // without having to infer it from the absence of a note.
            return new Answer(answer.question(), answer.level(), answer.answered(),
                    answer.abstentionReason(), answer.statement(), answer.supportScore(),
                    answer.support(), answer.concepts(), answer.claims(), answer.sources(),
                    answer.limitations(), answer.gaps(), answer.unmatchedTerms(), disposition);
        }
        // MINOR-3: the premise's disposition is a field of its own and does NOT go into the
        // limitations. The limitations say what the ANSWER does not establish; the disposition
        // says what the workspace made of the PREMISE, and the two are different statements
        // about different things.
        List<String> limitations = answer.limitations();
        if (!disposition.refuses()) {
            // The premise is not denied, so the question is answered. What the workspace makes
            // of the premise is reported, and the answer keeps its own status.
            return new Answer(answer.question(), answer.level(), answer.answered(),
                    answer.abstentionReason(), answer.statement(), answer.supportScore(),
                    answer.support(), answer.concepts(), answer.claims(), answer.sources(),
                    limitations, answer.gaps(), answer.unmatchedTerms(), disposition);
        }
        PremiseAssessment.EvidenceRef denial = denialOf(disposition);
        String reason = "The premise of the question is contradicted by the workspace: \""
                + disposition.premise() + "\".";
        if (denial != null) {
            reason = reason + " The claim \"" + denial.proposition() + "\" (claim "
                    + denial.claimId() + ", source " + denial.sourceId()
                    + (denial.sourceTitle() == null ? "" : ", \"" + denial.sourceTitle() + "\"")
                    + ") denies it, so answering the question under that premise would take it "
                    + "for granted.";
        }
        return new Answer(answer.question(), answer.level(), false, reason, "",
                answer.supportScore(), answer.support(), answer.concepts(), answer.claims(),
                answer.sources(), limitations, answer.gaps(), answer.unmatchedTerms(), disposition);
    }

    /**
     * The evidence that denies the premise, or null when none of it does.
     *
     * @param disposition the disposition
     * @return the denying evidence
     */
    private static PremiseAssessment.EvidenceRef denialOf(PremiseSemantics.Disposition disposition) {
        for (PremiseAssessment.EvidenceRef reference : disposition.evidence()) {
            if ("CONTRADICTS".equals(reference.relation())) {
                return reference;
            }
        }
        return null;
    }

    private Answer applyDemand(Answer answer, QuestionDemand.Analysis demand) {
        if (demand.kind() == QuestionDemand.Kind.KNOWLEDGE
                && demand.demandCoverage() >= QuestionDemand.MINIMUM_DEMAND_COVERAGE) {
            return answer;
        }
        // THE QUANTITY BOUNDARY (W51 §6).
        //
        // A question that asks for a number is answered only when the
        // evidence states one. The W50 evaluation measured that the
        // retrieval's coverage floor cannot make that distinction — the
        // unanswerable "How many tonnes of basalt are produced each year
        // by the Mid-Atlantic Ridge?" cleared the floor with 0.288 — and
        // that the workspace then answered a question about a tonnage it
        // never read. The threshold is named, it is in EpistemicPolicy, and
        // it says which of the two things the workspace does not have: the
        // number.
        if (demand.kind() == QuestionDemand.Kind.QUANTITY) {
            int stated = QuestionDemand.quantityEvidence(answer.claims());
            if (stated >= EpistemicPolicy.MINIMUM_QUANTITY_EVIDENCE) {
                return answer;
            }
            String reason = "the question asks for a measured quantity, and none of the "
                    + answer.claims().size() + " claim(s) this workspace holds about it states "
                    + "one: a description of the subject is not a measurement of it, and the "
                    + "question is not answered from one";
            List<String> limitations = new ArrayList<>(answer.limitations());
            limitations.add(reason);
            if (!answer.unmatchedTerms().isEmpty()) {
                limitations.add("Not covered by the workspace: "
                        + String.join(", ", answer.unmatchedTerms()));
            }
            return new Answer(answer.question(), answer.level(), false, reason, "",
                    answer.supportScore(), answer.support(), answer.concepts(),
                    List.of(), List.of(), limitations, answer.gaps(), answer.unmatchedTerms());
        }
        if (demand.kind() == QuestionDemand.Kind.AMBIGUOUS) {
            List<String> limitations = new ArrayList<>(answer.limitations());
            limitations.add(demand.reason());
            limitations.add(demand.clarification());
            return new Answer(answer.question(), answer.level(), false,
                    demand.reason() + " The system asks rather than guesses: "
                            + demand.clarification(),
                    "", answer.supportScore(), answer.support(), answer.concepts(),
                    List.of(), List.of(), limitations, answer.gaps(),
                    answer.unmatchedTerms());
        }
        String reason = demand.kind() == QuestionDemand.Kind.KNOWLEDGE
                ? "The workspace covers only " + Math.round(demand.demandCoverage() * 100)
                        + "% of the question's content terms, and a question the workspace does "
                        + "not cover is not one to guess at."
                : demand.reason();
        List<String> limitations = new ArrayList<>(answer.limitations());
        limitations.add(reason);
        if (demand.kind() == QuestionDemand.Kind.KNOWLEDGE
                && !demand.unmatchedTerms().isEmpty()) {
            limitations.add("Not covered by the workspace: "
                    + String.join(", ", demand.unmatchedTerms()));
        }
        // W51 §6 — A REFUSAL CITES NOTHING.
        //
        // The W50 evaluation measured that an abstention still carried the
        // claims and the source document the retrieval had found: the
        // workspace knew what it did not know and answered anyway. A
        // refusal that carries its evidence is not a refusal — it is an
        // answer with the statement taken away. The refusal names the
        // uncovered terms and cites nothing.
        return new Answer(answer.question(), answer.level(), false, reason,
                "", answer.supportScore(), answer.support(), answer.concepts(),
                List.of(), List.of(), limitations, answer.gaps(),
                answer.unmatchedTerms());
    }

    /** What the workspace does not know. */
    public KnowledgeGapDetector gapDetector(String workspaceId) {
        return new KnowledgeGapDetector(workspace(workspaceId));
    }

    /**
     * Grade one answer and record the outcome.
     *
     * @return the outcome that was recorded
     */
    public synchronized AssessmentOutcome assess(String workspaceId, String itemId, String answer,
                                    double claimedConfidence, String sessionId) {
        AssessmentDataset dataset = dataset(workspaceId);
        AssessmentItem item = dataset.items().stream()
                .filter(i -> i.id().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No assessment item " + itemId));

        double score = AssessmentGrader.score(item, answer);
        boolean correct = AssessmentGrader.isCorrect(item, answer);
        AssessmentOutcome outcome = new AssessmentOutcome(itemId, correct, score, claimedConfidence,
                answer, sessionId == null ? "default" : sessionId, clock.millis(),
                item.heldOut());
        store().recordOutcome(workspaceId, item, outcome);
        // The state machine reconciles after every outcome: this is the
        // moment the evidence changed, so this is the moment a capability
        // can advance or regress.
        reconcileLearningStates(workspaceId, outcome.itemId());
        return outcome;
    }

    /**
     * Reconciles the recorded learning states with the evidence and records
     * the transitions.
     *
     * <p>The computed state is the reading of the evidence now; the recorded
     * state is the reading last time. Where they differ, the capability
     * moved, and the move is written down with its cause — including a
     * regression, which is recorded as a regression and never erased.
     *
     * @param workspaceId the workspace to reconcile
     * @param causeId the outcome that caused the reconciliation, or null
     * @return the transitions that happened
     */
    @io.matrix.auditor.ArticleIPermitted(value = "the timestamp of a recorded learning-state "
            + "transition; it records WHEN the reconciliation ran, and the stage the capability "
            + "moved to is decided by the evidence and not by the clock")
    public List<LearningTransition> reconcileLearningStates(String workspaceId, String causeId) {
        List<LearningState> computed = learningStates(workspaceId);
        Map<String, LearningState> recorded = store().recordedLearningStates(workspaceId);
        Map<String, LearningState> current = new LinkedHashMap<>();
        for (LearningState state : computed) {
            current.put(LearningStateMachine.key(state.conceptId(), state.dimension()), state);
        }
        String occurredAt = java.time.Instant.now().toString();
        List<LearningTransition> transitions =
                new LearningStateMachine().reconcile(workspaceId, computed, recorded, causeId,
                        occurredAt);
        if (!transitions.isEmpty() || !current.equals(recorded)) {
            store().recordLearningStates(workspaceId, current, transitions);
        }
        return transitions;
    }

    /** The conversations of the workspaces. */
    /**
     * The dialogue contexts, by workspace.
     *
     * <p>CONCEPT-TO-ACTION: the map is written by {@link #context(String)}, which the
     * asking path reaches, and the HTTP surface can receive two questions at once. A plain
     * {@link LinkedHashMap} threw {@link java.util.ConcurrentModificationException} under
     * that load, so the map is concurrent.</p>
     */
    private final Map<String, DialogueContext> contexts = new java.util.concurrent.ConcurrentHashMap<>();

    /** The recorded transitions of a workspace, oldest first. */
    public List<LearningTransition> learningTransitions(String workspaceId) {
        return store().learningTransitions(workspaceId);
    }

    /**
     * The store, for the acquisition's stages that need it.
     *
     * <p>RECON-W42.7. The validation stage of the acquisition runs against
     * the store, so that the importer and the workbench can both call it.
     *
     * @return the store
     */
    public KnowledgeStore storeForValidation() {
        return store();
    }

    /**
     * Imports a document into a workspace.
     *
     * <p>RECON-W42.7. The workbench exposes the import so that the
     * acquisition does not need the store itself.
     *
     * @param workspaceId the workspace
     * @param path the document
     * @param declaredLanguage the declared language, or null
     * @return what the import did
     */
    public io.matrix.knowledge.acquisition.DocumentImporter.ImportResult importDocument(
            String workspaceId, java.nio.file.Path path, String declaredLanguage) {
        return importDocument(workspaceId, path, path.getFileName().toString(), declaredLanguage);
    }

    /**
     * Imports a document into a workspace, under a known file name.
     *
     * @param workspaceId the workspace
     * @param path the document
     * @param filename the name the document was uploaded under
     * @param declaredLanguage the declared language, or null
     * @return what the import did
     */
    public io.matrix.knowledge.acquisition.DocumentImporter.ImportResult importDocument(
            String workspaceId, java.nio.file.Path path, String filename, String declaredLanguage) {
        return importWithAssessment(workspaceId, path, filename, declaredLanguage).document();
    }

    public record DocumentPreparation(DocumentImporter.ImportResult document,
                                      AssessmentGenerator.Result assessment) {
        public boolean ready() {
            return assessment != null;
        }
    }

    /** A failure after import leaves the document and pending revision intact. */
    public synchronized DocumentPreparation importWithAssessment(String workspaceId, Path path,
                                                                  String filename, String declaredLanguage) {
        try {
            var document = new DocumentImporter(store())
                    .importDocument(workspaceId, path, filename, declaredLanguage, true);
            try {
                return new DocumentPreparation(document, generateAssessment(workspaceId));
            } catch (RuntimeException failure) {
                System.getLogger(KnowledgeWorkbench.class.getName()).log(System.Logger.Level.WARNING,
                        INCOMPLETE + " (" + failure.getClass().getSimpleName() + ")");
                return new DocumentPreparation(document.withWarning(INCOMPLETE), null);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to import the document " + path, e);
        }
    }

    /**
     * Validates a workspace: the claims that several independent sources
     * state are promoted, and the duplicates are superseded.
     *
     * @param workspaceId the workspace
     * @return what the validation did
     */
    public io.matrix.knowledge.acquisition.ClaimValidator.Result validate(String workspaceId) {
        return io.matrix.knowledge.acquisition.ClaimValidator.validate(this, workspaceId);
    }

    /**
     * Writes the claims and the evidence of a validation.
     *
     * <p>RECON-W42.7. The validation stage of the acquisition changes the
     * claims' statuses and adds the evidence of the sources that state
     * them. The store's rules still hold: a claim that asserts an
     * established status must carry the evidence for it, and the change
     * is atomic.
     *
     * @param workspaceId the workspace
     * @param claims the claims with their new statuses
     * @param evidence the evidence that was added
     */
    public void applyValidated(String workspaceId, List<Claim> claims, List<Evidence> evidence) {
        store().applyChanges(workspaceId, new KnowledgeChanges(List.of(), claims, evidence,
                List.of(), List.of()));
    }

    // ── W43.2: the counterexample cycle ──────────────────────────────────────
    //
    // The mission's §5 scenario, in one place: an example, a counterexample,
    // the question of whether the claim still holds, and the refinement that
    // follows. What the system does and does not decide is stated in
    // ADR-W43-01 and in ClaimAssessor; what is decided here is only the
    // bookkeeping, and the bookkeeping is what makes the history survive a
    // restart.

    /**
     * Records an example against a claim, or a counterexample against it.
     *
     * <p>An example is a situation in which the claim HOLDS; a counterexample
     * is a situation in which it does not. Either is stored as a
     * {@link Source} of kind {@link SourceKind#OBSERVATION} — because that
     * is what it is — together with the evidence link that says how it
     * bears on the claim.
     *
     * <p><b>Where the condition lives.</b> The condition under which the
     * observation was made is the source's {@code locator}: for an
     * observation, the locator is where and under what it was seen. When the
     * observer records no condition, the assessor says that it cannot read
     * the counterexample against the claim's scope — rather than guessing
     * which of the six explanations applies.
     *
     * @param workspaceId the workspace
     * @param claimId the claim the example bears on
     * @param observation what was observed
     * @param condition the conditions under which it was observed, or null
     * @param contradicts whether the observation contradicts the claim
     * @return the evidence link that was recorded
     */
    public Evidence recordExample(String workspaceId, String claimId, String observation,
                                  String condition, boolean contradicts) {
        Claim claim = claimById(workspaceId, claimId);
        String excerpt = observation == null || observation.isBlank()
                ? "an observation was recorded without its text"
                : observation.strip();
        String sourceId = "obs-" + java.util.UUID.randomUUID();
        Source source = new Source(sourceId, workspaceId, SourceKind.OBSERVATION,
                contradicts ? "a counterexample" : "an example",
                condition,
                OBSERVATION_AUTHORITY, OBSERVATION_FRESHNESS,
                excerpt, recordedAt(), contentHash(excerpt), null, null, "observation");
        Evidence evidence = new Evidence("evd-" + java.util.UUID.randomUUID(), workspaceId,
                claimId, sourceId,
                contradicts ? EvidenceRelation.CONTRADICTS : EvidenceRelation.EXEMPLIFIES,
                excerpt, OBSERVATION_EVIDENCE_QUALITY, recordedAt());
        store().applyChanges(workspaceId, new KnowledgeChanges(List.of(source), List.of(),
                List.of(evidence), List.of(), List.of()));
        return evidence;
    }

    /**
     * Records an observation as a first-class CASE, with the conditions it was made under.
     *
     * <p>W44. {@link #recordExample} writes the observation as a source plus an evidence link,
     * and the conditions live in the source's locator. That was enough while the conditions were
     * free text attached to a claim. The cognitive kernel needs more: a case is what makes a
     * PREDICTION distinguishable from an OBSERVATION, because the case carries the conditions
     * and the outcome, and a prediction carries only what was expected.
     *
     * <p>W45.0 changed the WRITE. The W44 version wrote the source and the evidence through
     * the transactional {@code applyChanges}, then the case, then the link from the evidence to
     * the case — three separately committed operations. A process that died between them left a
     * half-written observation: evidence with no case, a case with no evidence, a link to
     * nothing. The write is now ONE transaction, so an observation is either wholly there or
     * wholly absent.</p>
     *
     * <p>W45.0 also added the DISPOSITION. The observation carries what it may be believed for:
     * eligible model data, an unresolved conflict, an observation accepted by a review, or one
     * rejected by a review. The disposition is written in the same transaction, so a case can
     * never exist without the record of what it is allowed to do to the model.</p>
     *
     * @param workspaceId the workspace
     * @param claimId the claim the observation bears on
     * @param observation what was observed
     * @param condition the conditions under which it was observed
     * @param contradicts whether the observation contradicts the claim
     * @param caseId the id of the case to record
     * @return the evidence link that was recorded
     */
    public Evidence recordObservation(String workspaceId, String claimId, String observation,
                                      String condition, boolean contradicts, String caseId) {
        return recordObservation(workspaceId, claimId, observation, condition, contradicts, caseId,
                contradicts ? ObservationDisposition.UNRESOLVED : ObservationDisposition.ELIGIBLE,
                contradicts ? "the observation contradicts the model and is held as an unresolved "
                        + "conflict" : "the observation is ordinary model data");
    }

    /**
     * W45.0 — records an observation with an explicit disposition, in one transaction.
     *
     * @param workspaceId the workspace
     * @param claimId the claim the observation bears on
     * @param observation what was observed
     * @param condition the conditions under which it was observed
     * @param contradicts whether the observation contradicts the claim
     * @param caseId the id of the case to record
     * @param disposition what the observation may be believed for
     * @param reason why it is in that disposition
     * @return the evidence link that was recorded
     */
    public Evidence recordObservation(String workspaceId, String claimId, String observation,
                                      String condition, boolean contradicts, String caseId,
                                      ObservationDisposition disposition, String reason) {
        return recordObservation(workspaceId, claimId, observation, condition, contradicts, caseId,
                disposition, reason, null, null);
    }

    /**
     * W45.1 — records an observation with the episode and the signal it belongs to.
     *
     * <p>The occurrence of an observation is the ACT of observing, and an act belongs to an
     * episode and answers a signal. When the caller knows them, they are written with the
     * observation, so that the record says which act this was and not only which fact.</p>
     *
     * @param workspaceId the workspace
     * @param claimId the claim the observation bears on
     * @param observation what was observed
     * @param condition the conditions under which it was observed
     * @param contradicts whether the observation contradicts the claim
     * @param caseId the id of the case to record
     * @param disposition what the observation may be believed for
     * @param reason why it is in that disposition
     * @param episodeId the episode the observation belongs to, when it is known
     * @param signalId the signal that produced the observation, when it is known
     * @return the evidence link that was recorded
     */
    public Evidence recordObservation(String workspaceId, String claimId, String observation,
                                      String condition, boolean contradicts, String caseId,
                                      ObservationDisposition disposition, String reason,
                                      String episodeId, String signalId) {
        return recordObservation(workspaceId, claimId, observation, condition, contradicts, caseId,
                disposition, reason, episodeId, signalId, null, null, null);
    }

    /**
     * CRJ-01-EA.1 — records an observation with identifiers the caller has already minted, and
     * says what the case stands as.
     *
     * <p><b>Why the caller may mint the identifiers.</b> The occurrence of an observation is
     * identified by its evidence link, and an independent measurement has to be BOUND to the
     * occurrence it is about BEFORE the occurrence is written: a verdict that arrives after
     * the fact cannot undo what the fact already did to the model. The caller therefore mints
     * the evidence id first, derives the occurrence id from it, asks its independent channel
     * what it measures, and only then writes the occurrence and the verdict together. The
     * identifiers are derived, not invented: they are digests of the episode, the assignment
     * and the case, so the same act of observing always has the same identity and a replayed
     * request writes the same occurrence rather than a second one.</p>
     *
     * <p><b>Why the case projection is separate.</b> An occurrence-level verdict must not
     * condemn the case: the case is the identity of the fact and the verdict is about one act
     * of observing it.</p>
     *
     * @param workspaceId    the workspace
     * @param claimId        the claim the observation bears on
     * @param observation    what was observed
     * @param condition      the conditions under which it was observed
     * @param contradicts    whether the observation contradicts the claim
     * @param caseId         the id of the case to record
     * @param disposition    what the observation may be believed for
     * @param reason         why
     * @param episodeId      the episode the observation belongs to, when it is known
     * @param signalId       the signal that produced the observation, when it is known
     * @param evidenceId     the identifier of the evidence link, or null to mint one
     * @param sourceId       the identifier of the source, or null to mint one
     * @param caseProjection what the case stands as, or null for the legacy behaviour
     * @return the evidence link that was recorded
     */
    public Evidence recordObservation(String workspaceId, String claimId, String observation,
                                      String condition, boolean contradicts, String caseId,
                                      ObservationDisposition disposition, String reason,
                                      String episodeId, String signalId, String evidenceId,
                                      String sourceId, ObservationDisposition caseProjection) {
        return recordObservation(workspaceId, claimId, observation, condition, contradicts, caseId,
                disposition, reason, episodeId, signalId, evidenceId, sourceId, caseProjection, null);
    }

    /**
     * CRJ-01-EA.1 — records an observation together with the CIRCUMSTANCES it was made in.
     *
     * <p><b>Why the circumstances are written with the occurrence.</b> A measurement is judged
     * against the context of the occurrence it is about, and the context must come from the
     * durable record of the ACT, not from the submission that asks to be judged against it.
     * The assignment that was observed, the epoch, the environment and the revision of the
     * model that was in force are facts about the observation, known when it happened.</p>
     *
     * @param workspaceId    the workspace
     * @param claimId        the claim the observation bears on
     * @param observation    what was observed
     * @param condition      the conditions under which it was observed
     * @param contradicts    whether the observation contradicts the claim
     * @param caseId         the id of the case to record
     * @param disposition    what the observation may be believed for
     * @param reason         why
     * @param episodeId      the episode the observation belongs to, when it is known
     * @param signalId       the signal that produced the observation, when it is known
     * @param evidenceId     the identifier of the evidence link, or null to mint one
     * @param sourceId       the identifier of the source, or null to mint one
     * @param caseProjection what the case stands as, or null for the legacy behaviour
     * @param binding        the circumstances the observation was made in, or null when the
     *                       caller has none to declare
     * @return the evidence link that was recorded
     */
    public Evidence recordObservation(String workspaceId, String claimId, String observation,
                                      String condition, boolean contradicts, String caseId,
                                      ObservationDisposition disposition, String reason,
                                      String episodeId, String signalId, String evidenceId,
                                      String sourceId, ObservationDisposition caseProjection,
                                      OccurrenceBinding binding) {
        Claim claim = claimById(workspaceId, claimId);
        String excerpt = observation == null || observation.isBlank()
                ? "an observation was recorded without its text"
                : observation.strip();
        String conditions = condition == null ? "" : condition.strip();
        String resolvedSourceId = sourceId == null || sourceId.isBlank()
                ? "obs-" + java.util.UUID.randomUUID() : sourceId;
        Source source = new Source(resolvedSourceId, workspaceId, SourceKind.OBSERVATION,
                contradicts ? "a counterexample" : "an example",
                conditions,
                OBSERVATION_AUTHORITY, OBSERVATION_FRESHNESS,
                excerpt, recordedAt(), contentHash(excerpt), null, null, "observation");
        String resolvedEvidenceId = evidenceId == null || evidenceId.isBlank()
                ? "evd-" + java.util.UUID.randomUUID() : evidenceId;
        Evidence evidence = new Evidence(resolvedEvidenceId, workspaceId,
                claimId, resolvedSourceId,
                contradicts ? EvidenceRelation.CONTRADICTS : EvidenceRelation.EXEMPLIFIES,
                excerpt, OBSERVATION_EVIDENCE_QUALITY, recordedAt());
        store().recordObservationOccurrence(workspaceId, source, evidence,
                new Case(caseId, workspaceId, claim.conceptId(), excerpt,
                        conditions, excerpt, resolvedSourceId, Case.Origin.OBSERVED, recordedAt()),
                disposition, reason, episodeId, signalId, recordedAt(), caseProjection, binding);
        return evidence;
    }

    /**
     * W45.1 — records a review's decision about a case.
     *
     * <p>The decision id is the caller's, and it is what makes the review safe to deliver
     * twice: the same decision with the same content is an idempotent no-op, and the same
     * decision id with different content is refused rather than applied. The instants come
     * from the caller as well, because a decision that reads a clock inside itself depends
     * on when it was taken rather than on what was decided (CONSTITUTION Article I).</p>
     *
     * @param workspaceId              the workspace
     * @param caseId                   the canonical case the review is about
     * @param decisionId               the stable identifier of the decision
     * @param disposition              what the case becomes
     * @param reason                   why
     * @param contradictedPredictionId the prediction the observation contradicted, if any
     * @param resolvedBy               who or what decided
     * @param resolvedAt               when it was decided
     * @param modelRevisionId          the model revision that took the observation in, if any
     * @param recordedAt               when the decision was recorded
     * @param requestId                the request the review came from, if known
     */
    public void adjudicateObservation(String workspaceId, String caseId, String decisionId,
                                      ObservationDisposition disposition, String reason,
                                      String contradictedPredictionId, String resolvedBy,
                                      String resolvedAt, String modelRevisionId, String recordedAt,
                                      String requestId) {
        store().adjudicateObservation(ObservationAdjudication.decide(decisionId, workspaceId,
                caseId, disposition, reason, contradictedPredictionId, resolvedBy, resolvedAt,
                modelRevisionId, recordedAt, requestId));
    }

    /**
     * Records a claim that was STATED, with the scope it states.
     *
     * <p>RECON-W43.5. The mission's §5 scenario starts with a claim, and
     * until this wave the only claims that could be stated were the ones a
     * package or a document carried — and a document's claim carries the
     * LOCATION of the span it was read from in its scope column, not a
     * scope in words. So there was no way to state "plants release oxygen
     * during the day, in daylight" and then challenge it with an
     * observation made under a condition that narrows that scope, and the
     * journey had been running the package's first claim instead.
     *
     * <p>The claim enters as CANDIDATE, with the scope it states, and it
     * enters with a source of its own: a stated claim is a human
     * assertion, and the system records who said it, not that it is
     * true.
     *
     * @param workspaceId the workspace
     * @param proposition what is claimed
     * @param scope the scope the claim states, or null
     * @param sourceTitle the title of the source it came from, or null
     * @return the claim that was recorded
     */
    public Claim recordClaim(String workspaceId, String proposition, String scope,
                              String sourceTitle) {
        if (proposition == null || proposition.isBlank()) {
            throw new IllegalArgumentException("a claim needs a proposition");
        }
        String text = proposition.strip();
        String scopeText = scope == null || scope.isBlank() ? null : scope.strip();
        String sourceId = "src-" + java.util.UUID.randomUUID();
        String now = recordedAt();
        Source source = new Source(sourceId, workspaceId, SourceKind.HUMAN_ASSERTION,
                sourceTitle == null || sourceTitle.isBlank() ? "a stated claim" : sourceTitle,
                scopeText, STATED_CLAIM_AUTHORITY, STATED_CLAIM_FRESHNESS, text, now,
                contentHash(text), null, null, "stated");
        Claim claim = new Claim("clm-" + java.util.UUID.randomUUID(), workspaceId,
                "cpt-" + java.util.UUID.randomUUID(), text, scopeText, null,
                ClaimStatus.CANDIDATE, 0.0, 1, sourceId, "stated by the user", "not validated",
                null, null, now, now);
        store().applyChanges(workspaceId, new KnowledgeChanges(List.of(source), List.of(claim),
                List.of(), List.of(), List.of()));
        return claim;
    }

    /**
     * Assesses whether a claim still holds, against the recorded evidence.
     *
     * @param workspaceId the workspace
     * @param claimId the claim
     * @return the reasoning result
     */
    public ClaimAssessment assessClaim(String workspaceId, String claimId) {
        Claim claim = claimById(workspaceId, claimId);
        return ClaimAssessor.assess(workspaceId, claim, store().evidence(workspaceId),
                store().sources(workspaceId));
    }

    /**
     * Accepts a proposed refinement: the claim is narrowed, and BOTH claims
     * and the revision that links them are kept.
     *
     * <p>The original claim is not deleted. It becomes SUPERSEDED, its
     * version goes up, and the revision says what replaced it and why. The
     * mission's §3.7: a refinement must not erase the fact that the earlier
     * model was used and later found insufficient.
     *
     * <p>The refined claim starts as a HYPOTHESIS, because nothing supports
     * it yet: the counterexample shows the GENERAL form is incomplete, and
     * the narrower form was assembled rather than evidenced. The link back to
     * the original is in the revision's target id, and the link forward is
     * in the refined claim's validation method.
     *
     * @param workspaceId the workspace
     * @param claimId the claim being refined
     * @param refinedProposition the narrower proposition
     * @return the revision that was recorded
     */
    public KnowledgeRevision acceptRefinement(String workspaceId, String claimId,
                                              String refinedProposition) {
        if (refinedProposition == null || refinedProposition.isBlank()) {
            throw new IllegalArgumentException("the refined proposition must not be blank");
        }
        Claim original = claimById(workspaceId, claimId);
        ClaimAssessment assessment = assessClaim(workspaceId, claimId);
        String refinedId = "clm-" + java.util.UUID.randomUUID();
        String revisionId = "rev-" + java.util.UUID.randomUUID();

        Claim refined = new Claim(refinedId, workspaceId, original.conceptId(),
                refinedProposition.strip(), original.scope(), original.context(),
                ClaimStatus.HYPOTHESIS, 0.0, 1, original.introducedBySourceId(),
                "narrowed by revision " + revisionId, "accepted by the operator",
                original.warrant(), DerivationStatus.NOT_DERIVED, recordedAt(), recordedAt());
        Claim superseded = new Claim(original.id(), original.workspaceId(), original.conceptId(),
                original.proposition(), original.scope(), original.context(),
                ClaimStatus.SUPERSEDED, original.confidence(), original.version() + 1,
                original.introducedBySourceId(), original.extractionMethod(),
                "superseded by " + refinedId, original.warrant(), original.derivationStatus(),
                original.createdAt(), recordedAt());

        KnowledgeRevision revision = new KnowledgeRevision(revisionId, workspaceId, "claim",
                original.id(), RevisionKind.REFINEMENT,
                "the claim was narrowed to '" + refinedProposition.strip() + "' "
                        + "(refined-claim-id=" + refinedId + ") because "
                        + (assessment.readingReason() == null
                                ? "the recorded evidence demanded a narrower formulation"
                                : assessment.readingReason()),
                List.of("the narrowed proposition: " + refinedProposition.strip()),
                List.of(),
                List.of("the original scope: " + original.scope()),
                assessment.contradicting().stream()
                        .map(ClaimAssessment.EvidenceRef::sourceId).toList(),
                assessment.contradicting().stream()
                        .map(ClaimAssessment.EvidenceRef::evidenceId).toList(),
                recordedAt());

        store().applyChanges(workspaceId, new KnowledgeChanges(List.of(),
                List.of(refined, superseded), List.of(), List.of(), List.of(revision)));
        return revision;
    }

    /**
     * Rejects a proposed refinement: the original claim stands, and the fact
     * that a refinement was considered is kept.
     *
     * @param workspaceId the workspace
     * @param claimId the claim
     * @param reason why the refinement was rejected
     * @return the revision that was recorded
     */
    public KnowledgeRevision rejectRefinement(String workspaceId, String claimId, String reason) {
        Claim original = claimById(workspaceId, claimId);
        String revisionId = "rev-" + java.util.UUID.randomUUID();
        KnowledgeRevision revision = new KnowledgeRevision(revisionId, workspaceId, "claim",
                original.id(), RevisionKind.REJECTED_REFINEMENT,
                "a narrowing of this claim was proposed and rejected; the original stands"
                        + (reason == null || reason.isBlank() ? "" : ": " + reason.strip()),
                List.of(), List.of(original.scope()), List.of(), List.of(), List.of(),
                recordedAt());
        store().applyChanges(workspaceId, new KnowledgeChanges(List.of(), List.of(), List.of(),
                List.of(), List.of(revision)));
        return revision;
    }

    /** The claim of a workspace, by id. */
    private Claim claimById(String workspaceId, String claimId) {
        for (Claim claim : store().claims(workspaceId)) {
            if (claim.id().equals(claimId)) {
                return claim;
            }
        }
        throw new IllegalArgumentException("no claim '" + claimId + "' in workspace '"
                + workspaceId + "'");
    }

    /**
     * The timestamp of a recorded event.
     *
     * <p>It records WHEN and no decision reads it: the audit trail needs the
     * time, and the reasoning needs the evidence, not the clock.
     */
    @io.matrix.auditor.ArticleIPermitted(value = "the timestamp of a recorded observation, "
            + "evidence row or revision; it records WHEN, and no decision reads it")
    private static String recordedAt() {
        return java.time.Instant.now().toString();
    }

    /**
     * The content-hash algorithm of a recorded text.
     *
     * <p>Named, because the string carries digits and the quality gate
     * counts a string that carries digits as a literal — correctly: an
     * algorithm name in three places is a constant waiting to be extracted.
     */
    private static final String HASH_ALGORITHM = "SHA-256";

    /** The content hash of a recorded text. */
    private static String contentHash(String text) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] bytes = digest.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(HASH_ALGORITHM + " is required and is not available",
                    impossible);
        }
    }

    /**
     * The next exercise for the learner.
     *
     * <p>The mission's §10.1 asks for an exercise generator and a learner
     * practice loop: RECON-W41 had neither, and the caller had to supply
     * the item id. The selection is derived from the learner's persisted
     * state and the workspace's gaps.
     */
    public ExerciseSelector.Selection nextExercise(String workspaceId) {
        Set<String> attempted = new LinkedHashSet<>();
        Set<String> failed = new LinkedHashSet<>();
        collectAttempts(outcomes(workspaceId), attempted, failed);
        return new ExerciseSelector(dataset(workspaceId), learningStates(workspaceId),
                workspace(workspaceId), attempted, failed, Set.of(),
                ErrorIntegrator.conceptsWithVerifiedErrors(this, workspaceId)).next();
    }

    /**
     * The exercises for the next session.
     *
     * @param workspaceId the workspace
     * @param count how many to select
     * @return the selections, in order
     */
    public List<ExerciseSelector.Selection> nextExercises(String workspaceId, int count) {
        Set<String> attempted = new LinkedHashSet<>();
        Set<String> failed = new LinkedHashSet<>();
        collectAttempts(outcomes(workspaceId), attempted, failed);
        return new ExerciseSelector(dataset(workspaceId), learningStates(workspaceId),
                workspace(workspaceId), attempted, failed, Set.of(),
                ErrorIntegrator.conceptsWithVerifiedErrors(this, workspaceId)).next(count);
    }

    /**
     * The items the learner has attempted, and the ones they got wrong.
     *
     * <p><b>An item is failed when its LAST outcome is wrong.</b> The
     * first version asked whether ANY outcome was wrong, and an item that
     * was answered wrongly once and rightly afterwards stayed in the
     * failed set for ever - so the error-driven selection kept asking the
     * item the learner had already learned, and the learner never moved
     * on. The error is the current state, not the history.
     *
     * @param outcomes the outcomes, in the order they were recorded
     * @param attempted the items the learner has attempted
     * @param failed the items the learner has answered wrongly LAST
     */
    private void collectAttempts(List<AssessmentOutcome> outcomes, Set<String> attempted,
                                  Set<String> failed) {
        Map<String, Boolean> lastCorrect = new LinkedHashMap<>();
        for (AssessmentOutcome outcome : outcomes) {
            attempted.add(outcome.itemId());
            lastCorrect.put(outcome.itemId(), outcome.correct());
        }
        for (Map.Entry<String, Boolean> entry : lastCorrect.entrySet()) {
            if (!entry.getValue()) {
                failed.add(entry.getKey());
            }
        }
    }

    /**
     * Marks a record of the dialogue memory as forgotten.
     *
     * <p>RECON-W42.5. The record is MARKED, never deleted: the mission's
     * §8 forbids destroying the historical evidence, and the record of
     * what the user asked and what the system could not answer is exactly
     * that evidence.
     *
     * @param workspaceId the workspace
     * @param questionId the record's id
     * @param kind the rule that named the record
     * @param reason why the rule named it
     * @param nowMs the instant of the forgetting
     * @return true when a record was marked
     */
    public boolean forgetQuestion(String workspaceId, String questionId, String kind, String reason,
                                   long nowMs) {
        return store().forgetAskedQuestion(workspaceId, questionId, kind, reason, nowMs);
    }

    /**
     * Says in the answer that a concept's bindings were weakened.
     *
     * <p>RECON-W42.7. The error-driven decay is only worth doing if
     * something reads its result. The answer does: when it speaks about a
     * concept the learner has a VERIFIED error about, it says so, and it
     * says that the bindings were weakened — so the user knows that the
     * answer rests on an association the system has itself weakened.
     *
     * @param answer the answer
     * @return the answer
     */
    /**
     * The weakened bindings of a workspace, by concept.
     *
     * <p>RECON-W42.7. The error-driven decay weakens a concept's binding
     * to the terms the learner got wrong. Until now the retrieval did not
     * consult it, so the decay changed the answer's TEXT and not the
     * answer's CONTENT: the answer stood on exactly the same claims after
     * the decay as before it. This is the plumbing that makes the decay
     * consumable - the retrieval asks for the strength of the binding
     * that carries each matched term, and a weakened binding carries less.
     *
     * @param workspaceId the workspace
     * @return the stored accumulator of each concept that has one
     */
    java.util.Map<String, float[]> weakenedBindings(String workspaceId) {
        java.util.Map<String, float[]> bindings = new java.util.LinkedHashMap<>();
        for (Concept concept : workspace(workspaceId).concepts()) {
            io.matrix.neuron.HebbianUpdater.State state = store().hebbianState(workspaceId, concept.id());
            if (state != null && state.accumulator != null) {
                bindings.put(concept.id(), state.accumulator);
            }
        }
        return bindings;
    }

    private Answer applyWeakenedBindings(String workspaceId, Answer answer) {
        if (answer == null || !answer.answered() || answer.concepts().isEmpty()) {
            return answer;
        }
        List<LearningError> verified = store().learningErrors(workspaceId).stream()
                .filter(LearningError::verified).toList();
        if (verified.isEmpty()) {
            return answer;
        }
        java.util.Map<String, List<LearningError>> byConcept = new java.util.LinkedHashMap<>();
        for (LearningError error : verified) {
            byConcept.computeIfAbsent(error.conceptId(), key -> new ArrayList<>()).add(error);
        }
        List<String> notes = new ArrayList<>();
        for (Concept concept : answer.concepts()) {
            List<LearningError> errors = byConcept.get(concept.id());
            if (errors == null || errors.isEmpty()) {
                continue;
            }
            // THE NOTE MUST BE TRUE, NOT PLAUSIBLE.
            //
            // RECON-W42.7. The note used to be derived from the COUNT of
            // the verified errors, so it said "the error-driven decay
            // weakened the bindings of that concept" even when no
            // consolidation had ever run and no binding had been
            // touched. The answer stated something the workspace could
            // not support, and the CONSTITUTION's sixth article forbids
            // exactly that.
            //
            // The STATE says whether the decay actually moved the binding:
            // a state that was never decayed carries no negative
            // accumulator in the direction of the error.
            io.matrix.neuron.HebbianUpdater.State state = store().hebbianState(workspaceId, concept.id());
            if (state == null) {
                continue;
            }
            // The state as it would be built NOW, without any decay. The
            // comparison is the evidence: a state that was never decayed
            // is exactly the fresh build, and one that was decayed is
            // weaker in the direction of the error.
            io.matrix.neuron.HebbianUpdater.State fresh =
                    HebbianBindings.stateFor(workspace(workspaceId), concept.id());
            boolean weakened = false;
            for (LearningError error : errors) {
                float[] direction = HebbianBindings.observation(
                        HebbianBindings.termsOf(error.learnerAnswer()));
                if (direction.length == 0) {
                    continue;
                }
                double now = HebbianBindings.strengthAt(state, direction);
                double before = HebbianBindings.strengthAt(fresh, direction);
                if (now < before) {
                    weakened = true;
                    break;
                }
            }
            if (!weakened) {
                continue;
            }
            long count = errors.size();
            notes.add("the learner has " + count + " verified error"
                    + (count == 1L ? "" : "s") + " about " + concept.name()
                    + ", and the error-driven decay weakened the bindings of that concept");
        }
        if (notes.isEmpty()) {
            return answer;
        }
        return new Answer(answer.question(), answer.level(), answer.answered(),
                answer.abstentionReason(), answer.statement(), answer.supportScore(),
                answer.support(), answer.concepts(), answer.claims(), answer.sources(),
                withNote(answer.limitations(), String.join("; ", notes)),
                answer.gaps(), answer.unmatchedTerms(), answer.premise());
    }

    /**
     * One session of practice: what was attempted, and what came of it.
     *
     * @param sessionId the session
     * @param items how many items were attempted
     * @param correct how many were answered correctly
     * @param heldOut how many of them were held out from the learning
     * @param concepts the concepts the session touched
     * @param firstAnsweredAt the first answer's instant
     * @param lastAnsweredAt the last answer's instant
     */
    public record LearningSession(
            String sessionId,
            int items,
            int correct,
            int heldOut,
            List<String> concepts,
            long firstAnsweredAt,
            long lastAnsweredAt) {

        public LearningSession {
            concepts = List.copyOf(concepts == null ? List.of() : concepts);
        }
    }

    /**
     * The sessions of practice in a workspace.
     *
     * <p>RECON-W42.7. The mission's §9 names a Learning Sessions view, and
     * the workspace recorded the outcomes but never grouped them: the
     * learner practised in sessions, and a session is evidence about the
     * learner that a single item is not.
     *
     * <p>The sessions are ordered by their first answer, and the outcomes
     * inside a session keep the order they were answered in.
     *
     * @param workspaceId the workspace
     * @return the sessions
     */
    public List<LearningSession> learningSessions(String workspaceId) {
        List<AssessmentOutcome> outcomes = store().outcomes(workspaceId);
        Map<String, List<AssessmentOutcome>> bySession = new LinkedHashMap<>();
        for (AssessmentOutcome outcome : outcomes) {
            String session = outcome.sessionId() == null || outcome.sessionId().isBlank()
                    ? "(no session)" : outcome.sessionId();
            bySession.computeIfAbsent(session, key -> new ArrayList<>()).add(outcome);
        }
        List<LearningSession> sessions = new ArrayList<>();
        for (Map.Entry<String, List<AssessmentOutcome>> entry : bySession.entrySet()) {
            List<AssessmentOutcome> session = entry.getValue();
            Set<String> concepts = new LinkedHashSet<>();
            int correct = 0;
            int heldOut = 0;
            long first = Long.MAX_VALUE;
            long last = Long.MIN_VALUE;
            for (AssessmentOutcome outcome : session) {
                if (outcome.correct()) {
                    correct++;
                }
                if (outcome.heldOut()) {
                    heldOut++;
                }
                concepts.add(conceptOf(workspaceId, outcome.itemId()));
                first = Math.min(first, outcome.answeredAt());
                last = Math.max(last, outcome.answeredAt());
            }
            sessions.add(new LearningSession(entry.getKey(), session.size(), correct, heldOut,
                    new ArrayList<>(concepts), first == Long.MAX_VALUE ? 0 : first,
                    last == Long.MIN_VALUE ? 0 : last));
        }
        sessions.sort(Comparator.comparingLong(LearningSession::firstAnsweredAt));
        return sessions;
    }

    /**
     * The concept an assessment item belongs to.
     *
     * @param workspaceId the workspace
     * @param itemId the item
     * @return the concept's id, or the item's own id when it is unknown
     */
    private String conceptOf(String workspaceId, String itemId) {
        for (AssessmentItem item : dataset(workspaceId).items()) {
            if (item.id().equals(itemId)) {
                return item.conceptId();
            }
        }
        return itemId;
    }

    /**
     * The result of the error-driven decay over a workspace's bindings.
     *
     * @param concepts the concepts the decay touched
     * @param errors the verified errors it acted on
     * @param bindingsBefore the active bindings before
     * @param bindingsAfter the active bindings after
     */
    public record DecayResult(List<String> concepts, int errors, double strengthBefore,
                              double strengthAfter, int activeBefore, int activeAfter) {
    }

    /**
     * Applies the error-driven decay to the workspace's Hebbian bindings.
     *
     * <p>The owner's decision D-012: the shadow classes are wired to the
     * live engines. This is the {@link io.matrix.cognitive.ErrorDrivenLearner}
     * in the consolidation — the live phase that forgets — acting on the
     * workspace's own bindings, over the VERIFIED learning errors only.
     *
     * <p>The state survives a restart: it is written to the store, so the
     * weakened bindings are still weakened after a forced termination.
     *
     * @param workspaceId the workspace
     * @return what the decay did
     */
    public DecayResult applyErrorDrivenDecay(String workspaceId) {
        List<LearningError> errors = store().learningErrors(workspaceId);
        List<LearningError> verified = errors.stream()
                .filter(LearningError::verified)
                .toList();
        if (verified.isEmpty()) {
            return new DecayResult(List.of(), 0, 0.0, 0.0, 0, 0);
        }
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        List<String> touched = new ArrayList<>();
        double strengthBefore = 0.0;
        double strengthAfter = 0.0;
        int activeBefore = 0;
        int activeAfter = 0;
        // The decay is applied ONCE per concept, over the errors about
        // THAT concept. The first version applied the whole stream to
        // every concept, once per error: a concept with two errors was
        // decayed four times, and the report listed it twice.
        java.util.Map<String, List<LearningError>> byConcept = new java.util.LinkedHashMap<>();
        for (LearningError error : verified) {
            String conceptId = error.conceptId();
            if (conceptId == null || conceptId.isBlank()) {
                continue;
            }
            byConcept.computeIfAbsent(conceptId, key -> new ArrayList<>()).add(error);
        }
        for (java.util.Map.Entry<String, List<LearningError>> entry : byConcept.entrySet()) {
            String conceptId = entry.getKey();
            List<LearningError> errorsOfConcept = entry.getValue();
            io.matrix.cognitive.CognitiveErrorStream stream =
                    HebbianBindings.streamOf(errorsOfConcept);
            io.matrix.neuron.HebbianUpdater.State state = store().hebbianState(workspaceId, conceptId);
            if (state == null) {
                state = HebbianBindings.stateFor(snapshot, conceptId);
            }
            float[] direction = HebbianBindings.observation(
                    HebbianBindings.termsOf(errorsOfConcept.get(0).learnerAnswer()));
            double strength = HebbianBindings.strengthAt(state, direction);
            int active = io.matrix.cognitive.ErrorDrivenLearner.totalActiveBindings(state);
            io.matrix.cognitive.ErrorDrivenLearner.applyDecay(state, stream,
                    HebbianBindings.DECAY_ETA, HebbianBindings.THRESHOLD);
            store().saveHebbianState(workspaceId, conceptId, state);
            touched.add(conceptId);
            strengthBefore += strength;
            strengthAfter += HebbianBindings.strengthAt(state, direction);
            activeBefore += active;
            activeAfter += io.matrix.cognitive.ErrorDrivenLearner.totalActiveBindings(state);
        }
        return new DecayResult(List.copyOf(touched), verified.size(), strengthBefore, strengthAfter,
                activeBefore, activeAfter);
    }

    /**
     * The active bindings of a workspace's concept: how many of its
     * associations are still standing.
     *
     * @param workspaceId the workspace
     * @param conceptId the concept
     * @return the count
     */
    public int activeBindings(String workspaceId, String conceptId) {
        io.matrix.neuron.HebbianUpdater.State state = store().hebbianState(workspaceId, conceptId);
        if (state == null) {
            state = HebbianBindings.stateFor(workspace(workspaceId), conceptId);
        }
        return io.matrix.cognitive.ErrorDrivenLearner.totalActiveBindings(state);
    }

    /**
     * Brings a forgotten record back.
     *
     * @param workspaceId the workspace
     * @param questionId the record
     * @return true when a record was brought back
     */
    public boolean reviveQuestion(String workspaceId, String questionId) {
        return store().reviveAskedQuestion(workspaceId, questionId);
    }

    /**
     * The records that were forgotten, and why.
     *
     * @param workspaceId the workspace
     * @return the forgotten records
     */
    public List<AskedQuestion> forgottenQuestions(String workspaceId) {
        return store().forgottenAskedQuestions(workspaceId);
    }

    /**
     * The next bounded learning action for every active goal.
     *
     * <p>The mission's §4.6: something has to decide what to do next. Until
     * this wave, nothing did — the goals recorded what a human had already
     * done, and the pieces that would make a planner possible
     * ({@code remainingSubtasks}, {@code blockedSubtasks},
     * {@code hasDependencyCycle}, {@code missingPrerequisites}) were written
     * and never called.
     *
     * <p>The plan is derived from what the workspace holds, and its cost
     * estimate is recomputable by reading the store.
     */
    public List<LearningPlanner.Plan> plan(String workspaceId) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        List<LearningPlanner.Plan> plans = new ArrayList<>();
        for (LearningGoal goal : store().goalsWithSubtasks(workspaceId)) {
            plans.add(new LearningPlanner(snapshot, goal).plan());
        }
        return plans;
    }

    /** Every outcome recorded for a workspace. */
    public List<AssessmentOutcome> outcomes(String workspaceId) {
        return store().outcomes(workspaceId);
    }

    /**
     * The learning state of every concept in every dimension.
     *
     * <p>The state is DERIVED from the recorded outcomes every time it is
     * asked for, so it cannot drift away from the evidence that produced it.
     */
    public List<LearningState> learningStates(String workspaceId) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        AssessmentDataset dataset = dataset(workspaceId);
        LearningStateEvaluator evaluator = new LearningStateEvaluator(dataset.items());
        List<AssessmentOutcome> outcomes = outcomes(workspaceId);
        List<AssessmentOutcome> recorded = store().outcomesInRecordingOrder(workspaceId);

        List<LearningState> states = new ArrayList<>();
        for (Concept concept : snapshot.concepts()) {
            for (LearningDimension dimension : LearningDimension.values()) {
                LearningState state = evaluator.evaluate(concept.id(), dimension,
                        dimension == LearningDimension.RETENTION ? recorded : outcomes,
                        criteriaFor(dimension));
                if (state.stage() != LearningStage.UNKNOWN) {
                    states.add(state);
                }
            }
        }
        return states;
    }

    private static MasteryCriteria criteriaFor(LearningDimension dimension) {
        return dimension == LearningDimension.CALIBRATION
                ? new MasteryCriteria(4, 2, 0, 0.7, 0.8, false)
                : MasteryCriteria.defaults();
    }

    /**
     * The teaching plan for a concept.
     *
     * <p>The composer is given the knowledge and the dataset, but the
     * dataset is only used for its identifier and version: the plan is built
     * from the authored representations and never from the assessment items.
     */
    public TeachingPlan teachingPlan(String workspaceId, String conceptId, AbstractionLevel level) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        TeachingComposer composer = new TeachingComposer(snapshot, dataset(workspaceId));
        return composer.compose(conceptId, level);
    }

    /**
     * Hand the knowledge of one workspace to another.
     *
     * <p>A transfer, not a backup: the identifiers are regenerated for the
     * receiving workspace, because a claim's identifier is derived from the
     * workspace that holds it. The learner's own history is NOT
     * transferred - knowledge that was transferred has not been demonstrated
     * by the new learner, and the receiving workspace's learning state says
     * so by starting empty.
     */
    public KnowledgeTransfer.TransferResult transferKnowledge(String fromWorkspace,
                                                               String toWorkspace) {
        return KnowledgeTransfer.transfer(store(), fromWorkspace, toWorkspace);
    }

    /**
     * Where the learner stands on the ladder of §9 for one concept.
     *
     * <p>The per-dimension states are what §10 asks for; this is the ladder
     * that §9 asks for. The top two stages need evidence that a score
     * cannot provide: understanding needs competence on the causal, transfer
     * and evaluation dimensions, and the teachable stage needs a teach-back
     * that met its expectation.
     *
     * @param workspaceId the workspace
     * @param conceptId the concept
     * @param includeTeachBack whether to run the teach-back, which is the
     *     evidence the highest stage needs
     */
    public CapabilityState capabilityState(String workspaceId, String conceptId,
                                            boolean includeTeachBack) {
        List<LearningState> states = learningStates(workspaceId).stream()
                .filter(s -> s.conceptId().equals(conceptId))
                .toList();

        // THE TEACH-BACK THAT GATES THE TOP STAGE IS THE ONE THAT CAN FAIL.
        //
        // RECON-W42.1. The legacy containment measurement scores whether the
        // lesson CONTAINED the held-out items' key terms - and the lesson
        // and the items were written from the same account, so it cannot
        // fail. The rebuilt experiment measures an independent closed-book
        // learner over four disjoint phases, and its delayed phase DOES
        // fail. A capability stage gated on a measurement that cannot fail
        // is a stage that cannot record a regression.
        Boolean taught = null;
        String conclusion = null;
        if (includeTeachBack) {
            TeachBackExperiment.Result experiment = teachBackExperiment(workspaceId, conceptId,
                    CapabilityEvaluator.DEFAULT_EXPECTED_GAIN);
            taught = experiment.metExpectation();
            conclusion = experiment.conclusion();
        }
        return CapabilityEvaluator.evaluate(conceptId, states, taught, conclusion);
    }

    /**
     * Where the learner stands on the ladder for every concept that has
     * been assessed.
     *
     * <p>Without a teach-back the highest reachable stage is UNDERSTANDING,
     * and the record says why: the highest stage needs the evidence of a
     * teach-back, and it is not run for every concept on every request.
     */
    public List<CapabilityState> capabilityStates(String workspaceId) {
        List<String> conceptIds = learningStates(workspaceId).stream()
                .map(LearningState::conceptId)
                .distinct()
                .toList();
        return conceptIds.stream()
                .map(conceptId -> capabilityState(workspaceId, conceptId, false))
                .toList();
    }

    /**
     * Register what the system has learned about the learner as knowledge.
     *
     * <p>The rule the acceptance model induced is written into the store as
     * a claim with a source and evidence, so that it is subject to the same
     * rules as everything else: it has a status, a scope, a provenance that
     * can be read, and it can be superseded later.
     *
     * @param workspaceId the workspace to write into
     * @param conceptId the concept the claim is about
     */
    public LearnedRuleRegistrar.Registration registerLearnedRule(String workspaceId, String conceptId) {
        AssessmentDataset dataset = dataset(workspaceId);
        AcceptanceModel model = new AcceptanceModel(dataset.items(), new Random(42));
        AcceptanceModel.Evaluation evaluation = model.trainAndEvaluate(outcomes(workspaceId));

        LearnedRuleRegistrar.Registration registration = LearnedRuleRegistrar.registration(
                workspaceId, conceptId, dataset.id(), evaluation);

        store().applyChanges(workspaceId, new KnowledgeChanges(
                List.of(registration.source()),
                List.of(registration.claim()),
                List.of(registration.evidence()),
                List.of(),
                List.of()));

        return registration;
    }

    /**
     * The metrics of this workspace.
     *
     * <p>The owner directive requires a metrics report that carries the
     * dataset version, the software version, the test procedure and the
     * sample size, that is not a single opaque intelligence score, and that
     * does not hide the metrics that were not measured. The last of those
     * is the one that is easiest to get wrong, so the report ends with the
     * list of what it does NOT measure.
     */
    public MetricsReport metrics(String workspaceId) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        AssessmentDataset dataset = dataset(workspaceId);
        List<LearningState> states = learningStates(workspaceId);
        List<AskedQuestion> asked = askedQuestions(workspaceId);

        List<MetricsReport.DimensionMetric> dimensions = new ArrayList<>();
        for (LearningState state : states) {
            dimensions.add(new MetricsReport.DimensionMetric(
                    state.conceptId(), state.dimension().name(), state.stage().name(), state.score(),
                    state.evidenceCount(), state.variantCount(), state.heldOutCount(),
                    state.evidenceCount() > 0, state.note()));
        }

        int established = 0;
        int contradicted = 0;
        for (Claim claim : snapshot.claims()) {
            switch (claim.status()) {
                case DRAFT, UNKNOWN -> {
                }
                case CONTESTED -> contradicted++;
                default -> established++;
            }
        }
        // The share is of CLAIMS, not of links: a claim with three links
        // still counts once. Counting the links would let the share exceed
        // one, which is nonsense.
        java.util.Set<String> claimsWithEvidence = new java.util.LinkedHashSet<>();
        for (Evidence evidence : snapshot.evidence()) {
            if (snapshot.claims().stream().anyMatch(c -> c.id().equals(evidence.claimId()))) {
                claimsWithEvidence.add(evidence.claimId());
            }
        }
        int withEvidence = claimsWithEvidence.size();

        int answered = 0;
        int refused = 0;
        for (AskedQuestion record : asked) {
            if (record.answered()) {
                answered++;
            } else {
                refused++;
            }
        }
        int distinct = asked.size();
        int recurring = (int) asked.stream()
                .filter(r -> r.timesAsked() >= QuestionConsolidator.PROMOTION_THRESHOLD)
                .count();

        MetricsReport.CoverageMetric coverage = new MetricsReport.CoverageMetric(
                snapshot.concepts().size(), snapshot.claims().size(), established, withEvidence,
                contradicted, snapshot.sources().size(), snapshot.evidence().size(),
                snapshot.representations().size(), snapshot.revisions().size(),
                snapshot.prerequisites().size(),
                snapshot.claims().isEmpty() ? 0.0 : (double) withEvidence / snapshot.claims().size());

        MetricsReport.AskingMetric asking = new MetricsReport.AskingMetric(
                asked.stream().mapToInt(AskedQuestion::timesAsked).sum(), answered, refused,
                distinct, recurring,
                asked.isEmpty() ? 0.0 : (double) refused / asked.size());

        List<String> notes = new ArrayList<>();
        notes.add("The learning state is derived only from recorded outcomes. A dimension with no "
                + "outcome is not reported at all, rather than reported as zero.");
        notes.add("The teach-back measurement is machine-to-machine. It says that the lesson CONTAINED "
                + "the assessed content; it does not say that a human would have learned it.");
        notes.add("The evidence-backed share counts the claims that at least one evidence link points at. "
                + "It says nothing about whether the source is correct.");

        return new MetricsReport(
                workspaceId,
                softwareVersion().value(),
                softwareVersion().source(),
                dataset.id(),
                String.valueOf(dataset.version()),
                "Each dimension is scored from the recorded outcomes of its assessment items: the "
                        + "key-term coverage of the answer against the item's key terms, over the items "
                        + "of that dimension, with the held-out items counted separately and the "
                        + "variant items counted as evidence of transfer. The stage is the lowest "
                        + "stage whose criteria the score and the evidence counts meet.",
                dimensions,
                coverage,
                asking,
                MetricsReport.unmeasuredMetrics(),
                notes);
    }

    /** The version of the running build, and where it was read from. */
    private static VersionInfo softwareVersion() {
        Package pkg = MetricsReport.class.getPackage();
        String fromManifest = pkg == null ? null : pkg.getImplementationVersion();
        if (fromManifest != null && !fromManifest.isBlank()) {
            return new VersionInfo(fromManifest, "the package manifest of the running build");
        }
        try {
            String fromConfig = org.eclipse.microprofile.config.ConfigProvider
                    .getConfig().getOptionalValue("quarkus.application.version", String.class)
                    .orElse(null);
            if (fromConfig != null && !fromConfig.isBlank()) {
                return new VersionInfo(fromConfig, "the quarkus.application.version configuration");
            }
        } catch (RuntimeException e) {
            // The configuration is not reachable in every context; the
            // report says that it could not be read rather than guessing.
        }
        return new VersionInfo("unknown", "the version could not be read from the running build");
    }

    /** A version and the place it was read from. */
    private record VersionInfo(String value, String source) {
    }

    /**
     * The questions the workspace was asked and could not answer.
     *
     * <p>This is the workspace's episodic log, reduced to what a learner
     * needs: what it does not know, and how often it was asked.
     */
    public List<AskedQuestion> askedQuestions(String workspaceId) {
        return store().askedQuestions(workspaceId);
    }

    /**
     * Consolidate the episodic log.
     *
     * <p>A question the workspace can now answer is marked RESOLVED and
     * KEPT - the record of the gap is the evidence that the workspace
     * learned something. A question asked more than once and still
     * unanswered is promoted into the explicit list of gaps.
     */
    public QuestionConsolidator.ConsolidationReport consolidateQuestions(String workspaceId) {
        List<AskedQuestion> asked = store.askedQuestions(workspaceId);
        QuestionConsolidator.ConsolidationReport report =
                new QuestionConsolidator().consolidate(asked, new KnowledgeRetriever(workspace(workspaceId)));

        // The resolutions are written back, so that the tombstone survives a
        // restart and the gap is not rediscovered on every launch.
        for (AskedQuestion resolved : report.resolved()) {
            if (resolved.status() == AskedQuestion.Status.RESOLVED) {
                store.resolveAskedQuestion(workspaceId, resolved.canonicalKey(),
                        resolved.resolutionNote());
            }
        }
        return report;
    }

    /**
     * Record that a question was asked, and whether it was answered.
     *
     * <p>Called by the ask path, so that the workspace learns what it was
     * asked - including the questions it had to refuse.
     */
    public AskedQuestion recordAsk(String workspaceId, String question, List<String> uncoveredTerms,
                                   boolean answered) {
        return store().recordAskedQuestion(workspaceId, question, uncoveredTerms, answered,
                clock.millis());
    }

    /**
     * Train the supervised learner on the recorded outcomes and measure it on
     * the held-out ones.
     *
     * <p>This is the supervised path the owner directive asks for, with the
     * labels of the deterministic grader and explicit text features instead
     * of a hash. The grader stays in the production path: it is exact and
     * needs no training. The learned rule is kept because it is INSPECTABLE
     * - it says which shape of answer tends to be accepted, which a lookup
     * table cannot.
     */
    public Map<String, Object> acceptanceModel(String workspaceId) {
        AssessmentDataset dataset = dataset(workspaceId);
        List<AssessmentOutcome> outcomes = outcomes(workspaceId);
        AcceptanceModel model = new AcceptanceModel(dataset.items(), new Random(42));
        AcceptanceModel.Evaluation evaluation = model.trainAndEvaluate(outcomes);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("evaluation", evaluation);
        result.put("trainedOn", evaluation.trainedOn());
        result.put("measuredOn", evaluation.measuredOn());
        result.put("heldOutAccuracy", evaluation.heldOutAccuracy());
        result.put("deterministicAccuracy", evaluation.deterministicAccuracy());
        result.put("beatsDeterministic", evaluation.beatsDeterministic());
        result.put("conclusion", evaluation.conclusion());
        result.put("comparison", evaluation.comparison());
        result.put("datasetId", dataset.id());
        result.put("datasetVersion", dataset.version());
        return result;
    }

    /**
     * Apply a correction to what is known.
     *
     * <p>The earlier claim is kept and marked superseded, the new claim
     * carries its source, and the revision records what changed. The changes
     * are applied in one transaction, so a refinement that fails validation
     * leaves the workspace exactly as it was.
     */
    public KnowledgeChanges refine(String workspaceId, KnowledgeRefiner.Refinement request) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        KnowledgeChanges changes = new KnowledgeRefiner().refine(workspaceId, snapshot, request);
        store().applyChanges(workspaceId, changes);
        return changes;
    }

    /**
     * Run the teaching experiment and measure the result.
     *
     * <p>The result is a machine-to-machine measurement. It says whether the
     * lesson contained the content the held-out items ask for, which is
     * necessary for transfer and not sufficient for it.
     */
    public TeachBackEvaluator.TeachBackResult teachBack(String workspaceId, String conceptId,
                                                        AbstractionLevel level, double expectedGain) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        AssessmentDataset dataset = dataset(workspaceId);
        TeachingPlan plan = new TeachingComposer(snapshot, dataset).compose(conceptId, level);
        return new TeachBackEvaluator().run(plan, dataset, snapshot, expectedGain);
    }

    /**
     * Reasons over a workspace and answers a question.
     *
     * <p>This is the evidence-grounded path: the pipeline of the mission's
     * §6.1, with every stage recorded in the result.
     */
    @io.matrix.auditor.ArticleIPermitted(value = "the timestamp of a recorded derivation verdict; "
            + "it records WHEN the check ran, and the verdict itself is computed from the claims "
            + "and not from the clock")
    public ReasoningEngine.Result reason(String workspaceId, String question, AbstractionLevel level) {
        KnowledgeSnapshot archive = workspace(workspaceId);
        KnowledgeSnapshot snapshot = SourceRevisionView.project(archive, null);
        ReasoningEngine.Result result = new ReasoningEngine().reason(snapshot, question, level);

        // A selection or an in-place correction can narrow OR(A, B) to OR(B).
        // Never persist a verdict from a reduced proof graph over its original.
        if (!snapshot.sourceRevisionSelections().isEmpty()
                || !snapshot.derivations().equals(archive.derivations())) {
            return result;
        }

        // WHAT WAS CHECKED IS NOW RECORDED.
        //
        // RECON-W41 built the contradiction detector and the entailment
        // checker, and wired neither to the store: the `contradiction` table
        // was therefore always empty, and every stored derivation kept the
        // `UNDECIDED` status it was imported with, so `GET /contradictions`
        // always answered `[]` and the stored verdicts said nothing.
        //
        // A verdict and a conflict are not generated content and are not
        // promoted to trusted knowledge: they are computed facts ABOUT
        // claims that are already in the store, with their own provenance.
        // Recording them is what makes the knowledge inspectable - which is
        // the whole point of the store holding a verdict at all.
        for (Derivation derivation : result.derivations()) {
            // The verdict carries the time of the CHECK, not the time the
            // rule was recorded: what the store holds is "this was checked
            // at this moment, and it came out this way".
            store().recordDerivation(new Derivation(derivation.id(), derivation.workspaceId(),
                    derivation.ruleId(), derivation.ruleName(), derivation.connective(),
                    derivation.conclusionClaimId(), derivation.premiseClaimIds(),
                    derivation.status(), java.time.Instant.now().toString()));
        }
        for (Contradiction conflict : new ContradictionDetector().detect(snapshot)) {
            store().recordContradiction(conflict);
        }
        return result;
    }

    /** The recorded inferences of a workspace. */
    public List<Derivation> derivations(String workspaceId) {
        return store().derivations(workspaceId);
    }

    /** The recorded conflicts of a workspace. */
    public List<Contradiction> contradictions(String workspaceId) {
        return store().contradictions(workspaceId);
    }

    /** The goals of a workspace, with their subtasks. */
    public List<LearningGoal> goals(String workspaceId) {
        return new GoalManager(store()).goalsWithSubtasks(workspaceId);
    }

    /** The goals that were under way, for a restarted process to pick up. */
    public List<LearningGoal> resumableGoals(String workspaceId) {
        return new GoalManager(store()).resumable(workspaceId);
    }

    /** Starts a goal. */
    public LearningGoal startGoal(String workspaceId, String description,
                                   List<String> successCriteria, List<String> prerequisiteConceptIds,
                                   List<LearningGoal.Subtask> subtasks, int budgetUnits,
                                   String recoveryInstructions) {
        return new GoalManager(store()).start(workspaceId, description, successCriteria,
                prerequisiteConceptIds, subtasks, budgetUnits, recoveryInstructions);
    }

    /** Records that a subtask was completed. */
    public LearningGoal completeSubtask(String workspaceId, String goalId, String subtaskId,
                                         List<String> evidenceIds, String note) {
        return new GoalManager(store()).completeSubtask(workspaceId, goalId, subtaskId, evidenceIds, note);
    }

    /** Writes a checkpoint for a goal. */
    public LearningGoal checkpointGoal(String workspaceId, String goalId, String checkpoint,
                                        String remainingWork) {
        return new GoalManager(store()).checkpoint(workspaceId, goalId, checkpoint, remainingWork);
    }

    /**
     * The rebuilt teach-back experiment.
     *
     * <p>Four phases over disjoint item sets, an independent closed-book
     * learner, a leakage audit and a calibration measurement. The result is
     * a machine-to-machine measurement and says so.
     */
    public TeachBackExperiment.Result teachBackExperiment(String workspaceId, String conceptId,
                                                          double expectedGain) {
        KnowledgeSnapshot snapshot = workspace(workspaceId);
        AssessmentDataset dataset = AssessmentDataset.loadResource(adversarialResource, snapshot);
        // These authored probes are linked to the concept as a whole. A
        // suspended trial cannot satisfy even a zero expected-gain threshold.
        if (AssessmentGenerator.affectedConcepts(snapshot, SourceRevisionView.project(snapshot, null))
                .contains(conceptId)) {
            return new TeachBackExperiment.Result(conceptId, dataset.id(), dataset.version(),
                    List.of(), List.of(), Calibration.measure(List.of()), 0, 0, 0, 0, 0, 0,
                    expectedGain, false, "Assessment suspended pending revalidation of the concept's support.");
        }
        TeachingPlan plan = new TeachingComposer(snapshot, dataset)
                .compose(conceptId, AbstractionLevel.INTRODUCTORY);
        List<Claim> taught = snapshot.claims().stream()
                .filter(claim -> claim.conceptId().equals(conceptId))
                .toList();
        StringBuilder lesson = new StringBuilder();
        for (TeachingStep step : plan.steps()) {
            lesson.append(step.statement()).append(' ');
        }
        return TeachBackExperiment.run(conceptId, snapshot, dataset, taught, lesson.toString(),
                expectedGain);
    }

    /** The storage status, as the persistence screen shows it. */
    public Map<String, Object> status() {
        Map<String, Object> status = new LinkedHashMap<>();
        Path path = Paths.get(databasePath);
        status.put("databasePath", path.toAbsolutePath().toString());
        status.put("exists", Files.exists(path));
        try {
            status.put("sizeBytes", Files.exists(path) ? Files.size(path) : 0L);
        } catch (IOException e) {
            status.put("sizeBytes", -1L);
        }
        status.put("schemaVersion", KnowledgeStore.SCHEMA_VERSION);
        List<String> workspaces = workspaces();
        status.put("workspaces", workspaces);
        Map<String, Object> counts = new LinkedHashMap<>();
        for (String workspace : workspaces) {
            Map<String, Object> per = new LinkedHashMap<>();
            per.put("concepts", store().concepts(workspace).size());
            per.put("claims", store().claims(workspace).size());
            per.put("sources", store().sources(workspace).size());
            per.put("evidence", store().evidence(workspace).size());
            per.put("representations", store().representations(workspace).size());
            per.put("revisions", store().revisions(workspace).size());
            per.put("assessmentOutcomes", store().outcomeCount(workspace));
            // W51 §6 — THE BREAKDOWN BY STATUS.
            //
            // The count of the claims is not the count that matters: a
            // workspace of 700 CANDIDATE claims and a workspace of 700
            // SUPPORTED ones hold the same number of rows and a different
            // amount of knowledge. The breakdown existed nowhere in the
            // repository, and it is the number the owner of an epistemic
            // store asks for first.
            per.put("claimsByStatus", store().claimStatusCounts(workspace));
            counts.put(workspace, per);
        }
        status.put("counts", counts);
        status.put("integrity", integrity());
        status.put("ok", true);
        return status;
    }

    /**
     * W51 §4 — the META-MEMORY: what the system knows about the reliability of its own
     * knowledge.
     *
     * <p>It is computed from the claims and the revisions the store already holds, so it
     * cannot disagree with them and it survives a restart without anything of its own
     * being written. It does not decide what is citable — that is the
     * {@code EpistemicPolicy}'s business, and it is decided by the claim's own status —
     * it says which sources and which validation methods have been revised often, and
     * carries the reasons with the numbers.</p>
     *
     * @param workspaceId the workspace
     * @return the reliability of what the workspace holds
     */
    public io.matrix.knowledge.meta.KnowledgeReliability reliability(String workspaceId) {
        return io.matrix.knowledge.meta.KnowledgeReliability.of(store().claims(workspaceId),
                store().revisions(workspaceId));
    }

    /**
     * The integrity of the store, as the System Integrity View shows it.
     *
     * <p>Four things are reported, and none of them is a claim that cannot
     * be checked: when the last durable write happened, what state the
     * backup is in, what the recovery warnings are, and which goals are
     * waiting to be picked up.
     */
    public Map<String, Object> integrity() {
        Map<String, Object> integrity = new LinkedHashMap<>();
        Path path = Paths.get(databasePath);
        List<String> warnings = new ArrayList<>();

        // The last durable write: the newest record the store holds.
        //
        // The records do not all carry the same shape of time - an
        // assessment outcome carries epoch milliseconds, a goal carries an
        // ISO instant - so each is read as an Instant and the newest is
        // chosen among the Instants. Comparing the two forms as strings
        // would be a comparison of two alphabets.
        java.time.Instant lastWrite = null;
        String lastWorkspace = null;
        for (String workspace : workspaces()) {
            for (AssessmentOutcome outcome : store().outcomes(workspace)) {
                java.time.Instant at = java.time.Instant.ofEpochMilli(outcome.answeredAt());
                if (lastWrite == null || at.isAfter(lastWrite)) {
                    lastWrite = at;
                    lastWorkspace = workspace;
                }
            }
            for (LearningGoal goal : store().goalsWithSubtasks(workspace)) {
                if (goal.updatedAt() == null) {
                    continue;
                }
                java.time.Instant at;
                try {
                    at = java.time.Instant.parse(goal.updatedAt());
                } catch (java.time.format.DateTimeParseException e) {
                    continue;
                }
                if (lastWrite == null || at.isAfter(lastWrite)) {
                    lastWrite = at;
                    lastWorkspace = workspace;
                }
            }
        }
        integrity.put("lastDurableWrite", lastWrite == null ? null : lastWrite.toString());
        integrity.put("lastDurableWriteWorkspace", lastWorkspace);
        integrity.put("lastDurableWriteMeaning",
                "The newest record the store holds: the answer to \"is what I see what was "
                        + "written?\", not a promise that the disk is healthy.");

        // The backup state: there is none, and saying so is the honest report.
        //
        // The store runs in WAL mode, so the committed rows may live in the
        // write-ahead log rather than in the database file. Copying the
        // database file ALONE therefore loses whatever has not yet been
        // checkpointed - and that is not a small thing: it is the assessment
        // outcomes and the asked questions, the records the interface calls
        // "the evidence that something was learned". An experiment on this
        // wave's own store showed the naive copy losing every one of them.
        // The instruction must therefore name all three files.
        Path wal = path.resolveSibling(path.getFileName() + "-wal");
        Path shm = path.resolveSibling(path.getFileName() + "-shm");
        long walBytes = 0L;
        try {
            walBytes = Files.exists(wal) ? Files.size(wal) : 0L;
        } catch (IOException e) {
            walBytes = -1L;
        }
        integrity.put("backupState",
                "none: the store is a single SQLite database in WAL mode, so a backup is THREE "
                        + "files, not one. Copy " + path.getFileName() + ", "
                        + path.getFileName() + "-wal and " + path.getFileName() + "-shm "
                        + "together, while the application is not writing. Copying only "
                        + path.getFileName() + " loses everything the write-ahead log has not "
                        + "yet checkpointed into it - the assessment outcomes and the asked "
                        + "questions among it. Taking the copy is the operator's job.");
        integrity.put("backupFiles", List.of(path.getFileName().toString(),
                path.getFileName() + "-wal", path.getFileName() + "-shm"));
        integrity.put("writeAheadLogBytes", walBytes);
        if (walBytes > 8 * 1024 * 1024) {
            warnings.add("The write-ahead log holds " + walBytes + " bytes. The data is durable, "
                    + "but a checkpoint would fold it back into the database file.");
        }
        if (walBytes > 0) {
            warnings.add("The write-ahead log holds " + walBytes + " bytes of committed rows. "
                    + "A backup must include " + path.getFileName() + "-wal, or those rows "
                    + "are not in the backup.");
        }

        // The recovery warnings.
        if (!Files.exists(path)) {
            warnings.add("There is no database file yet: the workspaces will be empty until a "
                    + "package is loaded.");
        }
        for (String workspace : workspaces()) {
            for (LearningGoal goal : new GoalManager(store()).resumable(workspace)) {
                warnings.add("The goal \"" + goal.description() + "\" was under way in the "
                        + workspace + " and is waiting to be picked up. "
                        + (goal.recoveryInstructions() == null ? ""
                                : "Recovery: " + goal.recoveryInstructions()));
            }
        }
        integrity.put("recoveryWarnings", warnings);

        // The schema version and what it means.
        integrity.put("schemaVersion", KnowledgeStore.SCHEMA_VERSION);
        integrity.put("schemaVersionMeaning",
                "The version of the store's shape. A store written by a newer schema is not read "
                        + "by an older one, so this number belongs in an operator's notes.");
        return integrity;
    }

    @PreDestroy
    void shutdown() {
        close();
    }

    @Override
    public void close() {
        if (store != null) {
            store.close();
            store = null;
        }
    }
}
