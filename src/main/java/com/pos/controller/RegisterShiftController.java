package com.pos.controller;

import com.pos.entity.CashMovement;
import com.pos.entity.CashRegister;
import com.pos.entity.CashierShift;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CashMovementRepository;
import com.pos.repository.CashRegisterRepository;
import com.pos.repository.CashierShiftRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','CASHIER')")
@Tag(name = "Cash Registers & Shifts", description = "Cash register setup, shift open/close, cash-in/out, and reconciliation")
public class RegisterShiftController {

    private final CashRegisterRepository registerRepository;
    private final CashierShiftRepository shiftRepository;
    private final CashMovementRepository movementRepository;

    public record RegisterRequest(@NotBlank String name, Long storeId, Boolean active) {}
    public record OpenShiftRequest(@NotNull Long registerId, Long storeId, Long cashierUserId, String cashierName, @NotNull @DecimalMin("0.00") BigDecimal openingCash) {}
    public record CloseShiftRequest(@NotNull @DecimalMin("0.00") BigDecimal closingCash) {}
    public record CashMoveRequest(@NotNull @DecimalMin("0.01") BigDecimal amount, String reason) {}

    public RegisterShiftController(
            CashRegisterRepository registerRepository,
            CashierShiftRepository shiftRepository,
            CashMovementRepository movementRepository
    ) {
        this.registerRepository = registerRepository;
        this.shiftRepository = shiftRepository;
        this.movementRepository = movementRepository;
    }

    @GetMapping({"/registers", "/pos/registers"})
    @Operation(summary = "Cash register list")
    public List<CashRegister> listRegisters() {
        return registerRepository.findAll();
    }

    @PostMapping("/registers")
    @Operation(summary = "Create register")
    public ResponseEntity<CashRegister> createRegister(@Valid @RequestBody RegisterRequest req) {
        CashRegister r = new CashRegister();
        r.setName(req.name().trim());
        r.setStoreId(req.storeId());
        if (req.active() != null) r.setActive(req.active());
        return ResponseEntity.status(HttpStatus.CREATED).body(registerRepository.save(r));
    }

    @PostMapping({"/shifts/open", "/pos/shifts"})
    @Transactional
    @Operation(summary = "Start cashier shift")
    public ResponseEntity<CashierShift> openShift(@Valid @RequestBody OpenShiftRequest req) {
        registerRepository.findById(req.registerId())
                .orElseThrow(() -> new ResourceNotFoundException("Register not found: " + req.registerId()));
        CashierShift shift = new CashierShift();
        shift.setRegisterId(req.registerId());
        shift.setStoreId(req.storeId());
        shift.setCashierUserId(req.cashierUserId());
        shift.setCashierName(req.cashierName());
        shift.setOpeningCash(req.openingCash());
        shift.setExpectedCash(req.openingCash());
        return ResponseEntity.status(HttpStatus.CREATED).body(shiftRepository.save(shift));
    }

    @PostMapping({"/shifts/{id}/close", "/pos/shifts/{id}/close"})
    @Transactional
    @Operation(summary = "Close shift")
    public CashierShift closeShift(@PathVariable Long id, @Valid @RequestBody CloseShiftRequest req) {
        CashierShift shift = findShift(id);
        if ("CLOSED".equals(shift.getStatus())) {
            throw new BadRequestException("Shift is already closed");
        }
        shift.setClosingCash(req.closingCash());
        shift.setStatus("CLOSED");
        shift.setClosedAt(Instant.now());
        return shiftRepository.save(shift);
    }

    @GetMapping({"/shifts/current", "/pos/shifts/current"})
    @Operation(summary = "Current open shift")
    public CashierShift currentShift() {
        return shiftRepository.findFirstByStatusOrderByOpenedAtDesc("OPEN")
                .orElseThrow(() -> new ResourceNotFoundException("No open shift found"));
    }

    @GetMapping("/shifts")
    @Operation(summary = "Shift history")
    public List<CashierShift> listShifts() {
        return shiftRepository.findAll();
    }

    @GetMapping("/shifts/{id}/summary")
    @Operation(summary = "Shift summary")
    public Map<String, Object> summary(@PathVariable Long id) {
        CashierShift s = findShift(id);
        List<CashMovement> moves = movementRepository.findAllByShiftIdOrderByCreatedAtDesc(id);
        return Map.of(
                "shift", s,
                "movementCount", moves.size(),
                "variance", s.getClosingCash() != null ? s.getClosingCash().subtract(s.getExpectedCash()) : BigDecimal.ZERO
        );
    }

    @PostMapping("/shifts/{id}/cash-in")
    @Transactional
    @Operation(summary = "Add cash to shift")
    public CashMovement cashIn(@PathVariable Long id, @Valid @RequestBody CashMoveRequest req) {
        CashierShift s = findShift(id);
        s.setExpectedCash(s.getExpectedCash().add(req.amount()));
        shiftRepository.save(s);

        CashMovement mv = new CashMovement();
        mv.setShiftId(id);
        mv.setType("CASH_IN");
        mv.setAmount(req.amount());
        mv.setReason(req.reason());
        return movementRepository.save(mv);
    }

    @PostMapping("/shifts/{id}/cash-out")
    @Transactional
    @Operation(summary = "Remove cash from shift")
    public CashMovement cashOut(@PathVariable Long id, @Valid @RequestBody CashMoveRequest req) {
        CashierShift s = findShift(id);
        s.setExpectedCash(s.getExpectedCash().subtract(req.amount()));
        shiftRepository.save(s);

        CashMovement mv = new CashMovement();
        mv.setShiftId(id);
        mv.setType("CASH_OUT");
        mv.setAmount(req.amount());
        mv.setReason(req.reason());
        return movementRepository.save(mv);
    }

    @GetMapping("/shifts/{id}/transactions")
    @Operation(summary = "Cash transactions for shift")
    public List<CashMovement> transactions(@PathVariable Long id) {
        findShift(id);
        return movementRepository.findAllByShiftIdOrderByCreatedAtDesc(id);
    }

    @GetMapping("/shifts/{id}/reconciliation")
    @Operation(summary = "Cash reconciliation for shift")
    public Map<String, Object> reconciliation(@PathVariable Long id) {
        CashierShift s = findShift(id);
        BigDecimal variance = s.getClosingCash() != null
                ? s.getClosingCash().subtract(s.getExpectedCash())
                : BigDecimal.ZERO;
        return Map.of(
                "shiftId", s.getId(),
                "status", s.getStatus(),
                "openingCash", s.getOpeningCash(),
                "expectedCash", s.getExpectedCash(),
                "closingCash", s.getClosingCash() != null ? s.getClosingCash() : BigDecimal.ZERO,
                "variance", variance
        );
    }

    private CashierShift findShift(Long id) {
        return shiftRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Shift not found: " + id));
    }
}
