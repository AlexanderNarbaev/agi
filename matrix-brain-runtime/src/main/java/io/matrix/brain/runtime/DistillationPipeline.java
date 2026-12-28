package io.matrix.brain.runtime;

import io.matrix.bir.Bir;
import io.matrix.bir.BirRegistry;
import io.matrix.distill.DatasetConnectorV2;
import io.matrix.distill.Distiller;
import io.matrix.federation.liquid.DatasetConnector;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * RECON-W5 Step 1 — RealDistillationPipeline.
 *
 * <p>Production caller of {@link Distiller} + {@link DatasetConnectorV2}.
 * Captures activations, synthesizes BIR clauses via the core Distiller,
 * and merges the result into the live {@link BirRegistry}.</p>
 *
 * <p><b>Determinism</b>: seeded {@link Random}(42L); same source ⇒ same
 * clauses (Article III reproducibility).</p>
 *
 * <p><b>Article VIII</b>: every distilled merge emits engine markers naming
 * the actual core engine calls (Distiller.assess + BirRegistry.register +
 * DatasetConnectorV2.generateSamples).</p>
 */
public final class DistillationPipeline {

    /** Output coordinates are ordered by the original teacher, including constant functions. */
    public record RunResult(Distiller.Assessment assessment, String sourceId, int samplesUsed,
                            long durationMs, String artifactHash, String provenance) {
        public Double fidelity() { return assessment.mean(); }

        /** The scalar convenience accessor cannot silently drop coordinates. */
        public Bir distilledBir() {
            if (!assessment.measured()) throw new IllegalStateException("unmeasured candidate");
            if (assessment.outputs().size() != 1) throw new IllegalStateException("select an output");
            return assessment.outputs().getFirst().table();
        }
    }

    private final long seed;
    private final BirRegistry registry;
    private final DatasetConnectorV2 datasetConnector;

    public DistillationPipeline(BirRegistry registry) {
        this(42L, registry);
    }

    public DistillationPipeline(long seed, BirRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry required");
        this.seed = seed;
        this.registry = registry;
        this.datasetConnector = new DatasetConnectorV2(
            java.nio.file.Path.of(System.getProperty("user.dir"), "data", "distill-cache"));
    }

    public long seed() { return seed; }
    public BirRegistry registry() { return registry; }

    /**
     * Distill a single-source run: synthetic teacher for a known relation
     * (transitive / AND / OR / etc.). The {@code pattern} determines the
     * teacher activation function.
     *
     * <p>This is the LAYER-WISE PROBE-1 path: we don't need a real ONNX
     * model to demonstrate the pipeline. The synthetic teacher produces
     * deterministic activation patterns that the Distiller can learn.</p>
     *
     * @param sourceId  identifier for the source (model name or dataset name)
     * @param pattern   teacher function: "and", "or", "transitive", "xor", "imply"
     * @param inputBits number of input bits (Article II: K_MAX ≤ 20)
     * @param sampleCount how many (input,activation) pairs to capture
     * @return RunResult with the distilled Bir + fidelity + provenance
     */
    public RunResult distillFromSyntheticTeacher(
            String sourceId, String pattern, int inputBits, int sampleCount) {
        KMaxEnforcer.enforce(inputBits);
        if (sampleCount < 1) throw new IllegalArgumentException("sampleCount must be > 0");
        long startNs = System.nanoTime();
        Distiller distiller = new Distiller(inputBits, 0.5);
        for (int i = 0; i < sampleCount; i++) {
            long[] input = randomFingerprint(i, inputBits);
            distiller.capture(input, applyTeacher(pattern, input, inputBits));
        }
        String source = "source=" + sourceId + ",pattern=" + pattern + ",seed=" + seed;
        return finish(distiller, "distill-" + pattern + "-" + seed + "-" + sourceId, sourceId, source, startNs);
    }

    /**
     * Distill from a local dataset (BoolQ / LogiQA / CLUTRR via
     * DatasetConnectorV2). No network required — datasets are
     * procedurally generated and cached.
     */
    public RunResult distillFromDataset(
            String sourceId, DatasetConnectorV2.DatasetType datasetType, int inputBits) {
        KMaxEnforcer.enforce(inputBits);
        long startNs = System.nanoTime();
        Distiller distiller = new Distiller(inputBits, 0.5);
        List<DatasetConnector.DatasetEntry> samples = datasetConnector.generateSamples(datasetType, 16);
        for (var sample : samples) {
            String answer = sample.answer().toLowerCase(Locale.ROOT);
            float[] activation = switch (datasetType) {
                case BOOLQ, LOGIQA -> new float[]{switch (answer) {
                    case "true", "yes" -> 1f;
                    case "false", "no", "not necessarily" -> 0f;
                    default -> throw new IllegalArgumentException("unknown Boolean label");
                }};
                case CLUTRR -> relationship(answer);
            };
            distiller.capture(hashText(sample.question(), inputBits), activation);
        }
        String source = "source=" + sourceId + ",dataset=" + datasetType + ",seed=" + seed;
        if (datasetType == DatasetConnectorV2.DatasetType.CLUTRR) {
            source += ",labels=" + String.join("/", RELATIONS);
        }
        return finish(distiller, "distill-" + datasetType + "-" + seed + "-" + sourceId, sourceId, source, startNs);
    }

    private static final List<String> RELATIONS = List.of("grandfather", "spouse", "sibling", "parent");

    private static float[] relationship(String answer) {
        int index = RELATIONS.indexOf(answer);
        if (index < 0) throw new IllegalArgumentException("unknown relationship");
        float[] labels = new float[RELATIONS.size()];
        labels[index] = 1f;
        return labels;
    }

    /** Offline calibration. Capture every teacher coordinate and evaluate on distinct keys. */
    public RunResult distillFromOnnxTeacher(
            String sourceId, java.nio.file.Path onnxPath, int inputBits, int sampleCount)
            throws java.io.IOException {
        KMaxEnforcer.enforce(inputBits);
        if (sampleCount < 1) throw new IllegalArgumentException("sampleCount must be > 0");
        if (!java.nio.file.Files.isRegularFile(onnxPath)) {
            throw new java.io.IOException("ONNX teacher not found: " + onnxPath
                + " — generate via scripts/gen_teacher_onnx.py");
        }
        long startNs = System.nanoTime();
        Distiller distiller = new Distiller(inputBits, 0.5);
        try (io.matrix.distill.OnnxActivationTeacher teacher =
                new io.matrix.distill.OnnxActivationTeacher(onnxPath)) {
            for (int i = 0; i < sampleCount; i++) {
                long[] input = randomFingerprint(i, inputBits);
                float[] features = io.matrix.distill.OnnxActivationTeacher.unpackFeatures(input[0], inputBits);
                distiller.capture(input, teacher.inferOutputs(new float[][]{features})[0]);
            }
        } catch (Exception ex) {
            throw new java.io.IOException("ONNX capture failed for " + sourceId, ex);
        }
        String source = "engine=OnnxActivationTeacher,engine=Distiller.assess,source="
                + sourceId + ",onnx=" + onnxPath + ",seed=" + seed + ",inputBits=" + inputBits
                + ",samples=" + sampleCount;
        return finish(distiller, "distill-onnx-" + sourceId + "-" + seed, sourceId, source, startNs);
    }

    /** Replay offline sidecar captures without loading the native ONNX binding in this process.
     * The provenance includes the source, batch, consumed records and malformed line count. */
    public RunResult distillFromActivations(
            String sourceId, String ndjsonPath, int inputBits)
            throws java.io.IOException {
        return distillFromActivations(sourceId, java.nio.file.Path.of(ndjsonPath), inputBits);
    }

    /**
     * RECON-W28 B-4 — SHA-256 over the capture bytes, so provenance names the exact
     * offline run that produced the artifact, not merely a path that can be rewritten
     * in place. Truncated to 8 bytes: this is provenance, not a security boundary.
     */
    private static String sha256(java.nio.file.Path p) throws java.io.IOException {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(java.nio.file.Files.readAllBytes(p));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i]));
            return "sha256:" + sb;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new java.io.IOException("SHA-256 unavailable", e);
        }
    }

    /** Path-taking overload. */
    public RunResult distillFromActivations(
            String sourceId, java.nio.file.Path ndjsonPath, int inputBits)
            throws java.io.IOException {
        KMaxEnforcer.enforce(inputBits);
        if (!java.nio.file.Files.isRegularFile(ndjsonPath)) {
            throw new java.io.IOException("activation capture not found: " + ndjsonPath
                + " — generate via: python3 scripts/capture_activations.py"
                + " --model data/models/teacher/teacher.onnx"
                + " --out " + ndjsonPath + " --dims 8");
        }
        long startNs = System.nanoTime();
        Distiller distiller = new Distiller(inputBits, 0.5);

        int consumed = 0;
        int skipped = 0;
        String batchId = "unknown";

        java.util.List<String> lines = java.nio.file.Files.readAllLines(
            ndjsonPath, java.nio.charset.StandardCharsets.UTF_8);
        for (String line : lines) {
            if (line == null || line.isBlank()) continue;
            io.matrix.distill.ActivationRecord rec =
                io.matrix.distill.ActivationRecord.parse(line);
            if (rec == null || rec.activation() == null || rec.activation().length == 0) {
                skipped++;
                continue;   // counted, not silently dropped
            }
            if ("unknown".equals(batchId) && rec.batchId() != null) {
                batchId = rec.batchId();
            }
            long[] input = rec.toBitVector(inputBits);
            distiller.capture(input, rec.activation());
            consumed++;
        }

        if (consumed == 0) {
            throw new java.io.IOException(
                "no usable activation records in " + ndjsonPath
                + " (lines=" + lines.size() + ", skipped=" + skipped + ")");
        }

        // RECON-W28 B-4: source identity recorded BEFORE synthesis, so it becomes part
        // of the learned Bir rather than a side-channel. A structural content hash alone
        // cannot distinguish two teachers that induce the same structure, so the
        // fingerprint of the exact capture bytes is carried in provenance as well.
        String teacherFingerprint = sha256(ndjsonPath) + "/" + batchId;
        String provenance = String.format(
            "engine=ActivationRecord.replay,engine=Distiller.assess,source=%s,capture=%s,"
            + "captureTool=scripts/capture_activations.py,onnxRuntime=out-of-process,"
            + "teacherFingerprint=%s,"
            + "batch=%s,seed=%d,inputBits=%d,samples=%d,skipped=%d",
            sourceId, ndjsonPath.toString(), teacherFingerprint,
            batchId, seed, inputBits, consumed, skipped);

        return finish(distiller, "distill-activations-" + sourceId + "-" + seed, sourceId, provenance, startNs);
    }

    private RunResult finish(Distiller distiller, String id, String source, String provenance, long start) {
        var assessment = distiller.assess(provenance);
        String hash = assessment.outputs().stream().map(Distiller.Output::structuralHash)
                .collect(java.util.stream.Collectors.joining("/"));
        String detail = provenance + ",evaluation=" + assessment.status()
                + ",training=" + assessment.trainingKeys() + ",unseen=" + assessment.unseenKeys()
                + ",outputs=" + assessment.outputs().size();
        int registered = 0;
        if (assessment.measured()) {
            // Keep old identifiers untouched. Check the complete channel set before publishing any member.
            String prefix = id + "/split-v2/";
            synchronized (registry) {
                for (var output : assessment.outputs()) {
                    if (registry.get(prefix + output.index()) != null) {
                        throw new IllegalStateException("BIR already registered: " + prefix + output.index());
                    }
                }
                for (var output : assessment.outputs()) {
                    String lineage = detail + ",output=" + output.index() + ",matches=" + output.matches();
                    registry.register(prefix + output.index(), output.table(), source, output.score(),
                            lineage.getBytes(StandardCharsets.UTF_8));
                    registered++;
                }
            }
            detail += ",engine=BirRegistry.register";
        }
        return new RunResult(assessment, source, distiller.capturedCount(),
                (System.nanoTime() - start) / 1_000_000L, hash,
                detail + ",consolidationDelta=" + registered + ",registered=" + (registered > 0));
    }

    /** Generate a deterministic fingerprint for sample i. */
    private long[] randomFingerprint(int seed, int inputBits) {
        // Pack 64-bit fingerprint that exercises the lower inputBits bits.
        long[] out = new long[Math.max(1, (inputBits + 63) / 64)];
        Random r = new Random(this.seed + seed * 1000L);
        for (int i = 0; i < out.length; i++) out[i] = r.nextLong();
        out[0] &= (1L << inputBits) - 1;
        return out;
    }

    /** Hash a text string into a bit vector of the given input size. */
    private long[] hashText(String text, int inputBits) {
        long[] out = new long[Math.max(1, (inputBits + 63) / 64)];
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); i++) {
            h ^= text.charAt(i);
            h *= 0x100000001b3L;
        }
        out[0] = h;
        return out;
    }

    /** Apply a teacher function. Supported: and, or, xor, imply, transitive. */
    private float[] applyTeacher(String pattern, long[] input, int inputBits) {
        // Count set bits in the input.
        int bits = 0;
        for (long l : input) bits += Long.bitCount(l);
        boolean isHigh = bits == inputBits;
        boolean isLow = bits == 0;
        float out = switch (pattern) {
            case "and"        -> isHigh ? 1.0f : 0.0f;
            case "or"         -> isLow ? 0.0f : 1.0f;
            case "xor"        -> (bits % 2 == 1) ? 1.0f : 0.0f;
            case "imply"      -> (isLow || isHigh) ? 1.0f : 0.0f;
            case "transitive" -> (bits >= 2)      ? 1.0f : 0.0f;
            default           -> (bits > 0)        ? 1.0f : 0.0f;
        };
        return new float[] { out };
    }
}
