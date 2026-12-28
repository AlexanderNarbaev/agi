package io.matrix.imports;

import io.matrix.api.ChainReloadResource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChainIdentityTest {
    @TempDir Path root;

    private Path write(String model, int sign, boolean duplicate) throws IOException {
        Path file = Files.createDirectories(root.resolve(model)).resolve("model.safetensors");
        String entry = "\"model.layers.0.private-weight\":{\"dtype\":\"F32\",\"shape\":[2],\"data_offsets\":[0,8]}";
        String second = entry.replace("weight", "\\u0077eight").replace("[0,8]", "[8,16]");
        byte[] header = ("{" + entry + (duplicate ? "," + second : "") + "}").getBytes(StandardCharsets.UTF_8);
        var buffer = ByteBuffer.allocate(8 + header.length + (duplicate ? 16 : 8)).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putLong(header.length).put(header).putFloat(sign).putFloat(-sign);
        if (duplicate) buffer.putFloat(-sign).putFloat(sign);
        return Files.write(file, buffer.array());
    }

    private BooleanChainProducer configured(Path file) {
        var producer = new BooleanChainProducer();
        producer.configuredPath = Optional.of(file.toString());
        producer.prefix = "model";
        producer.budget = 4;
        producer.qwenModelPath = root.toString();
        return producer;
    }

    private static void assertDisabled(BooleanChainRunner runner) {
        assertThat(runner.modelName()).isEqualTo("disabled:duplicate_tensor_name");
        assertThat(runner.sourcePath()).isEqualTo("(none)");
        assertThat(runner.layerCount()).isZero();
        assertThat(runner.totalNeurons()).isZero();
        assertThat(runner.evaluate(new boolean[]{true, false})).containsExactly(true, false);
    }

    @Test
    void aValidReplacementWithTheSameLengthAndTimestampIsReadAgain() throws IOException {
        Path file = write("first", 1, false);
        var modified = Files.getLastModifiedTime(file);
        long length = Files.size(file);
        var original = FullChainLoader.loadAll(file, 4, "model");
        write("first", -1, false);
        Files.setLastModifiedTime(file, modified);
        assertThat(Files.size(file)).isEqualTo(length);
        var replacement = FullChainLoader.loadAll(file, 4, "model");
        assertThat(original.layers().get(0).neurons().get(0).evaluate(0)).isTrue();
        assertThat(replacement.layers().get(0).neurons().get(0).evaluate(0)).isFalse();
    }

    @Test
    void aPreviouslyLoadedPathCannotHideADuplicate() throws IOException {
        Path file = write("single", 1, false);
        assertThat(FullChainLoader.loadAll(file, 4, "model").layerCount()).isOne();
        write("single", 1, true);
        assertThatThrownBy(() -> FullChainLoader.loadAll(file, 4, "model"))
                .isInstanceOf(SafetensorsReader.DuplicateTensorName.class);
    }

    @Test
    void directLoadingRejectsADuplicateInsteadOfReportingMissingLayers() throws IOException {
        Path file = write("direct", 1, true);
        assertThatThrownBy(() -> BooleanChainRunner.loadFromSafetensors(file, "model", 4))
                .isInstanceOf(SafetensorsReader.DuplicateTensorName.class);
    }

    @Test
    void independentModelsCanShareANameButOneConflictRejectsTheWholeSet() throws IOException {
        Path first = write("first", 1, false);
        Path second = write("second", -1, false);
        assertThat(MultiModelLoader.loadFromDirectory(root).entries()).hasSize(2);
        write("second", -1, true);
        assertThatThrownBy(() -> MultiModelLoader.loadAll(List.of(first, second)))
                .isInstanceOf(SafetensorsReader.DuplicateTensorName.class);
        assertThatThrownBy(() -> MultiModelLoader.loadFromDirectory(root))
                .isInstanceOf(SafetensorsReader.DuplicateTensorName.class);
        assertThat(configured(first).build().layerCount()).isOne();
    }

    @Test
    void aConfiguredConflictDisablesOnlyThatChainWithoutExposingTheKey() throws IOException {
        var producer = configured(write("individual", 1, true));
        assertDisabled(producer.runner());
        write("individual", 1, false);
        assertThat(producer.build().layerCount()).isOne();
    }

    @Test
    void discoveryStopsAtAConflictingSetEvenWhenAnotherRootWorks() throws IOException {
        Path conflict = write("selected", 1, true);
        Path fallback = write("fallback", -1, false);
        var producer = new BooleanChainProducer() {
            @Override List<Path> modelRoots() {
                return List.of(conflict.getParent(), fallback.getParent());
            }
        };
        producer.configuredPath = Optional.empty();
        producer.qwenModelPath = root.toString();
        assertDisabled(producer.build());
        Files.delete(conflict);
        var recovered = producer.build();
        assertThat(recovered.sourcePath()).isEqualTo(fallback.toString());
        assertThat(recovered.disabledReason()).isNull();
    }

    @Test
    void disabledChainCanOnlyBeRestoredWithAFreshModel() throws IOException {
        var valid = configured(write("good", 1, false)).build();
        var disabled = configured(write("conflict", 1, true)).build();
        assertThatThrownBy(() -> disabled.replaceLayers(valid.layers()))
                .isInstanceOf(IllegalStateException.class).hasMessage("duplicate_tensor_name");
        assertDisabled(disabled);
        disabled.replaceWith(valid);
        assertThat(disabled.disabledReason()).isNull();
        assertThat(disabled.layerCount()).isOne();
    }

    @Test
    void diagnosticsObserveTheActiveRunnerWithoutReloadingIt() throws IOException {
        Path file = write("active", 1, false);
        var producer = configured(file);
        var active = producer.runner();
        active.evaluate(new boolean[]{false});
        write("active", -1, false);
        assertThat(producer.runner()).isSameAs(active);
        assertThat(producer.runner().totalEvalCount()).isOne();
        var fresh = producer.build();
        assertThat(active.layers().get(0).neurons().get(0).evaluate(0)).isTrue();
        assertThat(fresh.layers().get(0).neurons().get(0).evaluate(0)).isFalse();
        active.replaceWith(fresh);
        assertThat(producer.runner().layers()).isEqualTo(fresh.layers());
        assertThat(active.totalEvalCount()).isOne();
    }

    @Test
    void reloadDisablesOldLayersThenRestoresTheRepairedModelAndSource() throws Exception {
        Path file = write("reload", 1, false);
        var producer = configured(file);
        var live = producer.runner();
        assertThat(live.layerCount()).isOne();
        live.setNativeTables(live.layers().get(0).exportTablesForNative(), 1);
        live.setUseNative(true);
        assertThat(live.evaluate(new boolean[]{false})[0]).isTrue();
        var endpoint = new ChainReloadResource();
        inject(endpoint, "chainRunner", live);
        inject(endpoint, "chainProducer", producer);
        write("reload", 1, true);
        var failure = endpoint.reload("from-source");
        assertThat(failure).containsEntry("error", "duplicate_tensor_name")
                .containsEntry("status", "disabled").containsEntry("layers", 0);
        assertThat(failure.toString()).doesNotContain("private-weight", file.toString());
        assertDisabled(live);
        assertThat(live.disabledReason()).isEqualTo("duplicate_tensor_name");
        assertThat(producer.runner()).isSameAs(live);
        write("reload", -1, false);
        var success = endpoint.reload(null);
        assertThat(success).doesNotContainKey("error").containsEntry("model", live.modelName())
                .containsEntry("source", file.toString()).containsEntry("layers", 1);
        assertThat(live.sourcePath()).isEqualTo(file.toString());
        assertThat(live.disabledReason()).isNull();
        assertThat(producer.runner()).isSameAs(live);
        assertThat(live.layers().get(0).neurons().get(0).evaluate(0)).isFalse();
    }

    private static void inject(ChainReloadResource endpoint, String name, Object value) throws ReflectiveOperationException {
        var field = ChainReloadResource.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(endpoint, value);
    }
}
