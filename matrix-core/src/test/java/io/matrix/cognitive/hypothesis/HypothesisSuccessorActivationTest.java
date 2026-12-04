package io.matrix.cognitive.hypothesis;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.standing.ModelRevisionBinding;
import io.matrix.knowledge.standing.ModelRevisionLineage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the promotion, and everything it refuses.
 *
 * <p>The promotion is the step that could quietly turn a justified recognition of ignorance into an
 * unjustified claim, so these tests hold the refusals: no supported candidate, no predecessor, a
 * predecessor that is no longer in force, an exact replay, and a promoted set the durable record
 * does not reproduce. The happy path is checked for the three things a reader depends on — the
 * model id and epoch do not change, the parent link is written, and the earlier revision stays
 * applicable to the successor through the lineage.</p>
 */
class HypothesisSuccessorActivationTest {

    private static final String WORKSPACE = io.matrix.cognitive.CognitiveKernel.WORKSPACE_ID;
    private static final String MODEL = "hf-model.test";
    private static final String INSTANT = "2026-12-05T00:00:00Z";
    private static final String PREDECESSOR_FAMILY = "hf-fam-exc-v1";
    private static final String SUCCESSOR_FAMILY = "hf-fam-exc-v1+generated-1";

    @TempDir
    Path directory;

    @Test
    @DisplayName("with no supported candidate the promotion abstains and writes nothing")
    void withNoSupportedCandidateItAbstains() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            WorldModelRevision predecessor = recordPredecessor(store);

            HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation
                    .activate(store, knowledge, WORKSPACE, MODEL, predecessor, SUCCESSOR_FAMILY,
                            "v1", spaceOf("g-10101000", "g-00101000"), List.of(), Set.of(),
                            "assumptions", "scope", "provenance", "ep-1", INSTANT);

            assertThat(decision.activated()).isFalse();
            assertThat(decision.code())
                    .isEqualTo(HypothesisSuccessorActivation.CODE_ABSTAINED);
            assertThat(store.activeWorldModelRevision(WORKSPACE, MODEL).version())
                    .isEqualTo(predecessor.version());
            assertThat(store.worldAdaptationEvents(WORKSPACE, MODEL))
                    .noneMatch(event -> HypothesisSuccessorActivation.KIND_PROMOTION
                            .equals(event.kind()));
        }
    }

    @Test
    @DisplayName("without a predecessor, and with a predecessor that is no longer in force, the "
            + "promotion refuses")
    void withoutAValidPredecessorItRefuses() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            List<RuleHypothesis> promoted = spaceOf("g-10101000").candidates();

            HypothesisSuccessorActivation.Decision none = HypothesisSuccessorActivation.activate(
                    store, knowledge, WORKSPACE, MODEL, null, SUCCESSOR_FAMILY, "v1",
                    spaceOf("g-10101000"), promoted, Set.of(), "a", "s", "p", "ep-1", INSTANT);
            assertThat(none.code()).isEqualTo(HypothesisSuccessorActivation.CODE_NO_PREDECESSOR);

            WorldModelRevision predecessor = recordPredecessor(store);
            WorldModelRevision stale = new WorldModelRevision(MODEL, "v0", WORKSPACE, "ep-0", 1L,
                    predecessor.environmentId(), predecessor.epoch(), PREDECESSOR_FAMILY, "v1",
                    null, List.of(), 0, 0, null, null, null,
                    WorldModelRevision.DISPOSITION_INITIAL, "an older version", "a", "s",
                    WorldModelRevision.STATE_INSUFFICIENT_NO_SURVIVOR, INSTANT);
            HypothesisSuccessorActivation.Decision refused = HypothesisSuccessorActivation.activate(
                    store, knowledge, WORKSPACE, MODEL, stale, SUCCESSOR_FAMILY, "v1",
                    spaceOf("g-10101000"), promoted, Set.of(), "a", "s", "p", "ep-1", INSTANT);

            assertThat(refused.activated()).isFalse();
            assertThat(refused.code())
                    .isEqualTo(HypothesisSuccessorActivation.CODE_STALE_PREDECESSOR);
        }
    }

    @Test
    @DisplayName("a promoted set the durable record does not reproduce is refused: a promotion may "
            + "not widen the model")
    void aPromotionTheRecordDoesNotReproduceIsRefused() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            WorldModelRevision predecessor = recordPredecessor(store);
            HypothesisSpace space = spaceOf("g-10101000", "g-00101000");

            HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation
                    .activate(store, knowledge, WORKSPACE, MODEL, predecessor, SUCCESSOR_FAMILY,
                            "v1", space, List.of(space.candidates().get(0)), Set.of(), "a", "s",
                            "p", "ep-1", INSTANT);

            assertThat(decision.activated()).isFalse();
            assertThat(decision.code())
                    .isEqualTo(HypothesisSuccessorActivation.CODE_REPLAY_MISMATCH);
            assertThat(decision.reason()).contains("neither wider nor narrower");
            assertThat(store.activeWorldModelRevision(WORKSPACE, MODEL).version())
                    .isEqualTo(predecessor.version());
        }
    }

    @Test
    @DisplayName("a supported promotion is activated atomically, keeps the model id and the epoch, "
            + "links its parent, and an exact replay writes nothing")
    void aSupportedPromotionIsActivatedAndReplayedExactly() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            WorldModelRevision predecessor = recordPredecessor(store);
            HypothesisSpace space = spaceOf("g-10101000", "g-00101000");

            HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation
                    .activate(store, knowledge, WORKSPACE, MODEL, predecessor, SUCCESSOR_FAMILY,
                            "v1", space, space.candidates(), Set.of(), "the assumptions",
                            "the scope", "the construction record", "ep-2", INSTANT);

            assertThat(decision.activated()).isTrue();
            assertThat(decision.code()).isEqualTo(HypothesisSuccessorActivation.CODE_ACTIVATED);
            WorldModelRevision successor = store.activeWorldModelRevision(WORKSPACE, MODEL);
            assertThat(successor.version()).isEqualTo(decision.revision().version());
            assertThat(successor.id()).isEqualTo(MODEL);
            assertThat(successor.epoch()).isEqualTo(predecessor.epoch());
            assertThat(successor.environmentId()).isEqualTo(predecessor.environmentId());
            assertThat(successor.parentVersion()).isEqualTo(predecessor.version());
            assertThat(successor.familyId()).isEqualTo(SUCCESSOR_FAMILY);
            assertThat(successor.survivingHypothesisIds())
                    .containsExactlyInAnyOrder("g-10101000", "g-00101000");
            assertThat(successor.disposition())
                    .isEqualTo(HypothesisSuccessorActivation.DISPOSITION);
            // Two candidates that a permitted probe can still narrow are ACTIVE; the state is
            // computed from the surviving candidates and the reserved assignments, never assumed.
            assertThat(successor.state()).isEqualTo(WorldModelRevision.STATE_ACTIVE);
            assertThat(store.worldAdaptationEvents(WORKSPACE, MODEL))
                    .extracting(io.matrix.cognitive.WorldAdaptationEvent::kind)
                    .contains(HypothesisSuccessorActivation.KIND_CONSTRUCTION,
                            HypothesisSuccessorActivation.KIND_PROMOTION);

            // Re-promoting the SUCCESSOR under the same family id is refused: one predecessor is
            // promoted to one successor family once.
            HypothesisSuccessorActivation.Decision again = HypothesisSuccessorActivation.activate(
                    store, knowledge, WORKSPACE, MODEL, successor, SUCCESSOR_FAMILY, "v1", space,
                    space.candidates(), Set.of(), "the assumptions", "the scope",
                    "the construction record", "ep-3", INSTANT);
            assertThat(again.activated()).isFalse();
            assertThat(again.code())
                    .isEqualTo(HypothesisSuccessorActivation.CODE_ALREADY_PROMOTED);
        }
    }

    @Test
    @DisplayName("the earlier measurements stay applicable to the successor: the lineage is a "
            + "chain of replacements within one model")
    void theEarlierRevisionsStayApplicableToTheSuccessor() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            WorldModelRevision predecessor = recordPredecessor(store);
            HypothesisSpace space = spaceOf("g-10101000");

            HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                    store, knowledge, WORKSPACE, MODEL, predecessor, SUCCESSOR_FAMILY, "v1", space,
                    space.candidates(), Set.of(), "a", "s", "p", "ep-2", INSTANT);

            assertThat(decision.activated()).isTrue();
            List<ModelRevisionBinding> bindings = new ArrayList<>();
            bindings.add(new ModelRevisionBinding(predecessor.id(), predecessor.version(),
                    predecessor.parentVersion(), predecessor.epoch(),
                    predecessor.environmentId()));
            bindings.add(new ModelRevisionBinding(decision.revision().id(),
                    decision.revision().version(), decision.revision().parentVersion(),
                    decision.revision().epoch(), decision.revision().environmentId()));

            Set<String> applicable = ModelRevisionLineage.applicableTo(
                    predecessor.id() + "@" + predecessor.version(), bindings);
            assertThat(applicable).contains(predecessor.id() + "@" + predecessor.version(),
                    decision.revision().id() + "@" + decision.revision().version());
        }
    }

    @Test
    @DisplayName("a GENUINE exact replay — the same predecessor, the same arguments — writes "
            + "nothing, because the version it names is no longer in force")
    void aGenuineExactReplayWritesNothing() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            WorldModelRevision predecessor = recordPredecessor(store);
            HypothesisSpace space = spaceOf("g-10101000");

            assertThat(HypothesisSuccessorActivation.activate(store, knowledge, WORKSPACE, MODEL,
                    predecessor, SUCCESSOR_FAMILY, "v1", space, space.candidates(), Set.of(), "a",
                    "s", "p", "ep-2", INSTANT).activated()).isTrue();
            int versionsAfterFirst = store.worldModelRevisions(WORKSPACE, MODEL).size();

            HypothesisSuccessorActivation.Decision replay = HypothesisSuccessorActivation.activate(
                    store, knowledge, WORKSPACE, MODEL, predecessor, SUCCESSOR_FAMILY, "v1", space,
                    space.candidates(), Set.of(), "a", "s", "p", "ep-2", INSTANT);

            assertThat(replay.activated()).isFalse();
            assertThat(replay.code())
                    .isEqualTo(HypothesisSuccessorActivation.CODE_STALE_PREDECESSOR);
            assertThat(store.worldModelRevisions(WORKSPACE, MODEL)).hasSize(versionsAfterFirst);
        }
    }

    @Test
    @DisplayName("when no permitted probe can narrow the surviving candidates the successor is "
            + "INSUFFICIENT, not ACTIVE")
    void anUnnarrowableSuccessorIsInsufficient() {
        try (CognitiveStore store = new CognitiveStore(database());
             KnowledgeStore knowledge = new KnowledgeStore(database())) {
            WorldModelRevision predecessor = recordPredecessor(store);
            HypothesisSpace space = spaceOf("g-10101000", "g-00101000");
            Set<String> everyAssignment = Set.copyOf(space.allAssignments().stream()
                    .map(io.matrix.cognitive.microworld.WorldInput::key).toList());

            HypothesisSuccessorActivation.Decision decision = HypothesisSuccessorActivation.activate(
                    store, knowledge, WORKSPACE, MODEL, predecessor, SUCCESSOR_FAMILY, "v1", space,
                    space.candidates(), everyAssignment, "a", "s", "p", "ep-2", INSTANT);

            assertThat(decision.activated()).isTrue();
            assertThat(decision.revision().state())
                    .isEqualTo(WorldModelRevision.STATE_INSUFFICIENT_EXHAUSTED);
        }
    }

    private Path database() {
        return directory.resolve("cognitive.sqlite");
    }

    /** A version in force that a promotion may replace. */
    private WorldModelRevision recordPredecessor(CognitiveStore store) {
        WorldModelRevision predecessor = new WorldModelRevision(MODEL, "v1", WORKSPACE, "ep-1", 1L,
                "hf-w1", "e1", PREDECESSOR_FAMILY, "v1", null, List.of(), 0, 0, null, null, null,
                WorldModelRevision.DISPOSITION_INITIAL, "the initial model of the family",
                "the assumptions", "the scope", WorldModelRevision.STATE_INSUFFICIENT_NO_SURVIVOR,
                INSTANT);
        store.recordWorldModelRevision(predecessor);
        return predecessor;
    }

    /** A space over the three-variable domain holding the named candidates. */
    private static HypothesisSpace spaceOf(String... ids) {
        List<String> keys = new DeclaredGrammar(List.of("alpha", "beta", "gamma"), "beacon", 2, 3,
                "g-").canonicalKeys();
        List<RuleHypothesis> candidates = new ArrayList<>();
        for (String id : ids) {
            String bits = id.substring(id.indexOf('-') + 1);
            Map<String, Boolean> table = new LinkedHashMap<>();
            for (int index = 0; index < keys.size(); index++) {
                table.put(keys.get(index), bits.charAt(index) == '1');
            }
            candidates.add(new RuleHypothesis(id, "beacon is true at " + id, table, 0, 0));
        }
        return new HypothesisSpace(List.of("alpha", "beta", "gamma"), candidates);
    }
}
