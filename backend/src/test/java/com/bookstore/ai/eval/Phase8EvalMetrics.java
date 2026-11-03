package com.bookstore.ai.eval;

import java.util.List;

/**
 * Phase 8 eval metrics — deterministic heuristic, khong LLM, khong LLM-as-judge.
 * Tinh pass rate, latency trung binh, grounded rate tu CaseResult (docs/phase8 §E).
 */
public final class Phase8EvalMetrics {

    private Phase8EvalMetrics() {
    }

    public record CaseResult(String id, String group, boolean pass, long latencyMs) {
    }

    /** Ty le lat / pass goc tinh theo latency trung binh (arithmetic mean). */
    public static double avgLatency(List<CaseResult> cases) {
        if (cases.isEmpty()) {
            return 0;
        }
        return cases.stream().mapToLong(CaseResult::latencyMs).average().orElse(0);
    }

    /** Ty le case grounded = pass / tong (heuristic deterministic, khong LLM judge). */
    public static double groundedRate(List<CaseResult> cases) {
        if (cases.isEmpty()) {
            return 0;
        }
        long pass = cases.stream().filter(CaseResult::pass).count();
        return (double) pass / cases.size();
    }
}
