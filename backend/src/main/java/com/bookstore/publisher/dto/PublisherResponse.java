package com.bookstore.publisher.dto;

import com.bookstore.publisher.Publisher;

import java.util.UUID;

public record PublisherResponse(
        UUID id,
        String name,
        String address,
        String website,
        String phone,
        String email,
        String description,
        String country,
        String logoUrl,
        Integer foundedYear
) {

    public static PublisherResponse from(Publisher publisher) {
        return new PublisherResponse(publisher.getId(), publisher.getName(),
                publisher.getAddress(), publisher.getWebsite(), publisher.getPhone(),
                publisher.getEmail(), publisher.getDescription(), publisher.getCountry(),
                publisher.getLogoUrl(), publisher.getFoundedYear());
    }
}
