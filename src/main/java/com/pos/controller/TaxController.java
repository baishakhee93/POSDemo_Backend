package com.pos.controller;

import com.pos.entity.HsnCode;
import com.pos.entity.TaxGroup;
import com.pos.entity.TaxRate;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.HsnCodeRepository;
import com.pos.repository.TaxGroupRepository;
import com.pos.repository.TaxRateRepository;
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
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Tax & GST", description = "CGST, SGST, IGST, HSN codes, and inclusive/exclusive tax calculation")
public class TaxController {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");

    private final TaxRateRepository taxRateRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final HsnCodeRepository hsnCodeRepository;

    public record TaxRateRequest(
            @NotBlank String name,
            @NotNull @DecimalMin("0.00") BigDecimal ratePercent,
            BigDecimal cgstPercent,
            BigDecimal sgstPercent,
            BigDecimal igstPercent,
            Boolean taxInclusive,
            Boolean active
    ) {}

    public record TaxGroupRequest(@NotBlank String name, String description, String taxRateIds) {}

    public record TaxCalcRequest(
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            @NotNull @DecimalMin("0.00") BigDecimal ratePercent,
            boolean taxInclusive,
            boolean interState
    ) {}

    public TaxController(
            TaxRateRepository taxRateRepository,
            TaxGroupRepository taxGroupRepository,
            HsnCodeRepository hsnCodeRepository
    ) {
        this.taxRateRepository = taxRateRepository;
        this.taxGroupRepository = taxGroupRepository;
        this.hsnCodeRepository = hsnCodeRepository;
    }

    @GetMapping("/tax-rates")
    @Operation(summary = "Tax rates")
    public List<TaxRate> taxRates() {
        return taxRateRepository.findAll();
    }

    @PostMapping("/tax-rates")
    @Operation(summary = "Create tax rate")
    public ResponseEntity<TaxRate> createTaxRate(@Valid @RequestBody TaxRateRequest req) {
        TaxRate tr = new TaxRate();
        applyRate(tr, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(taxRateRepository.save(tr));
    }

    @PutMapping("/tax-rates/{id}")
    @Operation(summary = "Update tax rate")
    public TaxRate updateTaxRate(@PathVariable Long id, @Valid @RequestBody TaxRateRequest req) {
        TaxRate tr = taxRateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tax rate not found: " + id));
        applyRate(tr, req);
        return taxRateRepository.save(tr);
    }

    @GetMapping("/tax-groups")
    @Operation(summary = "Tax groups")
    public List<TaxGroup> taxGroups() {
        return taxGroupRepository.findAll();
    }

    @PostMapping("/tax-groups")
    @Operation(summary = "Create tax group")
    public ResponseEntity<TaxGroup> createTaxGroup(@Valid @RequestBody TaxGroupRequest req) {
        TaxGroup tg = new TaxGroup();
        tg.setName(req.name().trim());
        tg.setDescription(req.description());
        tg.setTaxRateIds(req.taxRateIds());
        return ResponseEntity.status(HttpStatus.CREATED).body(taxGroupRepository.save(tg));
    }

    @PostMapping("/tax/calculate")
    @Operation(summary = "Calculate CGST/SGST/IGST for tax-inclusive or tax-exclusive pricing")
    public Map<String, Object> calculate(@Valid @RequestBody TaxCalcRequest req) {
        BigDecimal baseAmount;
        BigDecimal totalTax;
        BigDecimal grossAmount;

        if (req.taxInclusive()) {
            BigDecimal divisor = BigDecimal.ONE.add(req.ratePercent().divide(HUNDRED, 6, RoundingMode.HALF_UP));
            baseAmount = req.amount().divide(divisor, 2, RoundingMode.HALF_UP);
            totalTax = req.amount().subtract(baseAmount).setScale(2, RoundingMode.HALF_UP);
            grossAmount = req.amount().setScale(2, RoundingMode.HALF_UP);
        } else {
            baseAmount = req.amount().setScale(2, RoundingMode.HALF_UP);
            totalTax = baseAmount.multiply(req.ratePercent()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            grossAmount = baseAmount.add(totalTax).setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal cgst = BigDecimal.ZERO;
        BigDecimal sgst = BigDecimal.ZERO;
        BigDecimal igst = BigDecimal.ZERO;
        if (req.interState()) {
            igst = totalTax;
        } else {
            cgst = totalTax.divide(TWO, 2, RoundingMode.HALF_UP);
            sgst = totalTax.subtract(cgst).setScale(2, RoundingMode.HALF_UP);
        }

        return Map.of(
                "baseAmount", baseAmount,
                "taxAmount", totalTax,
                "cgstAmount", cgst,
                "sgstAmount", sgst,
                "igstAmount", igst,
                "totalAmount", grossAmount,
                "taxInclusive", req.taxInclusive()
        );
    }

    @GetMapping("/tax/hsn-codes")
    @Operation(summary = "HSN codes")
    public List<HsnCode> hsnCodes() {
        return hsnCodeRepository.findAll();
    }

    private void applyRate(TaxRate tr, TaxRateRequest req) {
        tr.setName(req.name().trim());
        tr.setRatePercent(req.ratePercent());
        BigDecimal half = req.ratePercent().divide(TWO, 2, RoundingMode.HALF_UP);
        tr.setCgstPercent(req.cgstPercent() != null ? req.cgstPercent() : half);
        tr.setSgstPercent(req.sgstPercent() != null ? req.sgstPercent() : half);
        tr.setIgstPercent(req.igstPercent() != null ? req.igstPercent() : req.ratePercent());
        if (req.taxInclusive() != null) tr.setTaxInclusive(req.taxInclusive());
        if (req.active() != null) tr.setActive(req.active());
    }
}
