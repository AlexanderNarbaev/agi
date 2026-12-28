package io.matrix.postgres;

import io.smallrye.mutiny.Uni;
import io.vertx.mutiny.pgclient.PgPool;

import java.util.Objects;

/**
 * Shares one schema initialization between concurrent first requests to a repository.
 * Subscribe on the caller's context. No thread waits for database I/O inside the lock.
 * Cache successful DDL only, so a failed connection does not poison later requests.
 */
public final class PostgresSchema {
    private final String ddl;
    private Uni<Void> initialization;

    public PostgresSchema(String ddl) {
        this.ddl = Objects.requireNonNull(ddl);
    }

    public Uni<Void> ensure(PgPool pool) {
        return Uni.createFrom().deferred(() -> attempt(pool));
    }

    private synchronized Uni<Void> attempt(PgPool pool) {
        if (initialization == null) {
            initialization = pool.query(ddl).execute()
                    .replaceWithVoid()
                    .onFailure().invoke(this::clearFailure)
                    .memoize().indefinitely();
        }
        return initialization;
    }

    private synchronized void clearFailure(Throwable failure) {
        initialization = null;
    }
}
