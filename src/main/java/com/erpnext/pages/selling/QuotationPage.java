package com.erpnext.pages.selling;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Quotation. */
public class QuotationPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public QuotationPage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createQuotation(String customer, String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Quotation");
        form.selectLinkField("party_name", customer);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) childTable.setCellValue("items", 0, "rate", rate);
        form.clickSave();
    }
    public void submit() { form.clickSubmit(); }
    public void makeSalesOrder() { form.clickCreateOption("Sales Order"); }
    public String getStatus() { return form.getStatusPill(); }

    public void attemptCreateQuotationWithInvalidCustomer(String invalidCustomer) {
        awesomebar.openNewDoc("Quotation");
        form.fillField("party_name", invalidCustomer);
        form.attemptSave();
    }

    public String getErrorDialogText() { return form.getErrorDialogText(); }
}
