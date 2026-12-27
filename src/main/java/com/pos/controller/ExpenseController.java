package com.pos.controller;

import com.pos.entity.Expense;
import com.pos.entity.ExpenseCategory;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.ExpenseCategoryRepository;
import com.pos.repository.ExpenseRepository;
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
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Expenses", description = "Store expense tracking and approval")
public class ExpenseController {

    private final ExpenseRepository expenseRepository;
    private final ExpenseCategoryRepository categoryRepository;

    public record ExpenseRequest(
            Long storeId,
            Long categoryId,
            @NotBlank String title,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            LocalDate expenseDate,
            String notes
    ) {}

    public ExpenseController(ExpenseRepository expenseRepository, ExpenseCategoryRepository categoryRepository) {
        this.expenseRepository = expenseRepository;
        this.categoryRepository = categoryRepository;
    }

    @GetMapping("/expenses")
    @Operation(summary = "Expense list")
    public List<Expense> list() {
        return expenseRepository.findAll();
    }

    @PostMapping("/expenses")
    @Operation(summary = "Add expense")
    public ResponseEntity<Expense> create(@Valid @RequestBody ExpenseRequest req) {
        Expense e = new Expense();
        apply(e, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseRepository.save(e));
    }

    @PutMapping("/expenses/{id}")
    @Operation(summary = "Update expense")
    public Expense update(@PathVariable Long id, @Valid @RequestBody ExpenseRequest req) {
        Expense e = findExpense(id);
        apply(e, req);
        return expenseRepository.save(e);
    }

    @DeleteMapping("/expenses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove draft expense")
    public void delete(@PathVariable Long id) {
        Expense e = findExpense(id);
        if (!"DRAFT".equals(e.getStatus())) {
            throw new BadRequestException("Only draft expenses can be deleted");
        }
        expenseRepository.delete(e);
    }

    @GetMapping("/expense-categories")
    @Operation(summary = "Expense categories")
    public List<ExpenseCategory> categories() {
        return categoryRepository.findAll();
    }

    @PostMapping("/expenses/{id}/approve")
    @Operation(summary = "Approve expense")
    public Expense approve(@PathVariable Long id) {
        Expense e = findExpense(id);
        e.setStatus("APPROVED");
        return expenseRepository.save(e);
    }

    private Expense findExpense(Long id) {
        return expenseRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + id));
    }

    private void apply(Expense e, ExpenseRequest req) {
        e.setStoreId(req.storeId());
        e.setCategoryId(req.categoryId());
        e.setTitle(req.title().trim());
        e.setAmount(req.amount());
        if (req.expenseDate() != null) e.setExpenseDate(req.expenseDate());
        e.setNotes(req.notes());
    }
}
