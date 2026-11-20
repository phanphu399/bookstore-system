package com.bookstore.publisher;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.book.BookRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.publisher.dto.PublisherResponse;
import com.bookstore.publisher.dto.PublisherUpsertRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Nhà xuất bản (docs/07 §3). Đọc public; ghi yêu cầu ADMIN. */
@Service
public class PublisherService {

    private final PublisherRepository publisherRepository;
    private final BookRepository bookRepository;
    /** Nhật ký thao tác nhà xuất bản (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;

    public PublisherService(PublisherRepository publisherRepository, BookRepository bookRepository,
                            AuditService auditService) {
        this.publisherRepository = publisherRepository;
        this.bookRepository = bookRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<PublisherResponse> search(String query, int page, int size) {
        Page<Publisher> result = publisherRepository.findAllByNameContainingIgnoreCase(
                query == null ? "" : query.trim(),
                PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100), Sort.by("name")));
        return PageResponse.from(result, PublisherResponse::from);
    }

    @Transactional(readOnly = true)
    public PublisherResponse get(UUID id) {
        return PublisherResponse.from(find(id));
    }

    @Transactional
    public PublisherResponse create(PublisherUpsertRequest request) {
        String name = request.name().trim();
        if (publisherRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("NXB '" + name + "' đã tồn tại.");
        }
        Publisher publisher = new Publisher();
        publisher.setName(name);
        publisher.setAddress(request.address());
        publisher.setWebsite(request.website());
        publisher.setPhone(request.phone());
        publisher.setEmail(request.email());
        publisher.setDescription(request.description());
        publisher.setCountry(request.country());
        publisher.setLogoUrl(request.logoUrl());
        publisher.setFoundedYear(request.foundedYear());
        PublisherResponse created = PublisherResponse.from(publisherRepository.save(publisher));
        // Ghi sau khi NXB đã lưu, không ghi trước khi thành công.
        auditService.record(AuditActions.CATALOG_CREATED, AuditActions.RESOURCE_CATALOG,
                "Thêm nhà xuất bản: " + name, "publisherId=" + created.id());
        return created;
    }

    @Transactional
    public PublisherResponse update(UUID id, PublisherUpsertRequest request) {
        Publisher publisher = find(id);
        String name = request.name().trim();
        if (!publisher.getName().equalsIgnoreCase(name) && publisherRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("NXB '" + name + "' đã tồn tại.");
        }
        publisher.setName(name);
        publisher.setAddress(request.address());
        publisher.setWebsite(request.website());
        publisher.setPhone(request.phone());
        publisher.setEmail(request.email());
        publisher.setDescription(request.description());
        publisher.setCountry(request.country());
        publisher.setLogoUrl(request.logoUrl());
        publisher.setFoundedYear(request.foundedYear());
        PublisherResponse updated = PublisherResponse.from(publisherRepository.save(publisher));
        auditService.record(AuditActions.CATALOG_UPDATED, AuditActions.RESOURCE_CATALOG,
                "Cập nhật nhà xuất bản: " + name, "publisherId=" + id);
        return updated;
    }

    @Transactional
    public void delete(UUID id) {
        Publisher publisher = find(id);
        if (!bookRepository.findAllByPublisher(publisher).isEmpty()) {
            throw new ConflictException("NXB đang có sách, không thể xoá.");
        }
        publisherRepository.delete(publisher);
        // Tên đã nằm sẵn trong entity đã đọc, không cần truy vấn thêm để viết log.
        auditService.record(AuditActions.CATALOG_DELETED, AuditActions.RESOURCE_CATALOG,
                "Xoá nhà xuất bản: " + publisher.getName(), "publisherId=" + id);
    }

    private Publisher find(UUID id) {
        return publisherRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("NXB không tồn tại."));
    }
}