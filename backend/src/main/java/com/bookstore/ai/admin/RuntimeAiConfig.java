package com.bookstore.ai.admin;

import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.ai.prompt.PromptOverrides;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.config.AiProperties;
import com.bookstore.config.RagProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cấu hình AI chạy runtime đọc từ bảng {@code ai_settings} (docs/08 §11) — ghi đè
 * env mặc định mà không cần deploy. Khớp nối:
 * <ul>
 *   <li>LLM: model/temperature/max-tokens/timeout (mỗi request qua {@code OpenAiLlmProvider}).</li>
 *   <li>Advisor: candidateTopK / maxRecommendations / maxQueryLength.</li>
 *   <li>RAG: topK / scoreThreshold.</li>
 *   <li>Rate limit: enabled / per-user-per-hour / admin-per-hour.</li>
 *   <li>System prompt: override toàn bộ 4 hệ prompt (qua {@link PromptOverrides}).</li>
 * </ul>
 *
 * <p>Bất biến: {@code apiKey}/{@code baseUrl} của LLM build {@code ChatModel} ngay khi
 * start nên thay đổi hai khoá này ĐÒI HỎI restart — chúng không nằm trong whitelist
 * chỉnh sửa, UI hiển thị dạng read-only ({@code restartOnly}).
 */
@Service
public class RuntimeAiConfig {

    private static final Logger log = LoggerFactory.getLogger(RuntimeAiConfig.class);

    /** Cache TTL rất ngắn để cấu hình đổi là phản ứng ngay mà vẫn gom SQL. */
    private static final long CACHE_TTL_MS = 3000L;

    public static final String LLM_MODEL = "llm.model";
    public static final String LLM_TEMPERATURE = "llm.temperature";
    public static final String LLM_MAX_TOKENS = "llm.max_tokens";
    public static final String LLM_TIMEOUT_MS = "llm.timeout_ms";

    public static final String ADVISOR_CANDIDATE_TOP_K = "advisor.candidate_top_k";
    public static final String ADVISOR_MAX_RECOMMENDATIONS = "advisor.max_recommendations";
    public static final String ADVISOR_MAX_QUERY_LENGTH = "advisor.max_query_length";

    public static final String RAG_TOP_K = "rag.top_k";
    public static final String RAG_SCORE_THRESHOLD = "rag.score_threshold";

    public static final String RATE_LIMIT_ENABLED = "rate_limit.enabled";
    public static final String RATE_LIMIT_PER_USER = "rate_limit.per_user_hour";
    public static final String RATE_LIMIT_ADMIN = "rate_limit.admin_hour";

    /** Khoá hệ prompt — không cho xoá về null; value trống = dùng prompt mặc định. */
    private static final Set<String> EDITABLE_KEYS = Set.of(
            LLM_MODEL, LLM_TEMPERATURE, LLM_MAX_TOKENS, LLM_TIMEOUT_MS,
            ADVISOR_CANDIDATE_TOP_K, ADVISOR_MAX_RECOMMENDATIONS, ADVISOR_MAX_QUERY_LENGTH,
            RAG_TOP_K, RAG_SCORE_THRESHOLD,
            RATE_LIMIT_ENABLED, RATE_LIMIT_PER_USER, RATE_LIMIT_ADMIN,
            AiPromptTemplates.PROMPT_KEY_CRITERIA, AiPromptTemplates.PROMPT_KEY_RANKING,
            AiPromptTemplates.PROMPT_KEY_ADVISOR,
            AiPromptTemplates.PROMPT_KEY_RAG, AiPromptTemplates.PROMPT_KEY_IMAGE);

    private final AiSettingsRepository settingsRepository;
    private final AiProperties aiProperties;
    private final RagProperties ragProperties;

    private volatile Map<String, String> values = Map.of();
    private volatile long loadedAt = 0L;

    public RuntimeAiConfig(AiSettingsRepository settingsRepository,
                           AiProperties aiProperties,
                           RagProperties ragProperties) {
        this.settingsRepository = settingsRepository;
        this.aiProperties = aiProperties;
        this.ragProperties = ragProperties;
    }

    @PostConstruct
    void bindPromptResolver() {
        PromptOverrides.bind(this::getByKeyOrNull);
        log.info("RuntimeAiConfig sẵn sàng — prompt/LLM/RAG/rate-limit có thể ghi đè qua ai_settings.");
    }

    // ---------------------------------------------------------------- getters

    public String get(String key, String fallback) {
        String value = snapshot().get(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    public boolean getBoolean(String key, boolean fallback) {
        String value = snapshot().get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return "true".equalsIgnoreCase(value.trim())
                || "1".equals(value.trim())
                || "on".equalsIgnoreCase(value.trim());
    }

    public int getInt(String key, int fallback) {
        String value = snapshot().get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            log.warn("ai_settings[{}] không phải số nguyên ('{}'), dùng fallback={}", key, value, fallback);
            return fallback;
        }
    }

    public double getDouble(String key, double fallback) {
        String value = snapshot().get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException ex) {
            log.warn("ai_settings[{}] không phải số thực ('{}'), dùng fallback={}", key, value, fallback);
            return fallback;
        }
    }

    /** Đọc prompt override (null khi chưa set) — dùng bởi PromptOverrides. */
    private String getByKeyOrNull(String key) {
        return snapshot().get(key);
    }

    // ------------------------------------------------------------ admin writes

    @Transactional
    public void put(String key, String value) {
        String normalizedKey = normalizeKey(key);
        if (!EDITABLE_KEYS.contains(normalizedKey)) {
            throw new BadRequestException("Không cho phép chỉnh sửa cấu hình '" + normalizedKey + "'.");
        }
        String normalizedValue = validate(normalizedKey, value);
        AiSetting setting = settingsRepository.findById(normalizedKey).orElseGet(() -> {
            AiSetting created = new AiSetting();
            created.setKey(normalizedKey);
            return created;
        });
        setting.setValue(normalizedValue);
        settingsRepository.save(setting);
        invalidate();
        log.info("ai_settings: {} = {} (admin đổi)", normalizedKey, redact(normalizedKey, normalizedValue));
    }

    @Transactional
    public void delete(String key) {
        String normalizedKey = normalizeKey(key);
        if (!EDITABLE_KEYS.contains(normalizedKey)) {
            throw new BadRequestException("Không cho phép xoá cấu hình '" + normalizedKey + "'.");
        }
        if (normalizedKey.startsWith("ai.prompt.") || normalizedKey.startsWith("llm.") || normalizedKey.startsWith("rag.")) {
            // Khi xoá -> quay về env mặc định. Với prompt, xoá = dùng prompt gốc.
        }
        settingsRepository.findById(normalizedKey).ifPresent(setting -> settingsRepository.delete(setting));
        invalidate();
        log.info("ai_settings: xoá {} (trở về env mặc định)", normalizedKey);
    }

    // ------------------------------------------------------------ admin view

    /** Danh sách mọi khoá (kể cả restart-only) để hiển thị ở Admin AI. */
    public List<SettingItem> effectiveSettings() {
        Map<String, String> current = snapshot();
        List<SettingItem> items = new ArrayList<>();
        items.add(textItem(LLM_MODEL, "Model LLM", effectiveModel(), defaultModel(), current));
        items.add(doubleItem(LLM_TEMPERATURE, "Temperature", effectiveTemperature(), defaultTemperature(), current));
        items.add(intItem(LLM_MAX_TOKENS, "Max tokens", effectiveMaxTokens(), defaultMaxTokens(), current));
        items.add(longItem(LLM_TIMEOUT_MS, "Timeout (ms)", effectiveTimeoutMs(), defaultTimeoutMs(), current));

        items.add(intItem(ADVISOR_CANDIDATE_TOP_K, "Advisor: candidate top-k", effectiveCandidateTopK(), defaultCandidateTopK(), current));
        items.add(intItem(ADVISOR_MAX_RECOMMENDATIONS, "Advisor: số đề xuất tối đa", effectiveMaxRecommendations(), defaultMaxRecommendations(), current));
        items.add(intItem(ADVISOR_MAX_QUERY_LENGTH, "Advisor: max query length", effectiveMaxQueryLength(), defaultMaxQueryLength(), current));

        items.add(intItem(RAG_TOP_K, "RAG: top-k chunk", effectiveRagTopK(), defaultRagTopK(), current));
        items.add(doubleItem(RAG_SCORE_THRESHOLD, "RAG: ngưỡng score", effectiveRagScoreThreshold(), defaultRagScoreThreshold(), current));

        items.add(boolItem(RATE_LIMIT_ENABLED, "Rate limit: bật/tắt", effectiveRateLimitEnabled(), defaultRateLimitEnabled(), current));
        items.add(intItem(RATE_LIMIT_PER_USER, "Rate limit: user/giờ", effectivePerUserPerHour(), defaultPerUserPerHour(), current));
        items.add(intItem(RATE_LIMIT_ADMIN, "Rate limit: admin/giờ", effectiveAdminPerHour(), defaultAdminPerHour(), current));

        items.add(textItem(AiPromptTemplates.PROMPT_KEY_CRITERIA, "Prompt: trích tiêu chí",
                AiPromptTemplates.criteriaExtractionSystem(), AiPromptTemplates.criteriaExtractionText(), current));
        items.add(textItem(AiPromptTemplates.PROMPT_KEY_ADVISOR, "Prompt: advisor gộp (đang dùng)",
                AiPromptTemplates.advisorSystem(effectiveMaxRecommendations()),
                AiPromptTemplates.advisorText(effectiveMaxRecommendations()), current));
        items.add(textItem(AiPromptTemplates.PROMPT_KEY_RANKING, "Prompt: xếp hạng",
                AiPromptTemplates.rankingSystem(effectiveMaxRecommendations()),
                AiPromptTemplates.rankingText(effectiveMaxRecommendations()), current));
        items.add(textItem(AiPromptTemplates.PROMPT_KEY_RAG, "Prompt: RAG tổng hợp",
                AiPromptTemplates.ragAnswerSystem(), AiPromptTemplates.ragAnswerText(), current));
        items.add(textItem(AiPromptTemplates.PROMPT_KEY_IMAGE, "Prompt: phân tích ảnh",
                AiPromptTemplates.imageAnalysisSystem(), AiPromptTemplates.imageAnalysisText(), current));
        return items;
    }

    /** Giá trị hiệu lực nhanh cho overview: mô hình đang dùng + mode bật/tắt. */
    public String effectiveModel() {
        return get(LLM_MODEL, defaultModel());
    }

    public double effectiveTemperature() {
        return getDouble(LLM_TEMPERATURE, defaultTemperature());
    }

    public int effectiveMaxTokens() {
        return getInt(LLM_MAX_TOKENS, defaultMaxTokens());
    }

    public long effectiveTimeoutMs() {
        return getInt(LLM_TIMEOUT_MS, (int) defaultTimeoutMs());
    }

    public int effectiveCandidateTopK() {
        return getInt(ADVISOR_CANDIDATE_TOP_K, defaultCandidateTopK());
    }

    public int effectiveMaxRecommendations() {
        return getInt(ADVISOR_MAX_RECOMMENDATIONS, defaultMaxRecommendations());
    }

    public int effectiveMaxQueryLength() {
        return getInt(ADVISOR_MAX_QUERY_LENGTH, defaultMaxQueryLength());
    }

    public int effectiveRagTopK() {
        return getInt(RAG_TOP_K, defaultRagTopK());
    }

    public double effectiveRagScoreThreshold() {
        return getDouble(RAG_SCORE_THRESHOLD, defaultRagScoreThreshold());
    }

    public boolean effectiveRateLimitEnabled() {
        return getBoolean(RATE_LIMIT_ENABLED, defaultRateLimitEnabled());
    }

    public int effectivePerUserPerHour() {
        return getInt(RATE_LIMIT_PER_USER, defaultPerUserPerHour());
    }

    public int effectiveAdminPerHour() {
        return getInt(RATE_LIMIT_ADMIN, defaultAdminPerHour());
    }

    // ------------------------------------------------------------ defaults

    private String defaultModel() {
        return aiProperties.llm().model();
    }

    private double defaultTemperature() {
        return aiProperties.llm().temperature();
    }

    private int defaultMaxTokens() {
        return aiProperties.llm().maxTokens();
    }

    private long defaultTimeoutMs() {
        return aiProperties.llm().timeoutMs();
    }

    private int defaultCandidateTopK() {
        return aiProperties.advisor().candidateTopK();
    }

    private int defaultMaxRecommendations() {
        return aiProperties.advisor().maxRecommendations();
    }

    private int defaultMaxQueryLength() {
        return aiProperties.advisor().maxQueryLength();
    }

    private int defaultRagTopK() {
        return ragProperties.topK();
    }

    private double defaultRagScoreThreshold() {
        return ragProperties.scoreThreshold();
    }

    private boolean defaultRateLimitEnabled() {
        return Boolean.TRUE.equals(aiProperties.rateLimit().enabled());
    }

    private int defaultPerUserPerHour() {
        return aiProperties.rateLimit().perUserPerHour();
    }

    private int defaultAdminPerHour() {
        return aiProperties.rateLimit().adminPerHour();
    }

    // ------------------------------------------------------------ helpers

    private SettingItem textItem(String key, String label, String effective, String defaultValue, Map<String, String> current) {
        boolean overridden = current.containsKey(key) && current.get(key) != null;
        return new SettingItem(key, label, effective, defaultValue,
                overridden ? "CUSTOM" : "ENV", true, false, overridden);
    }

    private SettingItem intItem(String key, String label, Object effective, Object defaultValue, Map<String, String> current) {
        return numericItem(key, label, String.valueOf(effective), String.valueOf(defaultValue), current);
    }

    private SettingItem longItem(String key, String label, long effective, long defaultValue, Map<String, String> current) {
        return numericItem(key, label, String.valueOf(effective), String.valueOf(defaultValue), current);
    }

    private SettingItem doubleItem(String key, String label, double effective, double defaultValue, Map<String, String> current) {
        return numericItem(key, label, String.valueOf(effective), String.valueOf(defaultValue), current);
    }

    private SettingItem boolItem(String key, String label, boolean effective, boolean defaultValue, Map<String, String> current) {
        return numericItem(key, label, String.valueOf(effective), String.valueOf(defaultValue), current);
    }

    private SettingItem numericItem(String key, String label, String effective, String defaultValue, Map<String, String> current) {
        boolean overridden = current.containsKey(key) && current.get(key) != null;
        return new SettingItem(key, label, effective, defaultValue,
                overridden ? "CUSTOM" : "ENV", true, false, overridden);
    }

    private String normalizeKey(String key) {
        return key == null ? "" : key.trim();
    }

    /** Validate theo loại khoá; trả về giá trị chuẩn hoá (trim). */
    private String validate(String key, String value) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException("Giá trị cấu hình không được để trống.");
        }
        String trimmed = value.trim();
        switch (key) {
            case LLM_TEMPERATURE, RAG_SCORE_THRESHOLD -> {
                double d = parseDouble(key, trimmed);
                if (key.equals(LLM_TEMPERATURE) && (d < 0 || d > 2)) {
                    throw new BadRequestException("Temperature phải nằm trong [0, 2].");
                }
                if (key.equals(RAG_SCORE_THRESHOLD) && (d < 0 || d > 1)) {
                    throw new BadRequestException("Ngưỡng score phải nằm trong [0, 1].");
                }
            }
            case LLM_MAX_TOKENS, LLM_TIMEOUT_MS, ADVISOR_CANDIDATE_TOP_K, ADVISOR_MAX_RECOMMENDATIONS,
                    ADVISOR_MAX_QUERY_LENGTH, RAG_TOP_K, RATE_LIMIT_PER_USER, RATE_LIMIT_ADMIN -> {
                int i = parseInt(key, trimmed);
                if (i <= 0) {
                    throw new BadRequestException("Giá trị phải là số nguyên dương.");
                }
            }
            case RATE_LIMIT_ENABLED -> {
                if (!"true".equalsIgnoreCase(trimmed) && !"false".equalsIgnoreCase(trimmed)
                        && !"1".equals(trimmed) && !"0".equals(trimmed)) {
                    throw new BadRequestException("Chỉ chấp nhận true/false.");
                }
            }
            default -> {
                // prompt keys — giữ nguyên văn bản (đã trim).
            }
        }
        return trimmed;
    }

    private double parseDouble(String key, String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            throw new BadRequestException("'" + value + "' không phải số thực cho " + key + ".");
        }
    }

    private int parseInt(String key, String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw new BadRequestException("'" + value + "' không phải số nguyên cho " + key + ".");
        }
    }

    /** Che chắn giá trị nhạy cảm khi log. */
    private String redact(String key, String value) {
        // key ai_settings hiện không chứa secret, để đơn giản trả nguyên giá trị.
        return value;
    }

    private Map<String, String> snapshot() {
        long now = System.currentTimeMillis();
        if (now - loadedAt > CACHE_TTL_MS) {
            reload();
        }
        return values;
    }

    private synchronized void reload() {
        long now = System.currentTimeMillis();
        if (now - loadedAt <= CACHE_TTL_MS) {
            return;
        }
        Map<String, String> map = new LinkedHashMap<>();
        for (AiSetting setting : settingsRepository.findAll()) {
            if (setting.getValue() != null) {
                map.put(setting.getKey(), setting.getValue());
            }
        }
        values = Map.copyOf(map);
        loadedAt = now;
    }

    private void invalidate() {
        loadedAt = 0L;
    }

    /** Item hiển thị ở giao diện Admin AI. */
    public record SettingItem(String key, String label, String effectiveValue, String defaultValue,
                              String source, boolean editable, boolean restartOnly, boolean overridden) {
    }
}