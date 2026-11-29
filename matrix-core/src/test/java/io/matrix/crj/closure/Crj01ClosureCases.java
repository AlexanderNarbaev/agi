package io.matrix.crj.closure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.crj.answer.Crj01AnswerCases;
import io.matrix.testsupport.RepositoryPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the closure case set, as the independent case authors wrote it.
 *
 * <p><b>Who wrote this.</b> Separate DSH case-author subagents, each given <b>only</b> the case
 * contract ({@code docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-CASE-CONTRACT.md}), the
 * structure contract and the corpus of the assigned domain — no implementation, no instrument, no
 * pre-registration, no other author's file. The <b>structure</b> was written and hashed by a
 * further independent author <b>before</b> any question author started, so a question author
 * cannot shape the structure it answers over. The files are read <b>as they are on disk</b>:
 * this reader adds nothing of its own, and the digests it records are the digests of the
 * authors' bytes.</p>
 *
 * <p><b>Why the reader exists at all.</b> The prior milestone's instrument expected a case set
 * that had already been assembled, and its assembler was a separate script. This milestone reads
 * the <b>authors' files directly</b>, so that the measurement cannot be produced from a case set
 * that was assembled by the implementer: what is measured is what the independent authors
 * wrote.</p>
 *
 * <p><b>Why the same record is used.</b> The grid of the prior milestone — which this milestone
 * <b>reuses</b> rather than rewrites — reads
 * {@link io.matrix.crj.answer.Crj01AnswerCases.Case}. The closure cases are turned into that
 * record here, and nothing else is changed: the oracle, the arms and the cost phases are the
 * prior milestone's instrument, applied to a corpus whose recorded structure covers the
 * cases.</p>
 *
 * <p><b>What the corpus file name means.</b> The authors named the corpus file a proposition
 * came from, and the name is carried through unchanged: the oracle's notion of "the scope
 * carries the sentence" is a question about the scope's provenance, and the provenance is the
 * file the author named.</p>
 */
public final class Crj01ClosureCases {

    /** The directory the independent case authors wrote into. */
    public static final String AUTHORS = "docs-v2/engineering/evidence/crj01-closure/case-authors";

    /** The locked structure of the document family — the corpus's own recorded structure. */
    public static final String STRUCTURE =
            "matrix-core/src/test/resources/crj01-answer/hpx/structure.json";

    /** The corpus of the document family. */
    public static final String CORPUS = "matrix-core/src/test/resources/crj01-answer/hpx";

    /** The domain the document family's cases belong to. */
    public static final String DOMAIN = "hpx";

    /** The family this reader takes: the document family. */
    public static final String FAMILY = "document";

    /** The parser the authors' files are read with. */
    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private Crj01ClosureCases() {
    }

    /**
     * Reads the closure cases.
     *
     * <p><b>What is read.</b> Every {@code *.json} file under the authors' directory whose
     * top-level {@code family} is {@code document}. A file of another family — the theory
     * family, whose unit is an atom and not a sentence — is not this reader's business and is
     * passed over.</p>
     *
     * @return the cases, in the order the author files name them
     * @throws IOException when the authors' directory or one of its files cannot be read
     */
    public static List<Crj01AnswerCases.Case> read() throws IOException {
        List<Crj01AnswerCases.Case> cases = new ArrayList<>();
        for (Path path : authorFiles()) {
            Map<String, Object> document = readDocument(path);
            if (!FAMILY.equals(String.valueOf(document.get("family")))) {
                continue;
            }
            String assignment = String.valueOf(document.get("assignment"));
            for (Object entry : list(document.get("cases"))) {
                cases.add(caseOf(entry, assignment));
            }
        }
        return List.copyOf(cases);
    }

    /**
     * The provenance of the case set: the digest of every author file, the digest of the locked
     * structure, the digest of every corpus file, and what each author recorded about its own
     * independence.
     *
     * <p><b>Why the digests are here.</b> The case set is the oracle, and the oracle's bytes
     * are the independent authors' bytes. A reader who wants to know that the measurement was
     * made against the cases the authors wrote — and not against an edited copy — needs the
     * digests of both.</p>
     *
     * @return the provenance
     */
    public static Map<String, Object> provenance() {
        Map<String, Object> provenance = new LinkedHashMap<>();
        Map<String, String> caseAuthors = new LinkedHashMap<>();
        List<Map<String, Object>> assignments = new ArrayList<>();
        try {
            for (Path path : authorFiles()) {
                Map<String, Object> document = readDocument(path);
                String name = path.getFileName().toString();
                String digest = sha256(path);
                if (!FAMILY.equals(String.valueOf(document.get("family")))) {
                    continue;
                }
                caseAuthors.put(name, digest);
                Map<String, Object> assignment = new LinkedHashMap<>();
                assignment.put("assignment", document.get("assignment"));
                assignment.put("family", document.get("family"));
                assignment.put("domain", document.get("domain"));
                assignment.put("file", name);
                assignment.put("sha256", digest);
                assignment.put("independence", document.get("independence"));
                assignment.put("notes", document.get("notes"));
                assignments.add(assignment);
            }
            Map<String, String> structure = new LinkedHashMap<>();
            structure.put(STRUCTURE, sha256(RepositoryPaths.root().resolve(STRUCTURE)));
            provenance.put("caseAuthors", Collections.unmodifiableMap(caseAuthors));
            provenance.put("structure", Collections.unmodifiableMap(structure));
            provenance.put("corpus", Collections.unmodifiableMap(corpusDigests()));
            provenance.put("assignments", List.copyOf(assignments));
        } catch (IOException e) {
            throw new IllegalStateException("the closure case set's provenance could not be read", e);
        }
        return Collections.unmodifiableMap(provenance);
    }

    /**
     * The corpus files of the document family, as they are on disk.
     *
     * @return the file names, in the order the directory names them
     * @throws IOException when the corpus directory cannot be read
     */
    public static List<String> corpusFiles() throws IOException {
        List<String> files = new ArrayList<>();
        Path directory = RepositoryPaths.root().resolve(CORPUS);
        try (var entries = Files.list(directory)) {
            for (Path path : entries.sorted().toList()) {
                String name = path.getFileName().toString();
                if (Files.isRegularFile(path) && name.endsWith(".md")) {
                    files.add(name);
                }
            }
        }
        return List.copyOf(files);
    }

    /**
     * The scope a competence about the domain declares it is about: the corpus files the
     * independent authors named.
     *
     * <p><b>Why the declaration comes from the case set.</b> The declared scope is the
     * {@code DECLARED} scope strategy's boundary, and a boundary drawn by the implementer would
     * be a boundary drawn to flatter a rule. The authors named the corpus files their cases'
     * evidence lives in, and the union of those files is the declaration — a fact about the
     * case set and about nothing else.</p>
     *
     * @return the file names, in the order the corpus directory names them
     * @throws IOException when the case set or the corpus cannot be read
     */
    public static List<String> declaredFiles() throws IOException {
        Set<String> named = new LinkedHashSet<>();
        for (Crj01AnswerCases.Case testCase : read()) {
            for (Crj01AnswerCases.Evidence evidence : testCase.necessaryEvidence()) {
                named.add(evidence.corpusFile());
            }
            for (Crj01AnswerCases.Evidence evidence : testCase.incidentalEvidence()) {
                named.add(evidence.corpusFile());
            }
            for (Crj01AnswerCases.Evidence evidence : testCase.retractedEvidence()) {
                named.add(evidence.corpusFile());
            }
            for (List<Crj01AnswerCases.Evidence> alternative
                    : testCase.alternativeSufficientSets()) {
                for (Crj01AnswerCases.Evidence evidence : alternative) {
                    named.add(evidence.corpusFile());
                }
            }
        }
        List<String> corpus = corpusFiles();
        List<String> declared = new ArrayList<>();
        for (String file : corpus) {
            if (named.contains(file)) {
                declared.add(file);
            }
        }
        return declared.isEmpty() ? corpus : List.copyOf(declared);
    }

    /**
     * The author files, in the order the directory names them.
     *
     * @return the paths
     * @throws IOException when the authors' directory cannot be read
     */
    private static List<Path> authorFiles() throws IOException {
        Path directory = RepositoryPaths.root().resolve(AUTHORS);
        List<Path> files = new ArrayList<>();
        try (var entries = Files.list(directory)) {
            for (Path path : entries.sorted().toList()) {
                if (Files.isRegularFile(path) && path.getFileName().toString().endsWith(".json")) {
                    files.add(path);
                }
            }
        }
        return files;
    }

    /**
     * The digest of every corpus file of the document family.
     *
     * @return the digests, by the corpus file's name
     * @throws IOException when the corpus cannot be read
     */
    private static Map<String, String> corpusDigests() throws IOException {
        Map<String, String> digests = new TreeMap<>();
        Path directory = RepositoryPaths.root().resolve(CORPUS);
        try (var entries = Files.list(directory)) {
            for (Path path : entries.sorted().toList()) {
                if (Files.isRegularFile(path)) {
                    digests.put(path.getFileName().toString(), sha256(path));
                }
            }
        }
        return digests;
    }

    /**
     * One author's case, as the record the grid reads.
     *
     * @param entry      the author's case
     * @param assignment the assignment the case was written under
     * @return the case
     */
    private static Crj01AnswerCases.Case caseOf(Object entry, String assignment) {
        Map<String, Object> map = asMap(entry);
        return new Crj01AnswerCases.Case(
                text(map.get("id")),
                text(map.get("domain")),
                text(map.get("slice")),
                text(map.get("condition")),
                text(map.get("level")),
                text(map.get("question")),
                !Boolean.FALSE.equals(map.get("answerable")),
                evidence(map.get("necessaryEvidence")),
                alternatives(map.get("alternativeSufficientSets")),
                evidence(map.get("incidentalEvidence")),
                evidence(map.get("retractedEvidence")),
                strings(map.get("allowedDispositions")),
                text(map.get("corroboration")),
                text(map.get("contradiction")),
                text(map.get("note")),
                assignment);
    }

    /**
     * The evidence list of a case.
     *
     * @param raw the raw list
     * @return the evidence
     */
    private static List<Crj01AnswerCases.Evidence> evidence(Object raw) {
        List<Crj01AnswerCases.Evidence> evidence = new ArrayList<>();
        for (Object entry : list(raw)) {
            Map<String, Object> map = asMap(entry);
            evidence.add(new Crj01AnswerCases.Evidence(text(map.get("corpusFile")),
                    text(map.get("proposition"))));
        }
        return List.copyOf(evidence);
    }

    /**
     * The alternative sufficient sets of a case.
     *
     * @param raw the raw list
     * @return the sets
     */
    private static List<List<Crj01AnswerCases.Evidence>> alternatives(Object raw) {
        List<List<Crj01AnswerCases.Evidence>> alternatives = new ArrayList<>();
        for (Object entry : list(raw)) {
            alternatives.add(evidence(entry));
        }
        return List.copyOf(alternatives);
    }

    /**
     * A list of the document's own values.
     *
     * @param raw the raw value
     * @return the list
     */
    private static List<Object> list(Object raw) {
        if (raw instanceof List<?> list) {
            return List.copyOf(list);
        }
        return List.of();
    }

    /**
     * A map field of the document.
     *
     * @param raw the raw value
     * @return the map
     */
    private static Map<String, Object> asMap(Object raw) {
        Map<String, Object> values = new LinkedHashMap<>();
        if (raw instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                values.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return values;
    }

    /**
     * A list of strings.
     *
     * @param raw the raw list
     * @return the strings
     */
    private static List<String> strings(Object raw) {
        List<String> values = new ArrayList<>();
        for (Object entry : list(raw)) {
            values.add(text(entry));
        }
        return List.copyOf(values);
    }

    /**
     * A field, as a string.
     *
     * @param raw the raw value
     * @return the string, or null when the value is absent
     */
    private static String text(Object raw) {
        return raw == null ? null : String.valueOf(raw);
    }

    /**
     * One author's file, parsed.
     *
     * @param path the file
     * @return the document
     * @throws IOException when the file cannot be read or parsed
     */
    private static Map<String, Object> readDocument(Path path) throws IOException {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = JSON.readValue(Files.readString(path, StandardCharsets.UTF_8),
                    Map.class);
            return parsed;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("the author file " + path + " is not readable JSON", e);
        }
    }

    /**
     * The digest of a file's bytes.
     *
     * @param path the file
     * @return the digest
     * @throws IOException when the file cannot be read
     */
    private static String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(Files.readAllBytes(path));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }
}
