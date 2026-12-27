package com.pos.dto;

import com.pos.entity.OrderStatus;
import com.pos.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {}

    public record CreateOrderItemRequest(
            @NotNull(message = "Product ID is required")
            Long productId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            Integer quantity,

            @DecimalMin(value = "0.00", inclusive = true, message = "Item discount cannot be negative")
            BigDecimal discountAmount
    ) {}

    public record CreateOrderRequest(
            Long customerId,

            @Size(max = 100)
            String cashierName,

            @NotNull(message = "Payment method is required")
            PaymentMethod paymentMethod,

            @DecimalMin(value = "0.00", inclusive = true, message = "Order discount cannot be negative")
            BigDecimal orderDiscountAmount,

            @DecimalMin(value = "0.00", inclusive = true, message = "Amount tendered cannot be negative")
            BigDecimal amountTendered,

            @Size(max = 500)
            String notes,

            @NotEmpty(message = "Order must contain at least one item")
            @Valid
            List<CreateOrderItemRequest> items
    ) {}

    public record OrderItemResponse(
            Long id,
            Long productId,
            String productName,
            String productSku,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal taxRatePercent,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}

    public record OrderResponse(
            Long id,
            String orderNumber,
            Long customerId,
            String customerName,
            String cashierName,
            OrderStatus status,
            PaymentMethod paymentMethod,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal amountTendered,
            BigDecimal changeAmount,
            String notes,
            List<OrderItemResponse> items,
            Instant createdAt,
            Instant refundedAt
    ) {}
}
