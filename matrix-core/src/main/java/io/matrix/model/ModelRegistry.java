package io.matrix.model;

import io.matrix.bir.Bir;
import io.matrix.bir.TtForm;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/** Explicitly executable models. Archived evaluations cannot authorize a semantic label. */
@Singleton
public final class ModelRegistry {

    public static final String PARITY_DEMO = "parity-demo";
    public static final String UNKNOWN = "unknown";
    public static final String VALIDATION_REQUIRED = "independent_validation_required";
    public static final int UNKNOWN_SENTIMENT = -1;
    private static final int DEMO_BITS = 16;

    private static final Logger log = LoggerFactory.getLogger(ModelRegistry.class);

    /** A registered model entry: name → Bir + metadata. */
    public record Entry(String name, String origin, Bir bir, String description) {
        public Entry {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(bir, "bir");
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final AtomicLong evalCount = new AtomicLong();

    public ModelRegistry() {
        registerDefaults();
    }

    @PostConstruct
    public void init() {
        log.info("ModelRegistry initialised with {} models: {}",
                entries.size(), entries.keySet());
    }

    public static boolean isSentimentName(String name) {
        return "sentiment-classifier".equals(name) || "distilbert-sst2".equals(name)
                || (name != null && name.startsWith("sentiment-classifier/"));
    }

    private void registerDefaults() {
        // Topic router: always present (cheap)
        long[] topicTable = new long[16];
        for (int i = 0; i < topicTable.length; i++) {
            topicTable[i] = (i & 0x3);
        }
        TtForm router = new TtForm(4, topicTable, "topic-router/default", 1.0);
        entries.put("topic-router", new Entry(
                "topic-router",
                "Internal (W6.2)",
                router,
                "Routes text → generation backend. Codes: 0=chat, 1=qa, 2=command, 3=none."));

        // Exact truth table for the demonstration. The historical classpath
        // artifact remains available for auditing, outside the execution path.
        var parity = new long[(1 << DEMO_BITS) / Long.SIZE];
        for (int i = 0; i < (1 << DEMO_BITS); i++) {
            if ((Integer.bitCount(i) & 1) != 0) {
                parity[i / Long.SIZE] |= 1L << (i % Long.SIZE);
            }
        }
        entries.put(PARITY_DEMO, new Entry(PARITY_DEMO, "16-bit odd parity",
                new TtForm(DEMO_BITS, parity, PARITY_DEMO, 1.0),
                "Demonstration only. Returns 1 for an odd number of set bits in the low 16 bits."));
    }

    /** Register a new model entry. */
    public void register(Entry entry) {
        if (isSentimentName(entry.name()) || PARITY_DEMO.equals(entry.name())) {
            throw new IllegalArgumentException("Reserved model name");
        }
        entries.put(entry.name(), entry);
        log.info("ModelRegistry: registered {} (origin={})", entry.name(), entry.origin());
    }

    public Entry get(String name) {
        return entries.get(name);
    }

    public java.util.Set<String> names() {
        return java.util.Set.copyOf(entries.keySet());
    }

    public long[] eval(String name, long[] input) {
        Entry e = entries.get(name);
        if (e == null) {
            throw new IllegalArgumentException("no model registered: " + name);
        }
        evalCount.incrementAndGet();
        return io.matrix.bir.BooleanRuntime.evaluate(e.bir(), input);
    }

    /** Preserves the integer API. Neither 0 nor 1 is justified by the archived parity table. */
    public int predictSentiment(long[] input20bit) {
        return UNKNOWN_SENTIMENT;
    }

    public int routeTopic(long[] input4bit) {
        long[] out = eval("topic-router", input4bit);
        return (int) (out[0] & 0x3);
    }

    public long totalEvaluations() {
        return evalCount.get();
    }

    public java.util.Map<String, Object> describe() {
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("totalEvaluations", totalEvaluations());
        out.put("sentiment", Map.of("output", UNKNOWN, "reason", VALIDATION_REQUIRED));
        java.util.List<java.util.Map<String, Object>> list = new java.util.ArrayList<>();
        for (String name : entries.keySet()) {
            Entry e = entries.get(name);
            java.util.Map<String, Object> entry = new java.util.LinkedHashMap<>();
            entry.put("name", e.name());
            if (PARITY_DEMO.equals(name)) entry.put("mode", "demonstration");
            entry.put("origin", e.origin());
            entry.put("description", e.description());
            entry.put("inputBits", e.bir().inputBits());
            list.add(entry);
        }
        out.put("models", list);
        return out;
    }

    /**
     * JSON schema for a distilled BIR saved by
     * {@code scripts/distill_distilbert_sentiment.py}. This historical
     * format carries no permission to register an inference model.
     */
    public static class BirDef {
        public String name;
        public int inputBits;
        public int outputBits;
        public String tableHex;
        public Object provenance;
        public double fidelity;
        public long ttl_seconds;

        public TtForm toTtForm() {
            int cells = 1 << Math.min(inputBits, 16); // cap at 2^16 for safety
            int longCount = (cells + 63) / 64;
            long[] table = new long[longCount];
            // TtForm packs bit i at table[i >>> 6] bit (i & 63)
            int len = Math.min(tableHex.length(), cells);
            for (int i = 0; i < len; i++) {
                if (tableHex.charAt(i) == '1') {
                    table[i >>> 6] |= (1L << (i & 63));
                }
            }
            return new TtForm(inputBits, table, name, fidelity);
        }
    }
}