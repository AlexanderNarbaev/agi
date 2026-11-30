package io.matrix.crj.microworld;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / WORLD-MODEL-REVISION — the reader of the FROZEN family catalogue.
 *
 * <p><b>What this is.</b> The catalogue was authored by an independent author who did not read
 * the world's hidden rule and did not read the oracle, and it was frozen — with its SHA-256 in
 * the evidence manifest — BEFORE the mechanism was implemented. This class turns the frozen
 * artefact into the production value objects: a {@link HypothesisSpace} per family, and the
 * reserved assignment of the evaluation split.</p>
 *
 * <p><b>What this is not.</b> It is not an instrument of the experiment: it reads a PRIOR, and a
 * prior is not evidence. The oracle is a separate class on purpose, and nothing in this file
 * knows what the world obeys.</p>
 *
 * <p>The catalogue is a DEV experimental input. It lives in the test tree because the wave that
 * uses it is a DEV wave, and it is tracked because a frozen artefact that is not in the tree
 * cannot be checked by anybody.</p>
 */
public final class WorldModelFamilyCatalogue {

    /** The classpath location of the first frozen catalogue. */
    public static final String RESOURCE = "/crj01-wmr/wmr-families-v1.json";

    /** The classpath location of the second frozen catalogue, when there is one. */
    public static final String RESOURCE_V2 = "/crj01-wmr/wmr-families-v2.json";

    private final String catalogueId;
    private final String catalogueVersion;
    private final String authoredAt;
    private final String baselineCommit;
    private final List<String> forbiddenSources;
    private final List<String> sourcesRead;
    private final String reservedAssignment;
    private final List<String> learningAssignments;
    private final String splitSelectionRule;
    private final String candidateConvention;
    private final String gainFormula;
    private final List<String> domainVariables;
    private final List<String> domainAssignmentKeys;
    private final List<Family> families;
    private final Map<String, Family> byId;
    private final List<String> catalogueVersions;

    private WorldModelFamilyCatalogue(List<JsonNode> roots) {
        JsonNode root = roots.get(0);
        this.catalogueId = text(root, "catalogue_id");
        this.catalogueVersion = text(root, "catalogue_version");
        this.authoredAt = text(root, "authored_at");
        this.baselineCommit = text(root, "baseline_commit");
        this.forbiddenSources = strings(root.get("forbidden_sources"));
        this.sourcesRead = strings(root.get("sources_read"));
        JsonNode split = root.get("split");
        if (split == null) {
            throw new IllegalStateException("the frozen catalogue carries no split");
        }
        this.reservedAssignment = text(split, "reserved_assignment");
        this.learningAssignments = strings(split.get("learning_assignments"));
        this.splitSelectionRule = text(split, "selection_rule");
        // The author's DECLARED INPUTS. They are recorded so that the independence claim
        // has content: the author was GIVEN the domain, the candidate convention and the
        // gain formula, and nothing else. A catalogue that declares no inputs would be a
        // catalogue whose independence cannot be checked at all.
        this.candidateConvention = text(root, "candidate_convention");
        this.gainFormula = text(root, "gain_formula");
        List<String> variables = strings(root.get("domain").get("variables"));
        List<String> keys = strings(root.get("domain").get("assignment_keys"));
        this.domainVariables = List.copyOf(variables);
        this.domainAssignmentKeys = List.copyOf(keys);
        List<Family> loaded = new ArrayList<>();
        List<String> versions = new ArrayList<>();
        for (JsonNode node : roots) {
            versions.add(text(node, "catalogue_version"));
            // Every catalogue of the same wave must declare the SAME split: the reserved
            // assignment is reserved once, and a second catalogue that reserved a different
            // one would be a second evaluation, not a second family.
            JsonNode otherSplit = node.get("split");
            if (otherSplit == null
                    || !text(otherSplit, "reserved_assignment").equals(reservedAssignment)
                    || !strings(otherSplit.get("learning_assignments"))
                            .equals(learningAssignments)) {
                throw new IllegalStateException("the frozen catalogue "
                        + text(node, "catalogue_version")
                        + " declares a different split; the reserved assignment is reserved "
                        + "once");
            }
            for (JsonNode family : node.get("families")) {
                loaded.add(readFamily(family, variables, keys));
            }
        }
        this.catalogueVersions = List.copyOf(versions);
        this.families = List.copyOf(loaded);
        Map<String, Family> index = new LinkedHashMap<>();
        for (Family family : loaded) {
            index.put(family.id(), family);
        }
        this.byId = Collections.unmodifiableMap(index);
    }

    private static Family readFamily(JsonNode node, List<String> variables, List<String> keys) {
        String id = text(node, "id");
        String version = text(node, "version");
        String selectionRule = text(node, "selection_rule");
        boolean usesVariableNames = node.path("uses_variable_names").asBoolean(false);
        String assumptions = text(node, "assumptions");
        String scope = text(node, "scope");
        List<RuleHypothesis> candidates = new ArrayList<>();
        for (JsonNode candidate : node.get("candidates")) {
            String candidateId = text(candidate, "id");
            String bits = text(candidate, "bits");
            String statement = text(candidate, "statement");
            if (bits.length() != keys.size()) {
                throw new IllegalStateException("the candidate " + candidateId + " has " + bits.length()
                        + " bits but the domain has " + keys.size() + " assignments");
            }
            Map<String, Boolean> table = new LinkedHashMap<>();
            for (int index = 0; index < keys.size(); index++) {
                table.put(keys.get(index), "1".equals(bits.substring(index, index + 1)));
            }
            candidates.add(new RuleHypothesis(candidateId, statement, table, 0, 0));
        }
        Map<String, Double> gains = new LinkedHashMap<>();
        JsonNode declared = node.get("declared_step0_gains");
        if (declared != null) {
            declared.fields().forEachRemaining(entry ->
                    gains.put(entry.getKey(), entry.getValue().asDouble()));
        }
        String uniqueMax = node.hasNonNull("declared_step0_unique_max")
                ? text(node, "declared_step0_unique_max") : null;
        HypothesisSpace space = new HypothesisSpace(variables, candidates);
        return new Family(id, version, selectionRule, usesVariableNames, assumptions, scope,
                List.copyOf(candidates), Collections.unmodifiableMap(gains), uniqueMax, space);
    }

    /** Reads every frozen catalogue of the wave from the classpath, in order. */
    public static WorldModelFamilyCatalogue load() {
        List<JsonNode> roots = new ArrayList<>();
        roots.add(readNode(RESOURCE));
        JsonNode second = readNodeIfPresent(RESOURCE_V2);
        if (second != null) {
            roots.add(second);
        }
        return new WorldModelFamilyCatalogue(roots);
    }

    private static JsonNode readNode(String resource) {
        JsonNode node = readNodeIfPresent(resource);
        if (node == null) {
            throw new IllegalStateException("the frozen catalogue " + resource + " is not on "
                    + "the classpath; a frozen artefact that cannot be read cannot be "
                    + "verified");
        }
        return node;
    }

    private static JsonNode readNodeIfPresent(String resource) {
        try (InputStream in = WorldModelFamilyCatalogue.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            return new ObjectMapper().readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("the frozen catalogue " + resource + " cannot be read", e);
        }
    }

    /** The versions of every frozen catalogue of the wave. */
    public List<String> catalogueVersions() {
        return catalogueVersions;
    }

    /** The identity of the catalogue. */
    public String catalogueId() {
        return catalogueId;
    }

    /** The version of the catalogue. */
    public String catalogueVersion() {
        return catalogueVersion;
    }

    /** When the catalogue was authored. */
    public String authoredAt() {
        return authoredAt;
    }

    /** The commit the catalogue was authored against. */
    public String baselineCommit() {
        return baselineCommit;
    }

    /** The sources the author was forbidden to read. */
    public List<String> forbiddenSources() {
        return forbiddenSources;
    }

    /** The sources the author says it read. */
    public List<String> sourcesRead() {
        return sourcesRead;
    }

    /** The convention the author was given for naming a candidate. */
    public String candidateConvention() {
        return candidateConvention;
    }

    /** The formula the author was given for the information gain. */
    public String gainFormula() {
        return gainFormula;
    }

    /** The variables the author was given. */
    public List<String> domainVariables() {
        return domainVariables;
    }

    /** The assignment keys the author was given. */
    public List<String> domainAssignmentKeys() {
        return domainAssignmentKeys;
    }

    /** The assignment reserved for the evaluation, in the canonical key form. */
    public String reservedAssignment() {
        return reservedAssignment;
    }

    /** The assignments the learner may use. */
    public List<String> learningAssignments() {
        return learningAssignments;
    }

    /** The rule that chose the reserved assignment. */
    public String splitSelectionRule() {
        return splitSelectionRule;
    }

    /** Every family in the catalogue. */
    public List<Family> families() {
        return families;
    }

    /** One family of the catalogue, by its identity. */
    public Family family(String id) {
        Family family = byId.get(id);
        if (family == null) {
            throw new IllegalArgumentException("the frozen catalogue holds no family " + id
                    + "; it holds " + byId.keySet());
        }
        return family;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return "";
        }
        return value.asText();
    }

    private static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        if (node == null) {
            return out;
        }
        node.forEach(entry -> out.add(entry.asText()));
        return out;
    }

    /**
     * One family of the frozen catalogue.
     *
     * @param id                 the family's identity
     * @param version            the family's version
     * @param selectionRule      the rule that picked the candidates, in prose
     * @param usesVariableNames  whether the rule depends on what the variable NAMES suggest
     * @param assumptions        what the family assumes about the world
     * @param scope              what the family covers and what it does not
     * @param candidates         the candidates, as production truth tables
     * @param declaredStep0Gains the gains the author declared for the first step
     * @param declaredStep0UniqueMax the assignment the author declared to be the unique maximum
     * @param space              the production hypothesis space the family builds
     */
    public record Family(String id, String version, String selectionRule,
                         boolean usesVariableNames, String assumptions, String scope,
                         List<RuleHypothesis> candidates, Map<String, Double> declaredStep0Gains,
                         String declaredStep0UniqueMax, HypothesisSpace space) {
    }
}
