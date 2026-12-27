package com.pos.controller;

import com.pos.entity.Cart;
import com.pos.entity.CartItem;
import com.pos.entity.Product;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CartRepository;
import com.pos.service.MarketplaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/cart")
@Tag(name = "Customer Cart", description = "Signed-in customer cart operations")
public class CustomerCartController {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final CartRepository cartRepository;
    private final MarketplaceService marketplaceService;

    public record AddItemRequest(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record QuantityRequest(@NotNull @Min(1) Integer quantity) {}

    public CustomerCartController(
            CartRepository cartRepository,
            MarketplaceService marketplaceService
    ) {
        this.cartRepository = cartRepository;
        this.marketplaceService = marketplaceService;
    }

    @GetMapping
    @Transactional
    @Operation(summary = "Get or create the customer's active cart")
    public Map<String, Object> getCart() {
        return toDto(activeCart());
    }

    @PostMapping("/items")
    @Transactional
    @Operation(summary = "Add a product to the customer's cart")
    public Map<String, Object> addItem(@Valid @RequestBody AddItemRequest request) {
        Cart cart = activeCart();
        Product product = availableProduct(request.productId());
        CartItem item = cart.getItems().stream()
                .filter(existing -> existing.getProduct().getId().equals(product.getId()))
                .findFirst().orElse(null);
        int nextQuantity = request.quantity() + (item == null ? 0 : item.getQuantity());
        if (nextQuantity > product.getStockQuantity()) {
            throw new ConflictException("Requested quantity exceeds available stock");
        }
        if (item == null) {
            item = new CartItem();
            item.setCart(cart);
            item.setProduct(product);
            item.setQuantity(request.quantity());
            item.setUnitPrice(product.getPrice());
            cart.getItems().add(item);
        } else {
            item.setQuantity(nextQuantity);
        }
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @PatchMapping("/items/{id}")
    @Transactional
    @Operation(summary = "Change cart item quantity")
    public Map<String, Object> updateItem(@PathVariable Long id, @Valid @RequestBody QuantityRequest request) {
        Cart cart = activeCart();
        CartItem item = findItem(cart, id);
        if (request.quantity() > item.getProduct().getStockQuantity()) {
            throw new ConflictException("Requested quantity exceeds available stock");
        }
        item.setQuantity(request.quantity());
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @DeleteMapping("/items/{id}")
    @Transactional
    @Operation(summary = "Remove an item from the customer's cart")
    public Map<String, Object> removeItem(@PathVariable Long id) {
        Cart cart = activeCart();
        CartItem item = findItem(cart, id);
        cart.getItems().remove(item);
        return toDto(cartRepository.saveAndFlush(cart));
    }

    private Cart activeCart() {
        Long userId = marketplaceService.currentCustomerId();
        return cartRepository.findFirstByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE")
                .orElseGet(() -> {
                    Cart cart = new Cart();
                    cart.setUserId(userId);
                    return cartRepository.save(cart);
                });
    }

    private Product availableProduct(Long id) {
        return marketplaceService.marketplaceProduct(id);
    }

    private CartItem findItem(Cart cart, Long itemId) {
        return cart.getItems().stream().filter(item -> itemId.equals(item.getId()))
                .findFirst().orElseThrow(() -> new ResourceNotFoundException("Cart item not found: " + itemId));
    }

    private Map<String, Object> toDto(Cart cart) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        List<Map<String, Object>> items = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            BigDecimal line = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            BigDecimal lineTax = line.multiply(item.getProduct().getTaxRatePercent()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(line);
            tax = tax.add(lineTax);
            items.add(Map.of("id", item.getId(), "productId", item.getProduct().getId(),
                    "name", item.getProduct().getName(), "quantity", item.getQuantity(),
                    "unitPrice", item.getUnitPrice(), "subtotal", line, "taxAmount", lineTax));
        }
        return Map.of("id", cart.getId(), "items", items, "subtotal", subtotal,
                "taxAmount", tax, "totalAmount", subtotal.add(tax));
    }
}
