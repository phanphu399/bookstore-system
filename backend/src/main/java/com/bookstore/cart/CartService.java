package com.bookstore.cart;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.cart.dto.AddCartItemRequest;
import com.bookstore.cart.dto.CartResponse;
import com.bookstore.cart.dto.CartResponse.CartItemResponse;
import com.bookstore.cart.dto.UpdateCartItemRequest;
import com.bookstore.common.exception.InsufficientInventoryException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Giỏ hàng (docs/03 UC-CART-01/02): 1 giỏ/user, validate tồn kho khi thêm/sửa,
 * không trừ kho khi chưa checkout.
 */
@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;
    private final EntityManager entityManager;

    public CartService(CartRepository cartRepository,
                       CartItemRepository cartItemRepository,
                       UserRepository userRepository,
                       BookRepository bookRepository,
                       EntityManager entityManager) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public CartResponse get(UUID userId) {
        Cart cart = cartRepository.findByUserIdWithItems(userId).orElseGet(() -> ensureCart(userId));
        return toResponse(cart);
    }

    @Transactional
    public CartResponse add(UUID userId, AddCartItemRequest request) {
        Cart cart = ensureCart(userId);
        Book book = findBuyable(request.bookId());
        CartItem existing = cartItemRepository.findByCartIdAndBookId(cart.getId(), request.bookId()).orElse(null);
        int target = (existing == null ? 0 : existing.getQuantity()) + request.quantity();
        validateQuantity(book, target);
        if (existing != null) {
            existing.setQuantity(target);
            cartItemRepository.save(existing);
        } else {
            CartItem line = new CartItem();
            line.setCart(cart);
            line.setBook(book);
            line.setQuantity(request.quantity());
            cartItemRepository.save(line);
        }
        return reload(userId);
    }

    @Transactional
    public CartResponse update(UUID userId, UUID itemId, UpdateCartItemRequest request) {
        Cart cart = ensureCart(userId);
        CartItem line = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> new NotFoundException("Sản phẩm không có trong giỏ hàng."));
        if (request.quantity() == 0) {
            cartItemRepository.delete(line);
            return reload(userId);
        }
        validateQuantity(line.getBook(), request.quantity());
        line.setQuantity(request.quantity());
        cartItemRepository.save(line);
        return reload(userId);
    }

    @Transactional
    public void remove(UUID userId, UUID itemId) {
        Cart cart = ensureCart(userId);
        CartItem line = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> new NotFoundException("Sản phẩm không có trong giỏ hàng."));
        cartItemRepository.delete(line);
    }

    // ------------------------------------------------------ internal (order module dùng)

    @Transactional
    Cart ensureCart(UUID userId) {
        return cartRepository.findByUserId(userId).orElseGet(() -> {
            Cart cart = new Cart();
            cart.setUser(userRepository.findById(userId)
                    .orElseThrow(() -> new NotFoundException("Người dùng không tồn tại.")));
            return cartRepository.save(cart);
        });
    }

    private Book findBuyable(UUID bookId) {
        Book book = bookRepository.findActiveById(bookId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sách bán."));
        if (book.getQuantity() <= 0) {
            throw new InsufficientInventoryException(
                    "Sách '" + book.getTitle() + "' đã hết hàng.");
        }
        return book;
    }

    private void validateQuantity(Book book, int quantity) {
        if (quantity <= 0) {
            throw new InsufficientInventoryException("Số lượng phải lớn hơn 0.");
        }
        if (quantity > book.getQuantity()) {
            throw new InsufficientInventoryException("Số lượng vượt quá tồn kho (" + book.getQuantity() + " bản) cho sách '"
                    + book.getTitle() + "'.");
        }
    }

    private CartResponse reload(UUID userId) {
        entityManager.flush();
        entityManager.clear();
        return toResponse(cartRepository.findByUserIdWithItems(userId)
                .orElseThrow(() -> new NotFoundException("Giỏ hàng chưa tồn tại.")));
    }

    private CartResponse toResponse(Cart cart) {
        List<CartItemResponse> items = cart.getItems().stream()
                .map(line -> {
                    Book book = line.getBook();
                    BigDecimal subtotal = book.getPrice().multiply(BigDecimal.valueOf(line.getQuantity()));
                    return new CartItemResponse(
                            line.getId(),
                            book.getId(),
                            book.getTitle(),
                            book.getSlug(),
                            book.getImageUrl(),
                            book.getPrice(),
                            line.getQuantity(),
                            subtotal,
                            book.inStock());
                })
                .sorted((a, b) -> a.title().compareToIgnoreCase(b.title()))
                .toList();
        long totalItems = items.stream().mapToLong(CartItemResponse::quantity).sum();
        BigDecimal totalAmount = items.stream()
                .map(CartItemResponse::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartResponse(cart.getId(), items, totalItems, totalAmount, cart.getUpdatedAt());
    }
}