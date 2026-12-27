package com.pos.controller;

import com.pos.service.MarketplaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Customer Marketplace", description = "Customer addresses, checkout quote, order tracking, and reviews")
public class CustomerCommerceController {

    private final MarketplaceService marketplaceService;

    public record CancellationRequest(@NotBlank String reason) {}

    public CustomerCommerceController(MarketplaceService marketplaceService) {
        this.marketplaceService = marketplaceService;
    }

    @GetMapping("/addresses")
    @Operation(summary = "List signed-in customer's addresses")
    public List<Map<String, Object>> addresses() {
        return marketplaceService.addresses();
    }

    @PostMapping("/addresses")
    @Operation(summary = "Add customer address")
    public ResponseEntity<Map<String, Object>> createAddress(
            @Valid @RequestBody MarketplaceService.AddressRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.createAddress(request));
    }

    @PatchMapping("/addresses/{id}")
    @Operation(summary = "Update customer address")
    public Map<String, Object> updateAddress(
            @PathVariable Long id,
            @Valid @RequestBody MarketplaceService.AddressRequest request
    ) {
        return marketplaceService.updateAddress(id, request);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete customer address")
    public void deleteAddress(@PathVariable Long id) {
        marketplaceService.deleteAddress(id);
    }

    @PostMapping("/checkout/quote")
    @Operation(summary = "Calculate server-side marketplace checkout totals")
    public Map<String, Object> quote(@Valid @RequestBody MarketplaceService.CheckoutRequest request) {
        return marketplaceService.quote(request);
    }

    @PostMapping("/checkout/orders")
    @Operation(summary = "Place a marketplace order with optional paymentMethod and idempotent clientOrderId")
    public ResponseEntity<Map<String, Object>> placeCheckoutOrder(
            @Valid @RequestBody MarketplaceService.CheckoutRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.placeOrder(request));
    }

    @GetMapping("/customer/orders")
    @Operation(summary = "List authenticated buyer's marketplace orders")
    public List<Map<String, Object>> buyerOrders() {
        return marketplaceService.customerOrders();
    }

    @GetMapping("/customer/orders/{id}")
    @Operation(summary = "Get authenticated buyer's marketplace order details")
    public Map<String, Object> buyerOrder(@PathVariable Long id) {
        return marketplaceService.customerOrder(id);
    }

    @GetMapping("/orders/{id}/tracking")
    @Operation(summary = "Track customer order and vendor fulfillments")
    public Map<String, Object> tracking(@PathVariable Long id) {
        return marketplaceService.tracking(id);
    }

    @PostMapping("/orders/{id}/cancellation-requests")
    @Operation(summary = "Request cancellation of a placed order")
    public Map<String, Object> requestCancellation(
            @PathVariable Long id,
            @Valid @RequestBody CancellationRequest request
    ) {
        return marketplaceService.requestCancellation(id, request.reason());
    }

    @PostMapping("/orders/{id}/returns")
    @Operation(summary = "Request a return for an owned delivered order")
    public ResponseEntity<Map<String, Object>> requestReturn(
            @PathVariable Long id,
            @Valid @RequestBody MarketplaceService.MarketplaceReturnRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.requestReturn(id, request));
    }

    @GetMapping("/products/{productId}/reviews")
    @Operation(summary = "Get product reviews and rating aggregate")
    public Map<String, Object> getReviews(@PathVariable Long productId) {
        return marketplaceService.getProductReviews(productId);
    }

    @PostMapping("/products/{productId}/reviews")
    @Operation(summary = "Submit a verified-purchase product review")
    public ResponseEntity<Map<String, Object>> review(
            @PathVariable Long productId,
            @Valid @RequestBody MarketplaceService.ReviewRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.review(productId, request));
    }
}
