package io.matrix.cli;

import io.matrix.MatrixTopCommand;
import io.matrix.imports.WeightSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Invoke the application command tree. All downloads and pair writes are local test doubles. */
class TrainOnAllPermissionsTest {
    @TempDir Path dir;
    private final List<String> actions = new ArrayList<>();
    private boolean duplicate;

    private int run(String... options) {
        TrainOnAllCommand command = new TrainOnAllCommand() {
            @Override WeightSource weightSource() {
                return new WeightSource() {
                    public String sourceId() { return "local"; }
                    public ProbeResult probe(String id) { throw new AssertionError("unexpected probe"); }
                    public DownloadResult download(String id, Path root) {
                        actions.add("download");
                        String field = "\"key\":{\"shape\":[1],\"dtype\":\"F32\",\"data_offsets\":[0,4]}";
                        byte[] meta = ("{" + field + (duplicate ? "," + field : "") + "}")
                                .getBytes(StandardCharsets.UTF_8);
                        var bytes = ByteBuffer.allocate(12 + meta.length).order(ByteOrder.LITTLE_ENDIAN);
                        bytes.putLong(meta.length).put(meta).putFloat(1);
                        try {
                            Path file = Files.write(root.resolve("model.safetensors"), bytes.array());
                            return new DownloadResult(id, root, List.of(file), bytes.capacity(), "fixture");
                        } catch (IOException e) {
                            throw new AssertionError(e);
                        }
                    }
                };
            }
            @Override int appendPairs() {
                actions.add("append");
                return 1;
            }
        };
        var cli = new CommandLine(new MatrixTopCommand(), new CommandLine.IFactory() {
            public <T> T create(Class<T> type) throws Exception {
                if (type == TrainOnAllCommand.class) return type.cast(command);
                return CommandLine.defaultFactory().create(type);
            }
        });
        assertThat(cli.getSubcommands()).containsKey("train-all");
        var args = new ArrayList<>(List.of("train-all", "--budget-mb", "512", "--model-dir", dir.toString()));
        args.addAll(List.of(options));
        return cli.execute(args.toArray(String[]::new));
    }

    @Test
    void onlyTheTrainingInvocationSuppressesBackgroundWork() {
        assertThat(MatrixTopCommand.isTrainingCommand(null)).isFalse();
        assertThat(MatrixTopCommand.isTrainingCommand(new String[0])).isFalse();
        assertThat(MatrixTopCommand.isTrainingCommand(new String[]{"demo", "train-all"})).isFalse();
        assertThat(MatrixTopCommand.isTrainingCommand(new String[]{"train-all", "--help"})).isTrue();
    }

    @Test
    void rejectIncompleteGrantsBeforeEitherOperation() {
        assertThat(run()).isEqualTo(2);
        assertThat(run("--allow-download")).isEqualTo(2);
        assertThat(run("--allow-write-pairs")).isEqualTo(2);
        assertThat(run("--weights-only", "--allow-write-pairs")).isEqualTo(2);
        assertThat(run("--pairs-only", "--allow-download")).isEqualTo(2);
        assertThat(run("--pairs-only", "--weights-only", "--allow-download", "--allow-write-pairs")).isEqualTo(2);
        assertThat(actions).isEmpty();
        assertThat(dir).isEmptyDirectory();
    }

    @Test
    void eachLimitedModeUsesOnlyItsOwnPermission() {
        assertThat(run("--pairs-only", "--allow-write-pairs")).isZero();
        assertThat(actions).containsExactly("append");
        assertThat(run("--weights-only", "--allow-download")).isZero();
        assertThat(actions).containsExactly("append", "download");
    }

    @Test
    void fullModeIngestsBeforeAppendingAndPreservesExistingFiles() throws IOException {
        var old = Files.writeString(dir.resolve("model.safetensors"), "original");
        assertThat(run("--allow-download", "--allow-write-pairs")).isZero();
        assertThat(actions).containsExactly("download", "append");
        assertThat(Files.readString(old)).isEqualTo("original");
    }

    @Test
    void rejectionStopsTheSecondPhaseEvenWithBothPermissions() {
        duplicate = true;
        assertThat(run("--allow-download", "--allow-write-pairs")).isEqualTo(2);
        assertThat(actions).containsExactly("download");
    }
}
