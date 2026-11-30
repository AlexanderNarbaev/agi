package io.matrix.crj.dwa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.microworld.HypothesisSpace;
import io.matrix.cognitive.microworld.RuleHypothesis;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the reader of the FROZEN family catalogue.
 *
 * <p><b>What this is.</b> The catalogue was authored by an independent author who did not
 * read either world's hidden rule and did not read the oracle, and it was frozen — with its
 * SHA-256 in the evidence manifest — BEFORE the mechanism was extended. This class turns the
 * frozen artefact into the production value objects: a {@link HypothesisSpace} per family.</p>
 *
 * <p><b>What it is not.</b> It is not an instrument of the experiment: it reads a PRIOR, and a
 * prior is not evidence. The oracle is a separate class on purpose, and nothing in this file
 * knows what any world obeys.</p>
 *
 * <p>The catalogue is a DEV experimental input. It lives in the test tree because the wave that
 * uses it is a DEV wave, and it is tracked because a frozen artefact that is not in the tree
 * cannot be checked by anybody.</p>
 */
public final class DwaFamilyCatalogue {

    /** The classpath location of the frozen catalogue. */
    public static final String RESOURCE = "/crj01-dwa/dwa-families-v1.json";

    private final String catalogueId;
    private final String catalogueVersion;
    private final String authorId;
    private final String authorKind;
    private final String authoredAt;
    private final String roleStatement;
    private final List<String> sourcesRead;
    private final List<String> forbiddenSources;
    private final String candidateConvention;
    private final String gainFormula;
    private final Map<String, Domain> domains;
    private final List<Family> families;

    /**
     * One world's domain: its variables and its canonical assignment keys.
     *
     * @param worldId the world's identity
     * @param variables the variables
     * @param assignmentKeys the canonical keys
     */
    public record Domain(String worldId, List<String> variables, List<String> assignmentKeys) {
    }

    /**
     * One family: the learner's PRIOR over a world's rules.
     *
     * @param id the family's identity
     * @param worldId the world the family is about
     * @param version the family's version
     * @param shapes the shapes whose full parameterisation the family contains
     * @param selectionRule the plain rule that selects its members
     * @param assumptions what the family assumes about the world
     * @param scope what the family claims to cover
     * @param candidates the candidates
     */
    public record Family(String id, String worldId, String version, List<String> shapes,
                          String selectionRule, String assumptions, String scope,
                          List<RuleHypothesis> candidates) {

        /**
         * The hypothesis space this family is.
         *
         * @param variables the world's variables
         * @return the space
         */
        public HypothesisSpace space(List<String> variables) {
            return new HypothesisSpace(variables, candidates);
        }
    }

    private DwaFamilyCatalogue(JsonNode root) {
        this.catalogueId = DwaWorldSpec.text(root, "catalogue_id");
        this.catalogueVersion = DwaWorldSpec.text(root, "catalogue_version");
        this.authorId = DwaWorldSpec.text(root, "author_id");
        this.authorKind = DwaWorldSpec.text(root, "author_kind");
        this.authoredAt = DwaWorldSpec.text(root, "authored_at");
        this.roleStatement = DwaWorldSpec.text(root, "role_statement");
        this.sourcesRead = DwaWorldSpec.strings(root.get("sources_read"));
        this.forbiddenSources = DwaWorldSpec.strings(root.get("forbidden_sources"));
        this.candidateConvention = DwaWorldSpec.text(root, "candidate_convention");
        this.gainFormula = DwaWorldSpec.text(root, "gain_formula");
        Map<String, Domain> byWorld = new LinkedHashMap<>();
        for (JsonNode domain : root.get("domains")) {
            String worldId = DwaWorldSpec.text(domain, "world_id");
            byWorld.put(worldId, new Domain(worldId, DwaWorldSpec.strings(domain.get("variables")),
                    DwaWorldSpec.strings(domain.get("assignment_keys"))));
        }
        this.domains = Map.copyOf(byWorld);
        List<Family> parsed = new ArrayList<>();
        for (JsonNode family : root.get("families")) {
            List<RuleHypothesis> candidates = new ArrayList<>();
            for (JsonNode candidate : family.get("candidates")) {
                Map<String, Boolean> table = new LinkedHashMap<>();
                JsonNode entries = candidate.get("truth_table");
                entries.fieldNames().forEachRemaining(
                        key -> table.put(key, entries.get(key).asBoolean()));
                candidates.add(new RuleHypothesis(DwaWorldSpec.text(candidate, "id"),
                        DwaWorldSpec.text(candidate, "statement"), table, 0, 0));
            }
            parsed.add(new Family(DwaWorldSpec.text(family, "id"),
                    DwaWorldSpec.text(family, "world_id"),
                    DwaWorldSpec.text(family, "version"),
                    DwaWorldSpec.strings(family.get("shapes")),
                    DwaWorldSpec.text(family, "selection_rule"),
                    DwaWorldSpec.text(family, "assumptions"),
                    DwaWorldSpec.text(family, "scope"),
                    List.copyOf(candidates)));
        }
        this.families = List.copyOf(parsed);
    }

    /**
     * Loads the frozen catalogue from the classpath.
     *
     * @return the catalogue
     */
    public static DwaFamilyCatalogue load() {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream stream = DwaFamilyCatalogue.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("the frozen catalogue " + RESOURCE
                        + " is not on the classpath");
            }
            return new DwaFamilyCatalogue(mapper.readTree(stream));
        } catch (IOException e) {
            throw new IllegalStateException("failed to read the frozen catalogue", e);
        }
    }

    /** The catalogue's identity. */
    public String catalogueId() {
        return catalogueId;
    }

    /** The catalogue's version. */
    public String catalogueVersion() {
        return catalogueVersion;
    }

    /** The identity of the author that wrote the catalogue. */
    public String authorId() {
        return authorId;
    }

    /** What kind of author it was — "ai-agent" for every artefact of this wave. */
    public String authorKind() {
        return authorKind;
    }

    /** When it was authored. */
    public String authoredAt() {
        return authoredAt;
    }

    /** What the author was given, in its own words. */
    public String roleStatement() {
        return roleStatement;
    }

    /** The files the author says it read. */
    public List<String> sourcesRead() {
        return sourcesRead;
    }

    /** The files the author was forbidden to read. */
    public List<String> forbiddenSources() {
        return forbiddenSources;
    }

    /** The convention the candidates are named by. */
    public String candidateConvention() {
        return candidateConvention;
    }

    /** The information-gain formula the experiment reuses. */
    public String gainFormula() {
        return gainFormula;
    }

    /** The domains the catalogue covers. */
    public Map<String, Domain> domains() {
        return domains;
    }

    /** Every family in the catalogue. */
    public List<Family> families() {
        return families;
    }

    /**
     * The families of one world.
     *
     * @param worldId the world
     * @return the families
     */
    public List<Family> familiesFor(String worldId) {
        List<Family> out = new ArrayList<>();
        for (Family family : families) {
            if (family.worldId().equals(worldId)) {
                out.add(family);
            }
        }
        return List.copyOf(out);
    }

    /**
     * One family by identity.
     *
     * @param familyId the family's identity
     * @return the family
     */
    public Family family(String familyId) {
        for (Family family : families) {
            if (family.id().equals(familyId)) {
                return family;
            }
        }
        throw new IllegalArgumentException("the frozen catalogue holds no family " + familyId);
    }
}
