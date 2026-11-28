package io.matrix.crj.answer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.testsupport.RepositoryPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / ANSWER-NECESSITY — the DEV case set, as four INDEPENDENT case authors wrote it.
 *
 * <p><b>Who wrote this.</b> Four separately commissioned DSH case-author subagents, each given
 * <b>only</b> the case contract ({@code docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md}) and
 * the corpus and structure of its own domain: four questions each, no implementation, no
 * instrument, no previous case set, no pre-registration, no governance document, and no access to
 * each other's files. The corpus itself was written by two further independent authors, under
 * their own contract and <b>before</b> the cases, so that the corpus was not shaped to flatter a
 * rule.</p>
 *
 * <p><b>What a case carries.</b> The <b>necessary set</b> — the minimal set of corpus sentences a
 * correct answer must stand on — the <b>alternative sufficient sets</b>, the sentences the answer
 * does <b>not</b> rest on, the sentences the workspace takes back, the dispositions that count as
 * correct, whether the workspace can answer the case at all, and the condition the case exists
 * for. None of these is ever read by an arm: they are read only to score what an arm did.</p>
 *
 * <p><b>Why the gold is named by PROPOSITION and not by claim id.</b> A production claim id is
 * derived from the workspace as well as from the content, so the same sentence imported into two
 * workspaces yields two different ids — and the grid's conditions build more than one view of the
 * same corpus. The proposition is the stable name, and the claim id is resolved in the workspace
 * the answer came from.</p>
 */
public final class Crj01AnswerCases {

    /** The case set, as the four independent authors and the assembler wrote it. */
    public static final String CASES = "docs-v2/engineering/CRJ-01-ANSWER-DEV-CASES.json";

    /**
     * One piece of evidence: a sentence of the corpus, and the file it came from.
     *
     * @param corpusFile the file the sentence is in
     * @param proposition the sentence, byte for byte
     */
    public record Evidence(String corpusFile, String proposition) {
    }

    /**
     * One case of the case set.
     *
     * @param id                  the case's id
     * @param domain              the domain the case belongs to
     * @param slice               the slice the case belongs to
     * @param condition           the condition the case exists for
     * @param level               the abstraction level the case is asked at
     * @param question            the question
     * @param answerable          whether the workspace holds the evidence the question needs
     * @param necessaryEvidence   the minimal set of sentences a correct answer must stand on
     * @param alternativeSufficientSets the other sets that would carry a correct answer
     * @param incidentalEvidence  the sentences the answer does NOT rest on
     * @param retractedEvidence   the sentences the workspace takes back
     * @param allowedDispositions the dispositions that count as correct
     * @param corroboration       the corroboration condition
     * @param contradiction       the contradiction condition
     * @param note                why the case exists
     * @param assignment          the assignment the case was written under
     */
    public record Case(String id, String domain, String slice, String condition, String level,
            String question, boolean answerable, List<Evidence> necessaryEvidence,
            List<List<Evidence>> alternativeSufficientSets, List<Evidence> incidentalEvidence,
            List<Evidence> retractedEvidence, List<String> allowedDispositions,
            String corroboration, String contradiction, String note, String assignment) {

        public Case {
            necessaryEvidence = List.copyOf(
                    necessaryEvidence == null ? List.of() : necessaryEvidence);
            List<List<Evidence>> alternatives = new ArrayList<>();
            for (List<Evidence> alternative : alternativeSufficientSets == null
                    ? List.<List<Evidence>>of() : alternativeSufficientSets) {
                alternatives.add(List.copyOf(alternative == null ? List.of() : alternative));
            }
            alternativeSufficientSets = List.copyOf(alternatives);
            incidentalEvidence = List.copyOf(incidentalEvidence == null ? List.of() : incidentalEvidence);
            retractedEvidence = List.copyOf(retractedEvidence == null ? List.of() : retractedEvidence);
            allowedDispositions = List.copyOf(
                    allowedDispositions == null ? List.of() : allowedDispositions);
        }
    }

    /**
     * One domain of the case set.
     *
     * @param id            the domain's id
     * @param subject       the subject the domain is about
     * @param files         the corpus files of the domain
     * @param declaredScope the files a competence about the domain declares it is about
     */
    public record Domain(String id, String subject, List<String> files, List<String> declaredScope) {

        public Domain {
            files = List.copyOf(files == null ? List.of() : files);
            declaredScope = List.copyOf(declaredScope == null ? List.of() : declaredScope);
        }
    }

    /**
     * The whole case set.
     *
     * @param cases      the cases
     * @param domains    the domains
     * @param provenance the record of how the case set was made
     * @param author     the record of who wrote it
     */
    public record CaseSet(List<Case> cases, List<Domain> domains, Map<String, Object> provenance,
            Map<String, Object> author) {

        public CaseSet {
            cases = List.copyOf(cases == null ? List.of() : cases);
            domains = List.copyOf(domains == null ? List.of() : domains);
            provenance = Map.copyOf(provenance == null ? Map.of() : provenance);
            author = Map.copyOf(author == null ? Map.of() : author);
        }

        /**
         * The cases of one domain and one slice.
         *
         * @param domain the domain
         * @param slice  the slice
         * @return the cases, in the order the case set names them
         */
        public List<Case> slice(String domain, String slice) {
            List<Case> selected = new ArrayList<>();
            for (Case testCase : cases) {
                if (testCase.domain().equals(domain) && testCase.slice().equals(slice)) {
                    selected.add(testCase);
                }
            }
            return selected;
        }

        /**
         * The domain of a given id.
         *
         * @param id the domain's id
         * @return the domain, or null when the case set does not carry it
         */
        public Domain domain(String id) {
            for (Domain domain : domains) {
                if (domain.id().equals(id)) {
                    return domain;
                }
            }
            return null;
        }
    }

    private Crj01AnswerCases() {
    }

    /**
     * Reads the case set.
     *
     * <p><b>The environment override.</b> {@code CRJ01_ANSWER_CASES} names a different case set.
     * It exists so that the machinery can be exercised against a THROWAWAY case set without
     * touching the authors' file: the measurement's own artefacts must never be produced from a
     * case set that is not the authors'.</p>
     *
     * @return the case set
     * @throws IOException when the case set cannot be read
     */
    public static CaseSet read() throws IOException {
        String override = System.getenv("CRJ01_ANSWER_CASES");
        Path path = override == null || override.isBlank()
                ? RepositoryPaths.root().resolve(CASES)
                : Path.of(override);
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("the DEV case set " + CASES + " is not present");
        }
        ObjectMapper json = JsonMapper.builder().build();
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = json.readValue(Files.readString(path, StandardCharsets.UTF_8),
                Map.class);
        List<Case> cases = new ArrayList<>();
        for (Object entry : (List<?>) parsed.get("cases")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) entry;
            cases.add(new Case(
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
                    text(map.get("assignment"))));
        }
        List<Domain> domains = new ArrayList<>();
        for (Object entry : (List<?>) parsed.get("domains")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) entry;
            domains.add(new Domain(
                    text(map.get("id")),
                    text(map.get("subject")),
                    strings(map.get("files")),
                    strings(map.get("declaredScope"))));
        }
        return new CaseSet(cases, domains, mapOf(parsed.get("provenance")),
                mapOf(parsed.get("author")));
    }

    /**
     * The alternative sufficient sets of a case.
     *
     * @param raw the raw list
     * @return the sets
     */
    private static List<List<Evidence>> alternatives(Object raw) {
        List<List<Evidence>> alternatives = new ArrayList<>();
        if (!(raw instanceof List<?> list)) {
            return alternatives;
        }
        for (Object entry : list) {
            alternatives.add(evidence(entry));
        }
        return alternatives;
    }

    /**
     * The evidence list of a case.
     *
     * @param raw the raw list
     * @return the evidence
     */
    private static List<Evidence> evidence(Object raw) {
        List<Evidence> evidence = new ArrayList<>();
        if (!(raw instanceof List<?> list)) {
            return evidence;
        }
        for (Object entry : list) {
            if (entry instanceof Map<?, ?> map) {
                evidence.add(new Evidence(text(map.get("corpusFile")),
                        text(map.get("proposition"))));
            }
        }
        return evidence;
    }

    /**
     * A map field of the document.
     *
     * @param raw the raw value
     * @return the map
     */
    private static Map<String, Object> mapOf(Object raw) {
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
        if (raw instanceof List<?> list) {
            for (Object entry : list) {
                values.add(text(entry));
            }
        }
        return values;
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
}
