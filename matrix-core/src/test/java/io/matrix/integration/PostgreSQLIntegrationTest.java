package io.matrix.integration;

import io.matrix.ethics.guardrail.GuardrailAuditLog;
import io.matrix.ethics.guardrail.GuardrailAuditRepository;
import io.matrix.ethics.guardrail.GuardrailVerdict;
import io.matrix.events.ClusterEvent;
import io.matrix.events.ClusterEventType;
import io.matrix.events.R2dbcEventJournal;
import io.matrix.explainability.AuditLogger;
import io.matrix.explainability.DecisionProvenance;
import io.matrix.postgres.PostgresSchema;
import io.smallrye.mutiny.Uni;
import io.vertx.mutiny.pgclient.PgPool;
import io.vertx.mutiny.sqlclient.Row;
import io.vertx.mutiny.sqlclient.RowSet;
import io.vertx.mutiny.sqlclient.Tuple;
import io.vertx.pgclient.PgConnectOptions;
import io.vertx.sqlclient.PoolOptions;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for PostgreSQL (R2DBC via Vert.x PgPool) using Testcontainers.
 *
 * <p>Tests schema creation, CRUD operations, and connection recovery
 * against a real PostgreSQL instance.
 */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class PostgreSQLIntegrationTest {

    private static PostgreSQLContainer<?> container;
    private static PgConnectOptions connection;
    private String schema;

    @BeforeAll
    static void provision() {
        // The packaged verification driver can lend this suite its disposable
        // loopback server. No connection options come from the production profile.
        String port = System.getenv("MATRIX_PG_TEST_PORT");
        if (port != null) {
            connection = new PgConnectOptions().setHost("127.0.0.1")
                    .setPort(Integer.parseInt(port)).setUser("matrix").setDatabase("matrix")
                    .setPassword(java.util.Objects.requireNonNull(System.getenv("MATRIX_PG_TEST_PASSWORD")));
        } else {
            container = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("matrix_test").withUsername("test").withPassword("test");
            container.start();
            connection = new PgConnectOptions().setHost(container.getHost())
                    .setPort(container.getFirstMappedPort()).setDatabase(container.getDatabaseName())
                    .setUser(container.getUsername()).setPassword(container.getPassword());
        }
    }

    @AfterAll
    static void dispose() {
        if (container != null) container.stop();
    }

    private PgPool pgPool;

    private static final String DDL = """
        CREATE TABLE IF NOT EXISTS cluster_events (
            event_index BIGSERIAL PRIMARY KEY,
            event_id VARCHAR(36) NOT NULL UNIQUE,
            event_type VARCHAR(64) NOT NULL,
            instance_id VARCHAR(36) NOT NULL,
            neuron_id_uuid VARCHAR(36),
            neuron_generation BIGINT,
            event_timestamp BIGINT NOT NULL,
            payload TEXT,
            created_at TIMESTAMPTZ DEFAULT NOW()
        )""";

    private static final String INDEXES = """
        CREATE INDEX IF NOT EXISTS idx_ce_instance ON cluster_events(instance_id);
        CREATE INDEX IF NOT EXISTS idx_ce_type ON cluster_events(event_type)""";

    @BeforeEach
    void setUp() {
        // One namespace per method, including after the reconnect. Otherwise
        // inserts in one case change the row counts and ordering in another.
        String fresh = "matrix_test_" + UUID.randomUUID().toString().replace("-", "");
        pgPool = connect(fresh);
        pgPool.query("CREATE SCHEMA " + fresh).executeAndAwait();
        schema = fresh;
        assertThat(pgPool.query("SELECT current_schema()").executeAndAwait()
                .iterator().next().getString(0)).isEqualTo(schema);
    }

    private PgPool connect(String name) {
        return PgPool.pool(new PgConnectOptions(connection).addProperty("search_path", name),
                new PoolOptions().setMaxSize(5));
    }

    @AfterEach
    void tearDown() {
        if (pgPool == null) return;
        try {
            if (schema != null) pgPool.query("DROP SCHEMA " + schema + " CASCADE").executeAndAwait();
        } finally {
            pgPool.closeAndAwait();
        }
    }

    private <T> T inject(T repository) throws ReflectiveOperationException {
        var field = repository.getClass().getDeclaredField("pgPool");
        field.setAccessible(true);
        field.set(repository, pgPool);
        return repository;
    }

    @Test
    void firstAccessIsSharedAndFailureCanBeRetried() {
        PostgresSchema setup = new PostgresSchema("INSERT INTO startup VALUES (1)");
        Uni<Void> attempt = setup.ensure(pgPool);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> attempt.await().indefinitely())
                .hasMessageContaining("startup");
        pgPool.query("CREATE TABLE startup (id INTEGER PRIMARY KEY)").executeAndAwait();
        Uni.combine().all().unis(attempt, setup.ensure(pgPool), setup.ensure(pgPool))
                .discardItems().await().indefinitely();
        assertThat(pgPool.query("SELECT id FROM startup").executeAndAwait().rowCount()).isOne();
    }

    @Test
    void eventJournalStartsEmptyAndPreservesAbsentFields() throws Exception {
        var journal = inject(new R2dbcEventJournal());
        assertThat(journal.size()).isZero();
        var event = new ClusterEvent("checkpoint", ClusterEventType.SNAPSHOT_RESTORED,
                "node", null, 25L, null);
        assertThat(journal.append(event)).isZero();
        assertThat(journal.replayFrom(0)).containsExactly(event);
        assertThat(journal.replayFrom(1)).isEmpty();
        var reopened = inject(new R2dbcEventJournal());
        assertThat(reopened.findByInstanceId("node").await().indefinitely()).containsExactly(event);
        assertThat(reopened.replayAll()).containsExactly(event);
    }

    @Test
    void auditRangeAndIdentityUseTheSameInstant() throws Exception {
        var logger = inject(new AuditLogger());
        Instant at = Instant.parse("2026-01-01T00:00:00.123456Z");
        var entry = new DecisionProvenance("sample", "node", at, new long[]{1}, 1, null,
                null, 0L, null, null, false, 0.75, null, null);
        logger.log(entry).await().indefinitely();
        logger.log(entry).await().indefinitely();
        assertThat(logger.count().await().indefinitely()).isOne();
        assertThat(logger.findById("sample").await().indefinitely().timestamp()).isEqualTo(at);
        assertThat(logger.findByTimeRange(at, at, 1).await().indefinitely())
                .extracting(DecisionProvenance::decisionId).containsExactly("sample");
        assertThat(logger.findByTimeRange(at.plusSeconds(1), at.plusSeconds(2), 1)
                .await().indefinitely()).isEmpty();
    }

    @Test
    void blockedRequestPersistsWithoutOutputAndPreservesItsTimestamp() throws Exception {
        var repo = inject(new GuardrailAuditRepository());
        Instant at = Instant.parse("2026-02-03T04:05:06.789Z");
        var entry = new GuardrailAuditLog(null, at, "local", "/example", "request", null,
                "fixture", GuardrailVerdict.BLOCK, "refused", 1.0, List.of("rule"));
        repo.persist(entry).await().indefinitely();
        var saved = repo.findByUser("local", 1).await().indefinitely();
        assertThat(saved).hasSize(1);
        assertThat(saved.getFirst().isBlocked()).isTrue();
        assertThat(saved.getFirst().timestamp()).isEqualTo(at);
        assertThat(saved.getFirst().outputText()).isNull();
    }

    // ─── Schema creation ───

    @Test
    void schemaCreationSucceeds() {
        pgPool.query(DDL + "; " + INDEXES)
                .execute()
                .await()
                .indefinitely();

        // Verify table exists by querying pg_tables
        RowSet<Row> rows = pgPool.query(
                "SELECT tablename FROM pg_tables WHERE schemaname = current_schema() AND tablename = 'cluster_events'")
                .execute()
                .await()
                .indefinitely();

        assertThat(rows.iterator().hasNext()).isTrue();
        assertThat(rows.iterator().next().getString("tablename"))
                .isEqualTo("cluster_events");
    }

    @Test
    void schemaCreationIdempotent() {
        // Creating schema twice should not throw
        pgPool.query(DDL + "; " + INDEXES)
                .execute()
                .await()
                .indefinitely();
        pgPool.query(DDL + "; " + INDEXES)
                .execute()
                .await()
                .indefinitely();
    }

    @Test
    void indexesCreatedCorrectly() {
        pgPool.query(DDL + "; " + INDEXES)
                .execute()
                .await()
                .indefinitely();

        RowSet<Row> rows = pgPool.query(
                "SELECT indexname FROM pg_indexes WHERE schemaname = current_schema() AND tablename = 'cluster_events'")
                .execute()
                .await()
                .indefinitely();

        List<String> indexNames = new ArrayList<>();
        for (Row row : rows) {
            indexNames.add(row.getString("indexname"));
        }

        assertThat(indexNames).contains(
                "idx_ce_instance", "idx_ce_type");
    }

    // ─── CRUD operations ───

    @Test
    void insertAndSelectEvent() {
        initSchema();

        String eventId = UUID.randomUUID().toString();
        long timestamp = System.currentTimeMillis();

        pgPool.preparedQuery("""
                INSERT INTO cluster_events
                    (event_id, event_type, instance_id,
                     neuron_id_uuid, neuron_generation,
                     event_timestamp, payload)
                VALUES ($1, $2, $3, $4, $5, $6, $7)
                RETURNING event_index
                """)
                .execute(Tuple.tuple(java.util.List.of(
                        eventId, "NEURON_CREATED", "inst-1",
                        UUID.randomUUID().toString(), 0L, timestamp, "{\"key\":\"value\"}")))
                .await()
                .indefinitely();

        RowSet<Row> rows = pgPool.preparedQuery(
                "SELECT event_id, event_type, payload FROM cluster_events WHERE event_id = $1")
                .execute(Tuple.of(eventId))
                .await()
                .indefinitely();

        assertThat(rows.iterator().hasNext()).isTrue();
        Row row = rows.iterator().next();
        assertThat(row.getString("event_id")).isEqualTo(eventId);
        assertThat(row.getString("event_type")).isEqualTo("NEURON_CREATED");
        assertThat(row.getString("payload")).isEqualTo("{\"key\":\"value\"}");
    }

    @Test
    void insertMultipleAndCount() {
        initSchema();

        for (int i = 0; i < 10; i++) {
            pgPool.preparedQuery("""
                    INSERT INTO cluster_events
                        (event_id, event_type, instance_id,
                         neuron_id_uuid, neuron_generation,
                         event_timestamp, payload)
                    VALUES ($1, $2, $3, $4, $5, $6, $7)
                    """)
                    .execute(Tuple.tuple(java.util.List.of(
                            UUID.randomUUID().toString(),
                            "SIGNAL_EMITTED",
                            "inst-1",
                            UUID.randomUUID().toString(),
                            0L,
                            System.currentTimeMillis(),
                            "payload-" + i)))
                    .await()
                    .indefinitely();
        }

        RowSet<Row> rows = pgPool.query("SELECT COUNT(*) AS cnt FROM cluster_events")
                .execute()
                .await()
                .indefinitely();

        assertThat(rows.iterator().next().getLong("cnt")).isEqualTo(10L);
    }

    @Test
    void updateEvent() {
        initSchema();

        String eventId = UUID.randomUUID().toString();
        insertTestEvent(eventId, "NEURON_CREATED", "payload-original");

        pgPool.preparedQuery(
                "UPDATE cluster_events SET payload = $1 WHERE event_id = $2")
                .execute(Tuple.of("payload-updated", eventId))
                .await()
                .indefinitely();

        RowSet<Row> rows = pgPool.preparedQuery(
                "SELECT payload FROM cluster_events WHERE event_id = $1")
                .execute(Tuple.of(eventId))
                .await()
                .indefinitely();

        assertThat(rows.iterator().next().getString("payload"))
                .isEqualTo("payload-updated");
    }

    @Test
    void deleteEvent() {
        initSchema();

        String eventId = UUID.randomUUID().toString();
        insertTestEvent(eventId, "NEURON_REMOVED", "to-delete");

        pgPool.preparedQuery("DELETE FROM cluster_events WHERE event_id = $1")
                .execute(Tuple.of(eventId))
                .await()
                .indefinitely();

        RowSet<Row> rows = pgPool.preparedQuery(
                "SELECT COUNT(*) AS cnt FROM cluster_events WHERE event_id = $1")
                .execute(Tuple.of(eventId))
                .await()
                .indefinitely();

        assertThat(rows.iterator().next().getLong("cnt")).isZero();
    }

    @Test
    void orderByTimestamp() {
        initSchema();

        long baseTime = System.currentTimeMillis();
        insertTestEventWithTimestamp(UUID.randomUUID().toString(), "TYPE_A", baseTime - 2000);
        insertTestEventWithTimestamp(UUID.randomUUID().toString(), "TYPE_B", baseTime - 1000);
        insertTestEventWithTimestamp(UUID.randomUUID().toString(), "TYPE_C", baseTime);

        RowSet<Row> rows = pgPool.query(
                "SELECT event_type FROM cluster_events ORDER BY event_timestamp ASC")
                .execute()
                .await()
                .indefinitely();

        List<String> types = new ArrayList<>();
        for (Row row : rows) {
            types.add(row.getString("event_type"));
        }
        assertThat(types).containsExactly("TYPE_A", "TYPE_B", "TYPE_C");
    }

    @Test
    void filterByInstanceId() {
        initSchema();

        insertTestEvent(UUID.randomUUID().toString(), "NEURON_CREATED", "p1", "inst-A");
        insertTestEvent(UUID.randomUUID().toString(), "NEURON_CREATED", "p2", "inst-A");
        insertTestEvent(UUID.randomUUID().toString(), "NEURON_CREATED", "p3", "inst-B");

        RowSet<Row> rows = pgPool.preparedQuery(
                "SELECT COUNT(*) AS cnt FROM cluster_events WHERE instance_id = $1")
                .execute(Tuple.of("inst-A"))
                .await()
                .indefinitely();

        assertThat(rows.iterator().next().getLong("cnt")).isEqualTo(2L);
    }

    // ─── Connection recovery ───

    @Test
    void connectionRecoveryAfterRestart() {
        initSchema();

        String eventId = UUID.randomUUID().toString();
        insertTestEvent(eventId, "NEURON_CREATED", "before-restart");

        // Verify connection works
        RowSet<Row> rows = pgPool.preparedQuery(
                "SELECT payload FROM cluster_events WHERE event_id = $1")
                .execute(Tuple.of(eventId))
                .await()
                .indefinitely();
        assertThat(rows.iterator().next().getString("payload"))
                .isEqualTo("before-restart");

        // Close and recreate pool (simulates reconnection)
        pgPool.closeAndAwait();

        pgPool = connect(schema);

        // Should still be able to read existing data
        rows = pgPool.preparedQuery(
                "SELECT payload FROM cluster_events WHERE event_id = $1")
                .execute(Tuple.of(eventId))
                .await()
                .indefinitely();
        assertThat(rows.iterator().next().getString("payload"))
                .isEqualTo("before-restart");
    }

    @Test
    void poolHandlesConcurrentQueries() throws Exception {
        initSchema();

        int count = 20;
        var futures = new ArrayList<java.util.concurrent.CompletableFuture<Void>>();

        for (int i = 0; i < count; i++) {
            final int idx = i;
            futures.add(java.util.concurrent.CompletableFuture.runAsync(() -> {
                pgPool.preparedQuery("""
                        INSERT INTO cluster_events
                            (event_id, event_type, instance_id,
                             neuron_id_uuid, neuron_generation,
                             event_timestamp, payload)
                        VALUES ($1, $2, $3, $4, $5, $6, $7)
                        """)
                        .execute(Tuple.tuple(java.util.List.of(
                                UUID.randomUUID().toString(),
                                "SIGNAL_EMITTED",
                                "inst-concurrent",
                                UUID.randomUUID().toString(),
                                0L,
                                System.currentTimeMillis(),
                                "concurrent-" + idx)))
                        .await()
                        .indefinitely();
            }));
        }

        java.util.concurrent.CompletableFuture.allOf(
                futures.toArray(new java.util.concurrent.CompletableFuture[0]))
                .get(30, TimeUnit.SECONDS);

        RowSet<Row> rows = pgPool.preparedQuery(
                "SELECT COUNT(*) AS cnt FROM cluster_events WHERE instance_id = $1")
                .execute(Tuple.of("inst-concurrent"))
                .await()
                .indefinitely();

        assertThat(rows.iterator().next().getLong("cnt")).isEqualTo(count);
    }

    // ─── Negative tests ───

    @Test
    void duplicateEventIdRejected() {
        initSchema();

        String eventId = UUID.randomUUID().toString();
        insertTestEvent(eventId, "NEURON_CREATED", "first");

        // Second insert with same event_id should fail
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> {
            pgPool.preparedQuery("""
                    INSERT INTO cluster_events
                        (event_id, event_type, instance_id,
                         neuron_id_uuid, neuron_generation,
                         event_timestamp, payload)
                    VALUES ($1, $2, $3, $4, $5, $6, $7)
                    """)
                    .execute(Tuple.tuple(java.util.List.of(
                            eventId, // duplicate
                            "NEURON_MUTATED",
                            "inst-2",
                            UUID.randomUUID().toString(),
                            0L,
                            System.currentTimeMillis(),
                            "duplicate")))
                    .await()
                    .indefinitely();
        }).hasMessageContaining("duplicate");
    }

    @Test
    void queryEmptyTableReturnsNoRows() {
        initSchema();

        RowSet<Row> rows = pgPool.query("SELECT * FROM cluster_events")
                .execute()
                .await()
                .indefinitely();

        assertThat(rows.rowCount()).isZero();
    }

    // ─── helpers ───

    private void initSchema() {
        pgPool.query(DDL + "; " + INDEXES)
                .execute()
                .await()
                .indefinitely();
    }

    private void insertTestEvent(String eventId, String eventType, String payload) {
        insertTestEventWithTimestamp(eventId, eventType, System.currentTimeMillis(), "inst-1", payload);
    }

    private void insertTestEvent(String eventId, String eventType, String payload, String instanceId) {
        insertTestEventWithTimestamp(eventId, eventType, System.currentTimeMillis(), instanceId, payload);
    }

    private void insertTestEventWithTimestamp(String eventId, String eventType, long timestamp) {
        insertTestEventWithTimestamp(eventId, eventType, timestamp, "inst-1", "payload");
    }

    private void insertTestEventWithTimestamp(String eventId, String eventType,
                                               long timestamp, String instanceId, String payload) {
        io.vertx.mutiny.sqlclient.Tuple t = io.vertx.mutiny.sqlclient.Tuple.tuple()
                .addString(eventId)
                .addString(eventType)
                .addString(instanceId)
                .addString(UUID.randomUUID().toString())
                .addLong(0L)
                .addLong(timestamp)
                .addString(payload);
        pgPool.preparedQuery("""
                INSERT INTO cluster_events
                    (event_id, event_type, instance_id,
                     neuron_id_uuid, neuron_generation,
                     event_timestamp, payload)
                VALUES ($1, $2, $3, $4, $5, $6, $7)
                """)
                .execute(t)
                .await()
                .indefinitely();
    }
}
