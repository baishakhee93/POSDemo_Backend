package com.pos.controller;

import com.pos.entity.DiscountRule;
import com.pos.entity.Promotion;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.DiscountRuleRepository;
import com.pos.repository.PromotionRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Discounts & Promotions", description = "Discounts, promotions, and coupon validation")
public class DiscountPromotionController {

    private final DiscountRuleRepository discountRepository;
    private final PromotionRepository promotionRepository;

    public record DiscountRequest(
            @NotBlank String name,
            String code,
            String discountType,
            @NotNull @DecimalMin("0.00") BigDecimal value,
            BigDecimal minOrderAmount,
            Boolean active,
            Instant validUntil
    ) {}

    public record PromotionRequest(
            @NotBlank String title,
            String description,
            String couponCode,
            @NotNull @DecimalMin("0.00") BigDecimal discountPercent,
            Boolean active,
            Instant startAt,
            Instant endAt
    ) {}

    public record ValidateCodeRequest(@NotBlank String code, BigDecimal orderSubtotal) {}

    public DiscountPromotionController(DiscountRuleRepository discountRepository, PromotionRepository promotionRepository) {
        this.discountRepository = discountRepository;
        this.promotionRepository = promotionRepository;
    }

    @GetMapping("/discounts")
    @Operation(summary = "Available discounts")
    public List<DiscountRule> listDiscounts() {
        return discountRepository.findAll();
    }

    @PostMapping("/discounts")
    @Operation(summary = "Create discount")
    public ResponseEntity<DiscountRule> createDiscount(@Valid @RequestBody DiscountRequest req) {
        DiscountRule d = new DiscountRule();
        applyDiscount(d, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(discountRepository.save(d));
    }

    @PutMapping("/discounts/{id}")
    @Operation(summary = "Update discount")
    public DiscountRule updateDiscount(@PathVariable Long id, @Valid @RequestBody DiscountRequest req) {
        DiscountRule d = discountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Discount not found: " + id));
        applyDiscount(d, req);
        return discountRepository.save(d);
    }

    @DeleteMapping("/discounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove discount")
    public void deleteDiscount(@PathVariable Long id) {
        discountRepository.deleteById(id);
    }

    @PostMapping("/discounts/validate")
    @Operation(summary = "Validate discount code")
    public Map<String, Object> validateDiscount(@Valid @RequestBody ValidateCodeRequest req) {
        DiscountRule rule = discountRepository.findByCodeIgnoreCaseAndActiveTrue(req.code().trim())
                .orElseThrow(() -> new BadRequestException("Invalid or inactive discount code"));
        BigDecimal subtotal = req.orderSubtotal() != null ? req.orderSubtotal() : BigDecimal.ZERO;
        if (subtotal.compareTo(rule.getMinOrderAmount()) < 0) {
            throw new BadRequestException("Order subtotal is below minimum required amount: " + rule.getMinOrderAmount());
        }
        BigDecimal discountAmt = "PERCENTAGE".equalsIgnoreCase(rule.getDiscountType())
                ? subtotal.multiply(rule.getValue()).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                : rule.getValue().min(subtotal);
        return Map.of("valid", true, "code", rule.getCode(), "discountAmount", discountAmt, "type", rule.getDiscountType());
    }

    @GetMapping("/promotions")
    @Operation(summary = "Active promotions")
    public List<Promotion> listPromotions() {
        return promotionRepository.findAllByActiveTrue();
    }

    @PostMapping("/promotions")
    @Operation(summary = "Create promotion")
    public ResponseEntity<Promotion> createPromotion(@Valid @RequestBody PromotionRequest req) {
        Promotion p = new Promotion();
        applyPromotion(p, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(promotionRepository.save(p));
    }

    @PutMapping("/promotions/{id}")
    @Operation(summary = "Update promotion")
    public Promotion updatePromotion(@PathVariable Long id, @Valid @RequestBody PromotionRequest req) {
        Promotion p = promotionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Promotion not found: " + id));
        applyPromotion(p, req);
        return promotionRepository.save(p);
    }

    @PostMapping("/coupons/validate")
    @Operation(summary = "Validate promotion coupon")
    public Map<String, Object> validateCoupon(@Valid @RequestBody ValidateCodeRequest req) {
        Promotion promo = promotionRepository.findByCouponCodeIgnoreCaseAndActiveTrue(req.code().trim())
                .orElseThrow(() -> new BadRequestException("Invalid or expired coupon code"));
        return Map.of("valid", true, "couponCode", promo.getCouponCode(), "discountPercent", promo.getDiscountPercent(), "title", promo.getTitle());
    }

    private void applyDiscount(DiscountRule d, DiscountRequest req) {
        d.setName(req.name().trim());
        d.setCode(req.code() != null ? req.code().trim().toUpperCase() : null);
        d.setDiscountType(req.discountType() != null ? req.discountType().toUpperCase() : "PERCENTAGE");
        d.setValue(req.value());
        d.setMinOrderAmount(req.minOrderAmount() != null ? req.minOrderAmount() : BigDecimal.ZERO);
        if (req.active() != null) d.setActive(req.active());
        d.setValidUntil(req.validUntil());
    }

    private void applyPromotion(Promotion p, PromotionRequest req) {
        p.setTitle(req.title().trim());
        p.setDescription(req.description());
        p.setCouponCode(req.couponCode() != null ? req.couponCode().trim().toUpperCase() : null);
        p.setDiscountPercent(req.discountPercent());
        if (req.active() != null) p.setActive(req.active());
        p.setStartAt(req.startAt());
        p.setEndAt(req.endAt());
    }
}
