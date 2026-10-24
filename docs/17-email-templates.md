# 17 — Quản lý câu chữ email trên web

> Cho phép admin sửa nội dung các email hệ thống gửi đi ngay trên trang quản trị,
> không phải sửa code rồi deploy lại. **Admin chỉ sửa chữ trong từng đoạn văn**; khung
> HTML thiết kế cố định trong mã nguồn, không ai sửa được từ web.

---

## 1. Vấn đề & cách giải quyết

Trước đây nội dung email được dựng thẳng trong `EmailService` (chuỗi HTML hard-code
cùng chuỗi `\n` cho bản text). Muốn đổi câu chữ phải sửa Java, build và deploy —
chậm và dễ sai.

Cách mới tách mỗi email thành hai tầng:

| Tầng | Nguồn | Ai sửa |
|---|---|---|
| Thiết kế (khung, màu, bảng) | `backend/src/main/resources/templates/email/<key>.html` | Dev sửa code, cố định khi deploy |
| Đoạn văn (`title`, `greeting`, `body`, `buttonLabel`, `note`, `footer`) + tiêu đề thư | Khai báo trong `EmailTemplateKey`; bản ghi đè trong bảng `email_templates` | Admin sửa trên web |

Trong file thiết kế, chỗ cắm đoạn văn là placeholder `{{b.<key>}}` (VD `{{b.title}}`,
`{{b.body}}`). Khi gửi, backend thay chúng bằng **câu chữ thật** — câu chữ mặc định
trong code hoặc bản admin đã sửa lưu trong DB, nên **không bao giờ mất khi deploy**.

Quy tắc: **có dòng trong DB thì dùng DB, không có thì dùng bản mặc định trong code**.
Bảng không seed sẵn, nên hệ thống mới triển khai vẫn chạy đúng bằng bản mặc định.

---

## 2. Cú pháp placeholder

Hai loại placeholder:

- `{{b.<key>}}` — **đoạn văn**. Chỉ xuất hiện trong file thiết kế HTML, backend tự
  thay, admin không gõ.
- `{{tênBiến}}` — **biến dữ liệu** (khoảng trắng thừa được chấp nhận: `{{ code }}`).
  Biến dùng trong chính đoạn văn mà admin soạn:
  - Biến **thường**: giá trị được HTML-escape trước khi chèn → chữ admin gõ cũng như
    dữ liệu người dùng không thể chèn script.
  - Biến **HTML** (`rawHtml`): là khối HTML do hệ thống tự dựng — `items`, `note`,
    `reason`. **Không dùng được trong đoạn văn admin sửa**: server chặn vì không
    thể escape chúng (danh sách sách, ghi chú đơn… vẫn nằm ở phần thiết kế).
  - Biến không có giá trị → thay bằng chuỗi rỗng (không bao giờ lộ `{{...}}` ra
    email người dùng đọc).
- Tập biến hợp lệ khai báo trong `EmailTemplateKey`. Khi admin bấm **Lưu**, nội dung
  đoạn văn chứa biến lạ hoặc biến HTML sẽ bị chặn kèm danh sách biến hợp lệ.

Danh sách biến của từng template:

| Key | Biến |
|---|---|
| `verify-email` | `recipientName`, `recipientEmail`, `verifyUrl`, `ttlHours`, `siteUrl`, `year` |
| `register-otp` | `recipientEmail`, `code`, `ttlMinutes`, `siteUrl`, `year` |
| `password-reset` | `recipientName`, `accountEmail`, `resetUrl`, `ttlHours`, `siteUrl`, `year` |
| `order-created` | `recipientName`, `orderNumber`, `orderStatus`, `items`*, `totalAmount`, `paymentMethod`, `shippingName`, `shippingPhone`, `shippingAddress`, `note`*, `orderUrl`, `siteUrl`, `year` |
| `order-status-changed` | `recipientName`, `orderNumber`, `previousStatus`, `orderStatus`, `items`*, `totalAmount`, `orderUrl`, `siteUrl`, `year` |
| `order-cancelled` | `recipientName`, `orderNumber`, `items`*, `totalAmount`, `orderUrl`, `siteUrl`, `year` |
| `account-locked` | `recipientName`, `accountEmail`, `action`, `reason`*, `siteUrl`, `year` |

`*` = biến HTML — chỉ dùng trong phần thiết kế, không dùng trong đoạn văn admin sửa.

Vì đoạn văn có thể chứa biến lẫn nhau (`{{b.body}}` có thể chứa `{{b.note}}`), renderer
chạy nhiều lượt (tối đa 5) cho đến khi hết placeholder, và bit–bit `{{b.<key>}}` lọt
vào **đoạn văn thật** bị chặn để tránh trùng lặp.

---

## 3. API

Tất cả nằm dưới `/api/admin/email-templates`, yêu cầu quyền `notification:manage`
(chỉ role `ADMIN`; khai trong `V27__email_templates.sql`).

| Method | Path | Mô tả |
|---|---|---|
| `GET` | `/` | Danh sách 7 template kèm đoạn văn, nguồn (`DEFAULT`/`OVERRIDE`) và biến |
| `GET` | `/{key}` | Chi tiết một template |
| `PUT` | `/{key}` | Lưu `{subject, blocks}` — tạo hoặc cập nhật dòng ghi đè |
| `DELETE` | `/{key}` | Xoá dòng ghi đè → quay về câu chữ mặc định |
| `POST` | `/{key}/preview` | Render bản đang soạn (chưa lưu cũng được), trả `{subject, html, text}` |
| `POST` | `/{key}/send-test` | Gửi thật bản đang soạn tới email của admin đang đăng nhập |

Request:

- `PUT` body: `{ "subject": string, "blocks": { "<key>": string, ... } }`. Block
  bắt buộc (`title`, `greeting`, `body`) không được rỗng; thiếu/nhầm key hay gặp biến
  lạ/HTML sẽ bị chặn.
- `preview` và `send-test` nhận `subject`/`blocks` (bản đang soạn, để trống = dùng
  bản đã lưu) và `variables` map để ghi đè giá trị mẫu. `send-test` nhận thêm `to` —
  bỏ trống thì gửi tới chính email quản trị viên đang đăng nhập.

Response mỗi block có dạng:

```json
{ "key": "body", "label": "Đoạn thông báo", "text": "…",
  "defaultText": "…", "required": true, "edited": false }
```

`defaultText` là câu chữ mặc định trong code để UI phân biệt đoạn đã sửa (`edited`)
và cho phép bấm **Về câu chữ gốc** riêng từng đoạn.

Lỗi nghiệp vụ trả `400` kèm message tiếng Việt; lỗi gửi mail trả `400` kèm gợi ý
kiểm tra `/actuator/health` → `mailTransport`.

---

## 4. Giao diện

Trang `/admin/email-templates` (menu **HỆ THỐNG → Template Email**, tìm được qua
Ctrl+K):

- **Cột trái**: chọn loại email; template đã bị sửa gắn nhãn **ĐÃ SỬA**.
- **Cột giữa**:
  - ô **Tiêu đề email**;
  - hàng **Chèn biến** — bấm biến để chèn `{{biến}}` vào đoạn văn đang bấm vào
    (hoặc vào ô tiêu đề nếu đang bấm ở đó); biến HTML không có trong danh sách chèn;
  - **từng đoạn văn** một ô nhập; đoạn khác câu chữ gốc hiện nhãn **ĐÃ SỬA…** và nút
    **Về câu chữ gốc** (ngoài ra còn nút **Khôi phục mặc định** chung ở thanh trên).
- **Cột phải**:
  - khung xem thử trong `iframe` có `sandbox` (chống template độc hại chạy script
    trong trang quản trị), kèm phần xem bản plain-text;
  - bảng "dữ liệu dùng để xem thử / gửi thử" — để trống là dùng giá trị mẫu; biến HTML
    bị khoá (hệ thống tự dựng).
- Thanh trên: **Khôi phục mặc định**, **Gửi thử**, **Lưu**.

---

## 5. Gửi mail HTML

`Email` giờ mang cả `body` (text) và `htmlBody` (HTML) — HTML do `EmailTemplateService`
render từ thiết kế + đoạn văn:

- SMTP: có HTML thì dựng tay `multipart/alternative` (plain-text trước, HTML sau)
  bằng `MimeMultipart`/`MimeBodyPart` — `MimeMessageHelper` của Spring 6 không còn
  `setHtmlBody` và không tự tách hai phần alternative. Không có HTML thì giữ
  `SimpleMailMessage` như cũ.
- Brevo: gửi `htmlContent` kèm `textContent` (API `POST /v3/smtp/email`).

Bản plain-text được sinh tự động từ HTML nhưng **giữ lại URL trong thẻ `<a>`**, nên
link xác thực / đặt lại mật khẩu vẫn dùng được với app đọc mail không hiển thị HTML
và các test trích token (`EmailSender.latestVerifyTokenFor`, `latestOtpCodeFor` vẫn
chạy trên `body`).

---

## 6. Cấu hình

`app.mail.site-url` (biến môi trường `MAIL_SITE_URL`) — địa chỉ website dùng cho
logo, footer, nút CTA và `orderUrl`. Mặc định `http://localhost:5173`; **trên
production phải trỏ về domain thật**, ví dụ `https://book-sales-system.vercel.app`.

---

## 7. Thêm loại email mới

1. Thêm một hằng số vào `EmailTemplateKey` kèm danh sách biến và các đoạn văn
   (`EmailTextBlock.of` / `EmailTextBlock.optional`).
2. Tạo `templates/email/<key>.html`, cắm đoạn văn bằng `{{b.title}}`, `{{b.body}}`, …
   và các biến HTML vào đúng chỗ thiết kế.
3. Thêm tiêu đề mặc định trong `EmailTemplateService#defaultSubject`.
4. Viết method public trong `EmailService` dựng map biến rồi gọi `sendTemplate`.

Không cần sửa controller, frontend, migration hay enum nào khác — danh sách template
đọc động từ `EmailTemplateKey.values()`.