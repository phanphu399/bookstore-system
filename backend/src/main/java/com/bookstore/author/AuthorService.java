package com.bookstore.author;

import com.bookstore.author.dto.AuthorResponse;
import com.bookstore.author.dto.AuthorUpsertRequest;
import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.book.BookRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Tác giả (docs/07 §3). Đọc public; ghi yêu cầu role ADMIN (không có permission riêng). */
@Service
public class AuthorService {

    private final AuthorRepository authorRepository;
    private final BookRepository bookRepository;
    /** Nhật ký thao tác tác giả (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;

    public AuthorService(AuthorRepository authorRepository, BookRepository bookRepository,
                         AuditService auditService) {
        this.authorRepository = authorRepository;
        this.bookRepository = bookRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuthorResponse> search(String query, int page, int size) {
        Page<Author> result = authorRepository.findAllByNameContainingIgnoreCase(
                query == null ? "" : query.trim(),
                PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100), Sort.by("name")));
        return PageResponse.from(result, AuthorResponse::from);
    }

    @Transactional(readOnly = true)
    public AuthorResponse get(UUID id) {
        return AuthorResponse.from(find(id));
    }

    @Transactional
    public AuthorResponse create(AuthorUpsertRequest request) {
        String name = request.name().trim();
        if (authorRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Tác giả '" + name + "' đã tồn tại.");
        }
        Author author = new Author();
        author.setName(name);
        author.setBio(request.bio());
        author.setCountry(request.country());
        author.setBirthYear(request.birthYear());
        author.setDeathYear(request.deathYear());
        author.setPhotoUrl(request.photoUrl());
        author.setWebsite(request.website());
        AuthorResponse created = AuthorResponse.from(authorRepository.save(author));
        // Ghi sau khi tác giả đã lưu, không ghi trước khi thành công.
        auditService.record(AuditActions.CATALOG_CREATED, AuditActions.RESOURCE_CATALOG,
                "Thêm tác giả: " + name, "authorId=" + created.id());
        return created;
    }

    @Transactional
    public AuthorResponse update(UUID id, AuthorUpsertRequest request) {
        Author author = find(id);
        String name = request.name().trim();
        if (!author.getName().equalsIgnoreCase(name) && authorRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Tác giả '" + name + "' đã tồn tại.");
        }
        author.setName(name);
        author.setBio(request.bio());
        author.setCountry(request.country());
        author.setBirthYear(request.birthYear());
        author.setDeathYear(request.deathYear());
        author.setPhotoUrl(request.photoUrl());
        author.setWebsite(request.website());
        AuthorResponse updated = AuthorResponse.from(authorRepository.save(author));
        auditService.record(AuditActions.CATALOG_UPDATED, AuditActions.RESOURCE_CATALOG,
                "Cập nhật tác giả: " + name, "authorId=" + id);
        return updated;
    }

    @Transactional
    public void delete(UUID id) {
        Author author = find(id);
        if (!bookRepository.findAllByAuthor(author).isEmpty()) {
            throw new ConflictException("Tác giả đang có sách, không thể xoá.");
        }
        authorRepository.delete(author);
        // Tên đã nằm sẵn trong entity đã đọc, không cần truy vấn thêm để viết log.
        auditService.record(AuditActions.CATALOG_DELETED, AuditActions.RESOURCE_CATALOG,
                "Xoá tác giả: " + author.getName(), "authorId=" + id);
    }

    private Author find(UUID id) {
        return authorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Tác giả không tồn tại."));
    }
}