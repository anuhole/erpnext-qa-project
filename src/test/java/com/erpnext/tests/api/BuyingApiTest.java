package com.erpnext.tests.api;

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

/** Automated API test coverage for ERPNext Buying module (TC_BUY_01 through TC_BUY_10). */
@Epic("ERPNext")
@Feature("Buying Module API")
public class BuyingApiTest extends BaseApiTest {
    private String itemCode;
    private String warehouse;
    private String supplierName;
    private String draftPurchaseOrderName;
    private String submittedPurchaseOrderName;

    @BeforeClass(alwaysRun = true)
    public void setUpBuyingData() {
        this.itemCode = ensureItem("API-BUY-ITEM-001", "API Buying Test Item", true);
        this.warehouse = getOrCreateLeafWarehouse(null, "API Buying WH");
    }

    @Test(priority = 1, groups = {"api", "buying", "smoke", "regression"},
            description = "TC_BUY_01 [Positive]: Create Supplier with valid data")
    @Story("TC_BUY_01 - Create Supplier with valid data")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_BUY_01_CreateSupplierValid() {
        String candidateName = "API Test Supplier " + runId;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplier_name", candidateName);
        payload.put("supplier_group", resolveSupplierGroup());
        payload.put("supplier_type", "Company");

        ErpNextResponse response = api().createResource("Supplier", payload);
        assertStatus(response, 200, "TC_BUY_01");

        String createdName = response.data().path("name").asText("");
        Assert.assertEquals(createdName, candidateName,
                "TC_BUY_01: Created Supplier data.name should match supplier_name.");
        this.supplierName = createdName;
    }

    @Test(priority = 2, groups = {"api", "buying", "regression"},
            description = "TC_BUY_02 [Negative]: Create Supplier without supplier_name")
    @Story("TC_BUY_02 - Supplier missing mandatory name")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_BUY_02_CreateSupplierWithoutName() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplier_group", resolveSupplierGroup());

        ErpNextResponse response = api().createResource("Supplier", payload);
        assertStatusIn(response, "TC_BUY_02", 417, 400);
        assertErrorMentions(response, "TC_BUY_02", "supplier_name", "supplier name", "mandatory", "required");
    }

    @Test(priority = 3, groups = {"api", "buying", "smoke", "regression"},
            description = "TC_BUY_03 [Positive]: Create Material Request (Purchase)")
    @Story("TC_BUY_03 - Create Material Request (Purchase)")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_BUY_03_CreateMaterialRequestPurchase() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 10);
        itemRow.put("schedule_date", futureDate);
        itemRow.put("warehouse", warehouse);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("material_request_type", "Purchase");
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("schedule_date", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Material Request", payload);
        assertStatus(response, 200, "TC_BUY_03");

        JsonNode data = response.data();
        Assert.assertFalse(data.path("name").asText("").isBlank(),
                "TC_BUY_03: Material Request name should be returned.");
        Assert.assertEquals(data.path("docstatus").asInt(-1), 0,
                "TC_BUY_03: Material Request should be created in Draft (0).");
        Assert.assertEquals(data.path("material_request_type").asText(), "Purchase",
                "TC_BUY_03: material_request_type should be 'Purchase'.");
    }

    @Test(priority = 4, dependsOnMethods = {"testTC_BUY_01_CreateSupplierValid"},
            groups = {"api", "buying", "smoke", "regression"},
            description = "TC_BUY_04 [Positive]: Create Purchase Order with valid data")
    @Story("TC_BUY_04 - Create Purchase Order with valid data")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_BUY_04_CreatePurchaseOrderValid() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 10);
        itemRow.put("rate", 50);
        itemRow.put("schedule_date", futureDate);
        itemRow.put("warehouse", warehouse);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplier", supplierName);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("schedule_date", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Purchase Order", payload);
        assertStatus(response, 200, "TC_BUY_04");

        JsonNode data = response.data();
        this.draftPurchaseOrderName = data.path("name").asText("");
        Assert.assertFalse(draftPurchaseOrderName.isBlank(),
                "TC_BUY_04: Purchase Order name should be returned.");
        Assert.assertEquals(data.path("docstatus").asInt(-1), 0,
                "TC_BUY_04: Purchase Order should be created in Draft (0).");
        Assert.assertEquals(parseDouble(data.path("total")), 500.0, AMOUNT_DELTA,
                "TC_BUY_04: Purchase Order total should equal 500.");
        Assert.assertEquals(parseDouble(data.path("grand_total")), 500.0, AMOUNT_DELTA,
                "TC_BUY_04: Purchase Order grand_total should equal 500.");
    }

    @Test(priority = 5, dependsOnMethods = {"testTC_BUY_01_CreateSupplierValid"},
            groups = {"api", "buying", "regression"},
            description = "TC_BUY_05 [Negative]: Create Purchase Order without items")
    @Story("TC_BUY_05 - Purchase Order without items")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_BUY_05_CreatePurchaseOrderWithoutItems() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplier", supplierName);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("schedule_date", futureDate);
        payload.put("items", List.of());

        ErpNextResponse response = api().createResource("Purchase Order", payload);
        assertStatus(response, 417, "TC_BUY_05");
        assertErrorMentions(response, "TC_BUY_05", "items", "empty", "mandatory", "required");
    }

    @Test(priority = 6, groups = {"api", "buying", "regression"},
            description = "TC_BUY_06 [Negative]: Create Purchase Order for non-existent supplier")
    @Story("TC_BUY_06 - Purchase Order with invalid supplier")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_BUY_06_CreatePurchaseOrderInvalidSupplier() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 1);
        itemRow.put("rate", 50);
        itemRow.put("schedule_date", futureDate);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplier", "NoSuchSupplier999");
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("schedule_date", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Purchase Order", payload);
        assertStatus(response, 417, "TC_BUY_06");
        assertErrorMentions(response, "TC_BUY_06", "NoSuchSupplier999", "supplier", "not found", "could not find");
    }

    @Test(priority = 7, dependsOnMethods = {"testTC_BUY_01_CreateSupplierValid"},
            groups = {"api", "buying", "regression"},
            description = "TC_BUY_07 [Boundary]: Purchase Order with zero quantity and negative rate")
    @Story("TC_BUY_07 - Purchase Order zero qty and negative rate")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_BUY_07_PurchaseOrderZeroQtyNegativeRate() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 0);
        itemRow.put("rate", -50);
        itemRow.put("schedule_date", futureDate);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplier", supplierName);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("schedule_date", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Purchase Order", payload);
        Assert.assertNotEquals(response.statusCode(), 500,
                "TC_BUY_07: Must not return HTTP 500. Response: " + response);
        assertStatus(response, 417, "TC_BUY_07");
        assertErrorMentions(response, "TC_BUY_07", "qty", "quantity", "rate", "zero", "negative", "greater than");
    }

    @Test(priority = 8, dependsOnMethods = {"testTC_BUY_04_CreatePurchaseOrderValid"},
            groups = {"api", "buying", "smoke", "regression"},
            description = "TC_BUY_08 [Workflow]: Submit Purchase Order")
    @Story("TC_BUY_08 - Submit Purchase Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_BUY_08_SubmitPurchaseOrder() {
        ErpNextResponse submitResp = api().submitDoc("Purchase Order", draftPurchaseOrderName);
        assertStatus(submitResp, 200, "TC_BUY_08");

        ErpNextResponse getResp = api().getResource("Purchase Order", draftPurchaseOrderName);
        assertStatus(getResp, 200, "TC_BUY_08 (GET after submit)");

        JsonNode data = getResp.data();
        Assert.assertEquals(data.path("docstatus").asInt(-1), 1,
                "TC_BUY_08: Submitted Purchase Order docstatus should be 1.");
        Assert.assertEquals(data.path("status").asText(), "To Receive and Bill",
                "TC_BUY_08: Submitted Purchase Order status should be 'To Receive and Bill'.");
        this.submittedPurchaseOrderName = draftPurchaseOrderName;
    }

    @Test(priority = 9, dependsOnMethods = {"testTC_BUY_08_SubmitPurchaseOrder"},
            groups = {"api", "buying", "regression"},
            description = "TC_BUY_09 [Workflow]: Make Purchase Receipt from Purchase Order")
    @Story("TC_BUY_09 - Make Purchase Receipt from Purchase Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_BUY_09_MakePurchaseReceiptFromPurchaseOrder() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("source_name", submittedPurchaseOrderName);

        ErpNextResponse response = api().callMethodPost(
                "erpnext.buying.doctype.purchase_order.purchase_order.make_purchase_receipt", payload);
        assertStatus(response, 200, "TC_BUY_09");

        JsonNode mapped = response.message();
        Assert.assertEquals(mapped.path("doctype").asText(), "Purchase Receipt",
                "TC_BUY_09: Mapped doc should be a Purchase Receipt.");
        Assert.assertEquals(mapped.path("docstatus").asInt(-1), 0,
                "TC_BUY_09: Mapped Purchase Receipt should be Draft (0).");
        Assert.assertEquals(mapped.path("supplier").asText(), supplierName,
                "TC_BUY_09: Purchase Receipt supplier should match Purchase Order.");
        JsonNode items = mapped.path("items");
        Assert.assertTrue(items.isArray() && !items.isEmpty(),
                "TC_BUY_09: Mapped Purchase Receipt should contain items.");
        Assert.assertEquals(items.get(0).path("item_code").asText(), itemCode,
                "TC_BUY_09: Purchase Receipt item_code should match Purchase Order.");
        Assert.assertEquals(items.get(0).path("purchase_order").asText(), submittedPurchaseOrderName,
                "TC_BUY_09: Purchase Receipt item should link back to Purchase Order.");
    }

    @Test(priority = 10, dependsOnMethods = {"testTC_BUY_08_SubmitPurchaseOrder"},
            groups = {"api", "buying", "regression"},
            description = "TC_BUY_10 [Workflow]: Make Purchase Invoice from Purchase Order")
    @Story("TC_BUY_10 - Make Purchase Invoice from Purchase Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_BUY_10_MakePurchaseInvoiceFromPurchaseOrder() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("source_name", submittedPurchaseOrderName);

        ErpNextResponse response = api().callMethodPost(
                "erpnext.buying.doctype.purchase_order.purchase_order.make_purchase_invoice", payload);
        assertStatus(response, 200, "TC_BUY_10");

        JsonNode mapped = response.message();
        Assert.assertEquals(mapped.path("doctype").asText(), "Purchase Invoice",
                "TC_BUY_10: Mapped doc should be a Purchase Invoice.");
        Assert.assertEquals(mapped.path("docstatus").asInt(-1), 0,
                "TC_BUY_10: Mapped Purchase Invoice should be Draft (0).");
        Assert.assertEquals(mapped.path("supplier").asText(), supplierName,
                "TC_BUY_10: Purchase Invoice supplier should match Purchase Order.");
        JsonNode items = mapped.path("items");
        Assert.assertTrue(items.isArray() && !items.isEmpty(),
                "TC_BUY_10: Mapped Purchase Invoice should contain items.");
        Assert.assertEquals(items.get(0).path("item_code").asText(), itemCode,
                "TC_BUY_10: Purchase Invoice item_code should match Purchase Order.");
        Assert.assertEquals(parseDouble(items.get(0).path("qty")), 10.0, QTY_DELTA,
                "TC_BUY_10: Purchase Invoice item qty should match Purchase Order.");
        Assert.assertEquals(parseDouble(mapped.path("total")), 500.0, AMOUNT_DELTA,
                "TC_BUY_10: Purchase Invoice total should match Purchase Order.");
    }
}
