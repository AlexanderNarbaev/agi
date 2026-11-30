package io.matrix.crj.dwa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the reader of the FROZEN evaluation instrument.
 *
 * <p>The instrument was authored by an independent author who did not read the mechanism and
 * did not read the learner's model, and it was frozen — with its SHA-256 in the evidence
 * manifest — before the experiment ran. This class reads it: the reserved instances, the
 * scoring protocol, the measured sensitivity of each reserved instance, and the gold.</p>
 *
 * <p>The instrument is DEV evidence. It is not a sealed evaluation, it is not a benchmark, and
 * the sensitivity block is a MEASUREMENT of the instrument's power rather than a choice: the
 * reserved instances are picked by a blind structural rule, and whether they can tell the two
 * regimes apart is a fact about the world that the instrument reports rather than arranges.</p>
 */
public final class DwaEvaluationInstrument {

    /** The classpath location of the frozen instrument. */
    public static final String RESOURCE = "/crj01-dwa/dwa-evaluation-instrument-v1.json";

    /**
     * What the instrument measured about one reserved instance.
     *
     * @param assignmentKey the instance
     * @param regimesDiffer whether the two regimes disagree there
     * @param valueInitial the truth before the change
     * @param valueAfterChange the truth after the change
     */
    public record Sensitivity(String assignmentKey, boolean regimesDiffer, boolean valueInitial,
                               boolean valueAfterChange) {
    }

    /**
     * One world's part of the instrument.
     *
     * @param worldId the world
     * @param reservedInstances the instances that are never probed
     * @param primaryInstance the instance the headline score is about
     * @param learningInstances the instances the journey asks about
     * @param sensitivity the measured sensitivity of each reserved instance
     * @param gold the truth of each regime
     */
    public record World(String worldId, List<String> reservedInstances, String primaryInstance,
                        List<String> learningInstances, List<Sensitivity> sensitivity,
                        Map<String, Map<String, Boolean>> gold) {
    }

    private final String instrumentId;
    private final String instrumentVersion;
    private final String authorId;
    private final String authorKind;
    private final String authoredAt;
    private final String roleStatement;
    private final List<String> sourcesRead;
    private final List<String> forbiddenSources;
    private final String reservedInstanceRule;
    private final String primaryInstance;
    private final String secondaryInstance;
    private final String scoring;
    private final String oracleAccessOrder;
    private final String noSuperiority;
    private final Map<String, World> worlds;

    private DwaEvaluationInstrument(JsonNode root) {
        this.instrumentId = DwaWorldSpec.text(root, "instrument_id");
        this.instrumentVersion = DwaWorldSpec.text(root, "instrument_version");
        this.authorId = DwaWorldSpec.text(root, "author_id");
        this.authorKind = DwaWorldSpec.text(root, "author_kind");
        this.authoredAt = DwaWorldSpec.text(root, "authored_at");
        this.roleStatement = DwaWorldSpec.text(root, "role_statement");
        this.sourcesRead = DwaWorldSpec.strings(root.get("sources_read"));
        this.forbiddenSources = DwaWorldSpec.strings(root.get("forbidden_sources"));
        JsonNode protocol = root.get("protocol");
        this.reservedInstanceRule = DwaWorldSpec.text(protocol, "reserved_instance_rule");
        this.primaryInstance = DwaWorldSpec.text(protocol, "primary_instance");
        this.secondaryInstance = DwaWorldSpec.text(protocol, "secondary_instance");
        this.scoring = DwaWorldSpec.text(protocol, "scoring");
        this.oracleAccessOrder = DwaWorldSpec.text(protocol, "oracle_access_order");
        this.noSuperiority = DwaWorldSpec.text(protocol, "no_superiority");
        Map<String, World> byWorld = new LinkedHashMap<>();
        for (JsonNode world : root.get("worlds")) {
            String worldId = DwaWorldSpec.text(world, "world_id");
            List<Sensitivity> sensitivity = new ArrayList<>();
            JsonNode block = world.get("sensitivity");
            block.fieldNames().forEachRemaining(key -> {
                JsonNode entry = block.get(key);
                sensitivity.add(new Sensitivity(key, entry.get("regimes_differ").asBoolean(),
                        entry.get("value_initial").asBoolean(),
                        entry.get("value_after_change").asBoolean()));
            });
            Map<String, Map<String, Boolean>> gold = new LinkedHashMap<>();
            JsonNode goldNode = world.get("gold");
            goldNode.fieldNames().forEachRemaining(regime -> {
                Map<String, Boolean> table = new LinkedHashMap<>();
                JsonNode entries = goldNode.get(regime);
                entries.fieldNames().forEachRemaining(
                        key -> table.put(key, entries.get(key).asBoolean()));
                gold.put(regime, Map.copyOf(table));
            });
            byWorld.put(worldId, new World(worldId,
                    DwaWorldSpec.strings(world.get("reserved_instances")),
                    DwaWorldSpec.text(world, "primary_reserved_instance"),
                    DwaWorldSpec.strings(world.get("learning_instances")),
                    List.copyOf(sensitivity), Map.copyOf(gold)));
        }
        this.worlds = Map.copyOf(byWorld);
    }

    /**
     * Loads the frozen instrument from the classpath.
     *
     * @return the instrument
     */
    public static DwaEvaluationInstrument load() {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream stream = DwaEvaluationInstrument.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("the frozen instrument " + RESOURCE
                        + " is not on the classpath");
            }
            return new DwaEvaluationInstrument(mapper.readTree(stream));
        } catch (IOException e) {
            throw new IllegalStateException("failed to read the frozen instrument", e);
        }
    }

    /** The instrument's identity. */
    public String instrumentId() {
        return instrumentId;
    }

    /** The instrument's version. */
    public String instrumentVersion() {
        return instrumentVersion;
    }

    /** The identity of the author that wrote the instrument. */
    public String authorId() {
        return authorId;
    }

    /** What kind of author it was. */
    public String authorKind() {
        return authorKind;
    }

    /** When it was authored. */
    public String authoredAt() {
        return authoredAt;
    }

    /** What the author was given, in its own words. */
    public String roleStatement() {
        return roleStatement;
    }

    /** The files the author says it read. */
    public List<String> sourcesRead() {
        return sourcesRead;
    }

    /** The files the author was forbidden to read. */
    public List<String> forbiddenSources() {
        return forbiddenSources;
    }

    /** The rule by which the instances are reserved. */
    public String reservedInstanceRule() {
        return reservedInstanceRule;
    }

    /** The instance the headline score is about. */
    public String primaryInstance() {
        return primaryInstance;
    }

    /** The secondary instance. */
    public String secondaryInstance() {
        return secondaryInstance;
    }

    /** The scoring protocol, in the author's words. */
    public String scoring() {
        return scoring;
    }

    /** The order in which the oracle may be consulted, in the author's words. */
    public String oracleAccessOrder() {
        return oracleAccessOrder;
    }

    /** The instrument's own statement about what it does not claim. */
    public String noSuperiority() {
        return noSuperiority;
    }

    /** The instrument's worlds. */
    public Map<String, World> worlds() {
        return worlds;
    }

    /**
     * One world's part of the instrument.
     *
     * @param worldId the world
     * @return the world's part
     */
    public World world(String worldId) {
        World world = worlds.get(worldId);
        if (world == null) {
            throw new IllegalArgumentException("the frozen instrument covers no world "
                    + worldId);
        }
        return world;
    }
}
