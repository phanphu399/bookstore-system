package com.bookstore.favorite;

import com.bookstore.common.security.CurrentUser;
import com.bookstore.favorite.dto.FavoriteCountResponse;
import com.bookstore.favorite.dto.FavoriteResponse;
import com.bookstore.favorite.dto.FavoriteStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/me/favorites")
@Tag(name = "Me", description = "Hồ sơ cá nhân của người đang đăng nhập")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @Operation(summary = "Danh sách sách yêu thích của tôi")
    @GetMapping
    public List<FavoriteResponse> list() {
        return favoriteService.list(CurrentUser.id());
    }

    @Operation(summary = "Số lượng sách yêu thích đang bán của tôi")
    @GetMapping("/count")
    public FavoriteCountResponse count() {
        return favoriteService.count(CurrentUser.id());
    }

    @Operation(summary = "Trạng thái yêu thích của một sách")
    @GetMapping("/status")
    public FavoriteStatusResponse status(@RequestParam UUID bookId) {
        return favoriteService.status(CurrentUser.id(), bookId);
    }

    @Operation(summary = "Thêm sách vào danh sách yêu thích")
    @PostMapping("/{bookId}")
    public FavoriteStatusResponse add(@PathVariable UUID bookId) {
        return favoriteService.add(CurrentUser.id(), bookId);
    }

    @Operation(summary = "Xoá sách khỏi danh sách yêu thích")
    @DeleteMapping("/{bookId}")
    public FavoriteStatusResponse remove(@PathVariable UUID bookId) {
        return favoriteService.remove(CurrentUser.id(), bookId);
    }
}