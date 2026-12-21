package com.erpnext.tests.stock;

import com.erpnext.base.BaseTest;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.JsonDataReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.options.RequestOptions;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** End-to-end, validation, and report coverage for ERPNext Stock module. */
@Epic("ERPNext")
@Feature("Stock Module")
public class StockModuleTest extends BaseTest {
    private static final Logger LOG = LoggerFactory.getLogger(StockModuleTest.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Object SUPPLIER_LOCK = new Object();
    private static final String DATA_FILE = "stock_data.json";
    private static final double QTY_DELTA = 0.001;

    private String ensureSupplierExists(String supplierName) {
        synchronized (SUPPLIER_LOCK) {
            try {
                JsonNode existing = findSupplier("supplier_name", supplierName);
                if (existing == null) {
                    existing = findSupplier("name", supplierName);
                }
                if (existing != null) {
                    if (existing.path("disabled").asInt(0) == 1) {
                        throw new IllegalStateException("Supplier '" + supplierName + "' exists but is disabled.");
                    }
                    return existing.path("name").asText(supplierName);
                }

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("supplier_name", supplierName);
                payload.put("supplier_type", "Company");
                String supplierGroup = findFirstLeafSupplierGroup();
                if (supplierGroup != null && !supplierGroup.isBlank()) {
                    payload.put("supplier_group", supplierGroup);
                }

                RequestOptions options = RequestOptions.create()
                        .setHeader("Accept", "application/json")
                        .setHeader("Content-Type", "application/json")
                        .setData(MAPPER.writeValueAsString(payload));
                Object csrf = getPage().evaluate("() => window.frappe && window.frappe.csrf_token ? window.frappe.csrf_token : ''");
                if (csrf != null && !csrf.toString().isBlank()) {
                    options.setHeader("X-Frappe-CSRF-Token", csrf.toString());
                }

                String url = getBaseUrl() + "/api/resource/Supplier";
                APIResponse response = getPage().request().post(url, options);
                if (!response.ok()) {
                    throw new IllegalStateException("Failed to create Supplier '" + supplierName
                            + "' (HTTP " + response.status() + "): " + response.text());
                }
                String createdName = MAPPER.readTree(response.text()).path("data").path("name").asText(supplierName);
                LOG.info("Created missing prerequisite Supplier '{}' (doc name '{}')", supplierName, createdName);
                return createdName;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to verify or create Supplier '" + supplierName + "'", e);
            }
        }
    }

    private JsonNode findSupplier(String field, String value) throws Exception {
        String filters = "[[\"" + field + "\",\"=\",\"" + escapeJson(value) + "\"]]";
        String fields = "[\"name\",\"disabled\"]";
        String url = getBaseUrl() + "/api/resource/Supplier?filters=" + encode(filters)
                + "&fields=" + encode(fields) + "&limit_page_length=1";
        APIResponse response = getPage().request().get(url);
        if (!response.ok()) {
            throw new IllegalStateException("Supplier lookup failed (HTTP " + response.status() + "): " + response.text());
        }
        JsonNode data = MAPPER.readTree(response.text()).path("data");
        return data.isArray() && data.size() > 0 ? data.get(0) : null;
    }

    private String findFirstLeafSupplierGroup() throws Exception {
        String filters = "[[\"is_group\",\"=\",0]]";
        String fields = "[\"name\"]";
        String url = getBaseUrl() + "/api/resource/Supplier%20Group?filters=" + encode(filters)
                + "&fields=" + encode(fields) + "&limit_page_length=1";
        APIResponse response = getPage().request().get(url);
        if (!response.ok()) {
            return null;
        }
        JsonNode data = MAPPER.readTree(response.text()).path("data");
        return data.isArray() && data.size() > 0 ? data.get(0).path("name").asText(null) : null;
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

    private String createUniqueStockItem(String tag, Map<String, String> defaults) {
        String itemCode = defaults.get("itemPrefix") + "-" + tag + "-" + System.currentTimeMillis();
        itemPage().createItem(itemCode, defaults.get("itemName") + " " + tag,
                defaults.get("itemGroup"), defaults.get("uom"), true);
        return itemCode;
    }

    private double asDouble(Object value) {
        if (value == null) return 0.0;
        if (value instanceof Number) return ((Number) value).doubleValue();
        try {
            return Double.parseDouble(value.toString().trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_001: Create a valid stock item")
    @Story("TC_STOCK_001 - Create valid stock item")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_001_CreateValidStockItem() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        String itemCode = defaults.get("itemPrefix") + "-001-" + System.currentTimeMillis();
        LOG.info("Running TC_STOCK_001 with itemCode={}", itemCode);
        itemPage().createItem(itemCode, defaults.get("itemName"),
                defaults.get("itemGroup"), defaults.get("uom"), true);
        itemPage().reloadCurrentItem();
        Assert.assertEquals(itemPage().getDocumentName(), itemCode,
                "TC_STOCK_001: Expected reloaded Item document name to match " + itemCode);
        Assert.assertTrue(itemPage().getItemTitle().contains(defaults.get("itemName")),
                "TC_STOCK_001: Expected reloaded Item title to contain " + defaults.get("itemName"));
        Assert.assertTrue(itemPage().isMaintainStockChecked(),
                "TC_STOCK_001: Expected Maintain Stock (is_stock_item) to be enabled.");
        Assert.assertTrue(itemPage().isItemInList(itemCode),
                "TC_STOCK_001: Expected created Item to appear in Item list: " + itemCode);
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_002: Verify validation when creating Item without Item Code")
    @Story("TC_STOCK_002 - Item missing mandatory field")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STOCK_002_CreateItemMissingMandatoryField() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        itemPage().attemptCreateItemWithoutCode(defaults.get("itemGroup"));
        String errorText = itemPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(errorText.contains("item code") || errorText.contains("missing"),
                "TC_STOCK_002: Expected mandatory error for Item Code, got: " + errorText);
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_003: Create a new Warehouse under parent group")
    @Story("TC_STOCK_003 - Create Warehouse")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_003_CreateWarehouse() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        String warehouseName = defaults.get("warehousePrefix") + " " + System.currentTimeMillis();
        String docName = warehousePage().createWarehouse(warehouseName, defaults.get("parentWarehouse"), false);
        Assert.assertTrue(docName.contains(warehouseName),
                "TC_STOCK_003: Expected saved Warehouse name to contain '" + warehouseName + "', got: " + docName);
        Assert.assertEquals(warehousePage().getParentWarehouse(), defaults.get("parentWarehouse"),
                "TC_STOCK_003: Unexpected parent warehouse.");
        Assert.assertTrue(warehousePage().isWarehouseInList(docName),
                "TC_STOCK_003: Expected created Warehouse in Warehouse list: " + docName);
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_004: Create and submit Material Receipt Stock Entry")
    @Story("TC_STOCK_004 - Material Receipt")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_004_StockEntryMaterialReceipt() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "materialReceipt");
        String itemCode = createUniqueStockItem("004", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        double qty = Double.parseDouble(data.get("qty"));
        double before = stockReportPage().getBinStockQty(itemCode, warehouse);
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("qty"), data.get("basicRate"));
        Assert.assertEquals(stockEntryPage().getStatus(), "Submitted",
                "TC_STOCK_004: Expected Material Receipt status to be Submitted.");
        double after = stockReportPage().getBinStockQty(itemCode, warehouse);
        Assert.assertEquals(after - before, qty, QTY_DELTA,
                "TC_STOCK_004: Expected stock qty in " + warehouse + " to increase by " + qty);
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_005: Create and submit Material Issue Stock Entry")
    @Story("TC_STOCK_005 - Material Issue")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_005_StockEntryMaterialIssue() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "materialIssue");
        String itemCode = createUniqueStockItem("005", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("seedQty"), data.get("basicRate"));
        double before = stockReportPage().getBinStockQty(itemCode, warehouse);
        double issueQty = Double.parseDouble(data.get("issueQty"));
        stockEntryPage().createMaterialIssue(warehouse, itemCode, data.get("issueQty"));
        Assert.assertEquals(stockEntryPage().getStatus(), "Submitted",
                "TC_STOCK_005: Expected Material Issue status to be Submitted.");
        double after = stockReportPage().getBinStockQty(itemCode, warehouse);
        Assert.assertEquals(before - after, issueQty, QTY_DELTA,
                "TC_STOCK_005: Expected stock qty in " + warehouse + " to decrease by " + issueQty);
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_006: Transfer stock between two warehouses")
    @Story("TC_STOCK_006 - Material Transfer")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_006_StockEntryMaterialTransfer() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "materialTransfer");
        String itemCode = createUniqueStockItem("006", defaults);
        String source = defaults.get("sourceWarehouse");
        String target = defaults.get("targetWarehouse");
        stockEntryPage().createMaterialReceipt(source, itemCode, data.get("seedQty"), data.get("basicRate"));
        double sourceBefore = stockReportPage().getBinStockQty(itemCode, source);
        double targetBefore = stockReportPage().getBinStockQty(itemCode, target);
        double transferQty = Double.parseDouble(data.get("transferQty"));
        stockEntryPage().createMaterialTransfer(source, target, itemCode, data.get("transferQty"));
        Assert.assertEquals(stockEntryPage().getStatus(), "Submitted",
                "TC_STOCK_006: Expected Material Transfer status to be Submitted.");
        Assert.assertEquals(sourceBefore - stockReportPage().getBinStockQty(itemCode, source), transferQty, QTY_DELTA,
                "TC_STOCK_006: Expected source warehouse qty to decrease by " + transferQty);
        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, target) - targetBefore, transferQty, QTY_DELTA,
                "TC_STOCK_006: Expected target warehouse qty to increase by " + transferQty);
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_007: Block Material Issue when quantity exceeds available stock")
    @Story("TC_STOCK_007 - Insufficient stock validation")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_007_MaterialIssueInsufficientStock() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "insufficientStock");
        String itemCode = createUniqueStockItem("007", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("seedQty"), data.get("basicRate"));
        stockEntryPage().attemptMaterialIssue(warehouse, itemCode, data.get("excessiveQty"));
        String errorText = stockEntryPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(errorText.contains("insufficient")
                        || errorText.contains("negative")
                        || errorText.contains("needed"),
                "TC_STOCK_007: Expected insufficient/negative stock error, got: " + errorText);
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_008: Create and submit Purchase Material Request")
    @Story("TC_STOCK_008 - Purchase Material Request")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STOCK_008_CreateMaterialRequestPurchase() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "materialRequestPurchase");
        String itemCode = createUniqueStockItem("008", defaults);
        materialRequestPage().createMaterialRequest(data.get("purpose"), data.get("requiredByDate"),
                itemCode, data.get("qty"), defaults.get("sourceWarehouse"));
        materialRequestPage().submit();
        Assert.assertEquals(materialRequestPage().getStatus(), data.get("expectedStatus"),
                "TC_STOCK_008: Expected submitted Purchase Material Request status to be Pending.");
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_009: Create and submit Material Transfer Request")
    @Story("TC_STOCK_009 - Material Transfer Request")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STOCK_009_CreateMaterialRequestTransfer() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "materialRequestTransfer");
        String itemCode = createUniqueStockItem("009", defaults);
        materialRequestPage().createMaterialRequest(data.get("purpose"), data.get("requiredByDate"),
                itemCode, data.get("qty"), defaults.get("targetWarehouse"));
        materialRequestPage().submit();
        Assert.assertEquals(materialRequestPage().getStatus(), data.get("expectedStatus"),
                "TC_STOCK_009: Expected submitted Material Transfer Request status to be Pending.");
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_010: Update physical stock count via Stock Reconciliation")
    @Story("TC_STOCK_010 - Stock Reconciliation")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_010_StockReconciliationUpdateQty() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "stockReconciliation");
        String itemCode = createUniqueStockItem("010", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        stockReconciliationPage().createAndSubmitReconciliation(
                data.get("purpose"), itemCode, warehouse, data.get("qty"), data.get("valuationRate"));
        Assert.assertEquals(stockReconciliationPage().getStatus(), "Submitted",
                "TC_STOCK_010: Expected Stock Reconciliation status to be Submitted.");
        double expectedQty = Double.parseDouble(data.get("qty"));
        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, warehouse), expectedQty, QTY_DELTA,
                "TC_STOCK_010: Expected reconciled qty in " + warehouse + " to be " + expectedQty);
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_011: Receive goods from supplier via Purchase Receipt")
    @Story("TC_STOCK_011 - Purchase Receipt")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_011_CreatePurchaseReceipt() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "purchaseReceipt");
        String itemCode = createUniqueStockItem("011", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        double before = stockReportPage().getBinStockQty(itemCode, warehouse);
        double qty = Double.parseDouble(data.get("qty"));
        String supplier = ensureSupplierExists(defaults.get("supplier"));
        purchaseReceiptPage().createPurchaseReceipt(
                supplier, itemCode, data.get("qty"), data.get("rate"), warehouse);
        Assert.assertEquals(purchaseReceiptPage().getStatus(), data.get("expectedStatus"),
                "TC_STOCK_011: Expected submitted Purchase Receipt status to be To Bill.");
        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, warehouse) - before, qty, QTY_DELTA,
                "TC_STOCK_011: Expected stock qty in " + warehouse + " to increase by " + qty);
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_012: Ship goods to customer via Delivery Note")
    @Story("TC_STOCK_012 - Delivery Note")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_012_CreateDeliveryNote() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "deliveryNote");
        String itemCode = createUniqueStockItem("012", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("seedQty"), data.get("seedRate"));
        double before = stockReportPage().getBinStockQty(itemCode, warehouse);
        double qty = Double.parseDouble(data.get("qty"));
        deliveryNotePage().createDeliveryNote(
                defaults.get("customer"), itemCode, data.get("qty"), data.get("rate"), warehouse);
        Assert.assertEquals(deliveryNotePage().getStatus(), data.get("expectedStatus"),
                "TC_STOCK_012: Expected submitted Delivery Note status to be To Bill.");
        Assert.assertEquals(before - stockReportPage().getBinStockQty(itemCode, warehouse), qty, QTY_DELTA,
                "TC_STOCK_012: Expected stock qty in " + warehouse + " to decrease by " + qty);
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_013: Verify Stock Ledger report shows submitted transactions")
    @Story("TC_STOCK_013 - Stock Ledger report")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STOCK_013_VerifyStockLedgerReport() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "reports");
        String itemCode = createUniqueStockItem("013", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        double qty = Double.parseDouble(data.get("seedQty"));
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("seedQty"), data.get("basicRate"));
        String voucherNo = stockEntryPage().getDocumentName();
        stockReportPage().openStockLedger(itemCode, warehouse);
        List<Map<String, Object>> rows = stockReportPage().getReportRows();
        Assert.assertFalse(rows.isEmpty(), "TC_STOCK_013: Expected Stock Ledger rows for " + itemCode);
        Map<String, Object> matchingRow = rows.stream()
                .filter(row -> voucherNo.equals(String.valueOf(row.get("voucher_no"))))
                .findFirst()
                .orElse(null);
        Assert.assertNotNull(matchingRow,
                "TC_STOCK_013: Expected Stock Ledger to contain voucher " + voucherNo);
        Assert.assertEquals(asDouble(matchingRow.get("actual_qty")), qty, QTY_DELTA,
                "TC_STOCK_013: Unexpected actual_qty in Stock Ledger.");
        Assert.assertEquals(asDouble(matchingRow.get("qty_after_transaction")), qty, QTY_DELTA,
                "TC_STOCK_013: Unexpected running balance qty in Stock Ledger.");
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_014: Verify Stock Balance report valuation and quantity")
    @Story("TC_STOCK_014 - Stock Balance report")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STOCK_014_VerifyStockBalanceReport() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "reports");
        String itemCode = createUniqueStockItem("014", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        double expectedQty = Double.parseDouble(data.get("seedQty"));
        double expectedVal = expectedQty * Double.parseDouble(data.get("basicRate"));
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("seedQty"), data.get("basicRate"));
        stockReportPage().openStockBalance(itemCode, warehouse);
        List<Map<String, Object>> rows = stockReportPage().getReportRows();
        Assert.assertFalse(rows.isEmpty(), "TC_STOCK_014: Expected Stock Balance rows for " + itemCode);
        Map<String, Object> row = rows.get(0);
        Assert.assertEquals(asDouble(row.get("bal_qty")), expectedQty, QTY_DELTA,
                "TC_STOCK_014: Unexpected Balance Qty in Stock Balance report.");
        Assert.assertEquals(asDouble(row.get("bal_val")), expectedVal, QTY_DELTA,
                "TC_STOCK_014: Unexpected Balance Value in Stock Balance report.");
    }

    @Test(groups = {"stock", "regression"},
            description = "TC_STOCK_015: Cancel submitted Material Receipt and verify stock reversal")
    @Story("TC_STOCK_015 - Cancel Stock Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_015_CancelStockEntryRevertsStock() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "cancelStockEntry");
        String itemCode = createUniqueStockItem("015", defaults);
        String warehouse = defaults.get("sourceWarehouse");
        double qty = Double.parseDouble(data.get("qty"));
        stockEntryPage().createMaterialReceipt(warehouse, itemCode, data.get("qty"), data.get("basicRate"));
        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, warehouse), qty, QTY_DELTA,
                "TC_STOCK_015: Expected stock qty to be " + qty + " before cancellation.");
        stockEntryPage().cancel();
        Assert.assertEquals(stockEntryPage().getStatus(), "Cancelled",
                "TC_STOCK_015: Expected Stock Entry status to become Cancelled.");
        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, warehouse), 0.0, QTY_DELTA,
                "TC_STOCK_015: Expected stock qty to revert to 0 after cancellation.");
    }

    @Test(groups = {"stock", "smoke", "regression"},
            description = "TC_STOCK_016: End-to-end Material Request to Purchase Receipt, Transfer, and Delivery Note")
    @Story("TC_STOCK_016 - Stock E2E flow")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STOCK_016_MaterialRequestToDeliveryE2EFlow() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "e2eFlow");
        String itemCode = createUniqueStockItem("016", defaults);
        String source = defaults.get("sourceWarehouse");
        String target = defaults.get("targetWarehouse");

        materialRequestPage().createMaterialRequest(data.get("mrPurpose"), data.get("requiredByDate"),
                itemCode, data.get("qty"), source);
        materialRequestPage().submit();
        Assert.assertEquals(materialRequestPage().getStatus(), "Pending",
                "TC_STOCK_016: Expected Material Request status to be Pending.");

        String supplier = ensureSupplierExists(defaults.get("supplier"));
        purchaseReceiptPage().createPurchaseReceipt(
                supplier, itemCode, data.get("qty"), data.get("purchaseRate"), source);
        Assert.assertEquals(purchaseReceiptPage().getStatus(), "To Bill",
                "TC_STOCK_016: Expected Purchase Receipt status to be To Bill.");

        stockEntryPage().createMaterialTransfer(source, target, itemCode, data.get("qty"));
        Assert.assertEquals(stockEntryPage().getStatus(), "Submitted",
                "TC_STOCK_016: Expected Material Transfer status to be Submitted.");

        deliveryNotePage().createDeliveryNote(
                defaults.get("customer"), itemCode, data.get("qty"), data.get("saleRate"), target);
        Assert.assertEquals(deliveryNotePage().getStatus(), "To Bill",
                "TC_STOCK_016: Expected Delivery Note status to be To Bill.");

        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, source), 0.0, QTY_DELTA,
                "TC_STOCK_016: Expected final balance in " + source + " to be 0.");
        Assert.assertEquals(stockReportPage().getBinStockQty(itemCode, target), 0.0, QTY_DELTA,
                "TC_STOCK_016: Expected final balance in " + target + " to be 0.");
    }
}
