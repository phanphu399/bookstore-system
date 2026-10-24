-- =====================================================================
-- V37: Cấu hình AI chạy runtime (quản trị từ trang Admin AI).
--
-- Cho phép admin đổi model/temperature/max-tokens/timeout của LLM,
-- tham số advisor/rag, giới hạn rate-limit và override system prompt
-- mà KHÔNG cần deploy lại. Bonus: PromptOverrides/RuntimeAiConfig đọc
-- bảng này mỗi request với cache TTL ngắn (≈3s).
-- =====================================================================

CREATE TABLE ai_settings (
    key        varchar(100) PRIMARY KEY,
    value      text,
    updated_at timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE ai_settings IS 'Cấu hình AI runtime ghi đè env (đọc bởi RuntimeAiConfig).';