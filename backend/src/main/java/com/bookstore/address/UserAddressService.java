package com.bookstore.address;

import com.bookstore.address.dto.AddressResponse;
import com.bookstore.address.dto.CreateAddressRequest;
import com.bookstore.address.dto.UpdateAddressRequest;
import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.common.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class UserAddressService {

    private final UserAddressRepository addressRepository;
    /** Nhật ký thao tác địa chỉ của khách (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;

    public UserAddressService(UserAddressRepository addressRepository, AuditService auditService) {
        this.addressRepository = addressRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(UUID userId) {
        return addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId)
                .stream()
                .map(AddressResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AddressResponse get(UUID userId, UUID addressId) {
        UserAddress address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Địa chỉ không tồn tại hoặc bạn không có quyền truy cập"));
        return AddressResponse.from(address);
    }

    public AddressResponse create(UUID userId, CreateAddressRequest request) {
        long count = addressRepository.countByUserId(userId);
        boolean makeDefault = count == 0 || Boolean.TRUE.equals(request.isDefault());

        if (makeDefault && count > 0) {
            addressRepository.clearDefaultByUserId(userId);
        }

        String fullAddress = buildFullAddress(
                request.detailAddress(),
                request.ward(),
                request.district(),
                request.province(),
                request.fullAddress()
        );

        UserAddress address = new UserAddress(
                userId,
                request.recipientName().trim(),
                request.phone().trim(),
                request.province() != null ? request.province().trim() : null,
                request.district() != null ? request.district().trim() : null,
                request.ward() != null ? request.ward().trim() : null,
                request.detailAddress().trim(),
                fullAddress,
                request.latitude(),
                request.longitude(),
                makeDefault
        );

        UserAddress saved = addressRepository.save(address);
        // Sổ địa chỉ của khách: chỉ ghi có/không mặc định, không ghi nội dung địa chỉ.
        auditService.record(AuditActions.ADDRESS_CREATED, AuditActions.RESOURCE_ADDRESS,
                "Thêm địa chỉ giao hàng",
                "addressId=" + saved.getId() + ", mặc định=" + makeDefault);
        return AddressResponse.from(saved);
    }

    public AddressResponse update(UUID userId, UUID addressId, UpdateAddressRequest request) {
        UserAddress address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Địa chỉ không tồn tại hoặc bạn không có quyền chỉnh sửa"));

        boolean makeDefault = Boolean.TRUE.equals(request.isDefault());
        if (makeDefault && !address.isDefault()) {
            addressRepository.clearDefaultByUserId(userId);
            address.setDefault(true);
        }

        String fullAddress = buildFullAddress(
                request.detailAddress(),
                request.ward(),
                request.district(),
                request.province(),
                request.fullAddress()
        );

        address.setRecipientName(request.recipientName().trim());
        address.setPhone(request.phone().trim());
        address.setProvince(request.province() != null ? request.province().trim() : null);
        address.setDistrict(request.district() != null ? request.district().trim() : null);
        address.setWard(request.ward() != null ? request.ward().trim() : null);
        address.setDetailAddress(request.detailAddress().trim());
        address.setFullAddress(fullAddress);
        address.setLatitude(request.latitude());
        address.setLongitude(request.longitude());

        UserAddress updated = addressRepository.save(address);
        auditService.record(AuditActions.ADDRESS_UPDATED, AuditActions.RESOURCE_ADDRESS,
                "Cập nhật địa chỉ giao hàng", "addressId=" + addressId);
        return AddressResponse.from(updated);
    }

    public void delete(UUID userId, UUID addressId) {
        UserAddress address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Địa chỉ không tồn tại hoặc bạn không có quyền xoá"));

        boolean wasDefault = address.isDefault();
        addressRepository.delete(address);

        if (wasDefault) {
            List<UserAddress> remaining = addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId);
            if (!remaining.isEmpty()) {
                UserAddress nextDefault = remaining.getFirst();
                nextDefault.setDefault(true);
                addressRepository.save(nextDefault);
            }
        }
        // Ghi sau khi đã xoá (và đã chuyển mặc định sang địa chỉ còn lại nếu có).
        auditService.record(AuditActions.ADDRESS_DELETED, AuditActions.RESOURCE_ADDRESS,
                "Xoá địa chỉ giao hàng", "addressId=" + addressId + ", mặc định=" + wasDefault);
    }

    public AddressResponse setDefault(UUID userId, UUID addressId) {
        UserAddress address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Địa chỉ không tồn tại hoặc bạn không có quyền truy cập"));

        if (!address.isDefault()) {
            addressRepository.clearDefaultByUserId(userId);
            address.setDefault(true);
            address = addressRepository.save(address);
        }

        return AddressResponse.from(address);
    }

    private String buildFullAddress(String detail, String ward, String district, String province, String customFull) {
        if (customFull != null && !customFull.isBlank()) {
            return customFull.trim();
        }
        StringBuilder sb = new StringBuilder();
        if (detail != null && !detail.isBlank()) {
            sb.append(detail.trim());
        }
        if (ward != null && !ward.isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(ward.trim());
        }
        if (district != null && !district.isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(district.trim());
        }
        if (province != null && !province.isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(province.trim());
        }
        return sb.toString();
    }
}
