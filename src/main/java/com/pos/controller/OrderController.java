package com.pos.controller;

import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.OrderStatus;
import com.pos.service.OrderService;
import com.pos.service.MarketplaceService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.pos.exception.BadRequestException;

import java.time.Instant;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/orders")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','CASHIER','CUSTOMER')")
@Tag(name = "Orders", description = "POS checkout, receipts, order history, and refunds")
public class OrderController {

    private final OrderService orderService;
    private final MarketplaceService marketplaceService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public OrderController(
            OrderService orderService,
            MarketplaceService marketplaceService,
            ObjectMapper objectMapper,
            Validator validator
    ) {
        this.orderService = orderService;
        this.marketplaceService = marketplaceService;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    @PostMapping
    @Operation(summary = "Create and complete a POS sale order")
    public ResponseEntity<?> create(@RequestBody JsonNode body) {
        if (marketplaceService.isCurrentCustomer()) {
            if (!body.has("addressId")) {
                throw new BadRequestException("Customer orders require an addressId");
            }
            MarketplaceService.CheckoutRequest request = convert(body, MarketplaceService.CheckoutRequest.class);
            validate(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.placeOrder(request));
        }
        CreateOrderRequest request = convert(body, CreateOrderRequest.class);
        validate(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.createOrder(request));
    }

    public ResponseEntity<OrderResponse> create(CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.createOrder(request));
    }

    @GetMapping
    @Operation(summary = "List orders with optional status and date range filters")
    public Object list(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            return marketplaceService.customerOrders();
        }
        return orderService.findOrders(status, from, to, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order receipt by ID")
    public Object getById(@PathVariable Long id) {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            return marketplaceService.customerOrder(id);
        }
        return orderService.findById(id);
    }

    @GetMapping("/number/{orderNumber}")
    @Operation(summary = "Lookup order receipt by order number")
    public Object getByOrderNumber(@PathVariable String orderNumber) {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            return marketplaceService.customerOrderByNumber(orderNumber);
        }
        return orderService.findByOrderNumber(orderNumber);
    }

    @PostMapping("/{id}/refund")
    @Operation(summary = "Refund a completed order and restore inventory")
    public OrderResponse refund(@PathVariable Long id) {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            throw new BadRequestException("Customer accounts cannot refund POS orders");
        }
        return orderService.refundOrder(id);
    }

    private <T> T convert(JsonNode body, Class<T> targetType) {
        try {
            return objectMapper.treeToValue(body, targetType);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new BadRequestException("Invalid order request: " + ex.getOriginalMessage());
        }
    }

    private <T> void validate(T request) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new BadRequestException(violations.iterator().next().getMessage());
        }
    }
}
