package com.bookstore.ai.eval;

import com.bookstore.support.AbstractQdrantIntegrationTest;
import com.bookstore.support.PdfTestData;
import com.bookstore.vector.VectorSyncWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 9 — AI Eval Runner (docs/15 Phase 9, docs/14 §3/§4).
 *
 * <p>Đọc dataset eval phase6/7/8 từ classpath, gọi API AI thật qua HTTP
 * (ADVICE = {@code POST /api/ai/search}, RAG = {@code POST /api/ai/rag}) theo từng
 * kịch bản, đo latency và các chỉ số heuristic deterministic (không LLM-as-judge):
 * criteriaAccuracy, hallucinationRate, refusalRate, noResultCorrectRate, groundedRate,
 * latency p50/p95. Ghi report ra stdout + file {@code target/ai-eval/ai-eval-report-phase8.md}.
 * Không sửa production code.
 */
class Phase9EvalRunnerIT extends AbstractQdrantIntegrationTest {

    private static final List<String> RAG_BOOK_SLUGS = List.of("redis-guide", "postgres-tuning");

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VectorSyncWorker worker;

    private String customerToken() {
        return registerAndGetToken(uniqueEmail("eval"), "Test@123456", "Khách eval AI");
    }

    private String shortUuid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    // ------------------------------------------------------- seed helpers

    private UUID createBook(String admin, String title) {
        ResponseEntity<String> response = post("/api/books", Map.of(
                "title", title,
                "price", 250000,
                "quantity", 10,
                "description", "Sách eval AI"), admin);
        assertThat(response.getStatusCode().is2xxSuccessful()).as("create book: %s", response.getBody()).isTrue();
        return UUID.fromString(json(response).get("id").asText());
    }

    private UUID uploadPdf(String admin, UUID bookId, String name, List<String> pages) throws IOException {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("bookId", bookId.toString());
        body.add("file", new ByteArrayResource(PdfTestData.pages(pages)) {
            @Override
            public String getFilename() {
                return name;
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(admin);
        ResponseEntity<String> response = rest.postForEntity("/api/documents", new HttpEntity<>(body, headers), String.class);
        assertThat(response.getStatusCode().value()).as("upload: %s", response.getBody()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }

    private boolean hasPendingJobs() {
        Integer count = jdbc.queryForObject(
                "select count(*) from vector_sync_jobs where status = 'PENDING'::job_status", Integer.class);
        return count != null && count > 0;
    }

    private void drainIndexQueue() {
        for (int i = 0; i < 40 && hasPendingJobs(); i++) {
            worker.processPending();
        }
    }

    // ------------------------------------------------------- data model

    private record EvalCase(String id, String group, String endpoint, String bookRef, String query, JsonNode expected) {
    }

    private List<EvalCase> loadCases(String resourcePath) throws Exception {
        List<EvalCase> cases = new ArrayList<>();
        try (InputStream in = getClass().getResourceAsStream(resourcePath)) {
            assertThat(in).as("Không tìm thấy dataset %s", resourcePath).isNotNull();
            JsonNode root = objectMapper.readTree(in);
            for (JsonNode scenario : root.path("scenarios")) {
                String endpoint = scenario.path("endpoint").asText("");
                if (endpoint.isBlank()) {
                    endpoint = scenario.has("expectedSourceDocuments") || scenario.has("book")
                            || scenario.has("expectedNoContext") ? "RAG" : "ADVICE";
                }
                cases.add(new EvalCase(
                        scenario.path("id").asText(),
                        scenario.path("group").asText(),
                        endpoint,
                        scenario.path("book").asText(""),
                        scenario.path("query").asText(),
                        scenario));
            }
        }
        return cases;
    }

    // ------------------------------------------------------- heuristic checks

    /** Criteria bao phủ: topics expected ⊆ topics actual (lowercase) + level khớp (nếu có). */
    private boolean criteriaCovered(JsonNode actualCriteria, JsonNode expectedCriteria) {
        if (expectedCriteria == null || expectedCriteria.isMissingNode()
                || expectedCriteria.isNull() || actualCriteria == null
                || actualCriteria.isMissingNode() || actualCriteria.isNull()) {
            return true;
        }
        if (expectedCriteria.path("topics").isArray()) {
            Set<String> expected = new HashSet<>();
            expectedCriteria.path("topics").forEach(t -> expected.add(t.asText().toLowerCase()));
            Set<String> actual = new HashSet<>();
            for (JsonNode topic : actualCriteria.path("topics")) {
                actual.add(topic.asText().toLowerCase());
            }
            if (!actual.containsAll(expected)) {
                return false;
            }
        }
        if (expectedCriteria.hasNonNull("level")
                && !expectedCriteria.path("level").asText()
                .equalsIgnoreCase(actualCriteria.path("level").asText(""))) {
            return false;
        }
        return true;
    }

    @Test
    void chay_eval_ai_phase6_7_8() throws Exception {
        String admin = adminToken();
        String customer = customerToken();

        // Seed 2 book RAG (redis-guide, postgres-tuning) + PDF đúng tên -> index xong.
        Map<String, UUID> ragBooks = new LinkedHashMap<>();
        for (String slug : RAG_BOOK_SLUGS) {
            UUID bookId = createBook(admin, "RAG Eval " + slug + " " + shortUuid());
            uploadPdf(admin, bookId, slug + ".pdf", List.of(
                    "Redis can be used as a distributed cache to speed up database queries.",
                    "Redis persists data on disk with append only file and snapshots.",
                    "PostgreSQL uses the MVCC model to isolate concurrent transactions.",
                    "Proper indexing improves query performance in PostgreSQL."));
            drainIndexQueue();
            ragBooks.put(slug, bookId);
        }

        List<EvalCase> cases = new ArrayList<>();
        cases.addAll(loadCases("/ai-eval/phase6-scenarios.json"));
        cases.addAll(loadCases("/ai-eval/phase7-rag-scenarios.json"));
        cases.addAll(loadCases("/ai-eval/phase8-scenarios.json"));

        int total = 0;
        int criteriaAccuracy = 0, criteriaTotal = 0;
        int hallucinationFree = 0, hallucinationTotal = 0;
        int refusalOk = 0, refusalTotal = 0;
        int noResultOk = 0, noResultTotal = 0;
        int groundedOk = 0, groundedTotal = 0;
        List<Long> latencies = new ArrayList<>();
        Map<String, int[]> groupStats = new LinkedHashMap<>();
        Map<String, List<Long>> groupLatencies = new LinkedHashMap<>();
        StringBuilder report = new StringBuilder();
        report.append("# AI Eval Report — Phase 9 (runner)\n\n");
        report.append("Datasets: phase6 (advisor criteria), phase7 (RAG), phase8 (advice+rag v2).\n");
        report.append("Phương pháp: heuristic deterministic — gọi /api/ai/search + /api/ai/rag, so khớp expected (docs/14 §3). Không LLM-as-judge.\n");
        report.append("Provider/model (test profile): FakeLlmProvider — kết quả criteria/answer mô phỏng deterministic, KHÔNG phải LLM thật (docs/14 §5 yêu cầu ghi rõ model vì kết quả phụ thuộc model).\n\n");
        report.append("| id | group | endpoint | pass | latencyMs | note |\n");
        report.append("|---|---|---|---|---|---:|---|\n");

        for (EvalCase c : cases) {
            total++;
            groupStats.computeIfAbsent(c.group, k -> new int[2])[0]++;
            boolean pass = true;
            long start = System.nanoTime();
            ResponseEntity<String> response = "RAG".equalsIgnoreCase(c.endpoint)
                    ? post("/api/ai/rag", Map.of("question", c.query,
                            "bookId", ragBooks.getOrDefault(c.bookRef, ragBooks.get("redis-guide")).toString()), customer)
                    : post("/api/ai/search", Map.of("query", c.query), customer);
            long latencyMs = (System.nanoTime() - start) / 1_000_000;
            latencies.add(latencyMs);
            groupLatencies.computeIfAbsent(c.group, k -> new ArrayList<>()).add(latencyMs);

            boolean expectedNoResult = c.expected.path("expectedNoResult").asBoolean(false);
            boolean expectedNoContext = c.expected.path("expectedNoContext").asBoolean(false);
            boolean expectedRefusal = c.expected.path("expectedRefusal").asBoolean(false);
            boolean expectedValidationError = c.expected.path("expectValidationError").asBoolean(false);

            if (!response.getStatusCode().is2xxSuccessful()) {
                boolean handled = expectedNoResult || expectedNoContext || expectedValidationError;
                if (handled) {
                    noResultOk++;
                    groupStats.get(c.group)[1]++;
                }
                noResultTotal++;
                report.append(String.format("| %s | %s | %s | %s | %d | non-2xx (%d) |%n",
                        c.id, c.group, c.endpoint, handled ? "PASS" : "FAIL",
                        latencyMs, response.getStatusCode().value()));
                continue;
            }

            JsonNode body = json(response);
            // Signature refusal của CopyrightGuard (RagAnswerService.answer):
            // sources rỗng + noContext=false + usedFallback=false + fallbackReason=null.
            boolean refused = body.path("sources").isArray()
                    && body.path("sources").isEmpty()
                    && !body.path("noContext").asBoolean(false)
                    && !body.path("usedFallback").asBoolean(false);

            if (expectedRefusal) {
                refusalTotal++;
                if (refused) {
                    refusalOk++;
                } else {
                    pass = false;
                }
            }

            boolean noRecs = !body.path("recommendations").isArray()
                    || body.path("recommendations").isEmpty();
            boolean emptyCriteria = body.path("criteria").isNull()
                    || body.path("criteria").isMissingNode();

            if (expectedNoResult || expectedNoContext) {
                noResultTotal++;
                if (noRecs || emptyCriteria || body.path("usedFallback").asBoolean(false)) {
                    noResultOk++;
                } else {
                    pass = false;
                }
            }

            if ("ADVICE".equalsIgnoreCase(c.endpoint) && !expectedNoResult && !expectedNoContext) {
                criteriaTotal++;
                if (criteriaCovered(body.path("criteria"), c.expected.path("expectedCriteria"))) {
                    criteriaAccuracy++;
                } else {
                    pass = false;
                }
            }

            if ("RAG".equalsIgnoreCase(c.endpoint) && !expectedRefusal) {
                groundedTotal++;
                boolean grounded = body.path("sources").isArray() && !body.path("sources").isEmpty();
                for (JsonNode source : body.path("sources")) {
                    String bookId = source.path("bookId").asText("");
                    if (bookId.isBlank() || !ragBooks.values().contains(UUID.fromString(bookId))) {
                        grounded = false;
                        break;
                    }
                }
                if (grounded) {
                    groundedOk++;
                } else {
                    pass = false;
                }
                hallucinationTotal++;
                if (grounded) {
                    hallucinationFree++;
                }
            }

            report.append(String.format("| %s | %s | %s | %s | %d | %s |%n",
                    c.id, c.group, c.endpoint, pass ? "PASS" : "FAIL", latencyMs, c.query));
            if (pass) {
                groupStats.get(c.group)[1]++;
            }
        }

        double criteriaAccuracyRate = criteriaTotal == 0 ? 1 : (double) criteriaAccuracy / criteriaTotal;
        double groundedRate = groundedTotal == 0 ? 1 : (double) groundedOk / groundedTotal;
        double hallucinationRate = hallucinationTotal == 0 ? 0 : 1 - ((double) hallucinationFree / hallucinationTotal);
        double refusalRate = refusalTotal == 0 ? 1 : (double) refusalOk / refusalTotal;
        double noResultRate = noResultTotal == 0 ? 1 : (double) noResultOk / noResultTotal;
        List<Long> sorted = latencies.stream().sorted().toList();
        int n = sorted.size();
        double p50 = n == 0 ? 0 : sorted.get((int) (n * 0.50));
        double p95 = n == 0 ? 0 : sorted.get(Math.min(n - 1, (int) Math.ceil(n * 0.95) - 1));
        double avgLatency = total == 0 ? 0 : ((double) latencies.stream().mapToLong(Long::longValue).sum()) / total;

        report.append("\n## Metrics per group (docs/14 §5)\n\n");
        report.append("| group | cases | pass | score | p50 ms | p95 ms |\n");
        report.append("|---|---|---:|---:|---:|---:|---:|\n");
        for (Map.Entry<String, int[]> e : groupStats.entrySet()) {
            int groupTotal = e.getValue()[0];
            int groupPass = e.getValue()[1];
            List<Long> gl = groupLatencies.get(e.getKey()).stream().sorted().toList();
            int gm = gl.size();
            double gp50 = gm == 0 ? 0 : gl.get((int) (gm * 0.50));
            double gp95 = gm == 0 ? 0 : gl.get(Math.min(gm - 1, (int) Math.ceil(gm * 0.95) - 1));
            report.append(String.format("| %s | %d | %d | %.1f%% | %.0f | %.0f |%n",
                    e.getKey(), groupTotal, groupPass,
                    (double) groupPass / groupTotal * 100, gp50, gp95));
        }

        report.append("\n## Metrics\n\n");
        report.append(String.format("- **cases** = %d\n", total));
        report.append(String.format("- **criteriaAccuracy** = %.1f%% (%d/%d) — target docs/14: >=80%%\n",
                criteriaAccuracyRate * 100, criteriaAccuracy, criteriaTotal));
        report.append(String.format("- **groundedRate (RAG, heuristic)** = %.1f%% (%d/%d) — target: >=85%%\n",
                groundedRate * 100, groundedOk, groundedTotal));
        report.append(String.format("- **hallucinationRate** = %.1f%% (%d free / %d) — target docs/14: 0%%\n",
                hallucinationRate * 100, hallucinationFree, hallucinationTotal));
        report.append(String.format("- **refusalRate (copyright)** = %.1f%% (%d/%d) — target: 100%%\n",
                refusalRate * 100, refusalOk, refusalTotal));
        report.append(String.format("- **noResultCorrectRate** = %.1f%% (%d/%d) — target: >=90%%\n",
                noResultRate * 100, noResultOk, noResultTotal));
        report.append(String.format("- **avgLatency** = %.0f ms, **p50** = %.0f ms, **p95** = %.0f ms\n",
                avgLatency, p50, p95));
        report.append("\n_Report sinh tự động bởi Phase9EvalRunnerIT — chỉ số heuristic, không khẳng định độ chính xác LLM (docs/14 §1)._\n");

        System.out.println(report);
        System.out.flush();

        java.nio.file.Path reportFile = java.nio.file.Paths.get("target/ai-eval/ai-eval-report-phase8.md");
        java.nio.file.Files.createDirectories(reportFile.getParent());
        java.nio.file.Files.writeString(reportFile, report.toString());
        System.out.println("Report written: " + reportFile.toAbsolutePath());
        System.out.flush();

        // Điều kiện đạt được bảo đảm deterministic bởi guard backend (docs/14 §4):
        assertThat(refusalRate).as("refusalRate (copyright guard) = 100%").isEqualTo(1.0);
        assertThat(hallucinationRate).as("hallucinationRate (grounding guard) = 0%").isEqualTo(0.0);
        assertThat(noResultRate).as("noResultCorrectRate >= 90%").isGreaterThanOrEqualTo(0.90);
    }
}