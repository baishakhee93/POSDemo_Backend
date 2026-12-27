package com.pos.automation.analytics;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DashboardReportsAutomationTest extends BaseApiAutomationTest {

    @Test
    void allDashboardAndReportEndpointsRespondSuccessfully() throws Exception {
        for (String path : new String[]{
                "/dashboard/summary",
                "/dashboard/sales",
                "/dashboard/revenue",
                "/dashboard/top-products",
                "/dashboard/stock-alerts",
                "/dashboard/store-performance",
                "/dashboard/cashiers",
                "/dashboard/recent-transactions",
                "/reports/daily-summary",
                "/reports/low-stock",
                "/reports/daily-sales",
                "/reports/weekly-sales",
                "/reports/monthly-sales",
                "/reports/annual-sales",
                "/reports/product-sales",
                "/reports/category-sales",
                "/reports/store-sales",
                "/reports/cashier-sales",
                "/reports/inventory",
                "/reports/stock-movements",
                "/reports/purchases",
                "/reports/profit-loss",
                "/reports/tax",
                "/reports/gst",
                "/reports/expenses",
                "/reports/payments",
                "/reports/returns",
                "/reports/export"
        }) {
            apiGet(path).andExpect(status().isOk());
        }
    }
}
