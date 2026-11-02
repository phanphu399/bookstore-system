package com.bookstore.imports;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** Đọc một định dạng file import về {@link ImportTable}. */
public interface ImportFileReader {

    boolean supports(String filename);

    /**
     * @throws ImportFileException khi file không đọc được (sai định dạng, hỏng, rỗng)
     */
    ImportTable read(MultipartFile file) throws ImportFileException;

    /** Bọc lỗi đọc file thành exception của riêng nghiệp vụ import. */
    class ImportFileException extends IOException {

        public ImportFileException(String message) {
            super(message);
        }

        public ImportFileException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}