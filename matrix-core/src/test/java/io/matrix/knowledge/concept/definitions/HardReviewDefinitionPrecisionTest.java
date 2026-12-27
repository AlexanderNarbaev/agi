package io.matrix.knowledge.concept.definitions;

import io.matrix.knowledge.Concept;
import io.matrix.knowledge.ConceptDefinition;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.acquisition.AcquisitionCycle;
import io.matrix.knowledge.acquisition.ClasspathCorpus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HARD REVIEW — P1, the precision of the definition rule.
 *
 * <p>The wave's own frozen hand-labelling of the concept spans is the yardstick: a span it
 * labels "not a concept" is not a concept, and a definition attached to it is not a usable
 * definition. This probe crosses the 120 definitions the rule produced against that
 * labelling and quotes the sentences it can demonstrate.</p>
 */
class HardReviewDefinitionPrecisionTest {

    private static final String WORKSPACE = "precision";

    @TempDir
    Path directory;

    @Test
    @DisplayName("the definitions the rule produced, against the wave's own hand-labelling")
    void theDefinitionsAgainstTheHandLabelling() throws Exception {
        Path database = directory.resolve("knowledge.sqlite");
        try (KnowledgeWorkbench bench = KnowledgeWorkbench.at(database.toString())) {
            ClasspathCorpus seed = ClasspathCorpus.extract(AcquisitionCycle.SEED_CORPUS);
            for (ClasspathCorpus.Entry entry : seed.entries()) {
                bench.importDocument(WORKSPACE, entry.path(), entry.file(), entry.language());
            }
            KnowledgeStore store = bench.storeForValidation();
            List<Concept> concepts = store.concepts(WORKSPACE);
            List<ConceptDefinition> definitions = store.conceptDefinitions(WORKSPACE);
            Map<String, String> names = new HashMap<>();
            for (Concept concept : concepts) {
                names.put(concept.id(), concept.name());
            }
            Map<String, Boolean> labels = new HashMap<>();
            for (HandLabelledSpans.HandLabel label : HandLabelledSpans.LABELS) {
                labels.put(label.span(), label.concept());
            }
            System.out.println("### P1-precision - the seed corpus");
            System.out.println("  concepts=" + concepts.size() + " definitions=" + definitions.size());
            int labelled = 0;
            int notAConcept = 0;
            List<String> offenders = new ArrayList<>();
            for (ConceptDefinition definition : definitions) {
                String name = names.get(definition.conceptId());
                assertNotNull(name, definition.conceptId());
                Boolean isConcept = labels.get(name);
                if (isConcept == null) {
                    continue;
                }
                labelled++;
                if (!isConcept) {
                    notAConcept++;
                    offenders.add("  NOT A CONCEPT per the frozen hand-labelling :: " + name
                            + "\n      definition: " + definition.definition());
                }
            }
            System.out.println("  definitions whose concept name the frozen hand-labelling also labels: "
                    + labelled);
            System.out.println("  of those, attached to a span the labelling calls NOT a concept: "
                    + notAConcept + " (of " + definitions.size() + " definitions)");
            for (String offender : offenders) {
                System.out.println(offender);
            }
            // The label concerns the name. No conclusion about definition quality follows.
            assertTrue(labelled > 0, "no overlap with the independent span labels");
            assertTrue(names.values().stream().anyMatch(name -> Boolean.FALSE.equals(labels.get(name))),
                    "the seed needs labelled negative controls");
            assertEquals(0, notAConcept, offenders.toString());
        }
    }

    @Test
    @DisplayName("the true referents that lost their definition")
    void theLostTrueReferents() throws Exception {
        Path database = directory.resolve("knowledge.sqlite");
        try (KnowledgeWorkbench bench = KnowledgeWorkbench.at(database.toString())) {
            ClasspathCorpus seed = ClasspathCorpus.extract(AcquisitionCycle.SEED_CORPUS);
            for (ClasspathCorpus.Entry entry : seed.entries()) {
                bench.importDocument(WORKSPACE, entry.path(), entry.file(), entry.language());
            }
            KnowledgeStore store = bench.storeForValidation();
            Map<String, String> names = new HashMap<>();
            for (Concept concept : store.concepts(WORKSPACE)) {
                names.put(concept.id(), concept.name());
            }
            Map<String, Boolean> labels = new HashMap<>();
            for (HandLabelledSpans.HandLabel label : HandLabelledSpans.LABELS) {
                labels.put(label.span(), label.concept());
            }
            Map<String, String> defined = new HashMap<>();
            for (ConceptDefinition definition : store.conceptDefinitions(WORKSPACE)) {
                defined.put(definition.conceptId(), definition.definition());
            }
            int lostTrue = 0;
            int keptTrue = 0;
            List<String> examples = new ArrayList<>();
            for (Concept concept : store.concepts(WORKSPACE)) {
                Boolean isConcept = labels.get(concept.name());
                if (isConcept == null || !isConcept) {
                    continue;
                }
                if (defined.containsKey(concept.id())) {
                    keptTrue++;
                    continue;
                }
                lostTrue++;
                if (examples.size() < 10) {
                    examples.add("  LOST: " + concept.name());
                }
            }
            System.out.println("### the true referents and their definitions");
            System.out.println("  the concepts the hand-labelling calls referents AND that got a"
                    + " definition: " + keptTrue);
            System.out.println("  the concepts the hand-labelling calls referents AND that LOST"
                    + " theirs: " + lostTrue);
            for (String example : examples) {
                System.out.println(example);
            }
            assertTrue(keptTrue > 0, "no labelled referent has a stored definition");
            assertTrue(lostTrue > 0, "the seed also contains referents without definitions");
            assertEquals(names.values().stream().filter(name -> Boolean.TRUE.equals(labels.get(name))).count(),
                    keptTrue + lostTrue);
            assertTrue(defined.keySet().stream().anyMatch(id -> "The San Andreas".equals(names.get(id))),
                    "the independently reviewed identity definition must survive");
        }
    }

    @Test
    @DisplayName("a first qualifying sentence that is not about the concept")
    void aFirstQualifyingSentenceThatIsNotAboutTheConcept() throws Exception {
        Path database = directory.resolve("knowledge.sqlite");
        try (KnowledgeWorkbench bench = KnowledgeWorkbench.at(database.toString())) {
            ClasspathCorpus seed = ClasspathCorpus.extract(AcquisitionCycle.SEED_CORPUS);
            for (ClasspathCorpus.Entry entry : seed.entries()) {
                bench.importDocument(WORKSPACE, entry.path(), entry.file(), entry.language());
            }
            KnowledgeStore store = bench.storeForValidation();
            Map<String, String> names = new HashMap<>();
            for (Concept concept : store.concepts(WORKSPACE)) {
                names.put(concept.id(), concept.name());
            }
            System.out.println("### P1-first - the sentences the rule took first");
            assertFalse(store.conceptDefinitions(WORKSPACE).isEmpty());
            assertEquals(-1, indexOfSubject(words("A canyon is deeper than a trench."), words("a trench")));
            for (ConceptDefinition definition : store.conceptDefinitions(WORKSPACE)) {
                String name = names.get(definition.conceptId());
                assertNotNull(name, definition.conceptId());
                String text = definition.definition();
                // the name is the subject of the sentence?  (a discourse marker may precede it)
                List<String> sentence = words(text);
                List<String> subject = words(name);
                int at = indexOfSubject(sentence, subject);
                if (at < 0 || at > 12) {
                    System.out.println("  the name is NOT the subject :: " + name + "\n      "
                            + text);
                }
                assertTrue(at >= 0 && at <= 12, name + " :: " + text);
                assertTrue(at + subject.size() < sentence.size(), text);
            }
        }
    }

    private static int indexOfSubject(List<String> sentence, List<String> subject) {
        if (subject.isEmpty()) {
            return -1;
        }
        // a discourse marker or a subordinate clause may precede the subject
        java.util.List<String> markers = java.util.List.of("furthermore", "moreover", "however",
                "as", "in", "because", "since", "when", "while", "whenever", "if", "thus",
                "therefore", "so", "and", "but", "yet", "also", "this", "that", "these", "those",
                "it", "they", "he", "she", "we", "you", "i");
        int limit = 0;
        while (limit < sentence.size() && markers.contains(sentence.get(limit))) {
            limit++;
        }
        return matchesAt(sentence, limit, subject) ? limit : -1;
    }

    private static boolean matchesAt(List<String> sentence, int start, List<String> subject) {
        if (start < 0 || start + subject.size() > sentence.size()) {
            return false;
        }
        for (int offset = 0; offset < subject.size(); offset++) {
            if (!sentence.get(start + offset).equals(subject.get(offset))) {
                return false;
            }
        }
        return true;
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("[A-Za-z0-9]+").matcher(text == null ? "" : text);
        while (matcher.find()) {
            words.add(matcher.group().toLowerCase(java.util.Locale.ROOT));
        }
        return words;
    }
}
