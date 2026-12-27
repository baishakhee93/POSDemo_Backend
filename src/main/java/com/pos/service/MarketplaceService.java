package com.pos.service;

import com.pos.entity.*;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class MarketplaceService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final AuditLogService auditLogService;
    private final CustomerAddressRepository addressRepository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final MarketplaceOrderRepository orderRepository;
    private final MarketplaceOrderItemRepository itemRepository;
    private final VendorFulfillmentOrderRepository fulfillmentRepository;
    private final ProductReturnRepository returnRepository;
    private final ProductReviewRepository reviewRepository;
    private final VendorPayoutRepository payoutRepository;
    private final StockMovementRepository movementRepository;
    private final AppNotificationRepository notificationRepository;

    public record CheckoutItem(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record CheckoutRequest(
            @NotNull Long addressId,
            @NotEmpty @Valid List<CheckoutItem> items,
            String paymentMethod,
            String clientOrderId
    ) {
        public CheckoutRequest(Long addressId, List<CheckoutItem> items) {
            this(addressId, items, null, null);
        }
    }
    public record AddressRequest(
            @NotBlank String recipientName,
            @NotBlank String phone,
            @NotBlank String line1,
            String line2,
            @NotBlank String city,
            @NotBlank String state,
            @NotBlank String postalCode,
            boolean defaultAddress
    ) {}
    public record ReviewRequest(@Min(1) int rating, String comment) {}
    public record MarketplaceReturnItem(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record MarketplaceReturnRequest(@NotEmpty @Valid List<MarketplaceReturnItem> items, String reason) {}
    public record VendorTransitionRequest(@NotBlank String status, String carrier, String trackingNumber) {}

    public MarketplaceService(
            AuditLogService auditLogService,
            CustomerAddressRepository addressRepository,
            ProductRepository productRepository,
            StoreRepository storeRepository,
            MarketplaceOrderRepository orderRepository,
            MarketplaceOrderItemRepository itemRepository,
            VendorFulfillmentOrderRepository fulfillmentRepository,
            ProductReturnRepository returnRepository,
            ProductReviewRepository reviewRepository,
            VendorPayoutRepository payoutRepository,
            StockMovementRepository movementRepository,
            AppNotificationRepository notificationRepository
    ) {
        this.auditLogService = auditLogService;
        this.addressRepository = addressRepository;
        this.productRepository = productRepository;
        this.storeRepository = storeRepository;
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.fulfillmentRepository = fulfillmentRepository;
        this.returnRepository = returnRepository;
        this.reviewRepository = reviewRepository;
        this.payoutRepository = payoutRepository;
        this.movementRepository = movementRepository;
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> addresses() {
        UserAccount user = requireCustomer();
        return addressRepository.findAllByUserIdOrderByDefaultAddressDescCreatedAtDesc(user.getId())
                .stream().map(this::addressDto).toList();
    }

    @Transactional
    public Map<String, Object> createAddress(AddressRequest request) {
        UserAccount user = requireCustomer();
        CustomerAddress address = new CustomerAddress();
        address.setUser(user);
        applyAddress(address, request, user.getId());
        return addressDto(addressRepository.save(address));
    }

    @Transactional
    public Map<String, Object> updateAddress(Long id, AddressRequest request) {
        UserAccount user = requireCustomer();
        CustomerAddress address = addressRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Address not found: " + id));
        applyAddress(address, request, user.getId());
        return addressDto(addressRepository.save(address));
    }

    @Transactional
    public void deleteAddress(Long id) {
        UserAccount user = requireCustomer();
        CustomerAddress address = addressRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Address not found: " + id));
        addressRepository.delete(address);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> quote(CheckoutRequest request) {
        UserAccount user = requireCustomer();
        addressRepository.findByIdAndUserId(request.addressId(), user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Address not found: " + request.addressId()));
        Totals totals = calculate(request.items());
        return Map.of(
                "subtotal", totals.subtotal(),
                "taxAmount", totals.tax(),
                "totalAmount", totals.subtotal().add(totals.tax()),
                "vendorCount", totals.byStore().size(),
                "items", totals.items()
        );
    }

    @Transactional
    public Map<String, Object> placeOrder(CheckoutRequest request) {
        UserAccount user = requireCustomer();
        String clientOrderId = (request.clientOrderId() != null && !request.clientOrderId().isBlank())
                ? request.clientOrderId().trim()
                : null;
        if (clientOrderId != null) {
            Optional<MarketplaceOrder> existing = orderRepository.findByUserIdAndClientOrderId(user.getId(), clientOrderId);
            if (existing.isPresent()) {
                return orderDto(existing.get());
            }
        }
        CustomerAddress address = addressRepository.findByIdAndUserId(request.addressId(), user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Address not found: " + request.addressId()));

        Map<Long, Product> byId = new HashMap<>();
        Map<Long, List<CheckoutItem>> byStore = new LinkedHashMap<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        Map<Long, Integer> quantitiesByProduct = new LinkedHashMap<>();
        for (CheckoutItem requested : request.items()) {
            quantitiesByProduct.merge(requested.productId(), requested.quantity(), Integer::sum);
        }
        for (Map.Entry<Long, Integer> requested : quantitiesByProduct.entrySet()) {
            Product product = productRepository.findById(requested.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + requested.getKey()));
            if (!isMarketplaceProduct(product)) {
                throw new BadRequestException("Product is not available in the marketplace: " + product.getId());
            }
            if (product.getStockQuantity() < requested.getValue()) {
                throw new ConflictException("Insufficient stock for product " + product.getId());
            }
            byId.put(product.getId(), product);
            byStore.computeIfAbsent(product.getStoreId(), ignored -> new ArrayList<>())
                    .add(new CheckoutItem(product.getId(), requested.getValue()));
            BigDecimal line = product.getPrice().multiply(BigDecimal.valueOf(requested.getValue()));
            subtotal = subtotal.add(line);
            tax = tax.add(line.multiply(product.getTaxRatePercent()).divide(HUNDRED, 2, java.math.RoundingMode.HALF_UP));
        }

        String paymentMethod = (request.paymentMethod() != null && !request.paymentMethod().isBlank())
                ? request.paymentMethod().trim().toUpperCase(Locale.ROOT)
                : "COD";

        MarketplaceOrder order = new MarketplaceOrder();
        order.setOrderNumber("WEB-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        order.setUser(user);
        order.setClientOrderId(clientOrderId);
        order.setPaymentMethod(paymentMethod);
        order.setPaymentStatus("COD".equals(paymentMethod) ? "COD_PENDING" : "PENDING");
        order.setSubtotal(subtotal);
        order.setTaxAmount(tax);
        order.setTotalAmount(subtotal.add(tax));
        order.setRecipientName(address.getRecipientName());
        order.setPhone(address.getPhone());
        order.setAddressLine1(address.getLine1());
        order.setAddressLine2(address.getLine2());
        order.setCity(address.getCity());
        order.setState(address.getState());
        order.setPostalCode(address.getPostalCode());
        orderRepository.save(order);

        for (Map.Entry<Long, List<CheckoutItem>> entry : byStore.entrySet()) {
            VendorFulfillmentOrder fulfillment = new VendorFulfillmentOrder();
            fulfillment.setOrder(order);
            fulfillment.setStoreId(entry.getKey());
            order.getFulfillments().add(fulfillment);
            fulfillmentRepository.save(fulfillment);
            for (CheckoutItem requested : entry.getValue()) {
                Product product = byId.get(requested.productId());
                BigDecimal line = product.getPrice().multiply(BigDecimal.valueOf(requested.quantity()));
                BigDecimal lineTax = line.multiply(product.getTaxRatePercent())
                        .divide(HUNDRED, 2, java.math.RoundingMode.HALF_UP);
                MarketplaceOrderItem item = new MarketplaceOrderItem();
                item.setOrder(order);
                item.setFulfillment(fulfillment);
                item.setProduct(product);
                item.setQuantity(requested.quantity());
                item.setUnitPrice(product.getPrice());
                item.setTaxAmount(lineTax);
                order.getItems().add(item);
                itemRepository.save(item);
                product.setStockQuantity(product.getStockQuantity() - requested.quantity());
                productRepository.save(product);
                StockMovement movement = new StockMovement();
                movement.setProduct(product);
                movement.setStoreId(product.getStoreId());
                movement.setMovementType("ONLINE_SALE");
                movement.setQuantityDelta(-requested.quantity());
                movement.setBalanceAfter(product.getStockQuantity());
                movement.setReferenceNumber(order.getOrderNumber());
                movement.setReason("Marketplace order");
                movementRepository.save(movement);
            }
        }
        auditLogService.record("MARKETPLACE_ORDER", "ORDER", String.valueOf(order.getId()), null, order.getOrderNumber());
        notify(order.getUser().getId(), "Order placed", "Order " + order.getOrderNumber() + " has been placed", "ORDER");
        return orderDto(order);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> customerOrders() {
        UserAccount user = requireCustomer();
        return orderRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream().map(this::orderDto).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerOrder(Long id) {
        UserAccount user = requireCustomer();
        return orderDto(orderRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + id)));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerOrderByNumber(String orderNumber) {
        UserAccount user = requireCustomer();
        return orderDto(orderRepository.findByOrderNumberAndUserId(orderNumber, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber)));
    }

    @Transactional
    public Map<String, Object> requestCancellation(Long id, String reason) {
        UserAccount user = requireCustomer();
        MarketplaceOrder order = orderRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + id));
        if (!"PLACED".equals(order.getStatus())) {
            throw new ConflictException("Cancellation can only be requested while the order is placed");
        }
        order.setStatus("CANCELLATION_REQUESTED");
        order.setCancellationReason(reason);
        order.setCancellationRequestedAt(Instant.now());
        return orderDto(orderRepository.save(order));
    }

    @Transactional
    public Map<String, Object> requestReturn(Long id, MarketplaceReturnRequest request) {
        UserAccount user = requireCustomer();
        MarketplaceOrder order = orderRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + id));
        if (!"DELIVERED".equals(order.getStatus())) {
            throw new ConflictException("Returns can only be requested for delivered orders");
        }
        Map<Long, Integer> requested = new LinkedHashMap<>();
        request.items().forEach(item -> requested.merge(item.productId(), item.quantity(), Integer::sum));
        Map<Long, Integer> purchased = new HashMap<>();
        order.getItems().forEach(item -> purchased.merge(item.getProduct().getId(), item.getQuantity(), Integer::sum));
        Map<Long, Integer> alreadyReturned = new HashMap<>();
        for (ProductReturn existing : returnRepository.findAll()) {
            if (id.equals(existing.getOrderId()) && "MARKETPLACE".equals(existing.getOrderChannel())
                    && !"REJECTED".equals(existing.getStatus())) {
                existing.getItems().forEach(item -> alreadyReturned.merge(item.getProductId(), item.getQuantity(), Integer::sum));
            }
        }
        BigDecimal refundAmount = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : requested.entrySet()) {
            Integer purchasedQuantity = purchased.get(entry.getKey());
            if (purchasedQuantity == null) throw new BadRequestException("Product was not included in this order");
            if (entry.getValue() + alreadyReturned.getOrDefault(entry.getKey(), 0) > purchasedQuantity) {
                throw new ConflictException("Return quantity exceeds the quantity purchased");
            }
            for (MarketplaceOrderItem item : order.getItems()) {
                if (item.getProduct().getId().equals(entry.getKey())) {
                    BigDecimal lineValue = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())).add(item.getTaxAmount());
                    refundAmount = refundAmount.add(lineValue.multiply(BigDecimal.valueOf(entry.getValue()))
                            .divide(BigDecimal.valueOf(item.getQuantity()), 2, java.math.RoundingMode.HALF_UP));
                }
            }
        }
        ProductReturn productReturn = new ProductReturn();
        productReturn.setOrderId(id);
        productReturn.setOrderChannel("MARKETPLACE");
        productReturn.setReturnNumber("RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        productReturn.setRefundAmount(refundAmount);
        productReturn.setReason(request.reason());
        for (Map.Entry<Long, Integer> entry : requested.entrySet()) {
            ReturnItem item = new ReturnItem();
            item.setProductReturn(productReturn);
            item.setProductId(entry.getKey());
            item.setQuantity(entry.getValue());
            productReturn.getItems().add(item);
        }
        ProductReturn saved = returnRepository.save(productReturn);
        auditLogService.record("MARKETPLACE_RETURN", "RETURN", String.valueOf(saved.getId()), null, order.getOrderNumber());
        return returnDto(saved);
    }

    @Transactional(readOnly = true)
    public boolean ownsMarketplaceReturn(ProductReturn productReturn) {
        UserAccount user = requireCustomer();
        return "MARKETPLACE".equals(productReturn.getOrderChannel())
                && orderRepository.findByIdAndUserId(productReturn.getOrderId(), user.getId()).isPresent();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> customerReturns(boolean refundsOnly) {
        UserAccount user = requireCustomer();
        return returnRepository.findAll().stream()
                .filter(item -> "MARKETPLACE".equals(item.getOrderChannel()))
                .filter(item -> orderRepository.findByIdAndUserId(item.getOrderId(), user.getId()).isPresent())
                .filter(item -> !refundsOnly || "REFUNDED".equals(item.getStatus()) || "RESTOCKED".equals(item.getStatus()))
                .map(this::returnDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> tracking(Long id) {
        MarketplaceOrder order = orderForCustomer(id);
        return Map.of(
                "orderId", order.getId(),
                "orderNumber", order.getOrderNumber(),
                "status", order.getStatus(),
                "fulfillments", order.getFulfillments().stream().map(this::fulfillmentDto).toList()
        );
    }

    @Transactional
    public Map<String, Object> review(Long productId, ReviewRequest request) {
        UserAccount user = requireCustomer();
        if (request.rating() > 5) throw new BadRequestException("Rating must be between 1 and 5");
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        if (reviewRepository.existsByUserIdAndProductId(user.getId(), productId)) {
            throw new ConflictException("A review already exists for this product");
        }
        boolean purchased = orderRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .flatMap(order -> order.getItems().stream())
                .anyMatch(item -> item.getProduct().getId().equals(productId));
        if (!purchased) throw new BadRequestException("Only customers who purchased this product can review it");
        ProductReview review = new ProductReview();
        review.setUser(user);
        review.setProduct(product);
        review.setRating(request.rating());
        review.setComment(request.comment());
        ProductReview saved = reviewRepository.save(review);
        return Map.of("id", saved.getId(), "productId", productId, "rating", saved.getRating(),
                "comment", saved.getComment() == null ? "" : saved.getComment(), "createdAt", saved.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> vendorOrders(Long storeId) {
        requireVendorStore(storeId);
        return fulfillmentRepository.findAllByStoreIdOrderByCreatedAtDesc(storeId).stream()
                .map(this::vendorFulfillmentDto).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> vendorOrder(Long id, Long storeId) {
        requireVendorStore(storeId);
        VendorFulfillmentOrder fulfillment = fulfillmentRepository.findByIdAndStoreId(id, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Vendor order not found: " + id));
        return vendorFulfillmentDto(fulfillment);
    }

    @Transactional
    public Map<String, Object> transitionVendorOrder(Long id, Long storeId, VendorTransitionRequest request) {
        requireVendorStore(storeId);
        VendorFulfillmentOrder fulfillment = fulfillmentRepository.findByIdAndStoreId(id, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Vendor order not found: " + id));
        String status = request.status().trim().toUpperCase();
        Map<String, Set<String>> allowed = Map.of(
                "PLACED", Set.of("PROCESSING", "CANCELLED"),
                "PROCESSING", Set.of("SHIPPED", "CANCELLED"),
                "SHIPPED", Set.of("DELIVERED")
        );
        if (!allowed.getOrDefault(fulfillment.getStatus(), Set.of()).contains(status)) {
            throw new ConflictException("Invalid fulfillment transition from " + fulfillment.getStatus() + " to " + status);
        }
        if ("SHIPPED".equals(status) && (request.trackingNumber() == null || request.trackingNumber().isBlank())) {
            throw new BadRequestException("Tracking number is required when shipping an order");
        }
        fulfillment.setStatus(status);
        fulfillment.setCarrier(request.carrier());
        fulfillment.setTrackingNumber(request.trackingNumber());
        VendorFulfillmentOrder saved = fulfillmentRepository.save(fulfillment);
        MarketplaceOrder order = saved.getOrder();
        List<VendorFulfillmentOrder> orderFulfillments = fulfillmentRepository.findAll().stream()
                .filter(candidate -> candidate.getOrder().getId().equals(order.getId()))
                .toList();
        if ("CANCELLED".equals(status)) {
            order.setStatus("CANCELLED");
        } else if ("DELIVERED".equals(status)
                && orderFulfillments.stream().allMatch(candidate -> "DELIVERED".equals(candidate.getStatus()))) {
            order.setStatus("DELIVERED");
        } else {
            order.setStatus("IN_FULFILLMENT");
        }
        orderRepository.save(order);
        notify(order.getUser().getId(), "Order update", "Order " + order.getOrderNumber() + " is now " + order.getStatus(), "ORDER");
        if ("DELIVERED".equals(status) && !payoutRepository.findAllByStoreIdOrderByCreatedAtDesc(storeId).stream()
                .anyMatch(payout -> payout.getFulfillment().getId().equals(id))) {
            BigDecimal amount = itemRepository.findAllByFulfillmentId(id).stream()
                    .map(item -> item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())).add(item.getTaxAmount()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            VendorPayout payout = new VendorPayout();
            payout.setStoreId(storeId);
            payout.setFulfillment(saved);
            payout.setAmount(amount);
            payoutRepository.save(payout);
        }
        return vendorFulfillmentDto(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> payouts(Long storeId) {
        requireVendorStore(storeId);
        return payoutRepository.findAllByStoreIdOrderByCreatedAtDesc(storeId).stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(), "fulfillmentOrderId", p.getFulfillment().getId(),
                        "amount", p.getAmount(), "status", p.getStatus(),
                        "providerReference", p.getProviderReference() == null ? "" : p.getProviderReference(),
                        "createdAt", p.getCreatedAt()
                )).toList();
    }

    public Long currentVendorStoreId() {
        UserAccount user = requireVendor();
        return user.getStores().stream()
                .sorted(Comparator.comparing(Store::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .findFirst()
                .map(Store::getId)
                .orElseThrow(() -> new BadRequestException("Vendor account has no assigned store"));
    }

    public boolean isCurrentCustomer() {
        UserAccount user = auditLogService.getCurrentUserOrNull();
        return user != null && hasRole(user, "CUSTOMER");
    }

    public Long currentCustomerId() {
        return requireCustomer().getId();
    }

    public boolean isApprovedCurrentUser() {
        UserAccount user = auditLogService.getCurrentUserOrNull();
        return user != null && user.isActive() && "APPROVED".equals(user.getAccountStatus());
    }

    public Product marketplaceProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        if (!isMarketplaceProduct(product)) {
            throw new BadRequestException("Product is not available in the marketplace: " + id);
        }
        return product;
    }

    public UserAccount requireApprovedCurrentUser() {
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) throw new BadRequestException("Authentication is required");
        if (!user.isActive() || !"APPROVED".equals(user.getAccountStatus())) {
            throw new BadRequestException("Account must be approved to perform this action");
        }
        return user;
    }

    private UserAccount requireCustomer() {
        UserAccount user = requireApprovedCurrentUser();
        if (!hasRole(user, "CUSTOMER")) throw new BadRequestException("Customer account required");
        return user;
    }

    private UserAccount requireVendor() {
        UserAccount user = requireApprovedCurrentUser();
        if (!hasRole(user, "VENDOR") && !hasRole(user, "VENDOR_STAFF")) {
            throw new BadRequestException("Vendor account required");
        }
        return user;
    }

    private void requireVendorStore(Long storeId) {
        UserAccount user = requireVendor();
        if (user.getStores().stream().noneMatch(store -> store.getId().equals(storeId))) {
            throw new BadRequestException("Vendor is not authorized for this store");
        }
    }

    private MarketplaceOrder orderForCustomer(Long id) {
        UserAccount user = requireCustomer();
        return orderRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + id));
    }

    private boolean hasRole(UserAccount user, String roleName) {
        return user.getRoles().stream().anyMatch(role -> roleName.equalsIgnoreCase(role.getName()));
    }

    private boolean isMarketplaceProduct(Product product) {
        if (product.isDeleted() || !product.isActive() || product.getStoreId() == null) return false;
        return storeRepository.findById(product.getStoreId())
                .map(store -> "ACTIVE".equalsIgnoreCase(store.getStatus())
                        || "APPROVED".equalsIgnoreCase(store.getStatus()))
                .orElse(false);
    }

    private void notify(Long userId, String title, String message, String type) {
        AppNotification notification = new AppNotification();
        notification.setUserId(userId);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type);
        notificationRepository.save(notification);
    }

    private void applyAddress(CustomerAddress address, AddressRequest request, Long userId) {
        if (request.defaultAddress()) {
            addressRepository.findAllByUserIdOrderByDefaultAddressDescCreatedAtDesc(userId)
                    .forEach(existing -> existing.setDefaultAddress(false));
        }
        address.setRecipientName(request.recipientName().trim());
        address.setPhone(request.phone().trim());
        address.setLine1(request.line1().trim());
        address.setLine2(request.line2());
        address.setCity(request.city().trim());
        address.setState(request.state().trim());
        address.setPostalCode(request.postalCode().trim());
        address.setDefaultAddress(request.defaultAddress());
    }

    private Totals calculate(List<CheckoutItem> requestedItems) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        List<Map<String, Object>> lines = new ArrayList<>();
        Map<Long, Boolean> stores = new HashMap<>();
        Map<Long, Integer> requestedQuantities = new HashMap<>();
        requestedItems.forEach(item -> requestedQuantities.merge(item.productId(), item.quantity(), Integer::sum));
        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Product product = productRepository.findById(entry.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + entry.getKey()));
            if (!isMarketplaceProduct(product)) {
                throw new BadRequestException("Product is not available in the marketplace: " + product.getId());
            }
            if (product.getStockQuantity() < entry.getValue()) {
                throw new ConflictException("Insufficient stock for product " + product.getId());
            }
        }
        for (CheckoutItem requested : requestedItems) {
            Product product = productRepository.findById(requested.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + requested.productId()));
            if (!isMarketplaceProduct(product)) {
                throw new BadRequestException("Product is not available in the marketplace: " + product.getId());
            }
            if (product.getStockQuantity() < requested.quantity()) {
                throw new ConflictException("Insufficient stock for product " + product.getId());
            }
            BigDecimal line = product.getPrice().multiply(BigDecimal.valueOf(requested.quantity()));
            BigDecimal lineTax = line.multiply(product.getTaxRatePercent())
                    .divide(HUNDRED, 2, java.math.RoundingMode.HALF_UP);
            subtotal = subtotal.add(line);
            tax = tax.add(lineTax);
            stores.put(product.getStoreId(), true);
            lines.add(Map.of("productId", product.getId(), "storeId", product.getStoreId(),
                    "quantity", requested.quantity(), "unitPrice", product.getPrice(),
                    "subtotal", line, "taxAmount", lineTax));
        }
        return new Totals(subtotal, tax, stores, lines);
    }

    private Map<String, Object> addressDto(CustomerAddress address) {
        return Map.of("id", address.getId(), "recipientName", address.getRecipientName(), "phone", address.getPhone(),
                "line1", address.getLine1(), "line2", address.getLine2() == null ? "" : address.getLine2(),
                "city", address.getCity(), "state", address.getState(), "postalCode", address.getPostalCode(),
                "defaultAddress", address.isDefaultAddress());
    }

    public Map<String, Object> returnDto(ProductReturn productReturn) {
        return Map.of("id", productReturn.getId(), "returnNumber", productReturn.getReturnNumber(),
                "orderId", productReturn.getOrderId(), "status", productReturn.getStatus(),
                "refundAmount", productReturn.getRefundAmount(),
                "reason", productReturn.getReason() == null ? "" : productReturn.getReason(),
                "itemCount", productReturn.getItems().size(), "createdAt", productReturn.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getProductReviews(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        List<ProductReview> reviews = reviewRepository.findAllByProductIdOrderByCreatedAtDesc(product.getId());
        double average = reviews.isEmpty()
                ? 0.0
                : BigDecimal.valueOf(reviews.stream().mapToInt(ProductReview::getRating).average().orElse(0.0))
                        .setScale(2, java.math.RoundingMode.HALF_UP)
                        .doubleValue();
        List<Map<String, Object>> reviewItems = reviews.stream().map(review -> Map.<String, Object>of(
                "id", review.getId(),
                "userId", review.getUser().getId(),
                "reviewerName", review.getUser().getFullName(),
                "rating", review.getRating(),
                "comment", review.getComment() == null ? "" : review.getComment(),
                "createdAt", review.getCreatedAt()
        )).toList();
        return Map.of(
                "productId", product.getId(),
                "averageRating", average,
                "reviewCount", reviews.size(),
                "reviews", reviewItems
        );
    }

    private Map<String, Object> orderDto(MarketplaceOrder order) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", order.getId());
        dto.put("orderNumber", order.getOrderNumber());
        dto.put("status", order.getStatus());
        dto.put("paymentMethod", order.getPaymentMethod() == null ? "COD" : order.getPaymentMethod());
        dto.put("paymentStatus", order.getPaymentStatus() == null ? "PENDING" : order.getPaymentStatus());
        dto.put("clientOrderId", order.getClientOrderId());
        dto.put("subtotal", order.getSubtotal());
        dto.put("taxAmount", order.getTaxAmount());
        dto.put("totalAmount", order.getTotalAmount());
        dto.put("createdAt", order.getCreatedAt());
        dto.put("items", order.getItems().stream().map(this::itemDto).toList());
        dto.put("fulfillments", order.getFulfillments().stream().map(this::fulfillmentDto).toList());
        return dto;
    }

    private Map<String, Object> itemDto(MarketplaceOrderItem item) {
        return Map.of("productId", item.getProduct().getId(), "name", item.getProduct().getName(),
                "quantity", item.getQuantity(), "unitPrice", item.getUnitPrice(), "taxAmount", item.getTaxAmount(),
                "storeId", item.getFulfillment().getStoreId());
    }

    private Map<String, Object> fulfillmentDto(VendorFulfillmentOrder fulfillment) {
        return Map.of("id", fulfillment.getId(), "storeId", fulfillment.getStoreId(), "status", fulfillment.getStatus(),
                "carrier", fulfillment.getCarrier() == null ? "" : fulfillment.getCarrier(),
                "trackingNumber", fulfillment.getTrackingNumber() == null ? "" : fulfillment.getTrackingNumber());
    }

    private Map<String, Object> vendorFulfillmentDto(VendorFulfillmentOrder fulfillment) {
        MarketplaceOrder order = fulfillment.getOrder();
        List<Map<String, Object>> items = itemRepository.findAllByFulfillmentId(fulfillment.getId()).stream()
                .map(this::itemDto).toList();
        return Map.of("id", fulfillment.getId(), "orderId", order.getId(), "orderNumber", order.getOrderNumber(),
                "status", fulfillment.getStatus(), "customerName", order.getRecipientName(),
                "phone", order.getPhone(), "deliveryAddress", order.getAddressLine1(),
                "carrier", fulfillment.getCarrier() == null ? "" : fulfillment.getCarrier(),
                "trackingNumber", fulfillment.getTrackingNumber() == null ? "" : fulfillment.getTrackingNumber(),
                "items", items);
    }

    private record Totals(BigDecimal subtotal, BigDecimal tax, Map<Long, Boolean> byStore, List<Map<String, Object>> items) {}
}
