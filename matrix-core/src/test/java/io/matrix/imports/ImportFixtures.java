package io.matrix.imports;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Locate optional test inputs without downloading a model or changing the working directory. */
final class ImportFixtures {
    private static final Path EXTERNAL = Path.of("..", "models", "external");
    private static final Path CACHE = Path.of("/tmp/opencode/matrix-import");
    private static final List<Path> QWEN = roots("qwen2.5-0.5b", "Qwen--Qwen2.5-0.5B");
    private static final List<Path> SMOL = roots("smollm2-360m", "HuggingFaceTB--SmolLM2-360M-Instruct");
    private static final List<Path> TINY = roots("tinyllama-1.1b-chat-v1.0", "TinyLlama--TinyLlama-1.1B-Chat-v1.0");

    private ImportFixtures() {}

    private static List<Path> roots(String name, String snapshot) {
        return List.of(EXTERNAL.resolve(name), Path.of("models/external", name),
                CACHE.resolve("models--" + snapshot).resolve("snapshots"));
    }

    private static boolean outsideCache(Path path) {
        for (Path part : path) {
            if (part.toString().equals(".cache")) return false;
        }
        return true;
    }

    static Optional<Path> find(List<Path> roots) throws IOException {
        for (Path root : roots) {
            if (Files.notExists(root)) continue;
            try (var files = Files.walk(root, 4)) {
                Optional<Path> model = files.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().endsWith(".safetensors"))
                        .filter(ImportFixtures::outsideCache)
                        .sorted().findFirst();
                if (model.isPresent()) return model;
            }
        }
        return Optional.empty();
    }

    static Path qwen() throws IOException {
        Optional<Path> model = find(QWEN);
        assumeTrue(model.isPresent(), "Qwen2.5-0.5B safetensors missing");
        return model.orElseThrow();
    }

    static Path projectionModel() throws IOException {
        Optional<Path> model = find(QWEN);
        if (model.isEmpty()) model = find(SMOL);
        assumeTrue(model.isPresent(), "Qwen and SmolLM2 safetensors missing");
        return model.orElseThrow();
    }

    static List<Path> projectionModels() throws IOException {
        List<Path> models = new ArrayList<>();
        for (List<Path> roots : List.of(QWEN, TINY, SMOL)) {
            find(roots).ifPresent(models::add);
        }
        assumeTrue(!models.isEmpty(), "No supported projection model available");
        return models;
    }

    static Path externalDirectory() throws IOException {
        assumeTrue(!Files.notExists(EXTERNAL), "models/external missing");
        try (var files = Files.walk(EXTERNAL, 4)) {
            assumeTrue(files.filter(Files::isRegularFile)
                    .filter(ImportFixtures::outsideCache)
                    .anyMatch(p -> p.getFileName().toString().endsWith("model.safetensors")),
                    "No model.safetensors under models/external");
        }
        return EXTERNAL;
    }
}
