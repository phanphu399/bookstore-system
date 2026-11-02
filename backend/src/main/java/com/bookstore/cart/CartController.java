package com.bookstore.cart;

import com.bookstore.cart.dto.AddCartItemRequest;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.dto.UpdateCartItemRequest;
import com.bookstore.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Giỏ hàng của khách hàng đã đăng nhập (docs/07 §3). */
@RestController
@RequestMapping("/api/cart")
@Tag(name = "Cart", description = "Giỏ hàng của người đang đăng nhập (CUSTOMER)")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @Operation(summary = "Xem giỏ hàng")
    @GetMapping
    public CartResponse cart() {
        return cartService.get(CurrentUser.id());
    }

    @Operation(summary = "Thêm sản phẩm vào giỏ")
    @PostMapping("/items")
    public ResponseEntity<CartResponse> add(@Valid @RequestBody AddCartItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cartService.add(CurrentUser.id(), request));
    }

    @Operation(summary = "Cập nhật số lượng sản phẩm trong giỏ")
    @PatchMapping("/items/{itemId}")
    public CartResponse update(@PathVariable UUID itemId, @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.update(CurrentUser.id(), itemId, request);
    }

    @Operation(summary = "Xoá sản phẩm khỏi giỏ")
    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<Void> remove(@PathVariable UUID itemId) {
        cartService.remove(CurrentUser.id(), itemId);
        return ResponseEntity.noContent().build();
    }
}