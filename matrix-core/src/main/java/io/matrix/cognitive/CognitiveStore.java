package io.matrix.cognitive;

import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.algorithms.ValidationKind;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Locale;

/**
 * W44 — the durable state of the cognitive kernel.
 *
 * <p>What lives here is the state that the epistemic core has no place for: episodes,
 * predictions, prediction errors, promoted procedures, internal tasks and the event stream that
 * makes a cycle replayable. Claims, evidence, sources and cases are NOT here — they belong to
 * {@code io.matrix.knowledge.KnowledgeStore}, and the kernel writes them there.</p>
 *
 * <p>The store opens the SAME SQLite file as the knowledge store with its own connection. That
 * is a deliberate cost, recorded in {@code ADR-W44-01} §2.4: the alternative was to put the
 * cognitive tables inside {@code KnowledgeStore}, which would have forced
 * {@code io.matrix.knowledge} to import {@code io.matrix.cognitive} records and created a package
 * cycle in the class that 1518 existing tests exercise. The price is that a write spanning both
 * stores is not atomic; the mitigation is ordering (cognitive state first, epistemic state
 * second) and deterministic identifiers, so an interrupted write is idempotent on replay.</p>
 *
 * <p>The durability settings are the same ones the knowledge store uses — WAL and
 * {@code synchronous=FULL} — because the property that matters is the same: a committed write
 * must be on disk before the call returns, so a {@code kill -9} cannot lose it.</p>
 *
 * <h2>W45.0 — what each table promises</h2>
 * <p>W44 wrote every record with {@code INSERT OR REPLACE}. That is the same as saying "the last
 * writer wins", and for a system whose value is its history it is the same as saying "there is no
 * history". A repeated request replaced the episode it repeated, and with it the prediction, the
 * error, the task and every event of the first attempt. W45.0 replaces the promise with an
 * explicit one, table by table:</p>
 * <ul>
 *   <li><b>{@code cognitive_event} — IMMUTABLE. Insert-only.</b> An event is a fact about a
 *       moment; editing it would make the trace a reconstruction instead of a record. The same
 *       id with the same content is an idempotent no-op; the same id with different content, or
 *       a different event at a position that is already taken, is a conflict. Both the event id
 *       and the position {@code (episode_id, sequence)} are unique.</li>
 *   <li><b>{@code cognitive_prediction}, {@code cognitive_error}, {@code cognitive_task} —
 *       IMMUTABLE. Insert-only.</b> They are the facts of one execution. The same argument
 *       applies: a prediction that was falsified must still be there to be read, and a task that
 *       was generated must not vanish because a later cycle wrote the same id.</li>
 *   <li><b>{@code cognitive_episode} — MUTABLE, and only in one direction.</b> An episode is
 *       OPENED and later CLOSED. The open is an insert and the close is an explicit
 *       {@code UPDATE} of {@code closed_at} alone: the summary and the start instant of an
 *       episode are never rewritten, because they are the account of what the episode was.</li>
 *   <li><b>{@code cognitive_procedure} — a VERSION, and versions are immutable.</b> The identity
 *       of a procedure version is the pair (id, version) — the {@code Procedure} record already
 *       carries the version, so that is the distinction that is used. Writing the same pair
 *       again is a no-op; writing the same id with a NEW version adds a row and leaves the
 *       predecessor in place, so a new version can never silently overwrite an older one.</li>
 * </ul>
 *
 * <h2>W45.0 — the durable sequence</h2>
 * <p>Identifiers that must not repeat are allocated from the {@code cognitive_sequence} table,
 * incremented inside a transaction. A restart cannot reset it, and two concurrent callers
 * cannot be handed the same number: the increment and the read happen in one transaction, and
 * SQLite serialises writers.</p>
 *
 * <p>Every method of this store synchronizes on the store. The store holds ONE JDBC
 * connection, and a connection is not thread-safe; serialising the access is what makes the
 * "two concurrent callers never get the same number" promise true inside one process.</p>
 *
 * <h2>W45.2 — one writer process per database file</h2>
 * <p><b>The contract: ONE writer process per cognitive database file.</b> A second process that
 * opens the same file is REFUSED at start-up — it is told which file it tried to open and who
 * holds it, and it does not open the file at all. The guard is ON BY DEFAULT and it is
 * enforced by the {@link WriterLock}, which takes the operating system's lock on a lock file
 * next to the database and records the owner in it.</p>
 *
 * <p>The contract is not a style rule: it is what makes the W45.1 recovery of an interrupted
 * request SOUND. That recovery asks the operating system whether the owner of a claim is
 * alive, and it treats a claim whose owner cannot be disproven as OWNED, because a claim
 * wrongly considered alive is visible while one wrongly considered dead is a duplicated
 * execution. A second writer in another container, or on another host, has a process id the
 * first writer cannot see — so the first writer would judge its claims dead and repeat their
 * work. Refusing the second writer turns that assumption into a fact.</p>
 *
 * <p>The guard is released when the store closes normally, and it is NOT released when the
 * process is killed: the lock file is left behind with the dead owner's record in it, and the
 * next writer takes it over because that owner is dead.</p>
 */
public final class CognitiveStore
        implements AutoCloseable, io.matrix.cognitive.algorithms.MethodMeasurementStore {

    /** The schema version this build writes. */
    public static final int SCHEMA_VERSION = 5;

    private static final System.Logger LOG = System.getLogger(CognitiveStore.class.getName());

    private final Connection connection;
    private WriterLock writerLock;

    /**
     * Opens (and creates) the cognitive tables in the given SQLite file.
     *
     * <p>The single-writer guard is TAKEN: the file may not be opened by another writer, and
     * this store refuses to open it when it is.</p>
     *
     * @param databaseFile the knowledge database; it may already exist
     */
    public CognitiveStore(Path databaseFile) {
        this(databaseFile, WriterLock.acquire(databaseFile, OwnershipToken.current()));
    }

    /**
     * Opens the cognitive tables WITHOUT the single-writer guard.
     *
     * <p><b>This restores the assumption the guard removed, and it is unsafe.</b> The W45.1
     * recovery of an interrupted request judges the owner of a claim by asking the operating
     * system whether that owner is alive. With a second writer in another container, or on
     * another host, the first writer cannot see the second writer's process id at all, so it
     * would judge that writer's claims DEAD and execute their work a second time — the
     * duplicated execution the conservative rule exists to prevent.</p>
     *
     * <p>Use it only for a one-off tool that runs while the application is STOPPED, and never
     * to give two processes the same database.</p>
     *
     * @param databaseFile the knowledge database; it may already exist
     * @param reason       why the guard is not taken, in words an operator can read
     * @return the store
     */
    public static CognitiveStore withoutSingleWriterGuard(Path databaseFile, String reason) {
        LOG.log(System.Logger.Level.WARNING, "the single-writer guard of the cognitive database "
                + databaseFile + " is DISABLED: " + reason);
        return new CognitiveStore(databaseFile, null);
    }

    private CognitiveStore(Path databaseFile, WriterLock writerLock) {
        try {
            Path parent = databaseFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            this.writerLock = writerLock;
            this.connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile,
                    sqliteConfiguration());
            this.connection.setAutoCommit(true);
            configure();
            migrate();
        } catch (Exception e) {
            if (writerLock != null) {
                writerLock.close();
            }
            throw new IllegalStateException("Cannot open the cognitive store at " + databaseFile, e);
        }
    }

    /**
     * The writer lock this store holds, when it holds one.
     *
     * @return the lock, or empty when the store was opened without the guard
     */
    public java.util.Optional<WriterLock> writerLock() {
        return java.util.Optional.ofNullable(writerLock);
    }

    /**
     * How long a writer waits for the lock, in milliseconds.
     *
     * <p>W51. The cognitive store and the epistemic store open the SAME file, so two
     * connections in one process write the same database. SQLite serialises the writers,
     * and a writer that arrives while another holds the lock is told "the database is
     * busy" rather than being made to wait. The busy timeout turns that refusal into a
     * wait.</p>
     */
    public static final int BUSY_TIMEOUT_MILLIS = 10_000;

    private void configure() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA synchronous=FULL");
            st.execute("PRAGMA busy_timeout=" + BUSY_TIMEOUT_MILLIS);
        }
    }

    /**
     * The driver's configuration: the write transactions are IMMEDIATE, not DEFERRED.
     *
     * <p>A deferred transaction takes the write lock only when it first WRITES, and it
     * cannot be upgraded once another connection has committed: SQLite fails that with
     * SQLITE_BUSY at once, and the busy timeout does not apply, because waiting cannot
     * help a stale snapshot. An IMMEDIATE transaction takes the lock when it begins, so
     * the wait is a wait and the upgrade can never fail. The same reasoning and the same
     * fix are in {@code io.matrix.knowledge.KnowledgeStore}.</p>
     *
     * @return the configuration
     */
    private static java.util.Properties sqliteConfiguration() {
        java.util.Properties properties = new java.util.Properties();
        properties.setProperty("transaction_mode", "IMMEDIATE");
        return properties;
    }

    /**
     * Adds a column to an existing table when it is not there yet.
     *
     * <p>SQLite has no {@code ADD COLUMN IF NOT EXISTS}, so the column list is read first.
     * The migration is therefore re-runnable: an interrupted migration can be run again and
     * will add only what is missing.</p>
     *
     * @param st        the statement to run the probe with
     * @param table     the table to extend
     * @param column    the column to add
     * @param definition the column definition
     * @throws SQLException when the probe or the statement fails
     */
    private static void addColumnIfMissing(Statement st, String table, String column, String definition)
            throws SQLException {
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equals(rs.getString("name"))) {
                    return;
                }
            }
        }
        st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    /**
     * Rebuilds the execution table when it holds an EARLIER shape of it.
     *
     * <p>The execution table was introduced by this wave and was never released, but a
     * developer who ran an earlier build of this wave has a database with the old columns
     * ({@code post_surviving_count} NOT NULL, {@code case_id}, {@code settled_statement}).
     * Under the new contract the execution row is the RAW observation and carries none of
     * them, so the old shape's NOT NULL column would make the insert fail. The table is
     * therefore rebuilt: the old rows are copied into the new shape — the columns the new
     * contract does not have are DROPPED, because a claim the new contract does not make is
     * not a fact the old rows can still carry — and the old table is removed.</p>
     *
     * @param st the statement to run the rebuild with
     * @throws SQLException when the rebuild fails
     */
    private static void rebuildExecutionTableIfNeeded(Statement st) throws SQLException {
        boolean hasOldColumn = false;
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(cognitive_probe_execution)")) {
            while (rs.next()) {
                if ("post_surviving_count".equals(rs.getString("name"))) {
                    hasOldColumn = true;
                }
            }
        }
        if (!hasOldColumn) {
            return;
        }
        st.execute("DROP INDEX IF EXISTS ux_cognitive_probe_execution_position");
        st.execute("ALTER TABLE cognitive_probe_execution RENAME TO cognitive_probe_execution_legacy");
        st.execute("""
                CREATE TABLE IF NOT EXISTS cognitive_probe_execution (
                    id TEXT PRIMARY KEY,
                    sequence INTEGER NOT NULL,
                    workspace_id TEXT NOT NULL,
                    episode_id TEXT NOT NULL,
                    environment_id TEXT NOT NULL,
                    experiment_id TEXT NOT NULL,
                    assignment_key TEXT NOT NULL,
                    status TEXT NOT NULL,
                    observation_id TEXT,
                    observed_lamp INTEGER,
                    predicted_lamp TEXT,
                    prediction_unanimous INTEGER,
                    predicted_disagreeing_hypothesis_ids TEXT NOT NULL,
                    discrepancy TEXT,
                    prior_surviving_count INTEGER NOT NULL,
                    authorization_id TEXT NOT NULL,
                    signal_id TEXT NOT NULL,
                    recorded_at TEXT NOT NULL
                )""");
        st.execute("""
                INSERT INTO cognitive_probe_execution(id, sequence, workspace_id, episode_id,
                    environment_id, experiment_id, assignment_key, status, observation_id,
                    observed_lamp, predicted_lamp, prediction_unanimous,
                    predicted_disagreeing_hypothesis_ids, discrepancy, prior_surviving_count,
                    authorization_id, signal_id, recorded_at)
                SELECT id, sequence, workspace_id, episode_id, environment_id, experiment_id,
                    assignment_key, status, observation_id, observed_lamp, predicted_lamp,
                    prediction_unanimous, predicted_disagreeing_hypothesis_ids, discrepancy,
                    prior_surviving_count, authorization_id, signal_id, recorded_at
                FROM cognitive_probe_execution_legacy""");
        st.execute("DROP TABLE cognitive_probe_execution_legacy");
    }

    private void migrate() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS cognitive_schema_meta ("
                    + "key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            // OD-082's second half: the LEARNED CLAIM - a workspace claim the system
            // checked, with the provenance of that check. It is keyed by the PAIR
            // (id, version) for the same reason the procedure is: a re-validation is a new
            // version beside the old one, never an edit of it.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_learned_claim (
                        id TEXT NOT NULL,
                        version TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        claim_id TEXT NOT NULL,
                        proposition TEXT NOT NULL,
                        concept_id TEXT NOT NULL,
                        source_id TEXT NOT NULL,
                        support TEXT NOT NULL,
                        validation_cases INTEGER NOT NULL,
                        validation_agreement REAL NOT NULL,
                        validation_kind TEXT,
                        learned_in_episode TEXT,
                        validation_note TEXT,
                        promoted_at TEXT NOT NULL,
                        PRIMARY KEY (id, version)
                    )""");

            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_episode (
                        id TEXT PRIMARY KEY,
                        workspace_id TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        started_at TEXT NOT NULL,
                        closed_at TEXT
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_prediction (
                        id TEXT PRIMARY KEY,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT NOT NULL,
                        subject TEXT NOT NULL,
                        predicted_value TEXT NOT NULL,
                        basis TEXT NOT NULL,
                        basis_version TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        observed_only INTEGER NOT NULL,
                        case_ids TEXT NOT NULL,
                        made_at TEXT NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_error (
                        id TEXT PRIMARY KEY,
                        workspace_id TEXT NOT NULL,
                        prediction_id TEXT NOT NULL,
                        expected TEXT NOT NULL,
                        observed TEXT NOT NULL,
                        magnitude REAL NOT NULL,
                        disposition TEXT NOT NULL,
                        responsible_model TEXT NOT NULL,
                        responsible_version TEXT NOT NULL,
                        case_ids TEXT NOT NULL,
                        detected_at TEXT NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_task (
                        id TEXT PRIMARY KEY,
                        workspace_id TEXT NOT NULL,
                        origin TEXT NOT NULL,
                        reason TEXT NOT NULL,
                        serves_goal TEXT NOT NULL,
                        expected_benefit TEXT NOT NULL,
                        cost_estimate TEXT NOT NULL,
                        completion_condition TEXT NOT NULL,
                        stop_condition TEXT NOT NULL,
                        allowed_actions TEXT NOT NULL,
                        budget_wall_clock_millis INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        completed_at TEXT
                    )""");
            // W53: the outbox of chain A. The intent to send a bounded cognitive task
            // is written here BEFORE the request is sent, so that a crash between the
            // intent and the answer leaves a row that a reconciliation pass can finish.
            // The row is chain A's own, in chain A's own database, written by chain A's
            // own single writer.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_task_dispatch (
                        request_id TEXT PRIMARY KEY,
                        task_id TEXT NOT NULL,
                        parent_episode_id TEXT,
                        workspace_id TEXT NOT NULL,
                        capability_id TEXT NOT NULL,
                        payload_hash TEXT NOT NULL,
                        state TEXT NOT NULL,
                        remote_responder TEXT,
                        remote_status TEXT,
                        disposition TEXT,
                        disposition_reason TEXT,
                        response_json TEXT,
                        report_json TEXT,
                        report_disposition TEXT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_event (
                        id TEXT PRIMARY KEY,
                        episode_id TEXT NOT NULL,
                        sequence INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        actor TEXT NOT NULL,
                        detail TEXT NOT NULL,
                        occurred_at TEXT NOT NULL
                    )""");
            // W45.0: the durable counter. A row per sequence name, incremented in a
            // transaction, so that a restart cannot reset it and two concurrent callers
            // cannot be handed the same number.
            // W52: the durable PROFILE of the system's own methods. The ledger of measured
            // costs was in the heap, so every restart threw away what the system had
            // learned about how its methods behave, and the selector fell back to the
            // DECLARED complexity — a person's estimate where a measurement belongs. The
            // table holds the aggregate, and the single writer of this database is the only
            // thing that writes it.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_method_measurement (
                        workspace_id TEXT NOT NULL,
                        method_id TEXT NOT NULL,
                        total_nanos INTEGER NOT NULL,
                        calls INTEGER NOT NULL,
                        successes INTEGER NOT NULL,
                        failures INTEGER NOT NULL,
                        updated_at TEXT NOT NULL,
                        PRIMARY KEY (workspace_id, method_id)
                    )""");
            // W53: the VERDICTS of the calls live in their own table, keyed by the stratum
            // they were observed in. The cost of a call is a property of the method and is
            // pooled, exactly as it was in W52; the verdict of a call is a property of the
            // method AND of the request it answered, and pooling it over the strata would
            // answer a different question — "how often does this method behave as recorded,
            // over everything we ever ran it on" — which is not the question the selection
            // asks. The research that forced this states it in
            // docs-v2/research/W53-RESEARCH-D-RELIABILITY-CALIBRATION.md §3.8 and §4.5.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_method_verdict (
                        workspace_id TEXT NOT NULL,
                        method_id TEXT NOT NULL,
                        family TEXT NOT NULL,
                        capability_version TEXT NOT NULL,
                        calls INTEGER NOT NULL,
                        validated INTEGER NOT NULL,
                        incorrect INTEGER NOT NULL,
                        partial_outcome INTEGER NOT NULL,
                        qualified INTEGER NOT NULL DEFAULT 0,
                        unsupported INTEGER NOT NULL,
                        abstained INTEGER NOT NULL,
                        not_evidence INTEGER NOT NULL,
                        updated_at TEXT NOT NULL,
                        PRIMARY KEY (workspace_id, method_id, family, capability_version)
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_sequence (
                        name TEXT PRIMARY KEY,
                        value INTEGER NOT NULL
                    )""");            // W45.0: the durable mapping from an idempotency key to the episode of the
            // request it names. The outcome is stored with it, so a repeated delivery can
            // be answered with the original outcome and no new work.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_idempotency (
                        key TEXT PRIMARY KEY,
                        fingerprint TEXT NOT NULL,
                        episode_id TEXT,
                        signal_id TEXT,
                        state TEXT NOT NULL,
                        outcome TEXT,
                        created_at TEXT NOT NULL,
                        completed_at TEXT
                    )""");
            // W45.1: the lifecycle of a request is a STATE MACHINE, and every transition of
            // it is durable and inspectable.
            //
            // The W45.0 table had two states and no way to say "this request died half way".
            // The columns below carry what the recovery needs: the last durable CHECKPOINT of
            // the execution, the OWNER that claimed it, the stable REQUEST identity, and the
            // classification of a failure or of a recovery.
            addColumnIfMissing(st, "cognitive_task_dispatch", "report_disposition", "TEXT");
            addColumnIfMissing(st, "cognitive_task_dispatch", "parent_episode_id", "TEXT");
            addColumnIfMissing(st, "cognitive_task_dispatch", "request_json", "TEXT");
            addColumnIfMissing(st, "cognitive_task_dispatch", "attempts",
                    "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "cognitive_method_verdict", "qualified",
                    "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "cognitive_idempotency", "checkpoint", "TEXT");
            addColumnIfMissing(st, "cognitive_idempotency", "owner_token", "TEXT");
            addColumnIfMissing(st, "cognitive_idempotency", "owner_pid", "INTEGER");
            addColumnIfMissing(st, "cognitive_idempotency", "request_id", "TEXT");
            addColumnIfMissing(st, "cognitive_idempotency", "signal_sequence", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "cognitive_idempotency", "attempts", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "cognitive_idempotency", "updated_at", "TEXT");
            addColumnIfMissing(st, "cognitive_idempotency", "failure", "TEXT");
            addColumnIfMissing(st, "cognitive_idempotency", "recovery", "TEXT");
            // W45.1: the append-only HISTORY of the request lifecycle. The idempotency row
            // is the current state; this table is how the system got there. A transition
            // never erases the one before it, so a recovery decision can always be read
            // back and explained.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_request_event (
                        id TEXT PRIMARY KEY,
                        key TEXT NOT NULL,
                        request_id TEXT,
                        episode_id TEXT,
                        state TEXT NOT NULL,
                        checkpoint TEXT,
                        detail TEXT,
                        occurred_at TEXT NOT NULL
                    )""");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_request_event_key "
                    + "ON cognitive_request_event(key, occurred_at)");
            // W45.0: the DURABLE REGULATORY STATE.
            //
            // ADR-W44-01 lists the drives among the cognitive state the store persists, and
            // they were the one item on that list that was NOT persisted: the regulatory
            // state lived in the in-memory adapter, so every restart reset the drives to
            // neutral and the document and the implementation disagreed.
            //
            // The state table holds the CURRENT state with a version. The event table holds
            // the provenance of every change — which event moved which drive — and its id is
            // unique, so a replay after a crash is detected instead of applied twice.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_regulatory_state (
                        workspace_id TEXT PRIMARY KEY,
                        state TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        recorded_at TEXT NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_regulatory_event (
                        id TEXT PRIMARY KEY,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT,
                        kind TEXT NOT NULL,
                        magnitude REAL NOT NULL,
                        source TEXT NOT NULL,
                        applied_at TEXT NOT NULL
                    )""");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_event_episode "
                    + "ON cognitive_event(episode_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_prediction_workspace "
                    + "ON cognitive_prediction(workspace_id, made_at)");
            // CRJ-01 / ACTIVE-DISCOVERY: the durable record of an active-discovery journey.
            //
            // THREE tables and not one, and the split is the point. The proposal, the
            // authorization and the execution are three DIFFERENT facts with three different
            // times, and a reader has to be able to tell them apart: a proposal that was
            // never executed is not an observation, an observation that was never proposed
            // is not a discovery, and a decision that came after the fact is not an
            // authorization. A single wide table with nullable columns would let a row be
            // read as any of the three.
            //
            // Every table carries the DURABLE position of its row. The position comes from
            // the store's own counter, so it is allocated inside a transaction, it survives a
            // restart and two concurrent callers can never be handed the same number. The
            // ORDER of the journey is therefore read from the persisted record and not from
            // the order in which the code happened to run.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_probe_proposal (
                        id TEXT PRIMARY KEY,
                        sequence INTEGER NOT NULL,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT NOT NULL,
                        environment_id TEXT NOT NULL,
                        experiment_id TEXT NOT NULL,
                        assignment_key TEXT NOT NULL,
                        state_revision INTEGER NOT NULL,
                        expected_information_gain REAL NOT NULL,
                        rationale_kind TEXT NOT NULL,
                        rationale TEXT NOT NULL,
                        prior_surviving_hypothesis_ids TEXT NOT NULL,
                        prior_surviving_count INTEGER NOT NULL,
                        probed_prediction_assignment_key TEXT,
                        probed_prediction_value TEXT,
                        probed_prediction_unanimous INTEGER,
                        probed_disagreeing_hypothesis_ids TEXT NOT NULL,
                        probed_split_true INTEGER NOT NULL,
                        probed_split_false INTEGER NOT NULL,
                        requested_prediction_assignment_key TEXT,
                        requested_prediction_value TEXT,
                        requested_prediction_unanimous INTEGER,
                        requested_disagreeing_hypothesis_ids TEXT NOT NULL,
                        signal_id TEXT NOT NULL,
                        recorded_at TEXT NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_probe_authorization (
                        id TEXT PRIMARY KEY,
                        sequence INTEGER NOT NULL,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT NOT NULL,
                        environment_id TEXT NOT NULL,
                        experiment_id TEXT NOT NULL,
                        assignment_key TEXT NOT NULL,
                        bound_state_revision INTEGER NOT NULL,
                        current_state_revision INTEGER NOT NULL,
                        action_id TEXT NOT NULL,
                        action_kind TEXT NOT NULL,
                        authorised_by TEXT NOT NULL,
                        required_capability TEXT NOT NULL,
                        authority_status TEXT NOT NULL,
                        authority_allowed_actions TEXT NOT NULL,
                        decision TEXT NOT NULL,
                        code TEXT NOT NULL,
                        detail TEXT NOT NULL,
                        recorded_at TEXT NOT NULL
                    )""");
            // The EXECUTION is the RAW ACTUAL OBSERVATION: what the world answered, what the
            // model predicted, and whether they disagreed. It says NOTHING about what became
            // durable, because it is written before the observation is committed and a row
            // that claimed a case or a narrowed model before the commit would be claiming
            // something that may never happen.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_probe_execution (
                        id TEXT PRIMARY KEY,
                        sequence INTEGER NOT NULL,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT NOT NULL,
                        environment_id TEXT NOT NULL,
                        experiment_id TEXT NOT NULL,
                        assignment_key TEXT NOT NULL,
                        status TEXT NOT NULL,
                        observation_id TEXT,
                        observed_lamp INTEGER,
                        predicted_lamp TEXT,
                        prediction_unanimous INTEGER,
                        predicted_disagreeing_hypothesis_ids TEXT NOT NULL,
                        discrepancy TEXT,
                        prior_surviving_count INTEGER NOT NULL,
                        authorization_id TEXT NOT NULL,
                        signal_id TEXT NOT NULL,
                        recorded_at TEXT NOT NULL
                    )""");
            // The REVISION is the DURABLE APPLIED REVISION: the case the observation became,
            // the survivor count after it, and the rule the model settled on. The row exists
            // only after the observation was committed, so its presence IS the evidence that
            // the commit happened.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_probe_revision (
                        id TEXT PRIMARY KEY,
                        sequence INTEGER NOT NULL,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT NOT NULL,
                        execution_id TEXT NOT NULL,
                        environment_id TEXT NOT NULL,
                        experiment_id TEXT NOT NULL,
                        assignment_key TEXT NOT NULL,
                        case_id TEXT NOT NULL,
                        post_surviving_count INTEGER NOT NULL,
                        settled_statement TEXT,
                        disposition TEXT NOT NULL,
                        recorded_at TEXT NOT NULL
                    )""");
            // The ISSUED AUTHORITY: what the issuer BOUND the permission to. The gate reads
            // this back and compares it with the probe it is about to run; the Action the
            // issuer returns is a candidate and a candidate is not evidence.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_probe_authority (
                        authority_id TEXT PRIMARY KEY,
                        workspace_id TEXT NOT NULL,
                        environment_id TEXT NOT NULL,
                        experiment_id TEXT NOT NULL,
                        assignment_key TEXT NOT NULL,
                        bound_state_revision INTEGER NOT NULL,
                        action_id TEXT NOT NULL,
                        capability TEXT NOT NULL,
                        issued_at TEXT NOT NULL
                    )""");
            // CRJ-01 / WORLD-MODEL-REVISION — the VERSIONED WORLD MODEL. It is keyed by the
            // PAIR (id, version) for the same reason the procedure and the learned claim are:
            // a revision is a new version BESIDE the old one, never an edit of it. The row
            // carries the model's identity, the family it was built from, its parent, the
            // survivors, the provenance of the observation that caused it, the reason and the
            // disposition, and the assumptions and the scope the model claims.
            //
            // The one column that MOVES is `state`: a version is inserted current and is
            // retired when its successor arrives, and that retirement happens in the SAME
            // transaction as the successor's insert. Everything else is written once.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_world_model_revision (
                        id TEXT NOT NULL,
                        version TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        episode_id TEXT NOT NULL,
                        sequence INTEGER NOT NULL,
                        environment_id TEXT NOT NULL,
                        epoch TEXT NOT NULL DEFAULT '',
                        family_id TEXT NOT NULL,
                        family_version TEXT NOT NULL,
                        parent_version TEXT,
                        surviving_hypothesis_ids TEXT NOT NULL,
                        survivor_count INTEGER NOT NULL,
                        prior_surviving_count INTEGER NOT NULL,
                        observation_id TEXT,
                        case_id TEXT,
                        assignment_key TEXT,
                        disposition TEXT NOT NULL,
                        reason TEXT NOT NULL,
                        assumptions TEXT NOT NULL,
                        scope TEXT NOT NULL,
                        state TEXT NOT NULL,
                        recorded_at TEXT NOT NULL,
                        PRIMARY KEY (workspace_id, id, version)
                    )""");
            // A database that already holds these tables — one written by an earlier shape
            // of this wave — gains the columns it lacks. The tables are NEW in this wave and
            // were never released, so the migration is a convenience for a developer's local
            // database and not a promise about any released schema.
            // CRJ-01 / WORLD-MODEL-REVISION — the PROPOSAL now names the MODEL VERSION it was
            // computed from, so that the proposal, the prior prediction and the model version
            // are all precommitted BEFORE the authorised probe. The default is the empty
            // string: a row written before the mechanism existed names no model, and says so.
            addColumnIfMissing(st, "cognitive_probe_proposal", "model_id",
                    "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(st, "cognitive_probe_proposal", "model_version",
                    "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(st, "cognitive_probe_proposal", "rationale_kind",
                    "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(st, "cognitive_probe_proposal",
                    "probed_prediction_assignment_key", "TEXT");
            addColumnIfMissing(st, "cognitive_probe_proposal", "probed_prediction_value", "TEXT");
            addColumnIfMissing(st, "cognitive_probe_proposal", "probed_prediction_unanimous",
                    "INTEGER");
            addColumnIfMissing(st, "cognitive_probe_proposal",
                    "probed_disagreeing_hypothesis_ids", "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(st, "cognitive_probe_proposal", "probed_split_true",
                    "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "cognitive_probe_proposal", "probed_split_false",
                    "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "cognitive_probe_proposal",
                    "requested_prediction_assignment_key", "TEXT");
            addColumnIfMissing(st, "cognitive_probe_proposal", "requested_prediction_value", "TEXT");
            addColumnIfMissing(st, "cognitive_probe_proposal", "requested_prediction_unanimous",
                    "INTEGER");
            addColumnIfMissing(st, "cognitive_probe_proposal",
                    "requested_disagreeing_hypothesis_ids", "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(st, "cognitive_probe_execution",
                    "predicted_disagreeing_hypothesis_ids", "TEXT NOT NULL DEFAULT ''");
            // CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the EPOCH a version belongs to. A model is
            // bound to an environment, an epoch and a set of assumptions, and the epoch is what
            // says WHICH REGIME the version is about. The default is the empty string: a row
            // written before the adaptation wave existed names no epoch, and says so.
            addColumnIfMissing(st, "cognitive_world_model_revision", "epoch",
                    "TEXT NOT NULL DEFAULT ''");
            // CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the ADAPTATION LEDGER. It is an append-only
            // log of what happened when the world stopped being the world the model was built
            // for: the observations and the epoch each of them belongs to, the trusted
            // announcement, the prediction discrepancies, the discriminating measurements, and
            // the six adaptation states the mechanism tells apart.
            //
            // It is a SEPARATE table from the world-model chain on purpose. The chain says
            // which candidates survive; the ledger says which regime the world is in. Merging
            // them would make "the model did not move" and "the world did not change" the same
            // sentence, and they are not.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_world_adaptation (
                        id TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        model_id TEXT NOT NULL,
                        sequence INTEGER NOT NULL,
                        environment_id TEXT NOT NULL,
                        epoch TEXT NOT NULL,
                        epoch_parent TEXT,
                        epoch_boundary_sequence TEXT,
                        regime_id TEXT NOT NULL DEFAULT '',
                        kind TEXT NOT NULL,
                        assignment_key TEXT,
                        predicted_value TEXT,
                        observed_value TEXT,
                        observation_id TEXT,
                        case_id TEXT,
                        model_version TEXT,
                        state TEXT NOT NULL DEFAULT '',
                        reason TEXT NOT NULL,
                        assumptions TEXT NOT NULL,
                        scope TEXT NOT NULL,
                        recorded_at TEXT NOT NULL,
                        PRIMARY KEY (workspace_id, model_id, id)
                    )""");
            // The execution table's EARLIER shape carried three columns the new contract
            // does not have, and one of them was NOT NULL. The table is rebuilt when that
            // shape is found.
            rebuildExecutionTableIfNeeded(st);
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_probe_proposal_position "
                    + "ON cognitive_probe_proposal(episode_id, sequence)");
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_probe_authorization_position "
                    + "ON cognitive_probe_authorization(episode_id, sequence)");
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_probe_execution_position "
                    + "ON cognitive_probe_execution(episode_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_probe_proposal_workspace "
                    + "ON cognitive_probe_proposal(workspace_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_probe_authorization_workspace "
                    + "ON cognitive_probe_authorization(workspace_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_probe_execution_workspace "
                    + "ON cognitive_probe_execution(workspace_id, sequence)");
            // The REVISION takes its place in the same durable order, so it carries the
            // same two indexes: the UNIQUE one that makes a duplicate position impossible,
            // and the workspace one the read filters by.
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_probe_revision_position "
                    + "ON cognitive_probe_revision(episode_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_probe_revision_workspace "
                    + "ON cognitive_probe_revision(workspace_id, sequence)");
            // The world-model chain carries the same two indexes the probe tables carry: the
            // UNIQUE one that makes a duplicate durable position impossible, and the workspace
            // one the read filters by. Isolation is the workspace column's job: one
            // workspace's chain is invisible to another.
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_world_model_revision_position "
                    + "ON cognitive_world_model_revision(episode_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_world_model_revision_workspace "
                    + "ON cognitive_world_model_revision(workspace_id, sequence)");
            // The adaptation ledger is read by (workspace, model) and ordered by the durable
            // position, so the index is over exactly that. The ledger is append-only and its
            // positions are unique inside a model, so the UNIQUE index makes a duplicate
            // durable position impossible — the same guarantee the probe tables carry.
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_world_adaptation_position "
                    + "ON cognitive_world_adaptation(workspace_id, model_id, sequence)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_cognitive_world_adaptation_workspace "
                    + "ON cognitive_world_adaptation(workspace_id, model_id, sequence)");
        }
        migrateProcedureTable();
        createEventPositionIndex();
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_schema_meta(key, value) VALUES('version', ?) "
                        + "ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
            ps.setString(1, Integer.toString(SCHEMA_VERSION));
            ps.executeUpdate();
        }
    }

    /**
     * W45.0 — brings the procedure table to the (id, version) identity.
     *
     * <p>W44 keyed a procedure by its id alone, so a new version of a procedure could only
     * overwrite the old one — which is exactly the silent overwrite the wave forbids. The
     * version is already a field of the {@link Procedure} record, so the key becomes the PAIR
     * (id, version): a new version is a new row and the predecessor survives.</p>
     *
     * <p>The table is created when it is absent and migrated when it still has the W44 shape.
     * The migration copies the existing rows, so a database written by W44 keeps its
     * procedures; the rows it copies carry no {@code validation_kind}, which the record reads
     * as {@link io.matrix.cognitive.algorithms.ValidationKind#IN_SAMPLE}.</p>
     */
    private void migrateProcedureTable() throws SQLException {
        if (!procedureTableExists()) {
            createProcedureTable();
            return;
        }
        if (!procedureTableNeedsVersionKey()) {
            // W53: the table has the right key, and it may still be a table written
            // before the wave added the episode and the note. The two columns are added
            // here, and the rows that predate them keep null in both — a procedure that
            // was learned before the wave can say neither where it was learned nor what
            // its standing rests on, and that is the truth about it.
            try (Statement st = connection.createStatement()) {
                addColumnIfMissing(st, "cognitive_procedure", "learned_in_episode", "TEXT");
                addColumnIfMissing(st, "cognitive_procedure", "validation_note", "TEXT");
                // OD-082: the cost the promotion's OWN validation measured. It is a
                // MEASUREMENT and not part of the procedure's definition, so it is not
                // compared by the immutability check and a re-measurement never rewrites it.
                addColumnIfMissing(st, "cognitive_procedure", "measured_cost_nanos", "INTEGER");
                // CRJ-01 / EPISTEMIC-NECESSITY: WHY a version was retired, and WHAT retired it.
                // The retirement INSTANT was already a column; a retirement without a reason
                // and without the link to the competence that replaced it is a withdrawal a
                // reader cannot audit, and the milestone's own rule is that a retired version
                // keeps its history. The two columns are ADDITIVE: a row written before this
                // milestone keeps null in both, which is the truth about it.
                addColumnIfMissing(st, "cognitive_procedure", "invalidation_reason", "TEXT");
                addColumnIfMissing(st, "cognitive_procedure", "invalidation_cause", "TEXT");
            }
            return;
        }
        try (Statement st = connection.createStatement()) {
            st.execute("DROP TABLE IF EXISTS cognitive_procedure_v2");
            st.execute("""
                    CREATE TABLE cognitive_procedure_v2 (
                        id TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        problem_family TEXT NOT NULL,
                        version TEXT NOT NULL,
                        applicability TEXT NOT NULL,
                        required_facts TEXT NOT NULL,
                        reference_algorithm_id TEXT NOT NULL,
                        validation_cases INTEGER NOT NULL,
                        validation_agreement REAL NOT NULL,
                        use_count INTEGER NOT NULL,
                        failure_count INTEGER NOT NULL,
                        promoted_at TEXT NOT NULL,
                        invalidated_at TEXT,
                        validation_kind TEXT,
                        learned_in_episode TEXT,
                        validation_note TEXT,
                        measured_cost_nanos INTEGER,
                        invalidation_reason TEXT,
                        invalidation_cause TEXT,
                        PRIMARY KEY (id, version)
                    )""");
            // A table written before the validation kind existed carries no such column,
            // and the rows it holds are consistency checks.
            String kindColumn = procedureTableHasValidationKind() ? "validation_kind" : "NULL";
            st.execute("INSERT OR IGNORE INTO cognitive_procedure_v2 (id, workspace_id, name, "
                    + "problem_family, version, applicability, required_facts, "
                    + "reference_algorithm_id, validation_cases, validation_agreement, "
                    + "use_count, failure_count, promoted_at, invalidated_at, validation_kind) "
                    + "SELECT id, workspace_id, name, problem_family, version, applicability, "
                    + "required_facts, reference_algorithm_id, validation_cases, "
                    + "validation_agreement, use_count, failure_count, promoted_at, "
                    + "invalidated_at, " + kindColumn + " FROM cognitive_procedure");
            st.execute("DROP TABLE cognitive_procedure");
            st.execute("ALTER TABLE cognitive_procedure_v2 RENAME TO cognitive_procedure");
        }
    }

    /** Creates the procedure table in the W45.0 shape. */
    private void createProcedureTable() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS cognitive_procedure (
                        id TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        problem_family TEXT NOT NULL,
                        version TEXT NOT NULL,
                        applicability TEXT NOT NULL,
                        required_facts TEXT NOT NULL,
                        reference_algorithm_id TEXT NOT NULL,
                        validation_cases INTEGER NOT NULL,
                        validation_agreement REAL NOT NULL,
                        use_count INTEGER NOT NULL,
                        failure_count INTEGER NOT NULL,
                        promoted_at TEXT NOT NULL,
                        invalidated_at TEXT,
                        validation_kind TEXT,
                        learned_in_episode TEXT,
                        validation_note TEXT,
                        measured_cost_nanos INTEGER,
                        invalidation_reason TEXT,
                        invalidation_cause TEXT,
                        PRIMARY KEY (id, version)
                    )""");
        }
    }

    /** True when the procedure table is there at all. */
    private boolean procedureTableExists() {
        return !procedureTableShape().names().isEmpty();
    }

    /** True when the procedure table still has the W44 primary key (id alone). */
    private boolean procedureTableNeedsVersionKey() {
        return !procedureTableShape().primaryKeyPositions().contains(2);
    }

    /** True when the procedure table already carries the validation kind. */
    private boolean procedureTableHasValidationKind() {
        return procedureTableShape().names().contains("validation_kind");
    }

    /** The columns of the procedure table and their positions in its primary key. */
    private record ProcedureTableShape(List<String> names, List<Integer> primaryKeyPositions) {
    }

    /** Reads the shape of the procedure table. */
    private ProcedureTableShape procedureTableShape() {
        List<String> names = new ArrayList<>();
        List<Integer> positions = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(cognitive_procedure)")) {
            while (rs.next()) {
                names.add(rs.getString("name"));
                // The 'pk' column of PRAGMA table_info is the one-based position of the column
                // in the primary key; 0 means "not in the primary key".
                positions.add(rs.getInt("pk"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to inspect the procedure table", e);
        }
        return new ProcedureTableShape(names, positions);
    }

    /**
     * W45.0 — makes the position of an event inside its episode unique.
     *
     * <p>Two events may not occupy the same position: the trace is an ordered account, and a
     * position that holds two events is an account of nothing. The index is created when it can
     * be created; a database that already holds a duplicated position keeps the Java-level
     * check, which refuses the same write, and the reason is logged rather than hidden.</p>
     */
    private void createEventPositionIndex() {
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_event_position "
                    + "ON cognitive_event(episode_id, sequence)");
        } catch (SQLException e) {
            LOG.log(System.Logger.Level.WARNING,
                    "the existing database holds duplicated event positions; the unique index "
                            + "could not be created and the write-time check remains in force", e);
        }
    }

    // ── the durable sequence ────────────────────────────────────────────────

    /**
     * The next value of a named sequence.
     *
     * <p>The counter lives in the store, so a restart does not reset it, and the increment and
     * the read happen inside one transaction, so two concurrent callers can never be handed the
     * same number. The row is created on first use.</p>
     *
     * @param name the name of the sequence
     * @return the next value, starting at one
     */
    /**
     * Reserves several values of one sequence at once.
     *
     * <p>The reservation happens in one transaction, so a batch of events is given its
     * positions without a transaction per position — and the positions of two concurrent
     * batches can never overlap.</p>
     *
     * @param name  the name of the sequence
     * @param count how many values to reserve
     * @return the FIRST value reserved; the rest follow it
     */
    public synchronized long nextSequence(String name, int count) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("the name of a sequence must not be blank");
        }
        if (count < 1) {
            throw new IllegalArgumentException("the count of reserved values must be positive");
        }
        boolean autoCommit = true;
        try {
            autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT OR IGNORE INTO cognitive_sequence(name, value) VALUES(?, 0)")) {
                ps.setString(1, name);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE cognitive_sequence SET value = value + ? WHERE name = ?")) {
                ps.setInt(1, count);
                ps.setString(2, name);
                ps.executeUpdate();
            }
            long value;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT value FROM cognitive_sequence WHERE name = ?")) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    value = rs.next() ? rs.getLong(1) : 0L;
                }
            }
            connection.commit();
            return value - count + 1L;
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                LOG.log(System.Logger.Level.WARNING, "failed to roll the sequence back", ignored);
            }
            throw new IllegalStateException("failed to allocate the next values of the sequence "
                    + name, e);
        } finally {
            try {
                connection.setAutoCommit(autoCommit);
            } catch (SQLException ignored) {
                LOG.log(System.Logger.Level.WARNING, "failed to restore the auto-commit", ignored);
            }
        }
    }

    public synchronized long nextSequence(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("the name of a sequence must not be blank");
        }
        boolean autoCommit = true;
        try {
            autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            // A counter is not history: the row is created once and then only incremented,
            // so an existing row must not be replaced.
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT OR IGNORE INTO cognitive_sequence(name, value) VALUES(?, 0)")) {
                ps.setString(1, name);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE cognitive_sequence SET value = value + 1 WHERE name = ?")) {
                ps.setString(1, name);
                ps.executeUpdate();
            }
            long value;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT value FROM cognitive_sequence WHERE name = ?")) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    value = rs.next() ? rs.getLong(1) : 0L;
                }
            }
            connection.commit();
            return value;
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                LOG.log(System.Logger.Level.WARNING, "failed to roll the sequence back", ignored);
            }
            throw new IllegalStateException("failed to allocate the next value of the sequence "
                    + name, e);
        } finally {
            try {
                connection.setAutoCommit(autoCommit);
            } catch (SQLException e) {
                LOG.log(System.Logger.Level.WARNING, "failed to restore the autocommit mode", e);
            }
        }
    }

    // ── episodes ─────────────────────────────────────────────────────────────

    /**
     * Opens an episode.
     *
     * <p>The episode is MUTABLE — it is opened here and closed by {@link #closeEpisode} — but the
     * open is an INSERT and never a replace: the summary and the start instant of an episode are
     * the account of what the episode was, and they are never rewritten. Opening an episode
     * that already exists with the same content is an idempotent no-op; opening one that
     * exists with different content is a conflict.</p>
     *
     * @param episodeId  the episode
     * @param workspaceId the workspace the episode belongs to
     * @param summary    what the episode is about
     * @param startedAt  the instant the episode started
     */
    public synchronized void startEpisode(String episodeId, String workspaceId, String summary,
                                          String startedAt) {
        List<String> existing = episodeContent(episodeId);
        if (existing != null) {
            // The open of an episode is compared WITHOUT the closing instant: what must never
            // be rewritten is the account of what the episode WAS — its workspace, its summary
            // and the instant it started. A close that already happened stays as it is.
            if (existing.subList(0, 3).equals(episodeContentOf(workspaceId, summary, startedAt))) {
                return;
            }
            throw new CognitiveConflictException(CognitiveConflictException.Kind.EPISODE_STATE,
                    "episode " + episodeId + " already exists with different content; an episode "
                            + "may be opened only once");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_episode(id, workspace_id, summary, started_at, closed_at) "
                        + "VALUES (?,?,?,?,NULL)")) {
            ps.setString(1, episodeId);
            ps.setString(2, workspaceId);
            ps.setString(3, summary);
            ps.setString(4, startedAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(CognitiveConflictException.Kind.EPISODE_STATE,
                        "episode " + episodeId + " already exists");
            }
            throw new IllegalStateException("failed to record the episode", e);
        }
    }

    /**
     * Opens an episode unless it is already there.
     *
     * <p><b>This is the operation a container that outlives one run needs.</b> An episode is
     * OPENED and later CLOSED, and {@link #startEpisode} is the open — but a caller whose
     * container is keyed by something that repeats (an action identity, a request key) meets
     * the open twice, and the second meeting is not a second episode: it is the same episode,
     * still there, still holding what the first run left in it.</p>
     *
     * <p>So this call opens the episode only when it is ABSENT, and never rewrites one that is
     * already there. The account of what an episode was — its workspace, its summary and the
     * instant it started — belongs to the first writer, and a later caller that disagrees with
     * it does not get to replace it: the episode stands as it was opened. That is the same
     * rule {@link #startEpisode} follows, applied to the case {@code startEpisode} refuses
     * rather than accepts.</p>
     *
     * <p><b>Concurrent callers.</b> Two callers that meet for the first time can both find the
     * episode absent, and both can try to open it. The loser of that race is not an error: the
     * episode is there, and its content is the winner's. The loser is told it did not open
     * anything.</p>
     *
     * @param episodeId  the episode
     * @param workspaceId the workspace the episode belongs to
     * @param summary    what the episode is about
     * @param startedAt  the instant the episode started
     * @return whether THIS call opened the episode; false when it was already there
     */
    public synchronized boolean ensureEpisode(String episodeId, String workspaceId, String summary,
                                               String startedAt) {
        if (episodeContent(episodeId) != null) {
            return false;
        }
        try {
            startEpisode(episodeId, workspaceId, summary, startedAt);
            return true;
        } catch (CognitiveConflictException alreadyThere) {
            // another writer opened the episode between the check and the insert; the episode
            // exists, and its account is not this caller's to rewrite
            return false;
        }
    }

    /**
     * Closes an episode.
     *
     * <p>An explicit UPDATE of {@code closed_at} and of nothing else: the summary and the start
     * instant of a closed episode are never rewritten. Closing an episode that is already closed
     * with the same instant is a no-op; closing it with a different instant is a conflict.</p>
     *
     * @param episodeId the episode
     * @param closedAt  the instant the episode ended
     */
    public synchronized void closeEpisode(String episodeId, String closedAt) {
        List<String> existing = episodeContent(episodeId);
        if (existing == null) {
            throw new CognitiveConflictException(CognitiveConflictException.Kind.EPISODE_STATE,
                    "episode " + episodeId + " was never opened");
        }
        if (existing.get(3) != null) {
            if (existing.get(3).equals(closedAt)) {
                return;
            }
            throw new CognitiveConflictException(CognitiveConflictException.Kind.EPISODE_STATE,
                    "episode " + episodeId + " is already closed at " + existing.get(3));
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_episode SET closed_at = ? WHERE id = ? AND closed_at IS NULL")) {
            ps.setString(1, closedAt);
            ps.setString(2, episodeId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to close the episode", e);
        }
    }

    /** The stored content of an episode: workspace, summary, started_at, closed_at. */
    private List<String> episodeContent(String episodeId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, summary, started_at, closed_at FROM cognitive_episode "
                        + "WHERE id = ?")) {
            ps.setString(1, episodeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString(1));
                content.add(rs.getString(2));
                content.add(rs.getString(3));
                content.add(rs.getString(4));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the episode " + episodeId, e);
        }
    }

    private static List<String> episodeContentOf(String workspaceId, String summary,
                                                  String startedAt) {
        List<String> content = new ArrayList<>();
        content.add(workspaceId);
        content.add(summary);
        content.add(startedAt);
        return content;
    }

    /** The episodes of a workspace, newest last. */
    public synchronized List<String> episodes(String workspaceId) {
        List<String> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id FROM cognitive_episode WHERE workspace_id = ? ORDER BY started_at, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString("id"));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the episodes", e);
        }
        return out;
    }

    // ── predictions ──────────────────────────────────────────────────────────

    /**
     * Records a prediction.
     *
     * <p>A prediction is an IMMUTABLE fact of an episode: it is what the system believed BEFORE
     * the outcome was known, and it is the thing an error is measured against. It is therefore
     * insert-only. The same prediction written again with the same content is a no-op; with
     * different content it is a conflict.</p>
     *
     * @param prediction the prediction
     */
    public synchronized void recordPrediction(Prediction prediction) {
        List<String> existing = predictionContent(prediction.id());
        if (existing != null) {
            if (existing.equals(predictionContentOf(prediction))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "prediction " + prediction.id() + " already exists with different content; "
                            + "a prediction of an episode is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_prediction(id, workspace_id, episode_id, subject, "
                        + "predicted_value, basis, basis_version, confidence, observed_only, "
                        + "case_ids, made_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, prediction.id());
            ps.setString(2, prediction.workspaceId());
            ps.setString(3, prediction.episodeId());
            ps.setString(4, prediction.subject());
            ps.setString(5, prediction.predictedValue());
            ps.setString(6, prediction.basis());
            ps.setString(7, prediction.basisVersion());
            ps.setDouble(8, prediction.confidence());
            ps.setInt(9, prediction.observedOnly() ? 1 : 0);
            ps.setString(10, String.join(",", prediction.caseIds()));
            ps.setString(11, prediction.madeAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "prediction " + prediction.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the prediction", e);
        }
    }

    /** The stored content of a prediction, or null when it does not exist. */
    private List<String> predictionContent(String predictionId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, episode_id, subject, predicted_value, basis, basis_version, "
                        + "confidence, observed_only, case_ids, made_at FROM cognitive_prediction "
                        + "WHERE id = ?")) {
            ps.setString(1, predictionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString(1));
                content.add(rs.getString(2));
                content.add(rs.getString(3));
                content.add(rs.getString(4));
                content.add(rs.getString(5));
                content.add(rs.getString(6));
                content.add(Double.toString(rs.getDouble(7)));
                content.add(rs.getInt(8) == 1 ? "true" : "false");
                content.add(rs.getString(9));
                content.add(rs.getString(10));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the prediction " + predictionId, e);
        }
    }

    private static List<String> predictionContentOf(Prediction prediction) {
        List<String> content = new ArrayList<>();
        content.add(prediction.workspaceId());
        content.add(prediction.episodeId());
        content.add(prediction.subject());
        content.add(prediction.predictedValue());
        content.add(prediction.basis());
        content.add(prediction.basisVersion());
        content.add(Double.toString(prediction.confidence()));
        content.add(prediction.observedOnly() ? "true" : "false");
        content.add(String.join(",", prediction.caseIds()));
        content.add(prediction.madeAt());
        return content;
    }

    /** The predictions of a workspace, newest last. */
    public synchronized List<Prediction> predictions(String workspaceId) {
        List<Prediction> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, episode_id, subject, predicted_value, basis, "
                        + "basis_version, confidence, observed_only, case_ids, made_at "
                        + "FROM cognitive_prediction WHERE workspace_id = ? ORDER BY made_at, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new Prediction(rs.getString("id"), rs.getString("workspace_id"),
                            rs.getString("episode_id"), rs.getString("subject"),
                            rs.getString("predicted_value"), rs.getString("basis"),
                            rs.getString("basis_version"), rs.getDouble("confidence"),
                            rs.getInt("observed_only") == 1,
                            splitList(rs.getString("case_ids")), rs.getString("made_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the predictions", e);
        }
        return out;
    }

    // ── errors ───────────────────────────────────────────────────────────────

    /**
     * Records a prediction error.
     *
     * <p>An error is an IMMUTABLE fact: it is the record that a prediction was falsified, and
     * it must survive whatever happens afterwards. Insert-only, with the same content check as
     * the other facts.</p>
     *
     * @param error the error
     */
    public synchronized void recordError(ErrorSignal error) {
        List<String> existing = errorContent(error.id());
        if (existing != null) {
            if (existing.equals(errorContentOf(error))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "error " + error.id() + " already exists with different content; an error of "
                            + "an episode is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_error(id, workspace_id, prediction_id, expected, "
                        + "observed, magnitude, disposition, responsible_model, "
                        + "responsible_version, case_ids, detected_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, error.id());
            ps.setString(2, error.workspaceId());
            ps.setString(3, error.predictionId());
            ps.setString(4, error.expected());
            ps.setString(5, error.observed());
            ps.setDouble(6, error.magnitude());
            ps.setString(7, error.disposition().name());
            ps.setString(8, error.responsibleModel());
            ps.setString(9, error.responsibleVersion());
            ps.setString(10, String.join(",", error.caseIds()));
            ps.setString(11, error.detectedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "error " + error.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the error", e);
        }
    }

    /** The stored content of an error, or null when it does not exist. */
    private List<String> errorContent(String errorId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, prediction_id, expected, observed, magnitude, disposition, "
                        + "responsible_model, responsible_version, case_ids, detected_at "
                        + "FROM cognitive_error WHERE id = ?")) {
            ps.setString(1, errorId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString(1));
                content.add(rs.getString(2));
                content.add(rs.getString(3));
                content.add(rs.getString(4));
                content.add(Double.toString(rs.getDouble(5)));
                content.add(rs.getString(6));
                content.add(rs.getString(7));
                content.add(rs.getString(8));
                content.add(rs.getString(9));
                content.add(rs.getString(10));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the error " + errorId, e);
        }
    }

    private static List<String> errorContentOf(ErrorSignal error) {
        List<String> content = new ArrayList<>();
        content.add(error.workspaceId());
        content.add(error.predictionId());
        content.add(error.expected());
        content.add(error.observed());
        content.add(Double.toString(error.magnitude()));
        content.add(error.disposition().name());
        content.add(error.responsibleModel());
        content.add(error.responsibleVersion());
        content.add(String.join(",", error.caseIds()));
        content.add(error.detectedAt());
        return content;
    }

    /** The prediction errors of a workspace, newest last. */
    public synchronized List<ErrorSignal> errors(String workspaceId) {
        List<ErrorSignal> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, prediction_id, expected, observed, magnitude, disposition, "
                        + "responsible_model, responsible_version, case_ids, detected_at "
                        + "FROM cognitive_error WHERE workspace_id = ? ORDER BY detected_at, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new ErrorSignal(rs.getString("id"), rs.getString("workspace_id"),
                            rs.getString("prediction_id"), rs.getString("expected"),
                            rs.getString("observed"), rs.getDouble("magnitude"),
                            ErrorSignal.Disposition.valueOf(rs.getString("disposition")),
                            rs.getString("responsible_model"), rs.getString("responsible_version"),
                            splitList(rs.getString("case_ids")), rs.getString("detected_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the errors", e);
        }
        return out;
    }

    // ── procedures ───────────────────────────────────────────────────────────

    /**
     * Records a promoted procedure VERSION.
     *
     * <p>A procedure is a versioned thing, and the version is already a field of the
     * {@link Procedure} record: the identity of a version is the pair (id, version). Writing the
     * same pair again is an idempotent no-op — the version that is stored keeps the measurement
     * it was promoted with; writing the same id with a NEW version adds a row and leaves the
     * predecessor in place, so a new version can never silently overwrite an older one.</p>
     *
     * <p>The content that makes a version a version is its DEFINITION: what it is, what family
     * it belongs to, when it applies, what it needs and what it falls back on, and the quality
     * it was validated at. The counters and the promotion instant are the MEASUREMENT of that
     * version, and they are not part of the definition: re-promoting the same version with a
     * later instant is the same version, not a new one.</p>
     *
     * @param workspaceId the workspace the procedure belongs to
     * @param procedure   the version
     */
    public synchronized void recordProcedure(String workspaceId, Procedure procedure) {
        recordProcedure(workspaceId, procedure, null);
    }

    /**
     * Records a procedure with the cost its promotion MEASURED.
     *
     * <p><b>Why the measured cost is separate from the definition.</b> The cost is a
     * MEASUREMENT of this version, like the counters and the promotion instant: it is not
     * part of what the procedure IS, so the immutability check does not compare it, and a
     * later re-measurement never rewrites the one the promotion was made with.</p>
     *
     * <p><b>Why the promotion measures it at all.</b> A procedure's first selection is made
     * before it has ever run, so the selector weighs it by its <b>declared</b> cost — a
     * promise. The promotion has already run the restricted reading on its held-out cases,
     * so it knows what the reading actually costs, and a promotion that carries that
     * measurement makes the FIRST decision rest on a measurement too.</p>
     *
     * @param workspaceId     the workspace the procedure belongs to
     * @param procedure       the version
     * @param measuredCostNanos the cost the promotion measured, in nanoseconds; null when
     *                        nothing was measured
     */
    public synchronized void recordProcedure(String workspaceId, Procedure procedure,
                                            Long measuredCostNanos) {
        List<String> existing = procedureContent(procedure.id(), procedure.version());
        if (existing != null) {
            if (existing.equals(procedureDefinitionOf(procedure))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "procedure " + procedure.id() + " version " + procedure.version()
                            + " already exists with a different definition; a version of a "
                            + "procedure is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_procedure(id, workspace_id, name, problem_family, "
                        + "version, applicability, required_facts, reference_algorithm_id, "
                        + "validation_cases, validation_agreement, use_count, failure_count, "
                        + "promoted_at, invalidated_at, validation_kind, learned_in_episode, "
                        + "validation_note, measured_cost_nanos) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, procedure.id());
            ps.setString(2, workspaceId);
            ps.setString(3, procedure.name());
            ps.setString(4, procedure.problemFamily());
            ps.setString(5, procedure.version());
            ps.setString(6, procedure.applicability());
            ps.setString(7, String.join(",", procedure.requiredFacts()));
            ps.setString(8, procedure.referenceAlgorithmId());
            ps.setInt(9, procedure.validationCases());
            ps.setDouble(10, procedure.validationAgreement());
            ps.setInt(11, procedure.useCount());
            ps.setInt(12, procedure.failureCount());
            ps.setString(13, procedure.promotedAt());
            ps.setString(14, procedure.invalidatedAt());
            ps.setString(15, procedure.validationKind() == null
                    ? ValidationKind.IN_SAMPLE.name() : procedure.validationKind().name());
            ps.setString(16, procedure.learnedInEpisode());
            ps.setString(17, procedure.validationNote());
            if (measuredCostNanos == null) {
                ps.setNull(18, java.sql.Types.INTEGER);
            } else {
                ps.setLong(18, measuredCostNanos);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "procedure " + procedure.id() + " version " + procedure.version()
                                + " already exists");
            }
            throw new IllegalStateException("failed to record the procedure", e);
        }
    }

    /**
     * The record of a version's retirement.
     *
     * @param invalidatedAt the instant the version was withdrawn, or null when it is active
     * @param reason        why it was withdrawn
     * @param cause         what retired it — the competence that replaced it, or the task that
     *                      showed it could not be used
     */
    public record ProcedureInvalidation(String invalidatedAt, String reason, String cause) {

        public ProcedureInvalidation {
            reason = reason == null ? "" : reason;
            cause = cause == null ? "" : cause;
        }
    }

    /**
     * Retires a stored procedure VERSION, durably.
     *
     * <p><b>Why this is an operation and not a re-write.</b> A procedure version is immutable:
     * its DEFINITION is what makes it a version, and the store refuses to rewrite it. The
     * retirement is not part of the definition — it is the version's <b>standing</b>, and the
     * standing was already a column ({@code invalidated_at}) that the definition does not
     * compare. Writing a retired version through {@link #recordProcedure} therefore does
     * nothing at all: the write is accepted as "the same definition" and dropped, the version
     * stays active, and the route keeps serving it. The COMPETENCE-REACH milestone measured
     * exactly that and recorded it as the falsification of the durable retire.</p>
     *
     * <p><b>What this does instead.</b> It writes the retirement instant, the reason and the
     * causal link into the version's own row, and it does so with a single conditional
     * statement: a version that is already retired is not retired twice, and two callers that
     * race produce one retirement and one refusal. The definition is untouched, so the
     * immutable record is still immutable — a retired version stays <b>readable</b>, with its
     * history, and it is simply no longer offered to the selector.</p>
     *
     * <p><b>Why the reason and the cause are separate.</b> The reason says why this version
     * stopped being usable; the cause says what made that decision — the competence that
     * replaced it, or the task whose evidence it could not carry. A reader who wants to know
     * whether a withdrawal was a correction or a replacement needs both, and a single field
     * would have to choose.</p>
     *
     * @param workspaceId the workspace the version belongs to
     * @param procedureId the procedure
     * @param version     the version
     * @param at          the instant the version was withdrawn; supplied by the caller, never
     *                    read from a clock
     * @param reason      why it was withdrawn
     * @param cause       what retired it
     * @return whether this call performed the retirement
     */
    public synchronized boolean retireProcedure(String workspaceId, String procedureId,
            String version, String at, String reason, String cause) {
        if (procedureId == null || procedureId.isBlank() || version == null || version.isBlank()) {
            throw new IllegalArgumentException("a retirement names the procedure and the version");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_procedure SET invalidated_at = ?, invalidation_reason = ?, "
                        + "invalidation_cause = ? WHERE workspace_id = ? AND id = ? AND version = ? "
                        + "AND invalidated_at IS NULL")) {
            ps.setString(1, at);
            ps.setString(2, reason);
            ps.setString(3, cause);
            ps.setString(4, workspaceId);
            ps.setString(5, procedureId);
            ps.setString(6, version);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to retire the procedure " + procedureId, e);
        }
    }

    /**
     * The retirement of a stored procedure version.
     *
     * @param workspaceId the workspace the version belongs to
     * @param procedureId the procedure
     * @param version     the version
     * @return the retirement, or null when the version is unknown
     */
    public synchronized ProcedureInvalidation procedureInvalidation(String workspaceId,
            String procedureId, String version) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT invalidated_at, invalidation_reason, invalidation_cause "
                        + "FROM cognitive_procedure WHERE workspace_id = ? AND id = ? "
                        + "AND version = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, procedureId);
            ps.setString(3, version);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new ProcedureInvalidation(rs.getString(1), rs.getString(2), rs.getString(3));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the retirement of " + procedureId, e);
        }
    }

    /** The definition of a stored procedure version, or null when it does not exist. */
    private List<String> procedureContent(String procedureId, String version) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT name, problem_family, applicability, required_facts, "
                        + "reference_algorithm_id, validation_agreement, validation_kind, "
                        + "learned_in_episode, validation_note "
                        + "FROM cognitive_procedure WHERE id = ? AND version = ?")) {
            ps.setString(1, procedureId);
            ps.setString(2, version);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString(1));
                content.add(rs.getString(2));
                content.add(rs.getString(3));
                content.add(rs.getString(4));
                content.add(rs.getString(5));
                content.add(Double.toString(rs.getDouble(6)));
                // A row that was written before the validation kind existed reads as the
                // consistency check it was, and the record says the same thing.
                String kind = rs.getString(7);
                content.add(kind == null ? ValidationKind.IN_SAMPLE.name() : kind);
                // W53: the episode the procedure was learned in and the note that says
                // what its standing rests on are part of its definition. A procedure whose
                // definition may change in place is not an immutable record.
                content.add(rs.getString(8));
                content.add(rs.getString(9));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the procedure " + procedureId, e);
        }
    }

    private static List<String> procedureDefinitionOf(Procedure procedure) {
        List<String> content = new ArrayList<>();
        content.add(procedure.name());
        content.add(procedure.problemFamily());
        content.add(procedure.applicability());
        content.add(String.join(",", new java.util.TreeSet<>(procedure.requiredFacts())));
        content.add(procedure.referenceAlgorithmId());
        content.add(Double.toString(procedure.validationAgreement()));
        content.add(procedure.validationKind() == null
                ? ValidationKind.IN_SAMPLE.name() : procedure.validationKind().name());
        // W53: the episode the procedure was learned in and the note that says what its
        // standing rests on are part of its definition.
        content.add(procedure.learnedInEpisode());
        content.add(procedure.validationNote());
        return content;
    }

    /**
     * The procedures of a workspace.
     *
     * <p>The versions of one procedure are ordered newest first, so that the caller that wants
     * the current version of a procedure sees it before its predecessors.</p>
     *
     * @param workspaceId the workspace
     * @return the procedure versions
     */
    public synchronized List<Procedure> procedures(String workspaceId) {
        List<Procedure> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, name, problem_family, version, applicability, required_facts, "
                        + "reference_algorithm_id, validation_cases, validation_agreement, "
                        + "use_count, failure_count, promoted_at, invalidated_at, validation_kind, "
                        + "learned_in_episode, validation_note "
                        + "FROM cognitive_procedure WHERE workspace_id = ? "
                        + "ORDER BY id, promoted_at DESC, version DESC")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String kind = rs.getString(14);
                    out.add(new Procedure(rs.getString("id"), rs.getString("name"),
                            rs.getString("problem_family"), rs.getString("version"),
                            rs.getString("applicability"), splitSet(rs.getString("required_facts")),
                            rs.getString("reference_algorithm_id"),
                            rs.getInt("validation_cases"), rs.getDouble("validation_agreement"),
                            rs.getInt("use_count"), rs.getInt("failure_count"),
                            rs.getString("promoted_at"), rs.getString("invalidated_at"),
                            kind == null ? ValidationKind.IN_SAMPLE
                                    : ValidationKind.valueOf(kind),
                            rs.getString("learned_in_episode"),
                            rs.getString("validation_note")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the procedures", e);
        }
        return out;
    }

    // ── the learned claims ───────────────────────────────────────────────────

    /**
     * Records a learned claim.
     *
     * <p><b>The same rule as a procedure's version.</b> The identity of a learned claim is
     * the PAIR (id, version): a re-validation is a new row beside the old one, and the
     * predecessor survives. Writing the same pair again with the same definition is a no-op;
     * writing it with a DIFFERENT definition is a conflict, because a version of a learned
     * claim is never rewritten.</p>
     *
     * @param workspaceId the workspace the claim belongs to
     * @param claim       the learned claim
     */
    public synchronized void recordLearnedClaim(String workspaceId,
                                                io.matrix.cognitive.report.LearnedClaim claim) {
        List<String> existing = learnedClaimContent(claim.id(), claim.version());
        List<String> definition = learnedClaimDefinitionOf(claim);
        if (existing != null) {
            if (existing.equals(definition)) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "learned claim " + claim.id() + " version " + claim.version()
                            + " already exists with a different definition; a version of a "
                            + "learned claim is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_learned_claim(id, version, workspace_id, claim_id, "
                        + "proposition, concept_id, source_id, support, validation_cases, "
                        + "validation_agreement, validation_kind, learned_in_episode, "
                        + "validation_note, promoted_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, claim.id());
            ps.setString(2, claim.version());
            ps.setString(3, workspaceId);
            ps.setString(4, claim.claimId());
            ps.setString(5, claim.proposition());
            ps.setString(6, claim.conceptId());
            ps.setString(7, claim.sourceId());
            ps.setString(8, String.join(",", claim.support()));
            ps.setInt(9, claim.validationCases());
            ps.setDouble(10, claim.agreement());
            ps.setString(11, claim.validationKind().name());
            ps.setString(12, claim.learnedInEpisode());
            ps.setString(13, claim.validationNote());
            ps.setString(14, claim.promotedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "learned claim " + claim.id() + " version " + claim.version()
                                + " already exists");
            }
            throw new IllegalStateException("failed to record the learned claim", e);
        }
    }

    /**
     * The cost a promotion measured for a procedure version.
     *
     * @param workspaceId the workspace
     * @param procedureId the procedure
     * @param version     the version
     * @return the measured cost in nanoseconds, or null when the promotion measured nothing
     */
    public synchronized Long procedureMeasuredCostNanos(String workspaceId, String procedureId,
                                                         String version) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT measured_cost_nanos FROM cognitive_procedure WHERE workspace_id = ? "
                        + "AND id = ? AND version = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, procedureId);
            ps.setString(3, version);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                long value = rs.getLong(1);
                return rs.wasNull() ? null : value;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the procedure's measured cost", e);
        }
    }

    /**
     * The learned claims of a workspace, newest first.
     *
     * @param workspaceId the workspace
     * @return the learned claims
     */
    public synchronized List<io.matrix.cognitive.report.LearnedClaim> learnedClaims(
            String workspaceId) {
        List<io.matrix.cognitive.report.LearnedClaim> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, version, workspace_id, claim_id, proposition, concept_id, source_id, "
                        + "support, validation_cases, validation_agreement, validation_kind, "
                        + "learned_in_episode, validation_note, promoted_at "
                        + "FROM cognitive_learned_claim WHERE workspace_id = ? "
                        + "ORDER BY promoted_at DESC, id, version DESC")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String kind = rs.getString("validation_kind");
                    out.add(new io.matrix.cognitive.report.LearnedClaim(
                            rs.getString("id"), rs.getString("version"),
                            rs.getString("workspace_id"), rs.getString("claim_id"),
                            rs.getString("proposition"), rs.getString("concept_id"),
                            rs.getString("source_id"), splitSet(rs.getString("support")),
                            rs.getInt("validation_cases"),
                            rs.getDouble("validation_agreement"),
                            kind == null ? ValidationKind.INDEPENDENT
                                    : ValidationKind.valueOf(kind),
                            rs.getString("learned_in_episode"),
                            rs.getString("validation_note"),
                            rs.getString("promoted_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the learned claims", e);
        }
        return out;
    }

    /** The stored content of a learned claim, or null when it does not exist. */
    private List<String> learnedClaimContent(String id, String version) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, claim_id, proposition, concept_id, source_id, support, "
                        + "validation_cases, validation_agreement, validation_kind, "
                        + "learned_in_episode, validation_note, promoted_at "
                        + "FROM cognitive_learned_claim WHERE id = ? AND version = ?")) {
            ps.setString(1, id);
            ps.setString(2, version);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString(1));
                content.add(rs.getString(2));
                content.add(rs.getString(3));
                content.add(rs.getString(4));
                content.add(rs.getString(5));
                content.add(rs.getString(6));
                content.add(rs.getString(7));
                content.add(rs.getString(8));
                content.add(rs.getString(9));
                content.add(rs.getString(10));
                content.add(rs.getString(11));
                content.add(rs.getString(12));
                content.add(rs.getString(13));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the learned claim", e);
        }
    }

    /** The definition of a learned claim, in the order the content is read. */
    private List<String> learnedClaimDefinitionOf(
            io.matrix.cognitive.report.LearnedClaim claim) {
        List<String> content = new ArrayList<>();
        content.add(claim.workspaceId());
        content.add(claim.claimId());
        content.add(claim.proposition());
        content.add(claim.conceptId());
        content.add(claim.sourceId());
        content.add(String.join(",", claim.support()));
        content.add(String.valueOf(claim.validationCases()));
        content.add(String.valueOf(claim.agreement()));
        content.add(claim.validationKind().name());
        content.add(claim.learnedInEpisode());
        content.add(claim.validationNote());
        content.add(claim.promotedAt());
        return content;
    }

    // ── the durable profile of the methods ───────────────────────────────────

    /**
     * W52 — records one measured call of a method.
     *
     * <p>The aggregate is updated in place: the profile is the sum of what the system has
     * measured, and a call that arrives after a restart adds to what the previous process
     * left behind. That is the whole point of the table — the measurement of the method is
     * not the measurement of the process.</p>
     *
     * @param workspaceId the workspace the measurement belongs to
     * @param methodId    the method that was run
     * @param nanos       how long it took, in nanoseconds
     * @param succeeded   whether it completed without throwing
     * @param at          the instant of the measurement
     */
    @Override
    public synchronized void recordMeasurement(String workspaceId, String methodId, long nanos,
                                   boolean succeeded, String at) {
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("the workspace of a measurement must not be blank");
        }
        if (methodId == null || methodId.isBlank()) {
            throw new IllegalArgumentException("the method of a measurement must not be blank");
        }
        if (nanos < 0L) {
            throw new IllegalArgumentException("measured nanoseconds must not be negative");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_method_measurement(workspace_id, method_id, total_nanos, "
                        + "calls, successes, failures, updated_at) VALUES (?,?,?,?,?,?,?) "
                        + "ON CONFLICT(workspace_id, method_id) DO UPDATE SET "
                        + "total_nanos = total_nanos + excluded.total_nanos, "
                        + "calls = calls + excluded.calls, "
                        + "successes = successes + excluded.successes, "
                        + "failures = failures + excluded.failures, "
                        + "updated_at = excluded.updated_at")) {
            ps.setString(1, workspaceId);
            ps.setString(2, methodId);
            ps.setLong(3, nanos);
            ps.setInt(4, 1);
            ps.setInt(5, succeeded ? 1 : 0);
            ps.setInt(6, succeeded ? 0 : 1);
            ps.setString(7, at == null ? "" : at);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("the measurement could not be written: "
                    + e.getMessage(), e);
        }
    }

    /**
     * W53 — records the verdict of one call of a method, in the stratum it was observed in.
     *
     * <p>The verdict is a separate record from the cost on purpose: the cost of a call is a
     * property of the method and is pooled over the strata, while the verdict is a property
     * of the method <i>and</i> of the request it answered. The two are written by two
     * statements, so a crash between them loses one observation rather than inventing one —
     * and a lost observation makes the estimate <i>less</i> certain, never more.</p>
     *
     * @param workspaceId       the workspace the verdict belongs to
     * @param methodId          the method that was run
     * @param family            the family of the request it answered
     * @param capabilityVersion the version of the capability that ran
     * @param outcome           the kind of outcome the call had
     * @param at                the instant of the call
     */
    @Override
    public synchronized void recordVerdict(String workspaceId, String methodId, String family,
                               String capabilityVersion,
                               io.matrix.cognitive.algorithms.MethodOutcome outcome, String at) {
        if (workspaceId == null || workspaceId.isBlank()) {
            throw new IllegalArgumentException("the workspace of a verdict must not be blank");
        }
        if (methodId == null || methodId.isBlank()) {
            throw new IllegalArgumentException("the method of a verdict must not be blank");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("the outcome of a verdict must not be null");
        }
        String stratumFamily = family == null ? "" : family;
        String stratumVersion = capabilityVersion == null ? "" : capabilityVersion;
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_method_verdict(workspace_id, method_id, family, "
                        + "capability_version, calls, validated, incorrect, partial_outcome, "
                        + "qualified, unsupported, abstained, not_evidence, updated_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) "
                        + "ON CONFLICT(workspace_id, method_id, family, capability_version) "
                        + "DO UPDATE SET "
                        + "calls = calls + excluded.calls, "
                        + "validated = validated + excluded.validated, "
                        + "incorrect = incorrect + excluded.incorrect, "
                        + "partial_outcome = partial_outcome + excluded.partial_outcome, "
                        + "qualified = qualified + excluded.qualified, "
                        + "unsupported = unsupported + excluded.unsupported, "
                        + "abstained = abstained + excluded.abstained, "
                        + "not_evidence = not_evidence + excluded.not_evidence, "
                        + "updated_at = excluded.updated_at")) {
            ps.setString(1, workspaceId);
            ps.setString(2, methodId);
            ps.setString(3, stratumFamily);
            ps.setString(4, stratumVersion);
            ps.setInt(5, 1);
            ps.setInt(6, outcome == io.matrix.cognitive.algorithms.MethodOutcome.VALIDATED ? 1 : 0);
            ps.setInt(7, outcome == io.matrix.cognitive.algorithms.MethodOutcome.INCORRECT ? 1 : 0);
            ps.setInt(8, outcome == io.matrix.cognitive.algorithms.MethodOutcome.PARTIAL ? 1 : 0);
            ps.setInt(9, outcome == io.matrix.cognitive.algorithms.MethodOutcome.QUALIFIED ? 1 : 0);
            ps.setInt(10, outcome == io.matrix.cognitive.algorithms.MethodOutcome.UNSUPPORTED ? 1 : 0);
            ps.setInt(11, outcome == io.matrix.cognitive.algorithms.MethodOutcome.ABSTAINED ? 1 : 0);
            ps.setInt(12, outcome.notEvidence() ? 1 : 0);
            ps.setString(13, at == null ? "" : at);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("the verdict could not be written: "
                    + e.getMessage(), e);
        }
    }

    /**
     * W53 — the verdicts of a workspace, read back after a restart.
     *
     * @param workspaceId the workspace
     * @return the verdicts, never null
     */
    @Override
    public synchronized List<io.matrix.cognitive.algorithms.MethodVerdict> verdicts(String workspaceId) {
        List<io.matrix.cognitive.algorithms.MethodVerdict> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT method_id, family, capability_version, calls, validated, incorrect, "
                        + "partial_outcome, qualified, unsupported, abstained, not_evidence "
                        + "FROM cognitive_method_verdict WHERE workspace_id = ? "
                        + "ORDER BY method_id, family, capability_version")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new io.matrix.cognitive.algorithms.MethodVerdict(
                            rs.getString("method_id"), rs.getString("family"),
                            rs.getString("capability_version"), rs.getInt("calls"),
                            rs.getInt("validated"), rs.getInt("incorrect"),
                            rs.getInt("partial_outcome"), rs.getInt("qualified"),
                            rs.getInt("unsupported"), rs.getInt("abstained"),
                            rs.getInt("not_evidence")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("the verdicts could not be read: "
                    + e.getMessage(), e);
        }
        return out;
    }

    /**
     * W52 — the measurements of a workspace, read back after a restart.
     *
     * @param workspaceId the workspace
     * @return the measurements, never null
     */
    @Override
    public synchronized List<io.matrix.cognitive.algorithms.CostLedger.Measurement> measurements(String workspaceId) {
        List<io.matrix.cognitive.algorithms.CostLedger.Measurement> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT method_id, total_nanos, calls, successes, failures "
                        + "FROM cognitive_method_measurement WHERE workspace_id = ? "
                        + "ORDER BY method_id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new io.matrix.cognitive.algorithms.CostLedger.Measurement(rs.getString("method_id"),
                            rs.getLong("total_nanos"), rs.getInt("calls"),
                            rs.getInt("successes"), rs.getInt("failures")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("the measurements could not be read: "
                    + e.getMessage(), e);
        }
        return List.copyOf(out);
    }

    // ── tasks ────────────────────────────────────────────────────────────────

    /**
     * Records an internal task.
     *
     * <p>A task is an IMMUTABLE fact of an episode: it is the declaration the system made of
     * its own next step, with its reason, its budget and its stop condition. It is insert-only,
     * with the same content check as the other facts.</p>
     *
     * @param task the task
     */
    public synchronized void recordTask(CognitiveTask task) {
        List<String> existing = taskContent(task.id());
        if (existing != null) {
            if (existing.equals(taskContentOf(task))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "task " + task.id() + " already exists with different content; a task of an "
                            + "episode is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_task(id, workspace_id, origin, reason, serves_goal, "
                        + "expected_benefit, cost_estimate, completion_condition, stop_condition, "
                        + "allowed_actions, budget_wall_clock_millis, status, created_at, "
                        + "completed_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, task.id());
            ps.setString(2, task.workspaceId());
            ps.setString(3, task.origin());
            ps.setString(4, task.reason());
            ps.setString(5, task.servesGoal());
            ps.setString(6, task.expectedBenefit());
            ps.setString(7, task.costEstimate());
            ps.setString(8, task.completionCondition());
            ps.setString(9, task.stopCondition());
            ps.setString(10, String.join(",", task.allowedActions()));
            ps.setLong(11, task.budgetWallClockMillis());
            ps.setString(12, task.status());
            ps.setString(13, task.createdAt());
            ps.setString(14, task.completedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "task " + task.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the task", e);
        }
    }

    /**
     * W53 — records the intent to dispatch a bounded cognitive task to a peer.
     *
     * <p>The row is written before the request is sent, which is what makes the
     * exchange recoverable: after a crash the unfinished dispatches are still here, and
     * the same request id can be sent again — the peer deduplicates it, so the logical
     * effect still happens once.</p>
     *
     * @param intent the intent
     */
    public synchronized void recordDispatchIntent(DispatchIntent intent) {
        recordDispatchIntent(intent, null);
    }

    /**
     * W53 — records the intent to dispatch, with the request that will be sent.
     *
     * <p><b>Why the request travels with the intent.</b> The intent is written before the
     * request leaves, so after a crash the unfinished dispatch is still here — but a
     * reconciliation pass can only finish the task if it can send <i>the same request
     * again</i>, and the request id alone is not the request. Storing the canonical
     * request with the intent is what makes the recovery path real instead of
     * theoretical: the replayed request is byte-for-byte the one that was lost, the
     * peer's durable inbox recognises it, and the logical effect still happens once.</p>
     *
     * @param intent     the intent
     * @param requestJson the canonical request, or null when the caller has none
     */
    public synchronized void recordDispatchIntent(DispatchIntent intent, String requestJson) {
        if (intent == null) {
            throw new IllegalArgumentException("the dispatch intent must not be null");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_task_dispatch(request_id, task_id, parent_episode_id, "
                        + "workspace_id, capability_id, payload_hash, state, remote_responder, "
                        + "remote_status, disposition, disposition_reason, response_json, "
                        + "report_json, request_json, created_at, updated_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, intent.requestId());
            ps.setString(2, intent.taskId());
            ps.setString(3, intent.parentEpisodeId());
            ps.setString(4, intent.workspaceId());
            ps.setString(5, intent.capabilityId());
            ps.setString(6, intent.payloadHash());
            ps.setString(7, intent.state().name());
            ps.setString(8, intent.remoteResponder());
            ps.setString(9, intent.remoteStatus());
            ps.setString(10, intent.disposition());
            ps.setString(11, intent.dispositionReason());
            ps.setString(12, intent.responseJson());
            ps.setString(13, intent.reportJson());
            ps.setString(14, requestJson);
            ps.setString(15, intent.createdAt());
            ps.setString(16, intent.updatedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isRequestIdDuplicate(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the request id " + intent.requestId() + " is already dispatched", e);
            }
            throw new IllegalStateException("failed to record the dispatch intent", e);
        }
    }

    /**
     * W53 — counts one delivery that produced no answer.
     *
     * <p><b>Why the counter is durable.</b> The retry budget is a promise about the
     * <i>task</i>, not about the life of a process: a coordinator that restarted with a
     * fresh counter would spend the budget again after every restart, and a peer that
     * was down would be dialled without end. The count therefore lives in the dispatch's
     * own row, next to the request it belongs to.</p>
     *
     * <p><b>What is counted.</b> Only a delivery that produced no answer. A peer that
     * answers — including the answer that says the task is still running — has not spent
     * the budget: the peer is working, the task is alive, and asking again for the
     * answer the peer promised is not a retry. A peer that never answers is dialled a
     * bounded number of times in total.</p>
     *
     * @param requestId the request
     * @param at        the instant of the attempt
     * @throws SQLException when the dispatch cannot be written
     */
    public synchronized void recordDispatchAttempt(String requestId, String at) {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("the request id must not be blank");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task_dispatch SET attempts = attempts + 1, updated_at = ? "
                        + "WHERE request_id = ?")) {
            ps.setString(1, at);
            ps.setString(2, requestId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the delivery attempt", e);
        }
    }

    /**
     * W53 — how many deliveries of a dispatch produced no answer.
     *
     * @param requestId the request
     * @return the number of unanswered deliveries, zero when the dispatch is unknown
     */
    public synchronized int attempts(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return 0;
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT attempts FROM cognitive_task_dispatch WHERE request_id = ?")) {
            ps.setString(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the delivery attempts", e);
        }
    }

    /**
     * W53 — the canonical request a dispatch was committed to send.
     *
     * <p>This is what a reconciliation pass reads after a restart: the request id alone
     * cannot be sent again, because the request id is the <i>identity</i> of the attempt,
     * not its content.</p>
     *
     * @param requestId the request
     * @return the canonical request, or empty when this dispatch carries none
     */
    public synchronized Optional<String> requestJson(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return Optional.empty();
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT request_json FROM cognitive_task_dispatch WHERE request_id = ?")) {
            ps.setString(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                String json = rs.getString(1);
                return json == null || json.isBlank() ? Optional.empty() : Optional.of(json);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the dispatch request", e);
        }
    }

    /**
     * W53 — closes a dispatch that will not be sent again.
     *
     * <p><b>Why this is not {@link #recordDispatchDisposition}.</b> That write records
     * the verdict chain A reached about the peer's answer, and it moves the row to
     * {@code ADJUDICATED}: a disposition only exists when an answer was judged. A
     * dispatch whose retry budget is spent has no answer at all, so writing its reason
     * through that path would claim an adjudication that never happened and would leave
     * the row looking finished. This write says exactly what is true: the dispatch is
     * over, it failed, and here is why. The <b>disposition</b> column keeps the one
     * domain it has — the verdict about a peer's answer — and stays empty, because there
     * was no answer to judge; the reason of the closure goes into the reason column.</p>
     *
     * @param requestId the request
     * @param reason    why the dispatch is over
     * @param at        the instant of the closure
     */
    public synchronized void closeDispatchAsFailed(String requestId, String reason, String at) {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("the request id must not be blank");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task_dispatch SET state = ?, disposition_reason = ?, "
                        + "updated_at = ? WHERE request_id = ?")) {
            ps.setString(1, DispatchIntent.State.FAILED.name());
            ps.setString(2, reason);
            ps.setString(3, at);
            ps.setString(4, requestId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to close the dispatch as failed", e);
        }
    }

    /**
     * W53 — moves a dispatch to another state.
     *
     * @param requestId the request
     * @param state     the state it is in now
     * @param at        the instant of the change
     */
    public synchronized void markDispatchState(String requestId, DispatchIntent.State state,
                                               String at) {
        if (state == null) {
            throw new IllegalArgumentException("the state must not be null");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task_dispatch SET state = ?, updated_at = ? "
                        + "WHERE request_id = ?")) {
            ps.setString(1, state.name());
            ps.setString(2, at);
            ps.setString(3, requestId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to move the dispatch to " + state, e);
        }
    }

    /**
     * W53 — records the peer's answer.
     *
     * @param requestId  the request
     * @param state      the state the answer puts the dispatch in
     * @param responder  who answered
     * @param remoteStatus the peer's own status
     * @param responseJson the structured response, when there was one
     * @param reportJson the secondary report, when there was one
     * @param at         the instant of the answer
     */
    public synchronized void recordDispatchAnswer(String requestId, DispatchIntent.State state,
                                                  String responder, String remoteStatus,
                                                  String responseJson, String reportJson,
                                                  String at) {
        if (state == null) {
            throw new IllegalArgumentException("the state must not be null");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task_dispatch SET state = ?, remote_responder = ?, "
                        + "remote_status = ?, response_json = ?, report_json = ?, updated_at = ? "
                        + "WHERE request_id = ?")) {
            ps.setString(1, state.name());
            ps.setString(2, responder);
            ps.setString(3, remoteStatus);
            ps.setString(4, responseJson);
            ps.setString(5, reportJson);
            ps.setString(6, at);
            ps.setString(7, requestId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the dispatch answer", e);
        }
    }

    /**
     * W53 — records chain A's verdict on the answer.
     *
     * @param requestId the request
     * @param disposition the verdict
     * @param reason     why
     * @param at         the instant of the verdict
     */
    public synchronized void recordDispatchDisposition(String requestId, String disposition,
                                                       String reason, String at) {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task_dispatch SET disposition = ?, disposition_reason = ?, "
                        + "state = ?, updated_at = ? WHERE request_id = ?")) {
            ps.setString(1, disposition);
            ps.setString(2, reason);
            ps.setString(3, DispatchIntent.State.ADJUDICATED.name());
            ps.setString(4, at);
            ps.setString(5, requestId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the disposition", e);
        }
    }

    /**
     * W53 — the dispatch of a request, when there is one.
     *
     * @param requestId the request
     * @return the dispatch, or empty
     */
    public synchronized java.util.Optional<DispatchIntent> findDispatch(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return java.util.Optional.empty();
        }
        try (PreparedStatement ps = connection.prepareStatement(dispatchSelect()
                + " WHERE request_id = ?")) {
            ps.setString(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? java.util.Optional.of(readDispatch(rs))
                        : java.util.Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the dispatch", e);
        }
    }

    /**
     * W53 — the dispatches of a workspace.
     *
     * @param workspaceId the workspace
     * @return the dispatches, in the order they were recorded
     */
    public synchronized List<DispatchIntent> dispatches(String workspaceId) {
        List<DispatchIntent> found = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(dispatchSelect()
                + " WHERE workspace_id = ? ORDER BY created_at")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    found.add(readDispatch(rs));
                }
            }
            return found;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the dispatches", e);
        }
    }

    /**
     * W53 — the dispatches that still owe an answer or a verdict.
     *
     * <p>These are the rows a reconciliation pass looks at after a restart. Two kinds
     * belong here:</p>
     *
     * <ul>
     *   <li>the intent says the task was sent, and the durable record of the answer is
     *       not here yet — the same request id can be sent again, and the peer will not
     *       execute it twice;</li>
     *   <li>the peer's answer <i>is</i> on record, but chain A never wrote its own
     *       verdict — the process died between receiving the answer and judging it, and
     *       the task would otherwise stay unjudged for ever. The answer is not a verdict:
     *       only chain A can judge it.</li>
     * </ul>
     *
     * <p>A cancelled or a timed-out dispatch keeps the peer's answer on record
     * deliberately — that answer was not judged, and it must not be: the task was called
     * off. Such a dispatch is therefore finished, not unfinished, and it is not sent
     * again. A dispatch that was closed as failed is finished for the same reason: the
     * peer never answered, so there is nothing left to judge and nothing left to send.</p>
     *
     * @param workspaceId the workspace
     * @return the unfinished dispatches
     */
    public synchronized List<DispatchIntent> unfinishedDispatches(String workspaceId) {
        List<DispatchIntent> found = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(dispatchSelect()
                + " WHERE workspace_id = ? AND (state IN ('CREATED','DISPATCH_PENDING',"
                + "'DISPATCHED') OR (disposition IS NULL AND response_json IS NOT NULL"
                + " AND state NOT IN ('CANCELLED','TIMED_OUT','FAILED'))) ORDER BY created_at")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    found.add(readDispatch(rs));
                }
            }
            return found;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the unfinished dispatches", e);
        }
    }

    /**
     * Records what chain A did with the peer's report.
     *
     * <p>The report is not the verdict: it is the peer's own account, and whether chain A
     * admitted it into its epistemic store is a separate fact from what chain A decided
     * about the proposition. Both are recorded, so that a reader can tell a report that was
     * refused from a report that was admitted and then qualified.</p>
     *
     * @param requestId   the request
     * @param disposition what happened to the report
     * @param at          when it happened
     */
    public synchronized void recordReportDisposition(String requestId, String disposition,
                                                      String at) {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task_dispatch SET report_disposition = ?, updated_at = ? "
                        + "WHERE request_id = ?")) {
            ps.setString(1, disposition);
            ps.setString(2, at);
            ps.setString(3, requestId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the report's admission", e);
        }
    }

    /** The columns of a dispatch row, in the order the reader expects them. */
    private static String dispatchSelect() {
        return "SELECT request_id, task_id, parent_episode_id, workspace_id, capability_id, "
                + "payload_hash, state, remote_responder, remote_status, disposition, "
                + "disposition_reason, response_json, report_json, report_disposition, "
                + "created_at, updated_at FROM cognitive_task_dispatch";
    }

    /** Reads one dispatch row. */
    private static DispatchIntent readDispatch(ResultSet rs) throws SQLException {
        return new DispatchIntent(
                rs.getString("request_id"),
                rs.getString("task_id"),
                rs.getString("parent_episode_id"),
                rs.getString("workspace_id"),
                rs.getString("capability_id"),
                rs.getString("payload_hash"),
                DispatchIntent.State.valueOf(rs.getString("state")),
                rs.getString("remote_responder"),
                rs.getString("remote_status"),
                rs.getString("disposition"),
                rs.getString("disposition_reason"),
                rs.getString("response_json"),
                rs.getString("report_json"),
                rs.getString("report_disposition"),
                rs.getString("created_at"),
                rs.getString("updated_at"));
    }

    /** The stored content of a task, or null when it does not exist. */
    private List<String> taskContent(String taskId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, origin, reason, serves_goal, expected_benefit, "
                        + "cost_estimate, completion_condition, stop_condition, allowed_actions, "
                        + "budget_wall_clock_millis, status, created_at, completed_at "
                        + "FROM cognitive_task WHERE id = ?")) {
            ps.setString(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString(1));
                content.add(rs.getString(2));
                content.add(rs.getString(3));
                content.add(rs.getString(4));
                content.add(rs.getString(5));
                content.add(rs.getString(6));
                content.add(rs.getString(7));
                content.add(rs.getString(8));
                content.add(rs.getString(9));
                content.add(Long.toString(rs.getLong(10)));
                content.add(rs.getString(11));
                content.add(rs.getString(12));
                content.add(rs.getString(13));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the task " + taskId, e);
        }
    }

    private static List<String> taskContentOf(CognitiveTask task) {
        List<String> content = new ArrayList<>();
        content.add(task.workspaceId());
        content.add(task.origin());
        content.add(task.reason());
        content.add(task.servesGoal());
        content.add(task.expectedBenefit());
        content.add(task.costEstimate());
        content.add(task.completionCondition());
        content.add(task.stopCondition());
        content.add(String.join(",", task.allowedActions()));
        content.add(Long.toString(task.budgetWallClockMillis()));
        content.add(task.status());
        content.add(task.createdAt());
        content.add(task.completedAt());
        return content;
    }

    /** The internal tasks of a workspace, newest last. */
    public synchronized List<CognitiveTask> tasks(String workspaceId) {
        List<CognitiveTask> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, origin, reason, serves_goal, expected_benefit, "
                        + "cost_estimate, completion_condition, stop_condition, allowed_actions, "
                        + "budget_wall_clock_millis, status, created_at, completed_at "
                        + "FROM cognitive_task WHERE workspace_id = ? ORDER BY created_at, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new CognitiveTask(rs.getString("id"), rs.getString("workspace_id"),
                            rs.getString("origin"), rs.getString("reason"),
                            rs.getString("serves_goal"), rs.getString("expected_benefit"),
                            rs.getString("cost_estimate"), rs.getString("completion_condition"),
                            rs.getString("stop_condition"),
                            splitList(rs.getString("allowed_actions")),
                            rs.getLong("budget_wall_clock_millis"), rs.getString("status"),
                            rs.getString("created_at"), rs.getString("completed_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the tasks", e);
        }
        return out;
    }

    // ── the active-discovery record ─────────────────────────────────────────

    /**
     * Records what the system proposed, before anything was probed.
     *
     * <p>Insert-only, with the same content check as the other facts: the same proposal
     * written again with the same content is a no-op, and the same id with different content
     * is a conflict. A proposal is a fact about a moment and is never rewritten.</p>
     *
     * @param proposal the proposal
     */
    public synchronized void recordProbeProposal(ActiveDiscovery.Proposal proposal) {
        List<String> existing = probeProposalContent(proposal.id());
        if (existing != null) {
            if (existing.equals(probeProposalContentOf(proposal))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the probe proposal " + proposal.id() + " already exists with different "
                            + "content; the proposal of an episode is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_probe_proposal(id, sequence, workspace_id, episode_id, "
                        + "environment_id, experiment_id, assignment_key, state_revision, "
                        + "expected_information_gain, rationale_kind, rationale, "
                        + "prior_surviving_hypothesis_ids, prior_surviving_count, "
                        + "model_id, model_version, "
                        + "probed_prediction_assignment_key, probed_prediction_value, "
                        + "probed_prediction_unanimous, probed_disagreeing_hypothesis_ids, "
                        + "probed_split_true, probed_split_false, "
                        + "requested_prediction_assignment_key, requested_prediction_value, "
                        + "requested_prediction_unanimous, "
                        + "requested_disagreeing_hypothesis_ids, signal_id, recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, proposal.id());
            ps.setLong(2, proposal.sequence());
            ps.setString(3, proposal.workspaceId());
            ps.setString(4, proposal.episodeId());
            ps.setString(5, proposal.environmentId());
            ps.setString(6, proposal.experimentId());
            ps.setString(7, proposal.assignmentKey());
            ps.setLong(8, proposal.stateRevision());
            ps.setDouble(9, proposal.expectedInformationGain());
            ps.setString(10, proposal.rationaleKind());
            ps.setString(11, proposal.rationale());
            ps.setString(12, String.join(",", proposal.priorSurvivingHypothesisIds()));
            ps.setInt(13, proposal.priorSurvivingCount());
            ps.setString(14, proposal.modelId());
            ps.setString(15, proposal.modelVersion());
            ps.setString(16, proposal.probedPredictionAssignmentKey());
            ps.setString(17, proposal.probedPredictionValue());
            if (proposal.probedPredictionUnanimous() == null) {
                ps.setNull(18, java.sql.Types.INTEGER);
            } else {
                ps.setInt(18, proposal.probedPredictionUnanimous() ? 1 : 0);
            }
            ps.setString(19, String.join(",", proposal.probedDisagreeingHypothesisIds()));
            ps.setInt(20, proposal.probedSplitTrue());
            ps.setInt(21, proposal.probedSplitFalse());
            ps.setString(22, proposal.requestedPredictionAssignmentKey());
            ps.setString(23, proposal.requestedPredictionValue());
            if (proposal.requestedPredictionUnanimous() == null) {
                ps.setNull(24, java.sql.Types.INTEGER);
            } else {
                ps.setInt(24, proposal.requestedPredictionUnanimous() ? 1 : 0);
            }
            ps.setString(25, String.join(",", proposal.requestedDisagreeingHypothesisIds()));
            ps.setString(26, proposal.signalId());
            ps.setString(27, proposal.recordedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the probe proposal " + proposal.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the probe proposal", e);
        }
    }

    private List<String> probeProposalContent(String id) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT sequence, workspace_id, episode_id, environment_id, experiment_id, "
                        + "assignment_key, state_revision, expected_information_gain, "
                        + "rationale_kind, rationale, "
                        + "prior_surviving_hypothesis_ids, prior_surviving_count, "
                        + "model_id, model_version, "
                        + "probed_prediction_assignment_key, probed_prediction_value, "
                        + "probed_prediction_unanimous, probed_disagreeing_hypothesis_ids, "
                        + "probed_split_true, probed_split_false, "
                        + "requested_prediction_assignment_key, requested_prediction_value, "
                        + "requested_prediction_unanimous, "
                        + "requested_disagreeing_hypothesis_ids, signal_id, recorded_at "
                        + "FROM cognitive_probe_proposal WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(Long.toString(rs.getLong("sequence")));
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("episode_id"));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("experiment_id"));
                content.add(rs.getString("assignment_key"));
                content.add(Long.toString(rs.getLong("state_revision")));
                content.add(Double.toString(rs.getDouble("expected_information_gain")));
                content.add(rs.getString("rationale_kind"));
                content.add(rs.getString("rationale"));
                content.add(rs.getString("prior_surviving_hypothesis_ids"));
                content.add(Integer.toString(rs.getInt("prior_surviving_count")));
                content.add(rs.getString("model_id"));
                content.add(rs.getString("model_version"));
                content.add(rs.getString("probed_prediction_assignment_key"));
                content.add(rs.getString("probed_prediction_value"));
                int probedUnanimous = rs.getInt("probed_prediction_unanimous");
                content.add(rs.wasNull() ? null : (probedUnanimous == 1 ? "true" : "false"));
                content.add(rs.getString("probed_disagreeing_hypothesis_ids"));
                content.add(Integer.toString(rs.getInt("probed_split_true")));
                content.add(Integer.toString(rs.getInt("probed_split_false")));
                content.add(rs.getString("requested_prediction_assignment_key"));
                content.add(rs.getString("requested_prediction_value"));
                int requestedUnanimous = rs.getInt("requested_prediction_unanimous");
                content.add(rs.wasNull() ? null : (requestedUnanimous == 1 ? "true" : "false"));
                content.add(rs.getString("requested_disagreeing_hypothesis_ids"));
                content.add(rs.getString("signal_id"));
                content.add(rs.getString("recorded_at"));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe proposal " + id, e);
        }
    }

    private static List<String> probeProposalContentOf(ActiveDiscovery.Proposal proposal) {
        List<String> content = new ArrayList<>();
        content.add(Long.toString(proposal.sequence()));
        content.add(proposal.workspaceId());
        content.add(proposal.episodeId());
        content.add(proposal.environmentId());
        content.add(proposal.experimentId());
        content.add(proposal.assignmentKey());
        content.add(Long.toString(proposal.stateRevision()));
        content.add(Double.toString(proposal.expectedInformationGain()));
        content.add(proposal.rationaleKind());
        content.add(proposal.rationale());
        content.add(String.join(",", proposal.priorSurvivingHypothesisIds()));
        content.add(Integer.toString(proposal.priorSurvivingCount()));
        content.add(proposal.modelId());
        content.add(proposal.modelVersion());
        content.add(proposal.probedPredictionAssignmentKey());
        content.add(proposal.probedPredictionValue());
        content.add(proposal.probedPredictionUnanimous() == null ? null
                : (proposal.probedPredictionUnanimous() ? "true" : "false"));
        content.add(String.join(",", proposal.probedDisagreeingHypothesisIds()));
        content.add(Integer.toString(proposal.probedSplitTrue()));
        content.add(Integer.toString(proposal.probedSplitFalse()));
        content.add(proposal.requestedPredictionAssignmentKey());
        content.add(proposal.requestedPredictionValue());
        content.add(proposal.requestedPredictionUnanimous() == null ? null
                : (proposal.requestedPredictionUnanimous() ? "true" : "false"));
        content.add(String.join(",", proposal.requestedDisagreeingHypothesisIds()));
        content.add(proposal.signalId());
        content.add(proposal.recordedAt());
        return content;
    }

    /** The proposals of a workspace, in the durable order they were made. */
    public synchronized List<ActiveDiscovery.Proposal> probeProposals(String workspaceId) {
        List<ActiveDiscovery.Proposal> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, sequence, workspace_id, episode_id, environment_id, experiment_id, "
                        + "assignment_key, state_revision, expected_information_gain, "
                        + "rationale_kind, rationale, "
                        + "prior_surviving_hypothesis_ids, prior_surviving_count, "
                        + "model_id, model_version, "
                        + "probed_prediction_assignment_key, probed_prediction_value, "
                        + "probed_prediction_unanimous, probed_disagreeing_hypothesis_ids, "
                        + "probed_split_true, probed_split_false, "
                        + "requested_prediction_assignment_key, requested_prediction_value, "
                        + "requested_prediction_unanimous, "
                        + "requested_disagreeing_hypothesis_ids, signal_id, recorded_at "
                        + "FROM cognitive_probe_proposal WHERE workspace_id = ? "
                        + "ORDER BY sequence, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int probedUnanimous = rs.getInt("probed_prediction_unanimous");
                    Boolean probedUnanimousValue = rs.wasNull() ? null : probedUnanimous == 1;
                    int requestedUnanimous = rs.getInt("requested_prediction_unanimous");
                    Boolean requestedUnanimousValue =
                            rs.wasNull() ? null : requestedUnanimous == 1;
                    // The record declares (id, sequence, episodeId, workspaceId, …), so the
                    // episode column must be handed to the episode position and the workspace
                    // column to the workspace position. The writer binds the named columns
                    // workspace_id ← proposal.workspaceId() and episode_id ← proposal.episodeId(),
                    // so the two must not be transposed here: a reader that swapped them would
                    // still filter correctly and still return the right identifier, sequence and
                    // assignment, and would mis-report only these two identity fields.
                    out.add(new ActiveDiscovery.Proposal(rs.getString("id"),
                            rs.getLong("sequence"), rs.getString("episode_id"),
                            rs.getString("workspace_id"), rs.getString("environment_id"),
                            rs.getString("experiment_id"), rs.getString("assignment_key"),
                            rs.getLong("state_revision"),
                            rs.getDouble("expected_information_gain"),
                            rs.getString("rationale_kind"),
                            rs.getString("rationale"),
                            splitList(rs.getString("prior_surviving_hypothesis_ids")),
                            rs.getInt("prior_surviving_count"),
                            rs.getString("model_id"),
                            rs.getString("model_version"),
                            rs.getString("probed_prediction_assignment_key"),
                            rs.getString("probed_prediction_value"), probedUnanimousValue,
                            splitList(rs.getString("probed_disagreeing_hypothesis_ids")),
                            rs.getInt("probed_split_true"), rs.getInt("probed_split_false"),
                            rs.getString("requested_prediction_assignment_key"),
                            rs.getString("requested_prediction_value"), requestedUnanimousValue,
                            splitList(rs.getString("requested_disagreeing_hypothesis_ids")),
                            rs.getString("signal_id"), rs.getString("recorded_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe proposals", e);
        }
        return out;
    }

    /**
     * Records the decision about a probe.
     *
     * <p>Insert-only, with the same content check as the other facts. The decision is written
     * BEFORE the probe is attempted, so that a decision that permitted a probe cannot be
     * confused with a decision that was made after it.</p>
     *
     * @param authorization the decision
     */
    public synchronized void recordProbeAuthorization(ActiveDiscovery.Authorization authorization) {
        List<String> existing = probeAuthorizationContent(authorization.id());
        if (existing != null) {
            if (existing.equals(probeAuthorizationContentOf(authorization))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the probe authorization " + authorization.id() + " already exists with "
                            + "different content; the decision of an episode is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_probe_authorization(id, sequence, workspace_id, episode_id, "
                        + "environment_id, experiment_id, assignment_key, bound_state_revision, "
                        + "current_state_revision, action_id, action_kind, authorised_by, "
                        + "required_capability, authority_status, authority_allowed_actions, "
                        + "decision, code, detail, recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, authorization.id());
            ps.setLong(2, authorization.sequence());
            ps.setString(3, authorization.workspaceId());
            ps.setString(4, authorization.episodeId());
            ps.setString(5, authorization.environmentId());
            ps.setString(6, authorization.experimentId());
            ps.setString(7, authorization.assignmentKey());
            ps.setLong(8, authorization.boundStateRevision());
            ps.setLong(9, authorization.currentStateRevision());
            ps.setString(10, authorization.actionId());
            ps.setString(11, authorization.actionKind());
            ps.setString(12, authorization.authorisedBy());
            ps.setString(13, authorization.requiredCapability());
            ps.setString(14, authorization.authorityStatus());
            ps.setString(15, String.join(",", authorization.authorityAllowedActions()));
            ps.setString(16, authorization.decision());
            ps.setString(17, authorization.decision());
            ps.setString(18, authorization.detail());
            ps.setString(19, authorization.recordedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the probe authorization " + authorization.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the probe authorization", e);
        }
    }

    private List<String> probeAuthorizationContent(String id) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT sequence, workspace_id, episode_id, environment_id, experiment_id, "
                        + "assignment_key, bound_state_revision, current_state_revision, "
                        + "action_id, action_kind, authorised_by, required_capability, "
                        + "authority_status, authority_allowed_actions, decision, code, detail, "
                        + "recorded_at FROM cognitive_probe_authorization WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(Long.toString(rs.getLong("sequence")));
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("episode_id"));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("experiment_id"));
                content.add(rs.getString("assignment_key"));
                content.add(Long.toString(rs.getLong("bound_state_revision")));
                content.add(Long.toString(rs.getLong("current_state_revision")));
                content.add(rs.getString("action_id"));
                content.add(rs.getString("action_kind"));
                content.add(rs.getString("authorised_by"));
                content.add(rs.getString("required_capability"));
                content.add(rs.getString("authority_status"));
                content.add(rs.getString("authority_allowed_actions"));
                content.add(rs.getString("decision"));
                content.add(rs.getString("code"));
                content.add(rs.getString("detail"));
                content.add(rs.getString("recorded_at"));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe authorization " + id, e);
        }
    }

    private static List<String> probeAuthorizationContentOf(ActiveDiscovery.Authorization a) {
        List<String> content = new ArrayList<>();
        content.add(Long.toString(a.sequence()));
        content.add(a.workspaceId());
        content.add(a.episodeId());
        content.add(a.environmentId());
        content.add(a.experimentId());
        content.add(a.assignmentKey());
        content.add(Long.toString(a.boundStateRevision()));
        content.add(Long.toString(a.currentStateRevision()));
        content.add(a.actionId());
        content.add(a.actionKind());
        content.add(a.authorisedBy());
        content.add(a.requiredCapability());
        content.add(a.authorityStatus());
        content.add(String.join(",", a.authorityAllowedActions()));
        content.add(a.decision());
        content.add(a.decision());
        content.add(a.detail());
        content.add(a.recordedAt());
        return content;
    }

    /** The authorization decisions of a workspace, in the durable order they were made. */
    public synchronized List<ActiveDiscovery.Authorization> probeAuthorizations(String workspaceId) {
        List<ActiveDiscovery.Authorization> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, sequence, workspace_id, episode_id, environment_id, experiment_id, "
                        + "assignment_key, bound_state_revision, current_state_revision, "
                        + "action_id, action_kind, authorised_by, required_capability, "
                        + "authority_status, authority_allowed_actions, decision, detail, "
                        + "recorded_at FROM cognitive_probe_authorization WHERE workspace_id = ? "
                        + "ORDER BY sequence, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    // The record declares (id, sequence, episodeId, workspaceId, …); the writer
                    // binds workspace_id ← authorization.workspaceId() and
                    // episode_id ← authorization.episodeId(). See probeProposals.
                    out.add(new ActiveDiscovery.Authorization(rs.getString("id"),
                            rs.getLong("sequence"), rs.getString("episode_id"),
                            rs.getString("workspace_id"), rs.getString("environment_id"),
                            rs.getString("experiment_id"), rs.getString("assignment_key"),
                            rs.getLong("bound_state_revision"),
                            rs.getLong("current_state_revision"), rs.getString("action_id"),
                            rs.getString("action_kind"), rs.getString("authorised_by"),
                            rs.getString("required_capability"), rs.getString("authority_status"),
                            splitList(rs.getString("authority_allowed_actions")),
                            rs.getString("decision"), rs.getString("detail"),
                            rs.getString("recorded_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe authorizations", e);
        }
        return out;
    }

    /**
     * Records what happened to a probe.
     *
     * <p>Insert-only, with the same content check as the other facts. A skipped execution is
     * recorded as {@link ActiveDiscovery.Execution#NOT_EXECUTED} and a failed one as
     * {@link ActiveDiscovery.Execution#FAILED}: neither of them carries an observation, and
     * neither of them can be read as a success.</p>
     *
     * @param execution the execution
     */
    public synchronized void recordProbeExecution(ActiveDiscovery.Execution execution) {
        List<String> existing = probeExecutionContent(execution.id());
        if (existing != null) {
            if (existing.equals(probeExecutionContentOf(execution))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the probe execution " + execution.id() + " already exists with different "
                            + "content; the execution of an episode is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_probe_execution(id, sequence, workspace_id, episode_id, "
                        + "environment_id, experiment_id, assignment_key, status, observation_id, "
                        + "observed_lamp, predicted_lamp, prediction_unanimous, "
                        + "predicted_disagreeing_hypothesis_ids, discrepancy, "
                        + "prior_surviving_count, authorization_id, signal_id, recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, execution.id());
            ps.setLong(2, execution.sequence());
            ps.setString(3, execution.workspaceId());
            ps.setString(4, execution.episodeId());
            ps.setString(5, execution.environmentId());
            ps.setString(6, execution.experimentId());
            ps.setString(7, execution.assignmentKey());
            ps.setString(8, execution.status());
            ps.setString(9, execution.observationId());
            if (execution.observedLamp() == null) {
                ps.setNull(10, java.sql.Types.INTEGER);
            } else {
                ps.setInt(10, execution.observedLamp() ? 1 : 0);
            }
            ps.setString(11, execution.predictedLamp());
            if (execution.predictionUnanimous() == null) {
                ps.setNull(12, java.sql.Types.INTEGER);
            } else {
                ps.setInt(12, execution.predictionUnanimous() ? 1 : 0);
            }
            ps.setString(13, String.join(",", execution.predictedDisagreeingHypothesisIds()));
            ps.setString(14, execution.discrepancy());
            ps.setInt(15, execution.priorSurvivingCount());
            ps.setString(16, execution.authorizationId());
            ps.setString(17, execution.signalId());
            ps.setString(18, execution.recordedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the probe execution " + execution.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the probe execution", e);
        }
    }

    /** Serializes compound probe-budget operations across guarded handles to this database. */
    public Object probeBudgetMonitor() {
        return writerLock == null ? this : writerLock.databaseMonitor();
    }

    public synchronized Set<String> reservedStage2Executions(String workspaceId) {
        Set<String> ids = new LinkedHashSet<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT state FROM cognitive_world_adaptation WHERE workspace_id = ? AND kind = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, io.matrix.cognitive.hypothesis.HypothesisConfirmation.KIND_PROBE_RESERVED);
            try (ResultSet rows = ps.executeQuery()) {
                while (rows.next()) {
                    ids.add(rows.getString(1));
                }
            }
            return ids;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read Stage 2 probe reservations", e);
        }
    }

    private List<String> probeExecutionContent(String id) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT sequence, workspace_id, episode_id, environment_id, experiment_id, "
                        + "assignment_key, status, observation_id, observed_lamp, predicted_lamp, "
                        + "prediction_unanimous, predicted_disagreeing_hypothesis_ids, "
                        + "discrepancy, prior_surviving_count, authorization_id, "
                        + "signal_id, recorded_at FROM cognitive_probe_execution WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(Long.toString(rs.getLong("sequence")));
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("episode_id"));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("experiment_id"));
                content.add(rs.getString("assignment_key"));
                content.add(rs.getString("status"));
                content.add(rs.getString("observation_id"));
                int observed = rs.getInt("observed_lamp");
                content.add(rs.wasNull() ? null : (observed == 1 ? "true" : "false"));
                content.add(rs.getString("predicted_lamp"));
                int unanimous = rs.getInt("prediction_unanimous");
                content.add(rs.wasNull() ? null : (unanimous == 1 ? "true" : "false"));
                content.add(rs.getString("predicted_disagreeing_hypothesis_ids"));
                content.add(rs.getString("discrepancy"));
                content.add(Integer.toString(rs.getInt("prior_surviving_count")));
                content.add(rs.getString("authorization_id"));
                content.add(rs.getString("signal_id"));
                content.add(rs.getString("recorded_at"));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe execution " + id, e);
        }
    }

    private static List<String> probeExecutionContentOf(ActiveDiscovery.Execution e) {
        List<String> content = new ArrayList<>();
        content.add(Long.toString(e.sequence()));
        content.add(e.workspaceId());
        content.add(e.episodeId());
        content.add(e.environmentId());
        content.add(e.experimentId());
        content.add(e.assignmentKey());
        content.add(e.status());
        content.add(e.observationId());
        content.add(e.observedLamp() == null ? null : (e.observedLamp() ? "true" : "false"));
        content.add(e.predictedLamp());
        content.add(e.predictionUnanimous() == null ? null
                : (e.predictionUnanimous() ? "true" : "false"));
        content.add(String.join(",", e.predictedDisagreeingHypothesisIds()));
        content.add(e.discrepancy());
        content.add(Integer.toString(e.priorSurvivingCount()));
        content.add(e.authorizationId());
        content.add(e.signalId());
        content.add(e.recordedAt());
        return content;
    }

    /** The executions of a workspace, in the durable order they were made. */
    public synchronized List<ActiveDiscovery.Execution> probeExecutions(String workspaceId) {
        List<ActiveDiscovery.Execution> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, sequence, workspace_id, episode_id, environment_id, experiment_id, "
                        + "assignment_key, status, observation_id, observed_lamp, predicted_lamp, "
                        + "prediction_unanimous, predicted_disagreeing_hypothesis_ids, "
                        + "discrepancy, prior_surviving_count, authorization_id, "
                        + "signal_id, recorded_at FROM cognitive_probe_execution "
                        + "WHERE workspace_id = ? ORDER BY sequence, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int observed = rs.getInt("observed_lamp");
                    Boolean observedValue = rs.wasNull() ? null : observed == 1;
                    int unanimous = rs.getInt("prediction_unanimous");
                    Boolean unanimousValue = rs.wasNull() ? null : unanimous == 1;
                    // The record declares (id, sequence, episodeId, workspaceId, …); the writer
                    // binds workspace_id ← execution.workspaceId() and
                    // episode_id ← execution.episodeId(). See probeProposals.
                    out.add(new ActiveDiscovery.Execution(rs.getString("id"),
                            rs.getLong("sequence"), rs.getString("episode_id"),
                            rs.getString("workspace_id"), rs.getString("environment_id"),
                            rs.getString("experiment_id"), rs.getString("assignment_key"),
                            rs.getString("status"), rs.getString("observation_id"), observedValue,
                            rs.getString("predicted_lamp"), unanimousValue,
                            splitList(rs.getString("predicted_disagreeing_hypothesis_ids")),
                            rs.getString("discrepancy"), rs.getInt("prior_surviving_count"),
                            rs.getString("authorization_id"),
                            rs.getString("signal_id"), rs.getString("recorded_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe executions", e);
        }
        return out;
    }

    /**
     * Records the ISSUED authority — what the issuer bound the permission to.
     *
     * <p>Insert-only, and it is the record the authorization gate trusts. The Action the
     * issuer returns describes itself; this record says what the permission was actually
     * issued for, and the gate compares the two.</p>
     *
     * @param authority the issued authority
     */
    public synchronized void recordProbeAuthority(ActiveDiscovery.Authority authority) {
        List<String> existing = probeAuthorityContent(authority.authorityId());
        if (existing != null) {
            if (existing.equals(probeAuthorityContentOf(authority))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the issued authority " + authority.authorityId() + " already exists with "
                            + "different content; an issued authority is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_probe_authority(authority_id, workspace_id, environment_id, "
                        + "experiment_id, assignment_key, bound_state_revision, action_id, "
                        + "capability, issued_at) VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, authority.authorityId());
            ps.setString(2, authority.workspaceId());
            ps.setString(3, authority.environmentId());
            ps.setString(4, authority.experimentId());
            ps.setString(5, authority.assignmentKey());
            ps.setLong(6, authority.boundStateRevision());
            ps.setString(7, authority.actionId());
            ps.setString(8, authority.capability());
            ps.setString(9, authority.issuedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the issued authority " + authority.authorityId() + " already exists");
            }
            throw new IllegalStateException("failed to record the issued authority", e);
        }
    }

    private List<String> probeAuthorityContent(String authorityId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, environment_id, experiment_id, assignment_key, "
                        + "bound_state_revision, action_id, capability, issued_at "
                        + "FROM cognitive_probe_authority WHERE authority_id = ?")) {
            ps.setString(1, authorityId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("experiment_id"));
                content.add(rs.getString("assignment_key"));
                content.add(Long.toString(rs.getLong("bound_state_revision")));
                content.add(rs.getString("action_id"));
                content.add(rs.getString("capability"));
                content.add(rs.getString("issued_at"));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the issued authority " + authorityId, e);
        }
    }

    private static List<String> probeAuthorityContentOf(ActiveDiscovery.Authority a) {
        List<String> content = new ArrayList<>();
        content.add(a.workspaceId());
        content.add(a.environmentId());
        content.add(a.experimentId());
        content.add(a.assignmentKey());
        content.add(Long.toString(a.boundStateRevision()));
        content.add(a.actionId());
        content.add(a.capability());
        content.add(a.issuedAt());
        return content;
    }

    /**
     * The issued authority, by its identity.
     *
     * <p><b>The read is WORKSPACE-SCOPED</b>, exactly like
     * {@link #task(String, String)}: an authority of another workspace is not an authority
     * here, and the store does not hand it out. The gate's own workspace comparison is
     * therefore a second line of defence and not the only one.</p>
     *
     * @param workspaceId the workspace the authority belongs to
     * @param authorityId the identity of the authority
     * @return the authority, or null when the store holds none under that identity
     */
    public synchronized ActiveDiscovery.Authority probeAuthority(String workspaceId,
                                                                 String authorityId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT workspace_id, environment_id, experiment_id, assignment_key, "
                        + "bound_state_revision, action_id, capability, issued_at "
                        + "FROM cognitive_probe_authority WHERE authority_id = ? "
                        + "AND workspace_id = ?")) {
            ps.setString(1, authorityId);
            ps.setString(2, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new ActiveDiscovery.Authority(authorityId, rs.getString("workspace_id"),
                        rs.getString("environment_id"), rs.getString("experiment_id"),
                        rs.getString("assignment_key"), rs.getLong("bound_state_revision"),
                        rs.getString("action_id"), rs.getString("capability"),
                        rs.getString("issued_at"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the issued authority " + authorityId, e);
        }
    }

    /**
     * Records the DURABLE APPLIED REVISION — what the observation became.
     *
     * <p>Insert-only. The row exists only after the observation was committed, so its
     * presence is the evidence that the commit happened.</p>
     *
     * @param revision the revision
     */
    public synchronized void recordProbeRevision(ActiveDiscovery.Revision revision) {
        List<String> existing = probeRevisionContent(revision.id());
        if (existing != null) {
            if (existing.equals(probeRevisionContentOf(revision))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the probe revision " + revision.id() + " already exists with different "
                            + "content; a revision is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_probe_revision(id, sequence, workspace_id, episode_id, "
                        + "execution_id, environment_id, experiment_id, assignment_key, case_id, "
                        + "post_surviving_count, settled_statement, disposition, recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, revision.id());
            ps.setLong(2, revision.sequence());
            ps.setString(3, revision.workspaceId());
            ps.setString(4, revision.episodeId());
            ps.setString(5, revision.executionId());
            ps.setString(6, revision.environmentId());
            ps.setString(7, revision.experimentId());
            ps.setString(8, revision.assignmentKey());
            ps.setString(9, revision.caseId());
            ps.setInt(10, revision.postSurvivingCount());
            ps.setString(11, revision.settledStatement());
            ps.setString(12, revision.disposition());
            ps.setString(13, revision.recordedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the probe revision " + revision.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the probe revision", e);
        }
    }

    private List<String> probeRevisionContent(String id) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT sequence, workspace_id, episode_id, execution_id, environment_id, "
                        + "experiment_id, assignment_key, case_id, post_surviving_count, "
                        + "settled_statement, disposition, recorded_at "
                        + "FROM cognitive_probe_revision WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(Long.toString(rs.getLong("sequence")));
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("episode_id"));
                content.add(rs.getString("execution_id"));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("experiment_id"));
                content.add(rs.getString("assignment_key"));
                content.add(rs.getString("case_id"));
                content.add(Integer.toString(rs.getInt("post_surviving_count")));
                content.add(rs.getString("settled_statement"));
                content.add(rs.getString("disposition"));
                content.add(rs.getString("recorded_at"));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe revision " + id, e);
        }
    }

    private static List<String> probeRevisionContentOf(ActiveDiscovery.Revision r) {
        List<String> content = new ArrayList<>();
        content.add(Long.toString(r.sequence()));
        content.add(r.workspaceId());
        content.add(r.episodeId());
        content.add(r.executionId());
        content.add(r.environmentId());
        content.add(r.experimentId());
        content.add(r.assignmentKey());
        content.add(r.caseId());
        content.add(Integer.toString(r.postSurvivingCount()));
        content.add(r.settledStatement());
        content.add(r.disposition());
        content.add(r.recordedAt());
        return content;
    }

    /** The revisions of a workspace, in the durable order they were made. */
    public synchronized List<ActiveDiscovery.Revision> probeRevisions(String workspaceId) {
        List<ActiveDiscovery.Revision> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, sequence, workspace_id, episode_id, execution_id, environment_id, "
                        + "experiment_id, assignment_key, case_id, post_surviving_count, "
                        + "settled_statement, disposition, recorded_at FROM cognitive_probe_revision "
                        + "WHERE workspace_id = ? ORDER BY sequence, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    // The record declares (id, sequence, episodeId, workspaceId, …); the writer
                    // binds workspace_id ← revision.workspaceId() and
                    // episode_id ← revision.episodeId(). See probeProposals.
                    out.add(new ActiveDiscovery.Revision(rs.getString("id"),
                            rs.getLong("sequence"), rs.getString("episode_id"),
                            rs.getString("workspace_id"), rs.getString("execution_id"),
                            rs.getString("environment_id"), rs.getString("experiment_id"),
                            rs.getString("assignment_key"), rs.getString("case_id"),
                            rs.getInt("post_surviving_count"), rs.getString("settled_statement"),
                            rs.getString("disposition"), rs.getString("recorded_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the probe revisions", e);
        }
        return out;
    }

    // ── the versioned world model ─────────────────────────────────────────────

    /**
     * The version a new world-model revision should carry.
     *
     * <p>The repository's own convention: a string {@code "v" + n}, counted from the versions
     * that already exist for this model in this workspace. A version is never reused and never
     * renumbered, so a chain is a chain.</p>
     *
     * @param workspaceId the workspace the model belongs to
     * @param modelId     the model's identity
     * @return the next version
     */
    public synchronized String nextWorldModelVersion(String workspaceId, String modelId) {
        int highest = 0;
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT version FROM cognitive_world_model_revision "
                        + "WHERE workspace_id = ? AND id = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, modelId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String version = rs.getString("version");
                    if (version != null && version.startsWith("v")) {
                        try {
                            highest = Math.max(highest, Integer.parseInt(version.substring(1)));
                        } catch (NumberFormatException ignored) {
                            // A version that is not of the convention's shape is not counted;
                            // it is still a version and is never renumbered.
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the world model versions", e);
        }
        return "v" + (highest + 1);
    }

    /**
     * Records a version of a world model, and retires its parent — in ONE transaction.
     *
     * <p><b>Why the insert and the retirement are one transaction.</b> A reader that finds two
     * current versions, or none, cannot tell what the model was. The retirement of the parent
     * and the arrival of the successor therefore either both happen or neither happens.</p>
     *
     * <p><b>Why a repeated write is a no-op.</b> The same version with the same content is
     * written once: the mechanism may be re-entered — by a retry, by a recovery, by a replayed
     * request — and a second effect is exactly what a replay must not have.</p>
     *
     * <p><b>Why a stale parent is refused.</b> A revision that names a parent which is not the
     * current version was computed against a model that is no longer the model. Letting it
     * through would overwrite a newer model with an older view of the world.</p>
     *
     * @param revision the version to record
     */
    public synchronized void recordWorldModelRevision(WorldModelRevision revision) {
        List<String> existing = worldModelRevisionContent(revision.workspaceId(), revision.id(),
                revision.version());
        if (existing != null) {
            if (existing.equals(revision.content())) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the world model revision " + revision.id() + "/" + revision.version()
                            + " already exists with different content; a version is never "
                            + "rewritten");
        }
        boolean autoCommit = true;
        try {
            autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            writeWorldModelRevisionInTransaction(revision);
            connection.commit();
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                LOG.log(System.Logger.Level.WARNING, "failed to roll the revision back", ignored);
            }
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the world model revision " + revision.id() + "/" + revision.version()
                                + " already exists");
            }
            throw new IllegalStateException("failed to record the world model revision", e);
        } finally {
            try {
                connection.setAutoCommit(autoCommit);
            } catch (SQLException ignored) {
                LOG.log(System.Logger.Level.WARNING,
                        "failed to restore the auto-commit", ignored);
            }
        }
    }

    /**
     * Writes a world-model version inside an OPEN transaction: the staleness check, the insert
     * and the retirement of the parent.
     *
     * <p>CRJ-01 / DYNAMIC-WORLD-ADAPTATION. The epoch advance writes a version AND the ledger
     * events that establish the epoch, and the two must land together: a version that says
     * "the model is in the new epoch" without the ledger event that established it would be a
     * reader's guess, and a ledger event that says "the epoch is in force" without the version
     * would be a claim no model backs. The two therefore share one transaction, and this
     * method is the half of it that concerns the version.</p>
     *
     * @param revision the version to write
     * @throws SQLException when the write fails
     */
    private void writeWorldModelRevisionInTransaction(WorldModelRevision revision)
            throws SQLException {
        String parent = revision.parentVersion();
        // CRJ-01 / WORLD-MODEL-REVISION. The staleness check is INSIDE the transaction that
        // inserts the version and retires its parent. It used to run before the transaction
        // opened, which left a window: a second writer could advance the model between the
        // check and the insert. The check now reads the current version under the same
        // transaction that writes the new one, so the check and the write see the same state.
        //
        // This store is `synchronized` and so is every other reader and writer of this
        // table, so two threads of ONE store cannot interleave here at all. Two SEPARATE
        // store instances over the same file are not mutually excluded — that is the
        // deployment's one-writer rule, and it is stated rather than assumed.
        if (parent != null && !parent.isBlank()) {
            String current = activeWorldModelVersion(revision.workspaceId(), revision.id());
            if (current == null) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the world model revision " + revision.id() + "/" + revision.version()
                                + " names the parent " + parent + " but the model has no "
                                + "current version in this workspace");
            }
            if (!current.equals(parent)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the world model revision " + revision.id() + "/" + revision.version()
                                + " names the parent " + parent + " but the current version "
                                + "is " + current + "; a stale writer may not replace a "
                                + "newer model");
            }
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_world_model_revision(id, version, workspace_id, "
                        + "episode_id, sequence, environment_id, epoch, family_id, "
                        + "family_version, parent_version, surviving_hypothesis_ids, "
                        + "survivor_count, prior_surviving_count, observation_id, case_id, "
                        + "assignment_key, disposition, reason, assumptions, scope, state, "
                        + "recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, revision.id());
            ps.setString(2, revision.version());
            ps.setString(3, revision.workspaceId());
            ps.setString(4, revision.episodeId());
            ps.setLong(5, revision.sequence());
            ps.setString(6, revision.environmentId());
            ps.setString(7, revision.epoch() == null ? "" : revision.epoch());
            ps.setString(8, revision.familyId());
            ps.setString(9, revision.familyVersion());
            ps.setString(10, revision.parentVersion());
            ps.setString(11, String.join(",", revision.survivingHypothesisIds()));
            ps.setInt(12, revision.survivorCount());
            ps.setInt(13, revision.priorSurvivingCount());
            ps.setString(14, revision.observationId());
            ps.setString(15, revision.caseId());
            ps.setString(16, revision.assignmentKey());
            ps.setString(17, revision.disposition());
            ps.setString(18, revision.reason());
            ps.setString(19, revision.assumptions());
            ps.setString(20, revision.scope());
            ps.setString(21, revision.state());
            ps.setString(22, revision.recordedAt());
            ps.executeUpdate();
        }
        if (parent != null && !parent.isBlank()) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE cognitive_world_model_revision SET state = ? "
                            + "WHERE workspace_id = ? AND id = ? AND version = ?")) {
                ps.setString(1, WorldModelRevision.STATE_SUPERSEDED);
                ps.setString(2, revision.workspaceId());
                ps.setString(3, revision.id());
                ps.setString(4, parent);
                ps.executeUpdate();
            }
        }
    }

    private List<String> worldModelRevisionContent(String workspaceId, String id, String version) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT version, workspace_id, episode_id, sequence, environment_id, epoch, "
                        + "family_id, family_version, parent_version, surviving_hypothesis_ids, "
                        + "survivor_count, prior_surviving_count, observation_id, case_id, "
                        + "assignment_key, disposition, reason, assumptions, scope "
                        + "FROM cognitive_world_model_revision "
                        + "WHERE workspace_id = ? AND id = ? AND version = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, id);
            ps.setString(3, version);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString("version"));
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("episode_id"));
                content.add(Long.toString(rs.getLong("sequence")));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("epoch"));
                content.add(rs.getString("family_id"));
                content.add(rs.getString("family_version"));
                content.add(rs.getString("parent_version"));
                content.add(rs.getString("surviving_hypothesis_ids"));
                content.add(Integer.toString(rs.getInt("survivor_count")));
                content.add(Integer.toString(rs.getInt("prior_surviving_count")));
                content.add(rs.getString("observation_id"));
                content.add(rs.getString("case_id"));
                content.add(rs.getString("assignment_key"));
                content.add(rs.getString("disposition"));
                content.add(rs.getString("reason"));
                content.add(rs.getString("assumptions"));
                content.add(rs.getString("scope"));
                // The timestamp is NOT part of the comparable content: a retry is the same
                // version written again and it carries a new timestamp. See
                // WorldModelRevision.content().
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the world model revision", e);
        }
    }

    private String activeWorldModelVersion(String workspaceId, String modelId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT version FROM cognitive_world_model_revision WHERE workspace_id = ? "
                        + "AND id = ? AND (state = ? OR state LIKE ?) "
                        + "ORDER BY sequence DESC LIMIT 1")) {
            ps.setString(1, workspaceId);
            ps.setString(2, modelId);
            ps.setString(3, WorldModelRevision.STATE_ACTIVE);
            ps.setString(4, WorldModelRevision.STATE_INSUFFICIENT + "%");
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("version") : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the active world model version", e);
        }
    }

    /** The versions of one model in one workspace, in the durable order they were made. */
    public synchronized List<WorldModelRevision> worldModelRevisions(String workspaceId,
                                                                      String modelId) {
        List<WorldModelRevision> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, version, workspace_id, episode_id, sequence, environment_id, epoch, "
                        + "family_id, family_version, parent_version, surviving_hypothesis_ids, "
                        + "survivor_count, prior_surviving_count, observation_id, case_id, "
                        + "assignment_key, disposition, reason, assumptions, scope, state, "
                        + "recorded_at FROM cognitive_world_model_revision "
                        + "WHERE workspace_id = ? AND id = ? ORDER BY sequence, version")) {
            ps.setString(1, workspaceId);
            ps.setString(2, modelId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(readWorldModelRevision(rs));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the world model revisions", e);
        }
        return out;
    }

    /** Every version of every model in a workspace, in the durable order they were made. */
    public synchronized List<WorldModelRevision> worldModelRevisions(String workspaceId) {
        List<WorldModelRevision> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, version, workspace_id, episode_id, sequence, environment_id, epoch, "
                        + "family_id, family_version, parent_version, surviving_hypothesis_ids, "
                        + "survivor_count, prior_surviving_count, observation_id, case_id, "
                        + "assignment_key, disposition, reason, assumptions, scope, state, "
                        + "recorded_at FROM cognitive_world_model_revision "
                        + "WHERE workspace_id = ? ORDER BY sequence, id, version")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(readWorldModelRevision(rs));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the world model revisions", e);
        }
        return out;
    }

    /**
     * The version of a model that is current right now.
     *
     * <p>The current version is the one that is {@code ACTIVE} or that declares the model
     * {@code INSUFFICIENT}: an insufficient model is still the model, and pretending it is not
     * there would hide the very thing the wave is about.</p>
     *
     * @param workspaceId the workspace
     * @param modelId     the model's identity
     * @return the current version, or null when the model has none
     */
    public synchronized WorldModelRevision activeWorldModelRevision(String workspaceId,
                                                                     String modelId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, version, workspace_id, episode_id, sequence, environment_id, epoch, "
                        + "family_id, family_version, parent_version, surviving_hypothesis_ids, "
                        + "survivor_count, prior_surviving_count, observation_id, case_id, "
                        + "assignment_key, disposition, reason, assumptions, scope, state, "
                        + "recorded_at FROM cognitive_world_model_revision "
                        + "WHERE workspace_id = ? AND id = ? AND (state = ? OR state LIKE ?) "
                        + "ORDER BY sequence DESC LIMIT 1")) {
            ps.setString(1, workspaceId);
            ps.setString(2, modelId);
            ps.setString(3, WorldModelRevision.STATE_ACTIVE);
            ps.setString(4, WorldModelRevision.STATE_INSUFFICIENT + "%");
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readWorldModelRevision(rs) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the active world model revision", e);
        }
    }

    private static WorldModelRevision readWorldModelRevision(ResultSet rs) throws SQLException {
        return new WorldModelRevision(rs.getString("id"), rs.getString("version"),
                rs.getString("workspace_id"), rs.getString("episode_id"),
                rs.getLong("sequence"), rs.getString("environment_id"),
                rs.getString("epoch"),
                rs.getString("family_id"), rs.getString("family_version"),
                rs.getString("parent_version"),
                splitList(rs.getString("surviving_hypothesis_ids")),
                rs.getInt("survivor_count"), rs.getInt("prior_surviving_count"),
                rs.getString("observation_id"), rs.getString("case_id"),
                rs.getString("assignment_key"), rs.getString("disposition"),
                rs.getString("reason"), rs.getString("assumptions"), rs.getString("scope"),
                rs.getString("state"), rs.getString("recorded_at"));
    }

    // ── CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the ADAPTATION LEDGER ───────────

    /**
     * Appends an event to the adaptation ledger.
     *
     * <p><b>The ledger is append-only.</b> No row is rewritten: a repeated write of the same
     * event with the same content is a no-op, and a repeated write with different content is
     * an explicit conflict — the same rule the world-model chain follows, and for the same
     * reason. A decision that was taken and later reversed is two rows, and the order of the
     * rows is what a reader replays.</p>
     *
     * @param event the event to append
     */
    public synchronized void recordWorldAdaptationEvent(WorldAdaptationEvent event) {
        List<String> existing = worldAdaptationEventContent(event.workspaceId(), event.modelId(),
                event.id());
        if (existing != null) {
            if (existing.equals(event.content())) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the adaptation event " + event.id() + " already exists with different "
                            + "content; a ledger event is never rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_world_adaptation(id, workspace_id, model_id, sequence, "
                        + "environment_id, epoch, epoch_parent, epoch_boundary_sequence, "
                        + "regime_id, kind, assignment_key, predicted_value, observed_value, "
                        + "observation_id, case_id, model_version, state, reason, assumptions, "
                        + "scope, recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, event.id());
            ps.setString(2, event.workspaceId());
            ps.setString(3, event.modelId());
            ps.setLong(4, event.sequence());
            ps.setString(5, event.environmentId());
            ps.setString(6, event.epoch());
            ps.setString(7, event.epochParent());
            ps.setString(8, event.epochBoundarySequence());
            ps.setString(9, event.regimeId());
            ps.setString(10, event.kind());
            ps.setString(11, event.assignmentKey());
            ps.setString(12, event.predictedValue());
            ps.setString(13, event.observedValue());
            ps.setString(14, event.observationId());
            ps.setString(15, event.caseId());
            ps.setString(16, event.modelVersion());
            ps.setString(17, event.state());
            ps.setString(18, event.reason());
            ps.setString(19, event.assumptions());
            ps.setString(20, event.scope());
            ps.setString(21, event.recordedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the adaptation event " + event.id() + " already exists");
            }
            throw new IllegalStateException("failed to record the adaptation event", e);
        }
    }

    /**
     * The adaptation events of one model, in durable order.
     *
     * @param workspaceId the workspace
     * @param modelId     the model
     * @return the events
     */
    public synchronized List<WorldAdaptationEvent> worldAdaptationEvents(String workspaceId,
                                                                          String modelId) {
        List<WorldAdaptationEvent> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, model_id, sequence, environment_id, epoch, "
                        + "epoch_parent, epoch_boundary_sequence, regime_id, kind, "
                        + "assignment_key, predicted_value, observed_value, observation_id, "
                        + "case_id, model_version, state, reason, assumptions, scope, recorded_at "
                        + "FROM cognitive_world_adaptation WHERE workspace_id = ? AND model_id = ? "
                        + "ORDER BY sequence, id")) {
            ps.setString(1, workspaceId);
            ps.setString(2, modelId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(readWorldAdaptationEvent(rs));
                }
            }
            return List.copyOf(out);
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the adaptation events", e);
        }
    }

    /**
     * Establishes a new epoch: the version that starts it and the ledger events that record
     * it land in ONE transaction.
     *
     * <p><b>Why they are one transaction.</b> The version says which epoch the model is in;
     * the ledger says why that epoch exists. A reader that finds the version without the event
     * has a model in an epoch nobody justified, and a reader that finds the event without the
     * version has a regime nobody models. Either half alone is a lie, so they land together or
     * not at all.</p>
     *
     * @param revision the version that starts the epoch
     * @param events   the ledger events that establish it, in order
     */
    public synchronized void activateEpoch(WorldModelRevision revision,
                                           List<WorldAdaptationEvent> events) {
        activateEpoch(revision, events, Precondition.ALWAYS);
    }

    /**
     * A condition that must hold INSIDE the activation's transaction.
     *
     * <p>CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the served integration acceptance. A caller that
     * checks a precondition BEFORE the transaction opens has checked a fact that may no longer hold
     * by the time the rows are written. A precondition evaluated inside the transaction is a
     * compare-and-set: when it does not hold, nothing at all is written.</p>
     */
    @FunctionalInterface
    public interface Precondition {

        /** A precondition that always holds; the behaviour of every existing caller. */
        Precondition ALWAYS = () -> true;

        /**
         * Whether the activation may proceed. It is evaluated inside the transaction, after the
         * transaction has opened and before any row is written.
         *
         * @return true when the activation may write
         */
        boolean holds();
    }

    /**
     * Activates a version together with its ledger events in ONE transaction, subject to a
     * precondition evaluated inside that transaction.
     *
     * <p>Any failure — a constraint, an immutable-record conflict, or a precondition that does not
     * hold — rolls the WHOLE transaction back, so a promotion that fails on a later event leaves no
     * durable partial state: no version, and none of the earlier rows.</p>
     *
     * @param revision     the version to write
     * @param events       the ledger events to write with it
     * @param precondition the condition that must hold inside the transaction
     */
    public synchronized void activateEpoch(WorldModelRevision revision,
                                           List<WorldAdaptationEvent> events,
                                           Precondition precondition) {
        List<String> existing = worldModelRevisionContent(revision.workspaceId(), revision.id(),
                revision.version());
        if (existing != null && !existing.equals(revision.content())) {
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "the world model revision " + revision.id() + "/" + revision.version()
                            + " already exists with different content; a version is never "
                            + "rewritten");
        }
        boolean autoCommit = true;
        boolean committed = false;
        try {
            autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            if (!precondition.holds()) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the activation's precondition does not hold inside the transaction; "
                                + "nothing was written");
            }
            if (existing == null) {
                writeWorldModelRevisionInTransaction(revision);
            }
            for (WorldAdaptationEvent event : events) {
                List<String> known = worldAdaptationEventContent(event.workspaceId(),
                        event.modelId(), event.id());
                if (known == null) {
                    insertWorldAdaptationEvent(event);
                } else if (!known.equals(event.content())) {
                    throw new CognitiveConflictException(
                            CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                            "the adaptation event " + event.id() + " already exists with "
                                    + "different content; a ledger event is never rewritten");
                }
            }
            connection.commit();
            committed = true;
        } catch (SQLException e) {
            rollbackQuietly();
            if (isConstraintViolation(e)) {
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "the epoch activation collides with an existing record");
            }
            throw new IllegalStateException("failed to activate the epoch", e);
        } catch (RuntimeException e) {
            // A conflict raised by the loop above, or a precondition that does not hold, must not
            // leave the rows written so far in the durable record.
            rollbackQuietly();
            throw e;
        } finally {
            if (!committed) {
                rollbackQuietly();
            }
            try {
                connection.setAutoCommit(autoCommit);
            } catch (SQLException ignored) {
                LOG.log(System.Logger.Level.WARNING,
                        "failed to restore the auto-commit", ignored);
            }
        }
    }

    /** Rolls the open transaction back; a rollback that itself fails is logged and not rethrown. */
    private void rollbackQuietly() {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            LOG.log(System.Logger.Level.WARNING,
                    "failed to roll the epoch activation back", ignored);
        }
    }

    private void insertWorldAdaptationEvent(WorldAdaptationEvent event) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_world_adaptation(id, workspace_id, model_id, sequence, "
                        + "environment_id, epoch, epoch_parent, epoch_boundary_sequence, "
                        + "regime_id, kind, assignment_key, predicted_value, observed_value, "
                        + "observation_id, case_id, model_version, state, reason, assumptions, "
                        + "scope, recorded_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, event.id());
            ps.setString(2, event.workspaceId());
            ps.setString(3, event.modelId());
            ps.setLong(4, event.sequence());
            ps.setString(5, event.environmentId());
            ps.setString(6, event.epoch());
            ps.setString(7, event.epochParent());
            ps.setString(8, event.epochBoundarySequence());
            ps.setString(9, event.regimeId());
            ps.setString(10, event.kind());
            ps.setString(11, event.assignmentKey());
            ps.setString(12, event.predictedValue());
            ps.setString(13, event.observedValue());
            ps.setString(14, event.observationId());
            ps.setString(15, event.caseId());
            ps.setString(16, event.modelVersion());
            ps.setString(17, event.state());
            ps.setString(18, event.reason());
            ps.setString(19, event.assumptions());
            ps.setString(20, event.scope());
            ps.setString(21, event.recordedAt());
            ps.executeUpdate();
        }
    }

    private List<String> worldAdaptationEventContent(String workspaceId, String modelId,
                                                      String id) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, model_id, sequence, environment_id, epoch, "
                        + "epoch_parent, epoch_boundary_sequence, regime_id, kind, "
                        + "assignment_key, predicted_value, observed_value, observation_id, "
                        + "case_id, model_version, state, reason, assumptions, scope "
                        + "FROM cognitive_world_adaptation "
                        + "WHERE workspace_id = ? AND model_id = ? AND id = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, modelId);
            ps.setString(3, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> content = new ArrayList<>();
                content.add(rs.getString("id"));
                content.add(rs.getString("workspace_id"));
                content.add(rs.getString("model_id"));
                content.add(Long.toString(rs.getLong("sequence")));
                content.add(rs.getString("environment_id"));
                content.add(rs.getString("epoch"));
                content.add(rs.getString("epoch_parent"));
                content.add(rs.getString("epoch_boundary_sequence"));
                content.add(rs.getString("regime_id"));
                content.add(rs.getString("kind"));
                content.add(rs.getString("assignment_key"));
                content.add(rs.getString("predicted_value"));
                content.add(rs.getString("observed_value"));
                content.add(rs.getString("observation_id"));
                content.add(rs.getString("case_id"));
                content.add(rs.getString("model_version"));
                content.add(rs.getString("state"));
                content.add(rs.getString("reason"));
                content.add(rs.getString("assumptions"));
                content.add(rs.getString("scope"));
                return content;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the adaptation event", e);
        }
    }

    private static WorldAdaptationEvent readWorldAdaptationEvent(ResultSet rs)
            throws SQLException {
        return new WorldAdaptationEvent(
                rs.getString("id"), rs.getString("workspace_id"), rs.getString("model_id"),
                rs.getLong("sequence"), rs.getString("environment_id"), rs.getString("epoch"),
                rs.getString("epoch_parent"), rs.getString("epoch_boundary_sequence"),
                rs.getString("regime_id"), rs.getString("kind"), rs.getString("assignment_key"),
                rs.getString("predicted_value"), rs.getString("observed_value"),
                rs.getString("observation_id"), rs.getString("case_id"),
                rs.getString("model_version"), rs.getString("state"), rs.getString("reason"),
                rs.getString("assumptions"), rs.getString("scope"), rs.getString("recorded_at"));
    }

    /**
     * Closes an internal task.
     *
     * <p><b>This is the ONE direction a task may move in, and it is the same direction an
     * episode moves in.</b> A task is OPENED and later CLOSED: the opening carries the
     * reason, the allow-list and the budget, and those are never rewritten — the closing
     * touches the status and the closing instant alone. An authority that was issued and
     * never closed would leave the workspace holding an OPEN permission for every probe it
     * ever made, and a reader could not tell a permission that is still in force from one
     * that was spent.</p>
     *
     * @param workspaceId the workspace the task belongs to
     * @param taskId      the identity of the task
     * @param status      the status it moves to
     * @param completedAt the instant it was closed
     * @return true when the task was closed by this call, false when it was not open
     */
    public synchronized boolean closeTask(String workspaceId, String taskId, String status,
                                          String completedAt) {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_task SET status = ?, completed_at = ? "
                        + "WHERE workspace_id = ? AND id = ? AND status = ?")) {
            ps.setString(1, status);
            ps.setString(2, completedAt);
            ps.setString(3, workspaceId);
            ps.setString(4, taskId);
            ps.setString(5, CognitiveTask.STATUS_OPEN);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to close the task " + taskId, e);
        }
    }

    /**
     * One internal task of a workspace, by its identity.
     *
     * <p>This is the lookup the authorization gate needs: an authority that was never recorded
     * is not an authority, and the gate has to be able to tell the two apart without reading
     * the whole task list.</p>
     *
     * @param workspaceId the workspace the task belongs to
     * @param taskId      the identity of the task
     * @return the task, or null when the workspace holds none under that identity
     */
    public synchronized CognitiveTask task(String workspaceId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return null;
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, origin, reason, serves_goal, expected_benefit, "
                        + "cost_estimate, completion_condition, stop_condition, allowed_actions, "
                        + "budget_wall_clock_millis, status, created_at, completed_at "
                        + "FROM cognitive_task WHERE workspace_id = ? AND id = ?")) {
            ps.setString(1, workspaceId);
            ps.setString(2, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new CognitiveTask(rs.getString("id"), rs.getString("workspace_id"),
                        rs.getString("origin"), rs.getString("reason"), rs.getString("serves_goal"),
                        rs.getString("expected_benefit"), rs.getString("cost_estimate"),
                        rs.getString("completion_condition"), rs.getString("stop_condition"),
                        splitList(rs.getString("allowed_actions")),
                        rs.getLong("budget_wall_clock_millis"), rs.getString("status"),
                        rs.getString("created_at"), rs.getString("completed_at"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the task " + taskId, e);
        }
    }

    // ── events ───────────────────────────────────────────────────────────────

    /**
     * Appends one event to an episode's stream.
     *
     * <p>An event is IMMUTABLE: it is a fact about a moment of one execution. The event id is
     * unique, and so is the position {@code (episode_id, sequence)} inside the episode — two
     * events may not occupy the same position, because the trace is an ordered account and a
     * position that holds two events is an account of nothing.</p>
     *
     * <p>Writing the same event again — the same id at the same position with the same content —
     * is an idempotent no-op. Writing an event that would occupy a position that is already
     * taken by a different event, or reusing an id for different content, is a conflict: the
     * stream is never rewritten.</p>
     *
     * @param eventId    the id of the event
     * @param episodeId  the episode the event belongs to
     * @param sequence   the position of the event inside the episode
     * @param type       the phase the event records
     * @param actor      what produced the event
     * @param detail     what happened
     * @param occurredAt the instant the event happened
     */
    public synchronized void appendEvent(String eventId, String episodeId, long sequence,
                                         String type, String actor, String detail,
                                         String occurredAt) {
        List<String> existing = eventContent(eventId);
        if (existing == null) {
            existing = eventContentAt(episodeId, sequence);
        }
        if (existing != null) {
            if (existing.equals(eventContentOf(episodeId, sequence, type, actor, detail,
                    occurredAt))) {
                return;
            }
            throw new CognitiveConflictException(
                    CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                    "event " + eventId + " conflicts with the event already recorded at that "
                            + "position of episode " + episodeId + "; an event stream is never "
                            + "rewritten");
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_event(id, episode_id, sequence, type, actor, "
                        + "detail, occurred_at) VALUES (?,?,?,?,?,?,?)")) {
            ps.setString(1, eventId);
            ps.setString(2, episodeId);
            ps.setLong(3, sequence);
            ps.setString(4, type);
            ps.setString(5, actor);
            ps.setString(6, detail);
            ps.setString(7, occurredAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                // The check above and this insert are two steps, and another writer on the
                // same database may have taken the position in between: the position is
                // unique, and the row that is already there wins. The record is immutable,
                // so the append is resolved by reading what is recorded: the SAME content at
                // that position is the SAME event (this append is a replay of it), and a
                // DIFFERENT content is a conflict.
                List<String> now = eventContentAt(episodeId, sequence);
                if (now != null) {
                    if (now.equals(eventContentOf(episodeId, sequence, type, actor, detail,
                            occurredAt))) {
                        return;
                    }
                    throw new CognitiveConflictException(
                            CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                            "event " + eventId + " conflicts with the event already recorded at "
                                    + "that position of episode " + episodeId + "; an event stream "
                                    + "is never rewritten");
                }
                throw new CognitiveConflictException(
                        CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                        "event " + eventId + " conflicts with an event that is already recorded");
            }
            throw new IllegalStateException("failed to append the event", e);
        }
    }

    /**
     * One event to append.
     *
     * @param phase  what happened
     * @param actor  what produced it
     * @param detail what it was
     */
    public record EventRecord(String phase, String actor, String detail) {
    }

    /**
     * Appends several events of one episode in ONE transaction.
     *
     * <p><b>Why the batch exists.</b> The append-only rule does not require one
     * transaction per event; it requires that a recorded event is never rewritten and
     * that the positions of an episode are ordered. A journey that writes six steps
     * wrote six transactions, and the cost of the durable write was larger than the work
     * the trace was there to record. The batch keeps the rule and pays for the write
     * once: the events are appended in order, in one transaction, and a failure leaves
     * none of them behind — a trace is either wholly there or wholly absent, which is
     * what a reader of a partial trace would have to assume anyway.</p>
     *
     * @param episodeId the episode the events belong to
     * @param events    the events, in order
     * @param occurredAt the instant the events happened
     */
    public synchronized void appendEvents(String episodeId, List<EventRecord> events,
                                          String occurredAt) {
        if (events == null || events.isEmpty()) {
            return;
        }
        long first = nextSequence("cognitive-batch-" + episodeId, events.size());
        try {
            connection.setAutoCommit(false);
            try {
                for (int index = 0; index < events.size(); index++) {
                    EventRecord event = events.get(index);
                    long sequence = first + index;
                    try (PreparedStatement ps = connection.prepareStatement(
                            "INSERT INTO cognitive_event(id, episode_id, sequence, type, actor, "
                                    + "detail, occurred_at) VALUES (?,?,?,?,?,?,?)")) {
                        ps.setString(1, episodeId + "-evt-" + sequence);
                        ps.setString(2, episodeId);
                        ps.setLong(3, sequence);
                        ps.setString(4, event.phase());
                        ps.setString(5, event.actor());
                        ps.setString(6, event.detail());
                        ps.setString(7, occurredAt);
                        ps.executeUpdate();
                    }
                }
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw new IllegalStateException("failed to append the events", e);
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to append the events", e);
        }
    }

    /** The stored content of an event, or null when it does not exist. */
    private List<String> eventContent(String eventId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT episode_id, sequence, type, actor, detail, occurred_at "
                        + "FROM cognitive_event WHERE id = ?")) {
            ps.setString(1, eventId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return eventContentFrom(rs);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the event " + eventId, e);
        }
    }

    /** The stored content of the event at a position, or null when there is none. */
    private List<String> eventContentAt(String episodeId, long sequence) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT episode_id, sequence, type, actor, detail, occurred_at "
                        + "FROM cognitive_event WHERE episode_id = ? AND sequence = ?")) {
            ps.setString(1, episodeId);
            ps.setLong(2, sequence);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return eventContentFrom(rs);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the event at " + episodeId + "#"
                    + sequence, e);
        }
    }

    private static List<String> eventContentFrom(ResultSet rs) throws SQLException {
        List<String> content = new ArrayList<>();
        content.add(rs.getString(1));
        content.add(Long.toString(rs.getLong(2)));
        content.add(rs.getString(3));
        content.add(rs.getString(4));
        content.add(rs.getString(5));
        content.add(rs.getString(6));
        return content;
    }

    private static List<String> eventContentOf(String episodeId, long sequence, String type,
                                               String actor, String detail, String occurredAt) {
        List<String> content = new ArrayList<>();
        content.add(episodeId);
        content.add(Long.toString(sequence));
        content.add(type);
        content.add(actor);
        content.add(detail);
        content.add(occurredAt);
        return content;
    }

    /**
     * The episodes that have events, in order.
     *
     * <p>This is a census, not a history: it says which episodes hold recorded events, and
     * nothing about what they contain. A reader that wants the events of one episode asks
     * for them by name; this is the cheap question "which episodes are there at all".</p>
     *
     * @return the episode ids
     */
    public synchronized List<String> eventEpisodeIds() {
        List<String> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT DISTINCT episode_id FROM cognitive_event ORDER BY episode_id")) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the episodes", e);
        }
        return out;
    }

    /** The events of an episode, in order. */
    public synchronized List<LearningTrace.Step> events(String episodeId) {
        List<LearningTrace.Step> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT type, actor, detail FROM cognitive_event WHERE episode_id = ? "
                        + "ORDER BY sequence, id")) {
            ps.setString(1, episodeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new LearningTrace.Step(rs.getString("type"), rs.getString("actor"),
                            rs.getString("detail")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the events", e);
        }
        return out;
    }

    // ── idempotency ──────────────────────────────────────────────────────────

    /**
     * One row of the idempotency registry.
     *
     * @param key         the idempotency key
     * @param fingerprint the digest of the payload the key was used with
     * @param episodeId   the episode the request produced
     * @param signalId    the signal the request received
     * @param state       {@code IN_PROGRESS} or {@code COMPLETED}
     * @param outcome     the durable form of the outcome
     * @param createdAt   the instant the key was claimed
     * @param completedAt the instant the outcome was written
     */
    public record IdempotencyRecord(
            String key,
            String fingerprint,
            String episodeId,
            String signalId,
            String state,
            String outcome,
            String createdAt,
            String completedAt,
            String checkpoint,
            String ownerToken,
            Long ownerPid,
            String requestId,
            long signalSequence,
            int attempts,
            String updatedAt,
            String failure,
            String recovery) {

        /** The state of a key whose delivery is still running. */
        public static final String STATE_IN_PROGRESS = "IN_PROGRESS";

        /** The state of a key whose delivery has finished. */
        public static final String STATE_COMPLETED = "COMPLETED";

        /** True when the delivery behind this key has finished. */
        public boolean completed() {
            return STATE_COMPLETED.equals(state) && outcome != null;
        }

        /**
         * The lifecycle state of this request.
         *
         * @return the state, or empty when the stored state is not one this version knows
         */
        public java.util.Optional<RequestExecutionState> executionState() {
            try {
                return java.util.Optional.of(RequestExecutionState.valueOf(state));
            } catch (IllegalArgumentException | NullPointerException e) {
                return java.util.Optional.empty();
            }
        }

        /**
         * The last durable checkpoint of the execution behind this request.
         *
         * @return the checkpoint, or empty when the execution never reached one
         */
        public java.util.Optional<RequestCheckpoint> lastCheckpoint() {
            if (checkpoint == null || checkpoint.isBlank()) {
                return java.util.Optional.empty();
            }
            try {
                return java.util.Optional.of(RequestCheckpoint.valueOf(checkpoint));
            } catch (IllegalArgumentException e) {
                return java.util.Optional.empty();
            }
        }

        /**
         * The owner that claimed this request.
         *
         * @return the token, or empty when the row carries no owner
         */
        public java.util.Optional<OwnershipToken> owner() {
            if (ownerToken == null || ownerToken.isBlank() || ownerPid == null) {
                return java.util.Optional.empty();
            }
            String[] parts = ownerToken.split("\\|", 3);
            String startedAt = parts.length > 1 ? parts[1] : "";
            String token = parts.length > 2 ? parts[2] : "";
            return java.util.Optional.of(new OwnershipToken(ownerPid, startedAt, token));
        }
    }

    /**
     * Claims an idempotency key for one execution.
     *
     * <p>W45.1. The claim is a single statement, and it is the only atomic step of the
     * registry: the caller that wins it owns the request and does the work; every other
     * caller finds the request claimed and does no work at all.</p>
     *
     * <p>The claim carries the identities of the execution — the request id, the signal id and
     * the episode id — because they must SURVIVE the process that allocated them. A retry
     * after a crash continues the SAME logical execution: the same episode, the same signal.
     * A request that is re-executed is never given a second episode.</p>
     *
     * <p>The statement takes the key over only when the stored row is in a state that proves
     * that no effect happened ({@code FAILED_NO_EFFECT} or {@code INTERRUPTED_NO_EFFECT}) and
     * the payload is the same. Every other case leaves the stored row untouched, and the
     * caller reads it and decides what to tell its own caller.</p>
     *
     * @param key         the idempotency key
     * @param fingerprint the digest of the payload
     * @param requestId   the stable identity of the logical request
     * @param signalId    the signal id allocated for the execution
     * @param episodeId   the episode id allocated for the execution
     * @param owner       the token of the claiming process
     * @param createdAt   the instant of the claim
     * @return the row after the claim: the caller's own claim, or the row that was already
     *         there and that the caller must interpret
     */
    public synchronized IdempotencyRecord claimIdempotency(String key, String fingerprint,
                                                            String requestId, String signalId,
                                                            long signalSequence, String episodeId,
                                                            OwnershipToken owner, String createdAt) {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO cognitive_idempotency(key, fingerprint, episode_id, signal_id, "
                        + "state, outcome, created_at, completed_at, checkpoint, owner_token, "
                        + "owner_pid, request_id, signal_sequence, attempts, updated_at, failure, "
                        + "recovery) VALUES (?,?,?,?,?,NULL,?,NULL,?,?,?,?,?,1,?,NULL,NULL) "
                        + "ON CONFLICT(key) DO UPDATE SET state = excluded.state, "
                        + "owner_token = excluded.owner_token, owner_pid = excluded.owner_pid, "
                        + "updated_at = excluded.updated_at, "
                        + "attempts = cognitive_idempotency.attempts + 1, "
                        + "checkpoint = excluded.checkpoint "
                        + "WHERE cognitive_idempotency.fingerprint = excluded.fingerprint "
                        + "AND cognitive_idempotency.state IN (?, ?)")) {
            ps.setString(1, key);
            ps.setString(2, fingerprint);
            ps.setString(3, episodeId);
            ps.setString(4, signalId);
            ps.setString(5, RequestExecutionState.IN_PROGRESS.name());
            ps.setString(6, createdAt);
            ps.setString(7, RequestCheckpoint.CLAIMED.name());
            ps.setString(8, serializeOwner(owner));
            ps.setLong(9, owner.pid());
            ps.setString(10, requestId);
            ps.setLong(11, signalSequence);
            ps.setString(12, createdAt);
            ps.setString(13, RequestExecutionState.FAILED_NO_EFFECT.name());
            ps.setString(14, RequestExecutionState.INTERRUPTED_NO_EFFECT.name());
            ps.executeUpdate();
            return findIdempotency(key).orElseThrow(
                    () -> new IllegalStateException("the idempotency key vanished right after it was claimed"));
        } catch (SQLException e) {
            throw new IllegalStateException("failed to claim the idempotency key", e);
        }
    }

    /**
     * The row of an idempotency key, when there is one.
     *
     * @param key the idempotency key
     * @return the row, or empty
     */
    public synchronized java.util.Optional<IdempotencyRecord> findIdempotency(String key) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT key, fingerprint, episode_id, signal_id, state, outcome, created_at, "
                        + "completed_at, checkpoint, owner_token, owner_pid, request_id, "
                        + "signal_sequence, attempts, "
                        + "updated_at, failure, recovery FROM cognitive_idempotency WHERE key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return java.util.Optional.empty();
                }
                long pid = rs.getLong("owner_pid");
                Long ownerPid = rs.wasNull() ? null : pid;
                return java.util.Optional.of(new IdempotencyRecord(rs.getString("key"),
                        rs.getString("fingerprint"), rs.getString("episode_id"),
                        rs.getString("signal_id"), rs.getString("state"), rs.getString("outcome"),
                        rs.getString("created_at"), rs.getString("completed_at"),
                        rs.getString("checkpoint"), rs.getString("owner_token"), ownerPid,
                        rs.getString("request_id"), rs.getLong("signal_sequence"),
                        rs.getInt("attempts"), rs.getString("updated_at"),
                        rs.getString("failure"), rs.getString("recovery")));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the idempotency key", e);
        }
    }

    /**
     * Records the durable checkpoint an execution has just reached.
     *
     * <p>The checkpoint is written in the same store as the work it describes, so it never
     * claims more than has been committed. It is the fact the recovery reads: a request whose
     * checkpoint is at or after {@link RequestCheckpoint#OBSERVATION_COMMITTED} has committed
     * an observation and may NOT be executed again.</p>
     *
     * @param key        the idempotency key
     * @param checkpoint the checkpoint that was reached
     * @param occurredAt the instant of the checkpoint
     */
    public synchronized void recordCheckpoint(String key, RequestCheckpoint checkpoint, String occurredAt) {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_idempotency SET checkpoint = ?, updated_at = ? WHERE key = ?")) {
            ps.setString(1, checkpoint.name());
            ps.setString(2, occurredAt);
            ps.setString(3, key);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the checkpoint of " + key, e);
        }
        recordRequestEvent(key, null, null, checkpoint.name(), checkpoint.name(), occurredAt,
                "the execution reached " + checkpoint);
    }

    /**
     * Records a transition of the request lifecycle in the append-only history.
     *
     * @param key        the idempotency key
     * @param requestId  the stable identity of the logical request
     * @param episodeId  the episode of the execution, when there is one
     * @param state      the state the request moved to
     * @param checkpoint the checkpoint the transition happened at, when there is one
     * @param detail     what the transition was
     * @param occurredAt the instant of the transition
     */
    public synchronized void recordRequestEvent(String key, String requestId, String episodeId,
                                                String state, String checkpoint, String detail,
                                                String occurredAt) {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT OR IGNORE INTO cognitive_request_event(id, key, request_id, episode_id, "
                        + "state, checkpoint, detail, occurred_at) VALUES (?,?,?,?,?,?,?,?)")) {
            ps.setString(1, "req-" + key + "-" + occurredAt + "-" + state
                    + (checkpoint == null ? "" : "-" + checkpoint));
            ps.setString(2, key);
            ps.setString(3, requestId);
            ps.setString(4, episodeId);
            ps.setString(5, state);
            ps.setString(6, checkpoint);
            ps.setString(7, detail);
            ps.setString(8, occurredAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the request event of " + key, e);
        }
    }

    /**
     * Every request that is not in a terminal state, whatever claimed it.
     *
     * @return the unfinished requests, oldest first
     */
    public synchronized java.util.List<IdempotencyRecord> unfinishedRequests() {
        java.util.List<IdempotencyRecord> rows = new java.util.ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT key, fingerprint, episode_id, signal_id, state, outcome, created_at, "
                        + "completed_at, checkpoint, owner_token, owner_pid, request_id, "
                        + "signal_sequence, attempts, "
                        + "updated_at, failure, recovery FROM cognitive_idempotency "
                        + "WHERE state NOT IN (?, ?) ORDER BY created_at")) {
            ps.setString(1, RequestExecutionState.COMPLETED.name());
            ps.setString(2, RequestExecutionState.INDETERMINATE.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long pid = rs.getLong("owner_pid");
                    Long ownerPid = rs.wasNull() ? null : pid;
                    rows.add(new IdempotencyRecord(rs.getString("key"),
                            rs.getString("fingerprint"), rs.getString("episode_id"),
                            rs.getString("signal_id"), rs.getString("state"), rs.getString("outcome"),
                            rs.getString("created_at"), rs.getString("completed_at"),
                            rs.getString("checkpoint"), rs.getString("owner_token"), ownerPid,
                            rs.getString("request_id"), rs.getLong("signal_sequence"),
                            rs.getInt("attempts"), rs.getString("updated_at"),
                            rs.getString("failure"), rs.getString("recovery")));
                }
            }
            return rows;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to list the unfinished requests", e);
        }
    }

    /**
     * Marks an episode that a terminated process left open, and closes it.
     *
     * <p>W45.1. An episode that was opened and never closed is an episode whose outcome is
     * unknown, and an open episode is a lie: the store says the cycle is still running. When
     * the recovery finds such an episode — the process that owned it is gone — it writes the
     * terminal event and closes it. The event is part of the append-only stream, so the
     * history of the episode says exactly where it stopped.</p>
     *
     * @param episodeId  the episode that was interrupted
     * @param detail     what is known about the interruption
     * @param occurredAt the instant of the interruption
     */
    public synchronized void interruptEpisode(String episodeId, String detail, String occurredAt) {
        List<String> existing = episodeContent(episodeId);
        if (existing == null) {
            return;
        }
        if (existing.get(3) == null) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE cognitive_episode SET closed_at = ? WHERE id = ? AND closed_at IS NULL")) {
                ps.setString(1, occurredAt);
                ps.setString(2, episodeId);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("failed to close the interrupted episode", e);
            }
        }
        if (hasInterruptionEvent(episodeId)) {
            // The interruption is already recorded: the recovery must not write a second
            // terminal event for the same episode.
            return;
        }
        long sequence = nextEventSequence(episodeId);
        appendEvent("evt-" + episodeId + "-recovered-" + sequence, episodeId, sequence,
                "INTERRUPTED", "Recovery", detail, occurredAt);
    }

    /**
     * Whether the episode already carries the terminal event of an interruption.
     *
     * @param episodeId the episode
     * @return true when the episode was already interrupted
     */
    private boolean hasInterruptionEvent(String episodeId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM cognitive_event WHERE episode_id = ? AND type = 'INTERRUPTED' "
                        + "LIMIT 1")) {
            ps.setString(1, episodeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the interruption of " + episodeId, e);
        }
    }

    /**
     * The next free position of the event stream of an episode.
     *
     * @param episodeId the episode
     * @return the next sequence number
     */
    private long nextEventSequence(String episodeId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COALESCE(MAX(sequence), 0) FROM cognitive_event WHERE episode_id = ?")) {
            ps.setString(1, episodeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) + 1 : 1;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the event position of " + episodeId, e);
        }
    }

    /**
     * The lifecycle history of one request.
     *
     * @param key the idempotency key
     * @return the events of the request, oldest first
     */
    public synchronized java.util.List<String> requestEvents(String key) {
        java.util.List<String> events = new java.util.ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT state, checkpoint, detail, occurred_at FROM cognitive_request_event "
                        + "WHERE key = ? ORDER BY occurred_at, rowid")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    events.add(rs.getString(4) + " " + rs.getString(1)
                            + (rs.getString(2) == null ? "" : " @" + rs.getString(2))
                            + " — " + rs.getString(3));
                }
            }
            return events;
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the request history of " + key, e);
        }
    }

    /**
     * Records the failure of an execution, with the classification that says whether the work
     * may be repeated.
     *
     * <p>W45.1. The W45.0 implementation DELETED the mapping of a failed request, so the next
     * delivery of the same key started a new episode and repeated the work — including an
     * observation that had already been committed. A failure is now recorded, never erased: the
     * row keeps the identities, the checkpoint and the classification, and the row is only
     * re-executable when the classification proves that nothing was written.</p>
     *
     * @param key        the idempotency key
     * @param state      the state the request moved to
     * @param checkpoint the last durable checkpoint, when there is one
     * @param failure    what happened, in words
     * @param occurredAt the instant of the failure
     */
    public synchronized void failIdempotency(String key, RequestExecutionState state,
                                              RequestCheckpoint checkpoint, String failure,
                                              String occurredAt, OwnershipToken owner) {
        IdempotencyRecord current = findIdempotency(key).orElse(null);
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_idempotency SET state = ?, checkpoint = COALESCE(?, checkpoint), "
                        + "failure = ?, updated_at = ? WHERE key = ? AND owner_token = ?")) {
            ps.setString(1, state.name());
            ps.setString(2, checkpoint == null ? null : checkpoint.name());
            ps.setString(3, failure);
            ps.setString(4, occurredAt);
            ps.setString(5, key);
            ps.setString(6, serializeOwner(owner));
            if (ps.executeUpdate() == 0) {
                // The FENCE again: a process that lost the request may not write its own
                // failure over the state of the new owner.
                return;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the failure of " + key, e);
        }
        recordRequestEvent(key, current == null ? null : current.requestId(),
                current == null ? null : current.episodeId(), state.name(),
                checkpoint == null ? null : checkpoint.name(), failure, occurredAt);
    }

    /**
     * Records the recovery decision of a request whose owner is gone.
     *
     * @param key        the idempotency key
     * @param state      the state the request moved to
     * @param checkpoint the last durable checkpoint, when there is one
     * @param recovery   what the recovery decided, in words
     * @param occurredAt the instant of the recovery
     */
    public synchronized void recordRecovery(String key, RequestExecutionState state,
                                            RequestCheckpoint checkpoint, String recovery,
                                            String occurredAt) {
        IdempotencyRecord current = findIdempotency(key).orElse(null);
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_idempotency SET state = ?, checkpoint = COALESCE(?, checkpoint), "
                        + "recovery = ?, updated_at = ? WHERE key = ?")) {
            ps.setString(1, state.name());
            ps.setString(2, checkpoint == null ? null : checkpoint.name());
            ps.setString(3, recovery);
            ps.setString(4, occurredAt);
            ps.setString(5, key);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the recovery of " + key, e);
        }
        recordRequestEvent(key, current == null ? null : current.requestId(),
                current == null ? null : current.episodeId(), state.name(),
                checkpoint == null ? null : checkpoint.name(), recovery, occurredAt);
    }

    /**
     * Writes the outcome of a delivery under its idempotency key.
     *
     * @param key         the idempotency key
     * @param episodeId   the episode the delivery produced
     * @param signalId    the signal the delivery received
     * @param outcome     the durable form of the outcome
     * @param completedAt the instant the delivery finished
     */
    public synchronized void completeIdempotency(String key, String episodeId, String signalId,
                                                 String outcome, String completedAt,
                                                 OwnershipToken owner) {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE cognitive_idempotency SET episode_id = ?, signal_id = ?, state = ?, "
                        + "outcome = ?, completed_at = ?, checkpoint = ?, updated_at = ? "
                        + "WHERE key = ? AND owner_token = ?")) {
            ps.setString(1, episodeId);
            ps.setString(2, signalId);
            ps.setString(3, RequestExecutionState.COMPLETED.name());
            ps.setString(4, outcome);
            ps.setString(5, completedAt);
            ps.setString(6, RequestCheckpoint.IDEMPOTENCY_COMPLETED.name());
            ps.setString(7, completedAt);
            ps.setString(8, key);
            ps.setString(9, serializeOwner(owner));
            if (ps.executeUpdate() == 0) {
                // W45.1: the FENCE. The completion only counts when the writer is still the
                // owner of the request. A process that lost the request to a recovery must
                // not write the outcome of its own execution over the outcome of the new
                // one: the request has one owner at a time.
                throw new CognitiveConflictException(CognitiveConflictException.Kind.EPISODE_STATE,
                        "the request " + key + " is no longer owned by this process; its "
                                + "completion was refused");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to complete the idempotency key", e);
        }
        recordRequestEvent(key, null, episodeId, RequestExecutionState.COMPLETED.name(),
                RequestCheckpoint.IDEMPOTENCY_COMPLETED.name(), "the request completed", completedAt);
    }

    /**
     * Serialises an ownership token for the store.
     *
     * @param owner the token
     * @return the serialised form, {@code pid|startedAt|token}
     */
    private static String serializeOwner(OwnershipToken owner) {
        return owner.pid() + "|" + owner.startedAt() + "|" + owner.token();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /** True when the failure is a constraint violation, and not a broken statement. */
    /**
     * Whether the failure is a genuine duplicate of the dispatch request id.
     *
     * <p><b>Why the narrow test.</b> A refusal of a dispatch must mean one thing: that
     * this request id was dispatched before. A wider test — "the message mentions a
     * constraint" — also catches a locked database, a missing column or a not-null
     * violation, and reports them as a duplicate. A caller then concludes that its
     * request was already running, when in fact the write never happened. Only SQLite's
     * uniqueness failure on the request id itself is a duplicate.</p>
     *
     * @param e the failure
     * @return {@code true} when the request id was already present
     */
    private static boolean isRequestIdDuplicate(SQLException e) {
        String message = e.getMessage();
        if (message == null) {
            return false;
        }
        String text = message.toLowerCase(Locale.ROOT);
        return text.contains("unique") && text.contains("request_id");
    }

    private static boolean isConstraintViolation(SQLException e) {
        String message = e.getMessage();
        if (message == null) {
            return false;
        }
        String text = message.toLowerCase(Locale.ROOT);
        return text.contains("constraint") || text.contains("unique");
    }

    private static List<String> splitList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return List.of(value.split(","));
    }

    private static java.util.Set<String> splitSet(String value) {
        if (value == null || value.isBlank()) {
            return java.util.Set.of();
        }
        return java.util.Set.copyOf(List.of(value.split(",")));
    }

    // ── the durable regulatory state (W45.0) ─────────────────────────────────

    /**
     * W45.0 — one recorded regulatory event: what moved, and by how much.
     *
     * @param id          the unique identifier of the event; a replay of the same event
     *                    carries the same id and is therefore detected
     * @param workspaceId the workspace
     * @param episodeId   the episode the event belongs to
     * @param kind        the kind of the event
     * @param magnitude   how strong it was
     * @param source      where it came from
     * @param appliedAt   when it was applied
     */
    public record RegulatoryEventRecord(String id, String workspaceId, String episodeId,
                                         String kind, double magnitude, String source,
                                         String appliedAt) {
        public RegulatoryEventRecord {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("a regulatory event needs an id");
            }
            if (workspaceId == null || workspaceId.isBlank()) {
                throw new IllegalArgumentException("a regulatory event needs a workspace");
            }
            if (kind == null || kind.isBlank()) {
                throw new IllegalArgumentException("a regulatory event needs a kind");
            }
        }
    }

    /**
     * W45.0 — persists the regulatory state and the provenance of the change, in ONE
     * transaction.
     *
     * <p>The state and its events are written together or not at all: a state without the
     * events that produced it is a number nobody can explain, and events without the state
     * are a history of changes that did not happen.</p>
     *
     * <p><b>The replay rule.</b> An event id that already exists means the same event is
     * being applied twice — after a crash, or by a caller that retried. The transaction is
     * then REFUSED and nothing is written: a drive must not move twice for one event.</p>
     *
     * <p>The version is allocated INSIDE the transaction: the caller does not say which
     * version it is writing, so two concurrent writers cannot both claim the same one.</p>
     *
     * @param workspaceId the workspace
     * @param state       the new state
     * @param recordedAt  when the state was recorded
     * @param events      the events that produced it
     * @return the version the state was written at
     */
    public synchronized long recordRegulatoryState(String workspaceId,
                                                   io.matrix.cognitive.neuromodulation.RegulatoryState state,
                                                   String recordedAt,
                                                   List<RegulatoryEventRecord> events) {
        try {
            connection.setAutoCommit(false);
            try {
                for (RegulatoryEventRecord event
                        : events == null ? List.<RegulatoryEventRecord>of() : events) {
                    if (regulatoryEventExists(event.id())) {
                        connection.rollback();
                        throw new CognitiveConflictException(
                                CognitiveConflictException.Kind.IMMUTABLE_RECORD,
                                "the regulatory event " + event.id() + " has already been applied; "
                                        + "a drive must not move twice for one event");
                    }
                    try (PreparedStatement ps = connection.prepareStatement(
                            "INSERT INTO cognitive_regulatory_event(id, workspace_id, episode_id, "
                                    + "kind, magnitude, source, applied_at) VALUES (?,?,?,?,?,?,?)")) {
                        ps.setString(1, event.id());
                        ps.setString(2, event.workspaceId());
                        ps.setString(3, event.episodeId());
                        ps.setString(4, event.kind());
                        ps.setDouble(5, event.magnitude());
                        ps.setString(6, event.source());
                        ps.setString(7, event.appliedAt());
                        ps.executeUpdate();
                    }
                }
                long version = regulatoryVersion(workspaceId) + 1;
                try (PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO cognitive_regulatory_state(workspace_id, state, version, "
                                + "recorded_at) VALUES (?,?,?,?) "
                                + "ON CONFLICT(workspace_id) DO UPDATE SET "
                                + "state = excluded.state, version = excluded.version, "
                                + "recorded_at = excluded.recorded_at")) {
                    ps.setString(1, workspaceId);
                    ps.setString(2, encodeRegulatoryState(state));
                    ps.setLong(3, version);
                    ps.setString(4, recordedAt);
                    ps.executeUpdate();
                }
                connection.commit();
                return version;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to record the regulatory state", e);
        }
    }

    /**
     * W45.0 — the persisted regulatory state of a workspace, or null when there is none.
     *
     * @param workspaceId the workspace
     * @return the state, or null
     */
    public synchronized io.matrix.cognitive.neuromodulation.RegulatoryState regulatoryState(
            String workspaceId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT state FROM cognitive_regulatory_state WHERE workspace_id = ?")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return decodeRegulatoryState(rs.getString("state"));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the regulatory state", e);
        }
        return null;
    }

    /**
     * W45.0 — the version of the persisted regulatory state.
     *
     * @param workspaceId the workspace
     * @return the version, or zero when nothing is persisted
     */
    public synchronized long regulatoryVersion(String workspaceId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT version FROM cognitive_regulatory_state WHERE workspace_id = ?")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong("version");
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the regulatory state version", e);
        }
        return 0L;
    }

    /**
     * W45.0 — the provenance of the regulatory changes: every event that moved a drive.
     *
     * @param workspaceId the workspace
     * @return the events, oldest first
     */
    public synchronized List<RegulatoryEventRecord> regulatoryEvents(String workspaceId) {
        List<RegulatoryEventRecord> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, workspace_id, episode_id, kind, magnitude, source, applied_at "
                        + "FROM cognitive_regulatory_event WHERE workspace_id = ? "
                        + "ORDER BY applied_at, id")) {
            ps.setString(1, workspaceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new RegulatoryEventRecord(rs.getString("id"), rs.getString("workspace_id"),
                            rs.getString("episode_id"), rs.getString("kind"),
                            rs.getDouble("magnitude"), rs.getString("source"),
                            rs.getString("applied_at")));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed to read the regulatory events", e);
        }
        return out;
    }

    private boolean regulatoryEventExists(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM cognitive_regulatory_event WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * W45.0 — the state as one readable line per drive.
     *
     * <p>The format is deliberately plain: dimension, level, source, effect and the instant,
     * separated by tabs, one drive per line. A reader can open the database file and see what
     * the system believed without needing the application.</p>
     */
    private String encodeRegulatoryState(
            io.matrix.cognitive.neuromodulation.RegulatoryState state) {
        StringBuilder sb = new StringBuilder();
        if (state != null) {
            for (io.matrix.cognitive.DriveSignal drive : state.drives().values()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(drive.dimension().name()).append('\t')
                        .append(drive.level()).append('\t')
                        .append(drive.source() == null ? "" : drive.source()).append('\t')
                        .append(drive.effect() == null ? "" : drive.effect().name()).append('\t')
                        .append(drive.updatedAt() == null ? "" : drive.updatedAt());
            }
        }
        return sb.toString();
    }

    private io.matrix.cognitive.neuromodulation.RegulatoryState decodeRegulatoryState(String encoded) {
        java.util.Map<io.matrix.cognitive.DriveSignal.Dimension, io.matrix.cognitive.DriveSignal>
                drives = new java.util.EnumMap<>(io.matrix.cognitive.DriveSignal.Dimension.class);
        if (encoded != null && !encoded.isBlank()) {
            for (String line : encoded.split("\n")) {
                String[] parts = line.split("\t", -1);
                if (parts.length < 5) {
                    continue;
                }
                io.matrix.cognitive.DriveSignal.Dimension dimension =
                        io.matrix.cognitive.DriveSignal.Dimension.valueOf(parts[0]);
                double level = Double.parseDouble(parts[1]);
                io.matrix.cognitive.DriveSignal.Effect effect = parts[3].isBlank()
                        ? null : io.matrix.cognitive.DriveSignal.Effect.valueOf(parts[3]);
                drives.put(dimension, new io.matrix.cognitive.DriveSignal(dimension, level,
                        parts[2], effect, parts[4]));
            }
        }
        return new io.matrix.cognitive.neuromodulation.RegulatoryState(drives);
    }

    /**
     * Closes the store and RELEASES the writer lock.
     *
     * <p>The lock file is deleted while the operating system's lock is still held, so that no
     * other writer can take the file over between the deletion and the release. A store whose
     * process is killed does NOT get here: the lock file stays, with the dead owner's record
     * in it, and the next writer takes it over because that owner is dead.</p>
     */
    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("failed to close the cognitive store", e);
        } finally {
            if (writerLock != null) {
                writerLock.close();
                writerLock = null;
            }
        }
    }
}
