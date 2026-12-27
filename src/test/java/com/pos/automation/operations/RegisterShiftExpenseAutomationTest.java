package com.pos.automation.operations;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RegisterShiftExpenseAutomationTest extends BaseApiAutomationTest {

    @Test
    void registersShiftsCashMovementsAndExpensesAutomation() throws Exception {
        String id = uid();
        MvcResult regRes = apiPost("/registers", Map.of("name", "AutoReg " + id, "storeId", 1, "active", true))
                .andExpect(status().isCreated()).andReturn();
        long regId = readJson(regRes).get("id").asLong();

        MvcResult shiftRes = apiPost("/shifts/open", Map.of(
                "registerId", regId,
                "storeId", 1,
                "cashierUserId", 1,
                "cashierName", "Cashier " + id,
                "openingCash", 500.00
        )).andExpect(status().isCreated()).andReturn();
        long shiftId = readJson(shiftRes).get("id").asLong();

        apiGet("/shifts/current").andExpect(status().isOk());
        apiPost("/shifts/" + shiftId + "/cash-in", Map.of("amount", 100.00, "reason", "Float")).andExpect(status().isOk());
        apiPost("/shifts/" + shiftId + "/cash-out", Map.of("amount", 50.00, "reason", "Payout")).andExpect(status().isOk());
        apiGet("/shifts/" + shiftId + "/transactions").andExpect(status().isOk());

        apiPost("/shifts/" + shiftId + "/close", Map.of("closingCash", 545.00))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        apiGet("/shifts/" + shiftId + "/reconciliation")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variance").value(-5.00));
        apiGet("/shifts/" + shiftId + "/summary").andExpect(status().isOk());

        // Expenses
        apiGet("/expense-categories").andExpect(status().isOk());
        MvcResult expRes = apiPost("/expenses", Map.of(
                "storeId", 1,
                "categoryId", 1,
                "title", "Expense " + id,
                "amount", 75.00,
                "expenseDate", LocalDate.now().toString()
        )).andExpect(status().isCreated()).andReturn();
        long expId = readJson(expRes).get("id").asLong();

        apiPost("/expenses/" + expId + "/approve", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }
}
