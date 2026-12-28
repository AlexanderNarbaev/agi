package io.matrix.crj.runner;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Writes an unreviewed DEV draft in the build tree. Existing freezes are immutable inputs. */
class Crj01FreezeRecordPublisherTest {

    /** The record the publisher writes. */
    private static final String OUT = "CRJ-01-FREEZE-RECORD.json";

    @Test
    @DisplayName("the DEV digest draft stays outside the retained evidence")
    void writeOnlyAnUnreviewedDraft() throws Exception {
        // the roles are PLACEHOLDERS: a machine cannot name a person, and the protocol
        // binds the reviewer to publish the record before the first arm run
        Crj01FreezeRecord.Record record = Crj01FreezeRecord.compute(RepositoryPaths.root(),
                "docs-v2/engineering/CRJ-01-DEV-SPLIT.json", 20261121L,
                "UNNAMED — the case author, to be filled by the reviewer",
                "UNNAMED — the freezing reviewer, to be filled by the reviewer");

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("artefact", OUT);
        document.put("protocol", "docs-v2/engineering/CRJ-01-PROTOCOL.md §5.5 (the fields) and "
                + "§5.6 (the freeze procedure)");
        document.put("status", "DEV ONLY / NOT FROZEN. Reviewed material cannot become sealed.");
        document.put("fields", record.fields());

        ObjectMapper json = JsonMapper.builder().build();
        Path out = Crj01FreezeRecord.draft(RepositoryPaths.root(), OUT);
        assertThat(out.normalize().startsWith(RepositoryPaths.root().resolve("matrix-core/build"))).isTrue();
        Files.createDirectories(out.getParent());
        Files.writeString(out, json.writerWithDefaultPrettyPrinter().writeValueAsString(document)
                + "\n", StandardCharsets.UTF_8);

        assertThat(out).as("the freeze record").exists();
        @SuppressWarnings("unchecked")
        Map<String, Object> written = json.readValue(Files.readString(out, StandardCharsets.UTF_8),
                Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> fields = (Map<String, Object>) written.get("fields");
        assertThat(fields).as("the record's fields").isNotEmpty();
        assertThat(fields).containsKey("dataset.sha256");
        assertThat(fields).containsKey("branchSha");
        assertThat(fields).containsKey("instrumentCrosscheck");
        System.out.println("[CRJ-01] DEV draft " + out);
        System.out.println("[CRJ-01] the dataset's digest: " + fields.get("dataset.sha256"));
        System.out.println("[CRJ-01] the branch SHA: " + fields.get("branchSha"));
    }
}
