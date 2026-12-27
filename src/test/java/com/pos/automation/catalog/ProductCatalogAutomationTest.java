package com.pos.automation.catalog;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProductCatalogAutomationTest extends BaseApiAutomationTest {

    @Test
    void productCatalogVariantsBarcodesPriceHistoryBulkImportAndExport() throws Exception {
        String id = uid();
        MvcResult prodRes = apiPost("/products", Map.of(
                "name", "AutoProd " + id,
                "sku", "SKU-" + id,
                "barcode", "BC-" + id,
                "price", 12.50,
                "costPrice", 7.00,
                "taxRatePercent", 5.00,
                "stockQuantity", 40,
                "lowStockThreshold", 5,
                "active", true
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long prodId = readJson(prodRes).get("id").asLong();

        apiGet("/products/search?q=AutoProd").andExpect(status().isOk());
        apiGet("/products/sku/SKU-" + id).andExpect(status().isOk());
        apiGet("/products/barcode/BC-" + id).andExpect(status().isOk());

        apiPut("/products/" + prodId + "/price", Map.of("price", 14.00, "reason", "Price hike"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(14.00));

        apiGet("/products/" + prodId + "/price-history")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].newPrice").value(14.00));

        apiPost("/products/" + prodId + "/barcodes", Map.of("barcode", "ALT-" + id, "format", "EAN13", "primary", false))
                .andExpect(status().isCreated());
        apiGet("/products/barcode/ALT-" + id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(prodId));

        apiPost("/products/" + prodId + "/variants", Map.of(
                "variantName", "XL",
                "sku", "SKU-" + id + "-XL",
                "price", 16.00,
                "stockQuantity", 10
        )).andExpect(status().isCreated());
        apiGet("/products/" + prodId + "/variants")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].variantName").value("XL"));

        apiPost("/products/" + prodId + "/images", Map.of("imageUrl", "/api/v1/files/1"))
                .andExpect(status().isOk());

        apiPost("/products/bulk-import", List.of(
                Map.of("name", "Bulk1 " + id, "sku", "B1-" + id, "price", 5.00, "stockQuantity", 10)
        ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.importedCount").value(1));

        apiGet("/products/export")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SKU-" + id)));

        apiDelete("/products/" + prodId).andExpect(status().isNoContent());
    }
}
