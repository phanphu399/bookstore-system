package com.bookstore.address;

import com.bookstore.audit.AuditService;
import com.bookstore.address.dto.AddressResponse;
import com.bookstore.address.dto.CreateAddressRequest;
import com.bookstore.address.dto.UpdateAddressRequest;
import com.bookstore.common.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserAddressServiceTest {

    @Mock
    private UserAddressRepository addressRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private UserAddressService addressService;

    private UUID userId;
    private UUID addressId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        addressId = UUID.randomUUID();
    }

    @Test
    @DisplayName("Tạo địa chỉ đầu tiên sẽ tự động đặt làm mặc định")
    void createFirstAddress_automaticallyDefault() {
        when(addressRepository.countByUserId(userId)).thenReturn(0L);

        CreateAddressRequest request = new CreateAddressRequest(
                "Nguyễn Văn A",
                "0912345678",
                "Hồ Chí Minh",
                "Quận 1",
                "Phường Bến Nghé",
                "123 Lê Lợi",
                null,
                10.7769,
                106.7009,
                false
        );

        when(addressRepository.save(any(UserAddress.class))).thenAnswer(inv -> {
            UserAddress addr = inv.getArgument(0);
            addr.setId(addressId);
            return addr;
        });

        AddressResponse response = addressService.create(userId, request);

        assertThat(response.isDefault()).isTrue();
        assertThat(response.recipientName()).isEqualTo("Nguyễn Văn A");
        assertThat(response.phone()).isEqualTo("0912345678");
        assertThat(response.fullAddress()).contains("123 Lê Lợi");
        verify(addressRepository).save(any(UserAddress.class));
    }

    @Test
    @DisplayName("Tạo địa chỉ tiếp theo với isDefault = true sẽ xóa cờ mặc định cũ")
    void createDefaultAddress_clearsPreviousDefaults() {
        when(addressRepository.countByUserId(userId)).thenReturn(2L);

        CreateAddressRequest request = new CreateAddressRequest(
                "Nguyễn Văn B",
                "0987654321",
                "Hà Nội",
                "Hoàn Kiếm",
                "Hàng Trống",
                "45 Tràng Tiền",
                "45 Tràng Tiền, Hoàn Kiếm, Hà Nội",
                21.0285,
                105.8542,
                true
        );

        when(addressRepository.save(any(UserAddress.class))).thenAnswer(inv -> {
            UserAddress addr = inv.getArgument(0);
            addr.setId(addressId);
            return addr;
        });

        AddressResponse response = addressService.create(userId, request);

        verify(addressRepository).clearDefaultByUserId(userId);
        assertThat(response.isDefault()).isTrue();
    }

    @Test
    @DisplayName("Lấy danh sách địa chỉ của người dùng")
    void listAddresses() {
        UserAddress a1 = new UserAddress(
                userId, "A", "0912345678", "HCM", "Q1", "BN", "1 Lê Lợi", "1 Lê Lợi, Q1, HCM", 10.0, 106.0, true
        );
        a1.setId(UUID.randomUUID());

        when(addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId))
                .thenReturn(List.of(a1));

        List<AddressResponse> result = addressService.list(userId);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().recipientName()).isEqualTo("A");
    }

    @Test
    @DisplayName("Chỉnh sửa địa chỉ không tồn tại sẽ throw NotFoundException")
    void updateAddress_notFound_throwsException() {
        when(addressRepository.findByIdAndUserId(addressId, userId)).thenReturn(Optional.empty());

        UpdateAddressRequest request = new UpdateAddressRequest(
                "A", "0912345678", "HCM", "Q1", "BN", "1 Lê Lợi", null, null, null, false
        );

        assertThatThrownBy(() -> addressService.update(userId, addressId, request))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Đặt địa chỉ làm mặc định")
    void setDefaultAddress() {
        UserAddress addr = new UserAddress(
                userId, "A", "0912345678", "HCM", "Q1", "BN", "1 Lê Lợi", "1 Lê Lợi, Q1, HCM", 10.0, 106.0, false
        );
        addr.setId(addressId);

        when(addressRepository.findByIdAndUserId(addressId, userId)).thenReturn(Optional.of(addr));
        when(addressRepository.save(any(UserAddress.class))).thenAnswer(inv -> inv.getArgument(0));

        AddressResponse response = addressService.setDefault(userId, addressId);

        verify(addressRepository).clearDefaultByUserId(userId);
        assertThat(response.isDefault()).isTrue();
    }
}
