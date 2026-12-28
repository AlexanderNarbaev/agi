package io.matrix.cli;

import io.matrix.chat.ChatTrainingPairGenerator;
import io.matrix.imports.AdaptiveSelector;
import io.matrix.imports.HuggingFaceHubSource;
import io.matrix.imports.SafetensorsReader;
import io.matrix.imports.TensorProjector;
import io.matrix.imports.WeightImporter;
import io.matrix.imports.WeightSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

/**
 * Prepare inputs for training. Each selected operation requires its own
 * permission for this invocation. Validation precedes any download or append.
 * Importing projections does not promote them or start the background trainer.
 */
// Picocli resolves the handler programmatically after Quarkus augmentation.
@io.quarkus.arc.Unremovable
@Dependent
@Command(name = "train-all", mixinStandardHelpOptions = true,
        description = "Import catalog weights and append approved training pairs. "
                + "Both stages are selected unless a single stage is specified.")
public class TrainOnAllCommand implements Callable<Integer> {
    private static final Logger log = LoggerFactory.getLogger(TrainOnAllCommand.class);

    @Option(names = "--model-dir", defaultValue = "models",
            description = "Parent of a fresh download directory. Existing models are preserved.")
    String modelDir;

    @Option(names = "--budget-mb", defaultValue = "4096",
            description = "Selection budget in MiB, based on catalog estimates")
    long budgetMb;

    @Option(names = "--weights-only", defaultValue = "false", description = "Only import weights")
    boolean weightsOnly;

    @Option(names = "--pairs-only", defaultValue = "false", description = "Only prepare training pairs")
    boolean pairsOnly;

    @Option(names = "--allow-download", defaultValue = "false",
            description = "Allow network access and catalog downloads for this invocation")
    boolean allowDownload;

    @Option(names = "--allow-write-pairs", defaultValue = "false",
            description = "Allow reading recorded chats and appending approved pairs for this invocation")
    boolean allowWritePairs;

    @Inject ChatTrainingPairGenerator pairGenerator;

    @ApplicationScoped
    public static class Bridge {
        @Inject TrainOnAllCommand command;
        public TrainOnAllCommand get() { return command; }
    }

    @Override
    public Integer call() {
        if (weightsOnly && pairsOnly) return refused("Choose at most one of --weights-only and --pairs-only");
        if (!pairsOnly && !allowDownload) return refused("Weight import requires --allow-download");
        if (!weightsOnly && !allowWritePairs) return refused("Pair generation requires --allow-write-pairs");
        try {
            if (!pairsOnly) {
                if (budgetMb <= 0) return refused("Expected a positive --budget-mb");
                ingest(Math.multiplyExact(budgetMb, 1024L * 1024L));
            }
            if (!weightsOnly) log.info("Appended {} training pairs", appendPairs());
            return 0;
        } catch (SafetensorsReader.DuplicateTensorName conflict) {
            return refused("duplicate_tensor_name");
        } catch (IOException | RuntimeException failure) {
            log.error("train-all stopped after {}", failure.getClass().getSimpleName());
            return 2;
        }
    }

    private static int refused(String reason) {
        log.error("train-all stopped. {}", reason);
        return 2;
    }

    WeightSource weightSource() {
        return new HuggingFaceHubSource();
    }

    int appendPairs() throws IOException {
        return pairGenerator.generateAndAppendChecked();
    }

    private void ingest(long bytes) throws IOException {
        var selector = new AdaptiveSelector(bytes, true);
        if (selector.select().isEmpty()) throw new IllegalArgumentException("No model fits the selection budget");
        Path root = Files.createDirectories(Path.of(modelDir));
        // A fresh directory isolates filesystem output. Its name has no role in selection or projection.
        Path target = Files.createTempDirectory(root, "train-all-");
        log.info("Download directory {}", target);
        var report = new WeightImporter(weightSource(), selector, new SafetensorsReader(),
                new TensorProjector(), target).ingestAll();
        if (report.byModel().isEmpty() || report.byModel().values().stream()
                .anyMatch(model -> !model.isOk() || model.tensorCount() == 0)) {
            throw new IllegalStateException("Incomplete weight import");
        }
        log.info("Imported {} tensors across {} models, {} neurons, {} bytes",
                report.totalTensors(), report.byModel().size(), report.totalNeurons(), report.totalBytes());
    }
}
