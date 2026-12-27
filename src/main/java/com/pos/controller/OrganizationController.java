package com.pos.controller;

import com.pos.entity.Organization;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.OrganizationRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/organizations")
@Tag(name = "Organizations", description = "Manage multi-store organizations")
public class OrganizationController {

    private final OrganizationRepository organizationRepository;

    public record OrganizationRequest(
            @NotBlank String name,
            String taxIdGstin,
            String email,
            String phone,
            String address,
            String currencyCode
    ) {}

    public OrganizationController(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @GetMapping
    @Operation(summary = "List organizations")
    public List<Organization> list() {
        return organizationRepository.findAll();
    }

    @PostMapping
    @Operation(summary = "Create organization")
    public ResponseEntity<Organization> create(@Valid @RequestBody OrganizationRequest req) {
        if (organizationRepository.existsByNameIgnoreCase(req.name().trim())) {
            throw new ConflictException("Organization already exists: " + req.name());
        }
        Organization org = new Organization();
        apply(org, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationRepository.save(org));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Organization details")
    public Organization getById(@PathVariable Long id) {
        return organizationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update organization")
    public Organization update(@PathVariable Long id, @Valid @RequestBody OrganizationRequest req) {
        Organization org = getById(id);
        apply(org, req);
        return organizationRepository.save(org);
    }

    private void apply(Organization org, OrganizationRequest req) {
        org.setName(req.name().trim());
        org.setTaxIdGstin(req.taxIdGstin());
        org.setEmail(req.email());
        org.setPhone(req.phone());
        org.setAddress(req.address());
        if (req.currencyCode() != null && !req.currencyCode().isBlank()) {
            org.setCurrencyCode(req.currencyCode().trim().toUpperCase());
        }
    }
}
