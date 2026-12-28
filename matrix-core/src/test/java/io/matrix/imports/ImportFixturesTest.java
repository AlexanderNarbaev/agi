package io.matrix.imports;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ImportFixturesTest {
    @Test
    void triesTheNextDirectoryAndIgnoresCacheCopies(@TempDir Path root) throws Exception {
        Path empty = Files.createDirectory(root.resolve("empty"));
        Files.createFile(Files.createDirectory(empty.resolve(".cache")).resolve("model.safetensors"));
        Path weights = Files.createDirectory(root.resolve("weights"));
        Files.createFile(weights.resolve("b.safetensors"));
        Path first = Files.createFile(weights.resolve("a.safetensors"));
        assertThat(ImportFixtures.find(List.of(root.resolve("missing"), empty))).isEmpty();
        assertThat(ImportFixtures.find(List.of(empty, weights))).contains(first);
        assertThat(ImportFixtures.find(List.of(weights, empty))).contains(first);
    }
}
