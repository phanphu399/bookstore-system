package com.bookstore.imports;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.imports.ImportFileReader.ImportFileException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Điều phối một lần import: đọc file → ánh xạ cột → chạy từng dòng qua importer →
 * gom kết quả.
 *
 * <p>Cố ý <b>không</b> đánh dấu {@code @Transactional}: mỗi service {@code create()}
 * của tài nguyên có transaction riêng, nên một dòng hỏng chỉ cuộn lại dòng đó. Bọc
 * cả lần import trong một transaction sẽ khiến một dòng sai xoá luôn phần đã nhập
 * — đúng thứ admin không muốn.
 */
@Service
public class CatalogImportService {

    private static final Logger log = LoggerFactory.getLogger(CatalogImportService.class);

    /** Chặn một file quá lớn làm request treo. */
    private static final int MAX_ROWS = 5000;

    private final Map<String, CatalogImporter> importers = new LinkedHashMap<>();
    private final List<ImportFileReader> readers;

    public CatalogImportService(List<CatalogImporter> importerBeans, List<ImportFileReader> readerBeans) {
        for (CatalogImporter importer : importerBeans) {
            importers.put(importer.resource(), importer);
        }
        this.readers = readerBeans;
    }

    public List<CatalogImporter> importers() {
        return List.copyOf(importers.values());
    }

    private CatalogImporter require(String resource) {
        CatalogImporter importer = importers.get(resource);
        if (importer == null) {
            // Chỉ xảy ra nếu controller truyền sai khoá; endpoint HTTP đã khai báo
            // cụ thể nên không có đường nào để admin tự chọn tài nguyên.
            throw new IllegalArgumentException("Chưa có importer cho tài nguyên: '" + resource
                    + "'. Đã đăng ký: " + String.join(", ", importers.keySet()));
        }
        return importer;
    }

    /**
     * Chạy import và trả kết quả kèm lỗi theo dòng.
     *
     * <p>Lỗi ở cấp <i>file</i> (sai định dạng, thiếu cột bắt buộc, quá nhiều dòng)
     * ném {@link BadRequestException} để admin thấy ngay một thông báo. Lỗi ở cấp
     * <i>dòng</i> thì gom vào kết quả để các dòng còn lại vẫn được nhập.
     */
    public ImportResultResponse importFile(String resource, MultipartFile file) {
        CatalogImporter importer = require(resource);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Chưa chọn file để import.");
        }
        ImportTable table = readTable(file);

        if (table.rows().size() > MAX_ROWS) {
            throw new BadRequestException("File có " + table.rows().size()
                    + " dòng, vượt giới hạn " + MAX_ROWS + " dòng mỗi lần import. "
                    + "Hãy chia nhỏ thành nhiều file.");
        }

        Map<Integer, String> headerToKey = mapHeaders(importer, table.headers());
        rejectMissingRequiredColumns(importer, headerToKey);

        ImportContext ctx = new ImportContext();
        int imported = 0;
        for (ImportTable.RawRow raw : table.rows()) {
            ctx.beginRow(raw.rowNumber());
            try {
                if (importer.importRow(toRow(raw, headerToKey, table.headers()), ctx)) {
                    imported++;
                }
            } catch (RuntimeException ex) {
                // Chặn một dòng hỏng làm hỏng cả lô: lỗi DB/ràng buộc ngoài dự kiến
                // cũng chỉ tính cho dòng đó, các dòng sau vẫn chạy.
                String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                log.warn("Import {} dừng dòng {}: {}", resource, raw.rowNumber(), message);
                ctx.error(null, "Lỗi khi lưu: " + message);
            }
        }
        try {
            importer.finish(ctx);
        } catch (RuntimeException ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            log.warn("Import {} lỗi ở bước hoàn tất: {}", resource, message);
            ctx.error(null, "Lỗi ở bước hoàn tất: " + message);
        }

        ImportResultResponse result = ImportResultResponse.of(importer, table.rows().size(), imported, ctx);
        log.info("Import {}: {} dòng, nhập {}, bỏ qua {}", resource,
                result.totalRows(), result.imported(), result.skipped());
        return result;
    }

    private ImportTable readTable(MultipartFile file) {
        String filename = file.getOriginalFilename();
        for (ImportFileReader reader : readers) {
            if (reader.supports(filename)) {
                try {
                    return reader.read(file);
                } catch (ImportFileException ex) {
                    throw new BadRequestException(ex.getMessage());
                }
            }
        }
        String extension = filename == null || filename.isBlank()
                ? "(không rõ)"
                : filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        throw new BadRequestException("Định dạng file '" + extension
                + "' chưa hỗ trợ. Chỉ nhận .csv, .xlsx, .xls hoặc .json.");
    }

    /**
     * Ghép tiêu đề trong file với khoá cột của importer.
     *
     * <p>So khớp bỏ dấu và không phân biệt hoa thường để file do Excel ghi ra
     * ("Tên Tác Giả") vẫn khớp với mẫu ("Tên tác giả"), và để khoá JSON tiếng Anh
     * ("name") cũng chạy được. Tiêu đề trùng {@code alias} của cột (ví dụ "Nhà xuất
     * bản" cho cột {@code publisherName}) cũng khớp, vì đó là cách admin gọi cột đó
     * ngoài đời. Cột không nhận ra thì bỏ qua, không báo lỗi — file thừa cột không
     * làm hỏng dữ liệu.
     */
    private Map<Integer, String> mapHeaders(CatalogImporter importer, List<String> headers) {
        Map<Integer, String> result = new LinkedHashMap<>();
        if (headers.isEmpty()) {
            return result;
        }
        for (int index = 0; index < headers.size(); index++) {
            String normalized = ImportCellParser.normalizeHeader(headers.get(index));
            if (normalized.isEmpty()) {
                continue;
            }
            for (ImportColumn column : importer.columns()) {
                if (column.matches(normalized)) {
                    result.put(index, column.key());
                    break;
                }
            }
        }
        return result;
    }

    /** Thiếu cột bắt buộc thì hỏng cả file: mọi dòng đều thiếu dữ liệu đó. */
    private void rejectMissingRequiredColumns(CatalogImporter importer, Map<Integer, String> headerToKey) {
        List<String> found = headerToKey.values().stream().distinct().toList();
        List<String> missing = new ArrayList<>();
        for (ImportColumn column : importer.columns()) {
            if (column.required() && !found.contains(column.key())) {
                missing.add(column.label());
            }
        }
        if (!missing.isEmpty()) {
            throw new BadRequestException("File thiếu cột bắt buộc: " + String.join(", ", missing)
                    + ". Hãy tải file mẫu để đúng định dạng.");
        }
    }

    private ImportDataRow toRow(ImportTable.RawRow raw, Map<Integer, String> headerToKey,
                               List<String> headers) {
        Map<String, String> values = new LinkedHashMap<>();
        Map<String, String> labels = new LinkedHashMap<>();
        headerToKey.forEach((index, key) -> {
            labels.put(key, index < headers.size() ? ImportCellParser.trim(headers.get(index)) : key);
            if (index < raw.cells().size()) {
                values.put(key, raw.cells().get(index));
            }
        });
        return new ImportDataRow(raw.rowNumber(), values, labels);
    }
}