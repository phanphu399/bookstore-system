# 06 — Database Design (PostgreSQL 16)

> **Cơ sở dữ liệu:** PostgreSQL 16. **Nguồn sự thật duy nhất (Single Source of Truth)** cho toàn bộ dữ liệu nghiệp vụ.
> Toàn bộ cấu trúc cơ sở dữ liệu và dữ liệu mẫu được quản lý phiên bản nghiêm ngặt qua **Flyway Migrations (V1 → V79, gồm 76 file; các số V13, V15, V77 không dùng)**.

---

## 1. Quy ước thiết kế (Conventions)

- **Khóa chính (PK):** Kiểu `UUID` được sinh tự động bằng hàm `gen_random_uuid()`.
- **Quy tắc đặt tên:** `snake_case`; tên bảng ở dạng số nhiều (`books`, `orders`, `users`); khóa ngoại có hậu tố `_id`.
- **Dấu thời gian:** Mọi bảng nghiệp vụ đều bắt buộc có hai cột `created_at` và `updated_at` (kiểu `timestamptz`).
- **Xóa mềm (Soft Delete):** Áp dụng cột `deleted boolean DEFAULT false` trên các bảng người dùng, sách và tài liệu.
- **AI Metadata:** Sử dụng mảng chuỗi `text[]` kết hợp với chỉ mục GIN (`USING gin`) để tối ưu hóa việc truy vấn đa tiêu chí (`topics`, `purposes`, `target_readers`, `tags`).

---

## 2. Sơ đồ Thực thể Quan hệ (Entity-Relationship Diagram)

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : belongs_to
    ROLES ||--o{ ROLE_PERMISSIONS : has
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : belongs_to

    USERS ||--o{ CARTS : owns
    CARTS ||--o{ CART_ITEMS : contains
    BOOKS ||--o{ CART_ITEMS : added_in

    USERS ||--o{ ORDERS : places
    ORDERS ||--o{ ORDER_ITEMS : contains
    BOOKS ||--o{ ORDER_ITEMS : snapshotted_as

    USERS ||--o{ REVIEWS : writes
    BOOKS ||--o{ REVIEWS : reviewed_by

    CATEGORIES ||--o{ BOOKS : categorizes
    AUTHORS ||--o{ BOOKS : writes
    PUBLISHERS ||--o{ BOOKS : publishes

    BOOKS ||--o{ DOCUMENTS : has_source_for
    DOCUMENTS ||--o{ DOCUMENT_CHUNKS : split_into

    USERS ||--o{ AI_CONVERSATIONS : chats
    AI_CONVERSATIONS ||--o{ AI_MESSAGES : contains

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar phone
        varchar gender
        varchar avatar_url
        user_status status
        boolean deleted
    }

    BOOKS {
        uuid id PK
        varchar title
        varchar slug UK
        varchar isbn UK
        text description
        varchar image_url
        numeric price
        int quantity
        book_level level
        text_array topics
        text_array purposes
        text_array target_readers
        sync_status sync_status
        tsvector search_tsv
    }

    ORDERS {
        uuid id PK
        varchar order_number UK
        uuid user_id FK
        order_status status
        numeric total_amount
        varchar shipping_name
        varchar shipping_phone
        text shipping_address
    }

    ORDER_ITEMS {
        uuid id PK
        uuid order_id FK
        uuid book_id FK
        varchar book_title
        numeric unit_price
        int quantity
        numeric subtotal
    }

    REVIEWS {
        uuid id PK
        uuid user_id FK
        uuid book_id FK
        int rating
        varchar title
        text content
        review_status status
    }
```

---

## 3. Danh mục Chi tiết Các Bảng Nghiệp Vụ

### 3.1 Bảng `users` (Người dùng)
| Tên cột | Kiểu dữ liệu | Ràng buộc | Diễn giải |
|---|---|---|---|
| `id` | `uuid` | PK, `DEFAULT gen_random_uuid()` | Định danh người dùng |
| `email` | `varchar(255)` | NOT NULL, UNIQUE | Email chuẩn hóa chữ thường |
| `password_hash` | `varchar(100)` | NOT NULL | Mật khẩu mã hóa BCrypt |
| `full_name` | `varchar(255)` | NOT NULL | Họ và tên đầy đủ |
| `phone` | `varchar(20)` | NULLABLE | Số điện thoại liên hệ |
| `gender` | `varchar(20)` | NULLABLE | Giới tính (`MALE`, `FEMALE`, `OTHER`) phục vụ avatar |
| `avatar_url` | `varchar(500)` | NULLABLE | Link ảnh đại diện (nếu tự upload) |
| `status` | `user_status` | NOT NULL, `DEFAULT 'ACTIVE'` | Trạng thái: `ACTIVE`, `LOCKED` |
| `deleted` | `boolean` | NOT NULL, `DEFAULT false` | Đánh dấu xóa mềm |

### 3.2 Bảng `books` (Kho sách & AI Metadata)
| Tên cột | Kiểu dữ liệu | Ràng buộc | Diễn giải |
|---|---|---|---|
| `id` | `uuid` | PK, `DEFAULT gen_random_uuid()` | Định danh cuốn sách |
| `title` | `varchar(500)` | NOT NULL | Tên sách |
| `slug` | `varchar(500)` | NOT NULL, UNIQUE | Đường dẫn thân thiện SEO |
| `isbn` | `varchar(20)` | NULLABLE, UNIQUE | Mã số chuẩn quốc tế |
| `description` | `text` | NULLABLE | Tóm tắt nội dung sách |
| `image_url` | `varchar(500)` | NULLABLE | Đường dẫn ảnh bìa sách chất lượng cao |
| `price` | `numeric(12,2)` | NOT NULL, `CHECK (price >= 0)` | Giá bán niêm yết (VNĐ) |
| `quantity` | `int` | NOT NULL, `CHECK (quantity >= 0)` | Số lượng tồn kho thực tế |
| `publication_year` | `int` | NULLABLE | Năm xuất bản |
| `author_id` | `uuid` | FK $\to$ `authors.id` | Tác giả viết sách |
| `publisher_id` | `uuid` | FK $\to$ `publishers.id` | Nhà xuất bản |
| `category_id` | `uuid` | FK $\to$ `categories.id` | Thể loại sách chính |
| `level` | `book_level` | NULLABLE | Trình độ: `BEGINNER`, `INTERMEDIATE`, `ADVANCED` |
| `topics` | `text[]` | `DEFAULT '{}'` | Chủ đề phục vụ tìm kiếm AI (GIN Index) |
| `purposes` | `text[]` | `DEFAULT '{}'` | Mục đích đọc sách (GIN Index) |
| `target_readers` | `text[]` | `DEFAULT '{}'` | Đối tượng độc giả hướng tới (GIN Index) |
| `tags` | `text[]` | `DEFAULT '{}'` | Từ khóa tìm kiếm bổ trợ |
| `active` | `boolean` | `DEFAULT true` | Đang mở bán (`false`: ẩn khỏi catalog) |
| `sync_status` | `sync_status` | `DEFAULT 'PENDING'` | Trạng thái đồng bộ vector với Qdrant |
| `search_tsv` | `tsvector` | NULLABLE | Cột Full-text search (Trigger tự động cập nhật) |

### 3.3 Bảng `orders` & `order_items` (Đơn hàng & Snapshot)
- **`orders`**: Quản lý vòng đời đơn hàng: `PENDING` $\to$ `CONFIRMED` $\to$ `SHIPPING` $\to$ `DELIVERED` (hoặc `CANCELLED`).
- **`order_items`**: Đóng vai trò là **Bản chụp snapshot bất biến** tại thời điểm giao dịch:
  - Lưu cứng `book_title`, `unit_price`, `quantity`, `subtotal`. Dù sau này giá sách trong bảng `books` có thay đổi thì lịch sử đơn hàng vẫn giữ nguyên tính chính xác tuyệt đối.
  - Khi truy xuất danh sách đơn hàng (`/api/orders/me`), JPA EntityGraph kết hợp `items` và `items.book` để lấy `image_url` hiển thị thumbnail trực quan.

### 3.4 Bảng `reviews` (Đánh giá có kiểm chứng)
- Lưu trữ đánh giá của người dùng với thang điểm từ 1 đến 5 sao: `rating int CHECK (rating BETWEEN 1 AND 5)`.
- Ràng buộc độc nhất: `UNIQUE(user_id, book_id)` — mỗi người dùng chỉ đánh giá 1 lần cho mỗi đầu sách.
- **Ràng buộc Verified Purchase:** Chỉ những người dùng đã mua sách và có đơn hàng chứa đầu sách đó (trạng thái **không** phải `CANCELLED`) mới được phép gửi đánh giá.

### 3.5 Bảng `documents` & `document_chunks` (Tài liệu RAG)
- `documents`: Lưu thông tin file PDF do Admin upload (tên file, dung lượng, số trang, số chunk). Cột `kind` (V40) phân loại: `USER_UPLOAD` (PDF) hoặc `BOOK_DESCRIPTION` (tài liệu ảo sinh từ mô tả sách, không có file gốc — xem [09-rag-design](./09-rag-design.md) §2.3).
- `document_chunks`: Lưu nội dung văn bản từng đoạn cắt nhỏ (700 ký tự, 100 ký tự overlap) kèm số trang (`page_number`) và chỉ số đoạn (`chunk_index`) để đối soát với Qdrant.

### 3.6 Bảng `vector_sync_jobs` (Hàng đợi Đồng bộ Vector)
- Chứa các tác vụ cần tạo hoặc cập nhật vector sang Qdrant (`target_type = 'BOOK'` hoặc `'DOCUMENT'`).
- Worker nền khóa các hàng chờ xử lý bằng cơ chế:
  ```sql
  SELECT * FROM vector_sync_jobs 
  WHERE status = 'PENDING' AND next_retry_at <= NOW() 
  ORDER BY created_at ASC 
  FOR UPDATE SKIP LOCKED 
  LIMIT 10;
  ```
- Cơ chế `FOR UPDATE SKIP LOCKED` giúp tránh tranh chấp dữ liệu khi hệ thống mở rộng nhiều worker xử lý song song.

---

## 4. Danh sách Flyway Migrations (V1 đến V40)

Hệ thống quản lý tiến hóa cơ sở dữ liệu qua 38 migration scripts tuần tự (từ V1 đến V40, trong đó V13 và V15 chứa dữ liệu giả định cũ đã được dỡ bỏ để đảm bảo cơ sở dữ liệu hoàn toàn sạch):

| Phiên bản | Tập tin Migration | Tác vụ chi tiết & Dữ liệu khởi tạo |
| :---: | :--- | :--- |
| **V1** | `V1__baseline_schema.sql` | Khởi tạo cấu trúc bảng lõi: `users`, `roles`, `categories`, `books`, `carts`, `orders`, `reviews` cùng các enum nghiệp vụ. |
| **V2** | `V2__ai_metadata_books.sql` | Bổ sung các cột AI metadata (`topics`, `purposes`, `target_readers`, `level`) và cột FTS `search_tsv` kèm GIN index. |
| **V3** | `V3__documents_chunks.sql` | Thiết lập bảng `documents` và `document_chunks` hỗ trợ bóc tách PDF cho RAG. |
| **V4** | `V4__ai_conversations.sql` | Tạo bảng lưu vết hội thoại `ai_conversations` và các tin nhắn `ai_messages` kèm metadata JSON. |
| **V5** | `V5__vector_sync_jobs.sql` | Thiết lập bảng hàng đợi xử lý đồng bộ vector `vector_sync_jobs` hỗ trợ cơ chế retry lũy thừa. |
| **V6** | `V6__rbac_seed.sql` | Seed dữ liệu quyền hạn RBAC và tạo tài khoản quản trị hệ thống mặc định (`admin@bookstore.dev`). |
| **V7** | `V7__book_seed.sql` | Seed 19 danh mục tiêu chuẩn và tài khoản khách hàng demo (`customer@demo.dev`). |
| **V8** | `V8__document_indexing.sql` | Tối ưu hóa chỉ mục tìm kiếm và siêu dữ liệu cho các phân đoạn tài liệu PDF. |
| **V9** | `V9__publishers.sql` | Seed **548 nhà xuất bản thực tế** trích xuất từ metadata Google Books API (NXB Kim Đồng, Trẻ, O'Reilly, Addison-Wesley...). |
| **V10** | `V10__authors.sql` | Seed **1,040 tác giả thực tế** trích xuất từ metadata Google Books API. |
| **V11** | `V11__books_part1.sql` | Seed **500 sách thực tế phần 1** (Lập trình, Công nghệ thông tin, Khoa học dữ liệu, AI...). |
| **V12** | `V12__books_part2.sql` | Seed **500 sách thực tế phần 2** (Kinh tế, Quản lý, Ngoại ngữ, Tâm lý học, Phát triển bản thân...). |
| **V14** | `V14__book_cover_urls.sql` | Cập nhật toàn bộ link ảnh bìa sách chất lượng cao từ CDN, đồng bộ hóa tỷ lệ hiển thị chuẩn 3:4. |
| **V16** | `V16__order_payment_method.sql` | Bổ sung trường phương thức thanh toán `payment_method` (COD, BANK_TRANSFER). |
| **V17** | `V17__search_unaccent.sql` | Cấu hình hỗ trợ Full-Text Search không phân biệt dấu tiếng Việt bằng PostgreSQL `unaccent`. |
| **V18** | `V18__books_part3.sql` | Seed **500 sách thực tế phần 3** (Văn học, Thiếu nhi, Lịch sử - Văn hóa...) -> **Tổng cộng 1,500 sách thật** (813 tiếng Việt, 687 tiếng Anh). |
| **V19** | `V19__user_preferences.sql` | Bảng tùy chọn sở thích đọc sách cá nhân hóa của người dùng (`user_preferences`). |
| **V20** | `V20__email_verification.sql` | Quản lý mã và trạng thái xác thực tài khoản qua email. |
| **V21** | `V21__user_lock_reason.sql` | Bổ sung lý do khóa tài khoản và kiểm toán trạng thái người dùng. |
| **V22** | `V22__perf_hot_path.sql` | Tối ưu hóa chỉ mục (indexes) trên các đường dẫn truy vấn nóng (books, orders, reviews). |
| **V23** | `V23__search_tsv_purposes.sql` | Cập nhật trigger FTS bổ sung trường purposes vào vector tìm kiếm văn bản toàn diện. |
| **V24** | `V24__otp_and_password_reset.sql` | Quản lý mã OTP và quy trình đặt lại mật khẩu an toàn. |
| **V25** | `V25__user_presence.sql` | Theo dõi phiên hoạt động và thời điểm online gần nhất của người dùng (`last_seen_at`). |
| **V26** | `V26__admin_quick_account.sql` | Tạo tài khoản admin truy cập nhanh (`admin` / `admin`). |
| **V27** | `V27__email_templates.sql` | Bảng cấu hình và mẫu nội dung email động (xác thực, đơn hàng, thông báo). |
| **V28** | `V28__favorites.sql` | Tính năng danh sách sách yêu thích (Wishlist / Favorites) của khách hàng. |
| **V29** | `V29__review_helpful_votes.sql` | Bảng bình chọn đánh giá hữu ích từ độc giả (`review_helpful_votes`). |
| **V30** | `V30__ai_message_feedback.sql` | Ghi nhận phản hồi hữu ích / không hữu ích từ người dùng đối với câu trả lời của AI. |
| **V31** | `V31__user_notifications.sql` | Hệ thống thông báo nội bộ (In-app notifications) cho người dùng. |
| **V32** | `V32__vouchers.sql` | Quản lý mã ưu đãi, voucher giảm giá và điều kiện áp dụng. |
| **V33** | `V33__order_voucher.sql` | Bảng liên kết đơn hàng và voucher đã áp dụng (`order_vouchers`). |
| **V34** | `V34__audit_logs.sql` | Ghi vết kiểm toán tập trung cho các thao tác quản trị và thay đổi nhạy cảm. |
| **V35** | `V35__audit_logs_updated_at.sql` | Cập nhật trigger tự động cho `updated_at` của bảng audit logs. |
| **V36** | `V36__voucher_usages_updated_at.sql` | Cập nhật trường `updated_at` cho bảng lịch sử sử dụng voucher. |
| **V37** | `V37__ai_settings.sql` | Bảng lưu cấu hình runtime và system prompt tùy chỉnh của AI Advisor. |
| **V38** | `V38__voucher_featured.sql` | Bảng voucher nổi bật / gắn cờ hiển thị ưu đãi. |
| **V39** | `V39__user_addresses.sql` | Quản lý địa chỉ giao hàng của người dùng. |
| **V40** | `V40__document_kind.sql` | Thêm `documents.kind` (USER_UPLOAD / BOOK_DESCRIPTION) phục vụ RAG mô tả sách (`desc:` + md5 trong `storage_key`). |
| **V41** | `V41__commerce_seed.sql` | Seed dữ liệu thương mại cho demo: 48 tài khoản khách hàng (mật khẩu chung `Demo@123456`), 700 đơn hàng trải 150 ngày cùng `order_items`/`reviews`. |
| **V42** | `V42__sales_aggregate_indexes.sql` | Index tổng hợp doanh số theo sách cho trang quản trị (pre-aggregate `order_items` theo `book_id`, bỏ đơn huỷ). |
| **V43** | `V43__voucher_type_expansion.sql` | Mở rộng loại mã giảm giá (mã bậc thang / mua-X-tặng-Y / miễn phí ship) theo hướng hiện đại. |
| **V44** | `V44__voucher_admin_columns.sql` | Cột quản trị voucher: hạn mức mỗi người dùng, ngân sách chi phí, cấu hình bậc thang, xác thực voucher, stacking, ưu tiên. |
| **V45** | `V45__voucher_scopes.sql` | Phạm vi áp dụng voucher theo danh mục / sách / tác giả (mặc định áp mọi mặt hàng khi trống). |
| **V46** | `V46__customer_segments.sql` | Phân khúc khách hàng + quy tắc nhận mã giảm giá theo phân khúc (ALLOW/DENY), hỗ trợ phân khúc `auto`. |
| **V47** | `V47__voucher_per_user_limit.sql` | Nới hạn mức mỗi khách: bỏ unique constraint cố định 1 lần của V32. |
| **V48** | `V48__order_vouchers.sql` | Bảng `order_vouchers`: mỗi mã đã áp lần một đơn, tách phần giảm hàng và giảm ship. |
| **V49** | `V49__user_voucher_wallet.sql` | Ví voucher của khách: khách nhận mã vào ví rồi dùng (ngoài nhập mã tay). |
| **V50** | `V50__shipping_settings.sql` | Phí vận chuyển thật + cấu hình vận chuyển cho mã FREE_SHIPPING. |
| **V51** | `V51__voucher_value_check.sql` | Cho phép tạo mã FREE_SHIPPING / TIERED với `value = 0` (nới CHECK của V32). |
| **V52** | `V52__voucher_segment_effect_uppercase.sql` | Đồng bộ nhãn enum `voucher_segment_effect` thành `ALLOW`/`DENY` khớp `@Enumerated(EnumType.STRING)`. |
| **V53** | `V53__order_internal_notes.sql` | Bảng `order_internal_notes`: ghi chú nội bộ của nhân viên trên đơn hàng. |
| **V54** | `V54__audit_logs_activity.sql` | Nhật ký hoạt động đầy đủ (audit_logs): hành động nghiệp vụ, kết quả, đối tượng, mức độ. |
| **V55** | `V55__category_name_uniqueness.sql` | Dọn danh mục trùng và chặn trùng `name` cho danh mục / tác giả / NXB. |
| **V56** | `V56__audit_log_ip_geolocation.sql` | Cache vị trí địa lý của IP trong `audit_logs`. |
| **V57** | `V57__author_publisher_details.sql` | Bổ sung thông tin tác giả / nhà xuất bản và gộp bản ghi trùng tên. |
| **V58** | `V58__search_logs.sql` | Nhật ký tìm kiếm (Search Logs): lưu từ khoá khách tìm + các truy vấn không có kết quả. |
| **V59** | `V59__member_levels.sql` | Hạng thành viên (BRONZE/SILVER/GOLD/PLATINUM) theo tổng chi tiêu đơn DELIVERED (`users.total_spent`, `users.member_level`) + seed 4 phân khúc `auto` "Hạng …". |
| **V60** | `V60__guest_orders.sql` | Đặt hàng cho khách vãng lai: `orders.user_id`/`voucher_usages.user_id` bớt NOT NULL, thêm `orders.guest_email` và `voucher_usages.guest_phone` (đếm lượt dùng theo SĐT). |
| **V61** | `V61__banners.sql` | Bảng `banners` cho carousel/hero trang chủ (vị trí HERO/SHELF, thứ tự, thời gian hiển thị), admin CRUD. |
| **V62** | `V62__update_banners_data.sql` | Xoá và seed lại dữ liệu banner của V61 với hình ảnh/tiêu đề tiếng Việt có dấu. |
| **V63** | `V63__site_settings.sql` | Cấu hình website do admin quản lý: logo, tên cửa hàng, hotline, địa chỉ, mạng xã hội, footer. |
| **V64** | `V64__homepage_core.sql` | `homepage_sections` (bật/tắt, thứ tự, tiêu đề, icon, href, query cho từng khối trang chủ) + chiến dịch Flash Sale. |
| **V65** | `V65__homepage_content.sql` | Thẻ "Mua sách theo trình độ" (`level_presets`) do admin quản lý, thay cho dữ liệu hardcode ở frontend. |
| **V66** | `V66__homepage_new_books_section.sql` | Đổi tên khối `SHELF_NEW` từ "Sách nổi bật" thành "Sách mới về kho" cho đúng nghĩa. |
| **V67** | `V67__hard_delete_fks.sql` | Chuyển thao tác xoá ở trang admin sang xoá thật (hard delete), cập nhật khoá ngoại `ON DELETE` tương ứng. |
| **V68** | `V68__drop_voucher_segment_rules.sql` | Gỡ tính năng quy tắc phân khúc theo từng voucher (đã thêm ở V46) do không có job đồng bộ phân khúc. |
| **V69** | `V69__drop_flash_sale_voucher_code.sql` | Bỏ `flash_sale_campaigns.voucher_code`; trang chủ lấy mã giảm giá từ `vouchers.is_featured`. |
| **V70** | `V70__drop_audit_log_geo.sql` | Bỏ cache Geo-IP khỏi nhật ký hoạt động (đã thêm ở V56) để tránh gọi HTTP đồng bộ khi xem log. |
| **V71** | `V71__update_branding_to_novera.sql` | Đổi thương hiệu BookStore / SmartBook → NOVERA trong `site_settings`, `email_templates`. |
| **V72** | `V72__update_branding_case_insensitive.sql` | Cập nhật branding không phân biệt hoa/thường để không sót chuỗi "BookStore". |
| **V73** | `V73__update_novera_banners.sql` | Seed lại banner theo nhận diện thương hiệu Novera. |
| **V74** | `V74__allow_null_banner_title.sql` | Cho phép `banners.title` NULL (banner chỉ gồm ảnh/video). |
| **V75** | `V75__add_video_to_banners.sql` | Bổ sung cột video cho banner. |
| **V76** | `V76__system_documents.sql` | `documents.kind = SYSTEM_DOC`, `book_id` cho phép NULL; tài liệu hệ thống không nhúng Qdrant mà nạp thẳng vào prompt. |
| **V78** | `V78__banner_analytics.sql` | Theo dõi lượt xem/click banner (`view_count`, `click_count`) và quy tắc hiển thị. |
| **V79** | `V79__guest_checkout_antispam.sql` | Chống spam đặt hàng khách vãng lai bằng idempotency key (chặn retry / double-click / bot). |

> **Lưu ý về đánh số:** Flyway đánh số tăng dần nhưng V13, V15 (dữ liệu fake đã gỡ) và V77 không tồn tại — đây là các khoảng trống hợp lệ, không phải migration bị thiếu. Flyway vẫn validate toàn bộ chuỗi V1 → V79 khi khởi động.

> **Thống kê chỉ số dữ liệu Seed thực tế (kiểm tra trên DB đang chạy):**
> - **1,500 sách thật:** 813 sách tiếng Việt, 687 sách tiếng Anh; đầy đủ ISBN, mô tả thực, mức độ đọc, thể loại, mục đích, ảnh bìa sắc nét.
> - **1,040 tác giả thật:** Không sinh ngẫu nhiên hay trùng lặp.
> - **548 nhà xuất bản thật:** Bao gồm đầy đủ các nhà xuất bản uy tín trong và ngoài nước.
> - **16 danh mục nghiệp vụ:** Sau khi V55 dọn danh mục trùng, còn 16 danh mục đang hoạt động.
> - **3 tài khoản demo hệ thống:** `admin@bookstore.dev` (Admin chính), `admin` (Admin rút gọn), `customer@demo.dev` (Khách hàng dùng thử).
> - **52 người dùng, 703 đơn hàng, 872 đánh giá:** V41 seed 48 khách hàng demo (mật khẩu chung `Demo@123456`), 700 đơn hàng trải 150 ngày kèm `order_items`/`reviews`; các đơn/đánh giá phát sinh thêm khi test được giữ lại.