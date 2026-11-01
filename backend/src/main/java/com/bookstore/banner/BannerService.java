package com.bookstore.banner;

import com.bookstore.banner.dto.BannerResponse;
import com.bookstore.banner.dto.BannerUpsertRequest;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Banner trang chủ (V61): public đọc theo vị trí, admin CRUD dưới /api/admin/banners. */
@Service
public class BannerService {

    /** Preset màu — phải khớp bảng CHECK trong V61 và map bg-* ở frontend. */
    public static final Set<String> TONES = Set.of(
            "indigo", "blue", "rose", "slate", "emerald", "amber", "violet", "cyan");
    private static final Set<String> POSITIONS = Set.of("HERO", "SIDE", "WIDE");
    private static final Set<String> LAYOUTS = Set.of("SPLIT", "CENTER", "IMAGE");

    /**
     * Quy tắc hiển thị ép cứng (V78) — không chỉ là gợi ý ở UI: mỗi vị trí chỉ
     * hiển thị tối đa N banner đang bật trong cửa sổ thời gian. HERO làm carousel
     * nên không giới hạn (không có khoá → vô hạn).
     */
    private static final Map<String, Integer> MAX_PER_POSITION = Map.of("SIDE", 2, "WIDE", 4);

    private final BannerRepository bannerRepository;

    public BannerService(BannerRepository bannerRepository) {
        this.bannerRepository = bannerRepository;
    }

    /** Banner đang hiển thị cho khách (đã lọc cửa sổ thời gian), lọc thêm theo vị trí nếu có. */
    @Transactional(readOnly = true)
    public List<BannerResponse> visible(String position) {
        String wanted = position == null || position.isBlank()
                ? null
                : position.trim().toUpperCase(Locale.ROOT);
        if (wanted != null && !POSITIONS.contains(wanted)) {
            throw new BadRequestException("Vị trí banner không hợp lệ: " + position);
        }
        // Ép cứng số lượng hiển thị mỗi vị trí (V78): SIDE ≤ 2, WIDE ≤ 4, HERO vô hạn.
        Map<String, Long> perPosition = new HashMap<>();
        return bannerRepository.findVisible(Instant.now()).stream()
                .filter(b -> wanted == null || wanted.equals(b.getPosition()))
                .filter(b -> perPosition.merge(b.getPosition(), 1L, Long::sum)
                        <= MAX_PER_POSITION.getOrDefault(b.getPosition(), Integer.MAX_VALUE))
                .map(BannerResponse::from)
                .toList();
    }

    /** Admin: toàn bộ banner (kể cả tắt/hết hạn) để bảng quản lý thấy đủ. */
    @Transactional(readOnly = true)
    public List<BannerResponse> listAll() {
        return bannerRepository.findAllByOrderBySortOrderAscCreatedAtAsc().stream()
                .map(BannerResponse::from)
                .toList();
    }

    @Transactional
    public BannerResponse create(BannerUpsertRequest request) {
        Banner banner = new Banner();
        apply(banner, request);
        enforceVisibleSlots(banner, null);
        return BannerResponse.from(bannerRepository.save(banner));
    }

    @Transactional
    public BannerResponse update(UUID id, BannerUpsertRequest request) {
        Banner banner = find(id);
        apply(banner, request);
        enforceVisibleSlots(banner, id);
        return BannerResponse.from(bannerRepository.save(banner));
    }

    /**
     * Ghi nhận 1 lượt hiển thị banner (V78) — gọi từ public POST /api/banners/{id}/view.
     * Banner không tồn tại → 404, frontend track thất bại cũng không gây lỗi trang chủ.
     */
    @Transactional
    public void recordView(UUID id) {
        if (bannerRepository.incrementViewCount(id) == 0) {
            throw new NotFoundException("Banner không tồn tại.");
        }
    }

    /** Ghi nhận 1 lượt bấm CTA banner — gọi từ public POST /api/banners/{id}/click. */
    @Transactional
    public void recordClick(UUID id) {
        if (bannerRepository.incrementClickCount(id) == 0) {
            throw new NotFoundException("Banner không tồn tại.");
        }
    }

    /**
     * Sắp xếp lại banner theo thứ tự admin kéo thả: gán sort_order = 1..n theo danh
     * sách. So sánh theo vị trí hiển thị nên gửi theo thứ tự trong từng khối là đủ.
     */
    @Transactional
    public void reorder(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<Banner> changed = new ArrayList<>();
        int order = 1;
        for (UUID id : new LinkedHashSet<>(ids)) {
            if (id == null) {
                continue;
            }
            Banner banner = find(id);
            if (banner.getSortOrder() != order) {
                banner.setSortOrder(order);
                changed.add(banner);
            }
            order++;
        }
        bannerRepository.saveAll(changed);
    }

    @Transactional
    public void delete(UUID id) {
        bannerRepository.delete(find(id));
    }

    private void apply(Banner banner, BannerUpsertRequest request) {
        String position = request.position().trim().toUpperCase(Locale.ROOT);
        if (!POSITIONS.contains(position)) {
            throw new BadRequestException("Vị trí banner phải là HERO, SIDE hoặc WIDE.");
        }
        String tone = request.tone() == null || request.tone().isBlank()
                ? "indigo"
                : request.tone().trim().toLowerCase(Locale.ROOT);
        if (!TONES.contains(tone)) {
            throw new BadRequestException("Màu banner không có trong danh sách preset: " + tone);
        }
        String layout = request.layout() == null || request.layout().isBlank()
                ? "SPLIT"
                : request.layout().trim().toUpperCase(Locale.ROOT);
        if (!LAYOUTS.contains(layout)) {
            throw new BadRequestException("Bố cục banner phải là SPLIT, CENTER hoặc IMAGE.");
        }
        String href = trimToNull(request.ctaHref());
        if (href != null && !href.startsWith("/") && !href.toLowerCase(Locale.ROOT).startsWith("http")) {
            throw new BadRequestException("Link nút phải bắt đầu bằng '/' (nội bộ) hoặc http(s)://");
        }
        if (request.startsAt() != null && request.endsAt() != null
                && !request.endsAt().isAfter(request.startsAt())) {
            throw new BadRequestException("Thời gian kết thúc banner phải sau thời gian bắt đầu.");
        }

        banner.setPosition(position);
        banner.setEyebrow(trimToNull(request.eyebrow()));
        banner.setTitle(request.title().trim());
        banner.setDescription(trimToNull(request.description()));
        banner.setCtaLabel(trimToNull(request.ctaLabel()));
        banner.setCtaHref(href);
        banner.setTone(tone);
        banner.setLayout(layout);
        banner.setImageUrl(trimToNull(request.imageUrl()));
        banner.setVideoUrl(trimToNull(request.videoUrl()));
        banner.setVideoMuted(request.isVideoMuted() == null || request.isVideoMuted());
        banner.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        banner.setActive(request.active() == null || request.active());
        banner.setStartsAt(request.startsAt());
        banner.setEndsAt(request.endsAt());
    }

    /**
     * Ép cứng quy tắc hiển thị khi lưu (V78): banner nào đang hiển thị ngay bây giờ
     * (bật + cửa sổ thời gian bao hiện tại) ở SIDE/WIDE phải nằm trong số chỗ còn
     * trống. Banner chưa bật / ngoài khung giờ không tính → admin được lên lịch trước.
     */
    private void enforceVisibleSlots(Banner banner, UUID selfId) {
        int max = MAX_PER_POSITION.getOrDefault(banner.getPosition(), Integer.MAX_VALUE);
        if (max == Integer.MAX_VALUE || !currentlyVisible(banner)) {
            return;
        }
        long taken = bannerRepository.findVisible(Instant.now()).stream()
                .filter(b -> banner.getPosition().equals(b.getPosition()))
                .map(Banner::getId)
                .filter(id -> !id.equals(selfId))
                .count();
        if (taken >= max) {
            throw new BadRequestException(
                    "Vị trí " + banner.getPosition() + " chỉ hiển thị tối đa " + max
                            + " banner cùng lúc (đang có " + taken + "). "
                            + "Hãy tắt bớt hoặc dời cửa sổ thời gian rồi thử lại.");
        }
    }

    /** Banner vừa lưu có hiển thị ngay bây giờ không (bật + cửa sổ thời gian). */
    private static boolean currentlyVisible(Banner banner) {
        if (!banner.isActive()) {
            return false;
        }
        Instant now = Instant.now();
        Instant start = banner.getStartsAt();
        Instant end = banner.getEndsAt();
        return (start == null || !start.isAfter(now)) && (end == null || end.isAfter(now));
    }

    private Banner find(UUID id) {
        return bannerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Banner không tồn tại."));
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
