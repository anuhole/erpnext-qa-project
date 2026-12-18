package com.erpnext.pages.accounting;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Sales Invoice. */
public class SalesInvoicePage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public SalesInvoicePage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createInvoice(String customer, String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Sales Invoice");
        form.selectLinkField("customer", customer);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) childTable.setCellValue("items", 0, "rate", rate);
        form.clickSave();
    }
    public void submitInvoice() {
        if (form.isPrimaryActionText("Save")) {
            form.clickSave();
        }
        form.clickSubmit();
    }
    public String getStatus() { return form.getStatusPill(); }
    public String getGrandTotal() { return form.getFieldValue("grand_total"); }
    public String getInvoiceName() { return form.getFormTitle(); }
    public void createPaymentFromInvoice() { form.clickCreateOption("Payment"); }
}
