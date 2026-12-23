package com.erpnext.pages.buying;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page Object for Material Request. */
public class MaterialRequestPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public MaterialRequestPage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
        this.childTable = new ChildTableComponent(page);
    }

    public void createPurchaseRequest(String requiredByDate, String itemCode, String qty) {
        awesomebar.openNewDoc("Material Request");
        form.selectDropdown("material_request_type", "Purchase");
        form.setDate("schedule_date", requiredByDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        form.clickSave();
    }

    public void createMaterialRequest(String purpose, String requiredByDate, String itemCode,
                                      String qty, String targetWarehouse) {
        awesomebar.openNewDoc("Material Request");
        form.selectDropdown("material_request_type", purpose);
        form.setDate("schedule_date", requiredByDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.selectLinkInCell("items", 0, "warehouse", targetWarehouse);
        form.clickSave();
    }

    public void attemptSaveWithoutItem(String requiredByDate) {
        awesomebar.openNewDoc("Material Request");
        form.selectDropdown("material_request_type", "Purchase");
        form.setDate("schedule_date", requiredByDate);
        page.locator("button[data-label='Save']").first().click();
    }

    public void cancelRequest() {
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

    public void submit() { form.clickSubmit(); }
    public void makePurchaseOrder() { form.clickCreateOption("Purchase Order"); }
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
