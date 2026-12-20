package com.erpnext.tests.selling;

import com.erpnext.base.BaseTest;
import org.testng.Assert;
import org.testng.annotations.Test;

public class SalesOrderTest extends BaseTest {
    @Test(groups = {"selling"})
    public void testQuotationToSalesInvoiceFlow() {
        stockEntryPage().createMaterialReceipt("Stores - C", "Test Item", "2", "1000");
        quotationPage().createQuotation("Test Customer", "Test Item", "2", "1000");
        quotationPage().submit();
        quotationPage().makeSalesOrder();
        salesOrderPage().setDeliveryDateAndSave("2026-12-25");
        salesOrderPage().submit();
        salesOrderPage().makeDeliveryNote();
        deliveryNotePage().saveAndSubmit();
        deliveryNotePage().makeSalesInvoice();
        salesInvoicePage().submitInvoice();
        Assert.assertEquals(salesInvoicePage().getStatus(), "Unpaid",
                "Expected final Sales Invoice to be Unpaid.");
    }

    @Test(groups = {"selling"})
    public void testDirectSalesOrderCreation() {
        salesOrderPage().createOrder("Test Customer", "2026-12-25", "Test Item", "1", "250");
        salesOrderPage().submit();
        Assert.assertEquals(salesOrderPage().getStatus(), "To Deliver and Bill");
    }
}
