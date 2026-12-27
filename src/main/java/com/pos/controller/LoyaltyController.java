package com.pos.controller;

import com.pos.entity.Customer;
import com.pos.entity.LoyaltyProgram;
import com.pos.entity.LoyaltyTransaction;
import com.pos.exception.BadRequestException;
import com.pos.repository.CustomerRepository;
import com.pos.repository.LoyaltyProgramRepository;
import com.pos.repository.LoyaltyTransactionRepository;
import com.pos.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/loyalty")
@Tag(name = "Loyalty & Rewards", description = "Loyalty programs, customer point balances, earn, and redeem")
public class LoyaltyController {

    private final LoyaltyProgramRepository programRepository;
    private final LoyaltyTransactionRepository txRepository;
    private final CustomerService customerService;
    private final CustomerRepository customerRepository;

    public record ProgramRequest(@NotBlank String name, BigDecimal spendPerPoint, BigDecimal pointRedeemValue, Boolean active) {}
    public record PointsRequest(@NotNull Long customerId, @NotNull @Min(1) Integer points, String reference) {}

    public LoyaltyController(
            LoyaltyProgramRepository programRepository,
            LoyaltyTransactionRepository txRepository,
            CustomerService customerService,
            CustomerRepository customerRepository
    ) {
        this.programRepository = programRepository;
        this.txRepository = txRepository;
        this.customerService = customerService;
        this.customerRepository = customerRepository;
    }

    @GetMapping("/programs")
    @Operation(summary = "List loyalty programs")
    public List<LoyaltyProgram> programs() {
        return programRepository.findAll();
    }

    @PostMapping("/programs")
    @Operation(summary = "Create loyalty program")
    public ResponseEntity<LoyaltyProgram> createProgram(@Valid @RequestBody ProgramRequest req) {
        LoyaltyProgram p = new LoyaltyProgram();
        p.setName(req.name().trim());
        if (req.spendPerPoint() != null) p.setSpendPerPoint(req.spendPerPoint());
        if (req.pointRedeemValue() != null) p.setPointRedeemValue(req.pointRedeemValue());
        if (req.active() != null) p.setActive(req.active());
        return ResponseEntity.status(HttpStatus.CREATED).body(programRepository.save(p));
    }

    @GetMapping("/customers/{id}/balance")
    @Operation(summary = "Customer loyalty point balance")
    public Map<String, Object> balance(@PathVariable Long id) {
        Customer c = customerService.getCustomerEntity(id);
        return Map.of("customerId", c.getId(), "customerName", c.getName(), "points", c.getLoyaltyPoints());
    }

    @PostMapping("/earn")
    @Transactional
    @Operation(summary = "Earn loyalty points")
    public Map<String, Object> earn(@Valid @RequestBody PointsRequest req) {
        Customer c = customerService.getCustomerEntity(req.customerId());
        c.setLoyaltyPoints(c.getLoyaltyPoints() + req.points());
        customerRepository.save(c);

        LoyaltyTransaction tx = new LoyaltyTransaction();
        tx.setCustomerId(c.getId());
        tx.setType("EARN");
        tx.setPoints(req.points());
        tx.setReference(req.reference());
        txRepository.save(tx);
        return Map.of("customerId", c.getId(), "newBalance", c.getLoyaltyPoints());
    }

    @PostMapping("/redeem")
    @Transactional
    @Operation(summary = "Redeem loyalty points")
    public Map<String, Object> redeem(@Valid @RequestBody PointsRequest req) {
        Customer c = customerService.getCustomerEntity(req.customerId());
        if (c.getLoyaltyPoints() < req.points()) {
            throw new BadRequestException("Insufficient loyalty points");
        }
        c.setLoyaltyPoints(c.getLoyaltyPoints() - req.points());
        customerRepository.save(c);

        LoyaltyTransaction tx = new LoyaltyTransaction();
        tx.setCustomerId(c.getId());
        tx.setType("REDEEM");
        tx.setPoints(req.points());
        tx.setReference(req.reference());
        txRepository.save(tx);
        return Map.of("customerId", c.getId(), "newBalance", c.getLoyaltyPoints());
    }

    @GetMapping("/transactions")
    @Operation(summary = "Loyalty transactions")
    public List<LoyaltyTransaction> transactions(@RequestParam(required = false) Long customerId) {
        return customerId != null
                ? txRepository.findAllByCustomerIdOrderByCreatedAtDesc(customerId)
                : txRepository.findAll();
    }
}
