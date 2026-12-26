package com.erpnext.tests.buying;

import com.erpnext.base.BaseTest;
import org.testng.Assert;
import org.testng.annotations.Test;

public class PurchaseOrderTest extends BaseTest {
    @Test(groups = {"buying"})
    public void testMaterialRequestToPurchaseInvoiceFlow() {
        materialRequestPage().createPurchaseRequest("2027-01-31", "Test Item", "5");
        materialRequestPage().submit();
        materialRequestPage().makePurchaseOrder();
        purchaseOrderPage().setSupplierAndSave("Test Supplier");
        purchaseOrderPage().submit();
        purchaseOrderPage().makePurchaseReceipt();
        purchaseReceiptPage().saveAndSubmit();
        purchaseReceiptPage().makePurchaseInvoice();
        purchaseInvoicePage().submitInvoice();
        Assert.assertEquals(purchaseInvoicePage().getStatus(), "Unpaid");
    }

    @Test(groups = {"buying"})
    public void testDirectPurchaseOrderCreation() {
        purchaseOrderPage().createOrder("Test Supplier", "2027-01-31", "Test Item", "3", "150");
        purchaseOrderPage().submit();
        Assert.assertEquals(purchaseOrderPage().getStatus(), "To Receive and Bill");
    }
}
