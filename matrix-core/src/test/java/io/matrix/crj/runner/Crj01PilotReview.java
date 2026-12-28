package io.matrix.crj.runner;

import com.fasterxml.jackson.databind.JsonNode;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.crj.runner.Crj01EvaluationReview.Manifest;
import io.matrix.crj.runner.Crj01EvaluationReview.Pin;
import io.matrix.crj.runner.Crj01EvaluationReview.Receipt;
import io.matrix.crj.runner.Crj01PartitionReview.History;
import io.matrix.crj.runner.Crj01PartitionReview.Item;
import io.matrix.crj.runner.Crj01PartitionReview.Previous;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.acquisition.DocumentFormat;
import io.matrix.knowledge.acquisition.DocumentImporter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Private, evaluator-side cross-check of a CRJ-01 pilot. The public record
 * reader stays independent and has no path to the private inputs. Nothing
 * here runs a solver, publishes a freeze or proves the roles are isolated.
 */
public final class Crj01PilotReview {
    private Crj01PilotReview() {}

    record Dataset(String datasetVersion, long generatorSeed, String workspaceId,
                   Map<Previous, History> exclusions, List<Item> cases) {}
    record Document(String name, String language, String digest, byte[] bytes) {}
    record Result(boolean consistent, List<String> issues) {
        Result { issues = List.copyOf(issues); }
    }

    /** Both directories belong to the evaluator. The scratch path must not exist. */
    public static void main(String[] args) {
        if (args.length != 2) throw new IllegalArgumentException("expected input and fresh scratch path");
        Result result;
        try {
            result = inspect(Path.of(args[0]), Path.of(args[1]));
        } catch (RuntimeException failure) {
            throw new IllegalStateException("INVALID_INPUT");
        }
        if (!result.consistent()) throw new IllegalStateException(String.join(",", result.issues()));
        System.out.println("INPUTS_CONSISTENT_ONLY");
    }

    static Result inspect(Path input, Path scratch) {
        try {
            return verify(input.toRealPath(), scratch);
        } catch (IOException | NoSuchAlgorithmException | RuntimeException rejected) {
            // Parser errors can contain fragments of the private dataset.
            return reject("UNREADABLE_OR_INVALID_INPUT");
        }
    }

    private static Result verify(Path input, Path scratch) throws IOException, NoSuchAlgorithmException {
        var json = Crj01EvaluationReview.mapper();
        byte[] published = read(input.resolve("manifest.json"));
        var receipt = json.readValue(read(input.resolve("receipt.json")), Receipt.class);
        var record = Crj01EvaluationReview.inspect(published, receipt,
                Crj01FreezeRecord.checkLamp(new LampEnvironment()::probe));
        if (record.status() != Crj01EvaluationReview.Status.RECORD_CONSISTENT) return reject(record.reason());
        var manifest = json.readValue(published, Manifest.class);

        // Bind actual files, including opaque instrument sources. No supplied
        // code is evaluated. These are the bytes used below, not a second read.
        byte[] dataset = read(input.resolve("dataset.json"));
        byte[] corpus = read(input.resolve("corpus-manifest.json"));
        for (Pin pin : Pin.values()) {
            if (pin == Pin.DATASET) continue;
            byte[] artifact = switch (pin) {
                case FULL_FILE -> dataset;
                case THIRD_CORPUS_MANIFEST -> corpus;
                default -> read(input.resolve(pin.name()));
            };
            if (artifact.length == 0 || !matches(manifest, pin, artifact)) return reject("MISMATCH_" + pin);
        }
        JsonNode tree = json.readTree(dataset);
        if (!tree.path("cases").isArray()) return reject("INVALID_CASES");
        byte[] compact = (json.writeValueAsString(tree.get("cases")) + "\n").getBytes(StandardCharsets.UTF_8);
        if (!matches(manifest, Pin.DATASET, compact)) return reject("MISMATCH_DATASET");
        Dataset split = json.treeToValue(tree, Dataset.class);
        if (!manifest.datasetVersion().equals(split.datasetVersion())
                || manifest.generatorSeed() != split.generatorSeed() || split.workspaceId().isBlank()) {
            return reject("WRONG_DATASET_IDENTITY");
        }

        List<Document> documents = documents(input, json.readTree(corpus));
        if (documents.isEmpty()) return reject("INVALID_CORPUS");
        Path parent = scratch.toAbsolutePath().getParent().toRealPath();
        if (parent.startsWith(input)) return reject("SCRATCH_INSIDE_INPUT");
        Path fresh = Files.createDirectory(scratch,
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        Map<String, byte[]> bytes = new LinkedHashMap<>();
        try (var store = new KnowledgeStore(fresh.resolve("workspace.sqlite"))) {
            var importer = new DocumentImporter(store);
            for (Document doc : documents) {
                Path copy = Files.write(fresh.resolve(doc.digest()), doc.bytes(), StandardOpenOption.CREATE_NEW);
                var source = importer.importDocument(split.workspaceId(), copy, doc.name(), doc.language()).source();
                if (!source.contentHash().equals(doc.digest()) || !source.filename().equals(doc.name())) {
                    return reject("IMPORT_MISMATCH");
                }
                bytes.put(doc.digest(), doc.bytes());
            }
            var report = Crj01PartitionReview.inspect(split.cases(), split.exclusions(),
                    store.exportWorkspace(split.workspaceId()), bytes);
            return new Result(report.issues().isEmpty(), report.issues().stream().map(Enum::name).toList());
        }
    }

    private static List<Document> documents(Path input, JsonNode manifest) throws IOException, NoSuchAlgorithmException {
        var entries = manifest.path("entries");
        if (!entries.isArray()) return List.of();
        var result = new ArrayList<Document>();
        var names = new HashSet<String>();
        var digests = new HashSet<String>();
        for (var entry : entries) {
            for (String field : List.of("file", "format", "language", "licence", "licenceUrl",
                    "attribution", "sourceUrl", "revision", "accessedAt", "sha256")) {
                if (!entry.path(field).isTextual() || entry.get(field).textValue().isBlank()) return List.of();
            }
            String file = entry.get("file").textValue();
            String digest = entry.get("sha256").textValue();
            var format = DocumentFormat.of(file);
            if (file.contains("/") || file.contains("\\") || !names.add(file)
                    || format == null || !format.name().equals(entry.get("format").textValue())
                    || !digest.matches("[0-9a-f]{64}") || !digests.add(digest)) return List.of();
            // The original name is only a label. The content address is the only file path.
            byte[] content = read(input.resolve(digest));
            if (content.length == 0 || !entry.path("bytes").isIntegralNumber()
                    || !entry.get("bytes").canConvertToLong() || entry.get("bytes").longValue() != content.length
                    || !Crj01FreezeRecord.sha256(content).equals(digest)) return List.of();
            result.add(new Document(file, entry.get("language").textValue(), digest, content));
        }
        return result;
    }

    private static byte[] read(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("missing file");
        int limit = Math.toIntExact(DocumentImporter.MAXIMUM_DOCUMENT_BYTES);
        if (Files.size(path) > limit) throw new IOException("file too large");
        try (var stream = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = stream.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IOException("file too large");
            return bytes;
        }
    }

    private static boolean matches(Manifest plan, Pin pin, byte[] value) throws NoSuchAlgorithmException {
        return Crj01FreezeRecord.sha256(value).equals(plan.sha256().get(pin));
    }

    private static Result reject(String issue) {
        return new Result(false, List.of(issue));
    }
}
