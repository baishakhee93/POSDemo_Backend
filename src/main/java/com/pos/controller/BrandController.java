package com.pos.controller;

import com.pos.entity.Brand;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.BrandRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/brands")
@Tag(name = "Brands", description = "Manage product brands")
public class BrandController {

    private final BrandRepository brandRepository;

    public record BrandRequest(@NotBlank String name, String description, Boolean active) {}

    public BrandController(BrandRepository brandRepository) {
        this.brandRepository = brandRepository;
    }

    @GetMapping
    @Operation(summary = "List brands")
    public List<Brand> list() {
        return brandRepository.findAll();
    }

    @PostMapping
    @Operation(summary = "Create brand")
    public ResponseEntity<Brand> create(@Valid @RequestBody BrandRequest req) {
        if (brandRepository.existsByNameIgnoreCase(req.name().trim())) {
            throw new ConflictException("Brand already exists: " + req.name());
        }
        Brand b = new Brand();
        b.setName(req.name().trim());
        b.setDescription(req.description());
        if (req.active() != null) {
            b.setActive(req.active());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(brandRepository.save(b));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update brand")
    public Brand update(@PathVariable Long id, @Valid @RequestBody BrandRequest req) {
        Brand b = brandRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Brand not found: " + id));
        b.setName(req.name().trim());
        b.setDescription(req.description());
        if (req.active() != null) {
            b.setActive(req.active());
        }
        return brandRepository.save(b);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete brand")
    public void delete(@PathVariable Long id) {
        Brand b = brandRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Brand not found: " + id));
        brandRepository.delete(b);
    }
}
