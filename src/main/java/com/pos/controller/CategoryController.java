package com.pos.controller;

import com.pos.dto.CategoryDtos.CategoryRequest;
import com.pos.dto.CategoryDtos.CategoryResponse;
import com.pos.entity.Category;
import com.pos.repository.CategoryRepository;
import com.pos.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories", description = "Manage POS product categories and hierarchy")
public class CategoryController {

    private final CategoryService categoryService;
    private final CategoryRepository categoryRepository;

    public record CategoryTreeNode(Long id, String name, String description, Long parentId, List<CategoryTreeNode> children) {}

    public CategoryController(CategoryService categoryService, CategoryRepository categoryRepository) {
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
    }

    @GetMapping
    @Operation(summary = "List all categories")
    public List<CategoryResponse> listAll() {
        return categoryService.findAll();
    }

    @GetMapping("/tree")
    @Operation(summary = "Category hierarchy tree")
    public List<CategoryTreeNode> tree() {
        List<Category> all = categoryRepository.findAll();
        Map<Long, List<Category>> byParent = new HashMap<>();
        for (Category c : all) {
            byParent.computeIfAbsent(c.getParentId(), k -> new ArrayList<>()).add(c);
        }
        return buildNodes(null, byParent);
    }

    private List<CategoryTreeNode> buildNodes(Long parentId, Map<Long, List<Category>> byParent) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(c -> new CategoryTreeNode(
                        c.getId(),
                        c.getName(),
                        c.getDescription(),
                        c.getParentId(),
                        buildNodes(c.getId(), byParent)
                ))
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get category by ID")
    public CategoryResponse getById(@PathVariable Long id) {
        return categoryService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Create a category")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoryService.create(request));
    }

    @PostMapping({"/bulk", "/bulk-import"})
    @Operation(summary = "Create multiple categories at a time")
    public ResponseEntity<Map<String, Object>> createBulk(@Valid @RequestBody List<CategoryRequest> requests) {
        List<CategoryResponse> created = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (CategoryRequest req : requests) {
            try {
                created.add(categoryService.create(req));
            } catch (Exception ex) {
                errors.add(req.name() + ": " + ex.getMessage());
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("createdCount", created.size());
        result.put("errorCount", errors.size());
        result.put("errors", errors);
        result.put("categories", created);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a category")
    public CategoryResponse update(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        return categoryService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a category")
    public void delete(@PathVariable Long id) {
        categoryService.delete(id);
    }
}
