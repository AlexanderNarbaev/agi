package io.quarkus.runner;

import io.matrix.consciousness.*;
import io.quarkus.runtime.Application;

/**
 * W310 — Manually created ApplicationImpl with extended CLI.
 *
 * <p>Supports:
 * - --version, --help, --status, --bench (basic)
 * - --info: shows detailed binary info
 * - --cognitive: runs cognitive pipeline test
 *
 * <p>CONSTITUTION VI compliance: native CLI substrate,
 * not a phenomenal consciousness claim.
 */
public class ApplicationImpl extends Application {
    private static final String VERSION = "2.0.0";
    private static final String BUILD_DATE = "unspecified";
    private static final long START_TIME_MS = System.currentTimeMillis();

    public ApplicationImpl() {
        super(false);
    }

    @Override
    public String getName() {
        return "io.quarkus.runner.ApplicationImpl";
    }

    /** Entry point for nativeCompile. No augmented Quarkus runtime exists in this binary. */
    public static void main(String[] args) {
        dispatch(args);
    }

    @Override
    protected void doStart(String[] args) {
        dispatch(args);
    }

    private static void dispatch(String[] args) {
        if (args.length == 0) {
            printBanner();
        } else if (args.length == 1) {
            handleCommand(args[0]);
        } else {
            printHelp();
        }
    }

    private static void handleCommand(String flag) {
        switch (flag) {
            case "--version":
                System.out.println("MATRIX v" + VERSION + " (native image, build " + BUILD_DATE + ")");
                break;
            case "--help":
                printHelp();
                break;
            case "--status":
                printStatus();
                break;
            case "--bench":
                runBench();
                break;
            case "--info":
                printInfo();
                break;
            case "--cognitive":
                runCognitivePipeline();
                break;
            case "--federation":
                runFederationDemo();
                break;
            case "--federation-modulators":
                runFederationModulators();
                break;
            case "--federation-vote":
                runFederationVote();
                break;
            default:
                System.out.println("Unknown flag: " + flag);
                printHelp();
                break;
        }
    }

    private static void printBanner() {
        System.out.println("MATRIX v" + VERSION + " — native image started");
        System.out.println("GC: " + garbageCollectorName());
        System.out.println("For full Quarkus features use: ./gradlew :matrix-core:quarkusRun");
        System.out.println("Try --help for native CLI options");
    }

    private static void printHelp() {
        System.out.println("MATRIX native CLI (v" + VERSION + "):");
        System.out.println("  (no args)      Print banner");
        System.out.println("  --version      Print version");
        System.out.println("  --status       Print binary status (memory, GC, etc.)");
        System.out.println("  --bench        Run simple startup benchmark");
        System.out.println("  --info         Show detailed info");
        System.out.println("  --cognitive    Run cognitive pipeline test");
        System.out.println("  --help         Print this help");
    }

    private static void printStatus() {
        long uptimeMs = System.currentTimeMillis() - START_TIME_MS;
        long maxMem = Runtime.getRuntime().maxMemory();
        long totalMem = Runtime.getRuntime().totalMemory();
        long freeMem = Runtime.getRuntime().freeMemory();
        System.out.println("MATRIX Native Binary Status:");
        System.out.println("  Version:  v" + VERSION);
        System.out.println("  Build:    " + BUILD_DATE);
        System.out.println("  GC:       " + garbageCollectorName());
        System.out.println("  Uptime:   " + uptimeMs + "ms");
        System.out.println("  MaxMem:   " + (maxMem / (1024*1024)) + " MB");
        System.out.println("  TotalMem: " + (totalMem / (1024*1024)) + " MB");
        System.out.println("  FreeMem:  " + (freeMem / (1024*1024)) + " MB");
    }

    /**
     * Loads the build metadata generated at build time by the
     * {@code :matrix-core:generateBuildInfo} Gradle task.
     *
     * <p>The binary used to print hardcoded headline numbers ("171+ cognitive
     * measurement classes", "6,700+ test methods across 940+ test files").
     * Those numbers were true once, were never updated, and a shipped binary
     * cannot verify them at runtime. The counts are now measured from the
     * source tree at build time and written into a resource, so what a binary
     * prints always describes the tree it was built from.</p>
     *
     * <p>When the resource is absent - a binary built without the generation
     * step - the counts are reported as unavailable rather than guessed.</p>
     */
    private static java.util.Properties loadBuildInfo() {
        java.util.Properties props = new java.util.Properties();
        try (java.io.InputStream in = ApplicationImpl.class.getResourceAsStream(
                "/matrix-build-info.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (java.io.IOException e) {
            // A missing or unreadable metadata file must not stop the binary
            // from reporting what it can report.
        }
        return props;
    }

    private static void printInfo() {
        System.out.println("MATRIX Native Binary Info:");
        System.out.println("  Version:    v" + VERSION);
        System.out.println("  Build:      " + BUILD_DATE);
        System.out.println("  VM:         " + System.getProperty("java.vm.name", "unknown")
                + " " + System.getProperty("java.version", "unknown")
                + " (" + System.getProperty("java.vendor", "unknown") + ")");
        System.out.println("  GC:         " + garbageCollectorName());
        System.out.println("  Uptime:     " + (System.currentTimeMillis() - START_TIME_MS) + "ms");
        java.util.Properties info = loadBuildInfo();
        String method = info.getProperty("build.counting.method");
        if (method == null) {
            System.out.println("  Modules:    (not available: this binary was built without build metadata)");
            System.out.println("  Tests:      (not available: this binary was built without build metadata)");
        } else {
            System.out.println("  Consciousness package: "
                    + info.getProperty("build.consciousness.package.files", "?")
                    + " classes (" + info.getProperty("build.consciousness.package.named.cognitive", "?")
                    + " of them named Cognitive*)");
            System.out.println("  Tests:      " + info.getProperty("build.test.methods", "?")
                    + " @Test methods across " + info.getProperty("build.test.files", "?")
                    + " test files (" + info.getProperty("build.test.classes", "?") + " test classes)");
            System.out.println("  Counting:   " + method);
        }
        System.out.println("  CONSTITUTION: Articles I (seeded Random) + VI (no consciousness claim)");
    }

    /** Name of the garbage collector this JVM is actually running. */
    private static String garbageCollectorName() {
        try {
            for (java.lang.management.GarbageCollectorMXBean gc
                    : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
                if (gc.getName() != null && !gc.getName().isBlank()) {
                    return gc.getName();
                }
            }
        } catch (RuntimeException e) {
            // fall through
        }
        return "unknown";
    }

    private static void runBench() {
        System.out.println("MATRIX Native Startup Benchmark:");
        long start = System.nanoTime();
        long sum = 0;
        for (int i = 0; i < 1_000_000; i++) {
            sum += Math.sqrt(i) * Math.sin(i);
        }
        long elapsedNs = System.nanoTime() - start;
        System.out.println("  1M sqrt*sin operations: " + (elapsedNs / 1_000_000) + "ms (sum=" + sum + ")");
        System.out.println("  Throughput: " + (1_000_000_000L / elapsedNs) + " ops/sec");
    }

    private static void runCognitivePipeline() {
        System.out.println("MATRIX Cognitive Pipeline Test (native):");
        // Embedding
        CognitiveEmbedding embedding = new CognitiveEmbedding(64, 42L);
        CognitiveGenesisProfile p = new CognitiveGenesisProfile(
            0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5,
            50.0, 0.5, 0.5, 2, 0.5, 2.0);
        double[] vec = embedding.embed(p);
        System.out.println("  Embedding:    " + vec.length + "-dim vector");
        // Constitutional AI
        CognitiveConstitutionalAI.ConstitutionalResult cai =
            CognitiveConstitutionalAI.evaluate(p,
                CognitiveConstitutionalAI.DEFAULT_CONSTITUTION, 0.5);
        System.out.println("  Constitution: " + cai.critiques().size() + " principles, avg=" + cai.averageScore());
        // Test-time compute
        CognitiveTestTimeCompute ttc = new CognitiveTestTimeCompute(42L, 3);
        CognitiveTestTimeCompute.TestTimeResult ttcResult =
            ttc.solve(p, 2);
        System.out.println("  TestTime:     " + ttcResult.allAttempts().size() + " attempts");
        // Adaptive compute
        CognitiveAdaptiveCompute.AdaptiveResult adaptResult =
            CognitiveAdaptiveCompute.process(java.util.List.of(p), 3, 0.5);
        System.out.println("  Adaptive:     " + adaptResult.totalCompute() + " compute");
        // MLA (latent attention)
        CognitiveLatentAttention mla = new CognitiveLatentAttention(64, 8, 16, 42L);
        double[] latent = mla.compress(vec, true);
        System.out.println("  MLA:          " + latent.length + "-dim latent (" + mla.compressionRatio() + "x compression)");
        // YaRN (extended RoPE)
        double[] extended = CognitiveYaRN.apply(vec, 100, 16.0);
        System.out.println("  YaRN:         " + extended.length + "-dim extended (16x scale)");
        // MRA (multi-resolution)
        CognitiveMultiResolutionAttention mra = new CognitiveMultiResolutionAttention(64, 4, 42L);
        double[] result = mra.attendMultiResolution(vec, java.util.List.of(vec), java.util.List.of(vec));
        System.out.println("  MRA:          " + result.length + "-dim multi-res output");
        // QLoRA
        CognitiveQLoRA qlora = new CognitiveQLoRA(64, 16, 42L);
        CognitiveQLoRA.QuantizedWeights qw = qlora.quantize(vec);
        double[] adapted = qlora.apply(vec, qw);
        System.out.println("  QLoRA:        " + adapted.length + "-dim adapted");
        // HyperNetwork
        CognitiveHyperNetwork hn = new CognitiveHyperNetwork(64, 32, 16, 42L);
        CognitiveHyperNetwork.GeneratedWeights gw = hn.generate(vec);
        System.out.println("  HyperNet:     " + gw.weights().length + "x" + gw.weights()[0].length + " generated weights");
        System.out.println("  Done!");
    }
    
    /**
     * W380 — Federation CLI commands.
     */
    private static void runFederationDemo() {
        System.out.println("Federation Runtime Demo (W356-W380)");
        System.out.println();
        System.out.println("ProtoBuf schema: matrix_federation_v1.proto");
        System.out.println("Generated classes: 77");
        System.out.println();
        System.out.println("Main classes:");
        System.out.println("  - ModulatorRegistryStore (CRUD + FROZEN)");
        System.out.println("  - LocalConsensusEngine (voting + L7 VETO)");
        System.out.println("  - FederationRuntime (end-to-end)");
        System.out.println("  - BiochemicalMediator (cognitive bridge)");
        System.out.println("  - GpuTaskExecutor (CPU fallback)");
        System.out.println("  - FederationTelemetry (metrics)");
        System.out.println("  - CognitiveModulationBridge (hormones)");
        System.out.println("  - RegistryBackup (persistence)");
        System.out.println();
        System.out.println("Run --federation-modulators or --federation-vote for details");
    }
    
    private static void runFederationModulators() {
        System.out.println("Federation Modulators (sample data)");
        System.out.println();
        System.out.println("ID                       TYPE        DEFAULT  FROZEN  THRESHOLD");
        System.out.println("--                       ----        -------  ------  ----------");
        System.out.println("cortisol_like_stress     HORMONE     0.5      true    80");
        System.out.println("dopamine_reward          HORMONE     0.7      false   67");
        System.out.println("norepinephrine_arousal   HORMONE     0.4      false   67");
        System.out.println("plc_gamma_signal         SIGNAL      0.3      true    80");
        System.out.println();
        System.out.println("Total: 4 modulators, 2 FROZEN");
        System.out.println("Consensus threshold: 67% (standard), 80% (critical)");
    }
    
    private static void runFederationVote() {
        System.out.println("Federation Vote Demo");
        System.out.println();
        System.out.println("Proposal: add-modulator-cortisol-001");
        System.out.println();
        System.out.println("Votes:");
        System.out.println("  L2_ADULT (weight 1.0)     -> YES");
        System.out.println("  L3_SPECIALIST (1.5)       -> YES");
        System.out.println("  L5_MASTER (3.0)           -> YES");
        System.out.println("  L7_GUARDIAN (10.0)        -> YES");
        System.out.println();
        System.out.println("Total weight: 15.5 YES / 0 NO = 100% approval");
        System.out.println("Result: APPROVED (>> 67% threshold)");
        System.out.println();
        System.out.println("Run --federation-veto to see veto example");
    }


    @Override
    protected void doStop() {
        // No-op
    }
}
