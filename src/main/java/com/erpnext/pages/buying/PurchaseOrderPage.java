package com.erpnext.pages.buying;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Purchase Order. */
public class PurchaseOrderPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public PurchaseOrderPage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createOrder(String supplier, String requiredByDate, String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Purchase Order");
        form.selectLinkField("supplier", supplier);
        form.setDate("schedule_date", requiredByDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.setCellValue("items", 0, "rate", rate);
        form.clickSave();
    }
    public void setSupplierAndSave(String supplier) { form.selectLinkField("supplier", supplier); form.clickSave(); }
    public void submit() { form.clickSubmit(); }
    public void makePurchaseReceipt() { form.clickCreateOption("Purchase Receipt"); }
    public String getStatus() { return form.getStatusPill(); }
}
