package com.erpnext.tests.buying;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.erpnext.base.BaseTest;
import com.erpnext.config.ConfigReader;
import com.erpnext.pages.buying.BuyingWorkspacePage;
import com.erpnext.pages.buying.RequestForQuotationPage;
import com.erpnext.pages.buying.SupplierPage;
import com.erpnext.utils.JsonDataReader;
import com.erpnext.utils.WaitUtils;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;

@Epic("ERPNext")
@Feature("Buying Module")
public class BuyingModuleTest extends BaseTest {
    private static final String DATA_FILE = "buying_data.json";
    private static final double DELTA = 0.05;

    private BuyingDataSeeder seeder;
    private String supplier;
    private String item1;
    private String item2;
    private String warehouse;
    private String futureDate;
    private Map<String, String> defaults;

    private SupplierPage supplierPage() { return new SupplierPage(getPage()); }
    private RequestForQuotationPage rfqPage() { return new RequestForQuotationPage(getPage()); }
    private BuyingWorkspacePage workspacePage() { return new BuyingWorkspacePage(getPage()); }

    @BeforeMethod(alwaysRun = true)
    public void seedMasterData() {
        seeder = new BuyingDataSeeder(getPage());
        defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        supplier = seeder.ensureSupplier(defaults.get("supplier"), defaults.get("supplierGroup"), defaults.get("supplierType"));
        item1 = seeder.ensureItem(defaults.get("itemCode"), defaults.get("itemName"), defaults.get("itemGroup"), defaults.get("uom"));
        item2 = seeder.ensureItem(defaults.get("secondItemCode"), defaults.get("itemName"), defaults.get("itemGroup"), defaults.get("uom"));
        warehouse = seeder.findDefaultWarehouse();
        futureDate = LocalDate.now().plusDays(7).toString();
    }

    @DataProvider(name = "purchaseOrderJsonData")
    public Object[][] purchaseOrderJsonData() {
        return JsonDataReader.getArrayDataProvider(DATA_FILE, "dataDrivenOrders");
    }

    // ==================== 1. UI & MASTER DATA (TC 001 - 004) ====================

    @Test(groups = {"buying", "smoke"}, description = "TC_BUY_001: Verify Buying workspace loads with core links")
    @Severity(SeverityLevel.MINOR)
    public void tc001_VerifyBuyingWorkspaceUI() {
        long loadTime = workspacePage().openAndMeasureLoadTime();
        Assert.assertTrue(workspacePage().areCoreNavigationLinksVisible(), "Core Buying links should be visible.");
        Assert.assertTrue(loadTime <= 20000, "Workspace load exceeded 20s: " + loadTime + "ms");
    }

        @Test(groups = {"buying", "smoke"}, description = "TC_BUY_002: Create a valid Supplier master record")
        @Severity(SeverityLevel.CRITICAL)
        public void tc002_CreateValidSupplier() {
        String name = "Apex Supplier " + System.currentTimeMillis();
        String group = seeder.resolveLeaf("Supplier Group", defaults.get("supplierGroup"));
        supplierPage().createSupplier(name, group, defaults.get("supplierType"));

        getPage().waitForFunction("n => window.cur_frm && window.cur_frm.doctype === 'Supplier' && !window.cur_frm.is_new() && window.cur_frm.doc.supplier_name === n", name);
        Assert.assertEquals(supplierPage().getSupplierNameValue(), name, "Supplier name should match after save.");
        }

        @Test(groups = {"buying", "regression"}, description = "TC_BUY_003: Prevent creating Supplier with blank name")
        @Severity(SeverityLevel.NORMAL)
        public void tc003_CreateSupplierBlankNameBlocked() {
        supplierPage().attemptCreateSupplier("");
        boolean blocked = supplierPage().isErrorDialogVisible()
                || getPage().url().contains("new-supplier");
        Assert.assertTrue(blocked, "Blank supplier name should not be allowed to save.");
        }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_004: Disabled Supplier is hidden on Purchase Order")
    @Severity(SeverityLevel.NORMAL)
    public void tc004_DisabledSupplierBlockedOnPO() {
        String disabledSup = "Disabled-Sup-" + System.currentTimeMillis();
        seeder.post("Supplier", Map.of("supplier_name", disabledSup, "supplier_type", "Company", "disabled", 1));

        purchaseOrderPage().openNewPurchaseOrderAndTypeSupplier(disabledSup);
        Assert.assertFalse(purchaseOrderPage().isSupplierPresentInDropdown(disabledSup), "Disabled supplier must not appear.");
    }

    // ==================== 2. MATERIAL REQUEST & RFQ (TC 005 - 009) ====================

    @Test(groups = {"buying", "smoke"}, description = "TC_BUY_005: Create and submit Purchase Material Request")
    @Severity(SeverityLevel.CRITICAL)
    public void tc005_CreateAndSubmitMaterialRequest() {
        materialRequestPage().createMaterialRequest("Purchase", futureDate, item1, "10", warehouse);
        materialRequestPage().submit();
        Assert.assertEquals(materialRequestPage().getStatus(), "Pending");
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_006: Reject Material Request with no items")
    @Severity(SeverityLevel.NORMAL)
    public void tc006_MaterialRequestEmptyItemsBlocked() {
        materialRequestPage().attemptSaveWithoutItem(futureDate);
        String err = materialRequestPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(err.contains("item") || err.contains("mandatory") || err.contains("missing"));
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_007: Cancel a submitted Material Request")
    @Severity(SeverityLevel.NORMAL)
    public void tc007_CancelMaterialRequest() {
        materialRequestPage().createMaterialRequest("Purchase", futureDate, item1, "5", warehouse);
        materialRequestPage().submit();
        materialRequestPage().cancelRequest();
        Assert.assertEquals(materialRequestPage().getStatus(), "Cancelled");
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_008: Convert Material Request to Purchase Order")
    @Severity(SeverityLevel.CRITICAL)
    public void tc008_ConvertMaterialRequestToPO() {
        materialRequestPage().createMaterialRequest("Purchase", futureDate, item1, "10", warehouse);
        materialRequestPage().submit();
        materialRequestPage().makePurchaseOrder();
        purchaseOrderPage().setSupplierAndSave(supplier);
        purchaseOrderPage().submit();
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Receive and Bill");
    }

        @Test(groups = {"buying", "regression"}, description = "TC_BUY_009: Create RFQ and submit Supplier Quotation")
        @Severity(SeverityLevel.NORMAL)
        public void tc009_RfqToSupplierQuotation() {
        rfqPage().createRfq(supplier, futureDate, item1, "20", warehouse);
        rfqPage().submit();
        rfqPage().makeSupplierQuotationAndSubmit(supplier, "450");
        Assert.assertEquals(rfqPage().getCurrentDocGrandTotal(), 9000.0, DELTA);
        }

    // ==================== 3. PURCHASE ORDER FLOWS (TC 010 - 016) ====================

    @Test(groups = {"buying", "smoke"}, description = "TC_BUY_010: Create and submit Direct Purchase Order")
    @Severity(SeverityLevel.CRITICAL)
    public void tc010_CreateAndSubmitPurchaseOrder() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "20", "450", warehouse);
        Assert.assertEquals(purchaseOrderPage().getGrandTotalValue(), 9000.0, DELTA);
        purchaseOrderPage().submit();
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Receive and Bill");
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_011: Multi-Item PO calculates combined Grand Total")
    @Severity(SeverityLevel.NORMAL)
    public void tc011_MultiItemPurchaseOrderTotal() {
        purchaseOrderPage().createMultiItemOrder(supplier, futureDate, item1, "10", "450", item2, "5", "200", warehouse);
        Assert.assertEquals(purchaseOrderPage().getGrandTotalValue(), 5500.0, DELTA);
        purchaseOrderPage().submit();
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Receive and Bill");
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_012: Reject PO missing Supplier and Required Date")
    @Severity(SeverityLevel.NORMAL)
    public void tc012_PurchaseOrderMissingMandatoryFields() {
        purchaseOrderPage().attemptSaveWithoutSupplierAndDate(item1, "5");
        String err = purchaseOrderPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(err.contains("supplier") || err.contains("mandatory") || err.contains("missing"));
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_013: Reject PO with Zero quantity")
    @Severity(SeverityLevel.NORMAL)
    public void tc013_PurchaseOrderZeroQuantityBlocked() {
        purchaseOrderPage().attemptSubmitWithZeroQty(supplier, futureDate, item1, "450", warehouse);
        Assert.assertFalse(purchaseOrderPage().getErrorDialogText().isBlank());
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_014: Reject PO with past Required By date")
    @Severity(SeverityLevel.NORMAL)
    public void tc014_PurchaseOrderPastDateBlocked() {
        purchaseOrderPage().attemptSaveWithPastRequiredDate(supplier, "2020-01-01", item1, "5", "450", warehouse);
        String err = purchaseOrderPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(err.contains("date") || err.contains("before") || err.contains("past"));
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_015: Cancel a submitted Purchase Order")
    @Severity(SeverityLevel.NORMAL)
    public void tc015_CancelPurchaseOrder() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "5", "450", warehouse);
        purchaseOrderPage().submit();
        purchaseOrderPage().cancelOrder();
        Assert.assertEquals(purchaseOrderPage().getStatus(), "Cancelled");
    }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_016: Amend and resubmit a cancelled Purchase Order")
    @Severity(SeverityLevel.NORMAL)
    public void tc016_AmendAndResubmitPurchaseOrder() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "5", "450", warehouse);
        purchaseOrderPage().submit();
        purchaseOrderPage().cancelOrder();
        purchaseOrderPage().amendAndResubmitOrder("8");
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Receive and Bill");
        Assert.assertTrue(purchaseOrderPage().getDocumentName().endsWith("-1"));
    }

    // ==================== 4. RECEIPT, INVOICE & PAYMENT (TC 017 - 023) ====================

    @Test(groups = {"buying", "smoke"}, description = "TC_BUY_017: Full Purchase Receipt updates PO to To Bill")
    @Severity(SeverityLevel.CRITICAL)
    public void tc017_FullPurchaseReceiptFromPO() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "10", "450", warehouse);
        purchaseOrderPage().submit();
        String poName = purchaseOrderPage().getDocumentName();

        purchaseOrderPage().makePurchaseReceipt();
        purchaseReceiptPage().saveAndSubmit();
        Assert.assertEquals(purchaseReceiptPage().getStatus(), "To Bill");

        openDoc("purchase-order", poName);
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Bill");
    }

        @Test(groups = {"buying", "regression"}, description = "TC_BUY_018: Partial Receipt keeps PO open for remaining qty")
        @Severity(SeverityLevel.NORMAL)
        public void tc018_PartialPurchaseReceiptFromPO() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "10", "450", warehouse);
        purchaseOrderPage().submit();
        String poName = purchaseOrderPage().getDocumentName();

        purchaseOrderPage().makePurchaseReceipt();
        setFirstItemQty("4");
        purchaseReceiptPage().saveAndSubmit();
        Assert.assertEquals(purchaseReceiptPage().getStatus(), "To Bill");

        openDoc("purchase-order", poName);
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Receive and Bill");
        }

        @Test(groups = {"buying", "regression"}, description = "TC_BUY_019: Block Over-Receipt exceeding PO quantity")
        @Severity(SeverityLevel.NORMAL)
        public void tc019_OverReceiptBlocked() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "10", "450", warehouse);
        purchaseOrderPage().submit();
        purchaseOrderPage().makePurchaseReceipt();
        setFirstItemQty("15");
        saveAndAttemptSubmit();

        String err = purchaseReceiptPage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(err.contains("limit") || err.contains("exceed") || err.contains("over"));
        }

    @Test(groups = {"buying", "regression"}, description = "TC_BUY_020: Create standalone Direct Purchase Receipt")
    @Severity(SeverityLevel.NORMAL)
    public void tc020_StandaloneDirectPurchaseReceipt() {
        purchaseReceiptPage().createPurchaseReceipt(supplier, item1, "5", "450", warehouse);
        Assert.assertEquals(purchaseReceiptPage().getStatus(), "To Bill");
    }

    @Test(groups = {"buying", "smoke"}, description = "TC_BUY_021: Complete Procure-to-Pay (PO -> PR -> PI)")
    @Severity(SeverityLevel.CRITICAL)
    public void tc021_CompleteProcureToPayCycle() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "10", "450", warehouse);
        purchaseOrderPage().submit();
        String poName = purchaseOrderPage().getDocumentName();

        purchaseOrderPage().makePurchaseReceipt();
        purchaseReceiptPage().saveAndSubmit();
        String prName = purchaseReceiptPage().getDocumentName();

        purchaseReceiptPage().makePurchaseInvoice();
        purchaseInvoicePage().submitInvoice();
        Assert.assertEquals(purchaseInvoicePage().getStatus(), "Unpaid");

        openDoc("purchase-receipt", prName);
        Assert.assertEquals(purchaseReceiptPage().getStatus(), "Completed");
        openDoc("purchase-order", poName);
        Assert.assertEquals(purchaseOrderPage().getStatus(), "Completed");
    }

        @Test(groups = {"buying", "regression"}, description = "TC_BUY_022: Block Over-Billing exceeding PO quantity")
        @Severity(SeverityLevel.NORMAL)
        public void tc022_OverBillingBlocked() {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, "10", "450", warehouse);
        purchaseOrderPage().submit();
        purchaseOrderPage().makePurchaseInvoice();
        setFirstItemQty("15");
       saveAndAttemptSubmit();

        String err = purchaseInvoicePage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(err.contains("limit") || err.contains("exceed") || err.contains("over"));
        }

        @Test(groups = {"buying", "smoke"}, description = "TC_BUY_023: Payment Entry settles Unpaid Purchase Invoice")
        @Severity(SeverityLevel.CRITICAL)
        public void tc023_PaymentEntrySettlesInvoice() {
        String today = LocalDate.now().toString();
        String mode = seeder.resolveModeOfPayment("Cash", "Bank Draft");

        purchaseInvoicePage().createInvoice(supplier, today, today, item1, "10", "450");
        dismissAnyModal();
        purchaseInvoicePage().submitInvoice();
        String invName = purchaseInvoicePage().getDocumentName();

        purchaseInvoicePage().createPaymentFromInvoice();
        dismissAnyModal();
        paymentEntryPage().saveAndSubmitPayment(mode, "PAY-" + System.currentTimeMillis(), today);
        Assert.assertEquals(paymentEntryPage().getStatus(), "Submitted");

        purchaseInvoicePage().openInvoice(invName);
        Assert.assertEquals(purchaseInvoicePage().getStatus(), "Paid");
        }

    // ==================== 5. DATA-DRIVEN (TC 024 ) ====================

    @Test(groups = {"buying", "regression"}, dataProvider = "purchaseOrderJsonData",
            description = "TC_BUY_024: Data-Driven Purchase Order creation from JSON")
    @Severity(SeverityLevel.NORMAL)
    public void tc024_DataDrivenPurchaseOrder(Map<String, String> row) {
        purchaseOrderPage().createOrder(supplier, futureDate, item1, row.get("qty"), row.get("rate"), warehouse);
        purchaseOrderPage().submit();
        Assert.assertEquals(purchaseOrderPage().getStatus(), row.get("expectedStatus"));
    }


        private void openDoc(String route, String docName) {
                String base = ConfigReader.getBaseUrl().replaceAll("/$", "");
                String encoded = URLEncoder.encode(docName, StandardCharsets.UTF_8).replace("+", "%20");
                getPage().navigate(base + "/app/" + route + "/" + encoded);
                WaitUtils.waitForNetworkIdle(getPage());
        }

        private void setFirstItemQty(String qty) {
        getPage().waitForFunction("() => window.cur_frm && window.cur_frm.doc && window.cur_frm.doc.items && window.cur_frm.doc.items.length > 0");
        getPage().evaluate("q => { const r = window.cur_frm.doc.items[0]; frappe.model.set_value(r.doctype, r.name, 'qty', Number(q)); }", qty);
        getPage().waitForTimeout(500);
        }

        private void saveAndAttemptSubmit() {
        getPage().evaluate("() => window.cur_frm.save('Submit')");
        WaitUtils.waitForNetworkIdle(getPage());
        }

        private void dismissAnyModal() {
        if (getPage().locator(".modal.show:visible button.btn-modal-close").count() > 0) {
                getPage().locator(".modal.show:visible button.btn-modal-close").first().click();
                getPage().waitForTimeout(300);
        } else if (getPage().locator(".modal.show:visible").count() > 0) {
                getPage().keyboard().press("Escape");
                getPage().waitForTimeout(300);
        }
        }

}