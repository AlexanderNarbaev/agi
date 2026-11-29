package io.matrix.crj.closure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.knowledge.Derivation;
import io.matrix.knowledge.DerivationStatus;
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
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * CRJ-01 / EPISTEMIC-CLOSURE — the <b>theory</b> family: the locked theory and the
 * independently authored cases over it.
 *
 * <p><b>Who wrote this.</b> The theory was written and hashed by an independent author
 * <b>before</b> any case author started, so a case author cannot shape the structure its cases
 * answer over. The cases were written by <b>two further independent authors</b>, each given the
 * case contract, the structure contract and the locked theory — no implementation, no instrument,
 * no pre-registration, no other author's file. The files are read <b>as they are on disk</b>: this
 * reader adds nothing of its own.</p>
 *
 * <p><b>Why the theory family is a separate reader.</b> Its unit is an <b>atom</b> and not a
 * sentence, and its cases name atoms where the document family's cases name sentences in
 * corpus files. The two families are not interchangeable, and the milestone's own report says so
 * (§4.2 and amendment A4): the document family's {@code INVALIDATED} is computed against the
 * workspace's <b>live claims</b>, and the exact-entailment family's against the workspace's
 * <b>own recorded verdict</b>.</p>
 *
 * <p><b>What the theory's rules become.</b> A {@link Derivation} record with the status
 * {@link DerivationStatus#NOT_DERIVED} — the workspace <b>holds</b> the rule; it does not hold a
 * verdict about it. A rule the workspace records as {@code DERIVED_INVALID} is a rule the
 * workspace has already <b>taken back</b>, and the exact-entailment derivation treats that as a
 * broken account. The locked theory records no verdict, so every rule of it is a route.</p>
 */
public final class Crj01TheoryCases {

    /** The directory the independent case authors wrote into. */
    public static final String AUTHORS = "docs-v2/engineering/evidence/crj01-closure/case-authors";

    /** The locked theory — written and hashed before any case author started. */
    public static final String THEORY =
            "docs-v2/engineering/evidence/crj01-closure/theories/hxt.json";

    /** The family this reader takes: the theory family. */
    public static final String FAMILY = "theory";

    /** The parser the authors' files are read with. */
    private static final ObjectMapper JSON = JsonMapper.builder().build();

    /** The instant the recorded rules are recorded with — supplied, never read from a clock. */
    public static final String RECORDED_AT = "2026-11-29T00:00:00Z";

    private Crj01TheoryCases() {
    }

    /**
     * One theory-family case, as the independent author wrote it.
     *
     * @param id                      the case's identifier
     * @param assignment              the assignment the case was written under
     * @param slice                   the slice the case belongs to
     * @param condition               the case's condition
     * @param level                   the abstraction level the question was asked at
     * @param goal                    the atom the question must establish
     * @param question                the question
     * @param scope                   the atoms the scope carries
     * @param necessaryEvidence       the atoms the case names as the necessary evidence
     * @param alternativeSufficientSets the other sufficient sets the case names
     * @param expected                the outcome the case expects
     * @param note                    the author's own reasoning
     */
    public record TheoryCase(
            String id,
            String assignment,
            String slice,
            String condition,
            String level,
            String goal,
            String question,
            List<String> scope,
            List<String> necessaryEvidence,
            List<List<String>> alternativeSufficientSets,
            String expected,
            String note) {
    }

    /**
     * Reads the theory-family cases.
     *
     * @return the cases, in the order the author files name them
     * @throws IOException when the authors' directory or one of its files cannot be read
     */
    public static List<TheoryCase> read() throws IOException {
        List<TheoryCase> cases = new ArrayList<>();
        for (Path path : authorFiles()) {
            Map<String, Object> document = readDocument(path);
            if (!FAMILY.equals(String.valueOf(document.get("family")))) {
                continue;
            }
            String assignment = String.valueOf(document.get("assignment"));
            for (Object entry : list(document.get("cases"))) {
                Map<String, Object> map = asMap(entry);
                cases.add(new TheoryCase(
                        text(map.get("id")),
                        assignment,
                        text(map.get("slice")),
                        text(map.get("condition")),
                        text(map.get("level")),
                        text(map.get("goal")),
                        text(map.get("question")),
                        strings(map.get("scope")),
                        strings(map.get("necessaryEvidence")),
                        alternatives(map.get("alternativeSufficientSets")),
                        text(map.get("expected")),
                        text(map.get("note"))));
            }
        }
        return List.copyOf(cases);
    }

    /**
     * The recorded rules of the locked theory.
     *
     * <p><b>Why the status is {@code NOT_DERIVED}.</b> The locked theory records the rules and
     * nothing else — its own contract has no facts field and no verdict field. The workspace
     * therefore <b>holds</b> the rules; it holds no verdict about them. A rule recorded as
     * {@code DERIVED_INVALID} would be a rule the workspace had already taken back, and the
     * theory records none.</p>
     *
     * @return the rules, in the order the theory names them
     * @throws IOException when the theory cannot be read
     */
    public static List<Derivation> rules() throws IOException {
        Map<String, Object> document = readDocument(RepositoryPaths.root().resolve(THEORY));
        List<Derivation> rules = new ArrayList<>();
        for (Object entry : list(document.get("rules"))) {
            Map<String, Object> map = asMap(entry);
            String id = text(map.get("id"));
            rules.add(new Derivation("der-" + id, "hxt-theory-workspace", id,
                    "the rule " + id, Derivation.Connective.AND, text(map.get("conclusion")),
                    strings(map.get("premises")), DerivationStatus.NOT_DERIVED, RECORDED_AT));
        }
        return List.copyOf(rules);
    }

    /**
     * The atoms of the locked theory.
     *
     * @return the atom identifiers, in the order the theory names them
     * @throws IOException when the theory cannot be read
     */
    public static List<String> atoms() throws IOException {
        Map<String, Object> document = readDocument(RepositoryPaths.root().resolve(THEORY));
        List<String> atoms = new ArrayList<>();
        for (Object entry : list(document.get("atoms"))) {
            atoms.add(text(asMap(entry).get("id")));
        }
        return List.copyOf(atoms);
    }

    /**
     * The provenance of the theory family: the digest of every author file, the digest of the
     * locked theory, and what each author recorded about its own independence.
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
                assignment.put("file", name);
                assignment.put("sha256", digest);
                assignment.put("independence", document.get("independence"));
                assignment.put("notes", document.get("notes"));
                assignments.add(assignment);
            }
            Map<String, String> theory = new LinkedHashMap<>();
            theory.put(THEORY, sha256(RepositoryPaths.root().resolve(THEORY)));
            provenance.put("caseAuthors", Collections.unmodifiableMap(caseAuthors));
            provenance.put("theory", Collections.unmodifiableMap(theory));
            provenance.put("assignments", List.copyOf(assignments));
        } catch (IOException e) {
            throw new IllegalStateException("the theory case set's provenance could not be read", e);
        }
        return Collections.unmodifiableMap(provenance);
    }

    /**
     * The author files of the theory family, in the order the directory names them.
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
        return List.copyOf(files);
    }

    /**
     * A document, parsed.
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
            throw new IOException("the file " + path + " is not readable JSON", e);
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
     * @param raw the raw value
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
     * The alternative sufficient sets of a case.
     *
     * @param raw the raw value
     * @return the sets
     */
    private static List<List<String>> alternatives(Object raw) {
        List<List<String>> alternatives = new ArrayList<>();
        for (Object entry : list(raw)) {
            alternatives.add(strings(entry));
        }
        return List.copyOf(alternatives);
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
     * The digest map, sorted, for the retained artefacts.
     *
     * @return the digests, by path
     */
    public static Map<String, String> digests() {
        Map<String, String> digests = new TreeMap<>();
        try {
            digests.put(THEORY, sha256(RepositoryPaths.root().resolve(THEORY)));
            for (Path path : authorFiles()) {
                Map<String, Object> document = readDocument(path);
                if (!FAMILY.equals(String.valueOf(document.get("family")))) {
                    continue;
                }
                digests.put(AUTHORS + "/" + path.getFileName(), sha256(path));
            }
        } catch (IOException e) {
            throw new IllegalStateException("the theory family's digests could not be read", e);
        }
        return Collections.unmodifiableMap(digests);
    }
}
