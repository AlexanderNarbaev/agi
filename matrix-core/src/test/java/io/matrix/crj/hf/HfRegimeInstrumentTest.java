package io.matrix.crj.hf;

import io.matrix.knowledge.standing.WitnessRequest;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Optional;

import static io.matrix.crj.hf.HfRegimeInstrument.Timing;
import static org.junit.jupiter.api.Assertions.*;

class HfRegimeInstrumentTest {
    private static WitnessRequest request(HfRegimeInstrument sensor, String key) {
        return new WitnessRequest(key, sensor.environmentId(), "epoch", "test-case");
    }

    @Test
    void timingIsObservableEvenWhenTheFrozenTriggerItselfIsInvariant() {
        var world = HfFixture.world();
        String key = world.trigger();
        // A local counterfactual distinguishes the timing conventions at the boundary.
        var after = new LinkedHashMap<>(world.ruleSecond());
        boolean before = world.ruleFirst().get(key);
        after.put(key, !before);
        var control = new HfFixture.World("synthetic-transition", world.authorId(), world.authorKind(),
                world.variables(), world.outcomeVariable(), world.ruleFirst(), after, key, world.assignmentKeys());
        for (Timing timing : Timing.values()) {
            var sensor = new HfRegimeInstrument(control, timing, Optional.empty());
            var witness = sensor.witness();
            var req = request(sensor, key);
            for (int i = 0; i < 2; i++) {
                assertEquals(i == 0 ? before : !before, sensor.probe(HfFixture.assignmentOf(key)).lamp());
                var read = witness.measure(req);
                if (timing == Timing.ABSENT) assertTrue(read.isEmpty());
                else {
                    boolean old = timing == Timing.STARTUP_SNAPSHOT || (timing == Timing.AT_PROBE && i == 0);
                    assertEquals(Boolean.toString(old ? before : !before), read.orElseThrow().measuredValue());
                }
                assertTrue(witness.measure(req).isEmpty());
            }
            assertEquals(2, sensor.probeCount());
        }
    }

    @Test
    void thePrimaryFaultCannotFillTheWitnessAndAMismatchConsumesTheSlot() {
        var world = HfFixture.world();
        String key = world.assignmentKeys().get(1);
        var sensor = new HfRegimeInstrument(world, Timing.AT_PROBE, Optional.of(key));
        var witness = sensor.witness();
        var observation = sensor.probe(HfFixture.assignmentOf(key));
        assertThrows(IllegalStateException.class, () -> sensor.probe(HfFixture.assignmentOf(key)));
        assertEquals(Boolean.toString(!observation.lamp()),
                witness.measure(request(sensor, key)).orElseThrow().measuredValue());
        sensor.probe(HfFixture.assignmentOf(world.trigger()));
        assertTrue(witness.measure(request(sensor, key)).isEmpty());
        assertTrue(witness.measure(request(sensor, world.trigger())).isEmpty());
        sensor.probe(HfFixture.assignmentOf(key));
        assertEquals(world.ruleSecond().get(key).toString(),
                witness.measure(request(sensor, key)).orElseThrow().measuredValue());
        sensor.probe(HfFixture.assignmentOf(key));
        assertTrue(witness.measure(new WitnessRequest(key, "other-world", "epoch", "")).isEmpty());
    }
}
