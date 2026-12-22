package com.erpnext.pages.buying;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Purchase Receipt. */
public class PurchaseReceiptPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public PurchaseReceiptPage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
        this.childTable = new ChildTableComponent(page);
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

    public void updateItemQtyAndSubmit(String partialQty) {
        childTable.setCellValue("items", 0, "qty", partialQty);
        form.clickSave();
        form.clickSubmit();
    }

    public void attemptOverReceiptSubmit(String exceededQty) {
        childTable.setCellValue("items", 0, "qty", exceededQty);
        form.clickSave();
        if (form.isPrimaryActionText("Submit")) {
            form.attemptSubmit();
        }
    }

    public void saveAndSubmit() { form.clickSave(); form.clickSubmit(); }
    public void makePurchaseInvoice() { form.clickCreateOption("Purchase Invoice"); }
    public String getStatus() { return form.getStatusPill(); }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString();
    }

    public String getErrorDialogText() {
        page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").first().waitFor();
        return page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").first().innerText();
    }
}
