package io.matrix.learning.env;

import io.matrix.cognitive.ActiveDiscovery;
import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.microworld.LampEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.matrix.learning.env.LampEpisodeStudy.Mode.*;
import static io.matrix.learning.env.LampEpisodeStudy.Status.*;
import static io.matrix.learning.env.LampEpisodeStudy.WORKSPACE;
import static org.junit.jupiter.api.Assertions.*;

class LampEpisodeStudyTest {
    @TempDir Path root;

    @Test
    void previewDoesNotIssueAndMissingOrStaleGrantsNeverProduceObservations() {
        try (var db = new CognitiveStore(root.resolve("trial.db"))) {
            ActiveDiscovery.Issuer unexpected = (s, id, at, e, i, r) -> {
                throw new AssertionError("preview must not ask for permission");
            };
            assertEquals(PLANNED, new LampEpisodeStudy(db, unexpected)
                    .run("preview", 0, 1, ProbePolicy.GREEDY, PLAN_ONLY).status());
            assertEquals(1, db.probeProposals(WORKSPACE).size());
            assertTrue(db.probeAuthorizations(WORKSPACE).isEmpty());
            assertTrue(db.probeExecutions(WORKSPACE).isEmpty());

            var missing = new LampEpisodeStudy(db, null)
                    .run("absent", 0, 1, ProbePolicy.GREEDY, REQUIRE_ISSUED_AUTHORITY);
            assertEquals(REFUSED, missing.status());
            assertEquals(ActiveDiscovery.REFUSED_UNAUTHORIZED, missing.reason());
            var issuer = new ActiveDiscovery.MicroWorldIssuer(WORKSPACE, 100);
            var stale = new LampEpisodeStudy(db,
                    (s, id, at, e, i, r) -> issuer.issue(s, id, at, e, i, r + 1))
                    .run("stale", 0, 1, ProbePolicy.GREEDY, REQUIRE_ISSUED_AUTHORITY);
            assertEquals(ActiveDiscovery.REFUSED_STALE, stale.reason());
            assertNull(stale.report());
            assertFalse(db.task(WORKSPACE, "tsk-probe-" + stale.episodeId() + ":0").open());
            var interrupted = new LampEpisodeStudy(db, (s, id, at, e, i, r) -> {
                issuer.issue(s, id, at, e, i, r);
                throw new IllegalStateException("interrupted");
            });
            assertThrows(IllegalStateException.class, () -> interrupted.run(
                    "fault", 0, 1, ProbePolicy.GREEDY, REQUIRE_ISSUED_AUTHORITY));
            assertFalse(db.task(WORKSPACE, "tsk-probe-" + WORKSPACE + ":fault:0").open());
            assertEquals(2, db.probeExecutions(WORKSPACE).size());
            for (var row : db.probeExecutions(WORKSPACE)) {
                assertEquals(ActiveDiscovery.Execution.NOT_EXECUTED, row.status());
                assertNull(row.observationId());
                assertNull(row.observedLamp());
            }
        }
    }

    @Test
    void theSameSelectedExperimentsRequireSeparateDecisionsAndSurviveReopening() {
        for (ProbePolicy policy : ProbePolicy.values()) {
            Path file = root.resolve(policy.name() + ".db");
            var issuer = new ActiveDiscovery.MicroWorldIssuer(WORKSPACE, 100);
            int budget = MicroWorldEpisodeRunner.DEFAULT_STEP_LIMIT;
            try (var db = new CognitiveStore(file)) {
                var result = new LampEpisodeStudy(db, issuer)
                        .run("sample", 17, budget, policy, REQUIRE_ISSUED_AUTHORITY);
                assertEquals(COMPLETED, result.status());
                var reference = new MicroWorldEpisodeRunner(new LampEnvironment(), result.episodeId(),
                        17, budget, policy, () -> LampEnvironment.DEFAULT_OBSERVED_AT).run();
                assertEquals(reference, result.report());
                assertEquals(budget, result.report().steps());
            }
            try (var db = new CognitiveStore(file)) {
                var retry = new LampEpisodeStudy(db, issuer)
                        .run("sample", 18, budget, policy, REQUIRE_ISSUED_AUTHORITY);
                assertEquals(ALREADY_STARTED, retry.status());
                assertNull(retry.report());
                var proposals = db.probeProposals(WORKSPACE);
                var auth = db.probeAuthorizations(WORKSPACE);
                var executions = db.probeExecutions(WORKSPACE);
                assertEquals(budget, executions.size());
                assertEquals(budget, auth.size());
                assertEquals(budget, proposals.size());
                for (int i = 0; i < budget; i++) {
                    var grant = auth.get(i);
                    var action = executions.get(i);
                    var proposed = proposals.get(i);
                    assertEquals(policy == ProbePolicy.GREEDY ? ActiveDiscovery.RATIONALE_INFORMATION_GAIN
                            : policy.name(), proposed.rationaleKind());
                    assertTrue(proposed.sequence() < grant.sequence());
                    assertTrue(grant.sequence() < action.sequence());
                    assertEquals(grant.id(), action.authorizationId());
                    assertEquals(proposed.assignmentKey(), grant.assignmentKey());
                    assertEquals(grant.assignmentKey(), action.assignmentKey());
                    assertEquals(proposed.probedPredictionValue(), action.predictedLamp());
                    assertEquals(i, grant.boundStateRevision());
                    assertTrue(action.executed());
                    assertFalse(db.task(WORKSPACE, grant.authorisedBy()).open());
                }
            }
        }
    }
}
