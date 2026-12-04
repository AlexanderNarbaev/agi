package io.matrix.cognitive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01-EA.1 — the ledger's words are the reader's only proof of what a verdict rests on.
 *
 * <p>The adaptation mechanism used to record a family verdict under words of its own: "the
 * verified evidence of the epoch excludes EVERY candidate of the family". That claim is only
 * true when the evidence behind it STANDS, and a verdict produced by the system's own
 * observations alone is a hypothesis about the world. The door that recorded a verdict
 * without a reason is gone, and this test holds the door shut.</p>
 */
class FamilyVerdictEvidenceTest {

    /** The instant every record in this test carries. */
    private static final String INSTANT = "2026-12-03T00:00:00Z";

    /** The workspace the records live in. */
    private static final String WORKSPACE = CognitiveKernel.WORKSPACE_ID;

    @TempDir
    Path directory;

    @Test
    @DisplayName("a family verdict without a reason is REFUSED: the ledger's words are the "
            + "reader's only proof of what the evidence was")
    void aFamilyVerdictWithoutAReasonIsRefused() {
        try (CognitiveStore store = new CognitiveStore(directory.resolve("cognitive.sqlite"))) {
            WorldAdaptationMechanism mechanism = mechanism(store);

            assertThatThrownBy(() -> mechanism.recordFamilyMisspecification("alpha=0,beta=0,gamma=0",
                    1L, "v1", INSTANT, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must carry the reason it rests on");
            assertThatThrownBy(() -> mechanism.recordFamilyMisspecification("alpha=0,beta=0,gamma=0",
                    1L, "v1", INSTANT, "  "))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("a family verdict that names its evidence is recorded with exactly that reason")
    void aFamilyVerdictThatNamesItsEvidenceIsRecorded() {
        try (CognitiveStore store = new CognitiveStore(directory.resolve("cognitive.sqlite"))) {
            WorldAdaptationMechanism mechanism = mechanism(store);
            String reason = "every candidate of the family is contradicted by an occurrence that "
                    + "an independent channel confirmed";

            WorldAdaptationEvent event = mechanism.recordFamilyMisspecification(
                    "alpha=0,beta=0,gamma=0", 1L, "v1", INSTANT, reason);

            assertThat(event.kind()).isEqualTo(WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION);
            assertThat(event.reason()).isEqualTo(reason);
        }
    }

    /** A mechanism over a store, with the plain micro-world and an unrestricted space. */
    private WorldAdaptationMechanism mechanism(CognitiveStore store) {
        MicroWorldEnvironment environment = new LampEnvironment();
        HypothesisSpace space = HypothesisSpace.unbiased();
        WorldAdaptationPolicy policy = new WorldAdaptationPolicy("model-1", "family-1", "v1", space,
                "the family is the learner's prior", "the domain of the micro-world", Set.of(),
                false, WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION);
        return new WorldAdaptationMechanism(store, WORKSPACE, policy, environment,
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID);
    }
}
