package com.bookstore.author.dto;

import com.bookstore.author.Author;

import java.util.UUID;

public record AuthorResponse(
        UUID id,
        String name,
        String bio,
        String country,
        Integer birthYear,
        Integer deathYear,
        String photoUrl,
        String website
) {

    public static AuthorResponse from(Author author) {
        return new AuthorResponse(author.getId(), author.getName(), author.getBio(), author.getCountry(),
                author.getBirthYear(), author.getDeathYear(), author.getPhotoUrl(), author.getWebsite());
    }
}
