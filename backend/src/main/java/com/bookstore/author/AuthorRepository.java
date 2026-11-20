package com.bookstore.author;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AuthorRepository extends JpaRepository<Author, UUID> {

    boolean existsByNameIgnoreCase(String name);

    Page<Author> findAllByNameContainingIgnoreCase(String name, Pageable pageable);

    Optional<Author> findByName(String name);
}