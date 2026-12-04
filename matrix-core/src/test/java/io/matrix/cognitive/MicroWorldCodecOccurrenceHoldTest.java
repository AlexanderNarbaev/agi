package io.matrix.cognitive;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.Evidence;
import io.matrix.knowledge.EvidenceRelation;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.Source;
import io.matrix.knowledge.SourceKind;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01-EA.1 — the applicability review of the RESTORE path: a canonical case that aggregates
 * MIXED acts of observing must not lose the occurrence-specific holds.
 *
 * <p><b>The defect this pins.</b> {@code applyOccurrenceStandings} asked one question of a
 * canonical case — does any act of observing it carry a STANDING? — and when the answer was no
 * it emitted the single legacy case-wide observation. The acts of observing carry a second kind
 * of information the case-wide projection cannot express: the decision the SESSION took about
 * THAT act. A case observed twice, once applied and once held as an unresolved conflict, was
 * therefore restored as one applied observation, and the hold the live session deliberately kept
 * out of its model was applied by the next session.</p>
 *
 * <p><b>What must not be lost.</b> A case about whose acts NOTHING is known — no standing, and
 * every act carrying the same disposition — is restored exactly as the legacy path restored it:
 * one observation, with the case-wide disposition, untouched.</p>
 */
class MicroWorldCodecOccurrenceHoldTest {

    private static final String INSTANT = "2026-12-05T00:00:00Z";
    private static final String WORKSPACE = "microworld";

    @TempDir
    Path directory;

    private static final WorldInput INPUT =
            new WorldInput(Map.of("power", true, "switch", true));

    @Test
    @DisplayName("a canonical case aggregating MIXED dispositions keeps the occurrence-specific hold, "
            + "even when no occurrence carries a standing")
    void aMixedCaseKeepsTheOccurrenceSpecificHold() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("mixed.sqlite"))) {
            String caseId = MicroWorldCodec.caseIdFor(INPUT, true);
            occurrence(store, "evd-1", caseId, ObservationDisposition.ELIGIBLE);
            occurrence(store, "evd-2", caseId, ObservationDisposition.UNRESOLVED);

            List<Observation> legacy = MicroWorldCodec.readCases(store, WORKSPACE, null);
            assertThat(legacy).hasSize(1);

            List<Observation> restored =
                    MicroWorldCodec.applyOccurrenceStandings(store, WORKSPACE, legacy);

            assertThat(restored).hasSize(2);
            assertThat(restored).extracting(Observation::disposition)
                    .containsExactlyInAnyOrder(ObservationDisposition.ELIGIBLE,
                            ObservationDisposition.UNRESOLVED);
            assertThat(restored).filteredOn(observation ->
                    observation.disposition().isHeld()).hasSize(1);
        }
    }

    @Test
    @DisplayName("a case about whose acts NOTHING is known is restored exactly as the legacy path "
            + "restored it")
    void aCaseWithoutOccurrenceSpecificInformationIsUnchanged() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("plain.sqlite"))) {
            String caseId = MicroWorldCodec.caseIdFor(INPUT, true);
            occurrence(store, "evd-1", caseId, ObservationDisposition.ELIGIBLE);
            occurrence(store, "evd-2", caseId, ObservationDisposition.ELIGIBLE);

            List<Observation> legacy = MicroWorldCodec.readCases(store, WORKSPACE, null);
            List<Observation> restored =
                    MicroWorldCodec.applyOccurrenceStandings(store, WORKSPACE, legacy);

            assertThat(restored).hasSize(1);
            assertThat(restored.get(0).disposition()).isEqualTo(legacy.get(0).disposition());
        }
    }

    @Test
    @DisplayName("a case with NO occurrences at all is restored exactly as the legacy path restored it")
    void aCaseWithoutOccurrencesIsUnchanged() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("empty.sqlite"))) {
            Observation legacy = new Observation("obs-x", INPUT, true, false, INSTANT,
                    ObservationDisposition.ELIGIBLE);

            List<Observation> restored = MicroWorldCodec.applyOccurrenceStandings(store, WORKSPACE,
                    List.of(legacy));

            assertThat(restored).containsExactly(legacy);
        }
    }

    /** Records one act of observing the canonical case, with the disposition the session gave it. */
    private void occurrence(KnowledgeStore store, String evidenceId, String caseId,
            ObservationDisposition disposition) {
        Source source = new Source("src-" + evidenceId, WORKSPACE, SourceKind.OBSERVATION,
                "an example", "power=1,switch=1", 40, 60, "the lamp was on", INSTANT, "hash", null,
                null, null);
        Evidence evidence = new Evidence(evidenceId, WORKSPACE, "clm-1", source.id(),
                EvidenceRelation.EXEMPLIFIES, "the lamp was on", 50, INSTANT);
        Case observed = new Case(caseId, WORKSPACE, "cpt-1", "the lamp was on", "power=1,switch=1",
                "the lamp was on", source.id(), Case.Origin.OBSERVED, INSTANT);
        ObservationOccurrence recorded = store.recordObservationOccurrence(WORKSPACE, source,
                evidence, observed, disposition, "the session decided", "ep-" + evidenceId, "sig-1",
                INSTANT, ObservationDisposition.ELIGIBLE, null);
        assertThat(recorded.caseId()).isEqualTo(caseId);
    }
}
