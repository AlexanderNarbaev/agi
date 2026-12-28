package io.matrix.cli;

import io.matrix.imports.SafetensorsReader;
import io.matrix.imports.WeightSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class TrainOnAllDuplicateTest {
    @Test
    void rejectionStopsTheCommandBeforeProbingOrTraining(@TempDir Path dir) {
        AtomicInteger downloads = new AtomicInteger();
        AtomicInteger probes = new AtomicInteger();
        WeightSource source = new WeightSource() {
            public String sourceId() { return "test"; }
            public ProbeResult probe(String id) {
                probes.incrementAndGet();
                return null;
            }
            public DownloadResult download(String id, Path root) {
                downloads.incrementAndGet();
                throw new SafetensorsReader.DuplicateTensorName("repeat");
            }
        };
        TrainOnAllCommand command = new TrainOnAllCommand() {
            @Override WeightSource weightSource() { return source; }
        };
        command.modelDir = dir.toString();
        command.budgetMb = 8192;
        command.allowDownload = true;
        command.allowWritePairs = true;
        assertThat(command.call()).isEqualTo(2);
        assertThat(downloads.get()).isOne();
        assertThat(probes.get()).isZero();
    }
}
