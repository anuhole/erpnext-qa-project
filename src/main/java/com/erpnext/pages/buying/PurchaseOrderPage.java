package com.erpnext.pages.buying;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page Object for Purchase Order. */
public class PurchaseOrderPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public PurchaseOrderPage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
        this.childTable = new ChildTableComponent(page);
    }

    public void createOrder(String supplier, String requiredByDate, String itemCode, String qty, String rate,
                            String warehouse) {
        awesomebar.openNewDoc("Purchase Order");
        form.selectLinkField("supplier", supplier);
        form.setDate("schedule_date", requiredByDate);
        if (warehouse != null) {
            form.selectLinkField("set_warehouse", warehouse);
        }
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.setCellValue("items", 0, "rate", rate);
        form.clickSave();
    }

    public void createOrder(String supplier, String requiredByDate, String itemCode, String qty, String rate) {
        createOrder(supplier, requiredByDate, itemCode, qty, rate, null);
    }

    public void createMultiItemOrder(String supplier, String requiredByDate,
                                     String item1, String qty1, String rate1,
                                     String item2, String qty2, String rate2,
                                     String warehouse) {
        awesomebar.openNewDoc("Purchase Order");
        form.selectLinkField("supplier", supplier);
        form.setDate("schedule_date", requiredByDate);
        form.selectLinkField("set_warehouse", warehouse);
        childTable.selectLinkInCell("items", 0, "item_code", item1);
        childTable.setCellValue("items", 0, "qty", qty1);
        childTable.setCellValue("items", 0, "rate", rate1);
        childTable.addRow("items");
        childTable.selectLinkInCell("items", 1, "item_code", item2);
        childTable.setCellValue("items", 1, "qty", qty2);
        childTable.setCellValue("items", 1, "rate", rate2);
        form.clickSave();
    }

    public void setSupplierAndSave(String supplier) {
        form.selectLinkField("supplier", supplier);
        form.clickSave();
    }

    public void setRequiredDateAndSave(String requiredByDate) {
        form.setDate("schedule_date", requiredByDate);
        form.clickSave();
    }

    public void attemptSaveWithoutSupplierAndDate(String itemCode, String qty) {
        awesomebar.openNewDoc("Purchase Order");
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        page.locator("button[data-label='Save']").first().click();
    }

    public void attemptSubmitWithZeroQty(String supplier, String requiredByDate, String itemCode, String rate,
                                         String warehouse) {
        awesomebar.openNewDoc("Purchase Order");
        form.selectLinkField("supplier", supplier);
        form.setDate("schedule_date", requiredByDate);
        form.selectLinkField("set_warehouse", warehouse);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", "0");
        childTable.setCellValue("items", 0, "rate", rate);
        page.locator("button[data-label='Save']").first().click();
    }

    public void attemptSaveWithPastRequiredDate(String supplier, String pastDate, String itemCode, String qty, String rate,
                                              String warehouse) {
        awesomebar.openNewDoc("Purchase Order");
        form.selectLinkField("supplier", supplier);
        form.setDate("schedule_date", pastDate);
        form.selectLinkField("set_warehouse", warehouse);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.setCellValue("items", 0, "rate", rate);
        page.locator("button[data-label='Save']").first().click();
    }

    public void openNewPurchaseOrderAndTypeSupplier(String supplierName) {
        awesomebar.openNewDoc("Purchase Order");
        page.locator("div[data-fieldname='supplier'] input").first().fill(supplierName);
        page.waitForTimeout(800);
    }

    public boolean isSupplierPresentInDropdown(String supplierName) {
        return page.locator("div[data-fieldname='supplier'] ul[role='listbox'] li:has-text('" + supplierName + "')").count() > 0;
    }

    public void cancelOrder() {
        page.locator("button[data-label='Cancel']:visible").first().click();
        Locator confirmButton = page.locator(
                ".modal-dialog:visible button.btn-modal-primary, "
                        + ".modal-dialog:visible button.btn-primary, "
                        + ".modal-dialog:visible button:has-text('Yes')")
                .first();
        confirmButton.waitFor();
        confirmButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);
        page.waitForFunction(
                "() => { const isVisible = el => el.getClientRects().length > 0 && window.getComputedStyle(el).visibility !== 'hidden';"
                        + " const pills = Array.from(document.querySelectorAll('.page-head .page-indicator-pill, .page-head [data-testid=\"page-status\"], .page-head .indicator-pill')).filter(isVisible);"
                        + " return window.cur_frm && window.cur_frm.doc && window.cur_frm.doc.docstatus === 2"
                        + " && pills.length > 0 && pills[0].innerText.trim().includes('Cancelled'); }",
                null,
                new Page.WaitForFunctionOptions().setTimeout(15000));
    }

    public void amendAndResubmitOrder(String updatedQty) {
        page.locator("button[data-label='Amend']:visible").first().click();
        WaitUtils.waitForNetworkIdle(page);
        childTable.setCellValue("items", 0, "qty", updatedQty);
        form.clickSave();
        form.clickSubmit();
    }

    public long openNewPurchaseOrderFormAndMeasureLoadTime() {
        long start = System.currentTimeMillis();
        awesomebar.openNewDoc("Purchase Order");
        WaitUtils.waitForNetworkIdle(page);
        return System.currentTimeMillis() - start;
    }

    public void makePurchaseInvoice() { form.clickCreateOption("Purchase Invoice"); }
    public void submit() { form.clickSubmit(); }
    public void makePurchaseReceipt() { form.clickCreateOption("Purchase Receipt"); }
    public String getStatus() { return form.getStatusPill(); }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString();
    }

    public double getGrandTotalValue() {
        Object val = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? Number(window.cur_frm.doc.grand_total || 0) : 0");
        return val instanceof Number ? ((Number) val).doubleValue() : 0.0;
    }

    public boolean isPrimaryActionText(String label) {
        return page.locator("button.primary-action:has-text('" + label + "'):visible").count() > 0;
    }

    public boolean isButtonVisible(String label) {
        return page.locator("button:has-text('" + label + "'):visible").count() > 0;
    }

    public String getErrorDialogText() {
        page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").first().waitFor();
        return page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").first().innerText();
    }
}
