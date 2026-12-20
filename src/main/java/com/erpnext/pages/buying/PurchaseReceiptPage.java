package com.erpnext.pages.buying;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Purchase Receipt. */
public class PurchaseReceiptPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public PurchaseReceiptPage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }

    public void createPurchaseReceipt(String supplier, String itemCode, String qty, String rate, String warehouse) {
        awesomebar.openNewDoc("Purchase Receipt");
        form.selectLinkField("supplier", supplier);
        form.selectLinkField("set_warehouse", warehouse);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) {
            childTable.setCellValue("items", 0, "rate", rate);
        }
        form.clickSave();
        form.clickSubmit();
    }

    public void saveAndSubmit() { form.clickSave(); form.clickSubmit(); }
    public void makePurchaseInvoice() { form.clickCreateOption("Purchase Invoice"); }
    public String getStatus() { return form.getStatusPill(); }
}
