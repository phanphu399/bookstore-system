package com.bookstore.common.security;

import java.util.UUID;

/** Principal đặt trong SecurityContext sau khi lọc JWT. */
public record AuthenticatedUser(UUID id, String email) {
}