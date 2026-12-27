package io.matrix.crj.runner;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.crj.microworld.LampTruthOracle;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static io.matrix.crj.runner.Crj01EvaluationReview.*;
import static org.junit.jupiter.api.Assertions.*;

class Crj01EvaluationReviewTest {
    private final ObjectMapper json = new ObjectMapper();
    private final Map<Pin, String> pins = new EnumMap<>(Pin.class);
    private final Map<Role, Assignment> roles = new EnumMap<>(Role.class);

    Crj01EvaluationReviewTest() {
        for (Pin pin : Pin.values()) pins.put(pin, "a".repeat(64));
        for (Role role : Role.values()) {
            roles.put(role, new Assignment(role.name(), "fixture-model", role.name(),
                    "isolated fixture", Exposure.ASSIGNED_MATERIAL_ONLY, "self-report", "synthetic"));
        }
    }

    private byte[] plan(Mode mode, int threshold, int budgetB) throws Exception {
        return json.writeValueAsBytes(new Manifest(mode, "fixture", "b".repeat(40), "c".repeat(40),
                pins, roles, "controls", "fixture-builder", "1.0.0", "2026-11-22",
                Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe), List.of("A", "B", "C"),
                Map.of("A", ComputeBudget.millis(100), "B", ComputeBudget.millis(budgetB),
                        "C", ComputeBudget.millis(100)), 3, 5, pilotSeeds(), threshold,
                true, true, true, true));
    }

    private Receipt receipt(byte[] bytes, long first) throws Exception {
        return new Receipt(Crj01FreezeRecord.sha256(bytes), Role.FREEZING_REVIEWER.name(),
                2, first, "fixture", "b".repeat(40), "c".repeat(40), Map.copyOf(pins));
    }

    @Test
    void publicationIsNecessaryAndADigestCannotCreateIsolation() throws Exception {
        var check = Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe);
        byte[] original = plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100);
        assertEquals(Status.RECORD_CONSISTENT, inspect(original, receipt(original, 3), check).status());
        assertEquals(Status.DEV_ONLY, inspect(plan(Mode.DEV, 2, 100), null, check).status());
        assertEquals(Status.BLOCKED, inspect(original, null, check).status());
        assertEquals(Status.VOID, inspect(original, receipt(original, 2), check).status());
        assertEquals(Status.VOID, inspect(original, receipt(original, 3),
                new LampTruthOracle().crosscheck(Map.of())).status());
        roles.put(Role.CASE_AUTHOR, roles.get(Role.IMPLEMENTER));
        byte[] overlap = plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100);
        assertEquals("CHANGED_FREEZE", inspect(overlap, receipt(original, 3), check).reason());
        assertEquals("ROLE_OVERLAP_OR_EXPOSURE", inspect(overlap, receipt(overlap, 3), check).reason());
    }

    @Test
    void devTrafficCannotConsumeReservedSeedsOrChangeThePilot() throws Exception {
        assertEquals(18, pilotSeeds().size());
        var runner = new Crj01DomainBRunner(ComputeBudget.millis(100));
        assertThrows(IllegalArgumentException.class, () -> runner.run(Crj01DomainBRunner.DEV_EPISODES + 1));
        var plan = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(
                plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100));
        plan.withArray("episodeSeeds").set(0, com.fasterxml.jackson.databind.node.LongNode.valueOf(1001L));
        byte[] reused = json.writeValueAsBytes(plan);
        assertEquals(Status.VOID, inspect(reused, receipt(reused, 3),
                Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe)).status());
    }

    @Test
    void missingScorerUnequalBudgetAndRetunedThresholdRemainIneligible() throws Exception {
        var check = Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe);
        for (byte[] plan : List.of(plan(Mode.SINGLE_OWNER_AI_ASSISTED, 1, 100),
                plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 90))) {
            assertEquals(Status.VOID, inspect(plan, receipt(plan, 3), check).status());
        }
        pins.remove(Pin.SCORER);
        byte[] incomplete = plan(Mode.SINGLE_OWNER_AI_ASSISTED, 2, 100);
        assertEquals(Status.BLOCKED, inspect(incomplete, receipt(incomplete, 3), check).status());
    }
}
