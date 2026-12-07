package io.matrix.cognitive;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the READBACK of a durable probe proposal.
 *
 * <p><b>What this pins.</b> {@link ActiveDiscovery.Proposal} declares its components as
 * {@code (id, sequence, episodeId, workspaceId, …)}; the writer
 * ({@code CognitiveStore.recordProbeProposal}) binds the named columns
 * {@code workspace_id ← proposal.workspaceId()} and {@code episode_id ← proposal.episodeId()};
 * the single-row content check ({@code probeProposalContentOf}) reads the columns back in the
 * same order it wrote them. The list reader {@code probeProposals(workspaceId)} must therefore
 * hand the two columns to the record in the record's own order. A reader that hands
 * {@code workspace_id} to the episode position and {@code episode_id} to the workspace position
 * still filters correctly — the {@code WHERE workspace_id = ?} predicate is right — and still
 * returns the right identifier, sequence and assignment, so every existing caller keeps working;
 * but the two identity fields of the returned record are transposed.</p>
 *
 * <p><b>Why the values here are deliberately distinct.</b> A round trip that used the same
 * string for the episode and the workspace could not observe a transposition at all. Every
 * field asserted below is distinct from every other, so a swapped pair fails and a correct pair
 * passes; nothing else in this test can compensate for the transposition.</p>
 *
 * <p><b>The scope of the correction.</b> The four durable records of one journey —
 * {@code Proposal}, {@code Authorization}, {@code Execution} and {@code Revision} — all declare
 * their components as {@code (id, sequence, episodeId, workspaceId, …)}, and all four list
 * readers of the store transposed the two columns in the same way. The correction therefore
 * covers all four readers; the sibling cases at the end of this class pin each of them, and the
 * last case pins the invariant an existing caller asserts — that the four records of one episode
 * agree on the episode.</p>
 */
class CognitiveStoreProbeProposalReadbackTest {

    private static final String WORKSPACE = "ws-readback-distinct";
    private static final String OTHER_WORKSPACE = "ws-readback-other";
    private static final String EPISODE = "ep-readback-distinct";
    private static final String OTHER_EPISODE = "ep-readback-other";

    @TempDir
    Path directory;

    private CognitiveStore store;

    @BeforeEach
    void setUp() {
        store = new CognitiveStore(directory.resolve("cognitive.sqlite"));
    }

    @AfterEach
    void tearDown() {
        if (store != null) {
            store.close();
        }
    }

    private static ActiveDiscovery.Proposal proposal(String id, long sequence, String episodeId,
                                                     String workspaceId) {
        return new ActiveDiscovery.Proposal(
                id, sequence, episodeId, workspaceId,
                "env-readback", "exp-readback", "alpha=1,beta=0",
                7L, 0.25d,
                ActiveDiscovery.RATIONALE_INFORMATION_GAIN, "the rationale of the readback",
                List.of("hyp-a", "hyp-b"), 2,
                "model-readback", "v-readback",
                "alpha=0,beta=1", "true", Boolean.TRUE, List.of("hyp-b"), 1, 1,
                "alpha=1,beta=1", "false", Boolean.FALSE, List.of("hyp-a"),
                "sig-readback", "2026-12-07T00:00:00Z");
    }

    @Test
    @DisplayName("a proposal read back from the durable record carries its OWN episode and its "
            + "OWN workspace — the two identity fields are not transposed")
    void theReadBackProposalCarriesItsOwnEpisodeAndWorkspace() {
        store.recordProbeProposal(proposal("prp-" + EPISODE, 11L, EPISODE, WORKSPACE));

        List<ActiveDiscovery.Proposal> read = store.probeProposals(WORKSPACE);

        assertThat(read).as("the workspace's own proposal is returned").hasSize(1);
        ActiveDiscovery.Proposal proposal = read.get(0);
        assertThat(proposal.episodeId())
                .as("the EPISODE position of the record must carry the episode column, which the "
                        + "writer bound from proposal.episodeId()")
                .isEqualTo(EPISODE);
        assertThat(proposal.workspaceId())
                .as("the WORKSPACE position of the record must carry the workspace column, which "
                        + "the writer bound from proposal.workspaceId()")
                .isEqualTo(WORKSPACE);
        assertThat(proposal.episodeId())
                .as("and the two are distinct strings, so neither can stand in for the other")
                .isNotEqualTo(proposal.workspaceId());
    }

    @Test
    @DisplayName("the whole record survives the round trip — the identity fields and every other "
            + "component are the ones that were written")
    void theWholeRecordSurvivesTheRoundTrip() {
        ActiveDiscovery.Proposal written = proposal("prp-" + EPISODE, 11L, EPISODE, WORKSPACE);
        store.recordProbeProposal(written);

        assertThat(store.probeProposals(WORKSPACE))
                .as("the record read back equals the record written, component by component")
                .containsExactly(written);
    }

    @Test
    @DisplayName("the reader filters by the workspace COLUMN and still reports each proposal "
            + "under its own episode and its own workspace")
    void theReaderFiltersByWorkspaceAndReportsEachProposalUnderItsOwnIdentity() {
        store.recordProbeProposal(proposal("prp-" + EPISODE, 11L, EPISODE, WORKSPACE));
        store.recordProbeProposal(
                proposal("prp-" + OTHER_EPISODE, 12L, OTHER_EPISODE, OTHER_WORKSPACE));

        List<ActiveDiscovery.Proposal> own = store.probeProposals(WORKSPACE);
        assertThat(own).as("only this workspace's proposal is returned").hasSize(1);
        assertThat(own.get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(own.get(0).episodeId()).isEqualTo(EPISODE);

        List<ActiveDiscovery.Proposal> other = store.probeProposals(OTHER_WORKSPACE);
        assertThat(other).as("and the other workspace's proposal is returned to it").hasSize(1);
        assertThat(other.get(0).workspaceId()).isEqualTo(OTHER_WORKSPACE);
        assertThat(other.get(0).episodeId()).isEqualTo(OTHER_EPISODE);
    }

    @Test
    @DisplayName("the identity fields survive a REAL restart of the store over the same file")
    void theIdentityFieldsSurviveARestart() {
        store.recordProbeProposal(proposal("prp-" + EPISODE, 11L, EPISODE, WORKSPACE));
        store.close();

        CognitiveStore reopened = new CognitiveStore(directory.resolve("cognitive.sqlite"));
        try {
            List<ActiveDiscovery.Proposal> read = reopened.probeProposals(WORKSPACE);
            assertThat(read).hasSize(1);
            assertThat(read.get(0).episodeId()).isEqualTo(EPISODE);
            assertThat(read.get(0).workspaceId()).isEqualTo(WORKSPACE);
        } finally {
            reopened.close();
            store = null;
        }
    }

    // ── the three SIBLING readers of the same journey ────────────────────────────────
    //
    // The four durable records of one journey — proposal, authorization, execution and
    // revision — all declare their components as (id, sequence, episodeId, workspaceId, …)
    // and all four writers bind workspace_id ← …workspaceId() and episode_id ← …episodeId().
    // Their four list readers transposed the two columns in exactly the same way, so a reader
    // that compares the episode of one record with the episode of another was comparing two
    // transposed values and could not see the transposition. These cases pin each reader on its
    // own, with the same distinct values.

    @Test
    @DisplayName("the authorization read back carries its OWN episode and its OWN workspace")
    void theAuthorizationReadBackCarriesItsOwnEpisodeAndWorkspace() {
        ActiveDiscovery.Authorization written = new ActiveDiscovery.Authorization(
                "aut-" + EPISODE, 12L, EPISODE, WORKSPACE,
                "env-readback", "exp-readback", "alpha=1,beta=0",
                7L, 7L, "act-readback", "PROBE", "issuer-readback", "capability-readback",
                "ACTIVE", List.of("PROBE"), ActiveDiscovery.ALLOWED,
                "the detail of the readback", "2026-12-07T00:00:00Z");
        store.recordProbeAuthorization(written);

        List<ActiveDiscovery.Authorization> read = store.probeAuthorizations(WORKSPACE);
        assertThat(read).hasSize(1);
        assertThat(read.get(0).episodeId()).isEqualTo(EPISODE);
        assertThat(read.get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(read).containsExactly(written);
    }

    @Test
    @DisplayName("the execution read back carries its OWN episode and its OWN workspace")
    void theExecutionReadBackCarriesItsOwnEpisodeAndWorkspace() {
        ActiveDiscovery.Execution written = new ActiveDiscovery.Execution(
                "exe-" + EPISODE, 13L, EPISODE, WORKSPACE,
                "env-readback", "exp-readback", "alpha=1,beta=0",
                ActiveDiscovery.Execution.EXECUTED, "obs-readback", Boolean.TRUE,
                "true", Boolean.TRUE, List.of("hyp-a"), "NONE",
                2, "aut-" + EPISODE, "sig-readback", "2026-12-07T00:00:00Z");
        store.recordProbeExecution(written);

        List<ActiveDiscovery.Execution> read = store.probeExecutions(WORKSPACE);
        assertThat(read).hasSize(1);
        assertThat(read.get(0).episodeId()).isEqualTo(EPISODE);
        assertThat(read.get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(read).containsExactly(written);
    }

    @Test
    @DisplayName("the revision read back carries its OWN episode and its OWN workspace")
    void theRevisionReadBackCarriesItsOwnEpisodeAndWorkspace() {
        ActiveDiscovery.Revision written = new ActiveDiscovery.Revision(
                "rev-" + EPISODE, 14L, EPISODE, WORKSPACE,
                "exe-" + EPISODE, "env-readback", "exp-readback", "alpha=1,beta=0",
                "case-readback", 1, "the settled statement of the readback",
                "APPLIED", "2026-12-07T00:00:00Z");
        store.recordProbeRevision(written);

        List<ActiveDiscovery.Revision> read = store.probeRevisions(WORKSPACE);
        assertThat(read).hasSize(1);
        assertThat(read.get(0).episodeId()).isEqualTo(EPISODE);
        assertThat(read.get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(read).containsExactly(written);
    }

    @Test
    @DisplayName("the four records of ONE episode agree on the episode, and each of them "
            + "reports the workspace it was written under")
    void theFourRecordsOfOneEpisodeAgreeOnTheEpisode() {
        store.recordProbeProposal(proposal("prp-" + EPISODE, 11L, EPISODE, WORKSPACE));
        store.recordProbeAuthorization(new ActiveDiscovery.Authorization(
                "aut-" + EPISODE, 12L, EPISODE, WORKSPACE,
                "env-readback", "exp-readback", "alpha=1,beta=0",
                7L, 7L, "act-readback", "PROBE", "issuer-readback", "capability-readback",
                "ACTIVE", List.of("PROBE"), ActiveDiscovery.ALLOWED,
                "the detail of the readback", "2026-12-07T00:00:00Z"));
        store.recordProbeExecution(new ActiveDiscovery.Execution(
                "exe-" + EPISODE, 13L, EPISODE, WORKSPACE,
                "env-readback", "exp-readback", "alpha=1,beta=0",
                ActiveDiscovery.Execution.EXECUTED, "obs-readback", Boolean.TRUE,
                "true", Boolean.TRUE, List.of("hyp-a"), "NONE",
                2, "aut-" + EPISODE, "sig-readback", "2026-12-07T00:00:00Z"));
        store.recordProbeRevision(new ActiveDiscovery.Revision(
                "rev-" + EPISODE, 14L, EPISODE, WORKSPACE,
                "exe-" + EPISODE, "env-readback", "exp-readback", "alpha=1,beta=0",
                "case-readback", 1, "the settled statement of the readback",
                "APPLIED", "2026-12-07T00:00:00Z"));

        assertThat(store.probeProposals(WORKSPACE).get(0).episodeId()).isEqualTo(EPISODE);
        assertThat(store.probeAuthorizations(WORKSPACE).get(0).episodeId()).isEqualTo(EPISODE);
        assertThat(store.probeExecutions(WORKSPACE).get(0).episodeId()).isEqualTo(EPISODE);
        assertThat(store.probeRevisions(WORKSPACE).get(0).episodeId()).isEqualTo(EPISODE);

        assertThat(store.probeProposals(WORKSPACE).get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(store.probeAuthorizations(WORKSPACE).get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(store.probeExecutions(WORKSPACE).get(0).workspaceId()).isEqualTo(WORKSPACE);
        assertThat(store.probeRevisions(WORKSPACE).get(0).workspaceId()).isEqualTo(WORKSPACE);
    }
}
