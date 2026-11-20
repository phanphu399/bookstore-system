package com.bookstore.ai.conversation;

import com.bookstore.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Cài đặt {@link AiConversationRepositoryCustom} bằng Criteria API.
 *
 * <p>Không dùng JPQL {@code :param is null} vì Hibernate sinh tham số JDBC không kiểu
 * (PostgreSQL: "could not determine data type of parameter"), và enum {@code kind} được ánh xạ
 * kiểu enum native nên so sánh bằng tham số cũng lỗi. Criteria API chỉ thêm điều kiện khi thực sự có bộ lọc.
 */
public class AiConversationRepositoryImpl implements AiConversationRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<AiConversation> adminSearch(AiKind kind, String keyword, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        CriteriaQuery<AiConversation> query = cb.createQuery(AiConversation.class);
        Root<AiConversation> root = query.from(AiConversation.class);
        query.select(root)
                .where(buildPredicates(cb, query, root, kind, keyword).toArray(new Predicate[0]))
                .orderBy(cb.desc(root.get("updatedAt")));

        TypedQuery<AiConversation> typed = entityManager.createQuery(query);
        typed.setFirstResult((int) pageable.getPageNumber() * pageable.getPageSize());
        typed.setMaxResults(pageable.getPageSize());
        List<AiConversation> content = typed.getResultList();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<AiConversation> countRoot = countQuery.from(AiConversation.class);
        countQuery.select(cb.count(countRoot))
                .where(buildPredicates(cb, countQuery, countRoot, kind, keyword).toArray(new Predicate[0]));
        Long total = entityManager.createQuery(countQuery).getSingleResult();

        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }

    private List<Predicate> buildPredicates(CriteriaBuilder cb,
                                            CriteriaQuery<?> query,
                                            Root<AiConversation> root,
                                            AiKind kind,
                                            String keyword) {
        List<Predicate> predicates = new ArrayList<>();
        if (kind != null) {
            predicates.add(cb.equal(root.get("kind"), kind));
        }
        String term = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (!term.isEmpty()) {
            String pattern = "%" + term + "%";
            Subquery<UUID> byEmail = query.subquery(UUID.class);
            Root<User> user = byEmail.from(User.class);
            byEmail.select(user.get("id")).where(
                    cb.isFalse(user.get("deleted")),
                    cb.like(cb.lower(user.get("email")), pattern));
            predicates.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.get("title"), "")), pattern),
                    root.get("userId").in(byEmail)));
        }
        return predicates;
    }
}
