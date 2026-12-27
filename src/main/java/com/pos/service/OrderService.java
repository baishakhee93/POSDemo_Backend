package com.pos.service;

import com.pos.dto.OrderDtos.CreateOrderItemRequest;
import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderItemResponse;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.*;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.PosOrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final DateTimeFormatter ORDER_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final PosOrderRepository orderRepository;
    private final ProductService productService;
    private final CustomerService customerService;

    public OrderService(
            PosOrderRepository orderRepository,
            ProductService productService,
            CustomerService customerService
    ) {
        this.orderRepository = orderRepository;
        this.productService = productService;
        this.customerService = customerService;
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        PosOrder order = new PosOrder();
        order.setOrderNumber(generateOrderNumber());
        order.setCashierName(request.cashierName());
        order.setPaymentMethod(request.paymentMethod());
        order.setNotes(request.notes());
        order.setStatus(OrderStatus.COMPLETED);

        Customer customer = null;
        if (request.customerId() != null) {
            customer = customerService.getCustomerEntity(request.customerId());
            order.setCustomer(customer);
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalItemDiscounts = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        for (CreateOrderItemRequest itemReq : request.items()) {
            Product product = productService.getProductEntity(itemReq.productId());
            if (!product.isActive()) {
                throw new BadRequestException("Product is inactive: " + product.getName());
            }
            if (product.getStockQuantity() < itemReq.quantity()) {
                throw new ConflictException(
                        "Insufficient stock for '" + product.getName() + "'. Available: "
                                + product.getStockQuantity() + ", requested: " + itemReq.quantity()
                );
            }

            // Deduct stock atomically inside the checkout transaction
            product.setStockQuantity(product.getStockQuantity() - itemReq.quantity());

            BigDecimal grossLine = product.getPrice()
                    .multiply(BigDecimal.valueOf(itemReq.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal itemDiscount = itemReq.discountAmount() != null
                    ? itemReq.discountAmount().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            if (itemDiscount.compareTo(grossLine) > 0) {
                throw new BadRequestException("Item discount cannot exceed line total for " + product.getName());
            }

            BigDecimal netLineBeforeTax = grossLine.subtract(itemDiscount);
            BigDecimal lineTax = netLineBeforeTax
                    .multiply(product.getTaxRatePercent())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = netLineBeforeTax.add(lineTax);

            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setProductName(product.getName());
            orderItem.setProductSku(product.getSku());
            orderItem.setQuantity(itemReq.quantity());
            orderItem.setUnitPrice(product.getPrice());
            orderItem.setDiscountAmount(itemDiscount);
            orderItem.setTaxRatePercent(product.getTaxRatePercent());
            orderItem.setTaxAmount(lineTax);
            orderItem.setLineTotal(lineTotal);
            order.addItem(orderItem);

            subtotal = subtotal.add(grossLine);
            totalItemDiscounts = totalItemDiscounts.add(itemDiscount);
            totalTax = totalTax.add(lineTax);
        }

        BigDecimal orderDiscount = request.orderDiscountAmount() != null
                ? request.orderDiscountAmount().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal totalDiscount = totalItemDiscounts.add(orderDiscount);
        BigDecimal preOrderDiscountTotal = subtotal.subtract(totalItemDiscounts).add(totalTax);

        if (orderDiscount.compareTo(preOrderDiscountTotal) > 0) {
            throw new BadRequestException("Order discount cannot exceed order total");
        }

        BigDecimal grandTotal = preOrderDiscountTotal.subtract(orderDiscount).setScale(2, RoundingMode.HALF_UP);

        BigDecimal amountTendered = request.amountTendered() != null
                ? request.amountTendered().setScale(2, RoundingMode.HALF_UP)
                : grandTotal;

        if (amountTendered.compareTo(grandTotal) < 0) {
            throw new BadRequestException(
                    "Amount tendered (" + amountTendered + ") is less than total (" + grandTotal + ")"
            );
        }

        BigDecimal changeAmount = amountTendered.subtract(grandTotal).setScale(2, RoundingMode.HALF_UP);

        order.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        order.setDiscountAmount(totalDiscount.setScale(2, RoundingMode.HALF_UP));
        order.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        order.setTotalAmount(grandTotal);
        order.setAmountTendered(amountTendered);
        order.setChangeAmount(changeAmount);

        if (customer != null) {
            int pointsEarned = grandTotal.intValue() / 10;
            customer.setLoyaltyPoints(customer.getLoyaltyPoints() + pointsEarned);
        }

        return toResponse(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> findOrders(OrderStatus status, Instant from, Instant to, Pageable pageable) {
        return orderRepository.findFiltered(status, from, to, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public OrderResponse findById(Long id) {
        return toResponse(getOrderEntity(id));
    }

    @Transactional(readOnly = true)
    public OrderResponse findByOrderNumber(String orderNumber) {
        PosOrder order = orderRepository.findByOrderNumber(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));
        return toResponse(order);
    }

    @Transactional
    public OrderResponse refundOrder(Long id) {
        PosOrder order = getOrderEntity(id);
        if (order.getStatus() == OrderStatus.REFUNDED) {
            throw new ConflictException("Order is already refunded: " + order.getOrderNumber());
        }
        if (order.getStatus() == OrderStatus.VOIDED) {
            throw new ConflictException("Voided order cannot be refunded: " + order.getOrderNumber());
        }

        // Restore stock for every item
        for (OrderItem item : order.getItems()) {
            Product product = item.getProduct();
            product.setStockQuantity(product.getStockQuantity() + item.getQuantity());
        }

        if (order.getCustomer() != null) {
            int pointsEarned = order.getTotalAmount().intValue() / 10;
            int updatedPoints = Math.max(0, order.getCustomer().getLoyaltyPoints() - pointsEarned);
            order.getCustomer().setLoyaltyPoints(updatedPoints);
        }

        order.setStatus(OrderStatus.REFUNDED);
        order.setRefundedAt(Instant.now());
        return toResponse(orderRepository.save(order));
    }

    private PosOrder getOrderEntity(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + id));
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now(ZoneOffset.UTC).format(ORDER_DATE_FMT);
        String randomPart = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "POS-" + datePart + "-" + randomPart;
    }

    private OrderResponse toResponse(PosOrder order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProductName(),
                        item.getProductSku(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getDiscountAmount(),
                        item.getTaxRatePercent(),
                        item.getTaxAmount(),
                        item.getLineTotal()
                ))
                .toList();

        Customer customer = order.getCustomer();
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                customer != null ? customer.getId() : null,
                customer != null ? customer.getName() : null,
                order.getCashierName(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getSubtotal(),
                order.getDiscountAmount(),
                order.getTaxAmount(),
                order.getTotalAmount(),
                order.getAmountTendered(),
                order.getChangeAmount(),
                order.getNotes(),
                itemResponses,
                order.getCreatedAt(),
                order.getRefundedAt()
        );
    }
}
