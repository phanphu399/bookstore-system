package com.bookstore.banner;

import com.bookstore.banner.dto.BannerResponse;
import com.bookstore.banner.dto.BannerUpsertRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Quản trị banner (V61) — nằm dưới /api/admin/** nên dùng chung quyền dashboard:view. */
@RestController
@RequestMapping("/api/admin/banners")
@Tag(name = "Admin Banners", description = "Quản lý nội dung banner trang chủ (chữ/màu/link/ảnh URL)")
public class AdminBannerController {

    private final BannerService bannerService;

    public AdminBannerController(BannerService bannerService) {
        this.bannerService = bannerService;
    }

    @Operation(summary = "Danh sách toàn bộ banner (admin)")
    @GetMapping
    public List<BannerResponse> list() {
        return bannerService.listAll();
    }

    @Operation(summary = "Tạo banner (admin)")
    @PostMapping
    public ResponseEntity<BannerResponse> create(@Valid @RequestBody BannerUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bannerService.create(request));
    }

    @Operation(summary = "Cập nhật banner (admin)")
    @PutMapping("/{id}")
    public BannerResponse update(@PathVariable UUID id, @Valid @RequestBody BannerUpsertRequest request) {
        return bannerService.update(id, request);
    }

    @Operation(summary = "Xoá banner (admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        bannerService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Sắp xếp lại thứ tự banner (admin) — kéo thả ở bảng quản lý.")
    @PutMapping("/reorder")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorder(@RequestBody List<UUID> ids) {
        bannerService.reorder(ids);
    }
}
