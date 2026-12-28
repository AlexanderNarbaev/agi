package io.matrix.crj.hf;

import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.standing.OccurrenceWitness;
import io.matrix.knowledge.standing.WitnessReading;
import io.matrix.knowledge.standing.WitnessRequest;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * DEV timing control. The same physical state feeds both channels. Only the
 * primary channel may have a readout fault. Common-mode failure is outside
 * this model. Neither the phase nor the table is exposed to the learner.
 * Like CognitiveKernel's synchronous call, one probe and one measurement
 * form a pair. Requests have no occurrence token and cannot be pipelined.
 */
public final class HfRegimeInstrument implements HfFixture.Instrument {
    public enum Timing { ABSENT, STARTUP_SNAPSHOT, AFTER_TRANSITION, AT_PROBE }

    private final HfFixture.World world;
    private final String binding;
    private final List<WitnessReading> readings = new ArrayList<>();
    private final Timing timing;
    private final String flipped;
    private final HfIndependentWitness initial;
    private final HfIndependentWitness successor;
    private final List<Map.Entry<String, Boolean>> log = new ArrayList<>();
    private HfIndependentWitness active;
    private HfIndependentWitness pending;
    private String pendingKey;

    public HfRegimeInstrument(HfFixture.World spec, Timing timing, Optional<String> primaryFault) {
        this(spec, timing, primaryFault, spec.worldId());
    }

    /** The current kernel asks in its WorldStateMemory environment. Bind to that
     * explicit identity only for the isolated served-route fixture. */
    public static HfRegimeInstrument forServedStudy(HfFixture.World spec, Timing timing) {
        return new HfRegimeInstrument(spec, timing, Optional.empty(),
                io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID);
    }

    private HfRegimeInstrument(HfFixture.World spec, Timing timing, Optional<String> primaryFault,
                               String binding) {
        this.binding = Objects.requireNonNull(binding);
        this.world = Objects.requireNonNull(spec);
        this.timing = Objects.requireNonNull(timing);
        this.flipped = primaryFault.orElse("");
        Set<String> keys = Set.copyOf(spec.assignmentKeys());
        if (!keys.contains(spec.trigger()) || !keys.equals(spec.ruleFirst().keySet())
                || !keys.equals(spec.ruleSecond().keySet())
                || (primaryFault.isPresent() && !keys.contains(flipped))) {
            throw new IllegalArgumentException("inconsistent regime instrument");
        }
        this.initial = new HfIndependentWitness(spec.ruleFirst());
        this.successor = new HfIndependentWitness(spec.ruleSecond());
        this.active = initial;
    }

    public OccurrenceWitness witness() { return this::measure; }

    @Override
    public synchronized Observation probe(WorldInput input) {
        if (pending != null) throw new IllegalStateException("previous measurement outstanding");
        String key = input.key();
        Boolean value = (active == initial ? world.ruleFirst() : world.ruleSecond()).get(key);
        if (value == null) throw new IllegalArgumentException("unknown assignment");
        var atProbe = active;
        boolean reported = value ^ key.equals(flipped);
        if (key.equals(world.trigger())) active = successor;
        pending = switch (timing) {
            case ABSENT -> null;
            case STARTUP_SNAPSHOT -> initial;
            case AT_PROBE -> atProbe;
            case AFTER_TRANSITION -> active;
        };
        pendingKey = pending == null ? null : key;
        log.add(Map.entry(key, reported));
        return new Observation(HfFixture.OBSERVATION_ID_PREFIX + log.size(), input, reported,
                false, HfFixture.OBSERVED_AT);
    }

    private synchronized Optional<WitnessReading> measure(WitnessRequest request) {
        var instrument = pending;
        var key = pendingKey;
        pending = null;
        pendingKey = null;
        if (instrument == null || request == null || !environmentId().equals(request.environmentId())
                || !key.equals(request.assignmentKey())) return Optional.empty();
        Optional<WitnessReading> result = instrument.measure(request);
        result.ifPresent(readings::add);
        return result;
    }

    public synchronized List<WitnessReading> measurements() { return List.copyOf(readings); }

    @Override public Set<String> variables() { return new LinkedHashSet<>(world.variables()); }
    @Override public String outcomeVariable() { return world.outcomeVariable(); }
    @Override public String environmentId() { return binding; }
    @Override public synchronized int probeCount() { return log.size(); }
    @Override public synchronized List<Map.Entry<String, Boolean>> probeLog() { return List.copyOf(log); }
}
