package io.matrix;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "MATRIX_TEST_NATIVE_RUNNER", matches = ".+")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MatrixIT {

    private static final HttpClient http = HttpClient.newHttpClient();
    private static String base;
    private static Path snapshots;
    private static Path reports;
    private static Process service;

    @BeforeAll
    static void launch(@TempDir Path work) throws Exception {
        int port;
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = socket.getLocalPort();
        }
        String origin = "http://127.0.0.1:" + port;
        base = origin + "/api/v1";
        snapshots = work.resolve("snapshots");
        // Seed a private workspace, then close SQLite before the executable
        // opens it. Only this process may write to this test's output root.
        String file = "h2-magnetic-anomalies.md";
        Path document = work.resolve(file);
        try (var source = MatrixIT.class.getResourceAsStream("/crj01-h2/" + file)) {
            Files.copy(java.util.Objects.requireNonNull(source), document);
        }
        try (var bench = io.matrix.knowledge.KnowledgeWorkbench.at(work.resolve("knowledge.sqlite").toString())) {
            bench.importDocument("native-report", document, file, "en");
        }
        reports = Files.createTempDirectory(work, "reports-");
        var server = NativeSmokeTest.runner(work, port);
        server.environment().put("MATRIX_ACTIONS_ARTIFACT_ENABLED", "true");
        server.environment().put("MATRIX_ACTIONS_ARTIFACT_ROOT", reports.toString());
        service = server.start();
        var live = HttpRequest.newBuilder(URI.create(origin + "/q/health/live"))
                .timeout(Duration.ofSeconds(2)).GET().build();
        for (int attempt = 0; attempt < 100 && service.isAlive(); attempt++) {
            if (Files.readString(work.resolve("runner.log")).contains("HTTP server mode")) {
                try {
                    if (http.send(live, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) return;
                } catch (java.net.ConnectException starting) {
                    // The service has not bound the loopback socket yet.
                }
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Native service did not start: " + Files.readString(work.resolve("runner.log")));
    }

    @AfterAll
    static void stop() throws InterruptedException {
        if (service != null) {
            service.destroy();
            if (!service.waitFor(10, TimeUnit.SECONDS)) service.destroyForcibly().waitFor();
        }
    }

    @Test
    @Order(1)
    @DisplayName("Health endpoint")
    void healthEndpoint() throws Exception {
        var req = HttpRequest.newBuilder(URI.create(base + "/health")).timeout(Duration.ofSeconds(30)).GET().build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).contains("UP").contains("version");
    }

    @Test
    @Order(2)
    @DisplayName("Simulate endpoint — run GA")
    void simulateEndpoint() throws Exception {
        String json = "{\"generations\":5,\"population\":10,\"k\":4}";
        var req = HttpRequest.newBuilder(URI.create(base + "/simulate"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json)).build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).contains("completed").contains("bestFitness");
    }

    @Test
    @Order(3)
    @DisplayName("Cauldron endpoint — generate FNL")
    void cauldronEndpoint() throws Exception {
        String json = "{\"task\":\"navigation\"}";
        var req = HttpRequest.newBuilder(URI.create(base + "/cauldron"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json)).build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).contains("COMPLETED").contains("fnlName").contains("accuracy");
    }

    @Test
    @Order(4)
    @DisplayName("TruthTable endpoint")
    void truthTableEndpoint() throws Exception {
        String json = "{\"k\":4,\"input\":5}";
        var req = HttpRequest.newBuilder(URI.create(base + "/truth-table"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json)).build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).contains("k\":4").contains("output");
    }

    @Test
    @Order(5)
    @DisplayName("Snapshot — create and retrieve")
    void snapshotFlow() throws Exception {
        var postReq = HttpRequest.newBuilder(URI.create(base + "/snapshot"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(BodyPublishers.noBody()).build();
        var postResp = http.send(postReq, HttpResponse.BodyHandlers.ofString());
        assertThat(postResp.statusCode()).isEqualTo(200);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var created = mapper.readTree(postResp.body());
        String id = created.path("snapshotId").asText();
        assertThat(id).isNotBlank();
        Path saved = Path.of(created.path("path").asText());
        assertThat(saved).isRegularFile();
        assertThat(saved.getParent().toRealPath()).isEqualTo(snapshots.toRealPath());

        var getReq = HttpRequest.newBuilder(URI.create(base + "/snapshot/latest"))
                .timeout(Duration.ofSeconds(30)).GET().build();
        var getResp = http.send(getReq, HttpResponse.BodyHandlers.ofString());
        assertThat(getResp.statusCode()).isEqualTo(200);
        var latest = mapper.readTree(getResp.body());
        assertThat(latest.path("snapshotId").asText()).isEqualTo(id);
        assertThat(latest.has("neuronCount")).isTrue();
    }

    @Test
    @Order(6)
    @DisplayName("Evolve — start and check status")
    void evolveFlow() throws Exception {
        String json = "{\"generations\":3,\"population\":10,\"k\":4}";
        var postReq = HttpRequest.newBuilder(URI.create(base + "/evolve"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json)).build();
        var postResp = http.send(postReq, HttpResponse.BodyHandlers.ofString());

        assertThat(postResp.statusCode()).isEqualTo(200);
        assertThat(postResp.body()).contains("loopId");
    }

    @Test
    @Order(7)
    @DisplayName("Health — check active loops count")
    void healthShowsActiveLoops() throws Exception {
        var req = HttpRequest.newBuilder(URI.create(base + "/health")).timeout(Duration.ofSeconds(30)).GET().build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).contains("activeLoops");
    }

    @Test
    @Order(8)
    void writesAndReplaysAnAttributedReportThroughTheNativeImage() throws Exception {
        var endpoint = URI.create(base).resolve("/v1/workbench/workspaces/native-report/reports");
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json").POST(BodyPublishers.ofString("""
                    {
                      "question": "What do paleomagnetic measurements of cooling lava reveal about the field?",
                      "level": "INTRODUCTORY", "idempotencyKey": "native-attribution", "consent": true
                    }
                    """)).build();
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var first = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(first.statusCode()).as("report creation %s", first.body()).isEqualTo(201);
        var body = mapper.readTree(first.body());
        assertThat(body.path("epistemicDisposition").asText()).isEqualTo("ANSWERED");
        assertThat(body.path("evidence").size()).isPositive();
        assertThat(body.path("evidence").get(0).path("sourceId").asText("")).isNotBlank();
        var artifact = reports.resolve(body.path("artifactName").asText()).toRealPath();
        assertThat(artifact.getParent()).isEqualTo(reports.toRealPath());
        var digest = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(artifact));
        assertThat(body.path("sha256").asText()).isEqualTo(java.util.HexFormat.of().formatHex(digest));
        var index = reports.resolve(".artifact-index.ndjson");
        var before = Files.readAllLines(index);
        assertThat(before).hasSize(2);
        assertThat(mapper.readTree(before.getFirst()).path("status").asText()).isEqualTo("STAGED");
        assertThat(mapper.readTree(before.getLast()).path("status").asText()).isEqualTo("COMMITTED");
        var replay = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(replay.statusCode()).as("report replay %s", replay.body()).isEqualTo(200);
        var repeated = mapper.readTree(replay.body());
        assertThat(repeated.path("evidence")).isEqualTo(body.path("evidence"));
        assertThat(repeated.path("sha256")).isEqualTo(body.path("sha256"));
        assertThat(Files.readAllLines(index)).isEqualTo(before);
    }

    @Test
    @Order(9)
    void sentimentIsUnknownAndOnlyTheNamedDemoComputesParity() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        for (String name : java.util.List.of("sentiment-classifier", "parity-demo")) {
            var uri = URI.create(base).resolve("/v1/models-registry/" + name + "/eval");
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofString("{\"bits\": 7}")).build();
            var result = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(result.statusCode()).as("registry %s", result.body()).isEqualTo(200);
            var json = mapper.readTree(result.body());
            if ("parity-demo".equals(name)) {
                assertThat(json.path("mode").asText()).isEqualTo("demonstration");
                assertThat(json.path("output").asInt()).isOne();
            } else {
                assertThat(json.path("output").asText()).isEqualTo("unknown");
                assertThat(json.path("reason").asText()).isEqualTo("independent_validation_required");
            }
        }
        var chat = HttpRequest.newBuilder(URI.create(base).resolve("/v1/chat/completions"))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString("""
                        {"model":"M.A.T.R.I.X.","messages":[{"role":"user","content":"Hello"}]}
                        """)).build();
        var response = http.send(chat, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("completion %s", response.body()).isEqualTo(200);
        assertThat(response.headers().allValues("X-Matrix-Sentiment")).containsExactly("unknown");
    }

    @Test
    @Order(10)
    void chatMetadataIdentifiesTheExecutorAndKeepsTopicsUnknown() throws Exception {
        var uri = URI.create(base).resolve("/v1/chat/completions");
        for (boolean stream : new boolean[]{false, true}) {
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofString("""
                        {"stream":%s,"messages":[{"role":"user","content":"Hello"}]}
                        """.formatted(stream))).build();
            var result = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(result.statusCode()).as("completion %s", result.body()).isEqualTo(200);
            assertThat(result.headers().allValues("X-Matrix-Sentiment")).containsExactly("unknown");
            assertThat(result.headers().allValues("X-Matrix-Topic")).containsExactly("unknown");
            assertThat(result.headers().allValues("X-Matrix-Response-Source"))
                    .containsExactly(stream ? "brain-decision" : "pure-bir");
            if (stream) assertThat(result.body()).contains("data: [DONE]");
        }
        var topic = HttpRequest.newBuilder(URI.create(base).resolve("/v1/models-registry/topic-router/eval"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString("{\"bits\": 2}")).build();
        var result = http.send(topic, HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).isEqualTo(200);
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.body());
        assertThat(json.path("output").asText()).isEqualTo("unknown");
    }

    @Test
    @Order(11)
    void nativeDocumentImportBuildsExercisesAndAcceptsACorrection() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String workspace = "/v1/workbench/workspaces/native-document";
        String first = "Paleomagnetic measurements of cooling lava reveal the direction of the field "
                + "at the time the lava hardened.";
        String next = "Paleomagnetic measurements of cooling lava reveal changes in local magnetic orientation.";
        String multipart = "--matrix-note\r\nContent-Disposition: form-data; name=\"file\"; "
                + "filename=\"notes.txt\"\r\nContent-Type: text/plain\r\n\r\n" + first
                + "\r\n--matrix-note\r\nContent-Disposition: form-data; name=\"language\"\r\n\r\nen"
                + "\r\n--matrix-note--\r\n";
        var upload = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/documents"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "multipart/form-data; boundary=matrix-note")
                .POST(BodyPublishers.ofString(multipart)).build();
        var assessment = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/assessment"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        String saved;
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite:"
                + reports.getParent().resolve("knowledge.sqlite"));
             var sql = connection.createStatement()) {
            sql.execute("""
                    CREATE TRIGGER native_pair BEFORE INSERT ON assessment_item
                    WHEN NEW.held_out=1 AND NEW.workspace_id='native-document'
                    BEGIN SELECT RAISE(ABORT, 'internal fixture'); END
                    """);
            try {
                var partial = http.send(upload, HttpResponse.BodyHandlers.ofString());
                assertThat(partial.statusCode()).as("partial import %s", partial.body()).isEqualTo(200);
                var warning = mapper.readTree(partial.body());
                assertThat(warning.path("assessmentReady").asBoolean(true)).isFalse();
                assertThat(warning.path("assessmentWarning").asText()).isEqualTo("ASSESSMENT_PREPARATION_INCOMPLETE");
                assertThat(warning.path("theAssessmentItemsGenerated").asInt(-1)).isZero();
                saved = warning.path("sourceId").asText();
                assertThat(saved).isNotBlank();
                var refused = http.send(assessment, HttpResponse.BodyHandlers.ofString());
                assertThat(refused.statusCode()).as("pending %s", refused.body()).isEqualTo(503);
                assertThat(refused.body()).contains("ASSESSMENT_PREPARATION_INCOMPLETE")
                        .doesNotContain("internal fixture");
            } finally {
                sql.execute("DROP TRIGGER native_pair");
            }
        }
        var imported = http.send(upload, HttpResponse.BodyHandlers.ofString());
        assertThat(imported.statusCode()).as("import %s", imported.body()).isEqualTo(200);
        var result = mapper.readTree(imported.body());
        assertThat(result.path("theAssessmentItemsGenerated").asInt()).isPositive();
        assertThat(result.path("assessmentReady").asBoolean()).isTrue();
        assertThat(result.path("sourceId").asText()).isEqualTo(saved);
        assertThat(result.has("assessmentWarning")).isFalse();
        var ready = http.send(assessment, HttpResponse.BodyHandlers.ofString());
        assertThat(ready.statusCode()).as("recovered %s", ready.body()).isEqualTo(200);
        assertThat(mapper.readTree(ready.body()).path("items").size()).isPositive();

        var list = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/claims"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        var claims = http.send(list, HttpResponse.BodyHandlers.ofString());
        assertThat(claims.statusCode()).isEqualTo(200);
        var original = mapper.readTree(claims.body()).get(0);
        assertThat(original.path("proposition").asText()).isEqualTo(first);
        var change = java.util.Map.of("conceptId", original.get("conceptId").asText(),
                "supersededClaimId", original.get("id").asText(), "proposition", next,
                "status", "SUPPORTED", "sourceKind", "HUMAN_ASSERTION", "sourceExcerpt", next,
                "sourceTitle", "Revised observation", "revisionKind", "CORRECTION");
        var update = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/refine"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(mapper.writeValueAsString(change))).build();
        var changed = http.send(update, HttpResponse.BodyHandlers.ofString());
        assertThat(changed.statusCode()).as("refine %s", changed.body()).isEqualTo(200);

        var query = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/reports"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString("""
                        {"question":"What do paleomagnetic measurements of cooling lava reveal about the field?",
                         "consent":true,"level":"INTRODUCTORY","idempotencyKey":"native-corrected"}
                        """)).build();
        var response = http.send(query, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("report %s", response.body()).isEqualTo(201);
        var report = mapper.readTree(response.body());
        assertThat(report.path("epistemicDisposition").asText()).isEqualTo("ANSWERED");
        assertThat(report.at("/evidence/0/proposition").asText()).isEqualTo(next);
        String markdown = Files.readString(reports.resolve(report.get("artifactName").asText()));
        assertThat(markdown.split("## Supported claims", 2)[0]).contains(next).doesNotContain(first);
    }

    @Test
    @Order(12)
    void nativeObservationReplaysTheCompleteOutcomeAndRejectsAChangedPayload() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var summary = HttpRequest.newBuilder(URI.create(base).resolve("/v1/cognitive/summary"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        var initial = http.send(summary, HttpResponse.BodyHandlers.ofString());
        assertThat(initial.statusCode()).isEqualTo(200);
        var first = observe("power=1,switch=0");
        assertThat(first.statusCode()).as("observe %s", first.body()).isEqualTo(200);
        var outcome = mapper.readTree(first.body());
        assertThat(outcome.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(outcome.path("episodeId").asText()).isNotBlank();
        assertThat(outcome.path("trace").size()).isPositive();
        var recorded = http.send(summary, HttpResponse.BodyHandlers.ofString());
        assertThat(recorded.statusCode()).isEqualTo(200);
        var counts = mapper.readTree(recorded.body());
        assertThat(counts.path("predictions").asInt()).isGreaterThan(
                mapper.readTree(initial.body()).path("predictions").asInt());

        var repeat = observe("power=1,switch=0");
        assertThat(repeat.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(repeat.body())).isEqualTo(outcome);
        assertThat(observe("power=0,switch=1").statusCode()).isEqualTo(409);
        var retained = observe("power=1,switch=0");
        assertThat(retained.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(retained.body())).isEqualTo(outcome);
        var finalSummary = http.send(summary, HttpResponse.BodyHandlers.ofString());
        assertThat(finalSummary.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(finalSummary.body())).isEqualTo(counts);
    }

    private static HttpResponse<String> observe(String assignment) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base).resolve("/v1/cognitive/observe"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString("""
                        {"assignment":"%s","idempotencyKey":"native-cognitive-delivery"}
                        """.formatted(assignment))).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @Order(13)
    void dashboardShowsCoverageAndUnmeasuredMetricsInTheNativeImage() throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base).resolve(
                "/v1/workbench/workspaces/native-report/metrics"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("workspace metrics %s", response.body()).isEqualTo(200);
        var report = new com.fasterxml.jackson.databind.ObjectMapper().readTree(response.body());
        assertThat(report.path("workspaceId").asText()).isEqualTo("native-report");
        assertThat(report.path("coverage").path("sources").asInt()).isPositive();
        assertThat(report.path("coverage").path("claimsWithEvidence").asInt()).isPositive();
        assertThat(report.path("asking").path("questionsAsked").isIntegralNumber()).isTrue();
        assertThat(report.path("dimensions").isArray()).isTrue();
        assertThat(report.path("unmeasured").size()).isPositive();
        assertThat(report.path("testProcedure").asText()).isNotBlank();
        assertThat(report.has("overall") || report.has("intelligence")).isFalse();
    }

    @Test
    @Order(14)
    void nativeAssessmentReturnsTheRecordedOutcomeAndLearningState() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String workspace = "/v1/workbench/workspaces/native-practice";
        String first = "Paleomagnetic measurements of cooling lava reveal the direction of the field "
                + "at the time the lava hardened.";
        String multipart = "--matrix-note\r\nContent-Disposition: form-data; name=\"file\"; "
                + "filename=\"notes.txt\"\r\nContent-Type: text/plain\r\n\r\n" + first
                + "\r\n--matrix-note\r\nContent-Disposition: form-data; name=\"language\"\r\n\r\nen"
                + "\r\n--matrix-note--\r\n";
        var upload = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/documents"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "multipart/form-data; boundary=matrix-note")
                .POST(BodyPublishers.ofString(multipart)).build();
        var assessment = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/assessment"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        var imported = http.send(upload, HttpResponse.BodyHandlers.ofString());
        assertThat(imported.statusCode()).isEqualTo(200);
        var ready = http.send(assessment, HttpResponse.BodyHandlers.ofString());
        assertThat(ready.statusCode()).isEqualTo(200);
        var item = mapper.readTree(ready.body()).path("items").get(0);
        var itemId = item.path("id").asText();
        var words = new java.util.ArrayList<String>();
        item.path("keyTerms").forEach(term -> words.add(term.asText()));
        assertThat(words).isNotEmpty();
        var attempt = java.util.Map.of("itemId", itemId, "answer", String.join(" ", words),
                "confidence", 0.8, "sessionId", "native-practice");
        var request = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/assess"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(mapper.writeValueAsString(attempt))).build();
        var graded = http.send(request, HttpResponse.BodyHandlers.ofString());
        var history = HttpRequest.newBuilder(URI.create(base).resolve(workspace + "/outcomes"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        var recorded = http.send(history, HttpResponse.BodyHandlers.ofString());
        assertThat(recorded.statusCode()).isEqualTo(200);
        var outcomes = mapper.readTree(recorded.body());
        assertThat(outcomes.size()).isOne();
        assertThat(outcomes.get(0).path("itemId").asText()).isEqualTo(itemId);
        assertThat(graded.statusCode()).as("assessment after persistence").isEqualTo(200);
        var result = mapper.readTree(graded.body());
        assertThat(result.path("outcome")).isEqualTo(outcomes.get(0));
        assertThat(result.path("outcome").path("correct").asBoolean()).isTrue();
        var states = result.path("learningStates");
        assertThat(states.size()).isPositive();
        assertThat(states.get(0).path("conceptId").asText()).isEqualTo(item.path("conceptId").asText());
        assertThat(states.get(0).path("evidenceItemIds").get(0).asText()).isEqualTo(itemId);
    }

    @Test
    @Order(15)
    void transferReturnsAReceiptAndTheReceiverCanRefuteThePremise() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var workspaces = URI.create(base).resolve("/v1/workbench/workspaces/");
        var transfer = HttpRequest.newBuilder(workspaces.resolve("native-report/transfer?to=native-copy"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.noBody()).build();
        var response = http.send(transfer, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("transfer receipt %s", response.body()).isEqualTo(200);
        var receipt = mapper.readTree(response.body());
        assertThat(receipt.required("fromWorkspace").asText()).isEqualTo("native-report");
        assertThat(receipt.required("toWorkspace").asText()).isEqualTo("native-copy");
        assertThat(receipt.required("claims").asInt()).isEqualTo(18);
        assertThat(receipt.required("evidenceLinks").asInt()).isEqualTo(18);
        assertThat(http.send(transfer, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(400);

        var request = java.util.Map.of("consent", true, "idempotencyKey", "native-transfer",
                "level", "INTRODUCTORY", "question", "Given that a magnetometer of the type used on research "
                + "vessels cannot detect a field change of a few nanoTesla, what does a survey of the "
                + "anomalies of the Pacific basin require?");
        var report = HttpRequest.newBuilder(workspaces.resolve("native-copy/reports"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(mapper.writeValueAsString(request))).build();
        var written = http.send(report, HttpResponse.BodyHandlers.ofString());
        assertThat(written.statusCode()).isEqualTo(201);
        var premise = mapper.readTree(written.body()).required("premise");
        assertThat(premise.required("status").asText()).isEqualTo("REFUTED");
        var observations = premise.required("refutingObservations");
        assertThat(observations.size()).isEqualTo(1);
        var local = observations.get(0);
        var hash = local.required("sourceSha256").asText();
        var text = local.required("excerpt").asText();
        assertThat(local.required("sourceId").asText())
                .isEqualTo(io.matrix.knowledge.acquisition.DocumentImporter.sourceId("native-copy", hash));
        assertThat(local.required("observationClaimId").asText())
                .isEqualTo(io.matrix.knowledge.acquisition.DocumentImporter.claimId("native-copy", hash, text));
    }

    @Test
    @Order(16)
    void nativeBundledWorkspacesLoadOnceAndRetainTheirContents() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        for (String name : java.util.List.of("photosynthesis", "logic")) {
            var workspace = URI.create(base).resolve("/v1/workbench/workspaces/" + name + "/");
            var request = HttpRequest.newBuilder(workspace.resolve("load"))
                    .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofString("{}")).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("load %s", name).isEqualTo(200);
            var receipt = mapper.readTree(response.body());
            assertThat(receipt.required("workspace").asText()).isEqualTo(name);
            assertThat(receipt.required("replaced").asBoolean()).isFalse();
            try (var resource = MatrixIT.class.getResourceAsStream("/knowledge/" + name + ".pack.json")) {
                var pack = mapper.readTree(java.util.Objects.requireNonNull(resource));
                for (String key : java.util.List.of("concepts", "sources", "claims", "representations",
                        "derivations", "revisions")) {
                    assertThat(receipt.required(key).asInt()).as("%s %s", name, key).isEqualTo(pack.path(key).size());
                }
            }
            var read = HttpRequest.newBuilder(workspace.resolve("claims"))
                    .timeout(Duration.ofSeconds(20)).GET().build();
            var saved = http.send(read, HttpResponse.BodyHandlers.ofString());
            assertThat(saved.statusCode()).isEqualTo(200);
            var claims = mapper.readTree(saved.body());
            assertThat(claims.size()).isPositive().isEqualTo(receipt.required("claims").asInt());
            assertThat(claims.required(0).required("proposition").asText()).isNotBlank();
            var refused = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(refused.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(refused.body()).required("refused").asBoolean()).isTrue();
            var after = http.send(read, HttpResponse.BodyHandlers.ofString());
            assertThat(after.statusCode()).isEqualTo(200);
            assertThat(mapper.readTree(after.body())).isEqualTo(claims);
        }
    }

    @Test
    @Order(17)
    void nativeInquiryReturnsBothVerdictsAndRecordsEachQuestionOnce() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var workspace = URI.create(base).resolve("/v1/workbench/workspaces/photosynthesis/");
        var load = HttpRequest.newBuilder(workspace.resolve("load"))
                .timeout(Duration.ofSeconds(20)).POST(BodyPublishers.noBody()).build();
        // When run alone this test loads the package. In the suite it is already present.
        assertThat(http.send(load, HttpResponse.BodyHandlers.discarding()).statusCode()).isIn(200, 409);
        String concept = io.matrix.knowledge.Ids.concept("photosynthesis", "Photosynthesis");
        String question = "What is photosynthesis?";
        String unsupported = "Since photosynthesis produces oxygen from carbon dioxide, "
                + "how much oxygen does a plant release in an hour?";
        var answered = askWorkspace(workspace, mapper, question);
        var withheld = askWorkspace(workspace, mapper, unsupported);
        var questions = http.send(HttpRequest.newBuilder(workspace.resolve("questions"))
                .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        var state = http.send(HttpRequest.newBuilder(workspace.resolve("capability/" + concept))
                .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        var claims = http.send(HttpRequest.newBuilder(workspace.resolve("claims"))
                .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(claims.statusCode()).isEqualTo(200);
        var records = mapper.readTree(claims.body());
        var claim = records.valueStream().filter(c -> concept.equals(c.required("conceptId").asText()))
                .filter(c -> "VERIFIED".equals(c.required("status").asText())).findFirst().orElseThrow();
        String claimId = claim.required("id").asText();
        var assessment = http.send(HttpRequest.newBuilder(workspace.resolve("claims/" + claimId + "/assessment"))
                .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(java.util.List.of(answered.statusCode(), withheld.statusCode(), questions.statusCode(),
                state.statusCode(), assessment.statusCode())).as("answer, refusal, history, capability, evidence")
                .containsExactly(200, 200, 200, 200, 200);

        var answer = mapper.readTree(answered.body());
        assertThat(answer.required("answered").asBoolean()).isTrue();
        assertThat(answer.required("support").required("value").asDouble())
                .isEqualTo(answer.required("supportScore").asDouble()).isPositive();
        assertThat(answer.required("claims").size()).isPositive();
        assertThat(answer.required("sources").size()).isPositive();
        var refusal = mapper.readTree(withheld.body());
        assertThat(refusal.required("answered").asBoolean()).isFalse();
        assertThat(refusal.required("abstentionReason").asText()).contains("premise");
        var premise = refusal.required("premise");
        assertThat(premise.required("status").asText()).isEqualTo("REFUTED");
        assertThat(premise.required("evidence").required(0).required("sourceId").asText()).isNotBlank();
        var history = mapper.readTree(questions.body());
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.valueStream().map(q -> q.required("question").asText()).toList())
                .containsExactlyInAnyOrder(question, unsupported);
        for (var recorded : history) {
            assertThat(recorded.required("timesAsked").asInt()).isEqualTo(1);
            assertThat(recorded.required("answered").asBoolean())
                    .isEqualTo(question.equals(recorded.required("question").asText()));
        }
        var capability = mapper.readTree(state.body());
        assertThat(capability.required("conceptId").asText()).isEqualTo(concept);
        assertThat(capability.required("stage").asText()).isEqualTo("UNKNOWN");
        var review = mapper.readTree(assessment.body());
        assertThat(review.required("claimId").asText()).isEqualTo(claimId);
        assertThat(review.required("supportingDetail").required(0).required("evidenceId"))
                .isEqualTo(review.required("supporting").required(0));
    }

    private static HttpResponse<String> askWorkspace(URI workspace, com.fasterxml.jackson.databind.ObjectMapper mapper,
                                                      String question) throws Exception {
        String body = mapper.writeValueAsString(java.util.Map.of("question", question, "level", "INTRODUCTORY"));
        return http.send(HttpRequest.newBuilder(workspace.resolve("ask"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @Order(18)
    void nativeTeachingReturnsStepsOutcomesAndCalibratedForecasts() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var fixture = URI.create(base).resolve("/v1/workbench/workspaces/photosynthesis/");
        var load = HttpRequest.newBuilder(fixture.resolve("load"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString("{}")).build();
        var loaded = http.send(load, HttpResponse.BodyHandlers.ofString());
        assertThat(loaded.statusCode()).isIn(200, 409);

        String id = io.matrix.knowledge.Ids.concept("photosynthesis", "Photosynthesis");
        var plan = http.send(HttpRequest.newBuilder(fixture.resolve("teaching-plan/" + id + "?level=INTRODUCTORY"))
                .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        String body = mapper.writeValueAsString(java.util.Map.of("conceptId", id, "expectedGain", 0));
        var legacy = http.send(HttpRequest.newBuilder(fixture.resolve("teach-back"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        var rebuilt = http.send(HttpRequest.newBuilder(fixture.resolve("teach-back-experiment"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(java.util.List.of(plan.statusCode(), legacy.statusCode(), rebuilt.statusCode()))
                .as("teaching plan, original evaluation, rebuilt experiment").containsExactly(200, 200, 200);

        var lesson = mapper.readTree(plan.body());
        assertThat(lesson.required("conceptId").asText()).isEqualTo(id);
        var first = lesson.required("steps").required(0);
        assertThat(first.required("statement").asText()).isNotBlank();
        assertThat(first.required("exercise").asText()).isNotBlank();
        assertThat(first.required("sourceIds").size()).isPositive();
        var evaluation = mapper.readTree(legacy.body());
        assertThat(evaluation.required("gainMeasured").asBoolean()).isTrue();
        var outcomes = evaluation.required("outcomes");
        assertThat(outcomes.size()).isPositive().isEqualTo(evaluation.required("itemsMeasured").asInt());
        assertThat(outcomes.required(0).required("itemId").asText()).isNotBlank();
        var experiment = mapper.readTree(rebuilt.body());
        assertThat(experiment.required("gainMeasured").asBoolean()).isTrue();
        assertThat(experiment.required("phases").size()).isEqualTo(4);
        assertThat(experiment.required("phases").required(0).required("name").asText()).isEqualTo("pre");
        var forecasts = experiment.required("forecasts");
        assertThat(forecasts.size()).isPositive().isEqualTo(experiment.required("calibration").required("count").asInt());
        assertThat(forecasts.required(0).required("itemId").asText()).isNotBlank();

        String missing = io.matrix.knowledge.Ids.concept("photosynthesis", "The Calvin-Benson cycle");
        var unpaired = http.send(HttpRequest.newBuilder(fixture.resolve("teach-back-experiment"))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(mapper.writeValueAsString(
                        java.util.Map.of("conceptId", missing, "expectedGain", 0)))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(unpaired.statusCode()).isEqualTo(200);
        var insufficient = mapper.readTree(unpaired.body());
        assertThat(insufficient.required("gainMeasured").asBoolean()).isFalse();
        assertThat(insufficient.required("metExpectation").asBoolean()).isFalse();
        assertThat(insufficient.required("probes").asInt()).isEqualTo(1);
        assertThat(insufficient.required("calibration").required("count").asInt()).isEqualTo(1);
        assertThat(insufficient.required("conclusion").asText()).contains("Insufficient data");
    }
}
