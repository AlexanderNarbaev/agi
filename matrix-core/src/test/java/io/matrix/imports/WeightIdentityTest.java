package io.matrix.imports;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeightIdentityTest {
    @TempDir Path dir;

    private Path shard(String file, String... names) throws IOException {
        StringBuilder json = new StringBuilder("{\"__metadata__\":{\"note\":\"unrelated\"}");
        for (int i = 0; i < names.length; i++) {
            int offset = i * 16;
            json.append(",\"").append(names[i]).append("\":{\"dtype\":\"F32\",\"shape\":[4],\"data_offsets\":[")
                    .append(offset).append(',').append(offset + 16).append("]}");
        }
        byte[] header = json.append('}').toString().getBytes(StandardCharsets.UTF_8);
        var out = ByteBuffer.allocate(8 + header.length + names.length * 16).order(ByteOrder.LITTLE_ENDIAN);
        out.putLong(header.length).put(header);
        for (int i = 0; i < 4 * names.length; i++) out.putFloat(i);
        return Files.write(dir.resolve(file + ".safetensors"), out.array());
    }

    private WeightImporter importer(Path... shards) {
        WeightSource source = new WeightSource() {
            public String sourceId() { return "local-test"; }
            public ProbeResult probe(String id) { return new ProbeResult(id, true, 0); }
            public DownloadResult download(String id, Path root) {
                return new DownloadResult(id, dir, List.of(shards), 0, "fixture");
            }
        };
        return new WeightImporter(source, new AdaptiveSelector(Long.MAX_VALUE),
                new SafetensorsReader(), new TensorProjector(), dir);
    }

    @Test
    void anEmptyTensorStillHasItsOwnName() throws IOException {
        byte[] json = """
                {"empty":{"dtype":"F32","shape":[0],"data_offsets":[0,0]}}
                """.getBytes(StandardCharsets.UTF_8);
        var data = ByteBuffer.allocate(Long.BYTES + json.length).order(ByteOrder.LITTLE_ENDIAN);
        Path file = Files.write(dir.resolve("empty.safetensors"), data.putLong(json.length).put(json).array());
        var report = importer(file).ingestAll();
        assertThat(report.byModel().values()).isNotEmpty().allSatisfy(model -> {
            assertThat(model.tensorCount()).isEqualTo(1);
            assertThat(model.projections()).containsOnlyKeys("empty");
            assertThat(model.neuronCount()).isZero();
        });
        assertThatThrownBy(importer(file, file)::ingestAll).isInstanceOf(SafetensorsReader.DuplicateTensorName.class);
    }

    @Test
    void equalDtypesDoNotCollapseNamesOrCitations() throws IOException {
        Path file = shard("mixed", "block.a", "block.b");
        var reader = new SafetensorsReader();
        var header = reader.readHeader(file);
        try (var ch = FileChannel.open(file)) {
            var second = reader.loadTensor(ch, header, "block.b");
            assertThat(second.dtype()).isEqualTo("F32");
            assertThat(second.name()).isEqualTo("block.b");
            assertThat(second.data()).containsExactly(4, 5, 6, 7);
        }
        var report = importer(file, shard("more", "block.c")).ingestAll();
        assertThat(report.byModel()).hasSizeGreaterThan(1);
        for (var model : report.byModel().values()) {
            assertThat(model.isOk()).isTrue();
            assertThat(model.tensorCount()).isEqualTo(3);
            assertThat(model.projections()).containsOnlyKeys("block.a", "block.b", "block.c");
            model.projections().forEach((name, projection) -> {
                assertThat(projection.sourceTensor()).isEqualTo(name);
                assertThat(projection.citation()).contains(name);
            });
            assertThat(model.allNeurons().size()).isEqualTo(model.neuronCount());
        }
    }

    @Test
    void legacyHeaderPaddingDoesNotMoveThePayloadOrHideAnotherObject() throws IOException {
        Path file = shard("legacy", "item");
        var src = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        int headerSize = Math.toIntExact(src.getLong());
        var padded = ByteBuffer.allocate(src.capacity() + 4).order(ByteOrder.LITTLE_ENDIAN);
        padded.putLong(headerSize + 4L).put(src.array(), 8, headerSize).putInt(0)
                .put(src.array(), 8 + headerSize, 16);
        Files.write(file, padded.array());
        var reader = new SafetensorsReader();
        var header = reader.readHeader(file);
        try (var ch = FileChannel.open(file)) {
            assertThat(reader.loadTensor(ch, header, "item").data()).containsExactly(0, 1, 2, 3);
        }
        padded.put(8 + headerSize + 2, (byte) '{').put(8 + headerSize + 3, (byte) '}');
        Files.write(file, padded.array());
        assertThatThrownBy(() -> reader.readHeader(file)).isInstanceOf(IOException.class);
    }

    @Test
    void duplicateInOneHeaderCannotOverwriteTheFirstTensor() throws IOException {
        var reader = new SafetensorsReader();
        for (String alias : List.of("a", "\\u0061")) {
            Path file = shard("duplicate", "a", alias);
            assertThatThrownBy(() -> reader.readHeader(file)).hasMessageContaining("Duplicate tensor name");
        }
    }

    @Test
    void escapedCharactersBelongToTheOriginalName() throws IOException {
        Path file = shard("escaped", "key\\\"name", "unit.\\u03b1");
        assertThat(new SafetensorsReader().readHeader(file).tensorNames()).containsExactly("key\"name", "unit.α");
    }

    @Test
    void duplicateAcrossShardsIsAnExplicitError() throws IOException {
        WeightImporter pipeline = importer(shard("first", "left"), shard("next", "right", "left"));
        assertThatThrownBy(pipeline::ingestAll).hasMessageContaining("Duplicate tensor name").hasMessageContaining("left");
    }

    @Test
    void resourceReturnsAnExplicitDuplicateRejection() throws IOException {
        WeightImporter pipeline = importer(shard("first", "same"), shard("second", "same"));
        var resource = new ImportResource() {
            @Override WeightImporter importer() { return pipeline; }
        };
        try (var response = resource.importAll()) {
            assertThat(response.getStatus()).isEqualTo(422);
            var payload = (java.util.Map<?, ?>) response.getEntity();
            assertThat(payload.get("code")).isEqualTo("duplicate_tensor_name");
            assertThat(payload.get("status")).isEqualTo("error");
            assertThat(payload.get("message")).isEqualTo("Duplicate tensor name: same");
        }
    }
}
