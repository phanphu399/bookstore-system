package com.bookstore.favorite;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface FavoriteRepository extends JpaRepository<Favorite, Favorite.FavoriteId> {

    @Query("select f from Favorite f where f.id.userId = :userId order by f.createdAt desc")
    List<Favorite> findByUserIdOrderByCreatedAtDesc(@Param("userId") UUID userId);

    @Query("select count(f) from Favorite f join Book b on b.id = f.id.bookId "
            + "where f.id.userId = :userId and b.active = true and b.deleted = false")
    long countActiveByUserId(@Param("userId") UUID userId);
}