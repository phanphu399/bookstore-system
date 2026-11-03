package com.bookstore.embedding;

import java.util.List;

/**
 * Cổng trừu tượng cho nhà cung cấp embedding (docs/11-embedding-design.md §4).
 *
 * <p>Business logic chỉ làm việc với interface này, không phụ thuộc vendor.
 */
public interface EmbeddingProvider {

    /** Nhúng một batch text; thứ tự vector trả về phải khớp thứ tự input. */
    List<float[]> embed(List<String> texts);

    /** Số chiều vector (mặc định dự án: 1536). */
    int dimension();

    /** Model đang dùng, ví dụ {@code text-embedding-3-small}. */
    String model();

    /** Tên provider: {@code fake} hoặc {@code openai}. */
    String provider();
}
