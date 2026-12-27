package com.pos.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pos.entity.PaymentMethod;
import com.pos.entity.PaymentRefund;
import com.pos.entity.PaymentTransaction;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.PaymentRefundRepository;
import com.pos.repository.PaymentTransactionRepository;
import com.pos.service.PaymentProviderAdapter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Payments", description = "Cash, Card, UPI, Paytm, Split payments, webhooks, and reconciliation")
public class PaymentController {

    private final PaymentTransactionRepository paymentRepository;
    private final PaymentRefundRepository refundRepository;
    private final List<PaymentProviderAdapter> providerAdapters;
    private final ObjectMapper objectMapper;

    public record InitiatePaymentRequest(@NotNull Long orderId, @NotNull PaymentMethod method, @NotNull @DecimalMin("0.01") BigDecimal amount) {}
    public record CashPaymentRequest(@NotNull Long orderId, @NotNull @DecimalMin("0.01") BigDecimal amount) {}
    public record SplitPart(@NotNull PaymentMethod method, @NotNull @DecimalMin("0.01") BigDecimal amount) {}
    public record SplitPaymentRequest(@NotNull Long orderId, @NotEmpty @Valid List<SplitPart> parts) {}
    public record PaymentRefundRequest(@NotNull @DecimalMin("0.01") BigDecimal amount, String reason) {}
    public record GenericRefundRequest(
            @NotNull Long paymentId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            String reason
    ) {}

    public PaymentController(
            PaymentTransactionRepository paymentRepository,
            PaymentRefundRepository refundRepository,
            List<PaymentProviderAdapter> providerAdapters,
            ObjectMapper objectMapper
    ) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.providerAdapters = providerAdapters;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/payment-methods")
    @Operation(summary = "Available payment methods")
    public List<Map<String, Object>> paymentMethods() {
        return List.of(
                Map.of("code", "CASH", "label", "Cash", "offlineSupported", true),
                Map.of("code", "UPI", "label", "UPI", "offlineSupported", false),
                Map.of("code", "PAYTM", "label", "Paytm POS", "offlineSupported", false),
                Map.of("code", "CARD", "label", "Debit / Credit Card", "offlineSupported", false),
                Map.of("code", "SPLIT", "label", "Split Payment", "offlineSupported", true)
        );
    }

    @PostMapping({"/payments/initiate", "/payments"})
    @Transactional
    @Operation(summary = "Initiate online payment (Paytm/UPI/Card)")
    public ResponseEntity<PaymentTransaction> initiate(@Valid @RequestBody InitiatePaymentRequest req) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setOrderId(req.orderId());
        tx.setMethod(req.method());
        tx.setAmount(req.amount());
        tx.setStatus("PENDING");
        PaymentTransaction saved = paymentRepository.save(tx);
        providerAdapters.stream()
                .filter(adapter -> adapter.providerCode().equalsIgnoreCase(req.method().name()))
                .findFirst()
                .ifPresent(adapter -> {
                    PaymentProviderAdapter.Initiation initiation = adapter.initiate(saved.getId(), req.method(), req.amount());
                    saved.setProviderReference(initiation.providerReference());
                    Object urlParam = initiation.clientParameters().get("checkoutUrl");
                    Object tokenParam = initiation.clientParameters().get("sdkToken");
                    if (urlParam != null) saved.setCheckoutUrl(String.valueOf(urlParam));
                    if (tokenParam != null) saved.setSdkToken(String.valueOf(tokenParam));
                    try {
                        saved.setDetails(objectMapper.writeValueAsString(initiation.clientParameters()));
                    } catch (JsonProcessingException ex) {
                        throw new IllegalStateException("Could not serialize payment provider parameters", ex);
                    }
                });
        if (saved.getProviderReference() == null) {
            saved.setProviderReference("TXN-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase());
        }
        if (saved.getCheckoutUrl() == null || saved.getCheckoutUrl().isBlank()) {
            saved.setCheckoutUrl("https://checkout.staging.pos.local/pay/" + saved.getProviderReference());
        }
        if (saved.getSdkToken() == null || saved.getSdkToken().isBlank()) {
            saved.setSdkToken("sdk_" + saved.getProviderReference());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentRepository.save(saved));
    }

    @GetMapping("/payments/{id}")
    @Operation(summary = "Payment details")
    public PaymentTransaction get(@PathVariable Long id) {
        return findPayment(id);
    }

    @GetMapping("/payments/{id}/status")
    @Operation(summary = "Verify payment status")
    public Map<String, Object> status(@PathVariable Long id) {
        PaymentTransaction tx = findPayment(id);
        return Map.of("id", tx.getId(), "status", tx.getStatus(), "providerReference", tx.getProviderReference() != null ? tx.getProviderReference() : "");
    }

    @PostMapping("/payments/cash")
    @Operation(summary = "Record cash payment")
    public ResponseEntity<PaymentTransaction> recordCash(@Valid @RequestBody CashPaymentRequest req) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setOrderId(req.orderId());
        tx.setMethod(PaymentMethod.CASH);
        tx.setAmount(req.amount());
        tx.setStatus("SUCCESS");
        tx.setProviderReference("CASH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentRepository.save(tx));
    }

    @PostMapping("/payments/split")
    @Transactional
    @Operation(summary = "Record split payment")
    public ResponseEntity<List<PaymentTransaction>> recordSplit(@Valid @RequestBody SplitPaymentRequest req) {
        List<PaymentTransaction> saved = new ArrayList<>();
        for (SplitPart part : req.parts()) {
            PaymentTransaction tx = new PaymentTransaction();
            tx.setOrderId(req.orderId());
            tx.setMethod(part.method());
            tx.setAmount(part.amount());
            tx.setStatus("SUCCESS");
            tx.setProviderReference("SPLIT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            saved.add(paymentRepository.save(tx));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/refunds")
    @Transactional
    @Operation(summary = "Create a payment refund")
    public ResponseEntity<PaymentRefund> createRefund(@Valid @RequestBody GenericRefundRequest request) {
        return createRefundForPayment(request.paymentId(), request.amount(), request.reason());
    }

    @PostMapping("/payments/{id}/cancel")
    @Operation(summary = "Cancel pending payment")
    public PaymentTransaction cancel(@PathVariable Long id) {
        PaymentTransaction tx = findPayment(id);
        tx.setStatus("CANCELLED");
        return paymentRepository.save(tx);
    }

    @PostMapping("/payments/{id}/refund")
    @Transactional
    @Operation(summary = "Initiate payment refund")
    public ResponseEntity<PaymentRefund> refund(@PathVariable Long id, @Valid @RequestBody PaymentRefundRequest req) {
        return createRefundForPayment(id, req.amount(), req.reason());
    }

    @GetMapping("/payments/{id}/refunds")
    @Operation(summary = "Refund history for payment")
    public List<PaymentRefund> refunds(@PathVariable Long id) {
        findPayment(id);
        return refundRepository.findAllByPaymentId(id);
    }

    @PostMapping("/payments/paytm/webhook")
    @Operation(summary = "Paytm server callback webhook")
    public Map<String, Object> paytmWebhook(@RequestBody Map<String, Object> payload) {
        Object refObj = payload.get("ORDERID");
        if (refObj != null) {
            paymentRepository.findAll().stream()
                    .filter(p -> refObj.toString().equals(p.getProviderReference()))
                    .findFirst()
                    .ifPresent(p -> {
                        String status = Objects.toString(payload.get("STATUS"), "TXN_SUCCESS");
                        p.setStatus("TXN_SUCCESS".equalsIgnoreCase(status) ? "SUCCESS" : "FAILED");
                        p.setDetails("Paytm webhook processed");
                        paymentRepository.save(p);
                    });
        }
        return Map.of("received", true);
    }

    @GetMapping("/payments/reconciliation")
    @Operation(summary = "Payment reconciliation summary")
    public Map<String, Object> reconciliation() {
        List<PaymentTransaction> all = paymentRepository.findAll();
        Map<PaymentMethod, BigDecimal> totalsByMethod = new EnumMap<>(PaymentMethod.class);
        for (PaymentTransaction tx : all) {
            if ("SUCCESS".equals(tx.getStatus())) {
                totalsByMethod.merge(tx.getMethod(), tx.getAmount(), BigDecimal::add);
            }
        }
        return Map.of("totalTransactions", all.size(), "totalsByMethod", totalsByMethod);
    }

    private PaymentTransaction findPayment(Long id) {
        return paymentRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id));
    }

    private ResponseEntity<PaymentRefund> createRefundForPayment(Long id, BigDecimal amount, String reason) {
        PaymentTransaction tx = findPayment(id);
        BigDecimal alreadyRefunded = refundRepository.findAllByPaymentId(id).stream()
                .map(PaymentRefund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (alreadyRefunded.add(amount).compareTo(tx.getAmount()) > 0) {
            throw new com.pos.exception.ConflictException("Refund amount exceeds the remaining payment balance");
        }
        providerAdapters.stream()
                .filter(adapter -> adapter.providerCode().equalsIgnoreCase(tx.getMethod().name()))
                .findFirst()
                .ifPresent(adapter -> adapter.refund(tx.getProviderReference(), amount));
        PaymentRefund refund = new PaymentRefund();
        refund.setPaymentId(id);
        refund.setAmount(amount);
        refund.setReason(reason);
        PaymentRefund saved = refundRepository.save(refund);
        tx.setStatus(alreadyRefunded.add(amount).compareTo(tx.getAmount()) == 0 ? "REFUNDED" : "PARTIALLY_REFUNDED");
        paymentRepository.save(tx);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }
}
