package com.bookstore.imports;

import com.bookstore.imports.ImportFileReader.ImportFileException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Đọc file JSON gồm một mảng đối tượng: {@code [{"title": "...", "price": 1000}, ...]}.
 *
 * <p>Chấp nhận luôn bọc ngoài kiểu {@code {"items": [...]}} vì đây là cách nhiều
 * công cụ xuất dữ liệu mặc định — thay vì bắt admin tự bỏ bọc rồi báo lỗi.
 *
 * <p>Số và boolean vẫn để nguyên kiểu để
 * {@link com.bookstore.imports.ImportCellParser} đọc như mọi định dạng khác.
 */
@Component
public class JsonImportReader implements ImportFileReader {

    private static final String[] WRAPPER_KEYS = {"items", "rows", "data", "records"};

    private final ObjectMapper objectMapper;

    public JsonImportReader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(String filename) {
        String name = ImportCellParser.trim(filename);
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".json");
    }

    @Override
    public ImportTable read(MultipartFile file) throws ImportFileException {
        JsonNode root;
        try {
            root = objectMapper.readTree(file.getInputStream());
        } catch (IOException ex) {
            throw new ImportFileException("Không đọc được file JSON (có thể sai cú pháp): " + ex.getMessage(), ex);
        }
        if (root == null || root.isNull() || root.isMissingNode()) {
            throw new ImportFileException("File JSON rỗng.");
        }

        JsonNode array = root;
        if (root.isObject()) {
            JsonNode wrapped = firstWrapper(root);
            if (wrapped == null || !wrapped.isArray()) {
                throw new ImportFileException(
                        "File JSON phải là một mảng các đối tượng, ví dụ [{\"...\": \"...\"}], "
                                + "hoặc đối tượng bọc mảng trong khoá " + String.join("/", WRAPPER_KEYS) + ".");
            }
            array = wrapped;
        }
        if (!array.isArray()) {
            throw new ImportFileException("File JSON phải là một mảng các đối tượng, ví dụ [{\"...\": \"...\"}].");
        }

        // Tiêu đề lấy từ khoá của phần tử đầu; mảng rỗng thì để trống và importer
        // sẽ báo thiếu cột bắt buộc chứ không đoán mò.
        List<String> headers = new ArrayList<>();
        if (array.isEmpty() || !array.get(0).isObject()) {
            return new ImportTable(headers, List.of());
        }
        array.get(0).fieldNames().forEachRemaining(headers::add);

        List<ImportTable.RawRow> rows = new ArrayList<>();
        int index = 0;
        for (JsonNode element : array) {
            index++;
            if (!element.isObject()) {
                rows.add(new ImportTable.RawRow(index + 1, List.of()));
                continue;
            }
            List<String> cells = new ArrayList<>(headers.size());
            for (String header : headers) {
                cells.add(asText(element.get(header)));
            }
            rows.add(new ImportTable.RawRow(index + 1, cells));
        }
        return new ImportTable(headers, rows);
    }

    private static JsonNode firstWrapper(JsonNode root) {
        for (String key : WRAPPER_KEYS) {
            JsonNode candidate = root.get(key);
            if (candidate != null && candidate.isArray()) {
                return candidate;
            }
        }
        return null;
    }

    /** Bỏ dấu nháy kép bao quanh nếu có, giữ nguyên số/boolean/null. */
    private static String asText(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        return ImportCellParser.trim(node.asText());
    }

    /** Danh sách khoá bọc mảng, dùng trong thông báo lỗi cho admin biết cứ thử khoá nào. */
    public static LinkedHashSet<String> wrapperKeys() {
        return new LinkedHashSet<>(List.of(WRAPPER_KEYS));
    }
}