/** Dữ liệu mặc định Input/Output cho từng loại node trong sơ đồ kiến trúc. */
export const DEFAULT_NODE_IO: Record<string, { operation: string; input: string; output: string }> = {
  STOREFRONT: {
    operation: 'Giao diện Storefront (Vercel)',
    input: 'Truy vấn tìm kiếm, giỏ hàng từ khách',
    output: 'Giao diện thẻ sách 3:4, stream phản hồi AI',
  },
  ADMIN_SAAS: {
    operation: 'Quản trị SaaS Studio',
    input: 'Thao tác quản trị danh mục, cập nhật sách',
    output: 'Lệnh cập nhật kho, kích hoạt đồng bộ vector',
  },
  API_GW: {
    operation: 'Bảo vệ & Định tuyến Gateway',
    input: 'HTTP Request + Bearer JWT Token',
    output: 'Request đã xác thực claims & kiểm tra quota',
  },
  DOMAIN_SERVICES: {
    operation: 'Domain Bounded Contexts (Core)',
    input: 'Lệnh nghiệp vụ (Command / Query DTO)',
    output: 'Dữ liệu nghiệp vụ, Event điều phối',
  },
  AI_SERVICES: {
    operation: 'Điều phối AI Orchestrator',
    input: 'Lệnh phân tích ý định, câu hỏi của khách',
    output: 'Điều phối sinh vector, truy vấn & xếp hạng',
  },
  VECTOR_WORKER: {
    operation: 'Xử lý đồng bộ Vector ngầm',
    input: 'Dữ liệu sách mới/cập nhật, Job định kỳ',
    output: 'Metadata văn bản kèm vector lưu vào Qdrant',
  },
  POSTGRESQL: {
    operation: 'Cơ sở dữ liệu Quan hệ (ACID)',
    input: 'Truy vấn SQL, kiểm tra tồn kho & giá',
    output: 'Bản ghi dữ liệu chính xác (ACID), tồn kho thật',
  },
  QDRANT: {
    operation: 'Vector Database (Cosine HNSW)',
    input: 'Vector 1536 chiều của câu hỏi / sách',
    output: 'Top-K ID có độ tương đồng ngữ nghĩa cao',
  },
  SPRING_AI_LLM: {
    operation: 'Mô hình Suy luận LLM (OpenAI)',
    input: 'Dữ liệu sách thật từ DB + Câu hỏi người dùng',
    output: 'Xếp hạng gợi ý & lời giải thích tự nhiên',
  },
  EMBEDDING_PROVIDER: {
    operation: 'Mô hình Tạo Vector (1536d)',
    input: 'Chuỗi văn bản tìm kiếm / Mô tả sách',
    output: 'Vector 1536 chiều số thực đã chuẩn hóa L2',
  },
}
