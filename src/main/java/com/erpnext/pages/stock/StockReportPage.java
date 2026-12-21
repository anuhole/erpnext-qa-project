package com.erpnext.pages.stock;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.fasterxml.jackson.core.type.TypeReference;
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
    private List<Map<String, Object>> fallbackRows = new ArrayList<>();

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
        fallbackRows = new ArrayList<>();
        String url = getBaseUrl() + "/desk/query-report/" + encode(reportName)
                + "?item_code=" + encode(itemCode)
                + "&warehouse=" + encode(warehouse);
        LOG.info("Opening query report '{}': {}", reportName, url);
        page.navigate(url);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        page.locator(".report-wrapper, .datatable, .page-head").first().waitFor();
        waitForReportData(reportName, itemCode, warehouse);
    }

    private void waitForReportData(String reportName, String itemCode, String warehouse) {
        WaitUtils.waitForAjax(page);
        try {
            page.waitForFunction(
                    "() => {"
                            + " const qr = window.frappe && window.frappe.query_report;"
                            + " if (!qr) return false;"
                            + " const hasRows = Array.isArray(qr.data)"
                            + "   && qr.data.some(r => r && typeof r === 'object' && !Array.isArray(r) && r.item_code);"
                            + " if (hasRows) return true;"
                            + " const isBackground = Boolean("
                            + "   qr.prepared_report"
                            + "   || (qr.report_doc && qr.report_doc.prepared_report)"
                            + "   || (document.body && document.body.innerText.includes('This is a background report'))"
                            + "   || Array.from(document.querySelectorAll('button'))"
                            + "        .some(b => b.offsetParent !== null && b.innerText.trim() === 'Generate New Report')"
                            + " );"
                            + " if (!isBackground) return false;"
                            + " const hasFilters = Array.isArray(qr.filters) && qr.filters.length > 0 && typeof qr.get_filter_values === 'function';"
                            + " if (!hasFilters) return false;"
                            + " const fv = qr.get_filter_values(false) || {};"
                            + " const hasVal = v => Array.isArray(v) ? v.length > 0 : Boolean(v);"
                            + " return hasVal(fv.item_code) && hasVal(fv.warehouse);"
                            + " }",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(15000));
        } catch (Exception e) {
            LOG.warn("Report data wait timed out before rows appeared: {}", e.getMessage());
        }

        if (readUiReportRows().isEmpty() && isPreparedReport()) {
            WaitUtils.waitForAjax(page);
            fallbackRows = fetchReportRowsSynchronous(reportName, itemCode, warehouse);
        }
    }

    private boolean isPreparedReport() {
        Object result = page.evaluate(
                "() => {"
                        + " const qr = window.frappe && window.frappe.query_report;"
                        + " return Boolean("
                        + "   (qr && (qr.prepared_report || (qr.report_doc && qr.report_doc.prepared_report)))"
                        + "   || (document.body && document.body.innerText.includes('This is a background report'))"
                        + "   || Array.from(document.querySelectorAll('button'))"
                        + "        .some(b => b.offsetParent !== null && b.innerText.trim() === 'Generate New Report')"
                        + " );"
                        + " }");
        return Boolean.TRUE.equals(result);
    }

    private List<Map<String, Object>> fetchReportRowsSynchronous(String reportName, String itemCode, String warehouse) {
        try {
            Object rawFilters = page.evaluate(
                    "() => { try { const qr = window.frappe && window.frappe.query_report;"
                            + " return qr && typeof qr.get_filter_values === 'function' ? (qr.get_filter_values(false) || {}) : {}; }"
                            + " catch (e) { return {}; } }");
            Map<String, Object> filters = new LinkedHashMap<>();
            if (rawFilters instanceof Map<?, ?>) {
                ((Map<?, ?>) rawFilters).forEach((k, v) -> {
                    if (k != null && v != null) {
                        filters.put(k.toString(), v);
                    }
                });
            }
            if (isBlankOrEmpty(filters.get("item_code"))) {
                filters.put("item_code", itemCode);
            }
            if (isBlankOrEmpty(filters.get("warehouse"))) {
                filters.put("warehouse", warehouse);
            }
            if (isBlankOrEmpty(filters.get("company"))) {
                Object defaultCompany = page.evaluate(
                        "() => (window.frappe && window.frappe.defaults && window.frappe.defaults.get_user_default"
                                + " ? window.frappe.defaults.get_user_default('Company') : '')"
                                + " || (window.frappe && window.frappe.boot && window.frappe.boot.sysdefaults"
                                + " ? window.frappe.boot.sysdefaults.company : '')");
                if (defaultCompany != null && !defaultCompany.toString().isBlank()) {
                    filters.put("company", defaultCompany.toString());
                }
            }

            String filtersJson = MAPPER.writeValueAsString(filters);
            String url = getBaseUrl() + "/api/method/frappe.desk.query_report.run?report_name="
                    + encode(reportName)
                    + "&filters=" + encode(filtersJson)
                    + "&ignore_prepared_report=1";
            LOG.info("Report '{}' is configured as a background report; querying synchronously via API.", reportName);
            APIResponse response = page.request().get(url);
            if (!response.ok()) {
                throw new IllegalStateException("Query report API failed with HTTP " + response.status() + ": " + response.text());
            }
            JsonNode result = MAPPER.readTree(response.text()).path("message").path("result");
            if (!result.isArray()) {
                LOG.warn("Query report '{}' returned no array result: {}", reportName, response.text());
                return new ArrayList<>();
            }
            List<Map<String, Object>> rows = new ArrayList<>();
            for (JsonNode rowNode : result) {
                if (rowNode.isObject() && rowNode.hasNonNull("item_code") && !rowNode.path("item_code").asText().isBlank()) {
                    rows.add(MAPPER.convertValue(rowNode, new TypeReference<LinkedHashMap<String, Object>>() {}));
                }
            }
            LOG.info("Fetched {} row(s) synchronously for prepared report '{}'.", rows.size(), reportName);
            return rows;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch prepared report '" + reportName + "' for " + itemCode + " @ " + warehouse, e);
        }
    }

    private boolean isBlankOrEmpty(Object value) {
        if (value == null) return true;
        if (value instanceof List<?>) return ((List<?>) value).isEmpty();
        return value.toString().isBlank();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readUiReportRows() {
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

    public List<Map<String, Object>> getReportRows() {
        List<Map<String, Object>> uiRows = readUiReportRows();
        return uiRows.isEmpty() && !fallbackRows.isEmpty() ? new ArrayList<>(fallbackRows) : uiRows;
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
