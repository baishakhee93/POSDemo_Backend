package com.pos.controller;

import com.pos.entity.Supplier;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.SupplierRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/suppliers")
@Tag(name = "Suppliers", description = "Manage product suppliers")
public class SupplierController {

    private final SupplierRepository supplierRepository;

    public record SupplierRequest(
            @NotBlank String name,
            String contactPerson,
            String phone,
            String email,
            String gstin,
            String address
    ) {}

    public SupplierController(SupplierRepository supplierRepository) {
        this.supplierRepository = supplierRepository;
    }

    @GetMapping
    @Operation(summary = "Supplier list")
    public List<Supplier> list() {
        return supplierRepository.findAllByArchivedFalse();
    }

    @PostMapping
    @Operation(summary = "Add supplier")
    public ResponseEntity<Supplier> create(@Valid @RequestBody SupplierRequest req) {
        Supplier s = new Supplier();
        apply(s, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(supplierRepository.save(s));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Supplier details")
    public Supplier getById(@PathVariable Long id) {
        return findSupplier(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update supplier")
    public Supplier update(@PathVariable Long id, @Valid @RequestBody SupplierRequest req) {
        Supplier s = findSupplier(id);
        apply(s, req);
        return supplierRepository.save(s);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Archive supplier")
    public void archive(@PathVariable Long id) {
        Supplier s = findSupplier(id);
        s.setArchived(true);
        supplierRepository.save(s);
    }

    private Supplier findSupplier(Long id) {
        return supplierRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + id));
    }

    private void apply(Supplier s, SupplierRequest req) {
        s.setName(req.name().trim());
        s.setContactPerson(req.contactPerson());
        s.setPhone(req.phone());
        s.setEmail(req.email());
        s.setGstin(req.gstin());
        s.setAddress(req.address());
    }
}
