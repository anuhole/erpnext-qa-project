package com.erpnext.tests.api;

import com.erpnext.api.ErpNextApiClient;
import com.erpnext.api.ErpNextResponse;
import com.fasterxml.jackson.databind.JsonNode;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Automated API test coverage for ERPNext Stock module (TC_STK_01 through TC_STK_10). */
@Epic("ERPNext")
@Feature("Stock Module API")
public class StockApiTest extends BaseApiTest {
    private String itemCode;
    private String warehouseBaseName;
    private String parentWarehouse;
    private String testWarehouse;
    private String secondWarehouse;
    private String materialReceiptName;

    @BeforeClass(alwaysRun = true)
    public void setUpStockData() {
        // Fresh stock item per run ensures stock balance starts strictly at 0.
        this.itemCode = ensureItem("API-STK-ITEM-" + runId, "API Stock Test Item " + runId, true);
        this.warehouseBaseName = "API Test WH " + runId;
        this.parentWarehouse = findParentWarehouse();
        this.secondWarehouse = getOrCreateLeafWarehouse(null, "API Stock Target WH");
    }

    @Test(priority = 1, groups = {"api", "stock", "smoke", "regression"},
            description = "TC_STK_01 [Positive]: Create Warehouse with valid data")
    @Story("TC_STK_01 - Create Warehouse with valid data")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_01_CreateWarehouseValid() {
        Map<String, Object> payload = buildWarehousePayload();
        ErpNextResponse response = api().createResource("Warehouse", payload);
        assertStatus(response, 200, "TC_STK_01");

        String expectedName = warehouseBaseName + " - " + companyAbbr;
        String createdName = response.data().path("name").asText("");
        Assert.assertEquals(createdName, expectedName,
                "TC_STK_01: Warehouse name should be '<warehouse_name> - <company_abbr>'.");
        this.testWarehouse = createdName;
    }

    @Test(priority = 2, dependsOnMethods = {"testTC_STK_01_CreateWarehouseValid"},
            groups = {"api", "stock", "regression"},
            description = "TC_STK_02 [Negative]: Create duplicate Warehouse")
    @Story("TC_STK_02 - Duplicate Warehouse rejected")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STK_02_CreateDuplicateWarehouse() {
        Map<String, Object> payload = buildWarehousePayload();
        ErpNextResponse response = api().createResource("Warehouse", payload);
        assertStatusIn(response, "TC_STK_02", 409, 417);
        assertErrorMentions(response, "TC_STK_02", "duplicate", "already exists", "warehouse");
    }

    @Test(priority = 3, dependsOnMethods = {"testTC_STK_01_CreateWarehouseValid"},
            groups = {"api", "stock", "smoke", "regression"},
            description = "TC_STK_03 [Positive]: Create Stock Entry (Material Receipt) in Draft")
    @Story("TC_STK_03 - Create Material Receipt Stock Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_03_CreateMaterialReceiptDraft() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("t_warehouse", testWarehouse);
        itemRow.put("qty", 50);
        itemRow.put("basic_rate", 100);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stock_entry_type", "Material Receipt");
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Stock Entry", payload);
        assertStatus(response, 200, "TC_STK_03");

        JsonNode data = response.data();
        this.materialReceiptName = data.path("name").asText("");
        Assert.assertFalse(materialReceiptName.isBlank(), "TC_STK_03: Stock Entry name should be returned.");
        Assert.assertEquals(data.path("docstatus").asInt(-1), 0, "TC_STK_03: Stock Entry should be in Draft (0).");

        double draftBalance = getStockBalance(itemCode, testWarehouse);
        Assert.assertEquals(draftBalance, 0.0, QTY_DELTA,
                "TC_STK_03: Draft Material Receipt must not change stock balance.");
    }

    @Test(priority = 4, groups = {"api", "stock", "regression"},
            description = "TC_STK_04 [Negative]: Material Receipt without target warehouse")
    @Story("TC_STK_04 - Material Receipt missing target warehouse")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STK_04_MaterialReceiptWithoutTargetWarehouse() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 50);
        itemRow.put("basic_rate", 100);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stock_entry_type", "Material Receipt");
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Stock Entry", payload);
        assertStatus(response, 417, "TC_STK_04");
        assertErrorMentions(response, "TC_STK_04", "target warehouse", "warehouse", "mandatory", "required");
    }

    @Test(priority = 5, dependsOnMethods = {"testTC_STK_03_CreateMaterialReceiptDraft"},
            groups = {"api", "stock", "smoke", "regression"},
            description = "TC_STK_05 [Workflow]: Submit Stock Entry and verify stock increases")
    @Story("TC_STK_05 - Submit Material Receipt and verify stock increase")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_05_SubmitStockEntryAndVerifyIncrease() {
        ErpNextResponse submitResp = api().submitDoc("Stock Entry", materialReceiptName);
        assertStatus(submitResp, 200, "TC_STK_05");

        ErpNextResponse getResp = api().getResource("Stock Entry", materialReceiptName);
        assertStatus(getResp, 200, "TC_STK_05 (GET after submit)");
        Assert.assertEquals(getResp.data().path("docstatus").asInt(-1), 1,
                "TC_STK_05: Submitted Stock Entry docstatus should be 1.");

        double balanceAfter = getStockBalance(itemCode, testWarehouse);
        Assert.assertEquals(balanceAfter, 50.0, QTY_DELTA,
                "TC_STK_05: Stock balance of " + itemCode + " in " + testWarehouse + " should increase to 50.");
    }

    @Test(priority = 6, dependsOnMethods = {"testTC_STK_05_SubmitStockEntryAndVerifyIncrease"},
            groups = {"api", "stock", "regression"},
            description = "TC_STK_06 [Positive]: Get stock balance of item in warehouse")
    @Story("TC_STK_06 - Get stock balance via API method")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_STK_06_GetStockBalance() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("item_code", itemCode);
        params.put("warehouse", testWarehouse);

        ErpNextResponse response = api().callMethodGet("erpnext.stock.utils.get_stock_balance", params);
        assertStatus(response, 200, "TC_STK_06");
        Assert.assertEquals(parseDouble(response.message()), 50.0, QTY_DELTA,
                "TC_STK_06: get_stock_balance should return 50.");
    }

    @Test(priority = 7, dependsOnMethods = {"testTC_STK_05_SubmitStockEntryAndVerifyIncrease"},
            groups = {"api", "stock", "regression"},
            description = "TC_STK_07 [Positive]: Verify Stock Ledger Entry created for Material Receipt")
    @Story("TC_STK_07 - Verify Stock Ledger Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_07_VerifyStockLedgerEntryCreated() {
        String filters = "[[\"voucher_no\",\"=\",\"" + ErpNextApiClient.escapeJson(materialReceiptName) + "\"]]";
        String fields = "[\"item_code\",\"warehouse\",\"actual_qty\"]";

        ErpNextResponse response = api().listResources("Stock Ledger Entry", filters, fields, 10);
        assertStatus(response, 200, "TC_STK_07");

        JsonNode data = response.data();
        Assert.assertTrue(data.isArray() && data.size() == 1,
                "TC_STK_07: Expected exactly 1 Stock Ledger Entry for " + materialReceiptName + ", got: " + data);
        JsonNode entry = data.get(0);
        Assert.assertEquals(entry.path("item_code").asText(), itemCode, "TC_STK_07: Unexpected item_code in SLE.");
        Assert.assertEquals(entry.path("warehouse").asText(), testWarehouse, "TC_STK_07: Unexpected warehouse in SLE.");
        Assert.assertEquals(parseDouble(entry.path("actual_qty")), 50.0, QTY_DELTA,
                "TC_STK_07: Expected actual_qty = +50 in SLE.");
    }

    @Test(priority = 8, dependsOnMethods = {"testTC_STK_05_SubmitStockEntryAndVerifyIncrease"},
            groups = {"api", "stock", "regression"},
            description = "TC_STK_08 [Negative]: Material Issue more than available stock")
    @Story("TC_STK_08 - Block Material Issue exceeding stock")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_08_MaterialIssueMoreThanAvailableStock() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("s_warehouse", testWarehouse);
        itemRow.put("qty", 9999);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stock_entry_type", "Material Issue");
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("items", List.of(itemRow));

        ErpNextResponse createResp = api().createResource("Stock Entry", payload);
        assertStatus(createResp, 200, "TC_STK_08 (create draft Material Issue)");
        String issueName = createResp.data().path("name").asText("");
        try {
            ErpNextResponse submitResp = api().submitDoc("Stock Entry", issueName);
            if (submitResp.isOk()) {
                LOG.warn("TC_STK_08: Submit succeeded; verify 'allow_negative_stock' is disabled in Stock Settings.");
                cancelQuietly("Stock Entry", issueName);
            }
            assertStatus(submitResp, 417, "TC_STK_08 (submit excessive Material Issue)");
            assertErrorMentions(submitResp, "TC_STK_08",
                    "insufficient", "negative", "units of", "needed in");
        } finally {
            deleteQuietly("Stock Entry", issueName);
        }
    }

    @Test(priority = 9, dependsOnMethods = {"testTC_STK_05_SubmitStockEntryAndVerifyIncrease"},
            groups = {"api", "stock", "regression"},
            description = "TC_STK_09 [Workflow]: Material Transfer between warehouses")
    @Story("TC_STK_09 - Material Transfer between warehouses")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_09_MaterialTransferBetweenWarehouses() {
        Assert.assertNotEquals(testWarehouse, secondWarehouse,
                "TC_STK_09: Source and target warehouses must be distinct.");
        double sourceBefore = getStockBalance(itemCode, testWarehouse);
        double targetBefore = getStockBalance(itemCode, secondWarehouse);

        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("s_warehouse", testWarehouse);
        itemRow.put("t_warehouse", secondWarehouse);
        itemRow.put("qty", 10);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stock_entry_type", "Material Transfer");
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("items", List.of(itemRow));

        ErpNextResponse createResp = api().createResource("Stock Entry", payload);
        assertStatus(createResp, 200, "TC_STK_09 (create transfer)");
        String transferName = createResp.data().path("name").asText("");
        boolean transferSubmitted = false;
        try {
            ErpNextResponse submitResp = api().submitDoc("Stock Entry", transferName);
            assertStatus(submitResp, 200, "TC_STK_09 (submit transfer)");
            transferSubmitted = true;

            double sourceAfter = getStockBalance(itemCode, testWarehouse);
            double targetAfter = getStockBalance(itemCode, secondWarehouse);
            Assert.assertEquals(sourceAfter, sourceBefore - 10.0, QTY_DELTA,
                    "TC_STK_09: Source warehouse balance should reduce by 10.");
            Assert.assertEquals(targetAfter, targetBefore + 10.0, QTY_DELTA,
                    "TC_STK_09: Target warehouse balance should increase by 10.");
        } finally {
            // Reverse the transfer so TC_STK_10 can cleanly cancel the original Material Receipt of 50.
            if (transferSubmitted) {
                cancelQuietly("Stock Entry", transferName);
            } else {
                deleteQuietly("Stock Entry", transferName);
            }
        }
    }

    @Test(priority = 10, dependsOnMethods = {"testTC_STK_05_SubmitStockEntryAndVerifyIncrease"},
            groups = {"api", "stock", "regression"},
            description = "TC_STK_10 [Workflow]: Cancel submitted Stock Entry and verify reversal")
    @Story("TC_STK_10 - Cancel Stock Entry and verify balance reversal")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_STK_10_CancelStockEntryAndVerifyReversal() {
        double balanceBeforeCancel = getStockBalance(itemCode, testWarehouse);

        ErpNextResponse cancelResp = api().cancelDoc("Stock Entry", materialReceiptName);
        assertStatus(cancelResp, 200, "TC_STK_10");

        ErpNextResponse getResp = api().getResource("Stock Entry", materialReceiptName);
        assertStatus(getResp, 200, "TC_STK_10 (GET after cancel)");
        Assert.assertEquals(getResp.data().path("docstatus").asInt(-1), 2,
                "TC_STK_10: Cancelled Stock Entry docstatus should be 2.");

        double balanceAfterCancel = getStockBalance(itemCode, testWarehouse);
        Assert.assertEquals(balanceAfterCancel, balanceBeforeCancel - 50.0, QTY_DELTA,
                "TC_STK_10: Stock balance should reverse by 50 after cancelling Material Receipt.");
    }

    private Map<String, Object> buildWarehousePayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("warehouse_name", warehouseBaseName);
        payload.put("company", company);
        if (parentWarehouse != null) {
            payload.put("parent_warehouse", parentWarehouse);
        }
        return payload;
    }
}
