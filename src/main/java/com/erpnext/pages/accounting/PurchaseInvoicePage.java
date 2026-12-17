package com.erpnext.pages.accounting;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Purchase Invoice. */
public class PurchaseInvoicePage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public PurchaseInvoicePage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createInvoice(String supplier, String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Purchase Invoice");
        form.selectLinkField("supplier", supplier);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) childTable.setCellValue("items", 0, "rate", rate);
        form.clickSave();
    }
    public void submitInvoice() { form.clickSubmit(); }
    public String getStatus() { return form.getStatusPill(); }
}
