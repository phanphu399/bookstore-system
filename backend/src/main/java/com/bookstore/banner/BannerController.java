package com.bookstore.banner;

import com.bookstore.banner.dto.BannerResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Banner trang chủ (V61): đọc public; ghi qua {@code /api/admin/banners}. */
@RestController
@RequestMapping("/api/banners")
@Tag(name = "Banners", description = "Banner trang chủ — đọc public, quản lý bởi admin")
public class BannerController {

    private final BannerService bannerService;

    public BannerController(BannerService bannerService) {
        this.bannerService = bannerService;
    }

    @Operation(summary = "Danh sách banner đang hiển thị (public)")
    @GetMapping
    public List<BannerResponse> list(@RequestParam(required = false) String position) {
        return bannerService.visible(position);
    }

    @Operation(summary = "Ghi nhận lượt xem banner (public, V78)")
    @PostMapping("/{id}/view")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordView(@PathVariable UUID id) {
        bannerService.recordView(id);
    }

    @Operation(summary = "Ghi nhận lượt bấm banner (public, V78)")
    @PostMapping("/{id}/click")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordClick(@PathVariable UUID id) {
        bannerService.recordClick(id);
    }
}
