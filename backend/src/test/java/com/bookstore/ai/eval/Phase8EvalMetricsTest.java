package com.bookstore.ai.eval;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Phase8EvalMetricsTest {

    private static Phase8EvalMetrics.CaseResult done(String group, boolean pass, long latencyMs) {
        return new Phase8EvalMetrics.CaseResult("c-" + latencyMs, group, pass, latencyMs);
    }

    @Test
    void avgLatency_tinh_trung_binh_so_hoc() {
        List<Phase8EvalMetrics.CaseResult> cases = List.of(
                done("g1", true, 100),
                done("g1", true, 300)
        );
        assertThat(Phase8EvalMetrics.avgLatency(cases)).isEqualTo(200);
    }

    @Test
    void avgLatency_empty_tra_0() {
        assertThat(Phase8EvalMetrics.avgLatency(List.of())).isEqualTo(0);
    }

    @Test
    void groundedRate_tinh_ty_le_pass_deterministic() {
        List<Phase8EvalMetrics.CaseResult> cases = List.of(
                done("g1", true, 100),
                done("g1", false, 200),
                done("g1", true, 300)
        );
        assertThat(Phase8EvalMetrics.groundedRate(cases)).isCloseTo(2.0 / 3.0, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void groundedRate_empty_tra_0() {
        assertThat(Phase8EvalMetrics.groundedRate(List.of())).isEqualTo(0);
    }
}
