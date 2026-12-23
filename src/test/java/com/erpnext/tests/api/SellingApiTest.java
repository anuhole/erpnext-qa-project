package com.erpnext.tests.api;

import com.erpnext.api.ErpNextResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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

/** Automated API test coverage for ERPNext Selling module (TC_SELL_01 through TC_SELL_10). */
@Epic("ERPNext")
@Feature("Selling Module API")
public class SellingApiTest extends BaseApiTest {
    private String customer;
    private String itemCode;
    private String warehouse;
    private String draftSalesOrderName;
    private String submittedSalesOrderName;
    private JsonNode mappedDeliveryNote;

    @BeforeClass(alwaysRun = true)
    public void setUpSellingData() {
        this.customer = ensureCustomer("API Selling Test Co");
        this.itemCode = ensureItem("API-SELL-ITEM-001", "API Selling Test Item", true);
        this.warehouse = getOrCreateLeafWarehouse(null, "API Selling WH");
    }

    @Test(priority = 1, groups = {"api", "selling", "smoke", "regression"},
            description = "TC_SELL_01 [Positive]: Create Quotation with valid data")
    @Story("TC_SELL_01 - Create Quotation with valid data")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELL_01_CreateQuotationValid() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 2);
        itemRow.put("rate", 100);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("quotation_to", "Customer");
        payload.put("party_name", customer);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("valid_till", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Quotation", payload);
        assertStatus(response, 200, "TC_SELL_01");

        JsonNode data = response.data();
        Assert.assertFalse(data.path("name").asText("").isBlank(), "TC_SELL_01: Quotation name should be returned.");
        Assert.assertEquals(data.path("docstatus").asInt(-1), 0, "TC_SELL_01: Quotation should be created in Draft.");
        Assert.assertEquals(parseDouble(data.path("total")), 200.0, AMOUNT_DELTA,
                "TC_SELL_01: Quotation total should equal 200.");
    }

    @Test(priority = 2, groups = {"api", "selling", "smoke", "regression"},
            description = "TC_SELL_02 [Positive]: Create Sales Order with valid data")
    @Story("TC_SELL_02 - Create Sales Order with valid data")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELL_02_CreateSalesOrderValid() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 5);
        itemRow.put("rate", 100);
        itemRow.put("delivery_date", futureDate);
        itemRow.put("warehouse", warehouse);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customer", customer);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("delivery_date", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Sales Order", payload);
        assertStatus(response, 200, "TC_SELL_02");

        JsonNode data = response.data();
        this.draftSalesOrderName = data.path("name").asText("");
        Assert.assertFalse(draftSalesOrderName.isBlank(), "TC_SELL_02: Sales Order name should be returned.");
        Assert.assertEquals(data.path("docstatus").asInt(-1), 0, "TC_SELL_02: Sales Order should be in Draft (0).");
        Assert.assertEquals(parseDouble(data.path("total")), 500.0, AMOUNT_DELTA,
                "TC_SELL_02: Sales Order total should equal 500.");
        Assert.assertEquals(parseDouble(data.path("grand_total")), 500.0, AMOUNT_DELTA,
                "TC_SELL_02: Sales Order grand_total should equal 500.");
    }

    @Test(priority = 3, groups = {"api", "selling", "regression"},
            description = "TC_SELL_03 [Negative]: Create Sales Order without items")
    @Story("TC_SELL_03 - Sales Order without items")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELL_03_CreateSalesOrderWithoutItems() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customer", customer);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("delivery_date", futureDate);
        payload.put("items", List.of());

        ErpNextResponse response = api().createResource("Sales Order", payload);
        assertStatus(response, 417, "TC_SELL_03");
        assertErrorMentions(response, "TC_SELL_03", "items", "mandatory", "empty", "required");
    }

    @Test(priority = 4, groups = {"api", "selling", "regression"},
            description = "TC_SELL_04 [Negative]: Create Sales Order for non-existent customer")
    @Story("TC_SELL_04 - Sales Order with invalid customer")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELL_04_CreateSalesOrderInvalidCustomer() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 1);
        itemRow.put("rate", 100);
        itemRow.put("delivery_date", futureDate);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customer", "NoSuchCustomer999");
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("delivery_date", futureDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Sales Order", payload);
        assertStatus(response, 417, "TC_SELL_04");
        assertErrorMentions(response, "TC_SELL_04", "NoSuchCustomer999", "customer", "not found", "could not find");
    }

    @Test(priority = 5, groups = {"api", "selling", "regression"},
            description = "TC_SELL_05 [Negative]: Sales Order with delivery date before order date")
    @Story("TC_SELL_05 - Sales Order delivery date before transaction date")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELL_05_SalesOrderDeliveryDateBeforeOrderDate() {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("qty", 1);
        itemRow.put("rate", 100);
        itemRow.put("delivery_date", pastDate);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customer", customer);
        payload.put("company", company);
        payload.put("transaction_date", today);
        payload.put("delivery_date", pastDate);
        payload.put("items", List.of(itemRow));

        ErpNextResponse response = api().createResource("Sales Order", payload);
        assertStatus(response, 417, "TC_SELL_05");
        assertErrorMentions(response, "TC_SELL_05", "delivery date", "before", "cannot be before");
    }

    @Test(priority = 6, groups = {"api", "selling", "regression"},
            description = "TC_SELL_06 [Boundary]: Sales Order with negative and zero quantity")
    @Story("TC_SELL_06 - Sales Order zero/negative quantity")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELL_06_SalesOrderNegativeAndZeroQty() {
        for (int qty : new int[]{-1, 0}) {
            Map<String, Object> itemRow = new LinkedHashMap<>();
            itemRow.put("item_code", itemCode);
            itemRow.put("qty", qty);
            itemRow.put("rate", 100);
            itemRow.put("delivery_date", futureDate);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("customer", customer);
            payload.put("company", company);
            payload.put("transaction_date", today);
            payload.put("delivery_date", futureDate);
            payload.put("items", List.of(itemRow));

            ErpNextResponse response = api().createResource("Sales Order", payload);
            Assert.assertNotEquals(response.statusCode(), 500,
                    "TC_SELL_06 (qty=" + qty + "): Must not return HTTP 500. Response: " + response);
            assertStatus(response, 417, "TC_SELL_06 (qty=" + qty + ")");
            assertErrorMentions(response, "TC_SELL_06 (qty=" + qty + ")",
                    "quantity", "qty", "zero", "negative", "greater than", "grand total", ">= 0");
        }
    }

    @Test(priority = 7, dependsOnMethods = {"testTC_SELL_02_CreateSalesOrderValid"},
            groups = {"api", "selling", "smoke", "regression"},
            description = "TC_SELL_07 [Workflow]: Submit Sales Order")
    @Story("TC_SELL_07 - Submit Sales Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELL_07_SubmitSalesOrder() {
        ErpNextResponse submitResp = api().submitDoc("Sales Order", draftSalesOrderName);
        assertStatus(submitResp, 200, "TC_SELL_07");

        ErpNextResponse getResp = api().getResource("Sales Order", draftSalesOrderName);
        assertStatus(getResp, 200, "TC_SELL_07 (GET after submit)");

        JsonNode data = getResp.data();
        Assert.assertEquals(data.path("docstatus").asInt(-1), 1,
                "TC_SELL_07: Submitted Sales Order docstatus should be 1.");
        Assert.assertEquals(data.path("status").asText(), "To Deliver and Bill",
                "TC_SELL_07: Submitted Sales Order status should be 'To Deliver and Bill'.");
        this.submittedSalesOrderName = draftSalesOrderName;
    }

    @Test(priority = 8, dependsOnMethods = {"testTC_SELL_07_SubmitSalesOrder"},
            groups = {"api", "selling", "regression"},
            description = "TC_SELL_08 [Workflow]: Make Delivery Note from Sales Order")
    @Story("TC_SELL_08 - Make Delivery Note from Sales Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELL_08_MakeDeliveryNoteFromSalesOrder() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("source_name", submittedSalesOrderName);

        ErpNextResponse response = api().callMethodPost(
                "erpnext.selling.doctype.sales_order.sales_order.make_delivery_note", payload);
        assertStatus(response, 200, "TC_SELL_08");

        JsonNode mapped = response.message();
        Assert.assertEquals(mapped.path("doctype").asText(), "Delivery Note",
                "TC_SELL_08: Mapped doc should be a Delivery Note.");
        Assert.assertEquals(mapped.path("docstatus").asInt(-1), 0,
                "TC_SELL_08: Mapped Delivery Note should be Draft (0).");
        Assert.assertEquals(mapped.path("customer").asText(), customer,
                "TC_SELL_08: Delivery Note customer should match Sales Order.");
        JsonNode items = mapped.path("items");
        Assert.assertTrue(items.isArray() && !items.isEmpty(),
                "TC_SELL_08: Mapped Delivery Note should contain items.");
        Assert.assertEquals(items.get(0).path("item_code").asText(), itemCode,
                "TC_SELL_08: Mapped Delivery Note item_code should match Sales Order.");
        Assert.assertEquals(items.get(0).path("against_sales_order").asText(), submittedSalesOrderName,
                "TC_SELL_08: Delivery Note item should link back to Sales Order.");

        this.mappedDeliveryNote = mapped;
    }

    @Test(priority = 9, dependsOnMethods = {"testTC_SELL_07_SubmitSalesOrder"},
            groups = {"api", "selling", "regression"},
            description = "TC_SELL_09 [Workflow]: Make Sales Invoice from Sales Order")
    @Story("TC_SELL_09 - Make Sales Invoice from Sales Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELL_09_MakeSalesInvoiceFromSalesOrder() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("source_name", submittedSalesOrderName);

        ErpNextResponse response = api().callMethodPost(
                "erpnext.selling.doctype.sales_order.sales_order.make_sales_invoice", payload);
        assertStatus(response, 200, "TC_SELL_09");

        JsonNode mapped = response.message();
        Assert.assertEquals(mapped.path("doctype").asText(), "Sales Invoice",
                "TC_SELL_09: Mapped doc should be a Sales Invoice.");
        Assert.assertEquals(mapped.path("docstatus").asInt(-1), 0,
                "TC_SELL_09: Mapped Sales Invoice should be Draft (0).");
        Assert.assertEquals(mapped.path("customer").asText(), customer,
                "TC_SELL_09: Sales Invoice customer should match Sales Order.");
        JsonNode items = mapped.path("items");
        Assert.assertTrue(items.isArray() && !items.isEmpty(),
                "TC_SELL_09: Mapped Sales Invoice should contain items.");
        Assert.assertEquals(items.get(0).path("item_code").asText(), itemCode,
                "TC_SELL_09: Sales Invoice item_code should match Sales Order.");
        Assert.assertEquals(parseDouble(items.get(0).path("qty")), 5.0, QTY_DELTA,
                "TC_SELL_09: Sales Invoice item qty should match Sales Order.");
        Assert.assertEquals(parseDouble(mapped.path("total")), 500.0, AMOUNT_DELTA,
                "TC_SELL_09: Sales Invoice total should match Sales Order.");
    }

    @Test(priority = 10, dependsOnMethods = {"testTC_SELL_08_MakeDeliveryNoteFromSalesOrder"},
            groups = {"api", "selling", "regression"},
            description = "TC_SELL_10 [Negative]: Cancel Sales Order that has a linked Delivery Note")
    @Story("TC_SELL_10 - Block cancelling Sales Order with linked Delivery Note")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELL_10_CancelSalesOrderWithLinkedDeliveryNote() {
        // Ensure sufficient stock exists before submitting the mapped Delivery Note.
        seedStockReceipt(itemCode, warehouse, 10, 100);

        Assert.assertTrue(mappedDeliveryNote instanceof ObjectNode,
                "TC_SELL_10: Expected mapped Delivery Note to be a JSON object.");
        ObjectNode dnDoc = (ObjectNode) mappedDeliveryNote.deepCopy();
        removeNullName(dnDoc);
        dnDoc.put("posting_date", today);
        dnDoc.put("set_warehouse", warehouse);
        JsonNode itemsNode = dnDoc.path("items");
        if (itemsNode.isArray()) {
            ArrayNode itemsArray = (ArrayNode) itemsNode;
            for (JsonNode row : itemsArray) {
                if (row instanceof ObjectNode itemObj) {
                    itemObj.put("warehouse", warehouse);
                }
            }
        }

        ErpNextResponse createDnResp = api().createResource("Delivery Note", dnDoc);
        assertStatus(createDnResp, 200, "TC_SELL_10 (create Delivery Note)");
        String deliveryNoteName = createDnResp.data().path("name").asText("");
        Assert.assertFalse(deliveryNoteName.isBlank(), "TC_SELL_10: Created Delivery Note name should not be blank.");

        ErpNextResponse submitDnResp = api().submitDoc("Delivery Note", deliveryNoteName);
        assertStatus(submitDnResp, 200, "TC_SELL_10 (submit Delivery Note)");

        ErpNextResponse cancelSoResp = api().cancelDoc("Sales Order", submittedSalesOrderName);
        assertStatusIn(cancelSoResp, "TC_SELL_10 (cancel linked Sales Order)", 417, 409);
        assertErrorMentions(cancelSoResp, "TC_SELL_10",
                "cancel", "linked", "linkexistserror", "delivery note");
    }
}
