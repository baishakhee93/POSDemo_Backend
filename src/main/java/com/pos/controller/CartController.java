package com.pos.controller;

import com.pos.entity.Cart;
import com.pos.entity.CartItem;
import com.pos.entity.Product;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CartRepository;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/carts")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','CASHIER')")
@Tag(name = "Carts", description = "Server-side cart management, held bills, and total calculation")
public class CartController {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final CartRepository cartRepository;
    private final ProductService productService;

    public record CreateCartRequest(Long storeId, Long customerId, String cashierName) {}
    public record AddCartItemRequest(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record UpdateQtyRequest(@NotNull @Min(1) Integer quantity) {}
    public record ApplyDiscountRequest(String discountCode, @NotNull @DecimalMin("0.00") BigDecimal discountAmount) {}

    public CartController(CartRepository cartRepository, ProductService productService) {
        this.cartRepository = cartRepository;
        this.productService = productService;
    }

    @PostMapping
    @Operation(summary = "Create cart")
    public ResponseEntity<Map<String, Object>> create(@RequestBody(required = false) CreateCartRequest req) {
        Cart cart = new Cart();
        if (req != null) {
            cart.setStoreId(req.storeId());
            cart.setCustomerId(req.customerId());
            cart.setCashierName(req.cashierName());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(cartRepository.save(cart)));
    }

    @GetMapping("/held")
    @Transactional(readOnly = true)
    @Operation(summary = "Get held bills")
    public List<Map<String, Object>> heldBills() {
        return cartRepository.findAllByStatusOrderByCreatedAtDesc("HELD").stream().map(this::toDto).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Get cart")
    public Map<String, Object> get(@PathVariable Long id) {
        return toDto(findCart(id));
    }

    @PostMapping("/{id}/items")
    @Transactional
    @Operation(summary = "Add item to cart")
    public Map<String, Object> addItem(@PathVariable Long id, @Valid @RequestBody AddCartItemRequest req) {
        Cart cart = findCart(id);
        Product p = productService.getProductEntity(req.productId());
        CartItem existing = cart.getItems().stream()
                .filter(i -> i.getProduct().getId().equals(p.getId()))
                .findFirst().orElse(null);
        if (existing != null) {
            existing.setQuantity(existing.getQuantity() + req.quantity());
        } else {
            CartItem item = new CartItem();
            item.setCart(cart);
            item.setProduct(p);
            item.setQuantity(req.quantity());
            item.setUnitPrice(p.getPrice());
            cart.getItems().add(item);
        }
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @PutMapping("/{id}/items/{itemId}")
    @Transactional
    @Operation(summary = "Update item quantity in cart")
    public Map<String, Object> updateItemQty(
            @PathVariable Long id, @PathVariable Long itemId, @Valid @RequestBody UpdateQtyRequest req
    ) {
        Cart cart = findCart(id);
        CartItem item = cart.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found: " + itemId));
        item.setQuantity(req.quantity());
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @Transactional
    @Operation(summary = "Remove item from cart")
    public Map<String, Object> removeItem(@PathVariable Long id, @PathVariable Long itemId) {
        Cart cart = findCart(id);
        cart.getItems().removeIf(i -> i.getId().equals(itemId));
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @PostMapping("/{id}/discount")
    @Transactional
    @Operation(summary = "Apply discount to cart")
    public Map<String, Object> applyDiscount(@PathVariable Long id, @Valid @RequestBody ApplyDiscountRequest req) {
        Cart cart = findCart(id);
        cart.setDiscountCode(req.discountCode());
        cart.setDiscountAmount(req.discountAmount());
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @PostMapping("/{id}/hold")
    @Transactional
    @Operation(summary = "Hold bill")
    public Map<String, Object> hold(@PathVariable Long id) {
        Cart cart = findCart(id);
        cart.setStatus("HELD");
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @PostMapping("/{id}/resume")
    @Transactional
    @Operation(summary = "Resume held bill")
    public Map<String, Object> resume(@PathVariable Long id) {
        Cart cart = findCart(id);
        cart.setStatus("ACTIVE");
        return toDto(cartRepository.saveAndFlush(cart));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Clear/delete cart")
    public void clear(@PathVariable Long id) {
        cartRepository.delete(findCart(id));
    }

    @PostMapping("/{id}/calculate")
    @Transactional(readOnly = true)
    @Operation(summary = "Validate and calculate cart totals")
    public Map<String, Object> calculate(@PathVariable Long id) {
        return toDto(findCart(id));
    }

    private Cart findCart(Long id) {
        return cartRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Cart not found: " + id));
    }

    private Map<String, Object> toDto(Cart cart) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        List<Map<String, Object>> itemDtos = new java.util.ArrayList<>();
        for (CartItem item : cart.getItems()) {
            BigDecimal lineSub = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            BigDecimal lineTax = lineSub.multiply(item.getProduct().getTaxRatePercent())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineSub);
            taxTotal = taxTotal.add(lineTax);
            itemDtos.add(Map.of(
                    "id", item.getId() != null ? item.getId() : 0L,
                    "productId", item.getProduct().getId(),
                    "productName", item.getProduct().getName(),
                    "quantity", item.getQuantity(),
                    "unitPrice", item.getUnitPrice(),
                    "lineSubtotal", lineSub,
                    "lineTax", lineTax
            ));
        }
        BigDecimal grandTotal = subtotal.subtract(cart.getDiscountAmount()).add(taxTotal).max(BigDecimal.ZERO);
        return Map.of(
                "id", cart.getId(),
                "storeId", cart.getStoreId() != null ? cart.getStoreId() : 0L,
                "customerId", cart.getCustomerId() != null ? cart.getCustomerId() : 0L,
                "status", cart.getStatus(),
                "discountCode", cart.getDiscountCode() != null ? cart.getDiscountCode() : "",
                "discountAmount", cart.getDiscountAmount(),
                "subtotal", subtotal,
                "taxAmount", taxTotal,
                "totalAmount", grandTotal,
                "items", itemDtos
        );
    }
}
