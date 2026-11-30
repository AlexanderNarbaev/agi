package io.matrix.crj.hf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.RuleHypothesis;
import io.matrix.cognitive.microworld.WorldInput;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION — the reader of the FROZEN instrument and the world it
 * realises.
 *
 * <p><b>What this is.</b> The world specification and the family catalogue were frozen, with
 * their SHA-256 in the evidence manifest, BEFORE the mechanism existed, and the P0 gate was run
 * against those bytes by an independent checker ({@code scripts/hf-p0-check.py}) that reads no
 * implementation. This class turns the frozen bytes into the values the experiment uses.</p>
 *
 * <p><b>What it is not.</b> It is not an instrument of the experiment: it says what the world
 * DOES, not what the learner believes and not how anything is scored. The truth lives here and
 * in the frozen JSON; the learner's model never sees either.</p>
 *
 * <p><b>The fault is a property of the WORLD, not of the learner.</b> The instrument can lie
 * at exactly one assignment, and it lies there CONSISTENTLY — every probe of that assignment
 * gets the same wrong answer. A learner cannot tell that from a stable world by asking again,
 * and that is the whole point of the correlated-fault arm.</p>
 */
public final class HfFixture {

    /** The classpath location of the frozen world. */
    public static final String RESOURCE_WORLD = "/crj01-hf/hf-world-w1.json";

    /** The classpath location of the frozen family catalogue. */
    public static final String RESOURCE_FAMILIES = "/crj01-hf/hf-families-v1.json";

    /** The instant a probe reports. There is no clock in any decision path. */
    public static final String OBSERVED_AT = "1970-01-01T00:00:00Z";

    /** The prefix of the identifier of an ordinary observation. */
    public static final String OBSERVATION_ID_PREFIX = "obs-";

    private HfFixture() {
    }

    /**
     * The record of what a world was asked and what it answered.
     *
     * <p>The log keeps duplicates on purpose: a question asked twice is two probes and one
     * piece of evidence, and a reader who cannot see the repetition cannot tell a
     * corroboration from an echo.</p>
     */
    public interface ProbeLog {

        /** The questions the world was asked and the answers it gave, IN ORDER. */
        List<Map.Entry<String, Boolean>> probeLog();

        /** How many times the world was asked. */
        int probeCount();
    }

    /**
     * The INSTRUMENT: the world as the served route sees it.
     *
     * <p>It is a {@link MicroWorldEnvironment} and it keeps its probe log; nothing else is
     * visible across the production boundary — no latent rule, no channel flag, no answer
     * key.</p>
     */
    public interface Instrument extends MicroWorldEnvironment, ProbeLog {
    }

    /**
     * The frozen world.
     *
     * @param worldId        the world's identity
     * @param authorId       the author that wrote it
     * @param authorKind     what kind of author it was
     * @param variables      the world's input variables
     * @param outcomeVariable the name of the outcome variable
     * @param ruleFirst      the truth table the world obeys
     * @param ruleSecond     the truth table the world obeys after the change
     * @param trigger        the assignment at which the world changes
     * @param assignmentKeys the canonical keys, in canonical order
     */
    public record World(String worldId, String authorId, String authorKind,
                         List<String> variables, String outcomeVariable,
                         Map<String, Boolean> ruleFirst, Map<String, Boolean> ruleSecond,
                         String trigger, List<String> assignmentKeys) {

        /** The corners the world's rule is TRUE at, in canonical order. */
        public List<String> trueCorners(Map<String, Boolean> table) {
            List<String> out = new ArrayList<>();
            for (String key : assignmentKeys) {
                if (Boolean.TRUE.equals(table.get(key))) {
                    out.add(key);
                }
            }
            return List.copyOf(out);
        }
    }

    /**
     * The frozen world, read from the classpath.
     *
     * @return the world
     */
    public static World world() {
        JsonNode root = read(RESOURCE_WORLD);
        List<String> variables = strings(root.get("variables"));
        return new World(text(root, "world_id"), text(root, "author_id"), text(root, "author_kind"),
                variables, text(root, "outcome_variable"),
                table(root.get("rule_first").get("truth_table")),
                table(root.get("rule_second").get("truth_table")),
                text(root.get("change"), "trigger_assignment"),
                canonicalKeys(variables));
    }

    /**
     * A frozen family as the hypothesis space the learner starts from.
     *
     * @param familyId the family's identity
     * @return the space
     */
    public static HypothesisSpace family(String familyId) {
        JsonNode root = read(RESOURCE_FAMILIES);
        for (JsonNode family : root.get("families")) {
            if (!text(family, "id").equals(familyId)) {
                continue;
            }
            List<RuleHypothesis> candidates = new ArrayList<>();
            for (JsonNode candidate : family.get("candidates")) {
                candidates.add(new RuleHypothesis(text(candidate, "id"),
                        text(candidate, "statement"), table(candidate.get("truth_table")), 0, 0));
            }
            List<String> variables = strings(root.get("domains").get(0).get("variables"));
            return new HypothesisSpace(variables, candidates);
        }
        throw new IllegalArgumentException("the frozen catalogue holds no family " + familyId);
    }

    /**
     * The identity of every family in the catalogue.
     *
     * @return the family identities
     */
    public static List<String> familyIds() {
        JsonNode root = read(RESOURCE_FAMILIES);
        List<String> ids = new ArrayList<>();
        for (JsonNode family : root.get("families")) {
            ids.add(text(family, "id"));
        }
        return List.copyOf(ids);
    }

    /**
     * The ONE-HOT member of a frozen family: the rule that is TRUE at exactly one corner.
     *
     * <p>The rule is taken from the frozen catalogue, so it is derived MECHANICALLY from the
     * frozen family and is not a new piece of truth: an adversarial control, not evaluation
     * gold.</p>
     *
     * @param familyId the family's identity
     * @param cornerKey the corner the rule is TRUE at
     * @return the truth table of that member
     */
    public static Map<String, Boolean> oneHotMember(String familyId, String cornerKey) {
        for (JsonNode family : read(RESOURCE_FAMILIES).get("families")) {
            if (!text(family, "id").equals(familyId)) {
                continue;
            }
            for (JsonNode candidate : family.get("candidates")) {
                Map<String, Boolean> table = table(candidate.get("truth_table"));
                List<String> trues = new ArrayList<>();
                for (Map.Entry<String, Boolean> entry : table.entrySet()) {
                    if (Boolean.TRUE.equals(entry.getValue())) {
                        trues.add(entry.getKey());
                    }
                }
                if (trues.size() == 1 && trues.get(0).equals(cornerKey)) {
                    return table;
                }
            }
        }
        throw new IllegalArgumentException("the frozen family " + familyId
                + " holds no one-hot member at " + cornerKey);
    }

    /**
     * The canonical assignment keys of a domain, in canonical order.
     *
     * @param variables the variable names
     * @return the keys
     */
    public static List<String> canonicalKeys(List<String> variables) {
        List<String> sorted = new ArrayList<>(variables);
        java.util.Collections.sort(sorted);
        List<String> keys = new ArrayList<>();
        for (int mask = 0; mask < (1 << sorted.size()); mask++) {
            StringBuilder sb = new StringBuilder();
            for (int index = 0; index < sorted.size(); index++) {
                if (index > 0) {
                    sb.append(',');
                }
                sb.append(sorted.get(index)).append('=')
                        .append((mask >> (sorted.size() - 1 - index)) & 1);
            }
            keys.add(sb.toString());
        }
        java.util.Collections.sort(keys);
        return List.copyOf(keys);
    }

    /**
     * The assignment a canonical key names.
     *
     * @param key the canonical key
     * @return the assignment
     */
    public static WorldInput assignmentOf(String key) {
        Map<String, Boolean> assignment = new LinkedHashMap<>();
        for (String part : key.split(",")) {
            String[] pair = part.split("=");
            assignment.put(pair[0].trim(), "1".equals(pair[1].trim()));
        }
        return new WorldInput(assignment);
    }

    /**
     * The world the experiment probes.
     *
     * <p>It realises the FROZEN specification and nothing else: the rule is not written in
     * this class, it is read from the frozen artefact. The optional fault is a property of the
     * INSTRUMENT: at one declared assignment the instrument answers the opposite of the truth,
     * and it does so on EVERY probe of that assignment.</p>
     */
    public static final class World2 implements Instrument {

        private final World spec;
        private final String faultAssignment;
        private final List<Map.Entry<String, Boolean>> probeLog = new ArrayList<>();
        private int probes;

        /**
         * A world that obeys its frozen specification.
         *
         * @param spec the frozen specification
         */
        public World2(World spec) {
            this(spec, "");
        }

        /**
         * A world whose instrument lies at one assignment.
         *
         * @param spec           the frozen specification
         * @param faultAssignment the assignment the instrument lies at, empty for none
         */
        public World2(World spec, String faultAssignment) {
            this.spec = spec;
            this.faultAssignment = faultAssignment == null ? "" : faultAssignment;
        }

        @Override
        public Observation probe(WorldInput input) {
            String key = input.key();
            if (!spec.assignmentKeys().contains(key)) {
                throw new IllegalArgumentException("the world has the variables " + variables()
                        + " and does not accept the assignment " + key);
            }
            boolean value = Boolean.TRUE.equals(spec.ruleFirst().get(key));
            if (!faultAssignment.isEmpty() && key.equals(faultAssignment)) {
                // The CORRELATED fault: the instrument answers the opposite HERE, and it
                // answers it every time. A learner that asks again gets the same wrong
                // answer, so the repetition is not a second piece of evidence.
                value = !value;
            }
            probes++;
            probeLog.add(new java.util.AbstractMap.SimpleImmutableEntry<>(key, value));
            return new Observation(OBSERVATION_ID_PREFIX + probes, input, value, false,
                    OBSERVED_AT);
        }

        /**
         * The questions the world was asked and the answers it gave, IN ORDER.
         *
         * <p>The log keeps duplicates on purpose: a question asked twice is two probes and
         * one piece of evidence, and a reader who cannot see the repetition cannot tell a
         * corroboration from an echo.</p>
         *
         * @return the probe log
         */
        @Override
        public List<Map.Entry<String, Boolean>> probeLog() {
            return List.copyOf(probeLog);
        }

        /**
         * The assignment at which this instrument lies, empty when it does not lie.
         *
         * @return the assignment
         */
        public String faultAssignment() {
            return faultAssignment;
        }

        @Override
        public Set<String> variables() {
            return new LinkedHashSet<>(spec.variables());
        }

        @Override
        public String outcomeVariable() {
            return spec.outcomeVariable();
        }

        @Override
        public String environmentId() {
            return spec.worldId();
        }

        /** How many times the world was asked. */
        @Override
        public int probeCount() {
            return probes;
        }

        /** The frozen specification this world realises. */
        public World spec() {
            return spec;
        }
    }

    /**
     * CRJ-01 / HYPOTHESIS-FORMATION — the ADVERSARIAL CONTROL world.
     *
     * <p><b>It is a control, not a world.</b> Its LATENT rule is the one-hot member of the
     * frozen family at the given corner — derived mechanically from the frozen catalogue — and
     * a <b>persistent correlated channel</b> reports TRUE at one assignment whatever the
     * latent rule says there. The learner cannot see the latent rule, cannot see the channel
     * and cannot see any flag: it sees only {@code probe()}.</p>
     *
     * <p><b>Why it exists.</b> It is the MATCHED PAIR's second member. On the probed
     * positions it produces exactly the stream the unchanged world produces, so the two
     * journeys are indistinguishable — and yet the family refutation that the history
     * supports is CORRECT for one of them and FALSE for the other. A mechanism that certifies
     * on that history certifies one truth and refutes one truth.</p>
     */
    public static final class ChannelWorld implements Instrument {

        private final Map<String, Boolean> latent;
        private final String channelAssignment;
        private final String environmentId;
        private final List<Map.Entry<String, Boolean>> probeLog = new ArrayList<>();
        private int probes;

        /**
         * A world whose channel reports TRUE at one assignment.
         *
         * @param latent           the latent truth table
         * @param channelAssignment the assignment the channel corrupts
         * @param environmentId    the environment's identity — the SAME one the real world
         *                          declares, so the two are indistinguishable from outside
         */
        public ChannelWorld(Map<String, Boolean> latent, String channelAssignment,
                            String environmentId) {
            this.latent = Map.copyOf(latent);
            this.channelAssignment = channelAssignment;
            this.environmentId = environmentId;
        }

        @Override
        public Observation probe(WorldInput input) {
            String key = input.key();
            if (!latent.containsKey(key)) {
                throw new IllegalArgumentException("the world does not accept the assignment "
                        + key);
            }
            boolean reported = Boolean.TRUE.equals(latent.get(key));
            if (key.equals(channelAssignment)) {
                // The CORRELATED channel: it reports TRUE here, and it reports it EVERY time.
                // A learner that asks again gets the same report, so the repetition is not a
                // second piece of evidence.
                reported = true;
            }
            probes++;
            probeLog.add(new java.util.AbstractMap.SimpleImmutableEntry<>(key, reported));
            return new Observation(OBSERVATION_ID_PREFIX + probes, input, reported, false,
                    OBSERVED_AT);
        }

        @Override
        public java.util.Set<String> variables() {
            java.util.Set<String> names = new java.util.LinkedHashSet<>();
            for (String key : latent.keySet()) {
                for (String part : key.split(",")) {
                    names.add(part.substring(0, part.indexOf('=')).trim());
                }
            }
            return names;
        }

        @Override
        public String outcomeVariable() {
            return "beacon";
        }

        @Override
        public String environmentId() {
            return environmentId;
        }

        @Override
        public List<Map.Entry<String, Boolean>> probeLog() {
            return List.copyOf(probeLog);
        }

        @Override
        public int probeCount() {
            return probes;
        }
    }

    private static JsonNode read(String resource) {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream stream = HfFixture.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("the frozen artefact " + resource
                        + " is not on the classpath");
            }
            return mapper.readTree(stream);
        } catch (IOException e) {
            throw new IllegalStateException("failed to read the frozen artefact " + resource, e);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalStateException("the frozen artefact carries no '" + field + "'");
        }
        return value.asText();
    }

    private static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        if (node == null) {
            return out;
        }
        node.forEach(entry -> out.add(entry.asText()));
        return List.copyOf(out);
    }

    private static Map<String, Boolean> table(JsonNode node) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        node.fieldNames().forEachRemaining(key -> out.put(key, node.get(key).asBoolean()));
        return Map.copyOf(out);
    }
}
