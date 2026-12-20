package com.erpnext.pages.stock;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Page Object for ERPNext Stock Ledger / Stock Balance reports and Bin balance checks. */
public class StockReportPage {
    private static final Logger LOG = LoggerFactory.getLogger(StockReportPage.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final Page page;

    public StockReportPage(Page page) {
        this.page = page;
    }

    public void openStockLedger(String itemCode, String warehouse) {
        openQueryReport("Stock Ledger", itemCode, warehouse);
    }

    public void openStockBalance(String itemCode, String warehouse) {
        openQueryReport("Stock Balance", itemCode, warehouse);
    }

    private void openQueryReport(String reportName, String itemCode, String warehouse) {
        String url = getBaseUrl() + "/desk/query-report/" + encode(reportName)
                + "?item_code=" + encode(itemCode)
                + "&warehouse=" + encode(warehouse);
        LOG.info("Opening query report '{}': {}", reportName, url);
        page.navigate(url);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        page.locator(".report-wrapper, .datatable, .page-head").first().waitFor();
        waitForReportData();
    }

    private void waitForReportData() {
        WaitUtils.waitForAjax(page);
        try {
            page.waitForFunction(
                    "() => window.frappe && window.frappe.query_report && Array.isArray(window.frappe.query_report.data)"
                            + " && window.frappe.query_report.data.some(r => r && typeof r === 'object' && !Array.isArray(r) && r.item_code)",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(15000));
        } catch (Exception e) {
            LOG.warn("Report data wait timed out before rows appeared: {}", e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getReportRows() {
        Object result = page.evaluate(
                "() => (window.frappe && window.frappe.query_report && Array.isArray(window.frappe.query_report.data))"
                        + " ? window.frappe.query_report.data.filter(r => r && typeof r === 'object' && !Array.isArray(r) && r.item_code)"
                        + " : []");
        List<Map<String, Object>> rows = new ArrayList<>();
        if (result instanceof List<?>) {
            for (Object item : (List<?>) result) {
                if (item instanceof Map<?, ?>) {
                    rows.add(new LinkedHashMap<>((Map<String, Object>) item));
                }
            }
        }
        return rows;
    }

    public double getBinStockQty(String itemCode, String warehouse) {
        JsonNode bin = queryBin(itemCode, warehouse);
        return bin == null ? 0.0 : bin.path("actual_qty").asDouble(0.0);
    }

    public double getBinStockValue(String itemCode, String warehouse) {
        JsonNode bin = queryBin(itemCode, warehouse);
        return bin == null ? 0.0 : bin.path("stock_value").asDouble(0.0);
    }

    private JsonNode queryBin(String itemCode, String warehouse) {
        try {
            String filters = "[[\"item_code\",\"=\",\"" + escapeJson(itemCode)
                    + "\"],[\"warehouse\",\"=\",\"" + escapeJson(warehouse) + "\"]]";
            String fields = "[\"actual_qty\",\"stock_value\"]";
            String url = getBaseUrl() + "/api/resource/Bin?filters=" + encode(filters)
                    + "&fields=" + encode(fields);
            APIResponse response = page.request().get(url);
            if (!response.ok()) {
                throw new IllegalStateException("Bin query failed with HTTP " + response.status() + ": " + response.text());
            }
            JsonNode data = MAPPER.readTree(response.text()).path("data");
            return data.isArray() && data.size() > 0 ? data.get(0) : null;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to query Bin stock for " + itemCode + " @ " + warehouse, e);
        }
    }

    private String getBaseUrl() {
        String baseUrl = ConfigReader.getBaseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
