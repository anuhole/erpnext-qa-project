package com.erpnext.tests.selling;

import com.erpnext.base.BaseTest;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.JsonDataReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Map;

/** End-to-end and validation coverage for ERPNext Selling. */
@Epic("ERPNext")
@Feature("Selling Module")
public class SellingModuleTest extends BaseTest {
    private static final Logger LOG = LoggerFactory.getLogger(SellingModuleTest.class);
    private static final String DATA_FILE = "selling_data.json";

    @DataProvider(name = "salesOrderJsonData")
    public Object[][] salesOrderJsonData() {
        return JsonDataReader.getArrayDataProvider(DATA_FILE, "dataDrivenOrders");
    }

    @Test(groups = {"selling", "smoke", "regression"},
            description = "TC_SELLING_001: Create and submit a valid Quotation")
    @Story("TC_SELLING_001 - Quotation happy path")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELLING_001_CreateAndSubmitQuotation() {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "quotationHappyPath");
        LOG.info("Running TC_SELLING_001 with data: {}", data);
        quotationPage().createQuotation(data.get("customer"), data.get("itemCode"),
                data.get("qty"), data.get("rate"));
        quotationPage().submit();
        Assert.assertEquals(quotationPage().getStatus(), data.get("expectedStatus"),
                "TC_SELLING_001: Unexpected submitted Quotation status.");
    }

    @Test(groups = {"selling", "smoke", "regression"},
            description = "TC_SELLING_002: Direct Sales Order creation and submission")
    @Story("TC_SELLING_002 - Direct Sales Order")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELLING_002_DirectSalesOrderCreation() throws InterruptedException {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "directSalesOrder");
        LOG.info("Running TC_SELLING_002 with data: {}", data);
        salesOrderPage().createOrder(data.get("customer"), data.get("deliveryDate"), data.get("itemCode"),
                data.get("qty"), data.get("rate"));
        salesOrderPage().submit();
        Thread.sleep(1000);
        Assert.assertEquals(salesOrderPage().getStatus(), data.get("expectedStatus"),
                "TC_SELLING_002: Unexpected submitted Sales Order status.");
    }

    @Test(groups = {"selling", "smoke", "regression"},
            description = "TC_SELLING_003: Full Quote-to-Invoice workflow")
    @Story("TC_SELLING_003 - Quotation through Sales Invoice")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELLING_003_QuotationToSalesInvoiceE2EFlow() {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "e2eFlow");
        LOG.info("Running TC_SELLING_003 end-to-end flow");
        stockEntryPage().createMaterialReceipt(data.get("warehouse"), data.get("itemCode"),
                data.get("qty"), data.get("rate"));
        quotationPage().createQuotation(data.get("customer"), data.get("itemCode"),
                data.get("qty"), data.get("rate"));
        quotationPage().submit();
        quotationPage().makeSalesOrder();
        salesOrderPage().setDeliveryDateAndSave(data.get("deliveryDate"));
        salesOrderPage().submit();
        salesOrderPage().makeDeliveryNote();
        deliveryNotePage().saveAndSubmit();
        deliveryNotePage().makeSalesInvoice();
        salesInvoicePage().submitInvoice();
        Assert.assertEquals(salesInvoicePage().getStatus(), data.get("expectedFinalStatus"),
                "TC_SELLING_003: Unexpected final Sales Invoice status.");
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_004: Mandatory Customer field validation on Sales Order")
    @Story("TC_SELLING_004 - Missing Customer")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_SELLING_004_SalesOrderMissingCustomerValidation() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        salesOrderPage().attemptSaveWithoutCustomer(defaults.get("deliveryDate"),
                defaults.get("itemCode"), defaults.get("qty"));
        String errorText = salesOrderPage().getErrorDialogText();
        Assert.assertTrue(errorText.toLowerCase().contains("customer"),
                "TC_SELLING_004: Expected mandatory error mentioning Customer, got: " + errorText);
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_005: Mandatory Delivery Date validation on Sales Order")
    @Story("TC_SELLING_005 - Missing Delivery Date")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_005_SalesOrderMissingDeliveryDateValidation() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        salesOrderPage().attemptSaveWithoutDeliveryDate(defaults.get("customer"),
                defaults.get("itemCode"), defaults.get("qty"));
        String errorText = salesOrderPage().getErrorDialogText();
        Assert.assertTrue(errorText.toLowerCase().contains("delivery date"),
                "TC_SELLING_005: Expected mandatory error mentioning Delivery Date, got: " + errorText);
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_006: Zero quantity item should be rejected on Sales Order")
    @Story("TC_SELLING_006 - Reject zero item quantity")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_006_SalesOrderZeroQuantityNegative() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> negative = JsonDataReader.getTestData(DATA_FILE, "negative");
        salesOrderPage().attemptSubmitWithQty(defaults.get("customer"), defaults.get("deliveryDate"),
                defaults.get("itemCode"), negative.get("zeroQty"), defaults.get("rate"));
        String errorText = salesOrderPage().getErrorDialogText();
        Assert.assertFalse(errorText.isBlank(),
                "TC_SELLING_006: Expected a validation error for zero quantity.");
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_007: Non-existent Customer link validation on Quotation")
    @Story("TC_SELLING_007 - Invalid Quotation Customer")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_007_QuotationInvalidCustomerNegative() {
        Map<String, String> negative = JsonDataReader.getTestData(DATA_FILE, "negative");
        quotationPage().attemptCreateQuotationWithInvalidCustomer(negative.get("invalidCustomer"));
        String errorText = quotationPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(errorText.contains("could not find")
                        || errorText.contains("missing")
                        || errorText.contains("customer is required")
                        || errorText.contains("did not match"),
                "TC_SELLING_007: Expected Customer link validation error, got: " + errorText);
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_008: Unauthenticated user cannot access /desk/selling")
    @Story("TC_SELLING_008 - Unauthenticated workspace access")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_008_UnauthorizedAccessToSellingWorkspace() {
        Browser browser = getPage().context().browser();
        try (BrowserContext unauthenticatedContext = browser.newContext()) {
            Page unauthenticatedPage = unauthenticatedContext.newPage();
            unauthenticatedPage.navigate(ConfigReader.getBaseUrl() + "/desk/selling");
            WaitUtils.waitForNetworkIdle(unauthenticatedPage);
            String currentUrl = unauthenticatedPage.url();
            Assert.assertTrue(currentUrl.contains("/login")
                            || unauthenticatedPage.locator("#login_email").isVisible(),
                    "TC_SELLING_008: Expected login redirect, but stayed on " + currentUrl);
        }
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_009: Boundary test for maximum-length Customer name")
    @Story("TC_SELLING_009 - Maximum Customer name length")
    @Severity(SeverityLevel.MINOR)
    public void testTC_SELLING_009_CustomerMaxLengthNameBoundary() {
        Map<String, String> boundary = JsonDataReader.getTestData(DATA_FILE, "boundary");
        int maxLength = Integer.parseInt(boundary.get("maxCustomerNameLength"));
        String prefix = "AUTO-MAX-" + System.currentTimeMillis() + "-";
        String longName = prefix + "A".repeat(Math.max(1, maxLength - prefix.length()));
        customerPage().createCustomer(longName);
        Assert.assertEquals(customerPage().getCustomerNameValue().length(), maxLength,
                "TC_SELLING_009: Expected saved Customer name to have the configured maximum length.");
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_010: Special characters allowed in Customer name")
    @Story("TC_SELLING_010 - Special characters in Customer name")
    @Severity(SeverityLevel.MINOR)
    public void testTC_SELLING_010_CustomerSpecialCharactersBoundary() {
        Map<String, String> boundary = JsonDataReader.getTestData(DATA_FILE, "boundary");
        String uniqueName = "CUST-" + System.currentTimeMillis() + boundary.get("specialCharSuffix");
        customerPage().createCustomer(uniqueName);
        Assert.assertTrue(customerPage().getCustomerNameValue().contains(boundary.get("specialCharSuffix")),
                "TC_SELLING_010: Expected Customer name with special characters to persist.");
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_011: Sales Order accepts valid decimal quantity")
    @Story("TC_SELLING_011 - Decimal Sales Order quantity")
    @Severity(SeverityLevel.MINOR)
    public void testTC_SELLING_011_SalesOrderDecimalQuantityBoundary() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> boundary = JsonDataReader.getTestData(DATA_FILE, "boundary");
        String decimalItemCode = "DEC-ITEM-" + System.currentTimeMillis();
        itemPage().createItem(decimalItemCode, boundary.get("decimalItemGroup"),
                boundary.get("decimalUom"), false);
        salesOrderPage().createOrder(defaults.get("customer"), defaults.get("deliveryDate"),
                decimalItemCode, boundary.get("decimalQty"), defaults.get("rate"));
        Assert.assertEquals(salesOrderPage().getStatus(), "Draft",
                "TC_SELLING_011: Expected Sales Order with decimal quantity to remain Draft.");
        salesOrderPage().createOrder(defaults.get("customer"), defaults.get("deliveryDate"),
                defaults.get("itemCode"), boundary.get("largeQty"), defaults.get("rate"));
        Assert.assertEquals(salesOrderPage().getStatus(), "Draft",
                "TC_SELLING_011: Expected Sales Order with large quantity to remain Draft.");
    }

    @Test(groups = {"selling", "sanity", "regression"},
            description = "TC_SELLING_012: Verify Selling workspace labels and navigation links")
    @Story("TC_SELLING_012 - Selling workspace UI")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_012_SellingWorkspaceUIElements() {
        sellingWorkspacePage().openAndMeasureLoadTime();
        Assert.assertTrue(sellingWorkspacePage().getPageTitleText().contains("Selling"),
                "TC_SELLING_012: Expected page heading to contain Selling.");
        Assert.assertTrue(sellingWorkspacePage().areCoreNavigationLinksVisible(),
                "TC_SELLING_012: One or more Selling navigation links are not visible.");
    }

    @Test(groups = {"selling", "sanity", "regression"},
            description = "TC_SELLING_013: Verify Sales Order button states in Draft and Submitted")
    @Story("TC_SELLING_013 - Sales Order button states")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_013_SalesOrderButtonStates() {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "directSalesOrder");
        salesOrderPage().createOrder(data.get("customer"), data.get("deliveryDate"), data.get("itemCode"),
                data.get("qty"), data.get("rate"));
        Assert.assertTrue(salesOrderPage().isPrimaryActionText("Submit"),
                "TC_SELLING_013: Expected Submit action on saved Draft Sales Order.");
        salesOrderPage().submit();
        Assert.assertTrue(salesOrderPage().isButtonVisible("Create"),
                "TC_SELLING_013: Expected Create action on submitted Sales Order.");
    }

    @Test(groups = {"selling", "regression"}, dataProvider = "salesOrderJsonData",
            description = "TC_SELLING_014: Data-driven Sales Order creation from JSON")
    @Story("TC_SELLING_014 - JSON-driven Sales Orders")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_014_DataDrivenSalesOrderCreation(Map<String, String> row) {
        LOG.info("Running TC_SELLING_014 row: {}", row);
        salesOrderPage().createOrder(row.get("customer"), row.get("deliveryDate"), row.get("itemCode"),
                row.get("qty"), row.get("rate"));
        salesOrderPage().submit();
        Assert.assertEquals(salesOrderPage().getStatus(), row.get("expectedStatus"),
                "TC_SELLING_014: Unexpected status for data row " + row);
    }

    @Test(groups = {"selling", "regression"},
            description = "TC_SELLING_015: Verify XSS and SQL-like input does not execute")
    @Story("TC_SELLING_015 - Customer input security sanity")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_SELLING_015_SecuritySanityXssAndSqlPayload() {
        Map<String, String> security = JsonDataReader.getTestData(DATA_FILE, "security");
        boolean[] alertTriggered = {false};
        getPage().onDialog(dialog -> {
            alertTriggered[0] = true;
            dialog.dismiss();
        });
        String payloadName = "SEC-" + System.currentTimeMillis() + "-"
                + security.get("xssPayload") + " " + security.get("sqlPayload");
        customerPage().attemptCreateCustomer(payloadName);
        customerPage().waitForSaveOrErrorDialog();
        Assert.assertFalse(alertTriggered[0],
                "TC_SELLING_015: JavaScript dialog was triggered by Customer input.");
        Assert.assertFalse(getPage().url().contains("500"),
                "TC_SELLING_015: Server error page displayed for Customer input.");
        if (customerPage().isErrorDialogVisible()) {
            String errorText = customerPage().getErrorDialogText().toLowerCase();
            Assert.assertTrue(errorText.contains("special characters")
                            || errorText.contains("cannot contain"),
                    "TC_SELLING_015: Expected clean validation error for unsafe characters, got: " + errorText);
        } else {
            WaitUtils.waitForFormNotDirty(getPage());
        }
    }

    @Test(groups = {"selling", "sanity"},
            description = "TC_SELLING_016: Verify Selling workspace and Sales Order form load thresholds")
    @Story("TC_SELLING_016 - Selling page performance")
    @Severity(SeverityLevel.MINOR)
    public void testTC_SELLING_016_SellingWorkspaceLoadPerformance() {
        Map<String, String> performance = JsonDataReader.getTestData(DATA_FILE, "performance");
        long workspaceThreshold = Long.parseLong(performance.get("workspaceLoadThresholdMs"));
        long formThreshold = Long.parseLong(performance.get("formLoadThresholdMs"));
        long workspaceLoadTime = sellingWorkspacePage().openAndMeasureLoadTime();
        Assert.assertTrue(workspaceLoadTime <= workspaceThreshold,
                "TC_SELLING_016: Selling workspace took " + workspaceLoadTime
                        + "ms (threshold: " + workspaceThreshold + "ms).");
        long formLoadTime = salesOrderPage().openNewSalesOrderFormAndMeasureLoadTime();
        Assert.assertTrue(formLoadTime <= formThreshold,
                "TC_SELLING_016: Sales Order form took " + formLoadTime
                        + "ms (threshold: " + formThreshold + "ms).");
    }
}
