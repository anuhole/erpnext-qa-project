package com.erpnext.tests.accounting;

import com.erpnext.base.BaseTest;
import com.erpnext.utils.JsonDataReader;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Map;

public class SalesInvoiceTest extends BaseTest {
    @DataProvider(name = "salesInvoiceData")
    public Object[][] salesInvoiceData() {
        return JsonDataReader.getArrayDataProvider("accounting_data.json", "salesInvoiceData");
    }

    @Test(groups = {"accounting"}, dataProvider = "salesInvoiceData")
    public void testCreateAndSubmitSalesInvoice(Map<String, String> row) {
        salesInvoicePage().createInvoice(row.get("customer"), row.get("itemCode"), row.get("qty"), row.get("rate"));
        salesInvoicePage().submitInvoice();
        Assert.assertEquals(salesInvoicePage().getStatus(), "Unpaid",
                "Expected submitted Sales Invoice to be Unpaid.");
    }

    @Test(groups = {"accounting"})
    public void testCreatePaymentFromSalesInvoice() {
        salesInvoicePage().createInvoice("Test Customer", "Test Item", "1", "500");
        salesInvoicePage().submitInvoice();
        salesInvoicePage().createPaymentFromInvoice();
        paymentEntryPage().saveAndSubmitPayment("Cash", "REF-001", "2026-12-17");
        Assert.assertEquals(paymentEntryPage().getStatus(), "Submitted",
                "Expected Payment Entry to be Submitted.");
    }
}
