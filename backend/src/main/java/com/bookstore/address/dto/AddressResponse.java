package com.bookstore.address.dto;

import com.bookstore.address.UserAddress;

import java.time.Instant;
import java.util.UUID;

public record AddressResponse(
        UUID id,
        String recipientName,
        String phone,
        String province,
        String district,
        String ward,
        String detailAddress,
        String fullAddress,
        Double latitude,
        Double longitude,
        boolean isDefault,
        Instant createdAt,
        Instant updatedAt
) {
    public static AddressResponse from(UserAddress address) {
        return new AddressResponse(
                address.getId(),
                address.getRecipientName(),
                address.getPhone(),
                address.getProvince(),
                address.getDistrict(),
                address.getWard(),
                address.getDetailAddress(),
                address.getFullAddress(),
                address.getLatitude(),
                address.getLongitude(),
                address.isDefault(),
                address.getCreatedAt(),
                address.getUpdatedAt()
        );
    }
}
