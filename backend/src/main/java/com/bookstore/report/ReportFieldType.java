package com.bookstore.report;

/**
 * Kiểu dữ liệu của một chiều (dimension) hoặc một trường lọc.
 *
 * <p>Engine không đoán kiểu từ JDBC mà dùng khai báo của dataset để: chọn đúng toán tử
 * lọc được phép, và biết giá trị nào phải ép về số trước khi bind vào JDBC.
 */
public enum ReportFieldType {

    /** Chuỗi: so khớp bằng {@code =} / {@code ILIKE}. */
    STRING,

    /** Số: so khớp bằng {@code >}, {@code <}, {@code BETWEEN}... */
    NUMBER,

    /** Mốc thời gian: so khớp được như số epoch millis. */
    DATE,

    /** true/false. */
    BOOLEAN
}