package io.matrix.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.matrix.actions.ArtifactActionService;
import io.matrix.cognitive.CognitiveService;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyPlanner;
import io.matrix.cognitive.report.ReportJourneyTrace;
import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.crj.evidence.DocumentEvidence;
import io.matrix.crj.evidence.SourceSpanOracle.CitedClaim;
import io.matrix.crj.evidence.SourceSpanOracle.Field;
import io.matrix.crj.evidence.SourceSpanOracle.GoldCase;
import io.matrix.crj.evidence.SourceSpanOracle.ServedAnswer;
import io.matrix.crj.runner.Crj01FreezeRecord;
import io.matrix.knowledge.ArtifactReportResource.ReportRequest;
import io.matrix.knowledge.ArtifactReportResource.ReportResponse;
import io.matrix.security.NetworkExposure;
import io.matrix.testsupport.RepositoryPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Public H2 diagnostic. No other measured question or forced sibling ran in this database. */
class CRJ01H2IsolatedTransferTest {
    private static final ComputeBudget BUDGET = new ComputeBudget(30_000L, 30_000L, 0L, 0);
    private static final String SPACE = "h2-isolated";
    private static final String SPLIT = "docs-v2/engineering/CRJ-01-H2-DEV-SPLIT.json";
    private static final List<String> DOCUMENTS = List.of("h2-magnetic-anomalies.md",
            "h2-spreading-rate.md", "h2-deep-trenches.md", "h2-hydrothermal-vents.md");

    @TempDir
    Path directory;
    private Path draft;
    private Path corpus;
    private List<Item> items;

    private enum Arm {
        REFERENCE, REPLAY_COLD, REPLAY_PRIMED, NO_ADMISSION, FORCED, SERVED;

        boolean admits() {
            return this == FORCED || this == SERVED;
        }

        String force(String procedure) {
            return switch (this) {
                case REFERENCE -> ReportJourneyMethod.REFERENCE_ID;
                case REPLAY_COLD, REPLAY_PRIMED -> ReportJourneyMethod.REPLAY_ID;
                case FORCED -> procedure;
                case NO_ADMISSION, SERVED -> null;
            };
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Gold(String proposition, String claimId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Item(String id, String subset, String question, String idempotencyKey,
                        AbstractionLevel level, boolean positive, Field expectedField,
                        String expectedDisposition, String expectedProvenance,
                        String corpusFile, String corpusSha256, List<Gold> goldClaims) {
        ReportRequest request() {
            return new ReportRequest(question, null, true, idempotencyKey + "-isolated", level.name());
        }

        GoldCase gold() {
            List<Gold> claims = goldClaims == null ? List.of() : goldClaims;
            return new GoldCase(id, corpusFile, corpusSha256,
                    claims.stream().map(Gold::proposition).toList(),
                    claims.stream().map(Gold::claimId).toList(), positive,
                    expectedField, expectedDisposition, expectedProvenance);
        }
    }

    private record Reading(String id, String subset, Arm arm, int http, String method,
                           String action, String epistemic, String premise, String oracle,
                           boolean matched, boolean verified, String digest, List<CitedClaim> citations,
                           int paragraphs, int withoutExactCitation, long wallNanos, long threadNanos) {}

    private record Training(List<ReportProcedureLearner.Observation> history, String method) {}

    @Test
    void aFirstRequestAfterRestartHasNoMeasuredPredecessor() throws Exception {
        NetworkExposure.configure(NetworkExposure.Mode.LOCAL_ONLY, null);
        var json = JsonMapper.builder().build();
        byte[] split = Files.readAllBytes(RepositoryPaths.root().resolve(SPLIT));
        var data = json.readTree(split);
        assertThat(data.required("sealed").asBoolean(true)).isFalse();
        items = List.of(json.treeToValue(data.required("cases"), Item[].class));
        assertThat(items).extracting(Item::id).doesNotHaveDuplicates();
        assertThat(items).extracting(Item::question).doesNotHaveDuplicates();
        assertThat(items).extracting(Item::idempotencyKey).doesNotHaveDuplicates();
        var probes = items.stream().filter(c -> Set.of("NOVEL", "OUT_OF_SUPPORT").contains(c.subset())).toList();
        var excluded = probes.stream().map(Item::id).collect(Collectors.toSet());
        assertThat(probes).hasSize(7);
        assertThat(excluded).allMatch(id -> id.matches("H2-A[0-9]{2}"));
        corpus = Files.createDirectory(directory.resolve("corpus"));
        for (String file : DOCUMENTS) {
            try (var in = getClass().getResourceAsStream("/crj01-h2/" + file)) {
                Files.copy(in, corpus.resolve(file));
            }
        }

        draft = Crj01FreezeRecord.draft(RepositoryPaths.root(), "CRJ-01-H2-ISOLATED.json");
        var rows = new ArrayList<Reading>();
        List<ReportProcedureLearner.Observation> baseline = List.of();
        var arms = Arm.values();
        for (int i = 0; i < probes.size(); i++) {
            for (int j = 0; j < arms.length; j++) {
                Arm arm = arms[(i + j) % arms.length];
                Path root = Files.createTempDirectory(directory, "cell-");
                Path db = root.resolve("bench.sqlite");
                Path output = Files.createDirectory(root.resolve("output"),
                        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
                Training training = train(db, output, arm, excluded);
                if (baseline.isEmpty()) baseline = training.history();
                assertThat(training.history()).isEqualTo(baseline);
                rows.add(measure(db, output, probes.get(i), arm, training));
            }
        }
        json.writerWithDefaultPrettyPrinter().writeValue(draft.toFile(), Map.of(
                "sealed", false, "budget", BUDGET, "splitSha256", digest(split),
                "history", baseline, "rows", rows));
        assertThat(json.readTree(draft.toFile()).required("rows").size()).isEqualTo(42);
        verify(rows);
    }

    private Training train(Path db, Path output, Arm arm, Set<String> excluded) throws Exception {
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            for (String file : DOCUMENTS) bench.importDocument(SPACE, corpus.resolve(file), file, "en");
            var route = route(bench, output);
            try (var store = route.cognitive.store()) {
                List<String> episodes = new ArrayList<>();
                for (var item : items) {
                    if (!item.subset().equals("OBSERVED")) continue;
                    var event = route.journey(SPACE, item.request(), ReportJourneyMethod.REFERENCE_ID);
                    assertThat(event.response().getStatus()).isEqualTo(201);
                    assertThat(event.outcome().effectVerified()).isTrue();
                    episodes.add(ReportJourneyTrace.episodeId(event.outcome().taskId()));
                }
                var history = ReportProcedureLearner.observationsFrom(store, episodes);
                assertThat(history).hasSize(2);
                var held = items.stream().filter(c -> c.subset().equals("VALIDATION"))
                        .map(c -> new ReportProcedureLearner.Case(c.id(), c.question(), c.level())).toList();
                assertThat(held).hasSize(5);
                var learned = new ReportProcedureLearner(bench, store).learn(SPACE,
                        arm.admits() ? history : List.of(), held, excluded, "2026-11-27T00:00:00Z");
                assertThat(learned.promoted()).as(learned.reason()).isEqualTo(arm.admits());
                return new Training(history, learned.promoted()
                        ? new ReportProcedureMethod(learned.procedure()).capability().id() : null);
            }
        }
    }

    private static ArtifactReportResource route(KnowledgeWorkbench bench, Path output) {
        var route = new ArtifactReportResource();
        route.workbench = bench;
        route.budget = BUDGET;
        route.actions = new ArtifactActionService(true, output.toString());
        route.planner = new ReportJourneyPlanner();
        route.cognitive = new CognitiveService();
        route.cognitive.workbench(bench);
        return route;
    }

    private Reading measure(Path db, Path output, Item item, Arm arm, Training training) throws Exception {
        try (var bench = KnowledgeWorkbench.at(db.toString())) {
            var route = route(bench, output);
            try (var store = route.cognitive.store()) {
                var episodes = training.history().stream().map(ReportProcedureLearner.Observation::episodeId).toList();
                assertThat(ReportProcedureLearner.observationsFrom(store, episodes)).isEqualTo(training.history());
                assertThat(store.procedures(SPACE)).filteredOn(Procedure::active).hasSize(arm.admits() ? 1 : 0);
                var request = item.request();
                String forced = arm.force(training.method());
                String primed = null;
                if (arm == Arm.REPLAY_PRIMED) {
                    var first = route.journey(SPACE, request, ReportJourneyMethod.REFERENCE_ID);
                    assertThat(first.outcome().effectVerified()).isTrue();
                    assertThat(first.outcome().disposition()).isEqualTo("WRITTEN");
                    primed = first.outcome().sha256();
                }
                var cpu = ManagementFactory.getThreadMXBean();
                boolean timed = cpu.isCurrentThreadCpuTimeSupported() && cpu.isThreadCpuTimeEnabled();
                long before = timed ? cpu.getCurrentThreadCpuTime() : -1L;
                long start = System.nanoTime();
                var event = route.journey(SPACE, request, forced);
                long elapsed = System.nanoTime() - start;
                long after = timed ? cpu.getCurrentThreadCpuTime() : -1L;
                var result = event.outcome();
                int http = event.response().getStatus();
                List<CitedClaim> citations = List.of();
                List<String> refuting = List.of();
                var snapshot = SourceRevisionView.project(bench.workspace(SPACE), null);
                int paragraphs = 0;
                int withoutExactCitation = 0;
                if (event.response().getEntity() instanceof ReportResponse body) {
                    citations = body.evidence().stream().map(c -> new CitedClaim(c.claimId(),
                            c.proposition(), c.status(), c.sourceId())).toList();
                    if (body.premise() != null) refuting = body.premise().refutingSourceIds();
                    if (primed != null) assertThat(body.sha256()).isEqualTo(primed);
                    Path report = output.resolve(body.artifactName());
                    assertThat(report.getParent()).isEqualTo(output);
                    assertThat(Files.isRegularFile(report, LinkOption.NOFOLLOW_LINKS)).isTrue();
                    byte[] content = Files.readAllBytes(report);
                    Files.write(draft.resolveSibling(item.id() + "-" + arm + ".md"), content);
                    String actual = digest(content);
                    assertThat(actual).isEqualTo(body.sha256()).isEqualTo(result.bytesSha256());
                    String text = new String(content, StandardCharsets.UTF_8);
                    assertThat(text).contains("**Question.** " + item.question() + "\n");
                    checkEvidence(snapshot, text, citations);
                    if (arm.admits() && item.subset().equals("NOVEL")) {
                        assertThat(result.methodId()).isEqualTo(training.method());
                    }
                    if (!item.positive()) {
                        assertThat(text).contains("**Status.** " + item.expectedDisposition());
                    }
                    boolean refuted = "REFUTED".equals(item.expectedDisposition());
                    assertThat(body.epistemicDisposition()).isEqualTo(refuted ? "ABSTAINED" : "ANSWERED");
                    if (refuted) {
                        assertThat(text).contains("**UNGROUNDED**");
                    } else {
                        var parts = answer(text);
                        var propositions = citations.stream().map(CitedClaim::proposition).toList();
                        paragraphs = parts.size();
                        withoutExactCitation = (int) parts.stream().filter(p -> !propositions.contains(p)).count();
                        assertThat(parts).containsAnyElementsOf(item.gold().goldPropositions());
                    }
                }
                var served = new ServedAnswer(result.disposition(), result.epistemicDisposition(),
                        result.premiseStatus(), citations, refuting);
                var verdict = new DocumentEvidence(corpus, snapshot).score(item.gold(), served).verdict();
                return new Reading(item.id(), item.subset(), arm, http, result.methodId(), result.disposition(),
                        result.epistemicDisposition(), result.premiseStatus(), verdict.outcome().name(),
                        verdict.grounded(), result.effectVerified(), result.sha256(), citations,
                        paragraphs, withoutExactCitation, elapsed, before < 0 || after < 0 ? -1 : after - before);
            }
        }
    }

    private static String digest(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    // An exact citation and the text of the Answer section are different observations.
    // The H2 documents use plain paragraphs. This is not a general Markdown parser.
    private static List<String> answer(String report) {
        int start = report.indexOf("## Answer\n\n");
        int end = report.indexOf("\n\n## Supported claims");
        assertThat(start).isPositive();
        assertThat(end).isGreaterThan(start);
        return List.of(report.substring(start + "## Answer\n\n".length(), end).split("\n\n"));
    }

    private static void checkEvidence(KnowledgeSnapshot snapshot, String report, List<CitedClaim> cited) {
        assertThat(cited).isNotEmpty();
        for (var c : cited) {
            assertThat(snapshot.claims()).anyMatch(claim -> c.claimId().equals(claim.id())
                    && SPACE.equals(claim.workspaceId()) && c.sourceId().equals(claim.introducedBySourceId())
                    && c.proposition().equals(claim.proposition()) && c.status().equals(claim.status().name())
                    && EpistemicPolicy.isCitable(claim.status()) && !SourceRevisionView.awaitingRevalidation(claim));
            assertThat(snapshot.evidence()).anyMatch(link -> SPACE.equals(link.workspaceId())
                    && link.relation() == EvidenceRelation.SUPPORTS && c.claimId().equals(link.claimId())
                    && c.sourceId().equals(link.sourceId()));
            var source = snapshot.sources().stream().filter(s -> SPACE.equals(s.workspaceId())
                    && c.sourceId().equals(s.id())).findFirst().orElseThrow();
            assertThat(report.lines().toList()).contains(
                    "- `" + c.claimId() + "` " + c.proposition() + " — " + c.status() + " — " + source.title(),
                    "- " + source.title() + " (" + c.sourceId() + ")");
        }
    }

    private static void verify(List<Reading> rows) {
        for (var row : rows) {
            boolean outside = row.subset().equals("OUT_OF_SUPPORT");
            if (row.arm() == Arm.REPLAY_COLD || (row.arm() == Arm.FORCED && outside)) {
                assertThat(row.http()).isEqualTo(422);
                assertThat(row.action()).isEqualTo("REFUSED");
                assertThat(row.verified()).isFalse();
                assertThat(row.matched()).isFalse();
                assertThat(row.digest()).isEmpty();
                continue;
            }
            boolean replay = row.arm() == Arm.REPLAY_PRIMED;
            assertThat(row.http()).isEqualTo(replay ? 200 : 201);
            assertThat(row.verified()).as(row.id() + " " + row.arm()).isTrue();
            assertThat(row.action()).isEqualTo(replay ? "REPLAYED" : "WRITTEN");
            assertThat(row.matched()).isTrue();
            boolean learned = row.arm().admits() && !outside;
            if (!learned && !replay) assertThat(row.method()).isEqualTo(ReportJourneyMethod.REFERENCE_ID);
            var paired = rows.stream().filter(r -> row.id().equals(r.id())
                    && r.arm() == (learned ? Arm.FORCED : Arm.REFERENCE))
                    .findFirst().orElseThrow();
            assertThat(row.method()).isEqualTo(replay ? ReportJourneyMethod.REPLAY_ID : paired.method());
            assertThat(row.digest()).isEqualTo(paired.digest());
            assertThat(row.citations()).isEqualTo(paired.citations());
        }
    }
}
