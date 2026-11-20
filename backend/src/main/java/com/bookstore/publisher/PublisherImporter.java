package com.bookstore.publisher;

import com.bookstore.common.exception.ConflictException;
import com.bookstore.imports.CatalogImporter;
import com.bookstore.imports.ImportCellParser;
import com.bookstore.imports.ImportColumn;
import com.bookstore.imports.ImportContext;
import com.bookstore.imports.ImportDataRow;
import com.bookstore.publisher.dto.PublisherUpsertRequest;
import org.springframework.stereotype.Component;

import java.util.List;

/** Nhập nhà xuất bản từ file; cột bám theo nút "Xuất CSV" ở trang quản lý NXB. */
@Component
public class PublisherImporter implements CatalogImporter {

    private static final String SEEN = "publisher-name";

    private final PublisherService publisherService;
    private final PublisherRepository publisherRepository;
    private final ImportCellParser cells;

    public PublisherImporter(PublisherService publisherService, PublisherRepository publisherRepository,
                             ImportCellParser cells) {
        this.publisherService = publisherService;
        this.publisherRepository = publisherRepository;
        this.cells = cells;
    }

    @Override
    public String resource() {
        return "publishers";
    }

    @Override
    public String displayName() {
        return "Nhà xuất bản";
    }

    @Override
    public List<ImportColumn> columns() {
        return List.of(
                ImportColumn.required("name", "Tên NXB", "NXB", "Nhà xuất bản"),
                ImportColumn.optional("country", "Quốc gia"),
                ImportColumn.optional("foundedYear", "Năm thành lập"),
                ImportColumn.optional("website", "Website"),
                ImportColumn.optional("email", "Email"),
                ImportColumn.optional("address", "Địa chỉ"),
                ImportColumn.optional("phone", "Điện thoại", "Số điện thoại", "Hotline"),
                ImportColumn.optional("description", "Mô tả"),
                ImportColumn.optional("logoUrl", "Logo", "Logo NXB"));
    }

    @Override
    public boolean importRow(ImportDataRow row, ImportContext ctx) {
        String name = cells.text(row.get("name"));
        if (ImportCellParser.isBlank(name)) {
            ctx.error("name", "Tên NXB không được để trống");
            return false;
        }
        name = name.trim();

        if (!ctx.seen(SEEN).add(name.toLowerCase(java.util.Locale.ROOT))) {
            ctx.error("name", "Trong file có nhiều dòng cùng tên \"" + name + "\"");
            return false;
        }
        if (publisherRepository.existsByNameIgnoreCase(name)) {
            return false;
        }

        PublisherUpsertRequest request = new PublisherUpsertRequest(
                name,
                cells.text(row.get("address")),
                cells.text(row.get("website")),
                cells.text(row.get("phone")),
                cells.text(row.get("email")),
                cells.text(row.get("description")),
                cells.text(row.get("country")),
                cells.text(row.get("logoUrl")),
                cells.historicalYear(row.get("foundedYear"), "foundedYear", "Năm thành lập", ctx));

        cells.validateBean(request, ctx);
        if (ctx.hasRowErrors()) {
            return false;
        }

        try {
            publisherService.create(request);
            return true;
        } catch (ConflictException ex) {
            return false;
        }
    }
}