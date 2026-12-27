package com.pos.automation.inventory;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InventorySupplierPoTransferAutomationTest extends BaseApiAutomationTest {

    @Test
    void inventoryMovementsCountsPurchaseOrdersAndStockTransfersFlow() throws Exception {
        String id = uid();
        MvcResult prodRes = apiPost("/products", Map.of(
                "name", "InvProd " + id,
                "sku", "INV-" + id,
                "price", 20.00,
                "costPrice", 10.00,
                "stockQuantity", 5,
                "lowStockThreshold", 10
        )).andExpect(status().isCreated()).andReturn();
        long prodId = readJson(prodRes).get("id").asLong();

        apiGet("/inventory").andExpect(status().isOk());
        apiGet("/inventory/low-stock").andExpect(status().isOk());
        apiGet("/inventory/out-of-stock").andExpect(status().isOk());
        apiGet("/inventory/expiring?days=30").andExpect(status().isOk());
        apiGet("/inventory/products/" + prodId).andExpect(status().isOk());

        apiPost("/inventory/stock-in", Map.of("productId", prodId, "storeId", 1, "quantity", 15, "reason", "Opening"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(20));

        apiPost("/inventory/stock-out", Map.of("productId", prodId, "storeId", 1, "quantity", 2, "reason", "Sample"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(18));

        apiPost("/inventory/adjustments", Map.of("productId", prodId, "storeId", 1, "quantity", -1, "reason", "Damaged"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(17));

        apiGet("/inventory/movements?productId=" + prodId).andExpect(status().isOk());
        apiGet("/inventory/valuation").andExpect(status().isOk());

        MvcResult countRes = apiPost("/inventory/counts", Map.of(
                "storeId", 1,
                "notes", "Audit " + id,
                "items", List.of(Map.of("productId", prodId, "countedQuantity", 16))
        )).andExpect(status().isCreated()).andReturn();
        long countId = readJson(countRes).get("id").asLong();

        apiPost("/inventory/counts/" + countId + "/complete", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Supplier + PO + Goods Receipt
        MvcResult supRes = apiPost("/suppliers", Map.of("name", "Supplier " + id, "phone", "9876543210"))
                .andExpect(status().isCreated()).andReturn();
        long supId = readJson(supRes).get("id").asLong();

        MvcResult poRes = apiPost("/purchase-orders", Map.of(
                "supplierId", supId,
                "storeId", 1,
                "items", List.of(Map.of("productId", prodId, "quantity", 10, "unitCost", 9.50))
        )).andExpect(status().isCreated()).andReturn();
        long poId = readJson(poRes).get("id").asLong();

        apiPost("/purchase-orders/" + poId + "/approve", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        apiPost("/purchase-orders/" + poId + "/receive", Map.of(
                "notes", "Received all",
                "items", List.of(Map.of("productId", prodId, "receivedQuantity", 10))
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        apiGet("/purchase-orders/" + poId + "/receipts")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // Stock Transfer workflow
        MvcResult trfRes = apiPost("/stock-transfers", Map.of(
                "fromStoreId", 1,
                "toStoreId", 2,
                "items", List.of(Map.of("productId", prodId, "quantity", 4))
        )).andExpect(status().isCreated()).andReturn();
        long trfId = readJson(trfRes).get("id").asLong();

        apiPost("/stock-transfers/" + trfId + "/approve", null).andExpect(jsonPath("$.status").value("APPROVED"));
        apiPost("/stock-transfers/" + trfId + "/dispatch", null).andExpect(jsonPath("$.status").value("DISPATCHED"));
        apiPost("/stock-transfers/" + trfId + "/receive", null).andExpect(jsonPath("$.status").value("RECEIVED"));
    }
}
