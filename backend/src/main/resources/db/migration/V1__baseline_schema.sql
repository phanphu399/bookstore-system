-- =====================================================================
-- V1: Baseline schema — enum types + bảng lõi domain (docs/06-database-design.md §3, §4)
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ---------------------------------------------------------------- Enums (docs/06 §4)
CREATE TYPE user_status AS ENUM ('ACTIVE', 'LOCKED');
CREATE TYPE book_level AS ENUM ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'ALL_LEVELS');
CREATE TYPE sync_status AS ENUM ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED');
CREATE TYPE order_status AS ENUM ('PENDING', 'CONFIRMED', 'SHIPPING', 'DELIVERED', 'CANCELLED');
CREATE TYPE review_status AS ENUM ('PENDING', 'APPROVED', 'REJECTED');
CREATE TYPE job_status AS ENUM ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED');
CREATE TYPE ai_kind AS ENUM ('ADVISOR', 'RAG', 'SEARCH', 'EXPLAIN');

-- ---------------------------------------------------------------- users (docs/06 §3.1)
CREATE TABLE users (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email         varchar(255) NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    full_name     varchar(255) NOT NULL,
    phone         varchar(20),
    avatar_url    varchar(500),
    status        user_status NOT NULL DEFAULT 'ACTIVE',
    deleted       boolean NOT NULL DEFAULT false,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now()
);

-- Refresh token lưu hash SHA-256 (docs/12-security.md §2) — rotation + revocation
CREATE TABLE refresh_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash varchar(64) NOT NULL UNIQUE,
    jti        varchar(36) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    revoked    boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

-- ---------------------------------------------------------------- RBAC (docs/06 §3.2)
CREATE TABLE roles (
    id   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(50) NOT NULL UNIQUE,
    name varchar(100) NOT NULL
);

CREATE TABLE permissions (
    id   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(50) NOT NULL UNIQUE,
    name varchar(100) NOT NULL
);

CREATE TABLE user_roles (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE role_permissions (
    role_id       uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id uuid NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

-- ---------------------------------------------------------------- authors / publishers (docs/06 §3.3)
CREATE TABLE authors (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(255) NOT NULL,
    bio        text,
    country    varchar(100),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE publishers (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(255) NOT NULL,
    address    text,
    website    varchar(500),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------- categories (docs/06 §3.4)
CREATE TABLE categories (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name        varchar(255) NOT NULL,
    slug        varchar(255) NOT NULL UNIQUE,
    description text,
    parent_id   uuid REFERENCES categories(id),
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------- books — cột cơ bản
-- (cột AI metadata + search_tsv được thêm ở V2__ai_metadata_books.sql theo docs/06 §7)
CREATE TABLE books (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title             varchar(500) NOT NULL,
    slug              varchar(500) UNIQUE,
    isbn              varchar(20) UNIQUE,
    description       text,
    image_url         varchar(500),
    price             numeric(12, 2) NOT NULL CHECK (price >= 0),
    quantity          int NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    publication_year  int,
    author_id         uuid REFERENCES authors(id),
    publisher_id      uuid REFERENCES publishers(id),
    category_id       uuid REFERENCES categories(id),
    active            boolean NOT NULL DEFAULT true,
    sync_status       sync_status NOT NULL DEFAULT 'PENDING',
    embedding_version int NOT NULL DEFAULT 0,
    last_indexed_at   timestamptz,
    deleted           boolean NOT NULL DEFAULT false,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_books_category     ON books (category_id);
CREATE INDEX idx_books_author       ON books (author_id);
CREATE INDEX idx_books_publisher    ON books (publisher_id);
CREATE INDEX idx_books_price        ON books (price);
CREATE INDEX idx_books_sync_status  ON books (sync_status);

-- ---------------------------------------------------------------- carts / cart_items (docs/06 §3.6)
CREATE TABLE carts (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE cart_items (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    cart_id    uuid NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    book_id    uuid NOT NULL REFERENCES books(id),
    quantity   int NOT NULL CHECK (quantity > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (cart_id, book_id)
);

-- ---------------------------------------------------------------- orders / order_items (docs/06 §3.7)
CREATE TABLE orders (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number     varchar(20) NOT NULL UNIQUE,
    user_id          uuid NOT NULL REFERENCES users(id),
    status           order_status NOT NULL DEFAULT 'PENDING',
    shipping_name    varchar(255) NOT NULL,
    shipping_phone   varchar(20) NOT NULL,
    shipping_address text NOT NULL,
    note             text,
    total_amount     numeric(12, 2) NOT NULL CHECK (total_amount >= 0),
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_orders_user ON orders (user_id);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_items (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id   uuid NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    book_id    uuid NOT NULL REFERENCES books(id),
    book_title varchar(500) NOT NULL,
    unit_price numeric(12, 2) NOT NULL CHECK (unit_price >= 0),
    quantity   int NOT NULL CHECK (quantity > 0),
    subtotal   numeric(12, 2) NOT NULL CHECK (subtotal >= 0)
);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_items_book  ON order_items (book_id);

-- ---------------------------------------------------------------- reviews (docs/06 §3.8)
CREATE TABLE reviews (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid NOT NULL REFERENCES users(id),
    book_id    uuid NOT NULL REFERENCES books(id),
    rating     int NOT NULL CHECK (rating BETWEEN 1 AND 5),
    title      varchar(255),
    content    text,
    status     review_status NOT NULL DEFAULT 'PENDING',
    deleted    boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, book_id)
);
CREATE INDEX idx_reviews_book
    ON reviews (book_id, status)
    WHERE status = 'APPROVED' AND deleted = false;
CREATE INDEX idx_reviews_status ON reviews (status);