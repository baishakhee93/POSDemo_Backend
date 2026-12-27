package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Expense;
import com.pos.exception.BadRequestException;
import com.pos.repository.ExpenseCategoryRepository;
import com.pos.repository.ExpenseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseControllerTest {

    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseCategoryRepository categoryRepository;

    @InjectMocks
    private ExpenseController controller;

    @Test
    void approveExpenseAndPreventDeletingApprovedExpense() {
        Expense e = new Expense();
        e.setTitle("Power");
        e.setAmount(new BigDecimal("100.00"));
        e.setStatus("DRAFT");

        when(expenseRepository.save(any(Expense.class))).thenReturn(e);
        when(expenseRepository.findById(1L)).thenReturn(Optional.of(e));

        var created = controller.create(new ExpenseController.ExpenseRequest(1L, 1L, "Power", new BigDecimal("100.00"), LocalDate.now(), null));
        assertThat(created.getStatusCode().value()).isEqualTo(201);

        Expense approved = controller.approve(1L);
        assertThat(approved.getStatus()).isEqualTo("APPROVED");

        assertThatThrownBy(() -> controller.delete(1L)).isInstanceOf(BadRequestException.class);
    }
}
