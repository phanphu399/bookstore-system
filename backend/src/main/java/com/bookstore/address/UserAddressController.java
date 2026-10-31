package com.bookstore.address;

import com.bookstore.address.dto.AddressResponse;
import com.bookstore.address.dto.CreateAddressRequest;
import com.bookstore.address.dto.UpdateAddressRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/me/addresses")
@Tag(name = "User Addresses", description = "Sổ địa chỉ nhận hàng của người dùng đang đăng nhập")
public class UserAddressController {

    private final UserAddressService addressService;

    public UserAddressController(UserAddressService addressService) {
        this.addressService = addressService;
    }

    @Operation(summary = "Lấy danh sách địa chỉ nhận hàng của tôi")
    @GetMapping
    public List<AddressResponse> list() {
        return addressService.list(CurrentUser.id());
    }

    @Operation(summary = "Lấy chi tiết một địa chỉ")
    @GetMapping("/{id}")
    public AddressResponse get(@PathVariable UUID id) {
        return addressService.get(CurrentUser.id(), id);
    }

    @Operation(summary = "Thêm mới một địa chỉ nhận hàng")
    @PostMapping
    public ResponseEntity<AddressResponse> create(@Valid @RequestBody CreateAddressRequest request) {
        AddressResponse created = addressService.create(CurrentUser.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Operation(summary = "Cập nhật địa chỉ nhận hàng")
    @PutMapping("/{id}")
    public ResponseEntity<AddressResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAddressRequest request
    ) {
        AddressResponse updated = addressService.update(CurrentUser.id(), id, request);
        return ResponseEntity.ok(updated);
    }

    @Operation(summary = "Xoá một địa chỉ nhận hàng")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        addressService.delete(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Đặt làm địa chỉ nhận hàng mặc định")
    @PatchMapping("/{id}/default")
    public ResponseEntity<AddressResponse> setDefault(@PathVariable UUID id) {
        AddressResponse response = addressService.setDefault(CurrentUser.id(), id);
        return ResponseEntity.ok(response);
    }
}
