package com.erpnext.pages.buying;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;

/** Page Object for Supplier master. */
public class SupplierPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;

    public SupplierPage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
    }

    public void createSupplier(String supplierName, String supplierGroup, String supplierType) {
        awesomebar.openNewDoc("Supplier");
        page.locator("div[data-fieldname='supplier_name'] input").first().fill(supplierName);
        if (supplierGroup != null && !supplierGroup.isBlank()) {
            form.selectLinkField("supplier_group", supplierGroup);
        }
        if (supplierType != null && !supplierType.isBlank()) {
            form.selectDropdown("supplier_type", supplierType);
        }
        form.clickSave();
    }

    public void attemptCreateSupplier(String supplierName) {
        awesomebar.openNewDoc("Supplier");
        page.locator("div[data-fieldname='supplier_name'] input").first().fill(supplierName);
        page.locator("button[data-label='Save']").first().click();
        WaitUtils.waitForNetworkIdle(page);
    }

    public String getSupplierNameValue() {
        Object val = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.supplier_name : ''");
        return val == null ? "" : val.toString();
    }

    public boolean isErrorDialogVisible() {
        return page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").count() > 0;
    }

    public String getErrorDialogText() {
        page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").first().waitFor();
        return page.locator(".modal-dialog:visible .modal-body, .msgprint:visible").first().innerText();
    }
}
