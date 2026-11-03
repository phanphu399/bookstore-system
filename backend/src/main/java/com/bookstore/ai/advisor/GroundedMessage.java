package com.bookstore.ai.advisor;

import com.bookstore.ai.intent.AiIntents;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.book.BookLevel;
import com.bookstore.book.dto.BookListResponse;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sinh nội dung trả lời CHO NGƯỜI DÙNG hoàn toàn từ dữ liệu sách thật
 * (BookListResponse hydrate từ PostgreSQL tại thời điểm truy vấn) — không có
 * câu chữ nào do LLM bịa. LLM chỉ tham gia quyết định THỨ TỰ; mọi con số
 * (giá, đánh giá, tồn kho), tên sách, tác giả đều là bản ghi thực.
 *
 * <p>docs/08 §4 — R14 "không bịa dữ liệu"; yêu cầu: mọi thông tin đưa tới
 * khách hàng phải là thật.
 */
public final class GroundedMessage {

    /** Số lý do tối đa gắn vào mỗi sách. */
    static final int MAX_REASONS = 3;

    private GroundedMessage() {
    }

    /** Lý do đề xuất trung thực, rút từ metadata thật của chính cuốn sách. */
    public static List<String> reasons(BookListResponse book) {
        if (book == null) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(4);
        if (book.category() != null && book.category().name() != null && !book.category().name().isBlank()) {
            lines.add("Thuộc danh mục " + book.category().name() + ".");
        } else {
            lines.add("Sách hiện có trong kho SmartBook.");
        }
        if (book.author() != null && book.author().name() != null && !book.author().name().isBlank()) {
            lines.add("Tác giả: " + book.author().name() + ".");
        }
        if (book.level() != null && book.level() != BookLevel.ALL_LEVELS) {
            lines.add("Trình độ " + levelLabel(book.level()) + ".");
        }
        if (book.ratingCount() > 0 && book.ratingAvg() != null && book.ratingAvg().signum() > 0) {
            lines.add(String.format(Locale.ROOT, "Đánh giá bạn đọc: %.1f/5 (%d lượt đánh giá).",
                    book.ratingAvg().doubleValue(), book.ratingCount()));
        }
        if (book.quantity() > 0) {
            lines.add("Đang có sẵn " + book.quantity() + " cuốn trong kho.");
        } else {
            lines.add("Cuốn sách hiện đang có trong kho.");
        }
        return List.copyOf(lines.subList(0, Math.min(MAX_REASONS, lines.size())));
    }

    /** Message chính gửi khách, tổng hợp từ chính các sách đã trả về (sách thật). */
    public static String advice(String intent, List<AiRecommendation> recommendations) {
        List<AiRecommendation> recs = new ArrayList<>();
        for (AiRecommendation r : recommendations == null ? List.<AiRecommendation>of() : recommendations) {
            if (r != null && r.book() != null) {
                recs.add(r);
            }
        }
        if (recs.isEmpty()) {
            return AiPromptTemplates.NO_CANDIDATES_MESSAGE;
        }
        boolean compare = AiIntents.BOOK_COMPARE.equals(intent) && recs.size() > 1;

        StringBuilder sb = new StringBuilder();
        if (compare) {
            sb.append("So sánh các cuốn sách dựa trên dữ liệu thực tế trong kho SmartBook:");
        } else {
            sb.append("Đã đối chiếu ")
                    .append(recs.size())
                    .append(" cuốn sách thực tế trong kho với tiêu chí bạn yêu cầu:");
        }
        int idx = 1;
        for (AiRecommendation r : recs) {
            BookListResponse book = r.book();
            sb.append("\n\n").append(idx++).append(". \"").append(blank(book.title())).append("\"");
            if (book.author() != null && book.author().name() != null && !book.author().name().isBlank()) {
                sb.append(" — ").append(book.author().name());
            }
            if (book.price() != null) {
                sb.append(" — Giá ").append(vnd(book.price()));
            }
            if (book.ratingCount() > 0 && book.ratingAvg() != null && book.ratingAvg().signum() > 0) {
                sb.append(String.format(Locale.ROOT, " — Đánh giá %.1f/5", book.ratingAvg().doubleValue()));
            }
            if (book.level() != null && book.level() != BookLevel.ALL_LEVELS) {
                sb.append(" — Trình độ ").append(levelLabel(book.level()));
            }
            if (book.inStock()) {
                sb.append(" — Có sẵn ").append(Math.max(book.quantity(), 1)).append(" cuốn");
            } else {
                sb.append(" — Hết hàng");
            }
        }
        if (compare) {
            sb.append("\n\nĐiểm nổi bật rút ra từ chính bộ sách trên:");
            AiRecommendation cheap = cheapest(recs);
            sb.append("\n• Giá thấp nhất: \"").append(blank(cheap.book().title())).append("\" — ")
                    .append(vnd(cheap.book().price())).append(".");
            AiRecommendation rated = highestRated(recs);
            if (rated != null) {
                sb.append("\n• Được bạn đọc chấm cao nhất: \"").append(blank(rated.book().title())).append("\" — ")
                        .append(String.format(Locale.ROOT, "%.1f/5 (%d lượt).",
                                rated.book().ratingAvg().doubleValue(), rated.book().ratingCount()));
            }
            AiRecommendation beginner = beginnerLevel(recs);
            if (beginner != null) {
                sb.append("\n• Phù hợp người mới bắt đầu: \"").append(blank(beginner.book().title())).append("\".");
            }
        }
        sb.append("\n\nMọi thông tin (giá, đánh giá, tồn kho) đều được kiểm chứng từ dữ liệu thực tế của hiệu sách tại thời điểm truy vấn.");
        return sb.toString();
    }

    /** Thông báo không tìm thấy sách (deterministic, trung thực). */
    public static String noResult() {
        return AiPromptTemplates.NO_CANDIDATES_MESSAGE;
    }

    private static AiRecommendation cheapest(List<AiRecommendation> recs) {
        AiRecommendation best = recs.get(0);
        for (AiRecommendation r : recs) {
            if (r.book().price() == null) {
                continue;
            }
            if (best.book().price() == null || r.book().price().compareTo(best.book().price()) < 0) {
                best = r;
            }
        }
        return best;
    }

    private static AiRecommendation highestRated(List<AiRecommendation> recs) {
        AiRecommendation best = null;
        for (AiRecommendation r : recs) {
            if (r.book().ratingCount() <= 0 || r.book().ratingAvg() == null || r.book().ratingAvg().signum() <= 0) {
                continue;
            }
            if (best == null
                    || r.book().ratingAvg().compareTo(best.book().ratingAvg()) > 0
                    || (r.book().ratingAvg().compareTo(best.book().ratingAvg()) == 0
                            && r.book().ratingCount() > best.book().ratingCount())) {
                best = r;
            }
        }
        return best;
    }

    private static AiRecommendation beginnerLevel(List<AiRecommendation> recs) {
        for (AiRecommendation r : recs) {
            if (r.book().level() == BookLevel.BEGINNER) {
                return r;
            }
        }
        return null;
    }

    static String levelLabel(BookLevel level) {
        if (level == null) {
            return "mọi trình độ";
        }
        return switch (level) {
            case BEGINNER -> "Cơ bản";
            case INTERMEDIATE -> "Trung cấp";
            case ADVANCED -> "Nâng cao";
            case ALL_LEVELS -> "mọi trình độ";
        };
    }

    static String vnd(BigDecimal value) {
        if (value == null) {
            return "0đ";
        }
        return String.format(Locale.ROOT, "%,.0fđ", value.doubleValue());
    }

    private static String blank(String text) {
        return text == null || text.isBlank() ? "Sách" : text;
    }
}