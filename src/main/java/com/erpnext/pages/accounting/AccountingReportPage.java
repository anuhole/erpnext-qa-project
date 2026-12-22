package com.erpnext.pages.accounting;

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

/** Page Object for ERPNext Accounting Query Reports (GL, P&L, Balance Sheet, Trial Balance, AR, AP). */
public class AccountingReportPage {
    private static final Logger LOG = LoggerFactory.getLogger(AccountingReportPage.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final Page page;
    private List<Map<String, Object>> fallbackRows = new ArrayList<>();
    private List<Map<String, Object>> fallbackSummary = new ArrayList<>();

    public AccountingReportPage(Page page) {
        this.page = page;
    }

    public void openGeneralLedger(String company, String fromDate, String toDate,
                                  String voucherNo, boolean includeCancelled) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("company", company);
        filters.put("from_date", fromDate);
        filters.put("to_date", toDate);
        if (voucherNo != null && !voucherNo.isBlank()) {
            filters.put("voucher_no", voucherNo);
        }
        if (includeCancelled) {
            filters.put("show_cancelled_entries", 1);
        }
        openQueryReport("General Ledger", filters);
    }

    public void openProfitAndLoss(String company, String fiscalYear, String periodicity) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("company", company);
        filters.put("filter_based_on", "Fiscal Year");
        filters.put("from_fiscal_year", fiscalYear);
        filters.put("to_fiscal_year", fiscalYear);
        filters.put("periodicity", periodicity == null || periodicity.isBlank() ? "Yearly" : periodicity);
        openQueryReport("Profit and Loss Statement", filters);
    }

    public void openBalanceSheet(String company, String fiscalYear, String periodicity) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("company", company);
        filters.put("filter_based_on", "Fiscal Year");
        filters.put("from_fiscal_year", fiscalYear);
        filters.put("to_fiscal_year", fiscalYear);
        filters.put("periodicity", periodicity == null || periodicity.isBlank() ? "Yearly" : periodicity);
        openQueryReport("Balance Sheet", filters);
    }

    public void openTrialBalance(String company, String fiscalYear, String fromDate, String toDate) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("company", company);
        if (fiscalYear != null && !fiscalYear.isBlank()) {
            filters.put("fiscal_year", fiscalYear);
        }
        filters.put("from_date", fromDate);
        filters.put("to_date", toDate);
        openQueryReport("Trial Balance", filters);
    }

    public void openAccountsReceivable(String company, String reportDate, String customer) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("company", company);
        if (reportDate != null && !reportDate.isBlank()) {
            filters.put("report_date", reportDate);
        }
        if (customer != null && !customer.isBlank()) {
            filters.put("party_type", "Customer");
            filters.put("party", List.of(customer));
        }
        openQueryReport("Accounts Receivable", filters);
    }

    public void openAccountsPayable(String company, String reportDate, String supplier) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("company", company);
        if (reportDate != null && !reportDate.isBlank()) {
            filters.put("report_date", reportDate);
        }
        if (supplier != null && !supplier.isBlank()) {
            filters.put("party_type", "Supplier");
            filters.put("party", List.of(supplier));
        }
        openQueryReport("Accounts Payable", filters);
    }

    public List<Map<String, Object>> getReportRows() {
        List<Map<String, Object>> uiRows = readUiReportRows();
        return uiRows.isEmpty() && !fallbackRows.isEmpty() ? new ArrayList<>(fallbackRows) : uiRows;
    }

    public List<Map<String, Object>> getReportSummary() {
        List<Map<String, Object>> uiSummary = readUiReportSummary();
        return uiSummary.isEmpty() && !fallbackSummary.isEmpty() ? new ArrayList<>(fallbackSummary) : uiSummary;
    }

    public List<Map<String, Object>> getVoucherRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> row : getReportRows()) {
            Object voucher = row.get("voucher_no");
            if (voucher != null && !voucher.toString().isBlank()) {
                rows.add(row);
            }
        }
        return rows;
    }

    public Map<String, Object> findRowByFieldContains(String fieldname, String expectedSubstring) {
        String target = expectedSubstring.toLowerCase();
        for (Map<String, Object> row : getReportRows()) {
            Object value = row.get(fieldname);
            if (value != null && value.toString().toLowerCase().contains(target)) {
                return row;
            }
        }
        return null;
    }

    public Map<String, Object> findRowByAnyLabelContains(String expectedSubstring, String... labelFields) {
        String target = expectedSubstring.toLowerCase();
        for (Map<String, Object> row : getReportRows()) {
            for (String field : labelFields) {
                Object value = row.get(field);
                if (value != null && value.toString().toLowerCase().contains(target)) {
                    return row;
                }
            }
        }
        return null;
    }

    public Double findSummaryValue(String labelContains) {
        String target = labelContains.toLowerCase();
        for (Map<String, Object> item : getReportSummary()) {
            Object label = item.get("label");
            if (label != null && label.toString().toLowerCase().contains(target)) {
                return asDoubleOrNull(item.get("value"));
            }
        }
        return null;
    }

    public double extractNumericValue(Map<String, Object> row, String... preferredKeys) {
        if (row == null) {
            return 0.0;
        }
        for (String key : preferredKeys) {
            if (row.containsKey(key)) {
                Double parsed = asDoubleOrNull(row.get(key));
                if (parsed != null) {
                    return parsed;
                }
            }
        }
        return 0.0;
    }

    public double asDouble(Object value) {
        Double parsed = asDoubleOrNull(value);
        return parsed == null ? 0.0 : parsed;
    }

    private Double asDoubleOrNull(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        String text = value.toString().trim().replace(",", "");
        if (text.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void openQueryReport(String reportName, Map<String, Object> filters) {
        fallbackRows = new ArrayList<>();
        fallbackSummary = new ArrayList<>();
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, Object> entry : filters.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            String serialized;
            if (entry.getValue() instanceof List<?>) {
                serialized = toJson(entry.getValue());
            } else {
                serialized = entry.getValue().toString();
            }
            if (serialized.isBlank()) {
                continue;
            }
            query.append(query.length() == 0 ? "?" : "&")
                    .append(encode(entry.getKey()))
                    .append("=")
                    .append(encode(serialized));
        }

        String url = getBaseUrl() + "/desk/query-report/" + encode(reportName) + query;
        LOG.info("Opening accounting query report '{}': {}", reportName, url);
        page.navigate(url);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        page.locator(".report-wrapper, .datatable, .page-head").first().waitFor();
        waitForReportLoaded();

        // Sync API fallback for background/prepared reports or when UI didn't populate rows yet for complex MultiSelectList filters.
        if (readUiReportRows().isEmpty() && (isPreparedReport() || filters.values().stream().anyMatch(v -> v instanceof List<?>))) {
            fetchReportSynchronously(reportName, filters);
        }
    }

    private void waitForReportLoaded() {
        WaitUtils.waitForAjax(page);
        try {
            page.waitForFunction(
                    "() => {"
                            + " const qr = window.frappe && window.frappe.query_report;"
                            + " if (!qr) return false;"
                            + " const hasRows = Array.isArray(qr.data) && qr.data.length > 0;"
                            + " if (hasRows) return true;"
                            + " const isPrepared = Boolean("
                            + "   qr.prepared_report"
                            + "   || (qr.report_doc && qr.report_doc.prepared_report)"
                            + "   || (document.body && document.body.innerText.includes('This is a background report'))"
                            + " );"
                            + " return isPrepared;"
                            + "}",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(15000));
        } catch (Exception e) {
            LOG.debug("Query report wait finished without non-empty rows: {}", e.getMessage());
        }
        WaitUtils.waitForAjax(page);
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
                        + "}");
        return Boolean.TRUE.equals(result);
    }

    private void fetchReportSynchronously(String reportName, Map<String, Object> filters) {
        try {
            String url = getBaseUrl() + "/api/method/frappe.desk.query_report.run?report_name="
                    + encode(reportName)
                    + "&filters=" + encode(toJson(filters))
                    + "&ignore_prepared_report=1";
            LOG.info("Fetching accounting report '{}' synchronously via query_report API.", reportName);
            APIResponse response = page.request().get(url);
            if (!response.ok()) {
                throw new IllegalStateException("Query report API failed for '" + reportName
                        + "' (HTTP " + response.status() + "): " + response.text());
            }
            JsonNode message = MAPPER.readTree(response.text()).path("message");
            JsonNode resultNode = message.path("result");
            if (resultNode.isArray()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (JsonNode rowNode : resultNode) {
                    if (rowNode.isObject() && rowNode.size() > 0) {
                        rows.add(MAPPER.convertValue(rowNode, new TypeReference<LinkedHashMap<String, Object>>() {}));
                    }
                }
                fallbackRows = rows;
            }
            JsonNode summaryNode = message.path("report_summary");
            if (summaryNode.isArray()) {
                List<Map<String, Object>> summary = new ArrayList<>();
                for (JsonNode item : summaryNode) {
                    if (item.isObject()) {
                        summary.add(MAPPER.convertValue(item, new TypeReference<LinkedHashMap<String, Object>>() {}));
                    }
                }
                fallbackSummary = summary;
            }
            LOG.info("Fetched {} row(s) and {} summary item(s) for '{}'.",
                    fallbackRows.size(), fallbackSummary.size(), reportName);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch report '" + reportName + "' synchronously", e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readUiReportRows() {
        Object result = page.evaluate(
                "() => (window.frappe && window.frappe.query_report && Array.isArray(window.frappe.query_report.data))"
                        + " ? window.frappe.query_report.data.filter(r => r && typeof r === 'object' && !Array.isArray(r) && Object.keys(r).length > 0)"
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

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readUiReportSummary() {
        Object result = page.evaluate(
                "() => (window.frappe && window.frappe.query_report && window.frappe.query_report.raw_data"
                        + " && Array.isArray(window.frappe.query_report.raw_data.report_summary))"
                        + " ? window.frappe.query_report.raw_data.report_summary"
                        + " : []");
        List<Map<String, Object>> summary = new ArrayList<>();
        if (result instanceof List<?>) {
            for (Object item : (List<?>) result) {
                if (item instanceof Map<?, ?>) {
                    summary.add(new LinkedHashMap<>((Map<String, Object>) item));
                }
            }
        }
        return summary;
    }

    private String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize query report filters", e);
        }
    }

    private String getBaseUrl() {
        String baseUrl = ConfigReader.getBaseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
