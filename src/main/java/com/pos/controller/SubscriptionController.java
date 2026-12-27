package com.pos.controller;

import com.pos.entity.Subscription;
import com.pos.entity.SubscriptionInvoice;
import com.pos.entity.SubscriptionPlan;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.SubscriptionInvoiceRepository;
import com.pos.repository.SubscriptionPlanRepository;
import com.pos.repository.SubscriptionRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Subscriptions", description = "SaaS subscription plans, billing, upgrades, and invoices")
public class SubscriptionController {

    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionInvoiceRepository invoiceRepository;

    public record PlanRequest(@NotBlank String name, @NotNull @DecimalMin("0.00") BigDecimal monthlyPrice, Integer maxStores, Integer maxTerminals, Boolean active) {}
    public record CreateSubscriptionRequest(Long organizationId, @NotNull Long planId) {}
    public record UpgradeRequest(@NotNull Long newPlanId) {}

    public SubscriptionController(
            SubscriptionPlanRepository planRepository,
            SubscriptionRepository subscriptionRepository,
            SubscriptionInvoiceRepository invoiceRepository
    ) {
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @GetMapping("/plans")
    @Operation(summary = "List subscription plans")
    public List<SubscriptionPlan> plans() {
        return planRepository.findAll();
    }

    @PostMapping("/plans")
    @Operation(summary = "Create subscription plan")
    public ResponseEntity<SubscriptionPlan> createPlan(@Valid @RequestBody PlanRequest req) {
        SubscriptionPlan p = new SubscriptionPlan();
        applyPlan(p, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(planRepository.save(p));
    }

    @PutMapping("/plans/{id}")
    @Operation(summary = "Update subscription plan")
    public SubscriptionPlan updatePlan(@PathVariable Long id, @Valid @RequestBody PlanRequest req) {
        SubscriptionPlan p = findPlan(id);
        applyPlan(p, req);
        return planRepository.save(p);
    }

    @GetMapping("/subscriptions/current")
    @Operation(summary = "Get current active subscription")
    public Subscription current() {
        return subscriptionRepository.findFirstByStatusOrderByStartedAtDesc("ACTIVE")
                .orElseThrow(() -> new ResourceNotFoundException("No active subscription"));
    }

    @PostMapping("/subscriptions")
    @Transactional
    @Operation(summary = "Create subscription")
    public ResponseEntity<Subscription> subscribe(@Valid @RequestBody CreateSubscriptionRequest req) {
        SubscriptionPlan plan = findPlan(req.planId());
        Subscription sub = new Subscription();
        sub.setOrganizationId(req.organizationId());
        sub.setPlan(plan);
        Subscription saved = subscriptionRepository.save(sub);

        SubscriptionInvoice inv = new SubscriptionInvoice();
        inv.setSubscriptionId(saved.getId());
        inv.setAmount(plan.getMonthlyPrice());
        invoiceRepository.save(inv);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/subscriptions/{id}/upgrade")
    @Transactional
    @Operation(summary = "Upgrade subscription plan")
    public Subscription upgrade(@PathVariable Long id, @Valid @RequestBody UpgradeRequest req) {
        Subscription sub = findSub(id);
        SubscriptionPlan newPlan = findPlan(req.newPlanId());
        sub.setPlan(newPlan);
        Subscription saved = subscriptionRepository.save(sub);

        SubscriptionInvoice inv = new SubscriptionInvoice();
        inv.setSubscriptionId(saved.getId());
        inv.setAmount(newPlan.getMonthlyPrice());
        invoiceRepository.save(inv);
        return saved;
    }

    @PostMapping("/subscriptions/{id}/cancel")
    @Operation(summary = "Cancel subscription")
    public Subscription cancel(@PathVariable Long id) {
        Subscription sub = findSub(id);
        sub.setStatus("CANCELLED");
        sub.setCancelledAt(Instant.now());
        return subscriptionRepository.save(sub);
    }

    @GetMapping("/subscriptions/{id}/invoices")
    @Operation(summary = "Subscription invoices")
    public List<SubscriptionInvoice> invoices(@PathVariable Long id) {
        findSub(id);
        return invoiceRepository.findAllBySubscriptionIdOrderByIssuedAtDesc(id);
    }

    private SubscriptionPlan findPlan(Long id) {
        return planRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + id));
    }

    private Subscription findSub(Long id) {
        return subscriptionRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Subscription not found: " + id));
    }

    private void applyPlan(SubscriptionPlan p, PlanRequest req) {
        p.setName(req.name().trim());
        p.setMonthlyPrice(req.monthlyPrice());
        if (req.maxStores() != null) p.setMaxStores(req.maxStores());
        if (req.maxTerminals() != null) p.setMaxTerminals(req.maxTerminals());
        if (req.active() != null) p.setActive(req.active());
    }
}
